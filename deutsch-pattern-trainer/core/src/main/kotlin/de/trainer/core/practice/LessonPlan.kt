package de.trainer.core.practice

import de.trainer.core.content.CourseIndex
import de.trainer.core.content.Lesson

/**
 * Step order of one lesson: structure first, rules last ("discover -> drill -> use -> understand -> prove").
 * The explanation is deliberately placed AFTER the drills as an optional summary, matching the
 * learner's request to learn grammar through patterns rather than by reading rules.
 */
sealed interface LessonStep {
    val key: String
    val titleFa: String

    data class Intro(val lesson: Lesson) : LessonStep {
        override val key = "intro"; override val titleFa = "هدف‌ها و کشف"
    }
    data class Vocabulary(val lesson: Lesson, val words: List<de.trainer.core.content.VocabEntry>) : LessonStep {
        override val key = "vocabulary"; override val titleFa = "واژه‌های درس"
    }
    data class Patterns(val lesson: Lesson) : LessonStep {
        override val key = "patterns"; override val titleFa = "الگوها: بشنو و تکرار کن"
    }
    data class Drill(override val key: String, override val titleFa: String, val items: List<PracticeItem>) : LessonStep
    data class Dialogues(val lesson: Lesson) : LessonStep {
        override val key = "dialogues"; override val titleFa = "گفت‌وگو و نقش‌آفرینی"
    }
    data class ReadingListening(val lesson: Lesson, val items: List<PracticeItem>) : LessonStep {
        override val key = "reading"; override val titleFa = "خواندن و شنیدن"
    }
    data class Production(val lesson: Lesson) : LessonStep {
        override val key = "production"; override val titleFa = "تولید آزاد (نوشتن و صحبت)"
    }
    data class Summary(val lesson: Lesson) : LessonStep {
        override val key = "summary"; override val titleFa = "چرا این‌طور است؟ (خلاصهٔ اختیاری)"
    }
    /** one pattern taught step by step: formula, explanation, examples to hear and repeat, the "why" tables */
    data class Teach(val lesson: Lesson, val pattern: de.trainer.core.content.Pattern, val explanations: List<de.trainer.core.content.Explanation>,
                     override val key: String) : LessonStep {
        override val titleFa = "آموزش و مثال‌ها"
    }
    data class MasteryTest(val lesson: Lesson, val items: List<PracticeItem>, val minPercent: Int) : LessonStep {
        override val key = "mastery"; override val titleFa = "آزمون تسلط"
    }
}

class LessonPlanner(index: CourseIndex) {
    internal val builder = PracticeBuilder(index)
    internal val vocab = VocabPractice(index)

    fun plan(lesson: Lesson): List<LessonStep> {
        require(lesson.isWritten) { "${lesson.id} has no content yet" }
        val ex = lesson.exercises
        val steps = mutableListOf<LessonStep>(LessonStep.Intro(lesson))
        val words = vocab.entries(lesson)
        if (words.isNotEmpty()) steps += LessonStep.Vocabulary(lesson, words)
        steps += LessonStep.Patterns(lesson)

        fun drill(key: String, title: String, items: List<PracticeItem>) {
            if (items.isNotEmpty()) steps += LessonStep.Drill(key, title, items)
        }
        drill("vocab", "تمرین واژه‌ها: از فارسی به آلمانی", vocab.items(lesson))
        drill("substitution", "جایگزینی: یک ساختار، کلمه‌های مختلف",
            ex.substitution.flatMap { builder.fromBlock(it, "substitution", lesson.id) })
        drill("expansion", "گسترش جمله قدم‌به‌قدم",
            ex.expansion.flatMap { builder.fromBlock(it, "expansion", lesson.id) })
        drill("transformation", "تبدیل جمله",
            ex.transformation.flatMap { builder.fromBlock(it, "transformation", lesson.id) } +
                lesson.patterns.flatMap { p -> p.transformations.map { t -> builder.build(t, "transformation", lesson.id).copy(taskFa = t.feedbackFa?.takeIf { it.isNotBlank() }) } })
        drill("controlled", "انتخاب درست",
            ex.controlled.flatMap { builder.fromBlock(it, "controlled", lesson.id) })
        if (lesson.commonErrors.isNotEmpty()) steps += LessonStep.Drill("errors", "شکار خطا: جملهٔ غلط را درست کن",
            lesson.commonErrors.map { ce ->
                val item = de.trainer.core.content.ExerciseItem(
                    id = ce.id, type = "transformation", prompt = ce.wrong,
                    answer = de.trainer.core.content.Answer(primary = ce.right),
                    topicIds = ce.topicIds, feedbackFa = ce.feedbackFa,
                )
                PracticeItem(item, "errors", lesson.id, PracticeMode.TYPE_OR_SAY, ce.wrong, hint = "این جمله غلط دارد")
            })
        if (lesson.dialogues.isNotEmpty()) steps += LessonStep.Dialogues(lesson)
        val rl = (lesson.reading?.questions.orEmpty() + lesson.listening?.tasks.orEmpty())
            .map { builder.build(it, "reading", lesson.id) }
        if (lesson.reading != null || lesson.listening != null) steps += LessonStep.ReadingListening(lesson, rl)
        if (ex.production.isNotEmpty() || lesson.writing.isNotEmpty() || lesson.speaking.isNotEmpty())
            steps += LessonStep.Production(lesson)
        if (lesson.explanations.isNotEmpty()) steps += LessonStep.Summary(lesson)
        lesson.mastery?.let { m ->
            steps += LessonStep.MasteryTest(lesson,
                m.sections.flatMap { s -> s.items.map { builder.build(it, "mastery", lesson.id) } },
                m.minPercentOverall)
        }
        return steps
    }
}
