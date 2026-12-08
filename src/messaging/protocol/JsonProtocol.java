package messaging.protocol;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import messaging.model.Message;
import messaging.model.GroupMessage;

public class JsonProtocol {

	public static String encodeMessage(Message message) {
		return "{\"type\":\"MESSAGE\","+ "\"id\":\"" + escape(message.getId()) + "\"," + "\"username\":\"" + escape(message.getUsername()) + "\","
				+ "\"content\":\"" + escape(message.getContent()) + "\"," + "\"timestamp\":" + message.getTimestamp() + "}";
	}

	public static Message decodeMessage(String json) {
		try {
			if (!"MESSAGE".equals(getType(json))) return null;
			return new Message(getString(json, "id"), getString(json, "username"), getString(json, "content"),
					getNumber(json, "timestamp"));
		} 
		catch (Exception e) {
			return null;
		}
	}

	public static String encodeChat(String content) {
		return "{\"type\":\"CHAT\",\"content\":\"" + escape(content) + "\"}";
	}

	public static String decodeChat(String json) {
		try {
			return "CHAT".equals(getType(json)) ? getString(json, "content") : null;
		} 
		catch (Exception e) {
			return null;
		}
	}

	public static String encodeAck(String messageId) {
		return "{\"type\":\"ACK\",\"id\":\"" + escape(messageId) + "\"}";
	}

	public static String decodeAck(String json) {
		try {
			return "ACK".equals(getType(json)) ? getString(json, "id") : null;
		} 
		catch (Exception e) {
			return null;
		}
	}

	public static String encodeGroupMessage(GroupMessage message) {
		return "{\"type\":\"GROUP_MESSAGE\"," + "\"id\":\"" + escape(message.getId()) + "\"," + "\"groupId\":" + message.getGroupId() + ","
				+ "\"username\":\"" + escape(message.getUsername()) + "\"," + "\"content\":\"" + escape(message.getContent()) + "\","
				+ "\"timestamp\":" + message.getTimestamp() + "}";
	}

	public static GroupMessage decodeGroupMessage(String json) {
		try {
			if (!"GROUP_MESSAGE".equals(getType(json))) return null;
			return new GroupMessage(getString(json, "id"),(int) getNumber(json, "groupId"),
					getString(json, "username"), getString(json, "content"),
					getNumber(json, "timestamp"));
		} 
		catch (Exception e) {
			return null;
		}
	}

	public static String encodeGroupAck(String messageId) {
		return "{\"type\":\"GROUP_ACK\",\"id\":\"" + escape(messageId) + "\"}";
	}

	public static String decodeGroupAck(String json) {
		try {
			return "GROUP_ACK".equals(getType(json)) ? getString(json, "id") : null;
		} 
		catch (Exception e) {
			return null;
		}
	}

	private static String getType(String json) {
		return getString(json, "type");
	}

	private static String getString(String json, String key) {
		Pattern pattern = Pattern.compile("\\\"" + Pattern.quote(key) + "\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"");
		Matcher matcher = pattern.matcher(json);
		if (!matcher.find()) {
			throw new IllegalArgumentException("Missing JSON field: " + key);
		}
		return unescape(matcher.group(1));
	}

	private static long getNumber(String json, String key) {
		Pattern pattern = Pattern.compile("\\\"" + Pattern.quote(key)+ "\\\"\\s*:\\s*(-?\\d+)");
		Matcher matcher = pattern.matcher(json);
		if (!matcher.find()) {
			throw new IllegalArgumentException("Missing JSON number: " + key);
		}
		return Long.parseLong(matcher.group(1));
	}

	private static String escape(String value) {
		StringBuilder result = new StringBuilder();

		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);

			switch (c) {
				case '"': result.append("\\\""); break;
				case '\\': result.append("\\\\"); break;
				case '\b': result.append("\\b"); break;
				case '\f': result.append("\\f"); break;
				case '\n': result.append("\\n"); break;
				case '\r': result.append("\\r"); break;
				case '\t': result.append("\\t"); break;

				default:
					if (c < 0x20) {
						result.append(String.format("\\u%04x", (int) c));
					} else {
						result.append(c);
					}
			}
		}

		return result.toString();
	}

	private static String unescape(String value) {
		StringBuilder result = new StringBuilder();
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);

			if (c != '\\') {
				result.append(c);
				continue;
			}

			if (++i >= value.length()) {
				throw new IllegalArgumentException("Invalid JSON escape");
			}

			char next = value.charAt(i);

			switch (next) {
				case '"': result.append('"'); break;
				case '\\': result.append('\\'); break;
				case '/': result.append('/'); break;
				case 'b': result.append('\b'); break;
				case 'f': result.append('\f'); break;
				case 'n': result.append('\n'); break;
				case 'r': result.append('\r'); break;
				case 't': result.append('\t'); break;

				case 'u':
					if (i + 4 >= value.length()) {
						throw new IllegalArgumentException("Invalid unicode escape");
					}
					result.append((char) Integer.parseInt(value.substring(i + 1, i + 5), 16));
					i += 4;
					break;

				default:
					throw new IllegalArgumentException(
							"Invalid JSON escape: " + next);
			}
		}

		return result.toString();
	 }
}

