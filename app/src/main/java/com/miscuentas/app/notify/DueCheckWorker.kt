package com.miscuentas.app.notify

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.miscuentas.app.app
import com.miscuentas.app.domain.daysUntil
import com.miscuentas.app.widget.BillsWidget
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.concurrent.TimeUnit

/**
 * Corre cada hora. A partir de la hora configurada avisa (una sola vez por etapa)
 * las cuentas impagas que vencen en los próximos N días y las que vencen hoy.
 * Si el teléfono estuvo apagado o en ahorro de batería, avisa igual al ponerse al día.
 * Las cuentas pagadas nunca se notifican porque sólo se consultan las impagas.
 */
class DueCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        check(applicationContext)
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "due-check"
        private const val NOW = "due-check-now"
        /** Días de atraso en los que todavía se avisa una cuenta vencida que no se llegó a notificar. */
        private const val LATE_WINDOW = 3L
        private val mutex = Mutex()

        fun schedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork(
                PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DueCheckWorker>(1, TimeUnit.HOURS).build(),
            )
            wm.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<DueCheckWorker>().build())
        }

        suspend fun check(context: Context) = mutex.withLock {
            val repo = context.app.repository
            val settings = context.app.settings.current
            val today = LocalDate.now()
            repo.ensureMonth(YearMonth.now())
            repo.ensureMonth(YearMonth.now().plusMonths(1))

            if (LocalTime.now().hour >= settings.hour && Notifications.canPost(context)) {
                val horizon = today.plusDays(settings.daysBefore.toLong())
                for (b in repo.unpaidBetween(today.minusDays(LATE_WINDOW), horizon)) {
                    val d = daysUntil(b.dueDate, today)
                    if (d <= 0) {
                        if (settings.dueDayEnabled && !b.notifiedDue) {
                            Notifications.showDue(context, b, d)
                            context.app.database.bills().update(b.copy(notifiedDue = true, notifiedAdvance = true))
                        }
                    } else if (settings.advanceEnabled && d <= settings.daysBefore && !b.notifiedAdvance) {
                        Notifications.showDue(context, b, d)
                        context.app.database.bills().update(b.copy(notifiedAdvance = true))
                    }
                }
            }
            runCatching { BillsWidget().updateAll(context) }
        }
    }
}
