package app.cleanmeter.target.desktop.ui.settings

import FilledButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.cleanmeter.core.common.hardwaremonitor.cpuReadings
import app.cleanmeter.core.common.hardwaremonitor.gpuReadings
import app.cleanmeter.core.common.hardwaremonitor.networkReadings
import app.cleanmeter.core.designsystem.LocalColorScheme
import app.cleanmeter.core.designsystem.LocalTypography
import app.cleanmeter.target.desktop.ui.AppTheme
import app.cleanmeter.target.desktop.ui.components.RuntimeToast
import app.cleanmeter.target.desktop.ui.components.TopBar
import app.cleanmeter.target.desktop.ui.components.UpdateToast
import app.cleanmeter.target.desktop.ui.settings.tabs.AppSettingsUi
import app.cleanmeter.target.desktop.ui.settings.tabs.HelpSettingsUi
import app.cleanmeter.target.desktop.ui.settings.tabs.customize.CustomizeUi
import app.cleanmeter.target.desktop.ui.settings.tabs.stats.StatsUi
import app.cleanmeter.target.desktop.ui.settings.tabs.style.StyleUi
import app.cleanmeter.target.desktop.i18n.tr
import app.cleanmeter.target.desktop.model.OverlayAppearance
import app.cleanmeter.updater.AutoUpdater
import app.cleanmeter.updater.UpdateState

/**
 * jpackage injects the packaged version as a JVM property. Reading it here
 * keeps the sidebar label in sync with the actual release instead of the
 * hard-coded "1.1.0" that shipped long after the version had moved on.
 */
private val appVersion: String =
    System.getProperty("jpackage.app-version")?.takeIf { it.isNotBlank() } ?: "dev"

@Composable
fun WindowScope.Settings(
    isDarkTheme: Boolean,
    isMaximized: Boolean,
    viewModel: SettingsViewModel = viewModel(),
    onCloseRequest: () -> Unit,
    onMinimizeRequest: () -> Unit,
    onMaximizeRequest: () -> Unit,
    getOverlayPosition: () -> IntOffset,
    onExitRequest: () -> Unit,
) = AppTheme(isDarkTheme) {
    val settingsState by viewModel.state.collectAsState(SettingsState())
    val updaterState by AutoUpdater.state.collectAsState()

    if (settingsState.overlaySettings == null) {
        return@AppTheme
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(LocalColorScheme.current.background.surface)
            .border(1.dp, LocalColorScheme.current.border.subtle, RoundedCornerShape(12.dp))
    ) {
        WindowDraggableArea {
            TopBar(
                isMaximized = isMaximized,
                onCloseRequest = onCloseRequest,
                onMinimizeRequest = onMinimizeRequest,
                onMaximizeRequest = onMaximizeRequest,
            )
        }

        var selectedTabIndex by remember {
            mutableStateOf(
                System.getenv("CLEANMETER_SETTINGS_TAB")?.toIntOrNull()?.coerceIn(0, 4) ?: 0
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            if (!settingsState.adminConsent) {
                AdminConsent(
                    isDarkTheme = isDarkTheme,
                    onDeny = onExitRequest,
                    onAllow = {
                        viewModel.onEvent(SettingsEvent.ConsentGiven)
                    }
                )
            } else {
                val tabs = listOf(
                    Triple(0, tr("Stats"), tr("Live sensors and real-time readings")),
                    Triple(1, tr("Style"), tr("Position, opacity and graph style")),
                    Triple(2, tr("Customize"), tr("Themes, colors, layout and typography")),
                    Triple(3, tr("Settings"), tr("Startup, language and appearance")),
                    Triple(4, tr("Help"), tr("Setup, FAQ and known limits")),
                )
                val currentTab = tabs.firstOrNull { it.first == selectedTabIndex } ?: tabs.first()

                Row(modifier = Modifier.fillMaxSize()) {
                    Sidebar(
                        tabs = tabs,
                        selectedIndex = selectedTabIndex,
                        isRuntimeAvailable = settingsState.isRuntimeAvailable,
                        onSelect = { selectedTabIndex = it },
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                    ) {
                        ScreenHeader(
                            title = currentTab.second,
                            subtitle = currentTab.third,
                            isRuntimeAvailable = settingsState.isRuntimeAvailable,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            TabContent(
                                selectedTabIndex = selectedTabIndex,
                                settingsState = settingsState,
                                viewModel = viewModel,
                                getOverlayPosition = getOverlayPosition,
                            )
                        }
                    }
                }

                if (updaterState !is UpdateState.NotAvailable && settingsState.isRuntimeAvailable) {
                    UpdateToast()
                }
                if (!settingsState.isRuntimeAvailable) {
                    RuntimeToast()
                }
            }
        }
    }
}

@Composable
private fun Sidebar(
    tabs: List<Triple<Int, String, String>>,
    selectedIndex: Int,
    isRuntimeAvailable: Boolean,
    onSelect: (Int) -> Unit,
) {
    val colors = LocalColorScheme.current
    val icons = listOf(
        "icons/data_usage.svg",
        "icons/layers.svg",
        "icons/sensors.svg",
        "icons/settings.svg",
        "icons/help.svg",
    )

    Column(
        modifier = Modifier
            .width(190.dp)
            .fillMaxHeight()
            .background(colors.background.surfaceRaised)
            .padding(horizontal = 14.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = tr("Navigation").uppercase(),
            style = LocalTypography.current.labelSSemiBold,
            color = colors.text.paragraph2,
            letterSpacing = 1.1.sp,
        )
        Spacer(modifier = Modifier.height(4.dp))

        tabs.forEach { (index, label, _) ->
            NavItem(
                label = label,
                icon = icons[index],
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.background.surfaceSunkenSubtle)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(
                            if (isRuntimeAvailable) colors.background.success else colors.background.danger,
                            CircleShape,
                        )
                )
                Text(
                    text = tr(if (isRuntimeAvailable) "Monitoring active" else "Monitoring offline"),
                    style = LocalTypography.current.labelSMedium,
                    color = colors.text.paragraph1,
                )
            }
            Text(
                text = "CleanMeter Fork · $appVersion",
                style = LocalTypography.current.labelS,
                color = colors.text.paragraph2,
            )
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalColorScheme.current
    val contentColor = if (selected) colors.text.heading else colors.text.paragraph1

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) colors.background.brand.copy(alpha = 0.12f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(18.dp)
                .clip(CircleShape)
                .background(if (selected) colors.background.brand else Color.Transparent)
        )
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(contentColor),
        )
        Text(
            text = label,
            style = LocalTypography.current.titleM,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = contentColor,
        )
    }
}

