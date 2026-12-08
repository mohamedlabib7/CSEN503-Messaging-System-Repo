package messaging.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Scanner;

import messaging.model.Message;
import messaging.model.GroupMessage;
import messaging.protocol.JsonProtocol;

public class Client {

    private static void displayLatency(long timestamp) {
        System.out.println("Delivery latency: "
                + (System.currentTimeMillis() - timestamp) + " ms");
    }

    private static String encodeTextChat(String content) {
        return "CHAT|" + Base64.getEncoder().encodeToString(
                content.getBytes(StandardCharsets.UTF_8));
    }

    public static void main(String[] args) {

        try {
            Socket socket = new Socket("localhost", 5000);
            System.out.println("Connected to server!");

            PrintWriter output = new PrintWriter(
                    new OutputStreamWriter(
                            socket.getOutputStream(), StandardCharsets.UTF_8),
                    true);

            BufferedReader input = new BufferedReader(
                    new InputStreamReader(
                            socket.getInputStream(), StandardCharsets.UTF_8));

            Scanner scanner = new Scanner(System.in, "UTF-8");

            System.out.println("1. Register");
            System.out.println("2. Login");
            System.out.print("Choose an option: ");

            String choice = scanner.nextLine();

            String action;

            if (choice.equals("1")) {
                action = "REGISTER";
            } else if (choice.equals("2")) {
                action = "LOGIN";
            } else {
                System.out.println("Invalid choice.");
                socket.close();
                return;
            }

            System.out.print("Enter your username: ");
            String username = scanner.nextLine();

            System.out.print("Enter your password: ");
            String password = scanner.nextLine();

            System.out.println("Choose your protocol:");
            System.out.println("1. TEXT");
            System.out.println("2. JSON");
            System.out.print("Enter choice: ");

            String protocolChoice = scanner.nextLine();

            String protocol;

            if (protocolChoice.equals("1")) {
                protocol = "TEXT";
            } else if (protocolChoice.equals("2")) {
                protocol = "JSON";
            } else {
                System.out.println("Invalid protocol.");
                socket.close();
                return;
            }

            output.println(action);
            output.println(username);
            output.println(password);
            output.println(protocol);

            if (!"AUTH_OK".equals(input.readLine())) {
                System.out.println("Authentication failed.");
                socket.close();
                return;
            }

            System.out.println("Authentication successful!");
            System.out.println("Using " + protocol + " protocol.");
            System.out.println("Private message: /msg username message");
            System.out.println("Multiline private message: /multiline username");
            System.out.println("End multiline input with /end.");
            System.out.println("Group commands: /create name, /join id, /groups, /group id message");
            System.out.println("Type exit to quit.");

            Thread receiver = new Thread(() -> {

                try {
                    String response;

                    while ((response = input.readLine()) != null) {

                        if (protocol.equals("TEXT")) {

                            if (response.startsWith("GMSG|")) {

                                GroupMessage message =
                                        GroupMessage.fromProtocolString(response);

                                if (message != null) {
                                    System.out.println(message);
                                    displayLatency(message.getTimestamp());

                                    synchronized (output) {
                                        output.println("GACK|" + message.getId());
                                    }
                                }

                            } else {

                                Message message =
                                        Message.fromProtocolString(response);

                                if (message != null) {
                                    System.out.println(message);
                                    displayLatency(message.getTimestamp());

                                    synchronized (output) {
                                        output.println("ACK|" + message.getId());
                                    }
                                }
                            }

                        } else {

                            GroupMessage groupMessage =
                                    JsonProtocol.decodeGroupMessage(response);

                            if (groupMessage != null) {
                                System.out.println(groupMessage);
                                displayLatency(groupMessage.getTimestamp());

                                synchronized (output) {
                                    output.println(
                                            JsonProtocol.encodeGroupAck(
                                                    groupMessage.getId()));
                                }

                            } else {

                                Message message =
                                        JsonProtocol.decodeMessage(response);

                                if (message != null) {
                                    System.out.println(message);
                                    displayLatency(message.getTimestamp());

                                    synchronized (output) {
                                        output.println(
                                                JsonProtocol.encodeAck(
                                                        message.getId()));
                                    }
                                }
                            }
                        }
                    }

                } catch (IOException e) {
                    System.out.println("Connection closed.");
                }

            }, "message-receiver-" + username);

            receiver.setDaemon(true);
            receiver.start();

            while (true) {

                String message = scanner.nextLine();

                if (message.equalsIgnoreCase("exit")) {
                    break;
                }

                if (message.startsWith("/multiline ")) {

                    String recipient = message.substring(11).trim();

                    if (recipient.isEmpty()) {
                        System.out.println("Usage: /multiline username");
                        continue;
                    }

                    System.out.println(
                            "Enter message lines. Type /end on its own line to finish:");

                    StringBuilder body = new StringBuilder();
                    boolean first = true;

                    while (scanner.hasNextLine()) {

                        String line = scanner.nextLine();

                        if (line.equals("/end")) {
                            break;
                        }

                        if (!first) {
                            body.append('\n');
                        }

                        body.append(line);
                        first = false;
                    }

                    if (body.length() == 0) {
                        System.out.println("Empty message not sent.");
                        continue;
                    }

                    message = "/msg " + recipient + " " + body.toString();
                }

                String outgoing = protocol.equals("JSON")
                        ? JsonProtocol.encodeChat(message)
                        : encodeTextChat(message);

                // Measure the encoded application-layer message size.
                int messageSize = outgoing.getBytes(
                        StandardCharsets.UTF_8).length;

                System.out.println(
                        "Encoded message size: " + messageSize + " bytes");

                synchronized (output) {
                    output.println(outgoing);
                }
            }

            socket.close();
            System.out.println("Disconnected.");

        } catch (IOException e) {
            System.out.println("Could not connect: " + e.getMessage());
        }
    }
}