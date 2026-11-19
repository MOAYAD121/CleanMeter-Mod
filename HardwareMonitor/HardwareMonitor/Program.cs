using System.Text;
using HardwareMonitor.Monitor;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Serilog;
using Serilog.Events;

Console.OutputEncoding = Encoding.UTF8;
Console.InputEncoding = Encoding.UTF8;

var logDirectory = Environment.GetEnvironmentVariable("CLEANMETER_LOG_DIR");
if (string.IsNullOrWhiteSpace(logDirectory))
{
    logDirectory = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "CleanMeterFork", "logs", "HardwareMonitor");
}

Directory.CreateDirectory(logDirectory);

Log.Logger = new LoggerConfiguration()
    .MinimumLevel.Information()
    .MinimumLevel.Override("Microsoft", LogEventLevel.Warning)
    .Enrich.FromLogContext()
    .WriteTo.File(
        Path.Combine(logDirectory, "HardwareMonitor-.log"),
        rollingInterval: RollingInterval.Day,
        retainedFileCountLimit: 7,
        fileSizeLimitBytes: 5 * 1024 * 1024,
        rollOnFileSizeLimit: true,
        outputTemplate: "[{Timestamp:yyyy-MM-dd HH:mm:ss.fff}] [{Level}] {Message}{NewLine}{Exception}")
    .WriteTo.Console()
    .CreateLogger();

try
{
    Log.Information("CleanMeter HardwareMonitor starting. Base directory: {BaseDirectory}", AppContext.BaseDirectory);

    var builder = Host.CreateDefaultBuilder(args)
        .ConfigureServices(services => services.AddHostedService<MonitorPoller>())
        .UseWindowsService()
        .UseSerilog(Log.Logger, dispose: true);

    var host = builder.Build();
    await host.RunAsync();
    return 0;
}
catch (Exception ex)
{
    Log.Fatal(ex, "HardwareMonitor terminated unexpectedly");
    return 1;
}
finally
{
    await Log.CloseAndFlushAsync();
}
