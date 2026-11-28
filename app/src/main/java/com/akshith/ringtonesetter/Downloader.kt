package com.akshith.ringtonesetter

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

object Downloader {

    /** Pulls the url out of whatever text the share sheet sent (title + link, etc). */
    fun findUrl(text: String?): String? =
        text?.let { Regex("https?://\\S+").find(it)?.value }

    /**
     * Downloads the audio (or the whole video if the site has no separate audio stream,
     * which is common on Instagram) into the cache folder and returns the file.
     * Call from a background thread.
     */
    fun download(context: Context, url: String, onProgress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "dl").apply { deleteRecursively(); mkdirs() }

        fun run() {
            val req = YoutubeDLRequest(url).apply {
                addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                addOption("--no-playlist")
                addOption("-o", "${dir.absolutePath}/%(id)s.%(ext)s")
            }
            YoutubeDL.getInstance().execute(req, null) { progress, _, _ -> onProgress(progress) }
        }

        try {
            run()
        } catch (e: Exception) {
            // Sites change often and break yt-dlp. Update it once and retry.
            // Note: In some versions updateYoutubeDL might take an update channel.
            // We'll check this after sync.
            YoutubeDL.getInstance().updateYoutubeDL(context)
            run()
        }

        return dir.listFiles()?.firstOrNull { it.isFile && !it.name.endsWith(".part") }
            ?: error("Download finished but no file was found")
    }
}
