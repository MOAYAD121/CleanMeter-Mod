using System.Collections.Concurrent;
using System.Diagnostics;
using System.Globalization;
using System.Runtime.InteropServices;
using System.Text;
using LibreHardwareMonitor.Hardware;
using Microsoft.Extensions.Logging;

#pragma warning disable CS8618 // Non-nullable field must contain a non-null value when exiting constructor.

namespace HardwareMonitor.PresentMon;

public class PresentMonPoller(ILogger logger)
{
    private const string NO_SELECTED_APP = "NONE";

    private static readonly HashSet<string> ownProcesses = new(StringComparer.OrdinalIgnoreCase)
    {
        "cleanmeterfork", "cleanmeter", "hardwaremonitor", "presentmon", "explorer", "dwm"
    };

    private readonly IHardware _hardware = new PresentMonHardware();
    private readonly ConcurrentDictionary<string, byte> _currentApps = new(StringComparer.OrdinalIgnoreCase);

    public PresentMonSensor Displayed { get; private set; }
    public PresentMonSensor Presented { get; private set; }
    public PresentMonSensor Frametime { get; private set; }
    public PresentMonSensor Fps { get; private set; }
    public IReadOnlyCollection<string> CurrentApps => _currentApps.Keys.ToArray();

    public Action? OnUpdateApps;

    private Process? _process;
    private volatile string _currentSelectedApp = NO_SELECTED_APP;
    private long _lastSampleTicks;
    private string? _foregroundApp;
    private long _foregroundCheckedTicks;

    // CSV columns are resolved from PresentMon's own header instead of being
    // hard-coded. PresentMon 2.x renamed several columns, and a build that
    // prints the 1.x layout must keep working too.
    private bool _headerSeen;
    private int _appColumn = -1;
    private int _frameTimeColumn = -1;
    private int _gpuTimeColumn = -1;
    private int _displayedTimeColumn = -1;
    private int _sampleLogCount;
    private int _errorLogCount;
    private int _rawLogCount;

    // PresentMon emits one row per presented frame. Keeping the last second of
    // frame durations gives the same stable FPS that RTSS and PresentMon's own
    // console statistics show, instead of 1000 / last-frame-time which
    // flickered by several FPS every poll.
    private readonly Queue<float> _frameTimes = new();
    private readonly object _frameTimesLock = new();
    private float _frameTimeSum;

