package ro.mpp.exam;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

public final class ApiJsonParser {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final DateTimeFormatter DISPLAY_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private ApiJsonParser() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserStatistics(int totalGamesPlayed, int highestScore) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LeaderboardEntry(String username, int finalScore, int drawCount, String timestamp) {}

    public static UserStatistics parseStatistics(String json) throws JsonProcessingException {
        return OBJECT_MAPPER.readValue(json, UserStatistics.class);
    }

    public static List<LeaderboardEntry> parseLeaderboard(String json) throws JsonProcessingException {
        return OBJECT_MAPPER.readValue(json, new TypeReference<>() {});
    }

    public static String formatTimestamp(String isoTimestamp) {
        if (isoTimestamp == null || isoTimestamp.isBlank()) {
            return "—";
        }
        String trimmed = isoTimestamp.trim();
        try {
            OffsetDateTime odt = OffsetDateTime.parse(trimmed);
            return odt.withOffsetSameInstant(ZoneOffset.UTC).format(DISPLAY_DATE_FORMAT);
        } catch (DateTimeParseException ignored) {
            // Try Instant next
        }
        try {
            Instant instant = Instant.parse(trimmed);
            return instant.atOffset(ZoneOffset.UTC).format(DISPLAY_DATE_FORMAT);
        } catch (DateTimeParseException ignored) {
            // Try LocalDateTime next
        }
        try {
            LocalDateTime ldt = LocalDateTime.parse(trimmed);
            return ldt.format(DISPLAY_DATE_FORMAT);
        } catch (DateTimeParseException ignored) {
            return trimmed;
        }
    }

    public static List<LeaderboardRow> toLeaderboardRows(List<LeaderboardEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return List.of();
        }
        List<LeaderboardRow> rows = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            LeaderboardEntry entry = entries.get(i);
            rows.add(new LeaderboardRow(
                    i + 1,
                    entry.username() == null ? "" : entry.username(),
                    entry.finalScore(),
                    entry.drawCount(),
                    formatTimestamp(entry.timestamp())));
        }
        return rows;
    }

    public static String formatStatistics(UserStatistics stats) {
        return "Games Played: " + stats.totalGamesPlayed() + "\n"
                + "Highest Score: " + stats.highestScore();
    }

    public static String formatLeaderboard(List<LeaderboardEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return "No completed games yet.";
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            LeaderboardEntry entry = entries.get(i);
            if (i > 0) {
                sb.append("\n");
            }
            sb.append(i + 1)
                    .append(". ")
                    .append(entry.username())
                    .append(" — Score: ")
                    .append(entry.finalScore())
                    .append(", Draws: ")
                    .append(entry.drawCount());
        }
        return sb.toString();
    }
}
