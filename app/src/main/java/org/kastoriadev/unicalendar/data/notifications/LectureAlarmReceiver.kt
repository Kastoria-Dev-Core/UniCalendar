package org.kastoriadev.unicalendar.data.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.kastoriadev.unicalendar.data.preferences.UserPreferences

class LectureAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LectureNotificationManager.ACTION_LECTURE_REMINDER) return
        val prefs = UserPreferences(context.applicationContext)
        val settings = prefs.notificationSettings
        if (!settings.enabled) return

        val title = intent.getStringExtra(LectureNotificationManager.EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: return
        val timeText = intent.getStringExtra(LectureNotificationManager.EXTRA_TIME_TEXT).orEmpty()
        val location = intent.getStringExtra(LectureNotificationManager.EXTRA_LOCATION).orEmpty()
        val leadMinutes = intent.getIntExtra(LectureNotificationManager.EXTRA_LEAD_MINUTES, settings.leadMinutes)
        val notificationId = intent.getIntExtra(LectureNotificationManager.EXTRA_NOTIFICATION_ID, title.hashCode())

        val manager = LectureNotificationManager(context.applicationContext, prefs)
        manager.postLectureNotification(
            title = title,
            timeText = timeText,
            location = location,
            leadMinutes = leadMinutes,
            notificationId = notificationId,
            settings = settings
        )
    }
}
