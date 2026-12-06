package de.trainer.core.practice

import de.trainer.core.content.CourseIndex
import de.trainer.core.content.ExerciseBlock
import de.trainer.core.content.ExerciseItem

/**
 * How the app presents one exercise item. Addresses two content problems found in the audit:
 *  - substitution cues that already contain the inflected answer ("[dem Besucher]") are turned
 *    into base-form cues ("der Besucher", "(arbeiten)", "auf + das Sofa") so the learner must inflect;
 *    cues that cannot be un-inflected (names, adverbs) stay an oral substitution drill
 *    (say the whole sentence aloud — classic audio-lingual drill);
 *  - expansion/transformation items whose answer cannot be inferred from prompt + cue are
 *    practised as LISTEN_AND_REPRODUCE (hear the target, then say/type it from memory).
 */
enum class PracticeMode { TYPE_OR_SAY, CHOICE, LISTEN_AND_REPRODUCE, COMPREHENSION }

data class PracticeItem(
    val item: ExerciseItem,
    val kind: String,          // substitution, expansion, transformation, controlled, mastery, reading, errors
    val lessonId: String,
    val mode: PracticeMode,
    /** what the learner sees (German frame / prompt) */
    val promptDe: String,
    /** cue shown under the prompt (German word/phrase or Persian instruction) */
    val hint: String? = null,
    /** oral drill: the microphone is the primary input */
    val preferSpeech: Boolean = false,
    /** "hören = شنیدن" lines shown with generated sentences (🆕 marks a word the learner meets for the first time) */
    val glosses: List<String> = emptyList(),
    val newWordIds: List<String> = emptyList(),
    /** the instruction of the block this item belongs to ("حال ← Perfekt"), shown above the question */
    val taskFa: String? = null,
) {
    val id get() = item.id
    val expected get() = item.answer.primary
}

class PracticeBuilder(private val index: CourseIndex) {

    fun fromBlock(block: ExerciseBlock, kind: String, lessonId: String): List<PracticeItem> {
        val task = blockTask(block, kind)
        return block.allItems.map { build(it, kind, lessonId, block).let { p -> if (task != null) p.copy(taskFa = task) else p } }
    }

    /**
     * The block's own instruction, without the bookkeeping prefixes of the content
     * ("انتخابی | ch: …" -> "ch: …", "گسترش ۱ | Perfekt" -> "Perfekt"). An expansion block's taskFa is a separate
     * free follow-up task ("سه جمله با … بنویسید"), not the instruction of its steps, so it is not attached there.
     */
    fun blockTask(block: ExerciseBlock, kind: String = ""): String? {
        if (kind == "expansion") return null   // its title is a topic label ("بازتابی"), each step carries its own cue
        val title = block.title.substringAfterLast("|").trim()
            .removePrefix("الگو:").trim()
            .takeUnless { it.isBlank() || it.matches(Regex("(تمرین|گسترش|تبدیل).*[0-9۰-۹]+")) }
        return listOfNotNull(title, block.taskFa.takeIf { it.isNotBlank() && kind != "expansion" }).joinToString(" — ").ifBlank { null }
    }

    fun build(item: ExerciseItem, kind: String, lessonId: String, block: ExerciseBlock? = null): PracticeItem {
        if (item.type == "single-choice") return PracticeItem(item, kind, lessonId, PracticeMode.CHOICE, item.prompt)
        if (item.type == "comprehension") return PracticeItem(item, kind, lessonId, PracticeMode.COMPREHENSION, item.prompt)
        if (kind == "substitution") return substitution(item, lessonId, block)
        if (!isInferable(item, block)) {
            return PracticeItem(item, kind, lessonId, PracticeMode.LISTEN_AND_REPRODUCE, item.prompt, hint = item.cue)
        }
        return PracticeItem(item, kind, lessonId, PracticeMode.TYPE_OR_SAY, item.prompt, hint = item.cue)
    }

    private fun substitution(item: ExerciseItem, lessonId: String, block: ExerciseBlock?): PracticeItem {
        val frame = block?.frame
        val cue = item.cue ?: bracketCue(item.prompt)
        if (frame == null || cue == null || frame.count { it == '_' } < 3) {
            return PracticeItem(item, "substitution", lessonId, PracticeMode.TYPE_OR_SAY, item.prompt, hint = cue)
        }
        // 1) the cue forces other changes (subject -> verb form …): a genuine task as it stands
        if (!sameText(fill(frame, cue), item.answer.primary)) {
            return PracticeItem(item, "substitution", lessonId, PracticeMode.TYPE_OR_SAY, frame, hint = cue)
        }
        // 2) give the base form and let the learner inflect
        val base = baseFormCue(cue)
        if (base != null && !sameText(base, cue)) {
            return PracticeItem(item, "substitution", lessonId, PracticeMode.TYPE_OR_SAY, frame, hint = base)
        }
        // 2b) the cue is already the base form: hide the article ending so the gender must be recalled
        genderHint(cue)?.let { return PracticeItem(item, "substitution", lessonId, PracticeMode.TYPE_OR_SAY, frame, hint = it) }
        // 3) nothing to inflect: oral substitution drill
        return PracticeItem(item, "substitution", lessonId, PracticeMode.TYPE_OR_SAY, frame, hint = cue, preferSpeech = true)
    }

