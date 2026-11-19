package app.cleanmeter.core.os.hardwaremonitor

import app.cleanmeter.core.os.util.AppPaths
import java.io.File
import java.security.SecureRandom

/**
 * Shared secret used to authenticate the local IPC channel between the UI and
 * the elevated hardware monitor.
 *
 * The original app exposed an unauthenticated TCP port on loopback: any local
 * process (including a sandboxed browser or a malicious game) could connect to
 * the legacy port and read hardware data, or send malformed frames. The token is
 * stored in the per-user LocalAppData folder, so other standard users cannot
 * read it, and it is passed to the monitor through the environment.
 */
object IpcToken {

    private const val TOKEN_LENGTH_BYTES = 32

    val tokenFile: File get() = AppPaths.userDataDir.resolve("ipc.token")

    @Synchronized
    fun ensure(): String {
        System.getenv("CLEANMETER_TOKEN")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }

        val file = tokenFile
        runCatching {
            if (file.isFile) {
                val existing = file.readText().trim()
                if (existing.length >= 32) return existing
            }
        }

        val bytes = ByteArray(TOKEN_LENGTH_BYTES)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }

        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(token)
        }

        return token
    }
}
