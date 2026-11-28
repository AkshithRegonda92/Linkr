package com.akshith.ringtonesetter.viewmodel

import android.app.Application
import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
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
            val d = withContext(Dispatchers.IO) { AudioTools.durationMs(context, uri) }.toFloat()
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
        }
    }

    /** Update the selected range. Stops playback if the range changes mid-preview. */
    fun updateRange(newRange: ClosedFloatingPointRange<Float>) {
        if (isPlaying || isPaused) stopPreview()
        range = newRange
        currentPositionMs = newRange.start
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
                    stopPreview()
                    break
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
