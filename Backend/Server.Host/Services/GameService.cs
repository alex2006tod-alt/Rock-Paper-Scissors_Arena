using Domain;
using Persistence;

namespace Server.Host.Services;

public sealed class RandomServerMoveGenerator : IServerMoveGenerator
{
    public string NextMove() => GameMoves.All[Random.Shared.Next(GameMoves.All.Count)];
}

public class GameService : IGameService
{
    private readonly IGameRepository _gameRepository;
    private readonly IServerMoveGenerator _moveGenerator;

    public GameService(IGameRepository gameRepository, IServerMoveGenerator moveGenerator)
    {
        _gameRepository = gameRepository;
        _moveGenerator = moveGenerator;
    }

    public async Task<Game> GetOrStartActiveGameAsync(int userId)
    {
        var game = await _gameRepository.GetActiveGameForUserAsync(userId);
        if (game == null)
        {
            game = await _gameRepository.AddAsync(new Game
            {
                UserId = userId,
                Score = 0,
                DrawCount = 0,
                Timestamp = DateTime.UtcNow,
                IsActive = true
            });
        }
        return game;
    }

    public async Task<MoveResponse> ProcessMoveAsync(int userId, string playerMove)
    {
        var normalizedMove = playerMove?.Trim().ToLowerInvariant() ?? string.Empty;
        if (!GameMoves.IsValid(normalizedMove))
        {
            throw new ArgumentException(
                $"Invalid move '{playerMove}'. Allowed moves: rock, paper, scissors.",
                nameof(playerMove));
        }

        var game = await GetOrStartActiveGameAsync(userId);
        var serverMove = _moveGenerator.NextMove();

        string result;
        bool isGameOver = false;

        if (normalizedMove == serverMove)
        {
            result = "draw";
            game.DrawCount++;
        }
        else if (IsPlayerWin(normalizedMove, serverMove))
        {
            result = "win";
            game.Score++;
        }
        else
        {
            result = "lose";
            game.IsActive = false;
            isGameOver = true;
        }

        game.Timestamp = DateTime.UtcNow;
        await _gameRepository.UpdateAsync(game);

        if (isGameOver)
        {
            await GetOrStartActiveGameAsync(userId);
        }

        return new MoveResponse
        {
            ServerMove = serverMove,
            Result = result,
            CurrentScore = game.Score,
            DrawCount = game.DrawCount,
            IsGameOver = isGameOver
        };
    }

    public async Task<UserStatisticsDto> GetUserStatisticsAsync(int userId)
    {
        var completedGames = (await _gameRepository.GetCompletedGamesByUserAsync(userId)).ToList();
        return new UserStatisticsDto(
            TotalGamesPlayed: completedGames.Count,
            HighestScore: completedGames.Count > 0 ? completedGames.Max(g => g.Score) : 0);
    }

    public async Task<IEnumerable<LeaderboardEntryDto>> GetLeaderboardAsync()
    {
        var completedGames = await _gameRepository.GetCompletedGamesAsync();
        return completedGames.Select(g => new LeaderboardEntryDto(
            Username: g.User.Username,
            FinalScore: g.Score,
            DrawCount: g.DrawCount,
            Timestamp: g.Timestamp));
    }

    private static bool IsPlayerWin(string playerMove, string serverMove) =>
        (playerMove == GameMoves.Rock && serverMove == GameMoves.Scissors) ||
        (playerMove == GameMoves.Scissors && serverMove == GameMoves.Paper) ||
        (playerMove == GameMoves.Paper && serverMove == GameMoves.Rock);
}
