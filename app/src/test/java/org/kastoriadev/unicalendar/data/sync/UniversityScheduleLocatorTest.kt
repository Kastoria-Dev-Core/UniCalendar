package org.kastoriadev.unicalendar.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kastoriadev.unicalendar.data.sync.UniversityScheduleLocator.Schedule

class UniversityScheduleLocatorTest {

    @Test
    fun parseWatcherResponse_readsCurrentDocument() {
        // Shape of https://uowm-exam-watcher.vercel.app/api/check-timetable?dryRun=1
        val json = """
            {"ok":true,"dryRun":true,"redisConnected":true,
             "current":{"url":"https://cs.uowm.gr/wp-content/uploads/2026/10/Timetable_%CE%A7E_2026-2027_V1.2-1.docx","label":"Timetable_ΧE_2026-2027_V1.2"},
             "lastSeen":"https://cs.uowm.gr/wp-content/uploads/2026/10/Timetable_%CE%A7E_2026-2027_V1.2-1.docx",
             "isNew":false,"posted":false}
        """.trimIndent()

        val document = UniversityScheduleLocator.parseWatcherResponse(json)

        assertEquals("https://cs.uowm.gr/wp-content/uploads/2026/10/Timetable_%CE%A7E_2026-2027_V1.2-1.docx", document?.url)
        assertEquals("Timetable_ΧE_2026-2027_V1.2", document?.label)
    }

    @Test
    fun parseWatcherResponse_fallsBackToLastSeenAndRejectsErrors() {
        val lastSeenOnly = UniversityScheduleLocator.parseWatcherResponse(
            """{"ok":true,"current":null,"lastSeen":"https://cs.uowm.gr/wp-content/uploads/2026/08/Exams_CS_Sep_2026_updated.docx"}"""
        )
        assertEquals("https://cs.uowm.gr/wp-content/uploads/2026/08/Exams_CS_Sep_2026_updated.docx", lastSeenOnly?.url)
        assertEquals("Exams_CS_Sep_2026_updated.docx", lastSeenOnly?.label)

        assertNull(UniversityScheduleLocator.parseWatcherResponse("""{"ok":false,"error":"Exams page fetch failed: 503"}"""))
        assertNull(UniversityScheduleLocator.parseWatcherResponse("""{"error":"unauthorized"}"""))
        assertNull(UniversityScheduleLocator.parseWatcherResponse("""{"ok":true,"current":{"url":"javascript:alert(1)"}}"""))
        assertNull(UniversityScheduleLocator.parseWatcherResponse("""{"ok":true,"current":null,"lastSeen":null}"""))
    }

    @Test
    fun selectDocument_timetable_picksNewestUploadInsidePageContent() {
        val html = """
            <html><body>
              <aside><a href="/wp-content/uploads/2025/05/Quality-Manual.pdf">Εγχειρίδιο Ποιότητας</a></aside>
              <article><div class="entry-content">
                <a href="/wp-content/uploads/2026/04/Timetable_EE_2025-2026_v9.4-2.docx">Timetable_EE_2025-2026_v9.4</a>
                <a href="/wp-content/uploads/2026/10/Timetable_XE_2026-2027_V1.2-1.docx">Timetable_ΧE_2026-2027_V1.2</a>
                <a href="/archiki-selida/">Αρχική</a>
              </div></article>
            </body></html>
        """.trimIndent()

        val document = UniversityScheduleLocator.selectDocument(
            Schedule.TIMETABLE,
            html,
            "https://cs.uowm.gr/archiki-selida/orologio-programma-mathimaton/"
        )

        assertEquals("https://cs.uowm.gr/wp-content/uploads/2026/10/Timetable_XE_2026-2027_V1.2-1.docx", document?.url)
        assertEquals("Timetable_ΧE_2026-2027_V1.2", document?.label)
    }

    @Test
    fun selectDocument_exams_picksFirstDocumentEvenIfNotDocx() {
        val html = """
            <html><body>
              <nav><a href="/wp-content/uploads/2019/08/FEK.pdf">ΦΕΚ Ίδρυσης</a></nav>
              <div class="entry-content">
                <a href="/wp-content/uploads/2022/08/exams_2022_sept_v6.pdf">Πρόγραμμα Επαναληπτικών Εξετάσεων Σεπτεμβρίου</a>
                <a href="/wp-content/uploads/2022/05/exams_21_22EE_v5.docx">Πρόγραμμα Εξετάσεων Ε.Ε.</a>
              </div>
            </body></html>
        """.trimIndent()

        val document = UniversityScheduleLocator.selectDocument(
            Schedule.EXAMS,
            html,
            "https://cs.uowm.gr/archiki-selida/programma-spoudwn/programma-exetaseon/"
        )

        // The current schedule is the first link; an older .docx must not be imported instead.
        assertTrue(document!!.url.endsWith("exams_2022_sept_v6.pdf"))
    }

