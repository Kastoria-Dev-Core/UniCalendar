package org.kastoriadev.unicalendar.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.EventType
import org.kastoriadev.unicalendar.ui.calendar.CourseOption
import org.kastoriadev.unicalendar.ui.calendar.components.SEMESTER_ALL
import org.kastoriadev.unicalendar.ui.calendar.components.semesterLabel
import org.kastoriadev.unicalendar.ui.common.eventTypeColor
import org.kastoriadev.unicalendar.ui.common.uppercaseFor
import org.kastoriadev.unicalendar.ui.theme.LocalIsDarkTheme
import org.kastoriadev.unicalendar.ui.theme.TABULAR_NUMERALS

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomProgramScreen(
    availableCourses: List<CourseOption>,
    initialSelectedKeys: Set<String>,
    onBack: () -> Unit,
    onSave: (Set<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedKeys by rememberSaveable { mutableStateOf(initialSelectedKeys.toList()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterSemester by rememberSaveable { mutableStateOf(SEMESTER_ALL) }

    val selectedSet = remember(selectedKeys) { selectedKeys.toSet() }
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val locale = LocalConfiguration.current.locales[0]

    val availableSemesters = remember(availableCourses) {
        availableCourses.map { it.semester }.filter { it.isNotBlank() }.distinct()
    }

    val filteredGrouped = remember(availableCourses, searchQuery, filterSemester) {
        val foldedQuery = CalendarEvent.courseKey(searchQuery)
        availableCourses
            .filter { course ->
                val matchesSem = filterSemester == SEMESTER_ALL ||
                    course.semester.equals(filterSemester, ignoreCase = true)
                val matchesSearch = foldedQuery.isEmpty() || course.key.contains(foldedQuery)
                matchesSem && matchesSearch
            }
            .groupBy { it.semester }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_custom_program_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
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
                actions = {
                    if (selectedSet.isNotEmpty()) {
                        TextButton(onClick = { selectedKeys = emptyList() }) {
                            Text(
                                text = stringResource(R.string.custom_program_clear_all),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background
                )
            )
        },
        bottomBar = {
            if (availableCourses.isNotEmpty()) {
                Surface(
                    color = colors.surface,
                    border = if (isDark) BorderStroke(0.5.dp, colors.outlineVariant) else null,
                    shadowElevation = if (isDark) 0.dp else 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.count_selected_courses,
                                    selectedSet.size,
                                    selectedSet.size
                                ),
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TABULAR_NUMERALS),
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface
                            )
                        }

                        Button(
                            onClick = { onSave(selectedSet) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.custom_program_save),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (availableCourses.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.custom_program_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.custom_program_empty_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.custom_program_search_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.btn_close)
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )

                if (availableSemesters.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val chips = listOf(SEMESTER_ALL) + availableSemesters
                        items(chips, key = { it }) { key ->
                            val isSelected = filterSemester.equals(key, ignoreCase = true)
                            val label = when {
                                key == SEMESTER_ALL -> stringResource(R.string.filter_all_courses)
                                key == CalendarEvent.SEMESTER_PDE -> stringResource(R.string.filter_pde)
                                else -> stringResource(R.string.filter_sem_format, key)
                            }
                            val bg by animateColorAsState(
                                targetValue = if (isSelected) colors.primary else colors.surfaceContainerHigh,
                                animationSpec = tween(160),
                                label = "CustomSemChipBg"
                            )
                            val fg by animateColorAsState(
                                targetValue = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                                animationSpec = tween(160),
                                label = "CustomSemChipFg"
                            )
                            Box(
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(CircleShape)
                                    .background(bg)
                                    .semantics { selected = isSelected }
                                    .clickable(role = Role.Tab) { filterSemester = key }
                                    .padding(horizontal = 13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = fg
                                )
                            }
                        }
                    }
                }

                if (filteredGrouped.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.custom_program_no_matches),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        filteredGrouped.forEach { (semester, courses) ->
                            item(key = "group_$semester") {
                                val groupKeys = courses.map { it.key }
                                val allSelected = groupKeys.all { it in selectedSet }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = semesterLabel(semester.ifBlank { null }).uppercaseFor(locale),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                letterSpacing = 1.sp
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = colors.onSurfaceVariant
                                        )

                                        Text(
                                            text = stringResource(
                                                if (allSelected) R.string.custom_program_clear_group
                                                else R.string.custom_program_select_all
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.primary,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable(role = Role.Button) {
                                                    selectedKeys = if (allSelected) {
                                                        selectedKeys.filterNot { it in groupKeys }
                                                    } else {
                                                        (selectedKeys + groupKeys).distinct()
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = colors.surface,
                                        border = if (isDark) BorderStroke(0.5.dp, colors.outlineVariant) else null,
                                        shadowElevation = if (isDark) 0.dp else 1.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column {
                                            courses.forEachIndexed { index, course ->
                                                val checked = course.key in selectedSet
                                                CourseCheckRow(
                                                    course = course,
                                                    checked = checked,
                                                    onToggle = {
                                                        selectedKeys = if (checked) {
                                                            selectedKeys.filterNot { it == course.key }
                                                        } else {
                                                            selectedKeys + course.key
                                                        }
                                                    }
                                                )
                                                if (index < courses.lastIndex) {
                                                    HorizontalDivider(
                                                        thickness = 0.5.dp,
                                                        color = colors.outlineVariant,
                                                        modifier = Modifier.padding(horizontal = 14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseCheckRow(
    course: CourseOption,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (checked) colors.primaryContainer.copy(alpha = 0.25f) else colors.surface)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = course.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (course.hasLecture || course.hasLab || course.hasExam) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (course.hasLecture) CourseTypeMicroBadge(EventType.LECTURE)
                    if (course.hasLab) CourseTypeMicroBadge(EventType.LAB)
                    if (course.hasExam) CourseTypeMicroBadge(EventType.EXAM)
                }
            }
        }
    }
}

@Composable
private fun CourseTypeMicroBadge(type: EventType) {
    val color = eventTypeColor(type)
    Text(
        text = stringResource(type.displayNameRes),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 1.5.dp)
    )
}
