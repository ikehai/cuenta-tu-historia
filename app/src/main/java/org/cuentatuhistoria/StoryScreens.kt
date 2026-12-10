package org.cuentatuhistoria

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal val Ink = Color(0xFF183C34)
internal val Paper = Color(0xFFF8F9F6)
private val Muted = Color(0xFF5D6F65)
private val Sage = Color(0xFFE6EDE6)
private val RecordingRed = Color(0xFFAC303E)
private val ControlShape = RoundedCornerShape(20.dp)

@Composable internal fun StoryHeader(settings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Tu historia", fontSize = 21.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButton(onClick = settings, modifier = Modifier.heightIn(min = 48.dp)) { Text("Ajustes", fontSize = 17.sp) }
    }
}

@Composable internal fun QuestionNavigation(question: Int, back: () -> Unit, next: () -> Unit) {
    if(LocalDensity.current.fontScale > 1.4f) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NavigationButton("Atrás", Modifier.fillMaxWidth(), back)
        NavigationButton(if(question == 120) "Terminar" else "Siguiente", Modifier.fillMaxWidth(), next)
    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationButton("Atrás", Modifier.weight(1f), back)
        NavigationButton(if(question == 120) "Terminar" else "Siguiente", Modifier.weight(1f), next)
    }
}

@Composable private fun NavigationButton(text: String, modifier: Modifier, action: () -> Unit) {
    OutlinedButton(onClick = action, modifier.heightIn(min = 56.dp), shape = RoundedCornerShape(16.dp)) { Text(text, fontSize = 20.sp) }
}

@Composable internal fun ColumnScope.WelcomeContent(question: Int, status: String) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Spacer(Modifier.height(20.dp))
        if(status.isNotBlank()) StatusPanel(status)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Tu vida,\ncon tu voz.", fontFamily = FontFamily.Serif, fontSize = 44.sp, lineHeight = 50.sp)
            Text("Conserva tus recuerdos en video, una pregunta a la vez.", fontSize = 21.sp, lineHeight = 29.sp, color = Muted)
        }
        Surface(color = Sage, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Text("Pregunta $question", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Muted)
                Text(Questions.get(question).text, fontFamily = FontFamily.Serif, fontSize = 27.sp, lineHeight = 35.sp)
                HorizontalDivider(color = Ink.copy(alpha = .12f))
                Text("Piensa un momento. Graba cuando quieras.", fontSize = 18.sp, lineHeight = 26.sp)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("A tu ritmo, sin prisa", fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text("Puedes volver otro día y seguir contando. Tus videos se guardan en este teléfono.", fontSize = 18.sp, lineHeight = 26.sp, color = Muted)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable internal fun ColumnScope.QuestionContent(question: Int, status: String, extra: @Composable () -> Unit) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Spacer(Modifier.height(16.dp))
        QuestionPosition(question)
        Text(Questions.get(question).text, fontFamily = FontFamily.Serif, fontSize = 34.sp, lineHeight = 42.sp)
        Text("Tómate tu tiempo. No tienes que recordarlo todo.", fontSize = 21.sp, lineHeight = 29.sp, color = Muted)
        if(status.isNotBlank()) StatusPanel(status)
        extra()
        Spacer(Modifier.height(16.dp))
    }
    Text("Cada recuerdo se guarda en este teléfono.", fontSize = 16.sp, lineHeight = 23.sp, color = Muted, modifier = Modifier.padding(bottom = 18.dp))
}

@Composable private fun QuestionPosition(question: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Pregunta $question", fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text("de 120", fontSize = 16.sp, color = Muted)
        }
        LinearProgressIndicator(progress = { question / 120f }, modifier = Modifier.fillMaxWidth().height(3.dp), color = Ink, trackColor = Sage, drawStopIndicator = {})
    }
}

@Composable internal fun ColumnScope.RecordingContent(question: Int, capturing: Boolean, elapsed: Long, status: String, camera: @Composable () -> Unit) {
    // Long questions and large accessibility fonts can scroll independently; the camera and stop remain visible.
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val questionHeight = maxHeight * .42f
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.heightIn(max = questionHeight).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pregunta $question", fontSize = 17.sp, color = Muted, fontWeight = FontWeight.Medium)
                Text(Questions.get(question).text, fontFamily = FontFamily.Serif, fontSize = 27.sp, lineHeight = 34.sp)
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF18231E))) {
                camera()
                if(!capturing) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(10.dp).background(if(capturing) RecordingRed else Muted, CircleShape))
        Text(if(capturing) "Grabando" else "Preparando…", fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if(capturing) Text(elapsedTime(elapsed), fontSize = 20.sp, fontWeight = FontWeight.Medium)
    }
    if(status.isNotBlank()) Box(Modifier.heightIn(max = 112.dp).verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) { StatusPanel(status) }
}

internal fun elapsedTime(seconds: Long): String = if(seconds < 3600)
    String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
else String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds % 3600 / 60, seconds % 60)

@Composable internal fun StatusPanel(text: String) {
    Surface(color = Sage, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text, fontSize = 18.sp, lineHeight = 26.sp, modifier = Modifier.padding(16.dp))
    }
}

@Composable internal fun RecordButton(active: Boolean, enabled: Boolean, action: () -> Unit) {
    Button(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp), shape = ControlShape,
        colors = ButtonDefaults.buttonColors(containerColor = if(active) RecordingRed else Ink), contentPadding = PaddingValues(18.dp)) {
        Box(Modifier.size(if(active) 16.dp else 14.dp).background(Color.White, if(active) RoundedCornerShape(3.dp) else CircleShape))
        Spacer(Modifier.width(12.dp))
        Text(if(active) "Detener" else "Grabar", fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
    }
}
