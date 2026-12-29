namespace Domain;

public class User
{
    public int Id { get; set; }
    public string Username { get; set; } = string.Empty;

    public ICollection<Game> Games { get; set; } = new List<Game>();
}