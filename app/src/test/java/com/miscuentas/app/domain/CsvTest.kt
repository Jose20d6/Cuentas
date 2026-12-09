package com.miscuentas.app.domain

import com.miscuentas.app.data.Bill
import com.miscuentas.app.data.RecurringAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvTest {
    @Test fun roundTrip() {
        val accounts = listOf(
            RecurringAccount(id = 1, name = "Luz; Edenor", dueDay = 15, estimatedAmount = 2_000_050, startYearMonth = 202612),
            RecurringAccount(id = 2, name = "Gimnasio", dueDay = 5, estimatedAmount = 3_000_000, active = false, startYearMonth = 202612),
        )
        val bills = listOf(
            Bill(id = 1, accountId = 1, name = "Luz; Edenor", yearMonth = 202612, dueDate = LocalDate.of(2026, 12, 15),
                estimatedAmount = 2_000_050, amount = 2_150_000, paid = true, paidDate = LocalDate.of(2026, 12, 10)),
            Bill(id = 2, name = "Patente", yearMonth = 202612, dueDate = LocalDate.of(2026, 12, 20),
                estimatedAmount = 4_500_000, amount = 4_500_000),
        )
        val text = Csv.export(accounts, bills)
        assertTrue(text.startsWith("\uFEFF"))
        val r = Csv.parse(text)
        assertEquals(emptyList<String>(), r.errors)
        assertEquals(
            listOf(Csv.AccountRow("Luz; Edenor", 15, 2_000_050, true), Csv.AccountRow("Gimnasio", 5, 3_000_000, false)),
            r.accounts,
        )
        assertEquals(2, r.bills.size)
        val luz = r.bills[0]
        assertEquals(LocalDate.of(2026, 12, 15), luz.dueDate)
        assertEquals(2_150_000L, luz.amount)
        assertEquals(2_000_050L, luz.estimatedAmount)
        assertEquals(true, luz.paid)
        assertEquals(LocalDate.of(2026, 12, 10), luz.paidDate)
        assertEquals(true, luz.recurring)
        assertEquals(false, r.bills[1].recurring)
        assertEquals(false, r.bills[1].paid)
    }

    @Test fun minimalSpreadsheet() {
        val text = "Nombre;Día;Monto\nAlquiler;10;$ 350.000\nInternet;20;25000,50\nSin dia;;100\n"
        val r = Csv.parse(text)
        assertEquals(
            listOf(
                Csv.AccountRow("Alquiler", 10, 35_000_000, true),
                Csv.AccountRow("Internet", 20, 2_500_050, true),
                Csv.AccountRow("Sin dia", Csv.END_OF_MONTH, 10_000, true),
            ),
            r.accounts,
        )
        assertEquals(emptyList<String>(), r.errors)
        assertEquals(1, r.notes.size)
    }

    /** Formato típico de un Excel en Windows: "Vencimiento" con el día, montos con $, Windows-1252. */
    @Test fun excelWindowsExport() {
        val csv = "Nombre;Vencimiento;Monto\r\nLuz;9; $ 90.412,16 \r\nPañales;; $ 30.000,00 \r\nCafé;31; $ 1.000 \r\nMal;40; $ 5 \r\n;;\r\n"
        val text = Csv.decode(csv.toByteArray(charset("windows-1252")))
        val r = Csv.parse(text)
        assertEquals(
            listOf(
                Csv.AccountRow("Luz", 9, 9_041_216, true),
                Csv.AccountRow("Pañales", Csv.END_OF_MONTH, 3_000_000, true),
                Csv.AccountRow("Café", 31, 100_000, true),
            ),
            r.accounts,
        )
        assertEquals(1, r.errors.size)
        assertTrue(r.errors[0].contains("Mal"))
        assertEquals(1, r.notes.size)
    }

    @Test fun titleRowAndOtherHeaderNames() {
        val r = Csv.parse("Mis gastos 2026;;\nServicio;Día;Importe\nGas;4;26914,51\n")
        assertEquals(listOf(Csv.AccountRow("Gas", 4, 2_691_451, true)), r.accounts)
    }

    @Test fun decodesUtf8AndUtf16AndRejectsExcel() {
        assertEquals("Pañales", Csv.decode("Pañales".toByteArray(Charsets.UTF_8)))
        val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Pañales".toByteArray(Charsets.UTF_16LE)
        assertEquals("Pañales", Csv.decode(utf16))
        val xlsx = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0)
        val e = runCatching { Csv.decode(xlsx) }.exceptionOrNull()
        assertTrue(e is IllegalArgumentException && e.message!!.contains("xlsx"))
    }

    @Test fun missingNameColumn() {
        val r = Csv.parse("a;b;c\n1;2;3\n")
        assertTrue(r.accounts.isEmpty())
        assertTrue(r.errors.single().contains("nombre"))
    }

    @Test fun commaSeparatedWithQuotes() {
        val text = "nombre,dia,monto\n\"Expensas, depto\",8,\"120.000\"\n"
        val r = Csv.parse(text)
        assertEquals(listOf(Csv.AccountRow("Expensas, depto", 8, 12_000_000, true)), r.accounts)
    }

    @Test fun dates() {
        assertEquals(LocalDate.of(2026, 12, 5), Csv.parseDate("05/12/2026"))
        assertEquals(LocalDate.of(2026, 12, 5), Csv.parseDate("5/12/26"))
        assertEquals(LocalDate.of(2026, 12, 5), Csv.parseDate("2026-12-05"))
    }
}
