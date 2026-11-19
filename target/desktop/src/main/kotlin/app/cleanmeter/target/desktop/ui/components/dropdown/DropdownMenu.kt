package app.cleanmeter.target.desktop.ui.components.dropdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import app.cleanmeter.core.designsystem.LocalColorScheme
import app.cleanmeter.core.designsystem.LocalTypography
import app.cleanmeter.target.desktop.ui.components.Disclaimer

/**
 * Inline dropdown.
 *
 * The original used Material's ExposedDropdownMenu. On a transparent Compose
 * Desktop window the popup was painted on top but mouse input fell through to
 * the card underneath, so clicking "English" actually toggled the theme. An
 * inline list lives in the same hit-test tree as the rest of the window and
 * cannot be click-through.
 */
@Composable
fun DropdownMenu(
    label: String? = null,
    disclaimer: String? = null,
    options: List<String>,
    selectedIndex: Int,
    onValueChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedOption by remember { mutableStateOf(options.getOrElse(selectedIndex) { options.firstOrNull().orEmpty() }) }

    LaunchedEffect(options, selectedIndex) {
        options.getOrNull(selectedIndex)?.let { selectedOption = it }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, LocalColorScheme.current.border.bolder, RoundedCornerShape(8.dp))
                .background(LocalColorScheme.current.background.surfaceRaised)
                .clickable { expanded = !expanded }
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (label != null) {
                    Text(
                        text = label,
                        color = LocalColorScheme.current.text.paragraph1,
                        style = LocalTypography.current.labelL,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                Text(
                    text = selectedOption,
                    color = LocalColorScheme.current.text.heading,
                    style = LocalTypography.current.labelLMedium,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = LocalColorScheme.current.icon.bolderActive,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(if (expanded) 270f else 90f)
            )
        }

        if (disclaimer != null) {
            Disclaimer(disclaimer)
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, LocalColorScheme.current.border.bolder, RoundedCornerShape(8.dp))
                    .background(LocalColorScheme.current.background.surfaceRaised, RoundedCornerShape(8.dp))
                    .padding(vertical = 4.dp)
            ) {
                options.forEachIndexed { index, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expanded = false
                                selectedOption = item
                                onValueChanged(index)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = item,
                            style = LocalTypography.current.labelLMedium,
                            color = LocalColorScheme.current.text.heading,
                        )
                        if (index == selectedIndex) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = LocalColorScheme.current.icon.bolderActive,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
