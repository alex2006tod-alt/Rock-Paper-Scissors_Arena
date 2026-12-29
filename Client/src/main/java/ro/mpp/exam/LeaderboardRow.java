package ro.mpp.exam;

public record LeaderboardRow(
        int rank,
        String username,
        int finalScore,
        int drawCount,
        String formattedDate) {}
