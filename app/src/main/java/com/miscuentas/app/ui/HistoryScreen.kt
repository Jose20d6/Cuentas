package com.miscuentas.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miscuentas.app.domain.LOCALE_AR
import com.miscuentas.app.domain.Money
import com.miscuentas.app.domain.MonthPoint
import com.miscuentas.app.domain.monthlySeries
import com.miscuentas.app.domain.percentChange
import com.miscuentas.app.domain.title
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

/** Ícono de gráfico de barras (no está en los íconos básicos de Material). */
val BarChartIcon: ImageVector = materialIcon(name = "BarChart") {
    materialPath {
        moveTo(5f, 9.2f); horizontalLineToRelative(3f); verticalLineTo(19f); horizontalLineTo(5f); close()
        moveTo(10.6f, 5f); horizontalLineToRelative(2.8f); verticalLineToRelative(14f); horizontalLineToRelative(-2.8f); close()
        moveTo(16.2f, 13f); horizontalLineTo(19f); verticalLineToRelative(6f); horizontalLineToRelative(-2.8f); close()
    }
}

private val MONTH_SHORT = DateTimeFormatter.ofPattern("MMM", LOCALE_AR)
private fun YearMonth.shortLabel(): String {
    val m = format(MONTH_SHORT).replace(".", "")
    return if (monthValue == 1) "$m ${year % 100}" else m
}

@Composable
fun HistoryScreen(vm: MainViewModel, onOpenMonth: (YearMonth) -> Unit, modifier: Modifier = Modifier) {
    val rows by vm.monthlyTotals.collectAsStateWithLifecycle()
    val names by vm.historyNames.collectAsStateWithLifecycle()
    val filter by vm.historyFilter.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val current = YearMonth.from(today)
    val series = remember(rows, current) { monthlySeries(rows, current) }
    var selected by remember(series) { mutableStateOf(series.indexOfFirst { it.month == current }.takeIf { it >= 0 } ?: series.lastIndex) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Filtro: todas las cuentas o una sola (para ver cómo aumentó, por ejemplo, la luz)
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == null, onClick = { vm.setHistoryFilter(null) }, label = { Text("Todas") })
                names.forEach { n ->
                    FilterChip(selected = filter.equals(n, ignoreCase = true), onClick = { vm.setHistoryFilter(n) }, label = { Text(n) })
                }
            }
        }
        if (series.isEmpty()) {
            item {
                Text(
                    "Todavía no hay datos. A medida que pasen los meses vas a ver acá cuánto gastaste en cada uno.",
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@LazyColumn
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (filter == null) "Total por mes" else "$filter por mes",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Tocá una barra para ver el detalle",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    BarChart(series, selected, current, onSelect = { selected = it })
                    series.getOrNull(selected)?.let { p ->
                        Spacer(Modifier.height(12.dp))
                        SelectedSummary(p, series.getOrNull(selected - 1), current, onOpenMonth)
                    }
                }
            }
        }
        item { StatsRow(series.filter { it.hasData && it.month <= current }) }
        // Vista de tabla (también sirve como alternativa accesible al gráfico)
        item { Text("Mes a mes", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
        items(series.indices.reversed().toList(), key = { series[it].month.toString() }) { i ->
            MonthRow(series[i], series.getOrNull(i - 1), current, onClick = { onOpenMonth(series[i].month) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun BarChart(series: List<MonthPoint>, selected: Int, current: YearMonth, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = cs.onSurface, fontWeight = FontWeight.SemiBold)
    val max = series.maxOf { it.total }.coerceAtLeast(1)
    val step = niceStep(max)
    val top = step * ceil(max.toDouble() / step).toLong()
    val ticks = (0..(top / step).toInt()).map { it * step }
    val description = series.joinToString(". ") { "${it.month.title()}: ${Money.format(it.total)}" }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .semantics { contentDescription = "Gráfico de barras. $description" }
            .pointerInput(series) {
                detectTapGestures { pos ->
                    val left = 56.dp.toPx()
                    val slot = (size.width - left) / series.size
                    val i = ((pos.x - left) / slot).toInt()
                    if (i in series.indices) onSelect(i)
                }
            },
    ) {
        val left = 56.dp.toPx()
        val bottomPad = 22.dp.toPx()
        val topPad = 20.dp.toPx()
        val plotH = size.height - bottomPad - topPad
        fun y(v: Long) = topPad + plotH * (1f - v.toFloat() / top)

        // Grilla y eje Y (recesivos)
        ticks.forEach { t ->
            val yy = y(t)
            drawLine(cs.outlineVariant, Offset(left, yy), Offset(size.width, yy), strokeWidth = 1.dp.toPx())
            val label = measurer.measure(Money.compact(t), axisStyle)
            drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), yy - label.size.height / 2f))
        }

        val slot = (size.width - left) / series.size
        val barW = (slot * 0.6f).coerceAtMost(36.dp.toPx())
        series.forEachIndexed { i, p ->
            val cx = left + slot * i + slot / 2
            val isSel = i == selected
            val projected = p.month > current
            val color = when {
                isSel -> cs.primary
                projected -> lerp(cs.surfaceContainerLow, cs.primary, 0.3f)
                else -> lerp(cs.surfaceContainerLow, cs.primary, 0.55f)
            }
            if (p.total > 0) roundedTopBar(color, cx - barW / 2, y(p.total), barW, y(0) - y(p.total), 4.dp.toPx())
            // Etiqueta del mes
            val ml = measurer.measure(p.month.shortLabel(), if (isSel) axisStyle.copy(color = cs.onSurface, fontWeight = FontWeight.Bold) else axisStyle)
            drawText(ml, topLeft = Offset(cx - ml.size.width / 2f, size.height - ml.size.height))
            // Valor sólo en la barra seleccionada
            if (isSel) {
                val vl = measurer.measure(Money.compact(p.total), valueStyle)
                val x = (cx - vl.size.width / 2f).coerceIn(left, size.width - vl.size.width)
                drawText(vl, topLeft = Offset(x, y(p.total) - vl.size.height - 2.dp.toPx()))
            }
        }
    }
}

