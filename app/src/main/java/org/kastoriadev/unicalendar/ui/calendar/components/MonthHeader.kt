package org.kastoriadev.unicalendar.ui.calendar.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.ui.common.AutoSizeAnnotatedText
import org.kastoriadev.unicalendar.ui.theme.TABULAR_NUMERALS
import java.time.YearMonth
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

@Composable
fun MonthHeader(
    currentMonth: YearMonth,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onTodayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    val styledTitle = remember(currentMonth, locale, colors.onSurface, colors.onSurfaceVariant) {
        val full = monthTitle(currentMonth, locale)
        val yearStr = currentMonth.year.toString()
        val monthPart = full.removeSuffix(yearStr).trimEnd()
        buildAnnotatedString {
            withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.Bold)) {
                append(monthPart)
            }
            append(" ")
            withStyle(
                SpanStyle(
                    color = colors.onSurfaceVariant,
                    fontWeight = FontWeight.Normal,
                    fontFeatureSettings = TABULAR_NUMERALS
                )
            ) {
                append(yearStr)
            }
        }
    }

    CalendarNavigationHeader(
        title = styledTitle,
        titleStyle = MaterialTheme.typography.headlineMedium,
        previousDescription = stringResource(R.string.action_previous_month),
        nextDescription = stringResource(R.string.action_next_month),
        onPrevious = onPreviousMonth,
        onNext = onNextMonth,
        onTodayClick = onTodayClick,
        modifier = modifier
    )
}

/**
 * "Νοέμβριος 2026": the stand-alone (nominative) month name. The "MMMM" pattern yields the
 * genitive form in Greek ("Νοεμβρίου"), which is only correct next to a day number.
 */
internal fun monthTitle(month: YearMonth, locale: Locale): String {
    val standalone = month.month.getDisplayName(DateTextStyle.FULL_STANDALONE, locale)
    val name = if (standalone.any { it.isLetter() }) standalone else month.month.getDisplayName(DateTextStyle.FULL, locale)
    return "${name.replaceFirstChar { it.titlecase(locale) }} ${month.year}"
}

/** Two-tone title + compact "Today" pill + circular chevron buttons, shared by month and week headers. */
@Composable
internal fun CalendarNavigationHeader(
    title: AnnotatedString,
    titleStyle: TextStyle,
    previousDescription: String,
    nextDescription: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTodayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AutoSizeAnnotatedText(
            text = title,
            style = titleStyle,
            color = colors.onSurface,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer)
                    .clickable(role = Role.Button, onClick = onTodayClick)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.action_today),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimaryContainer
                )
            }

            Row(
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 32.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = previousDescription,
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 32.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = nextDescription,
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
