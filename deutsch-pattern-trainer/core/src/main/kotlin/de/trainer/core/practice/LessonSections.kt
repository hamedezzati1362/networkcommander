package de.trainer.core.practice

import de.trainer.core.content.Lesson
import de.trainer.core.patterns.PatternBank

/**
 * A lesson as the learner sees it: one section per topic it teaches, in teaching order
 * (words -> pattern 1 -> pattern 2 … -> use in real situations -> final test). A pattern's section holds its own
 * teaching and its own exercises, so the learner finishes one topic before the next begins.
 */
data class LessonSection(
    val key: String,
    val icon: String,
    val titleFa: String,
    /** one short line under the title: the pattern's formula (German) or a few words */
    val subtitle: String,
    val subtitleIsGerman: Boolean,
    val parts: List<LessonPart>,
    /** a pattern that was taught in an earlier lesson and is only revised here */
    val isReview: Boolean = false,
)

data class LessonPart(
    /** stable key, also the progress key: "<lessonId>/<key>" */
    val key: String,
    val titleFa: String,
    val step: LessonStep,
    val guide: ExerciseGuide? = null,
) {
    /** number of questions, if the part is an exercise */
    val questions: Int get() = when (step) {
        is LessonStep.Drill -> step.items.size
        is LessonStep.MasteryTest -> step.items.size
        is LessonStep.ReadingListening -> step.items.size
        else -> 0
    }
    val isExercise get() = questions > 0
    /** rough time on task in minutes (for the learner's planning) */
    val minutes: Int get() = when (step) {
        is LessonStep.Vocabulary -> (step.words.size / 6).coerceAtLeast(3)
        is LessonStep.Patterns -> 3 * step.lesson.patterns.size.coerceAtLeast(1)
        is LessonStep.Dialogues -> 4 * step.lesson.dialogues.size.coerceAtLeast(1)
        is LessonStep.Production -> 8
        is LessonStep.Summary -> 4
        is LessonStep.Intro -> 3
        is LessonStep.Teach -> 2 + step.pattern.examples.size / 2 + step.explanations.size
        else -> (questions / 3).coerceAtLeast(2)   // ~20 s per question
    }
}

