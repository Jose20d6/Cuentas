package com.miscuentas.app.domain

import com.miscuentas.app.data.Bill
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

const val SOON_DAYS = 3

val LOCALE_AR: Locale = Locale("es", "AR")
private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")
private val MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", LOCALE_AR)
private val MONTH = DateTimeFormatter.ofPattern("MMMM", LOCALE_AR)

enum class BillStatus { PAID, OVERDUE, DUE_SOON, PENDING }

fun daysUntil(due: LocalDate, today: LocalDate): Int = ChronoUnit.DAYS.between(today, due).toInt()

fun statusOf(bill: Bill, today: LocalDate): BillStatus {
    if (bill.paid) return BillStatus.PAID
    val d = daysUntil(bill.dueDate, today)
    return when {
        d < 0 -> BillStatus.OVERDUE
        d <= SOON_DAYS -> BillStatus.DUE_SOON
        else -> BillStatus.PENDING
    }
}

fun dueText(bill: Bill, today: LocalDate): String {
    if (bill.paid) {
        return bill.paidDate?.let { "Pagada el ${it.format(DAY_MONTH)}" } ?: "Pagada"
    }
    return relativeDue(daysUntil(bill.dueDate, today))
}

fun relativeDue(d: Int): String = when {
    d < -1 -> "Venció hace ${-d} días"
    d == -1 -> "Venció ayer"
    d == 0 -> "Vence hoy"
    d == 1 -> "Vence mañana"
    else -> "Vence en $d días"
}

fun LocalDate.dayMonth(): String = format(DAY_MONTH)

fun YearMonth.title(): String = format(MONTH_YEAR).replaceFirstChar { it.titlecase(LOCALE_AR) }
fun YearMonth.monthName(): String = format(MONTH).replaceFirstChar { it.titlecase(LOCALE_AR) }

data class MonthTotals(
    val toReserve: Long,
    val remaining: Long,
    val paid: Long,
    val count: Int,
    val paidCount: Int,
    val overdueCount: Int,
)

fun totalsOf(bills: List<Bill>, today: LocalDate): MonthTotals = MonthTotals(
    toReserve = bills.sumOf { it.amount },
    remaining = bills.filter { !it.paid }.sumOf { it.amount },
    paid = bills.filter { it.paid }.sumOf { it.amount },
    count = bills.size,
    paidCount = bills.count { it.paid },
    overdueCount = bills.count { statusOf(it, today) == BillStatus.OVERDUE },
)
