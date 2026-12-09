package de.trainer.core.speak

/**
 * The speaking course: lessons that drill sentence patterns by ear and mouth.
 *
 * A lesson is learnt in three parts (each can be paused):
 *  1. hear and understand: new words, a short story (listen without text first), yes/no questions
 *  2. repeat and build: shadowing with backward build-up, three pattern drills (cue -> think -> answer)
 *  3. speak yourself: questions to answer, quick translation Persian -> German
 * Grammar is never taught before practice; a few optional "why?" lines come after the drills.
 */
data class SpeakCourse(val lessons: List<SpeakLesson>) {
    val byId: Map<String, SpeakLesson> = lessons.associateBy { it.id }
    private val itemIndex: Map<String, SpeakItem> by lazy { lessons.flatMap { it.allItems() }.associateBy { it.id } }

    /** an item by id (words, drill steps, questions, translations), for spaced repetition */
    fun item(id: String): SpeakItem? = itemIndex[id]
    fun lessonOf(itemId: String): SpeakLesson? = byId[itemId.substringBefore('.')]
    /** the drill an item belongs to (its instruction is shown again in the daily review) */
    fun drillOf(itemId: String): DrillSet? =
        lessonOf(itemId)?.drills?.firstOrNull { d -> d.model?.id == itemId || d.items.any { it.id == itemId } }
    fun levels(): List<String> = lessons.map { it.level }.distinct()
}

data class SpeakWord(val id: String, val de: String, val fa: String, val forms: List<String>)

data class StoryLine(val speaker: String, val de: String, val fa: String)

/** a yes/no listening question about the story, with the full answer to hear afterwards */
data class YesNo(val id: String, val de: String, val yes: Boolean, val fa: String, val answer: String)

data class Story(
    val titleDe: String, val titleFa: String, val lines: List<StoryLine>, val questions: List<YesNo>,
    /** speaker -> 'm' / 'f', so that a man is read by a male voice when one is installed */
    val cast: Map<String, Char> = emptyMap(),
) {
    /** the speakers in order of appearance */
    val speakers: List<String> get() = lines.map { it.speaker }.distinct()
}

/** a sentence to repeat; chunks are joined back to front (backward build-up) */
data class Shadow(val id: String, val de: String, val fa: String, val chunks: List<String>) {
    /** "aus Schiras." -> "aus dem Iran, aus Schiras." -> "Ich komme aus dem Iran, aus Schiras." */
    val buildUp: List<String> get() =
        if (chunks.size <= 1) listOf(de) else (chunks.indices.reversed()).map { i -> chunks.drop(i).joinToString(" ") }
}

/**
 * One "cue -> think -> answer" card. Used by the pattern drills, the questions, the quick translation,
 * the new words and the daily review.
 *  cue: what the learner sees / hears (German is spoken, Persian is only shown)
 *  hint: a short German key word shown with the cue, never spoken ("er", "du?", "kommen")
 *  personal: the learner gives their own answer; the answer shown is only an example
 */
data class SpeakItem(
    val id: String,
    val cue: String,
    val hint: String?,
    val cueFa: String?,
    val answer: String,
    val answerFa: String?,
    val alternatives: List<String> = emptyList(),
    val personal: Boolean = false,
    val kind: ItemKind,
) {
    val cueIsGerman: Boolean get() = !hasPersian(cue)
    val accepted: List<String> get() = listOf(answer) + alternatives
}

enum class ItemKind { WORD, DRILL, QUESTION, TRANSLATE }

data class DrillSet(val key: String, val titleFa: String, val instructionFa: String, val model: SpeakItem?, val items: List<SpeakItem>)

/** an explanation after the drills: a Persian sentence and German examples (never on one line) */
data class Why(val fa: String, val examples: List<String>)

enum class StageKind { WORDS, STORY, SHADOW, DRILL, QA, TRANSLATE }

data class Stage(val key: String, val kind: StageKind, val titleFa: String, val part: Int, val drill: DrillSet? = null)

data class SpeakLesson(
    val id: String,
    val titleDe: String,
    val titleFa: String,
    val patterns: List<String>,
    val why: List<Why>,
    val words: List<SpeakWord>,
    val story: Story,
    val shadow: List<Shadow>,
    val drills: List<DrillSet>,
    val qa: List<SpeakItem>,
    val translate: List<SpeakItem>,
) {
    val level: String get() = id.substringBefore('-')
    val number: Int get() = id.substringAfter('-').toIntOrNull() ?: 0

    val stages: List<Stage> by lazy {
        buildList {
            add(Stage("words", StageKind.WORDS, "واژه‌های تازه", 1))
            add(Stage("story", StageKind.STORY, "داستان: گوش بده و بفهم", 1))
            add(Stage("shadow", StageKind.SHADOW, "تکرار همراه گوینده", 2))
            drills.forEachIndexed { i, d -> add(Stage(d.key, StageKind.DRILL, "الگو ${i + 1}: ${d.titleFa}", 2, d)) }
            add(Stage("qa", StageKind.QA, "پرسش و پاسخ", 3))
            add(Stage("translate", StageKind.TRANSLATE, "ترجمهٔ سریع", 3))
        }
    }

    /** the new words as recall cards (Persian -> German), for the daily review */
    val wordItems: List<SpeakItem> by lazy {
        words.map { w -> SpeakItem(w.id, w.fa, null, null, w.de, null, kind = ItemKind.WORD) }
    }

    fun allItems(): List<SpeakItem> = wordItems + drills.flatMap { listOfNotNull(it.model) + it.items } + qa + translate

    /** a sentence of this lesson that uses the word (or one of its forms), with its Persian: the example on the word card */
    fun exampleFor(w: SpeakWord): Pair<String, String?>? {
        val forms = (headWords(w.de) + w.forms.flatMap { wordTokens(it) }).map { it.lowercase() }.toSet()
        val sentences: List<Pair<String, String?>> = shadow.map { it.de to it.fa } + story.lines.map { it.de to it.fa } +
            drills.flatMap { d -> d.items.map { it.answer to it.answerFa } } + qa.map { it.answer to it.answerFa } +
            translate.map { it.answer to it.cue } + drills.flatMap { d -> d.items.filter { it.cueIsGerman }.map { it.cue to null } }
        val uses = sentences.filter { (s, _) -> wordTokens(s).any { it.lowercase() in forms } }
        // the shortest whole sentence reads best on a card
        return uses.filter { it.first.length <= 60 }.minByOrNull { it.first.length } ?: uses.firstOrNull()
    }

    companion object {
        val PARTS = listOf("بشنو و بفهم", "تکرار کن، الگو بساز", "خودت حرف بزن")
    }
}

fun hasPersian(s: String): Boolean = s.any { it in '؀'..'ۿ' }

private val WORD = Regex("[A-Za-zÄÖÜäöüß]+")
private val ARTICLES = setOf("der", "die", "das")

/** the German words of a text (letters only; "E-Mail" -> E, Mail) */
fun wordTokens(s: String): List<String> = WORD.findAll(s).map { it.value }.toList()

/** "der Beruf" -> Beruf (the article is not part of the word itself) */
internal fun headWords(de: String): List<String> = wordTokens(de).filter { it.lowercase() !in ARTICLES || wordTokens(de).size == 1 }
