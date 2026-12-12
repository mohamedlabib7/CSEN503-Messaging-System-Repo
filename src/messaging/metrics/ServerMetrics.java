package messaging.metrics;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Collects statistics for the messaging server.
 */
public final class ServerMetrics {

    private static final AtomicInteger activeTcpClients =
            new AtomicInteger(0);

    private static final AtomicInteger activeWebSessions =
            new AtomicInteger(0);

    private static final AtomicLong totalMessages =
            new AtomicLong(0);

    private static volatile long previousMessages = 0;
    private static volatile boolean monitoringStarted = false;

    private ServerMetrics() {
    }

    public static void tcpClientConnected() {
        activeTcpClients.incrementAndGet();
    }

    public static void tcpClientDisconnected() {
        activeTcpClients.updateAndGet(
                value -> Math.max(0, value - 1));
    }

    public static void webSessionStarted() {
        activeWebSessions.incrementAndGet();
    }

    public static void webSessionEnded() {
        activeWebSessions.updateAndGet(
                value -> Math.max(0, value - 1));
    }

    // Sets the number of web clients that contacted the server recently.
    public static void setActiveWebSessions(int count) {
        activeWebSessions.set(Math.max(0, count));
    }
    public static void recordTransmitted(int count) {
        if (count > 0) {
            totalMessages.addAndGet(count);
        }
    }

    public static synchronized void startMonitoring() {

        if (monitoringStarted) {
            return;
        }

        monitoringStarted = true;

        ScheduledExecutorService scheduler =
                Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread thread =
                            new Thread(r, "server-metrics-monitor");

                    thread.setDaemon(true);
                    return thread;
                });

        scheduler.scheduleAtFixedRate(() -> {

            long currentMessages = totalMessages.get();

            long newMessages =
                    currentMessages - previousMessages;

            double transmissionRate =
                    newMessages / 5.0;

            previousMessages = currentMessages;

            System.out.println();
            System.out.println("========== SERVER METRICS ==========");

            System.out.println(
                    "Active TCP clients: " +
                    activeTcpClients.get());

            System.out.println(
                    "Active web sessions: " +
                    activeWebSessions.get());

            System.out.println(
                    "Total messages transmitted: " +
                    currentMessages);

            System.out.printf(
                    "Transmission rate: %.2f messages/second%n",
                    transmissionRate);

            System.out.println(
                    "====================================");

        }, 0, 5, TimeUnit.SECONDS);
    }
}