package de.trainer.core.osd

import de.trainer.core.content.CourseLoader
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream

/*
 * Mock exams in the format of ÖSD Zertifikat A1 (ZA1) and A2 (ZA2).
 * Structure, timings, point tables and pass marks follow the official ÖSD model-set documents
 * (osd.at); the texts are written for this app. See docs/OSD_Exams.md for sources and the few
 * values the public documents do not state (marked `approximate` in the file).
 */

@Serializable
data class OsdFile(val version: String, val sourceNote: String = "", val exams: List<OsdExam> = emptyList())

@Serializable
data class OsdExam(
    val id: String,
    val level: String,
    val title: String,
    /** the course term after which this exam is the target */
    val afterTermId: String,
    val writtenMax: Int,
    val writtenPass: Int,
    val oralMax: Int,
    val oralPass: Int,
    /** true when a pass mark is not stated in the public ÖSD documents and was set by analogy */
    val passApproximate: Boolean = false,
    /** grade bands, highest first: [min points, label], per module */
    val writtenGrades: List<Grade> = emptyList(),
    val oralGrades: List<Grade> = emptyList(),
    val subtests: List<OsdSubtest>,
)

@Serializable
data class Grade(val min: Int, val label: String)

@Serializable
data class OsdSubtest(
    /** lesen | hoeren | schreiben | sprechen */
    val key: String,
    /** written | oral */
    val module: String,
    val minutes: Int,
    /** below this the whole module fails (ÖSD "Mindestpunktezahl") */
    val minPoints: Int = 0,
    val prepMinutes: Int = 0,
    val noteFa: String = "",
    val tasks: List<OsdTask>,
) {
    val maxPoints get() = tasks.sumOf { it.points }
}

@Serializable
data class OsdText(val label: String = "", val title: String = "", val body: String)

@Serializable
data class OsdItem(
    val id: String,
    val prompt: String = "",
    val options: List<String> = emptyList(),
    /** accepted answers; for grid / multiselect: every correct option */
    val answer: List<String> = emptyList(),
)

@Serializable
data class RubricLine(val name: String, val nameFa: String, val max: Int, val descriptionFa: String = "")

@Serializable
data class OsdTask(
    val id: String,
    /** match | mc | truefalse | fill | multiselect | grid | form | email | speak */
    val type: String,
    val points: Int,
    val instructionDe: String,
    val instructionFa: String = "",
    val texts: List<OsdText> = emptyList(),
    /** listening: how often the recording may be played (ÖSD: once or twice) */
    val plays: Int = 0,
    /** match: the lettered options ("A: …"); grid / multiselect: the columns */
    val options: List<String> = emptyList(),
    val items: List<OsdItem> = emptyList(),
    /** points by number of correct answers (index = correct count), official ÖSD tables */
    val scoreTable: List<Int> = emptyList(),
    /** multiselect: points deducted when exactly one option too many is marked */
    val overMarkPenalty: Int = 0,
    /** writing / speaking */
    val minPoints: Int = 0,
    val minWords: Int = 0,
    val prompts: List<String> = emptyList(),
    val rubric: List<RubricLine> = emptyList(),
    val model: String = "",
    val approximate: Boolean = false,
)

object OsdScoring {
    fun normalize(s: String) = s.lowercase().replace(Regex("[\\s.,;:!?/–-]+"), " ").trim()

    /** objective task score from the learner's answers (item id -> chosen / typed values) */
    fun score(task: OsdTask, answers: Map<String, List<String>>): Int = when (task.type) {
        "match", "mc", "truefalse", "fill", "form" -> {
            val correct = task.items.count { item ->
                val given = answers[item.id].orEmpty().firstOrNull()?.let(::normalize).orEmpty()
                given.isNotEmpty() && item.answer.any { normalize(it) == given }
            }
            table(task, correct)
        }
        "multiselect" -> {
            val item = task.items.single()
            val sel = answers[item.id].orEmpty().toSet()
            val correct = sel.count { it in item.answer }
            when {
                sel.size <= item.answer.size -> table(task, correct)
                sel.size == item.answer.size + 1 -> maxOf(0, table(task, correct) - task.overMarkPenalty)
                else -> 0
            }
        }
        "grid" -> {
            // per row: all right = 2, one wrong (missing or extra) = 1, more = 0
            val perRow = task.points / task.items.size.coerceAtLeast(1)
            task.items.sumOf { item ->
                val sel = answers[item.id].orEmpty().toSet()
                val wrong = (sel - item.answer.toSet()).size + (item.answer.toSet() - sel).size
                when (wrong) { 0 -> perRow; 1 -> perRow / 2; else -> 0 }
            }
        }
        else -> 0
    }

