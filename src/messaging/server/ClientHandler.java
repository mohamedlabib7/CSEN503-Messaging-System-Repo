package messaging.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.List;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import messaging.model.GroupMessage;
import messaging.model.Message;
import messaging.metrics.ServerMetrics;
import messaging.protocol.JsonProtocol;
import messaging.storage.GroupStorage;
import messaging.storage.MessageStorage;
import messaging.storage.UserStorage;

public class ClientHandler implements Runnable {

    private static final int OUTGOING_QUEUE_LIMIT = 1000;

    private final Socket clientSocket;

    private final BlockingQueue<String> outgoing =
            new LinkedBlockingQueue<String>(OUTGOING_QUEUE_LIMIT);

    private volatile PrintWriter output;
    private volatile boolean connected = true;
    private volatile String username;
    private volatile String protocol;

    private Thread writerThread;

    public ClientHandler(Socket clientSocket) {
        this.clientSocket = clientSocket;
    }

    public String getUsername() {
        return username;
    }

    @Override
    public void run() {

        boolean registered = false;

        try {
            BufferedReader input = new BufferedReader(
                    new InputStreamReader(
                            clientSocket.getInputStream(),
                            StandardCharsets.UTF_8));

            output = new PrintWriter(
                    new OutputStreamWriter(
                            clientSocket.getOutputStream(),
                            StandardCharsets.UTF_8),
                    true);

            String action = input.readLine();
            username = input.readLine();
            String password = input.readLine();
            protocol = input.readLine();

            if (action == null || username == null
                    || password == null || protocol == null) {
                return;
            }

            action = action.trim().toUpperCase();
            username = username.trim();
            protocol = protocol.trim().toUpperCase();

            if (username.isEmpty()
                    || (!protocol.equals("TEXT")
                    && !protocol.equals("JSON"))) {

                output.println("AUTH_FAILED");
                return;
            }

            boolean authenticated;

            if (action.equals("REGISTER")) {
                authenticated = UserStorage.register(username, password);

            } else if (action.equals("LOGIN")) {
                authenticated = UserStorage.login(username, password);

            } else {
                authenticated = false;
            }

            if (!authenticated) {
                output.println("AUTH_FAILED");
                return;
            }

            output.println("AUTH_OK");

            registered = true;
            Server.addClient(this);

            startWriter();

            System.out.println(username + " connected using "
                    + protocol + " protocol.");

            List<Message> pendingMessages =
                    MessageStorage.getUndeliveredMessages(username);

            for (Message message : pendingMessages) {
                sendMessage(message);
            }

            List<GroupMessage> pendingGroupMessages =
                    GroupStorage.getUndeliveredMessages(username);

            for (GroupMessage message : pendingGroupMessages) {
                sendGroupMessage(message);
            }

            String data;

            while (connected && (data = input.readLine()) != null) {

                try {
                    handleData(data);

                } catch (Exception e) {
                    System.out.println("Invalid message from "
                            + username + ": " + e.getMessage());
                }
            }

        } catch (IOException e) {

            if (username != null) {
                System.out.println(username + " disconnected.");
            }

        } finally {

            connected = false;

            if (registered) {
                Server.removeClient(this);
            }

            try {
                clientSocket.close();
            } catch (IOException ignored) { }

            if (writerThread != null) {
                writerThread.interrupt();
            }
        }
    }

