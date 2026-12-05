package org.kastoriadev.unicalendar.data.parser

import org.kastoriadev.unicalendar.data.parser.PdfReader.PdfDocument
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.EventFeed
import org.kastoriadev.unicalendar.domain.model.EventType
import org.w3c.dom.Document
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Parses the department's semester schedule (Χρονοδιάγραμμα χειμερινού/εαρινού εξαμήνου) from
 * either a PDF or a DOCX file. Works for both winter and spring semesters across any academic year.
 *
 * Extracts:
 *  - [Result.termWindow]: exact semester lecture start/end dates and holiday breaks so weekly
 *    course timetables align with the official academic calendar.
 *  - [Result.events]: key semester milestones and deadlines (course registrations, exam period,
 *    graduation/internship/library deadlines, graduation ceremony).
 */
class SemesterScheduleParser {

    data class Result(
        val termWindow: AcademicCalendar.TermWindow?,
        val events: List<CalendarEvent>
    )

    private data class Entry(
        val label: String,
        val dates: List<LocalDate>
    )

    internal fun parsePdf(document: PdfDocument, sourceUrl: String?): Result {
        val rawLines = document.pages.flatMap { page -> page.lines(yTolerance = 4.5) }
        val entries = extractEntriesFromPdfLines(rawLines)
        return buildResult(entries, sourceUrl)
    }

    internal fun parseDocx(document: Document, sourceUrl: String?): Result {
        val lines = mutableListOf<String>()
        for (block in DocxReader.bodyBlocks(document)) {
            if (DocxReader.isParagraph(block)) {
                lines += DocxReader.paragraphLines(block)
            } else {
                for (row in DocxReader.tableRows(block)) {
                    val text = DocxReader.rowCells(row).joinToString("  ") { it.text }.trim()
                    if (text.isNotEmpty()) lines += text
                }
            }
        }
        return parseLines(lines, sourceUrl)
    }

    fun parseLines(lines: List<String>, sourceUrl: String?): Result {
        val entries = mutableListOf<Entry>()
        var pendingLabel = StringBuilder()

        for (raw in lines) {
            val line = raw.collapseWhitespace()
            if (line.isEmpty() || PAGE_FOOTER.matches(line)) continue
            val dates = extractDates(line)
            val labelPart = stripDates(line)

            if (dates.isNotEmpty()) {
                val fullLabel = if (labelPart.isNotEmpty()) {
                    labelPart
                } else {
                    pendingLabel.toString().collapseWhitespace()
                }
                pendingLabel.setLength(0)
                if (fullLabel.isNotEmpty()) {
                    entries += Entry(fullLabel, dates)
                }
            } else if (labelPart.length >= 3 && !isSectionBanner(labelPart)) {
                if (pendingLabel.isNotEmpty()) pendingLabel.append(' ')
                pendingLabel.append(labelPart)
            } else {
                pendingLabel.setLength(0)
            }
        }
        return buildResult(entries, sourceUrl)
    }

    /**
     * Handles both single-line rows ("ΔΙΑΡΚΕΙΑ ΕΞΑΜΗΝΟΥ  28/9/2026  8/1/2027") and wrapped 2-line
     * PDF table rows where the date sits vertically centered between the first and second text lines.
     */
    private fun extractEntriesFromPdfLines(lines: List<PdfReader.PdfLine>): List<Entry> {
        val entries = mutableListOf<Entry>()
        var i = 0
        while (i < lines.size) {
            val current = lines[i]
            val text = current.text.collapseWhitespace()
            if (text.isEmpty() || PAGE_FOOTER.matches(text)) {
                i++
                continue
            }

            val dates = extractDates(text)
            val labelPart = stripDates(text)

            if (dates.isNotEmpty() && labelPart.isNotEmpty()) {
                entries += Entry(labelPart, dates)
                i++
            } else if (dates.isNotEmpty() && labelPart.isEmpty()) {
                // Vertically centered date between a wrapped label line above and a continuation line below.
                val parts = mutableListOf<String>()
                if (i > 0) {
                    val prev = lines[i - 1]
                    val prevText = prev.text.collapseWhitespace()
                    if (extractDates(prevText).isEmpty() && !isSectionBanner(prevText) && (current.y - prev.y) <= 18.0) {
                        parts += prevText
                    }
                }
                if (i + 1 < lines.size) {
                    val next = lines[i + 1]
                    val nextText = next.text.collapseWhitespace()
                    if (extractDates(nextText).isEmpty() && !isSectionBanner(nextText) && (next.y - current.y) <= 18.0) {
                        parts += nextText
                        i++ // consume continuation line
                    }
                }
                val label = parts.joinToString(" ").collapseWhitespace()
                if (label.isNotEmpty()) {
                    entries += Entry(label, dates)
                }
                i++
            } else {
                i++
            }
        }
        return entries
    }

