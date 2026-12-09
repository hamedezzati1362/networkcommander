package de.trainer.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.trainer.app.container
import de.trainer.app.speech.Heard
import de.trainer.app.speech.VoiceRole
import kotlinx.coroutines.launch

val Ok = Color(0xFF1B7F4B)
val OkBg = Color(0xFFE6F5EC)
val Warn = Color(0xFFA15C00)
val WarnBg = Color(0xFFFFF3E0)
val Bad = Color(0xFFB3261E)
val BadBg = Color(0xFFFDE9E7)
val Brand = Color(0xFF1F4E9C)
val Playing = Color(0xFFFFF59D)

/**
 * Every German string in the app goes through this: tap = play / stop, long press = slow.
 * The text is laid out left-to-right inside the right-to-left Persian UI; the spoken word is highlighted.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GermanText(
    text: String,
    modifier: Modifier = Modifier,
    key: String = text,
    role: VoiceRole = VoiceRole.PRIMARY,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    showIcon: Boolean = true,
    speakText: String = text,
) {
    val speech = LocalContext.current.container.speech
    val speaking by speech.speaking.collectAsState()
    val active = speaking?.key == key
    val range = if (active) speaking?.range else null
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier
                .background(if (active) Playing else Color.Transparent, RoundedCornerShape(6.dp))
                .combinedClickable(
                    onClick = { speech.toggle(speakText, key, role) },
                    onLongClick = { speech.speak(speakText, key, role, slow = true) },
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showIcon) {
                Icon(
                    if (active) Icons.Filled.GraphicEq else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "پخش", tint = Brand, modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            val annotated = buildAnnotatedString {
                if (range != null && range.first >= 0 && range.last < text.length && speakText == text) {
                    append(text.substring(0, range.first))
                    withStyle(SpanStyle(background = Color(0xFFFFD54F))) { append(text.substring(range.first, range.last + 1)) }
                    append(text.substring(range.last + 1))
                } else append(text)
            }
            Text(annotated, style = style.copy(textDirection = TextDirection.Ltr))
        }
    }
}

/** German + Persian line (example sentences, dialogue lines). */
@Composable
fun BilingualLine(de: String, fa: String?, key: String = de, role: VoiceRole = VoiceRole.PRIMARY, prefix: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (prefix != null) Text("$prefix: ", style = MaterialTheme.typography.labelLarge, color = Brand)
            GermanText(de, key = key, role = role)
        }
        if (!fa.isNullOrBlank()) Text(fa, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SectionCard(title: String? = null, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = Brand)
            content()
        }
    }
}

/** Mic button: asks for the permission on first use, listens in German, returns all alternatives. */
@Composable
fun MicButton(enabled: Boolean = true, onStart: () -> Unit = {}, onHeard: (List<String>) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val input = context.container.speechInput
    val scope = rememberCoroutineScope()
    var listening by remember { mutableStateOf(false) }
    fun start() {
        listening = true
        onStart()
        context.container.speech.stop()
        scope.launch {
            when (val h = input.listenOnce()) {
                is Heard.Text -> onHeard(h.alternatives)
                is Heard.Error -> onError(h.messageFa)
            }
            listening = false
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else onError("برای صحبت‌کردن، اجازهٔ میکروفون لازم است")
    }
    FilledIconButton(
        enabled = enabled && !listening,
        onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        },
    ) {
        if (listening) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Icon(Icons.Filled.Mic, contentDescription = "صحبت کنید")
    }
}
