package com.miscuentas.app.data

import android.content.Context
import android.net.Uri
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import com.miscuentas.app.domain.Csv
import com.miscuentas.app.notify.Notifications
import com.miscuentas.app.widget.BillsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

class BillsRepository(private val context: Context, private val db: AppDatabase) {
    private val accounts = db.accounts()
    private val bills = db.bills()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun observeMonth(ym: YearMonth): Flow<List<Bill>> = bills.observeMonth(ym.toKey())
    fun observeAccounts(): Flow<List<RecurringAccount>> = accounts.observeAll()

    /** Crea las instancias del mes para las cuentas fijas activas. Nunca para meses pasados. */
    suspend fun ensureMonth(ym: YearMonth) {
        if (ym < YearMonth.now()) return
        val key = ym.toKey()
        val generated = accounts.activeFor(key).map { it.toBill(ym) }
        if (generated.isNotEmpty()) bills.insertIgnore(generated)
    }

    fun observeMonthlyTotals(name: String?) = bills.observeMonthlyTotals(name)
    fun observeNames() = bills.observeNames()

    /** Rango del widget: vencidas de los últimos 90 días hasta fin de mes (o 7 días adelante). */
    private fun widgetRange(today: LocalDate) =
        today.minusDays(90) to maxOf(YearMonth.from(today).atEndOfMonth(), today.plusDays(7))

    /** Genera los meses que el widget necesita ver. */
    suspend fun prepareWidget(today: LocalDate) {
        ensureMonth(YearMonth.from(today))
        val end = widgetRange(today).second
        if (YearMonth.from(end) != YearMonth.from(today)) ensureMonth(YearMonth.from(end))
    }

    /** Impagas para el widget, en vivo: emite de nuevo cada vez que cambia la base. */
    fun observeWidgetBills(today: LocalDate): Flow<List<Bill>> {
        val (from, to) = widgetRange(today)
        return bills.observeUnpaidBetween(from, to)
    }

    suspend fun monthBills(ym: YearMonth): List<Bill> = bills.month(ym.toKey())
    suspend fun nextUnpaid(from: LocalDate, limit: Int) = bills.nextUnpaid(from, limit)
    suspend fun unpaidBetween(from: LocalDate, to: LocalDate) = bills.unpaidBetween(from, to)
    suspend fun getBill(id: Long) = bills.get(id)

    // ---- Cuentas del mes ----

    suspend fun setPaid(bill: Bill, paid: Boolean, amount: Long = bill.amount) {
        bills.update(
            bill.copy(
                paid = paid,
                amount = amount,
                paidDate = if (paid) bill.paidDate ?: LocalDate.now() else null,
            )
        )
        if (paid) Notifications.cancel(context, bill.id)
        changed()
    }

    suspend fun markPaidById(id: Long) {
        bills.get(id)?.takeIf { !it.paid }?.let { setPaid(it, true) }
    }

    suspend fun saveBill(bill: Bill) {
        val old = bills.get(bill.id)
        val resetNotif = old != null && old.dueDate != bill.dueDate
        bills.update(
            bill.copy(
                paidDate = if (bill.paid) bill.paidDate ?: LocalDate.now() else null,
                notifiedAdvance = if (resetNotif) false else bill.notifiedAdvance,
                notifiedDue = if (resetNotif) false else bill.notifiedDue,
            )
        )
        if (bill.paid) Notifications.cancel(context, bill.id)
        changed()
    }

    suspend fun addOneOff(name: String, amount: Long, dueDate: LocalDate) {
        bills.insert(
            Bill(
                name = name.trim(),
                yearMonth = YearMonth.from(dueDate).toKey(),
                dueDate = dueDate,
                estimatedAmount = amount,
                amount = amount,
            )
        )
        changed()
    }

    /** Las fijas sólo se ocultan para ese mes (si no, se volverían a generar). */
    suspend fun deleteBill(bill: Bill) {
        if (bill.isRecurring) bills.update(bill.copy(skipped = true)) else bills.delete(bill)
        Notifications.cancel(context, bill.id)
        changed()
    }

    // ---- Cuentas fijas ----

