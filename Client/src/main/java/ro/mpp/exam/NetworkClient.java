package ro.mpp.exam;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.logging.Logger;

public class NetworkClient {
    private static final Logger LOGGER = Logger.getLogger(NetworkClient.class.getName());
    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 3000;

    private final String host;
    private final int port;
    private final int connectTimeoutMs;
    private final Object sendLock = new Object();

    private volatile boolean connected;
    private volatile boolean intentionalDisconnect;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private Consumer<String> onMessageReceived;
    private Consumer<String> onConnectionStatusChanged;

    public NetworkClient(String host, int port) {
        this(host, port, DEFAULT_CONNECT_TIMEOUT_MS);
    }

    public NetworkClient(String host, int port, int connectTimeoutMs) {
        this.host = host;
        this.port = port;
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    public void setOnMessageReceived(Consumer<String> onMessageReceived) {
        this.onMessageReceived = onMessageReceived;
    }

    public void setOnConnectionStatusChanged(Consumer<String> onConnectionStatusChanged) {
        this.onConnectionStatusChanged = onConnectionStatusChanged;
    }

    public boolean connect() {
        if (isConnected()) {
            return true;
        }

        intentionalDisconnect = false;
        try {
            Socket newSocket = new Socket();
            newSocket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            socket = newSocket;
            out = new PrintWriter(newSocket.getOutputStream(), true, StandardCharsets.UTF_8);
            in = new BufferedReader(new InputStreamReader(newSocket.getInputStream(), StandardCharsets.UTF_8));
            connected = true;
            LOGGER.info("Connected to server " + host + ":" + port);

            Thread listenerThread = new Thread(this::listenForUpdates, "tcp-listener");
            listenerThread.setDaemon(true);
            listenerThread.start();
            return true;
        } catch (IOException | IllegalArgumentException e) {
            connected = false;
            LOGGER.severe("Connection failed: " + e.getMessage());
            notifyStatus("Unable to connect to server at " + host + ":" + port);
            return false;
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
            if (!intentionalDisconnect) {
                LOGGER.severe("Error reading from server: " + e.getMessage());
            }
        } finally {
            connected = false;
            if (!intentionalDisconnect) {
                notifyStatus("Disconnected from server at " + host + ":" + port + ".");
            }
        }
    }

    public boolean sendMessage(String message) {
        synchronized (sendLock) {
            if (!isConnected() || out == null) {
                return false;
            }
            out.println(message);
            return !out.checkError();
        }
    }

    public void disconnect() {
        intentionalDisconnect = true;
        if (isConnected()) {
            sendMessage("QUIT");
        }
        connected = false;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            LOGGER.severe("Error disconnecting: " + e.getMessage());
        }
    }

    private void notifyStatus(String status) {
        if (onConnectionStatusChanged != null) {
            onConnectionStatusChanged.accept(status);
        }
    }
}
