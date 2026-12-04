package com.uncamporojo.hipatia.data.notifications

import com.uncamporojo.hipatia.domain.club.ClubCalendarUtils
import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Recordatorio calculado listo para programarse con WorkManager.
 */
data class PlannedEventReminder(
    val eventId: String,
    val title: String,
    val body: String,
    val delayMillis: Long
)

/**
 * Lógica pura para calcular recordatorios de eventos del club de lectura
 * dentro de la ventana próxima de aviso.
 */
object ReminderSchedulePlanner {

    private const val REMINDER_HOURS_BEFORE = 2L
    private const val DEFAULT_REMINDER_HOUR_WITHOUT_TIME = 9
    private const val MAX_LOOKAHEAD_DAYS = 7L

    private val CLOCK_TIME_REGEX = Regex("""\b([01]?\d|2[0-3])[:.hH]([0-5]\d)\b""")
    private val HOUR_ONLY_REGEX = Regex("""\b([01]?\d|2[0-3])\s*h\b""", RegexOption.IGNORE_CASE)

    @JvmOverloads
    fun computeRemindersToSchedule(
        events: List<ClubEventUiModel>,
        now: LocalDateTime,
        notifyClubSessions: Boolean,
        clubName: String? = null
    ): List<PlannedEventReminder> {
        if (!notifyClubSessions || events.isEmpty()) return emptyList()

        val windowEnd = now.plusDays(MAX_LOOKAHEAD_DAYS)
        val cleanClub = clubName?.trim()?.takeIf { it.isNotEmpty() }

        return events.mapNotNull { event ->
            val eventId = event.id.trim()
            if (eventId.isEmpty()) return@mapNotNull null

            val ym = ClubCalendarUtils.resolveYearMonth(
                yearMonthRaw = event.yearMonth,
                monthLabel = event.monthLabel,
                fallbackYear = now.year
            )
            if (event.dayOfMonth !in 1..ym.lengthOfMonth()) return@mapNotNull null

            val eventDate = ym.atDay(event.dayOfMonth)
            val parsedTime = parseEventTime(event.timeLabel)
            val eventDateTime = if (parsedTime != null) {
                eventDate.atTime(parsedTime)
            } else {
                eventDate.atTime(23, 59)
            }
            if (!eventDateTime.isAfter(now)) return@mapNotNull null

            val cleanTitle = event.title.trim().ifBlank { "Sesión del club de lectura" }
            val cleanTime = event.timeLabel.trim().takeIf { it.isNotEmpty() }
            val cleanDescription = event.description.trim().takeIf { it.isNotEmpty() }

            if (event.categoryLabel.equals("Encuesta", ignoreCase = true)) {
                val pollReminders = mutableListOf<PlannedEventReminder>()
                val dayBeforeReminder = eventDate.minusDays(1).atTime(10, 0)
                if (dayBeforeReminder.isAfter(now) && !dayBeforeReminder.isAfter(windowEnd)) {
                    val delay = Duration.between(now, dayBeforeReminder).toMillis()
                    if (delay > 0L) {
                        val clubPart = cleanClub?.let { " en $it" }.orEmpty()
                        pollReminders += PlannedEventReminder(
                            eventId = "${eventId}_24h",
                            title = "Cierre de encuesta mañana: $cleanTitle",
                            body = cleanDescription ?: "La encuesta$clubPart cierra mañana. ¡Recuerda votar!",
                            delayMillis = delay
                        )
                    }
                }
                val sameDayReminder = eventDate.atTime(DEFAULT_REMINDER_HOUR_WITHOUT_TIME, 0)
                if (sameDayReminder.isAfter(now) &&
                    !sameDayReminder.isAfter(windowEnd) &&
                    !sameDayReminder.isAfter(eventDateTime)
                ) {
                    val delay = Duration.between(now, sameDayReminder).toMillis()
                    if (delay > 0L) {
                        val clubPart = cleanClub?.let { " en $it" }.orEmpty()
                        pollReminders += PlannedEventReminder(
                            eventId = "${eventId}_day",
                            title = "Último día de encuesta: $cleanTitle",
                            body = cleanDescription ?: "Hoy cierra la encuesta$clubPart.",
                            delayMillis = delay
                        )
                    }
                }
                return@mapNotNull pollReminders
            }

            val reminderDateTime = if (parsedTime != null) {
                eventDateTime.minusHours(REMINDER_HOURS_BEFORE)
            } else {
                eventDate.atTime(DEFAULT_REMINDER_HOUR_WITHOUT_TIME, 0)
            }

            if (!reminderDateTime.isAfter(now) || reminderDateTime.isAfter(windowEnd)) {
                return@mapNotNull null
            }

            val delayMillis = Duration.between(now, reminderDateTime).toMillis()
            if (delayMillis <= 0L) return@mapNotNull null

            val title = "Recordatorio: $cleanTitle"
            val prefix = when {
                cleanClub != null && cleanTime != null -> "Cita en $cleanClub ($cleanTime)."
                cleanClub != null -> "Cita programada en $cleanClub."
                cleanTime != null -> "Sesión de tu club de lectura ($cleanTime)."
                else -> "Tienes una cita programada en tu club de lectura."
            }
            val body = if (cleanDescription != null) "$prefix $cleanDescription" else prefix

            listOf(
                PlannedEventReminder(
                    eventId = eventId,
                    title = title,
                    body = body,
                    delayMillis = delayMillis
                )
            )
        }.flatten().sortedBy { it.delayMillis }
    }

    private fun parseEventTime(rawTimeLabel: String): LocalTime? {
        val trimmed = rawTimeLabel.trim()
        if (trimmed.isEmpty()) return null

        CLOCK_TIME_REGEX.find(trimmed)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull()
            val minute = match.groupValues[2].toIntOrNull()
            if (hour != null && minute != null && hour in 0..23 && minute in 0..59) {
                return LocalTime.of(hour, minute)
            }
        }

        HOUR_ONLY_REGEX.find(trimmed)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull()
            if (hour != null && hour in 0..23) {
                return LocalTime.of(hour, 0)
            }
        }

        return null
    }
}
