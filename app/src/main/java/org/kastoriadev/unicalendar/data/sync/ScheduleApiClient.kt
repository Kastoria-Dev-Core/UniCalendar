package org.kastoriadev.unicalendar.data.sync

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.EventFeed
import org.kastoriadev.unicalendar.domain.model.EventType
import java.io.IOException
import java.time.LocalDateTime

/**
 * Fetches pre-parsed university timetables and exam schedules from the UniCalendar Vercel API
 * (`GET /api/schedule`), eliminating on-device .docx downloading and XML parsing when available.
 */
class ScheduleApiClient(
    private val client: OkHttpClient,
    private val baseUrl: String
) {

    data class FeedPayload(
        val label: String?,
        val sourceUrl: String?,
        val events: List<CalendarEvent>
    )

    data class RemoteSchedule(
        val timetable: FeedPayload?,
        val exams: FeedPayload?,
        val academic: FeedPayload? = null,
        val updatedAt: String?
    )

    /**
     * Fetches the cached schedule snapshot from Vercel, or returns null when the server is
     * unreachable, misconfigured, or returns an error so callers can fall back seamlessly.
     */
    fun fetchSchedule(): RemoteSchedule? {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null

        val request = try {
            Request.Builder()
                .url("$trimmed/api/schedule")
                .header("Accept", "application/json")
                .build()
        } catch (_: IllegalArgumentException) {
            return null
        }

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseScheduleResponse(body)
            }
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    internal companion object {
        fun parseScheduleResponse(json: String): RemoteSchedule? {
            val root = JSONObject(json)
            if (!root.optBoolean("ok", false)) return null

            val timetable = parseFeed(root.optJSONObject("timetable"), EventFeed.TIMETABLE)
            val exams = parseFeed(root.optJSONObject("exams"), EventFeed.EXAMS)
            val academic = parseFeed(root.optJSONObject("academic"), EventFeed.ACADEMIC)
            if (timetable == null && exams == null && academic == null) return null

            return RemoteSchedule(
                timetable = timetable,
                exams = exams,
                academic = academic,
                updatedAt = root.stringOrNull("updatedAt")
            )
        }

        private fun parseFeed(obj: JSONObject?, feed: EventFeed): FeedPayload? {
            if (obj == null) return null
            if (!obj.optBoolean("ok", true)) return null
            val eventsArray = obj.optJSONArray("events") ?: return null
            val sourceUrl = obj.stringOrNull("url")
            val label = obj.stringOrNull("label")
            val events = parseEvents(eventsArray, feed, sourceUrl)
            if (events.isEmpty()) return null
            return FeedPayload(label = label, sourceUrl = sourceUrl, events = events)
        }

        private fun parseEvents(
            array: JSONArray,
            feed: EventFeed,
            defaultSourceUrl: String?
        ): List<CalendarEvent> {
            val result = ArrayList<CalendarEvent>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val title = item.stringOrNull("title") ?: continue
                val start = item.stringOrNull("startTime")?.let(::parseLocalDateTime) ?: continue
                val end = item.stringOrNull("endTime")?.let(::parseLocalDateTime) ?: continue
                if (!end.isAfter(start)) continue

                val type = item.stringOrNull("type")?.let(::parseEventType) ?: when (feed) {
                    EventFeed.EXAMS -> EventType.EXAM
                    EventFeed.ACADEMIC -> EventType.DEADLINE
                    else -> EventType.LECTURE
                }

                result += CalendarEvent(
                    title = title,
                    description = item.optString("description", "").trim(),
                    location = item.optString("location", "").trim(),
                    semester = item.optString("semester", "").trim(),
                    startTime = start,
                    endTime = end,
                    type = type,
                    sourceUrl = item.stringOrNull("sourceUrl") ?: defaultSourceUrl,
                    isSynced = true,
                    feed = feed
                )
            }
            return result
        }

        private fun parseLocalDateTime(raw: String): LocalDateTime? = try {
            LocalDateTime.parse(raw)
        } catch (_: Exception) {
            null
        }

        private fun parseEventType(raw: String): EventType = try {
            EventType.valueOf(raw.uppercase())
        } catch (_: IllegalArgumentException) {
            EventType.GENERAL
        }

        private fun JSONObject.stringOrNull(key: String): String? =
            if (has(key) && !isNull(key)) optString(key).trim().takeIf { it.isNotEmpty() } else null
    }
}
