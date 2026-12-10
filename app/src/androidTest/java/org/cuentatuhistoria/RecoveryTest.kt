package org.cuentatuhistoria

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RecoveryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private lateinit var journal: Journal
    @Before fun setup() { journal = Journal(context) }
    @After fun cleanup() {
        // Only synthetic answers created by these tests are removed.
        created.forEach { a ->
            journal.list().firstOrNull { it.id == a.id }?.uri?.let { runCatching { context.contentResolver.delete(Uri.parse(it), null, null) } }
            journal.dir(a).deleteRecursively()
            journal.writableDatabase.delete("answers", "id=?", arrayOf(a.id))
        }
        journal.close()
    }
    private val created = mutableListOf<Answer>()
    private fun answer(q: Int = 12) = journal.begin(q).also { created += it }
    private fun part(a: Answer, n: Int) {
        instrumentation.context.assets.open("synthetic.mp4").use { input -> journal.part(a, n).outputStream().use { input.copyTo(it) } }
    }
    private fun publicCount(a: Answer): Int = context.contentResolver.query(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf("_id"), "_display_name=?", arrayOf(a.filename), null)!!.use { it.count }
    @Test fun threePartsBecomeOneVerifiedVideoAndRetryIsIdempotent() {
        val a = answer(); (0..2).forEach { part(a, it) }; journal.update(a, "pending")
        Publisher(context, journal).publish(journal.list().single { it.id == a.id })
        val saved = journal.list().single { it.id == a.id }
        assertEquals("saved", saved.state)
        val duration = MediaFiles.verify(context, Uri.parse(saved.uri))
        assertTrue(duration in 5_800_000L..6_300_000L)
        assertEquals(1, publicCount(a))
        val ex = android.media.MediaExtractor()
        try {
            ex.setDataSource(context, Uri.parse(saved.uri), null)
            val audio = (0 until ex.trackCount).single { ex.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)!!.startsWith("audio/") }
            ex.selectTrack(audio)
            var previous = -1L
            while(ex.sampleTime >= 0) {
                if(previous >= 0) assertTrue("Added audio gap at a part boundary", ex.sampleTime - previous in 1L..23_222L)
                previous = ex.sampleTime
                if(!ex.advance()) break
            }
        } finally { ex.release() }
        assertFalse(journal.dir(a).exists())
        repeat(3) { Publisher(context, journal).publish(saved) }
        assertEquals(1, publicCount(a))
    }
    @Test fun corruptTailRecoversOriginalQuestionAndDoesNotExposeParts() {
        val a = answer(35); part(a, 0); part(a, 1)
        journal.part(a, 2).writeBytes(byteArrayOf(1,2,3,4))
        val result = Publisher(context, journal).publish(a)
        val saved = journal.list().single { it.id == a.id }
        assertTrue(result.contains("parcialmente")); assertTrue(saved.partial)
        assertEquals(35, saved.question); assertEquals(1, publicCount(a))
        assertTrue(MediaFiles.verify(context, Uri.parse(saved.uri)) in 3_800_000L..4_300_000L)
    }
    @Test fun liveRecordingIsLeftAloneByRecovery() {
        val a = journal.begin(12, protectActive = true).also { created += it }
        try {
            part(a, 0)
            assertEquals("", Publisher(context, journal).publish(a))
            assertTrue(journal.part(a, 0).exists())
            assertEquals("capturing", journal.list().single { it.id == a.id }.state)
            assertEquals(0, publicCount(a))
        } finally { Journal.active.remove(a.id) }
    }
    @Test fun unfinalizedFirstPartHasAccurateLostStatus() {
        val a = answer(); journal.part(a, 0).writeBytes(byteArrayOf(1,2,3))
        assertTrue(Publisher(context, journal).publish(a).contains("antes de poder guardar"))
        assertEquals("lost", journal.list().single { it.id == a.id }.state)
        assertEquals(0, publicCount(a))
    }
    @Test fun crashAfterMediaStoreInsertReusesSamePendingEntry() {
        val a = answer(); part(a, 0); journal.update(a, "pending")
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, android.content.ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, a.filename); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Publisher.ALBUM); put(MediaStore.Video.Media.IS_PENDING, 1)
        })!!
        // No URI persisted: model the exact insert-before-database crash window.
        Publisher(context, journal).publish(journal.list().single { it.id == a.id })
        val saved = journal.list().single { it.id == a.id }
        assertEquals(uri.lastPathSegment, Uri.parse(saved.uri).lastPathSegment)
        assertEquals(1, publicCount(a))
    }
    @Test fun crashAfterPublicationDoesNotDuplicateAndGalleryDeletionStaysDeleted() {
        val a = answer(); part(a, 0)
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, android.content.ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, a.filename); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Publisher.ALBUM); put(MediaStore.Video.Media.IS_PENDING, 1)
        })!!
        context.contentResolver.openOutputStream(uri)!!.use { output -> journal.part(a, 0).inputStream().use { it.copyTo(output) } }
        context.contentResolver.update(uri, android.content.ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        Publisher(context, journal).publish(a)
        val saved = journal.list().single { it.id == a.id }
        assertEquals("saved", saved.state); assertEquals(1, publicCount(a))
        context.contentResolver.delete(uri, null, null)
        Publisher(context, journal).publish(saved)
        assertEquals(0, publicCount(a))
    }
    @Test fun failedPublicationKeepsPrivatePartsForRetry() {
        val a = answer(); part(a, 0); part(a, 1)
        // Incompatible second part causes join failure after a pending entry was created.
        val invalid = journal.part(a, 1)
        // A valid video with a different orientation is not safe to concatenate.
        val rotated = File(context.cacheDir, "rotated.mp4")
        val mux = android.media.MediaMuxer(rotated.path, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val ex = android.media.MediaExtractor(); ex.setDataSource(invalid.path)
        mux.setOrientationHint(90)
        val outputs = (0 until ex.trackCount).map { mux.addTrack(ex.getTrackFormat(it)) }
        mux.start()
        val buffer = java.nio.ByteBuffer.allocate(2 * 1024 * 1024)
        val info = android.media.MediaCodec.BufferInfo()
        for(i in outputs.indices) {
            ex.selectTrack(i); ex.seekTo(0, android.media.MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            while(ex.sampleTime >= 0) {
                buffer.clear(); val size = ex.readSampleData(buffer, 0); if(size < 0) break
                info.set(0, size, ex.sampleTime, if(ex.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0); mux.writeSampleData(outputs[i], buffer, info)
                if(!ex.advance()) break
            }; ex.unselectTrack(i)
        }
        mux.stop(); mux.release(); ex.release(); rotated.copyTo(invalid, overwrite = true); rotated.delete()
        assertTrue(runCatching { Publisher(context, journal).publish(a) }.isFailure)
        assertTrue(journal.part(a, 0).exists()); assertTrue(journal.part(a, 1).exists())
        part(a, 1)
        Publisher(context, journal).publish(journal.list().single { it.id == a.id })
        assertEquals(1, publicCount(a)); assertEquals("saved", journal.list().single { it.id == a.id }.state)
    }
    @Test fun positionAndTakeNumbersSurviveDatabaseReopen() {
        val original = journal.position()
        journal.move(120)
        val first = answer(6); val second = answer(6)
        journal.close(); journal = Journal(context)
        assertEquals(120, journal.position())
        val third = answer(6)
        assertEquals(first.take + 1, second.take); assertEquals(second.take + 1, third.take)
        if(original != null) journal.move(original) else journal.writableDatabase.delete("position", null, null)
    }
}
