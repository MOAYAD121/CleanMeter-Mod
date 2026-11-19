package app.cleanmeter.core.os.win32

import app.cleanmeter.core.os.util.AppPaths
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Autostart handling.
 *
 * CleanMeter 1.1.0 installed a LocalSystem service (`svcleanmeter`) that ran the
 * hardware monitor with SYSTEM privileges. That is unnecessary for a per-user
 * sensor overlay and turned any writable binary path into a privilege
 * escalation primitive. The fork uses a per-user Task Scheduler entry with
 * `ONLOGON` + `HIGHEST`, which starts the UI at logon without a UAC prompt and
 * lets the UI supervise its own child process.
 */
object WinRegistry {

    const val LEGACY_STARTUP_ITEMS_LOCATION =
        "HKEY_LOCAL_MACHINE\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Run"
    const val LEGACY_REGISTRY_APP_NAME = "cleanmeter"

    const val USER_STARTUP_ITEMS_LOCATION =
        "HKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    const val REGISTRY_APP_NAME = "CleanMeterFork"
    const val TASK_NAME = "CleanMeterFork"

    fun read(location: String, key: String): List<String> {
        val proc = ProcessBuilder("reg", "query", location, "/v", key)
            .redirectErrorStream(true)
            .start()
        val input = BufferedReader(InputStreamReader(proc.inputStream))
        return input.lineSequence().toList()
    }

    fun write(location: String, key: String, value: String, type: String = "REG_SZ") {
        val proc = ProcessBuilder("reg", "add", location, "/v", key, "/t", type, "/d", value, "/f")
            .redirectErrorStream(true)
            .start()
        proc.inputStream.bufferedReader().use { it.readText() }
        proc.waitFor(15, TimeUnit.SECONDS)
    }

    fun delete(location: String, key: String) {
        val proc = ProcessBuilder("reg", "delete", location, "/v", key, "/f")
            .redirectErrorStream(true)
            .start()
        proc.inputStream.bufferedReader().use { it.readText() }
        proc.waitFor(15, TimeUnit.SECONDS)
    }

    fun isAppRegisteredToStartWithWindows(): Boolean {
        if (isScheduledTaskRegistered()) return true
        val queryOutput = read(USER_STARTUP_ITEMS_LOCATION, REGISTRY_APP_NAME)
        return queryOutput.any { it.contains(REGISTRY_APP_NAME, ignoreCase = true) }
    }

    fun registerAppToStartWithWindows() {
        cleanupLegacyInstall()

        val executable = AppPaths.launcherExecutable
        if (!executable.isFile) {
            System.err.println("Cannot register autostart: launcher not found at ${executable.absolutePath}")
            return
        }

        val taskCommand = "\"${executable.absolutePath}\" --autostart"
        val created = runCommand(
            "schtasks", "/Create",
            "/TN", TASK_NAME,
            "/TR", taskCommand,
            "/SC", "ONLOGON",
            "/RL", "HIGHEST",
            "/F"
        )

        if (!created) {
            // Fallback for machines where Task Scheduler is unavailable. The app
            // will ask for elevation through its normal UAC prompt at logon.
            write(
                USER_STARTUP_ITEMS_LOCATION,
                REGISTRY_APP_NAME,
                "\"${executable.absolutePath}\" --autostart"
            )
        }
    }

    fun removeAppFromStartWithWindows() {
        runCommand("schtasks", "/Delete", "/TN", TASK_NAME, "/F")
        delete(USER_STARTUP_ITEMS_LOCATION, REGISTRY_APP_NAME)
        cleanupLegacyInstall()
    }

    /**
     * Removes artifacts left behind by CleanMeter 1.1.0. Called once from an
     * elevated launch; the fork does not need the old LocalSystem service or
     * the machine-wide Run entry.
     */
    fun cleanupLegacyInstall() {
        removeLegacyAutostart()
        AppPaths.removeLegacyKernelDriver()
    }

    private fun removeLegacyAutostart() {
        delete(LEGACY_STARTUP_ITEMS_LOCATION, LEGACY_REGISTRY_APP_NAME)
    }

    private fun isScheduledTaskRegistered(): Boolean =
        runCommand("schtasks", "/Query", "/TN", TASK_NAME)

    private fun runCommand(vararg command: String): Boolean = try {
        val process = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .start()
        process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor(20, TimeUnit.SECONDS) && process.exitValue() == 0
    } catch (ex: Exception) {
        System.err.println("Command failed (${command.joinToString(" ")}): ${ex.message}")
        false
    }
}
