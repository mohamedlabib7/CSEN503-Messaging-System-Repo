package messaging.model;

import java.util.Base64;
import java.util.UUID;

public class Message {

	private String id;
	private String username;
	private String recipient;
	private String content;
	private long timestamp;

	public Message(String username, String recipient, String content) {
		this.id = UUID.randomUUID().toString();
		this.username = username;
		this.recipient = recipient;
		this.content = content;
		this.timestamp = System.currentTimeMillis();
	}

	public Message(String username, String content) {
		this(username, null, content);
	}

	public Message(String id, String username, String recipient,
		 String content, long timestamp) {
		this.id = id;
		this.username = username;
		this.recipient = recipient;
		this.content = content;
		this.timestamp = timestamp;
	}

	public Message(String id, String username, String content, long timestamp) {
		this(id, username, null, content, timestamp);
	}

	public String getId() { return id; }
	public String getUsername() { return username; }
	public String getRecipient() { return recipient; }
	public String getContent() { return content; }
	public long getTimestamp() { return timestamp; }

	public String toProtocolString() {
	 String encodedUsername = Base64.getEncoder().encodeToString(username.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	 String encodedContent = Base64.getEncoder().encodeToString(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));

 	return "MSG|" + id + "|" + timestamp + "|" + encodedUsername + "|" + encodedContent;
	}
	public static Message fromProtocolString(String data) {
		try {
			String[] parts = data.split("\\|", 5);
			if (parts.length != 5 || !parts[0].equals("MSG")) return null;

			String username = new String(Base64.getDecoder().decode(parts[3]),java.nio.charset.StandardCharsets.UTF_8);
			String content = new String(Base64.getDecoder().decode(parts[4]),java.nio.charset.StandardCharsets.UTF_8);

		return new Message(parts[1], username, content,Long.parseLong(parts[2]));
		} 
		catch (Exception e) {
			return null;
		}
	 }	

	 @Override
	 public String toString() {
		 return username + ": " + content;
	 }
}