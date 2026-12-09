package com.miscuentas.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import com.miscuentas.app.data.Bill
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetTest {
    @Test fun showsTotalsAndNextBills() = runGlanceAppWidgetUnitTest {
        val today = LocalDate.of(2026, 12, 9)
        fun bill(name: String, due: LocalDate, amount: Long) =
            Bill(name = name, yearMonth = 202612, dueDate = due, estimatedAmount = amount, amount = amount)
        setAppWidgetSize(DpSize(300.dp, 180.dp))
        provideComposable {
            GlanceTheme {
                WidgetContent(
                    WidgetData(
                        month = "Diciembre",
                        toReserve = 50_000_000,
                        remaining = 12_345_600,
                        next = listOf(
                            bill("Luz", today.minusDays(1), 2_000_000),
                            bill("Internet", today.plusDays(2), 2_500_000),
                            bill("Alquiler", today.plusDays(10), 35_000_000),
                        ),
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
    }
}
