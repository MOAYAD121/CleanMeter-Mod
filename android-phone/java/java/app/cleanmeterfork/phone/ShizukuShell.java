package app.cleanmeterfork.phone;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/**
 * Optional Shizuku bridge.
 *
 * A normal app cannot read the system-wide CPU counters in /proc/stat and is
 * not allowed to ask SurfaceFlinger for another app's frame timestamps. Both
 * become readable when Shizuku — started once over ADB or with root — lends
 * this app its shell identity. Everything here fails soft: without Shizuku the
 * panel keeps working with the values a normal app can read and shows a dash
 * where a number is not available, never a guess.
 */
final class ShizukuShell {

    static final String MANAGER_PACKAGE = "moe.shizuku.privileged.api";

    /** Request code for the Shizuku permission dialog (only echoed back). */
    static final int REQUEST_CODE = 0x5348;

    private static final int MAX_OUTPUT = 256 * 1024;
    private static final long COMMAND_TIMEOUT_MS = 5000L;
    private static final String SPLIT = "@@CLEANMETER@@";

    private ShizukuShell() {
    }

    static boolean installed(Context context) {
        if (context == null) {
            return false;
        }
        try {
            context.getPackageManager().getPackageInfo(MANAGER_PACKAGE, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean alive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Shizuku older than v11 has no permission model we can use. */
    static boolean supported() {
        try {
            return alive() && !Shizuku.isPreV11();
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean granted() {
        try {
            return supported()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** True when Shizuku itself runs as root (Sui or "start with root"). */
    static boolean root() {
        try {
            return alive() && Shizuku.getUid() == 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void request() {
        try {
            Shizuku.requestPermission(REQUEST_CODE);
        } catch (Throwable ignored) {
            // Shizuku is not running; the card tells the user to start it.
        }
    }

    /**
     * Runs one shell command with Shizuku's identity and returns its stdout,
     * or null when the binder, the permission or the process is missing.
     *
     * The read happens on a worker thread so a command that never closes its
     * stream cannot freeze the panel; the process is destroyed on timeout.
     */
    static String run(String command, long timeoutMillis) {
        final ByteArrayOutputStream output = new ByteArrayOutputStream(4096);
        final IRemoteProcess[] handle = new IRemoteProcess[1];

        Thread worker = new Thread(() -> {
            InputStream stream = null;
            try {
                IBinder binder = Shizuku.getBinder();
                if (binder == null) {
                    return;
                }
                IShizukuService service = IShizukuService.Stub.asInterface(binder);
                if (service == null) {
                    return;
                }
                IRemoteProcess process = service.newProcess(
                        new String[]{"/system/bin/sh", "-c", command}, null, null);
                if (process == null) {
                    return;
                }
                handle[0] = process;
                ParcelFileDescriptor descriptor = process.getInputStream();
                if (descriptor == null) {
                    return;
                }
                stream = new ParcelFileDescriptor.AutoCloseInputStream(descriptor);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = stream.read(buffer)) != -1) {
                    synchronized (output) {
                        int room = MAX_OUTPUT - output.size();
                        if (room <= 0) {
                            break;
                        }
                        output.write(buffer, 0, Math.min(read, room));
                    }
                }
            } catch (Throwable ignored) {
                // Denied permission, dead binder, killed server: report nothing.
            } finally {
                closeQuietly(stream);
            }
        }, "shizuku-command");
        worker.setDaemon(true);
        worker.start();
        try {
            worker.join(timeoutMillis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }

        IRemoteProcess process = handle[0];
        if (process != null) {
            try {
                process.destroy();
            } catch (Throwable ignored) {
            }
        }
        synchronized (output) {
            return output.size() == 0 ? null
                    : new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void closeQuietly(InputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Readings
    // ------------------------------------------------------------------

    static final class Reading {
        boolean granted;
        boolean root;
        double cpuPercent = Double.NaN;
        double fps = Double.NaN;
        /** Average frame interval in milliseconds, measured on the same frames. */
        double frameTimeMs = Double.NaN;
        /** Panel refresh period reported by SurfaceFlinger, if available. */
        double refreshPeriodMs = Double.NaN;
        String packageName;
        /** How the frame rate was obtained, e.g. "SurfaceView" or "window". */
        String source;
    }

    /**
     * Keeps the tiny bit of state a reading needs (previous /proc/stat totals)
     * so each poll can report a real percentage. One instance per caller; it is
     * only ever touched from that caller's worker thread.
     */
    static final class Sampler {

        private long lastTotal = -1L;
        private long lastIdle = -1L;
        private String cachedPackage;
        private String cachedLayer;

        /** CPU load only: one command, used by the app screen. */
        double sampleCpu() {
            if (!granted()) {
                return Double.NaN;
            }
            String stat = run("cat /proc/stat", 2500L);
            return applyCpu(firstLine(stat));
        }

        /** CPU load, foreground app and its real frame rate. */
        Reading sample() {
            Reading reading = new Reading();
            reading.granted = granted();
            reading.root = root();
            if (!reading.granted) {
                return reading;
            }

            String output = run("cat /proc/stat | head -1; echo " + SPLIT
                    + "; dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'",
                    COMMAND_TIMEOUT_MS);
            if (output == null) {
                return reading;
            }
            int split = output.indexOf(SPLIT);
            String stat = split < 0 ? output : output.substring(0, split);
            String activity = split < 0 ? null : output.substring(split + SPLIT.length());
            reading.cpuPercent = applyCpu(firstLine(stat));

            String pkg = foregroundPackage(activity);
            reading.packageName = pkg;
            if (pkg == null) {
                return reading;
            }

            if (!pkg.equals(cachedPackage)) {
                cachedPackage = pkg;
                cachedLayer = null;
            }

            if (cachedLayer == null) {
                String list = run("dumpsys SurfaceFlinger --list | grep -F '"
                        + pkg + "/' | head -40", COMMAND_TIMEOUT_MS);
                cachedLayer = pickLayer(pkg, list);
            }
            if (cachedLayer == null) {
                return reading;
            }

            String latency = run("dumpsys SurfaceFlinger --latency '" + cachedLayer + "'",
                    COMMAND_TIMEOUT_MS);
            FrameStats stats = frameStats(latency);
            if (stats != null) {
                reading.fps = stats.fps;
                reading.frameTimeMs = stats.frameTimeMs;
                reading.refreshPeriodMs = stats.refreshPeriodMs;
            }
            reading.source = cachedLayer.contains("SurfaceView") ? "SurfaceView" : "window";
            if (Double.isNaN(reading.fps)) {
                // The layer may have been recycled (activity restart, rotation);
                // resolve it again on the next poll instead of showing a stale 0.
                cachedLayer = null;
            }
            return reading;
        }

        private double applyCpu(String line) {
            long[] jiffies = parseCpuLine(line);
            if (jiffies == null) {
                return Double.NaN;
            }
            double percent = Double.NaN;
            if (lastTotal > 0 && jiffies[0] > lastTotal) {
                long total = jiffies[0] - lastTotal;
                long idle = jiffies[1] - lastIdle;
                if (total > 0) {
                    percent = 100.0 * (total - idle) / total;
                    if (percent < 0) {
                        percent = 0;
                    } else if (percent > 100) {
                        percent = 100;
                    }
                }
            }
            lastTotal = jiffies[0];
            lastIdle = jiffies[1];
            return percent;
        }
    }

    // ------------------------------------------------------------------
    // Parsing
    // ------------------------------------------------------------------

    private static String firstLine(String value) {
        if (value == null) {
            return null;
        }
        int end = value.indexOf('\n');
        return (end < 0 ? value : value.substring(0, end)).trim();
    }

    /** @return {total, idle} jiffies of the aggregate "cpu" line, or null. */
    static long[] parseCpuLine(String line) {
        if (line == null || !line.startsWith("cpu ")) {
            return null;
        }
        String[] parts = line.trim().split("\\s+");
        if (parts.length < 5) {
            return null;
        }
        long total = 0;
        for (int i = 1; i < parts.length; i++) {
            total += parseLong(parts[i]);
        }
        long idle = parseLong(parts[4]) + (parts.length > 5 ? parseLong(parts[5]) : 0);
        return new long[]{total, idle};
    }

    /**
     * "    topResumedActivity=ActivityRecord{5b16477 u0 app.cleanmeterfork.phone/.MainActivity t31}"
     * becomes "app.cleanmeterfork.phone".
     */
    static String foregroundPackage(String dumpsys) {
        if (dumpsys == null || dumpsys.isEmpty()) {
            return null;
        }
        int slash = dumpsys.indexOf('/');
        if (slash <= 0) {
            return null;
        }
        int start = slash;
        while (start > 0) {
            char c = dumpsys.charAt(start - 1);
            if (Character.isLetterOrDigit(c) || c == '.' || c == '_') {
                start--;
            } else {
                break;
            }
        }
        String pkg = dumpsys.substring(start, slash);
        return pkg.indexOf('.') < 0 ? null : pkg;
    }

    private static final String ACTIVITY_CLASS = "[A-Za-z0-9_.$]+";

    /**
     * Picks the layer SurfaceFlinger keeps frame timestamps for. A game draws
     * into a SurfaceView, so that layer is preferred over the activity window;
     * otherwise the newest matching window layer wins.
     */
    static String pickLayer(String pkg, String list) {
        if (pkg == null || list == null || list.isEmpty()) {
            return null;
        }
        String quoted = Pattern.quote(pkg);
        String activity = "/" + ACTIVITY_CLASS;
        // The package must appear inside the brackets too: a SurfaceView layer
        // of a different app must never be picked just because it is a
        // SurfaceView.
        Pattern pattern = Pattern.compile(
                "(SurfaceView\\[[^\\]]*" + quoted + activity + "\\](?:\\([^)]*\\))?|"
                        + "VRI\\[[^\\]]*" + quoted + activity + "\\]|"
                        + quoted + activity + ")#(\\d+)");
        String best = null;
        int bestScore = -1;
        int bestId = -1;
        Matcher matcher = pattern.matcher(list);
        while (matcher.find()) {
            String name = matcher.group(1);
            int id = (int) parseLong(matcher.group(2));
            int score = name.startsWith("SurfaceView") ? 2 : 1;
            if (score > bestScore || (score == bestScore && id > bestId)) {
                best = name + "#" + id;
                bestScore = score;
                bestId = id;
            }
        }
        return best;
    }

    /**
     * Everything the frame timestamps can tell: how many frames the foreground
     * app really presented, its frame rate, its average frame interval and the
     * panel's refresh period.
     */
    static final class FrameStats {
        int frames;
        double fps = Double.NaN;
        double frameTimeMs = Double.NaN;
        double medianFrameTimeMs = Double.NaN;
        double refreshPeriodMs = Double.NaN;
        boolean measured;
    }

    /**
     * Parses `dumpsys SurfaceFlinger --latency <layer>`.
     *
     * The first line is the display refresh period in nanoseconds; every
     * following line is "desired present, actual present, frame ready" also in
     * nanoseconds. Zero rows are unused history slots. NaN means "could not
     * measure", 0 means the foreground app truly drew nothing in that window.
     *
     * The frame rate and the frame time come from the same timestamps, so the
     * two numbers can never contradict each other: the rate is the number of
     * intervals divided by the time they span, the frame time its reciprocal.
     * A median interval is added to keep a single hitch from skewing the
     * summary beyond what the rate itself already reflects.
     */
    static FrameStats frameStats(String latency) {
        if (latency == null) {
            return null;
        }
        String[] lines = latency.split("\n");
        if (lines.length < 2) {
            return null;
        }
        FrameStats stats = new FrameStats();
        long period = parseLong(lines[0]);
        if (period > 0 && period < 100_000_000L) {
            stats.refreshPeriodMs = period / 1_000_000.0;
        }

        long now = System.nanoTime();
        long windowStart = now - 1_200_000_000L;
        long[] stamps = new long[Math.max(2, lines.length)];
        int frames = 0;
        int any = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] parts = lines[i].trim().split("\\s+");
            if (parts.length < 2) {
                continue;
            }
            long actual = parseLong(parts[1]);
            if (actual <= 0) {
                continue;
            }
            any++;
            if (actual < windowStart || actual > now + 500_000_000L) {
                continue;
            }
            if (frames == stamps.length) {
                long[] grown = new long[stamps.length * 2];
                System.arraycopy(stamps, 0, grown, 0, stamps.length);
                stamps = grown;
            }
            stamps[frames++] = actual;
        }
        stats.measured = any > 0;
        stats.frames = frames;
        if (any == 0) {
            return stats;
        }
        if (frames == 0) {
            stats.fps = 0.0;
            return stats;
        }
        if (frames == 1) {
            // One frame inside the window: over a 1.2 s window that is < 1 fps.
            stats.fps = 0.5;
            return stats;
        }

        Arrays.sort(stamps, 0, frames);
        long first = stamps[0];
        long last = stamps[frames - 1];
        double span = (last - first) / 1_000_000_000.0;
        if (span <= 0.0001) {
            return stats;
        }
        double fps = (frames - 1) / span;
        if (fps > 480.0) {
            return stats;
        }
        stats.fps = fps;
        stats.frameTimeMs = 1000.0 / fps;

        double[] deltas = new double[frames - 1];
        int count = 0;
        for (int i = 1; i < frames; i++) {
            double delta = (stamps[i] - stamps[i - 1]) / 1_000_000.0;
            if (delta > 0.01 && delta < 1000.0) {
                deltas[count++] = delta;
            }
        }
        if (count > 0) {
            Arrays.sort(deltas, 0, count);
            stats.medianFrameTimeMs = count % 2 == 1
                    ? deltas[count / 2]
                    : (deltas[count / 2 - 1] + deltas[count / 2]) / 2.0;
        }
        return stats;
    }

    /** Backwards-compatible helper: the rate alone. */
    static double framesPerSecond(String latency) {
        FrameStats stats = frameStats(latency);
        return stats == null ? Double.NaN : stats.fps;
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (Throwable ignored) {
            return 0L;
        }
    }
}
