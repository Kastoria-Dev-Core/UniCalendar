package org.kastoriadev.unicalendar.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kastoriadev.unicalendar.domain.model.EventFeed
import org.kastoriadev.unicalendar.domain.model.EventType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class PdfScheduleParserTest {

    @Test
    fun parseDocument_winterTimetableGridWithMergedCells_extractsExactSpans() {
        val page = PdfReader.PdfPage(
            width = 842.0,
            height = 595.0,
            textItems = listOf(
                textItem("Ωρολόγιο Πρόγραμμα μαθημάτων Χειμερινού Εξαμήνου Ακαδ. Έτους 2026-2027", 240.0, 32.0),
                textItem("Α΄ ΕΞΑΜΗΝΟ", 370.0, 50.0),
                textItem("ΩΡΑ", 55.0, 72.0),
                textItem("ΔΕΥΤΕΡΑ", 140.0, 72.0),
                textItem("ΤΡΙΤΗ", 290.0, 72.0),
                textItem("09:00–10:00", 44.0, 105.0),
                textItem("10:00–11:00", 44.0, 145.0),
                textItem("11:00–12:00", 44.0, 185.0),
                // 2-hour Monday lecture (09:00 - 11:00)
                textItem("Φυσική", 140.0, 108.0),
                textItem("Θ. Παπαβασιλείου", 130.0, 122.0),
                textItem("Μεγ. Αμφιθέατρο", 130.0, 136.0),
                // 1-hour Tuesday lab (11:00 - 12:00)
                textItem("Ηλεκτρονική (ΑΠ)", 280.0, 174.0),
                textItem("Δ. Φωτιάδης", 280.0, 186.0),
                textItem("Εργ. Ε6", 280.0, 198.0)
            ),
            rects = listOf(
                PdfReader.PdfRect(36.0, 61.0, 98.0, 84.0),
                PdfReader.PdfRect(99.0, 61.0, 240.0, 84.0),
                PdfReader.PdfRect(241.0, 61.0, 381.0, 84.0),
                PdfReader.PdfRect(36.0, 86.0, 98.0, 125.0),
                PdfReader.PdfRect(36.0, 126.0, 98.0, 165.0),
                PdfReader.PdfRect(36.0, 166.0, 98.0, 205.0),
                // Merged 2-row course box for Monday 09:00-11:00
                PdfReader.PdfRect(100.0, 86.0, 240.0, 165.0),
                // 1-row course box for Tuesday 11:00-12:00
                PdfReader.PdfRect(241.0, 166.0, 381.0, 205.0)
            )
        )

        val termWindow = AcademicCalendar.TermWindow(
            startDate = LocalDate.of(2026, 9, 28),
            endDate = LocalDate.of(2027, 1, 8),
            breaks = listOf(LocalDate.of(2026, 12, 24) to LocalDate.of(2027, 1, 6))
        )

        val parser = PdfScheduleParser(today = { LocalDate.of(2026, 11, 5) })
        val events = parser.parseDocument(PdfReader.PdfDocument(listOf(page)), "timetable-che-2026-2027-v2.pdf", termWindow)

        val physics = events.filter { it.title == "Φυσική" }
        assertTrue(physics.isNotEmpty())
        assertEquals("1", physics.first().semester)
        assertEquals(DayOfWeek.MONDAY, physics.first().startTime.dayOfWeek)
        assertEquals(LocalTime.of(9, 0), physics.first().startTime.toLocalTime())
        assertEquals(LocalTime.of(11, 0), physics.first().endTime.toLocalTime())
        assertEquals("Μεγ. Αμφιθέατρο", physics.first().location)
        assertEquals(EventType.LECTURE, physics.first().type)
        assertEquals(EventFeed.TIMETABLE, physics.first().feed)

        // Official chronodiagramma start date (28 Sep 2026) and Christmas break respected
        val physicsDates = physics.map { it.startTime.toLocalDate() }
        assertEquals(LocalDate.of(2026, 9, 28), physicsDates.min())
        assertFalse(LocalDate.of(2026, 12, 28) in physicsDates)

        val lab = events.first { it.title.startsWith("Ηλεκτρονική") }
        assertEquals(DayOfWeek.TUESDAY, lab.startTime.dayOfWeek)
        assertEquals(LocalTime.of(11, 0), lab.startTime.toLocalTime())
        assertEquals(LocalTime.of(12, 0), lab.endTime.toLocalTime())
        assertEquals(EventType.LAB, lab.type)
    }

    @Test
    fun parseBytes_readsMinimalValidPdfEndToEnd() {
        val pdfBytes = minimalPdf(
            contentStream = """
                0.12 0.23 0.37 rg
                36 510 62 24 re f
                100 510 140 24 re f
                242 510 140 24 re f
                0.95 0.96 0.98 rg
                36 470 62 38 re f
                0.91 0.94 0.97 rg
                100 470 140 38 re f
                0 0 0 rg
                BT /F1 12 Tf 1 0 0 1 120 555 Tm (Spring 2026-2027) Tj ET
                BT /F1 12 Tf 1 0 0 1 120 538 Tm (2o EXAHMNO) Tj ET
                BT /F1 10 Tf 1 0 0 1 120 518 Tm (Monday) Tj ET
                BT /F1 10 Tf 1 0 0 1 260 518 Tm (Tuesday) Tj ET
                BT /F1 10 Tf 1 0 0 1 42 486 Tm (09:00-11:00) Tj ET
                BT /F1 10 Tf 1 0 0 1 112 492 Tm (Algorithms Lab) Tj ET
                BT /F1 10 Tf 1 0 0 1 112 478 Tm (Room B1) Tj ET
            """.trimIndent()
        )

        val doc = PdfReader.read(pdfBytes)
        assertNotNull(doc)
        assertEquals(1, doc!!.pages.size)

        val result = ScheduleDocumentParser(
            pdfTimetableParser = PdfScheduleParser(today = { LocalDate.of(2027, 3, 1) })
        ).parse(pdfBytes, "timetable-ee-2026-2027.pdf")

        assertTrue(result is ScheduleDocumentParser.Result.Parsed)
        result as ScheduleDocumentParser.Result.Parsed
        assertEquals(EventFeed.TIMETABLE, result.feed)
        assertTrue(result.events.isNotEmpty())
        val first = result.events.first()
        assertEquals("Algorithms Lab", first.title)
        assertEquals("Room B1", first.location)
        assertEquals(EventType.LAB, first.type)
        assertEquals(LocalTime.of(9, 0), first.startTime.toLocalTime())
        assertEquals(LocalTime.of(11, 0), first.endTime.toLocalTime())
    }

    private fun textItem(text: String, x: Double, y: Double, size: Double = 10.0) =
        PdfReader.TextItem(text = text, x = x, y = y, fontSize = size, xEnd = x + text.length * size * 0.5)

    private fun minimalPdf(contentStream: String): ByteArray {
        val streamBytes = contentStream.toByteArray(Charsets.ISO_8859_1)
        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 600 600] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
            "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
            "5 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n$contentStream\nendstream\nendobj\n"
        )
        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        for (obj in objects) {
            offsets += sb.length
            sb.append(obj)
        }
        val xrefOffset = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(String.format("%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }
}