    private fun table(task: OsdTask, correct: Int): Int =
        if (task.scoreTable.isNotEmpty()) task.scoreTable[correct.coerceIn(0, task.scoreTable.lastIndex)]
        else correct * task.points / task.items.size.coerceAtLeast(1)

    data class ModuleResult(val points: Int, val max: Int, val passMark: Int, val failedMinimums: List<String>, val grade: String?) {
        val passed get() = failedMinimums.isEmpty() && points >= passMark
    }

    /** @param points task id -> points (only completed tasks) */
    fun evaluate(exam: OsdExam, points: Map<String, Int>): Pair<ModuleResult, ModuleResult> {
        fun module(name: String, max: Int, pass: Int, grades: List<Grade>): ModuleResult {
            val subs = exam.subtests.filter { it.module == name }
            val total = subs.sumOf { s -> s.tasks.sumOf { points[it.id] ?: 0 } }
            val failed = subs.flatMap { s ->
                val subPts = s.tasks.sumOf { points[it.id] ?: 0 }
                listOfNotNull(if (s.minPoints > 0 && subPts < s.minPoints) s.key else null) +
                    s.tasks.filter { it.minPoints > 0 && (points[it.id] ?: 0) < it.minPoints }.map { "${s.key}:${it.id}" }
            }
            val grade = if (failed.isEmpty() && total >= pass) grades.firstOrNull { total >= it.min }?.label else null
            return ModuleResult(total, max, pass, failed, grade)
        }
        return module("written", exam.writtenMax, exam.writtenPass, exam.writtenGrades) to
            module("oral", exam.oralMax, exam.oralPass, exam.oralGrades)
    }

    /** words in a written answer (for the ÖSD "ca. 30 / 50 Wörter" guide) */
    fun wordCount(text: String) = Regex("[\\p{L}0-9]+").findAll(text).count()

    /**
     * System prompt for the AI examiner of a writing / speaking task: it scores each rubric line
     * and replies with JSON that [parseExaminer] reads.
     */
    fun examinerPrompt(task: OsdTask, level: String): String = """
        You are a strict but fair examiner of the ÖSD Zertifikat $level (Austrian German exam).
        Task given to the candidate (German): ${task.instructionDe}
        Points the candidate must cover: ${task.prompts.joinToString(" | ")}
        ${if (task.minWords > 0) "Expected length: about ${task.minWords} words." else ""}
        Score the candidate's answer on each criterion (integer, 0..max):
        ${task.rubric.joinToString("\n") { "- ${it.name} (max ${it.max}): ${it.descriptionFa}" }}
        Judge at level $level: simple language is expected; errors that do not hinder understanding cost little.
        Reply ONLY with JSON: {"points":[<one integer per criterion, in order>],"corrected":"<corrected German text>","commentFa":"<2-4 short sentences in Persian: what to improve>"}
    """.trimIndent()

    data class ExaminerVerdict(val points: List<Int>, val corrected: String, val commentFa: String)

    /** reads the examiner's JSON; points are clamped to the rubric; null when unusable */
    fun parseExaminer(task: OsdTask, reply: String): ExaminerVerdict? = runCatching {
        val start = reply.indexOf('{'); val end = reply.lastIndexOf('}')
        val o = CourseLoader.json.parseToJsonElement(reply.substring(start, end + 1)).jsonObject
        val pts = o["points"]!!.jsonArray.map { it.jsonPrimitive.content.toDouble().toInt() }
        require(pts.size == task.rubric.size)
        ExaminerVerdict(pts.mapIndexed { i, p -> p.coerceIn(0, task.rubric[i].max) },
            o["corrected"]?.jsonPrimitive?.content.orEmpty(), o["commentFa"]?.jsonPrimitive?.content.orEmpty())
    }.getOrNull()

    /** rubric points (sum over lines) scaled to the task's points */
    fun scaleRubric(task: OsdTask, given: List<Int>): Int {
        val max = task.rubric.sumOf { it.max }.coerceAtLeast(1)
        return Math.round(given.sum().toDouble() * task.points / max).toInt().coerceIn(0, task.points)
    }

    fun parse(text: String): OsdFile = CourseLoader.json.decodeFromString(OsdFile.serializer(), text)
    fun parse(stream: InputStream) = parse(stream.bufferedReader(Charsets.UTF_8).readText())
}
