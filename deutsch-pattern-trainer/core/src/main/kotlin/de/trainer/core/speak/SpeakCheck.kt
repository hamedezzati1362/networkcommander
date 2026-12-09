package de.trainer.core.speak

/**
 * Quality gate for the speaking course, run by the unit tests on the real lesson files:
 *  - every lesson has the full set of stages with enough material for about 30 minutes
 *  - German fields contain no Persian, Persian fields are Persian
 *  - every German word is known: from the basic list, or introduced as a new word in this or an earlier lesson
 *    (forms are recognised by common endings; irregular forms must be listed with the word)
 *  - every new word is used in the lesson, every sentence ends with a punctuation mark
 */
object SpeakCheck {
    data class Limits(
        val words: IntRange = 12..22, val storyLines: Int = 10, val questions: Int = 5, val shadow: Int = 6,
        val drillSets: Int = 3, val drillSteps: Int = 30, val qa: Int = 8, val translate: Int = 12,
    )

    private val ENDINGS = listOf("innen", "in", "est", "en", "er", "es", "em", "st", "et", "e", "n", "s", "t")

    fun basis(text: String): Set<String> =
        text.lines().filterNot { it.trimStart().startsWith("#") }.flatMap { wordTokens(it) }.map { it.lowercase() }.toSet()

    fun problems(course: SpeakCourse, basis: Set<String>, limits: Limits = Limits()): List<String> {
        val out = mutableListOf<String>()
        val known = basis.toMutableSet()
        val ids = mutableSetOf<String>()
        for (l in course.lessons) {
            fun p(msg: String) { out += "${l.id}: $msg" }
            if (l.titleDe.isEmpty() || l.titleFa.isEmpty()) p("title missing")
            if (l.patterns.isEmpty()) p("no #pattern")
            // amounts
            if (l.words.size !in limits.words) p("${l.words.size} words (want ${limits.words})")
            if (l.story.lines.size < limits.storyLines) p("story has ${l.story.lines.size} lines")
            if (l.story.questions.size < limits.questions) p("story has ${l.story.questions.size} questions")
            if (l.story.speakers.size < 2) p("story needs two speakers")
            if (l.shadow.size < limits.shadow) p("${l.shadow.size} shadowing sentences")
            if (l.drills.size != limits.drillSets) p("${l.drills.size} drill sets")
            if (l.drills.sumOf { it.items.size } < limits.drillSteps) p("${l.drills.sumOf { it.items.size }} drill steps")
            l.drills.forEach { d -> if (d.model == null) p("drill ${d.key} has no worked example (=)") }
            if (l.qa.size < limits.qa) p("${l.qa.size} questions")
            if (l.translate.size < limits.translate) p("${l.translate.size} translations")
            // ids
            (l.story.questions.map { it.id } + l.shadow.map { it.id } + l.allItems().map { it.id })
                .forEach { if (!ids.add(it)) p("duplicate id $it") }

            // new words become known for this lesson and the following ones
            l.words.forEach { w ->
                headWords(w.de).forEach { known += it.lowercase() }
                w.forms.flatMap { wordTokens(it) }.forEach { known += it.lowercase() }
                if (hasPersian(w.de) || w.forms.any { hasPersian(it) }) p("Persian in German word «${w.de}»")
                if (!hasPersian(w.fa)) p("word «${w.de}» has no Persian meaning")
                if (l.exampleFor(w) == null) p("word «${w.de}» is not used in the lesson")
            }

            fun german(where: String, s: String, sentence: Boolean = true) {
                if (hasPersian(s)) p("$where: Persian in German «$s»")
                if (sentence && s.trimEnd().lastOrNull() !in setOf('.', '!', '?', '…')) p("$where: no final punctuation «$s»")
                val unknown = wordTokens(s).filterNot { isKnown(it, known) }
                if (unknown.isNotEmpty()) p("$where: unknown ${unknown.distinct()} in «$s»")
            }
            fun persian(where: String, s: String?) { if (s == null || !hasPersian(s)) p("$where: Persian missing") }

            german("title", l.titleDe, sentence = false); persian("title", l.titleFa)
            l.patterns.forEach { german("pattern", it, sentence = false) }
            l.why.forEach { w ->
                persian("why", w.fa); w.examples.forEach { german("why", it) }
                if (wordTokens(w.fa).isNotEmpty()) p("why: German inside the Persian sentence «${w.fa}»")
            }
            german("story title", l.story.titleDe, sentence = false); persian("story title", l.story.titleFa)
            l.story.lines.forEachIndexed { i, s -> german("story ${i + 1}", s.de); persian("story ${i + 1}", s.fa) }
            l.story.questions.forEach { q ->
                german(q.id, q.de); german(q.id, q.answer); persian(q.id, q.fa)
                if (!q.de.endsWith("?")) p("${q.id}: question without ?")
                if (!q.answer.startsWith(if (q.yes) "Ja" else "Nein")) p("${q.id}: answer does not start with ${if (q.yes) "Ja" else "Nein"}")
            }
            l.shadow.forEach { s -> german(s.id, s.de); persian(s.id, s.fa) }
            l.drills.forEach { d ->
                persian("${d.key} title", d.titleFa); persian("${d.key} instruction", d.instructionFa)
                if (d.instructionFa.let { s -> wordTokens(s).isNotEmpty() }) p("${d.key}: German inside the Persian instruction")
                (listOfNotNull(d.model) + d.items).forEach { s ->
                    if (s.cueIsGerman) german(s.id, s.cue, sentence = false)
                    s.hint?.let { german(s.id, it, sentence = false) }
                    german(s.id, s.answer); persian(s.id, s.answerFa)
                    if (normal(s.cue) == normal(s.answer)) p("${s.id}: the answer only repeats the cue")
                }
            }
            l.qa.forEach { s ->
                german(s.id, s.cue); s.hint?.let { german(s.id, it, sentence = false) }; persian(s.id, s.cueFa)
                german(s.id, s.answer); persian(s.id, s.answerFa)
            }
            l.translate.forEach { s ->
                persian(s.id, s.cue); german(s.id, s.answer); s.alternatives.forEach { german(s.id, it) }
            }
        }
        return out
    }

    fun isKnown(token: String, known: Set<String>): Boolean {
        val t = token.lowercase()
        if (t in known) return true
        for (e in ENDINGS) {
            if (!t.endsWith(e) || t.length - e.length < 2) continue
            val base = t.dropLast(e.length)
            if (base in known) return true
            // a verb stem: wohn-st from wohnen, arbeit-et from arbeiten, wander-t from wandern
            if ("${base}en" in known || "${base}n" in known) return true
        }
        return false
    }

    private fun normal(s: String) = wordTokens(s).joinToString(" ") { it.lowercase() }
}