@Composable
private fun ScreenHeader(
    title: String,
    subtitle: String,
    isRuntimeAvailable: Boolean,
) {
    val colors = LocalColorScheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = LocalTypography.current.titleXXL.copy(fontSize = 26.sp, lineHeight = 30.sp),
                color = colors.text.heading,
            )
            Text(
                text = subtitle,
                style = LocalTypography.current.labelM.copy(lineHeight = 18.sp),
                color = colors.text.paragraph1,
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    (if (isRuntimeAvailable) colors.background.success else colors.background.danger)
                        .copy(alpha = 0.16f)
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(
                        if (isRuntimeAvailable) colors.background.success else colors.background.danger,
                        CircleShape,
                    )
            )
            Text(
                text = if (isRuntimeAvailable) "LIVE" else "OFFLINE",
                style = LocalTypography.current.labelSSemiBold,
                color = if (isRuntimeAvailable) colors.background.success else colors.background.danger,
                letterSpacing = 0.8.sp,
            )
        }
    }
}

@Composable
private fun BoxScope.AdminConsent(
    isDarkTheme: Boolean,
    onDeny: () -> Unit,
    onAllow: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp).align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .width(400.dp)
                .background(LocalColorScheme.current.background.surfaceRaised, RoundedCornerShape(12.dp))
                .padding(top = 24.dp)
            ,
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource("icons/onboarding_${if (isDarkTheme) "dark" else "light"}.png"),
                contentDescription = null
            )
        }

        Text(
            text = tr("Administrative Privileges"),
            style = LocalTypography.current.titleXXL,
            color = LocalColorScheme.current.text.heading,
        )

        Text(
            text = tr(
                "Thank you for choosing CleanMeter!\n\n" +
                    "To function properly, CleanMeter requires administrative permissions and access to your local network. " +
                    "This is necessary for our processes to communicate with each other using sockets, for the CPU temperature " +
                    "and power sensors, and for the overlay to stay above games and other apps.\n\n" +
                    "Windows will show one UAC prompt. If you’re okay with this, please grant the permissions below."
            ),
            textAlign = TextAlign.Center,
            style = LocalTypography.current.labelLMedium.copy(
                lineHeight = 20.sp,
            ),
            color = LocalColorScheme.current.text.paragraph1,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledButton(
                label = tr("Close app"),
                containerColor = LocalColorScheme.current.background.surfaceRaised,
                textStyle = LocalTypography.current.titleMMedium,
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp),
                onClick = onDeny
            )
            FilledButton(
                label = tr("Allow"),
                containerColor = LocalColorScheme.current.background.brand,
                textColor = LocalColorScheme.current.text.inverse,
                textStyle = LocalTypography.current.titleMMedium,
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp),
                onClick = onAllow
            )
        }
    }
}

