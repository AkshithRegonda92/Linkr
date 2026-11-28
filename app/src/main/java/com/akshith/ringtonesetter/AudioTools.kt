package com.akshith.ringtonesetter

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer

object AudioTools {

    /** Length of the shared file in milliseconds. */
    fun durationMs(context: Context, uri: Uri): Long {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            mmr.release()
        }
    }

    /**
     * Copies the audio track between startMs and endMs into an .m4a file
     * without re-encoding (lossless). Works when the source audio is AAC (most MP4/M4A).
     */
    fun extractTrimmed(context: Context, uri: Uri, startMs: Long, endMs: Long, out: File) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)

        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                trackIndex = i
                format = f
                break
            }
        }
        require(trackIndex >= 0 && format != null) { "No audio track found in this file" }

        extractor.selectTrack(trackIndex)
        extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

        if (out.exists()) out.delete()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val dstTrack = muxer.addTrack(format)
        muxer.start()

        val buffer = ByteBuffer.allocate(1 shl 20)
        val info = MediaCodec.BufferInfo()
        val endUs = endMs * 1000
        var baseUs = -1L

        try {
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val t = extractor.sampleTime
                if (t > endUs) break
                if (baseUs < 0) baseUs = t
                
                info.offset = 0
                info.size = size
                info.presentationTimeUs = t - baseUs
                info.flags = extractor.sampleFlags

                muxer.writeSampleData(dstTrack, buffer, info)
                extractor.advance()
            }
        } finally {
            try { muxer.stop() } catch (_: Exception) { }
            muxer.release()
            extractor.release()
        }
    }

    enum class Type { Ringtone, Notification, Alarm }

    /** Saves the file and sets it as the requested type. */
    fun setAs(context: Context, file: File, title: String, type: Type) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$title.m4a")
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
            put(MediaStore.Audio.Media.IS_RINGTONE, if (type == Type.Ringtone) 1 else 0)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, if (type == Type.Notification) 1 else 0)
            put(MediaStore.Audio.Media.IS_ALARM, if (type == Type.Alarm) 1 else 0)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val newUri = resolver.insert(collection, values) ?: error("Could not create MediaStore entry")

        resolver.openOutputStream(newUri)!!.use { os ->
            file.inputStream().use { it.copyTo(os) }
        }
        values.clear()
        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
        resolver.update(newUri, values, null, null)

        val ringtoneType = when (type) {
            Type.Ringtone -> RingtoneManager.TYPE_RINGTONE
            Type.Notification -> RingtoneManager.TYPE_NOTIFICATION
            Type.Alarm -> RingtoneManager.TYPE_ALARM
        }
        RingtoneManager.setActualDefaultRingtoneUri(context, ringtoneType, newUri)
    }
}
