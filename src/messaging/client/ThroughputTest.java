package messaging.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import messaging.model.Message;
import messaging.protocol.JsonProtocol;

/**
 * Throughput test (report Metric 2).
 *
 * Start messaging.server.Server first, then run this class.
 * Two test users connect to the server. The sender sends batches of
 * numbered messages as fast as possible, and the receiver counts them.
 * Throughput = messages received / time from the first send to the
 * last message received. It runs 10 batches of 100 messages for TEXT,
 * then for JSON, and prints the results.
 */
public class ThroughputTest {

    private static final String HOST = "localhost";
    private static final int PORT = 5000;
    private static final int BATCHES = 10;
    private static final int MESSAGES_PER_BATCH = 100;
    private static final String PASSWORD = "123456";

    public static void main(String[] args) throws Exception {
        runProtocol("TEXT");
        runProtocol("JSON");
    }

    private static void runProtocol(String protocol) throws Exception {
        TestClient receiver = new TestClient("tp_receiver", protocol);
        TestClient sender = new TestClient("tp_sender", protocol);

        // Let both clients finish receiving any old pending messages.
        Thread.sleep(1000);

        System.out.println();
        System.out.println("===== " + protocol + ", 2 clients, localhost, "
                + MESSAGES_PER_BATCH + " messages per batch =====");
        System.out.println("Batch  Elapsed (s)  msg/s");

        double totalRate = 0;
        double totalTime = 0;

        for (int batch = 1; batch <= BATCHES; batch++) {
            receiver.expect(MESSAGES_PER_BATCH);

            long start = System.nanoTime();
            for (int i = 1; i <= MESSAGES_PER_BATCH; i++) {
                sender.send("/msg tp_receiver Test message " + i);
            }

            boolean done = receiver.await(30);
            double seconds = (System.nanoTime() - start) / 1e9;
            double rate = MESSAGES_PER_BATCH / seconds;

            if (!done) {
                System.out.println("Batch " + batch
                        + ": not all messages arrived within 30 s");
            }

            totalRate += rate;
            totalTime += seconds;
            System.out.printf("%5d  %11.3f  %6.1f%n", batch, seconds, rate);

            Thread.sleep(500);
        }

        System.out.printf("Mean   %11.3f  %6.1f%n",
                totalTime / BATCHES, totalRate / BATCHES);

        sender.close();
        receiver.close();
    }

    // A minimal console client that logs in, sends chat lines,
    // acknowledges every message it receives, and counts arrivals.
    private static class TestClient {

        private final Socket socket;
        private final PrintWriter output;
        private final String protocol;
        private volatile CountDownLatch arrivals = new CountDownLatch(0);

        TestClient(String username, String protocol) throws IOException {
            this.protocol = protocol;

            // Register the test user; if it already exists, log in instead.
            Socket s = connect("REGISTER", username);
            if (s == null) {
                s = connect("LOGIN", username);
            }
            if (s == null) {
                throw new IOException("Could not log in as " + username);
            }
            socket = s;

            output = new PrintWriter(new OutputStreamWriter(
                    socket.getOutputStream(), StandardCharsets.UTF_8), true);

            BufferedReader input = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8));

            Thread reader = new Thread(() -> readLoop(input, username));
            reader.setDaemon(true);
            reader.start();
        }

        private Socket connect(String action, String username)
                throws IOException {
            Socket s = new Socket(HOST, PORT);
            s.setTcpNoDelay(true);

            PrintWriter out = new PrintWriter(new OutputStreamWriter(
                    s.getOutputStream(), StandardCharsets.UTF_8), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(
                    s.getInputStream(), StandardCharsets.UTF_8));

            out.println(action);
            out.println(username);
            out.println(PASSWORD);
            out.println(protocol);

            if ("AUTH_OK".equals(in.readLine())) {
                return s;
            }
            s.close();
            return null;
        }

        private void readLoop(BufferedReader input, String username) {
            try {
                String line;
                while ((line = input.readLine()) != null) {
                    Message message = protocol.equals("TEXT")
                            ? Message.fromProtocolString(line)
                            : JsonProtocol.decodeMessage(line);
                    if (message == null) {
                        continue;
                    }

                    synchronized (output) {
                        output.println(protocol.equals("TEXT")
                                ? "ACK|" + message.getId()
                                : JsonProtocol.encodeAck(message.getId()));
                    }

                    // Count only test messages sent to this user.
                    if (!message.getUsername().equals(username)
                            && message.getContent().startsWith("Test message")) {
                        arrivals.countDown();
                    }
                }
            } catch (IOException ignored) {
            }
        }

        void send(String text) {
            String frame = protocol.equals("TEXT")
                    ? "CHAT|" + Base64.getEncoder().encodeToString(
                            text.getBytes(StandardCharsets.UTF_8))
                    : JsonProtocol.encodeChat(text);
            synchronized (output) {
                output.println(frame);
            }
        }

        void expect(int count) {
            arrivals = new CountDownLatch(count);
        }

        boolean await(int seconds) throws InterruptedException {
            return arrivals.await(seconds, TimeUnit.SECONDS);
        }

        void close() throws IOException {
            socket.close();
        }
    }
}