/** How an exercise works, in plain Persian, with a worked example taken from its own first question. */
data class ExerciseGuide(
    val titleFa: String,
    val whatFa: String,
    val howFa: List<String>,
    val example: Example?,
) {
    data class Example(val prompt: String, val cue: String?, val answer: String, val taskFa: String?,
                       val promptLabelFa: String?, val cueLabelFa: String, val instructionFa: String)

    companion object {
        fun forDrill(key: String, items: List<PracticeItem>): ExerciseGuide {
            val (title, what, how) = TEXT[key] ?: TEXT.getValue("default")
            val ex = items.firstOrNull { it.mode == PracticeMode.TYPE_OR_SAY } ?: items.firstOrNull()
            return ExerciseGuide(title, what, how, ex?.takeIf { key != "mastery" && key != "reading" }?.let {
                Example(promptWithoutCue(it), it.hint?.takeIf { h -> h.isNotBlank() && it.mode != PracticeMode.CHOICE }, it.expected, it.taskFa,
                    promptLabel(it), cueLabel(it), instruction(it))
            })
        }

        /** expansion prompts repeat their cue in brackets ("Ich freue mich.  [du]"); the cue is shown on its own line */
        fun promptWithoutCue(p: PracticeItem): String {
            val h = p.hint?.trim().orEmpty()
            return if (h.isNotEmpty() && p.promptDe.trimEnd().endsWith("[$h]")) p.promptDe.trimEnd().removeSuffix("[$h]").trim() else p.promptDe
        }

        /** what the cue line is called, so the learner knows what to do with it */
        fun cueLabel(p: PracticeItem): String = when (p.kind) {
            "substitution" -> "کلمهٔ جدید:"
            "expansion" -> "تغییر بده / اضافه کن:"
            "vocab" -> "راهنما:"
            else -> "نشانه:"
        }

        /** what the prompt line is called */
        fun promptLabel(p: PracticeItem): String? = when {
            p.mode == PracticeMode.CHOICE -> null
            p.mode == PracticeMode.LISTEN_AND_REPRODUCE -> "جمله:"
            p.kind == "substitution" -> "جملهٔ الگو:"
            p.kind == "expansion" -> "جملهٔ پایه:"
            p.kind == "errors" -> "جملهٔ غلط:"
            p.kind == "vocab" -> null
            p.kind == "transformation" -> "جمله یا کلمه‌ها:"
            else -> null
        }

        /** the one-line instruction shown on every question */
        fun instruction(p: PracticeItem): String = when {
            p.mode == PracticeMode.CHOICE -> "گزینهٔ درست را انتخاب کنید."
            p.mode == PracticeMode.LISTEN_AND_REPRODUCE -> "جمله را بشنوید، بعد بدون نگاه کردن آن را بگویید یا بنویسید."
            p.kind == "vocab" -> "معادل آلمانی را بنویسید یا بگویید. اسم‌ها را با آرتیکل بنویسید ($LRI" + "der / die / das" + "$PDI)."
            p.kind == "substitution" && p.preferSpeech -> "کلمهٔ داده‌شده را در جای خالی بگذارید و کل جمله را بلند بگویید."
            p.kind == "substitution" -> "کلمهٔ داده‌شده را در جای خالی (___) بگذارید و کل جمله را بنویسید. اگر لازم است شکلش را عوض کنید (آرتیکل، پایانه، صرف فعل)."
            p.kind == "expansion" -> "جمله را با بخش داده‌شده کامل‌تر کنید و کل جملهٔ جدید را بنویسید."
            p.kind == "transformation" -> "جمله را طبق دستور تغییر دهید و جملهٔ جدید را کامل بنویسید."
            p.kind == "errors" -> "این جمله یک غلط دارد. جملهٔ درست را کامل بنویسید."
            p.kind == "reading" -> "به پرسش دربارهٔ متن یا فایل صوتی پاسخ دهید."
            p.kind == "mastery" -> "پاسخ را کامل بنویسید یا بگویید."
            else -> "پاسخ آلمانی را بنویسید یا بگویید."
        }

        private val TEXT: Map<String, Triple<String, String, List<String>>> = mapOf(
            "vocab" to Triple("تمرین واژه", "واژه‌های تازهٔ همین درس را از حفظ به آلمانی برمی‌گردانید.",
                listOf("معنی فارسی را می‌بینید.", "واژهٔ آلمانی را بنویسید یا بگویید؛ اسم را با آرتیکل.", "در سؤال‌های آرتیکل فقط der / die / das را انتخاب کنید.")),
            "substitution" to Triple("جایگزینی", "یک جملهٔ ثابت دارید؛ هر بار فقط یک کلمه عوض می‌شود. این‌طور الگو در ذهن‌تان می‌نشیند.",
                listOf("جملهٔ الگو را با جای خالی ___ می‌بینید.", "زیرش «کلمهٔ جدید» آمده است.", "کلمه را در جای خالی بگذارید، اگر لازم است شکلش را درست کنید، و کل جمله را بنویسید یا بگویید.")),
            "expansion" to Triple("گسترش جمله", "یک جملهٔ کوتاه را قدم‌به‌قدم بلندتر می‌کنید (زمان، مکان، دلیل …).",
                listOf("جملهٔ پایه را می‌بینید.", "دستور قدم (مثلاً «+ زمان») را دنبال کنید.", "کل جملهٔ بلندتر را بنویسید.")),
            "transformation" to Triple("تبدیل جمله", "یک جمله را به شکل دیگری درمی‌آورید (مثلاً حال ← گذشته، مفرد ← جمع).",
                listOf("بالای هر سؤال «دستور» آمده است، مثلاً «حال ← Perfekt».", "جملهٔ داده‌شده را طبق آن تغییر دهید.", "جملهٔ جدید را کامل بنویسید.")),
            "controlled" to Triple("انتخاب درست", "سؤال‌های چندگزینه‌ای کوتاه برای سنجیدن نکتهٔ اصلی درس.",
                listOf("جمله یا پرسش را بخوانید.", "گزینهٔ درست را لمس کنید.")),
            "errors" to Triple("شکار خطا", "جمله‌هایی که زبان‌آموزان معمولاً اشتباه می‌گویند؛ شما درستش را می‌نویسید.",
                listOf("هر جمله دقیقاً یک غلط رایج دارد.", "جملهٔ درست را کامل بنویسید.", "توضیح فارسی غلط را بعد از پاسخ می‌بینید.")),
            "reading" to Triple("پرسش‌های متن", "می‌سنجید متن و فایل صوتی را فهمیده‌اید یا نه.",
                listOf("اول متن را بخوانید یا فایل را گوش دهید.", "به پرسش‌ها پاسخ دهید.")),
            "mastery" to Triple("آزمون پایان درس", "اگر قبول شوید، درس بعد باز می‌شود و این درس وارد مرور می‌شود.",
                listOf("هر سؤال فقط یک بار پرسیده می‌شود و راهنما ندارد.", "در پایان نمره و حد قبولی را می‌بینید.", "اشتباه‌ها به «دفتر خطا» می‌روند.")),
            "default" to Triple("تمرین", "تمرین الگوهای این درس.", listOf("دستور هر سؤال را بخوانید و پاسخ را بنویسید یا بگویید.")),
        )
    }
}

