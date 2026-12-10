package com.miscuentas.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import com.miscuentas.app.data.Bill
import org.junit.Test
import org.junit.Assert.assertTrue
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.miscuentas.app.App
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.glance.appwidget.compose
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetTest {
    @Test fun showsTotalsAndNextBills() = runGlanceAppWidgetUnitTest {
        val today = LocalDate.of(2026, 12, 9)
        fun bill(id: Long, name: String, due: LocalDate, amount: Long) =
            Bill(id = id, name = name, yearMonth = 202612, dueDate = due, estimatedAmount = amount, amount = amount)
        val next = listOf(
            bill(11, "Luz", today.minusDays(1), 2_000_000),
            bill(12, "Internet", today.plusDays(2), 2_500_000),
            bill(13, "Alquiler", today.plusDays(10), 35_000_000),
        )
        setAppWidgetSize(DpSize(300.dp, 180.dp))
        provideComposable {
            GlanceTheme {
                WidgetContent(
                    WidgetData(
                        month = "Diciembre",
                        toReserve = 50_000_000,
                        remaining = 12_345_600,
                        groups = com.miscuentas.app.domain.groupUpcoming(next, today),
                        today = today,
                    )
                )
            }
        }
        onNode(hasText("Cuentas · Diciembre")).assertExists()
        onNode(hasText("$ 500.000")).assertExists()
        onNode(hasText("$ 123.456")).assertExists()
        onNode(hasText("Vencidas")).assertExists()
        onNode(hasText("Próximos 7 días")).assertExists()
        onNode(hasText("Resto de diciembre")).assertExists()
        onNode(hasText("mar 8 dic")).assertExists()
        onNode(hasText("Alquiler")).assertExists()
        // Botón ✓ para pagar desde el widget
        onNode(hasContentDescriptionEqualTo("Marcar Luz como pagada"))
            .assert(hasRunCallbackClickAction<MarkPaidAction>(actionParametersOf(MarkPaidAction.BillIdKey to 11L)))
        onNode(hasContentDescriptionEqualTo("Marcar Alquiler como pagada"))
            .assert(hasRunCallbackClickAction<MarkPaidAction>(actionParametersOf(MarkPaidAction.BillIdKey to 13L)))
    }

    /** Renderiza el widget real (RemoteViews) a una imagen para revisarlo. */
    @Config(qualifiers = "w411dp-h891dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun renderWidget(): Unit = runBlocking {
        val app: App = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val t = LocalDate.now()
        val repo = app.repository
        repo.addOneOff("Luz", 8_899_950, t.minusDays(1))
        repo.addOneOff("Municipalidad Terreno partida 2737", 2_093_150, t.minusDays(1))
        repo.addOneOff("Naranja", 72_224_069, t.plusDays(1))
        repo.addOneOff("UNRN", 22_000_000, t.plusDays(1))
        repo.addOneOff("Gimnasio", 6_000_000, t.plusDays(3))
        repo.addOneOff("Agua Casa", 2_189_711, t.plusDays(4))
        repo.addOneOff("Spotify", 1_185_444, t.plusDays(8))
        repo.addOneOff("Seguro Onix", 8_902_411, t.plusDays(17))
        val rv = BillsWidget().compose(app, size = androidx.compose.ui.unit.DpSize(340.dp, 520.dp))
        val parent = android.widget.FrameLayout(app)
        val v = rv.apply(app, parent)
        val w = (340 * app.resources.displayMetrics.density).toInt()
        val h = (520 * app.resources.displayMetrics.density).toInt()
        parent.addView(v)
        repeat(3) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            parent.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            parent.layout(0, 0, w, h)
        }
        // Robolectric no carga las filas de la lista: las sacamos de los RemoteViews y las dibujamos debajo.
        val items = findCollectionItems(rv)
        val list = generateSequence(listOf<android.view.View>(parent)) { l -> l.flatMap { x -> (x as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).map(g::getChildAt) } ?: emptyList() }.takeIf { it.isNotEmpty() } }
            .flatten().first { it is android.widget.ListView }
        val rows = (0 until (items?.itemCount ?: 0)).map { i ->
            val rowView = items!!.getItemView(i).apply(app, parent)
            rowView.measure(android.view.View.MeasureSpec.makeMeasureSpec(list.width, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED))
            rowView.layout(0, 0, list.width, rowView.measuredHeight)
            rowView
        }
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp).apply { drawColor(0xFF3A4A5A.toInt()) }
        v.draw(canvas)
        val loc = IntArray(2).also { list.getLocationInWindow(it) }
        var yy = list.top.toFloat() + (list.parent as android.view.View).top
        canvas.save(); canvas.translate(list.left.toFloat() + (list.parent as android.view.View).left, 0f)
        rows.forEach { r -> canvas.save(); canvas.translate(0f, yy); r.draw(canvas); canvas.restore(); yy += r.height }
        canvas.restore()
        java.io.File("build/screenshots").mkdirs()
        java.io.File("build/screenshots/11-widget.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun findCollectionItems(rv: android.widget.RemoteViews): android.widget.RemoteViews.RemoteCollectionItems? {
        // Busca recursivamente (RemoteViews anidados) la acción con los ítems de la colección.
        fun scan(o: Any?, depth: Int): android.widget.RemoteViews.RemoteCollectionItems? {
            if (o == null || depth > 8) return null
            if (o is android.widget.RemoteViews.RemoteCollectionItems) return o
            if (o is Collection<*>) return o.firstNotNullOfOrNull { scan(it, depth + 1) }
            val pkg = o.javaClass.name
            if (!pkg.startsWith("android.widget.RemoteViews")) return null
            var c: Class<*>? = o.javaClass
            while (c != null && c != Any::class.java) {
                for (f in c.declaredFields) {
                    if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                    runCatching { f.isAccessible = true; scan(f.get(o), depth + 1) }.getOrNull()?.let { return it }
                }
                c = c.superclass
            }
            return null
        }
        return scan(rv, 0)
    }

    /**
     * Regresión: con la sesión del widget abierta, pagar la 2ª cuenta no la sacaba de la lista porque
     * los datos se cargaban una sola vez. Ahora una misma suscripción tiene que ver los dos pagos.
     */
    @Test fun liveDataReflectsConsecutivePayments(): Unit = runBlocking {
        val app: App = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val today = LocalDate.now()
        val repo = app.repository
        repo.addOneOff("Municipalidad Casa", 1_840_250, today.minusDays(2))
        repo.addOneOff("Municipalidad Terreno", 2_093_150, today.minusDays(2))
        val ids = repo.unpaidBetween(today.minusDays(2), today.minusDays(2)).associate { it.name to it.id }

        val seen = java.util.concurrent.LinkedBlockingQueue<List<String>>()
        val job = launch(Dispatchers.IO) {
            widgetData(app, today).collect { d -> seen.put(d.groups.flatMap { g -> g.bills.map { it.name } }) }
        }
        fun next(cond: (List<String>) -> Boolean): List<String> {
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                val v = seen.poll(50, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
                if (cond(v)) return v
            }
            throw AssertionError("El widget no se actualizó")
        }
        next { it.size == 2 }
        MarkPaidAction.markPaid(app, actionParametersOf(MarkPaidAction.BillIdKey to ids.getValue("Municipalidad Casa")))
        assertEquals(listOf("Municipalidad Terreno"), next { it.size == 1 })
        MarkPaidAction.markPaid(app, actionParametersOf(MarkPaidAction.BillIdKey to ids.getValue("Municipalidad Terreno")))
        assertEquals(emptyList<String>(), next { it.isEmpty() })
        job.cancel()
    }

    @Test fun markPaidActionPaysTheBill() = runBlocking {
        val app: App = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val due = LocalDate.now().plusDays(2)
        app.repository.addOneOff("Gas", 2_691_451, due)
        val bill = app.repository.unpaidBetween(due, due).single()
        MarkPaidAction.markPaid(app, actionParametersOf(MarkPaidAction.BillIdKey to bill.id))
        assertTrue(app.repository.getBill(bill.id)!!.paid)
    }
}
