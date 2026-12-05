package com.arafat.moneyplant.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

object MoneyFormatter {
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")
    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")

    fun formatDate(date: LocalDate): String = date.format(dateFormatter)

    fun formatTimestamp(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return zdt.format(dateTimeFormatter)
    }

    /**
     * Formats an integer taka amount using Bangladeshi/Indian digit grouping:
     * e.g. 1000 -> ৳1,000, 100000 -> ৳1,00,000, -50000 -> -৳50,000.
     */
    fun formatTaka(amount: Long, includeSymbol: Boolean = true): String {
        val grouped = formatBangladeshiNumber(abs(amount))
        val prefix = if (amount < 0L) "-" else ""
        val symbol = if (includeSymbol) "৳" else ""
        return "$prefix$symbol$grouped"
    }

    fun formatSignedTaka(amount: Long): String {
        val grouped = formatBangladeshiNumber(abs(amount))
        return when {
            amount > 0L -> "+৳$grouped"
            amount < 0L -> "-৳$grouped"
            else -> "৳0"
        }
    }

    fun formatBangladeshiNumber(number: Long): String {
        val digits = abs(number).toString()
        if (digits.length <= 3) return digits

        val lastThree = digits.substring(digits.length - 3)
        val remaining = digits.substring(0, digits.length - 3)

        val sb = StringBuilder()
        var i = remaining.length
        while (i > 0) {
            val start = maxOf(0, i - 2)
            if (sb.isNotEmpty()) sb.insert(0, ',')
            sb.insert(0, remaining.substring(start, i))
            i = start
        }
        sb.append(',').append(lastThree)
        return sb.toString()
    }
}