private val DRILL_TITLES = linkedMapOf(
    "substitution" to "جایگزینی", "expansion" to "گسترش جمله", "transformation" to "تبدیل جمله",
    "controlled" to "انتخاب درست", "errors" to "شکار خطا",
)

/**
 * Splits a lesson into topic sections. Exercise blocks carry no reliable link to "their" pattern
 * (patternRef is set on about a fifth of them), so [PatternAssigner] scores each block against the lesson's
 * patterns; blocks that fit none go to a short "mixed practice" section.
 */
fun LessonPlanner.sections(lesson: Lesson, bank: PatternBank? = null): List<LessonSection> {
    val steps = plan(lesson)
    val pats = lesson.patterns
    val assigner = PatternAssigner(lesson, bank)
    val perPattern = List(pats.size) { linkedMapOf<String, MutableList<PracticeItem>>() }
    val mixed = linkedMapOf<String, MutableList<PracticeItem>>()
    fun add(i: Int?, kind: String, items: List<PracticeItem>) {
        if (items.isEmpty()) return
        (if (i == null) mixed else perPattern[i]).getOrPut(kind) { mutableListOf() } += items
    }
    val ex = lesson.exercises
    listOf("substitution" to ex.substitution, "expansion" to ex.expansion, "transformation" to ex.transformation, "controlled" to ex.controlled)
        .forEach { (kind, blocks) ->
            blocks.forEach { b -> add(assigner.of(b.allItems, b.title, b.patternRef), kind, builder.fromBlock(b, kind, lesson.id)) }
        }
    pats.forEachIndexed { i, p ->
        add(i, "transformation", p.transformations.map { t ->
            builder.build(t, "transformation", lesson.id).copy(taskFa = t.feedbackFa?.takeIf { it.isNotBlank() })
        })
    }
    steps.filterIsInstance<LessonStep.Drill>().firstOrNull { it.key == "errors" }?.items?.forEach { e ->
        add(assigner.of(listOf(e.item), "", null), "errors", listOf(e))
    }
    val explanations = pats.indices.associateWith { mutableListOf<de.trainer.core.content.Explanation>() }
    lesson.explanations.forEach { e ->
        val text = e.title + " " + e.blocks.joinToString(" ") { it.text + " " + it.rows.flatten().joinToString(" ") }
        val i = assigner.ofText(text, e.title) ?: 0
        if (pats.isNotEmpty()) explanations.getValue(i) += e
    }

    fun drillParts(prefix: String, m: Map<String, List<PracticeItem>>) = DRILL_TITLES.mapNotNull { (k, t) ->
        m[k]?.takeIf { it.isNotEmpty() }?.let { items ->
            val step = LessonStep.Drill("$prefix-$k", t, items)
            LessonPart(step.key, t, step, ExerciseGuide.forDrill(k, items))
        }
    }

    val out = mutableListOf<LessonSection>()
    val wordParts = listOfNotNull(
        steps.filterIsInstance<LessonStep.Vocabulary>().firstOrNull()?.let { LessonPart(it.key, "واژه‌ها (${faDigits(it.words.size)})", it) },
        steps.filterIsInstance<LessonStep.Drill>().firstOrNull { it.key == "vocab" }?.let {
            LessonPart(it.key, "تمرین واژه", it, ExerciseGuide.forDrill("vocab", it.items))
        },
    )
    if (wordParts.isNotEmpty()) out += LessonSection("words", "📚", "واژه‌های این درس",
        (wordParts.first().step as? LessonStep.Vocabulary)?.words?.take(4)?.joinToString(" · ") { it.headword }.orEmpty() + " …",
        subtitleIsGerman = true, parts = wordParts)
    pats.forEachIndexed { i, p ->
        val key = "p${i + 1}"
        val teach = LessonStep.Teach(lesson, p, explanations.getValue(i), "$key-teach")
        out += LessonSection(key, if (p.isNew) "🧩" else "🔁", patternTitle(p), p.formula.substringBefore("‖").trim(), true,
            listOf(LessonPart(teach.key, if (p.isNew) "آموزش و مثال‌ها" else "یادآوری و مثال‌ها", teach)) + drillParts(key, perPattern[i]),
            isReview = !p.isNew)
    }
    drillParts("mixed", mixed).takeIf { it.isNotEmpty() }?.let {
        out += LessonSection("mixed", "🔀", "تمرین ترکیبی", "همهٔ الگوهای درس با هم", false, it)
    }
    val useParts = listOfNotNull(
        steps.filterIsInstance<LessonStep.Dialogues>().firstOrNull()?.let { LessonPart(it.key, "گفت‌وگو و نقش‌آفرینی", it) },
        steps.filterIsInstance<LessonStep.ReadingListening>().firstOrNull()?.let { LessonPart(it.key, "خواندن و شنیدن", it) },
        steps.filterIsInstance<LessonStep.Production>().firstOrNull()?.let { LessonPart(it.key, "نوشتن و صحبت آزاد", it) },
    )
    if (useParts.isNotEmpty()) out += LessonSection("use", "💬", "در موقعیت واقعی", "گفت‌وگو · متن · نوشتن", false, useParts)
    steps.filterIsInstance<LessonStep.MasteryTest>().firstOrNull()?.let {
        out += LessonSection("test", "🏁", "آزمون پایان درس", "قبولی: ${faDigits(it.minPercent)}٪ · ${faDigits(it.items.size)} سؤال", false,
            listOf(LessonPart(it.key, "آزمون (${faDigits(it.items.size)} سؤال)", it, ExerciseGuide.forDrill("mastery", it.items))))
    }
    return out
}

