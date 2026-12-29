package ro.mpp.exam;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

public class GameController {

    private static final List<String> STATUS_STYLE_CLASSES =
            List.of("result-win", "result-draw", "result-lose", "result-error", "result-info");
    private static final List<String> BADGE_STYLE_CLASSES =
            List.of("badge-connected", "badge-disconnected", "badge-connecting");

    @FXML private Label connectionBadge;
    @FXML private TextField hostField;
    @FXML private TextField portField;
    @FXML private TextField apiUrlField;
    @FXML private Button connectButton;

    @FXML private HBox alertBanner;
    @FXML private Label alertLabel;

    @FXML private TextField usernameField;
    @FXML private Button loginButton;
    @FXML private Button rockButton;
    @FXML private Button paperButton;
    @FXML private Button scissorsButton;
    @FXML private Label statusLabel;

    @FXML private Label currentScoreLabel;
    @FXML private Label currentDrawsLabel;
    @FXML private Label gamesPlayedLabel;
    @FXML private Label highestScoreLabel;

    @FXML private TableView<LeaderboardRow> leaderboardTable;
    @FXML private TableColumn<LeaderboardRow, Integer> rankColumn;
    @FXML private TableColumn<LeaderboardRow, String> playerColumn;
    @FXML private TableColumn<LeaderboardRow, Integer> bestScoreColumn;
    @FXML private TableColumn<LeaderboardRow, Integer> drawsColumn;
    @FXML private TableColumn<LeaderboardRow, String> dateColumn;

    @FXML private ListView<String> roundHistoryList;

    private final ObservableList<LeaderboardRow> leaderboardRows = FXCollections.observableArrayList();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final AtomicLong connectionEpoch = new AtomicLong(0);
    private final Deque<String> pendingMoves = new ArrayDeque<>();

    private ClientConfig currentConfig = new ClientConfig(
            ClientConfig.DEFAULT_TCP_HOST,
            ClientConfig.DEFAULT_TCP_PORT,
            ClientConfig.DEFAULT_API_BASE_URL);
    private NetworkClient networkClient;
    private int currentUserId = -1;
    private String currentUsername = "";
    private int roundCounter = 0;