@Composable
private fun TabContent(
    selectedTabIndex: Int,
    settingsState: SettingsState,
    viewModel: SettingsViewModel,
    getOverlayPosition: () -> IntOffset
) {
    when (selectedTabIndex) {
        0 -> StatsUi(
            overlaySettings = settingsState.overlaySettings!!,
            onSectionSwitchToggle = { sectionType, isEnabled ->
                viewModel.onEvent(
                    SettingsEvent.SwitchToggle(
                        sectionType,
                        isEnabled
                    )
                )
            },
            onOptionsToggle = {
                viewModel.onEvent(SettingsEvent.OptionsToggle(it))
            },
            onCustomSensorSelect = { sensorType, sensorId ->
                viewModel.onEvent(SettingsEvent.CustomSensorSelect(sensorType, sensorId))
            },
            onFpsApplicationSelect = {
                viewModel.onEvent(SettingsEvent.FpsApplicationSelect(it))
            },
            getCpuSensorReadings = { settingsState.hardwareData?.cpuReadings() ?: emptyList() },
            getGpuSensorReadings = { settingsState.hardwareData?.gpuReadings() ?: emptyList() },
            getNetworkSensorReadings = { settingsState.hardwareData?.networkReadings() ?: emptyList() },
            getHardwareSensors = { settingsState.hardwareData?.Hardwares ?: emptyList() },
            getPresentMonApps = { settingsState.hardwareData?.PresentMonApps ?: emptyList() },
            onBoundaryChange = { sensorType, boundaries ->
                viewModel.onEvent(SettingsEvent.BoundarySet(sensorType, boundaries))
            },
            getSensor = {
                when (it) {
                    SensorType.Framerate -> settingsState.overlaySettings.sensors.framerate
                    SensorType.Frametime -> settingsState.overlaySettings.sensors.frametime
                    SensorType.CpuTemp -> settingsState.overlaySettings.sensors.cpuTemp
                    SensorType.CpuUsage -> settingsState.overlaySettings.sensors.cpuUsage
                    SensorType.GpuTemp -> settingsState.overlaySettings.sensors.gpuTemp
                    SensorType.GpuUsage -> settingsState.overlaySettings.sensors.gpuUsage
                    SensorType.VramUsage -> settingsState.overlaySettings.sensors.vramUsage
                    SensorType.TotalVramUsed -> settingsState.overlaySettings.sensors.totalVramUsed
                    SensorType.RamUsage -> settingsState.overlaySettings.sensors.ramUsage
                    SensorType.UpRate -> settingsState.overlaySettings.sensors.upRate
                    SensorType.DownRate -> settingsState.overlaySettings.sensors.downRate
                    SensorType.NetGraph -> settingsState.overlaySettings.sensors.upRate // no sensor for netgraph
                    SensorType.CpuConsumption -> settingsState.overlaySettings.sensors.cpuConsumption
                    SensorType.GpuConsumption -> settingsState.overlaySettings.sensors.gpuConsumption
                }
            }
        )

        1 -> StyleUi(
            overlaySettings = settingsState.overlaySettings!!,
            getOverlayPosition = getOverlayPosition,
            onOverlayPositionIndex = { viewModel.onEvent(SettingsEvent.OverlayPositionIndexSelect(it)) },
            onOverlayCustomPosition = { offset, isPositionLocked ->
                viewModel.onEvent(
                    SettingsEvent.OverlayCustomPositionSelect(
                        offset,
                        isPositionLocked
                    )
                )
            },
            onLayoutChange = { viewModel.onEvent(SettingsEvent.OverlayOrientationSelect(it)) },
            onOpacityChange = { viewModel.onEvent(SettingsEvent.OverlayOpacityChange(it)) },
            onGraphTypeChange = { viewModel.onEvent(SettingsEvent.OverlayGraphChange(it)) },
            onOverlayCustomPositionEnable = { viewModel.onEvent(SettingsEvent.OverlayCustomPositionEnable(it)) },
            onDisplaySelect = {
                viewModel.onEvent(SettingsEvent.DisplaySelect(it))
            },
        )

        2 -> CustomizeUi(
            appearance = settingsState.overlaySettings!!.appearance,
            progressType = settingsState.overlaySettings!!.progressType,
            onAppearanceChange = { viewModel.onEvent(SettingsEvent.AppearanceChange(it)) },
            onProgressTypeChange = { viewModel.onEvent(SettingsEvent.OverlayGraphChange(it)) },
            onReset = { viewModel.onEvent(SettingsEvent.AppearanceChange(OverlayAppearance())) },
        )

        3 -> AppSettingsUi(overlaySettings = settingsState.overlaySettings!!, onEvent = viewModel::onEvent)
        4 -> HelpSettingsUi(overlaySettings = settingsState.overlaySettings!!, onEvent = viewModel::onEvent, logSink = settingsState.logSink)
        else -> Unit
    }
}
