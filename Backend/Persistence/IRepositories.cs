using Domain;

namespace Persistence;

public interface IUserRepository
{
    Task<User?> GetByUsernameAsync(string username);
    Task<User> AddAsync(User user);
    Task<User?> GetByIdAsync(int id);
}

public interface IGameRepository
{
    Task<Game?> GetActiveGameForUserAsync(int userId);
    Task<Game> AddAsync(Game game);
    Task UpdateAsync(Game game);
    Task<IEnumerable<Game>> GetCompletedGamesAsync();
    Task<IEnumerable<Game>> GetCompletedGamesByUserAsync(int userId);
}