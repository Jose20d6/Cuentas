package com.miscuentas.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.miscuentas.app.domain.MonthTotal
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface AccountDao {
    @Query("SELECT * FROM recurring_accounts ORDER BY active DESC, dueDay, name COLLATE NOCASE")
    fun observeAll(): Flow<List<RecurringAccount>>

    @Query("SELECT * FROM recurring_accounts ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<RecurringAccount>

    @Query("SELECT * FROM recurring_accounts WHERE active = 1 AND startYearMonth <= :ym")
    suspend fun activeFor(ym: Int): List<RecurringAccount>

    @Query("SELECT * FROM recurring_accounts WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): RecurringAccount?

    @Insert suspend fun insert(a: RecurringAccount): Long
    @Update suspend fun update(a: RecurringAccount)
    @Delete suspend fun delete(a: RecurringAccount)
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bills WHERE yearMonth = :ym AND skipped = 0 ORDER BY dueDate, name COLLATE NOCASE")
    fun observeMonth(ym: Int): Flow<List<Bill>>

    @Query("SELECT * FROM bills WHERE yearMonth = :ym AND skipped = 0 ORDER BY dueDate, name COLLATE NOCASE")
    suspend fun month(ym: Int): List<Bill>

    /** Pendientes con vencimiento hasta [to] (incluye vencidas desde [from]). */
    @Query("SELECT * FROM bills WHERE paid = 0 AND skipped = 0 AND dueDate BETWEEN :from AND :to ORDER BY dueDate, name COLLATE NOCASE")
    suspend fun unpaidBetween(from: LocalDate, to: LocalDate): List<Bill>

    @Query("SELECT * FROM bills WHERE paid = 0 AND skipped = 0 AND dueDate BETWEEN :from AND :to ORDER BY dueDate, name COLLATE NOCASE")
    fun observeUnpaidBetween(from: LocalDate, to: LocalDate): Flow<List<Bill>>

    @Query("SELECT * FROM bills WHERE paid = 0 AND skipped = 0 AND dueDate >= :from ORDER BY dueDate, name COLLATE NOCASE LIMIT :limit")
    suspend fun nextUnpaid(from: LocalDate, limit: Int): List<Bill>

    /** Totales por mes; con [name] sólo los de esa cuenta. */
    @Query(
        """SELECT yearMonth, SUM(amount) AS total, SUM(CASE WHEN paid = 1 THEN amount ELSE 0 END) AS paid
           FROM bills WHERE skipped = 0 AND (:name IS NULL OR name = :name COLLATE NOCASE)
           GROUP BY yearMonth ORDER BY yearMonth"""
    )
    fun observeMonthlyTotals(name: String?): Flow<List<MonthTotal>>

    /** Nombres de cuentas con historial, de mayor a menor gasto total. */
    @Query("SELECT name FROM bills WHERE skipped = 0 GROUP BY name COLLATE NOCASE ORDER BY SUM(amount) DESC")
    fun observeNames(): Flow<List<String>>

    @Query("SELECT * FROM bills WHERE accountId = :accountId AND paid = 0 AND yearMonth >= :fromYm")
    suspend fun unpaidOfAccountFrom(accountId: Long, fromYm: Int): List<Bill>

    @Query("SELECT * FROM bills WHERE accountId = :accountId AND yearMonth = :ym LIMIT 1")
    suspend fun forAccount(accountId: Long, ym: Int): Bill?

    @Query("SELECT * FROM bills WHERE accountId IS NULL AND yearMonth = :ym AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun oneOff(name: String, ym: Int): Bill?

    @Query("SELECT * FROM bills WHERE skipped = 0 ORDER BY dueDate, name COLLATE NOCASE")
    suspend fun all(): List<Bill>

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun get(id: Long): Bill?

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(bills: List<Bill>)
    @Insert suspend fun insert(b: Bill): Long
    @Update suspend fun update(b: Bill)
    @Delete suspend fun delete(b: Bill)
}
