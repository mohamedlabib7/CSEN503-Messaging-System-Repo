package messaging.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * TEXT protocol for the web client (phones and browsers).
 *
 * Fields are separated by "|". Usernames, message content and error
 * messages are Base64-encoded (UTF-8), so a "|", a new line, quotes or
 * Arabic text inside them can never break the format.
 *
 * Browser to server:
 *   CHAT|Base64(recipient)|Base64(content)      private message
 *   GCHAT|groupId|Base64(content)               group message
 *
 * Server to browser (one message per line):
 *   MSG|seq|id|timestamp|Base64(sender)|Base64(content)
 *   GMSG|seq|id|groupId|timestamp|Base64(sender)|Base64(content)
 *   OK                                          message accepted
 *   ERROR|Base64(message)                       request rejected
 */
public final class WebTextProtocol {

    private WebTextProtocol() {
    }

    // Encodes one private message for the browser.
    public static String encodeMessage(long seq, String id, long timestamp,
            String sender, String content) {
        return "MSG|" + seq + "|" + id + "|" + timestamp + "|"
                + encode(sender) + "|" + encode(content);
    }

    // Encodes one group message for the browser.
    public static String encodeGroupMessage(long seq, String id, int groupId,
            long timestamp, String sender, String content) {
        return "GMSG|" + seq + "|" + id + "|" + groupId + "|" + timestamp
                + "|" + encode(sender) + "|" + encode(content);
    }

    // Encodes an error reply.
    public static String encodeError(String message) {
        return "ERROR|" + encode(message);
    }

    // Reads "CHAT|Base64(recipient)|Base64(content)".
    // Returns the fields "to" and "content", or an empty map if invalid.
    public static Map<String, String> decodeDirectSend(String frame) {
        Map<String, String> fields = new HashMap<String, String>();
        String[] parts = frame.trim().split("\\|", -1);

        if (parts.length == 3 && parts[0].equals("CHAT")) {
            try {
                fields.put("to", decode(parts[1]));
                fields.put("content", decode(parts[2]));
            } catch (IllegalArgumentException e) {
                fields.clear();
            }
        }
        return fields;
    }

    // Reads "GCHAT|groupId|Base64(content)".
    // Returns the fields "id" and "content", or an empty map if invalid.
    public static Map<String, String> decodeGroupSend(String frame) {
        Map<String, String> fields = new HashMap<String, String>();
        String[] parts = frame.trim().split("\\|", -1);

        if (parts.length == 3 && parts[0].equals("GCHAT")) {
            try {
                fields.put("id", parts[1]);
                fields.put("content", decode(parts[2]));
            } catch (IllegalArgumentException e) {
                fields.clear();
            }
        }
        return fields;
    }

    private static String encode(String text) {
        return Base64.getEncoder().encodeToString(
                text.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        return new String(Base64.getDecoder().decode(value),
                StandardCharsets.UTF_8);
    }
}