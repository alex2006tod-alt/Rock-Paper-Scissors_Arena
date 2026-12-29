package ro.mpp.exam;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextArea;
import javafx.scene.control.Button;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class GameController {

    @FXML private TextField usernameField;
    @FXML private Label statusLabel;
    @FXML private Label scoreLabel;
    @FXML private TextArea leaderboardArea;
    @FXML private TextArea statsArea;

    private NetworkClient networkClient;
    private int currentUserId = -1;
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final String baseUrl = "http://localhost:5294/api";

    public void initialize() {
        networkClient = new NetworkClient("localhost", 5000);
        networkClient.setOnMessageReceived(this::handleServerMessage);
        networkClient.connect();
    }

    private void handleServerMessage(String message) {
        Platform.runLater(() -> {
            String[] parts = message.split(" ");
            String command = parts[0];

            if (command.equals("LOGGEDIN")) {
                currentUserId = Integer.parseInt(parts[1]);
                statusLabel.setText("Logged in as ID: " + currentUserId);
                scoreLabel.setText("Score: " + parts[2] + " | Draws: " + parts[3]);
                refreshAllData();
            } else if (command.equals("RESULT")) {
                statusLabel.setText("Server played: " + parts[1] + ". Result: " + parts[2]);
                scoreLabel.setText("Score: " + parts[3] + " | Draws: " + parts[4]);
                if (parts[5].equals("true")) {
                    statusLabel.setText(statusLabel.getText() + " (Game Over! New Game Started)");
                    refreshAllData();
                }
            } else if (command.equals("UPDATE_LEADERBOARD")) {
                refreshLeaderboard();
            }
        });
    }

    @FXML
    private void onLogin() {
        String username = usernameField.getText();
        if (!username.isEmpty()) {
            networkClient.sendMessage("LOGIN " + username);
        }
    }

    @FXML private void onPlayRock() { networkClient.sendMessage("MOVE rock"); }
    @FXML private void onPlayPaper() { networkClient.sendMessage("MOVE paper"); }
    @FXML private void onPlayScissors() { networkClient.sendMessage("MOVE scissors"); }

    @FXML
    private void refreshAllData() {
        refreshStats();
        refreshLeaderboard();
    }

    private void refreshStats() {
        if (currentUserId == -1) return;
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/Statistics/" + currentUserId))
                .GET()
                .build();
        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> Platform.runLater(() -> {
                    String body = response.body()
                            .replace("{", "")
                            .replace("}", "")
                            .replace("\"", "")
                            .replace(",", "\n");
                    statsArea.setText(body);
                }));
    }

    private void refreshLeaderboard() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/Leaderboard"))
                .GET()
                .build();
        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> Platform.runLater(() -> {
                    String body = response.body();
                    // Basic formatting to put each user on a new line
                    String formatted = body.replace("[", "").replace("]", "")
                            .replace("},{", "\n---\n")
                            .replace("{", "")
                            .replace("}", "")
                            .replace("\"", "")
                            .replace(",", "\n");
                    leaderboardArea.setText(formatted);
                }));
    }
}