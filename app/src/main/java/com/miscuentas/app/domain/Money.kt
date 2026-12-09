package com.miscuentas.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import kotlin.math.abs

/** Montos en centavos (Long). Formato pesos argentinos: $ 12.345,67 */
object Money {
    private val symbols = DecimalFormatSymbols().apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    fun format(cents: Long): String {
        val a = abs(cents)
        val pattern = if (a % 100 == 0L) "#,##0" else "#,##0.00"
        val text = DecimalFormat(pattern, symbols).format(BigDecimal.valueOf(a, 2))
        return (if (cents < 0) "-$ " else "$ ") + text
    }

    /** Formato corto para ejes: $ 1,9 M · $ 450 mil · $ 800 */
    fun compact(cents: Long): String {
        val pesos = cents / 100.0
        return when {
            pesos >= 1_000_000 -> "$ " + DecimalFormat("#,##0.#", symbols).format(pesos / 1_000_000) + " M"
            pesos >= 1_000 -> "$ " + DecimalFormat("#,##0", symbols).format(pesos / 1_000) + " mil"
            else -> "$ " + DecimalFormat("#,##0", symbols).format(pesos)
        }
    }

    /** Valor editable sin separador de miles: 12345,5 / 12345 */
    fun plain(cents: Long): String =
        if (cents % 100 == 0L) (cents / 100).toString()
        else BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',')

    /**
     * Acepta "$ 12.345,67", "12345.67", "12.345", "1,5", "ARS 2000"...
     * Un punto seguido de exactamente 3 dígitos se toma como separador de miles.
     */
    fun parse(input: String): Long? {
        var s = input.trim()
            .replace("ARS", "", ignoreCase = true)
            .replace("$", "")
            .replace(" ", "")
            .replace(" ", "")
        if (s.isEmpty()) return null
        val negative = s.startsWith("-")
        s = s.removePrefix("-")
        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        val normalized = when {
            lastComma >= 0 && lastDot >= 0 ->
                if (lastComma > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            lastComma >= 0 ->
                if (s.count { it == ',' } > 1) s.replace(",", "") else s.replace(',', '.')
            lastDot >= 0 -> {
                val dots = s.count { it == '.' }
                val decimals = s.length - lastDot - 1
                if (dots > 1 || decimals == 3) s.replace(".", "") else s
            }
            else -> s
        }
        if (!normalized.matches(Regex("\\d+(\\.\\d*)?|\\.\\d+"))) return null
        val value = normalized.toBigDecimalOrNull() ?: return null
        val cents = value.setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong()
        return if (negative) -cents else cents
    }
}
