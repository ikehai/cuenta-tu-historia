package org.cuentatuhistoria

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.TextureView
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.concurrent.Executors

/** Process-wide queue outlives Activity recreation. No background capture or network work. */
class AppModel private constructor(val app: Application) {
    val journal = Journal(app)
    private val publisher = Publisher(app, journal)
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    var working by mutableStateOf(false); private set
    var status by mutableStateOf("")
    var records by mutableStateOf<List<Pair<Answer, Boolean>>>(emptyList()); private set
    fun recover() {
        if(working) return
        working = true
        io.execute {
            val messages = journal.list().filter { it.id !in Journal.active }.mapNotNull { a ->
                try { publisher.publish(a).takeIf { it.isNotEmpty() } }
                catch(_: Exception) { "Hay un video pendiente de guardar. Conservamos las partes en este teléfono y volveremos a intentarlo al abrir la app. Puedes liberar espacio o tocar Reintentar guardado en Ajustes." }
            }
            refreshOnIo()
            main.post { if(messages.isNotEmpty()) status = messages.distinct().joinToString("\n"); working = false }
        }
    }
    fun save(a: Answer) {
        working = true; status = "Guardando tu video…"
        io.execute {
            val result = try { publisher.publish(a) } catch(_: Exception) {
                "Video pendiente de guardar. Conservamos sus partes en este teléfono. Libera espacio si hace falta y vuelve a abrir la app o toca Reintentar guardado en Ajustes."
            }
            refreshOnIo()
            main.post { status = result; working = false }
        }
    }
    fun refresh() { io.execute { refreshOnIo() } }
    private fun refreshOnIo() {
        val rows = journal.list().filter { it.state == "saved" }.map { a ->
            a to (a.uri != null && runCatching { app.contentResolver.openFileDescriptor(Uri.parse(a.uri), "r")?.use { true } ?: false }.getOrDefault(false))
        }
        main.post { records = rows }
    }
    companion object {
        @Volatile private var instance: AppModel? = null
        fun get(app: Application): AppModel = instance ?: synchronized(this) { instance ?: AppModel(app).also { instance = it } }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel
    private lateinit var capture: Capture
    private var recording by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = AppModel.get(application)
        capture = Capture(this, model.journal, { model.status = it }, { busy ->
            recording = busy
            if(busy) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }, { model.save(it) })
        setContent { JournalApp(model, capture, recording) }
    }
    override fun onResume() { super.onResume(); if(::capture.isInitialized && !capture.busy) model.recover() }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(!hasFocus && ::capture.isInitialized) capture.stop()
    }
    override fun onPause() { if(::capture.isInitialized) capture.stop(); super.onPause() }
    override fun onStop() { if(::capture.isInitialized) capture.stop(); super.onStop() }
}

