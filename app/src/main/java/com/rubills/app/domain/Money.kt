package com.rubills.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Valores monetários são sempre guardados em centavos (Long). */
object Money {
    private val ptBR = Locale.forLanguageTag("pt-BR")

    fun format(cents: Long): String {
        val negative = cents < 0
        val abs = kotlin.math.abs(cents)
        val reais = abs / 100
        val cent = abs % 100
        val reaisStr = reais.toString().reversed().chunked(3).joinToString(".").reversed()
        val s = "R$ " + reaisStr + "," + cent.toString().padStart(2, '0')
        return if (negative) "-$s" else s
    }

    /** Aceita "1.234,56", "1234,56", "1234.56", "R$ 30" etc. Retorna null se inválido. */
    fun parse(input: String): Long? {
        var s = input.trim().replace("R$", "").replace(" ", "").replace(" ", "")
        if (s.isEmpty()) return null
        val negative = s.startsWith("-")
        if (negative) s = s.substring(1)
        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        val dots = s.count { it == '.' }
        s = when {
            lastComma >= 0 -> s.replace(".", "").replace(',', '.')
            dots > 1 -> s.replace(".", "")
            dots == 1 && s.length - lastDot - 1 == 3 -> s.replace(".", "")
            else -> s
        }
        return try {
            val bd = BigDecimal(s).multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
            val v = bd.toLong()
            if (negative) -v else v
        } catch (e: NumberFormatException) {
            null
        }
    }

    /** Texto para preencher um campo de edição: 123456 -> "1234,56". */
    fun toInput(cents: Long): String {
        val abs = kotlin.math.abs(cents)
        val s = "${abs / 100},${(abs % 100).toString().padStart(2, '0')}"
        return if (cents < 0) "-$s" else s
    }

    fun percent(value: Double): String =
        String.format(ptBR, "%.0f%%", value * 100)
}

object Dates {
    private val full = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val short = DateTimeFormatter.ofPattern("dd/MM")
    private val monthYear = DateTimeFormatter.ofPattern("MMM/yyyy", Locale.forLanguageTag("pt-BR"))

    fun d(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)
    fun full(epochDay: Long): String = d(epochDay).format(full)
    fun short(epochDay: Long): String = d(epochDay).format(short)
    fun monthYear(date: LocalDate): String = date.format(monthYear)
}
