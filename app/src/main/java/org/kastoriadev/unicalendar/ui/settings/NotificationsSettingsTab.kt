package org.kastoriadev.unicalendar.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.domain.model.NotificationSettings
import org.kastoriadev.unicalendar.domain.model.NotificationSoundMode
import org.kastoriadev.unicalendar.ui.theme.TABULAR_NUMERALS

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotificationsSettingsContent(
    settings: NotificationSettings,
    onEnabledChange: (Boolean) -> Unit,
    onLeadMinutesChange: (Int) -> Unit,
    onSoundModeChange: (NotificationSoundMode) -> Unit,
    onCustomSoundSelected: (uri: String, name: String) -> Unit,
    onImportCustomAudioFile: (uri: Uri, onResult: (Boolean) -> Unit) -> Unit,
    onSendTestNotification: () -> Boolean
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = MaterialTheme.colorScheme

    var hasPermission by remember { mutableStateOf(hasNotificationPermission(context)) }
    var permissionDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val isCustomLead = settings.leadMinutes !in NotificationSettings.PRESET_LEAD_MINUTES
    var showCustomInput by rememberSaveable(settings.leadMinutes) { mutableStateOf(isCustomLead) }
    var customInputText by rememberSaveable(settings.leadMinutes) {
        mutableStateOf(if (isCustomLead) settings.leadMinutes.toString() else "")
    }

    // Refresh permission state whenever user returns from Android system notification settings.
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = hasNotificationPermission(context)
                if (hasPermission) permissionDeniedOnce = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            permissionDeniedOnce = false
            onEnabledChange(true)
        } else {
            permissionDeniedOnce = true
            onEnabledChange(false)
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                val title = try {
                    RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
                } catch (_: Throwable) {
                    null
                }?.takeIf { it.isNotBlank() } ?: context.getString(R.string.notif_custom_sound_fallback)
                onCustomSoundSelected(pickedUri.toString(), title)
                feedbackMessage = null
            }
        }
    }

    val importFailedMsg = stringResource(R.string.notif_sound_import_failed)
    val audioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCustomAudioFile(uri) { ok ->
                feedbackMessage = if (ok) null else importFailedMsg
            }
        }
    }

    val toggleNotifications: (Boolean) -> Unit = { enable ->
        feedbackMessage = null
        if (!enable) {
            onEnabledChange(false)
        } else if (hasNotificationPermission(context)) {
            hasPermission = true
            onEnabledChange(true)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onEnabledChange(true)
        }
    }

    val leadSummary = if (settings.leadMinutes == 0) {
        stringResource(R.string.notif_lead_summary_at_start)
    } else {
        stringResource(R.string.notif_lead_summary_before, settings.leadMinutes)
    }
    val soundSummary = when (settings.soundMode) {
        NotificationSoundMode.DEFAULT -> stringResource(R.string.notif_sound_default_title)
        NotificationSoundMode.VIBRATE_ONLY -> stringResource(R.string.notif_sound_vibrate_title)
        NotificationSoundMode.CUSTOM -> settings.customSoundName?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.notif_sound_custom_title)
    }

    // 1. Master Lecture Notifications Bubble
    SettingsGroup(title = stringResource(R.string.notif_section_status)) {
        SettingsBubble {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .toggleable(
                            value = settings.enabled && hasPermission,
                            role = Role.Switch,
                            onValueChange = toggleNotifications
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (settings.enabled && hasPermission) colors.primaryContainer
                                else colors.surfaceContainerLow
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (settings.enabled && hasPermission) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (settings.enabled && hasPermission) {
                                colors.onPrimaryContainer
                            } else {
                                colors.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.notif_toggle_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (settings.enabled && hasPermission) {
                                "$leadSummary · $soundSummary"
                            } else {
                                stringResource(R.string.notif_toggle_off_desc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = settings.enabled && hasPermission,
                        onCheckedChange = null
                    )
                }

                if (!hasPermission && (permissionDeniedOnce || settings.enabled)) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.notif_permission_needed),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = { openAppNotificationSettings(context) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.notif_open_system_settings),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = settings.enabled && hasPermission,
        enter = expandVertically(tween(220)) + fadeIn(tween(200)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
            // 2. Reminder Timing Bubble
            SettingsGroup(title = stringResource(R.string.notif_section_timing)) {
                SettingsBubble {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.notif_timing_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            NotificationSettings.PRESET_LEAD_MINUTES.forEach { preset ->
                                val selected = !showCustomInput && settings.leadMinutes == preset
                                val label = if (preset == 0) {
                                    stringResource(R.string.notif_lead_at_start)
                                } else {
                                    stringResource(R.string.notif_lead_minutes_short, preset)
                                }
                                TimingOptionPill(
                                    label = label,
                                    selected = selected,
                                    onClick = {
                                        showCustomInput = false
                                        focusManager.clearFocus()
                                        onLeadMinutesChange(preset)
                                    }
                                )
                            }

                            TimingOptionPill(
                                label = if (isCustomLead) {
                                    "${stringResource(R.string.notif_lead_custom)} (${settings.leadMinutes}m)"
                                } else {
                                    stringResource(R.string.notif_lead_custom)
                                },
                                selected = showCustomInput || isCustomLead,
                                onClick = {
                                    showCustomInput = true
                                    if (customInputText.isEmpty()) {
                                        customInputText = settings.leadMinutes.toString()
                                    }
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = showCustomInput,
                            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
                            exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
                        ) {
                            val parsedMinutes = customInputText.toIntOrNull()
                            val validCustom = parsedMinutes != null &&
                                parsedMinutes in NotificationSettings.MIN_LEAD_MINUTES..NotificationSettings.MAX_LEAD_MINUTES
                            val applyCustom = {
                                if (validCustom && parsedMinutes != null) {
                                    onLeadMinutesChange(parsedMinutes)
                                    focusManager.clearFocus()
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.surfaceContainerLow,
                                    border = BorderStroke(1.dp, colors.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (customInputText.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.notif_lead_custom_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                        BasicTextField(
                                            value = customInputText,
                                            onValueChange = { raw ->
                                                val digits = raw.filter { it.isDigit() }.take(3)
                                                customInputText = digits
                                            },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = colors.onSurface,
                                                fontFeatureSettings = TABULAR_NUMERALS
                                            ),
                                            cursorBrush = SolidColor(colors.primary),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(onDone = { applyCustom() }),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                Button(
                                    onClick = applyCustom,
                                    enabled = validCustom,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.notif_lead_apply),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Sound & Vibration Bubble
            val pickerTitle = stringResource(R.string.notif_sound_picker_title)
            val launchRingtonePicker = {
                val existingUri = settings.customSoundUri
                    ?.takeIf { it.isNotBlank() }
                    ?.let { Uri.parse(it) }
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, pickerTitle)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                }
                ringtonePickerLauncher.launch(intent)
            }

            SettingsGroup(title = stringResource(R.string.notif_section_sound)) {
                SettingsBubble {
                    Column {
                        SoundModeOptionRow(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            title = stringResource(R.string.notif_sound_default_title),
                            subtitle = stringResource(R.string.notif_sound_default_desc),
                            selected = settings.soundMode == NotificationSoundMode.DEFAULT,
                            onClick = {
                                feedbackMessage = null
                                onSoundModeChange(NotificationSoundMode.DEFAULT)
                            }
                        )

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = colors.outlineVariant,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )

                        Column {
                            SoundModeOptionRow(
                                icon = Icons.Rounded.MusicNote,
                                title = stringResource(R.string.notif_sound_custom_title),
                                subtitle = settings.customSoundName?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.notif_sound_custom_none),
                                selected = settings.soundMode == NotificationSoundMode.CUSTOM,
                                onClick = {
                                    feedbackMessage = null
                                    if (!settings.customSoundUri.isNullOrBlank()) {
                                        onSoundModeChange(NotificationSoundMode.CUSTOM)
                                    } else {
                                        launchRingtonePicker()
                                    }
                                }
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = launchRingtonePicker,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.notif_sound_pick_system),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { audioFileLauncher.launch(arrayOf("audio/*")) },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.notif_sound_pick_file),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = colors.outlineVariant,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )

                        SoundModeOptionRow(
                            icon = Icons.Rounded.Vibration,
                            title = stringResource(R.string.notif_sound_vibrate_title),
                            subtitle = stringResource(R.string.notif_sound_vibrate_desc),
                            selected = settings.soundMode == NotificationSoundMode.VIBRATE_ONLY,
                            onClick = {
                                feedbackMessage = null
                                onSoundModeChange(NotificationSoundMode.VIBRATE_ONLY)
                            }
                        )
                    }
                }
            }

            // 4. Test Notification Bubble
            val testSentText = stringResource(R.string.notif_test_sent)
            SettingsGroup(title = stringResource(R.string.notif_section_preview)) {
                SettingsBubble {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                    imageVector = Icons.Rounded.NotificationsNone,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.notif_test_row_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = feedbackMessage ?: stringResource(R.string.notif_test_row_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (feedbackMessage != null && feedbackMessage == importFailedMsg) {
                                        colors.error
                                    } else {
                                        colors.onSurfaceVariant
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            FilledTonalButton(
                                onClick = {
                                    val sent = onSendTestNotification()
                                    feedbackMessage = if (sent) testSentText else null
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(text = stringResource(R.string.notif_btn_test))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimingOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.surfaceContainerLow,
        animationSpec = tween(160),
        label = "TimingPillBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurface,
        animationSpec = tween(160),
        label = "TimingPillFg"
    )
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (!selected) Modifier.border(1.dp, colors.outlineVariant, CircleShape) else Modifier
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_NUMERALS),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg
        )
    }
}

@Composable
private fun SoundModeOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val checkBg by animateColorAsState(
        targetValue = if (selected) colors.primary else Color.Transparent,
        animationSpec = tween(160),
        label = "SoundCheckBg"
    )
    val checkBorder by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outline,
        animationSpec = tween(160),
        label = "SoundCheckBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(checkBg)
                .border(1.5.dp, checkBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Throwable) {
        // Fallback if OEM settings activity is unavailable.
    }
}
