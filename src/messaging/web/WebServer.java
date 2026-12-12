package messaging.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import messaging.metrics.ServerMetrics;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import messaging.model.GroupMessage;
import messaging.protocol.WebTextProtocol;
import messaging.storage.DatabaseManager;
import messaging.storage.GroupStorage;
import messaging.storage.UserStorage;
import messaging.server.Server;

public class WebServer {

    private static final int PORT =
            Integer.getInteger("web.port", 8080);

    private static final Map<String, String> SESSIONS =
            new ConcurrentHashMap<String, String>();

    // Last time each logged-in browser contacted the server.
    // The page contacts the server about every 0.7 seconds, so a browser
    // that has been silent for 4 seconds is treated as disconnected.
    private static final Map<String, Long> LAST_SEEN =
            new ConcurrentHashMap<String, Long>();

    private static final long ACTIVE_TIMEOUT_MS = 4000;
    public static void main(String[] args) {

        try {
            DatabaseManager.initialize();
            WebChatStorage.initialize();

            // Start the metrics monitor for the web server.
            ServerMetrics.startMonitoring();

            HttpServer server = HttpServer.create(
                    new InetSocketAddress("0.0.0.0", PORT), 0);

            server.setExecutor(Executors.newCachedThreadPool());
            server.createContext("/", WebServer::handle);
            server.start();

            startActivityMonitor();
            System.out.println("Web server started on port " + PORT);
            System.out.println("Open http://localhost:8080");

        } catch (Exception e) {
            System.out.println("Web server error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Updates the active web-session count once per second.
    private static void startActivityMonitor() {
        ScheduledExecutorService monitor =
                Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread thread = new Thread(r, "web-activity-monitor");
                    thread.setDaemon(true);
                    return thread;
                });

        monitor.scheduleAtFixedRate(() -> {
            long now = System.currentTimeMillis();
            int active = 0;

            for (Long lastSeen : LAST_SEEN.values()) {
                if (now - lastSeen <= ACTIVE_TIMEOUT_MS) {
                    active++;
                }
            }

            ServerMetrics.setActiveWebSessions(active);
        }, 1, 1, TimeUnit.SECONDS);
    }

    private static void handle(HttpExchange ex) throws IOException {

        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();

        // The page chooses the chat protocol for messages:
        // JSON (default) or TEXT (add ?format=text to the request).
        boolean textMode = "text".equals(query(ex).get("format"));
        try {

            if ("/".equals(path) && "GET".equals(method)) {
                serveHome(ex);

            } else if ("/register".equals(path) && "POST".equals(method)) {
                register(ex);

            } else if ("/login".equals(path) && "POST".equals(method)) {
                login(ex);

            } else if ("/logout".equals(path) && "POST".equals(method)) {
                logout(ex);

            } else if ("/api/me".equals(path)) {
                requireMethod(method, "GET");
                String user = authenticatedUser(ex);
                sendJson(ex, 200,
                        "{\"username\":" + quote(user) + "}");

            } else if ("/api/users".equals(path)) {
                requireMethod(method, "GET");
                String user = authenticatedUser(ex);
                sendJson(ex, 200, WebChatStorage.usersJson(user));

            } else if ("/api/groups".equals(path)) {
                requireMethod(method, "GET");
                String user = authenticatedUser(ex);
                sendJson(ex, 200, WebChatStorage.groupsJson(user));

            } else if ("/api/groups/create".equals(path)) {
                requireMethod(method, "POST");
                String user = authenticatedUser(ex);
                Map<String, String> form = readForm(ex);
                String name = form.get("name");

                if (name == null || name.trim().isEmpty()) {
                    sendJson(ex, 400, error("Enter a group name."));
                } else {
                    int id = GroupStorage.createGroup(
                            name.trim(), user);

                    if (id < 0) {
                        sendJson(ex, 400,
                                error("Could not create group."));
                    } else {
                        sendJson(ex, 200,
                                "{\"id\":" + id +
                                ",\"name\":" +
                                quote(name.trim()) + "}");
                    }
                }

            } else if ("/api/groups/join".equals(path)) {
                requireMethod(method, "POST");
                String user = authenticatedUser(ex);
                Map<String, String> form = readForm(ex);
                int id = parseInt(form.get("id"));

                if (id < 1 ||
                        !GroupStorage.addMember(id, user)) {
                    sendJson(ex, 400,
                            error("Could not join group. Check the ID."));
                } else {
                    sendJson(ex, 200, "{\"success\":true}");
                }

            } else if ("/api/direct/history".equals(path)) {
                requireMethod(method, "GET");

                String user = authenticatedUser(ex);
                Map<String, String> q = query(ex);
                String other = q.get("user");
                long after = parseLong(q.get("after"));

                if (other == null ||
                        !UserStorage.userExists(other)) {
                    sendError(ex, 400, "Choose a valid user.", textMode);
                } else {
                    if (textMode) {
                        sendText(ex, 200,
                                WebChatStorage.directMessagesText(
                                        user, other, after));
                    } else {
                        sendJson(ex, 200,
                                WebChatStorage.directMessagesJson(
                                        user, other, after));
                    }
                }

            } else if ("/api/direct/send".equals(path)) {
                requireMethod(method, "POST");
                String user = authenticatedUser(ex);
                // TEXT: "CHAT|Base64(to)|Base64(content)", JSON: form fields.
                Map<String, String> form = textMode
                        ? WebTextProtocol.decodeDirectSend(readBody(ex))
                        : readForm(ex);
                String to = form.get("to");
                String content = form.get("content");

                if (to == null ||
                        !UserStorage.userExists(to) ||
                        user.equals(to)) {
                    sendError(ex, 400, "Choose a valid recipient.", textMode);

                } else if (content == null ||
                        content.trim().isEmpty()) {
                    sendError(ex, 400, "Message cannot be empty.", textMode);

                } else {
                    WebChatStorage.saveDirectMessage(
                            user, to, content);

                    ServerMetrics.recordTransmitted(1);

                    sendSuccess(ex, textMode);
                }

            } else if ("/api/group/history".equals(path)) {
                requireMethod(method, "GET");
                String user = authenticatedUser(ex);
                Map<String, String> q = query(ex);
                int id = parseInt(q.get("id"));
                long after = parseLong(q.get("after"));

                if (!GroupStorage.isMember(id, user)) {
                    sendError(ex, 403, "You are not a member of this group.", textMode);
                } else {
                    if (textMode) {
                        sendText(ex, 200,
                                WebChatStorage.groupMessagesText(
                                        id, user, after));
                    } else {
                        sendJson(ex, 200,
                                WebChatStorage.groupMessagesJson(
                                        id, user, after));
                    }
                }

            } else if ("/api/group/send".equals(path)) {
                requireMethod(method, "POST");
                String user = authenticatedUser(ex);
                // TEXT: "GCHAT|groupId|Base64(content)", JSON: form fields.
                Map<String, String> form = textMode
                        ? WebTextProtocol.decodeGroupSend(readBody(ex))
                        : readForm(ex);
                int id = parseInt(form.get("id"));
                String content = form.get("content");

                if (!GroupStorage.isMember(id, user)) {
                    sendError(ex, 403, "You are not a member of this group.", textMode);

                } else if (content == null ||
                        content.trim().isEmpty()) {
                    sendError(ex, 400, "Message cannot be empty.", textMode);

                } else {
                    GroupMessage message =
                            new GroupMessage(
                                    id, user, content);

                    if (!GroupStorage.saveGroupMessage(message)) {
                        sendError(ex, 500, "Could not save group message.", textMode);
                    } else {

                        Server.broadcastGroup(message);

                        ServerMetrics.recordTransmitted(1);

                        sendSuccess(ex, textMode);
                    }
                }

            } else {
                sendJson(ex, 404, error("Not found."));
            }

        } catch (UnauthorizedException e) {
            sendJson(ex, 401, error("Please log in again."));

        } catch (MethodException e) {
            sendJson(ex, 405, error("Method not allowed."));

        } catch (Exception e) {
            e.printStackTrace();
            sendJson(ex, 500, error("Server error."));

        } finally {
            ex.close();
        }
    }

    private static void serveHome(HttpExchange ex)
            throws IOException {

        InputStream in =
                WebServer.class.getResourceAsStream("index.html");

        if (in == null) {
            sendText(ex, 500,
                    "index.html is missing from messaging/web.");
            return;
        }

        ByteArrayOutputStream out =
                new ByteArrayOutputStream();

        byte[] buffer = new byte[4096];
        int n;

        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }

        in.close();

        byte[] body = out.toByteArray();

        ex.getResponseHeaders().set(
                "Content-Type", "text/html; charset=UTF-8");

        ex.getResponseHeaders().set("Cache-Control", "no-store");

        ex.sendResponseHeaders(200, body.length);

        OutputStream response = ex.getResponseBody();
        response.write(body);
    }

