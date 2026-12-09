package com.miscuentas.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider

private val LightColors = lightColorScheme(primary = Color(0xFF1F6A4F), secondary = Color(0xFF4D6358))
private val DarkColors = darkColorScheme(primary = Color(0xFF8BD6B4), secondary = Color(0xFFB3CCBF))

/** Colores de estado que no existen en Material (aviso "vence pronto"). */
@Immutable
data class StatusColors(val warningContainer: Color, val onWarningContainer: Color, val warning: Color)

private val LightStatus = StatusColors(Color(0xFFFFE3BF), Color(0xFF2C1700), Color(0xFF9A5B00))
private val DarkStatus = StatusColors(Color(0xFF5A3A00), Color(0xFFFFDDB3), Color(0xFFFFB951))

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

@Composable
fun MisCuentasTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
