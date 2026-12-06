package org.kastoriadev.unicalendar.ui.calendar

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.DisplayLayoutMode
import org.kastoriadev.unicalendar.domain.model.EventType
import org.kastoriadev.unicalendar.ui.calendar.components.AddEventDialog
import org.kastoriadev.unicalendar.ui.calendar.components.DayDetailsSheet
import org.kastoriadev.unicalendar.ui.calendar.components.DaysOfWeekHeader
import org.kastoriadev.unicalendar.ui.calendar.components.EditNoteDialog
import org.kastoriadev.unicalendar.ui.calendar.components.EventList
import org.kastoriadev.unicalendar.ui.calendar.components.LessonNotesSection
import org.kastoriadev.unicalendar.ui.calendar.components.MonthGrid
import org.kastoriadev.unicalendar.ui.calendar.components.MonthHeader
import org.kastoriadev.unicalendar.ui.calendar.components.SemesterFilterRow
import org.kastoriadev.unicalendar.ui.calendar.components.SemesterSelectPromptDialog
import org.kastoriadev.unicalendar.ui.calendar.components.SyncScheduleDialog
import org.kastoriadev.unicalendar.ui.calendar.components.WeekGrid
import org.kastoriadev.unicalendar.ui.calendar.components.WeekHeader
import org.kastoriadev.unicalendar.ui.common.RotatingSyncLoading
import org.kastoriadev.unicalendar.ui.theme.LocalIsDarkTheme
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    uiState: CalendarUiState,
    onViewModeChange: (CalendarViewMode) -> Unit,
    onSemesterFilterChange: (String?) -> Unit,
    onSelectCustomProgram: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onDismissSemesterPrompt: () -> Unit,
    onSemesterConfirmed: (semester: String, includePde: Boolean) -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onDismissDayDetailsSheet: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onTodayClick: () -> Unit,
    onSetAddDialogVisible: (Boolean) -> Unit,
    onSetSyncDialogVisible: (Boolean) -> Unit,
    onEditNoteClick: (CalendarEvent) -> Unit,
    onDismissNoteDialog: () -> Unit,
    onSaveNotes: (Long, String) -> Unit,
    onAddEvent: (
        title: String,
        description: String,
        location: String,
        semester: String,
        startTime: LocalDateTime,
        endTime: LocalDateTime,
        type: EventType
    ) -> Unit,
    onDeleteEvent: (CalendarEvent) -> Unit,
    onSyncFromUniversity: (targetSemester: String?) -> Unit,
    onFileSelected: (uri: Uri, targetSemester: String?) -> Unit,
    onMessageAction: (MessageAction) -> Unit,
    onUserMessageShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val openSyncDialog = { onSetSyncDialogVisible(true) }
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current

    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = message.text.asString(context),
            actionLabel = message.action?.let { context.getString(R.string.action_undo) },
            duration = if (message.action != null) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            message.action?.let(onMessageAction)
        }
        onUserMessageShown()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { AppBarTitle() },
                actions = {
                    ViewModeToggle(
                        viewMode = uiState.viewMode,
                        onViewModeChange = onViewModeChange,
                        modifier = Modifier.padding(end = 4.dp)
                    )

                    if (uiState.isSyncing) {
                        RotatingSyncLoading(
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .size(24.dp)
                        )
                    } else {
                        IconButton(onClick = openSyncDialog) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = stringResource(R.string.action_sync),
                                tint = colors.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                            tint = colors.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onSetAddDialogVisible(true) },
                shape = RoundedCornerShape(16.dp),
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 3.dp,
                    pressedElevation = 6.dp
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.action_add_event)
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isFullScreen = uiState.displayLayoutMode == DisplayLayoutMode.FULLSCREEN
            // Wide landscape screens put the calendar and the day's details side by side.
            val sideBySide = !isFullScreen && maxWidth > maxHeight && maxWidth >= 600.dp

            Column(modifier = Modifier.fillMaxSize()) {
                SemesterFilterRow(
                    selectedSemester = uiState.selectedSemester,
                    onSemesterSelected = onSemesterFilterChange,
                    hasCustomProgram = uiState.customProgramCourses.isNotEmpty(),
                    isCustomProgramActive = uiState.customProgramEnabled,
                    onCustomProgramSelected = onSelectCustomProgram
                )

                val calendarPane: @Composable ColumnScope.(fillHeight: Boolean) -> Unit = { fillHeight ->
                    when (uiState.viewMode) {
                        CalendarViewMode.MONTH -> {
                            MonthHeader(
                                currentMonth = uiState.currentMonth,
                                onPreviousMonth = onPreviousMonth,
                                onNextMonth = onNextMonth,
                                onTodayClick = onTodayClick
                            )
                            if (isFullScreen) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    color = colors.surface,
                                    border = if (isDark) BorderStroke(0.5.dp, colors.outlineVariant) else null,
                                    shadowElevation = if (isDark) 0.dp else 1.dp
                                ) {
                                    Column(modifier = Modifier.fillMaxSize().padding(vertical = 4.dp)) {
                                        DaysOfWeekHeader()
                                        MonthGrid(
                                            currentMonth = uiState.currentMonth,
                                            selectedDate = uiState.selectedDate,
                                            eventsMap = uiState.monthEvents,
                                            onDateClick = onDateSelected,
                                            isFullScreen = true,
                                            onPreviousMonth = onPreviousMonth,
                                            onNextMonth = onNextMonth,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (fillHeight) Modifier.weight(1f) else Modifier)
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    color = colors.surface,
                                    border = if (isDark) BorderStroke(0.5.dp, colors.outlineVariant) else null,
                                    shadowElevation = if (isDark) 0.dp else 1.dp
                                ) {
                                    Column(
                                        modifier = (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                                            .padding(top = 4.dp, bottom = 8.dp)
                                    ) {
                                        DaysOfWeekHeader()
                                        MonthGrid(
                                            currentMonth = uiState.currentMonth,
                                            selectedDate = uiState.selectedDate,
                                            eventsMap = uiState.monthEvents,
                                            onDateClick = onDateSelected,
                                            isFullScreen = false,
                                            onPreviousMonth = onPreviousMonth,
                                            onNextMonth = onNextMonth,
                                            modifier = if (fillHeight) Modifier.weight(1f) else Modifier
                                        )
                                    }
                                }
                            }
                        }
                        CalendarViewMode.WEEK -> {
                            WeekHeader(
                                weekStart = uiState.currentWeekStart,
                                onPreviousWeek = onPreviousWeek,
                                onNextWeek = onNextWeek,
                                onTodayClick = onTodayClick
                            )
                            WeekGrid(
                                weekStart = uiState.currentWeekStart,
                                selectedDate = uiState.selectedDate,
                                eventsMap = uiState.monthEvents,
                                onDateClick = onDateSelected,
                                // In side-by-side mode the day columns stretch to the pane height.
                                isFullScreen = isFullScreen || fillHeight,
                                onPreviousWeek = onPreviousWeek,
                                onNextWeek = onNextWeek,
                                modifier = if (fillHeight) Modifier.fillMaxWidth().weight(1f) else Modifier
                            )
                        }
                    }
                }

                val detailsPane: @Composable (Modifier) -> Unit = { paneModifier ->
                    when (uiState.viewMode) {
                        CalendarViewMode.MONTH -> EventList(
                            selectedDate = uiState.selectedDate,
                            events = uiState.selectedDateEvents,
                            hasAnyEvents = uiState.hasAnyEvents,
                            onEditNoteClick = onEditNoteClick,
                            onDeleteEvent = onDeleteEvent,
                            onSyncClick = openSyncDialog,
                            modifier = paneModifier
                        )
                        CalendarViewMode.WEEK -> LessonNotesSection(
                            selectedDate = uiState.selectedDate,
                            events = uiState.selectedDateEvents,
                            hasAnyEvents = uiState.hasAnyEvents,
                            onEditNoteClick = onEditNoteClick,
                            onDeleteEvent = onDeleteEvent,
                            onSyncClick = openSyncDialog,
                            modifier = paneModifier
                        )
                    }
                }

                when {
                    isFullScreen -> calendarPane(true)
                    sideBySide -> Row(modifier = Modifier.weight(1f)) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            calendarPane(true)
                        }
                        VerticalDivider(
                            thickness = 0.5.dp,
                            color = colors.outlineVariant.copy(alpha = 0.7f)
                        )
                        detailsPane(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    else -> {
                        calendarPane(false)
                        Spacer(modifier = Modifier.height(6.dp))
                        detailsPane(Modifier.weight(1f))
                    }
                }
            }
        }

        // Day details (tapping a day in full-screen mode)
        if (uiState.showDayDetailsSheet && uiState.displayLayoutMode == DisplayLayoutMode.FULLSCREEN) {
            DayDetailsSheet(
                selectedDate = uiState.selectedDate,
                events = uiState.selectedDateEvents,
                hasAnyEvents = uiState.hasAnyEvents,
                onEditNoteClick = onEditNoteClick,
                onDeleteEvent = onDeleteEvent,
                onSyncClick = openSyncDialog,
                onAddEventClick = {
                    onDismissDayDetailsSheet()
                    onSetAddDialogVisible(true)
                },
                onDismiss = onDismissDayDetailsSheet
            )
        }

        // Semester prompt (first launch)
        if (uiState.showSemesterPrompt) {
            SemesterSelectPromptDialog(
                currentSemester = uiState.selectedSemester,
                currentIncludePde = uiState.includePde,
                canDismiss = uiState.canDismissSemesterPrompt,
                onDismiss = onDismissSemesterPrompt,
                onSemesterConfirmed = onSemesterConfirmed
            )
        }

        if (uiState.showAddDialog) {
            AddEventDialog(
                selectedDate = uiState.selectedDate,
                initialSemester = uiState.selectedSemester.orEmpty(),
                onDismiss = { onSetAddDialogVisible(false) },
                onConfirm = onAddEvent
            )
        }

        if (uiState.showSyncDialog) {
            SyncScheduleDialog(
                lastSyncedAt = uiState.lastSyncedAt,
                lastSyncLabel = uiState.lastSyncLabel,
                isSyncing = uiState.isSyncing,
                onDismiss = { onSetSyncDialogVisible(false) },
                onSyncFromUniversity = onSyncFromUniversity,
                onFileSelected = onFileSelected
            )
        }

        uiState.selectedEventForNotes?.let { event ->
            EditNoteDialog(
                event = event,
                onDismiss = onDismissNoteDialog,
                onSaveNotes = onSaveNotes
            )
        }
    }
}

@Composable
private fun AppBarTitle() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_app_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Sleek borderless pill switch for week/month modes. */
@Composable
private fun ViewModeToggle(
    viewMode: CalendarViewMode,
    onViewModeChange: (CalendarViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        Triple(CalendarViewMode.WEEK, Icons.Rounded.CalendarViewWeek, stringResource(R.string.view_week)),
        Triple(CalendarViewMode.MONTH, Icons.Rounded.CalendarMonth, stringResource(R.string.view_month))
    )
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (mode, icon, label) ->
            ViewModePillItem(
                selected = viewMode == mode,
                icon = icon,
                label = label,
                onClick = { onViewModeChange(mode) }
            )
        }
    }
}

@Composable
private fun ViewModePillItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) colors.surface else Color.Transparent,
        animationSpec = tween(160),
        label = "ViewToggleBg"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(160),
        label = "ViewToggleTint"
    )
    Box(
        modifier = Modifier
            .width(38.dp)
            .fillMaxHeight()
            .clip(CircleShape)
            .background(bg)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
