package messaging.web;

public class WebServer {

    static String quote(String value) {
        if (value == null) return "null";

        StringBuilder b = new StringBuilder("\"");

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            if (c == '\\' || c == '"') {
                b.append('\\').append(c);
            } else if (c == '\n') {
                b.append("\\n");
            } else if (c == '\r') {
                b.append("\\r");
            } else if (c == '\t') {
                b.append("\\t");
            } else if (c < 32) {
                b.append(String.format("\\u%04x", (int) c));
            } else {
                b.append(c);
            }
        }

        return b.append('"').toString();
    }

    static boolean isOnline(String username) {
        return false;
    }

}