package com.mishjar.familytree.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private val months = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
    )

    fun fullDate(timestamp: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { time = Date(timestamp) }
        return "${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}"
    }

    fun shortDate(timestamp: Long): String {
        val cal = Calendar.getInstance().apply { time = Date(timestamp) }
        return "${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}"
    }

    fun yearsLabel(person: Person): String? = when {
        person.birthYear != null && person.deathYear != null -> "${person.birthYear} – ${person.deathYear}"
        person.birthYear != null -> "${person.birthYear}"
        person.deathYear != null -> "– ${person.deathYear}"
        else -> null
    }

    /** Accepts Arabic-Indic and Persian digits and returns a plain Int if valid. */
    fun parseYear(input: String): Int? {
        if (input.isBlank()) return null
        val normalized = buildString {
            for (ch in input.trim()) {
                when (ch) {
                    in '٠'..'٩' -> append('0' + (ch - '٠'))
                    in '۰'..'۹' -> append('0' + (ch - '۰'))
                    else -> append(ch)
                }
            }
        }
        return normalized.toIntOrNull()
    }
}
