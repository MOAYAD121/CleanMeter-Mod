package app.cleanmeter.core.os

import java.util.prefs.Preferences

const val OVERLAY_SETTINGS_PREFERENCE_KEY = "OVERLAY_SETTINGS_PREFERENCE_KEY"
const val PREFERENCE_START_MINIMIZED = "PREFERENCE_START_MINIMIZED"
const val PREFERENCE_PERMISSION_CONSENT = "PREFERENCE_PERMISSION_CONSENT"

object PreferencesRepository {

    // Use a fork-specific node. The original CleanMeter stores its settings
    // under app/cleanmeter/core/os; sharing that node made the two applications
    // overwrite each other's language, consent and overlay preferences when
    // both were installed side by side.
    private val prefs = Preferences.userRoot().node("app/cleanmeterfork/core/os")

    fun getPreferenceString(key: String): String? = prefs.get(key, null)
    fun getPreferenceBoolean(key: String, defaultValue: Boolean = false): Boolean = prefs.getBoolean(key, defaultValue)
    fun getPreferenceBooleanNullable(key: String): Boolean? {
        return if (prefs.keys().any { it == key }) {
            prefs.getBoolean(key, false)
        } else {
            null
        }
    }

    fun setPreference(key: String, value: String) = prefs.put(key, value)
    fun setPreferenceBoolean(key: String, value: Boolean) = prefs.putBoolean(key, value)
    fun clear() = prefs.clear()
}