/** "الگو ۲ (مرور): Dativ-ضمیر" -> "Dativ-ضمیر" (the number and the review mark are shown separately) */
fun patternTitle(p: de.trainer.core.content.Pattern): String =
    cleanFa(p.title.replace(Regex("""^\s*الگو\s*[0-9۰-۹]+\s*(\(مرور\))?\s*[:：]\s*"""), "")).ifBlank { p.id }

/**
 * Which of a lesson's patterns an exercise block practises. Scores (tuned on the ~260 blocks that do carry a
 * patternRef: 89 % agree): patternRef; bank patterns shared by item and lesson pattern, weighted by how specific they
 * are; content words shared with the pattern's examples, slots and formula; words of the block title found in the
 * pattern's title or formula.
 */
class PatternAssigner(private val lesson: Lesson, private val bank: PatternBank?) {
    private val pats = lesson.patterns
    private val bankOf = pats.map { p -> bank?.forLessonPattern(p.id)?.map { it.id }?.toSet().orEmpty() }
    private val bankCount = bankOf.flatten().groupingBy { it }.eachCount()
    private val patWords = pats.map { p ->
        (words(p.formula) + p.examples.flatMap { words(it.de) } + p.slots.flatMap { s -> s.fillers.flatMap(::words) } +
            p.transformations.flatMap { words(it.answer.primary) }).toSet() - STOP
    }
    private val patTitle = pats.map { titleWords(it.title) + words(it.formula) }

    fun of(items: List<de.trainer.core.content.ExerciseItem>, title: String, patternRef: String?): Int? {
        Regex("""[0-9۰-۹]+""").find(patternRef.orEmpty())?.value?.let { digits(it) }?.let { n -> if (n in 1..pats.size) return n - 1 }
        val sc = DoubleArray(pats.size)
        items.forEach { it ->
            val ids = bank?.itemPatterns?.get(it.id).orEmpty()
            pats.indices.forEach { i -> ids.filter { b -> b in bankOf[i] }.forEach { b -> sc[i] += 2.0 / bankCount.getValue(b) } }
        }
        addText(sc, items.joinToString(" ") { it.prompt + " " + it.answer.primary }, title.substringAfterLast("|"))
        return best(sc)
    }

    fun ofText(text: String, title: String): Int? {
        val sc = DoubleArray(pats.size); addText(sc, text, title); return best(sc)
    }

    private fun addText(sc: DoubleArray, text: String, title: String) {
        val w = words(text).toSet() - STOP
        val t = titleWords(title)
        pats.indices.forEach { i -> sc[i] += 0.5 * (w intersect patWords[i]).size + 8.0 * (t intersect patTitle[i]).size }
    }

