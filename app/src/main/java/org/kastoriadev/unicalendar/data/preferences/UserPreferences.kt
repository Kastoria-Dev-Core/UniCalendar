package org.kastoriadev.unicalendar.data.preferences

import android.content.Context
import android.content.SharedPreferences
import org.kastoriadev.unicalendar.domain.model.AppLanguage
import org.kastoriadev.unicalendar.domain.model.DisplayLayoutMode
import org.kastoriadev.unicalendar.domain.model.NotificationSettings
import org.kastoriadev.unicalendar.domain.model.NotificationSoundMode
import org.kastoriadev.unicalendar.domain.model.ThemeMode

class UserPreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var selectedSemester: String?
        get() = prefs.getString(KEY_SELECTED_SEMESTER, null)
        set(value) {
            prefs.edit().putString(KEY_SELECTED_SEMESTER, value).apply()
        }

    var includePde: Boolean
        get() = prefs.getBoolean(KEY_INCLUDE_PDE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_INCLUDE_PDE, value).apply()
        }

    var hasCompletedOnboarding: Boolean
        get() = prefs.getBoolean(KEY_HAS_COMPLETED_ONBOARDING, false)
        set(value) {
            prefs.edit().putBoolean(KEY_HAS_COMPLETED_ONBOARDING, value).apply()
        }

    var themeMode: ThemeMode
        get() {
            val name = prefs.getString(KEY_THEME_MODE, ThemeMode.LIGHT.name) ?: ThemeMode.LIGHT.name
            return try {
                ThemeMode.valueOf(name)
            } catch (e: Exception) {
                ThemeMode.LIGHT
            }
        }
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    var displayLayoutMode: DisplayLayoutMode
        get() {
            val name = prefs.getString(KEY_DISPLAY_LAYOUT_MODE, DisplayLayoutMode.FULLSCREEN.name) ?: DisplayLayoutMode.FULLSCREEN.name
            return try {
                DisplayLayoutMode.valueOf(name)
            } catch (e: Exception) {
                DisplayLayoutMode.FULLSCREEN
            }
        }
        set(value) {
            prefs.edit().putString(KEY_DISPLAY_LAYOUT_MODE, value.name).apply()
        }

    var appLanguage: AppLanguage
        get() {
            val name = prefs.getString(KEY_APP_LANGUAGE, AppLanguage.GREEK.name) ?: AppLanguage.GREEK.name
            return try {
                val lang = AppLanguage.valueOf(name)
                if (lang == AppLanguage.SYSTEM) AppLanguage.GREEK else lang
            } catch (e: Exception) {
                AppLanguage.GREEK
            }
        }
        set(value) {
            prefs.edit().putString(KEY_APP_LANGUAGE, value.name).apply()
        }

    /** Name of the last used calendar view (week / month), restored on the next launch. */
    var calendarViewModeName: String?
        get() = prefs.getString(KEY_CALENDAR_VIEW_MODE, null)
        set(value) {
            prefs.edit().putString(KEY_CALENDAR_VIEW_MODE, value).apply()
        }

    /** Epoch millis of the last successful university sync, or 0 when never synced. */
    var lastSyncEpochMillis: Long
        get() = prefs.getLong(KEY_LAST_SYNC_MILLIS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_SYNC_MILLIS, value).apply()
        }

    /** Name of the timetable document imported by the last sync. */
    var lastSyncLabel: String?
        get() = prefs.getString(KEY_LAST_SYNC_LABEL, null)
        set(value) {
            prefs.edit().putString(KEY_LAST_SYNC_LABEL, value).apply()
        }

    /** When true, the calendar filters by [customProgramCourses] across any semesters. */
    var customProgramEnabled: Boolean
        get() = prefs.getBoolean(KEY_CUSTOM_PROGRAM_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_CUSTOM_PROGRAM_ENABLED, value).apply()
        }

    /** Canonical [org.kastoriadev.unicalendar.domain.model.CalendarEvent.courseKey] values picked by the user. */
    var customProgramCourses: Set<String>
        get() = prefs.getStringSet(KEY_CUSTOM_PROGRAM_COURSES, emptySet())?.toSet().orEmpty()
        set(value) {
            prefs.edit().putStringSet(KEY_CUSTOM_PROGRAM_COURSES, value.toSet()).apply()
        }

    var notificationSettings: NotificationSettings
        get() {
            val modeName = prefs.getString(KEY_NOTIF_SOUND_MODE, NotificationSoundMode.DEFAULT.name)
                ?: NotificationSoundMode.DEFAULT.name
            val mode = try {
                NotificationSoundMode.valueOf(modeName)
            } catch (_: Exception) {
                NotificationSoundMode.DEFAULT
            }
            val lead = prefs.getInt(KEY_NOTIF_LEAD_MINUTES, NotificationSettings.DEFAULT_LEAD_MINUTES)
                .coerceIn(NotificationSettings.MIN_LEAD_MINUTES, NotificationSettings.MAX_LEAD_MINUTES)
            return NotificationSettings(
                enabled = prefs.getBoolean(KEY_NOTIF_ENABLED, false),
                leadMinutes = lead,
                soundMode = mode,
                customSoundUri = prefs.getString(KEY_NOTIF_SOUND_URI, null),
                customSoundName = prefs.getString(KEY_NOTIF_SOUND_NAME, null)
            )
        }
        set(value) {
            prefs.edit()
                .putBoolean(KEY_NOTIF_ENABLED, value.enabled)
                .putInt(
                    KEY_NOTIF_LEAD_MINUTES,
                    value.leadMinutes.coerceIn(NotificationSettings.MIN_LEAD_MINUTES, NotificationSettings.MAX_LEAD_MINUTES)
                )
                .putString(KEY_NOTIF_SOUND_MODE, value.soundMode.name)
                .putString(KEY_NOTIF_SOUND_URI, value.customSoundUri)
                .putString(KEY_NOTIF_SOUND_NAME, value.customSoundName)
                .apply()
        }

    /** Active AlarmManager request codes tracked so stale reminders can be cancelled cleanly. */
    var scheduledAlarmIds: Set<Int>
        get() = prefs.getStringSet(KEY_SCHEDULED_ALARM_IDS, emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            .orEmpty()
        set(value) {
            prefs.edit()
                .putStringSet(KEY_SCHEDULED_ALARM_IDS, value.map { it.toString() }.toSet())
                .apply()
        }

    companion object {
        private const val PREFS_NAME = "unicalendar_user_prefs"
        private const val KEY_SELECTED_SEMESTER = "key_selected_semester"
        private const val KEY_INCLUDE_PDE = "key_include_pde"
        private const val KEY_HAS_COMPLETED_ONBOARDING = "key_has_completed_onboarding"
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_DISPLAY_LAYOUT_MODE = "key_display_layout_mode"
        private const val KEY_APP_LANGUAGE = "key_app_language"
        private const val KEY_CALENDAR_VIEW_MODE = "key_calendar_view_mode"
        private const val KEY_LAST_SYNC_MILLIS = "key_last_sync_millis"
        private const val KEY_LAST_SYNC_LABEL = "key_last_sync_label"
        private const val KEY_CUSTOM_PROGRAM_ENABLED = "key_custom_program_enabled"
        private const val KEY_CUSTOM_PROGRAM_COURSES = "key_custom_program_courses"
        private const val KEY_NOTIF_ENABLED = "key_notif_enabled"
        private const val KEY_NOTIF_LEAD_MINUTES = "key_notif_lead_minutes"
        private const val KEY_NOTIF_SOUND_MODE = "key_notif_sound_mode"
        private const val KEY_NOTIF_SOUND_URI = "key_notif_sound_uri"
        private const val KEY_NOTIF_SOUND_NAME = "key_notif_sound_name"
        private const val KEY_SCHEDULED_ALARM_IDS = "key_scheduled_alarm_ids"
    }
}
