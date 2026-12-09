package com.miscuentas.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miscuentas.app.data.RecurringAccount
import com.miscuentas.app.domain.Money

@Composable
fun AccountsScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<RecurringAccount?>(null) }
    val list = accounts ?: return
    val monthlyTotal = list.filter { it.active }.sumOf { it.estimatedAmount }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Estimado mensual de fijas activas: ${Money.format(monthlyTotal)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        if (list.isEmpty()) {
            item {
                Text(
                    "Todavía no hay cuentas fijas.\nCreá una con \"Nueva fija\" o importá un CSV desde Ajustes.",
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(list, key = { it.id }) { acc ->
            Card(
                onClick = { editing = acc },
                colors = CardDefaults.cardColors(
                    containerColor = if (acc.active) MaterialTheme.colorScheme.surfaceContainerHigh
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(acc.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Vence el día ${acc.dueDay}" + if (acc.active) "" else " · Pausada",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(Money.format(acc.estimatedAmount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    SpacerW(8)
                    Switch(checked = acc.active, onCheckedChange = { vm.updateRecurring(acc.copy(active = it)) })
                }
            }
        }
    }

    editing?.let { acc ->
        AccountDialog(
            account = acc,
            onDismiss = { editing = null },
            onSave = { name, day, amount, active, _ ->
                vm.updateRecurring(acc.copy(name = name, dueDay = day, estimatedAmount = amount, active = active))
            },
            onDelete = { vm.deleteRecurring(acc) },
        )
    }
}
