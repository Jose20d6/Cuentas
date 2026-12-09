package com.miscuentas.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miscuentas.app.notify.Notifications
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier = Modifier, onRequestPermission: () -> Unit) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val importErrors by vm.importErrors.collectAsStateWithLifecycle()
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    val isDark = appearance.isDark(isSystemInDarkTheme())

    // Re-chequear el permiso al volver de los ajustes del sistema.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    val canPost = remember(resumeTick) { Notifications.canPost(context) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(vm::exportCsv)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importCsv)
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openNotificationSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppearanceSection(appearance, isDark, vm::updateAppearance)

        HorizontalDivider()
        Text("Notificaciones", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

        if (!canPost) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Las notificaciones están desactivadas, no vas a recibir avisos de vencimiento.")
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notifications.hasPermission(context)) {
                            onRequestPermission()
                            // Si el usuario ya lo rechazó dos veces el sistema no vuelve a preguntar.
                        } else {
                            openNotificationSettings()
                        }
                    }) { Text("Permitir notificaciones") }
                    TextButton(onClick = ::openNotificationSettings) { Text("Abrir ajustes de notificaciones") }
                }
            }
        }

        SettingRow("Avisar antes del vencimiento", s.advanceEnabled) { vm.updateSettings(s.copy(advanceEnabled = it)) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Días antes", Modifier.weight(1f), color = if (s.advanceEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            Stepper(
                value = s.daysBefore, range = 1..15, enabled = s.advanceEnabled,
                format = { if (it == 1) "1 día" else "$it días" },
                onChange = { vm.updateSettings(s.copy(daysBefore = it)) },
            )
        }
        SettingRow("Avisar el día del vencimiento", s.dueDayEnabled) { vm.updateSettings(s.copy(dueDayEnabled = it)) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Hora del aviso", Modifier.weight(1f))
            Stepper(
                value = s.hour, range = 0..23,
                format = { "%02d:00".format(it) },
                onChange = { vm.updateSettings(s.copy(hour = it)) },
            )
        }
        Text(
            "Las cuentas ya pagadas no se avisan. Desde la notificación podés marcarla como pagada.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = { Notifications.showTest(context) }, enabled = canPost) { Text("Probar notificación") }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Samsung: que los avisos lleguen a tiempo", style = MaterialTheme.typography.titleSmall)
                Text(
                    "One UI puede frenar las apps en segundo plano. En Ajustes del teléfono → Aplicaciones → Mis Cuentas → " +
                        "Batería, elegí \"Sin restricciones\". También revisá que no esté en \"Aplicaciones en suspensión\" " +
                        "(Cuidado del dispositivo → Batería → Límites de uso en segundo plano).",
                    style = MaterialTheme.typography.bodySmall,
                )
                FilledTonalButton(onClick = ::openAppSettings) { Text("Abrir ajustes de la app") }
            }
        }

        HorizontalDivider()
        Text("Datos", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            "CSV separado por \";\" (se abre directo en Excel). Al importar se combinan los datos: " +
                "las fijas se actualizan por nombre y las del mes por nombre + mes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { exportLauncher.launch("mis-cuentas-${LocalDate.now()}.csv") }) { Text("Exportar CSV") }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Importar CSV") }
        }
    }

    if (importErrors.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = vm::clearImportErrors,
            title = { Text("Revisá la importación") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    importErrors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = vm::clearImportErrors) { Text("OK") } },
        )
    }
}

@Composable
private fun SettingRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
