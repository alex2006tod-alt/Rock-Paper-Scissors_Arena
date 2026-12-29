using System.Collections.Concurrent;
using System.Net;
using System.Net.Sockets;
using log4net;
using Microsoft.Extensions.DependencyInjection;
using Server.Host.Services;

namespace Server.Host.Network;

public class TcpGameServer
{
    private static readonly ILog Log = LogManager.GetLogger(typeof(TcpGameServer));
    private readonly int _port;
    private readonly IServiceProvider _serviceProvider;
    private static readonly ConcurrentDictionary<int, StreamWriter> Clients = new();

    public TcpGameServer(int port, IServiceProvider serviceProvider)
    {
        _port = port;
        _serviceProvider = serviceProvider;
    }

    public void Start()
    {
        Task.Run(async () =>
        {
            var listener = new TcpListener(IPAddress.Any, _port);
            listener.Start();
            Log.Info($"TCP Server started on port {_port}");

            while (true)
            {
                var client = await listener.AcceptTcpClientAsync();
                _ = HandleClientAsync(client);
            }
        });
    }

    private async Task HandleClientAsync(TcpClient client)
    {
        Log.Info("Client connected.");
        int? currentUserId = null;
        using var stream = client.GetStream();
        using var reader = new StreamReader(stream);
        using var writer = new StreamWriter(stream) { AutoFlush = true };

        try
        {
            while (client.Connected)
            {
                var line = await reader.ReadLineAsync();
                if (line == null) break;

                var parts = line.Split(' ');
                var command = parts[0].ToUpper();

                using var scope = _serviceProvider.CreateScope();
                var userService = scope.ServiceProvider.GetRequiredService<IUserService>();
                var gameService = scope.ServiceProvider.GetRequiredService<IGameService>();

                if (command == "LOGIN" && parts.Length > 1)
                {
                    var username = parts[1];
                    var user = await userService.GetOrCreateUserAsync(username);
                    currentUserId = user.Id;
                    var game = await gameService.GetOrStartActiveGameAsync(user.Id);
                    
                    Clients[user.Id] = writer;
                    await writer.WriteLineAsync($"LOGGEDIN {user.Id} {game.Score} {game.DrawCount}");
                    Log.Info($"User {username} (ID: {user.Id}) logged in.");
                }
                else if (command == "MOVE" && parts.Length > 1 && currentUserId.HasValue)
                {
                    var move = parts[1].ToLower();
                    var response = await gameService.ProcessMoveAsync(currentUserId.Value, move);
                    
                    await writer.WriteLineAsync($"RESULT {response.ServerMove} {response.Result} {response.CurrentScore} {response.DrawCount} {response.IsGameOver.ToString().ToLower()}");
                    
                    if (response.IsGameOver)
                    {
                        await BroadcastAsync("UPDATE_LEADERBOARD");
                    }
                }
                else if (command == "QUIT")
                {
                    break;
                }
                else
                {
                    await writer.WriteLineAsync("ERROR Unknown command or not logged in");
                }
            }
        }
        catch (Exception ex)
        {
            Log.Error("Client handling error", ex);
        }
        finally
        {
            if (currentUserId.HasValue)
            {
                Clients.TryRemove(currentUserId.Value, out _);
            }
            client.Close();
            Log.Info("Client disconnected.");
        }
    }

    private static async Task BroadcastAsync(string message)
    {
        foreach (var writer in Clients.Values)
        {
            try
            {
                await writer.WriteLineAsync(message);
            }
            catch
            {
                // Ignore failed sends
            }
        }
    }
}