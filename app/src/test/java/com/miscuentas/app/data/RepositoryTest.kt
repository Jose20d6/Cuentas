package com.miscuentas.app.data

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.miscuentas.app.App
import com.miscuentas.app.notify.DueCheckWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoryTest {
    private val app: App = ApplicationProvider.getApplicationContext()
    private val repo get() = app.repository
    private val ym = YearMonth.now()

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @Test fun recurringAccountLifecycle() = runBlocking {
        repo.addRecurring("Alquiler", 31, 35_000_000, includeCurrentMonth = true)
        var bills = repo.monthBills(ym)
        assertEquals(1, bills.size)
        assertEquals(ym.atEndOfMonth(), bills[0].dueDate)
        assertEquals(1, repo.monthBills(ym.plusMonths(1)).size)
        // No se generan meses pasados
        repo.ensureMonth(ym.minusMonths(1))
        assertTrue(repo.monthBills(ym.minusMonths(1)).isEmpty())
        // Generar dos veces no duplica
        repo.ensureMonth(ym)
        assertEquals(1, repo.monthBills(ym).size)

        // Editar plantilla propaga a las impagas
        val acc = app.database.accounts().all().single()
        repo.updateRecurring(acc.copy(estimatedAmount = 40_000_000, dueDay = 10))
        bills = repo.monthBills(ym)
        assertEquals(40_000_000L, bills[0].amount)
        assertEquals(ym.atDay(10), bills[0].dueDate)

        // Un monto corregido a mano no se pisa
        repo.saveBill(bills[0].copy(amount = 41_234_500))
        val acc2 = app.database.accounts().all().single()
        repo.updateRecurring(acc2.copy(estimatedAmount = 45_000_000))
        assertEquals(41_234_500L, repo.monthBills(ym)[0].amount)
        assertEquals(45_000_000L, repo.monthBills(ym)[0].estimatedAmount)
        assertEquals(45_000_000L, repo.monthBills(ym.plusMonths(1))[0].amount)

        // Pagar
        repo.setPaid(repo.monthBills(ym)[0], true)
        val paid = repo.monthBills(ym)[0]
        assertTrue(paid.paid)
        assertEquals(LocalDate.now(), paid.paidDate)

        // Quitar del mes siguiente no se regenera
        repo.deleteBill(repo.monthBills(ym.plusMonths(1))[0])
        repo.ensureMonth(ym.plusMonths(1))
        assertTrue(repo.monthBills(ym.plusMonths(1)).isEmpty())

        // Desactivar: borra impagas desde este mes y conserva la pagada
        repo.updateRecurring(app.database.accounts().all().single().copy(active = false))
        repo.ensureMonth(ym.plusMonths(2))
        assertTrue(repo.monthBills(ym.plusMonths(2)).isEmpty())
        assertEquals(1, repo.monthBills(ym).size)

        // Eliminar la fija conserva el historial pagado
        repo.deleteRecurring(app.database.accounts().all().single())
        assertEquals(1, repo.monthBills(ym).size)
        assertTrue(app.database.accounts().all().isEmpty())
    }

    @Test fun recurringStartingNextMonth() = runBlocking {
        repo.addRecurring("Seguro", 5, 1_000_000, includeCurrentMonth = false)
        assertTrue(repo.monthBills(ym).isEmpty())
        assertEquals(1, repo.monthBills(ym.plusMonths(1)).size)
    }

    @Test fun oneOffBills() = runBlocking {
        repo.addOneOff("Patente", 4_500_000, ym.atDay(20))
        val b = repo.monthBills(ym).single()
        assertNull(b.accountId)
        repo.deleteBill(b)
        assertNull(repo.getBill(b.id))
    }

    @Test fun csvImportThenExport() = runBlocking {
        val input = File(app.filesDir, "in.csv")
        input.writeText(
            "﻿tipo;nombre;dia_vencimiento;monto;activa;vencimiento;pagada;fecha_pago;monto_estimado;fija\r\n" +
                "FIJA;Luz;15;20000;si;;;;;\r\n" +
                "FIJA;Internet;20;25.000,50;si;;;;;\r\n" +
                "MES;Luz;;21500;;15/${"%02d".format(ym.monthValue)}/${ym.year};si;;20000;si\r\n" +
                "MES;Patente;;45000;;10/${"%02d".format(ym.monthValue)}/${ym.year};no;;;no\r\n" +
                "FIJA;Rota;xx;100;;;;;;\r\n"
        )
        val r = repo.importCsv(Uri.fromFile(input))
        assertEquals(2, r.accounts)
        assertEquals(2, r.bills)
        assertEquals(1, r.errors.size)

        val bills = repo.monthBills(ym).associateBy { it.name }
        assertEquals(setOf("Luz", "Internet", "Patente"), bills.keys)
        assertEquals(2_150_000L, bills.getValue("Luz").amount)
        assertTrue(bills.getValue("Luz").paid)
        assertNotNull(bills.getValue("Luz").accountId)
        assertNull(bills.getValue("Patente").accountId)
        assertEquals(2_500_050L, bills.getValue("Internet").amount)

        // Reimportar el mismo archivo no duplica
        repo.importCsv(Uri.fromFile(input))
        assertEquals(3, repo.monthBills(ym).size)
        assertEquals(2, app.database.accounts().all().size)

        val out = File(app.filesDir, "out.csv")
        out.createNewFile()
        repo.exportCsv(Uri.fromFile(out))
        val text = out.readText()
        assertTrue(text.contains("FIJA;Internet;20;25000,50;si"))
        assertTrue(text.contains("MES;Patente;;45000;;10/"))
    }

    @Test fun dueCheckNotifiesUnpaidOnlyOnce() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.settings.update(NotificationSettings(advanceEnabled = true, daysBefore = 3, dueDayEnabled = true, hour = 0))
        val today = LocalDate.now()
        repo.addOneOff("Anticipada", 100, today.plusDays(3))
        repo.addOneOff("Hoy", 100, today)
        repo.addOneOff("Lejana", 100, today.plusDays(5))
        repo.addOneOff("Pagada", 100, today.plusDays(1))
        val pagada = repo.unpaidBetween(today, today.plusDays(10)).first { it.name == "Pagada" }
        repo.setPaid(pagada, true)

        DueCheckWorker.check(app)
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val titles = nm.allNotifications.map { it.extras.getString(Notification.EXTRA_TITLE) }.toSet()
        assertEquals(setOf("Anticipada", "Hoy"), titles)
        val text = nm.allNotifications.first { it.extras.getString(Notification.EXTRA_TITLE) == "Hoy" }
            .extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertEquals("Vence hoy · $ 1", text)

        app.getSystemService(NotificationManager::class.java).cancelAll()
        DueCheckWorker.check(app)
        assertEquals(0, nm.allNotifications.size)

        // Notificación con acción "Marcar pagada"
        val hoy = repo.unpaidBetween(today, today).single()
        repo.markPaidById(hoy.id)
        assertTrue(repo.getBill(hoy.id)!!.paid)
    }

    @Test fun dueCheckRespectsDisabledSettings() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.settings.update(NotificationSettings(advanceEnabled = false, daysBefore = 3, dueDayEnabled = false, hour = 0))
        repo.addOneOff("Hoy", 100, LocalDate.now())
        DueCheckWorker.check(app)
        assertEquals(0, shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.size)
    }
}
