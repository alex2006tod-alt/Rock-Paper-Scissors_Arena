namespace Domain;

public class Game
{
    public int Id { get; set; }
    public int UserId { get; set; }
    public User User { get; set; } = null!;
    
    public int Score { get; set; }
    public int DrawCount { get; set; }
    public DateTime Timestamp { get; set; }
    public bool IsActive { get; set; }
}