    private static void register(HttpExchange ex)
            throws IOException {

        Map<String, String> form = readForm(ex);
        String username = form.get("username");
        String password = form.get("password");

        if (username == null ||
                password == null ||
                username.trim().isEmpty()) {

            sendJson(ex, 400,
                    error("Enter a username and password."));

        } else if (password.length() < 6) {

            sendJson(ex, 400,
                    error("Password must contain at least 6 characters."));

        } else if (UserStorage.register(
                username.trim(), password)) {

            sendJson(ex, 200,
                    "{\"success\":true," +
                    "\"message\":\"Account created. You can now log in.\"}");

        } else {
            sendJson(ex, 409,
                    error("Username already exists or registration failed."));
        }
    }

    private static void login(HttpExchange ex)
            throws IOException {

        Map<String, String> form = readForm(ex);
        String username = form.get("username");
        String password = form.get("password");

        if (username == null ||
                password == null ||
                !UserStorage.login(username.trim(), password)) {

            sendJson(ex, 401,
                    error("Incorrect username or password."));
            return;
        }

        String token = UUID.randomUUID().toString();

        SESSIONS.put(token, username.trim());
        LAST_SEEN.put(token, System.currentTimeMillis());
        ex.getResponseHeaders().add(
                "Set-Cookie",
                "CHAT_SESSION=" + token +
                "; Path=/; HttpOnly; SameSite=Strict");

        sendJson(ex, 200,
                "{\"success\":true,\"username\":" +
                quote(username.trim()) + "}");
    }

