package org.kastoriadev.unicalendar.domain.model

enum class NotificationSoundMode {
    DEFAULT,
    CUSTOM,
    VIBRATE_ONLY
}

data class NotificationSettings(
    val enabled: Boolean = false,
    val leadMinutes: Int = DEFAULT_LEAD_MINUTES,
    val soundMode: NotificationSoundMode = NotificationSoundMode.DEFAULT,
    val customSoundUri: String? = null,
    val customSoundName: String? = null
) {
    companion object {
        const val DEFAULT_LEAD_MINUTES = 10
        const val MIN_LEAD_MINUTES = 0
        const val MAX_LEAD_MINUTES = 180
        val PRESET_LEAD_MINUTES = listOf(0, 5, 10, 15)
    }
}

/**
 * Shared calendar visibility filter used by both the UI and the lecture notification scheduler
 * so scheduled reminders always match the user's active semester, ΠΔΕ toggle, or custom program.
 */
object VisibleEventFilter {
    fun filter(
        events: List<CalendarEvent>,
        semester: String?,
        includePde: Boolean,
        customEnabled: Boolean,
        customCourses: Set<String>
    ): List<CalendarEvent> {
        if (customEnabled && customCourses.isNotEmpty()) {
            return events.filter { event ->
                event.feed == EventFeed.ACADEMIC ||
                    (!event.isSynced && event.semesters.isEmpty()) ||
                    event.courseKey in customCourses
            }
        }
        if (semester.isNullOrBlank() || semester.equals("ALL", ignoreCase = true)) {
            return events
        }
        return events.filter { event ->
            val semesters = event.semesters
            semesters.isEmpty() ||
                semesters.any { it.equals(semester, ignoreCase = true) } ||
                (includePde && CalendarEvent.SEMESTER_PDE in semesters)
        }
    }
}
