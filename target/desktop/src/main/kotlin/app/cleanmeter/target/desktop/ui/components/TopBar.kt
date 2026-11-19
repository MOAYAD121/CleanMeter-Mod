package app.cleanmeter.target.desktop.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cleanmeter.core.designsystem.LocalColorScheme
import app.cleanmeter.core.designsystem.LocalTypography
import app.cleanmeter.target.desktop.i18n.tr

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopBar(
    isMaximized: Boolean,
    onCloseRequest: () -> Unit,
    onMinimizeRequest: () -> Unit,
    onMaximizeRequest: () -> Unit,
) {
    val colorScheme = LocalColorScheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            // Double-clicking the title bar is the standard Windows shortcut
            // for maximize/restore. Buttons keep their own click handling.
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onMaximizeRequest() })
            }
            .drawBehind {
                val y = size.height - 1.dp.toPx() / 2
                drawLine(
                    color = colorScheme.border.subtle,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource("imgs/logo.svg"),
                contentDescription = "logo",
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = "Clean Meter",
                style = LocalTypography.current.titleMMedium,
                color = LocalColorScheme.current.text.heading,
            )
            Text(
                text = "FORK",
                style = LocalTypography.current.labelSSemiBold.copy(letterSpacing = 1.sp),
                color = LocalColorScheme.current.background.brand,
                modifier = Modifier
                    .background(
                        LocalColorScheme.current.background.brand.copy(alpha = 0.12f),
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMinimizeRequest() }, modifier = Modifier.size(20.dp).clearAndSetSemantics { }) {
                Icon(
                    imageVector = Icons.Rounded.Minimize,
                    contentDescription = tr("Minimize window"),
                    tint = LocalColorScheme.current.icon.bolderActive,
                )
            }

            IconButton(onClick = { onMaximizeRequest() }, modifier = Modifier.size(20.dp).clearAndSetSemantics { }) {
                Icon(
                    imageVector = if (isMaximized) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = tr(if (isMaximized) "Restore window" else "Maximize window"),
                    tint = LocalColorScheme.current.icon.bolderActive,
                )
            }

            TooltipArea(
                delayMillis = 0,
                tooltip = {
                    Text(
                        text = tr("Closing will minimize to the Tray"),
                        style = LocalTypography.current.labelM,
                        color = LocalColorScheme.current.text.heading,
                    )
                }) {
                IconButton(onClick = { onCloseRequest() }, modifier = Modifier.size(20.dp).clearAndSetSemantics { }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("Close window to tray"),
                        tint = LocalColorScheme.current.icon.bolderActive,
                    )
                }
            }
        }
    }
}