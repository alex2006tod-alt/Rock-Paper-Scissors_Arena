using Domain;
using Persistence;

namespace Server.Host.Services;

public class UserService : IUserService
{
    private readonly IUserRepository _userRepository;

    public UserService(IUserRepository userRepository)
    {
        _userRepository = userRepository;
    }

    public async Task<User> GetOrCreateUserAsync(string username)
    {
        var normalized = username?.Trim() ?? string.Empty;
        if (string.IsNullOrWhiteSpace(normalized) || normalized.Any(char.IsWhiteSpace))
        {
            throw new ArgumentException("Username must be non-empty and cannot contain spaces.", nameof(username));
        }

        var user = await _userRepository.GetByUsernameAsync(normalized);
        if (user == null)
        {
            user = await _userRepository.AddAsync(new User { Username = normalized });
        }
        return user;
    }

    public async Task<User?> GetUserByIdAsync(int id)
    {
        return await _userRepository.GetByIdAsync(id);
    }
}
