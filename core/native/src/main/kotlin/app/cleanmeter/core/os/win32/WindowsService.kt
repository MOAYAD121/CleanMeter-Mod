package app.cleanmeter.core.os.win32

import app.cleanmeter.core.common.process.releaseSingleInstanceLock
import app.cleanmeter.core.os.util.isDev
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.platform.win32.WinNT.HANDLE
import com.sun.jna.platform.win32.WinUser
import java.awt.Component
import java.nio.file.Path
import kotlin.system.exitProcess

class WindowsService {

    var lastError: Int = 0
        private set

    fun openMemoryMapFile(filename: String): WinNT.HANDLE? {
        val memMapFile = Kernel32Impl.INSTANCE.OpenFileMapping(WinNT.SECTION_MAP_READ, false, filename)
        lastError = Kernel32Impl.INSTANCE.GetLastError()

        return memMapFile
    }

    fun openEventFile(filename: String): WinNT.HANDLE? {
        val memMapFile = Kernel32Impl.INSTANCE.OpenEvent(WinNT.SYNCHRONIZE, false, filename)
        lastError = Kernel32Impl.INSTANCE.GetLastError()
        return memMapFile
    }

    fun waitForEvent(handle: HANDLE): Boolean {
        return Kernel32Impl.INSTANCE.WaitForSingleObject(handle, 500) == WinBase.WAIT_OBJECT_0
    }

    fun closeHandle(handle: WinNT.HANDLE) {
        Kernel32Impl.INSTANCE.CloseHandle(handle)
    }

    fun mapViewOfFile(handle: WinNT.HANDLE?): Pointer? {
        handle ?: return null

        return Kernel32.INSTANCE.MapViewOfFile(handle, WinNT.SECTION_MAP_READ, 0, 0, 0)
    }

    fun unmapViewOfFile(pointer: Pointer) {
        Kernel32Impl.INSTANCE.UnmapViewOfFile(pointer)
        lastError = Kernel32Impl.INSTANCE.GetLastError()
    }

    companion object {
        fun changeWindowTransparency(w: Component, isTransparent: Boolean) {
            val hwnd = HWND().apply { pointer = Native.getComponentPointer(w) }
            val wl = if (isTransparent) {
                User32.INSTANCE.GetWindowLong(
                    hwnd,
                    WinUser.GWL_EXSTYLE
                ) or WinUser.WS_EX_LAYERED or WinUser.WS_EX_TRANSPARENT
            } else {
                User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_EXSTYLE) or WinUser.WS_EX_LAYERED and WinUser.WS_EX_TRANSPARENT.inv()
            }
            User32.INSTANCE.SetWindowLong(hwnd, WinUser.GWL_EXSTYLE, wl)
        }

        /**
         * The overlay sits over games and other apps, so it must never take the
         * keyboard focus away from them and must stay out of the taskbar and
         * Alt-Tab list. WS_EX_NOACTIVATE does the first, WS_EX_TOOLWINDOW the
         * second; WS_EX_LAYERED is required for the transparent background.
         */
        fun applyOverlayWindowStyle(w: Component) {
            try {
                val hwnd = HWND().apply { pointer = Native.getComponentPointer(w) }
                val style = User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_EXSTYLE)
                val wanted = style or
                    WinUser.WS_EX_LAYERED or
                    WS_EX_TOOLWINDOW or
                    WS_EX_NOACTIVATE
                if (style != wanted) {
                    User32.INSTANCE.SetWindowLong(hwnd, WinUser.GWL_EXSTYLE, wanted)
                }
            } catch (ex: Exception) {
                System.err.println("Could not style the overlay window: ${ex.message}")
            }
        }

        /**
         * Re-asserts the topmost band. Windows drops a window out of it whenever
         * another app (a game switching to borderless, a launcher, a UAC prompt)
         * reshuffles the z-order, which used to leave the overlay behind.
         *
         * Exclusive fullscreen still cannot be covered by any normal window;
         * this only fixes windowed and borderless-windowed apps.
         */
        fun reassertTopmost(w: Component) {
            try {
                val hwnd = HWND().apply { pointer = Native.getComponentPointer(w) }
                User32.INSTANCE.SetWindowPos(
                    hwnd,
                    HWND_TOPMOST,
                    0, 0, 0, 0,
                    SWP_NOMOVE or SWP_NOSIZE or SWP_NOACTIVATE
                )
            } catch (ex: Exception) {
                System.err.println("Could not keep the overlay on top: ${ex.message}")
            }
        }

        private val HWND_TOPMOST: HWND = HWND(Pointer.createConstant(-1))

        // Extended window styles that the JNA WinUser class does not declare.
        private const val WS_EX_TOOLWINDOW = 0x00000080
        private const val WS_EX_NOACTIVATE = 0x08000000

        // SetWindowPos flags (same values as winuser.h).
        private const val SWP_NOSIZE = 0x0001
        private const val SWP_NOMOVE = 0x0002
        private const val SWP_NOACTIVATE = 0x0010

        fun isProcessElevated(): Boolean {
            return try {
                Shell32Impl.INSTANCE.IsUserAnAdmin()
            } catch (ex: Exception) {
                System.err.println("Could not query elevation state: ${ex.message}")
                false
            }
        }

        fun tryElevateProcess(isAutostart: Boolean) {
            if (isDev()) return
            // A scheduled task with /RL HIGHEST already starts us elevated, so
            // there is no prompt in that path. A plain registry autostart, or a
            // normal shortcut, still needs to elevate; otherwise CPU
            // temperature and power sensors stay at zero.
            if (isProcessElevated()) return
            elevateProcess()
        }

        fun elevateProcess() {
            if (isDev()) return

            val executable = app.cleanmeter.core.os.util.AppPaths.launcherExecutable
            if (!executable.isFile) {
                System.err.println("Cannot elevate: launcher not found at ${executable.absolutePath}")
                return
            }

            val arguments = ProcessHandle.current().info().arguments().orElse(emptyArray())
                .joinToString(" ")
            val workingDirectory = executable.parentFile?.absolutePath ?: ""

            // The elevated copy starts while this process is still alive. Free
            // the single-instance port first, or the new copy will decide that
            // the app is already running and quit before showing a window.
            releaseSingleInstanceLock()

            val result = Shell32Impl.INSTANCE.ShellExecuteW(
                null,
                "runas",
                executable.absolutePath,
                arguments,
                workingDirectory,
                10
            )

            val resultCode = result?.pointer?.let { Pointer.nativeValue(it) } ?: 0L
            if (resultCode > 32L) {
                exitProcess(0)
            } else {
                System.err.println("Elevation was canceled or failed (ShellExecuteW=$resultCode)")
            }
        }
    }
}
