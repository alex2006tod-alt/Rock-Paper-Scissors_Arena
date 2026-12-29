package ro.mpp.exam;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class GameLogicTest {

    @Test
    public void parseLoggedInMessage() {
        ServerMessage message = ServerMessage.parse("LOGGEDIN 42 3 2");
        assertEquals(new ServerMessage.LoggedIn(42, 3, 2), message);
    }

    @Test
    public void parseMoveResultMessage() {
        ServerMessage win = ServerMessage.parse("RESULT scissors win 2 1 false");
        assertEquals(new ServerMessage.MoveResult("scissors", "win", 2, 1, false), win);

        ServerMessage gameOver = ServerMessage.parse("RESULT paper lose 2 1 true");
        assertEquals(new ServerMessage.MoveResult("paper", "lose", 2, 1, true), gameOver);
    }

    @Test
    public void parseUpdateLeaderboardAndErrorMessages() {
        assertEquals(new ServerMessage.UpdateLeaderboard(), ServerMessage.parse("UPDATE_LEADERBOARD"));
        assertEquals(
                new ServerMessage.Error("Invalid move"),
                ServerMessage.parse("ERROR Invalid move"));
        assertEquals(
                new ServerMessage.Error("Unknown server error"),
                ServerMessage.parse("ERROR"));
    }

    @Test
    public void parseMalformedAndBlankMessagesReturnsUnknown() {
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse(""));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("   "));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("LOGGEDIN onlyone"));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("LOGGEDIN notanumber 0 0"));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("RESULT rock win 1"));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("SOMETHING_ELSE"));
    }

    @Test
    public void parseAndFormatStatisticsJson() throws Exception {
        String json = "{\"totalGamesPlayed\":7,\"highestScore\":4,\"extraField\":\"ignored\"}";

        ApiJsonParser.UserStatistics stats = ApiJsonParser.parseStatistics(json);
        assertEquals(7, stats.totalGamesPlayed());
        assertEquals(4, stats.highestScore());
        assertEquals("Games Played: 7\nHighest Score: 4", ApiJsonParser.formatStatistics(stats));
    }

    @Test
    public void parseAndFormatLeaderboardJson() throws Exception {
        String json = """
                [
                  {"username":"alice","finalScore":5,"drawCount":1,"timestamp":"2026-06-12T10:00:00Z"},
                  {"username":"bob","finalScore":3,"drawCount":2,"timestamp":"2026-06-12T09:00:00Z"}
                ]
                """;

        List<ApiJsonParser.LeaderboardEntry> entries = ApiJsonParser.parseLeaderboard(json);
        assertEquals(2, entries.size());
        assertEquals("alice", entries.get(0).username());
        assertEquals(5, entries.get(0).finalScore());
        assertEquals("bob", entries.get(1).username());
        assertEquals(2, entries.get(1).drawCount());

        String formatted = ApiJsonParser.formatLeaderboard(entries);
        assertTrue(formatted.contains("1. alice"));
        assertTrue(formatted.contains("2. bob"));
        assertEquals("No completed games yet.", ApiJsonParser.formatLeaderboard(List.of()));
    }
}
