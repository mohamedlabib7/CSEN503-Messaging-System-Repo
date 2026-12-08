
	package messaging.storage;

	import java.security.MessageDigest;
	import java.security.SecureRandom;
	import java.util.Base64;

	import javax.crypto.SecretKeyFactory;
	import javax.crypto.spec.PBEKeySpec;

	import java.sql.Connection;
	import java.sql.PreparedStatement;
	import java.sql.ResultSet;
	import java.sql.SQLException;

	public class UserStorage {

	    // Registers a new user
	    public static boolean register(String username, String password) {

	        if (username == null || password == null ||
	                username.trim().isEmpty() || password.length() < 6) {
	            return false;
	        }

	        try {
	            byte[] salt = new byte[16];
	            new SecureRandom().nextBytes(salt);

	            String encodedSalt = Base64.getEncoder()
	                    .encodeToString(salt);

	            String passwordHash = hashPassword(password, salt);

	            String sql = "INSERT INTO users "
	                    + "(username, password_hash, salt) VALUES (?, ?, ?)";

	            try (Connection connection = DatabaseManager.getConnection();
	                 PreparedStatement statement =
	                         connection.prepareStatement(sql)) {

	                statement.setString(1, username.trim());
	                statement.setString(2, passwordHash);
	                statement.setString(3, encodedSalt);

	                statement.executeUpdate();

	                return true;
	            }

	        } catch (SQLException e) {
	            // Username may already exist
	            return false;

	        } catch (Exception e) {
	            System.out.println("Registration error: " + e.getMessage());
	            return false;
	        }
	    }

	    // Checks whether the username and password are correct
	    public static boolean login(String username, String password) {

	        String sql = "SELECT password_hash, salt "
	                + "FROM users WHERE username = ?";

	        try (Connection connection = DatabaseManager.getConnection();
	             PreparedStatement statement =
	                     connection.prepareStatement(sql)) {

	            statement.setString(1, username.trim());

	            try (ResultSet result = statement.executeQuery()) {

	                if (!result.next()) {
	                    return false;
	                }

	                String savedHash = result.getString("password_hash");
	                String savedSalt = result.getString("salt");

	                byte[] salt = Base64.getDecoder().decode(savedSalt);

	                String enteredHash = hashPassword(password, salt);

	                return MessageDigest.isEqual(
	                        savedHash.getBytes("UTF-8"),
	                        enteredHash.getBytes("UTF-8"));
	            }

	        } catch (Exception e) {
	            System.out.println("Login error: " + e.getMessage());
	            return false;
	        }
	    }

	    // Creates a secure password hash
	    private static String hashPassword(
	            String password, byte[] salt) throws Exception {

	        PBEKeySpec specification = new PBEKeySpec(
	                password.toCharArray(), salt, 120000, 256);

	        SecretKeyFactory factory = SecretKeyFactory.getInstance(
	                "PBKDF2WithHmacSHA256");

	        byte[] hash = factory.generateSecret(specification).getEncoded();

	        specification.clearPassword();

	        return Base64.getEncoder().encodeToString(hash);
	    }

	    // Checks whether a username is registered
	    public static boolean userExists(String username) {

	        String sql = "SELECT username FROM users WHERE username = ?";

	        try (java.sql.Connection connection =
	                     DatabaseManager.getConnection();
	             java.sql.PreparedStatement statement =
	                     connection.prepareStatement(sql)) {

	            statement.setString(1, username);

	            try (java.sql.ResultSet result = statement.executeQuery()) {
	                return result.next();
	            }

	        } catch (Exception e) {
	            return false;
	        }
	    }

	}
}
