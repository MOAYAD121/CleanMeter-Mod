package app.cleanmeter.core.common.process

import app.cleanmeter.core.common.reporting.ApplicationParams
import app.cleanmeter.core.common.reporting.setDefaultUncaughtExceptionHandler
import java.io.File
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.StandardOpenOption
import kotlin.system.exitProcess

private var lockChannel: FileChannel? = null
private var lock: FileLock? = null

/**
 * Releases the single-instance lock before the UI re-launches itself elevated.
 *
 * Windows starts the elevated copy while the original process is still alive.
 * Without releasing the lock first, the elevated copy sees it as taken and
 * exits immediately, so the user is left with no window at all.
 */
@Synchronized
fun releaseSingleInstanceLock() {
    runCatching { lock?.release() }
    lock = null
    runCatching { lockChannel?.close() }
    lockChannel = null
    // The file stays on disk on purpose: deleting it would race with another
    // process that is opening it.
}

fun singleInstance(args: Array<out String>, block: () -> Unit) {
    if (isAppAlreadyRunning()) {
        exitProcess(0)
    }

    ApplicationParams.parse(args)

    setDefaultUncaughtExceptionHandler()

    block()
}

/**
 * An exclusive file lock instead of a listening socket.
 *
 * The previous implementation bound a ServerSocket to a fixed port. Java
 * enables SO_REUSEADDR by default, and on Windows that allows a second process
 * to bind the same port successfully, so two overlays could run at once and
 * fight over the elevated monitor staging directory. A file lock is atomic
 * across processes on every platform and cannot be acquired twice.
 */
private fun isAppAlreadyRunning(): Boolean = try {
    val directory = File(
        System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"),
        "CleanMeterFork",
    ).apply { mkdirs() }

    val file = File(directory, "app.lock")
    val channel = FileChannel.open(
        file.toPath(),
        StandardOpenOption.CREATE,
        StandardOpenOption.WRITE,
    )
    val acquired = channel.tryLock()

    if (acquired == null) {
        runCatching { channel.close() }
        true
    } else {
        lockChannel = channel
        lock = acquired
        Runtime.getRuntime().addShutdownHook(
            Thread { releaseSingleInstanceLock() },
        )
        false
    }
} catch (_: Exception) {
    // If the lock cannot be created (read-only profile, permissions), let the
    // app start: a missing overlay is worse than a duplicate one.
    false
}
