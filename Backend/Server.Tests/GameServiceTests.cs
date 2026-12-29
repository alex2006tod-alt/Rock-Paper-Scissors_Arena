using Domain;
using Microsoft.EntityFrameworkCore;
using Persistence;
using Server.Host.Services;
using Xunit;

namespace Server.Tests;

public class GameServiceTests : IDisposable
{
    private readonly GameDbContext _dbContext;
    private readonly UserRepository _userRepo;
    private readonly GameRepository _gameRepo;

    public GameServiceTests()
    {
        var options = new DbContextOptionsBuilder<GameDbContext>()
            .UseInMemoryDatabase(databaseName: $"GameServiceTests_{Guid.NewGuid()}")
            .Options;
        _dbContext = new GameDbContext(options);
        _userRepo = new UserRepository(_dbContext);
        _gameRepo = new GameRepository(_dbContext);
    }

    public void Dispose()
    {
        _dbContext.Dispose();
    }

    [Theory]
    [InlineData("rock", "rock", "draw", 0, 1, false)]
    [InlineData("rock", "scissors", "win", 1, 0, false)]
    [InlineData("rock", "paper", "lose", 0, 0, true)]
    [InlineData("paper", "paper", "draw", 0, 1, false)]
    [InlineData("paper", "rock", "win", 1, 0, false)]
    [InlineData("paper", "scissors", "lose", 0, 0, true)]
    [InlineData("scissors", "scissors", "draw", 0, 1, false)]
    [InlineData("scissors", "paper", "win", 1, 0, false)]
    [InlineData("scissors", "rock", "lose", 0, 0, true)]
    public async Task ProcessMoveAsync_EvaluatesAllNineCombinations(
        string playerMove,
        string serverMove,
        string expectedResult,
        int expectedScore,
        int expectedDraws,
        bool expectedGameOver)
    {
        var user = await _userRepo.AddAsync(new User { Username = "player1" });
        var service = new GameService(_gameRepo, new FixedMoveGenerator(serverMove));

        var response = await service.ProcessMoveAsync(user.Id, playerMove);

        Assert.Equal(serverMove, response.ServerMove);
        Assert.Equal(expectedResult, response.Result);
        Assert.Equal(expectedScore, response.CurrentScore);
        Assert.Equal(expectedDraws, response.DrawCount);
        Assert.Equal(expectedGameOver, response.IsGameOver);
    }

    [Theory]
    [InlineData("")]
    [InlineData("   ")]
    [InlineData("lizard")]
    [InlineData("spock")]
    public async Task ProcessMoveAsync_RejectsInvalidMoveWithoutEndingActiveGame(string invalidMove)
    {
        var user = await _userRepo.AddAsync(new User { Username = "player1" });
        var service = new GameService(_gameRepo, new FixedMoveGenerator("scissors"));

        await service.ProcessMoveAsync(user.Id, "rock"); // Score = 1

        await Assert.ThrowsAsync<ArgumentException>(() => service.ProcessMoveAsync(user.Id, invalidMove));

        var activeGame = await _gameRepo.GetActiveGameForUserAsync(user.Id);
        Assert.NotNull(activeGame);
        Assert.Equal(1, activeGame.Score);
        Assert.True(activeGame.IsActive);
    }

    [Fact]
    public async Task ProcessMoveAsync_NormalizesCaseAndWhitespace()
    {
        var user = await _userRepo.AddAsync(new User { Username = "player1" });
        var service = new GameService(_gameRepo, new FixedMoveGenerator("scissors"));

        var response = await service.ProcessMoveAsync(user.Id, "  RoCk  ");

        Assert.Equal("win", response.Result);
        Assert.Equal(1, response.CurrentScore);
    }

    [Fact]
    public async Task ProcessMoveAsync_LossCompletesGameAndStartsFreshActiveGame()
    {
        var user = await _userRepo.AddAsync(new User { Username = "streak_player" });
        var moveGen = new SequenceMoveGenerator("scissors", "rock", "paper");
        var service = new GameService(_gameRepo, moveGen);

        var win = await service.ProcessMoveAsync(user.Id, "rock");
        var draw = await service.ProcessMoveAsync(user.Id, "rock");
        var loss = await service.ProcessMoveAsync(user.Id, "rock");

        Assert.Equal("win", win.Result);
        Assert.Equal("draw", draw.Result);
        Assert.Equal("lose", loss.Result);
        Assert.True(loss.IsGameOver);
        Assert.Equal(1, loss.CurrentScore);
        Assert.Equal(1, loss.DrawCount);

        var nextActiveGame = await service.GetOrStartActiveGameAsync(user.Id);
        Assert.True(nextActiveGame.IsActive);
        Assert.Equal(0, nextActiveGame.Score);
        Assert.Equal(0, nextActiveGame.DrawCount);

        var stats = await service.GetUserStatisticsAsync(user.Id);
        Assert.Equal(1, stats.TotalGamesPlayed);
        Assert.Equal(1, stats.HighestScore);
    }

    [Fact]
    public async Task GetUserStatisticsAsync_ReturnsZerosWhenNoCompletedGames()
    {
        var user = await _userRepo.AddAsync(new User { Username = "newbie" });
        var service = new GameService(_gameRepo, new FixedMoveGenerator("scissors"));

        // Active game with wins should not count as completed
        await service.ProcessMoveAsync(user.Id, "rock");

        var stats = await service.GetUserStatisticsAsync(user.Id);
        Assert.Equal(0, stats.TotalGamesPlayed);
        Assert.Equal(0, stats.HighestScore);
    }

    [Fact]
    public async Task GetLeaderboardAsync_OrdersByScoreThenDrawsThenTimestamp()
    {
        var alice = await _userRepo.AddAsync(new User { Username = "alice" });
        var bob = await _userRepo.AddAsync(new User { Username = "bob" });
        var charlie = await _userRepo.AddAsync(new User { Username = "charlie" });

        await _gameRepo.AddAsync(new Game { UserId = alice.Id, Score = 3, DrawCount = 1, Timestamp = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc), IsActive = false });
        await _gameRepo.AddAsync(new Game { UserId = bob.Id, Score = 3, DrawCount = 2, Timestamp = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc), IsActive = false });
        await _gameRepo.AddAsync(new Game { UserId = charlie.Id, Score = 5, DrawCount = 0, Timestamp = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc), IsActive = false });
        // Active game should be excluded
        await _gameRepo.AddAsync(new Game { UserId = alice.Id, Score = 99, DrawCount = 0, Timestamp = DateTime.UtcNow, IsActive = true });

        var service = new GameService(_gameRepo, new FixedMoveGenerator("rock"));
        var leaderboard = (await service.GetLeaderboardAsync()).ToList();

        Assert.Equal(3, leaderboard.Count);
        Assert.Equal("charlie", leaderboard[0].Username);
        Assert.Equal("bob", leaderboard[1].Username);
        Assert.Equal("alice", leaderboard[2].Username);
    }

    private sealed class FixedMoveGenerator(string move) : IServerMoveGenerator
    {
        public string NextMove() => move;
    }

    private sealed class SequenceMoveGenerator(params string[] moves) : IServerMoveGenerator
    {
        private int _index;
        public string NextMove() => moves[_index++ % moves.Length];
    }
}
