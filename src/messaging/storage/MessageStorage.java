package messaging.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import messaging.model.Message;

public class MessageStorage {

    public static synchronized void saveMessage(Message message) {
        String sql = "INSERT INTO messages "
                + "(id, username, recipient, content, timestamp) "
                + "VALUES (?, ?, ?, ?, ?)";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, message.getId());
            statement.setString(2, message.getUsername());
            statement.setString(3, message.getRecipient());
            statement.setString(4, message.getContent());
            statement.setLong(5, message.getTimestamp());

            statement.executeUpdate();

        } catch (SQLException e) {
            System.out.println("Error saving message: " + e.getMessage());
        }
    }

    public static synchronized List<Message> getMessages() {
        List<Message> messages = new ArrayList<Message>();
        String sql = "SELECT * FROM messages ORDER BY rowid";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                messages.add(new Message(result.getString("id"),
                        result.getString("username"), result.getString("recipient"),
                        result.getString("content"), result.getLong("timestamp")));
            }

        } catch (SQLException e) {
            System.out.println("Error reading messages: " + e.getMessage());
        }

        return messages;
    }

    // Pending messages for this user, whether sent by or addressed to them.
    public static synchronized List<Message> getUndeliveredMessages(String username) {
        List<Message> messages = new ArrayList<Message>();

        String sql = "SELECT m.id, m.username, m.recipient, m.content, m.timestamp "
                + "FROM messages m LEFT JOIN acknowledgements a "
                + "ON m.id = a.message_id AND a.username = ? "
                + "WHERE (m.username = ? OR m.recipient = ?) "
                + "AND a.message_id IS NULL ORDER BY m.rowid";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);
            statement.setString(2, username);
            statement.setString(3, username);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    messages.add(new Message(result.getString("id"),
                            result.getString("username"), result.getString("recipient"),
                            result.getString("content"), result.getLong("timestamp")));
                }
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving pending messages: " + e.getMessage());
        }

        return messages;
    }

    public static synchronized void acknowledge(String username, String messageId) {
        String sql = "INSERT OR IGNORE INTO acknowledgements "
                + "(username, message_id) VALUES (?, ?)";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);
            statement.setString(2, messageId);
            statement.executeUpdate();

        } catch (SQLException e) {
            System.out.println("Error saving acknowledgement: " + e.getMessage());
        }
    }
}