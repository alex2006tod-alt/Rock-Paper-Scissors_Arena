using Domain;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Persistence;
using Server.Host.Services;
using Xunit;

namespace Server.Tests;

public class SqlitePersistenceTests : IDisposable
{
    private readonly SqliteConnection _connection;
    private readonly DbContextOptions<GameDbContext> _options;

    public SqlitePersistenceTests()
    {
        _connection = new SqliteConnection("DataSource=:memory:");
        _connection.Open();

        _options = new DbContextOptionsBuilder<GameDbContext>()
            .UseSqlite(_connection)
            .Options;

        using var context = new GameDbContext(_options);
        context.Database.EnsureCreated();
    }

    public void Dispose()
    {
        _connection.Dispose();
    }

    [Fact]
    public async Task SqliteSchema_EnforcesUniqueUsernameConstraint()
    {
        await using var context = new GameDbContext(_options);
        var userRepo = new UserRepository(context);

        await userRepo.AddAsync(new User { Username = "unique_player" });

        await Assert.ThrowsAsync<DbUpdateException>(() =>
            userRepo.AddAsync(new User { Username = "unique_player" }));
    }

    [Fact]
    public async Task SqlitePersistence_SavesGamesComputesStatsAndOrdersLeaderboard()
    {
        // Play games and persist via one DbContext instance
        int aliceId;
        int bobId;
        int charlieId;

        await using (var writeContext = new GameDbContext(_options))
        {
            var userService = new UserService(new UserRepository(writeContext));
            var gameRepo = new GameRepository(writeContext);

            var alice = await userService.GetOrCreateUserAsync("alice");
            var bob = await userService.GetOrCreateUserAsync("bob");
            var charlie = await userService.GetOrCreateUserAsync("charlie");
            aliceId = alice.Id;
            bobId = bob.Id;
            charlieId = charlie.Id;

            // Alice: Game 1 -> 2 wins, 1 draw, 1 loss (score 2, draws 1)
            var aliceGame1 = new GameService(gameRepo, new SequenceMoveGenerator("scissors", "scissors", "rock", "paper"));
            await aliceGame1.ProcessMoveAsync(aliceId, "rock"); // win (1, 0)
            await aliceGame1.ProcessMoveAsync(aliceId, "rock"); // win (2, 0)
            await aliceGame1.ProcessMoveAsync(aliceId, "rock"); // draw (2, 1)
            var aliceLoss1 = await aliceGame1.ProcessMoveAsync(aliceId, "rock"); // lose (2, 1, game over)
            Assert.True(aliceLoss1.IsGameOver);

            // Alice: Game 2 -> 1 win, still active (should not appear in leaderboard or completed stats)
            var aliceGame2 = new GameService(gameRepo, new SequenceMoveGenerator("scissors"));
            await aliceGame2.ProcessMoveAsync(aliceId, "rock");

            // Bob: completed game with score 2, draws 3 (ties Alice on score, beats Alice on draws)
            await gameRepo.AddAsync(new Game
            {
                UserId = bobId,
                Score = 2,
                DrawCount = 3,
                Timestamp = new DateTime(2026, 1, 1, 10, 0, 0, DateTimeKind.Utc),
                IsActive = false
            });

            // Charlie: completed game with score 4, draws 0 (highest score)
            await gameRepo.AddAsync(new Game
            {
                UserId = charlieId,
                Score = 4,
                DrawCount = 0,
                Timestamp = new DateTime(2026, 1, 1, 9, 0, 0, DateTimeKind.Utc),
                IsActive = false
            });
        }

        // Read back through a fresh DbContext against the same SQLite in-memory database
        await using (var readContext = new GameDbContext(_options))
        {
            var gameService = new GameService(new GameRepository(readContext), new SequenceMoveGenerator("rock"));

            var aliceStats = await gameService.GetUserStatisticsAsync(aliceId);
            Assert.Equal(1, aliceStats.TotalGamesPlayed);
            Assert.Equal(2, aliceStats.HighestScore);

            var bobStats = await gameService.GetUserStatisticsAsync(bobId);
            Assert.Equal(1, bobStats.TotalGamesPlayed);
            Assert.Equal(2, bobStats.HighestScore);

            var leaderboard = (await gameService.GetLeaderboardAsync()).ToList();
            Assert.Equal(3, leaderboard.Count);
            Assert.Equal("charlie", leaderboard[0].Username);
            Assert.Equal(4, leaderboard[0].FinalScore);
            Assert.Equal("bob", leaderboard[1].Username);
            Assert.Equal(2, leaderboard[1].FinalScore);
            Assert.Equal(3, leaderboard[1].DrawCount);
            Assert.Equal("alice", leaderboard[2].Username);
            Assert.Equal(2, leaderboard[2].FinalScore);
            Assert.Equal(1, leaderboard[2].DrawCount);
        }
    }

    private sealed class SequenceMoveGenerator(params string[] moves) : IServerMoveGenerator
    {
        private int _index;
        public string NextMove() => moves[_index++ % moves.Length];
    }
}