    private fun best(sc: DoubleArray): Int? = sc.indices.maxByOrNull { sc[it] }?.takeIf { sc[it] > 0 }

    private companion object {
        val STOP = setOf("ich", "du", "er", "sie", "es", "wir", "ihr", "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen",
            "einem", "und", "ist", "sind", "nicht", "mit", "zu", "in", "auf", "haben", "habe", "hat", "bin", "bist")
        val FA_STOP = setOf("الگو", "تمرین", "گسترش", "جملهٔ", "مرور")
        fun words(s: String) = Regex("""[A-Za-zÄÖÜäöüß]{3,}""").findAll(s).map { it.value.lowercase() }.toList()
        fun titleWords(s: String) = (Regex("""[\u0600-\u06FF\u200c]{3,}""").findAll(s).map { it.value }.toSet() - FA_STOP) + words(s)
        fun digits(s: String) = s.map { ch -> if (ch in '۰'..'۹') '0' + (ch - '۰') else ch }.joinToString("").toIntOrNull()
    }
}

/**
 * Learner-facing Persian text without the course's internal bookkeeping: topic codes such as "SB01" / "(AS03، تعمیق)"
 * and light markup (`code`, <b>, **bold**).
 */
fun cleanFa(s: String): String {
    var t = s.replace(Regex("<[^>]+>"), "").replace("`", "").replace("**", "")
    t = t.replace(Regex("""[؛;,،]?\s*مرور\s+[A-Z]{2}\d{2}(?:\s*[,،/و]\s*[A-Z]{2}\d{2})*"""), "")   // "…؛ مرور VB05."
    t = t.replace(Regex("""\b[A-Z]{2}\d{2}\b"""), "")
    repeat(3) {
        t = t.replace(Regex("""\(\s*[,،/؛+\-–]*\s*\)"""), "")
            .replace(Regex("""\(\s*[,،/؛]+\s*"""), "(")
            .replace(Regex("""\s*[,،/؛]+\s*\)"""), ")")
            .replace(Regex("""([,،؛])\s*[,،؛]+"""), "$1")
            .replace(Regex("""^\s*[,،؛:]+\s*"""), "")
            .replace(Regex("""\s+([.,،؛:)])"""), "$1")
            .replace(Regex("""\s{2,}"""), " ")
            .replace(Regex("""([.!?])\.+"""), "$1")
    }
    return t.trim()
}

/**
 * Splits "Persian text: German examples." into its Persian lead and the German tail, so the UI can lay the German out
 * left-to-right on its own line instead of mixing both directions in one paragraph. null when there is no such tail.
 */
fun splitGermanTail(s: String): Pair<String, String>? {
    val i = s.indexOf(':').takeIf { it > 0 } ?: s.indexOf('：').takeIf { it > 0 } ?: return null
    val tail = s.substring(i + 1).trim()
    val letters = tail.filter { it.isLetter() }
    if (letters.isEmpty() || letters.count { it in 'a'..'z' || it in 'A'..'Z' || it in "äöüßÄÖÜ" } * 10 < letters.length * 8) return null
    return s.substring(0, i).trim() + ":" to tail.replace('،', ',')
}

/** a piece of mixed Persian/German text: German pieces are full phrases (3+ words) that get a line of their own */
data class TextSegment(val text: String, val isGerman: Boolean)

const val LRI = '⁦'
const val PDI = '⁩'
private val LATIN_RUN = Regex("""[A-Za-zÄÖÜäöüß][A-Za-zÄÖÜäöüß0-9'’\-]*(?:[ ,،.!?;:/()+–→\-]+[A-Za-zÄÖÜäöüß0-9][A-Za-zÄÖÜäöüß0-9'’\-]*)*[.!?]?""")

/**
 * Splits Persian text so that German sentences stand on their own line (Persian line, German line, Persian line …),
 * which is how the learner asked to read mixed explanations. Short German terms (1–2 words: "Dativ", "sich freuen")
 * stay inline but are isolated as left-to-right so that the punctuation around them does not jump.
 */
