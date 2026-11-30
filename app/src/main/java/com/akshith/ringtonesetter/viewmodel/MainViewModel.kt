package com.akshith.ringtonesetter.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akshith.ringtonesetter.DownloadNotifier
import com.akshith.ringtonesetter.Downloader
import com.akshith.ringtonesetter.HistoryItem
import com.akshith.ringtonesetter.HistoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class DownloadState {
    object Idle : DownloadState()
    data class Downloading(val progress: Float) : DownloadState()
    data class Done(val uri: Uri) : DownloadState()
    data class Failed(val message: String) : DownloadState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    var downloadState by mutableStateOf<DownloadState>(DownloadState.Idle)
        private set

    var historyItems by mutableStateOf<List<HistoryItem>>(emptyList())
        private set

    var cacheSizeBytes by mutableLongStateOf(0L)
        private set

    var recentsSizeBytes by mutableLongStateOf(0L)
        private set

    /** Key of the URL currently loaded (or last attempted). Prevents duplicate downloads on recompose. */
    private var activeUrl: String? = null

    init {
        loadHistory()
    }

    fun loadHistory() {
        viewModelScope.launch {
            historyItems = withContext(Dispatchers.IO) {
                HistoryManager.getHistory(getApplication())
            }
        }
    }

    fun deleteHistory(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                HistoryManager.deleteHistoryItem(getApplication(), id)
            }
            loadHistory()
            refreshStorageInfo()
        }
    }

    fun refreshStorageInfo() {
        viewModelScope.launch {
            val (cache, recents) = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                HistoryManager.getCacheSizeBytes(app) to HistoryManager.getHistorySizeBytes(app)
            }
            cacheSizeBytes = cache
            recentsSizeBytes = recents
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                HistoryManager.clearAppCache(getApplication())
            }
            refreshStorageInfo()
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                HistoryManager.clearAllHistory(getApplication())
            }
            loadHistory()
            refreshStorageInfo()
        }
    }

    fun startDownload(url: String) {
        // Don't re-launch if we're already handling this exact URL
        if (activeUrl == url && downloadState !is DownloadState.Failed) return
        activeUrl = url
        val app = getApplication<Application>()
        viewModelScope.launch {
            downloadState = DownloadState.Downloading(0f)
            DownloadNotifier.showProgress(app, 0f)
            var lastNotifiedPct = -1
            try {
                val file = withContext(Dispatchers.IO) {
                    Downloader.download(app, url) { progress ->
                        downloadState = DownloadState.Downloading(progress)
                        val pct = progress.toInt()
                        if (pct >= lastNotifiedPct + 5 || pct == 100) {
                            lastNotifiedPct = pct
                            DownloadNotifier.showProgress(app, progress)
                        }
                    }
                }
                DownloadNotifier.showComplete(app)
                downloadState = DownloadState.Done(Uri.fromFile(file))
            } catch (e: Exception) {
                val msg = e.message ?: "Download failed"
                DownloadNotifier.showFailed(app, msg)
                downloadState = DownloadState.Failed(msg)
            }
        }
    }

    fun retry(url: String) {
        activeUrl = null
        startDownload(url)
    }

    fun reset() {
        activeUrl = null
        downloadState = DownloadState.Idle
        DownloadNotifier.cancel(getApplication())
    }
}
