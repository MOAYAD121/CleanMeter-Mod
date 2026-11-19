package app.cleanmeter.target.desktop.ui.settings.tabs.style

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.cleanmeter.target.desktop.model.OverlaySettings
import app.cleanmeter.target.desktop.ui.components.StyleCard
import app.cleanmeter.target.desktop.ui.components.section.CollapsibleSection
import app.cleanmeter.target.desktop.i18n.tr

@Composable
internal fun Orientation(
    overlaySettings: OverlaySettings,
    onLayoutChange: (Boolean) -> Unit
) {
    CollapsibleSection(title = tr("ORIENTATION")) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StyleCard(
                label = tr("Horizontal"),
                isSelected = overlaySettings.isHorizontal,
                modifier = Modifier.weight(.5f).height(210.dp),
                onClick = { onLayoutChange(true) },
                content = {
                    Image(
                        painter = painterResource("icons/horizontal.png"),
                        contentDescription = "Horizontal image"
                    )
                }
            )

            StyleCard(
                label = tr("Vertical"),
                isSelected = !overlaySettings.isHorizontal,
                modifier = Modifier.weight(.5f).height(210.dp),
                onClick = { onLayoutChange(false) },
                content = {
                    Image(
                        painter = painterResource("icons/vertical.png"),
                        contentDescription = "Vertical image",
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            )
        }
    }
}