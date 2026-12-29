using Microsoft.EntityFrameworkCore;
using Persistence;
using Server.Host.Services;
using Xunit;

namespace Server.Tests;

public class UserServiceTests : IDisposable
{
    private readonly GameDbContext _dbContext;
    private readonly UserService _userService;

    public UserServiceTests()
    {
        var options = new DbContextOptionsBuilder<GameDbContext>()
            .UseInMemoryDatabase(databaseName: $"UserServiceTests_{Guid.NewGuid()}")
            .Options;
        _dbContext = new GameDbContext(options);
        _userService = new UserService(new UserRepository(_dbContext));
    }

    public void Dispose()
    {
        _dbContext.Dispose();
    }

    [Fact]
    public async Task GetOrCreateUserAsync_CreatesAndReusesUser()
    {
        var created = await _userService.GetOrCreateUserAsync("  alice  ");
        var fetched = await _userService.GetOrCreateUserAsync("alice");

        Assert.Equal("alice", created.Username);
        Assert.Equal(created.Id, fetched.Id);
    }

    [Theory]
    [InlineData("")]
    [InlineData("   ")]
    [InlineData("alice smith")]
    public async Task GetOrCreateUserAsync_RejectsInvalidUsernames(string invalidUsername)
    {
        await Assert.ThrowsAsync<ArgumentException>(() => _userService.GetOrCreateUserAsync(invalidUsername));
    }
}
