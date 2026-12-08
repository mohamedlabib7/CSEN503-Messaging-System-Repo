
	package messaging.storage;

	import java.sql.Connection;
	import java.sql.DriverManager;
	import java.sql.ResultSet;
	import java.sql.SQLException;
	import java.sql.Statement;

	public class DatabaseManager {

	    private static final String DATABASE_URL = "jdbc:sqlite:messaging.db";

	    public static Connection getConnection() throws SQLException {
	        return DriverManager.getConnection(DATABASE_URL);
	    }

	    public static void initialize() throws SQLException {
	        try (Connection connection = getConnection();
	             Statement statement = connection.createStatement()) {

	            statement.execute("CREATE TABLE IF NOT EXISTS users ("
	                    + "username TEXT PRIMARY KEY, password_hash TEXT NOT NULL, "
	                    + "salt TEXT NOT NULL)");

	            statement.execute("CREATE TABLE IF NOT EXISTS messages ("
	                    + "id TEXT PRIMARY KEY, username TEXT NOT NULL, "
	                    + "recipient TEXT, content TEXT NOT NULL, "
	                    + "timestamp INTEGER NOT NULL)");

	            // Upgrade an existing database without deleting its messages.
	            boolean hasRecipient = false;
	            try (ResultSet columns = statement.executeQuery(
	                    "PRAGMA table_info(messages)")) {
	                while (columns.next()) {
	                    if ("recipient".equalsIgnoreCase(columns.getString("name"))) {
	                        hasRecipient = true;
	                        break;
	                    }
	                }
	            }

	            if (!hasRecipient) {
	                statement.execute("ALTER TABLE messages ADD COLUMN recipient TEXT");
	            }

	            statement.execute("CREATE TABLE IF NOT EXISTS acknowledgements ("
	                    + "username TEXT NOT NULL, message_id TEXT NOT NULL, "
	                    + "PRIMARY KEY (username, message_id))");

	            statement.execute("CREATE TABLE IF NOT EXISTS chat_groups ("
	                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
	                    + "creator TEXT NOT NULL)");

	            statement.execute("CREATE TABLE IF NOT EXISTS group_members ("
	                    + "group_id INTEGER NOT NULL, username TEXT NOT NULL, "
	                    + "PRIMARY KEY (group_id, username))");

	            statement.execute("CREATE TABLE IF NOT EXISTS group_messages ("
	                    + "id TEXT PRIMARY KEY, group_id INTEGER NOT NULL, "
	                    + "username TEXT NOT NULL, content TEXT NOT NULL, "
	                    + "timestamp INTEGER NOT NULL)");

	            statement.execute("CREATE TABLE IF NOT EXISTS group_acknowledgements ("
	                    + "username TEXT NOT NULL, message_id TEXT NOT NULL, "
	                    + "PRIMARY KEY (username, message_id))");
	        }

	        System.out.println("Database initialized successfully.");
	    }
	}
	
