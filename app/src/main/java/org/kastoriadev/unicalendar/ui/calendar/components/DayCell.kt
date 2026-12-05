package org.kastoriadev.unicalendar.ui.calendar.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.ui.common.eventTypeColor
import org.kastoriadev.unicalendar.ui.theme.TABULAR_NUMERALS
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun DayCell(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    isCurrentMonth: Boolean,
    events: List<CalendarEvent>,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    isFullScreen: Boolean = false,
    circleSize: Dp = 48.dp
) {
    if (isFullScreen) {
        FullScreenDayCell(date, isSelected, isToday, isCurrentMonth, events, onDateClick, modifier)
    } else {
        CompactDayCell(date, isSelected, isToday, isCurrentMonth, events, onDateClick, modifier, circleSize)
    }
}

@Composable
private fun CompactDayCell(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    isCurrentMonth: Boolean,
    events: List<CalendarEvent>,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier,
    circleSize: Dp
) {
    val colors = MaterialTheme.colorScheme
    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val eventTypes = remember(events) { events.map { it.type }.distinct().take(3) }

    val targetContainer = when {
        isSelected -> colors.primary
        isToday -> colors.tertiaryContainer
        else -> Color.Transparent
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = tween(160),
        label = "DayCellContainer"
    )
    val textColor = when {
        isSelected -> colors.onPrimary
        !isCurrentMonth -> colors.onSurface.copy(alpha = 0.28f)
        isToday -> colors.onTertiaryContainer
        isWeekend -> colors.onSurface.copy(alpha = 0.68f)
        else -> colors.onSurface
    }
    val isSmall = circleSize < 40.dp
    val cellShape = RoundedCornerShape(if (isSmall) 10.dp else 12.dp)

    Box(
        modifier = modifier.fillMaxHeight(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .size(circleSize - 4.dp)
                .clip(cellShape)
                .background(containerColor)
                .clickable(role = Role.Button) { onDateClick(date) }
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = (if (isSmall) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium)
                    .copy(fontFeatureSettings = TABULAR_NUMERALS),
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )

            // Constant-height indicator row keeps day numbers vertically aligned across every week.
            val dotHeight = if (isSmall) 3.dp else 3.5.dp
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = if (isSmall) 1.5.dp else 2.5.dp)
                    .height(dotHeight)
            ) {
                val pillWidth = if (eventTypes.size == 1 && !isSmall) 8.dp else dotHeight
                eventTypes.forEach { type ->
                    val dotColor = if (isSelected) colors.onPrimary else eventTypeColor(type)
                    Box(
                        modifier = Modifier
                            .size(width = pillWidth, height = dotHeight)
                            .clip(CircleShape)
                            .background(dotColor.copy(alpha = if (isCurrentMonth || isSelected) 1f else 0.45f))
                    )
                }
            }
        }
    }
}

@Composable
private fun FullScreenDayCell(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    isCurrentMonth: Boolean,
    events: List<CalendarEvent>,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val eventTypes = remember(events) { events.map { it.type }.distinct().take(3) }
    val shape = RoundedCornerShape(8.dp)

    val background = when {
        isSelected -> colors.primaryContainer.copy(alpha = 0.55f)
        !isCurrentMonth -> colors.surfaceContainerLow.copy(alpha = 0.55f)
        isWeekend -> colors.surfaceContainerLow.copy(alpha = 0.45f)
        else -> colors.surface
    }
    val border = when {
        isSelected -> Modifier.border(1.5.dp, colors.primary, shape)
        isToday -> Modifier.border(1.dp, colors.tertiary.copy(alpha = 0.7f), shape)
        else -> Modifier.border(0.5.dp, colors.outlineVariant.copy(alpha = if (isCurrentMonth) 0.75f else 0.35f), shape)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .padding(1.5.dp)
            .clip(shape)
            .background(background)
            .then(border)
            .clickable(role = Role.Button) { onDateClick(date) }
            .padding(horizontal = 2.5.dp, vertical = 3.dp)
    ) {
        if (isToday) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.tertiary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontFeatureSettings = TABULAR_NUMERALS
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.onTertiary,
                    maxLines = 1
                )
            }
        } else {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontFeatureSettings = TABULAR_NUMERALS
                ),
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isSelected -> colors.primary
                    !isCurrentMonth -> colors.onSurface.copy(alpha = 0.28f)
                    isWeekend -> colors.onSurface.copy(alpha = 0.65f)
                    else -> colors.onSurface
                },
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.height(3.dp))

        if (!isCurrentMonth) {
            if (eventTypes.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    eventTypes.forEach { type ->
                        Box(
                            modifier = Modifier
                                .size(3.5.dp)
                                .clip(CircleShape)
                                .background(eventTypeColor(type).copy(alpha = 0.4f))
                        )
                    }
                }
            }
        } else {
            val visibleEvents = events.take(2)
            for (event in visibleEvents) {
                val stripColor = eventTypeColor(event.type)
                val stripShape = RoundedCornerShape(4.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp)
                        .height(IntrinsicSize.Min)
                        .clip(stripShape)
                        .background(stripColor.copy(alpha = 0.12f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(stripColor)
                    )
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.8.sp,
                            lineHeight = 10.sp,
                            letterSpacing = 0.sp
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = stripColor,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.5.dp)
                    )
                }
            }
            if (events.size > 2) {
                Text(
                    text = "+${events.size - 2}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontFeatureSettings = TABULAR_NUMERALS
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
    }
}
