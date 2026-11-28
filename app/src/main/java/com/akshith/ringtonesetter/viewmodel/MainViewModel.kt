package com.akshith.ringtonesetter.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
        }
    }

    fun startDownload(url: String) {
        // Don't re-launch if we're already handling this exact URL
        if (activeUrl == url && downloadState !is DownloadState.Failed) return
        activeUrl = url
        viewModelScope.launch {
            downloadState = DownloadState.Downloading(0f)
            try {
                val file = withContext(Dispatchers.IO) {
                    Downloader.download(getApplication(), url) { progress ->
                        downloadState = DownloadState.Downloading(progress)
                    }
                }
                downloadState = DownloadState.Done(Uri.fromFile(file))
            } catch (e: Exception) {
                downloadState = DownloadState.Failed(e.message ?: "Download failed")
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
    }
}
