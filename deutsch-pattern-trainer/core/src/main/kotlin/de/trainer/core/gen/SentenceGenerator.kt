package de.trainer.core.gen

import de.trainer.core.content.Answer
import de.trainer.core.content.CourseIndex
import de.trainer.core.content.ExerciseItem
import de.trainer.core.content.VocabEntry
import de.trainer.core.patterns.PatternBank
import de.trainer.core.practice.PracticeItem
import de.trainer.core.practice.PracticeMode
import kotlin.random.Random

/**
 * Fresh sentences for a pattern, built from the words the learner already knows.
 *
 * Meaning comes from the course: every verb's collocations ("Musik hören", "früh aufstehen",
 * "einen Tisch reservieren") are natural verb + complement pairs written for the course. The generator
 * only changes what grammar decides — person, tense, mood, word order, clause type, negation — so
 * the sentences stay natural while the structure is practised with ever new words. One word from
 * the next lessons may appear per sentence (marked as new, with its Persian gloss): that is the
 * implicit vocabulary growth.
 *
 * Generated item ids encode every choice ("gen:PERF:A1.1-0013:0:2:0"), so an item can be rebuilt
 * later from its id alone (error book, reviews) and attempts count for the right pattern.
 */
enum class Template(val instructionFa: String) {
    PRES("جمله را در زمان حال بساز."),
    YN("سؤال بله/خیر بساز."),
    KEIN("جملهٔ منفی با kein بساز."),
    PERF("جمله را در Perfekt (گذشتهٔ گفتاری) بساز."),
    MODAL("جمله را با فعل وجهی بساز."),
    MODALQ("با فعل وجهی سؤال بله/خیر بساز."),
    TIME("جمله را با قید زمان در ابتدا بساز (فعل جایگاه دوم)."),
    FUT("جمله را در آینده با werden بساز."),
    PRAET("جمله را در Präteritum (گذشتهٔ نوشتاری) بساز."),
    MODALPRAET("جمله را با فعل وجهی در گذشته (Präteritum) بساز."),
    IMP_SIE("امر مؤدبانه با Sie بساز."),
    IMP_DU("امر با du بساز."),
    WUERDE("آرزو/تمایل با würde + gern بساز."),
    WEIL("جمله را با weil کامل کن (فعل آخر)."),
    DASS("جمله را با dass کامل کن (فعل آخر)."),
    OB("جمله را با ob کامل کن (فعل آخر)."),
}

data class Frame(
    val verb: VerbForms,
    val collocationIndex: Int,
    val complement: List<String>,
    /** complement negated with kein (null when the complement is not a plain noun phrase) */
    val negated: List<String>?,
    /** vocabulary entries the sentence uses (verb first) */
    val words: List<VocabEntry>,
)

data class GeneratedSentence(
    val id: String,
    val template: Template,
    val patternIds: List<String>,
    val cueDe: String,
    val instructionFa: String,
    val answer: String,
    val alternatives: List<String> = emptyList(),
    val words: List<VocabEntry>,
    val newWordIds: List<String>,
)

class SentenceGenerator(private val index: CourseIndex, private val bank: PatternBank) {
    private val lessonOrder: Map<String, Int> = index.course.lessons.associate { it.id to it.globalIndex }
    private val vocabOrder = { v: VocabEntry -> lessonOrder[v.lessonId] ?: Int.MAX_VALUE }

    /** all verb + complement frames of the course, by verb id */
    val frames: Map<String, List<Frame>> = buildFrames()

    private fun buildFrames(): Map<String, List<Frame>> = buildMap {
        for (v in index.course.vocabulary) {
            if (!v.isVerb || v.lemma in NON_PERSONAL || v.lemma.contains(' ')) continue
            if ("x" in v.verbFlags || "mod" in v.verbFlags) continue
            val forms = VerbForms(v)
            if (!forms.usable) continue
            val list = v.collocations.mapIndexedNotNull { i, col -> frame(forms, i, col) }
            if (list.isNotEmpty()) put(v.id, list)
        }
    }

