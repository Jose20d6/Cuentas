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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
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
                        next = next,
                        today = today,
                    )
                )
            }
        }
        onNode(hasText("Cuentas · Diciembre")).assertExists()
        onNode(hasText("$ 500.000")).assertExists()
        onNode(hasText("$ 123.456")).assertExists()
        onNode(hasText("Venció ayer")).assertExists()
        onNode(hasText("Vence en 2 días")).assertExists()
        onNode(hasText("Alquiler")).assertExists()
        // Botón ✓ para pagar desde el widget
        onNode(hasContentDescriptionEqualTo("Marcar Luz como pagada"))
            .assert(hasRunCallbackClickAction<MarkPaidAction>(actionParametersOf(MarkPaidAction.BillIdKey to 11L)))
        onNode(hasContentDescriptionEqualTo("Marcar Alquiler como pagada"))
            .assert(hasRunCallbackClickAction<MarkPaidAction>(actionParametersOf(MarkPaidAction.BillIdKey to 13L)))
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