    @FXML
    public void initialize() {
        rankColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().rank()));
        playerColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().username()));
        bestScoreColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().finalScore()));
        drawsColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().drawCount()));
        dateColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().formattedDate()));

        leaderboardTable.setItems(leaderboardRows);
        leaderboardTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        leaderboardTable.setPlaceholder(new Label("No completed games yet."));

        roundHistoryList.setPlaceholder(new Label("Play a round to see your match history."));

        setPlayButtonsDisabled(true);
        updateConnectionBadge("Disconnected", "badge-disconnected");
    }

    public void applyConfigAndConnect(ClientConfig config) {
        this.currentConfig = config == null ? ClientConfig.load(List.of()) : config;
        hostField.setText(currentConfig.tcpHost());
        portField.setText(String.valueOf(currentConfig.tcpPort()));
        apiUrlField.setText(currentConfig.apiBaseUrl());
        connectToServer(currentConfig, false, null);
    }

    public void shutdown() {
        connectionEpoch.incrementAndGet();
        if (networkClient != null) {
            networkClient.disconnect();
        }
    }

    @FXML
    private void onConnectClicked() {
        ClientConfig requested = readConfigFromFields(true);
        if (requested == null) {
            return;
        }
        connectToServer(requested, true, null);
    }

    @FXML
    private void onLogin() {
        String username = usernameField.getText() == null ? "" : usernameField.getText().trim();
        if (username.isEmpty() || username.chars().anyMatch(Character::isWhitespace)) {
            setStatus("Please enter a username without spaces.", "result-error");
            return;
        }

        currentUsername = username;

        if (networkClient != null && networkClient.isConnected()) {
            sendLoginRequest(username);
            return;
        }

        ClientConfig requested = readConfigFromFields(true);
        if (requested == null) {
            return;
        }

        connectToServer(requested, true, () -> sendLoginRequest(username));
    }

    private void sendLoginRequest(String username) {
        if (networkClient == null || !networkClient.sendMessage("LOGIN " + username)) {
            String message = "Failed to send login request. Server is not reachable.";
            setStatus(message, "result-error");
            showAlertBanner(message);
            showWarningDialog("Login Failed", message);
        }
    }

    private ClientConfig readConfigFromFields(boolean showDialogOnError) {
        String host = hostField.getText() == null ? "" : hostField.getText().trim();
        if (host.isEmpty()) {
            String message = "TCP host cannot be empty.";
            setStatus(message, "result-error");
            showAlertBanner(message);
            if (showDialogOnError) {
                showWarningDialog("Invalid Connection Settings", message);
            }
            return null;
        }

        String portText = portField.getText() == null ? "" : portField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portText);
            if (!ClientConfig.isValidPort(port)) {
                throw new NumberFormatException("Out of range");
            }
        } catch (NumberFormatException ex) {
            String message = "Port must be a number between 1 and 65535.";
            setStatus(message, "result-error");
            showAlertBanner(message);
            if (showDialogOnError) {
                showWarningDialog("Invalid Connection Settings", message);
            }
            return null;
        }

        String apiUrl = apiUrlField.getText() == null ? "" : apiUrlField.getText().trim();
        try {
            URI uri = URI.create(apiUrl);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null) {
                throw new IllegalArgumentException("Invalid scheme or host");
            }
        } catch (IllegalArgumentException ex) {
            String message = "API URL must be a valid http:// or https:// address.";
            setStatus(message, "result-error");
            showAlertBanner(message);
            if (showDialogOnError) {
                showWarningDialog("Invalid Connection Settings", message);
            }
            return null;
        }

        return new ClientConfig(host, port, apiUrl);
    }

    private void connectToServer(ClientConfig targetConfig, boolean userInitiated, Runnable onConnectedAction) {
        long epoch = connectionEpoch.incrementAndGet();
        currentConfig = targetConfig;
        currentUserId = -1;
        pendingMoves.clear();
        setPlayButtonsDisabled(true);
        resetSessionStatCards();

        NetworkClient previousClient = networkClient;
        networkClient = null;
        if (previousClient != null) {
            previousClient.disconnect();
        }

        hideAlertBanner();
        updateConnectionBadge("Connecting...", "badge-connecting");
        setStatus("Connecting to " + targetConfig.tcpHost() + ":" + targetConfig.tcpPort() + "...", "result-info");
        connectButton.setDisable(true);
        loginButton.setDisable(true);

        NetworkClient candidate = new NetworkClient(targetConfig.tcpHost(), targetConfig.tcpPort());
        candidate.setOnMessageReceived(raw -> {
            if (connectionEpoch.get() == epoch) {
                handleServerMessage(raw);
            }
        });
        candidate.setOnConnectionStatusChanged(status -> {
            if (connectionEpoch.get() == epoch && status != null && !status.startsWith("Unable to connect")) {
                Platform.runLater(() -> {
                    if (connectionEpoch.get() == epoch) {
                        handleUnexpectedDisconnect(status);
                    }
                });
            }
        });

        CompletableFuture.supplyAsync(candidate::connect).thenAccept(connected ->
                Platform.runLater(() -> {
                    if (connectionEpoch.get() != epoch) {
                        candidate.disconnect();
                        return;
                    }

                    connectButton.setDisable(false);
                    loginButton.setDisable(false);

                    if (connected) {
                        networkClient = candidate;
                        connectButton.setText("Reconnect");
                        updateConnectionBadge("Connected", "badge-connected");
                        hideAlertBanner();
                        setStatus("Connected to " + targetConfig.tcpHost() + ":" + targetConfig.tcpPort()
                                + ". Please login to play.", "result-info");
                        refreshLeaderboard();
                        if (onConnectedAction != null) {
                            onConnectedAction.run();
                        }
                    } else {
                        String message = "Unable to connect to server at "
                                + targetConfig.tcpHost() + ":" + targetConfig.tcpPort()
                                + ". Check that the server is running and try again.";
                        connectButton.setText("Reconnect");
                        updateConnectionBadge("Disconnected", "badge-disconnected");
                        setStatus(message, "result-error");
                        showAlertBanner(message);
                        if (userInitiated) {
                            showWarningDialog("Connection Failed", message);
                        }
                    }
                }));
    }

    private void handleUnexpectedDisconnect(String status) {
        currentUserId = -1;
        pendingMoves.clear();
        setPlayButtonsDisabled(true);
        connectButton.setText("Reconnect");
        updateConnectionBadge("Disconnected", "badge-disconnected");
        String message = status + " Click Reconnect to restore the session.";
        setStatus(message, "result-error");
        showAlertBanner(message);
    }

    private void handleServerMessage(String rawMessage) {
        ServerMessage message = ServerMessage.parse(rawMessage);
        Platform.runLater(() -> {
            switch (message) {
                case ServerMessage.LoggedIn loggedIn -> {
                    currentUserId = loggedIn.userId();
                    pendingMoves.clear();
                    roundCounter = 0;
                    roundHistoryList.getItems().clear();
                    currentScoreLabel.setText(String.valueOf(loggedIn.score()));
                    currentDrawsLabel.setText(String.valueOf(loggedIn.drawCount()));
                    String displayName = currentUsername.isEmpty() ? "Player" : currentUsername;
                    setStatus("Logged in as " + displayName + " (ID: " + currentUserId
                            + "). Choose Rock, Paper, or Scissors!", "result-info");
                    setPlayButtonsDisabled(false);
                    refreshAllData();
                }
                case ServerMessage.MoveResult moveResult -> {
                    String playerMove = pendingMoves.isEmpty() ? "?" : pendingMoves.poll();
                    roundCounter++;
                    roundHistoryList.getItems().add(0, formatRoundHistoryEntry(roundCounter, playerMove, moveResult));

                    currentScoreLabel.setText(String.valueOf(moveResult.score()));
                    currentDrawsLabel.setText(String.valueOf(moveResult.drawCount()));

                    String normalizedResult = moveResult.result() == null
                            ? ""
                            : moveResult.result().trim().toLowerCase(Locale.ROOT);
                    String statusText = "You played " + capitalize(playerMove)
                            + " vs Server " + capitalize(moveResult.serverMove())
                            + " — " + normalizedResult.toUpperCase(Locale.ROOT);
                    if (moveResult.gameOver()) {
                        statusText += " (Game Over! New game started)";
                        refreshAllData();
                    }

                    String styleClass = switch (normalizedResult) {
                        case "win" -> "result-win";
                        case "draw" -> "result-draw";
                        case "lose" -> "result-lose";
                        default -> "result-info";
                    };
                    setStatus(statusText, styleClass);
                }
                case ServerMessage.UpdateLeaderboard ignored -> refreshLeaderboard();
                case ServerMessage.Error error -> {
                    if (!pendingMoves.isEmpty()) {
                        pendingMoves.poll();
                    }
                    setStatus("Error: " + error.message(), "result-error");
                }
                case ServerMessage.Unknown unknown ->
                        setStatus("Unexpected server response: " + unknown.rawLine(), "result-error");
            }
        });
    }

    @FXML private void onPlayRock() { sendMove("rock"); }
    @FXML private void onPlayPaper() { sendMove("paper"); }
    @FXML private void onPlayScissors() { sendMove("scissors"); }

    private void sendMove(String move) {
        if (currentUserId == -1) {
            setStatus("Please login first.", "result-error");
            return;
        }
        if (networkClient == null || !networkClient.isConnected()) {
            setPlayButtonsDisabled(true);
            String message = "Not connected to server. Please reconnect.";
            setStatus(message, "result-error");
            showAlertBanner(message);
            return;
        }

        pendingMoves.addLast(move);
        if (!networkClient.sendMessage("MOVE " + move)) {
            pendingMoves.pollLast();
            setPlayButtonsDisabled(true);
            String message = "Failed to send move. Connection lost.";
            setStatus(message, "result-error");
            showAlertBanner(message);
        }
    }

    @FXML
    private void onClearHistory() {
        roundHistoryList.getItems().clear();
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
        String url = currentConfig.apiBaseUrl() + "/Statistics/" + currentUserId;
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
        } catch (IllegalArgumentException ex) {
            gamesPlayedLabel.setText("—");
            highestScoreLabel.setText("—");
            return;
        }

        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        Platform.runLater(() -> {
                            gamesPlayedLabel.setText("—");
                            highestScoreLabel.setText("—");
                        });
                        return;
                    }
                    try {
                        ApiJsonParser.UserStatistics stats = ApiJsonParser.parseStatistics(response.body());
                        Platform.runLater(() -> {
                            gamesPlayedLabel.setText(String.valueOf(stats.totalGamesPlayed()));
                            highestScoreLabel.setText(String.valueOf(stats.highestScore()));
                        });
                    } catch (Exception ex) {
                        Platform.runLater(() -> {
                            gamesPlayedLabel.setText("—");
                            highestScoreLabel.setText("—");
                        });
                    }
                })
                .exceptionally(ex -> {
                    Platform.runLater(() -> {
                        gamesPlayedLabel.setText("—");
                        highestScoreLabel.setText("—");
                    });
                    return null;
                });
    }

    private void refreshLeaderboard() {
        String url = currentConfig.apiBaseUrl() + "/Leaderboard";
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
        } catch (IllegalArgumentException ex) {
            leaderboardTable.setPlaceholder(new Label("Invalid API URL configured."));
            return;
        }

        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        Platform.runLater(() -> leaderboardTable.setPlaceholder(
                                new Label("Unable to load leaderboard (HTTP " + response.statusCode() + ").")));
                        return;
                    }
                    try {
                        List<ApiJsonParser.LeaderboardEntry> entries = ApiJsonParser.parseLeaderboard(response.body());
                        List<LeaderboardRow> rows = ApiJsonParser.toLeaderboardRows(entries);
                        Platform.runLater(() -> {
                            leaderboardRows.setAll(rows);
                            if (rows.isEmpty()) {
                                leaderboardTable.setPlaceholder(new Label("No completed games yet."));
                            }
                            leaderboardTable.sort();
                        });
                    } catch (Exception ex) {
                        Platform.runLater(() -> leaderboardTable.setPlaceholder(
                                new Label("Failed to parse leaderboard data.")));
                    }
                })
                .exceptionally(ex -> {
                    Platform.runLater(() -> leaderboardTable.setPlaceholder(
                            new Label("Unable to reach API at " + currentConfig.apiBaseUrl())));
                    return null;
                });
    }

    static String formatRoundHistoryEntry(int roundNumber, String playerMove, ServerMessage.MoveResult moveResult) {
        String resultLabel = moveResult.result() == null
                ? "UNKNOWN"
                : moveResult.result().trim().toUpperCase(Locale.ROOT);
        String entry = "#" + roundNumber
                + "  You: " + capitalize(playerMove)
                + "  vs  Server: " + capitalize(moveResult.serverMove())
                + "  →  " + resultLabel
                + " (Score: " + moveResult.score() + ", Draws: " + moveResult.drawCount() + ")";
        if (moveResult.gameOver()) {
            entry += "  [Game Over]";
        }
        return entry;
    }

    private static String capitalize(String value) {
        if (value == null || value.isBlank()) {
            return "?";
        }
        String trimmed = value.trim();
        return trimmed.substring(0, 1).toUpperCase(Locale.ROOT)
                + trimmed.substring(1).toLowerCase(Locale.ROOT);
    }

    private void resetSessionStatCards() {
        if (currentScoreLabel != null) currentScoreLabel.setText("0");
        if (currentDrawsLabel != null) currentDrawsLabel.setText("0");
        if (gamesPlayedLabel != null) gamesPlayedLabel.setText("—");
        if (highestScoreLabel != null) highestScoreLabel.setText("—");
    }

    private void setStatus(String text, String styleClass) {
        statusLabel.setText(text);
        statusLabel.getStyleClass().removeAll(STATUS_STYLE_CLASSES);
        if (styleClass != null && !styleClass.isBlank()) {
            statusLabel.getStyleClass().add(styleClass);
        }
    }

    private void updateConnectionBadge(String text, String styleClass) {
        connectionBadge.setText(text);
        connectionBadge.getStyleClass().removeAll(BADGE_STYLE_CLASSES);
        connectionBadge.getStyleClass().add(styleClass);
    }

    private void showAlertBanner(String message) {
        alertLabel.setText(message);
        alertBanner.setVisible(true);
        alertBanner.setManaged(true);
    }

    private void hideAlertBanner() {
        alertBanner.setVisible(false);
        alertBanner.setManaged(false);
    }

    private void showWarningDialog(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void setPlayButtonsDisabled(boolean disabled) {
        if (rockButton != null) rockButton.setDisable(disabled);
        if (paperButton != null) paperButton.setDisable(disabled);
        if (scissorsButton != null) scissorsButton.setDisable(disabled);
    }
}
