package com.akshith.ringtonesetter

import android.content.ContentUris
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
import android.provider.ContactsContract
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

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
     * Samples [numBins] evenly-spaced amplitude peaks (0.12f..1.0f) across the audio track
     * using MediaExtractor + MediaCodec. Returns an empty list if decoding is unsupported.
     */
    fun extractWaveform(context: Context, uri: Uri, numBins: Int = 72): List<Float> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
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
            if (trackIndex < 0 || format == null) return emptyList()

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            if (durationUs <= 0L) return emptyList()

            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val peaks = FloatArray(numBins)
            val info = MediaCodec.BufferInfo()

            for (bin in 0 until numBins) {
                val targetUs = (bin.toLong() * durationUs) / numBins
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()

                var binPeak = 0f
                var attempts = 0
                while (attempts < 4) {
                    attempts++
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize >= 0) {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        } else {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            var maxAbs = 0
                            val step = (shortBuf.remaining() / 64).coerceAtLeast(1)
                            var idx = 0
                            while (idx < shortBuf.remaining()) {
                                val v = abs(shortBuf.get(idx).toInt())
                                if (v > maxAbs) maxAbs = v
                                idx += step
                            }
                            binPeak = maxOf(binPeak, maxAbs / 32768f)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (binPeak > 0f) break
                    }
                }
                peaks[bin] = binPeak
            }

            val globalMax = peaks.maxOrNull()?.takeIf { it > 0.01f } ?: return emptyList()
            peaks.map { (it / globalMax).coerceIn(0.12f, 1.0f) }
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    /** Returns the MIME type of the first audio track (e.g. "audio/mp4a-latm", "audio/opus"). */
    fun audioCodecMime(context: Context, uri: Uri): String? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("audio/") == true) return mime
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            try { extractor.release() } catch (_: Exception) {}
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

        val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
        if (mime == "audio/opus" || mime == "audio/vorbis") {
            extractor.release()
            throw IllegalArgumentException(
                "Unsupported audio format ($mime). WebM/Opus streams cannot be losslessly saved to .m4a yet."
            )
        }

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

    /** Saves the trimmed audio to the device's Music/RingtoneMaker folder via MediaStore. */
    fun saveToDevice(context: Context, file: File, title: String): Uri {
        return insertIntoMediaStore(
            context = context,
            file = file,
            title = title,
            relativePath = "${Environment.DIRECTORY_MUSIC}/RingtoneMaker",
            type = null
        )
    }

    /** Saves the file and sets it as the requested type. */
    fun setAs(context: Context, file: File, title: String, type: Type) {
        val newUri = insertIntoMediaStore(
            context = context,
            file = file,
            title = title,
            relativePath = Environment.DIRECTORY_RINGTONES,
            type = type
        )

        val ringtoneType = when (type) {
            Type.Ringtone -> RingtoneManager.TYPE_RINGTONE
            Type.Notification -> RingtoneManager.TYPE_NOTIFICATION
            Type.Alarm -> RingtoneManager.TYPE_ALARM
        }
        RingtoneManager.setActualDefaultRingtoneUri(context, ringtoneType, newUri)
    }

    /** Saves the file as a ringtone and assigns it to the specified contact. Returns the contact's display name. */
    fun setForContact(context: Context, file: File, title: String, contactUri: Uri): String {
        val ringtoneUri = insertIntoMediaStore(
            context = context,
            file = file,
            title = title,
            relativePath = Environment.DIRECTORY_RINGTONES,
            type = Type.Ringtone
        )
        val cv = ContentValues().apply {
            put(ContactsContract.Contacts.CUSTOM_RINGTONE, ringtoneUri.toString())
        }
        val updated = context.contentResolver.update(contactUri, cv, null, null)
        require(updated > 0) { "Could not update contact ringtone" }

        return context.contentResolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: "Contact"
    }

    data class SavedAudioItem(
        val uri: Uri,
        val title: String,
        val durationMs: Long,
        val sizeBytes: Long
    )

    /** Lists audio files saved by this app in Music/RingtoneMaker via MediaStore. */
    fun listSavedFiles(context: Context): List<SavedAudioItem> {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE
        )
        val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%RingtoneMaker%")
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        val items = mutableListOf<SavedAudioItem>()
        context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val durIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val uri = ContentUris.withAppendedId(collection, id)
                val title = cursor.getString(titleIdx) ?: "Audio"
                val dur = cursor.getLong(durIdx)
                val size = cursor.getLong(sizeIdx)
                items.add(SavedAudioItem(uri, title, dur, size))
            }
        }
        return items
    }

    /** Deletes a saved audio file from MediaStore. */
    fun deleteSavedFile(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    private fun insertIntoMediaStore(
        context: Context,
        file: File,
        title: String,
        relativePath: String,
        type: Type?
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$title.m4a")
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_MUSIC, if (type == null) 1 else 0)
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
        return newUri
    }
}
