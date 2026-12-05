package org.kastoriadev.unicalendar.ui.calendar.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.ui.theme.TABULAR_NUMERALS
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WeekHeader(
    weekStart: LocalDate,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onTodayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    val styledRange = remember(weekStart, locale, colors.onSurface, colors.onSurfaceVariant) {
        val full = weekRangeTitle(weekStart, locale)
        val endYear = weekStart.plusDays(6).year.toString()
        buildAnnotatedString {
            if (weekStart.year == weekStart.plusDays(6).year && full.endsWith(" $endYear")) {
                withStyle(
                    SpanStyle(
                        color = colors.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = TABULAR_NUMERALS
                    )
                ) {
                    append(full.removeSuffix(" $endYear"))
                }
                append(" ")
                withStyle(
                    SpanStyle(
                        color = colors.onSurfaceVariant,
                        fontWeight = FontWeight.Normal,
                        fontFeatureSettings = TABULAR_NUMERALS
                    )
                ) {
                    append(endYear)
                }
            } else {
                withStyle(
                    SpanStyle(
                        color = colors.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = TABULAR_NUMERALS
                    )
                ) {
                    append(full)
                }
            }
        }
    }

    CalendarNavigationHeader(
        title = styledRange,
        titleStyle = MaterialTheme.typography.titleLarge,
        previousDescription = stringResource(R.string.action_previous_week),
        nextDescription = stringResource(R.string.action_next_week),
        onPrevious = onPreviousWeek,
        onNext = onNextWeek,
        onTodayClick = onTodayClick,
        modifier = modifier
    )
}

/** Compact week range: "2 – 8 Nov 2026", "30 Nov – 6 Dec 2026", "28 Dec 2026 – 3 Jan 2027". */
internal fun weekRangeTitle(weekStart: LocalDate, locale: Locale): String {
    val weekEnd = weekStart.plusDays(6)
    val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
    return when {
        weekStart.year != weekEnd.year -> "${weekStart.format(dayMonthYear)} – ${weekEnd.format(dayMonthYear)}"
        weekStart.month != weekEnd.month -> "${weekStart.format(dayMonth)} – ${weekEnd.format(dayMonthYear)}"
        else -> "${weekStart.dayOfMonth} – ${weekEnd.format(dayMonthYear)}"
    }
}