private val Ink = Color(0xFF163A31)
private val Paper = Color(0xFFFAF6EE)
@Composable
fun JournalApp(model: AppModel, capture: Capture, recording: Boolean) {
    val context = LocalContext.current
    var question by remember { mutableIntStateOf(model.journal.position() ?: 1) }
    var welcome by remember { mutableStateOf(model.journal.position() == null) }
    var settings by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<Uri?>(null) }
    var preview by remember { mutableStateOf(false) }
    var denial by remember { mutableStateOf(false) }
    var texture by remember { mutableStateOf<TextureView?>(null) }
    var surfaceReady by remember { mutableStateOf(false) }
    fun startAfterPermission() { preview = true; denial = false; model.status = "Preparando la cámara…" }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if(result.values.all { it }) startAfterPermission() else {
            denial = true
            model.status = "Para grabar tu historia necesitamos la cámara y el micrófono. Toca Grabar para volver a dar permiso. Si el teléfono ya no lo pregunta, abre Permisos del teléfono y permite ambos."
        }
    }
    fun move(id: Int) { model.journal.move(id); question = id; model.status = "" }
    BackHandler {
        when {
            recording -> capture.stop()
            player != null -> player = null
            settings -> settings = false
            preview -> { preview = false; texture = null }
            !welcome && question > 1 -> move(question - 1)
            !welcome -> welcome = true
            else -> (context as? ComponentActivity)?.finish()
        }
    }
    LaunchedEffect(preview, surfaceReady, model.working) {
        val view = texture
        if(preview && surfaceReady && view != null && !capture.busy && !model.working) {
            capture.start(question, view)
            if(!capture.busy) { preview = false; surfaceReady = false; texture = null }
        }
    }
    var wasRecording by remember { mutableStateOf(false) }
    LaunchedEffect(recording) {
        if(wasRecording && !recording) { preview = false; surfaceReady = false; texture = null }
        wasRecording = recording
    }
    DisposableEffect(Unit) { onDispose { capture.stop() } }
    MaterialTheme(colorScheme = lightColorScheme(primary = Ink, onPrimary = Color.White, background = Paper, surface = Paper, onBackground = Ink, onSurface = Ink)) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp, vertical = 12.dp)) {
                if(player != null) {
                    Player(player!!, { player = null }, { model.status = "Este video ya no está disponible. Puede haberse borrado en Galería o Archivos." })
                } else if(settings) {
                    Text("Ajustes", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { settings = false }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Volver a la pregunta", fontSize = 20.sp) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Tus videos se guardan en Galería o Archivos, en Movies/Cuenta tu historia. Cada respuesta conserva su propio video.", fontSize = 20.sp)
                        Text("Guardar una copia", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Text("Copia el álbum por cable a una computadora, una tarjeta SD o una memoria USB. Abre el video copiado y comprueba que se ve y se oye antes de borrar la copia del teléfono desde Galería o Archivos.", fontSize = 20.sp)
                        Text("Compartir / guardar copia abre las aplicaciones de tu teléfono. La aplicación que elijas decide dónde guardar o subir el video. Abrir ese menú no confirma que se haya guardado una copia.", fontSize = 20.sp)
                        Text("Una hora de video suele ocupar entre 0,7 y 1 GB. El tamaño puede variar. La app reserva espacio adicional mientras guarda cada respuesta.", fontSize = 20.sp)
                        OutlinedButton(onClick = { model.recover() }, enabled = !model.working, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Reintentar guardado", fontSize = 20.sp) }
                        Status(model.status)
                        model.records.forEach { (a, available) ->
                            HorizontalDivider()
                            Text("Pregunta ${a.question} · Video ${a.take}", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text(a.filename, fontSize = 16.sp)
                            if(a.partial) Text("Recuperado parcialmente: el final pudo perderse.", fontSize = 18.sp)
                            if(!available) Text("Este video ya no está en el teléfono. Tus otras grabaciones y tu pregunta siguen guardadas.", fontSize = 20.sp)
                            else {
                                OutlinedButton(onClick = { player = Uri.parse(a.uri) }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Reproducir", fontSize = 20.sp) }
                                OutlinedButton(onClick = {
                                    val uri = Uri.parse(a.uri)
                                    try {
                                        context.contentResolver.openFileDescriptor(uri, "r")!!.close()
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri)
                                            clipData = ClipData.newRawUri("Video", uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(send, "Compartir / guardar copia"))
                                    } catch(_: Exception) { model.status = "No se pudo abrir el video para compartir. Comprueba si sigue en Galería o Archivos."; model.refresh() }
                                }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Compartir / guardar copia", fontSize = 20.sp) }
                            }
                        }
                        if(model.records.isEmpty()) Text("Aquí podrás reproducir tus videos cuando hayas guardado el primero.", fontSize = 20.sp)
                        Spacer(Modifier.height(16.dp))
                    }
                } else {
                    if(!recording && !preview) {
                        TextButton(onClick = { settings = true; model.refresh() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Ajustes", fontSize = 18.sp) }
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        if(welcome) {
                            Text("Cuenta tu historia, a tu ritmo", fontSize = 36.sp, lineHeight = 43.sp, fontWeight = FontWeight.Bold)
                            Text("Lee la pregunta y tómate el tiempo que necesites para pensar. Cuando quieras empezar, toca Grabar.", fontSize = 23.sp, lineHeight = 32.sp)
                            Text("No hay prisa. Puedes contar tu historia en un solo video o en varios. Si otro día recuerdas algo más, vuelve a la misma pregunta y graba otro video. Los anteriores se quedan guardados.", fontSize = 23.sp, lineHeight = 32.sp)
                            Text("Cada video se guarda en este teléfono. Puedes verlo en la galería, en el álbum Cuenta tu historia, o desde la app.", fontSize = 23.sp, lineHeight = 32.sp)
                        } else {
                            Text("Pregunta $question", fontSize = 22.sp, fontWeight = FontWeight.Medium)
                            Text(Questions.get(question).text, fontSize = 34.sp, lineHeight = 43.sp, fontWeight = FontWeight.Bold)
                            if(preview || recording) AndroidView(factory = { ctx ->
                                TextureView(ctx).apply {
                                    texture = this
                                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                        override fun onSurfaceTextureAvailable(s: android.graphics.SurfaceTexture, w: Int, h: Int) {
                                            surfaceReady = true
                                        }
                                        override fun onSurfaceTextureSizeChanged(s: android.graphics.SurfaceTexture, w: Int, h: Int) = Unit
                                        override fun onSurfaceTextureUpdated(s: android.graphics.SurfaceTexture) = Unit
                                        override fun onSurfaceTextureDestroyed(s: android.graphics.SurfaceTexture): Boolean { surfaceReady = false; capture.stop(); return true }
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth().height(220.dp).clipToBounds().background(Color.Black))
                            else Text("Tómate tu tiempo. Cuando quieras, toca Grabar.", fontSize = 22.sp, lineHeight = 30.sp)
                        }
                        Status(model.status)
                        if(denial) OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Permisos del teléfono", fontSize = 20.sp) }
                        Spacer(Modifier.height(12.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    if(welcome) {
                        Button(onClick = { move(model.journal.position() ?: 1); welcome = false }, Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                            Text(if(model.journal.position() == null) "Empezar con la pregunta 1" else "Seguir donde ibas", fontSize = 22.sp)
                        }
                    } else {
                        Button(onClick = {
                            if(recording || preview) { capture.stop(); preview = false; texture = null }
                            else if(!model.working) {
                                if(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startAfterPermission()
                                else permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            }
                        }, enabled = recording || preview || !model.working, modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if(recording || preview) Color(0xFF9B2C27) else Ink)) {
                            Text(if(recording || preview) "Detener" else "Grabar", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        }
                        if(!recording && !preview) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { if(question == 1) welcome = true else move(question - 1) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Atrás", fontSize = 20.sp) }
                            OutlinedButton(onClick = { if(question == 120) welcome = true else move(question + 1) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text(if(question == 120) "Terminar" else "Siguiente", fontSize = 20.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Status(text: String) {
    if(text.isNotBlank()) Text(text, fontSize = 20.sp, lineHeight = 28.sp, modifier = Modifier.fillMaxWidth())
}
@Composable private fun ColumnScope.Player(uri: Uri, close: () -> Unit, error: () -> Unit) {
    var video by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    Text("Tu video", fontSize = 28.sp, fontWeight = FontWeight.Bold)
    AndroidView(factory = { ctx -> VideoView(ctx).apply {
        video = this
        setOnPreparedListener { start() }
        setOnCompletionListener { playing = false }
        setOnErrorListener { _, _, _ -> failed = true; playing = false; error(); true }
        setVideoURI(uri)
    } }, modifier = Modifier.weight(1f).fillMaxWidth())
    if(failed) Text("Este video no está disponible. Comprueba si sigue en Galería o Archivos.", fontSize = 20.sp)
    Button(onClick = { video?.let { if(it.isPlaying) it.pause() else it.start(); playing = it.isPlaying } }, enabled = !failed, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if(playing) "Pausar" else "Reproducir", fontSize = 22.sp) }
    OutlinedButton(onClick = close, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Volver", fontSize = 22.sp) }
    DisposableEffect(Unit) { onDispose { video?.stopPlayback() } }
}
