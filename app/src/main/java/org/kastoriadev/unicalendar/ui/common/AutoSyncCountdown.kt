package org.kastoriadev.unicalendar.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import org.kastoriadev.unicalendar.R
import org.kastoriadev.unicalendar.ui.calendar.CalendarViewModel
import java.time.Duration
import java.time.LocalDateTime

/**
 * Live countdown label showing when the next automatic background sync will run
 * (refreshes every 30 seconds while visible).
 */
@Composable
fun rememberNextAutoSyncText(
    lastSyncedAt: LocalDateTime?,
    isSyncing: Boolean
): String {
    var now by remember(lastSyncedAt, isSyncing) { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(lastSyncedAt, isSyncing) {
        if (lastSyncedAt != null && !isSyncing) {
            while (true) {
                delay(30_000L)
                now = LocalDateTime.now()
            }
        }
    }

    if (isSyncing) {
        return stringResource(R.string.sync_next_auto_syncing)
    }
    val nextAt = CalendarViewModel.nextAutoSyncAt(lastSyncedAt)
        ?: return stringResource(R.string.sync_next_auto_on_launch)

    val remainingSeconds = Duration.between(now, nextAt).seconds
    if (remainingSeconds <= 0L) {
        return stringResource(R.string.sync_next_auto_due_now)
    }

    val totalMinutes = ((remainingSeconds + 59L) / 60L).toInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> stringResource(R.string.sync_next_auto_in_hm, hours, minutes)
        hours > 0 -> stringResource(R.string.sync_next_auto_in_h, hours)
        else -> stringResource(R.string.sync_next_auto_in_m, minutes)
    }
}
