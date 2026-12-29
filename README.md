# Rock-Paper-Scissors Arena (Hybrid TCP + REST Client-Server)

A cross-language client-server game system combining a C# ASP.NET Core (.NET 10) backend with a Java 25 + JavaFX 21 desktop client. Real-time gameplay runs over a persistent custom TCP socket protocol with live multi-client leaderboard broadcasts, while player statistics and global rankings are served via ASP.NET Core REST APIs backed by zero-config SQLite and Entity Framework Core.

## Tech Stack

- **Backend:** C# (.NET 10), ASP.NET Core Web API, Swagger / OpenAPI UI (`Swashbuckle.AspNetCore`), Entity Framework Core (SQLite zero-config default), Async TCP Sockets (`TcpListener` + `BackgroundService`), `log4net`, xUnit
- **Desktop Client:** Java 25, JavaFX 21 (FXML + CSS), `java.net.http.HttpClient`, Jackson (`jackson-databind`), Maven, JUnit 5
- **CI:** GitHub Actions (`.github/workflows/ci.yml`) running `dotnet test` and `mvn test`

## Architecture & Protocol Flow

```mermaid
sequenceDiagram
    participant C1 as JavaFX Client 1
    participant C2 as JavaFX Client 2
    participant TCP as TcpGameServer (:5000)
    participant API as REST API (:5294)
    participant DB as SQLite (rps_arena.db)

    C1->>TCP: LOGIN alice
    TCP->>DB: GetOrCreateUser & Active Game
    TCP-->>C1: LOGGEDIN 1 0 0
    C1->>API: GET /api/Statistics/1 & /api/Leaderboard
    API->>DB: Query stats & completed games
    API-->>C1: JSON (UserStatistics & LeaderboardEntry[])

    C2->>TCP: LOGIN bob
    TCP-->>C2: LOGGEDIN 2 0 0

    C1->>TCP: MOVE rock
    TCP->>DB: Update active game
    TCP-->>C1: RESULT scissors win 1 0 false

    C1->>TCP: MOVE rock
    TCP->>DB: Mark game over & start new active game
    TCP-->>C1: RESULT paper lose 1 0 true
    TCP-->>C1: UPDATE_LEADERBOARD
    TCP-->>C2: UPDATE_LEADERBOARD

    C1->>API: GET /api/Leaderboard & /api/Statistics/1
    C2->>API: GET /api/Leaderboard
    API-->>C1: Updated JSON rankings & stats
    API-->>C2: Updated JSON rankings
```

## Project Structure

- **`Backend/`**
  - `Domain/` — Core entities (`User`, `Game`), move validation (`GameMoves`), and strongly-typed DTOs (`MoveResponse`, `UserStatisticsDto`, `LeaderboardEntryDto`).
  - `Persistence/` — `GameDbContext` (SQLite with unique username index) and repository abstractions (`IUserRepository`, `IGameRepository`).
  - `Server.Host/` — Hosts the `TcpGameServer` `BackgroundService` (port `5000`), REST controllers (`GET /api/Statistics/{userId}`, `GET /api/Leaderboard`), and Swagger UI in Development mode on port `5294`.
  - `Server.Tests/` — xUnit test suite covering all 9 Rock/Paper/Scissors outcomes, invalid move rejection, streaks/resets, SQLite persistence, and end-to-end TCP protocol broadcasts.
- **`Client/`**
  - `GameController`, `NetworkClient`, `ServerMessage`, `ApiJsonParser`, `ClientConfig`, `LeaderboardRow`, `game.fxml`, and `style.css`.
  - Features a live connection bar, disconnect/reconnect alerts, stat cards, color-coded win/draw/loss feedback, round history, and a sortable leaderboard `TableView`.
  - `GameLogicTest` — JUnit 5 suite testing TCP protocol parsing, Jackson DTO deserialization, timestamp formatting, and configuration loading.

## Quick Start (Zero-Config)

### Prerequisites
- .NET 10 SDK
- Java 25 JDK & Maven

### 1. Run the Backend
No external database setup is required — the server automatically creates `rps_arena.db` (SQLite) on startup:

```bash
cd Backend/Server.Host
dotnet run
```
- **REST API:** `http://localhost:5294`
- **Swagger UI (Development):** `http://localhost:5294/swagger`
- **TCP Game Server:** port `5000` (configurable via `TcpServer:Port` in `appsettings.json`)

### 2. Run the JavaFX Desktop Client
```bash
cd Client
mvn javafx:run
```
Optional connection overrides (precedence: defaults → `client.properties` → CLI args → `-D` system properties, or edit live in the app's Connection Bar):
```bash
mvn javafx:run -Djavafx.args="--host=localhost --port=5000 --api=http://localhost:5294/api"
```

## Running Automated Tests

```bash
# Backend xUnit suite (24 tests)
dotnet test Backend/MPP_Exam.slnx

# Desktop Client JUnit 5 suite (14 tests)
mvn -f Client/pom.xml test
```

## Live Demo (2-Client Screenshot)

> _Placeholder: Add a screenshot here showing two JavaFX clients connected simultaneously, with both leaderboard `TableView`s updating automatically via `UPDATE_LEADERBOARD` after a match finishes._
>
> `![Two JavaFX clients updating leaderboard in real time](docs/screenshot-two-clients.png)`