    /** At most one answer word that the learner cannot derive from prompt, cue or base sentence. */
    fun isInferable(item: ExerciseItem, block: ExerciseBlock?): Boolean {
        val src = words(item.prompt + " " + (item.cue ?: "") + " " + (block?.base ?: ""))
        val unknown = words(item.answer.primary).filter { it !in src && it !in FUNCTION_WORDS }
        return unknown.size <= 1
    }

    /**
     * Base form of a cue, or null:
     *  "dem netten Besucher" -> "der + nett + Besucher" · "den Kindern" -> "die Kinder" · "meinem Vater" -> "mein Vater"
     *  "auf dem Sofa" -> "auf + das Sofa" · "arbeitet" -> "(arbeiten)" · "warmen" -> "(warm)" · "euch" -> "(ihr)"
     *  "zu lernen" / "aufzustehen" -> "(lernen)" / "(aufstehen)"
     */
    fun baseFormCue(cue: String): String? {
        val parts = cue.trim().trimEnd('.', ',', '!', '?')
            .split(Regex("\\s+[–-]\\s+|\\s*…\\s*|\\s*→\\s*|\\s+")).filter { it.isNotBlank() }
            .flatMap { CONTRACTIONS[it.lowercase()] ?: listOf(it) }
        if (parts.isEmpty()) return null
        if (parts.size == 2 && parts[0].lowercase() == "zu") return index.verbForForm(parts.joinToString(""))?.let { "(${it.lemma})" }
            ?: if (index.isVerbLemma(parts[1])) "(${parts[1]})" else null
        // chunk: preposition | determiner + adjectives + noun | single word
        val out = mutableListOf<String>()
        var changed = false
        var i = 0
        while (i < parts.size) {
            val w = parts[i]
            // after a preposition the case is always the learner's decision
            if (w.lowercase() in PREPOSITIONS && i + 1 < parts.size) { out += w; changed = true; i++; continue }
            if (isDeterminer(w)) {
                var j = i + 1
                while (j < parts.size && index.adjectiveForForm(parts[j]) != null && index.nounForForm(parts[j]) == null) j++
                val np = if (j < parts.size && index.nounForForm(parts[j]) != null) parts.subList(i, j + 1) else null
                if (np != null) {
                    val base = nounPhrase(np)
                    if (base != null) { out += base; changed = changed || !sameText(base, np.joinToString(" ")); i = j + 1; continue }
                } else if (j > i + 1) { // determiner + adjective, noun is in the frame: "ein ruhiges" -> "ein- + ruhig"
                    out += "${detStem(w)} + " + parts.subList(i + 1, j).joinToString(" + ") { index.adjectiveForForm(it)!!.lemma }
                    changed = true; i = j; continue
                }
            }
            val single = singleWord(w)
            if (single != null) { out += single; changed = true } else out += w
            i++
        }
        return if (changed) out.joinToString(" + ") else null
    }

    private fun isDeterminer(w: String) = w.lowercase() in de.trainer.core.check.AnswerChecker.DETERMINERS
    private fun detStem(w: String): String {
        val d = w.lowercase()
        if (d in setOf("der", "die", "das", "den", "dem", "des")) return "d-"
        return listOf("kein", "mein", "dein", "sein", "ihr", "unser", "euer", "ein", "dies", "jed", "welch")
            .firstOrNull { d.startsWith(it) }?.let { "$it-" } ?: w
    }

    /** "der Stuhl" -> "d- + Stuhl", "eine Lampe" -> "ein- + Lampe", "meine Schwester" -> "mein- + Schwester". */
    fun genderHint(cue: String): String? {
        val parts = cue.trim().trimEnd('.', ',', '!', '?').split(Regex("\\s+"))
        if (parts.size != 2) return null
        index.nounForForm(parts[1]) ?: return null
        val det = parts[0].lowercase()
        val stem = when {
            det in setOf("der", "die", "das", "den", "dem", "des") -> "d-"
            else -> listOf("ein", "kein", "mein", "dein", "sein", "ihr", "unser", "euer", "dies", "jed", "welch")
                .firstOrNull { det.startsWith(it) }?.let { "$it-" } ?: return null
        }
        return "$stem + ${parts[1]}"
    }

