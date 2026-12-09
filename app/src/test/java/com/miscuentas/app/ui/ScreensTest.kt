package com.miscuentas.app.ui

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.miscuentas.app.App
import com.miscuentas.app.ui.theme.MisCuentasTheme
import com.miscuentas.app.ui.theme.Appearance
import com.miscuentas.app.ui.theme.DarkMode
import com.miscuentas.app.ui.theme.ThemePalette
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.onNodeWithContentDescription
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.os.Looper
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * Pruebas de la UI con Robolectric.
 * Nota: en Robolectric un OutlinedTextField dentro de un diálogo nunca queda "idle" si se cambia el
 * tamaño de pantalla con qualifiers, así que los diálogos se prueban con la pantalla por defecto
 * y las capturas (app/build/screenshots) se sacan a tamaño de teléfono sin diálogos.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val app: App = ApplicationProvider.getApplicationContext()
    private val ym = YearMonth.now()

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking {
            val repo = app.repository
            val today = LocalDate.now()
            fun day(offset: Long) = today.plusDays(offset).let {
                if (YearMonth.from(it) == ym) it.dayOfMonth else if (offset < 0) 1 else ym.lengthOfMonth()
            }
            repo.addRecurring("Alquiler", day(-2), 35_000_000, true)
            repo.addRecurring("Luz (Edenor)", day(1), 2_000_000, true)
            repo.addRecurring("Internet", day(3), 2_500_050, true)
            repo.addRecurring("Expensas", day(12), 12_000_000, true)
            repo.addRecurring("Gimnasio", day(-5), 3_000_000, true)
            repo.addOneOff("Patente auto", 4_500_000, ym.atDay(day(8)))
            repo.setPaid(repo.monthBills(ym).first { it.name == "Gimnasio" }, true, 3_200_000)
        }
    }

    private fun bills() = runBlocking { app.repository.monthBills(ym) }

    /** Las corrutinas del ViewModel vuelven al hilo principal: hay que dejar correr su looper mientras esperamos. */
    private fun eventually(what: String, cond: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            if (cond()) return
            Thread.sleep(25)
        }
        val texts = compose.onAllNodes(androidx.compose.ui.test.hasText("$", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config.toString().substringAfter("Text : [").substringBefore("]") }
        throw AssertionError("No se cumplió: $what. Montos en pantalla: $texts. DB: ${bills().map { it.name + "=" + it.amount + "/" + it.paid }}")
    }

    private fun textShown(t: String) = compose.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()

    private fun start(appearance: Appearance = Appearance()) {
        // ViewModel explícito: la fábrica por defecto cachea la Application del primer test.
        val vm = MainViewModel(app)
        app.settings.updateAppearance(appearance)
        compose.setContent {
            val a by app.settings.appearance.collectAsState()
            MisCuentasTheme(a) { AppRoot(vm) }
        }
        eventually("lista cargada") { textShown("Alquiler") }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val wmg = Class.forName("android.view.WindowManagerGlobal")
        val instance = wmg.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val view = (wmg.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>)
            .first { it.isShown && it.width > 0 }
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Config(qualifiers = "w393dp-h851dp")
    @Test fun screensAndOneTapPaid() {
        start()
        // 350.000 + 20.000 + 25.000,50 + 120.000 + 32.000 (pagado) + 45.000
        eventually("total a reservar") { textShown("$ 592.000,50") }
        compose.onNodeWithText("$ 560.000,50").assertExists()
        shot("1-mes")

        val before = bills().count { it.paid }
        compose.onAllNodesWithContentDescription("Marcar como pagada").onFirst().performClick()
        eventually("marcada pagada") { bills().count { it.paid } == before + 1 }
        eventually("falta pagar actualizado") { textShown("$ 210.000,50") } // sin el alquiler
        shot("2-mes-pagada")

        compose.onNodeWithText("Fijas").performClick()
        eventually("fijas") { compose.onAllNodesWithText("Vence el día", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("3-fijas")

        compose.onNodeWithText("Ajustes").performClick()
        compose.onNodeWithText("Avisar el día del vencimiento").assertExists()
        shot("4-ajustes")
    }

    @Config(qualifiers = "w393dp-h851dp")
    @Test fun themes() {
        start(Appearance(ThemePalette.ATARDECER, DarkMode.CLARO))
        shot("5-tema-atardecer")
        app.settings.updateAppearance(Appearance(ThemePalette.LAVANDA, DarkMode.OSCURO, amoled = true))
        compose.waitForIdle()
        shot("6-tema-lavanda-amoled")
        compose.onNodeWithText("Ajustes").performClick()
        // Elegir un tema desde Ajustes
        compose.onNodeWithContentDescription("Tema Océano").performClick()
        eventually("tema guardado") { app.settings.appearance.value.palette == ThemePalette.OCEANO }
        shot("7-ajustes-oceano-oscuro")
        compose.onNodeWithText("Claro").performClick()
        eventually("modo claro") { app.settings.appearance.value.darkMode == DarkMode.CLARO }
        shot("8-ajustes-oceano-claro")
    }

    @Config(qualifiers = "w393dp-h851dp")
    @Test fun historyChart() {
        // Meses anteriores ya pagados (la app sólo genera desde el mes actual)
        runBlocking {
            val dao = app.database.bills()
            val luz = listOf(6_800_000L, 7_200_000L, 7_900_000L, 8_400_000L, 9_041_216L)
            val gas = listOf(1_500_000L, 1_900_000L, 2_400_000L, 2_600_000L, 2_691_451L)
            for (k in 1..5) {
                val m = ym.minusMonths(k.toLong())
                dao.insert(com.miscuentas.app.data.Bill(name = "Luz (Edenor)", yearMonth = m.year * 100 + m.monthValue, dueDate = m.atDay(10), estimatedAmount = luz[5 - k], amount = luz[5 - k], paid = true, paidDate = m.atDay(9)))
                dao.insert(com.miscuentas.app.data.Bill(name = "Alquiler", yearMonth = m.year * 100 + m.monthValue, dueDate = m.atDay(7), estimatedAmount = 30_000_000L + k * 1_000_000L, amount = 30_000_000L + (5 - k) * 1_000_000L, paid = true, paidDate = m.atDay(7)))
                dao.insert(com.miscuentas.app.data.Bill(name = "Gas", yearMonth = m.year * 100 + m.monthValue, dueDate = m.atDay(4), estimatedAmount = gas[5 - k], amount = gas[5 - k], paid = true, paidDate = m.atDay(4)))
            }
        }
        start()
        compose.onNodeWithText("Gastos").performClick()
        eventually("gráfico") { textShown("Total por mes") }
        shot("9-gastos")
        compose.onNodeWithText("Luz (Edenor)").performClick()
        eventually("filtro luz") { textShown("Luz (Edenor) por mes") }
        shot("10-gastos-luz")
        compose.onAllNodesWithText("Ver mes").onFirst().performClick()
        eventually("vuelve al mes") { textShown("A reservar") }
    }

    @Test fun editRealAmountAndAddOneOff() {
        start()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Internet"))
        compose.onNodeWithText("Internet").performClick()
        compose.onNode(hasSetTextAction() and hasText("25000,50")).performTextReplacement("27.300")
        compose.onNodeWithText("Guardar").performClick()
        eventually("monto real guardado") { bills().first { it.name == "Internet" }.amount == 2_730_000L }
        assertEquals(2_500_050L, bills().first { it.name == "Internet" }.estimatedAmount)

        compose.onNodeWithText("Agregar", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Solo", substring = true).performClick()
        compose.onNode(hasSetTextAction() and hasText("Nombre")).performTextInput("Regalo")
        compose.onNode(hasSetTextAction() and hasText("Monto")).performTextInput("15.000")
        compose.onNode(hasSetTextAction() and hasText("Día de vencimiento")).performTextInput("20")
        compose.onAllNodesWithText("Agregar").onLast().performClick()
        eventually("cuenta suelta agregada") { bills().any { it.name == "Regalo" } }
        val regalo = bills().first { it.name == "Regalo" }
        assertNull(regalo.accountId)
        assertEquals(1_500_000L, regalo.amount)
        assertEquals(ym.atDay(20), regalo.dueDate)
    }
}
