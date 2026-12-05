package org.kastoriadev.unicalendar.domain.model

import java.text.Normalizer
import java.time.LocalDateTime

data class CalendarEvent(
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val location: String = "",
    val notes: String = "",
    /**
     * Semester keys this event belongs to, comma separated ("3", "5,6", "PDE").
     * Blank means the event is shown regardless of the selected semester.
     */
    val semester: String = "",
    val startTime: LocalDateTime,
    val endTime: LocalDateTime,
    val type: EventType = EventType.GENERAL,
    val sourceUrl: String? = null,
    val isSynced: Boolean = false,
    val feed: EventFeed = EventFeed.MANUAL
) {
    val semesters: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        parseSemesters(semester)
    }

    /** Accent-, case-, and spacing-insensitive key used to match a course across feeds & custom programs. */
    val courseKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        courseKey(title)
    }

    companion object {
        const val SEMESTER_PDE = "PDE"

        private val COMBINING_MARKS = Regex("\\p{Mn}+")
        private val DASH_SEPARATORS = Regex("\\s*[-–—]\\s*")
        private val WHITESPACE_RUN = Regex("\\s+")

        fun courseKey(title: String): String =
            COMBINING_MARKS.replace(Normalizer.normalize(title, Normalizer.Form.NFD), "")
                .uppercase()
                .replace(DASH_SEPARATORS, "-")
                .replace(WHITESPACE_RUN, " ")
                .trim()

        fun parseSemesters(value: String): Set<String> =
            value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        fun formatSemesters(values: Collection<String>): String =
            values.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",")
    }
}