    @Test
    fun selectDocument_newEnglishStudiesPage_findsTimetableExamsAndSemesterSchedule() {
        val html = """
            <html><body>
              <section id="undergraduate">
                <div>
                  <h3 class="subsection-head">The current semester</h3>
                  <ul class="doc-list">
                    <li><a class="doc-item" href="/docs/cs/2026/chronodiagramma-cheim-2026-2027.pdf">
                      <span class="doc-item-text"><span class="doc-item-label">Winter semester schedule 2026-2027 (in Greek)</span></span>
                      <span class="tag">PDF</span>
                    </a></li>
                    <li><a class="doc-item" href="/docs/cs/2026/st07-21-apospasma-akadimaikou-imerologiou-2026-2027.pdf">
                      <span class="doc-item-text"><span class="doc-item-label">Academic calendar 2026-2027 (in Greek)</span></span>
                      <span class="tag">PDF</span>
                    </a></li>
                    <li><a class="doc-item" href="/docs/cs/2026/timetable-che-2026-2027-v2.pdf">
                      <span class="doc-item-text"><span class="doc-item-label">Course timetables</span><span class="doc-item-note">Winter semester 2026-2027</span></span>
                      <span class="tag">PDF</span>
                    </a></li>
                    <li><a class="doc-item" href="/docs/cs/2026/exams-cs-sep-2026-updated.docx">
                      <span class="doc-item-text"><span class="doc-item-label">Exam timetables</span><span class="doc-item-note">September resit exams 2025-2026</span></span>
                      <span class="tag">DOCX</span>
                    </a></li>
                  </ul>
                </div>
              </section>
            </body></html>
        """.trimIndent()
        val pageUrl = "https://cs.uowm.gr/en/studies/"

        val timetable = UniversityScheduleLocator.selectDocument(Schedule.TIMETABLE, html, pageUrl)
        val exams = UniversityScheduleLocator.selectDocument(Schedule.EXAMS, html, pageUrl)
        val semesterSchedule = UniversityScheduleLocator.selectDocument(Schedule.SEMESTER_SCHEDULE, html, pageUrl)

        assertEquals("https://cs.uowm.gr/docs/cs/2026/timetable-che-2026-2027-v2.pdf", timetable?.url)
        assertEquals("Course timetables · Winter semester 2026-2027", timetable?.label)
        assertEquals("https://cs.uowm.gr/docs/cs/2026/exams-cs-sep-2026-updated.docx", exams?.url)
        assertEquals("https://cs.uowm.gr/docs/cs/2026/chronodiagramma-cheim-2026-2027.pdf", semesterSchedule?.url)
    }

    @Test
    fun selectDocument_newGreekStudiesPage_handlesSpringSemesterAndBothFormats() {
        val html = """
            <html><body>
              <section id="undergraduate">
                <div>
                  <h3 class="subsection-head">Το εξάμηνο σε εξέλιξη</h3>
                  <ul class="doc-list">
                    <li><a class="doc-item" href="/docs/cs/2027/chronodiagramma-ear-2026-2027.pdf">
                      <span class="doc-item-text"><span class="doc-item-label">Χρονοδιάγραμμα εαρινού εξαμήνου 2026-2027</span></span>
                      <span class="tag">PDF</span>
                    </a></li>
                    <li><a class="doc-item" href="/docs/cs/2027/timetable-ee-2026-2027-v1.docx">
                      <span class="doc-item-text"><span class="doc-item-label">Ωρολόγιο πρόγραμμα μαθημάτων</span><span class="doc-item-note">Εαρινό εξάμηνο 2026-2027</span></span>
                      <span class="tag">DOCX</span>
                    </a></li>
                    <li><a class="doc-item" href="/docs/cs/2027/exams-cs-jun-2027.pdf">
                      <span class="doc-item-text"><span class="doc-item-label">Πρόγραμμα εξεταστικής</span><span class="doc-item-note">Εαρινή 2026-2027</span></span>
                      <span class="tag">PDF</span>
                    </a></li>
                  </ul>
                </div>
              </section>
            </body></html>
        """.trimIndent()
        val pageUrl = "https://cs.uowm.gr/el/studies/"

        val timetable = UniversityScheduleLocator.selectDocument(Schedule.TIMETABLE, html, pageUrl)
        val exams = UniversityScheduleLocator.selectDocument(Schedule.EXAMS, html, pageUrl)
        val semesterSchedule = UniversityScheduleLocator.selectDocument(Schedule.SEMESTER_SCHEDULE, html, pageUrl)

        assertEquals("https://cs.uowm.gr/docs/cs/2027/timetable-ee-2026-2027-v1.docx", timetable?.url)
        assertEquals("https://cs.uowm.gr/docs/cs/2027/exams-cs-jun-2027.pdf", exams?.url)
        assertEquals("https://cs.uowm.gr/docs/cs/2027/chronodiagramma-ear-2026-2027.pdf", semesterSchedule?.url)
    }
}
