package app.cleanmeter.target.desktop.ui.settings.tabs

import ClearButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.cleanmeter.core.designsystem.LocalColorScheme
import app.cleanmeter.core.os.PREFERENCE_START_MINIMIZED
import app.cleanmeter.core.os.PreferencesRepository
import app.cleanmeter.core.os.win32.WinRegistry
import app.cleanmeter.target.desktop.i18n.AppLanguage
import app.cleanmeter.target.desktop.i18n.Localization
import app.cleanmeter.target.desktop.i18n.TemperaturePreferences
import app.cleanmeter.target.desktop.i18n.TemperatureUnit
import app.cleanmeter.target.desktop.i18n.tr
import app.cleanmeter.target.desktop.model.OverlaySettings
import app.cleanmeter.target.desktop.ui.components.CheckboxWithLabel
import app.cleanmeter.target.desktop.ui.components.StyleCard
import app.cleanmeter.target.desktop.ui.components.dropdown.DropdownMenu
import app.cleanmeter.target.desktop.ui.components.section.Section
import app.cleanmeter.target.desktop.ui.settings.FooterUi
import app.cleanmeter.target.desktop.ui.settings.SettingsEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppSettingsUi(
    overlaySettings: OverlaySettings,
    onEvent: (SettingsEvent) -> Unit
) = Column(
    modifier = Modifier.fillMaxSize().padding(top = 4.dp).verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(16.dp)
) {
    Section(title = tr("GENERAL")) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            startWithWindowsCheckbox()
            startMinimizedCheckbox()
            ClearButton(label = tr("Clear app preferences"), textColor = LocalColorScheme.current.text.heading) {
                PreferencesRepository.clear()
                Localization.selectLanguage(AppLanguage.English)
                TemperaturePreferences.selectUnit(TemperatureUnit.Celsius)
            }
        }
    }

    Section(title = tr("APPEARANCE")) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val languages = AppLanguage.entries
            DropdownMenu(
                label = tr("Language"),
                options = languages.map { it.nativeName },
                selectedIndex = Localization.language.ordinal,
                onValueChanged = { Localization.selectLanguage(languages[it]) },
            )

            val temperatureUnits = TemperatureUnit.entries
            DropdownMenu(
                label = tr("Temperature unit"),
                options = listOf(tr("Celsius (°C)"), tr("Fahrenheit (°F)")),
                selectedIndex = TemperaturePreferences.unit.ordinal,
                onValueChanged = { TemperaturePreferences.selectUnit(temperatureUnits[it]) },
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                StyleCard(
                    label = tr("Light"),
                    isSelected = !overlaySettings.isDarkTheme,
                    modifier = Modifier.weight(.5f).height(210.dp),
                    onClick = { onEvent(SettingsEvent.DarkThemeToggle(false)) },
                    content = {
                        Image(
                            painter = painterResource("icons/light_mode.png"),
                            contentDescription = tr("Light"),
                        )
                    }
                )

                StyleCard(
                    label = tr("Dark"),
                    isSelected = overlaySettings.isDarkTheme,
                    modifier = Modifier.weight(.5f).height(210.dp),
                    onClick = { onEvent(SettingsEvent.DarkThemeToggle(true)) },
                    content = {
                        Image(
                            painter = painterResource("icons/dark_mode.png"),
                            contentDescription = tr("Dark"),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                )
            }
        }
    }

    Section(title = tr("RECORDING")) {
        val options = listOf("33", "50", "100", "250", "300", "350", "400", "500")
        DropdownMenu(
            label = tr("Polling Rate:"),
            disclaimer = tr("The interval in milliseconds the app will update data. Be mindful, this can impact performance!"),
            options = options,
            selectedIndex = options.indexOf(overlaySettings.pollingRate.toString()),
            onValueChanged = { onEvent(SettingsEvent.PollingRateSelect(options[it].toLong())) },
            modifier = Modifier.padding(top = 8.dp)
        )
    }

    FooterUi(modifier = Modifier)
}

@Composable
private fun startWithWindowsCheckbox() {
    var state by remember { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()

    // schtasks/reg can take seconds on a busy machine. Never block the
    // composition thread while the user opens the Settings tab.
    LaunchedEffect(Unit) {
        state = withContext(Dispatchers.IO) {
            WinRegistry.isAppRegisteredToStartWithWindows()
        }
    }

    CheckboxWithLabel(
        label = tr("Start with Windows"),
        checked = state == true,
        enabled = state != null,
        onCheckedChange = { value ->
            state = value
            scope.launch(Dispatchers.IO) {
                if (value) {
                    WinRegistry.registerAppToStartWithWindows()
                } else {
                    WinRegistry.removeAppFromStartWithWindows()
                }
                state = WinRegistry.isAppRegisteredToStartWithWindows()
            }
        }
    )
}

@Composable
private fun startMinimizedCheckbox() {
    var state by remember { mutableStateOf(PreferencesRepository.getPreferenceBoolean(PREFERENCE_START_MINIMIZED)) }
    CheckboxWithLabel(
        label = tr("Start Minimized"),
        checked = state,
        onCheckedChange = { value ->
            state = value
            PreferencesRepository.setPreferenceBoolean(PREFERENCE_START_MINIMIZED, value)
        },
    )
}
