using log4net;
using log4net.Config;
using Microsoft.EntityFrameworkCore;
using Persistence;
using Server.Host.Network;
using Server.Host.Services;

var builder = WebApplication.CreateBuilder(args);


XmlConfigurator.Configure(new FileInfo("log4net.config"));
var log = LogManager.GetLogger(typeof(Program));
log.Info("Starting application...");


builder.Services.AddControllers();
builder.Services.AddEndpointsApiExplorer();


builder.Services.AddDbContext<GameDbContext>(options =>
    options.UseSqlServer(builder.Configuration.GetConnectionString("DefaultConnection")));


builder.Services.AddScoped<IUserRepository, UserRepository>();
builder.Services.AddScoped<IGameRepository, GameRepository>();


builder.Services.AddScoped<IUserService, UserService>();
builder.Services.AddScoped<IGameService, GameService>();

var app = builder.Build();


if (app.Environment.IsDevelopment())
{
}

app.UseAuthorization();
app.MapControllers();


var tcpPort = builder.Configuration.GetValue<int>("TcpServer:Port");
var tcpServer = new TcpGameServer(tcpPort, app.Services);
tcpServer.Start();

app.Run();