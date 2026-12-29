using log4net;
using log4net.Config;
using Microsoft.EntityFrameworkCore;
using Persistence;
using Server.Host.Network;
using Server.Host.Services;

var builder = WebApplication.CreateBuilder(args);

var logConfigPath = Path.Combine(AppContext.BaseDirectory, "log4net.config");
if (File.Exists(logConfigPath))
{
    XmlConfigurator.Configure(new FileInfo(logConfigPath));
}

var log = LogManager.GetLogger(typeof(Program));
log.Info("Starting application...");

builder.Services.AddControllers();
builder.Services.AddEndpointsApiExplorer();

builder.Services.AddDbContext<GameDbContext>(options =>
    options.UseSqlServer(builder.Configuration.GetConnectionString("DefaultConnection")));

builder.Services.AddSingleton<IServerMoveGenerator, RandomServerMoveGenerator>();
builder.Services.AddScoped<IUserRepository, UserRepository>();
builder.Services.AddScoped<IGameRepository, GameRepository>();
builder.Services.AddScoped<IUserService, UserService>();
builder.Services.AddScoped<IGameService, GameService>();
builder.Services.AddHostedService<TcpGameServer>();

var app = builder.Build();

app.UseAuthorization();
app.MapControllers();

app.Run();
