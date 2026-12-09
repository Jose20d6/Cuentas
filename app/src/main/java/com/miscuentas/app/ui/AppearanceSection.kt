package com.miscuentas.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.miscuentas.app.ui.theme.Appearance
import com.miscuentas.app.ui.theme.DarkMode
import com.miscuentas.app.ui.theme.ThemePalette
import com.miscuentas.app.ui.theme.colorSchemeFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSection(appearance: Appearance, isDark: Boolean, onChange: (Appearance) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Apariencia", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ThemePalette.available().forEach { p ->
                PaletteSwatch(p, selected = p == appearance.palette, isDark = isDark) {
                    onChange(appearance.copy(palette = p))
                }
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            DarkMode.entries.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = appearance.darkMode == m,
                    onClick = { onChange(appearance.copy(darkMode = m)) },
                    shape = SegmentedButtonDefaults.itemShape(i, DarkMode.entries.size),
                ) { Text(m.label) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Negro puro")
                Text(
                    "Fondo negro en modo oscuro: se ve mejor y gasta menos batería en pantallas AMOLED.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = appearance.amoled,
                enabled = appearance.darkMode != DarkMode.CLARO,
                onCheckedChange = { onChange(appearance.copy(amoled = it)) },
            )
        }
    }
}

/** Círculo con los colores principales del tema, como el selector de fondos de Android. */
@Composable
private fun PaletteSwatch(palette: ThemePalette, selected: Boolean, isDark: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val scheme = remember(palette, isDark) { colorSchemeFor(context, palette, isDark) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = "Tema ${palette.label}" }
            .padding(vertical = 6.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHighest,
            modifier = Modifier
                .size(56.dp)
                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
        ) {
            Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(44.dp)) {
                    drawArc(scheme.primary, startAngle = 180f, sweepAngle = 180f, useCenter = true)
                    drawArc(scheme.secondaryContainer, startAngle = 90f, sweepAngle = 90f, useCenter = true)
                    drawArc(scheme.tertiary, startAngle = 0f, sweepAngle = 90f, useCenter = true)
                }
                if (selected) {
                    Surface(shape = CircleShape, color = scheme.primaryContainer, modifier = Modifier.size(24.dp)) {
                        Icon(
                            Icons.Filled.Check, contentDescription = null,
                            tint = scheme.onPrimaryContainer, modifier = Modifier.padding(3.dp),
                        )
                    }
                }
            }
        }
        Text(
            palette.label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
