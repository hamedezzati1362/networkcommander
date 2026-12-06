package de.trainer.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.container
import de.trainer.app.speech.VoiceRole
import de.trainer.core.content.Explanation
import de.trainer.core.content.Pattern
import de.trainer.core.content.VocabEntry
import de.trainer.core.practice.LessonStep
import de.trainer.core.practice.faSegments

/* ----------------------------------------------------------------------------------------------------------
 * Mixed Persian / German text: Persian on one line, each German sentence on the next line (tap to hear).
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun FaText(s: String, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) {
    val segs = remember(s) { faSegments(s) }
    val fa = style.copy(textDirection = TextDirection.Rtl)   // a Persian line stays right-to-left even if it starts with a German word
    if (segs.size == 1 && !segs[0].isGerman) { Text(segs[0].text, style = fa, color = color); return }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        segs.forEach { seg ->
            if (seg.isGerman) GermanText(seg.text, key = "fa-${seg.text.hashCode()}", style = style, showIcon = false)
            else Text(seg.text, style = fa, color = color)
        }
    }
}

/** German-primary text: the German on its own left-to-right line (tap to hear), each Persian note in brackets below */
@Composable
fun DeText(s: String, key: String = s, style: TextStyle = MaterialTheme.typography.bodyLarge, showIcon: Boolean = true) {
    val segs = remember(s) { de.trainer.core.practice.deSegments(s) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        var first = true
        segs.forEach { seg ->
            if (seg.isGerman) { GermanText(seg.text, key = if (first) key else "$key-${seg.text.hashCode()}", style = style, showIcon = showIcon && first); first = false }
            else FaText("(" + seg.text + ")", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** a formula as coloured blocks, left to right; a block's Persian note sits small under it */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormulaChips(formula: String, compact: Boolean = false) {
    val alts = remember(formula) { de.trainer.core.practice.formulaChips(formula) }
    val colors = listOf(Color(0xFFDDE7F7), Color(0xFFE6F5EC), Color(0xFFFFF3E0), Color(0xFFF3E5F5), Color(0xFFE0F7FA))
    val main = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
        alts.forEach { chips ->
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
                    chips.forEachIndexed { k, chip ->
                        Column(Modifier.background(colors[k % colors.size], RoundedCornerShape(8.dp))
                            .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = if (compact) 2.dp else 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            if (chip.mainIsGerman) Text(chip.main, style = main.copy(textDirection = TextDirection.Ltr))
                            else CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { FaText(chip.main, style = main) }
                            chip.notes.forEach { n ->
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    FaText(n, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** an explanation of the course ("why"), with its tables */
@Composable
fun ExplanationCard(e: Explanation) {
    SectionCard(stripMarkup(e.title)) {
        e.blocks.forEach { b ->
            when (b.type) {
                "table" -> Column(Modifier.horizontalScroll(rememberScrollState())) {
                    if (b.header.isNotEmpty()) TableRow(b.header, header = true)
                    b.rows.forEach { TableRow(it, header = false) }
                }
                "note" -> Column(Modifier.fillMaxWidth().background(InfoBg, RoundedCornerShape(8.dp)).padding(8.dp)) {
                    FaText("📝 " + stripMarkup(b.text), style = MaterialTheme.typography.bodyMedium, color = Brand)
                }
                else -> FaText(stripMarkup(b.text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean) {
    Row(Modifier.background(if (header) InfoBg else Color.Transparent).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        cells.forEach { cell ->
            val c = stripMarkup(cell)
            Box(Modifier.widthIn(min = 64.dp)) {
                if (c.any { it in 'ا'..'ی' }) Text(c, style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium)
                else GermanText(c, showIcon = false, style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * Teaching a pattern step by step, like a teacher: the sentence frame -> each example (hear, understand, say) -> why.
 * -------------------------------------------------------------------------------------------------------- */

private sealed interface TeachCard {
    data object Frame : TeachCard
    data class Example(val i: Int) : TeachCard
    data class Why(val e: Explanation) : TeachCard
    data object Ready : TeachCard
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeachFlow(course: Course, step: LessonStep.Teach, nextLabel: String, onDone: () -> Unit) {
    val p = step.pattern
    val cards = remember(step.key) {
        listOf<TeachCard>(TeachCard.Frame) + p.examples.indices.map { TeachCard.Example(it) } +
            step.explanations.map { TeachCard.Why(it) } + TeachCard.Ready
    }
    var at by rememberSaveable(step.key) { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${(at + 1).fa()} / ${cards.size.fa()}", style = MaterialTheme.typography.labelLarge, color = Brand)
            Spacer(Modifier.width(10.dp))
            LinearProgressIndicator(progress = { (at + 1f) / cards.size }, modifier = Modifier.weight(1f).height(6.dp))
        }
        AnimatedContent(targetState = at, transitionSpec = { (fadeIn() + slideInVertically { it / 6 }) togetherWith fadeOut() }, label = "teach") { i ->
            when (val card = cards[i]) {
                TeachCard.Frame -> FrameCard(p)
                is TeachCard.Example -> ExampleCard(course, p, card.i)
                is TeachCard.Why -> Column {
                    Text("چرا این‌طور است؟", style = MaterialTheme.typography.titleMedium, color = Brand)
                    ExplanationCard(card.e)
                }
                TeachCard.Ready -> SectionCard {
                    Text("✔ این الگو را دیدید", style = MaterialTheme.typography.titleLarge, color = Ok)
                    Text("حالا با تمرین آن را در ذهن‌تان محکم کنید.", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (at > 0) OutlinedButton(onClick = { at-- }) { Text("قبلی") }
            Button(onClick = { if (at < cards.lastIndex) at++ else onDone() }, Modifier.weight(1f).height(50.dp)) {
                Text(when (cards[at]) {
                    TeachCard.Ready -> "▶  شروع تمرین"
                    is TeachCard.Why -> "فهمیدم، بعدی"
                    else -> "بعدی"
                }, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (cards[at] is TeachCard.Why) TextButton(onClick = { at = cards.lastIndex }) { Text("رد شدن از توضیح") }
        if (cards[at] == TeachCard.Ready) TextButton(onClick = onDone) { Text(nextLabel) }
    }
}

/** the sentence frame as coloured blocks + what it is used for + the words that fit its slots */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrameCard(p: Pattern) {
    SectionCard {
        Text("قالب جمله", style = MaterialTheme.typography.labelLarge, color = Brand)
        FormulaChips(p.formula)
        if (p.usageFa.isNotBlank()) { Spacer(Modifier.height(4.dp)); FaText(stripMarkup(p.usageFa)) }
        if (p.slots.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("کلمه‌هایی که در این قالب می‌نشینند (لمس کنید تا بشنوید):", style = MaterialTheme.typography.labelLarge)
            p.slots.forEach { s ->
                Text(s.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    s.fillers.forEach { f ->
                        Box(Modifier.border(1.dp, Brand.copy(alpha = .4f), RoundedCornerShape(16.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            GermanText(f, key = "${p.id}-${s.name}-$f", showIcon = false, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        if (p.constraintsFa.isNotBlank()) FaText("⚠ " + stripMarkup(p.constraintsFa), style = MaterialTheme.typography.bodyMedium, color = Warn)
    }
}

/** one example: it is spoken at once; the meaning is revealed on demand; the learner says it and gets checked */
@Composable
private fun ExampleCard(course: Course, p: Pattern, i: Int) {
    val c = LocalContext.current.container
    val haptic = LocalHapticFeedback.current
    val e = p.examples[i]
    var showFa by remember(p.id, i) { mutableStateOf(false) }
    var said by remember(p.id, i) { mutableStateOf<Pair<Boolean, String>?>(null) }
    LaunchedEffect(p.id, i) { c.speech.speak(e.de, "${p.id}-ex$i") }
    SectionCard {
        Text("مثال ${(i + 1).fa()} از ${p.examples.size.fa()}: گوش کنید و تکرار کنید", style = MaterialTheme.typography.labelLarge, color = Brand)
        Spacer(Modifier.height(6.dp))
        GermanText(e.de, key = "${p.id}-ex$i", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        if (e.fa.isNotBlank()) {
            if (showFa) Text(e.fa, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else OutlinedButton(onClick = { showFa = true }) { Text("👁  معنی فارسی") }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { c.speech.speak(e.de, "${p.id}-ex$i", slow = true) }) { Text("🐢 آهسته") }
            Spacer(Modifier.weight(1f))
            Text("حالا شما بگویید ", style = MaterialTheme.typography.labelLarge)
            MicButton(onHeard = { heard ->
                val r = heard.map { course.checker.compareSentence(e.de, it) }.minBy { it.issues.size }
                said = r.isCorrect to heard.first()
                haptic.performHapticFeedback(if (r.isCorrect) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
            }, onError = { said = false to it })
        }
        AnimatedVisibility(said != null) {
            said?.let { (ok, text) ->
                Column(Modifier.fillMaxWidth().background(if (ok) OkBg else WarnBg, RoundedCornerShape(10.dp)).padding(10.dp)) {
                    Text(if (ok) "✔ عالی، درست گفتید!" else "دوباره امتحان کنید", color = if (ok) Ok else Warn, style = MaterialTheme.typography.titleMedium)
                    if (text.isNotBlank()) GermanText(text, key = "said-$text", showIcon = false, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * Word cards: German side (spoken), tap to turn -> Persian, example. "I know it" / "again".
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun VocabCards(words: List<VocabEntry>, onFinished: () -> Unit) {
    val c = LocalContext.current.container
    val queue = remember(words) { mutableStateListOf<VocabEntry>().apply { addAll(words) } }
    var known by rememberSaveable { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    val v = queue.firstOrNull()
    if (v == null) {
        LaunchedEffect(Unit) { onFinished() }
        SectionCard { Text("✔ همهٔ ${words.size.fa()} واژه را مرور کردید.", style = MaterialTheme.typography.titleLarge, color = Ok) }
        return
    }
    LaunchedEffect(v.id) { flipped = false; c.speech.speak(v.headword, "card-${v.id}") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${known.fa()} از ${words.size.fa()} بلدم", style = MaterialTheme.typography.labelLarge, color = Ok)
            Spacer(Modifier.width(10.dp))
            LinearProgressIndicator(progress = { known.toFloat() / words.size }, modifier = Modifier.weight(1f).height(6.dp), color = Ok)
        }
        Card(
            Modifier.fillMaxWidth().heightIn(min = 230.dp).clickable { flipped = !flipped },
            colors = CardDefaults.cardColors(containerColor = if (flipped) Color(0xFFFFFDF5) else MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(3.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (v.variety == "AT") Text("🇦🇹 اتریشی", color = Brand, style = MaterialTheme.typography.labelMedium)
                GermanText(v.headword, key = "card-${v.id}", style = MaterialTheme.typography.headlineMedium)
                v.plural?.takeIf { v.isNoun && it.isNotBlank() && it != "—" }?.let {
                    Text("Plural: die $it", style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!flipped) {
                    Spacer(Modifier.height(16.dp))
                    Text("معنی‌اش را می‌دانید؟ لمس کنید تا کارت برگردد", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                } else {
                    Text(v.glossFa, style = MaterialTheme.typography.headlineSmall, color = Brand, textAlign = TextAlign.Center)
                    if (v.example.de.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        GermanText(v.example.de, key = "card-${v.id}-e", style = MaterialTheme.typography.bodyLarge)
                        if (v.example.fa.isNotBlank()) Text(v.example.fa, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { queue.removeAt(0); queue.add(v) }, Modifier.weight(1f).height(50.dp)) { Text("↺  دوباره") }
            Button(onClick = { queue.removeAt(0); known++ }, Modifier.weight(1f).height(50.dp)) { Text("✔  بلدم") }
        }
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * Dialogue as a chat: each tap brings (and speaks) the next line; then the learner takes a role.
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun DialogueChat(course: Course, d: de.trainer.core.content.Dialogue) {
    val c = LocalContext.current.container
    var shown by rememberSaveable(d.id) { mutableIntStateOf(0) }
    val speakers = remember(d.id) { d.lines.map { it.speaker }.distinct() }
    fun role(s: String) = if (speakers.indexOf(s) % 2 == 0) VoiceRole.PRIMARY else VoiceRole.SECONDARY
    fun reveal() {
        if (shown < d.lines.size) { val l = d.lines[shown]; c.speech.speak(l.de, "${d.id}#$shown", role(l.speaker)); shown++ }
    }
    SectionCard {
        if (d.sceneFa.isNotBlank()) FaText("📍 " + stripMarkup(d.sceneFa), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        d.lines.take(shown).forEachIndexed { i, l -> ChatBubble(l.speaker, l.de, l.fa, "${d.id}#$i", role(l.speaker), mine = speakers.indexOf(l.speaker) % 2 == 1) }
        Spacer(Modifier.height(6.dp))
        if (shown < d.lines.size) {
            Button(onClick = { reveal() }, Modifier.fillMaxWidth().height(50.dp)) {
                Text(if (shown == 0) "▶  شروع گفت‌وگو" else "▶  جملهٔ بعد (${(shown + 1).fa()} از ${d.lines.size.fa()})")
            }
        } else {
            Text("حالا شما جای یکی از آن‌ها صحبت کنید:", style = MaterialTheme.typography.titleSmall, color = Brand)
            RolePlay(course, d.id, d.lines.map { it.speaker to it.de }, speakers)
            TextButton(onClick = { shown = 0 }) { Text("↺ از اول") }
        }
    }
}

@Composable
private fun ChatBubble(speaker: String, de: String, fa: String, key: String, role: VoiceRole, mine: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top) {
        if (!mine) Avatar(speaker, Brand)
        Column(
            Modifier.widthIn(max = 290.dp)
                .background(if (mine) OkBg else InfoBg, RoundedCornerShape(14.dp))
                .padding(10.dp),
        ) {
            Text(speaker, style = MaterialTheme.typography.labelMedium, color = if (mine) Ok else Brand)
            GermanText(de, key = key, role = role, style = MaterialTheme.typography.bodyLarge)
            if (fa.isNotBlank()) Text(fa, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (mine) Avatar(speaker, Ok)
    }
}

@Composable
private fun Avatar(name: String, color: Color) {
    Box(Modifier.padding(horizontal = 4.dp).size(30.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}