    suspend fun addRecurring(name: String, dueDay: Int, amount: Long, includeCurrentMonth: Boolean) {
        val now = YearMonth.now()
        val start = if (includeCurrentMonth) now else now.plusMonths(1)
        accounts.insert(
            RecurringAccount(
                name = name.trim(), dueDay = dueDay, estimatedAmount = amount,
                startYearMonth = start.toKey(),
            )
        )
        ensureMonth(now)
        ensureMonth(now.plusMonths(1))
        changed()
    }

    /**
     * Actualiza la plantilla y propaga el cambio a las instancias impagas desde este mes.
     * El monto sólo se pisa si no había sido corregido a mano.
     */
    suspend fun updateRecurring(acc: RecurringAccount) {
        val old = accounts.all().firstOrNull { it.id == acc.id } ?: return
        val fromYm = YearMonth.now().toKey()
        db.withTransaction {
            accounts.update(acc)
            for (b in bills.unpaidOfAccountFrom(acc.id, fromYm)) {
                if (!acc.active) {
                    bills.delete(b)
                    Notifications.cancel(context, b.id)
                    continue
                }
                val newDue = acc.dueDateIn(yearMonthOf(b.yearMonth))
                bills.update(
                    b.copy(
                        name = acc.name,
                        dueDate = newDue,
                        estimatedAmount = acc.estimatedAmount,
                        amount = if (b.amount == old.estimatedAmount) acc.estimatedAmount else b.amount,
                        notifiedAdvance = b.notifiedAdvance && newDue == b.dueDate,
                        notifiedDue = b.notifiedDue && newDue == b.dueDate,
                    )
                )
            }
        }
        ensureMonth(YearMonth.now())
        changed()
    }

    /** Borra la plantilla y sus cuentas impagas desde este mes. El historial pagado queda. */
    suspend fun deleteRecurring(acc: RecurringAccount) {
        db.withTransaction {
            for (b in bills.unpaidOfAccountFrom(acc.id, YearMonth.now().toKey())) {
                bills.delete(b)
                Notifications.cancel(context, b.id)
            }
            accounts.delete(acc)
        }
        changed()
    }

    // ---- CSV ----

    suspend fun exportCsv(uri: Uri): Int {
        val accs = accounts.all()
        val all = bills.all()
        val text = Csv.export(accs, all)
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            ?: error("No se pudo abrir el archivo")
        return accs.size + all.size
    }

    data class ImportSummary(val accounts: Int, val bills: Int, val errors: List<String>, val notes: List<String>)

    /** Importa combinando: las fijas se buscan por nombre y las del mes por nombre + mes. */
    suspend fun importCsv(uri: Uri): ImportSummary {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("No se pudo abrir el archivo")
        val text = Csv.decode(bytes)
        val parsed = Csv.parse(text)
        val now = YearMonth.now()
        db.withTransaction {
            for (row in parsed.accounts) {
                val existing = accounts.findByName(row.name)
                if (existing != null) {
                    accounts.update(existing.copy(dueDay = row.dueDay, estimatedAmount = row.amount, active = row.active))
                } else {
                    accounts.insert(
                        RecurringAccount(
                            name = row.name, dueDay = row.dueDay, estimatedAmount = row.amount,
                            active = row.active, startYearMonth = now.toKey(),
                        )
                    )
                }
            }
            for (row in parsed.bills) {
                val ym = YearMonth.from(row.dueDate)
                val acc = if (row.recurring != false) accounts.findByName(row.name) else null
                val existing = if (acc != null) bills.forAccount(acc.id, ym.toKey()) else bills.oneOff(row.name, ym.toKey())
                val base = existing ?: Bill(
                    accountId = acc?.id, name = row.name, yearMonth = ym.toKey(),
                    dueDate = row.dueDate, estimatedAmount = row.estimatedAmount, amount = row.amount,
                )
                val merged = base.copy(
                    name = row.name,
                    dueDate = row.dueDate,
                    amount = row.amount,
                    estimatedAmount = row.estimatedAmount,
                    paid = row.paid,
                    paidDate = row.paidDate,
                    skipped = false,
                )
                if (existing != null) bills.update(merged) else bills.insert(merged)
            }
        }
        ensureMonth(now)
        changed()
        return ImportSummary(parsed.accounts.size, parsed.bills.size, parsed.errors, parsed.notes)
    }

    // ----

    private fun changed() {
        scope.launch { runCatching { BillsWidget().updateAll(context) } }
    }
}
