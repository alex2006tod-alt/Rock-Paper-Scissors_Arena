package ro.mpp.exam;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

public class GameController {

    private static final String DEFAULT_TCP_HOST = "localhost";
    private static final int DEFAULT_TCP_PORT = 5000;
    private static final String DEFAULT_API_BASE_URL = "http://localhost:5294/api";

    @FXML private TextField usernameField;
    @FXML private Label statusLabel;
    @FXML private Label scoreLabel;
    @FXML private Button rockButton;
    @FXML private Button paperButton;
    @FXML private Button scissorsButton;
    @FXML private TextArea leaderboardArea;
    @FXML private TextArea statsArea;

    private NetworkClient networkClient;
    private int currentUserId = -1;
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final String baseUrl = System.getProperty("rps.api.baseUrl", DEFAULT_API_BASE_URL);

    public void initialize() {
        String host = System.getProperty("rps.tcp.host", DEFAULT_TCP_HOST);
        int port = Integer.getInteger("rps.tcp.port", DEFAULT_TCP_PORT);

        networkClient = new NetworkClient(host, port);
        networkClient.setOnMessageReceived(this::handleServerMessage);
        networkClient.setOnConnectionStatusChanged(status ->
                Platform.runLater(() -> {
                    statusLabel.setText(status);
                    setPlayButtonsDisabled(true);
                }));

        setPlayButtonsDisabled(true);
        if (networkClient.connect()) {
            statusLabel.setText("Connected. Please login.");
        }
    }

    public void shutdown() {
        if (networkClient != null) {
            networkClient.disconnect();
        }
    }

    private void handleServerMessage(String rawMessage) {
        ServerMessage message = ServerMessage.parse(rawMessage);
        Platform.runLater(() -> {
            switch (message) {
                case ServerMessage.LoggedIn loggedIn -> {
                    currentUserId = loggedIn.userId();
                    statusLabel.setText("Logged in (ID: " + currentUserId + ")");
                    scoreLabel.setText("Score: " + loggedIn.score() + " | Draws: " + loggedIn.drawCount());
                    setPlayButtonsDisabled(false);
                    refreshAllData();
                }
                case ServerMessage.MoveResult moveResult -> {
                    String status = "Server played: " + moveResult.serverMove()
                            + ". Result: " + moveResult.result();
                    if (moveResult.gameOver()) {
                        status += " (Game Over! New Game Started)";
                        refreshAllData();
                    }
                    statusLabel.setText(status);
                    scoreLabel.setText("Score: " + moveResult.score() + " | Draws: " + moveResult.drawCount());
                }
                case ServerMessage.UpdateLeaderboard ignored -> refreshLeaderboard();
                case ServerMessage.Error error -> statusLabel.setText("Error: " + error.message());
                case ServerMessage.Unknown unknown -> statusLabel.setText("Unexpected server response: " + unknown.rawLine());
            }
        });
    }

    @FXML
    private void onLogin() {
        String username = usernameField.getText() == null ? "" : usernameField.getText().trim();
        if (username.isEmpty() || username.chars().anyMatch(Character::isWhitespace)) {
            statusLabel.setText("Please enter a username without spaces.");
            return;
        }

        if (!networkClient.isConnected() && !networkClient.connect()) {
            return;
        }

        if (!networkClient.sendMessage("LOGIN " + username)) {
            statusLabel.setText("Failed to send login request.");
        }
    }

    @FXML private void onPlayRock() { sendMove("rock"); }
    @FXML private void onPlayPaper() { sendMove("paper"); }
    @FXML private void onPlayScissors() { sendMove("scissors"); }

    private void sendMove(String move) {
        if (currentUserId == -1) {
            statusLabel.setText("Please login first.");
            return;
        }
        if (!networkClient.sendMessage("MOVE " + move)) {
            statusLabel.setText("Not connected to server.");
            setPlayButtonsDisabled(true);
        }
    }

    @FXML
    private void refreshAllData() {
        refreshStats();
        refreshLeaderboard();
    }

    private void refreshStats() {
        if (currentUserId == -1) {
            return;
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/Statistics/" + currentUserId))
                .GET()
                .build();
        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    try {
                        ApiJsonParser.UserStatistics stats = ApiJsonParser.parseStatistics(response.body());
                        String formatted = ApiJsonParser.formatStatistics(stats);
                        Platform.runLater(() -> statsArea.setText(formatted));
                    } catch (Exception ex) {
                        Platform.runLater(() -> statsArea.setText("Failed to parse statistics."));
                    }
                })
                .exceptionally(ex -> {
                    Platform.runLater(() -> statsArea.setText("Unable to load statistics."));
                    return null;
                });
    }

    private void refreshLeaderboard() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/Leaderboard"))
                .GET()
                .build();
        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    try {
                        List<ApiJsonParser.LeaderboardEntry> entries = ApiJsonParser.parseLeaderboard(response.body());
                        String formatted = ApiJsonParser.formatLeaderboard(entries);
                        Platform.runLater(() -> leaderboardArea.setText(formatted));
                    } catch (Exception ex) {
                        Platform.runLater(() -> leaderboardArea.setText("Failed to parse leaderboard."));
                    }
                })
                .exceptionally(ex -> {
                    Platform.runLater(() -> leaderboardArea.setText("Unable to load leaderboard."));
                    return null;
                });
    }

    private void setPlayButtonsDisabled(boolean disabled) {
        if (rockButton != null) rockButton.setDisable(disabled);
        if (paperButton != null) paperButton.setDisable(disabled);
        if (scissorsButton != null) scissorsButton.setDisable(disabled);
    }
}
