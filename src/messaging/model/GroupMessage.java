package messaging.model;

import java.util.Base64;
import java.util.UUID;

public class GroupMessage {

	private String id;
	private int groupId;
	private String username;
	private String content;
	private long timestamp;

	public GroupMessage(int groupId, String username, String content) {
		this.id = UUID.randomUUID().toString();
		this.groupId = groupId;
		this.username = username;
		this.content = content;
		this.timestamp = System.currentTimeMillis();
	}

	public GroupMessage(String id, int groupId, String username,
			String content, long timestamp) {
		this.id = id;
		this.groupId = groupId;
		this.username = username;
		this.content = content;
		this.timestamp = timestamp;
	}

	public String getId() {
		return id;
	}

	public int getGroupId() {
		return groupId;
	}

	public String getUsername() {
		return username;
	}

	public String getContent() {
		return content;
	}

	public long getTimestamp() {
		return timestamp;
	}

 // Converts a group message into TEXT protocol format
	public String toProtocolString() {

		String encodedUsername = Base64.getEncoder().encodeToString(username.getBytes(java.nio.charset.StandardCharsets.UTF_8));

		String encodedContent = Base64.getEncoder().encodeToString(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		return "GMSG|" + id + "|" + groupId + "|" + timestamp + "|"+ encodedUsername + "|" + encodedContent;
 }

 // Reads a group message from TEXT protocol format
	public static GroupMessage fromProtocolString(String data) {

		try {
			String[] parts = data.split("\\|", 6);

			if (parts.length != 6 || !parts[0].equals("GMSG")) {
				return null;
			}

			String username = new String(Base64.getDecoder().decode(parts[4]),java.nio.charset.StandardCharsets.UTF_8);

			String content = new String( Base64.getDecoder().decode(parts[5]),java.nio.charset.StandardCharsets.UTF_8);

			return new GroupMessage(parts[1],Integer.parseInt(parts[2]),username,content,Long.parseLong(parts[3]));

		} 
		catch (Exception e) {
			return null;
		}
	}

 	@Override
 	public String toString() {
 		return "[Group " + groupId + "] " + username + ": " + content;
 	}
}
