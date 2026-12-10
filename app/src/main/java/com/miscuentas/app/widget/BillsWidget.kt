package com.miscuentas.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.color.ColorProviders
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders as m3ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColor
import com.miscuentas.app.MainActivity
import com.miscuentas.app.R
import com.miscuentas.app.app
import com.miscuentas.app.data.Bill
import com.miscuentas.app.domain.BillGroup
import com.miscuentas.app.domain.BillStatus
import com.miscuentas.app.domain.Money
import com.miscuentas.app.domain.groupUpcoming
import com.miscuentas.app.domain.monthName
import com.miscuentas.app.domain.shortDate
import com.miscuentas.app.domain.statusOf
import com.miscuentas.app.domain.totalsOf
import com.miscuentas.app.ui.theme.DarkMode
import com.miscuentas.app.ui.theme.ThemePalette
import com.miscuentas.app.ui.theme.colorSchemeFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.miscuentas.app.ui.theme.Appearance
import java.time.LocalDate
import java.time.YearMonth

internal data class WidgetData(
    val month: String,
    val toReserve: Long,
    val remaining: Long,
    val groups: List<BillGroup>,
    val today: LocalDate,
)

private val Amber = ColorProvider(day = Color(0xFF9A5B00), night = Color(0xFFFFB951))
private val Red = ColorProvider(day = Color(0xFFBA1A1A), night = Color(0xFFFFB4AB))

class BillsWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now()
        withContext(Dispatchers.IO) { context.app.repository.prepareWidget(today) }
        // La sesión del widget queda viva un rato después de cada toque: los datos tienen que llegar
        // en vivo desde la base (Flow), no cargarse una sola vez, o un toque posterior repinta datos viejos.
        val dataFlow = widgetData(context, today)
        val initial = dataFlow.first()
        val settings = context.app.settings
        provideContent {
            val data by dataFlow.collectAsState(initial)
            val appearance by settings.appearance.collectAsState()
            val colors = remember(appearance) { widgetColors(context, appearance) }
            GlanceTheme(colors = colors ?: GlanceTheme.colors) { WidgetContent(data) }
        }
    }
}

/** Datos del widget que se actualizan solos cuando cambia la base (pagar, editar, importar...). */
internal fun widgetData(context: Context, today: LocalDate): Flow<WidgetData> {
    val repo = context.app.repository
    val ym = YearMonth.from(today)
    return combine(repo.observeMonth(ym), repo.observeWidgetBills(today)) { month, unpaid ->
        val totals = totalsOf(month, today)
        WidgetData(
            month = ym.monthName(),
            toReserve = totals.toReserve,
            remaining = totals.remaining,
            groups = groupUpcoming(unpaid, today),
            today = today,
        )
    }.flowOn(Dispatchers.IO)
}

@Composable
internal fun WidgetContent(d: WidgetData) {
    val muted = GlanceTheme.colors.onSurfaceVariant
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Encabezado: abre la app
        Column(modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
            Text("Cuentas · ${d.month}", style = TextStyle(color = muted, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 2.dp)) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("A reservar", style = TextStyle(color = muted, fontSize = 11.sp))
                    Text(Money.format(d.toReserve), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold))
                }
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("Falta pagar", style = TextStyle(color = muted, fontSize = 11.sp))
                    Text(Money.format(d.remaining), style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        if (d.groups.isEmpty()) {
            Text("No hay cuentas pendientes", style = TextStyle(color = muted, fontSize = 13.sp))
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                d.groups.forEachIndexed { i, g ->
                    item(itemId = -1L - i) { GroupHeader(g.title, first = i == 0) }
                    items(g.bills, itemId = { it.id }) { b -> BillRow(b, d.today) }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String, first: Boolean) {
    Text(
        title,
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold),
        modifier = GlanceModifier.fillMaxWidth().padding(top = if (first) 2.dp else 10.dp, bottom = 2.dp),
    )
}

/** Los colores del widget siguen el tema elegido en la app. */
private fun widgetColors(context: Context, a: Appearance): ColorProviders? {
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
    val dateColor: GlanceColor = when (statusOf(b, today)) {
        BillStatus.OVERDUE -> Red
        BillStatus.DUE_SOON -> Amber
        else -> GlanceTheme.colors.onSurfaceVariant
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Círculo: marca la cuenta como pagada sin abrir la app.
        Box(
            modifier = GlanceModifier
                .size(36.dp)
                .cornerRadius(18.dp)
                .clickable(actionRunCallback<MarkPaidAction>(actionParametersOf(MarkPaidAction.BillIdKey to b.id)))
                .semantics { contentDescription = "Marcar ${b.name} como pagada" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_circle),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.size(22.dp),
            )
        }
        Spacer(GlanceModifier.width(6.dp))
        Row(
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(b.name, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                Text(Money.format(b.amount), maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
            }
            Spacer(GlanceModifier.width(6.dp))
            Text(b.dueDate.shortDate(), maxLines = 1, style = TextStyle(color = dateColor, fontSize = 12.sp))
        }
    }
}

class BillsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BillsWidget()
}
