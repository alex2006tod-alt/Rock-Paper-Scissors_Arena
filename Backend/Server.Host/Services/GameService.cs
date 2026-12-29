using Domain;
using Persistence;

namespace Server.Host.Services;

public class GameService : IGameService
{
    private readonly IGameRepository _gameRepository;
    private readonly Random _random = new();

    public GameService(IGameRepository gameRepository)
    {
        _gameRepository = gameRepository;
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
        var game = await GetOrStartActiveGameAsync(userId);
        string[] moves = { "rock", "paper", "scissors" };
        string serverMove = moves[_random.Next(3)];
        
        string result;
        bool isGameOver = false;

        if (playerMove == serverMove)
        {
            result = "draw";
            game.DrawCount++;
        }
        else if ((playerMove == "rock" && serverMove == "scissors") ||
                 (playerMove == "scissors" && serverMove == "paper") ||
                 (playerMove == "paper" && serverMove == "rock"))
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

    public async Task<object> GetUserStatisticsAsync(int userId)
    {
        var completedGames = await _gameRepository.GetCompletedGamesByUserAsync(userId);
        var gamesList = completedGames.ToList();
        return new
        {
            TotalGamesPlayed = gamesList.Count,
            HighestScore = gamesList.Any() ? gamesList.Max(g => g.Score) : 0
        };
    }

    public async Task<IEnumerable<object>> GetLeaderboardAsync()
    {
        var completedGames = await _gameRepository.GetCompletedGamesAsync();
        return completedGames.Select(g => new
        {
            Username = g.User.Username,
            FinalScore = g.Score,
            DrawCount = g.DrawCount,
            Timestamp = g.Timestamp
        });
    }
}