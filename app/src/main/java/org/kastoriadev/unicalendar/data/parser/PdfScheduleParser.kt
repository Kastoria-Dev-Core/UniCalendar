package org.kastoriadev.unicalendar.data.parser

import org.kastoriadev.unicalendar.data.parser.PdfReader.PdfDocument
import org.kastoriadev.unicalendar.data.parser.PdfReader.PdfPage
import org.kastoriadev.unicalendar.data.parser.PdfReader.PdfRect
import org.kastoriadev.unicalendar.data.parser.PdfReader.TextItem
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.EventFeed
import java.io.InputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Parses university weekly course timetable PDFs (both winter and spring semesters, all semesters
 * 1-8 and ΠΔΕ) into dated lessons.
 *
 * Uses exact PDF table-cell rectangles when present (so 2-hour and 3-hour merged lecture blocks
 * resolve to their exact start/end times), and falls back to coordinate-based column/row matching
 * for unshaded PDFs.
 */
class PdfScheduleParser(
    private val today: () -> LocalDate = { LocalDate.now() },
    private val weeksPerTerm: Int = DocxScheduleParser.TERM_WEEKS,
    private val docxHelper: DocxScheduleParser = DocxScheduleParser(today, weeksPerTerm)
) : ScheduleParser {

    override fun parse(content: String, sourceUrl: String?): List<CalendarEvent> =
        parseBytes(content.toByteArray(Charsets.ISO_8859_1), sourceUrl)

    override fun parseStream(stream: InputStream, sourceUrl: String?): List<CalendarEvent> =
        parseBytes(stream.readBytes(), sourceUrl)

    fun parseBytes(
        bytes: ByteArray,
        sourceUrl: String?,
        termWindow: AcademicCalendar.TermWindow? = null
    ): List<CalendarEvent> {
        val document = PdfReader.read(bytes) ?: return emptyList()
        return parseDocument(document, sourceUrl, termWindow)
    }

    internal fun parseDocument(
        document: PdfDocument,
        sourceUrl: String?,
        termWindow: AcademicCalendar.TermWindow? = null
    ): List<CalendarEvent> {
        val events = mutableListOf<CalendarEvent>()
        var currentSemester = ""
        var inheritedTermStart: LocalDate? = null

        for (page in document.pages) {
            val pageLines = page.lines()
            if (pageLines.isEmpty()) continue

            val headerLine = pageLines.firstOrNull { line ->
                distinctDaysInLine(line.items).size >= 2
            } ?: continue

            val aboveHeader = pageLines.filter { it.y < headerLine.y - 2.0 }
            val headingText = aboveHeader.joinToString(" ") { it.text }
            val pageTermStart = AcademicCalendar.termStart(headingText, sourceUrl, today())
            val termStart = if (headingText.isNotBlank()) {
                inheritedTermStart = pageTermStart
                pageTermStart
            } else {
                inheritedTermStart ?: pageTermStart
            }

            // Detect semester from lines above the table (most specific / lowest heading wins).
            val pageSemester = aboveHeader.asReversed()
                .firstNotNullOfOrNull { docxHelper.detectSemester(it.text) }
                ?: currentSemester
            if (pageSemester.isNotEmpty()) currentSemester = pageSemester

            val dayColumns = buildDayColumns(headerLine.items, page.rects, page.width)
            if (dayColumns.size < 2) continue

            val gridTopY = headerLine.y + 4.0
            val dayColumnStartX = dayColumns.minOf { it.x0 }
            val timeRows = buildTimeRows(page.textItems, page.rects, gridTopY, dayColumnStartX)
            if (timeRows.isEmpty()) continue

            val pageEvents = parseGridByRects(
                page = page,
                dayColumns = dayColumns,
                timeRows = timeRows,
                semester = pageSemester,
                sourceUrl = sourceUrl,
                termStart = termStart,
                termWindow = termWindow
            ).ifEmpty {
                parseGridByTextCoordinates(
                    page = page,
                    dayColumns = dayColumns,
                    timeRows = timeRows,
                    semester = pageSemester,
                    sourceUrl = sourceUrl,
                    termStart = termStart,
                    termWindow = termWindow
                )
            }
            events += pageEvents
        }

        return events.distinctBy { listOf(it.title, it.startTime, it.endTime, it.semester, it.location) }
    }

    private data class DayColumn(val day: DayOfWeek, val x0: Double, val x1: Double)
    private data class TimeRow(val start: LocalTime, val end: LocalTime, val y0: Double, val y1: Double)

    private fun distinctDaysInLine(items: List<TextItem>): List<Pair<DayOfWeek, TextItem>> {
        val found = mutableListOf<Pair<DayOfWeek, TextItem>>()
        for (item in items) {
            val text = item.text.trim()
            if (text.length > 24 || DATE_PATTERN.containsMatchIn(text)) continue
            val day = GreekText.dayOfWeek(text) ?: continue
            if (found.none { it.first == day }) {
                found += day to item
            }
        }
        return found.sortedBy { it.second.x }
    }

    private fun buildDayColumns(
        headerItems: List<TextItem>,
        rects: List<PdfRect>,
        pageWidth: Double
    ): List<DayColumn> {
        val days = distinctDaysInLine(headerItems)
        if (days.size < 2) return emptyList()

        // Prefer exact header cell rectangles when drawn in the PDF.
        val fromRects = days.mapNotNull { (day, item) ->
            val matching = rects
                .filter { r ->
                    item.x >= r.x0 - 4.0 && item.x <= r.x1 + 4.0 &&
                        item.y >= r.y0 - 6.0 && item.y <= r.y1 + 6.0 &&
                        r.width < pageWidth * 0.5 && r.height < 60.0
                }
                .maxByOrNull { it.width * it.height }
            matching?.let { DayColumn(day, it.x0, it.x1) }
        }
        if (fromRects.size == days.size) return fromRects.sortedBy { it.x0 }

        // Fallback: split horizontal space at midpoints between day header text centers.
        val centers = days.map { (day, item) -> day to ((item.x + item.xEnd) / 2.0) }
        val avgGap = if (centers.size >= 2) {
            (centers.last().second - centers.first().second) / (centers.size - 1)
        } else {
            120.0
        }
        return centers.mapIndexed { idx, (day, center) ->
            val x0 = if (idx == 0) max(0.0, center - avgGap / 2.0) else (centers[idx - 1].second + center) / 2.0
            val x1 = if (idx == centers.lastIndex) min(pageWidth, center + avgGap / 2.0) else (center + centers[idx + 1].second) / 2.0
            DayColumn(day, x0, x1)
        }
    }

    private fun buildTimeRows(
        items: List<TextItem>,
        rects: List<PdfRect>,
        gridTopY: Double,
        dayColumnStartX: Double
    ): List<TimeRow> {
        // Time labels live in the leftmost column before Monday.
        val timeItems = items.filter { it.y > gridTopY && it.x < dayColumnStartX + 12.0 }
        val lines = PdfReader.groupItemsIntoLines(timeItems, yTolerance = 4.5)
        val rawSlots = lines.mapNotNull { line ->
            val range = DocxScheduleParser.extractTimeRange(line.text) ?: return@mapNotNull null
            Triple(range.first, range.second, line)
        }.sortedBy { it.third.y }
        if (rawSlots.isEmpty()) return emptyList()

        val medianStep = if (rawSlots.size >= 2) {
            val diffs = rawSlots.zipWithNext { a, b -> b.third.y - a.third.y }.sorted()
            diffs[diffs.size / 2].coerceAtLeast(18.0)
        } else {
            38.0
        }

        return rawSlots.mapIndexed { idx, (start, end, line) ->
            val matchedRect = rects
                .filter { r ->
                    r.x1 <= dayColumnStartX + 10.0 &&
                        line.y >= r.y0 - 4.0 && line.y <= r.y1 + 4.0 &&
                        r.height in 15.0..(medianStep * 1.6)
                }
                .maxByOrNull { it.width * it.height }

            if (matchedRect != null) {
                TimeRow(start, end, matchedRect.y0, matchedRect.y1)
            } else {
                val y0 = if (idx == 0) line.y - medianStep / 2.0 else (rawSlots[idx - 1].third.y + line.y) / 2.0
                val y1 = if (idx == rawSlots.lastIndex) line.y + medianStep / 2.0 else (line.y + rawSlots[idx + 1].third.y) / 2.0
                TimeRow(start, end, y0, y1)
            }
        }
    }

    private fun parseGridByRects(
        page: PdfPage,
        dayColumns: List<DayColumn>,
        timeRows: List<TimeRow>,
        semester: String,
        sourceUrl: String?,
        termStart: LocalDate,
        termWindow: AcademicCalendar.TermWindow?
    ): List<CalendarEvent> {
        val gridLeft = dayColumns.minOf { it.x0 } - 4.0
        val gridRight = dayColumns.maxOf { it.x1 } + 4.0
        val gridTop = timeRows.minOf { it.y0 } - 4.0
        val gridBottom = timeRows.maxOf { it.y1 } + 4.0
        val maxColWidth = dayColumns.maxOf { it.x1 - it.x0 } * 1.15

        // Deduplicate rects and discard page-wide or inner nested highlight boxes.
        val uniqueRects = deduplicateRects(
            page.rects.filter { r ->
                r.x0 >= gridLeft && r.x1 <= gridRight &&
                    r.y0 >= gridTop && r.y1 <= gridBottom &&
                    r.width <= maxColWidth && r.width >= 35.0 && r.height >= 16.0
            }
        )
        val outerRects = uniqueRects.filter { candidate ->
            uniqueRects.none { other ->
                other !== candidate &&
                    other.x0 <= candidate.x0 + 2.0 && other.x1 >= candidate.x1 - 2.0 &&
                    other.y0 <= candidate.y0 + 2.0 && other.y1 >= candidate.y1 - 2.0 &&
                    (other.width * other.height) > (candidate.width * candidate.height) * 1.08
            }
        }
        if (outerRects.isEmpty()) return emptyList()

        val events = mutableListOf<CalendarEvent>()
        for (rect in outerRects) {
            val dayCol = dayColumns.firstOrNull { rect.centerX >= it.x0 - 3.0 && rect.centerX <= it.x1 + 3.0 }
                ?: continue
            val overlappedRows = timeRows.filter { row ->
                val overlap = min(rect.y1, row.y1) - max(rect.y0, row.y0)
                overlap >= (row.y1 - row.y0) * 0.35
            }
            if (overlappedRows.isEmpty()) continue

            val insideItems = page.textItems.filter { item ->
                val itemCenterX = (item.x + item.xEnd) / 2.0
                itemCenterX >= rect.x0 - 4.0 && itemCenterX <= rect.x1 + 4.0 &&
                    item.y >= rect.y0 - 2.0 && item.y <= rect.y1 + 4.0
            }
            if (insideItems.isEmpty()) continue

            val cellLines = PdfReader.groupItemsIntoLines(insideItems, yTolerance = 4.0)
                .map { it.text }
                .filter { it.isNotBlank() }
            if (cellLines.isEmpty()) continue

            val start = overlappedRows.first().start
            val end = overlappedRows.last().end
            events += buildLessons(cellLines, dayCol.day, start, end, semester, sourceUrl, termStart, termWindow)
        }
        return events
    }

    private fun parseGridByTextCoordinates(
        page: PdfPage,
        dayColumns: List<DayColumn>,
        timeRows: List<TimeRow>,
        semester: String,
        sourceUrl: String?,
        termStart: LocalDate,
        termWindow: AcademicCalendar.TermWindow?
    ): List<CalendarEvent> {
        val gridTop = timeRows.minOf { it.y0 } - 4.0
        val gridBottom = timeRows.maxOf { it.y1 } + 6.0
        val byCell = LinkedHashMap<Pair<DayOfWeek, Int>, MutableList<TextItem>>()

        for (item in page.textItems) {
            if (item.y < gridTop || item.y > gridBottom) continue
            val centerX = (item.x + item.xEnd) / 2.0
            val dayCol = dayColumns.firstOrNull { centerX >= it.x0 && centerX <= it.x1 } ?: continue
            val rowIdx = timeRows.indexOfFirst { item.y >= it.y0 - 2.0 && item.y <= it.y1 + 2.0 }
            if (rowIdx < 0) continue
            byCell.getOrPut(dayCol.day to rowIdx) { mutableListOf() } += item
        }

        val events = mutableListOf<CalendarEvent>()
        for ((key, items) in byCell) {
            val (day, rowIdx) = key
            val lines = PdfReader.groupItemsIntoLines(items, yTolerance = 4.0)
                .map { it.text }
                .filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val row = timeRows[rowIdx]
            events += buildLessons(lines, day, row.start, row.end, semester, sourceUrl, termStart, termWindow)
        }
        return events
    }

    private fun buildLessons(
        lines: List<String>,
        day: DayOfWeek,
        start: LocalTime,
        end: LocalTime,
        semester: String,
        sourceUrl: String?,
        termStart: LocalDate,
        termWindow: AcademicCalendar.TermWindow?
    ): List<CalendarEvent> {
        if (!end.isAfter(start)) return emptyList()
        val (title, instructor, location) = docxHelper.parseCellContent(lines)
        if (title.isBlank()) return emptyList()
        val description = if (instructor.isNotBlank()) "${DocxScheduleParser.INSTRUCTOR_LABEL} $instructor" else ""
        val type = DocxScheduleParser.inferLessonType(title, location)
        return AcademicCalendar.weeklyDates(day, termStart, weeksPerTerm, termWindow).map { date ->
            CalendarEvent(
                title = title,
                description = description,
                location = location,
                semester = semester,
                startTime = date.atTime(start),
                endTime = date.atTime(end),
                type = type,
                sourceUrl = sourceUrl,
                isSynced = true,
                feed = EventFeed.TIMETABLE
            )
        }
    }

    private fun deduplicateRects(rects: List<PdfRect>): List<PdfRect> {
        val seen = HashSet<String>()
        val result = mutableListOf<PdfRect>()
        for (r in rects) {
            val key = "${(r.x0 / 2.0).roundToInt()},${(r.y0 / 2.0).roundToInt()},${(r.x1 / 2.0).roundToInt()},${(r.y1 / 2.0).roundToInt()}"
            if (seen.add(key)) result += r
        }
        return result
    }

    private companion object {
        val DATE_PATTERN = Regex("\\d{1,2}\\s*[./-]\\s*\\d{1,2}\\s*[./-]\\s*\\d{2,4}")
    }
}
