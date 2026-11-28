package com.akshith.ringtonesetter.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akshith.ringtonesetter.HistoryItem
import com.akshith.ringtonesetter.Language
import com.akshith.ringtonesetter.LocalStrings
import com.akshith.ringtonesetter.Shared
import com.akshith.ringtonesetter.StatusesScreen
import com.akshith.ringtonesetter.ui.components.DownloadProgressView
import com.akshith.ringtonesetter.ui.components.ErrorView
import com.akshith.ringtonesetter.viewmodel.DownloadState
import com.akshith.ringtonesetter.viewmodel.MainViewModel
import com.akshith.ringtonesetter.viewmodel.TrimmerViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    shared: Shared?,
    currentLanguage: Language,
    onLanguageChange: (Language) -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onFilePicked: (Uri) -> Unit,
    onClearShared: () -> Unit,
    mainVm: MainViewModel = viewModel(),
    trimmerVm: TrimmerViewModel = viewModel()
) {
    val s = LocalStrings.current
    var showStatuses by remember { mutableStateOf(false) }
    val pickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { onFilePicked(it) } }

    if (shared == null && showStatuses) {
        StatusesScreen(
            onBack = { showStatuses = false },
            onFilePicked = { uri ->
                showStatuses = false
                onFilePicked(uri)
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (shared != null) {
                        IconButton(onClick = {
                            trimmerVm.stopPreview()
                            trimmerVm.clearStatus()
                            mainVm.reset()
                            onClearShared()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                title = { Text(s.appName) },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle theme"
                        )
                    }
                    TextButton(onClick = {
                        onLanguageChange(
                            if (currentLanguage == Language.English) Language.Telugu
                            else Language.English
                        )
                    }) {
                        Text(s.languageName)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when {
                // ── Home / Empty state + Recents ──────────────────────────────
                shared == null -> {
                    EmptyState(
                        prompt       = s.sharePrompt,
                        pickText     = s.pickFile,
                        statusesText = s.waStatusesTitle,
                        onPick       = { pickerLauncher.launch("video/* audio/*") },
                        onStatuses   = { showStatuses = true }
                    )

                    if (mainVm.historyItems.isNotEmpty()) {
                        RecentsSection(
                            title     = s.recents,
                            subtitle  = s.tapToUse,
                            items     = mainVm.historyItems,
                            onSelect  = { item -> onFilePicked(Uri.fromFile(File(item.filePath))) },
                            onDelete  = { item -> mainVm.deleteHistory(item.id) }
                        )
                    }
                }

                // ── Local file or already-downloaded URI ──────────────────────
                shared is Shared.Media -> {
                    TrimmerScreen(
                        uri     = shared.uri,
                        vm      = trimmerVm,
                        onSaved = { mainVm.loadHistory() }
                    )
                }

                // ── Shared link: download then trim ───────────────────────────
                shared is Shared.Link -> {
                    LaunchedEffect(shared.url) { mainVm.startDownload(shared.url) }

                    when (val dl = mainVm.downloadState) {
                        is DownloadState.Idle,
                        is DownloadState.Downloading -> {
                            val prog = (dl as? DownloadState.Downloading)?.progress ?: 0f
                            val label = if (prog > 0f) "${s.downloading} ${prog.toInt()}%" else s.startingDownload
                            DownloadProgressView(
                                progress = prog,
                                text     = label
                            )
                        }

                        is DownloadState.Done ->
                            TrimmerScreen(
                                uri     = dl.uri,
                                vm      = trimmerVm,
                                onSaved = { mainVm.loadHistory() }
                            )

                        is DownloadState.Failed -> ErrorView(
                            text    = dl.message,
                            onRetry = { mainVm.retry(shared.url) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    prompt: String,
    pickText: String,
    statusesText: String,
    onPick: () -> Unit,
    onStatuses: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = prompt,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }

    Button(
        onClick = onPick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        Icon(Icons.Default.FileOpen, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(pickText)
    }

    FilledTonalButton(
        onClick = onStatuses,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        Icon(Icons.Default.VideoLibrary, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(statusesText)
    }
}

@Composable
private fun RecentsSection(
    title: String,
    subtitle: String,
    items: List<HistoryItem>,
    onSelect: (HistoryItem) -> Unit,
    onDelete: (HistoryItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        items.forEach { item ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(item) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = fmtDuration(item.durationMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }

                    IconButton(onClick = { onDelete(item) }) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

private fun fmtDuration(ms: Long): String {
    val sec = (ms / 1000).toInt().coerceAtLeast(0)
    return "%d:%02d".format(sec / 60, sec % 60)
}
