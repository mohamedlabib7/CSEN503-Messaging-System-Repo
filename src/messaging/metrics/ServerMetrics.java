package messaging.metrics;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Stores basic statistics for the messaging server.
 */
public final class ServerMetrics {

    private static final AtomicInteger activeTcpClients =
            new AtomicInteger(0);

    private static final AtomicInteger activeWebSessions =
            new AtomicInteger(0);

    private static final AtomicLong totalMessages =
            new AtomicLong(0);

    private ServerMetrics() {
    }

    // Called when a TCP client connects.
    public static void tcpClientConnected() {
        activeTcpClients.incrementAndGet();
    }

    // Called when a TCP client disconnects.
    public static void tcpClientDisconnected() {
        activeTcpClients.updateAndGet(
                value -> Math.max(0, value - 1));
    }

    // Called when a web session starts.
    public static void webSessionStarted() {
        activeWebSessions.incrementAndGet();
    }

    // Called when a web session ends.
    public static void webSessionEnded() {
        activeWebSessions.updateAndGet(
                value -> Math.max(0, value - 1));
    }

    // Records the number of messages transmitted.
    public static void recordTransmitted(int count) {
        if (count > 0) {
            totalMessages.addAndGet(count);
        }
    }

    // Returns the current number of TCP clients.
    public static int getActiveTcpClients() {
        return activeTcpClients.get();
    }

    // Returns the current number of web sessions.
    public static int getActiveWebSessions() {
        return activeWebSessions.get();
    }

    // Returns the total number of transmitted messages.
    public static long getTotalMessages() {
        return totalMessages.get();
    }
}