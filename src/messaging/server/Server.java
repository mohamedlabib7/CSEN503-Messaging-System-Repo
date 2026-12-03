
package messaging.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class Server {

    private static final int PORT = 5000;

    public static void main(String[] args) {

        ServerSocket serverSocket = null;

        try {

            serverSocket = new ServerSocket(PORT);

            System.out.println("Server started on port " + PORT);
            System.out.println("Waiting for clients...");

            while (true) {

                Socket clientSocket = serverSocket.accept();

                System.out.println("New client connected.");

                ClientHandler handler = new ClientHandler(clientSocket);

                Thread thread = new Thread(handler);
                thread.start();
            }

        } catch (IOException e) {

            System.out.println("Server error: " + e.getMessage());

        } finally {

            if (serverSocket != null) {
                try {
                    serverSocket.close();
                } catch (IOException e) {
                    System.out.println("Could not close server socket.");
                }
            }
        }
    }
}