    private void startWriter() {

        writerThread = new Thread(() -> {

            try {
                while (connected || !outgoing.isEmpty()) {

                    String line = outgoing.poll(
                            500, TimeUnit.MILLISECONDS);

                    if (line != null) {

                        PrintWriter writer = output;

                        if (writer != null) {
                            writer.println(line);

                            if (writer.checkError()) {
                                disconnect();
                                break;
                            }
                        }
                    }
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();

            } finally {
                if (connected) {
                    disconnect();
                }
            }

        }, "client-writer-" + username);

        writerThread.setDaemon(true);
        writerThread.start();
    }

    public synchronized boolean sendMessage(Message message) {

        if (!connected || output == null) {
            return false;
        }

        String encoded = protocol.equals("JSON")
                ? JsonProtocol.encodeMessage(message)
                : message.toProtocolString();

        boolean accepted = outgoing.offer(encoded);

        if (!accepted) {
            disconnect();
        }

        return accepted;
    }

    public synchronized boolean sendGroupMessage(GroupMessage message) {

        if (!connected || output == null) {
            return false;
        }

        String encoded = protocol.equals("JSON")
                ? JsonProtocol.encodeGroupMessage(message)
                : message.toProtocolString();

        boolean accepted = outgoing.offer(encoded);

        if (!accepted) {
            disconnect();
        }

        return accepted;
    }

    public void disconnect() {

        connected = false;

        try {
            clientSocket.close();
        } catch (IOException ignored) { }
    }

    private void handleData(String data) {

        String messageId = null;
        String content = null;

        if (protocol.equals("TEXT")) {

            if (data.startsWith("ACK|")) {
                messageId = data.substring(4);

            } else if (data.startsWith("GACK|")) {
                GroupStorage.acknowledge(username, data.substring(5));
                return;

            } else if (data.startsWith("GMSG|")) {
                return;

            } else if (data.startsWith("CHAT|")) {

                try {
                    content = new String(
                            Base64.getDecoder().decode(data.substring(5)),
                            StandardCharsets.UTF_8);

                } catch (IllegalArgumentException e) {
                    sendNotice("Invalid TEXT message encoding.");
                    return;
                }

            } else {
                content = data;
            }

        } else {

            messageId = JsonProtocol.decodeAck(data);

            if (messageId == null) {

                messageId = JsonProtocol.decodeGroupAck(data);

                if (messageId != null) {
                    GroupStorage.acknowledge(username, messageId);
                    return;
                }
            }

            if (messageId == null) {
                content = JsonProtocol.decodeChat(data);
            }
        }

        if (messageId != null) {
            MessageStorage.acknowledge(username, messageId);
            return;
        }

        if (content == null) {
            return;
        }

        if (content.startsWith("/group ")
                || content.startsWith("/create ")
                || content.startsWith("/join ")
                || content.equalsIgnoreCase("/groups")
                || content.equalsIgnoreCase("/help")) {

            handleGroupCommand(content);
            return;
        }

        if (content.startsWith("/msg ")) {

            String[] parts = content.split("\\s+", 3);

            if (parts.length < 3 || parts[2].trim().isEmpty()) {
                sendNotice("Format: /msg username message");
                return;
            }

            String recipient = parts[1].trim();

            if (recipient.equalsIgnoreCase(username)) {
                sendNotice("You cannot send a private message to yourself.");
                return;
            }

            if (!UserStorage.userExists(recipient)) {
                sendNotice("User does not exist: " + recipient);
                return;
            }

            Message message =
                    new Message(username, recipient, parts[2]);

            MessageStorage.saveMessage(message);

            System.out.println(username + " -> "
                    + recipient + ": " + parts[2]);

            Server.sendDirect(message);
            ServerMetrics.recordTransmitted(1);
            return;
        }

        if (content.startsWith("/")) {
            sendNotice("Unknown command. Use /msg username message or /help.");

        } else {
            sendNotice(
                    "Use /msg username message to send a private message.");
        }
    }

    private void handleGroupCommand(String command) {

        if (command.equalsIgnoreCase("/help")) {

            sendNotice("Commands: /msg username message, "
                    + "/create name, /join id, /groups, /group id message");

        } else if (command.startsWith("/create ")) {

            String name = command.substring(8).trim();

            if (name.isEmpty()) {
                sendNotice("Please enter a group name.");
                return;
            }

            int groupId = GroupStorage.createGroup(name, username);

            sendNotice(groupId != -1
                    ? "Group created. ID: " + groupId
                    : "Could not create group.");

        } else if (command.startsWith("/join ")) {

            try {
                int groupId = Integer.parseInt(
                        command.substring(6).trim());

                sendNotice(GroupStorage.addMember(groupId, username)
                        ? "You joined group " + groupId + "."
                        : "Could not join group. Check the group ID.");

            } catch (NumberFormatException e) {
                sendNotice("Invalid group ID.");
            }

        } else if (command.equalsIgnoreCase("/groups")) {

            List<String> groups = GroupStorage.getGroups(username);

            sendNotice(groups.isEmpty()
                    ? "You have not joined any groups."
                    : "Your groups: " + String.join(", ", groups));

        } else if (command.startsWith("/group ")) {

            String[] parts = command.split("\\s+", 3);

            if (parts.length < 3) {
                sendNotice("Format: /group groupId message");
                return;
            }

            try {
                int groupId = Integer.parseInt(parts[1]);

                if (!GroupStorage.isMember(groupId, username)) {
                    sendNotice("You are not a member of this group.");
                    return;
                }

                GroupMessage message =
                        new GroupMessage(groupId, username, parts[2]);

                if (GroupStorage.saveGroupMessage(message)) {
                    Server.broadcastGroup(message);
                    ServerMetrics.recordTransmitted(1);
                } else {
                    sendNotice("Could not send group message.");
                }

            } catch (NumberFormatException e) {
                sendNotice("Invalid group ID.");
            }
        }
    }

    private void sendNotice(String text) {
        sendMessage(new Message("SERVER", text));
    }
}