    private fun frame(verb: VerbForms, i: Int, col: String): Frame? {
        val c = col.trim().removeSuffix(".")
        if (!c.endsWith(" " + verb.infinitive) && c != verb.infinitive) return null
        if (BAD.containsMatchIn(c)) return null
        val comp = c.removeSuffix(verb.infinitive).trim().split(" ").filter { it.isNotBlank() }
        if (comp.size > 4) return null
        // a transitive verb whose collocation lacks its object ("vom Bahnhof abholen", "sicher aufbewahren"):
        // fine as a dictionary phrase, wrong as a sentence
        val gov = verb.entry.government?.trim().orEmpty()
        val transitive = gov.startsWith("+Akk") || gov == "Akk"
        val hasObject = comp.isNotEmpty() && comp[0].lowercase() !in PREPOSITIONS && comp.any { it.first().isUpperCase() }
        if (transitive && !hasObject && (verb.prefix != null || comp.firstOrNull()?.lowercase() in PREPOSITIONS)) return null
        val words = mutableListOf(verb.entry)
        for (w in comp) {
            if (w.first().isUpperCase()) {
                val noun = index.nounForForm(w)?.first ?: return null   // unknown capitalised word: a name or a typo -> skip
                words += noun
            } else {
                (index.adjectiveForForm(w) ?: index.verbForForm(w))?.let { words += it }
            }
        }
        return Frame(verb, i, comp, negate(comp), words.distinctBy { it.id })
    }

    /** "den Kaffee" -> "keinen Kaffee", "Musik" -> "keine Musik", "einen neuen Job" -> "keinen neuen Job" */
    private fun negate(comp: List<String>): List<String>? {
        val noun = comp.lastOrNull()?.takeIf { it.first().isUpperCase() } ?: return null
        val (entry, plural) = index.nounForForm(noun) ?: return null
        val kein = when {
            plural -> "keine"
            entry.article == "der" -> "keinen"
            entry.article == "die" -> "keine"
            entry.article == "das" -> "kein"
            else -> return null
        }
        return when (comp.size) {
            1 -> listOf(kein, noun)
            2 -> {
                // kein negates indefinite noun phrases only (ein / no article); "den Plan" is negated with nicht
                val ok = when (comp[0]) {
                    "einen" -> entry.article == "der" && !plural
                    "eine" -> entry.article == "die" && !plural
                    "ein" -> entry.article == "das" && !plural
                    else -> false
                }
                if (ok) listOf(kein, noun) else null
            }
            3 -> if (comp[0] in setOf("einen", "eine", "ein") && !plural && index.adjectiveForForm(comp[1]) != null) listOf("k" + comp[0], comp[1], noun) else null
            else -> null
        }
    }

    // ---- templates -> bank patterns ---------------------------------------------------------------

    private fun pid(id: String) = id.takeIf { it in bank.byId }

    /** @param person null = patterns that hold for every person; secondary patterns need du / er,sie */
    fun patternsFor(t: Template, v: VerbForms, person: Person? = null): List<String> = listOfNotNull(
        when (t) {
            Template.PRES -> if (v.prefix != null) "VB08-01" else "VB01-01"
            Template.YN -> "SB02-02"
            Template.KEIN -> "NA15-02"
            Template.PERF -> when {
                v.prefix != null -> "VB08-03"
                v.auxIsSein -> "ZF03-02"
                else -> "ZF03-01"
            }
            Template.MODAL -> if (v.prefix != null) "VB08-02" else "VB05-01"
            Template.MODALQ -> "VB05-02"
            Template.TIME -> "ZF11-01"
            Template.FUT -> "ZF06-01"
            Template.PRAET -> "ZF04-03"
            Template.MODALPRAET -> "ZF04-02"
            Template.IMP_SIE -> "MD02-01"
            Template.IMP_DU -> "MD02-02"
            Template.WUERDE -> "MD04-01"
            Template.WEIL -> "NS01-01"
            Template.DASS -> "NS02-01"
            Template.OB -> "NS22-01"
        },
        // secondary structures the sentence also exercises
        if (t == Template.PERF && v.participle.endsWith("iert")) "VB15-03" else null,
        if ((t == Template.PRES || t == Template.TIME || t == Template.YN) && person != null && person.form in 1..2) stemChange(v) else null,
    ).mapNotNull(::pid).distinct()

    /** VB02-02 (fahren: fährt) or VB02-01 (geben: gibt, lesen: liest) when the verb changes its vowel in du/er */
    private fun stemChange(v: VerbForms): String? {
        val p3 = v.present(Person.ER)
        val umlaut = p3.any { it in "äöü" } && v.base.none { it in "äöü" }
        return when {
            umlaut -> "VB02-02"
            p3.contains('i') && !v.base.contains('i') && v.base !in VerbForms.IRREGULAR_PRESENT -> "VB02-01"
            else -> null
        }
    }

