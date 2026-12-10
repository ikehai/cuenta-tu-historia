package org.cuentatuhistoria

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.math.abs

/** All camera operations and callbacks run on main; generation prevents late callbacks restarting capture. */
class Capture(private val context: Context, private val journal: Journal,
              private val message: (String) -> Unit, private val changed: (Boolean) -> Unit,
              private val finished: (Answer) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var recorder: MediaRecorder? = null
    private var previewSurface: Surface? = null
    private var current: Answer? = null
    private var generation = 0
    private var partNumber = 0
    private var started = false
    private var startedAt = 0L
    var elapsedSeconds by mutableLongStateOf(0L); private set
    var capturing by androidx.compose.runtime.mutableStateOf(false); private set
    private var previewSize: Size? = null
    private var sensorOrientation = 0
    var busy = false; private set
    private var bitrate = StorageBudget.BITS_PER_SECOND
    private var audioCallback: AudioManager.AudioRecordingCallback? = null
    private val monitor = object : Runnable {
        override fun run() {
            if(!busy) return
            elapsedSeconds = (SystemClock.elapsedRealtime() - startedAt) / 1000
            val free = StatFs(context.filesDir.path).availableBytes
            val bytes = journal.privateBytes()
            if(StorageBudget.mustStop(free, bytes)) {
                message("Queda poco espacio. Estamos guardando tu video.")
                stop()
                return
            }
            val mins = StorageBudget.minutes(free, bytes, bitrate)
            if(mins <= 20) message("Queda espacio para unos ${mins.coerceAtLeast(1)} minutos")
            handler.postDelayed(this, 1000)
        }
    }
    @SuppressLint("MissingPermission")
    fun start(question: Int, texture: TextureView) {
        if(busy) return
        if(context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            message("Necesitamos permiso para la cámara y el micrófono. Toca Grabar para intentarlo de nuevo."); return
        }
        if(!StorageBudget.canStart(StatFs(context.filesDir.path).availableBytes, journal.privateBytes())) {
            message("No hay espacio suficiente para empezar y guardar el video. Copia tus videos y libera espacio desde Galería o Archivos."); return
        }
        busy = true; changed(true)
        val token = ++generation
        try {
            val a = journal.begin(question, protectActive = true); current = a; partNumber = 0
            val manager = context.getSystemService(CameraManager::class.java)
            val id = manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT }
                ?: error("No hay cámara frontal")
            val characteristics = manager.getCameraCharacteristics(id)
            val sizes = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!.getOutputSizes(MediaRecorder::class.java)
            val format = MediaFormat.createVideoFormat("video/avc", 1280, 720)
            val encoderName = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
            val caps = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { it.name == encoderName }?.getCapabilitiesForType("video/avc")?.videoCapabilities
            val size = sizes.filter { it.width <= 1280 && it.height <= 720 && (caps == null || caps.isSizeSupported(it.width, it.height)) }
                .minByOrNull { abs(it.width - 1280) + abs(it.height - 720) } ?: error("No hay formato de grabación compatible")
            val fps = if(caps == null) 30 else minOf(30, caps.getSupportedFrameRatesFor(size.width, size.height).upper.toInt()).coerceAtLeast(15)
            val videoBitrate = caps?.bitrateRange?.clamp(1_800_000) ?: 1_800_000
            bitrate = videoBitrate + 96_000L
            sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            previewSize = size
            val rotation = sensorOrientation
            texture.surfaceTexture!!.setDefaultBufferSize(size.width, size.height)
            updatePreview(texture)
            previewSurface = Surface(texture.surfaceTexture)
            val r = MediaRecorder().also { recorder = it }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setVideoSize(size.width, size.height)
            r.setVideoFrameRate(fps)
            r.setVideoEncodingBitRate(videoBitrate)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setAudioChannels(1)
            r.setOrientationHint(rotation)
            r.setOutputFile(journal.part(a, partNumber))
            r.setMaxFileSize(StorageBudget.PART_BYTES)
            r.setOnInfoListener { _, what, _ ->
                if(token == generation) when(what) {
                    MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING -> runCatching {
                        r.setNextOutputFile(journal.part(a, ++partNumber))
                    }.onFailure { message("La grabación se interrumpió. Estamos intentando guardarla."); stop(true) }
                    MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED -> {
                        // The preceding file is finalized; make its bytes durable promptly.
                        runCatching { java.io.RandomAccessFile(journal.part(a, partNumber - 1), "rw").use { it.fd.sync() } }
                    }
                    MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED -> stop(true)
                }
            }
            r.setOnErrorListener { _, _, _ -> if(token == generation) { message("La grabación se interrumpió. Estamos intentando guardarla."); stop(true) } }
            r.prepare()
            val cb = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                    if(token == generation && configs.any { it.isClientSilenced }) {
                        message("El micrófono dejó de estar disponible. Estamos guardando el video."); stop(true)
                    }
                }
            }
            audioCallback = cb
            r.registerAudioRecordingCallback(context.mainExecutor, cb)
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    if(token != generation) { device.close(); return }
                    camera = device
                    val surfaces = listOf(previewSurface!!, r.surface)
                    device.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(s: CameraCaptureSession) {
                            if(token != generation) { s.close(); return }
                            session = s
                            try {
                                val request = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                    surfaces.forEach { addTarget(it) }
                                    set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                                    val ranges = characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                                    ranges?.filter { it.upper <= fps }?.maxByOrNull { it.lower }?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                                }.build()
                                s.setRepeatingRequest(request, null, handler)
                                r.start(); started = true; capturing = true
                                startedAt = SystemClock.elapsedRealtime(); elapsedSeconds = 0
                                message("")
                                handler.post(monitor)
                            } catch(_: Exception) { message("No se pudo iniciar la grabación. Puedes intentarlo de nuevo."); stop(true) }
                        }
                        override fun onConfigureFailed(s: CameraCaptureSession) { if(token == generation) { message("La cámara no pudo preparar el video. Inténtalo de nuevo."); stop(true) } }
                    }, handler)
                }
                override fun onDisconnected(device: CameraDevice) { device.close(); if(token == generation) stop(true) }
                override fun onError(device: CameraDevice, error: Int) { device.close(); if(token == generation) { message("La cámara dejó de estar disponible. Estamos intentando guardar el video."); stop(true) } }
            }, handler)
        } catch(_: Exception) { message("No se pudo abrir la cámara o el micrófono. Revisa los permisos e inténtalo de nuevo."); stop(true) }
    }
    fun stop(interrupted: Boolean = false) {
        if(!busy) return
        ++generation
        handler.removeCallbacks(monitor)
        val a = current
        var incomplete = interrupted
        runCatching { session?.stopRepeating() }
        if(started) runCatching { recorder?.stop() }.onFailure { incomplete = true }
        else incomplete = true
        audioCallback?.let { runCatching { recorder?.unregisterAudioRecordingCallback(it) } }
        audioCallback = null
        runCatching { session?.close() }; session = null
        runCatching { camera?.close() }; camera = null
        runCatching { recorder?.release() }; recorder = null
        previewSurface?.release(); previewSurface = null
        started = false; capturing = false; current = null; previewSize = null
        if(a != null) {
            // Flush finalized files before committing the normal-stop marker.
            journal.parts(a).forEach { file -> runCatching { java.io.RandomAccessFile(file, "rw").use { it.fd.sync() } } }
            runCatching { journal.update(a, "pending", partial = incomplete) }.onFailure { incomplete = true }
            Journal.active.remove(a.id)
        }
        busy = false; changed(false)
        if(a != null) finished(a.copy(state = "pending", partial = incomplete))
    }
    fun updatePreview(view: TextureView) {
        val size = previewSize ?: return
        if(view.width == 0 || view.height == 0) return
        view.setTransform(portraitPreviewTransform(view.width, view.height, size, sensorOrientation))
    }
}

/** This activity is portrait-only. TextureView already applies sensor orientation; undo stretching only.
 * See https://developer.android.com/codelabs/android-camera2-preview (Scaling the viewfinder).
 */
internal fun portraitPreviewTransform(width: Int, height: Int, size: Size, sensor: Int): Matrix {
    val w = width.toFloat(); val h = height.toFloat()
    val swapped = sensor % 180 != 0
    val sx = w / if(swapped) size.height else size.width
    val sy = h / if(swapped) size.width else size.height
    val scale = maxOf(sx, sy)
    return Matrix().apply {
        setScale(scale / sx, scale / sy, w / 2, h / 2)
    }
}
