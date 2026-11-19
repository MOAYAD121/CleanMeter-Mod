package app.cleanmeter.core.os.util

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/**
 * Resolves every path from the launcher location instead of the current working
 * directory. The original app used Path.of("").toAbsolutePath(), so launching it
 * from a shortcut with a different "Start in" directory broke the hardware
 * monitor, the updater and the log folder.
 */
object AppPaths {

    val installDir: File by lazy {
        val jpackagePath = System.getProperty("jpackage.app-path")
        if (!jpackagePath.isNullOrBlank()) {
            File(jpackagePath).absoluteFile.parentFile ?: File(".").absoluteFile
        } else {
            File("").absoluteFile
        }
    }

    val isPackaged: Boolean by lazy { !System.getProperty("jpackage.app-path").isNullOrBlank() }

    val packagedResources: File by lazy { installDir.resolve("app").resolve("resources") }

    val launcherExecutable: File by lazy {
        installDir.resolve("cleanmeterfork.exe").takeIf { it.isFile }
            ?: installDir.resolve("cleanmeter.exe").takeIf { it.isFile }
            ?: installDir.resolve("CleanMeter.exe").takeIf { it.isFile }
            ?: installDir.listFiles { file -> file.isFile && file.extension.equals("exe", true) }
                ?.firstOrNull { !it.name.equals("unins000.exe", true) }
            ?: installDir.resolve("cleanmeterfork.exe")
    }

    val userDataDir: File by lazy {
        val localAppData = System.getenv("LOCALAPPDATA")
            ?: System.getProperty("user.home")
        File(localAppData, "CleanMeterFork").also { it.mkdirs() }
    }

    val logsDir: File by lazy { userDataDir.resolve("logs").also { it.mkdirs() } }

    val recordingsDir: File by lazy { userDataDir.resolve("recordings").also { it.mkdirs() } }

    val stagingDir: File by lazy {
        val programData = System.getenv("ProgramData") ?: "C:\\ProgramData"
        File(programData, "CleanMeterFork\\runtime")
    }

    val monitorSourceDir: File by lazy {
        if (isPackaged) packagedResources.resolve("monitor")
        else installDir.resolve("HardwareMonitor")
            .resolve("HardwareMonitor").resolve("bin").resolve("Release").resolve("net8.0")
    }

    private val stagingStamp: File get() = stagingDir.resolve(".stamp")

    /**
     * Copies the hardware monitor into an administrator-only directory before it
     * is started elevated. This closes the local privilege-escalation hole where
     * any authenticated user could replace HardwareMonitor.exe in a user-writable
     * folder and get code execution as Administrator on the next launch.
     */
    fun prepareMonitorRuntime(): File? {
        val source = monitorSourceDir
        val sourceExe = source.resolve("HardwareMonitor.exe")
        if (!sourceExe.isFile) return null

        val stagedExe = stagingDir.resolve("HardwareMonitor.exe")
        val sourceManifest = buildManifest(source)

        val upToDate = stagedExe.isFile &&
            stagingStamp.isFile &&
            runCatching { stagingStamp.readText() }.getOrNull() == sourceManifest &&
            runCatching { buildManifest(stagingDir) }.getOrNull() == sourceManifest

        if (!upToDate) {
            return try {
                stagingDir.mkdirs()
                stagingDir.listFiles()?.forEach { it.deleteRecursively() }
                source.copyRecursively(stagingDir, overwrite = true)
                restrictPermissions(stagingDir)
                runCatching { stagingStamp.writeText(sourceManifest) }
                stagedExe.takeIf { it.isFile }
            } catch (ex: Exception) {
                System.err.println("Could not stage the hardware monitor, falling back to the install folder: ${ex.message}")
                val fallback = if (isPackaged) packagedResources.resolve("monitor/HardwareMonitor.exe")
                else source.resolve("HardwareMonitor.exe")
                fallback.takeIf { it.isFile }
            }
        }

        // The stamp alone can be forged by a user who pre-creates the staging
        // directory. Re-apply the ACL every time so a later launch cannot pick
        // up a binary that another account made writable.
        restrictPermissions(stagingDir)
        return stagedExe.takeIf { it.isFile }
    }

