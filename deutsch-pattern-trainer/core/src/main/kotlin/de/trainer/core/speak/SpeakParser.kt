package de.trainer.core.speak

/**
 * Reads a lesson from its plain-text source (assets/sprechkurs/A1-01.txt):
 *
 *   #lesson A1-01
 *   #title Neu in Wien | تازه‌وارد در وین
 *   #pattern Ich heiße … ‖ Ich komme aus …
 *   #why Persian sentence ‖ German example ‖ German example
 *   #words                    de | fa | other forms (space separated)
 *   #story Der erste Tag | روز اول
 *   #cast Carmen f ‖ Reza m   (optional: the speakers' voices)
 *     Speaker: German | Persian
 *     ? German question | ja/nein | Persian | full German answer
 *   #shadow                   German with / between chunks | Persian
 *   #drill title | instruction
 *     = [hint] cue > answer | Persian      (the first, "=" line is the worked example)
 *     [hint] cue > answer | Persian
 *   #qa                       [*]question | Persian > answer | Persian    (* = the learner's own answer)
 *   #translate                Persian > German || other correct German
 *
 * Empty lines and lines starting with // are ignored.
 */
object SpeakParser {
    class ParseError(msg: String) : IllegalArgumentException(msg)

    fun parse(source: String, fileName: String = "?"): SpeakLesson {
        var id = ""; var titleDe = ""; var titleFa = ""
        val patterns = mutableListOf<String>(); val why = mutableListOf<Why>()
        val words = mutableListOf<SpeakWord>()
        var storyDe = ""; var storyFa = ""; val cast = mutableMapOf<String, Char>()
        val lines = mutableListOf<StoryLine>(); val questions = mutableListOf<YesNo>()
        val shadow = mutableListOf<Shadow>()
        val drills = mutableListOf<DrillSet>()
        val qa = mutableListOf<SpeakItem>(); val translate = mutableListOf<SpeakItem>()
        var section = ""
        // current drill
        var dTitle = ""; var dInstr = ""; var dModel: SpeakItem? = null; val dItems = mutableListOf<SpeakItem>()
        fun closeDrill() {
            if (section == "drill") {
                drills += DrillSet("d${drills.size + 1}", dTitle, dInstr, dModel, dItems.toList())
                dModel = null; dItems.clear()
            }
        }

        source.lines().forEachIndexed { n, raw ->
            val line = raw.trim()
            fun fail(msg: String): Nothing = throw ParseError("$fileName:${n + 1}: $msg — «$line»")
            fun cells(s: String, count: IntRange): List<String> {
                val c = s.split(" | ").map { it.trim() }
                if (c.size !in count || c.any { it.isEmpty() }) fail("expected ${count.first}..${count.last} parts separated by ' | '")
                return c
            }
            if (line.isEmpty() || line.startsWith("//")) return@forEachIndexed
            if (line.startsWith("#")) {
                val key = line.substringBefore(' ').removePrefix("#")
                val rest = line.substringAfter(' ', "").trim()
                when (key) {
                    "lesson" -> id = rest
                    "title" -> cells(rest, 2..2).let { titleDe = it[0]; titleFa = it[1] }
                    "pattern" -> patterns += rest.split('‖').map { it.trim() }.filter { it.isNotEmpty() }
                    "why" -> rest.split('‖').map { it.trim() }.let { why += Why(it[0], it.drop(1).filter { e -> e.isNotEmpty() }) }
                    "words", "shadow", "qa", "translate" -> { closeDrill(); section = key }
                    "cast" -> rest.split('‖').map { it.trim() }.filter { it.isNotEmpty() }.forEach { c ->
                        val g = c.substringAfterLast(' ').lowercase()
                        if (g != "m" && g != "f") fail("cast entries are 'Name m' or 'Name f'")
                        cast[c.substringBeforeLast(' ').trim()] = g[0]
                    }
                    "story" -> { closeDrill(); section = key; cells(rest, 2..2).let { storyDe = it[0]; storyFa = it[1] } }
                    "drill" -> {
                        closeDrill(); section = key
                        cells(rest, 2..2).let { dTitle = it[0]; dInstr = it[1] }
                    }
                    else -> fail("unknown directive")
                }
                return@forEachIndexed
            }
            if (id.isEmpty()) fail("#lesson must come first")
            when (section) {
                "words" -> {
                    val c = cells(line, 2..3)
                    words += SpeakWord("$id.w${words.size + 1}", c[0], c[1], c.getOrNull(2)?.split(' ')?.filter { it.isNotBlank() }.orEmpty())
                }
                "story" -> if (line.startsWith("?")) {
                    val c = cells(line.removePrefix("?").trim(), 4..4)
                    val yes = when (c[1].lowercase()) { "ja" -> true; "nein" -> false; else -> fail("answer must be ja or nein") }
                    questions += YesNo("$id.q${questions.size + 1}", c[0], yes, c[2], c[3])
                } else {
                    val speaker = line.substringBefore(':', "").trim()
                    if (speaker.isEmpty() || speaker.contains(' ') && speaker.split(' ').size > 2) fail("story line needs 'Speaker: German | Persian'")
                    val c = cells(line.substringAfter(':').trim(), 2..2)
                    lines += StoryLine(speaker, c[0], c[1])
                }
                "shadow" -> {
                    val c = cells(line, 2..2)
                    val chunks = c[0].split(" / ").map { it.trim() }
                    shadow += Shadow("$id.s${shadow.size + 1}", chunks.joinToString(" "), c[1], chunks)
                }
                "drill" -> {
                    val isModel = line.startsWith("=")
                    val body = line.removePrefix("=").trim()
                    if (!body.contains(" > ")) fail("drill step needs 'cue > answer | Persian'")
                    val (hint, cue) = splitHint(body.substringBefore(" > ").trim())
                    val c = cells(body.substringAfter(" > ").trim(), 2..2)
                    val stepId = "$id.d${drills.size + 1}.${if (isModel) 0 else dItems.size + 1}"
                    val item = SpeakItem(stepId, cue, hint, null, c[0], c[1], kind = ItemKind.DRILL)
                    if (isModel) { if (dModel != null) fail("only one worked example per drill"); dModel = item } else dItems += item
                }
                "qa" -> {
                    val personal = line.startsWith("*")
                    val body = line.removePrefix("*").trim()
                    if (!body.contains(" > ")) fail("question needs 'question | Persian > answer | Persian'")
                    val q = cells(body.substringBefore(" > ").trim(), 2..2)
                    val a = cells(body.substringAfter(" > ").trim(), 2..2)
                    val (hint, cue) = splitHint(q[0])
                    qa += SpeakItem("$id.qa${qa.size + 1}", cue, hint, q[1], a[0], a[1], personal = personal, kind = ItemKind.QUESTION)
                }
                "translate" -> {
                    if (!line.contains(" > ")) fail("translation needs 'Persian > German'")
                    val fa = line.substringBefore(" > ").trim()
                    val de = line.substringAfter(" > ").split("||").map { it.trim() }.filter { it.isNotEmpty() }
                    if (fa.isEmpty() || de.isEmpty()) fail("empty translation")
                    translate += SpeakItem("$id.t${translate.size + 1}", fa, null, null, de[0], fa, de.drop(1), kind = ItemKind.TRANSLATE)
                }
                else -> fail("text outside a section")
            }
        }
        closeDrill()
        if (id.isEmpty()) throw ParseError("$fileName: no #lesson")
        return SpeakLesson(id, titleDe, titleFa, patterns, why, words, Story(storyDe, storyFa, lines, questions, cast), shadow, drills, qa, translate)
    }

    /** "[er] Ich wohne in Wien." -> ("er", "Ich wohne in Wien.") */
    internal fun splitHint(s: String): Pair<String?, String> {
        if (!s.startsWith("[")) return null to s
        val end = s.indexOf(']')
        if (end < 0) return null to s
        return s.substring(1, end).trim().ifEmpty { null } to s.substring(end + 1).trim()
    }

    /** all lessons of a folder: files named like A1-01.txt; _basis.txt is the list of words known before lesson 1 */
    fun parseAll(files: Map<String, String>): SpeakCourse = SpeakCourse(
        files.filterKeys { !it.startsWith("_") && it.endsWith(".txt") }.toSortedMap().map { (name, text) -> parse(text, name) }
            .sortedWith(compareBy({ it.level }, { it.number })),
    )
}
