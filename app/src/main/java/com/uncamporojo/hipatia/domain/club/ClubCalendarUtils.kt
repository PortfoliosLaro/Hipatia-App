package com.uncamporojo.hipatia.domain.club

import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Especificación calculada para renderizar una cuadrícula mensual en el calendario del club.
 */
data class MonthGridSpec(
    val title: String,
    val daysInMonth: Int,
    val startOffsetMondayZero: Int
)

/**
 * Representación ligera de fecha de evento para desacoplar reglas puras de calendario.
 */
data class CalendarEventSchedule(
    val id: String,
    val yearMonth: String,
    val dayOfMonth: Int,
    val monthLabel: String = ""
)

/**
 * Utilidades puras de calendario basadas en `java.time` para meses dinámicos y próximo evento.
 */
object ClubCalendarUtils {

    private val SPANISH_MONTH_NAMES = listOf(
        "Enero",
        "Febrero",
        "Marzo",
        "Abril",
        "Mayo",
        "Junio",
        "Julio",
        "Agosto",
        "Septiembre",
        "Octubre",
        "Noviembre",
        "Diciembre"
    )

    private val MONTH_PREFIX_MAP = listOf(
        "ene" to 1, "jan" to 1,
        "feb" to 2,
        "mar" to 3,
        "abr" to 4, "apr" to 4,
        "may" to 5,
        "jun" to 6,
        "jul" to 7,
        "ago" to 8, "aug" to 8,
        "sep" to 9, "set" to 9,
        "oct" to 10,
        "nov" to 11,
        "dic" to 12, "dec" to 12
    )

    private val ISO_YEAR_MONTH_REGEX = Regex("^(\\d{4})-(\\d{1,2})$")
    private val EMBEDDED_YEAR_REGEX = Regex("\\b(19\\d{2}|20\\d{2}|21\\d{2})\\b")
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_LETTERS_REGEX = Regex("[^a-z]+")

    fun buildMonthGrid(yearMonth: YearMonth): MonthGridSpec {
        val monthTitle = SPANISH_MONTH_NAMES[yearMonth.monthValue - 1]
        val startOffset = yearMonth.atDay(1).dayOfWeek.value - 1
        return MonthGridSpec(
            title = "$monthTitle ${yearMonth.year}",
            daysInMonth = yearMonth.lengthOfMonth(),
            startOffsetMondayZero = startOffset
        )
    }

    fun resolveYearMonth(
        yearMonthRaw: String,
        monthLabel: String,
        fallbackYear: Int
    ): YearMonth {
        ISO_YEAR_MONTH_REGEX.matchEntire(yearMonthRaw.trim())?.let { match ->
            val year = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            if (year != null && month != null && year in 1..9999 && month in 1..12) {
                return YearMonth.of(year, month)
            }
        }

        val resolvedYear = EMBEDDED_YEAR_REGEX.find(monthLabel)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: fallbackYear.coerceIn(1, 9999)
        val resolvedMonth = inferMonthFromLabel(monthLabel) ?: 1
        return YearMonth.of(resolvedYear, resolvedMonth)
    }

    fun findNextUpcomingEvent(
        events: List<CalendarEventSchedule>,
        today: LocalDate
    ): CalendarEventSchedule? = findNextUpcomingEvent(
        events = events,
        today = today,
        yearMonthOf = { it.yearMonth },
        monthLabelOf = { it.monthLabel },
        dayOfMonthOf = { it.dayOfMonth }
    )

    fun <T> findNextUpcomingEvent(
        events: List<T>,
        today: LocalDate,
        yearMonthOf: (T) -> String,
        monthLabelOf: (T) -> String,
        dayOfMonthOf: (T) -> Int
    ): T? {
        return events.mapNotNull { event ->
            val ym = resolveYearMonth(yearMonthOf(event), monthLabelOf(event), today.year)
            val day = dayOfMonthOf(event)
            if (day !in 1..ym.lengthOfMonth()) return@mapNotNull null
            val date = ym.atDay(day)
            if (date.isBefore(today)) null else event to date
        }.minByOrNull { it.second }?.first
    }

    private fun inferMonthFromLabel(rawLabel: String): Int? {
        val trimmed = rawLabel.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toIntOrNull()?.takeIf { it in 1..12 }?.let { return it }

        val normalized = DIACRITICS_REGEX.replace(
            Normalizer.normalize(trimmed, Normalizer.Form.NFD),
            ""
        ).lowercase(Locale.ROOT)
        val tokens = NON_LETTERS_REGEX.split(normalized).filter { it.isNotBlank() }
        for (token in tokens) {
            MONTH_PREFIX_MAP.firstOrNull { (prefix, _) -> token.startsWith(prefix) }?.let {
                return it.second
            }
        }
        return null
    }
}