fun faSegments(s: String): List<TextSegment> {
    val out = mutableListOf<TextSegment>()
    val fa = StringBuilder()
    fun flushFa() {
        val t = fa.toString().trim().trim('،', ',', '؛', ';').trim()
        if (t.any { it.isLetter() }) out += TextSegment(t, false)
        fa.clear()
    }
    var last = 0
    for (m in LATIN_RUN.findAll(s)) {
        if (m.range.first < last) continue
        fa.append(s, last, m.range.first)
        // a bracket opened inside the German run closes it ("Imperativ (du)"), else it would be mirrored on its own
        var value = m.value
        var end = m.range.last + 1
        while (value.count { it == '(' } > value.count { it == ')' } && end < s.length && s[end] == ')') { value += ")"; end++ }
        val run = value.trimEnd(' ', ',', '،', '(', '+', '–', '-')
        val words = Regex("""[A-Za-zÄÖÜäöüß]{2,}""").findAll(run).count()
        if (words >= 3 && !run.contains('/')) {   // "er / sie / es" is a list of forms, not a sentence
            flushFa(); out += TextSegment(run.replace('،', ',').trim(), true)
            fa.append(value.substring(run.length))
        } else fa.append(LRI).append(run).append(PDI).append(value.substring(run.length))
        last = end
    }
    fa.append(s.substring(last))
    flushFa()
    return out
}

/** Persian digits for numbers in learner-facing text */
fun faDigits(n: Int): String = n.toString().map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

private val FA_PAREN = Regex("""\(([^()]*[؀-ۿ][^()]*)\)""")
private val FA_DASH_TAIL = Regex("""\s[—–-]\s+(?=[^A-Za-zÄÖÜäöüß]*[؀-ۿ])(.*)$""")

/** Persian punctuation that slipped into German text (؟ ؛ ،) as Latin punctuation */
fun deNorm(s: String): String = s.replace('؟', '?').replace('؛', ';').replace('،', ',')

/**
 * The counterpart of [faSegments] for German-primary text such as "Die ___ steht in der Küche. (ماشین لباسشویی)" or a
 * formula "Verb (جایگاه ۲) + Objekt": the Persian notes in brackets (or after a dash at the end) become their own
 * Persian segments, so the German stays one clean left-to-right line and only the German is spoken.
 * A piece that still holds Persian words ("صفت + اسم") is returned as Persian, to be laid out by [faSegments].
 */
fun deSegments(s: String): List<TextSegment> {
    val out = mutableListOf<TextSegment>()
    fun piece(t: String) {
        val x = t.trim()
        if (x.none { it.isLetterOrDigit() || it == '_' || it == '…' }) return
        if (x.any { it in '؀'..'ۿ' && it.isLetter() }) out += TextSegment(x, false)
        else out += TextSegment(deNorm(x).trim(), true)
    }
    var last = 0
    for (m in FA_PAREN.findAll(s)) {
        piece(s.substring(last, m.range.first))
        out += TextSegment(m.groupValues[1].trim(), false)
        last = m.range.last + 1
    }
    val rest = s.substring(last)
    val dash = FA_DASH_TAIL.find(rest)
    if (dash != null) {
        piece(rest.substring(0, dash.range.first))
        out += TextSegment(dash.groupValues[1].trim().trimEnd('.'), false)
    } else piece(rest)
    return out
}

/** one block of a formula ("Verb mit Vokalwechsel (جایگاه ۲)"): its German text, if any, and its Persian notes */
data class FormulaChip(val main: String, val mainIsGerman: Boolean, val notes: List<String>)

fun formulaChips(formula: String): List<List<FormulaChip>> =
    formula.split("‖").map { it.trim() }.filter { it.isNotBlank() }.map { alt ->
        alt.split(Regex("""\s+\+\s+|^\+\s*|\s*\+$""")).map { it.trim().trimEnd('.').trim() }.filter { it.isNotBlank() }.map { part ->
            val segs = deSegments(part)
            val de = segs.filter { it.isGerman }
            if (de.isNotEmpty()) FormulaChip(de.joinToString(" ") { it.text }, true, segs.filter { !it.isGerman }.map { it.text })
            else FormulaChip(cleanFa(part), false, emptyList())
        }
    }

private val NUM_OR_LATIN = Regex("""[A-Za-zÄÖÜäöüß][\w.\-]*|\d""")

/** Persian digits in a Persian line; digits inside Latin tokens (A1.1, AS01, MB) stay as they are */
fun faNum(s: String): String = NUM_OR_LATIN.replace(s) { m -> if (m.value[0].isDigit()) ('۰' + (m.value[0] - '0')).toString() else m.value }
