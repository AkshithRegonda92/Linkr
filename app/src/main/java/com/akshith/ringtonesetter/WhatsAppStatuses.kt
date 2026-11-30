package com.akshith.ringtonesetter

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.akshith.ringtonesetter.ui.components.ErrorView
import com.akshith.ringtonesetter.ui.components.LoadingView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StatusItem(
    val uri: Uri,
    val name: String,
    val lastModified: Long,
    val sizeBytes: Long
)

enum class WhatsAppApp(val prefKey: String, val initialDocId: String) {
    WhatsApp(
        prefKey = "wa_tree_uri",
        initialDocId = "primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses"
    ),
    WhatsAppBusiness(
        prefKey = "wa_biz_tree_uri",
        initialDocId = "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"
    )
}

class FolderNotFoundException : Exception("Could not find .Statuses folder")

object WhatsAppStatusHelper {
    private const val PREFS_NAME = "wa_statuses_prefs"
    private val VIDEO_EXTENSIONS = setOf("mp4", "3gp", "mkv", "webm")
    private val thumbnailCache = LruCache<String, Bitmap>(50)

    fun getSavedTreeUri(context: Context, app: WhatsAppApp): Uri? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(app.prefKey, null) ?: return null
        val uri = Uri.parse(raw)
        val hasPermission = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
        if (!hasPermission) {
            prefs.edit().remove(app.prefKey).apply()
            return null
        }
        val doc = DocumentFile.fromTreeUri(context, uri)
        if (doc == null || !doc.canRead()) {
            prefs.edit().remove(app.prefKey).apply()
            return null
        }
        return uri
    }

    fun saveTreeUri(context: Context, app: WhatsAppApp, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some providers may not support persistable permissions; still save for session
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(app.prefKey, uri.toString())
            .apply()
    }

    fun resolveStatusesFolder(context: Context, treeUri: Uri): DocumentFile? {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (root.name == ".Statuses" && root.isDirectory) return root

        root.findFile(".Statuses")?.takeIf { it.isDirectory }?.let { return it }
        root.findFile("Media")?.findFile(".Statuses")?.takeIf { it.isDirectory }?.let { return it }
        root.findFile("WhatsApp")?.findFile("Media")?.findFile(".Statuses")
            ?.takeIf { it.isDirectory }?.let { return it }
        root.findFile("WhatsApp Business")?.findFile("Media")?.findFile(".Statuses")
            ?.takeIf { it.isDirectory }?.let { return it }

        return null
    }

    fun listStatusVideos(context: Context, treeUri: Uri): List<StatusItem> {
        val statusesDir = resolveStatusesFolder(context, treeUri)
            ?: throw FolderNotFoundException()

        val resolver = context.contentResolver
        val dirDocId = DocumentsContract.getDocumentId(statusesDir.uri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val items = mutableListOf<StatusItem>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)

            while (cursor.moveToNext()) {
                val docId = cursor.getString(idIdx) ?: continue
                val name = cursor.getString(nameIdx) ?: continue
                val mime = cursor.getString(mimeIdx) ?: ""
                val lastMod = cursor.getLong(modIdx)
                val size = cursor.getLong(sizeIdx)

                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                if (name.startsWith(".")) continue

                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val isVideo = mime.startsWith("video/") || ext in VIDEO_EXTENSIONS
                if (!isVideo) continue

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                items.add(
                    StatusItem(
                        uri = docUri,
                        name = name,
                        lastModified = lastMod,
                        sizeBytes = size
                    )
                )
            }
        }

        return items.sortedByDescending { it.lastModified }
    }

    fun copyToCache(context: Context, item: StatusItem): File {
        context.cacheDir.listFiles { f -> f.isFile && f.name.startsWith("status_") }
            ?.forEach { it.delete() }

        val safeName = item.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destFile = File(context.cacheDir, "status_$safeName")
        context.contentResolver.openInputStream(item.uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Could not open status file")

        return destFile
    }

    fun loadThumbnail(context: Context, uri: Uri): Bitmap? {
        val key = uri.toString()
        thumbnailCache.get(key)?.let { return it }

        val mmr = MediaMetadataRetriever()
        val bitmap = try {
            mmr.setDataSource(context, uri)
            mmr.getScaledFrameAtTime(
                0L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                256,
                256
            ) ?: mmr.getFrameAtTime(0L)
        } catch (_: Exception) {
            null
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        } ?: try {
            context.contentResolver.loadThumbnail(uri, Size(256, 256), null)
        } catch (_: Exception) {
            null
        }

        if (bitmap != null) {
            thumbnailCache.put(key, bitmap)
        }
        return bitmap
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusesScreen(
    onBack: () -> Unit,
    onFilePicked: (Uri) -> Unit
) {
    val context = LocalContext.current
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()

    var selectedApp by remember { mutableStateOf(WhatsAppApp.WhatsApp) }
    var treeUri by remember(selectedApp) {
        mutableStateOf(WhatsAppStatusHelper.getSavedTreeUri(context, selectedApp))
    }
    var items by remember { mutableStateOf<List<StatusItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isCopying by remember { mutableStateOf(false) }
    var folderNotFound by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    val openTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { pickedUri ->
        if (pickedUri != null) {
            WhatsAppStatusHelper.saveTreeUri(context, selectedApp, pickedUri)
            treeUri = pickedUri
            folderNotFound = false
            errorMsg = null
            refreshTrigger++
        }
    }

    fun launchFolderPicker() {
        val initialUri = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            selectedApp.initialDocId
        )
        openTreeLauncher.launch(initialUri)
    }

    LaunchedEffect(selectedApp, treeUri, refreshTrigger) {
        val currentTree = treeUri ?: run {
            items = emptyList()
            folderNotFound = false
            errorMsg = null
            return@LaunchedEffect
        }
        isLoading = true
        folderNotFound = false
        errorMsg = null
        try {
            items = withContext(Dispatchers.IO) {
                WhatsAppStatusHelper.listStatusVideos(context, currentTree)
            }
        } catch (_: FolderNotFoundException) {
            items = emptyList()
            folderNotFound = true
        } catch (e: Exception) {
            items = emptyList()
            errorMsg = e.message ?: s.error
        } finally {
            isLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = s.back
                        )
                    }
                },
                title = { Text(s.waStatusesTitle) },
                actions = {
                    if (treeUri != null) {
                        IconButton(onClick = { launchFolderPicker() }) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = s.changeFolder
                            )
                        }
                        IconButton(
                            onClick = { refreshTrigger++ },
                            enabled = !isLoading
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = s.refresh
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── WhatsApp / WhatsApp Business Switcher ─────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedApp == WhatsAppApp.WhatsApp,
                    onClick = { selectedApp = WhatsAppApp.WhatsApp },
                    label = { Text(s.whatsapp) },
                    modifier = Modifier.weight(1f),
                    leadingIcon = if (selectedApp == WhatsAppApp.WhatsApp) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null
                )
                FilterChip(
                    selected = selectedApp == WhatsAppApp.WhatsAppBusiness,
                    onClick = { selectedApp = WhatsAppApp.WhatsAppBusiness },
                    label = { Text(s.whatsappBusiness) },
                    modifier = Modifier.weight(1f),
                    leadingIcon = if (selectedApp == WhatsAppApp.WhatsAppBusiness) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null
                )
            }

            if (isCopying) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(s.copying, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            errorMsg?.let { msg ->
                ErrorView(
                    text = msg,
                    onRetry = { refreshTrigger++ }
                )
            }

            when {
                treeUri == null -> {
                    PermissionPromptCard(
                        explanation = s.waExplanation,
                        buttonText = s.grantAccess,
                        onGrant = { launchFolderPicker() }
                    )
                }

                folderNotFound -> {
                    PermissionPromptCard(
                        explanation = s.waFolderNotFound,
                        buttonText = s.grantAccess,
                        isError = true,
                        onGrant = { launchFolderPicker() }
                    )
                }

                isLoading -> {
                    LoadingView(s.readingAudio)
                }

                items.isEmpty() -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Text(
                                text = s.waNoStatuses,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(onClick = { refreshTrigger++ }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.refresh)
                            }
                        }
                    }
                }

                else -> {
                    Text(
                        text = s.waLimitNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(items, key = { it.uri.toString() }) { item ->
                            StatusItemRow(
                                item = item,
                                enabled = !isCopying,
                                onClick = {
                                    scope.launch {
                                        isCopying = true
                                        errorMsg = null
                                        try {
                                            val copied = withContext(Dispatchers.IO) {
                                                WhatsAppStatusHelper.copyToCache(context, item)
                                            }
                                            onFilePicked(Uri.fromFile(copied))
                                        } catch (e: Exception) {
                                            errorMsg = e.message ?: s.error
                                        } finally {
                                            isCopying = false
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPromptCard(
    explanation: String,
    buttonText: String,
    isError: Boolean = false,
    onGrant: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isError) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.FolderOff else Icons.Default.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Text(
                text = explanation,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )
            Button(
                onClick = onGrant,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(buttonText)
            }
        }
    }
}

@Composable
private fun StatusItemRow(
    item: StatusItem,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val thumbnail by produceState<Bitmap?>(initialValue = null, key1 = item.uri) {
        value = withContext(Dispatchers.IO) {
            WhatsAppStatusHelper.loadThumbnail(context, item.uri)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatStatusTime(item.lastModified),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = Formatter.formatShortFileSize(context, item.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            Icon(
                imageVector = Icons.Default.ContentCut,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun formatStatusTime(timeMs: Long): String {
    if (timeMs <= 0L) return ""
    val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    val timeStr = timeFormat.format(Date(timeMs))
    return when {
        DateUtils.isToday(timeMs) -> "Today $timeStr"
        DateUtils.isToday(timeMs + DateUtils.DAY_IN_MILLIS) -> "Yesterday $timeStr"
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timeMs))
    }
}
