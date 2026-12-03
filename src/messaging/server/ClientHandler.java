
package messaging.server;

import java.io.IOException;
import java.net.Socket;

public class ClientHandler implements Runnable {

    private Socket clientSocket;

    public ClientHandler(Socket clientSocket) {
        this.clientSocket = clientSocket;
    }

    public void run() {

        System.out.println("Client handler started for: "
                + clientSocket.getInetAddress().getHostAddress());

        try {
            clientSocket.close();

        } catch (IOException e) {
            System.out.println("Error closing client connection.");
        }

        System.out.println("Client handler finished.");
    }
}
