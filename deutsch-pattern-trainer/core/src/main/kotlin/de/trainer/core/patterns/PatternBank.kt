package de.trainer.core.patterns

import de.trainer.core.content.CourseIndex
import de.trainer.core.content.CourseLoader
import kotlinx.serialization.Serializable
import java.io.InputStream

/*
 * Pattern bank: every sentence structure of German the course teaches, A1.1–C1.2
 * (content/pattern_bank/pattern_bank.src.psv → assets/content/pattern_bank.json).
 * A pattern is a structure ("Hauptsatz, weil … + Verb"), not a fixed phrase; fixed phrases stay chunks.
 */

@Serializable
data class BankPattern(
    val id: String,
    val topicId: String,
    val family: String,
    val lessonId: String,
    val termId: String,
    val order: Int,
    val formula: String,
    val examples: List<String> = emptyList(),
    val nameFa: String = "",
)

@Serializable
data class BankTopic(val id: String, val family: String, val name: String, val prerequisites: List<String> = emptyList())

@Serializable
data class LessonPatternLink(val lessonPatternId: String, val lessonId: String, val formula: String = "", val bankIds: List<String> = emptyList())

@Serializable
data class PatternBankFile(
    val version: String,
    val newTopics: List<BankTopic> = emptyList(),
    val patterns: List<BankPattern> = emptyList(),
    val lessonPatternMapping: List<LessonPatternLink> = emptyList(),
    val lessonPatternChunks: List<LessonPatternLink> = emptyList(),
    /** practice item id -> bank pattern ids it exercises */
    val itemPatterns: Map<String, List<String>> = emptyMap(),
)

class PatternBank(val file: PatternBankFile) {
    val patterns: List<BankPattern> = file.patterns.sortedWith(compareBy({ it.order }, { it.id }))
    val byId: Map<String, BankPattern> = patterns.associateBy { it.id }
    val itemPatterns: Map<String, List<String>> = file.itemPatterns
    /** bank pattern -> practice item ids */
    val itemsOf: Map<String, List<String>> = buildMap<String, MutableList<String>> {
        for ((item, ids) in file.itemPatterns) for (id in ids) getOrPut(id) { mutableListOf() } += item
    }
    private val lessonLinks: Map<String, List<String>> = file.lessonPatternMapping.associate { it.lessonPatternId to it.bankIds }
    private val newTopicNames = file.newTopics.associate { it.id to it.name }

    fun ofTerm(termId: String) = patterns.filter { it.termId == termId }
    fun ofLesson(lessonId: String) = patterns.filter { it.lessonId == lessonId }
    /** bank patterns a lesson pattern (from the course content) stands for */
    fun forLessonPattern(lessonPatternId: String): List<BankPattern> = lessonLinks[lessonPatternId].orEmpty().mapNotNull { byId[it] }
    fun topicName(index: CourseIndex, id: String) = newTopicNames[id] ?: index.topicName(id)

    companion object {
        fun parse(text: String) = PatternBank(CourseLoader.json.decodeFromString(PatternBankFile.serializer(), text))
        fun parse(stream: InputStream) = parse(stream.bufferedReader(Charsets.UTF_8).readText())
    }
}
