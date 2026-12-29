using System.Collections.Concurrent;
using System.Net;
using System.Net.Sockets;
using log4net;
using Server.Host.Services;

namespace Server.Host.Network;

public sealed class TcpGameServer : BackgroundService
{
    private static readonly ILog Log = LogManager.GetLogger(typeof(TcpGameServer));
    private readonly int _port;
    private readonly IServiceProvider _serviceProvider;
    private readonly ConcurrentDictionary<int, ClientSession> _clients = new();
    private readonly TaskCompletionSource<int> _listeningPortTcs = new(TaskCreationOptions.RunContinuationsAsynchronously);

    public Task<int> ListeningPortAsync => _listeningPortTcs.Task;

    public TcpGameServer(IConfiguration configuration, IServiceProvider serviceProvider)
        : this(configuration.GetValue("TcpServer:Port", 5000), serviceProvider)
    {
    }

    public TcpGameServer(int port, IServiceProvider serviceProvider)
    {
        _port = port;
        _serviceProvider = serviceProvider;
    }

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        var listener = new TcpListener(IPAddress.Any, _port);
        listener.Start();
        var boundPort = ((IPEndPoint)listener.LocalEndpoint).Port;
        _listeningPortTcs.TrySetResult(boundPort);
        Log.Info($"TCP Server started on port {boundPort}");

        try
        {
            while (!stoppingToken.IsCancellationRequested)
            {
                var client = await listener.AcceptTcpClientAsync(stoppingToken);
                _ = HandleClientAsync(client, stoppingToken);
            }
        }
        catch (OperationCanceledException)
        {
            Log.Info("TCP Server shutting down.");
        }
        finally
        {
            listener.Stop();
            foreach (var session in _clients.Values)
            {
                session.Dispose();
            }
            _clients.Clear();
        }
    }

    private async Task HandleClientAsync(TcpClient client, CancellationToken stoppingToken)
    {
        Log.Info("Client connected.");
        int? currentUserId = null;
        ClientSession? currentSession = null;

        try
        {
            using (client)
            using (var stream = client.GetStream())
            using (var reader = new StreamReader(stream))
            using (var writer = new StreamWriter(stream) { AutoFlush = true })
            using (var session = new ClientSession(writer))
            {
                currentSession = session;

                while (client.Connected && !stoppingToken.IsCancellationRequested)
                {
                    var line = await reader.ReadLineAsync(stoppingToken);
                    if (line == null)
                    {
                        break;
                    }

                    if (string.IsNullOrWhiteSpace(line))
                    {
                        continue;
                    }

                    var parts = line.Split(' ', StringSplitOptions.RemoveEmptyEntries);
                    var command = parts[0].ToUpperInvariant();

                    using var scope = _serviceProvider.CreateScope();
                    var userService = scope.ServiceProvider.GetRequiredService<IUserService>();
                    var gameService = scope.ServiceProvider.GetRequiredService<IGameService>();

                    if (command == "LOGIN")
                    {
                        if (parts.Length != 2)
                        {
                            await session.SendAsync("ERROR Usage: LOGIN <username>");
                            continue;
                        }

                        try
                        {
                            var username = parts[1];
                            var user = await userService.GetOrCreateUserAsync(username);

                            if (currentUserId.HasValue && currentUserId.Value != user.Id)
                            {
                                _clients.TryRemove(new KeyValuePair<int, ClientSession>(currentUserId.Value, session));
                            }

                            currentUserId = user.Id;
                            var game = await gameService.GetOrStartActiveGameAsync(user.Id);

                            _clients[user.Id] = session;
                            await session.SendAsync($"LOGGEDIN {user.Id} {game.Score} {game.DrawCount}");
                            Log.Info($"User {user.Username} (ID: {user.Id}) logged in.");
                        }
                        catch (ArgumentException ex)
                        {
                            await session.SendAsync($"ERROR {ex.Message}");
                        }
                    }
                    else if (command == "MOVE")
                    {
                        if (!currentUserId.HasValue)
                        {
                            await session.SendAsync("ERROR Please login first");
                            continue;
                        }

                        if (parts.Length != 2)
                        {
                            await session.SendAsync("ERROR Usage: MOVE <rock|paper|scissors>");
                            continue;
                        }

                        try
                        {
                            var response = await gameService.ProcessMoveAsync(currentUserId.Value, parts[1]);
                            await session.SendAsync(
                                $"RESULT {response.ServerMove} {response.Result} {response.CurrentScore} {response.DrawCount} {response.IsGameOver.ToString().ToLowerInvariant()}");

                            if (response.IsGameOver)
                            {
                                await BroadcastAsync("UPDATE_LEADERBOARD");
                            }
                        }
                        catch (ArgumentException ex)
                        {
                            await session.SendAsync($"ERROR {ex.Message}");
                        }
                    }
                    else if (command == "QUIT")
                    {
                        break;
                    }
                    else
                    {
                        await session.SendAsync("ERROR Unknown command");
                    }
                }
            }
        }
        catch (OperationCanceledException)
        {
            // Server shutting down
        }
        catch (IOException ex)
        {
            Log.Info($"Client connection closed: {ex.Message}");
        }
        catch (Exception ex)
        {
            Log.Error("Client handling error", ex);
        }
        finally
        {
            if (currentUserId.HasValue && currentSession != null)
            {
                _clients.TryRemove(new KeyValuePair<int, ClientSession>(currentUserId.Value, currentSession));
            }
            Log.Info("Client disconnected.");
        }
    }

    private async Task BroadcastAsync(string message)
    {
        foreach (var entry in _clients)
        {
            try
            {
                await entry.Value.SendAsync(message);
            }
            catch (Exception)
            {
                _clients.TryRemove(entry);
            }
        }
    }

    private sealed class ClientSession : IDisposable
    {
        private readonly StreamWriter _writer;
        private readonly SemaphoreSlim _writeLock = new(1, 1);

        public ClientSession(StreamWriter writer)
        {
            _writer = writer;
        }

        public async Task SendAsync(string message)
        {
            await _writeLock.WaitAsync();
            try
            {
                await _writer.WriteLineAsync(message);
            }
            finally
            {
                _writeLock.Release();
            }
        }

        public void Dispose()
        {
            _writeLock.Dispose();
        }
    }
}