    /** templates able to produce sentences for a bank pattern */
    val templatesOf: Map<String, List<Template>> by lazy {
        val probe = frames.values.flatten().map { it.verb }.distinctBy { it.entry.id }
        buildMap<String, MutableSet<Template>> {
            for (t in Template.entries) for (v in probe) for (p in patternsFor(t, v, Person.ER)) getOrPut(p) { mutableSetOf() } += t
        }.mapValues { it.value.toList() }
    }

    fun supports(patternId: String) = templatesOf[patternId].orEmpty().isNotEmpty()

    // ---- building ---------------------------------------------------------------------------------

    fun build(t: Template, f: Frame, person: Person, modalIdx: Int = 0): GeneratedSentence? {
        val v = f.verb
        val subj = person.pronoun
        val comp = f.complement
        val pre = listOfNotNull(v.prefix)
        val negative = v.infinitive in NEGATIVE_EVENTS
        if ((t == Template.YN || t == Template.MODALQ) && person == Person.ICH) return null
        if (negative && t in setOf(Template.MODAL, Template.MODALQ, Template.MODALPRAET, Template.IMP_SIE, Template.IMP_DU, Template.WUERDE)) return null
        if ((t == Template.IMP_SIE || t == Template.IMP_DU) && comp.none { it.first().isUpperCase() }) return null
        if (v.infinitive in STATIVE && t in setOf(Template.WUERDE, Template.IMP_SIE, Template.IMP_DU, Template.TIME)) return null
        if (negative && t in setOf(Template.TIME, Template.FUT)) return null
        val modal = if ("gern" in comp) "möchten" else MODAL_ORDER[modalIdx % MODAL_ORDER.size]
        val words: List<String>
        val cue: String
        val alternatives = mutableListOf<String>()
        when (t) {
            Template.PRES -> { words = listOf(subj, v.present(person)) + comp + pre + "."; cue = "$subj · ${phrase(f)}" }
            Template.YN -> { words = listOf(v.present(person), subj) + comp + pre + "?"; cue = "$subj · ${phrase(f)} ?" }
            Template.KEIN -> {
                val neg = f.negated ?: return null
                words = listOf(subj, v.present(person)) + neg + pre + "."; cue = "$subj · ${phrase(f)} (kein)"
            }
            Template.PERF -> {
                val aux = if (v.auxIsSein) VerbForms.SEIN[person.form] else VerbForms.HABEN[person.form]
                words = listOf(subj, aux) + comp + v.participle + "."; cue = "$subj · ${phrase(f)} → Perfekt"
            }
            Template.MODAL -> { words = listOf(subj, VerbForms.MODALS.getValue(modal)[person.form]) + comp + v.infinitive + "."; cue = "$subj · $modal · ${phrase(f)}" }
            Template.MODALQ -> { words = listOf(VerbForms.MODALS.getValue(modal)[person.form], subj) + comp + v.infinitive + "?"; cue = "$subj · $modal · ${phrase(f)} ?" }
            Template.TIME -> {
                val time = TIME_WORDS[(f.collocationIndex + person.ordinal) % TIME_WORDS.size]
                words = listOf(time, v.present(person), subj) + comp + pre + "."; cue = "$time · $subj · ${phrase(f)}"
            }
            Template.FUT -> { words = listOf(subj, VerbForms.WERDEN[person.form]) + comp + v.infinitive + "."; cue = "$subj · ${phrase(f)} → Futur (werden)" }
            Template.PRAET -> {
                val pr = v.preterite(person) ?: return null
                words = listOf(subj, pr) + comp + pre + "."; cue = "$subj · ${phrase(f)} → Präteritum"
            }
            Template.MODALPRAET -> {
                if ("gern" in comp) return null
                val m = PAST_MODALS[modalIdx % PAST_MODALS.size]
                words = listOf(subj, VerbForms.weakPast(VerbForms.MODAL_PRETERITE.getValue(m), person)) + comp + v.infinitive + "."
                cue = "$subj · $m · ${phrase(f)} → Präteritum"
            }
            Template.IMP_SIE -> {
                if (v.base in VerbForms.IRREGULAR_PRESENT && v.base != "tun") return null
                words = listOf(v.base, "Sie", "bitte") + comp + pre + "!"; cue = "Sie · ${phrase(f)} (امر)"
            }
            Template.IMP_DU -> {
                val imp = v.imperativeDu() ?: return null
                words = listOf(imp, "bitte") + comp + pre + "!"; cue = "du · ${phrase(f)} (امر)"
                v.imperativeDuAlternative()?.let { alt -> alternatives += sentence(listOf(alt, "bitte") + comp + pre + "!") }
            }
            Template.WUERDE -> {
                if ("gern" in comp) return null
                words = listOf(subj, VerbForms.WUERDE[person.form], "gern") + comp + v.infinitive + "."; cue = "$subj · ${phrase(f)} (würde gern)"
            }
            Template.WEIL, Template.DASS, Template.OB -> {
                val (main, conj) = when (t) {
                    Template.WEIL -> (if (negative) "Das ist schade," else "Ich bin froh,") to "weil"
                    Template.DASS -> "Ich glaube," to "dass"
                    else -> "Ich weiß nicht," to "ob"
                }
                words = listOf(main, conj, subj) + comp + v.presentJoined(person) + "."
                cue = "$main $conj … · $subj · ${phrase(f)}"
            }
        }
        val answer = sentence(words)
        val pats = patternsFor(t, v, person)
        if (pats.isEmpty()) return null
        return GeneratedSentence(
            id = "gen:${t.name}:${v.entry.id}:${f.collocationIndex}:${person.ordinal}:$modalIdx",
            template = t, patternIds = pats, cueDe = cue, instructionFa = t.instructionFa, answer = answer, alternatives = alternatives,
            words = f.words, newWordIds = emptyList(),
        )
    }

