using Domain;

namespace Server.Host.Services;

public interface IUserService
{
    Task<User> GetOrCreateUserAsync(string username);
    Task<User?> GetUserByIdAsync(int id);
}