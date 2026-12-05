package org.kastoriadev.unicalendar.ui.calendar.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.domain.model.CalendarEvent

/** The eight course semesters, in display order. */
internal val CourseSemesterKeys = listOf("1", "2", "3", "4", "5", "6", "7", "8")

/** Semester keys used across the app, in display order: the semesters, then ΠΔΕ. */
internal val SemesterKeys = CourseSemesterKeys + CalendarEvent.SEMESTER_PDE

internal const val SEMESTER_ALL = "ALL"
internal const val SEMESTER_CUSTOM = "CUSTOM"

/** (key, label) pairs for semester pickers. "" means "no semester", [SEMESTER_ALL] means all of them. */
@Composable
internal fun semesterChoices(includeNone: Boolean = false, includeAll: Boolean = false): List<Pair<String, String>> {
    val choices = mutableListOf<Pair<String, String>>()
    if (includeAll) choices += SEMESTER_ALL to stringResource(R.string.sync_all_semesters_label)
    if (includeNone) choices += "" to stringResource(R.string.semester_none)
    for (key in SemesterKeys) choices += key to semesterLabel(key)
    return choices
}

/** Full name of a semester key ("3o Εξάμηνο" / "Semester 3", "ΠΔΕ ..."). */
@Composable
internal fun semesterLabel(key: String?): String = when {
    key.isNullOrBlank() || key.equals(SEMESTER_ALL, ignoreCase = true) -> stringResource(R.string.semester_all)
    key.equals(CalendarEvent.SEMESTER_PDE, ignoreCase = true) -> stringResource(R.string.semester_pde)
    else -> stringResource(R.string.semester_format, key)
}

@Composable
fun SemesterFilterRow(
    selectedSemester: String?,
    onSemesterSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
    hasCustomProgram: Boolean = false,
    isCustomProgramActive: Boolean = false,
    onCustomProgramSelected: () -> Unit = {}
) {
    val semesters = buildList {
        if (hasCustomProgram) {
            add(SEMESTER_CUSTOM to stringResource(R.string.filter_my_program))
        }
        add(SEMESTER_ALL to stringResource(R.string.filter_all_courses))
        for (key in SemesterKeys) {
            add(
                key to if (key == CalendarEvent.SEMESTER_PDE) {
                    stringResource(R.string.filter_pde)
                } else {
                    stringResource(R.string.filter_sem_format, key)
                }
            )
        }
    }
    val selectedIndex = semesters.indexOfFirst { (key, _) ->
        when {
            isCustomProgramActive -> key == SEMESTER_CUSTOM
            key == SEMESTER_ALL -> selectedSemester.isNullOrBlank() || selectedSemester == SEMESTER_ALL
            else -> selectedSemester.equals(key, ignoreCase = true)
        }
    }.coerceAtLeast(0)

    val listState = rememberLazyListState()
    // Bring the active semester into view (e.g. "Sem 7" starts off-screen on phones).
    LaunchedEffect(selectedIndex) {
        val visible = listState.layoutInfo.visibleItemsInfo
        val fullyVisible = visible.any { it.index == selectedIndex && it.offset >= 0 &&
            it.offset + it.size <= listState.layoutInfo.viewportEndOffset }
        if (!fullyVisible) listState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }

    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(semesters, key = { _, item -> item.first }) { index, (key, label) ->
            val isSelected = index == selectedIndex
            val isCustomChip = key == SEMESTER_CUSTOM
            val containerColor by animateColorAsState(
                targetValue = when {
                    isSelected && isCustomChip -> MaterialTheme.colorScheme.tertiary
                    isSelected -> MaterialTheme.colorScheme.primary
                    isCustomChip -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = tween(180),
                label = "SemesterPillContainer"
            )
            val contentColor by animateColorAsState(
                targetValue = when {
                    isSelected && isCustomChip -> MaterialTheme.colorScheme.onTertiary
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    isCustomChip -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(180),
                label = "SemesterPillContent"
            )

            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(containerColor)
                    .semantics { selected = isSelected }
                    .clickable(role = Role.Tab) {
                        when (key) {
                            SEMESTER_CUSTOM -> onCustomProgramSelected()
                            SEMESTER_ALL -> onSemesterSelected(null)
                            else -> onSemesterSelected(key)
                        }
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}
