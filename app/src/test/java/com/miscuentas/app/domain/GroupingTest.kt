package com.miscuentas.app.domain

import com.miscuentas.app.data.Bill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class GroupingTest {
    private val today = LocalDate.of(2026, 12, 9)
    private fun bill(name: String, offset: Long, paid: Boolean = false) =
        Bill(name = name, yearMonth = 202612, dueDate = today.plusDays(offset), estimatedAmount = 1, amount = 1, paid = paid)

    @Test fun agendaGroups() {
        val g = groupUpcoming(
            listOf(
                bill("Luz", -1), bill("Gas", -5), bill("Naranja", 1), bill("Hoy1", 0), bill("Gym", 3),
                bill("Spotify", 8), bill("Seguro", 17), bill("Enero", 25), bill("Pagada", 2, paid = true),
            ),
            today,
        )
        assertEquals(
            listOf("Vencidas", "Hoy", "Mañana", "Próximos 7 días", "Resto de diciembre", "Enero"),
            g.map { it.title },
        )
        assertEquals(listOf("Gas", "Luz"), g[0].bills.map { it.name })
        assertEquals(listOf("Spotify", "Seguro"), g[4].bills.map { it.name })
        assertEquals(8, g.sumOf { it.bills.size }) // la pagada no aparece
    }

    @Test fun shortDate() {
        assertEquals("mar 8 dic", LocalDate.of(2026, 12, 8).shortDate())
    }

    @Test fun seriesFillsGapsAndCaps() {
        val rows = listOf(
            MonthTotal(202609, 100, 100),
            MonthTotal(202611, 300, 300),
            MonthTotal(202612, 400, 100),
            MonthTotal(202701, 500, 0),
        )
        val s = monthlySeries(rows, YearMonth.of(2026, 12))
        assertEquals((9..12).map { YearMonth.of(2026, it) } + YearMonth.of(2027, 1), s.map { it.month })
        assertEquals(listOf(100L, 0L, 300L, 400L, 500L), s.map { it.total })
        assertEquals(false, s[1].hasData)
        val capped = monthlySeries((1..12).map { MonthTotal(202500 + it, 1, 1) } + rows, YearMonth.of(2026, 12), 6)
        assertEquals(YearMonth.of(2026, 8), capped.first().month)
        assertEquals(6, capped.size)
    }

    @Test fun percentAndCompact() {
        assertEquals(12, percentChange(100_00, 112_00))
        assertEquals(-50, percentChange(200, 100))
        assertNull(percentChange(0, 100))
        assertEquals("$ 1,9 M", Money.compact(188_972_770))
        assertEquals("$ 450 mil", Money.compact(45_000_000))
        assertEquals("$ 800", Money.compact(80_000))
    }
}
