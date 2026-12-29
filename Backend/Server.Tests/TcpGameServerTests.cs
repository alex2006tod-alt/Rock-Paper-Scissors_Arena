using System.Net.Sockets;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;
using Persistence;
using Server.Host.Network;
using Server.Host.Services;
using Xunit;

namespace Server.Tests;

public class TcpGameServerTests
{
    [Fact]
    public async Task TcpProtocol_HandlesLoginMovesValidationAndLeaderboardBroadcast()
    {
        var dbName = $"TcpTests_{Guid.NewGuid()}";
        var services = new ServiceCollection();
        services.AddDbContext<GameDbContext>(options => options.UseInMemoryDatabase(dbName));
        services.AddSingleton<IServerMoveGenerator>(new SequenceMoveGenerator("scissors", "paper"));
        services.AddScoped<IUserRepository, UserRepository>();
        services.AddScoped<IGameRepository, GameRepository>();
        services.AddScoped<IUserService, UserService>();
        services.AddScoped<IGameService, GameService>();

        await using var provider = services.BuildServiceProvider();
        using var server = new TcpGameServer(0, provider);
        using var cts = new CancellationTokenSource();

        await server.StartAsync(cts.Token);
        var port = await server.ListeningPortAsync.WaitAsync(TimeSpan.FromSeconds(5));

        try
        {
            using var client1 = new TcpClient();
            await client1.ConnectAsync("127.0.0.1", port);
            using var reader1 = new StreamReader(client1.GetStream());
            using var writer1 = new StreamWriter(client1.GetStream()) { AutoFlush = true };

            using var client2 = new TcpClient();
            await client2.ConnectAsync("127.0.0.1", port);
            using var reader2 = new StreamReader(client2.GetStream());
            using var writer2 = new StreamWriter(client2.GetStream()) { AutoFlush = true };

            // Move before login should return ERROR
            await writer1.WriteLineAsync("MOVE rock");
            var unauthResp = await reader1.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            Assert.NotNull(unauthResp);
            Assert.StartsWith("ERROR", unauthResp);

            // Login both clients
            await writer1.WriteLineAsync("LOGIN alice");
            var login1 = await reader1.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            Assert.NotNull(login1);
            Assert.StartsWith("LOGGEDIN ", login1);
            Assert.EndsWith(" 0 0", login1);

            await writer2.WriteLineAsync("LOGIN bob");
            var login2 = await reader2.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            Assert.NotNull(login2);
            Assert.StartsWith("LOGGEDIN ", login2);

            // Invalid move should return ERROR
            await writer1.WriteLineAsync("MOVE banana");
            var invalidMoveResp = await reader1.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            Assert.NotNull(invalidMoveResp);
            Assert.StartsWith("ERROR", invalidMoveResp);

            // Valid winning move (rock vs scissors)
            await writer1.WriteLineAsync("MOVE rock");
            var winResp = await reader1.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            Assert.Equal("RESULT scissors win 1 0 false", winResp);

            // Valid losing move (rock vs paper) -> triggers UPDATE_LEADERBOARD broadcast to both clients
            await writer1.WriteLineAsync("MOVE rock");
            var loseResp = await reader1.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            Assert.Equal("RESULT paper lose 1 0 true", loseResp);

            var broadcast1 = await reader1.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            var broadcast2 = await reader2.ReadLineAsync().WaitAsync(TimeSpan.FromSeconds(5));
            Assert.Equal("UPDATE_LEADERBOARD", broadcast1);
            Assert.Equal("UPDATE_LEADERBOARD", broadcast2);

            await writer1.WriteLineAsync("QUIT");
            await writer2.WriteLineAsync("QUIT");
        }
        finally
        {
            await cts.CancelAsync();
            await server.StopAsync(CancellationToken.None);
        }
    }

    private sealed class SequenceMoveGenerator(params string[] moves) : IServerMoveGenerator
    {
        private int _index;
        public string NextMove() => moves[_index++ % moves.Length];
    }
}
