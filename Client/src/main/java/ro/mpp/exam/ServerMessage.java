package ro.mpp.exam;

public sealed interface ServerMessage {

    record LoggedIn(int userId, int score, int drawCount) implements ServerMessage {}

    record MoveResult(String serverMove, String result, int score, int drawCount, boolean gameOver)
            implements ServerMessage {}

    record UpdateLeaderboard() implements ServerMessage {}

    record Error(String message) implements ServerMessage {}

    record Unknown(String rawLine) implements ServerMessage {}

    static ServerMessage parse(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) {
            return new Unknown(rawLine == null ? "" : rawLine);
        }

        String trimmed = rawLine.trim();
        String[] parts = trimmed.split("\\s+");
        String command = parts[0].toUpperCase();

        try {
            return switch (command) {
                case "LOGGEDIN" -> {
                    if (parts.length < 4) {
                        yield new Unknown(trimmed);
                    }
                    yield new LoggedIn(
                            Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2]),
                            Integer.parseInt(parts[3]));
                }
                case "RESULT" -> {
                    if (parts.length < 6) {
                        yield new Unknown(trimmed);
                    }
                    yield new MoveResult(
                            parts[1],
                            parts[2],
                            Integer.parseInt(parts[3]),
                            Integer.parseInt(parts[4]),
                            Boolean.parseBoolean(parts[5]));
                }
                case "UPDATE_LEADERBOARD" -> new UpdateLeaderboard();
                case "ERROR" -> {
                    String details = trimmed.length() > 5 ? trimmed.substring(5).trim() : "Unknown server error";
                    yield new Error(details.isEmpty() ? "Unknown server error" : details);
                }
                default -> new Unknown(trimmed);
            };
        } catch (NumberFormatException ex) {
            return new Unknown(trimmed);
        }
    }
}
