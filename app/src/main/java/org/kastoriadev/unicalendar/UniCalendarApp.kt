package org.kastoriadev.unicalendar

import android.app.Application
import org.kastoriadev.unicalendar.data.local.AppDatabase
import org.kastoriadev.unicalendar.data.notifications.LectureNotificationManager
import org.kastoriadev.unicalendar.data.preferences.UserPreferences
import org.kastoriadev.unicalendar.data.repository.EventRepositoryImpl
import org.kastoriadev.unicalendar.data.sync.ScheduleSyncManager
import org.kastoriadev.unicalendar.domain.repository.EventRepository
import org.kastoriadev.unicalendar.util.CrashLog

class UniCalendarApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var eventRepository: EventRepository
        private set

    lateinit var syncManager: ScheduleSyncManager
        private set

    lateinit var userPreferences: UserPreferences
        private set

    lateinit var notificationManager: LectureNotificationManager
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        database = AppDatabase.getDatabase(this)
        eventRepository = EventRepositoryImpl(database)
        val httpClient = ScheduleSyncManager.defaultHttpClient(cacheDir)
        syncManager = ScheduleSyncManager(eventRepository, client = httpClient)
        userPreferences = UserPreferences(this)
        notificationManager = LectureNotificationManager(this, userPreferences)
    }
}
