using Microsoft.AspNetCore.Mvc;
using Server.Host.Services;

namespace Server.Host.Controllers;

[ApiController]
[Route("api/[controller]")]
public class StatisticsController : ControllerBase
{
    private readonly IGameService _gameService;

    public StatisticsController(IGameService gameService)
    {
        _gameService = gameService;
    }

    [HttpGet("{userId}")]
    public async Task<IActionResult> GetUserStatistics(int userId)
    {
        var stats = await _gameService.GetUserStatisticsAsync(userId);
        return Ok(stats);
    }
}

[ApiController]
[Route("api/[controller]")]
public class LeaderboardController : ControllerBase
{
    private readonly IGameService _gameService;

    public LeaderboardController(IGameService gameService)
    {
        _gameService = gameService;
    }

    [HttpGet]
    public async Task<IActionResult> GetLeaderboard()
    {
        var leaderboard = await _gameService.GetLeaderboardAsync();
        return Ok(leaderboard);
    }
}