/** Barra con las esquinas de arriba redondeadas, apoyada en la base. */
private fun DrawScope.roundedTopBar(color: androidx.compose.ui.graphics.Color, x: Float, y: Float, w: Float, h: Float, r: Float) {
    val rr = r.coerceAtMost(h).coerceAtMost(w / 2)
    val path = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = x, top = y, right = x + w, bottom = y + h,
                topLeftCornerRadius = CornerRadius(rr), topRightCornerRadius = CornerRadius(rr),
                bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
            )
        )
    }
    drawPath(path, color)
}

/** Paso "redondo" para la grilla: 1, 2 o 5 × 10^n, con 3-5 líneas. */
private fun niceStep(max: Long): Long {
    val raw = max / 4.0
    val mag = 10.0.pow(kotlin.math.floor(log10(raw.coerceAtLeast(1.0))))
    val f = raw / mag
    val nice = when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 5 -> 5.0; else -> 10.0 }
    return (nice * mag).toLong().coerceAtLeast(1)
}

@Composable
private fun SelectedSummary(p: MonthPoint, prev: MonthPoint?, current: YearMonth, onOpenMonth: (YearMonth) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                p.month.title() + if (p.month > current) " (proyectado)" else "",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(Money.format(p.total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            ChangeText(prev, p)
            if (p.month == current && p.paid < p.total) {
                Text(
                    "Pagado ${Money.format(p.paid)} de ${Money.format(p.total)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(onClick = { onOpenMonth(p.month) }) { Text("Ver mes") }
    }
}

@Composable
private fun ChangeText(prev: MonthPoint?, p: MonthPoint) {
    val pct = prev?.takeIf { it.hasData }?.let { percentChange(it.total, p.total) } ?: return
    val word = when {
        pct > 0 -> "▲ $pct% más"
        pct < 0 -> "▼ ${abs(pct)}% menos"
        else -> "Igual"
    }
    Text(
        "$word que ${prev.month.title().substringBefore(" ").lowercase()}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun StatsRow(past: List<MonthPoint>) {
    if (past.isEmpty()) return
    val avg = past.sumOf { it.total } / past.size
    val maxP = past.maxBy { it.total }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile("Promedio mensual", Money.format(avg), "${past.size} ${if (past.size == 1) "mes" else "meses"}", Modifier.weight(1f))
        StatTile("Mes más alto", Money.format(maxP.total), maxP.month.title(), Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, value: String, caption: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MonthRow(p: MonthPoint, prev: MonthPoint?, current: YearMonth, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(p.month.title() + if (p.month > current) " · proyectado" else "", style = MaterialTheme.typography.bodyLarge)
            ChangeText(prev, p)
        }
        Text(Money.format(p.total), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onClick) { Text("Ver") }
    }
}
