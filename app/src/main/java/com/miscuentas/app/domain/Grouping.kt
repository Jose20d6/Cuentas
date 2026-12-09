package com.miscuentas.app.domain

import com.miscuentas.app.data.Bill
import com.miscuentas.app.data.toKey
import com.miscuentas.app.data.yearMonthOf
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class BillGroup(val title: String, val bills: List<Bill>)

private val SHORT_DATE = DateTimeFormatter.ofPattern("EEE d MMM", LOCALE_AR)

/** "lun 8 dic" */
fun LocalDate.shortDate(): String = format(SHORT_DATE).replace(".", "")

/**
 * Agrupa las cuentas impagas como una agenda: Vencidas, Hoy, Mañana, Próximos 7 días y
 * después el resto por mes ("Resto de diciembre", "Enero"...).
 */
fun groupUpcoming(bills: List<Bill>, today: LocalDate): List<BillGroup> {
    val unpaid = bills.filter { !it.paid && !it.skipped }.sortedWith(compareBy({ it.dueDate }, { it.name.lowercase() }))
    val groups = linkedMapOf<String, MutableList<Bill>>()
    for (b in unpaid) {
        val d = daysUntil(b.dueDate, today)
        val title = when {
            d < 0 -> "Vencidas"
            d == 0 -> "Hoy"
            d == 1 -> "Mañana"
            d <= 7 -> "Próximos 7 días"
            YearMonth.from(b.dueDate) == YearMonth.from(today) -> "Resto de ${YearMonth.from(today).monthName().lowercase()}"
            else -> YearMonth.from(b.dueDate).monthName()
        }
        groups.getOrPut(title) { mutableListOf() } += b
    }
    return groups.map { (t, l) -> BillGroup(t, l) }
}

/** Total de un mes, para el historial. */
data class MonthTotal(val yearMonth: Int, val total: Long, val paid: Long)

data class MonthPoint(val month: YearMonth, val total: Long, val paid: Long, val hasData: Boolean)

/**
 * Serie continua de hasta [maxMonths] meses que termina en el mes actual (o el siguiente si ya tiene
 * cuentas generadas). Los meses sin datos en el medio quedan en 0.
 */
fun monthlySeries(rows: List<MonthTotal>, current: YearMonth, maxMonths: Int = 12): List<MonthPoint> {
    if (rows.isEmpty()) return emptyList()
    val byMonth = rows.associateBy { it.yearMonth }
    val last = maxOf(current, yearMonthOf(rows.maxOf { it.yearMonth }).coerceAtMost(current.plusMonths(1)))
    val first = maxOf(yearMonthOf(rows.minOf { it.yearMonth }), last.minusMonths(maxMonths - 1L))
    val out = mutableListOf<MonthPoint>()
    var m = first
    while (m <= last) {
        val r = byMonth[m.toKey()]
        out += MonthPoint(m, r?.total ?: 0, r?.paid ?: 0, r != null)
        m = m.plusMonths(1)
    }
    return out
}

private fun YearMonth.coerceAtMost(max: YearMonth) = if (this > max) max else this

/** Variación porcentual entre dos montos, o null si no hay base. */
fun percentChange(previous: Long, current: Long): Int? =
    if (previous <= 0) null else Math.round((current - previous) * 100.0 / previous).toInt()
