
package messaging.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import messaging.model.GroupMessage;

public class GroupStorage {

    // Creates a group and automatically adds its creator
    public static synchronized int createGroup(
            String name, String creator) {

        String sql = "INSERT INTO chat_groups (name, creator) VALUES (?, ?)";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            statement.setString(1, name);
            statement.setString(2, creator);
            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    int groupId = keys.getInt(1);
                    addMember(groupId, creator);
                    return groupId;
                }
            }

        } catch (Exception e) {
            System.out.println("Error creating group: " + e.getMessage());
        }

        return -1;
    }

    // Adds an existing user to a group
    public static synchronized boolean addMember(
            int groupId, String username) {

        if (!UserStorage.userExists(username) || !groupExists(groupId)) {
            return false;
        }

        String sql = "INSERT OR IGNORE INTO group_members "
                + "(group_id, username) VALUES (?, ?)";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, groupId);
            statement.setString(2, username);

            statement.executeUpdate();

            return true;

        } catch (Exception e) {
            System.out.println("Error adding group member: " + e.getMessage());
            return false;
        }
    }

    // Checks whether a group exists
    private static boolean groupExists(int groupId) {

        String sql = "SELECT id FROM chat_groups WHERE id = ?";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, groupId);

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }

        } catch (Exception e) {
            return false;
        }
    }

    // Checks whether a user belongs to a group
    public static synchronized boolean isMember(
            int groupId, String username) {

        String sql = "SELECT 1 FROM group_members "
                + "WHERE group_id = ? AND username = ?";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, groupId);
            statement.setString(2, username);

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }

        } catch (Exception e) {
            return false;
        }
    }

    // Gets all groups that a user belongs to
    public static synchronized List<String> getGroups(String username) {

        List<String> groups = new ArrayList<>();

        String sql =
                "SELECT g.id, g.name FROM chat_groups g "
                + "JOIN group_members m ON g.id = m.group_id "
                + "WHERE m.username = ? ORDER BY g.id";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);

            try (ResultSet result = statement.executeQuery()) {

                while (result.next()) {
                    groups.add(result.getInt("id") + " - "
                            + result.getString("name"));
                }
            }

        } catch (Exception e) {
            System.out.println("Error reading groups: " + e.getMessage());
        }

        return groups;
    }

    // Saves a group message
    public static synchronized boolean saveGroupMessage(
            GroupMessage message) {

        if (!isMember(message.getGroupId(), message.getUsername())) {
            return false;
        }

        String sql = "INSERT INTO group_messages "
                + "(id, group_id, username, content, timestamp) "
                + "VALUES (?, ?, ?, ?, ?)";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, message.getId());
            statement.setInt(2, message.getGroupId());
            statement.setString(3, message.getUsername());
            statement.setString(4, message.getContent());
            statement.setLong(5, message.getTimestamp());

            statement.executeUpdate();
            return true;

        } catch (Exception e) {
            System.out.println("Error saving group message: " + e.getMessage());
            return false;
        }
    }

    // Gets all members of a group
    public static synchronized List<String> getMembers(int groupId) {

        List<String> members = new ArrayList<>();

        String sql = "SELECT username FROM group_members WHERE group_id = ?";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, groupId);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    members.add(result.getString("username"));
                }
            }

        } catch (Exception e) {
            System.out.println("Error reading members: " + e.getMessage());
        }

        return members;
    }

    // Gets pending group messages for a user
    public static synchronized List<GroupMessage> getUndeliveredMessages(
            String username) {

        List<GroupMessage> messages = new ArrayList<>();

        String sql =
                "SELECT gm.* FROM group_messages gm "
                + "JOIN group_members m ON gm.group_id = m.group_id "
                + "LEFT JOIN group_acknowledgements a "
                + "ON gm.id = a.message_id AND a.username = ? "
                + "WHERE m.username = ? AND a.message_id IS NULL "
                + "ORDER BY gm.rowid";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);
            statement.setString(2, username);

            try (ResultSet result = statement.executeQuery()) {

                while (result.next()) {
                    messages.add(new GroupMessage(
                            result.getString("id"),
                            result.getInt("group_id"),
                            result.getString("username"),
                            result.getString("content"),
                            result.getLong("timestamp")));
                }
            }

        } catch (Exception e) {
            System.out.println("Error retrieving group messages: "
                    + e.getMessage());
        }

        return messages;
    }

    // Acknowledges a group message
    public static synchronized void acknowledge(
            String username, String messageId) {

        String sql = "INSERT OR IGNORE INTO group_acknowledgements "
                + "(username, message_id) VALUES (?, ?)";

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);
            statement.setString(2, messageId);
            statement.executeUpdate();

        } catch (Exception e) {
            System.out.println("Error acknowledging group message: "
                    + e.getMessage());
        }
    }
}
