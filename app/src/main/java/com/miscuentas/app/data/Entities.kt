package com.miscuentas.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.YearMonth

/** Cuenta fija: plantilla que genera una [Bill] cada mes. Montos en centavos. */
@Entity(tableName = "recurring_accounts")
data class RecurringAccount(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dueDay: Int,
    val estimatedAmount: Long,
    val active: Boolean = true,
    /** Primer mes (yyyyMM) en el que se genera. */
    val startYearMonth: Int,
) {
    fun dueDateIn(ym: YearMonth): LocalDate = ym.atDay(dueDay.coerceIn(1, ym.lengthOfMonth()))

    fun toBill(ym: YearMonth) = Bill(
        accountId = id,
        name = name,
        yearMonth = ym.toKey(),
        dueDate = dueDateIn(ym),
        estimatedAmount = estimatedAmount,
        amount = estimatedAmount,
    )
}

/** Cuenta de un mes concreto: instancia de una fija (accountId != null) o cuenta suelta. */
@Entity(
    tableName = "bills",
    indices = [
        Index("yearMonth"),
        Index("dueDate"),
        Index(value = ["accountId", "yearMonth"], unique = true),
    ],
)
data class Bill(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long? = null,
    val name: String,
    val yearMonth: Int,
    val dueDate: LocalDate,
    val estimatedAmount: Long,
    /** Monto del mes: arranca en el estimado y se puede corregir con el real. */
    val amount: Long,
    val paid: Boolean = false,
    val paidDate: LocalDate? = null,
    /** Instancia de una fija que se quitó sólo para este mes (evita que se regenere). */
    val skipped: Boolean = false,
    val notifiedAdvance: Boolean = false,
    val notifiedDue: Boolean = false,
) {
    val isRecurring get() = accountId != null
}

fun YearMonth.toKey(): Int = year * 100 + monthValue
fun yearMonthOf(key: Int): YearMonth = YearMonth.of(key / 100, key % 100)
