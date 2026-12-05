package org.kastoriadev.unicalendar.data.sync

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.kastoriadev.unicalendar.data.parser.GreekText
import org.kastoriadev.unicalendar.data.parser.collapseWhitespace
import org.kastoriadev.unicalendar.domain.model.SyncError
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder

/** A sync step failed for a reason the UI can explain. */
class SyncException(val error: SyncError, cause: Throwable? = null) : Exception(error.toString(), cause)

/**
 * Finds and downloads the current course timetable, exam timetable, and semester schedule
 * (chronodiagramma) published by the UOWM Department of Informatics.
 *
 * Reads the department's current studies page (`https://cs.uowm.gr/en/studies/`, with Greek
 * fallback `https://cs.uowm.gr/el/studies/`) under the "The current semester" section, supporting
 * both PDF and DOCX documents for winter and spring semesters alike. If a legacy [watcherBaseUrl]
 * is configured, it is queried first with `dryRun=1`.
 */
class UniversityScheduleLocator(
    private val client: OkHttpClient,
    private val watcherBaseUrl: String? = null,
    private val departmentPageUrl: (Schedule) -> String = { it.pageUrl }
) {

    enum class Schedule(internal val watcherEndpoint: String?, internal val pageUrl: String) {
        TIMETABLE("api/check-timetable", STUDIES_EN_URL),
        EXAMS("api/check-exams", STUDIES_EN_URL),
        SEMESTER_SCHEDULE(null, STUDIES_EN_URL)
    }

    data class RemoteDocument(val url: String, val label: String)

    /** @throws SyncException when the current document cannot be determined. */
    fun locate(schedule: Schedule): RemoteDocument = locate(schedule, pageCache = null)

    /** Locates [schedule], optionally reusing HTML already fetched into [pageCache] during this sync. */
    internal fun locate(
        schedule: Schedule,
        pageCache: MutableMap<String, String>?
    ): RemoteDocument {
        val watcher = watcherBaseUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (watcher != null && schedule.watcherEndpoint != null) {
            val fromWatcher = try {
                queryWatcher(watcher, schedule.watcherEndpoint)
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            }
            if (fromWatcher != null) return fromWatcher
        }

        val primaryUrl = departmentPageUrl(schedule)
        val html = fetchPageCached(primaryUrl, pageCache)
        selectDocument(schedule, html, primaryUrl)?.let { return it }

        // If the English studies page moved or lacked the link, try the Greek counterpart once.
        if (primaryUrl == STUDIES_EN_URL) {
            val greekHtml = try {
                fetchPageCached(STUDIES_EL_URL, pageCache)
            } catch (_: SyncException) {
                null
            }
            if (greekHtml != null) {
                selectDocument(schedule, greekHtml, STUDIES_EL_URL)?.let { return it }
            }
        }

        throw SyncException(SyncError.NoDocumentFound)
    }

    /** @throws SyncException on network errors, HTTP errors or oversized files. */
    fun download(url: String): ByteArray = fetch(url, MAX_DOCUMENT_BYTES)

    private fun fetchPageCached(url: String, pageCache: MutableMap<String, String>?): String {
        if (pageCache != null) {
            synchronized(pageCache) { pageCache[url] }?.let { return it }
        }
        val html = String(fetch(url, MAX_PAGE_BYTES), Charsets.UTF_8)
        if (pageCache != null) {
            synchronized(pageCache) { pageCache[url] = html }
        }
        return html
    }

    private fun queryWatcher(baseUrl: String, endpoint: String): RemoteDocument? {
        // dryRun=1 is essential: without it the watcher would post to Discord and mark the
        // document as seen. It only reports which document is current.
        val url = "${baseUrl.trimEnd('/')}/$endpoint?dryRun=1"
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseWatcherResponse(body)
        }
    }

    private fun fetch(url: String, maxBytes: Long): ByteArray {
        val request = try {
            Request.Builder().url(url).build()
        } catch (e: IllegalArgumentException) {
            throw SyncException(SyncError.NoDocumentFound, e)
        }
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw SyncException(SyncError.Http(response.code))
                val body = response.body ?: throw SyncException(SyncError.NothingRecognized)
                return body.byteStream().use { readBounded(it, maxBytes) }
            }
        } catch (e: SyncException) {
            throw e
        } catch (e: IOException) {
            throw SyncException(SyncError.Network, e)
        }
    }

    internal companion object {
        const val STUDIES_EN_URL = "https://cs.uowm.gr/en/studies/"
        const val STUDIES_EL_URL = "https://cs.uowm.gr/el/studies/"
        const val WATCHER_BASE_URL = "https://uowm-exam-watcher.vercel.app"

        private const val MAX_PAGE_BYTES = 4L * 1024 * 1024
        private const val MAX_DOCUMENT_BYTES = 20L * 1024 * 1024

        private val TIMETABLE_DOCUMENT = Regex("\\.(pdf|docx?|xlsx?|odt|ods)(\\?|#|$)", RegexOption.IGNORE_CASE)
        private val EXAM_DOCUMENT = Regex("\\.(docx|doc|pdf)(\\?|#|$)", RegexOption.IGNORE_CASE)
        private val UPLOAD_STAMP = Regex("/(?:uploads|docs/cs)/(\\d{4})(?:/(\\d{2}))?/")

        /** Reads `current` (or `lastSeen`) from a watcher's JSON answer. */
        fun parseWatcherResponse(json: String): RemoteDocument? {
            val root = JSONObject(json)
            if (!root.optBoolean("ok", false)) return null
            val current = root.optJSONObject("current")
            val url = current?.stringOrNull("url") ?: root.stringOrNull("lastSeen") ?: return null
            if (!url.startsWith("https://") && !url.startsWith("http://")) return null
            return RemoteDocument(url, current?.stringOrNull("label") ?: fileNameOf(url))
        }

        /**
         * Picks the current document from the department's studies page (new cs.uowm.gr layout)
         * or falls back to legacy WordPress `.entry-content` pages. Supports both PDF and DOCX
         * documents across both winter and spring semesters.
         */
        fun selectDocument(schedule: Schedule, html: String, pageUrl: String): RemoteDocument? {
            val page = Jsoup.parse(html, pageUrl)

            // 1. New cs.uowm.gr studies page layout: #undergraduate -> "The current semester" -> a.doc-item
            val newSiteMatch = selectFromStudiesPage(schedule, page)
            if (newSiteMatch != null) return newSiteMatch

            // 2. Legacy WordPress page layout (.entry-content)
            if (schedule == Schedule.SEMESTER_SCHEDULE) return null
            val scope = page.selectFirst(".entry-content, article .entry-content, article") ?: page.body()
            val pattern = if (schedule == Schedule.TIMETABLE) TIMETABLE_DOCUMENT else EXAM_DOCUMENT

            data class Candidate(val url: String, val label: String, val stamp: Int, val order: Int)

            val candidates = scope.select("a[href]").mapIndexedNotNull { order, anchor ->
                val url = anchor.absUrl("href").takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                if (!pattern.containsMatchIn(url)) return@mapIndexedNotNull null
                val stamp = uploadStamp(url)
                Candidate(url, anchor.text().collapseWhitespace().ifEmpty { fileNameOf(url) }, stamp, order)
            }

            val chosen = when (schedule) {
                Schedule.TIMETABLE -> candidates.sortedWith(compareByDescending<Candidate> { it.stamp }.thenBy { it.order })
                Schedule.EXAMS -> candidates
                Schedule.SEMESTER_SCHEDULE -> emptyList()
            }.firstOrNull() ?: return null
            return RemoteDocument(chosen.url, chosen.label)
        }

        private fun selectFromStudiesPage(schedule: Schedule, page: org.jsoup.nodes.Document): RemoteDocument? {
            val undergraduate = page.selectFirst("section#undergraduate, #undergraduate") ?: page.body()
            val allDocItems = undergraduate.select("a.doc-item[href]")
            if (allDocItems.isEmpty()) return null

            // Narrow to "The current semester" / "Το εξάμηνο σε εξέλιξη" subsection when present.
            val currentSemesterContainer = findCurrentSemesterContainer(undergraduate)
            val scopedItems = currentSemesterContainer?.select("a.doc-item[href]")?.takeIf { it.isNotEmpty() }
                ?: allDocItems

            data class DocCandidate(val url: String, val label: String, val stamp: Int, val order: Int)

            val matches = scopedItems.mapIndexedNotNull { order, anchor ->
                val url = anchor.absUrl("href").takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                if (!TIMETABLE_DOCUMENT.containsMatchIn(url)) return@mapIndexedNotNull null

                val rawLabel = extractDocItemLabel(anchor)
                val searchKey = GreekText.fold("$rawLabel ${fileNameOf(url)}")
                if (!matchesScheduleKind(schedule, searchKey)) return@mapIndexedNotNull null

                DocCandidate(
                    url = url,
                    label = rawLabel.ifEmpty { fileNameOf(url) },
                    stamp = uploadStamp(url),
                    order = order
                )
            }

            val chosen = matches.sortedWith(compareByDescending<DocCandidate> { it.stamp }.thenBy { it.order })
                .firstOrNull() ?: return null
            return RemoteDocument(chosen.url, chosen.label)
        }

        private fun findCurrentSemesterContainer(root: Element): Element? {
            val headings = root.select("h2, h3, h4")
            for (heading in headings) {
                val folded = GreekText.fold(heading.text())
                if (folded.contains("CURRENT SEMESTER") ||
                    (folded.contains("ΕΞΑΜΗΝ") && folded.contains("ΕΞΕΛΙΞ"))
                ) {
                    return heading.parent()
                }
            }
            return null
        }

        private fun extractDocItemLabel(anchor: Element): String {
            val title = anchor.selectFirst(".doc-item-label")?.text()?.collapseWhitespace().orEmpty()
            val note = anchor.selectFirst(".doc-item-note")?.text()?.collapseWhitespace().orEmpty()
            if (title.isNotEmpty()) {
                return if (note.isNotEmpty()) "$title · $note" else title
            }
            val clone = anchor.clone()
            clone.select(".tag, .sr-only").remove()
            return clone.text().collapseWhitespace()
        }

        private fun matchesScheduleKind(schedule: Schedule, folded: String): Boolean {
            val isExam = folded.contains("EXAM") || folded.contains("ΕΞΕΤΑΣ")
            val isChronodiagram = folded.contains("CHRONODIAGRAM") ||
                folded.contains("ΧΡΟΝΟΔΙΑΓΡΑΜ") ||
                folded.contains("SEMESTER SCHEDULE")
            val isTimetable = folded.contains("COURSE TIMETABLE") ||
                folded.contains("ΩΡΟΛΟΓΙ") ||
                (folded.contains("TIMETABLE") && !isExam)

            return when (schedule) {
                Schedule.TIMETABLE -> isTimetable && !isExam && !isChronodiagram
                Schedule.EXAMS -> isExam
                Schedule.SEMESTER_SCHEDULE -> isChronodiagram && !isExam && !isTimetable
            }
        }

        private fun uploadStamp(url: String): Int =
            UPLOAD_STAMP.find(url)?.let { match ->
                val year = match.groupValues[1].toIntOrNull() ?: 0
                val month = match.groupValues[2].toIntOrNull() ?: 0
                year * 100 + month
            } ?: 0

        fun fileNameOf(url: String): String {
            val last = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
            return try {
                URLDecoder.decode(last, "UTF-8")
            } catch (_: Exception) {
                last
            }
        }

        private fun JSONObject.stringOrNull(key: String): String? =
            if (has(key) && !isNull(key)) optString(key).trim().takeIf { it.isNotEmpty() } else null

        fun readBounded(stream: InputStream, maxBytes: Long): ByteArray {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw IOException("File exceeds $maxBytes bytes")
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }
}