    /// <summary>
    /// PresentMon's FrameTime column is the real duration of the frame that was
    /// just presented. CleanMeter shows exactly that value, so the overlay
    /// never displays a smoothed number that hides a stutter. The only filters
    /// are validity (a paused capture can emit zero) and the stale reset below.
    /// </summary>

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    private static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint processId);

    public async Task StartAsync(CancellationToken stoppingToken)
    {
        Displayed = new PresentMonSensor(_hardware, "displayed", 0, "Displayed Time (ms)");
        Presented = new PresentMonSensor(_hardware, "presented", 1, "GPU Time (ms)");
        Frametime = new PresentMonSensor(_hardware, "frametime", 2, "Frametime");
        Fps = new PresentMonSensor(_hardware, "fps", 3, "FPS");

        var presentMonPath = Path.Combine(AppContext.BaseDirectory, "presentmon", "presentmon.exe");
        if (!File.Exists(presentMonPath))
        {
            logger.LogWarning("PresentMon was not found at {Path}; FPS metrics will be unavailable", presentMonPath);
            return;
        }

        var filteredApps = string.Empty;
        var ignoredProcesses = Path.Combine(AppContext.BaseDirectory, "presentmon", "ignored-processes.txt");
        if (File.Exists(ignoredProcesses))
        {
            var text = await File.ReadAllLinesAsync(ignoredProcesses, stoppingToken);
            filteredApps = string.Join(" ", text
                .Where(x => !string.IsNullOrWhiteSpace(x))
                .Select(x => $"--exclude {x.Trim()}"));
        }

        await TerminateCurrentPresentMonAsync();

        var processStartInfo = new ProcessStartInfo
        {
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            UseShellExecute = false,
            WorkingDirectory = AppContext.BaseDirectory,
            FileName = presentMonPath,
            // PresentMon writes UTF-8. Decoding with the OEM code page turned a
            // possible UTF-8 BOM into "ï»¿" and hid the Application header.
            StandardOutputEncoding = Encoding.UTF8,
            Arguments =
                // The overlay only needs FrameTime. Input, GPU-work and
                // display tracking add a large amount of ETW traffic (a
                // gaming mouse alone can emit thousands of Win32k events per
                // second) and PresentMon then loses frame events, leaving FPS
                // at "—". Disabling the three unneeded trackers keeps the
                // capture stable and cheaper.
                // The default circular buffer holds 2048 present events. A
                // fast game (or a menu running without vsync) overflows it in
                // about a second, and PresentMon then reports "overflowed
                // present events" and silently undercounts frames, which makes
                // the FPS reading too low. 65536 events is a few megabytes and
                // keeps the capture lossless.
                $"--stop_existing_session --no_console_stats --output_stdout " +
                $"--set_circular_buffer_size 65536 " +
                $"--no_track_gpu --no_track_display --no_track_input " +
                $"--session_name HardwareMonitor {filteredApps}",
        };

        logger.LogInformation("Starting PresentMon process with {Arguments}", processStartInfo.Arguments);

        _process = new Process { StartInfo = processStartInfo };
        _process.OutputDataReceived += (_, args) => ParseData(args.Data);
        _process.ErrorDataReceived += (_, args) =>
        {
            if (string.IsNullOrWhiteSpace(args.Data))
            {
                return;
            }

            // PresentMon reports "no frames captured", lost ETW events and
            // privilege problems on stderr. Those lines are the only clue when
            // FPS stays at "—", so keep the first few in the normal log.
            if (Interlocked.Increment(ref _errorLogCount) <= 10)
            {
                logger.LogInformation("PresentMon: {Message}", args.Data);
            }
            else
            {
                logger.LogDebug("PresentMon: {Message}", args.Data);
            }
        };

        _process.Start();
        _process.BeginOutputReadLine();
        _process.BeginErrorReadLine();

        _ = RefreshAppsLoopAsync(stoppingToken);
        _ = ResetStaleLoopAsync(stoppingToken);

        try
        {
            await _process.WaitForExitAsync(stoppingToken);
        }
        catch (OperationCanceledException)
        {
            // normal shutdown
        }
        catch (Exception ex)
        {
            logger.LogWarning(ex, "PresentMon stopped unexpectedly");
        }
    }

    public void Stop()
    {
        try
        {
            if (_process is { HasExited: false })
            {
                _process.Kill(true);
            }
        }
        catch (Exception ex)
        {
            logger.LogDebug(ex, "Could not stop PresentMon cleanly");
        }
    }

    private void ParseData(string? line)
    {
        if (string.IsNullOrWhiteSpace(line))
        {
            return;
        }

        try
        {
            if (_rawLogCount < 8)
            {
                _rawLogCount++;
                logger.LogInformation(
                    "PresentMon raw line {Index}{Bom}: {Line}",
                    _rawLogCount,
                    line.Length > 0 && line[0] == '\uFEFF' ? " (UTF-8 BOM)" : string.Empty,
                    line);
            }

            var parts = line.Split(',');

            // PresentMon writes the CSV header before the first frame. Reading
            // the column positions from that header keeps this parser working
            // with both the 2.x layout (FrameTime/GPUTime/DisplayedTime) and the
            // 1.x layout (msBetweenPresents/msGPUActive/msUntilDisplayed).
            if (!_headerSeen && TryReadHeader(parts, line))
            {
                _headerSeen = true;
                return;
            }

            if (!_headerSeen || _appColumn < 0 || _appColumn >= parts.Length)
            {
                return;
            }

            var app = CleanPart(parts[_appColumn]);
            if (string.IsNullOrWhiteSpace(app) ||
                string.Equals(app, "Application", StringComparison.OrdinalIgnoreCase))
            {
                return;
            }

            _currentApps.TryAdd(app, 0);

            if (_sampleLogCount < 3)
            {
                _sampleLogCount++;
                logger.LogInformation("PresentMon sample: {Line}", line.Trim());
            }

            if (_currentSelectedApp != NO_SELECTED_APP &&
                !string.Equals(_currentSelectedApp, app, StringComparison.OrdinalIgnoreCase))
            {
                return;
            }

            // In automatic mode PresentMon reports every presenting process,
            // including the desktop and background helpers. Only the window
            // the user is actually looking at should drive the FPS counter.
            if (_currentSelectedApp == NO_SELECTED_APP && !IsForegroundApp(app))
            {
                return;
            }

            if (TryReadMetric(parts, _frameTimeColumn, out var frameTime))
            {
                // A paused or stalled capture can emit zero or an absurd value;
                // both would poison the average and the derived FPS.
                if (frameTime > 0.01f && frameTime < 5000f)
                {
                    Frametime.Value = frameTime;
                    UpdateFps(frameTime);
                    Interlocked.Exchange(ref _lastSampleTicks, Environment.TickCount64);
                }
            }

            if (TryReadMetric(parts, _gpuTimeColumn, out var gpuTime))
            {
                Presented.Value = gpuTime;
            }

            if (TryReadMetric(parts, _displayedTimeColumn, out var displayed))
            {
                // DisplayedTime is how long the frame stayed on screen, not a
                // frame count. "NA" (dropped/not displayed) is ignored.
                Displayed.Value = displayed;
            }
        }
        catch (Exception ex)
        {
            logger.LogDebug(ex, "Could not parse PresentMon line");
        }
    }

    private bool TryReadHeader(string[] parts, string line)
    {
        var appColumn = Array.FindIndex(
            parts,
            part => CleanPart(part).Equals("Application", StringComparison.OrdinalIgnoreCase));
        var processColumn = Array.FindIndex(
            parts,
            part => CleanPart(part).Equals("ProcessID", StringComparison.OrdinalIgnoreCase));
        if (appColumn < 0 || processColumn < 0)
        {
            return false;
        }

        _appColumn = appColumn;
        _frameTimeColumn = FindColumn(parts, "FrameTime", "MsBetweenPresents");
        _gpuTimeColumn = FindColumn(parts, "GPUTime", "MsGPUTime", "msGPUActive");
        _displayedTimeColumn = FindColumn(parts, "DisplayedTime", "MsUntilDisplayed", "msUntilDisplayed");

        logger.LogInformation("PresentMon CSV header ({Columns} columns): {Header}", parts.Length, line.Trim());
        if (_frameTimeColumn < 0)
        {
            logger.LogWarning("PresentMon did not expose a frame-time column; FPS will stay unavailable");
        }

        return true;
    }

    private static string CleanPart(string value) =>
        value.Trim().TrimStart('\uFEFF').Trim();

    private static int FindColumn(string[] parts, params string[] names)
    {
        foreach (var name in names)
        {
            var index = Array.FindIndex(
                parts,
                part => CleanPart(part).Equals(name, StringComparison.OrdinalIgnoreCase));
            if (index >= 0)
            {
                return index;
            }
        }

        return -1;
    }

    private static bool TryReadMetric(string[] parts, int column, out float value)
    {
        value = 0f;
        return column >= 0 &&
               column < parts.Length &&
               float.TryParse(
                   parts[column],
                   NumberStyles.Float,
                   CultureInfo.InvariantCulture,
                   out value) &&
               float.IsFinite(value);
    }

    private void UpdateFps(float frameTime)
    {
        lock (_frameTimesLock)
        {
            _frameTimes.Enqueue(frameTime);
            _frameTimeSum += frameTime;

            // Keep roughly one second of frames. This matches the window RTSS
            // and PresentMon's console use, so both programs show the same
            // number.
            while (_frameTimes.Count > 1 && _frameTimeSum - _frameTimes.Peek() >= 1000f)
            {
                _frameTimeSum -= _frameTimes.Dequeue();
            }

            if (Fps != null && _frameTimeSum > 0f)
            {
                Fps.Value = _frameTimes.Count * 1000f / _frameTimeSum;
            }
        }
    }

    private void ResetSamples()
    {
        if (Frametime != null) Frametime.Value = 0;
        if (Displayed != null) Displayed.Value = 0;
        if (Presented != null) Presented.Value = 0;
        if (Fps != null) Fps.Value = 0;
        lock (_frameTimesLock)
        {
            _frameTimes.Clear();
            _frameTimeSum = 0f;
        }
        Interlocked.Exchange(ref _lastSampleTicks, 0);
    }

    public void SetSelectedApp(string appName)
    {
        var next = string.Equals(appName, "Auto", StringComparison.OrdinalIgnoreCase)
            ? NO_SELECTED_APP
            : appName;
        if (!string.Equals(_currentSelectedApp, next, StringComparison.OrdinalIgnoreCase))
        {
            ResetSamples();
            _foregroundApp = null;
            _foregroundCheckedTicks = 0;
        }
        _currentSelectedApp = next;
    }

    private bool IsForegroundApp(string app)
    {
        var now = Environment.TickCount64;
        if (now - _foregroundCheckedTicks > 400)
        {
            _foregroundApp = ReadForegroundProcessName();
            _foregroundCheckedTicks = now;
        }

        if (string.IsNullOrWhiteSpace(_foregroundApp))
        {
            return false;
        }

        // Never let CleanMeter itself (or its own monitor) drive the FPS
        // counter. The settings window presents roughly once per second, which
        // used to show up as a fake "1 fps" while no game was running.
        var foregroundName = Path.GetFileNameWithoutExtension(_foregroundApp);
        if (ownProcesses.Contains(foregroundName))
        {
            return false;
        }

        return string.Equals(app, _foregroundApp, StringComparison.OrdinalIgnoreCase) ||
               string.Equals(
                   Path.GetFileNameWithoutExtension(app),
                   Path.GetFileNameWithoutExtension(_foregroundApp),
                   StringComparison.OrdinalIgnoreCase);
    }

    private static string? ReadForegroundProcessName()
    {
        try
        {
            var handle = GetForegroundWindow();
            if (handle == IntPtr.Zero)
            {
                return null;
            }

            GetWindowThreadProcessId(handle, out var processId);
            if (processId == 0)
            {
                return null;
            }

            using var process = Process.GetProcessById((int)processId);
            var name = process.ProcessName;
            return name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase) ? name : name + ".exe";
        }
        catch
        {
            return null;
        }
    }

    /**
     * PresentMon only emits a line when a frame is presented. If the game is
     * closed, minimised or alt-tabbed, the last frame time used to stay in the
     * sensor forever and the overlay showed a frozen FPS value.
     */
    private async Task ResetStaleLoopAsync(CancellationToken cancellationToken)
    {
        try
        {
            while (!cancellationToken.IsCancellationRequested)
            {
                await Task.Delay(500, cancellationToken);
                var last = Interlocked.Read(ref _lastSampleTicks);
                if (last != 0 && Environment.TickCount64 - last > 2000)
                {
                    ResetSamples();
                }
            }
        }
        catch (OperationCanceledException)
        {
            // normal shutdown
        }
    }

    private async Task TerminateCurrentPresentMonAsync()
    {
        var presentMonPath = Path.Combine(AppContext.BaseDirectory, "presentmon", "presentmon.exe");
        if (!File.Exists(presentMonPath))
        {
            return;
        }

        try
        {
            var processStartInfo = new ProcessStartInfo
            {
                CreateNoWindow = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true,
                UseShellExecute = false,
                WorkingDirectory = AppContext.BaseDirectory,
                FileName = presentMonPath,
                Arguments =
                    "--terminate_existing_session --no_console_stats --output_stdout --session_name HardwareMonitor",
            };

            using var process = new Process { StartInfo = processStartInfo };
            process.Start();
            await process.WaitForExitAsync().WaitAsync(TimeSpan.FromSeconds(5));
        }
        catch (Exception ex)
        {
            logger.LogDebug(ex, "Could not terminate a previous PresentMon session");
        }
    }

    private async Task RefreshAppsLoopAsync(CancellationToken cancellationToken)
    {
        try
        {
            while (!cancellationToken.IsCancellationRequested)
            {
                await Task.Delay(10_000, cancellationToken);
                OnUpdateApps?.Invoke();
                _currentApps.Clear();
            }
        }
        catch (OperationCanceledException)
        {
            // normal shutdown
        }
    }
}
