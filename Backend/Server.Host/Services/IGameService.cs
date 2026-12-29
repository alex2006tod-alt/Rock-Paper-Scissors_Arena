using Domain;

namespace Server.Host.Services;

public interface IServerMoveGenerator
{
    string NextMove();
}

public interface IGameService
{
    Task<Game> GetOrStartActiveGameAsync(int userId);
    Task<MoveResponse> ProcessMoveAsync(int userId, string playerMove);
    Task<UserStatisticsDto> GetUserStatisticsAsync(int userId);
    Task<IEnumerable<LeaderboardEntryDto>> GetLeaderboardAsync();
}
