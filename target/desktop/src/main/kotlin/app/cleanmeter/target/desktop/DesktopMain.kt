package app.cleanmeter.target.desktop

import app.cleanmeter.core.common.process.singleInstance
import app.cleanmeter.core.common.reporting.ApplicationParams
import app.cleanmeter.core.os.ProcessManager
import app.cleanmeter.core.os.util.isDev
import app.cleanmeter.core.os.win32.WindowsService
import app.cleanmeter.core.os.win32.WinRegistry
import app.cleanmeter.core.os.PREFERENCE_PERMISSION_CONSENT
import app.cleanmeter.core.os.PreferencesRepository

fun main(vararg args: String) = singleInstance(args) {
    if (PreferencesRepository.getPreferenceBoolean(PREFERENCE_PERMISSION_CONSENT, false)) {
        WindowsService.tryElevateProcess(ApplicationParams.isAutostart)

        // Legacy cleanup needs an elevated token. The previous app installed a
        // LocalSystem service and the vulnerable R0HardwareMonitor/WinRing0
        // driver; remove both as soon as we have the rights to do so.
        if (WindowsService.isProcessElevated()) {
            Thread({
                WinRegistry.cleanupLegacyInstall()
            }, "legacy-cleanup").apply { isDaemon = true }.start()
        }

        if (isDev()) {
            // Keep dev runs simple; the shutdown hook below still reaps the monitor.
        } else {
            KeyboardManager.registerKeyboardHook()
        }

        // The original only registered this in dev builds, so a crash left the
        // elevated monitor running forever. Always reap our child process.
        Runtime.getRuntime().addShutdownHook(Thread {
            ProcessManager.stop()
        })

        // The original relied on a LocalSystem service here. The fork owns the
        // child process directly, so it must always start it, including at logon.
        ProcessManager.start()
    }

    composeApp()
}
