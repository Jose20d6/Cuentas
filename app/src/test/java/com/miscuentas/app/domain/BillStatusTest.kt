package com.miscuentas.app.domain

import com.miscuentas.app.data.Bill
import com.miscuentas.app.data.RecurringAccount
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BillStatusTest {
    private val today = LocalDate.of(2026, 12, 9)
    private fun bill(due: LocalDate, paid: Boolean = false, amount: Long = 1000) =
        Bill(name = "Luz", yearMonth = 202612, dueDate = due, estimatedAmount = amount, amount = amount, paid = paid)

    @Test fun statuses() {
        assertEquals(BillStatus.OVERDUE, statusOf(bill(today.minusDays(1)), today))
        assertEquals(BillStatus.DUE_SOON, statusOf(bill(today), today))
        assertEquals(BillStatus.DUE_SOON, statusOf(bill(today.plusDays(3)), today))
        assertEquals(BillStatus.PENDING, statusOf(bill(today.plusDays(4)), today))
        assertEquals(BillStatus.PAID, statusOf(bill(today.minusDays(5), paid = true), today))
    }

    @Test fun texts() {
        assertEquals("Venció hace 2 días", relativeDue(-2))
        assertEquals("Venció ayer", relativeDue(-1))
        assertEquals("Vence hoy", relativeDue(0))
        assertEquals("Vence mañana", relativeDue(1))
        assertEquals("Vence en 5 días", relativeDue(5))
    }

    @Test fun totals() {
        val t = totalsOf(listOf(bill(today, amount = 1000), bill(today, paid = true, amount = 500), bill(today.minusDays(2), amount = 200)), today)
        assertEquals(1700L, t.toReserve)
        assertEquals(1200L, t.remaining)
        assertEquals(500L, t.paid)
        assertEquals(1, t.overdueCount)
    }

    @Test fun dueDayClampsToMonthLength() {
        val acc = RecurringAccount(name = "Alquiler", dueDay = 31, estimatedAmount = 1, startYearMonth = 202601)
        assertEquals(LocalDate.of(2027, 2, 28), acc.dueDateIn(YearMonth.of(2027, 2)))
        assertEquals(LocalDate.of(2026, 12, 31), acc.dueDateIn(YearMonth.of(2026, 12)))
    }

    @Test fun monthTitleInSpanish() {
        assertEquals("Diciembre 2026", YearMonth.of(2026, 12).title())
    }
}