    private static void logout(HttpExchange ex)
            throws IOException {

        String token = cookie(ex, "CHAT_SESSION");

        if (token != null) {
            SESSIONS.remove(token);
            LAST_SEEN.remove(token);
        }
        ex.getResponseHeaders().add(
                "Set-Cookie",
                "CHAT_SESSION=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict");

        sendJson(ex, 200, "{\"success\":true}");
    }

    // A user is online if any of their browsers contacted the server recently.
    static boolean isOnline(String username) {
        long now = System.currentTimeMillis();

        for (Map.Entry<String, String> session : SESSIONS.entrySet()) {
            Long lastSeen = LAST_SEEN.get(session.getKey());

            if (username.equals(session.getValue())
                    && lastSeen != null
                    && now - lastSeen <= ACTIVE_TIMEOUT_MS) {
                return true;
            }
        }
        return false;
    }

    private static String authenticatedUser(HttpExchange ex)
            throws UnauthorizedException {

        String token = cookie(ex, "CHAT_SESSION");

        String username =
                token == null ? null : SESSIONS.get(token);

        if (username == null) {
            throw new UnauthorizedException();
        }
        LAST_SEEN.put(token, System.currentTimeMillis());
        return username;
    }

    private static String cookie(
            HttpExchange ex, String name) {

        String header =
                ex.getRequestHeaders().getFirst("Cookie");

        if (header == null) return null;

        String[] parts = header.split(";");

        for (String part : parts) {
            String[] pair =
                    part.trim().split("=", 2);

            if (pair.length == 2 &&
                    name.equals(pair[0])) {
                return pair[1];
            }
        }

        return null;
    }

    private static Map<String, String> readForm(
            HttpExchange ex) throws IOException {
        return parsePairs(readBody(ex));
    }

    // Reads the whole request body as UTF-8 text.
    private static String readBody(
            HttpExchange ex) throws IOException {
        ByteArrayOutputStream out =
                new ByteArrayOutputStream();

        InputStream in = ex.getRequestBody();

        byte[] buffer = new byte[2048];
        int n;

        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }

        return new String(out.toByteArray(),
                StandardCharsets.UTF_8);
    }

    private static Map<String, String> query(
            HttpExchange ex) throws IOException {

        String raw =
                ex.getRequestURI().getRawQuery();

        return parsePairs(raw == null ? "" : raw);
    }

    private static Map<String, String> parsePairs(
            String raw) throws IOException {

        Map<String, String> values =
                new HashMap<String, String>();

        if (raw.isEmpty()) return values;

        String[] pairs = raw.split("&");

        for (String pair : pairs) {
            String[] kv = pair.split("=", 2);

            String key =
                    URLDecoder.decode(kv[0], "UTF-8");

            String value = kv.length > 1
                    ? URLDecoder.decode(kv[1], "UTF-8")
                    : "";

            values.put(key, value);
        }

        return values;
    }

    private static void requireMethod(
            String actual, String expected)
            throws MethodException {

        if (!expected.equalsIgnoreCase(actual)) {
            throw new MethodException();
        }
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return -1;
        }
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return 0L;
        }
    }

    // Success reply: "OK" in TEXT, {"success":true} in JSON.
    private static void sendSuccess(
            HttpExchange ex, boolean textMode) throws IOException {
        if (textMode) {
            sendText(ex, 200, "OK");
        } else {
            sendJson(ex, 200, "{\"success\":true}");
        }
    }

    // Error reply: "ERROR|Base64(message)" in TEXT, {"error":"..."} in JSON.
    private static void sendError(HttpExchange ex, int status,
            String message, boolean textMode) throws IOException {
        if (textMode) {
            sendText(ex, status, WebTextProtocol.encodeError(message));
        } else {
            sendJson(ex, status, error(message));
        }
    }

    private static String error(String message) {
        return "{\"error\":" + quote(message) + "}";
    }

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

    private static void sendJson(
            HttpExchange ex, int status, String body)
            throws IOException {

        sendText(ex, status, body,
                "application/json; charset=UTF-8");
    }

    private static void sendText(
            HttpExchange ex, int status, String body)
            throws IOException {

        sendText(ex, status, body,
                "text/plain; charset=UTF-8");
    }

    private static void sendText(
            HttpExchange ex,
            int status,
            String body,
            String type) throws IOException {

        byte[] bytes =
                body.getBytes(StandardCharsets.UTF_8);

        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");

        ex.sendResponseHeaders(status, bytes.length);

        ex.getResponseBody().write(bytes);
    }

    private static class UnauthorizedException
            extends Exception {

        private static final long serialVersionUID = 1L;
    }

    private static class MethodException
            extends Exception {

        private static final long serialVersionUID = 1L;
    }
}