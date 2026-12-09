package com.miscuentas.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColor
import com.miscuentas.app.MainActivity
import com.miscuentas.app.R
import com.miscuentas.app.ui.theme.DarkMode
import com.miscuentas.app.ui.theme.ThemePalette
import com.miscuentas.app.ui.theme.colorSchemeFor
import androidx.glance.ColorFilter
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.color.ColorProviders
import androidx.glance.layout.Box
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders as m3ColorProviders
import com.miscuentas.app.app
import com.miscuentas.app.data.Bill
import com.miscuentas.app.domain.BillStatus
import com.miscuentas.app.domain.Money
import com.miscuentas.app.domain.dayMonth
import com.miscuentas.app.domain.monthName
import com.miscuentas.app.domain.relativeDue
import com.miscuentas.app.domain.statusOf
import com.miscuentas.app.domain.daysUntil
import com.miscuentas.app.domain.totalsOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

internal data class WidgetData(
    val month: String,
    val toReserve: Long,
    val remaining: Long,
    val next: List<Bill>,
    val today: LocalDate,
)

private val Amber = ColorProvider(day = Color(0xFF9A5B00), night = Color(0xFFFFB951))
private val Red = ColorProvider(day = Color(0xFFBA1A1A), night = Color(0xFFFFB4AB))

class BillsWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) { load(context) }
        val colors = widgetColors(context)
        provideContent {
            GlanceTheme(colors = colors ?: GlanceTheme.colors) { WidgetContent(data) }
        }
    }

    private suspend fun load(context: Context): WidgetData {
        val repo = context.app.repository
        val ym = YearMonth.now()
        val today = LocalDate.now()
        repo.ensureMonth(ym)
        val totals = totalsOf(repo.monthBills(ym), today)
        return WidgetData(
            month = ym.monthName(),
            toReserve = totals.toReserve,
            remaining = totals.remaining,
            next = repo.nextUnpaid(ym.atDay(1), 3),
            today = today,
        )
    }
}

@Composable
internal fun WidgetContent(d: WidgetData) {
    val onSurface = GlanceTheme.colors.onSurface
    val muted = GlanceTheme.colors.onSurfaceVariant
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Text("Cuentas · ${d.month}", style = TextStyle(color = muted, fontSize = 12.sp, fontWeight = FontWeight.Medium))
        Spacer(GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("A reservar", style = TextStyle(color = muted, fontSize = 11.sp))
                Text(Money.format(d.toReserve), style = TextStyle(color = onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("Falta pagar", style = TextStyle(color = muted, fontSize = 11.sp))
                Text(
                    Money.format(d.remaining),
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                )
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        if (d.next.isEmpty()) {
            Text("No hay cuentas pendientes", style = TextStyle(color = muted, fontSize = 13.sp))
        } else {
            d.next.forEach { b -> BillRow(b, d.today) }
        }
    }
}

/** Los colores del widget siguen el tema elegido en la app. */
private fun widgetColors(context: Context): ColorProviders? {
    val a = context.app.settings.appearance.value
    if (a.palette == ThemePalette.DINAMICO && a.darkMode == DarkMode.SISTEMA && !a.amoled && ThemePalette.dynamicAvailable) {
        return null // colores dinámicos por defecto de Glance
    }
    val light = colorSchemeFor(context, a.palette, dark = false)
    val dark = colorSchemeFor(context, a.palette, dark = true, amoled = a.amoled)
    return when (a.darkMode) {
        DarkMode.SISTEMA -> m3ColorProviders(light = light, dark = dark)
        DarkMode.CLARO -> m3ColorProviders(light = light, dark = light)
        DarkMode.OSCURO -> m3ColorProviders(light = dark, dark = dark)
    }
}

@Composable
private fun BillRow(b: Bill, today: LocalDate) {
    val status = statusOf(b, today)
    val accent: GlanceColor = when (status) {
        BillStatus.OVERDUE -> Red
        BillStatus.DUE_SOON -> Amber
        else -> GlanceTheme.colors.onSurfaceVariant
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(b.dueDate.dayMonth(), style = TextStyle(color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium))
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(b.name, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp))
            Text(relativeDue(daysUntil(b.dueDate, today)), maxLines = 1, style = TextStyle(color = accent, fontSize = 11.sp))
        }
        Text(Money.format(b.amount), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium))
        // Botón ✓: marca la cuenta como pagada sin abrir la app.
        Box(
            modifier = GlanceModifier
                .size(40.dp)
                .cornerRadius(20.dp)
                .clickable(actionRunCallback<MarkPaidAction>(actionParametersOf(MarkPaidAction.BillIdKey to b.id)))
                .semantics { contentDescription = "Marcar ${b.name} como pagada" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_check),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(24.dp),
            )
        }
    }
}

class BillsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BillsWidget()
}
