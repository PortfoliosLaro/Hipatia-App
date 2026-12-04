package com.uncamporojo.hipatia.data.notifications

import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime

class ReminderSchedulePlannerTest {

    @Test
    fun computeRemindersToSchedule_returnsEmpty_whenNotifyClubSessionsIsFalse() {
        val now = LocalDateTime.of(2026, 12, 2, 10, 0)
        val events = listOf(
            ClubEventUiModel(
                id = "tomorrow",
                dayOfMonth = 3,
                monthLabel = "Diciembre",
                title = "Tertulia de Rayuela",
                description = "Capítulos 1 al 10",
                timeLabel = "19:00 h",
                categoryLabel = "Tertulia",
                yearMonth = "2026-12"
            )
        )

        val result = ReminderSchedulePlanner.computeRemindersToSchedule(
            events = events,
            now = now,
            notifyClubSessions = false
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun computeRemindersToSchedule_includesOnlyUpcomingEventsWithinWindow_withCleanCopy() {
        val now = LocalDateTime.of(2026, 12, 2, 10, 0)
        val events = listOf(
            ClubEventUiModel(
                id = "past-event",
                dayOfMonth = 1,
                monthLabel = "Diciembre",
                title = "Sesión pasada",
                description = "Ya celebrada",
                timeLabel = "19:00 h",
                categoryLabel = "Sesión",
                yearMonth = "2026-12"
            ),
            ClubEventUiModel(
                id = "tomorrow-event",
                dayOfMonth = 3,
                monthLabel = "Diciembre",
                title = "Debate sobre Nada",
                description = "Comentamos la primera parte",
                timeLabel = "19:00 h",
                categoryLabel = "Tertulia",
                yearMonth = "2026-12"
            ),
            ClubEventUiModel(
                id = "far-future-event",
                dayOfMonth = 12,
                monthLabel = "Diciembre",
                title = "Encuentro lejano",
                description = "En 10 días",
                timeLabel = "19:00 h",
                categoryLabel = "Tertulia",
                yearMonth = "2026-12"
            )
        )

        val result = ReminderSchedulePlanner.computeRemindersToSchedule(
            events = events,
            now = now,
            notifyClubSessions = true
        )

        assertEquals(1, result.size)
        val planned = result.single()
        assertEquals("tomorrow-event", planned.eventId)
        assertEquals(Duration.ofHours(31).toMillis(), planned.delayMillis)
        assertTrue(planned.delayMillis > 0L)
        assertTrue(planned.title.contains("Debate sobre Nada"))
        assertFalse(planned.body.contains("Firestore", ignoreCase = true))
        assertFalse(planned.body.contains("eur3", ignoreCase = true))
        assertFalse(planned.body.contains("WorkManager", ignoreCase = true))
        assertFalse(planned.body.contains("Club de Lectura"))
    }

    @Test
    fun computeRemindersToSchedule_defaultsToNineAmOnEventDay_whenTimeLabelHasNoClockTime() {
        val now = LocalDateTime.of(2026, 12, 2, 10, 0)
        val events = listOf(
            ClubEventUiModel(
                id = "no-time",
                dayOfMonth = 3,
                monthLabel = "Diciembre",
                title = "Cierre de lectura",
                description = "",
                timeLabel = "Por confirmar",
                categoryLabel = "Meta",
                yearMonth = "2026-12"
            )
        )

        val result = ReminderSchedulePlanner.computeRemindersToSchedule(
            events = events,
            now = now,
            notifyClubSessions = true
        )

        assertEquals(1, result.size)
        assertEquals(Duration.ofHours(23).toMillis(), result.single().delayMillis)
    }

    @Test
    fun computeRemindersToSchedule_skipsInvalidCalendarDates() {
        val now = LocalDateTime.of(2026, 2, 27, 10, 0)
        val events = listOf(
            ClubEventUiModel(
                id = "invalid-feb-30",
                dayOfMonth = 30,
                monthLabel = "Febrero",
                title = "Evento imposible",
                description = "",
                timeLabel = "19:00",
                categoryLabel = "Sesión",
                yearMonth = "2026-02"
            ),
            ClubEventUiModel(
                id = "valid-feb-28",
                dayOfMonth = 28,
                monthLabel = "Febrero",
                title = "Sesión válida",
                description = "",
                timeLabel = "18.30 h",
                categoryLabel = "Sesión",
                yearMonth = "2026-02"
            )
        )

        val result = ReminderSchedulePlanner.computeRemindersToSchedule(
            events = events,
            now = now,
            notifyClubSessions = true
        )

        assertEquals(1, result.size)
        assertEquals("valid-feb-28", result.single().eventId)
        assertEquals(Duration.ofHours(30).plusMinutes(30).toMillis(), result.single().delayMillis)
    }

    @Test
    fun computeRemindersToSchedule_schedules24hAndSameDayForPollDeadline() {
        val now = LocalDateTime.of(2026, 12, 10, 9, 0)
        val events = listOf(
            ClubEventUiModel(
                id = "evt_poll_1",
                dayOfMonth = 12,
                monthLabel = "Diciembre",
                title = "Cierre de encuesta: Lectura de diciembre",
                description = "Fecha límite para votar.",
                timeLabel = "23:59",
                categoryLabel = "Encuesta",
                yearMonth = "2026-12"
            )
        )

        val result = ReminderSchedulePlanner.computeRemindersToSchedule(
            events = events,
            now = now,
            notifyClubSessions = true,
            clubName = "Hipatia"
        )

        assertEquals(2, result.size)
        assertEquals("evt_poll_1_24h", result[0].eventId)
        assertEquals("evt_poll_1_day", result[1].eventId)
        assertEquals(Duration.ofHours(25).toMillis(), result[0].delayMillis)
        assertEquals(Duration.ofHours(48).toMillis(), result[1].delayMillis)
    }
}
