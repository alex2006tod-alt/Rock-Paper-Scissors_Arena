package ro.mpp.exam;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class GameLogicTest {

    // --- ServerMessage.parse tests ---

    @Test
    public void parseLoggedInMessage() {
        ServerMessage message = ServerMessage.parse("LOGGEDIN 42 3 2");
        assertEquals(new ServerMessage.LoggedIn(42, 3, 2), message);

        ServerMessage trimmedAndLower = ServerMessage.parse("  loggedin 7 0 0  ");
        assertEquals(new ServerMessage.LoggedIn(7, 0, 0), trimmedAndLower);
    }

    @Test
    public void parseMoveResultMessagesForWinDrawLoseAndGameOver() {
        ServerMessage win = ServerMessage.parse("RESULT scissors win 1 0 false");
        assertEquals(new ServerMessage.MoveResult("scissors", "win", 1, 0, false), win);

        ServerMessage draw = ServerMessage.parse("RESULT rock draw 1 1 false");
        assertEquals(new ServerMessage.MoveResult("rock", "draw", 1, 1, false), draw);

        ServerMessage loseStillPlaying = ServerMessage.parse("RESULT paper lose 1 1 false");
        assertEquals(new ServerMessage.MoveResult("paper", "lose", 1, 1, false), loseStillPlaying);

        ServerMessage loseGameOver = ServerMessage.parse("RESULT paper lose 2 1 true");
        assertEquals(new ServerMessage.MoveResult("paper", "lose", 2, 1, true), loseGameOver);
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
        assertEquals(
                new ServerMessage.Error("Unknown server error"),
                ServerMessage.parse("ERROR    "));
    }

    @Test
    public void parseMalformedAndBlankMessagesReturnsUnknown() {
        assertEquals(new ServerMessage.Unknown(""), ServerMessage.parse(null));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse(""));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("   "));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("LOGGEDIN onlyone"));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("LOGGEDIN notanumber 0 0"));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("RESULT rock win 1"));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("RESULT rock win badInt 0 false"));
        assertInstanceOf(ServerMessage.Unknown.class, ServerMessage.parse("SOMETHING_ELSE"));
    }

    // --- ApiJsonParser & LeaderboardRow tests ---

    @Test
    public void parseAndFormatStatisticsJsonWithUnknownFields() throws Exception {
        String json = "{\"totalGamesPlayed\":7,\"highestScore\":4,\"extraField\":\"ignored\",\"nested\":{\"a\":1}}";

        ApiJsonParser.UserStatistics stats = ApiJsonParser.parseStatistics(json);
        assertEquals(7, stats.totalGamesPlayed());
        assertEquals(4, stats.highestScore());
        assertEquals("Games Played: 7\nHighest Score: 4", ApiJsonParser.formatStatistics(stats));
    }

    @Test
    public void parseLeaderboardJsonIncludingUnknownFieldsAndEmptyArray() throws Exception {
        String json = """
                [
                  {"username":"alice","finalScore":5,"drawCount":1,"timestamp":"2026-06-12T10:00:00Z","extra":true},
                  {"username":"bob","finalScore":3,"drawCount":2,"timestamp":"2026-06-12T09:15:30.456Z"}
                ]
                """;

        List<ApiJsonParser.LeaderboardEntry> entries = ApiJsonParser.parseLeaderboard(json);
        assertEquals(2, entries.size());
        assertEquals("alice", entries.get(0).username());
        assertEquals(5, entries.get(0).finalScore());
        assertEquals(1, entries.get(0).drawCount());
        assertEquals("2026-06-12T10:00:00Z", entries.get(0).timestamp());
        assertEquals("bob", entries.get(1).username());
        assertEquals(3, entries.get(1).finalScore());
        assertEquals(2, entries.get(1).drawCount());

        String formatted = ApiJsonParser.formatLeaderboard(entries);
        assertTrue(formatted.contains("1. alice"));
        assertTrue(formatted.contains("2. bob"));

        List<ApiJsonParser.LeaderboardEntry> empty = ApiJsonParser.parseLeaderboard("[]");
        assertTrue(empty.isEmpty());
        assertEquals("No completed games yet.", ApiJsonParser.formatLeaderboard(empty));
    }

    @Test
    public void formatTimestampHandlesIsoVariantsAndEdgeCases() {
        assertEquals("2026-06-12 10:00", ApiJsonParser.formatTimestamp("2026-06-12T10:00:00Z"));
        assertEquals("2026-06-12 09:15", ApiJsonParser.formatTimestamp("2026-06-12T09:15:30.123456Z"));
        assertEquals("2026-06-12 10:30", ApiJsonParser.formatTimestamp("2026-06-12T12:30:00+02:00"));
        assertEquals("2026-06-12 14:45", ApiJsonParser.formatTimestamp("2026-06-12T14:45:00"));
        assertEquals("—", ApiJsonParser.formatTimestamp(null));
        assertEquals("—", ApiJsonParser.formatTimestamp("   "));
        assertEquals("not-a-timestamp", ApiJsonParser.formatTimestamp("not-a-timestamp"));
    }

    @Test
    public void toLeaderboardRowsAssignsRanksAndFormatsTimestamps() {
        List<ApiJsonParser.LeaderboardEntry> entries = List.of(
                new ApiJsonParser.LeaderboardEntry("alice", 5, 1, "2026-06-12T10:00:00Z"),
                new ApiJsonParser.LeaderboardEntry("bob", 3, 2, "2026-06-12T09:15:00Z"));

        List<LeaderboardRow> rows = ApiJsonParser.toLeaderboardRows(entries);
        assertEquals(2, rows.size());
        assertEquals(new LeaderboardRow(1, "alice", 5, 1, "2026-06-12 10:00"), rows.get(0));
        assertEquals(new LeaderboardRow(2, "bob", 3, 2, "2026-06-12 09:15"), rows.get(1));

        assertTrue(ApiJsonParser.toLeaderboardRows(List.of()).isEmpty());
        assertTrue(ApiJsonParser.toLeaderboardRows(null).isEmpty());
    }

    // --- ClientConfig tests ---

    @Test
    public void clientConfigLoadsDefaultsFromBundledProperties() {
        ClientConfig config = ClientConfig.load(List.of());
        assertEquals("localhost", config.tcpHost());
        assertEquals(5000, config.tcpPort());
        assertEquals("http://localhost:5294/api", config.apiBaseUrl());
    }

    @Test
    public void clientConfigLoadsFromCustomProperties() {
        Properties fileProps = new Properties();
        fileProps.setProperty("tcp.host", "10.0.0.5");
        fileProps.setProperty("tcp.port", "6001");
        fileProps.setProperty("api.baseUrl", "http://10.0.0.5:8080/api/");

        ClientConfig config = ClientConfig.load(fileProps, List.of(), new Properties());
        assertEquals("10.0.0.5", config.tcpHost());
        assertEquals(6001, config.tcpPort());
        assertEquals("http://10.0.0.5:8080/api", config.apiBaseUrl());
    }

    @Test
    public void clientConfigCliArgumentsOverrideProperties() {
        Properties fileProps = new Properties();
        fileProps.setProperty("tcp.host", "10.0.0.5");
        fileProps.setProperty("tcp.port", "6001");
        fileProps.setProperty("api.baseUrl", "http://10.0.0.5:8080/api");

        List<String> cliArgs = List.of(
                "--host=game.example.com",
                "--port=7777",
                "--api=https://api.example.com/api/");

        ClientConfig config = ClientConfig.load(fileProps, cliArgs, new Properties());
        assertEquals("game.example.com", config.tcpHost());
        assertEquals(7777, config.tcpPort());
        assertEquals("https://api.example.com/api", config.apiBaseUrl());
    }

    @Test
    public void clientConfigInvalidPortFallsBackCleanly() {
        Properties fileProps = new Properties();
        fileProps.setProperty("tcp.port", "6100");

        ClientConfig nonNumericCli = ClientConfig.load(fileProps, List.of("--port=abc"), new Properties());
        assertEquals(6100, nonNumericCli.tcpPort());

        ClientConfig outOfRangeCli = ClientConfig.load(fileProps, List.of("--port=99999"), new Properties());
        assertEquals(6100, outOfRangeCli.tcpPort());

        ClientConfig zeroPortFile = ClientConfig.load(propsWith("tcp.port", "0"), List.of(), new Properties());
        assertEquals(ClientConfig.DEFAULT_TCP_PORT, zeroPortFile.tcpPort());

        ClientConfig negativeSysProp = ClientConfig.load(
                fileProps,
                List.of("--port=7000"),
                propsWith("rps.tcp.port", "-5"));
        assertEquals(7000, negativeSysProp.tcpPort());
    }

    @Test
    public void clientConfigSystemPropertiesTakeHighestPrecedence() {
        Properties fileProps = new Properties();
        fileProps.setProperty("tcp.host", "props-host");
        fileProps.setProperty("tcp.port", "5100");
        fileProps.setProperty("api.baseUrl", "http://props-host/api");

        List<String> cliArgs = List.of(
                "--host=cli-host",
                "--port=5200",
                "--api=http://cli-host/api");

        Properties sysProps = new Properties();
        sysProps.setProperty("rps.tcp.host", "sys-host");
        sysProps.setProperty("rps.tcp.port", "5300");
        sysProps.setProperty("rps.api.baseUrl", "http://sys-host/api/");

        ClientConfig config = ClientConfig.load(fileProps, cliArgs, sysProps);
        assertEquals("sys-host", config.tcpHost());
        assertEquals(5300, config.tcpPort());
        assertEquals("http://sys-host/api", config.apiBaseUrl());
    }

    @Test
    public void formatRoundHistoryEntryIncludesPlayerMoveServerMoveAndOutcome() {
        String winEntry = GameController.formatRoundHistoryEntry(
                1,
                "rock",
                new ServerMessage.MoveResult("scissors", "win", 1, 0, false));
        assertEquals("#1  You: Rock  vs  Server: Scissors  →  WIN (Score: 1, Draws: 0)", winEntry);

        String gameOverEntry = GameController.formatRoundHistoryEntry(
                4,
                "paper",
                new ServerMessage.MoveResult("scissors", "lose", 2, 1, true));
        assertEquals("#4  You: Paper  vs  Server: Scissors  →  LOSE (Score: 2, Draws: 1)  [Game Over]", gameOverEntry);
    }

    private static Properties propsWith(String key, String value) {
        Properties props = new Properties();
        props.setProperty(key, value);
        return props;
    }
}
