package org.kastoriadev.unicalendar.data.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.data.preferences.UserPreferences
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.NotificationSettings
import org.kastoriadev.unicalendar.domain.model.NotificationSoundMode
import org.kastoriadev.unicalendar.ui.MainActivity
import org.kastoriadev.unicalendar.util.LocaleHelper
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class LectureNotificationManager(
    private val context: Context,
    private val userPreferences: UserPreferences
) : NotificationScheduler {

    private val appContext: Context = context.applicationContext
    private val notificationManager: NotificationManager =
        appContext.getSystemService(NotificationManager::class.java)
    private val alarmManager: AlarmManager =
        appContext.getSystemService(AlarmManager::class.java)

    override fun syncReminders(visibleEvents: List<CalendarEvent>, settings: NotificationSettings) {
        cancelTrackedAlarms()
        if (!settings.enabled) return

        ensureActiveChannel(settings)

        val now = LocalDateTime.now()
        val planned = LectureNotificationPlanner.plan(visibleEvents, settings, now)
        if (planned.isEmpty()) return

        val zone = ZoneId.systemDefault()
        val scheduledIds = HashSet<Int>(planned.size)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

        for (reminder in planned) {
            val triggerMillis = reminder.triggerAt.atZone(zone).toInstant().toEpochMilli()
            if (triggerMillis <= System.currentTimeMillis()) continue

            val event = reminder.event
            val timeRange = "${event.startTime.format(TIME_FORMAT)} – ${event.endTime.format(TIME_FORMAT)}"
            val intent = Intent(appContext, LectureAlarmReceiver::class.java).apply {
                action = ACTION_LECTURE_REMINDER
                putExtra(EXTRA_TITLE, event.title)
                putExtra(EXTRA_TIME_TEXT, timeRange)
                putExtra(EXTRA_LOCATION, event.location)
                putExtra(EXTRA_LEAD_MINUTES, settings.leadMinutes)
                putExtra(EXTRA_NOTIFICATION_ID, reminder.requestCode)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                reminder.requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                }
                scheduledIds += reminder.requestCode
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                scheduledIds += reminder.requestCode
            }
        }

        userPreferences.scheduledAlarmIds = scheduledIds
    }

    override fun cancelAll() {
        cancelTrackedAlarms()
    }

    override fun sendTestNotification(settings: NotificationSettings): Boolean {
        if (!hasPostNotificationPermission()) return false
        val localized = LocaleHelper.applyLanguage(appContext, userPreferences.appLanguage)
        return postLectureNotification(
            title = localized.getString(R.string.notif_test_title),
            timeText = LocalDateTime.now().format(TIME_FORMAT),
            location = localized.getString(R.string.notif_test_location),
            leadMinutes = settings.leadMinutes,
            notificationId = TEST_NOTIFICATION_ID,
            settings = settings
        )
    }

    fun hasPostNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Copies a user-picked audio file into internal app storage and returns a FileProvider URI
     * granted to SystemUI so Android notification channels can reliably play it.
     */
    fun importCustomAudioFile(sourceUri: Uri, displayName: String?): Pair<String, String>? {
        return try {
            val dir = File(appContext.filesDir, CUSTOM_SOUNDS_DIR).apply { mkdirs() }
            // Remove older copied sound files so storage stays tiny.
            dir.listFiles()?.forEach { it.delete() }

            val mime = appContext.contentResolver.getType(sourceUri)
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?.takeIf { it.isNotBlank() && it.length <= 6 }
                ?: displayName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= 6 }
                ?: "mp3"
            val destFile = File(dir, "custom_${System.currentTimeMillis()}.$ext")

            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_AUDIO_BYTES) {
                            destFile.delete()
                            return null
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return null

            if (destFile.length() <= 0L) {
                destFile.delete()
                return null
            }

            val contentUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                destFile
            )
            grantSoundReadPermission(contentUri)
            val cleanName = displayName?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
                ?: appContext.getString(R.string.notif_custom_sound_fallback)
            contentUri.toString() to cleanName
        } catch (_: Throwable) {
            null
        }
    }

    fun ensureActiveChannel(settings: NotificationSettings): String {
        val localized = LocaleHelper.applyLanguage(appContext, userPreferences.appLanguage)
        val channelId = channelIdFor(settings)

        // Prune stale custom sound channels so Android notification settings stay clean.
        notificationManager.notificationChannels
            ?.filter { it.id.startsWith(CUSTOM_CHANNEL_PREFIX) && it.id != channelId }
            ?.forEach { notificationManager.deleteNotificationChannel(it.id) }

        if (notificationManager.getNotificationChannel(channelId) != null) {
            if (settings.soundMode == NotificationSoundMode.CUSTOM && !settings.customSoundUri.isNullOrBlank()) {
                grantSoundReadPermission(Uri.parse(settings.customSoundUri))
            }
            return channelId
        }

        val name = when (settings.soundMode) {
            NotificationSoundMode.VIBRATE_ONLY -> localized.getString(R.string.notif_channel_vibrate_name)
            NotificationSoundMode.CUSTOM -> localized.getString(R.string.notif_channel_custom_name)
            NotificationSoundMode.DEFAULT -> localized.getString(R.string.notif_channel_default_name)
        }
        val channel = NotificationChannel(channelId, name, NotificationManager.IMPORTANCE_HIGH).apply {
            description = localized.getString(R.string.notif_channel_desc)
            enableVibration(true)
            vibrationPattern = VIBRATION_PATTERN
            when (settings.soundMode) {
                NotificationSoundMode.VIBRATE_ONLY -> {
                    setSound(null, null)
                }
                NotificationSoundMode.CUSTOM -> {
                    val soundUri = settings.customSoundUri
                        ?.takeIf { it.isNotBlank() }
                        ?.let { Uri.parse(it) }
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    grantSoundReadPermission(soundUri)
                    setSound(soundUri, notificationAudioAttributes())
                }
                NotificationSoundMode.DEFAULT -> {
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        notificationAudioAttributes()
                    )
                }
            }
        }
        notificationManager.createNotificationChannel(channel)
        return channelId
    }

    internal fun postLectureNotification(
        title: String,
        timeText: String,
        location: String,
        leadMinutes: Int,
        notificationId: Int,
        settings: NotificationSettings
    ): Boolean {
        if (!hasPostNotificationPermission()) return false

        val localized = LocaleHelper.applyLanguage(appContext, userPreferences.appLanguage)
        val channelId = ensureActiveChannel(settings)

        val timingLine = if (leadMinutes <= 0) {
            localized.getString(R.string.notif_body_starting_now)
        } else {
            localized.resources.getQuantityString(R.plurals.notif_body_starts_in, leadMinutes, leadMinutes)
        }
        val details = buildList {
            add(timingLine)
            if (timeText.isNotBlank()) add(timeText)
            if (location.isNotBlank()) add(location)
        }.joinToString(" · ")

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(localized, channelId)
            .setSmallIcon(R.drawable.ic_stat_lecture)
            .setContentTitle(title)
            .setContentText(details)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        if (settings.soundMode == NotificationSoundMode.VIBRATE_ONLY) {
            builder.setVibrate(VIBRATION_PATTERN)
        }

        notificationManager.notify(notificationId, builder.build())
        return true
    }

    private fun cancelTrackedAlarms() {
        val previous = userPreferences.scheduledAlarmIds
        for (requestCode in previous) {
            val intent = Intent(appContext, LectureAlarmReceiver::class.java).apply {
                action = ACTION_LECTURE_REMINDER
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        if (previous.isNotEmpty()) {
            userPreferences.scheduledAlarmIds = emptySet()
        }
    }

    private fun channelIdFor(settings: NotificationSettings): String = when (settings.soundMode) {
        NotificationSoundMode.VIBRATE_ONLY -> CHANNEL_VIBRATE
        NotificationSoundMode.CUSTOM -> {
            val uri = settings.customSoundUri?.takeIf { it.isNotBlank() }
            if (uri != null) {
                "$CUSTOM_CHANNEL_PREFIX${uri.hashCode().toUInt().toString(16)}"
            } else {
                CHANNEL_DEFAULT
            }
        }
        NotificationSoundMode.DEFAULT -> CHANNEL_DEFAULT
    }

    private fun notificationAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun grantSoundReadPermission(uri: Uri) {
        if (uri.authority == "${appContext.packageName}.fileprovider") {
            try {
                appContext.grantUriPermission(
                    "com.android.systemui",
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {
                // Best-effort grant; ignore on OEMs with different systemui package names.
            }
        }
    }

    companion object {
        const val ACTION_LECTURE_REMINDER = "org.kastoriadev.unicalendar.ACTION_LECTURE_REMINDER"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TIME_TEXT = "extra_time_text"
        const val EXTRA_LOCATION = "extra_location"
        const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        private const val CHANNEL_DEFAULT = "lecture_reminders_default"
        private const val CHANNEL_VIBRATE = "lecture_reminders_vibrate"
        private const val CUSTOM_CHANNEL_PREFIX = "lecture_reminders_custom_"
        private const val CUSTOM_SOUNDS_DIR = "notification_sounds"
        private const val MAX_AUDIO_BYTES = 5L * 1024 * 1024
        private const val TEST_NOTIFICATION_ID = 900_001

        private val VIBRATION_PATTERN = longArrayOf(0L, 260L, 140L, 260L)
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
