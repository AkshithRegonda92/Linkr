package com.akshith.ringtonesetter.viewmodel

import android.app.Application
import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akshith.ringtonesetter.AppStrings
import com.akshith.ringtonesetter.AudioTools
import com.akshith.ringtonesetter.HistoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Represents the result of a trim/set operation. */
sealed class TrimStatus {
    object Idle : TrimStatus()
    object Processing : TrimStatus()
    data class Success(val message: String) : TrimStatus()
    data class Error(val message: String, val retryable: Boolean = false) : TrimStatus()
}

class TrimmerViewModel(application: Application) : AndroidViewModel(application) {

    // ── Audio metadata ───────────────────────────────────────────────────────
    var durationMs by mutableFloatStateOf(0f)
        private set
    var waveform by mutableStateOf<List<Float>>(emptyList())
        private set
    var unsupportedMime by mutableStateOf<String?>(null)
        private set

    // ── Trim range (in milliseconds) ─────────────────────────────────────────
    var range by mutableStateOf(0f..1f)
        private set

    // ── Player & UI state ────────────────────────────────────────────────────
    var isPlaying by mutableStateOf(false)
        private set
    var isPaused by mutableStateOf(false)
        private set
    var currentPositionMs by mutableFloatStateOf(0f)
        private set
    var isLooping by mutableStateOf(false)
    var isBusy by mutableStateOf(false)
        private set
    var status by mutableStateOf<TrimStatus>(TrimStatus.Idle)
        private set
    var showPermissionBanner by mutableStateOf(false)
        private set

    /** Editable name for the saved ringtone. Pre-filled from the file name. */
    var soundName by mutableStateOf("")

    // ── Internal ─────────────────────────────────────────────────────────────
    private var mediaPlayer: MediaPlayer? = null
    private var loadedUri: Uri? = null
    private var previewJob: Job? = null

    /**
     * Load audio metadata for [uri]. Safe to call multiple times — skips work
     * if the URI hasn't changed and duration is already known.
     */
    fun loadAudio(context: Context, uri: Uri) {
        if (loadedUri == uri && durationMs > 0f) return
        stopPreview()
        viewModelScope.launch {
            durationMs = 0f
            waveform = emptyList()
            unsupportedMime = null
            val d = withContext(Dispatchers.IO) { AudioTools.durationMs(context, uri) }.toFloat()
            val mime = withContext(Dispatchers.IO) { AudioTools.audioCodecMime(context, uri) }
            if (mime == "audio/opus" || mime == "audio/vorbis") {
                unsupportedMime = mime
            }
            durationMs = d
            // Default to first 30 s (typical ringtone length) or full track if shorter
            range = 0f..minOf(30_000f, d)
            currentPositionMs = 0f
            // Pre-fill name from the URI's last path segment
            soundName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringBeforeLast('.')
                ?.take(50)
                ?: "My Ringtone"

            // Extract waveform asynchronously so the trimmer opens immediately
            waveform = withContext(Dispatchers.IO) {
                AudioTools.extractWaveform(context, uri, 72)
            }
        }
    }

    /** Update the selected range. Stops playback if the range changes mid-preview. */
    fun updateRange(newRange: ClosedFloatingPointRange<Float>) {
        if (isPlaying || isPaused) stopPreview()
        range = newRange
        currentPositionMs = newRange.start
    }

    /** Fine-tune start handle by [deltaMs] (e.g. -1000f or +1000f), keeping at least 1 s selection. */
    fun nudgeStart(deltaMs: Float) {
        if (durationMs <= 0f) return
        val maxStart = (range.endInclusive - 1000f).coerceAtLeast(0f)
        val newStart = (range.start + deltaMs).coerceIn(0f, maxStart)
        updateRange(newStart..range.endInclusive)
    }

    /** Fine-tune end handle by [deltaMs] (e.g. -1000f or +1000f), keeping at least 1 s selection. */
    fun nudgeEnd(deltaMs: Float) {
        if (durationMs <= 0f) return
        val minEnd = (range.start + 1000f).coerceAtMost(durationMs)
        val newEnd = (range.endInclusive + deltaMs).coerceIn(minEnd, durationMs)
        updateRange(range.start..newEnd)
    }