    private fun buildResult(entries: List<Entry>, sourceUrl: String?): Result {
        var semesterRange: Pair<LocalDate, LocalDate>? = null
        var examRange: Pair<LocalDate, LocalDate>? = null
        val breaks = mutableListOf<Pair<LocalDate, LocalDate>>()
        val events = mutableListOf<CalendarEvent>()

        for (entry in entries) {
            val folded = GreekText.fold(entry.label)
            val start = entry.dates.first()
            val end = entry.dates.last()

            if (entry.dates.size >= 2 && isSemesterDuration(folded) && !end.isBefore(start)) {
                semesterRange = start to end
            } else if (entry.dates.size >= 2 && isHolidayBreak(folded) && !end.isBefore(start)) {
                breaks += start to end
            } else if (entry.dates.size >= 2 && isExamPeriod(folded) && !end.isBefore(start)) {
                examRange = start to end
            }

            val cleanTitle = formatTitle(entry.label)
            if (cleanTitle.isBlank()) continue

            val type = classifyEventType(folded)
            val eventDate = when {
                // For registration/declaration windows, place the deadline on the closing date
                // while noting the full window in the description.
                type == EventType.DEADLINE && entry.dates.size >= 2 -> end
                else -> start
            }
            val description = if (entry.dates.size >= 2 && end != start) {
                "${start.format(DISPLAY_DATE)} – ${end.format(DISPLAY_DATE)}"
            } else {
                ""
            }

            events += CalendarEvent(
                title = cleanTitle,
                description = description,
                location = "",
                semester = "",
                startTime = eventDate.atTime(LocalTime.of(9, 0)),
                endTime = eventDate.atTime(LocalTime.of(10, 0)),
                type = type,
                sourceUrl = sourceUrl,
                isSynced = true,
                feed = EventFeed.ACADEMIC
            )

            // Also mark the closing date for semester duration and exam period spans.
            if (entry.dates.size >= 2 && end != start && (isSemesterDuration(folded) || isExamPeriod(folded))) {
                events += CalendarEvent(
                    title = "$cleanTitle (Λήξη)",
                    description = description,
                    location = "",
                    semester = "",
                    startTime = end.atTime(LocalTime.of(9, 0)),
                    endTime = end.atTime(LocalTime.of(10, 0)),
                    type = if (isExamPeriod(folded)) EventType.EXAM else EventType.GENERAL,
                    sourceUrl = sourceUrl,
                    isSynced = true,
                    feed = EventFeed.ACADEMIC
                )
            }
        }

        val termWindow = semesterRange?.let { (from, to) ->
            AcademicCalendar.TermWindow(
                startDate = from,
                endDate = to,
                breaks = breaks,
                examPeriod = examRange
            )
        }
        return Result(
            termWindow = termWindow,
            events = events.distinctBy { listOf(it.title, it.startTime) }
        )
    }

