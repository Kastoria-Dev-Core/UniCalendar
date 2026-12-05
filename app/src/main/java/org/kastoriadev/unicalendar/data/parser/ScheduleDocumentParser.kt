package org.kastoriadev.unicalendar.data.parser

import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.EventFeed
import java.io.ByteArrayInputStream

/**
 * Detects what a downloaded or picked file is (by content, not by name) and parses it:
 * a .pdf or .docx timetable, exam schedule, or semester chronodiagramma, an .ics calendar,
 * or an HTML timetable page.
 */
class ScheduleDocumentParser(
    private val timetableParser: DocxScheduleParser = DocxScheduleParser(),
    private val pdfTimetableParser: PdfScheduleParser = PdfScheduleParser(),
    private val examParser: DocxExamScheduleParser = DocxExamScheduleParser(),
    private val semesterScheduleParser: SemesterScheduleParser = SemesterScheduleParser(),
    private val icsParser: IcsScheduleParser = IcsScheduleParser(),
    private val htmlParser: HtmlScheduleParser = HtmlScheduleParser()
) {

    sealed interface Result {
        /** The file was understood as [feed]; [events] may be empty if nothing was recognised. */
        data class Parsed(val feed: EventFeed, val events: List<CalendarEvent>) : Result

        /** Legacy .doc, spreadsheets, images and other formats that cannot be imported. */
        data object UnsupportedFormat : Result
    }

    /**
     * @param expected the kind of document the caller asked for. University sync passes the
     *   feed it requested so an exam schedule is never read as a weekly timetable; local imports
     *   pass null and the content decides.
     * @param termWindow optional official semester lecture dates from the department's
     *   chronodiagramma (applies to both winter and spring timetables).
     */
    internal fun parseWithTermWindow(
        bytes: ByteArray,
        sourceName: String?,
        expected: EventFeed?,
        termWindow: AcademicCalendar.TermWindow?
    ): Result {
        if (DocxReader.isZip(bytes)) {
            // Spreadsheets and ODF files are ZIP archives too, but have no word/document.xml.
            val document = DocxReader.readDocument(ByteArrayInputStream(bytes)) ?: return Result.UnsupportedFormat
            return when (expected) {
                EventFeed.TIMETABLE -> Result.Parsed(
                    EventFeed.TIMETABLE,
                    timetableParser.parseDocument(document, sourceName, termWindow)
                )
                EventFeed.EXAMS -> Result.Parsed(
                    EventFeed.EXAMS,
                    examParser.parseDocument(document, sourceName)
                )
                EventFeed.ACADEMIC -> Result.Parsed(
                    EventFeed.ACADEMIC,
                    semesterScheduleParser.parseDocx(document, sourceName).events
                )
                else -> {
                    val lessons = timetableParser.parseDocument(document, sourceName, termWindow)
                    if (lessons.isNotEmpty()) {
                        Result.Parsed(EventFeed.TIMETABLE, lessons)
                    } else {
                        val exams = examParser.parseDocument(document, sourceName)
                        if (exams.isNotEmpty()) {
                            Result.Parsed(EventFeed.EXAMS, exams)
                        } else {
                            Result.Parsed(EventFeed.ACADEMIC, semesterScheduleParser.parseDocx(document, sourceName).events)
                        }
                    }
                }
            }
        }

        if (PdfReader.isPdf(bytes)) {
            val document = PdfReader.read(bytes) ?: return Result.UnsupportedFormat
            return when (expected) {
                EventFeed.TIMETABLE -> Result.Parsed(
                    EventFeed.TIMETABLE,
                    pdfTimetableParser.parseDocument(document, sourceName, termWindow)
                )
                EventFeed.EXAMS -> Result.Parsed(
                    EventFeed.EXAMS,
                    examParser.parseLines(document.pages.flatMap { it.lines().map { l -> l.text } }, sourceName)
                )
                EventFeed.ACADEMIC -> Result.Parsed(
                    EventFeed.ACADEMIC,
                    semesterScheduleParser.parsePdf(document, sourceName).events
                )
                else -> {
                    val lessons = pdfTimetableParser.parseDocument(document, sourceName, termWindow)
                    if (lessons.isNotEmpty()) {
                        Result.Parsed(EventFeed.TIMETABLE, lessons)
                    } else {
                        val pdfLines = document.pages.flatMap { it.lines().map { l -> l.text } }
                        val exams = examParser.parseLines(pdfLines, sourceName)
                        if (exams.isNotEmpty()) {
                            Result.Parsed(EventFeed.EXAMS, exams)
                        } else {
                            Result.Parsed(EventFeed.ACADEMIC, semesterScheduleParser.parsePdf(document, sourceName).events)
                        }
                    }
                }
            }
        }

        val text = decodeText(bytes) ?: return Result.UnsupportedFormat
        val head = text.trimStart().take(512)
        return when {
            head.startsWith("BEGIN:VCALENDAR", ignoreCase = true) ->
                Result.Parsed(EventFeed.CALENDAR, icsParser.parse(text, sourceName))
            HTML_MARKERS.any { head.contains(it, ignoreCase = true) } ->
                Result.Parsed(EventFeed.CALENDAR, htmlParser.parse(text, sourceName))
            else -> Result.UnsupportedFormat
        }
    }

    /** Parses a downloaded or picked file, inferring the feed when [expected] is null. */
    fun parse(bytes: ByteArray, sourceName: String?, expected: EventFeed? = null): Result =
        parseWithTermWindow(bytes, sourceName, expected, termWindow = null)

    /** Parses a semester schedule (chronodiagramma) in PDF or DOCX form, returning its term window and events. */
    internal fun parseSemesterSchedule(bytes: ByteArray, sourceName: String?): SemesterScheduleParser.Result? = when {
        PdfReader.isPdf(bytes) -> PdfReader.read(bytes)?.let { semesterScheduleParser.parsePdf(it, sourceName) }
        DocxReader.isZip(bytes) -> DocxReader.readDocument(ByteArrayInputStream(bytes))?.let {
            semesterScheduleParser.parseDocx(it, sourceName)
        }
        else -> null
    }

    /** UTF-8 text without a BOM, or null for binary content (legacy .doc, images...). */
    private fun decodeText(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        val sample = bytes.take(1024)
        if (sample.any { it == 0.toByte() }) return null
        return String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
    }

    private companion object {
        val HTML_MARKERS = listOf("<!doctype html", "<html", "<table", "<body")
    }
}