    /** Snap selection to a preset length in ms, or null for the full track. */
    fun applyPreset(presetDurationMs: Float?) {
        if (durationMs <= 0f) return
        if (presetDurationMs == null || presetDurationMs >= durationMs) {
            updateRange(0f..durationMs)
            return
        }
        val start = if (range.start + presetDurationMs <= durationMs) {
            range.start
        } else {
            (durationMs - presetDurationMs).coerceAtLeast(0f)
        }
        val end = (start + presetDurationMs).coerceAtMost(durationMs)
        updateRange(start..end)
    }

    /**
     * Song-player style preview toggle:
     * - Idle -> prepares player (if needed), seeks to start, plays
     * - Playing -> pauses at current position
     * - Paused -> resumes from current position
     */
    fun togglePlayPause(context: Context, uri: Uri) {
        if (isPlaying) {
            pausePreview()
            return
        }

        if (isPaused && loadedUri == uri && mediaPlayer != null) {
            mediaPlayer?.start()
            isPlaying = true
            isPaused = false
            startTicker()
            return
        }

        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            try {
                status = TrimStatus.Idle

                if (loadedUri != uri || mediaPlayer == null) {
                    withContext(Dispatchers.IO) {
                        mediaPlayer?.release()
                        mediaPlayer = MediaPlayer().apply {
                            setDataSource(context, uri)
                            prepare()
                        }
                    }
                    loadedUri = uri
                }

                val startMs = range.start.toInt()
                currentPositionMs = range.start

                mediaPlayer?.apply {
                    seekTo(startMs)
                    start()
                }
                isPlaying = true
                isPaused = false
                startTicker()
            } catch (e: Exception) {
                status = TrimStatus.Error(e.message ?: "Preview failed")
                isPlaying = false
                isPaused = false
            }
        }
    }

    private fun startTicker() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            while (isActive && isPlaying) {
                val pos = try {
                    mediaPlayer?.currentPosition?.toFloat()
                } catch (_: Exception) {
                    null
                } ?: break

                currentPositionMs = pos.coerceIn(range.start, range.endInclusive)
                if (pos >= range.endInclusive) {
                    if (isLooping) {
                        mediaPlayer?.seekTo(range.start.toInt())
                        currentPositionMs = range.start
                    } else {
                        stopPreview()
                        break
                    }
                }
                delay(80L)
            }
        }
    }

    /** Pause playback while keeping current position. */
    fun pausePreview() {
        previewJob?.cancel()
        previewJob = null
        try {
            mediaPlayer?.pause()
        } catch (_: Exception) {}
        isPlaying = false
        isPaused = true
    }

    /** Stop playback and reset position to selection start. */
    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {}
        isPlaying = false
        isPaused = false
        currentPositionMs = range.start
    }

    /**
     * Trim the audio, set it as a system sound ([type]), and save to Recents.
     */
    fun setSound(
        context: Context,
        uri: Uri,
        type: AudioTools.Type,
        strings: AppStrings,
        onSaved: () -> Unit = {}
    ) {
        if (isBusy) return
        stopPreview()
        val name = soundName.trim().ifEmpty { "My Ringtone" }
        val startMs = range.start.toLong()
        val endMs = range.endInclusive.toLong()

        viewModelScope.launch {
            isBusy = true
            status = TrimStatus.Processing
            try {
                val out = File(context.cacheDir, "output.m4a")
                withContext(Dispatchers.IO) {
                    AudioTools.extractTrimmed(context, uri, startMs, endMs, out)
                    AudioTools.setAs(context, out, name, type)
                    HistoryManager.addHistoryItem(context, out, name, (endMs - startMs).coerceAtLeast(0L))
                }
                onSaved()
                status = TrimStatus.Success(strings.soundSetSuccess)
            } catch (e: Exception) {
                status = TrimStatus.Error(
                    message = e.message ?: strings.error,
                    retryable = true
                )
            } finally {
                isBusy = false
            }
        }
    }

    /** Trim the audio and save it to local device storage (Music/RingtoneMaker). */
    fun saveToDevice(
        context: Context,
        uri: Uri,
        strings: AppStrings,
        onSaved: () -> Unit = {}
    ) {
        if (isBusy) return
        stopPreview()
        val name = soundName.trim().ifEmpty { "My Ringtone" }
        val startMs = range.start.toLong()
        val endMs = range.endInclusive.toLong()

        viewModelScope.launch {
            isBusy = true
            status = TrimStatus.Processing
            try {
                val out = File(context.cacheDir, "output.m4a")
                withContext(Dispatchers.IO) {
                    AudioTools.extractTrimmed(context, uri, startMs, endMs, out)
                    AudioTools.saveToDevice(context, out, name)
                    HistoryManager.addHistoryItem(context, out, name, (endMs - startMs).coerceAtLeast(0L))
                }
                onSaved()
                status = TrimStatus.Success(strings.savedToDeviceSuccess)
            } catch (e: Exception) {
                status = TrimStatus.Error(
                    message = e.message ?: strings.error,
                    retryable = true
                )
            } finally {
                isBusy = false
            }
        }
    }

    /** Trim the audio and assign it as the custom ringtone for [contactUri]. */
    fun setForContact(
        context: Context,
        uri: Uri,
        contactUri: Uri,
        strings: AppStrings,
        onSaved: () -> Unit = {}
    ) {
        if (isBusy) return
        stopPreview()
        val name = soundName.trim().ifEmpty { "My Ringtone" }
        val startMs = range.start.toLong()
        val endMs = range.endInclusive.toLong()

        viewModelScope.launch {
            isBusy = true
            status = TrimStatus.Processing
            try {
                val out = File(context.cacheDir, "output.m4a")
                val contactName = withContext(Dispatchers.IO) {
                    AudioTools.extractTrimmed(context, uri, startMs, endMs, out)
                    val cName = AudioTools.setForContact(context, out, name, contactUri)
                    HistoryManager.addHistoryItem(context, out, name, (endMs - startMs).coerceAtLeast(0L))
                    cName
                }
                onSaved()
                status = TrimStatus.Success(strings.contactSetSuccess.format(contactName))
            } catch (e: Exception) {
                status = TrimStatus.Error(
                    message = e.message ?: strings.error,
                    retryable = true
                )
            } finally {
                isBusy = false
            }
        }
    }

    /** Trim the audio to a shareable cache file and return a FileProvider URI. */
    fun prepareShare(
        context: Context,
        uri: Uri,
        strings: AppStrings,
        onReady: (Uri) -> Unit
    ) {
        if (isBusy) return
        stopPreview()
        val safeName = soundName.trim().ifEmpty { "My_Ringtone" }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val startMs = range.start.toLong()
        val endMs = range.endInclusive.toLong()

        viewModelScope.launch {
            isBusy = true
            status = TrimStatus.Processing
            try {
                val shareUri = withContext(Dispatchers.IO) {
                    context.cacheDir.listFiles { f -> f.isFile && f.name.startsWith("share_") }
                        ?.forEach { it.delete() }
                    val out = File(context.cacheDir, "share_${safeName}.m4a")
                    AudioTools.extractTrimmed(context, uri, startMs, endMs, out)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
                }
                status = TrimStatus.Idle
                onReady(shareUri)
            } catch (e: Exception) {
                status = TrimStatus.Error(
                    message = e.message ?: strings.error,
                    retryable = true
                )
            } finally {
                isBusy = false
            }
        }
    }

    fun clearStatus() {
        status = TrimStatus.Idle
    }

    fun showPermissionBanner() {
        showPermissionBanner = true
    }

    fun dismissPermissionBanner() {
        showPermissionBanner = false
    }

    override fun onCleared() {
        super.onCleared()
        previewJob?.cancel()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
