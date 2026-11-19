package app.cleanmeter.core.os.hardwaremonitor

import app.cleanmeter.core.os.util.AppPaths
import app.cleanmeter.core.os.util.isDev
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Owns the lifecycle of the elevated hardware-monitor process.
 *
 * Differences from the original:
 *  - the executable is staged in an administrator-only directory before an
 *    elevated launch (the original trusted a user-writable folder);
 *  - the process is started directly (no `cmd.exe /c` wrapper);
 *  - the process is supervised and restarted with exponential backoff instead
 *    of dying silently;
 *  - the shared IPC token is generated here and passed through the environment;
 *  - the LocalSystem service is gone. A per-user scheduled task is used
 *    instead (see WinRegistry).
 */
object HardwareMonitorProcessManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleLock = Any()

    @Volatile
    private var process: Process? = null

    @Volatile
    private var stopping = false

    private var supervisorJob: Job? = null
    private var outputJob: Job? = null

    /**
     * The hardware monitor is published self-contained, so a machine-wide .NET
     * runtime is not required anymore. Keep the function name because the UI
     * uses it to decide whether it can start monitoring.
     */
    fun checkRuntime(): Boolean = resolveExecutable() != null || isPortAlreadyInUse()

    @Synchronized
    fun start() {
        stopping = false
        if (supervisorJob?.isActive == true) return

        supervisorJob = scope.launch {
            supervise()
        }
    }

    @Synchronized
    fun stop() {
        stopping = true
        supervisorJob?.cancel()
        supervisorJob = null
        outputJob?.cancel()
        outputJob = null
        destroyProcessTree()
    }

    private suspend fun supervise() {
        var failures = 0

        while (currentCoroutineContext().isActive && !stopping) {
            val executable = resolveExecutable()
            if (executable == null) {
                System.err.println("HardwareMonitor.exe was not found; monitoring is unavailable")
                delay(10_000)
                continue
            }

            if (isPortAlreadyInUse()) {
                // Another monitor instance (or a stale one) owns the port. Wait
                // rather than spawning a process that will immediately exit.
                delay(5_000)
                continue
            }

            try {
                val launched = launchMonitor(executable)
                process = launched
                failures = 0

                launched.waitFor()
                System.err.println("HardwareMonitor exited with code ${launched.exitValue()}")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (ex: Exception) {
                System.err.println("Could not start HardwareMonitor: ${ex.message}")
            } finally {
                process = null
            }

            if (stopping || !currentCoroutineContext().isActive) break
            failures++
            val backoff = (1_000L shl failures.coerceAtMost(5)).coerceAtMost(30_000L)
            delay(backoff)
        }
    }

    private fun launchMonitor(executable: File): Process {
        val token = IpcToken.ensure()

        val builder = ProcessBuilder(executable.absolutePath)
            .directory(executable.parentFile)
            .redirectErrorStream(true)

        builder.environment().apply {
            put("CLEANMETER_TOKEN", token)
            put("CLEANMETER_TOKEN_FILE", IpcToken.tokenFile.absolutePath)
            put("CLEANMETER_LOG_DIR", AppPaths.logsDir.resolve("HardwareMonitor").absolutePath)
        }

        val launched = builder.start()
        process = launched

        outputJob = scope.launch {
            try {
                launched.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        if (line.isNotBlank()) {
                            System.out.println("[HardwareMonitor] $line")
                        }
                    }
                }
            } catch (_: Exception) {
                // Process closed.
            }
        }

        return launched
    }

    private fun resolveExecutable(): File? {
        val candidates = if (isDev()) {
            // A packaged app image can be started with env=dev for a smoke test;
            // it still carries the monitor in its own resources, so look there
            // before giving up. The source-tree paths stay first for live coding.
            listOf(
                AppPaths.installDir.resolve("HardwareMonitor/HardwareMonitor/bin/Release/net8.0/HardwareMonitor.exe"),
                File("../../HardwareMonitor/HardwareMonitor/bin/Release/net8.0/HardwareMonitor.exe"),
                File("HardwareMonitor/HardwareMonitor/bin/Release/net8.0/HardwareMonitor.exe"),
                AppPaths.packagedResources.resolve("monitor").resolve("HardwareMonitor.exe"),
            )
        } else {
            // Always stage (and verify) instead of trusting a pre-existing
            // copy in %ProgramData%; that directory is a classic hijack target.
            listOfNotNull(
                AppPaths.prepareMonitorRuntime(),
                AppPaths.packagedResources.resolve("monitor").resolve("HardwareMonitor.exe")
                    .takeIf { it.isFile }
            )
        }

        return candidates.firstOrNull { it.isFile }
            ?: stagePackagedMonitor()
    }

    /**
     * The packaged monitor is copied to %ProgramData%\CleanMeterFork\runtime and
     * locked down to Administrators/SYSTEM before it is executed elevated.
     */
    private fun stagePackagedMonitor(): File? {
        if (isDev()) return null
        return AppPaths.prepareMonitorRuntime()
    }

    private fun isPortAlreadyInUse(): Boolean = try {
        val port = System.getenv("CLEANMETER_PORT")?.toIntOrNull() ?: 31340
        Socket().use { probe ->
            probe.connect(InetSocketAddress("127.0.0.1", port), 250)
        }
        true
    } catch (_: Exception) {
        false
    }

    private fun destroyProcessTree() {
        val current = process ?: return
        process = null
        try {
            current.descendants().forEach { it.destroy() }
            current.destroy()
            if (!current.waitFor(2, TimeUnit.SECONDS)) {
                current.descendants().forEach { it.destroyForcibly() }
                current.destroyForcibly()
            }
        } catch (_: Exception) {
            // Already exited.
        }
    }

    /**
     * Removes the LocalSystem service and driver installed by CleanMeter 1.1.0.
     * Kept for compatibility with the old updater path; no new service is ever
     * created by this fork.
     */
    @Deprecated("The fork uses a per-user scheduled task")
    fun createService() = Unit

    @Deprecated("The fork uses a per-user scheduled task")
    fun stopService() {
        AppPaths.removeLegacyKernelDriver()
    }

    @Deprecated("The fork uses a per-user scheduled task")
    fun deleteService() = Unit
}
