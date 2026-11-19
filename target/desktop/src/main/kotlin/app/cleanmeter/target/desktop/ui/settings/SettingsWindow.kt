package app.cleanmeter.target.desktop.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import app.cleanmeter.core.os.PREFERENCE_START_MINIMIZED
import app.cleanmeter.core.os.PreferencesRepository
import app.cleanmeter.target.desktop.i18n.Localization
import app.cleanmeter.target.desktop.i18n.trStatic
import com.github.kwhat.jnativehook.GlobalScreen
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window as AwtWindow
import kotlin.math.min

@Composable
fun ApplicationScope.SettingsWindow(
    isDarkTheme: Boolean,
    getOverlayPosition: () -> IntOffset,
    onApplicationExit: () -> Unit,
) {
    val maximumWindowBounds = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
    val minimumWidth = remember { min(650, maximumWindowBounds.width) }
    val minimumHeight = remember { min(800, maximumWindowBounds.height) }
    var isVisible by remember {
        mutableStateOf(!PreferencesRepository.getPreferenceBoolean(PREFERENCE_START_MINIMIZED, false))
    }
    var isMaximized by remember { mutableStateOf(false) }
    var restoreBounds by remember { mutableStateOf<Rectangle?>(null) }
    val icon = painterResource("imgs/logo.png")
    // Pass the initial size to rememberWindowState instead of assigning it
    // after the fact: any assignment during recomposition would silently undo
    // a maximize and snap the window back to 650 dp.
    val state = rememberWindowState(size = DpSize(minimumWidth.dp, minimumHeight.dp))

    Window(
        state = state,
        onCloseRequest = { isVisible = false },
        icon = icon,
        visible = isVisible,
        title = "Clean Meter",
        resizable = true,
        undecorated = true,
        transparent = true,
    ) {
        LaunchedEffect(Unit) {
            // Keep the existing minimum size for normal drag-resizing, but let
            // custom maximize grow past the old hard-coded 650 x 800 lock.
            window.minimumSize = Dimension(minimumWidth, minimumHeight)
        }

        fun toggleMaximize() {
            if (isMaximized) {
                restoreBounds?.let { window.setBounds(it) }
                isMaximized = false
            } else {
                restoreBounds = window.bounds
                window.setBounds(workAreaOf(window))
                isMaximized = true
            }
        }

        // The overlay is intentionally kept LTR for numeric readability, but
        // the settings window follows the selected language.
        val direction = if (Localization.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Settings(
                isDarkTheme = isDarkTheme,
                isMaximized = isMaximized,
                onCloseRequest = { isVisible = false },
                onMinimizeRequest = { state.isMinimized = true },
                onMaximizeRequest = { toggleMaximize() },
                getOverlayPosition = getOverlayPosition,
                onExitRequest = { exitApplication() }
            )
        }
    }

    if (!isVisible) {
        Tray(
            icon = icon,
            onAction = { isVisible = true },
            menu = {
                Item(trStatic("Open settings"), onClick = { isVisible = true })
                Item(trStatic("Quit"), onClick = {
                    try {
                        GlobalScreen.unregisterNativeHook()
                    } catch (_: Exception) {
                    }
                    onApplicationExit()
                    exitApplication()
                })
            }
        )
    }
}

/**
 * The usable area of the monitor the window currently sits on, with the
 * taskbar (and any other reserved screen edge) excluded.
 *
 * A borderless window cannot be maximized with the native SW_MAXIMIZE state,
 * so the settings window grows to these bounds itself and keeps the taskbar
 * visible and clickable.
 */
private fun workAreaOf(window: AwtWindow): Rectangle {
    val configuration = window.graphicsConfiguration
        ?: return GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration)
    val bounds = configuration.bounds
    return Rectangle(
        bounds.x + insets.left,
        bounds.y + insets.top,
        bounds.width - insets.left - insets.right,
        bounds.height - insets.top - insets.bottom,
    )
}
