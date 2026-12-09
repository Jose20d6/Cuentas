package com.miscuentas.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miscuentas.app.data.Bill
import com.miscuentas.app.domain.BillStatus
import com.miscuentas.app.domain.Money
import com.miscuentas.app.domain.MonthTotals
import com.miscuentas.app.domain.dayMonth
import com.miscuentas.app.domain.dueText
import com.miscuentas.app.domain.statusOf
import com.miscuentas.app.domain.totalsOf
import com.miscuentas.app.ui.theme.LocalStatusColors
import java.time.LocalDate

@Composable
fun MonthScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val bills by vm.bills.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Bill?>(null) }

    val list = bills ?: return
    val totals = totalsOf(list, today)
    // Primero las impagas por vencimiento, después las pagadas.
    val sorted = list.sortedWith(compareBy<Bill> { it.paid }.thenBy { it.dueDate }.thenBy { it.name.lowercase() })

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SummaryCard(totals) }
        if (sorted.isEmpty()) {
            item {
                Text(
                    "No hay cuentas en este mes.\nAgregá una con el botón \"Agregar\" o cargá tus cuentas fijas.",
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(sorted, key = { it.id }) { bill ->
            BillCard(
                bill = bill,
                today = today,
                onToggle = { vm.togglePaid(bill) },
                onClick = { editing = bill },
            )
        }
    }

    editing?.let { b ->
        BillEditDialog(
            bill = b,
            onDismiss = { editing = null },
            onSave = { vm.saveBill(it) },
            onDelete = { vm.deleteBill(b) },
        )
    }
}

@Composable
private fun SummaryCard(t: MonthTotals) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("A reservar", style = MaterialTheme.typography.labelLarge)
                    Text(Money.format(t.toReserve), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Falta pagar", style = MaterialTheme.typography.labelLarge)
                    Text(
                        Money.format(t.remaining),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { if (t.toReserve > 0) (t.paid.toFloat() / t.toReserve).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.height(8.dp))
            val extra = if (t.overdueCount > 0) " · ${t.overdueCount} vencida${if (t.overdueCount > 1) "s" else ""}" else ""
            Text(
                "Pagado ${Money.format(t.paid)} · ${t.paidCount} de ${t.count} cuentas$extra",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun BillCard(bill: Bill, today: LocalDate, onToggle: () -> Unit, onClick: () -> Unit) {
    val status = statusOf(bill, today)
    val sc = LocalStatusColors.current
    val cs = MaterialTheme.colorScheme
    val (container, accent, label) = when (status) {
        BillStatus.OVERDUE -> Triple(cs.errorContainer, cs.error, "Vencida")
        BillStatus.DUE_SOON -> Triple(sc.warningContainer, sc.warning, "Vence pronto")
        BillStatus.PAID -> Triple(cs.surfaceContainerLow, cs.onSurfaceVariant, "Pagada")
        BillStatus.PENDING -> Triple(cs.surfaceContainerHigh, cs.onSurfaceVariant, "Pendiente")
    }
    val content = when (status) {
        BillStatus.OVERDUE -> cs.onErrorContainer
        BillStatus.DUE_SOON -> sc.onWarningContainer
        BillStatus.PAID -> cs.onSurfaceVariant
        BillStatus.PENDING -> cs.onSurface
    }
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
        // Franja de color: vencida / vence pronto se distinguen con cualquier tema.
        if (status == BillStatus.OVERDUE || status == BillStatus.DUE_SOON) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(accent))
        }
        Row(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PaidToggle(paid = bill.paid, onToggle = onToggle)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    bill.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (bill.paid) TextDecoration.LineThrough else null,
                )
                Text(
                    "${bill.dueDate.dayMonth()} · ${dueText(bill, today)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status == BillStatus.PAID || status == BillStatus.PENDING) content.copy(alpha = 0.8f) else accent,
                    fontWeight = if (status == BillStatus.OVERDUE || status == BillStatus.DUE_SOON) FontWeight.SemiBold else null,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(label, accent)
                    if (!bill.isRecurring) {
                        Spacer(Modifier.width(6.dp))
                        StatusPill("Única", content.copy(alpha = 0.7f))
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(bill.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (bill.amount != bill.estimatedAmount) {
                    Text(
                        "Est. ${Money.format(bill.estimatedAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.7f),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .padding(top = 4.dp)
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

@Composable
private fun PaidToggle(paid: Boolean, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggle)
            .semantics { contentDescription = if (paid) "Marcar como no pagada" else "Marcar como pagada" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .then(
                    if (paid) Modifier.background(cs.primary)
                    else Modifier.border(2.dp, cs.outline, CircleShape)
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (paid) Icon(Icons.Filled.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(18.dp))
        }
    }
}
