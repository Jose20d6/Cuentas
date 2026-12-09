package com.miscuentas.app.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme

/** Temas de la app. Cada uno genera una paleta Material 3 completa a partir de un color base. */
enum class ThemePalette(val label: String, val seed: Color?, val style: PaletteStyle = PaletteStyle.TonalSpot) {
    DINAMICO("Fondo de pantalla", null),
    BOSQUE("Bosque", Color(0xFF2E7D5B)),
    OCEANO("Océano", Color(0xFF1E6FD9)),
    MENTA("Menta", Color(0xFF1FA597)),
    LAVANDA("Lavanda", Color(0xFF8E6CCF)),
    FRUTILLA("Frutilla", Color(0xFFD9466F), PaletteStyle.Vibrant),
    ATARDECER("Atardecer", Color(0xFFE8603C), PaletteStyle.Vibrant),
    MIEL("Miel", Color(0xFFE0A100)),
    GRAFITO("Grafito", Color(0xFF5F6F80), PaletteStyle.Neutral);

    companion object {
        val dynamicAvailable get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        fun available(): List<ThemePalette> = if (dynamicAvailable) entries else entries.filter { it != DINAMICO }
        fun fromName(name: String?): ThemePalette = entries.firstOrNull { it.name == name } ?: DINAMICO
    }
}

enum class DarkMode(val label: String) { SISTEMA("Sistema"), CLARO("Claro"), OSCURO("Oscuro") }

data class Appearance(
    val palette: ThemePalette = ThemePalette.DINAMICO,
    val darkMode: DarkMode = DarkMode.SISTEMA,
    /** Fondos negros puros en modo oscuro (pantallas AMOLED). */
    val amoled: Boolean = false,
) {
    fun isDark(systemDark: Boolean) = when (darkMode) {
        DarkMode.SISTEMA -> systemDark
        DarkMode.CLARO -> false
        DarkMode.OSCURO -> true
    }
}

fun colorSchemeFor(context: Context, palette: ThemePalette, dark: Boolean, amoled: Boolean = false): ColorScheme {
    val effective = if (palette == ThemePalette.DINAMICO && !ThemePalette.dynamicAvailable) ThemePalette.BOSQUE else palette
    val seed = effective.seed
    if (seed != null) {
        return dynamicColorScheme(seedColor = seed, isDark = dark, isAmoled = amoled && dark, style = effective.style)
    }
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return if (dark && amoled) scheme.toAmoled() else scheme
}

private fun ColorScheme.toAmoled() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0B),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
)
