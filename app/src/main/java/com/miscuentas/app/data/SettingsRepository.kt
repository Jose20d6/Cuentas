package com.miscuentas.app.data

import android.content.Context
import com.miscuentas.app.ui.theme.Appearance
import com.miscuentas.app.ui.theme.DarkMode
import com.miscuentas.app.ui.theme.ThemePalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationSettings(
    val advanceEnabled: Boolean = true,
    val daysBefore: Int = 3,
    val dueDayEnabled: Boolean = true,
    val hour: Int = 9,
)

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<NotificationSettings> = _state.asStateFlow()

    val current get() = _state.value

    private fun read() = NotificationSettings(
        advanceEnabled = prefs.getBoolean("advanceEnabled", true),
        daysBefore = prefs.getInt("daysBefore", 3),
        dueDayEnabled = prefs.getBoolean("dueDayEnabled", true),
        hour = prefs.getInt("hour", 9),
    )

    fun update(s: NotificationSettings) {
        prefs.edit()
            .putBoolean("advanceEnabled", s.advanceEnabled)
            .putInt("daysBefore", s.daysBefore)
            .putBoolean("dueDayEnabled", s.dueDayEnabled)
            .putInt("hour", s.hour)
            .apply()
        _state.value = s
    }

    private val _appearance = MutableStateFlow(readAppearance())
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    private fun readAppearance() = Appearance(
        palette = ThemePalette.fromName(prefs.getString("palette", null)),
        darkMode = DarkMode.entries.firstOrNull { it.name == prefs.getString("darkMode", null) } ?: DarkMode.SISTEMA,
        amoled = prefs.getBoolean("amoled", false),
    )

    fun updateAppearance(a: Appearance) {
        prefs.edit()
            .putString("palette", a.palette.name)
            .putString("darkMode", a.darkMode.name)
            .putBoolean("amoled", a.amoled)
            .apply()
        _appearance.value = a
    }

    var notificationPermissionAsked: Boolean
        get() = prefs.getBoolean("permAsked", false)
        set(v) = prefs.edit().putBoolean("permAsked", v).apply()
}
