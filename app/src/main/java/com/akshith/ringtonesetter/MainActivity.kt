package com.akshith.ringtonesetter

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.akshith.ringtonesetter.ui.theme.RingtoneSetterTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Shared {
    data class Media(val uri: Uri) : Shared
    data class Link(val url: String) : Shared
}

class MainActivity : ComponentActivity() {
    private var sharedIntent by mutableStateOf<Shared?>(null)
    private var currentLanguage by mutableStateOf(Language.English)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedIntent = readShared(intent)
        
        setContent {
            val strings = if (currentLanguage == Language.English) EnglishStrings else TeluguStrings
            CompositionLocalProvider(LocalStrings provides strings) {
                RingtoneSetterTheme {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        MainScreen(
                            shared = sharedIntent,
                            currentLanguage = currentLanguage,
                            onLanguageChange = { currentLanguage = it },
                            onFilePicked = { sharedIntent = Shared.Media(it) }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedIntent = readShared(intent)
    }

    private fun readShared(intent: Intent?): Shared? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type == "text/plain") {
            return Downloader.findUrl(intent.getStringExtra(Intent.EXTRA_TEXT))?.let { Shared.Link(it) }
        }
        val uri = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        return uri?.let { Shared.Media(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    shared: Shared?,
    currentLanguage: Language,
    onLanguageChange: (Language) -> Unit,
    onFilePicked: (Uri) -> Unit
) {
    val s = LocalStrings.current
    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { onFilePicked(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.appName) },
                actions = {
                    TextButton(onClick = { 
                        onLanguageChange(if (currentLanguage == Language.English) Language.Telugu else Language.English) 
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
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (shared == null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = s.sharePrompt,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                
                Button(
                    onClick = { pickerLauncher.launch("video/* audio/*") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.pickFile)
                }
            } else {
                EditorArea(shared)
            }
        }
    }
}

@Composable
fun EditorArea(shared: Shared) {
    val context = LocalContext.current
    val s = LocalStrings.current
    
    when (shared) {
        is Shared.Media -> Trimmer(shared.uri)
        is Shared.Link -> {
            var localUri by remember(shared) { mutableStateOf<Uri?>(null) }
            var progress by remember(shared) { mutableFloatStateOf(0f) }
            var errorMsg by remember(shared) { mutableStateOf<String?>(null) }

            LaunchedEffect(shared) {
                try {
                    val f = withContext(Dispatchers.IO) {
                        Downloader.download(context, shared.url) { progress = it }
                    }
                    localUri = Uri.fromFile(f)
                } catch (e: Exception) {
                    errorMsg = e.message ?: s.downloadFailed
                }
            }

            when {
                errorMsg != null -> ErrorView(errorMsg!!)
                localUri == null -> LoadingView(if (progress > 0f) "${s.downloading} ${progress.toInt()}%" else s.startingDownload)
                else -> Trimmer(localUri!!)
            }
        }
    }
}

@Composable
fun LoadingView(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ErrorView(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(12.dp))
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Trimmer(uri: Uri) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalStrings.current

    var durationMs by remember(uri) { mutableFloatStateOf(0f) }
    var range by remember(uri) { mutableStateOf(0f..1f) }
    var status by remember(uri) { mutableStateOf("") }
    var busy by remember(uri) { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) { onDispose { player?.release() } }

    LaunchedEffect(uri) {
        val d = withContext(Dispatchers.IO) { AudioTools.durationMs(context, uri) }.toFloat()
        durationMs = d
        range = 0f..minOf(30_000f, d)
    }

    if (durationMs <= 0f) {
        LoadingView(s.readingAudio)
        return
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "${s.selectedRange}: ${fmt(range.start)} – ${fmt(range.endInclusive)}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "${fmt(range.endInclusive - range.start)} ${s.total}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(16.dp))
            RangeSlider(
                value = range,
                onValueChange = { range = it },
                valueRange = 0f..durationMs,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ActionButton(
            text = s.preview,
            icon = Icons.Default.PlayArrow,
            busy = busy,
            color = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
        ) {
            scope.launch {
                busy = true
                try {
                    val out = File(context.cacheDir, "preview.m4a")
                    withContext(Dispatchers.IO) {
                        AudioTools.extractTrimmed(context, uri, range.start.toLong(), range.endInclusive.toLong(), out)
                    }
                    player?.release()
                    player = MediaPlayer().apply {
                        setDataSource(out.absolutePath)
                        prepare()
                        start()
                    }
                    status = s.playingPreview
                } catch (e: Exception) {
                    status = "${s.error}: ${e.message}"
                }
                busy = false
            }
        }

        ActionButton(
            text = s.setAsRingtone,
            icon = Icons.Default.MusicNote,
            busy = busy
        ) {
            setSound(context, scope, uri, range, AudioTools.Type.Ringtone, s) { status = it; busy = false }
            busy = true
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                text = s.setAsNotification,
                icon = Icons.Default.Notifications,
                busy = busy,
                modifier = Modifier.weight(1f)
            ) {
                setSound(context, scope, uri, range, AudioTools.Type.Notification, s) { status = it; busy = false }
                busy = true
            }
            ActionButton(
                text = s.setAsAlarm,
                icon = Icons.Default.Alarm,
                busy = busy,
                modifier = Modifier.weight(1f)
            ) {
                setSound(context, scope, uri, range, AudioTools.Type.Alarm, s) { status = it; busy = false }
                busy = true
            }
        }
    }

    if (status.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Text(
                text = status,
                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun setSound(
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
    uri: Uri,
    range: ClosedFloatingPointRange<Float>,
    type: AudioTools.Type,
    s: AppStrings,
    onResult: (String) -> Unit
) {
    if (!Settings.System.canWrite(context)) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        onResult(s.allowSettings)
        return
    }

    scope.launch {
        try {
            val out = File(context.cacheDir, "output.m4a")
            withContext(Dispatchers.IO) {
                AudioTools.extractTrimmed(context, uri, range.start.toLong(), range.endInclusive.toLong(), out)
                AudioTools.setAs(context, out, "Maker ${System.currentTimeMillis() / 1000}", type)
            }
            onResult(s.soundSetSuccess)
        } catch (e: Exception) {
            onResult("${s.error}: ${e.message}")
        }
    }
}

@Composable
fun ActionButton(
    text: String,
    icon: ImageVector,
    busy: Boolean,
    modifier: Modifier = Modifier,
    color: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = !busy,
        modifier = modifier.fillMaxWidth(),
        colors = color,
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}

private fun fmt(ms: Float): String {
    val s = (ms / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}
