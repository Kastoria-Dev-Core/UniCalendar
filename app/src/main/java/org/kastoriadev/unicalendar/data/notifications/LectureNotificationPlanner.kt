package org.kastoriadev.unicalendar.data.notifications

import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.EventType
import org.kastoriadev.unicalendar.domain.model.NotificationSettings
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Pure planner that picks upcoming lecture & lab reminders from the user's visible calendar
 * events, respecting the configured lead-time interval.
 */
object LectureNotificationPlanner {

    const val DEFAULT_MAX_REMINDERS = 64
    const val DEFAULT_HORIZON_DAYS = 30L

    data class PlannedReminder(
        val requestCode: Int,
        val event: CalendarEvent,
        val triggerAt: LocalDateTime
    )

    fun plan(
        visibleEvents: List<CalendarEvent>,
        settings: NotificationSettings,
        now: LocalDateTime,
        maxReminders: Int = DEFAULT_MAX_REMINDERS,
        horizonDays: Long = DEFAULT_HORIZON_DAYS
    ): List<PlannedReminder> {
        if (!settings.enabled || maxReminders <= 0) return emptyList()

        val lead = settings.leadMinutes
            .coerceIn(NotificationSettings.MIN_LEAD_MINUTES, NotificationSettings.MAX_LEAD_MINUTES)
            .toLong()
        val horizon = now.plusDays(horizonDays)

        return visibleEvents
            .asSequence()
            .filter { it.type == EventType.LECTURE || it.type == EventType.LAB }
            .filter { !it.startTime.isAfter(horizon) }
            .distinctBy { listOf(it.title.lowercase(), it.startTime, it.location.lowercase()) }
            .mapNotNull { event ->
                val triggerAt = event.startTime.minusMinutes(lead)
                if (!triggerAt.isAfter(now)) return@mapNotNull null
                PlannedReminder(
                    requestCode = requestCodeFor(event, triggerAt),
                    event = event,
                    triggerAt = triggerAt
                )
            }
            .sortedBy { it.triggerAt }
            .take(maxReminders)
            .toList()
    }

    internal fun requestCodeFor(event: CalendarEvent, triggerAt: LocalDateTime): Int {
        val epochMinutes = triggerAt.toEpochSecond(ZoneOffset.UTC) / 60L
        val hash = (event.title.lowercase().hashCode() * 31 + epochMinutes.hashCode()) and 0x7FFFFFFF
        return if (hash == 0) 1 else hash
    }
}
