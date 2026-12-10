package org.cuentatuhistoria

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Native MP4 remux: no re-encoding, same A/V offset in each part, bounded memory. */
object MediaFiles {
    data class Track(val index: Int, val format: MediaFormat, val first: Long, val last: Long, val count: Long, val step: Long)
    data class Clip(val tracks: List<Track>, val start: Long, val end: Long, val rotation: Int) {
        val durationUs get() = end - start
    }
    fun inspect(file: File): Clip = MediaExtractor().let { ex ->
        try { ex.setDataSource(file.path); inspect(ex, file.path) } finally { ex.release() }
    }
    private fun inspect(ex: MediaExtractor, path: String? = null): Clip {
        val tracks = (0 until ex.trackCount).mapNotNull { i ->
            val f = ex.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            if (!mime.startsWith("video/") && !mime.startsWith("audio/")) return@mapNotNull null
            ex.selectTrack(i)
            ex.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var first = -1L; var last = -1L; var count = 0L
            val sample = ByteBuffer.allocateDirect(4 * 1024 * 1024)
            while (ex.sampleTime >= 0) {
                val t = ex.sampleTime
                sample.clear()
                require(ex.readSampleData(sample, 0) > 0) { "Muestra incompleta" }
                require(t >= last) { "Tiempos de video no válidos" }
                if (first < 0) first = t
                last = t; count++
                if (!ex.advance()) break
            }
            ex.unselectTrack(i)
            require(count > 0) { "Pista vacía" }
            val step = if (mime.startsWith("audio/")) 1_024_000_000L / f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                       else 1_000_000L / (if(f.containsKey(MediaFormat.KEY_FRAME_RATE)) f.getInteger(MediaFormat.KEY_FRAME_RATE).coerceAtLeast(1) else 30)
            Track(i, f, first, last, count, step)
        }
        require(tracks.count { it.format.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") } == 1)
        require(tracks.count { it.format.getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") } == 1)
        val rotation = if(path == null) 0 else MediaMetadataRetriever().let { r ->
            try { r.setDataSource(path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0 } finally { r.release() }
        }
        return Clip(tracks, tracks.minOf { it.first }, tracks.maxOf { it.last + it.step }, rotation)
    }
    fun verify(context: Context, uri: Uri, expectedUs: Long? = null): Long {
        val ex = MediaExtractor()
        val clip = try { ex.setDataSource(context, uri, null); inspect(ex) } finally { ex.release() }
        require(clip.durationUs >= 100_000) { "Video demasiado breve" }
        if(expectedUs != null) require(abs(clip.durationUs - expectedUs) <= max(500_000, expectedUs / 50)) { "Duración incompleta" }
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: error("Sin duración")
            require(duration > 0 && abs(duration * 1000 - clip.durationUs) < 1_000_000)
            for (t in listOf(min(100_000, clip.durationUs / 4), (clip.durationUs - 100_000).coerceAtLeast(0))) {
                val frame = r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST) ?: error("No se pudo leer la imagen")
                frame.recycle()
            }
        } finally { r.release() }
        return clip.durationUs
    }
    private fun compatible(a: MediaFormat, b: MediaFormat): Boolean {
        val keys = listOf(MediaFormat.KEY_MIME, MediaFormat.KEY_WIDTH, MediaFormat.KEY_HEIGHT, MediaFormat.KEY_SAMPLE_RATE, MediaFormat.KEY_CHANNEL_COUNT)
        if(keys.any { a.containsKey(it) != b.containsKey(it) || (a.containsKey(it) && a.getStringOrInteger(it) != b.getStringOrInteger(it)) }) return false
        return (0..2).all { i -> val x = a.getByteBuffer("csd-$i"); val y = b.getByteBuffer("csd-$i"); x == y }
    }
    private fun MediaFormat.getStringOrInteger(key: String): Any? = if(key == MediaFormat.KEY_MIME) getString(key) else getInteger(key)
    fun join(context: Context, parts: List<File>, clips: List<Clip>, uri: Uri): Long {
        require(parts.isNotEmpty() && clips.size == parts.size)
        val cr = context.contentResolver
        cr.openFileDescriptor(uri, "rwt")!!.use { fd ->
            val mux = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var started = false
            try {
                mux.setOrientationHint(clips.first().rotation)
                val formats = clips.first().tracks.associate { it.format.getString(MediaFormat.KEY_MIME)!! to it.format }
                val output = formats.mapValues { mux.addTrack(it.value) }
                mux.start(); started = true
                var duration = 0L
                var previousAudioLast: Long? = null
                var previousVideoLast: Long? = null
                val buffer = ByteBuffer.allocateDirect(4 * 1024 * 1024)
                val info = MediaCodec.BufferInfo()
                parts.zip(clips).forEach { (file, clip) ->
                    require(clip.rotation == clips.first().rotation)
                    val audio = clip.tracks.single { it.format.getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
                    val video = clip.tracks.single { it.format.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
                    val shift = Timeline.shift(audio.first, video.first, audio.step, previousAudioLast, previousVideoLast)
                    val ex = MediaExtractor()
                    try {
                        ex.setDataSource(file.path)
                        clip.tracks.forEach { track ->
                            val mime = track.format.getString(MediaFormat.KEY_MIME)!!
                            require(compatible(formats.getValue(mime), track.format)) { "Las partes no son compatibles" }
                            ex.selectTrack(track.index)
                            ex.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                            while(ex.sampleTime >= 0) {
                                buffer.clear()
                                val size = ex.readSampleData(buffer, 0)
                                if(size < 0) break
                                require(size <= buffer.capacity())
                                info.set(0, size, shift + ex.sampleTime, if(ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                                mux.writeSampleData(output.getValue(mime), buffer, info)
                                if(!ex.advance()) break
                            }
                            ex.unselectTrack(track.index)
                        }
                    } finally { ex.release() }
                    previousAudioLast = shift + audio.last
                    previousVideoLast = shift + video.last
                    duration = maxOf(duration, shift + clip.end)
                }
                mux.stop(); started = false
                fd.fileDescriptor.sync()
                return duration
            } finally { if(started) runCatching { mux.stop() }; mux.release() }
        }
    }
}

/** Serialized by AppModel's single IO executor. Filename is the durable idempotency key. */
class Publisher(private val context: Context, private val journal: Journal) {
    private val cr = context.contentResolver
    private val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    companion object { const val ALBUM = "Movies/Cuenta tu historia/" }
    private fun find(a: Answer): Uri? = cr.query(MediaStore.setIncludePending(collection), arrayOf(MediaStore.Video.Media._ID),
        "${MediaStore.Video.Media.DISPLAY_NAME}=? AND ${MediaStore.Video.Media.RELATIVE_PATH}=?", arrayOf(a.filename, ALBUM), null)?.use {
        if(it.moveToFirst()) ContentUris.withAppendedId(collection, it.getLong(0)) else null
    }
    private fun makePublic(uri: Uri) {
        check(cr.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null) == 1) { "No se pudo publicar el video" }
        check(cr.query(uri, arrayOf(MediaStore.Video.Media.IS_PENDING), null, null, null)?.use { it.moveToFirst() && it.getInt(0) == 0 } == true) { "El video sigue pendiente" }
    }
    fun publish(a: Answer): String {
        if(a.id in Journal.active) return ""
        if(a.state == "saved") { journal.dir(a).deleteRecursively(); return "" }
        if(a.state == "lost") return ""
        val existing = a.uri?.let { value ->
            val savedUri = Uri.parse(value)
            runCatching { cr.query(savedUri, arrayOf(MediaStore.Video.Media._ID), null, null, null)?.use { if(it.moveToFirst()) savedUri else null } }.getOrNull()
        } ?: find(a)
        if(existing != null && runCatching { MediaFiles.verify(context, existing) }.isSuccess) {
            // A verified pending file may be complete after a crash, too.
            val pending = cr.query(existing, arrayOf(MediaStore.Video.Media.IS_PENDING), null, null, null)?.use { it.moveToFirst() && it.getInt(0) == 1 } ?: true
            // Only reuse pending content if an expected duration was committed after full merge.
            val receipt = File(journal.dir(a), "verified")
            if(!pending || receipt.exists() && runCatching { MediaFiles.verify(context, existing, receipt.readText().toLong()) }.isSuccess) {
                makePublic(existing)
                MediaFiles.verify(context, existing)
                journal.update(a, "saved", existing.toString())
                journal.dir(a).deleteRecursively()
                return if(a.partial) "Video recuperado parcialmente. El final pudo perderse." else "Video guardado en este teléfono."
            }
        }
        val all = journal.parts(a).filter { it.length() > 0 }
        val usable = mutableListOf<File>(); val clips = mutableListOf<MediaFiles.Clip>()
        var damaged = false
        for(file in all) {
            val clip = runCatching { MediaFiles.inspect(file) }.getOrNull()
            if(clip == null) { damaged = true; break } // Keep only the contiguous finalized prefix.
            usable += file; clips += clip
        }
        if(usable.isEmpty()) {
            journal.update(a, "lost", partial = true)
            existing?.let { cr.delete(it, null, null) }
            journal.dir(a).deleteRecursively()
            return "La grabación terminó antes de poder guardar imágenes y sonido. Puedes grabar de nuevo."
        }
        val partial = a.partial || a.state == "capturing" || damaged
        journal.update(a, "pending", existing?.toString(), partial)
        val uri = existing ?: cr.insert(collection, ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, a.filename)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, ALBUM)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }) ?: error("No se pudo preparar el álbum")
        journal.update(a, "pending", uri.toString(), partial)
        cr.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 1) }, null, null)
        val expected = MediaFiles.join(context, usable, clips, uri)
        MediaFiles.verify(context, uri, expected)
        // Durable receipt permits reuse only after the entire join has been verified.
        val receipt = File(journal.dir(a), "verified")
        java.io.FileOutputStream(receipt).use { it.write(expected.toString().toByteArray()); it.fd.sync() }
        makePublic(uri)
        MediaFiles.verify(context, uri, expected)
        journal.update(a, "saved", uri.toString(), partial)
        journal.dir(a).deleteRecursively()
        return if(partial) "Video recuperado parcialmente. El final pudo perderse." else "Video guardado en este teléfono."
    }
}
