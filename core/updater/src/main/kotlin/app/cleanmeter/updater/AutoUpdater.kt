package app.cleanmeter.updater

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed class UpdateState {
    data object NotAvailable : UpdateState()
    data class Available(val version: String) : UpdateState()
    data class Downloading(val version: String, val progress: Float) : UpdateState()
    data class Downloaded(val version: String, val file: java.io.File) : UpdateState()
}

/**
 * The upstream CleanMeter updater downloaded a ZIP from the original author's
 * GitHub releases and replaced the whole application image. In this fork that
 * would overwrite every security and localization fix with CleanMeter 1.1.0,
 * including the vulnerable WinRing0 driver and the LocalSystem service.
 *
 * Updates are therefore intentionally disabled. The state is always
 * NotAvailable, so no network request is made and the update toast never
 * appears. Distributors should publish new builds themselves and keep the
 * source available under the GPL.
 */
object AutoUpdater {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.NotAvailable)
    val state: StateFlow<UpdateState> = _state

    val currentLiveVersion: String
        get() = ""

    fun downloadUpdate() = Unit

    fun prepareForManualUpdate() = Unit

    fun cancelDownload() = Unit
}
