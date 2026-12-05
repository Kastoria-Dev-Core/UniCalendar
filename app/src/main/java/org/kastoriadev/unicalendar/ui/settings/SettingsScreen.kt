package org.kastoriadev.unicalendar.ui.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.kastoriadev.unicalendar.BuildConfig
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.domain.model.AppLanguage
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.DisplayLayoutMode
import org.kastoriadev.unicalendar.domain.model.NotificationSettings
import org.kastoriadev.unicalendar.domain.model.NotificationSoundMode
import org.kastoriadev.unicalendar.domain.model.ThemeMode
import org.kastoriadev.unicalendar.ui.calendar.CourseOption
import org.kastoriadev.unicalendar.ui.calendar.components.SemesterSelectPromptDialog
import org.kastoriadev.unicalendar.ui.calendar.components.semesterLabel
import org.kastoriadev.unicalendar.ui.common.uppercaseFor
import org.kastoriadev.unicalendar.ui.theme.BackgroundDark
import org.kastoriadev.unicalendar.ui.theme.BackgroundLight
import org.kastoriadev.unicalendar.ui.theme.BluePrimary
import org.kastoriadev.unicalendar.ui.theme.LocalIsDarkTheme
import org.kastoriadev.unicalendar.ui.theme.PrimaryDark
import org.kastoriadev.unicalendar.ui.theme.SurfaceDark
import org.kastoriadev.unicalendar.ui.theme.SurfaceLight
import org.kastoriadev.unicalendar.ui.theme.TertiaryDark
import org.kastoriadev.unicalendar.ui.theme.TertiaryLight

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    displayLayoutMode: DisplayLayoutMode,
    appLanguage: AppLanguage,
    selectedSemester: String?,
    includePde: Boolean,
    customProgramEnabled: Boolean = false,
    customProgramCourses: Set<String> = emptySet(),
    availableCourses: List<CourseOption> = emptyList(),
    notificationSettings: NotificationSettings = NotificationSettings(),
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDisplayLayoutModeChange: (DisplayLayoutMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onSemesterConfirmed: (semester: String, includePde: Boolean) -> Unit,
    onIncludePdeChange: (Boolean) -> Unit,
    onCustomProgramEnabledChange: (Boolean) -> Unit = {},
    onSaveCustomProgram: (Set<String>) -> Unit = {},
    onNotificationsEnabledChange: (Boolean) -> Unit = {},
    onNotificationLeadMinutesChange: (Int) -> Unit = {},
    onNotificationSoundModeChange: (NotificationSoundMode) -> Unit = {},
    onCustomNotificationSoundSelected: (uri: String, name: String) -> Unit = { _, _ -> },
    onImportCustomAudioFile: (uri: Uri, onResult: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onSendTestNotification: () -> Boolean = { false },
    onClearAllSchedules: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirmationDialog by rememberSaveable { mutableStateOf(false) }
    var showSemesterDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomProgramPicker by rememberSaveable { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.APPEARANCE) }
    val colors = MaterialTheme.colorScheme

    if (showCustomProgramPicker) {
        BackHandler { showCustomProgramPicker = false }
    }

    AnimatedContent(
        targetState = showCustomProgramPicker,
        transitionSpec = {
            val direction = if (targetState) 1 else -1
            (slideInHorizontally(tween(240)) { width -> direction * width / 6 } + fadeIn(tween(240))) togetherWith
                (slideOutHorizontally(tween(180)) { width -> -direction * width / 6 } + fadeOut(tween(180)))
        },
        label = "CustomProgramTransition"
    ) { pickingCustomProgram ->
        if (pickingCustomProgram) {
            CustomProgramScreen(
                availableCourses = availableCourses,
                initialSelectedKeys = customProgramCourses,
                onBack = { showCustomProgramPicker = false },
                onSave = { picked ->
                    onSaveCustomProgram(picked)
                    showCustomProgramPicker = false
                },
                modifier = modifier
            )
            return@AnimatedContent
        }

        val selectedCoursePreview = remember(availableCourses, customProgramCourses) {
            availableCourses.filter { it.key in customProgramCourses }
        }

        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = colors.background,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.settings_title),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.btn_back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.background
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                SettingsTabSwitcher(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "SettingsTabTransition",
                    modifier = Modifier.weight(1f)
                ) { activeTab ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        when (activeTab) {
                            SettingsTab.APPEARANCE -> {
                                // Theme & Calendar Layout
                                SettingsGroup(title = stringResource(R.string.tab_appearance)) {
                                    SettingsBubble {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_section_theme),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.onSurface
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .selectableGroup(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                ThemePreviewTile(
                                                    label = stringResource(R.string.theme_light),
                                                    selected = themeMode == ThemeMode.LIGHT,
                                                    mode = ThemeMode.LIGHT,
                                                    onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                ThemePreviewTile(
                                                    label = stringResource(R.string.theme_dark),
                                                    selected = themeMode == ThemeMode.DARK,
                                                    mode = ThemeMode.DARK,
                                                    onClick = { onThemeModeChange(ThemeMode.DARK) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                ThemePreviewTile(
                                                    label = stringResource(R.string.theme_system),
                                                    selected = themeMode == ThemeMode.SYSTEM,
                                                    mode = ThemeMode.SYSTEM,
                                                    onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    SettingsBubble {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_section_layout),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.onSurface
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .selectableGroup(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                LayoutPreviewTile(
                                                    title = stringResource(R.string.layout_split),
                                                    description = stringResource(R.string.layout_split_desc),
                                                    selected = displayLayoutMode == DisplayLayoutMode.SPLIT,
                                                    isFullScreen = false,
                                                    onClick = { onDisplayLayoutModeChange(DisplayLayoutMode.SPLIT) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                LayoutPreviewTile(
                                                    title = stringResource(R.string.layout_fullscreen),
                                                    description = stringResource(R.string.layout_fullscreen_desc),
                                                    selected = displayLayoutMode == DisplayLayoutMode.FULLSCREEN,
                                                    isFullScreen = true,
                                                    onClick = { onDisplayLayoutModeChange(DisplayLayoutMode.FULLSCREEN) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Language
                                SettingsGroup(title = stringResource(R.string.settings_section_language)) {
                                    SettingsBubble {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp)
                                                .selectableGroup(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            LanguagePill(
                                                label = stringResource(R.string.lang_el),
                                                selected = appLanguage == AppLanguage.GREEK,
                                                onClick = { onLanguageChange(AppLanguage.GREEK) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            LanguagePill(
                                                label = stringResource(R.string.lang_en),
                                                selected = appLanguage == AppLanguage.ENGLISH,
                                                onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }

                            SettingsTab.SCHEDULE -> {
                                // Semester & Custom Program — each in its own airy bubble
                                SettingsGroup(title = stringResource(R.string.settings_section_semester)) {
                                    SettingsBubble {
                                        Column(modifier = Modifier.padding(20.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(colors.primaryContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.School,
                                                        contentDescription = null,
                                                        tint = colors.onPrimaryContainer,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.settings_current_semester),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.onSurfaceVariant
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = if (customProgramEnabled && customProgramCourses.isNotEmpty()) {
                                                            stringResource(R.string.settings_custom_program_active)
                                                        } else {
                                                            semesterLabel(selectedSemester)
                                                        },
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.onSurface
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                FilledTonalButton(
                                                    onClick = { showSemesterDialog = true },
                                                    shape = CircleShape,
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                                ) {
                                                    Text(text = stringResource(R.string.btn_change))
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(16.dp))
                                            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)
                                            Spacer(modifier = Modifier.height(10.dp))

                                            val pdeImplied = selectedSemester == CalendarEvent.SEMESTER_PDE
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .toggleable(
                                                        value = includePde || pdeImplied,
                                                        enabled = !pdeImplied,
                                                        role = Role.Switch,
                                                        onValueChange = onIncludePdeChange
                                                    )
                                                    .padding(vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.settings_include_pde),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = colors.onSurface.copy(alpha = if (pdeImplied) 0.5f else 1f)
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = stringResource(R.string.dialog_select_semester_pde_desc),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.onSurfaceVariant
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Switch(
                                                    checked = includePde || pdeImplied,
                                                    enabled = !pdeImplied,
                                                    onCheckedChange = null
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Dedicated airy bubble for Custom Multi-Semester Program
                                    SettingsBubble {
                                        Column(modifier = Modifier.padding(20.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(colors.tertiaryContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Tune,
                                                        contentDescription = null,
                                                        tint = colors.onTertiaryContainer,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.settings_custom_program_title),
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.onSurface
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = if (customProgramCourses.isNotEmpty()) {
                                                            pluralStringResource(
                                                                R.plurals.count_selected_courses,
                                                                customProgramCourses.size,
                                                                customProgramCourses.size
                                                            )
                                                        } else {
                                                            stringResource(R.string.settings_custom_program_desc)
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.onSurfaceVariant
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                FilledTonalButton(
                                                    onClick = { showCustomProgramPicker = true },
                                                    shape = CircleShape,
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(
                                                            if (customProgramCourses.isNotEmpty()) R.string.btn_edit
                                                            else R.string.btn_choose_courses
                                                        )
                                                    )
                                                }
                                            }

                                            if (selectedCoursePreview.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(14.dp))
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    selectedCoursePreview.take(4).forEach { course ->
                                                        Text(
                                                            text = course.title,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .background(colors.surfaceContainerLow)
                                                                .border(0.75.dp, colors.outlineVariant, CircleShape)
                                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    if (selectedCoursePreview.size > 4) {
                                                        Text(
                                                            text = "+${selectedCoursePreview.size - 4}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.primary,
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .background(colors.primaryContainer)
                                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            if (customProgramCourses.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(14.dp))
                                                HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)
                                                Spacer(modifier = Modifier.height(10.dp))

                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .toggleable(
                                                            value = customProgramEnabled,
                                                            role = Role.Switch,
                                                            onValueChange = onCustomProgramEnabledChange
                                                        )
                                                        .padding(vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.settings_custom_program_active),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = colors.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(14.dp))
                                                    Switch(
                                                        checked = customProgramEnabled,
                                                        onCheckedChange = null
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            SettingsTab.NOTIFICATIONS -> {
                                NotificationsSettingsContent(
                                    settings = notificationSettings,
                                    onEnabledChange = onNotificationsEnabledChange,
                                    onLeadMinutesChange = onNotificationLeadMinutesChange,
                                    onSoundModeChange = onNotificationSoundModeChange,
                                    onCustomSoundSelected = onCustomNotificationSoundSelected,
                                    onImportCustomAudioFile = onImportCustomAudioFile,
                                    onSendTestNotification = onSendTestNotification
                                )
                            }

                            SettingsTab.DATA -> {
                                // Data Management — calm, minimal bubble matching every other section
                                SettingsGroup(title = stringResource(R.string.settings_section_data)) {
                                    SettingsBubble {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(role = Role.Button) { showClearConfirmationDialog = true }
                                                .padding(horizontal = 20.dp, vertical = 18.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.surfaceContainerLow),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = colors.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(R.string.btn_clear_all_schedules),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.onSurface
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = stringResource(R.string.desc_clear_all_schedules),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            TextButton(
                                                onClick = { showClearConfirmationDialog = true },
                                                colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.btn_clear_short),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                // About
                                SettingsGroup(title = stringResource(R.string.tab_about)) {
                                    SettingsBubble {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Image(
                                                    painter = painterResource(R.drawable.ic_app_logo),
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .size(38.dp)
                                                        .clip(RoundedCornerShape(11.dp))
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    text = stringResource(R.string.app_name),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.onPrimaryContainer,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(colors.primaryContainer)
                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }

                                            Text(
                                                text = stringResource(R.string.about_built_by),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.onSurface
                                            )

                                            Text(
                                                text = stringResource(R.string.about_org_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant
                                            )

                                            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)

                                            Text(
                                                text = stringResource(R.string.about_disclaimer_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant
                                            )

                                            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)

                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = stringResource(R.string.about_libraries_title),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.onSurfaceVariant
                                                )
                                                Text(
                                                    text = stringResource(R.string.about_libraries_desc),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            }
        }

        if (showSemesterDialog) {
            SemesterSelectPromptDialog(
                currentSemester = selectedSemester,
                currentIncludePde = includePde,
                canDismiss = true,
                onDismiss = { showSemesterDialog = false },
                onSemesterConfirmed = { semester, pde ->
                    showSemesterDialog = false
                    onSemesterConfirmed(semester, pde)
                }
            )
        }

        if (showClearConfirmationDialog) {
            AlertDialog(
                onDismissRequest = { showClearConfirmationDialog = false },
                shape = RoundedCornerShape(24.dp),
                containerColor = colors.surface,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = stringResource(R.string.dialog_clear_all_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.dialog_clear_all_desc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        shape = CircleShape,
                        onClick = {
                            showClearConfirmationDialog = false
                            onClearAllSchedules()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.error)
                    ) {
                        Text(text = stringResource(R.string.btn_clear_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirmationDialog = false }) {
                        Text(text = stringResource(R.string.btn_cancel))
                    }
                }
            )
        }
    }
}

private enum class SettingsTab {
    APPEARANCE,
    SCHEDULE,
    NOTIFICATIONS,
    DATA
}

private data class SettingsCategorySpec(
    val tab: SettingsTab,
    val labelRes: Int,
    val icon: ImageVector
)

@Composable
private fun SettingsTabSwitcher(
    selectedTab: SettingsTab,
    onTabSelected: (SettingsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val categories = remember {
        listOf(
            SettingsCategorySpec(SettingsTab.APPEARANCE, R.string.tab_appearance, Icons.Rounded.Palette),
            SettingsCategorySpec(SettingsTab.SCHEDULE, R.string.tab_schedule, Icons.Rounded.School),
            SettingsCategorySpec(SettingsTab.NOTIFICATIONS, R.string.tab_notifications, Icons.Rounded.NotificationsNone),
            SettingsCategorySpec(SettingsTab.DATA, R.string.tab_data, Icons.Rounded.Storage)
        )
    }

    LazyRow(
        modifier = modifier.selectableGroup(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories, key = { it.tab.name }) { spec ->
            val selected = spec.tab == selectedTab
            val bg by animateColorAsState(
                targetValue = if (selected) colors.primary else colors.surface,
                animationSpec = tween(160),
                label = "SettingsCatBg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                animationSpec = tween(160),
                label = "SettingsCatFg"
            )
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .then(
                        if (!selected) Modifier.border(
                            1.dp,
                            colors.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.8f),
                            CircleShape
                        ) else Modifier
                    )
                    .semantics {
                        this.selected = selected
                        role = Role.Tab
                    }
                    .clickable { onTabSelected(spec.tab) }
                    .padding(horizontal = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = stringResource(spec.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title.uppercaseFor(locale),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                letterSpacing = 1.sp
            ),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp)
        )
        content()
    }
}

/** Spacious rounded bubble container with a crisp subtle outline. */
@Composable
internal fun SettingsBubble(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.8f)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 0.75.dp),
        content = content
    )
}

@Composable
private fun ThemePreviewTile(
    label: String,
    selected: Boolean,
    mode: ThemeMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant,
        animationSpec = tween(160),
        label = "ThemeTileBorder"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primaryContainer.copy(alpha = 0.35f) else colors.surfaceContainerLow)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(16.dp))
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            }
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(0.5.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
        ) {
            when (mode) {
                ThemeMode.LIGHT -> MiniThemeSwatch(
                    canvas = BackgroundLight,
                    card = SurfaceLight,
                    accent = BluePrimary,
                    gold = TertiaryLight
                )
                ThemeMode.DARK -> MiniThemeSwatch(
                    canvas = BackgroundDark,
                    card = SurfaceDark,
                    accent = PrimaryDark,
                    gold = TertiaryDark
                )
                ThemeMode.SYSTEM -> Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        MiniThemeSwatch(
                            canvas = BackgroundLight,
                            card = SurfaceLight,
                            accent = BluePrimary,
                            gold = TertiaryLight
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        MiniThemeSwatch(
                            canvas = BackgroundDark,
                            card = SurfaceDark,
                            accent = PrimaryDark,
                            gold = TertiaryDark
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MiniThemeSwatch(
    canvas: Color,
    card: Color,
    accent: Color,
    gold: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 16.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(gold)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(4.dp))
                .background(card)
        )
    }
}

@Composable
private fun LayoutPreviewTile(
    title: String,
    description: String,
    selected: Boolean,
    isFullScreen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant,
        animationSpec = tween(160),
        label = "LayoutTileBorder"
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primaryContainer.copy(alpha = 0.35f) else colors.surfaceContainerLow)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(16.dp))
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            }
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.background)
                .border(0.5.dp, colors.outlineVariant, RoundedCornerShape(10.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isFullScreen) {
                repeat(3) { rowIndex ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        repeat(4) { colIndex ->
                            val highlighted = rowIndex == 1 && colIndex == 2
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        if (highlighted) colors.primary.copy(alpha = 0.35f)
                                        else colors.surface
                                    )
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1.1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surface)
                        .padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 16.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(colors.primary.copy(alpha = 0.45f))
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.5f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.surface)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .weight(0.5f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.surface)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LanguagePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.surfaceContainerLow,
        animationSpec = tween(160),
        label = "LanguagePillBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurface,
        animationSpec = tween(160),
        label = "LanguagePillFg"
    )
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg
        )
    }
}
