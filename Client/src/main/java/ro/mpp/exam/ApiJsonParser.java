package ro.mpp.exam;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;

public final class ApiJsonParser {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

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

    public static String formatStatistics(UserStatistics stats) {
        return "Games Played: " + stats.totalGamesPlayed() + "\n"
                + "Highest Score: " + stats.highestScore();
    }

    public static String formatLeaderboard(List<LeaderboardEntry> entries) {
        if (entries.isEmpty()) {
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
