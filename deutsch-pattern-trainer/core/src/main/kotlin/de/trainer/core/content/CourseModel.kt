package de.trainer.core.content

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * Kotlin model of german_course.content.v1.json (schema 1.x).
 * Rules (from CONTENT_STANDARD.md): unknown fields are ignored, every field the
 * app does not strictly need has a default, ids are stable and never reused.
 */

@Serializable
data class Course(
    val schemaVersion: String,
    val content: ContentInfo,
    val matching: MatchingPolicy = MatchingPolicy(),
    val terms: List<Term> = emptyList(),
    val grammarFamilies: List<GrammarFamily> = emptyList(),
    val grammarTopics: List<GrammarTopic> = emptyList(),
    val lessons: List<Lesson> = emptyList(),
    val vocabulary: List<VocabEntry> = emptyList(),
    val exams: Map<String, Exam> = emptyMap(),
    val reviewSystem: ReviewSystem? = null,
    val assets: List<Asset> = emptyList(),
)

@Serializable
data class ContentInfo(
    val id: String,
    val version: String,
    val contentVersion: String = "",
    val humanReviewStatus: String = "NOT_REVIEWED_BY_NATIVE_TEACHER",
)

@Serializable
data class MatchingPolicy(
    val caseSensitive: Boolean = false,
    val ignoreFinalPunctuation: Boolean = true,
    val collapseWhitespace: Boolean = true,
    val umlautFallbacks: Boolean = true,
)

@Serializable
data class Term(
    val id: String,
    val cefr: String,
    val order: Int,
    val status: String,
    val lessonIds: List<String> = emptyList(),
    val vocabularyPlan: Int = 0,
    val vocabularyWritten: Int = 0,
    val examId: String? = null,
) {
    val isWritten get() = status == "written"
}

@Serializable
data class GrammarFamily(val code: String, val de: String, val fa: String = "")

@Serializable
data class GrammarTopic(
    val id: String,
    val family: String = "",
    val name: String,
    val prerequisites: List<String> = emptyList(),
    val introducedIn: String? = null,
    val deepenedIn: List<String> = emptyList(),
)

@Serializable
data class Text2(val de: String = "", val fa: String = "")

@Serializable
data class Lesson(
    val id: String,
    val termId: String,
    val number: Int,
    val globalIndex: Int,
    val status: String,
    val title: Text2 = Text2(),
    val theme: String = "",
    val cefr: String = "",
    val goalsFa: List<String> = emptyList(),
    /** CEFR can-do statements ("Ich kann …") for A1–A2 (content 1.0.5) */
    val canDo: List<CanDo> = emptyList(),
    val preknowledge: Preknowledge? = null,
    val discovery: Discovery? = null,
    val explanations: List<Explanation> = emptyList(),
    val patterns: List<Pattern> = emptyList(),
    val vocabulary: LessonVocabulary? = null,
    val exercises: Exercises = Exercises(),
    val dialogues: List<Dialogue> = emptyList(),
    val reading: Reading? = null,
    val listening: Listening? = null,
    val speaking: List<SpeakingTask> = emptyList(),
    val writing: List<WritingTask> = emptyList(),
    val mastery: Mastery? = null,
    val commonErrors: List<CommonError> = emptyList(),
    val review: LessonReview? = null,
) {
    val isWritten get() = status == "written"
}

@Serializable
data class Preknowledge(val grammarFa: String = "", val vocabFa: String = "")

@Serializable
data class Discovery(
    val introFa: String = "",
    val examples: List<Text2> = emptyList(),
    val questionsFa: List<String> = emptyList(),
)

@Serializable
data class Explanation(
    val id: Int? = null,
    val title: String = "",
    val blocks: List<ExplanationBlock> = emptyList(),
)

@Serializable
data class ExplanationBlock(
    val type: String,
    val text: String = "",
    val header: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
)

@Serializable
data class Pattern(
    val id: String,
    val title: String = "",
    val mode: String = "introduced",
    val modeLabelFa: String = "",
    val formula: String = "",
    val usageFa: String = "",
    val rolesFa: String = "",
    val slots: List<Slot> = emptyList(),
    val constraintsFa: String = "",
    val variations: List<String> = emptyList(),
    val examples: List<PatternExample> = emptyList(),
    val transformations: List<ExerciseItem> = emptyList(),
    val productionPromptFa: String = "",
) {
    val isNew get() = mode == "introduced"
}

@Serializable
data class Slot(val name: String, val fillers: List<String> = emptyList())

@Serializable
data class PatternExample(val de: String, val fa: String = "", val role: String = "model")

@Serializable
data class LessonVocabulary(
    val newIds: List<String> = emptyList(),
    val count: Int = 0,
    val chunks: List<Chunk> = emptyList(),
)

@Serializable
data class Chunk(val de: String, val fa: String = "", val example: String = "")

@Serializable
data class Exercises(
    val substitution: List<ExerciseBlock> = emptyList(),
    val expansion: List<ExerciseBlock> = emptyList(),
    val transformation: List<ExerciseBlock> = emptyList(),
    val controlled: List<ExerciseBlock> = emptyList(),
    val production: List<ExerciseBlock> = emptyList(),
)

@Serializable
data class ExerciseBlock(
    val id: String,
    val title: String = "",
    val frame: String? = null,
    val base: String? = null,
    val patternRef: String? = null,
    /** what to do in this block (expansion blocks) */
    val taskFa: String = "",
    val items: List<ExerciseItem> = emptyList(),
    val steps: List<ExerciseItem> = emptyList(),
    // production (free) blocks
    val minSentences: Int = 0,
    val promptFa: String = "",
    val cue: String = "",
    val checkCriteriaFa: List<String> = emptyList(),
    val modelAnswers: List<String> = emptyList(),
) {
    /** expansion blocks use `steps`, every other kind uses `items`. */
    val allItems get() = items + steps
}

