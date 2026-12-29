using Domain;

namespace Server.Host.Services;

public interface IGameService
{
    Task<Game> GetOrStartActiveGameAsync(int userId);
    Task<MoveResponse> ProcessMoveAsync(int userId, string playerMove);
    Task<object> GetUserStatisticsAsync(int userId);
    Task<IEnumerable<object>> GetLeaderboardAsync();
}