    private fun singleWord(w: String): String? {
        PRONOUN_BASE[w.lowercase()]?.let { return "($it)" }
        index.adjectiveForForm(w)?.let { a -> return if (a.lemma.equals(w, true)) null else "(${a.lemma})" }
        index.verbForForm(w)?.let { v -> return "(${v.lemma})" }
        index.nounForForm(w)?.let { (n, plural) ->
            if (w.equals(n.lemma, true)) return null
            return if (plural) "(${n.lemma}, Pl.)" else "(${n.lemma})"
        }
        return null
    }

    private fun nounPhrase(parts: List<String>): String? {
        if (parts.size < 2) return null
        val (noun, plural) = index.nounForForm(parts.last()) ?: return null
        val baseDet = baseDeterminer(parts.first().lowercase(), noun.article ?: return null, plural) ?: return null
        val adjs = parts.subList(1, parts.size - 1).map { index.adjectiveForForm(it)?.lemma ?: return null }
        val nounBase = if (plural) noun.plural ?: return null else noun.lemma
        return if (adjs.isEmpty()) "$baseDet $nounBase" else (listOf(baseDet) + adjs + nounBase).joinToString(" + ")
    }

    private fun baseDeterminer(det: String, article: String, plural: Boolean): String? {
        if (det in setOf("der", "die", "das", "den", "dem", "des")) return if (plural) "die" else article
        val stems = listOf("ein", "kein", "mein", "dein", "sein", "ihr", "unser", "euer", "eur", "dies", "jed")
        val stem = stems.firstOrNull { det.startsWith(it) && det.length - it.length <= 2 } ?: return null
        val s = if (stem == "eur") "euer" else stem
        return when {
            s == "dies" -> if (plural) "diese" else when (article) { "der" -> "dieser"; "die" -> "diese"; else -> "dieses" }
            s == "jed" -> when (article) { "der" -> "jeder"; "die" -> "jede"; else -> "jedes" }
            plural -> if (s == "ein") null else if (s == "euer") "eure" else s + "e"
            article == "die" -> if (s == "euer") "eure" else s + "e"
            else -> s
        }
    }

    private fun fill(frame: String, cue: String): String {
        val cues = cue.split(Regex("\\s+[–-]\\s+|\\s*…\\s*|→"))
        var out = frame
        for (c in cues) out = out.replaceFirst(Regex("_{3,}"), c.trim())
        return out
    }

    private fun bracketCue(prompt: String) = Regex("\\[([^\\]]+)]").find(prompt)?.groupValues?.get(1)
    private fun norm(s: String) = s.lowercase().replace(Regex("[.!?]+$"), "").replace(Regex("\\s+"), " ").trim()
    private fun sameText(a: String, b: String) = norm(a) == norm(b)
    private fun words(s: String) = Regex("\\p{L}+").findAll(s.lowercase()).map { it.value }.toSet()

    companion object {
        private val FUNCTION_WORDS = setOf(
            "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem", "einer", "eines",
            "und", "oder", "aber", "nicht", "zu", "zum", "zur", "in", "im", "an", "am", "auf", "mit", "von", "vom",
            "ich", "du", "er", "sie", "es", "wir", "ihr", "mich", "dich", "mir", "dir", "sich", "ihm", "ihn", "uns", "euch",
        )
        private val PREPOSITIONS = setOf(
            "an", "auf", "hinter", "in", "neben", "über", "unter", "vor", "zwischen", "aus", "bei", "mit", "nach",
            "seit", "von", "zu", "durch", "für", "gegen", "ohne", "um", "wegen", "trotz", "während", "gegenüber",
        )
        private val CONTRACTIONS = mapOf(
            "zum" to listOf("zu", "dem"), "zur" to listOf("zu", "der"), "im" to listOf("in", "dem"),
            "ins" to listOf("in", "das"), "am" to listOf("an", "dem"), "ans" to listOf("an", "das"),
            "vom" to listOf("von", "dem"), "beim" to listOf("bei", "dem"),
        )
        /** object pronoun -> nominative (the learner produces the case form) */
        private val PRONOUN_BASE = mapOf(
            "mich" to "ich", "mir" to "ich", "dich" to "du", "dir" to "du", "ihn" to "er", "ihm" to "er",
            "uns" to "wir", "euch" to "ihr", "ihnen" to "sie (Plural)", "ihr" to "sie",
        )
    }
}
