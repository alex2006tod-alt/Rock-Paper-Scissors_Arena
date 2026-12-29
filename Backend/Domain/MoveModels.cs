namespace Domain;

public class MoveRequest
{
    public string Move { get; set; } = string.Empty; 
}

public class MoveResponse
{
    public string ServerMove { get; set; } = string.Empty;
    public string Result { get; set; } = string.Empty; 
    public int CurrentScore { get; set; }
    public int DrawCount { get; set; }
    public bool IsGameOver { get; set; }
}
