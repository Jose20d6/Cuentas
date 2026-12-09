package com.miscuentas.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Colores de estado que no existen en Material (aviso "vence pronto"). */
@Immutable
data class StatusColors(val warningContainer: Color, val onWarningContainer: Color, val warning: Color)

private val LightStatus = StatusColors(Color(0xFFFFE3BF), Color(0xFF2C1700), Color(0xFF9A5B00))
private val DarkStatus = StatusColors(Color(0xFF5A3A00), Color(0xFFFFDDB3), Color(0xFFFFB951))

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

@Composable
fun MisCuentasTheme(appearance: Appearance = Appearance(), content: @Composable () -> Unit) {
    val dark = appearance.isDark(isSystemInDarkTheme())
    val context = LocalContext.current
    val scheme = remember(appearance, dark) { colorSchemeFor(context, appearance.palette, dark, appearance.amoled) }
    CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
