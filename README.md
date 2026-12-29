# Rock-Paper-Scissors Arena (Hybrid TCP + REST Client-Server)

A cross-language client-server game system combining a C# ASP.NET Core backend with a JavaFX desktop client. Gameplay runs over a persistent custom TCP socket protocol with live leaderboard broadcasts, while player statistics and global leaderboards are served via REST APIs backed by SQL Server and Entity Framework Core.

## Tech Stack

- **Backend:** C# (.NET 10), ASP.NET Core Web API, Entity Framework Core (Code-First Migrations), SQL Server, Async TCP Sockets (`TcpListener`), `log4net`
- **Desktop Client:** Java 25, JavaFX 21 (FXML), `java.net.http.HttpClient`, Maven, JUnit 5

## Key Features & Architecture

- **Clean Layered Backend (`Backend/`):**
  - `Domain/` — Core entities (`User`, `Game`) and move/result DTOs (`MoveModels`).
  - `Persistence/` — `GameDbContext`, EF Core migrations, and repository abstractions (`IUserRepository`, `IGameRepository`).
  - `Server.Host/` — Hosts both the async **`TcpGameServer`** (port `5000`) and ASP.NET Core REST controllers (`GET /api/Statistics/{userId}`, `GET /api/Leaderboard`) on port `5294`.
- **Real-Time TCP Protocol & Broadcasts:**
  - Supports `LOGIN <username>`, `MOVE <rock|paper|scissors>`, and `QUIT` commands with per-client `IServiceScope` DI resolution.
  - Automatically broadcasts `UPDATE_LEADERBOARD` to all connected clients whenever a game ends.
- **JavaFX Desktop Client (`Client/`):**
  - Asynchronous socket reader (`NetworkClient`) paired with `HttpClient` REST calls to display live scores, draw streaks, personal stats, and global leaderboard rankings.

## How to Build & Run

### Prerequisites
- .NET 10 SDK & SQL Server
- Java 25 JDK & Maven

### 1. Configure Database & Run the Backend
Update `ConnectionStrings:DefaultConnection` in `Backend/Server.Host/appsettings.json`, apply EF Core migrations, and start the host:

```bash
cd Backend/Server.Host
dotnet ef database update --project ../Persistence
dotnet run
```
- HTTP REST API listens on `http://localhost:5294`
- TCP Game Server listens on port `5000`

### 2. Run the JavaFX Desktop Client
```bash
cd Client
mvn javafx:run
```
Enter a username and click **Login** to start playing against the server.
