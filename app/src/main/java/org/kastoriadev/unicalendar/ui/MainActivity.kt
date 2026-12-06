package org.kastoriadev.unicalendar.ui

import android.content.ContentResolver
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.kastoriadev.unicalendar.UniCalendarApp
import org.kastoriadev.unicalendar.domain.model.ThemeMode
import org.kastoriadev.unicalendar.ui.calendar.CalendarScreen
import org.kastoriadev.unicalendar.ui.calendar.CalendarViewModel
import org.kastoriadev.unicalendar.ui.common.ErrorReportDialog
import org.kastoriadev.unicalendar.ui.common.StartupLoadingScreen
import org.kastoriadev.unicalendar.ui.settings.SettingsScreen
import org.kastoriadev.unicalendar.ui.theme.UniCalendarTheme
import org.kastoriadev.unicalendar.ui.theme.windowBackgroundColor
import org.kastoriadev.unicalendar.util.CrashLog
import org.kastoriadev.unicalendar.util.LocaleHelper

class MainActivity : ComponentActivity() {

    private val viewModel: CalendarViewModel by viewModels {
        val app = application as UniCalendarApp
        CalendarViewModel.Factory(
            repository = app.eventRepository,
            syncManager = app.syncManager,
            userPreferences = app.userPreferences,
            lastCrash = CrashLog.consume(app),
            notificationScheduler = app.notificationManager
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val startsDark = when ((application as UniCalendarApp).userPreferences.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemDark
        }
        applyWindowTheme(startsDark)

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val context = LocalContext.current
            val localizedContext = remember(uiState.appLanguage, context) {
                LocaleHelper.applyLanguage(context, uiState.appLanguage)
            }

            val isDarkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Status/navigation bar icons follow the app's theme, not the system one.
            DisposableEffect(isDarkTheme) {
                applyWindowTheme(isDarkTheme)
                onDispose {}
            }

            LaunchedEffect(Unit) {
                viewModel.syncIfNeededOnStartup()
                if (uiState.showStartupSplash) {
                    delay(STARTUP_SPLASH_MILLIS)
                    viewModel.onStartupSplashFinished()
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration
            ) {
                UniCalendarTheme(darkTheme = isDarkTheme) {
                    AnimatedContent(
                        targetState = uiState.showStartupSplash,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(350)) togetherWith fadeOut(animationSpec = tween(280))
                        },
                        label = "StartupSplashTransition"
                    ) { showSplash ->
                        if (showSplash) {
                            StartupLoadingScreen()
                        } else {
                            AnimatedContent(
                                targetState = uiState.showSettingsScreen,
                                transitionSpec = {
                                    val direction = if (targetState) 1 else -1
                                    (slideInHorizontally(tween(260)) { width -> direction * width / 6 } + fadeIn(tween(260))) togetherWith
                                        (slideOutHorizontally(tween(200)) { width -> -direction * width / 6 } + fadeOut(tween(200)))
                                },
                                label = "SettingsTransition"
                            ) { showSettings ->
                                if (showSettings) {
                                    BackHandler(onBack = viewModel::dismissSettings)
                                    SettingsScreen(
                                        themeMode = uiState.themeMode,
                                        displayLayoutMode = uiState.displayLayoutMode,
                                        appLanguage = uiState.appLanguage,
                                        selectedSemester = uiState.selectedSemester,
                                        includePde = uiState.includePde,
                                        customProgramEnabled = uiState.customProgramEnabled,
                                        customProgramCourses = uiState.customProgramCourses,
                                        availableCourses = uiState.availableCourses,
                                        notificationSettings = uiState.notificationSettings,
                                        lastSyncedAt = uiState.lastSyncedAt,
                                        lastSyncLabel = uiState.lastSyncLabel,
                                        isSyncing = uiState.isSyncing,
                                        onBack = viewModel::dismissSettings,
                                        onThemeModeChange = viewModel::setThemeMode,
                                        onDisplayLayoutModeChange = viewModel::setDisplayLayoutMode,
                                        onLanguageChange = viewModel::setAppLanguage,
                                        onSemesterConfirmed = viewModel::onSemesterConfirmed,
                                        onIncludePdeChange = viewModel::setIncludePde,
                                        onCustomProgramEnabledChange = viewModel::setCustomProgramEnabled,
                                        onSaveCustomProgram = viewModel::saveCustomProgram,
                                        onNotificationsEnabledChange = viewModel::setNotificationsEnabled,
                                        onNotificationLeadMinutesChange = viewModel::setNotificationLeadMinutes,
                                        onNotificationSoundModeChange = viewModel::setNotificationSoundMode,
                                        onCustomNotificationSoundSelected = viewModel::setCustomNotificationSound,
                                        onImportCustomAudioFile = ::importCustomNotificationSound,
                                        onSendTestNotification = viewModel::sendTestNotification,
                                        onSyncNow = { viewModel.syncFromUniversity(null) },
                                        onResetPreferences = viewModel::resetPreferences,
                                        onClearAllSchedules = viewModel::clearAllSchedules
                                    )
                                } else {
                                    CalendarScreen(
                                        uiState = uiState,
                                        onViewModeChange = viewModel::setViewMode,
                                        onSemesterFilterChange = viewModel::setSemesterFilter,
                                        onSelectCustomProgram = { viewModel.setCustomProgramEnabled(true) },
                                        onOpenSettings = viewModel::openSettings,
                                        onDismissSemesterPrompt = viewModel::dismissSemesterPrompt,
                                        onSemesterConfirmed = viewModel::onSemesterConfirmed,
                                        onDateSelected = viewModel::onDateSelected,
                                        onDismissDayDetailsSheet = viewModel::dismissDayDetailsSheet,
                                        onPreviousMonth = viewModel::onPreviousMonth,
                                        onNextMonth = viewModel::onNextMonth,
                                        onPreviousWeek = viewModel::onPreviousWeek,
                                        onNextWeek = viewModel::onNextWeek,
                                        onTodayClick = viewModel::onTodaySelected,
                                        onSetAddDialogVisible = viewModel::setAddDialogVisible,
                                        onSetSyncDialogVisible = viewModel::setSyncDialogVisible,
                                        onEditNoteClick = viewModel::onEditNoteClick,
                                        onDismissNoteDialog = viewModel::onDismissNoteDialog,
                                        onSaveNotes = viewModel::onSaveNotes,
                                        onAddEvent = viewModel::addEvent,
                                        onDeleteEvent = viewModel::deleteEvent,
                                        onSyncFromUniversity = viewModel::syncFromUniversity,
                                        onFileSelected = ::importFile,
                                        onMessageAction = viewModel::onMessageAction,
                                        onUserMessageShown = viewModel::onUserMessageShown
                                    )
                                }
                            }
                        }
                    }

                    // Over whichever screen is open, but never over the splash.
                    val errorReport = uiState.errorReport
                    if (errorReport != null && !uiState.showStartupSplash) {
                        ErrorReportDialog(report = errorReport, onDismiss = viewModel::onErrorReportDismissed)
                    }
                }
            }
        }
    }

    private fun applyWindowTheme(dark: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(DARK_NAVIGATION_SCRIM)
            } else {
                SystemBarStyle.light(LIGHT_NAVIGATION_SCRIM, DARK_NAVIGATION_SCRIM)
            }
        )
        // Shown before Compose draws its first frame; avoids a white flash in dark theme.
        window.setBackgroundDrawable(ColorDrawable(windowBackgroundColor(dark).toArgb()))
    }

    /** Reads the picked file on a background thread; only the application's resolver is captured. */
    private fun importFile(uri: Uri, targetSemester: String?) {
        val resolver = applicationContext.contentResolver
        viewModel.importFile(
            openStream = { resolver.openInputStream(uri) },
            fileName = { queryFileName(resolver, uri) },
            targetSemester = targetSemester
        )
    }

    /** Copies a user-picked audio file into app storage so Android notification channels can play it. */
    private fun importCustomNotificationSound(uri: Uri, onResult: (Boolean) -> Unit) {
        val app = application as UniCalendarApp
        val resolver = applicationContext.contentResolver
        lifecycleScope.launch {
            val imported = withContext(Dispatchers.IO) {
                val displayName = queryFileName(resolver, uri)
                app.notificationManager.importCustomAudioFile(uri, displayName)
            }
            if (imported != null) {
                viewModel.setCustomNotificationSound(imported.first, imported.second)
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    private companion object {
        const val STARTUP_SPLASH_MILLIS = 320L

        // Same scrims androidx.activity uses for three-button navigation bars.
        val LIGHT_NAVIGATION_SCRIM = Color.argb(0xe6, 0xF5, 0xF4, 0xF0)
        val DARK_NAVIGATION_SCRIM = Color.argb(0x99, 0x0D, 0x10, 0x16)

        fun queryFileName(resolver: ContentResolver, uri: Uri): String? {
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) return cursor.getString(index)
                    }
                }
            }
            return uri.lastPathSegment
        }
    }
}
