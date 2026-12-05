package de.trainer.core.content

import kotlinx.serialization.json.Json
import java.io.InputStream

object CourseLoader {
    val json = Json {
        ignoreUnknownKeys = true      // CONTENT_STANDARD: unknown fields must be ignored
        coerceInputValues = true      // null for a non-null field -> default
        isLenient = true
    }

    /** Only schema 1.x is understood; 2.x is a breaking change by the standard. */
    fun parse(text: String): Course {
        val course = json.decodeFromString(Course.serializer(), text)
        require(course.schemaVersion.startsWith("1.")) {
            "Unsupported content schema ${course.schemaVersion} (app understands 1.x)"
        }
        return course
    }

    fun parse(stream: InputStream): Course = parse(stream.bufferedReader(Charsets.UTF_8).readText())
}

/** Fast lookups over a parsed course. Built once, immutable. */
class CourseIndex(val course: Course) {
    val terms: List<Term> = course.terms.sortedBy { it.order }
    val lessonsById: Map<String, Lesson> = course.lessons.associateBy { it.id }
    val vocabById: Map<String, VocabEntry> = course.vocabulary.associateBy { it.id }
    val topicsById: Map<String, GrammarTopic> = course.grammarTopics.associateBy { it.id }
    private val lessonOrder: Map<String, Int> = course.lessons.associate { it.id to it.globalIndex }

    fun lessonsOf(termId: String): List<Lesson> =
        course.lessons.filter { it.termId == termId }.sortedBy { it.number }

    fun examOf(termId: String): Exam? = course.exams[termId] ?: course.exams.values.firstOrNull { it.termId == termId }

    fun nextLesson(lesson: Lesson): Lesson? =
        course.lessons.filter { it.globalIndex > lesson.globalIndex }.minByOrNull { it.globalIndex }

    /** Vocabulary a learner has met up to and including [lesson] (cumulative rule of the standard). */
    fun vocabularyUpTo(lesson: Lesson): List<VocabEntry> =
        course.vocabulary.filter { (lessonOrder[it.lessonId] ?: Int.MAX_VALUE) <= lesson.globalIndex }

    fun topicName(id: String): String = topicsById[id]?.name ?: id

    // ---- noun form lookup (used to turn an inflected cue back into its base form) ----
    private val nounByForm: Map<String, Pair<VocabEntry, Boolean>> = buildMap {
        for (v in course.vocabulary) if (v.isNoun && v.article != null) {
            put(v.lemma.lowercase(), v to false)
            v.plural?.takeIf { it.isNotBlank() && it != "—" && it != "-" }?.let { pl ->
                putIfAbsent(pl.lowercase(), v to true)
                // Dativ plural adds -n unless the plural already ends in -n/-s
                if (!pl.endsWith("n") && !pl.endsWith("s")) putIfAbsent((pl + "n").lowercase(), v to true)
            }
            // n-Deklination / Genitiv singular forms: Student -> Studenten, Tag -> Tages
            v.genitive?.takeIf { it.isNotBlank() }?.let { g ->
                val form = g.removePrefix("des ").removePrefix("der ").trim()
                if (form.isNotBlank()) putIfAbsent(form.lowercase(), v to false)
            }
            putIfAbsent((v.lemma + "n").lowercase(), v to false)
            putIfAbsent((v.lemma + "en").lowercase(), v to false)
        }
    }

    /** @return the noun entry and whether the given form is plural. */
    fun nounForForm(form: String): Pair<VocabEntry, Boolean>? = nounByForm[form.lowercase()]

    private val adjectiveLemmas: Map<String, VocabEntry> = buildMap {
        for (a in course.vocabulary.filter { it.isAdjective }) {
            put(a.lemma.lowercase(), a)
            // comparative / superlative forms map back to the positive: teurer -> teuer, am schnellsten -> schnell
            a.comparative?.lowercase()?.trim()?.takeIf { it.isNotBlank() && it != "—" }?.let { putIfAbsent(it, a) }
            a.superlative?.lowercase()?.removePrefix("am ")?.trim()?.takeIf { it.isNotBlank() && it != "—" }?.let {
                putIfAbsent(it, a); putIfAbsent(it.removeSuffix("en"), a)
            }
        }
    }

    fun adjectiveForForm(form: String): VocabEntry? {
        val f = form.lowercase()
        adjectiveLemmas[f]?.let { return it }
        for (ending in listOf("em", "en", "er", "es", "e")) {
            if (f.endsWith(ending)) adjectiveLemmas[f.removeSuffix(ending)]?.let { return it }
        }
        return null
    }

    // ---- verb form lookup: finite forms / participles / zu-infinitives -> infinitive ----
    private val verbByForm: Map<String, VocabEntry> = buildMap {
        for (v in course.vocabulary) if (v.isVerb) {
            val inf = v.lemma.lowercase().substringBefore(" ")
            if (inf.contains(" ")) continue
            val stem = when {
                inf.endsWith("eln") || inf.endsWith("ern") -> inf.dropLast(1)
                inf.endsWith("en") -> inf.dropLast(2)
                inf.endsWith("n") -> inf.dropLast(1)
                else -> inf
            }
            val e = if (stem.endsWith("t") || stem.endsWith("d")) "e" else ""
            // stem alone = du-imperative of regular verbs ("Häng!", "Lern!")
            val forms = mutableSetOf(stem, stem + "e", stem + e + "st", stem + e + "t", stem + "en", stem + "n")
            v.present3sg?.lowercase()?.split(" ")?.firstOrNull()?.let { p3 ->
                forms += p3
                if (p3.endsWith("t")) {
                    forms += p3.dropLast(1) + "st"
                    if ('ä' !in p3 && 'ö' !in p3) forms += p3.dropLast(1) // e->i imperative: gibt -> gib, liest -> lies
                }
            }
            v.preterite?.lowercase()?.split(" ")?.firstOrNull()?.let { pr ->
                forms += listOf(pr, pr + "st", pr + "en", pr + "n", pr + "t", pr + "est", pr + "et")
            }
            v.participleII?.lowercase()?.split(" ")?.lastOrNull()?.let { forms += it }
            forms -= inf
            for (f in forms) putIfAbsent(f, v)
        }
    }
    private val verbLemmas: Map<String, VocabEntry> =
        course.vocabulary.filter { it.isVerb }.associateBy { it.lemma.lowercase() }

    /** Infinitive for a conjugated form, a participle or a zu-infinitive ("aufzustehen" -> aufstehen). */
    fun verbForForm(form: String): VocabEntry? {
        val f = form.lowercase()
        verbByForm[f]?.let { return it }
        val zu = f.indexOf("zu")
        if (zu > 0) verbLemmas[f.removeRange(zu, zu + 2)]?.let { return it }
        return null
    }

    fun isVerbLemma(word: String) = word.lowercase() in verbLemmas
}
