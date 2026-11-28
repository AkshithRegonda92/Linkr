package com.akshith.ringtonesetter.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akshith.ringtonesetter.AppStrings
import com.akshith.ringtonesetter.AudioTools
import com.akshith.ringtonesetter.LocalStrings
import com.akshith.ringtonesetter.ui.components.ActionButton
import com.akshith.ringtonesetter.ui.components.ErrorView
import com.akshith.ringtonesetter.ui.components.LoadingView
import com.akshith.ringtonesetter.ui.components.TrimRangeBar
import com.akshith.ringtonesetter.viewmodel.TrimStatus
import com.akshith.ringtonesetter.viewmodel.TrimmerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimmerScreen(
    uri: Uri,
    vm: TrimmerViewModel = viewModel(),
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    val s = LocalStrings.current

    LaunchedEffect(uri) { vm.loadAudio(context, uri) }

    if (vm.durationMs <= 0f) {
        LoadingView(s.readingAudio)
        return
    }

    val playerActive = vm.isPlaying || vm.isPaused
    val selectedDuration = (vm.range.endInclusive - vm.range.start).coerceAtLeast(1f)
    val elapsedInSelection = (vm.currentPositionMs - vm.range.start).coerceIn(0f, selectedDuration)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // ── Trim Card ─────────────────────────────────────────────────────────
        Card(
            modifier  = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors    = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {

                // ── Time stamps row ───────────────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text  = s.start,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text  = fmt(vm.range.start),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text  = s.selected,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text  = fmt(selectedDuration),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (vm.isPlaying)
                                        MaterialTheme.colorScheme.tertiary
                                    else
                                        MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text  = s.end,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text  = fmt(vm.range.endInclusive),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // ── Visual trim bar with playhead ─────────────────────────────
                TrimRangeBar(
                    durationMs        = vm.durationMs,
                    startMs           = vm.range.start,
                    endMs             = vm.range.endInclusive,
                    isPlaying         = vm.isPlaying,
                    currentPositionMs = if (playerActive) vm.currentPositionMs else null,
                    modifier          = Modifier.fillMaxWidth()
                )

                // ── Interactive range slider ───────────────────────────────────
                RangeSlider(
                    value         = vm.range,
                    onValueChange = { vm.updateRange(it) },
                    valueRange    = 0f..vm.durationMs,
                    modifier      = Modifier.fillMaxWidth()
                )

                // ── Song-player style live progress bar while previewing ──────
                AnimatedVisibility(visible = playerActive) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { (elapsedInSelection / selectedDuration).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text  = fmt(elapsedInSelection),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text  = fmt(selectedDuration),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }

                // Total duration label
                Text(
                    text      = "${s.totalDuration}: ${fmt(vm.durationMs)}",
                    style     = MaterialTheme.typography.bodySmall,
                    color     = MaterialTheme.colorScheme.outline,
                    modifier  = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End
                )
            }
        }

        // ── Ringtone Name Input ───────────────────────────────────────────────
        OutlinedTextField(
            value         = vm.soundName,
            onValueChange = { vm.soundName = it },
            label         = { Text(s.soundName) },
            singleLine    = true,
            modifier      = Modifier.fillMaxWidth(),
            shape         = MaterialTheme.shapes.medium,
            leadingIcon   = {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        )

        // ── Preview / Pause / Resume / Stop ───────────────────────────────────
        if (!playerActive) {
            ActionButton(
                text  = s.preview,
                icon  = Icons.Default.PlayArrow,
                busy  = vm.isBusy,
                color = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor   = MaterialTheme.colorScheme.onSecondary
                )
            ) { vm.togglePlayPause(context, uri) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    text     = if (vm.isPlaying) s.pausePreview else s.resumePreview,
                    icon     = if (vm.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    busy     = vm.isBusy,
                    modifier = Modifier.weight(1f),
                    color    = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor   = MaterialTheme.colorScheme.onTertiary
                    )
                ) { vm.togglePlayPause(context, uri) }

                ActionButton(
                    text     = s.stopPreview,
                    icon     = Icons.Default.Stop,
                    busy     = vm.isBusy,
                    modifier = Modifier.weight(1f),
                    color    = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor   = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) { vm.stopPreview() }
            }
        }

        // ── Set as Ringtone ───────────────────────────────────────────────────
        ActionButton(
            text  = s.setAsRingtone,
            icon  = Icons.Default.MusicNote,
            busy  = vm.isBusy,
            color = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor   = MaterialTheme.colorScheme.onPrimary
            )
        ) { triggerSet(context, vm, uri, AudioTools.Type.Ringtone, s, onSaved) }

        // ── Set as Notification / Alarm (side by side) ────────────────────────
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                text     = s.setAsNotification,
                icon     = Icons.Default.Notifications,
                busy     = vm.isBusy,
                modifier = Modifier.weight(1f)
            ) { triggerSet(context, vm, uri, AudioTools.Type.Notification, s, onSaved) }

            ActionButton(
                text     = s.setAsAlarm,
                icon     = Icons.Default.Alarm,
                busy     = vm.isBusy,
                modifier = Modifier.weight(1f)
            ) { triggerSet(context, vm, uri, AudioTools.Type.Alarm, s, onSaved) }
        }

        // ── Permission reminder ───────────────────────────────────────────────
        AnimatedVisibility(visible = vm.showPermissionBanner) {
            Card(
                colors   = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier          = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint     = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        s.allowSettings,
                        style    = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick  = { vm.dismissPermissionBanner() },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // ── Status Banner ─────────────────────────────────────────────────────
        AnimatedVisibility(
            visible = vm.status !is TrimStatus.Idle,
            enter   = fadeIn() + slideInVertically { it / 2 },
            exit    = fadeOut()
        ) {
            when (val st = vm.status) {
                is TrimStatus.Processing -> LoadingView(s.processing)

                is TrimStatus.Success -> Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors   = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier          = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            st.message,
                            modifier = Modifier.weight(1f),
                            style    = MaterialTheme.typography.bodyMedium
                        )
                        IconButton(onClick = { vm.clearStatus() }) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss")
                        }
                    }
                }

                is TrimStatus.Error -> ErrorView(
                    text    = st.message,
                    onRetry = if (st.retryable) vm::clearStatus else null
                )

                TrimStatus.Idle -> { /* nothing */ }
            }
        }
    }
}

private fun triggerSet(
    context: Context,
    vm: TrimmerViewModel,
    uri: Uri,
    type: AudioTools.Type,
    s: AppStrings,
    onSaved: () -> Unit
) {
    if (!Settings.System.canWrite(context)) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        vm.showPermissionBanner()
        return
    }
    vm.setSound(context, uri, type, s, onSaved)
}

private fun fmt(ms: Float): String {
    val sec = (ms / 1000).toInt().coerceAtLeast(0)
    return "%d:%02d".format(sec / 60, sec % 60)
}
