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
    data class ParseResult(
        val accounts: List<AccountRow>,
        val bills: List<BillRow>,
        /** Filas que no se importaron. */
        val errors: List<String>,
        /** Filas importadas con algún supuesto (ej. sin día → fin de mes). */
        val notes: List<String> = emptyList(),
    )

    /** Día que se usa para una fija sin día de vencimiento: el último del mes. */
    const val END_OF_MONTH = 31

    private val NAME_HEADERS = listOf("nombre", "cuenta", "concepto", "descripcion", "detalle", "servicio", "gasto", "item", "proveedor")

    /**
     * Pasa los bytes del archivo a texto. Excel en Windows suele guardar el CSV en Windows-1252
     * (no UTF-8), y "Texto Unicode" en UTF-16. Un .xlsx/.xls no se puede leer y se avisa.
     */
    fun decode(bytes: ByteArray): String {
        fun at(i: Int) = if (i < bytes.size) bytes[i].toInt() and 0xFF else -1
        if (at(0) == 0x50 && at(1) == 0x4B) {
            throw IllegalArgumentException("Es un archivo de Excel (.xlsx). En Excel usá Guardar como → CSV y subí ese archivo.")
        }
        if (at(0) == 0xD0 && at(1) == 0xCF) {
            throw IllegalArgumentException("Es un archivo de Excel (.xls). En Excel usá Guardar como → CSV y subí ese archivo.")
        }
        if (at(0) == 0xFF && at(1) == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (at(0) == 0xFE && at(1) == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            String(bytes, charset("windows-1252"))
        }
    }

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
        val sample = clean.lineSequence().filter { it.isNotBlank() }.take(10).joinToString("\n")
        if (sample.isEmpty()) return ParseResult(emptyList(), emptyList(), listOf("El archivo está vacío"))
        val sep = if (sample.count { it == ';' } >= sample.count { it == ',' }) ';' else ','
        val records = splitRecords(clean, sep).filter { r -> r.any { it.isNotBlank() } }

        // El encabezado es la primera fila que tiene una columna de nombre (puede haber un título arriba).
        val headerIndex = records.take(10).indexOfFirst { r -> r.any { normalizeHeader(it) in NAME_HEADERS } }
        if (headerIndex < 0) {
            return ParseResult(
                emptyList(), emptyList(),
                listOf("No encontré la columna del nombre. La primera fila tiene que tener encabezados, por ejemplo: nombre;dia;monto"),
            )
        }
        val header = records[headerIndex].map(::normalizeHeader)
        fun col(vararg names: String): Int = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } } ?: -1
        val cTipo = col("tipo")
        val cNombre = col(*NAME_HEADERS.toTypedArray())
        val cDia = col("dia_vencimiento", "dia", "diavencimiento", "dia_de_vencimiento", "dia_venc")
        val cMonto = col("monto", "importe", "monto_estimado", "valor", "total", "precio", "costo")
        val cActiva = col("activa", "activo")
        val cVenc = col("vencimiento", "fecha_vencimiento", "fecha", "vence", "venc")
        val cPagada = col("pagada", "pagado", "estado")
        val cFechaPago = col("fecha_pago", "fechapago")
        val cEstimado = col("monto_estimado", "estimado")
        val cFija = col("fija", "recurrente")

        val accounts = mutableListOf<AccountRow>()
        val bills = mutableListOf<BillRow>()
        val errors = mutableListOf<String>()
        val notes = mutableListOf<String>()

        records.drop(headerIndex + 1).forEachIndexed { i, r ->
            val line = headerIndex + i + 2
            fun get(c: Int) = if (c in r.indices) r[c].trim() else ""
            val name = get(cNombre)
            if (name.isEmpty()) return@forEachIndexed
            // "Vencimiento" puede traer una fecha completa o sólo el día del mes.
            val dueDate = parseDate(get(cVenc))
            val day = get(cDia).toIntOrNull() ?: get(cVenc).toIntOrNull()
            val tipoRaw = normalizeHeader(get(cTipo))
            val tipo = when {
                tipoRaw.startsWith("fij") || tipoRaw.startsWith("recurr") -> "FIJA"
                tipoRaw.isNotEmpty() -> "MES"
                dueDate != null -> "MES"
                else -> "FIJA"
            }
            val amount = Money.parse(get(cMonto)) ?: Money.parse(get(cEstimado))
            if (amount == null) { errors += "Línea $line ($name): monto inválido"; return@forEachIndexed }
            if (tipo == "FIJA") {
                val raw = day ?: dueDate?.dayOfMonth
                val dueDay = when {
                    raw == null && get(cDia).isEmpty() && get(cVenc).isEmpty() -> {
                        notes += "$name: sin día de vencimiento, quedó a fin de mes"
                        END_OF_MONTH
                    }
                    raw == null || raw !in 1..31 -> {
                        errors += "Línea $line ($name): día de vencimiento inválido"; return@forEachIndexed
                    }
                    else -> raw
                }
                accounts += AccountRow(name, dueDay, amount, parseBool(get(cActiva)) ?: true)
            } else {
                if (dueDate == null) { errors += "Línea $line ($name): fecha de vencimiento inválida (usá dd/mm/aaaa)"; return@forEachIndexed }
                val paid = parseBool(get(cPagada)) ?: false
                bills += BillRow(
                    name = name,
                    dueDate = dueDate,
                    amount = amount,
                    estimatedAmount = Money.parse(get(cEstimado)) ?: amount,
                    paid = paid,
                    paidDate = if (paid) parseDate(get(cFechaPago)) ?: dueDate else null,
                    recurring = parseBool(get(cFija)),
                )
            }
        }
        return ParseResult(accounts, bills, errors, notes)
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
