package com.mediciplanner.app.core.util

import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

fun toAsciiDigits(input: String): String {
    return input.map { ch ->
        if (ch in '০'..'৯') ('0' + (ch - '০')) else ch
    }.joinToString("")
}

fun parseMonthTokenToNumber(rawToken: String): Int? {
    val token = rawToken.trim().trimEnd('.', ',').lowercase(Locale.US)
    if (token.isEmpty()) return null
    return when {
        token.startsWith("জানু") || token.startsWith("jan") -> 1
        token.startsWith("ফেব") || token.startsWith("feb") -> 2
        token.startsWith("মার") || token.startsWith("mar") -> 3
        token.startsWith("এপ্রি") || token.startsWith("apr") -> 4
        token == "মে" || token == "may" -> 5
        token == "জুন" || token.startsWith("jun") -> 6
        token.startsWith("জুল") || token.startsWith("jul") -> 7
        token.startsWith("আগ") || token.startsWith("aug") -> 8
        token.startsWith("সেপ") || token.startsWith("sep") -> 9
        token.startsWith("অক") || token.startsWith("oct") -> 10
        token.startsWith("নভে") || token.startsWith("nov") -> 11
        token.startsWith("ডিসে") || token.startsWith("dec") -> 12
        else -> null
    }
}

fun parsePrescriptionDateToLocalDate(dateStr: String?): LocalDate? {
    if (dateStr.isNullOrBlank()) return null
    val trimmed = dateStr.trim()
    val ascii = toAsciiDigits(trimmed)

    // 1. ISO date prefix (yyyy-MM-dd or yyyy-MM-dd'T'...)
    if (ascii.length >= 10 && ascii[4] == '-' && ascii[7] == '-') {
        try {
            return LocalDate.parse(ascii.take(10), DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (_: Exception) {
        }
    }

    // 2. "dd MMMM, yyyy" or "d MMM, yyyy" (Bengali or English month names/abbreviations)
    val dayMonthYearMatch = Regex("""^(\d{1,2})\s+([^\d,\s]+?),?\s+(\d{4})$""").matchEntire(ascii)
    if (dayMonthYearMatch != null) {
        val day = dayMonthYearMatch.groupValues[1].toIntOrNull()
        val monthToken = dayMonthYearMatch.groupValues[2]
        val year = dayMonthYearMatch.groupValues[3].toIntOrNull()
        val month = parseMonthTokenToNumber(monthToken)
        if (day != null && month != null && year != null) {
            try {
                return LocalDate.of(year, month, day)
            } catch (_: Exception) {
            }
        }
    }

    // 3. "MMM d, yyyy" (English month-first)
    val monthDayYearMatch = Regex("""^([^\d,\s]+?)\s+(\d{1,2}),?\s+(\d{4})$""").matchEntire(ascii)
    if (monthDayYearMatch != null) {
        val month = parseMonthTokenToNumber(monthDayYearMatch.groupValues[1])
        val day = monthDayYearMatch.groupValues[2].toIntOrNull()
        val year = monthDayYearMatch.groupValues[3].toIntOrNull()
        if (day != null && month != null && year != null) {
            try {
                return LocalDate.of(year, month, day)
            } catch (_: Exception) {
            }
        }
    }

    // 4. Slash-separated dd/MM/yyyy or yyyy/MM/dd
    val slashPatterns = listOf("dd/MM/yyyy", "d/M/yyyy", "yyyy/MM/dd")
    for (pattern in slashPatterns) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            val parsed = parser.parse(ascii)
            if (parsed != null) {
                val cal = Calendar.getInstance().apply { time = parsed }
                return LocalDate.of(
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            }
        } catch (_: Exception) {
        }
    }

    return null
}
