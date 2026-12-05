package org.kastoriadev.unicalendar.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.kastoriadev.unicalendar.BuildConfig
import org.kastoriadev.unicalendar.data.parser.AcademicCalendar
import org.kastoriadev.unicalendar.data.parser.ScheduleDocumentParser
import org.kastoriadev.unicalendar.data.sync.UniversityScheduleLocator.Schedule
import org.kastoriadev.unicalendar.domain.model.EventFeed
import org.kastoriadev.unicalendar.domain.model.SyncError
import org.kastoriadev.unicalendar.domain.model.SyncResult
import org.kastoriadev.unicalendar.domain.repository.EventRepository
import org.kastoriadev.unicalendar.util.toErrorDetails
import org.xml.sax.SAXException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class ScheduleSyncManager(
    private val repository: EventRepository,
    client: OkHttpClient = defaultHttpClient(),
    private val locator: UniversityScheduleLocator = UniversityScheduleLocator(client),
    private val documentParser: ScheduleDocumentParser = ScheduleDocumentParser(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val apiClient: ScheduleApiClient? = defaultApiClient(client)
) {

    private sealed interface FeedOutcome {
        data class Imported(val feed: EventFeed, val count: Int, val label: String?) : FeedOutcome
        data class Failed(val error: SyncError) : FeedOutcome
    }

    /**
     * Downloads the department's current timetable and exam schedule and replaces the previously
     * synced copies. Uses the pre-parsed Vercel schedule API when configured, falling back per
     * feed to the department's .docx documents if the API is unreachable or missing a feed.
     *
     * @param targetSemester semester key to import ("1".."8", "PDE"), or null/"ALL" for everything.
     */
    suspend fun syncUniversitySchedule(targetSemester: String?): SyncResult = withContext(ioDispatcher) {
        val semester = normalizeSemester(targetSemester)
        val remote = try {
            apiClient?.fetchSchedule()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }

        // Reuse the studies HTML page across all feeds during this sync.
        val pageCache = HashMap<String, String>()

        // Fetch the optional semester schedule (chronodiagramma) first so its exact lecture dates
        // and holiday breaks (for winter OR spring) align the weekly timetable accurately.
        val (termWindow, academicOutcome) = if (remote?.academic != null) {
            val remoteWindow = if (remote.timetable == null) {
                fetchTermWindowOnly(pageCache)
            } else {
                null
            }
            remoteWindow to storeRemote(EventFeed.ACADEMIC, remote.academic, semester = null)
        } else {
            syncSemesterScheduleOptional(pageCache)
        }

        val (timetable, exams) = coroutineScope {
            val timetable = async {
                remote?.timetable?.let { storeRemote(EventFeed.TIMETABLE, it, semester) }
                    ?: syncPublished(Schedule.TIMETABLE, EventFeed.TIMETABLE, semester, pageCache, termWindow)
            }
            val exams = async {
                remote?.exams?.let { storeRemote(EventFeed.EXAMS, it, semester) }
                    ?: syncPublished(Schedule.EXAMS, EventFeed.EXAMS, semester, pageCache, termWindow = null)
            }
            timetable.await() to exams.await()
        }

        if (timetable is FeedOutcome.Failed && exams is FeedOutcome.Failed && academicOutcome !is FeedOutcome.Imported) {
            return@withContext SyncResult.Failure(timetable.error)
        }
        SyncResult.Success(
            lessonCount = (timetable as? FeedOutcome.Imported)?.count ?: 0,
            examCount = (exams as? FeedOutcome.Imported)?.count ?: 0,
            otherCount = (academicOutcome as? FeedOutcome.Imported)?.count ?: 0,
            timetableError = (timetable as? FeedOutcome.Failed)?.error,
            examsError = (exams as? FeedOutcome.Failed)?.error,
            timetableLabel = (timetable as? FeedOutcome.Imported)?.label,
            examsLabel = (exams as? FeedOutcome.Imported)?.label
        )
    }

    private suspend fun syncSemesterScheduleOptional(
        pageCache: MutableMap<String, String>
    ): Pair<AcademicCalendar.TermWindow?, FeedOutcome?> = try {
        val document = locator.locate(Schedule.SEMESTER_SCHEDULE, pageCache)
        val bytes = locator.download(document.url)
        val parsed = documentParser.parseSemesterSchedule(bytes, document.url)
        val outcome = if (parsed != null && parsed.events.isNotEmpty()) {
            store(ScheduleDocumentParser.Result.Parsed(EventFeed.ACADEMIC, parsed.events), semester = null, label = document.label)
        } else {
            null
        }
        parsed?.termWindow to outcome
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        // Chronodiagramma is optional; never block timetable or exam sync when absent.
        null to null
    }

    private suspend fun fetchTermWindowOnly(
        pageCache: MutableMap<String, String>
    ): AcademicCalendar.TermWindow? = try {
        val document = locator.locate(Schedule.SEMESTER_SCHEDULE, pageCache)
        val bytes = locator.download(document.url)
        documentParser.parseSemesterSchedule(bytes, document.url)?.termWindow
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }

    private suspend fun storeRemote(
        feed: EventFeed,
        payload: ScheduleApiClient.FeedPayload,
        semester: String?
    ): FeedOutcome = try {
        store(ScheduleDocumentParser.Result.Parsed(feed, payload.events), semester, payload.label, termWindow = null)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        FeedOutcome.Failed(failureOf(e))
    }

    /**
     * Imports a file picked by the user. The format is detected from the content: a .docx
     * timetable or exam schedule, an .ics calendar or an HTML timetable page.
     *
     * @param openStream opens the file; it is called (and the stream closed) on the IO dispatcher,
     *   since content providers such as cloud storage may block while downloading.
     * @param fileName resolves the display name, also on the IO dispatcher.
     */
    suspend fun importFile(
        openStream: () -> InputStream?,
        fileName: () -> String?,
        targetSemester: String?
    ): SyncResult = withContext(ioDispatcher) {
        val bytes = try {
            openStream()?.use { UniversityScheduleLocator.readBounded(it, MAX_IMPORT_BYTES) }
        } catch (_: Exception) {
            null
        } ?: return@withContext SyncResult.Failure(SyncError.FileUnreadable)
        val name = try {
            fileName()
        } catch (_: Exception) {
            null
        }

        val outcome = try {
            store(documentParser.parse(bytes, name), normalizeSemester(targetSemester), null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            FeedOutcome.Failed(failureOf(e))
        }
        when (outcome) {
            is FeedOutcome.Failed -> SyncResult.Failure(outcome.error)
            is FeedOutcome.Imported -> when (outcome.feed) {
                EventFeed.TIMETABLE -> SyncResult.Success(lessonCount = outcome.count)
                EventFeed.EXAMS -> SyncResult.Success(examCount = outcome.count)
                else -> SyncResult.Success(otherCount = outcome.count)
            }
        }
    }

    private suspend fun syncPublished(
        schedule: Schedule,
        feed: EventFeed,
        semester: String?,
        pageCache: MutableMap<String, String>,
        termWindow: AcademicCalendar.TermWindow?
    ): FeedOutcome =
        try {
            val document = locator.locate(schedule, pageCache)
            val bytes = locator.download(document.url)
            val parsed = documentParser.parseWithTermWindow(bytes, document.url, expected = feed, termWindow = termWindow)
            store(parsed, semester, document.label, termWindow = if (feed == EventFeed.TIMETABLE) termWindow else null)
        } catch (e: SyncException) {
            FeedOutcome.Failed(e.error)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            FeedOutcome.Failed(failureOf(e))
        }

    /**
     * A broken archive or XML is the document's fault and gets the usual message. Anything else,
     * Errors included, is a bug: its details are passed on to be shown instead of crashing the app.
     */
    private fun failureOf(error: Throwable): SyncError = when (error) {
        is IOException, is SAXException -> SyncError.NothingRecognized
        else -> SyncError.Unexpected(error.toErrorDetails())
    }

    private suspend fun store(
        result: ScheduleDocumentParser.Result,
        semester: String?,
        label: String?,
        termWindow: AcademicCalendar.TermWindow? = null
    ): FeedOutcome {
        val parsed = result as? ScheduleDocumentParser.Result.Parsed
            ?: return FeedOutcome.Failed(SyncError.UnsupportedFormat)
        if (parsed.events.isEmpty()) return FeedOutcome.Failed(SyncError.NothingRecognized)

        val minDate = parsed.events.minOf { it.startTime }.toLocalDate()
        val maxDate = parsed.events.maxOf { it.startTime }.toLocalDate()

        // Pad the replacement window slightly for weekly timetables so re-syncing after a narrower
        // chronodiagramma (or updated term dates) clears stale lectures that previously spilled
        // into exam weeks, while never touching adjacent terms.
        val (fromDate, toDate) = when (parsed.feed) {
            EventFeed.TIMETABLE -> {
                val baseStart = termWindow?.startDate
                    ?.takeIf { !it.isAfter(minDate) && !it.isBefore(minDate.minusDays(30)) }
                    ?: minDate
                val baseEnd = termWindow?.endDate
                    ?.takeIf { !it.isBefore(maxDate) && !it.isAfter(maxDate.plusDays(30)) }
                    ?: maxDate
                val paddedStart = baseStart.minusDays(TIMETABLE_CLEANUP_LEAD_DAYS)
                val paddedEnd = baseEnd.plusDays(TIMETABLE_CLEANUP_TRAIL_DAYS)
                val examEnd = termWindow?.examPeriod?.second
                    ?.takeIf { !it.isBefore(baseEnd) && !it.isAfter(baseEnd.plusDays(45)) }
                val effectiveEnd = if (examEnd != null && examEnd.isAfter(paddedEnd)) examEnd else paddedEnd
                paddedStart to effectiveEnd
            }
            EventFeed.ACADEMIC -> minDate.minusDays(14) to maxDate.plusDays(14)
            else -> minDate to maxDate
        }
        val from = fromDate.atStartOfDay()
        val to = toDate.atTime(LocalTime.MAX)
        val selected = if (semester == null) {
            parsed.events
        } else {
            parsed.events.filter { it.semesters.isEmpty() || semester in it.semesters }
        }
        repository.replaceSyncedEvents(parsed.feed, semester, from, to, selected)

        val count = when (parsed.feed) {
            // A weekly lesson repeats all term; report courses rather than occurrences.
            EventFeed.TIMETABLE -> selected.distinctBy { it.title.lowercase() }.size
            else -> selected.size
        }
        return FeedOutcome.Imported(parsed.feed, count, label)
    }

    private fun normalizeSemester(semester: String?): String? =
        semester?.trim()?.takeUnless { it.isEmpty() || it.equals("ALL", ignoreCase = true) }

    companion object {
        private const val MAX_IMPORT_BYTES = 20L * 1024 * 1024
        private const val HTTP_CACHE_BYTES = 10L * 1024 * 1024
        private const val TIMETABLE_CLEANUP_LEAD_DAYS = 21L
        private const val TIMETABLE_CLEANUP_TRAIL_DAYS = 21L
        private val USER_AGENT = "UniCalendar-Android/${BuildConfig.VERSION_NAME}"

        fun defaultHttpClient(cacheDir: File? = null): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .apply {
                if (cacheDir != null) {
                    cache(Cache(File(cacheDir, "http_cache"), HTTP_CACHE_BYTES))
                }
            }
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()

        fun defaultApiClient(client: OkHttpClient): ScheduleApiClient? {
            val baseUrl = BuildConfig.SCHEDULE_API_BASE_URL.trim()
            return if (baseUrl.isNotEmpty()) ScheduleApiClient(client, baseUrl) else null
        }
    }
}