    private fun isSemesterDuration(folded: String): Boolean =
        (folded.contains("ΔΙΑΡΚΕΙΑ") && (folded.contains("ΕΞΑΜΗΝ") || folded.contains("ΜΑΘΗΜΑΤ") || folded.contains("ΔΙΔΑΣΚΑΛ"))) ||
            folded.contains("SEMESTER DURATION") ||
            folded.contains("LECTURE PERIOD")

    private fun isHolidayBreak(folded: String): Boolean =
        folded.contains("ΔΙΑΚΟΠ") || folded.contains("CHRISTMAS") || folded.contains("EASTER") || folded.contains("HOLIDAY")

    private fun isExamPeriod(folded: String): Boolean =
        (folded.contains("ΕΞΕΤΑΣ") || folded.contains("EXAM")) &&
            !folded.contains("ΚΑΤΑΛΗΚΤΙΚ") &&
            !folded.contains("ΔΗΛΩΣ")

    private fun classifyEventType(folded: String): EventType = when {
        folded.contains("ΚΑΤΑΛΗΚΤΙΚ") || folded.contains("ΔΗΛΩΣ") || folded.contains("ΕΓΓΡΑΦ") ||
            folded.contains("DEADLINE") || folded.contains("REGISTRATION") -> EventType.DEADLINE
        folded.contains("ΕΞΕΤΑΣ") || folded.contains("EXAM") -> EventType.EXAM
        else -> EventType.GENERAL
    }

    private fun isSectionBanner(text: String): Boolean {
        val folded = GreekText.fold(text).trim()
        return folded == "ΟΡΚΩΜΟΣΙΑ" || folded == "GRADUATION" || folded.startsWith("ΣΕΛΙΔΑ ")
    }

    /** Turns ALL-CAPS Greek administrative headings into readable sentence case while preserving acronyms. */
    private fun formatTitle(raw: String): String {
        val cleaned = raw
            .replace(Regex("\\s*[-–—]\\s*"), " – ")
            .collapseWhitespace()
            .trim(' ', '-', '–', '—', ':', ',', ';')
        if (cleaned.isEmpty()) return ""
        val letters = cleaned.filter { it.isLetter() }
        val isAllCaps = letters.isNotEmpty() && letters.all { it.isUpperCase() }
        if (!isAllCaps) return cleaned

        val locale = Locale("el", "GR")
        val lower = cleaned.lowercase(locale)
            .replaceFirstChar { it.titlecase(locale) }
        return ACRONYM_FIXES.fold(lower) { acc, (regex, replacement) ->
            regex.replace(acc, replacement)
        }
    }

    private fun extractDates(text: String): List<LocalDate> =
        DATE_TOKEN.findAll(text).mapNotNull { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val month = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            val rawYear = match.groupValues[3]
            val year = rawYear.toIntOrNull()?.let { if (rawYear.length == 2) 2000 + it else it }
                ?: return@mapNotNull null
            try {
                LocalDate.of(year, month, day)
            } catch (_: Exception) {
                null
            }
        }.toList()

    private fun stripDates(text: String): String =
        DATE_TOKEN.replace(text, " ").collapseWhitespace()

    private companion object {
        val DATE_TOKEN = Regex("(?<!\\d)(\\d{1,2})\\s*[./-]\\s*(\\d{1,2})\\s*[./-]\\s*(\\d{4}|\\d{2})(?!\\d)")
        val PAGE_FOOTER = Regex("^Σελίδα\\s*\\d+\\s*από\\s*\\d+$", RegexOption.IGNORE_CASE)
        val DISPLAY_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        val ACRONYM_FIXES = listOf(
            Regex("\\bpdf\\b", RegexOption.IGNORE_CASE) to "PDF",
            Regex("\\bword\\b", RegexOption.IGNORE_CASE) to "Word",
            Regex("\\bπδε\\b", RegexOption.IGNORE_CASE) to "ΠΔΕ",
            Regex("\\bπ\\.δ\\.μ\\.?", RegexOption.IGNORE_CASE) to "ΠΔΜ"
        )
    }
}
