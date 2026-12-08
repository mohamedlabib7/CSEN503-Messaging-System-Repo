package messaging.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import messaging.model.GroupMessage;
import messaging.model.Message;
import messaging.metrics.ServerMetrics;
import messaging.storage.DatabaseManager;
import messaging.storage.GroupStorage;

public class Server {

    private static final int PORT = 5000;
    private static final int MAX_CLIENT_THREADS = 100;
    private static final int MAX_QUEUED_CONNECTIONS = 500;

    private static final List<ClientHandler> clients =
            new ArrayList<ClientHandler>();

    private static ExecutorService clientExecutor;

    private Server() { }

    public static synchronized void addClient(ClientHandler client) {
        clients.add(client);
        ServerMetrics.tcpClientConnected();
    }

    public static synchronized void removeClient(ClientHandler client) {
        if (clients.remove(client)) {
            ServerMetrics.tcpClientDisconnected();
        }
    }

    // Queue delivery so a slow recipient cannot block other client handlers.
    public static synchronized void sendDirect(Message message) {
        int queued = 0;

        for (ClientHandler client : clients) {
            if (client.getUsername().equals(message.getUsername())
                    || client.getUsername().equals(message.getRecipient())) {

                if (client.sendMessage(message)) {
                    queued++;
                }
            }
        }

        ServerMetrics.recordTransmitted(queued);
    }

    public static synchronized void broadcastGroup(GroupMessage message) {
        List<String> members =
                GroupStorage.getMembers(message.getGroupId());

        int queued = 0;

        for (ClientHandler client : clients) {
            if (members.contains(client.getUsername())) {
                if (client.sendGroupMessage(message)) {
                    queued++;
                }
            }
        }

        ServerMetrics.recordTransmitted(queued);
    }

    public static void main(String[] args) {

        try {
            DatabaseManager.initialize();
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            return;
        }

        ServerMetrics.startMonitoring();

        clientExecutor = new ThreadPoolExecutor(
                MAX_CLIENT_THREADS,
                MAX_CLIENT_THREADS,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<Runnable>(MAX_QUEUED_CONNECTIONS),
                Executors.defaultThreadFactory(),
                new ThreadPoolExecutor.AbortPolicy()
        );

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {

            if (clientExecutor != null) {
                clientExecutor.shutdownNow();
            }

            synchronized (Server.class) {
                for (ClientHandler client :
                        new ArrayList<ClientHandler>(clients)) {
                    client.disconnect();
                }

                clients.clear();
            }
        }));

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            serverSocket.setReuseAddress(true);

            System.out.println("Server started on port " + PORT);
            System.out.println("Maximum active client handlers: "
                    + MAX_CLIENT_THREADS);
            System.out.println("Waiting for clients...");

            while (true) {

                Socket socket = serverSocket.accept();

                try {
                    socket.setKeepAlive(true);
                    socket.setTcpNoDelay(true);

                    ClientHandler handler = new ClientHandler(socket);
                    clientExecutor.execute(handler);

                    System.out.println("Connection accepted from "
                            + socket.getInetAddress().getHostAddress());

                } catch (RuntimeException e) {

                    System.out.println(
                            "Server is busy; rejecting new connection.");

                    try {
                        socket.close();
                    } catch (IOException ignored) { }
                }
            }

        } catch (IOException e) {
            System.out.println("Server error: " + e.getMessage());

        } finally {
            if (clientExecutor != null) {
                clientExecutor.shutdownNow();
            }
        }
    }
}