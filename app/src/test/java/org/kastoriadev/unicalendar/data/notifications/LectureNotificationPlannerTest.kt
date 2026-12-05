package org.kastoriadev.unicalendar.data.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.EventFeed
import org.kastoriadev.unicalendar.domain.model.EventType
import org.kastoriadev.unicalendar.domain.model.NotificationSettings
import org.kastoriadev.unicalendar.domain.model.NotificationSoundMode
import java.time.LocalDateTime

class LectureNotificationPlannerTest {

    private val now = LocalDateTime.of(2026, 11, 2, 8, 50)

    @Test
    fun plan_whenDisabled_returnsEmptyList() {
        val events = listOf(
            CalendarEvent(
                title = "Φυσική",
                startTime = LocalDateTime.of(2026, 11, 2, 11, 0),
                endTime = LocalDateTime.of(2026, 11, 2, 13, 0),
                type = EventType.LECTURE
            )
        )
        val settings = NotificationSettings(enabled = false, leadMinutes = 10)
        assertTrue(LectureNotificationPlanner.plan(events, settings, now).isEmpty())
    }

    @Test
    fun plan_includesOnlyUpcomingLecturesAndLabsWithConfiguredLeadTime() {
        val events = listOf(
            // Lecture at 09:00 with 15 min lead -> trigger 08:45 is in the past -> skipped
            CalendarEvent(
                title = "Ηλεκτρονική",
                startTime = LocalDateTime.of(2026, 11, 2, 9, 0),
                endTime = LocalDateTime.of(2026, 11, 2, 11, 0),
                type = EventType.LECTURE
            ),
            // Lecture at 11:00 with 15 min lead -> trigger 10:45 -> included
            CalendarEvent(
                title = "Φυσική",
                startTime = LocalDateTime.of(2026, 11, 2, 11, 0),
                endTime = LocalDateTime.of(2026, 11, 2, 13, 0),
                type = EventType.LECTURE
            ),
            // Lab at 13:00 with 15 min lead -> trigger 12:45 -> included
            CalendarEvent(
                title = "Προγραμματισμός (ΑΠ)",
                location = "Εργ. Α4",
                startTime = LocalDateTime.of(2026, 11, 2, 13, 0),
                endTime = LocalDateTime.of(2026, 11, 2, 15, 0),
                type = EventType.LAB
            ),
            // Academic milestone -> excluded
            CalendarEvent(
                title = "Δηλώσεις μαθημάτων",
                startTime = LocalDateTime.of(2026, 11, 3, 9, 0),
                endTime = LocalDateTime.of(2026, 11, 3, 10, 0),
                type = EventType.DEADLINE,
                feed = EventFeed.ACADEMIC
            ),
            // Beyond 30-day horizon -> excluded
            CalendarEvent(
                title = "Φυσική",
                startTime = LocalDateTime.of(2026, 12, 20, 11, 0),
                endTime = LocalDateTime.of(2026, 12, 20, 13, 0),
                type = EventType.LECTURE
            )
        )

        val settings = NotificationSettings(
            enabled = true,
            leadMinutes = 15,
            soundMode = NotificationSoundMode.VIBRATE_ONLY
        )
        val planned = LectureNotificationPlanner.plan(events, settings, now)

        assertEquals(2, planned.size)
        assertEquals("Φυσική", planned[0].event.title)
        assertEquals(LocalDateTime.of(2026, 11, 2, 10, 45), planned[0].triggerAt)
        assertEquals("Προγραμματισμός (ΑΠ)", planned[1].event.title)
        assertEquals(LocalDateTime.of(2026, 11, 2, 12, 45), planned[1].triggerAt)
    }

    @Test
    fun plan_zeroLeadMinutes_triggersExactlyAtLectureStart() {
        val events = listOf(
            CalendarEvent(
                title = "Ηλεκτρονική",
                startTime = LocalDateTime.of(2026, 11, 2, 9, 0),
                endTime = LocalDateTime.of(2026, 11, 2, 11, 0),
                type = EventType.LECTURE
            )
        )
        val settings = NotificationSettings(enabled = true, leadMinutes = 0)
        val planned = LectureNotificationPlanner.plan(events, settings, now)

        assertEquals(1, planned.size)
        assertEquals(LocalDateTime.of(2026, 11, 2, 9, 0), planned[0].triggerAt)
    }
}
