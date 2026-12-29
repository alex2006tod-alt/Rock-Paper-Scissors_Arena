using Domain;
using Microsoft.EntityFrameworkCore;

namespace Persistence;

public class UserRepository : IUserRepository
{
    private readonly GameDbContext _context;

    public UserRepository(GameDbContext context)
    {
        _context = context;
    }

    public async Task<User?> GetByUsernameAsync(string username)
    {
        return await _context.Users.FirstOrDefaultAsync(u => u.Username == username);
    }

    public async Task<User> AddAsync(User user)
    {
        await _context.Users.AddAsync(user);
        await _context.SaveChangesAsync();
        return user;
    }

    public async Task<User?> GetByIdAsync(int id)
    {
        return await _context.Users.FindAsync(id);
    }
}

public class GameRepository : IGameRepository
{
    private readonly GameDbContext _context;

    public GameRepository(GameDbContext context)
    {
        _context = context;
    }

    public async Task<Game?> GetActiveGameForUserAsync(int userId)
    {
        return await _context.Games.FirstOrDefaultAsync(g => g.UserId == userId && g.IsActive);
    }

    public async Task<Game> AddAsync(Game game)
    {
        await _context.Games.AddAsync(game);
        await _context.SaveChangesAsync();
        return game;
    }

    public async Task UpdateAsync(Game game)
    {
        _context.Games.Update(game);
        await _context.SaveChangesAsync();
    }

    public async Task<IEnumerable<Game>> GetCompletedGamesAsync()
    {
        return await _context.Games.Include(g => g.User)
            .Where(g => !g.IsActive)
            .OrderByDescending(g => g.Score)
            .ThenByDescending(g => g.DrawCount)
            .ThenByDescending(g => g.Timestamp)
            .ToListAsync();
    }

    public async Task<IEnumerable<Game>> GetCompletedGamesByUserAsync(int userId)
    {
        return await _context.Games
            .Where(g => g.UserId == userId && !g.IsActive)
            .ToListAsync();
    }
}