    private fun phrase(f: Frame) = (f.complement + f.verb.infinitive).joinToString(" ")

    /** rebuilds a generated sentence from its id */
    fun fromId(id: String): GeneratedSentence? {
        val p = id.split(":")
        if (p.size != 6 || p[0] != "gen") return null
        val t = runCatching { Template.valueOf(p[1]) }.getOrNull() ?: return null
        val f = frames[p[2]]?.firstOrNull { it.collocationIndex == p[3].toIntOrNull() } ?: return null
        val person = Person.entries.getOrNull(p[4].toIntOrNull() ?: -1) ?: return null
        return build(t, f, person, p[5].toIntOrNull() ?: 0)
    }

    /** the frame key a learner can block ("this sentence is odd") */
    fun frameKey(id: String): String? = id.split(":").takeIf { it.size == 6 && it[0] == "gen" }?.let { "${it[2]}:${it[3]}" }

    fun patternsOfId(id: String): List<String> =
        if (id.startsWith("gen:")) id.split(":").let { p ->
            val t = runCatching { Template.valueOf(p[1]) }.getOrNull()
            val v = frames[p.getOrNull(2)]?.firstOrNull()?.verb
            val person = Person.entries.getOrNull(p.getOrNull(4)?.toIntOrNull() ?: -1)
            if (t == null || v == null) emptyList() else patternsFor(t, v, person)
        } else bank.itemPatterns[id].orEmpty()

    /**
     * Sentences for one pattern. [frontier] = global index of the furthest lesson the learner has reached:
     * every word comes from lessons up to it, except at most one word from the next [lookahead] lessons (new word).
     */
    fun generate(
        patternId: String, frontier: Int, count: Int, random: Random = Random.Default, lookahead: Int = 2,
        /** "verbId:collocationIndex" frames the learner reported as odd */
        blocked: Set<String> = emptySet(),
    ): List<GeneratedSentence> {
        val templates = templatesOf[patternId].orEmpty()
        if (templates.isEmpty()) return emptyList()
        val candidates = frames.values.flatten().filter { f -> "${f.verb.entry.id}:${f.collocationIndex}" !in blocked && templates.any { patternId in patternsFor(it, f.verb, Person.ER) } }.mapNotNull { f ->
            val above = f.words.filter { vocabOrder(it) > frontier }
            when {
                above.isEmpty() -> f to emptyList<String>()
                above.size == 1 && vocabOrder(above[0]) <= frontier + lookahead -> f to listOf(above[0].id)
                else -> null
            }
        }.shuffled(random)
        // mostly known words; about one sentence in four brings one new word
        val (withNew, known) = candidates.partition { it.second.isNotEmpty() }
        val pool = known.take(count * 4) + withNew.take(maxOf(1, count / 4))
        val out = mutableListOf<GeneratedSentence>()
        val usedVerbs = mutableSetOf<String>()
        for ((f, newIds) in pool.shuffled(random)) {
            if (out.size >= count) break
            if (!usedVerbs.add(f.verb.entry.id)) continue                    // one sentence per verb: variety
            val t = templates.filter { patternId in patternsFor(it, f.verb, Person.ER) }.randomOrNull(random) ?: continue
            val person = if (patternId in patternsFor(t, f.verb)) Person.entries.random(random)
                else listOf(Person.DU, Person.ER, Person.SIE_SG).random(random)
            val g = build(t, f, person, random.nextInt(MODAL_ORDER.size)) ?: continue
            if (patternId !in g.patternIds) continue
            out += g.copy(newWordIds = newIds)
        }
        return out
    }

