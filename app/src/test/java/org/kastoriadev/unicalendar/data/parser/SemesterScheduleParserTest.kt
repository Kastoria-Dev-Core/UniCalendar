package org.kastoriadev.unicalendar.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kastoriadev.unicalendar.domain.model.EventFeed
import org.kastoriadev.unicalendar.domain.model.EventType
import java.time.LocalDate

class SemesterScheduleParserTest {

    private val parser = SemesterScheduleParser()

    @Test
    fun parseLines_winterChronodiagramma_extractsTermWindowAndDeadlines() {
        val result = parser.parseLines(
            listOf(
                "ΑΝΑΝΕΩΣΕΙΣ ΕΓΓΡΑΦΩΝ – ΔΗΛΩΣΕΙΣ ΜΑΘΗΜΑΤΩΝ  28/9/2026  30/10/2026",
                "ΔΙΑΡΚΕΙΑ ΕΞΑΜΗΝΟΥ  28/9/2026  8/1/2027",
                "ΔΙΑΚΟΠΕΣ ΧΡΙΣΤΟΥΓΕΝΝΩΝ  24/12/2026  6/1/2027",
                "ΕΞΕΤΑΣΕΙΣ ΧΕΙΜΕΡΙΝΟΥ ΕΞΑΜΗΝΟΥ  18/1/2027  5/2/2027",
                "ΚΑΤΑΛΗΚΤΙΚΗ ΗΜΕΡΟΜΗΝΙΑ ΚΑΤΑΘΕΣΗΣ ΑΙΤΗΣΕΩΝ ΓΙΑ ΟΡΚΩΜΟΣΙΑ  16/11/2026",
                "ΟΡΚΩΜΟΣΙΑ  16/12/2026"
            ),
            "chronodiagramma-cheim-2026-2027.pdf"
        )

        val window = result.termWindow
        assertNotNull(window)
        assertEquals(LocalDate.of(2026, 9, 28), window!!.startDate)
        assertEquals(LocalDate.of(2027, 1, 8), window.endDate)
        assertEquals(LocalDate.of(2027, 1, 18) to LocalDate.of(2027, 2, 5), window.examPeriod)
        assertTrue(window.isInBreak(LocalDate.of(2026, 12, 25)))
        assertFalse(window.isInBreak(LocalDate.of(2026, 12, 22)))
        assertTrue(window.isInExamPeriod(LocalDate.of(2027, 1, 18)))
        assertTrue(window.isInExamPeriod(LocalDate.of(2027, 2, 5)))
        assertFalse(window.isInExamPeriod(LocalDate.of(2027, 1, 8)))

        assertTrue(result.events.all { it.feed == EventFeed.ACADEMIC && it.semester.isEmpty() })

        val examMarkers = result.events.filter { it.type == EventType.EXAM }
        assertEquals(2, examMarkers.size)
        assertEquals(LocalDate.of(2027, 1, 18), examMarkers.minOf { it.startTime.toLocalDate() })
        assertEquals(LocalDate.of(2027, 2, 5), examMarkers.maxOf { it.startTime.toLocalDate() })

        val registration = result.events.first { GreekText.fold(it.title).contains("ΔΗΛΩΣΕΙΣ") }
        assertEquals(EventType.DEADLINE, registration.type)
        assertEquals(LocalDate.of(2026, 10, 30), registration.startTime.toLocalDate())
        assertEquals("28/09/2026 – 30/10/2026", registration.description)

        val gradDeadline = result.events.first { GreekText.fold(it.title).contains("ΑΙΤΗΣΕΩΝ") }
        assertEquals(EventType.DEADLINE, gradDeadline.type)
        assertEquals(LocalDate.of(2026, 11, 16), gradDeadline.startTime.toLocalDate())
    }

    @Test
    fun parseLines_springChronodiagramma_extractsSpringTermWindowAndEasterBreak() {
        val result = parser.parseLines(
            listOf(
                "ΑΝΑΝΕΩΣΕΙΣ ΕΓΓΡΑΦΩΝ – ΔΗΛΩΣΕΙΣ ΜΑΘΗΜΑΤΩΝ  15/2/2027  19/3/2027",
                "ΔΙΑΡΚΕΙΑ ΕΞΑΜΗΝΟΥ  15/2/2027  28/5/2027",
                "ΔΙΑΚΟΠΕΣ ΠΑΣΧΑ  26/4/2027  9/5/2027",
                "ΕΞΕΤΑΣΕΙΣ ΕΑΡΙΝΟΥ ΕΞΑΜΗΝΟΥ  7/6/2027  2/7/2027"
            ),
            "chronodiagramma-ear-2026-2027.pdf"
        )

        val window = result.termWindow
        assertNotNull(window)
        assertEquals(LocalDate.of(2027, 2, 15), window!!.startDate)
        assertEquals(LocalDate.of(2027, 5, 28), window.endDate)
        assertEquals(LocalDate.of(2027, 6, 7) to LocalDate.of(2027, 7, 2), window.examPeriod)
        assertTrue(window.isInBreak(LocalDate.of(2027, 5, 2)))
        assertTrue(window.matchesTerm(LocalDate.of(2027, 2, 8)))
        assertFalse(window.matchesTerm(LocalDate.of(2026, 10, 5)))
    }
}
