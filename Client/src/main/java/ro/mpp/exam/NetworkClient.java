package ro.mpp.exam;

import java.io.*;
import java.net.Socket;
import java.util.function.Consumer;
import java.util.logging.Logger;

public class NetworkClient {
    private static final Logger LOGGER = Logger.getLogger(NetworkClient.class.getName());
    private final String host;
    private final int port;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private Consumer<String> onMessageReceived;

    public NetworkClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void setOnMessageReceived(Consumer<String> onMessageReceived) {
        this.onMessageReceived = onMessageReceived;
    }

    public void connect() {
        try {
            socket = new Socket(host, port);
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            LOGGER.info("Connected to server " + host + ":" + port);
            
            new Thread(this::listenForUpdates).start();
        } catch (IOException e) {
            LOGGER.severe("Connection failed: " + e.getMessage());
        }
    }

    private void listenForUpdates() {
        try {
            String message;
            while ((message = in.readLine()) != null) {
                if (onMessageReceived != null) {
                    onMessageReceived.accept(message);
                }
            }
        } catch (IOException e) {
            LOGGER.severe("Error reading from server: " + e.getMessage());
        }
    }

    public void sendMessage(String message) {
        if (out != null) {
            out.println(message);
        }
    }

    public void disconnect() {
        try {
            if (socket != null) socket.close();
        } catch (IOException e) {
            LOGGER.severe("Error disconnecting: " + e.getMessage());
        }
    }
}