    fun toPracticeItem(g: GeneratedSentence, lessonId: String): PracticeItem {
        val topics = g.patternIds.mapNotNull { bank.byId[it]?.topicId }.distinct()
        val item = ExerciseItem(id = g.id, type = "transformation", prompt = g.cueDe, answer = Answer(primary = g.answer, alternatives = g.alternatives), topicIds = topics,
            feedbackFa = g.words.joinToString(" · ") { "${it.headword} = ${it.glossFa}" })
        val gloss = g.words.map { (if (it.id in g.newWordIds) "🆕 " else "") + "${it.headword} = ${it.glossFa}" }
        return PracticeItem(item, "generated", lessonId, PracticeMode.TYPE_OR_SAY, g.cueDe, hint = g.instructionFa, glosses = gloss, newWordIds = g.newWordIds)
    }

    companion object {
        private val BAD = Regex("""jemand|etwas|\bsich\b|[()…/?!,;:]|\.\.\.|\bzu\b|\b(mich|dich|uns|euch|mir|dir)\b""")
        /** verbs whose subject is normally not a person: "Das kostet …", "Es regnet" */
        private val NON_PERSONAL = setOf(
            "kosten", "regnen", "schneien", "dauern", "gehören", "gefallen", "schmecken", "passen", "stattfinden", "klingeln",
            "funktionieren", "passieren", "geschehen", "scheinen", "lohnen", "fehlen", "wehtun", "stimmen", "klappen",
            "gelingen", "aussehen", "liegen", "stehen", "hängen", "brennen", "blühen", "wachsen", "steigen", "sinken", "regeln",
            "ansteigen", "zunehmen", "vergehen", "abhängen", "ausfallen", "gelten", "reichen", "dienen", "schwanken", "sinken", "auftreten", "entstehen", "herrschen", "bestehen", "betragen", "enthalten",
        )
        private val PREPOSITIONS = setOf("an", "auf", "aus", "bei", "mit", "nach", "von", "vom", "zum", "zur", "in", "im", "ins", "am", "über",
            "unter", "vor", "hinter", "neben", "zwischen", "für", "gegen", "ohne", "um", "durch", "seit", "bis", "beim", "aufs", "ans")
        /** events nobody wants or orders: no imperative, wish or modal sentence with them */
        private val NEGATIVE_EVENTS = setOf("verpassen", "verlieren", "scheitern", "fallen", "sterben", "vergessen", "verschlafen",
            "stolpern", "ertrinken", "verletzen", "leiden", "erkranken", "verunglücken", "zerbrechen", "versagen", "überleben",
            "streiten", "weinen", "frieren", "husten", "niesen", "lügen", "stehlen", "betrügen", "kündigen", "verschwenden",
            "ausrutschen", "verspäten", "entlassen", "durchfallen", "abstürzen", "explodieren", "schimpfen", "hassen", "fürchten", "warnen")
        /** states, not actions: no "würde gern", imperative or time-shifted "Morgen verstehst du …" */
        private val STATIVE = setOf("brauchen", "haben", "wissen", "kennen", "verstehen", "besitzen", "benötigen", "sein", "mögen",
            "können", "glauben", "meinen", "bedeuten", "heißen", "wiegen", "messen", "enthalten", "beherrschen", "erwerben")
        private val MODAL_ORDER = listOf("können", "müssen", "wollen", "möchten", "sollen", "dürfen")
        private val PAST_MODALS = listOf("können", "müssen", "wollen")
        private val TIME_WORDS = listOf("Heute", "Morgen", "Am Montag", "Jetzt", "Am Wochenende")

        fun sentence(words: List<String>): String {
            val sb = StringBuilder()
            for (w in words) {
                if (w == "." || w == "?" || w == "!") { sb.append(w); continue }
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(w)
            }
            return sb.toString().replaceFirstChar { it.uppercaseChar() }
        }
    }
}
