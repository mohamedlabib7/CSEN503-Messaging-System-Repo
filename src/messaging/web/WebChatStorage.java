package messaging.web;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.UUID;

import messaging.storage.DatabaseManager;

/**
 * Initial persistence layer for browser-based direct messages.
 */
public class WebChatStorage {

    public static void initialize() throws Exception {
        try (Connection c = DatabaseManager.getConnection();
             Statement s = c.createStatement()) {

            s.execute("CREATE TABLE IF NOT EXISTS web_messages (" +
                    "seq INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "id TEXT NOT NULL UNIQUE, sender TEXT NOT NULL, " +
                    "recipient TEXT NOT NULL, content TEXT NOT NULL, " +
                    "timestamp INTEGER NOT NULL)");

            s.execute("CREATE INDEX IF NOT EXISTS idx_web_messages_pair " +
                    "ON web_messages(sender, recipient, seq)");
        }
    }

    public static synchronized void saveDirectMessage(
            String sender, String recipient, String content) throws Exception {

        String sql = "INSERT INTO web_messages " +
                "(id, sender, recipient, content, timestamp) VALUES (?, ?, ?, ?, ?)";

        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setString(1, UUID.randomUUID().toString());
            p.setString(2, sender);
            p.setString(3, recipient);
            p.setString(4, content);
            p.setLong(5, System.currentTimeMillis());

            p.executeUpdate();
        }
    }
}