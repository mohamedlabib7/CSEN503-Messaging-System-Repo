# Real-Time Client–Server Messaging System

**Course:** CSEN 503

**Report:** [Design and Performance Report (PDF)](CSEN503_Design_and_Performance_Report.pdf)

**Team members:**

- Mohamed Labib (64-2801)
- Youssef Beltagy (64-12228)
- Omar Mohamed (64-7954)
- Ali Saber (64-1747)

## 1. Project Overview

This project is a real-time messaging system that lets multiple users
communicate through a client–server architecture.

It supports both console and web (phone or laptop) clients, and provides
private messaging, group chat, user registration and login, saved messages,
and delivery of missed messages after a client reconnects.

## 2. Technologies Used

- **Programming language:** Java
- **Networking:** TCP sockets
- **Web server:** Java HTTP server
- **Web interface:** HTML, CSS, JavaScript
- **Database:** SQLite
- **Data formats:** custom TEXT protocol and JSON protocol
- **IDE:** Eclipse

## 3. Main Features

- User registration and login
- Private messaging between users
- Group creation, joining and messaging
- Multiple simultaneous clients
- Offline message storage and delivery after reconnection
- Two application-layer protocols (TEXT and JSON) on both the phones and the console
- Message acknowledgements using message IDs (console client)
- Persistent data storage using SQLite
- Password hashing using PBKDF2-HMAC-SHA256
- Mobile-friendly web interface
- Live server metrics

## 4. Application-Layer Protocols

The system supports two application-layer protocols, **TEXT** (custom) and
**JSON**. Both clients let the user choose one when logging in:

- **Console client:** one message per line over a TCP connection (port 5000).
- **Web client (phones):** the same formats inside HTTP requests and replies (port 8080).

A TEXT client and a JSON client can chat with each other.

| | TEXT | JSON |
|---|---|---|
| Format | Fields separated by `\|`, in a fixed order | Named fields |
| Special characters | Usernames and content are Base64-encoded | JSON escaping |
| Console message example | `MSG\|id\|timestamp\|Base64(sender)\|Base64(content)` | `{"type":"MESSAGE","id":"...","username":"...","content":"...","timestamp":...}` |
| Web send example | `CHAT\|Base64(to)\|Base64(content)` | Form fields `to` and `content` |
| Acknowledgement (console) | `ACK\|id` | `{"type":"ACK","id":"..."}` |

The full message types, field meanings and rules are in the
[Design and Performance Report](CSEN503_Design_and_Performance_Report.pdf).

## 5. Project Structure

```text
CSEN503-Messaging-System-Repo/
├── src/messaging/
│   ├── server/      TCP server and client connection handling
│   ├── client/      Console client and throughput test
│   ├── protocol/    JSON protocol (console) and TEXT protocol (web)
│   ├── model/       Message models and TEXT protocol encoding
│   ├── storage/     SQLite database operations
│   ├── web/         HTTP server and web interface
│   └── metrics/     Server metrics and monitoring
├── lib/             SQLite JDBC driver
├── CSEN503_Design_and_Performance_Report.pdf
├── README.md
└── .gitignore
```

Eclipse generates the `bin/` folder when it builds the project. The database
file `messaging.db` is created automatically on the first run. Both are excluded
from GitHub.

## 6. Requirements

- Java Development Kit (JDK) 8 or later
- Eclipse IDE
- SQLite JDBC driver (already included in `lib/`)

## 7. How to Run the Project

### Step 1: Import the project

1. On GitHub, click **Code → Download ZIP** and extract it (or clone the repository).
2. In Eclipse, choose **File → Import → General → Existing Projects into Workspace**.
3. Select the extracted folder and click **Finish**.

The SQLite driver in `lib/` is already on the build path.

### Step 2: Start the web server (phones and browsers)

1. Right-click `src/messaging/web/WebServer.java` and choose **Run As → Java Application**.
2. Find the laptop's IP address. On Windows, run `ipconfig` in Command Prompt and
   look for **IPv4 Address**.
3. Connect the phones to the same Wi-Fi or hotspot as the laptop.
4. Open the following address:
   - On the laptop: `http://localhost:8080`
   - On a phone: `http://<LAPTOP-IP>:8080`, for example `http://192.168.1.10:8080`
5. Create an account (password of at least 6 characters), choose the
   **Protocol** (JSON or TEXT), log in, and choose a user or group to chat with.

If a phone cannot connect, allow Java through the laptop's firewall (port 8080).

### Step 3: Start the TCP server and console clients

1. Run `src/messaging/server/Server.java` as a Java Application. It listens on
   port 5000.
2. Run `src/messaging/client/Client.java` once for each user, on the same laptop
   as the server.
3. Register or log in, then choose **TEXT** or **JSON**.

Console commands:

| Command | What it does |
|---|---|
| `/msg username message` | Send a private message |
| `/multiline username` | Write a multi-line private message (finish with `/end`) |
| `/create name` | Create a group |
| `/join id` | Join a group by its ID |
| `/groups` | List your groups |
| `/group id message` | Send a message to a group |
| `exit` | Disconnect |

### Step 4: Run the throughput test (optional)

With `Server` running, run `src/messaging/client/ThroughputTest.java` as a Java
Application. It sends 10 batches of 100 messages on TEXT, then on JSON, and prints
the messages per second for each batch.

### Step 5: View the server metrics

Each server prints its own metrics in its Eclipse console every 5 seconds:
active clients or sessions, total messages transmitted, and transmission rate.

## 8. Database

SQLite stores the user accounts, messages, acknowledgements, groups, group
members and web messages.

Passwords are stored as salted PBKDF2-HMAC-SHA256 hashes, never as plain text.

## 9. Performance Metrics

The project's performance was evaluated using:

- **Delivery latency:** time from the server assigning a message's timestamp to
  the recipient receiving it
- **Message throughput:** number of messages received per second (automated test)
- **Encoded message size:** number of bytes in the encoded application-layer message

The full results are in the
[Design and Performance Report](CSEN503_Design_and_Performance_Report.pdf).
