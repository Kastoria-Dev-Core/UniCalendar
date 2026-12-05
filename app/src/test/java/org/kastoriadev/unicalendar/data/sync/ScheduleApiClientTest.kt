package org.kastoriadev.unicalendar.data.sync

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.kastoriadev.unicalendar.domain.model.EventFeed
import org.kastoriadev.unicalendar.domain.model.EventType
import java.time.LocalDateTime

class ScheduleApiClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun parseScheduleResponse_readsTimetableAndExams() {
        val json = """
            {
              "ok": true,
              "updatedAt": "2026-10-05T06:00:00Z",
              "timetable": {
                "ok": true,
                "url": "https://cs.uowm.gr/wp-content/uploads/2026/10/Timetable_XE_2026-2027.docx",
                "label": "Timetable_XE_2026-2027",
                "events": [
                  {
                    "title": "Φυσική",
                    "description": "Διδάσκων: Θ. Παπαβασιλείου",
                    "location": "Μεγ. Αμφιθέατρο",
                    "semester": "1",
                    "startTime": "2026-10-05T09:00:00",
                    "endTime": "2026-10-05T11:00:00",
                    "type": "LECTURE"
                  }
                ]
              },
              "exams": {
                "ok": true,
                "url": "https://cs.uowm.gr/wp-content/uploads/2026/08/Exams_Sep_2026.docx",
                "label": "Exams_Sep_2026",
                "events": [
                  {
                    "title": "Μαθηματική Ανάλυση Ι",
                    "description": "Διδάσκων: Ι. Τουλόπουλος",
                    "location": "Μ.Αμφ.",
                    "semester": "1",
                    "startTime": "2026-09-01T15:00:00",
                    "endTime": "2026-09-01T17:00:00",
                    "type": "EXAM"
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = ScheduleApiClient.parseScheduleResponse(json)
        assertNotNull(parsed)
        parsed!!
        assertEquals("Timetable_XE_2026-2027", parsed.timetable?.label)
        assertEquals(1, parsed.timetable?.events?.size)
        val lecture = parsed.timetable!!.events.first()
        assertEquals("Φυσική", lecture.title)
        assertEquals("1", lecture.semester)
        assertEquals(EventType.LECTURE, lecture.type)
        assertEquals(EventFeed.TIMETABLE, lecture.feed)
        assertEquals(LocalDateTime.of(2026, 10, 5, 9, 0), lecture.startTime)

        val exam = parsed.exams!!.events.first()
        assertEquals("Μαθηματική Ανάλυση Ι", exam.title)
        assertEquals(EventType.EXAM, exam.type)
        assertEquals(EventFeed.EXAMS, exam.feed)
    }

    @Test
    fun fetchSchedule_returnsNullOnServerError() {
        server.enqueue(MockResponse().setResponseCode(503))
        val client = ScheduleApiClient(OkHttpClient(), server.url("/").toString())
        assertNull(client.fetchSchedule())
    }
}
