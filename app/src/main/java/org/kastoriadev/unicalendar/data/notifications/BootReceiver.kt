package org.kastoriadev.unicalendar.data.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.kastoriadev.unicalendar.data.local.AppDatabase
import org.kastoriadev.unicalendar.data.preferences.UserPreferences
import org.kastoriadev.unicalendar.data.repository.EventRepositoryImpl
import org.kastoriadev.unicalendar.domain.model.VisibleEventFilter

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val appContext = context.applicationContext
        val prefs = UserPreferences(appContext)
        val settings = prefs.notificationSettings
        if (!settings.enabled) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = EventRepositoryImpl(AppDatabase.getDatabase(appContext))
                val allEvents = repo.getAllEvents().first()
                val visible = VisibleEventFilter.filter(
                    events = allEvents,
                    semester = prefs.selectedSemester,
                    includePde = prefs.includePde,
                    customEnabled = prefs.customProgramEnabled,
                    customCourses = prefs.customProgramCourses
                )
                LectureNotificationManager(appContext, prefs).syncReminders(visible, settings)
            } catch (_: Throwable) {
                // Best-effort reschedule on boot; never crash system broadcast handling.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