    /**
     * A content hash of every file, used to prove that the elevated copy is
     * byte-for-byte identical to the shipped monitor. Comparing only names,
     * sizes or timestamps would let another local user replace a DLL while
     * keeping the metadata that the old stamp checked.
     */
    private fun buildManifest(root: File): String {
        if (!root.isDirectory) return ""
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val builder = StringBuilder()
        val files = root.walkTopDown()
            .filter { it.isFile && it.name != ".stamp" }
            .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
            .toList()

        for (file in files) {
            digest.reset()
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            builder.append(file.relativeTo(root).invariantSeparatorsPath)
                .append(':')
                .append(file.length())
                .append(':')
                .append(digest.digest().joinToString("") { "%02x".format(it) })
                .append('\n')
        }
        return builder.toString()
    }

    private fun restrictPermissions(directory: File) {
        try {
            val command = listOf(
                "icacls", directory.absolutePath,
                "/inheritance:r",
                "/grant:r", "*S-1-5-32-544:(OI)(CI)F", // Administrators
                "/grant:r", "*S-1-5-18:(OI)(CI)F",     // SYSTEM
                "/grant:r", "*S-1-5-32-545:(OI)(CI)RX" // Users (read/execute only)
            )
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            process.waitFor(30, TimeUnit.SECONDS)
        } catch (ex: Exception) {
            System.err.println("Could not restrict runtime permissions: ${ex.message}")
        }
    }

    /**
     * Removes the vulnerable WinRing0 1.2.0.5 kernel driver that the original
     * CleanMeter installed as R0HardwareMonitor. The fork uses PawnIO through
     * LibreHardwareMonitor 0.9.7 instead.
     */
    fun removeLegacyKernelDriver() {
        try {
            val driverPath = queryServiceBinaryPath("R0HardwareMonitor")
            stopAndDeleteService("R0HardwareMonitor")
            stopAndDeleteService("svcleanmeter")

            // `sc delete` only unregisters the service. The original also left
            // the vulnerable driver image in its install folder, where a later
            // reinstall could register it again. Delete that file too.
            if (!driverPath.isNullOrBlank()) {
                val normalized = driverPath.trim().trim('"').removePrefix("\\??\\")
                val file = java.io.File(normalized)
                if (file.isFile) {
                    if (file.delete()) {
                        System.out.println("Removed legacy kernel driver file: ${file.absolutePath}")
                    } else {
                        System.err.println("Could not delete legacy driver file (will retry next launch): ${file.absolutePath}")
                    }
                }
            }
        } catch (ex: Exception) {
            System.err.println("Legacy driver cleanup failed: ${ex.message}")
        }
    }

    private fun queryServiceBinaryPath(name: String): String? {
        val process = ProcessBuilder("sc.exe", "qc", name).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor(10, TimeUnit.SECONDS)
        val line = output.lineSequence().firstOrNull {
            it.trimStart().startsWith("BINARY_PATH_NAME", ignoreCase = true)
        } ?: return null
        return line.substringAfter(':', "").trim().takeIf { it.isNotEmpty() }
    }

    private fun stopAndDeleteService(name: String) {
        val query = ProcessBuilder("sc.exe", "query", name).redirectErrorStream(true).start()
        val output = query.inputStream.bufferedReader().readText()
        query.waitFor(10, TimeUnit.SECONDS)
        if (!output.contains("SERVICE_NAME", ignoreCase = true)) return

        ProcessBuilder("sc.exe", "stop", name).redirectErrorStream(true).start()
            .waitFor(15, TimeUnit.SECONDS)
        ProcessBuilder("sc.exe", "delete", name).redirectErrorStream(true).start()
            .waitFor(15, TimeUnit.SECONDS)
        System.out.println("Removed legacy service/driver: $name")
    }

    fun copyLogToUserData(file: File): File {
        val destination = logsDir.resolve(file.name)
        Files.copy(file.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return destination
    }
}