@Serializable
data class ExerciseItem(
    val id: String,
    val type: String,
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val answer: Answer = Answer(),
    val topicIds: List<String> = emptyList(),
    val cue: String? = null,
    val feedbackFa: String? = null,
    val multiCorrect: Boolean = false,
    val weight: Int = 1,
    val lessonRef: Int? = null,
)

@Serializable
data class Answer(
    val primary: String = "",
    val alternatives: List<String> = emptyList(),
    val alternativesOrigin: String = "none",
    val keywords: List<String> = emptyList(),
    val tokens: List<String> = emptyList(),
) {
    val accepted get() = listOf(primary) + alternatives
}

@Serializable
data class Dialogue(
    val id: String,
    val sceneFa: String = "",
    val rolesFa: String = "",
    val goalFa: String = "",
    val lines: List<DialogueLine> = emptyList(),
)

@Serializable
data class DialogueLine(val speaker: String = "", val de: String, val fa: String = "")

@Serializable
data class Reading(
    val id: String,
    val title: String = "",
    val paragraphs: List<String> = emptyList(),
    val questions: List<ExerciseItem> = emptyList(),
)

@Serializable
data class Listening(
    val id: String,
    val title: String = "",
    val script: List<DialogueLine> = emptyList(),
    val tasks: List<ExerciseItem> = emptyList(),
)

@Serializable
data class SpeakingTask(
    val id: String,
    val title: String = "",
    val goalFa: String = "",
    val promptFa: String = "",
    val modelAnswer: String = "",
    val patternRefs: List<String> = emptyList(),
)

@Serializable
data class WritingTask(
    val id: String,
    val title: String = "",
    val goalFa: String = "",
    val lengthFa: String = "",
    val promptFa: String = "",
    /** string in lessons, list in some places: read through [criteria]. */
    val checkCriteriaFa: JsonElement? = null,
    val modelAnswer: String = "",
) {
    val criteria: List<String> get() = checkCriteriaFa.asStringList()
}

@Serializable
data class Mastery(
    val passCriterionFa: String = "",
    val minPercentOverall: Int = 80,
    val sections: List<MasterySection> = emptyList(),
)

@Serializable
data class MasterySection(val id: String, val title: String = "", val items: List<ExerciseItem> = emptyList())

@Serializable
data class CommonError(
    val id: String,
    val wrong: String,
    val right: String,
    val feedbackFa: String = "",
    val topicIds: List<String> = emptyList(),
)

@Serializable
data class LessonReview(
    val scheduleRef: String = "default",
    val patternIds: List<String> = emptyList(),
    val vocabIds: List<String> = emptyList(),
)

@Serializable
data class VocabEntry(
    val id: String,
    val lemma: String,
    val pos: String,
    val category: String = "",
    val lessonId: String,
    val termId: String = "",
    val cefr: String = "",
    val definitionDe: String = "",
    val glossFa: String = "",
    val example: Text2 = Text2(),
    val collocations: List<String> = emptyList(),
    // nouns
    val article: String? = null,
    val plural: String? = null,
    val genitive: String? = null,
    val gender: String? = null,
    // verbs
    val present3sg: String? = null,
    val preterite: String? = null,
    val participleII: String? = null,
    val auxiliary: String? = null,
    val government: String? = null,
    /** r regular, s strong, m mixed, t separable, u inseparable, mod modal */
    val verbFlags: List<String> = emptyList(),
    // adjectives
    val comparative: String? = null,
    val superlative: String? = null,
    // regional variety: "AT" = Austrian standard German; standardDe = the usual word in Germany
    val variety: String? = null,
    val standardDe: String? = null,
    // phrases
    val structure: String? = null,
    val note: String? = null,
) {
    val isNoun get() = pos == "N"
    val isVerb get() = pos == "V"
    val isAdjective get() = pos == "A"

    /** Display form used on cards: "der Tisch, -e" / "fahren (fährt, fuhr, ist gefahren)". */
    val headword: String
        get() = when {
            isNoun && article != null -> "$article $lemma"
            else -> lemma
        }
}

@Serializable
data class Exam(
    val id: String,
    val termId: String,
    val title: String = "",
    val totalPoints: Int = 100,
    val parts: List<ExamPart> = emptyList(),
    val criteria: JsonElement? = null,
)

@Serializable
data class ExamPart(
    val key: String,
    val points: Int = 0,
    val instructionFa: String = "",
    val items: List<ExerciseItem> = emptyList(),
    val tasks: List<String> = emptyList(),
    val rubric: JsonElement? = null,
    val model: String = "",
    val texts: List<String> = emptyList(),
    val script: List<String> = emptyList(),
)

@Serializable
data class ReviewSystem(
    val id: String,
    val stageOffsetsDays: List<Int> = emptyList(),
    val stageIds: List<String> = emptyList(),
)

@Serializable
data class Asset(
    val id: String,
    val kind: String,
    val lessonId: String? = null,
    val status: String = "planned",
)

fun JsonElement?.asStringList(): List<String> = when (this) {
    null -> emptyList()
    is JsonPrimitive -> listOfNotNull(contentOrNull?.takeIf { it.isNotBlank() })
    is JsonArray -> flatMap { it.asStringList() }
    else -> emptyList()
}

/** a CEFR/GER can-do statement: skill (Hören, Lesen, Schreiben, Sprechen, Interaktion) and the GER scale it follows */
@Serializable
data class CanDo(val skill: String, val scale: String = "", val de: String, val fa: String = "")
