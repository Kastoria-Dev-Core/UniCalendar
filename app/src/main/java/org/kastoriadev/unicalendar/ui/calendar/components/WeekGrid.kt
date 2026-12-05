package org.kastoriadev.unicalendar.ui.calendar.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.ui.common.eventTypeColor
import org.kastoriadev.unicalendar.ui.common.formatTimeRange
import org.kastoriadev.unicalendar.ui.common.uppercaseFor
import org.kastoriadev.unicalendar.ui.theme.LocalIsDarkTheme
import org.kastoriadev.unicalendar.ui.theme.TABULAR_NUMERALS
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters

/**
 * Responsive WeekGrid that displays the week's days as structured boxes in full screen mode,
 * and as a sleek 7-day capsule tray in split screen mode. Supports horizontal swipe navigation.
 */
@Composable
fun WeekGrid(
    weekStart: LocalDate,
    selectedDate: LocalDate,
    eventsMap: Map<LocalDate, List<CalendarEvent>>,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    isFullScreen: Boolean = false,
    onPreviousWeek: () -> Unit = {},
    onNextWeek: () -> Unit = {}
) {
    val today = remember { LocalDate.now() }
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }

    val swipeModifier = Modifier.pointerInput(weekStart, onPreviousWeek, onNextWeek) {
        var totalDrag = 0f
        detectHorizontalDragGestures(
            onDragStart = { totalDrag = 0f },
            onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
            onDragEnd = {
                when {
                    totalDrag < -swipeThresholdPx -> onNextWeek()
                    totalDrag > swipeThresholdPx -> onPreviousWeek()
                }
                totalDrag = 0f
            },
            onDragCancel = { totalDrag = 0f }
        )
    }

    AnimatedContent(
        targetState = weekStart,
        transitionSpec = {
            val direction = if (targetState.isAfter(initialState)) 1 else -1
            (slideInHorizontally(tween(220)) { width -> direction * width / 5 } + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(180)) { width -> -direction * width / 5 } + fadeOut(tween(160)))
        },
        modifier = modifier.then(swipeModifier),
        label = "WeekGridSlide"
    ) { start ->
        val weekDays = remember(start) { calculateWeekDays(start) }

        if (isFullScreen) {
            FullScreenWeekBoxGrid(
                weekDays = weekDays,
                selectedDate = selectedDate,
                today = today,
                eventsMap = eventsMap,
                onDateClick = onDateClick,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val colors = MaterialTheme.colorScheme
            val isDark = LocalIsDarkTheme.current
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = if (isDark) BorderStroke(0.5.dp, colors.outlineVariant) else null,
                shadowElevation = if (isDark) 0.dp else 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    weekDays.forEach { date ->
                        SplitScreenWeekDayCell(
                            date = date,
                            isSelected = date == selectedDate,
                            isToday = date == today,
                            events = eventsMap[date].orEmpty(),
                            onClick = { onDateClick(date) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fullscreen weekly view laid out in balanced, readable boxed cards.
 */
@Composable
private fun FullScreenWeekBoxGrid(
    weekDays: List<LocalDate>,
    selectedDate: LocalDate,
    today: LocalDate,
    eventsMap: Map<LocalDate, List<CalendarEvent>>,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        val isLandscape = maxWidth > maxHeight

        if (isLandscape) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (i in 0..3) {
                        val date = weekDays[i]
                        FullScreenDayBox(
                            date = date,
                            isSelected = date == selectedDate,
                            isToday = date == today,
                            events = eventsMap[date].orEmpty(),
                            onClick = { onDateClick(date) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (i in 4..6) {
                        val date = weekDays[i]
                        FullScreenDayBox(
                            date = date,
                            isSelected = date == selectedDate,
                            isToday = date == today,
                            events = eventsMap[date].orEmpty(),
                            onClick = { onDateClick(date) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FullScreenDayBox(
                        date = weekDays[0],
                        isSelected = weekDays[0] == selectedDate,
                        isToday = weekDays[0] == today,
                        events = eventsMap[weekDays[0]].orEmpty(),
                        onClick = { onDateClick(weekDays[0]) },
                        modifier = Modifier.weight(1f)
                    )
                    FullScreenDayBox(
                        date = weekDays[1],
                        isSelected = weekDays[1] == selectedDate,
                        isToday = weekDays[1] == today,
                        events = eventsMap[weekDays[1]].orEmpty(),
                        onClick = { onDateClick(weekDays[1]) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FullScreenDayBox(
                        date = weekDays[2],
                        isSelected = weekDays[2] == selectedDate,
                        isToday = weekDays[2] == today,
                        events = eventsMap[weekDays[2]].orEmpty(),
                        onClick = { onDateClick(weekDays[2]) },
                        modifier = Modifier.weight(1f)
                    )
                    FullScreenDayBox(
                        date = weekDays[3],
                        isSelected = weekDays[3] == selectedDate,
                        isToday = weekDays[3] == today,
                        events = eventsMap[weekDays[3]].orEmpty(),
                        onClick = { onDateClick(weekDays[3]) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FullScreenDayBox(
                        date = weekDays[4],
                        isSelected = weekDays[4] == selectedDate,
                        isToday = weekDays[4] == today,
                        events = eventsMap[weekDays[4]].orEmpty(),
                        onClick = { onDateClick(weekDays[4]) },
                        modifier = Modifier.weight(1f)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FullScreenDayBox(
                            date = weekDays[5],
                            isSelected = weekDays[5] == selectedDate,
                            isToday = weekDays[5] == today,
                            events = eventsMap[weekDays[5]].orEmpty(),
                            onClick = { onDateClick(weekDays[5]) },
                            isWeekendCompact = true,
                            modifier = Modifier.weight(1f)
                        )
                        FullScreenDayBox(
                            date = weekDays[6],
                            isSelected = weekDays[6] == selectedDate,
                            isToday = weekDays[6] == today,
                            events = eventsMap[weekDays[6]].orEmpty(),
                            onClick = { onDateClick(weekDays[6]) },
                            isWeekendCompact = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenDayBox(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    events: List<CalendarEvent>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isWeekendCompact: Boolean = false
) {
    val locale = LocalConfiguration.current.locales[0]
    val dayName = remember(date, locale, isWeekendCompact) {
        date.dayOfWeek
            .getDisplayName(if (isWeekendCompact) TextStyle.SHORT else TextStyle.FULL, locale)
            .uppercaseFor(locale)
    }
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(15.dp)

    val backgroundColor = when {
        isSelected -> colors.primaryContainer.copy(alpha = if (isDark) 0.45f else 0.55f)
        isToday -> colors.surface
        isWeekendCompact -> colors.surfaceContainerLow
        else -> colors.surface
    }
    val borderStroke = when {
        isSelected -> BorderStroke(1.5.dp, colors.primary)
        isToday -> BorderStroke(1.dp, colors.tertiary.copy(alpha = 0.8f))
        isDark -> BorderStroke(0.5.dp, colors.outlineVariant)
        else -> null
    }

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxSize(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = backgroundColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark || isSelected) 0.dp else 0.75.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = if (isWeekendCompact) 4.dp else 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dayName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (isWeekendCompact) 9.5.sp else 10.5.sp,
                        letterSpacing = 0.6.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isSelected -> colors.primary
                        isToday -> colors.tertiary
                        else -> colors.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Box(
                    modifier = Modifier
                        .size(if (isWeekendCompact) 20.dp else 23.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isToday -> colors.tertiary
                                isSelected -> colors.primary
                                else -> Color.Transparent
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isWeekendCompact) 10.sp else 11.5.sp,
                            fontFeatureSettings = TABULAR_NUMERALS
                        ),
                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = when {
                            isToday -> colors.onTertiary
                            isSelected -> colors.onPrimary
                            else -> colors.onSurface
                        }
                    )
                }
            }

            HorizontalDivider(
                color = colors.outlineVariant.copy(alpha = 0.55f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(vertical = if (isWeekendCompact) 3.dp else 4.dp)
            )

            if (events.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.no_lessons),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = colors.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    for (event in events) {
                        BoxEventItem(event = event, isCompact = isWeekendCompact)
                    }
                }
            }
        }
    }
}

/**
 * Left-accented timetable block with tabular time, room, and crisp title.
 */
@Composable
private fun BoxEventItem(
    event: CalendarEvent,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val typeColor = eventTypeColor(event.type)
    val shape = RoundedCornerShape(7.dp)
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(typeColor.copy(alpha = 0.10f))
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(typeColor)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = if (isCompact) 3.dp else 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTimeRange(event.startTime, event.endTime),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontFeatureSettings = TABULAR_NUMERALS
                    ),
                    fontWeight = FontWeight.Bold,
                    color = typeColor
                )

                if (event.location.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(9.dp)
                        )
                        Text(
                            text = event.location,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = event.title,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = if (isCompact) 9.5.sp else 10.5.sp,
                    lineHeight = 12.5.sp
                ),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = colors.onSurface,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
    }
}

/**
 * Sleek vertical capsule cell for the 7-day strip in Split Screen mode.
 */
@Composable
private fun SplitScreenWeekDayCell(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    events: List<CalendarEvent>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val dayName = remember(date, locale) {
        date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).uppercaseFor(locale)
    }
    val eventTypes = remember(events) { events.map { it.type }.distinct().take(3) }
    val colors = MaterialTheme.colorScheme
    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val shape = RoundedCornerShape(13.dp)

    val containerColor by animateColorAsState(
        targetValue = when {
            isSelected -> colors.primary
            isToday -> colors.tertiaryContainer
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "WeekStripCellBg"
    )

    Column(
        modifier = modifier
            .height(72.dp)
            .clip(shape)
            .background(containerColor)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = dayName,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.5.sp),
            fontWeight = FontWeight.SemiBold,
            color = when {
                isSelected -> colors.onPrimary.copy(alpha = 0.85f)
                isToday -> colors.onTertiaryContainer
                isWeekend -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                else -> colors.onSurfaceVariant
            },
            maxLines = 1,
            textAlign = TextAlign.Center
        )

        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontFeatureSettings = TABULAR_NUMERALS
            ),
            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.SemiBold,
            color = when {
                isSelected -> colors.onPrimary
                isToday -> colors.onTertiaryContainer
                isWeekend -> colors.onSurface.copy(alpha = 0.72f)
                else -> colors.onSurface
            },
            maxLines = 1
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(5.dp)
        ) {
            if (eventTypes.isNotEmpty()) {
                eventTypes.forEach { type ->
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.onPrimary else eventTypeColor(type))
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(4.dp))
            }
        }
    }
}

fun calculateWeekDays(weekStart: LocalDate): List<LocalDate> {
    val monday = weekStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return (0..6).map { monday.plusDays(it.toLong()) }
}
