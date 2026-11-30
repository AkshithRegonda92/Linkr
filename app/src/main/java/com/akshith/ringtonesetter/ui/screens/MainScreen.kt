package com.akshith.ringtonesetter.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akshith.ringtonesetter.Downloader
import com.akshith.ringtonesetter.HistoryItem
import com.akshith.ringtonesetter.Language
import com.akshith.ringtonesetter.LocalStrings
import com.akshith.ringtonesetter.R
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
    onLinkEntered: (String) -> Unit,
    onClearShared: () -> Unit,
    mainVm: MainViewModel = viewModel(),
    trimmerVm: TrimmerViewModel = viewModel()
) {
    val s = LocalStrings.current
    var showStatuses by remember { mutableStateOf(false) }
    var showSavedFiles by remember { mutableStateOf(false) }
    var showStorageDialog by remember { mutableStateOf(false) }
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

    if (shared == null && showSavedFiles) {
        SavedFilesScreen(
            onBack = { showSavedFiles = false },
            onFilePicked = { uri ->
                showSavedFiles = false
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
                    if (shared == null) {
                        IconButton(onClick = {
                            mainVm.refreshStorageInfo()
                            showStorageDialog = true
                        }) {
                            Icon(
                                imageVector = Icons.Default.CleaningServices,
                                contentDescription = s.storageTitle
                            )
                        }
                    }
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
                        prompt         = s.sharePrompt,
                        pasteLinkLabel = s.pasteLinkLabel,
                        pasteLinkHint  = s.pasteLinkHint,
                        extractText    = s.extractAudio,
                        invalidLinkMsg = s.invalidLink,
                        pickText       = s.pickFile,
                        statusesText   = s.waStatusesTitle,
                        savedFilesText = s.savedFilesTitle,
                        onExtractLink  = onLinkEntered,
                        onPick         = { pickerLauncher.launch("video/* audio/*") },
                        onStatuses     = { showStatuses = true },
                        onSavedFiles   = { showSavedFiles = true }
                    )

                    if (mainVm.historyItems.isNotEmpty()) {
                        val context = LocalContext.current
                        RecentsSection(
                            title     = s.recents,
                            subtitle  = s.tapToUse,
                            items     = mainVm.historyItems,
                            onSelect  = { item -> onFilePicked(Uri.fromFile(File(item.filePath))) },
                            onShare   = { item ->
                                val file = File(item.filePath)
                                if (file.exists()) {
                                    val shareUri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "audio/mp4"
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, s.shareAudio))
                                }
                            },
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
                    val context = LocalContext.current
                    val notifLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { /* Notification appears automatically on next progress tick if granted */ }

                    LaunchedEffect(shared.url) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        mainVm.startDownload(shared.url)
                    }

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

    if (showStorageDialog) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { showStorageDialog = false },
            icon = { Icon(Icons.Default.CleaningServices, contentDescription = null) },
            title = { Text(s.storageTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.tempCache, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = Formatter.formatShortFileSize(context, mainVm.cacheSizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        FilledTonalButton(
                            onClick = { mainVm.clearCache() },
                            enabled = mainVm.cacheSizeBytes > 0L
                        ) {
                            Text(s.clearCache)
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.recents, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = Formatter.formatShortFileSize(context, mainVm.recentsSizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        OutlinedButton(
                            onClick = { mainVm.clearAllHistory() },
                            enabled = mainVm.recentsSizeBytes > 0L
                        ) {
                            Text(s.clearRecents)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStorageDialog = false }) {
                    Text(s.close)
                }
            }
        )
    }
}

@Composable
private fun EmptyState(
    prompt: String,
    pasteLinkLabel: String,
    pasteLinkHint: String,
    extractText: String,
    invalidLinkMsg: String,
    pickText: String,
    statusesText: String,
    savedFilesText: String,
    onExtractLink: (String) -> Unit,
    onPick: () -> Unit,
    onStatuses: () -> Unit,
    onSavedFiles: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var linkText by remember { mutableStateOf("") }
    var linkError by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = prompt,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium
            )

            OutlinedTextField(
                value = linkText,
                onValueChange = {
                    linkText = it
                    if (linkError != null) linkError = null
                },
                label = { Text(pasteLinkLabel) },
                placeholder = { Text(pasteLinkHint) },
                singleLine = true,
                isError = linkError != null,
                supportingText = linkError?.let { err -> { Text(err) } },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                leadingIcon = {
                    Icon(Icons.Default.Link, contentDescription = null)
                },
                trailingIcon = {
                    if (linkText.isNotEmpty()) {
                        IconButton(onClick = {
                            linkText = ""
                            linkError = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    } else {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.let { pasted ->
                                linkText = pasted
                                linkError = null
                            }
                        }) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste")
                        }
                    }
                }
            )

            Button(
                onClick = {
                    val extracted = Downloader.findUrl(linkText.trim())
                    if (extracted != null) {
                        linkError = null
                        onExtractLink(extracted)
                    } else {
                        linkError = invalidLinkMsg
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(extractText)
            }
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
        Icon(
            painter = painterResource(id = R.drawable.ic_whatsapp),
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(statusesText)
    }

    OutlinedButton(
        onClick = onSavedFiles,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        Icon(Icons.Default.LibraryMusic, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(savedFilesText)
    }
}

@Composable
private fun RecentsSection(
    title: String,
    subtitle: String,
    items: List<HistoryItem>,
    onSelect: (HistoryItem) -> Unit,
    onShare: (HistoryItem) -> Unit,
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

                    IconButton(onClick = { onShare(item) }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share",
                            tint = MaterialTheme.colorScheme.primary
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
