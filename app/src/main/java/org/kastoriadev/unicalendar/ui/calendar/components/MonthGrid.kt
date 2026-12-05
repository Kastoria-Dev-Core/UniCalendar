package org.kastoriadev.unicalendar.ui.calendar.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Largest day cell in split mode; keeps the grid compact on wide screens and in landscape. */
private val MaxSplitCellSize = 52.dp

@Composable
fun MonthGrid(
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    eventsMap: Map<LocalDate, List<CalendarEvent>>,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    isFullScreen: Boolean = false,
    onPreviousMonth: () -> Unit = {},
    onNextMonth: () -> Unit = {}
) {
    val today = remember { LocalDate.now() }
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }

    val swipeModifier = Modifier.pointerInput(currentMonth, onPreviousMonth, onNextMonth) {
        var totalDrag = 0f
        detectHorizontalDragGestures(
            onDragStart = { totalDrag = 0f },
            onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
            onDragEnd = {
                when {
                    totalDrag < -swipeThresholdPx -> onNextMonth()
                    totalDrag > swipeThresholdPx -> onPreviousMonth()
                }
                totalDrag = 0f
            },
            onDragCancel = { totalDrag = 0f }
        )
    }

    AnimatedContent(
        targetState = currentMonth,
        transitionSpec = {
            val direction = if (targetState.isAfter(initialState)) 1 else -1
            (slideInHorizontally(tween(220)) { width -> direction * width / 5 } + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(180)) { width -> -direction * width / 5 } + fadeOut(tween(160)))
        },
        modifier = modifier.then(swipeModifier),
        label = "MonthGridSlide"
    ) { month ->
        val weeks = remember(month) { calculateCalendarDays(month).chunked(7) }

        if (isFullScreen) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                for (week in weeks) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        for (date in week) {
                            DayCell(
                                date = date,
                                isSelected = date == selectedDate,
                                isToday = date == today,
                                isCurrentMonth = YearMonth.from(date) == month,
                                events = eventsMap[date].orEmpty(),
                                onDateClick = onDateClick,
                                modifier = Modifier.weight(1f),
                                isFullScreen = true
                            )
                        }
                    }
                }
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
            ) {
                // Square cells sized by width, but never taller than the space allows (landscape).
                val byWidth = maxWidth / 7
                val byHeight = if (constraints.hasBoundedHeight) maxHeight / weeks.size else MaxSplitCellSize
                val cellSize: Dp = min(min(byWidth, byHeight), MaxSplitCellSize)

                Column(modifier = Modifier.fillMaxWidth()) {
                    for (week in weeks) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(cellSize)
                        ) {
                            for (date in week) {
                                DayCell(
                                    date = date,
                                    isSelected = date == selectedDate,
                                    isToday = date == today,
                                    isCurrentMonth = YearMonth.from(date) == month,
                                    events = eventsMap[date].orEmpty(),
                                    onDateClick = onDateClick,
                                    modifier = Modifier.weight(1f),
                                    isFullScreen = false,
                                    circleSize = cellSize
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun calculateCalendarDays(month: YearMonth): List<LocalDate> {
    val firstDayOfMonth = month.atDay(1)
    val lastDayOfMonth = month.atEndOfMonth()

    val daysFromPrevMonth = (firstDayOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val startDate = firstDayOfMonth.minusDays(daysFromPrevMonth.toLong())

    val daysToNextMonth = (DayOfWeek.SUNDAY.value - lastDayOfMonth.dayOfWeek.value + 7) % 7
    val endDate = lastDayOfMonth.plusDays(daysToNextMonth.toLong())

    val days = mutableListOf<LocalDate>()
    var current = startDate
    while (!current.isAfter(endDate)) {
        days.add(current)
        current = current.plusDays(1)
    }

    // Ensure 5 or 6 full weeks
    while (days.size < 35 || (days.size % 7 != 0)) {
        days.add(current)
        current = current.plusDays(1)
    }

    return days
}
