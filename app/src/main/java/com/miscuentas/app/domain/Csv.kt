package com.miscuentas.app.domain

import com.miscuentas.app.data.Bill
import com.miscuentas.app.data.RecurringAccount
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * CSV separado por ';' (lo que espera Excel en español) con BOM UTF-8.
 *
 * tipo;nombre;dia_vencimiento;monto;activa;vencimiento;pagada;fecha_pago;monto_estimado;fija
 *  - FIJA: nombre, dia_vencimiento, monto (estimado), activa
 *  - MES:  nombre, vencimiento (dd/mm/aaaa), monto (del mes), pagada, fecha_pago, monto_estimado, fija (si/no)
 *
 * Al importar las columnas se buscan por nombre de encabezado, así que sirve un CSV
 * mínimo con sólo "nombre;dia;monto" para precargar cuentas fijas.
 */
object Csv {
    const val HEADER = "tipo;nombre;dia_vencimiento;monto;activa;vencimiento;pagada;fecha_pago;monto_estimado;fija"
    private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    data class AccountRow(val name: String, val dueDay: Int, val amount: Long, val active: Boolean)
    data class BillRow(
        val name: String,
        val dueDate: LocalDate,
        val amount: Long,
        val estimatedAmount: Long,
        val paid: Boolean,
        val paidDate: LocalDate?,
        /** null = no especificado (se vincula si existe una fija con ese nombre). */
        val recurring: Boolean?,
    )
    data class ParseResult(val accounts: List<AccountRow>, val bills: List<BillRow>, val errors: List<String>)

    fun export(accounts: List<RecurringAccount>, bills: List<Bill>): String = buildString {
        append('\uFEFF').append(HEADER).append("\r\n")
        for (a in accounts) {
            row(
                "FIJA", a.name, a.dueDay.toString(), Money.plain(a.estimatedAmount),
                yesNo(a.active), "", "", "", "", "",
            )
        }
        for (b in bills) {
            row(
                "MES", b.name, "", Money.plain(b.amount), "", b.dueDate.format(DATE),
                yesNo(b.paid), b.paidDate?.format(DATE) ?: "", Money.plain(b.estimatedAmount),
                yesNo(b.isRecurring),
            )
        }
    }

    private fun StringBuilder.row(vararg cells: String) {
        append(cells.joinToString(";") { quote(it) }).append("\r\n")
    }

    private fun quote(s: String): String =
        if (s.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\""
        else s

    private fun yesNo(b: Boolean) = if (b) "si" else "no"

    fun parse(text: String): ParseResult {
        val clean = text.removePrefix("\uFEFF")
        val firstLine = clean.lineSequence().firstOrNull { it.isNotBlank() } ?: return ParseResult(emptyList(), emptyList(), listOf("El archivo está vacío"))
        val sep = if (firstLine.count { it == ';' } >= firstLine.count { it == ',' }) ';' else ','
        val records = splitRecords(clean, sep).filter { r -> r.any { it.isNotBlank() } }
        if (records.isEmpty()) return ParseResult(emptyList(), emptyList(), listOf("El archivo está vacío"))

        val header = records.first().map(::normalizeHeader)
        fun col(vararg names: String): Int = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } } ?: -1
        val cTipo = col("tipo")
        val cNombre = col("nombre", "cuenta", "concepto", "descripcion")
        val cDia = col("dia_vencimiento", "dia", "diavencimiento", "dia_de_vencimiento")
        val cMonto = col("monto", "importe", "monto_estimado", "valor", "total")
        val cActiva = col("activa", "activo")
        val cVenc = col("vencimiento", "fecha_vencimiento", "fecha")
        val cPagada = col("pagada", "pagado", "estado")
        val cFechaPago = col("fecha_pago", "fechapago")
        val cEstimado = col("monto_estimado", "estimado")
        val cFija = col("fija", "recurrente")

        if (cNombre < 0) return ParseResult(emptyList(), emptyList(), listOf("Falta la columna \"nombre\""))

        val accounts = mutableListOf<AccountRow>()
        val bills = mutableListOf<BillRow>()
        val errors = mutableListOf<String>()

        records.drop(1).forEachIndexed { i, r ->
            val line = i + 2
            fun get(c: Int) = if (c in r.indices) r[c].trim() else ""
            val name = get(cNombre)
            if (name.isEmpty()) return@forEachIndexed
            val tipoRaw = normalizeHeader(get(cTipo))
            val tipo = when {
                tipoRaw.startsWith("fij") || tipoRaw.startsWith("recurr") -> "FIJA"
                tipoRaw.isNotEmpty() -> "MES"
                get(cVenc).isNotEmpty() -> "MES"
                else -> "FIJA"
            }
            val amount = Money.parse(get(cMonto)) ?: Money.parse(get(cEstimado))
            if (tipo == "FIJA") {
                val day = get(cDia).toIntOrNull() ?: parseDate(get(cVenc))?.dayOfMonth
                if (day == null || day !in 1..31) { errors += "Línea $line ($name): día de vencimiento inválido"; return@forEachIndexed }
                if (amount == null) { errors += "Línea $line ($name): monto inválido"; return@forEachIndexed }
                accounts += AccountRow(name, day, amount, parseBool(get(cActiva)) ?: true)
            } else {
                val due = parseDate(get(cVenc))
                if (due == null) { errors += "Línea $line ($name): fecha de vencimiento inválida"; return@forEachIndexed }
                if (amount == null) { errors += "Línea $line ($name): monto inválido"; return@forEachIndexed }
                val paid = parseBool(get(cPagada)) ?: false
                bills += BillRow(
                    name = name,
                    dueDate = due,
                    amount = amount,
                    estimatedAmount = Money.parse(get(cEstimado)) ?: amount,
                    paid = paid,
                    paidDate = if (paid) parseDate(get(cFechaPago)) ?: due else null,
                    recurring = parseBool(get(cFija)),
                )
            }
        }
        return ParseResult(accounts, bills, errors)
    }

    fun parseBool(s: String): Boolean? = when (normalizeHeader(s)) {
        "si", "s", "yes", "y", "true", "1", "x", "pagada", "pagado", "activa", "activo" -> true
        "no", "n", "false", "0", "pendiente", "inactiva", "inactivo" -> false
        else -> null
    }

    fun parseDate(s: String): LocalDate? {
        val t = s.trim()
        if (t.isEmpty()) return null
        Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(t)?.let { m ->
            val (y, mo, d) = m.destructured
            return runCatching { LocalDate.of(y.toInt(), mo.toInt(), d.toInt()) }.getOrNull()
        }
        Regex("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})$").find(t)?.let { m ->
            val (d, mo, y) = m.destructured
            val year = y.toInt().let { if (it < 100) 2000 + it else it }
            return runCatching { LocalDate.of(year, mo.toInt(), d.toInt()) }.getOrNull()
        }
        return null
    }

    private fun normalizeHeader(s: String): String =
        Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace(Regex("[\\s-]+"), "_")

    /** Separa registros respetando comillas (campos con ';' o saltos de línea). */
    fun splitRecords(text: String, sep: Char): List<List<String>> {
        val out = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else inQuotes = false
                } else cell.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                sep -> { row.add(cell.toString()); cell.clear() }
                '\r' -> {}
                '\n' -> { row.add(cell.toString()); cell.clear(); out.add(row); row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); out.add(row) }
        return out
    }
}
