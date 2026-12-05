package org.kastoriadev.unicalendar.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
    val selectedCourses = remember(availableCourses, selectedSet) {
        availableCourses.filter { it.key in selectedSet }
    }
    val selectedSemesterCount = remember(selectedCourses) {
        selectedCourses.map { it.semester }.filter { it.isNotBlank() }.distinct().size
    }
    val selectedCountBySemester = remember(selectedCourses) {
        selectedCourses.groupingBy { it.semester }.eachCount()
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
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.8f)),
                    shadowElevation = if (isDark) 0.dp else 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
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
                            if (selectedSemesterCount > 0) {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.count_semesters,
                                        selectedSemesterCount,
                                        selectedSemesterCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMERALS),
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = { onSave(selectedSet) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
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
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.tertiaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = colors.onTertiaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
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
                // Sleek bubble search bar
                BubbleSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.custom_program_search_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                )

                // Removable selected-course tray across all semesters
                AnimatedVisibility(
                    visible = selectedCourses.isNotEmpty(),
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(selectedCourses, key = { "sel_${it.key}" }) { course ->
                            val semShort = when {
                                course.semester.isBlank() -> null
                                course.semester.equals(CalendarEvent.SEMESTER_PDE, ignoreCase = true) ->
                                    stringResource(R.string.filter_pde)
                                else -> stringResource(R.string.filter_sem_format, course.semester)
                            }
                            Row(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(colors.tertiaryContainer)
                                    .border(0.75.dp, colors.tertiary.copy(alpha = 0.35f), CircleShape)
                                    .clickable(role = Role.Button) {
                                        selectedKeys = selectedKeys.filterNot { it == course.key }
                                    }
                                    .padding(start = 12.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (semShort != null) "${course.title} · $semShort" else course.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 185.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.btn_delete),
                                    tint = colors.onTertiaryContainer.copy(alpha = 0.75f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Semester quick-filter pills with live selection counts
                if (availableSemesters.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val chips = listOf(SEMESTER_ALL) + availableSemesters
                        items(chips, key = { it }) { key ->
                            val isSelected = filterSemester.equals(key, ignoreCase = true)
                            val countInSem = if (key == SEMESTER_ALL) 0 else selectedCountBySemester[key] ?: 0
                            val baseLabel = when {
                                key == SEMESTER_ALL -> stringResource(R.string.filter_all_courses)
                                key == CalendarEvent.SEMESTER_PDE -> stringResource(R.string.filter_pde)
                                else -> stringResource(R.string.filter_sem_format, key)
                            }
                            val label = if (countInSem > 0) "$baseLabel ($countInSem)" else baseLabel

                            val bg by animateColorAsState(
                                targetValue = if (isSelected) colors.primary else colors.surface,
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
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(bg)
                                    .then(
                                        if (!isSelected) Modifier.border(
                                            1.dp,
                                            if (countInSem > 0) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant,
                                            CircleShape
                                        ) else Modifier
                                    )
                                    .semantics { selected = isSelected }
                                    .clickable(role = Role.Tab) { filterSemester = key }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TABULAR_NUMERALS),
                                    fontWeight = if (isSelected || countInSem > 0) FontWeight.Bold else FontWeight.Medium,
                                    color = if (!isSelected && countInSem > 0) colors.primary else fg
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
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        filteredGrouped.forEach { (semester, courses) ->
                            item(key = "group_$semester") {
                                val groupKeys = courses.map { it.key }
                                val selectedInGroup = groupKeys.count { it in selectedSet }
                                val allSelected = selectedInGroup == groupKeys.size

                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                                text = "$selectedInGroup/${courses.size}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.5.sp,
                                                    fontFeatureSettings = TABULAR_NUMERALS
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = if (selectedInGroup > 0) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selectedInGroup > 0) colors.primaryContainer
                                                        else colors.surfaceContainerHigh
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }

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
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(22.dp),
                                        color = colors.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            colors.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.8f)
                                        ),
                                        shadowElevation = if (isDark) 0.dp else 0.75.dp,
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
                                                        modifier = Modifier.padding(horizontal = 18.dp)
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
private fun BubbleSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    Surface(
        modifier = modifier.height(48.dp),
        shape = CircleShape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.8f)),
        shadowElevation = if (isDark) 0.dp else 0.5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.btn_close),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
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
    val rowBg by animateColorAsState(
        targetValue = if (checked) colors.primaryContainer.copy(alpha = 0.22f) else Color.Transparent,
        animationSpec = tween(160),
        label = "CourseRowBg"
    )
    val circleBg by animateColorAsState(
        targetValue = if (checked) colors.primary else Color.Transparent,
        animationSpec = tween(160),
        label = "CourseCircleBg"
    )
    val circleBorder by animateColorAsState(
        targetValue = if (checked) colors.primary else colors.outline,
        animationSpec = tween(160),
        label = "CourseCircleBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(circleBg)
                .border(1.5.dp, circleBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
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
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}
