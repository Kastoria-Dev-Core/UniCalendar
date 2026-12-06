# UniCalendar

Android timetable and exam calendar for students of the **Department of Informatics, University of Western Macedonia (UOWM)** in Kastoria.

UniCalendar pulls the department's published course timetables, exam schedules, and semester chronodiagrammata into an offline Room database, filters everything down to your semester, and keeps your personal notes attached across schedule revisions.

---

## Download

Pre-built APKs are published on the [GitHub Releases](https://github.com/Kastoria-Dev-Core/UniCalendar/releases) page.

- **Minimum Android version:** Android 8.0 (API 26)
- **Languages:** Greek (`el`) and English (`en`), switchable in-app

---

## Features

- **Department schedule sync** — Reads the current semester documents directly from [`cs.uowm.gr/en/studies/`](https://cs.uowm.gr/en/studies/#undergraduate) (with fallback to the Greek page), supporting both `.pdf` and `.docx` files across winter and spring semesters.
- **Chronodiagramma alignment** — Extracts official lecture start/end dates, holiday breaks, registration windows, and administrative deadlines so recurring classes match the real academic calendar.
- **Semester & ΠΔΕ filtering** — Isolate semesters 1–8 and optionally include Pedagogical Competence (ΠΔΕ) courses alongside your active semester.
- **Personal notes that survive re-syncs** — Attach homework, exam topics, or reminders to any class; re-syncing carries notes over to matching occurrences and leaves manual events untouched.
- **Flexible calendar layouts** — Switch between Month and Week views, Split-screen and Full-screen layouts, horizontal swipe navigation, and Light / Dark / System themes.
- **Local file import** — Import `.pdf`, `.docx`, `.ics`, or `.html` schedule files directly from device storage.

---

## How Sync Works

1. **Optional JSON API (`SCHEDULE_API_BASE_URL`)** — If configured at build time, the app fetches pre-parsed schedule JSON from `GET /api/schedule` first (supporting `timetable`, `exams`, and `academic` feeds).
2. **Direct department fallback** — Otherwise, or if the API is unreachable, the app scrapes `cs.uowm.gr` under *The current semester* and parses the published `.pdf` and `.docx` documents on-device using built-in, dependency-free readers.
3. **Offline caching** — Synced events are stored locally in SQLite (Room) with an OkHttp disk cache for network requests, so the calendar works completely offline once synced.

---

## Building from Source

### Requirements
- JDK 17 or JDK 21
- Android SDK with API 35 installed

### Commands

Run unit tests:
```bash
./gradlew test
```

Build a debug APK (`app/build/outputs/apk/debug/app-debug.apk`):
```bash
./gradlew assembleDebug
```

Point a build at a custom schedule API backend:
```bash
./gradlew assembleDebug -PscheduleApiBaseUrl=https://unicalendar-api.vercel.app
```
(Or set the `SCHEDULE_API_BASE_URL` environment variable / `scheduleApiBaseUrl` in `gradle.properties`.)

### Release Signing

Copy `keystore.properties.example` to `keystore.properties` and fill in your keystore path and credentials, or provide `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` as environment variables.

Bumping `versionName` in `app/build.gradle.kts` on `main` (or pushing a `v*` tag) triggers `.github/workflows/release.yml`, which runs tests, builds the signed release APK, and publishes a GitHub Release automatically.

---

## Tech Stack

Kotlin 2.0 · Jetpack Compose (Material 3) · Room · Coroutines & StateFlow · OkHttp · Jsoup

---

## Disclaimer & License

Developed by **Georgios Gasparis** & **KastoriaDevCore**. UniCalendar is an independent open-source student project and is not affiliated with, endorsed by, or officially connected to the University of Western Macedonia (UOWM) or the Department of Informatics.

Licensed under the [GNU General Public License v3.0](LICENSE).
