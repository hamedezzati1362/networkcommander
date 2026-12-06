package de.trainer.core.practice

import de.trainer.core.content.Lesson

/**
 * A lesson as the learner sees it: six sections in a fixed order, each explaining itself
 * ("what you do here", "how") and holding one or more parts. A part is one step of the plan
 * (a word list, a pattern page, one exercise, the dialogues, the final test …).
 */
data class LessonSection(
    val key: String,
    val icon: String,
    val titleFa: String,
    /** one line: what this section is for */
    val whatFa: String,
    /** short steps: how to work through it */
    val howFa: List<String>,
    val parts: List<LessonPart>,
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
            p.kind == "vocab" -> "معادل آلمانی را بنویسید یا بگویید (اسم‌ها با der / die / das)."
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

/** groups the lesson plan into the six sections the learner sees */
fun LessonPlanner.sections(lesson: Lesson): List<LessonSection> {
    val steps = plan(lesson)
    fun part(s: LessonStep, title: String) =
        LessonPart(s.key, title, s, (s as? LessonStep.Drill)?.let { ExerciseGuide.forDrill(it.key, it.items) })
    val drills = steps.filterIsInstance<LessonStep.Drill>()
    val out = mutableListOf<LessonSection>()

    steps.filterIsInstance<LessonStep.Intro>().firstOrNull()?.let {
        out += LessonSection("start", "🎯", "شروع: این درس چه یادم می‌دهد؟",
            "هدف درس را می‌بینید و چند جملهٔ نمونه می‌شنوید تا قاعده را خودتان حدس بزنید.",
            listOf("هدف‌ها و «می‌توانم …» را بخوانید.", "جمله‌های نمونه را لمس کنید و بشنوید.", "به پرسش‌های «کشف» فکر کنید؛ جواب‌شان در بخش‌های بعد می‌آید."),
            listOf(part(it, "هدف‌ها و جمله‌های نمونه")))
    }
    val wordParts = listOfNotNull(
        steps.filterIsInstance<LessonStep.Vocabulary>().firstOrNull()?.let { part(it, "فهرست واژه‌ها (${it.words.size} واژه)") },
        drills.firstOrNull { it.key == "vocab" }?.let { part(it, "تمرین واژه") },
    )
    if (wordParts.isNotEmpty()) out += LessonSection("words", "📚", "واژه‌های تازه",
        "واژه‌هایی را یاد می‌گیرید که در جمله‌های این درس به کار می‌روند.",
        listOf("هر واژه و مثالش را لمس کنید، بشنوید و بلند تکرار کنید.", "اسم‌ها را همیشه با آرتیکل حفظ کنید.", "بعد «تمرین واژه» را انجام دهید."),
        wordParts)
    val patternParts = listOfNotNull(
        steps.filterIsInstance<LessonStep.Patterns>().firstOrNull()?.let { part(it, "الگوها: بشنو و تکرار کن") },
        steps.filterIsInstance<LessonStep.Summary>().firstOrNull()?.let { part(it, "توضیح دستوری (اختیاری)") },
    )
    if (patternParts.isNotEmpty()) out += LessonSection("patterns", "🧩", "الگوهای جمله",
        "ساختار اصلی درس را می‌بینید: یک قالب جمله که کلمه‌هایش عوض می‌شوند.",
        listOf("فرمول هر الگو و مثال‌هایش را ببینید و بشنوید.", "مثال‌ها را با 🎤 تکرار کنید تا روان شوید.", "اگر «چرا» برایتان مهم است، توضیح دستوری را هم بخوانید."),
        patternParts)
    val practice = listOf("substitution" to "جایگزینی", "expansion" to "گسترش جمله", "transformation" to "تبدیل جمله",
        "controlled" to "انتخاب درست", "errors" to "شکار خطا")
        .mapNotNull { (k, t) -> drills.firstOrNull { it.key == k }?.let { part(it, t) } }
    if (practice.isNotEmpty()) out += LessonSection("practice", "✍️", "تمرین الگوها",
        "با تمرین‌های کوتاه و مشخص، الگو را آن‌قدر به کار می‌برید که خودکار شود.",
        listOf("تمرین‌ها را به ترتیب انجام دهید؛ هر کدام چند دقیقه است.", "قبل از هر تمرین توضیح و یک مثال حل‌شده می‌بینید.", "پاسخ غلط چند سؤال بعد دوباره می‌آید تا درست شود."),
        practice)
    val useParts = listOfNotNull(
        steps.filterIsInstance<LessonStep.Dialogues>().firstOrNull()?.let { part(it, "گفت‌وگو و نقش‌آفرینی") },
        steps.filterIsInstance<LessonStep.ReadingListening>().firstOrNull()?.let { part(it, "خواندن و شنیدن") },
        steps.filterIsInstance<LessonStep.Production>().firstOrNull()?.let { part(it, "نوشتن و صحبت آزاد") },
    )
    if (useParts.isNotEmpty()) out += LessonSection("use", "💬", "کاربرد در موقعیت واقعی",
        "الگوها را در گفت‌وگو، متن و نوشتهٔ خودتان به کار می‌برید؛ همان کاری که در آزمون و زندگی لازم است.",
        listOf("گفت‌وگو را بشنوید، بعد نقش یک نفر را با 🎤 بازی کنید.", "متن را بخوانید و فایل صوتی را گوش دهید و به پرسش‌ها پاسخ دهید.", "چند جملهٔ خودتان را بنویسید یا بگویید؛ برنامه بررسی می‌کند."),
        useParts)
    steps.filterIsInstance<LessonStep.MasteryTest>().firstOrNull()?.let {
        out += LessonSection("test", "🏁", "آزمون پایان درس",
            "می‌سنجید درس را یاد گرفته‌اید یا نه. با قبولی (${it.minPercent}٪)، درس بعد باز می‌شود.",
            listOf("وقتی بخش‌های قبل را تمام کردید شروع کنید.", "هر سؤال یک بار پرسیده می‌شود.", "اگر قبول نشدید، اشتباه‌ها را در «دفتر خطا» تمرین کنید و دوباره امتحان دهید."),
            listOf(LessonPart(it.key, "آزمون (${it.items.size} سؤال)", it, ExerciseGuide.forDrill("mastery", it.items))))
    }
    return out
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
