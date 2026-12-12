package messaging.web;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import messaging.protocol.WebTextProtocol;
import messaging.storage.DatabaseManager;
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

    public static String usersJson(String currentUser) throws Exception {

        StringBuilder b = new StringBuilder("[");
        boolean first = true;

        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(
                     "SELECT username FROM users WHERE username <> ? ORDER BY username")) {

            p.setString(1, currentUser);

            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {

                    if (!first) b.append(",");
                    first = false;

                    String username = r.getString(1);

                    b.append("{\"username\":").append(WebServer.quote(username))
                     .append(",\"online\":").append(WebServer.isOnline(username)).append("}");
                }
            }
        }

        return b.append("]").toString();
    }

    public static String groupsJson(String username) throws Exception {

        StringBuilder b = new StringBuilder("[");
        boolean first = true;

        String sql = "SELECT g.id, g.name FROM chat_groups g " +
                "JOIN group_members m ON m.group_id = g.id " +
                "WHERE m.username = ? ORDER BY g.id";

        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setString(1, username);

            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {

                    if (!first) b.append(",");
                    first = false;

                    b.append("{\"id\":").append(r.getInt("id"))
                     .append(",\"name\":").append(WebServer.quote(r.getString("name"))).append("}");
                }
            }
        }

        return b.append("]").toString();
    }

    public static String directMessagesJson(
            String current, String other, long after) throws Exception {

        StringBuilder b = new StringBuilder("{\"messages\":[");
        boolean first = true;

        String sql = "SELECT seq, id, sender, recipient, content, timestamp " +
                "FROM web_messages WHERE ((sender = ? AND recipient = ?) " +
                "OR (sender = ? AND recipient = ?)) AND seq > ? ORDER BY seq";

        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setString(1, current);
            p.setString(2, other);
            p.setString(3, other);
            p.setString(4, current);
            p.setLong(5, after);

            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {

                    if (!first) b.append(",");
                    first = false;

                    b.append("{\"seq\":").append(r.getLong("seq"))
                     .append(",\"id\":").append(WebServer.quote(r.getString("id")))
                     .append(",\"sender\":").append(WebServer.quote(r.getString("sender")))
                     .append(",\"recipient\":").append(WebServer.quote(r.getString("recipient")))
                     .append(",\"content\":").append(WebServer.quote(r.getString("content")))
                     .append(",\"timestamp\":").append(r.getLong("timestamp")).append("}");
                }
            }
        }

        return b.append("]}").toString();
    }

    public static String groupMessagesJson(
            int groupId, String username, long after) throws Exception {

        StringBuilder b = new StringBuilder("{\"messages\":[");
        boolean first = true;

        String sql = "SELECT rowid AS seq, id, group_id, username, content, timestamp " +
                "FROM group_messages WHERE group_id = ? AND rowid > ? ORDER BY rowid";

        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, groupId);
            p.setLong(2, after);

            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {

                    if (!first) b.append(",");
                    first = false;

                    b.append("{\"seq\":").append(r.getLong("seq"))
                     .append(",\"id\":").append(WebServer.quote(r.getString("id")))
                     .append(",\"groupId\":").append(r.getInt("group_id"))
                     .append(",\"sender\":").append(WebServer.quote(r.getString("username")))
                     .append(",\"content\":").append(WebServer.quote(r.getString("content")))
                     .append(",\"timestamp\":").append(r.getLong("timestamp")).append("}");
                }
            }
        }

        return b.append("]}").toString();
    }

    // TEXT protocol version of directMessagesJson: one line per message.
    public static String directMessagesText(
            String current, String other, long after) throws Exception {
        StringBuilder b = new StringBuilder();
        String sql = "SELECT seq, id, sender, content, timestamp " +
                "FROM web_messages WHERE ((sender = ? AND recipient = ?) " +
                "OR (sender = ? AND recipient = ?)) AND seq > ? ORDER BY seq";
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, current);
            p.setString(2, other);
            p.setString(3, other);
            p.setString(4, current);
            p.setLong(5, after);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    b.append(WebTextProtocol.encodeMessage(
                            r.getLong("seq"), r.getString("id"),
                            r.getLong("timestamp"), r.getString("sender"),
                            r.getString("content"))).append('\n');
                }
            }
        }
        return b.toString();
    }

    // TEXT protocol version of groupMessagesJson: one line per message.
    public static String groupMessagesText(
            int groupId, String username, long after) throws Exception {
        StringBuilder b = new StringBuilder();
        String sql = "SELECT rowid AS seq, id, group_id, username, content, timestamp " +
                "FROM group_messages WHERE group_id = ? AND rowid > ? ORDER BY rowid";
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {
            p.setInt(1, groupId);
            p.setLong(2, after);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    b.append(WebTextProtocol.encodeGroupMessage(
                            r.getLong("seq"), r.getString("id"),
                            r.getInt("group_id"), r.getLong("timestamp"),
                            r.getString("username"),
                            r.getString("content"))).append('\n');
                }
            }
        }
        return b.toString();
    }
}