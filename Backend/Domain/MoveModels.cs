namespace Domain;

public static class GameMoves
{
    public const string Rock = "rock";
    public const string Paper = "paper";
    public const string Scissors = "scissors";

    public static readonly IReadOnlyList<string> All = [Rock, Paper, Scissors];

    public static bool IsValid(string? move) =>
        move is Rock or Paper or Scissors;
}

public class MoveResponse
{
    public string ServerMove { get; set; } = string.Empty;
    public string Result { get; set; } = string.Empty;
    public int CurrentScore { get; set; }
    public int DrawCount { get; set; }
    public bool IsGameOver { get; set; }
}

public record UserStatisticsDto(int TotalGamesPlayed, int HighestScore);

public record LeaderboardEntryDto(string Username, int FinalScore, int DrawCount, DateTime Timestamp);

