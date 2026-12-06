package de.trainer.core.gen

import de.trainer.core.content.VocabEntry

/** Grammatical person of a subject. Index order is stable (used in generated item ids). */
enum class Person(val pronoun: String, val faLabel: String, val plural: Boolean) {
    ICH("ich", "من", false),
    DU("du", "تو", false),
    ER("er", "او (مرد)", false),
    SIE_SG("sie", "او (زن)", false),
    WIR("wir", "ما", true),
    IHR("ihr", "شما (جمع خودمانی)", true),
    SIE_PL("sie", "آن‌ها", true),
    SIE_FORMAL("Sie", "شما (رسمی)", true);

    /** person used for verb endings: er/sie(sg) and sie/Sie(pl) conjugate alike */
    val form: Int get() = when (this) { ICH -> 0; DU -> 1; ER, SIE_SG -> 2; WIR -> 3; IHR -> 4; SIE_PL, SIE_FORMAL -> 5 }
}

/**
 * German verb morphology from the course vocabulary (infinitive, 3rd person singular, Präteritum,
 * Partizip II, auxiliary). The data supplies every irregular stem; the endings are rule-based.
 * Irregular paradigms that no rule covers (sein, haben, werden, wissen, modal verbs) are listed.
 */
class VerbForms(val entry: VocabEntry) {
    val infinitive: String = entry.lemma.trim()
    /** separable prefix ("auf" for aufstehen), from "steht auf" in the data */
    val prefix: String? = entry.present3sg?.trim()?.split(" ")?.takeIf { it.size == 2 }?.get(1)
    /** infinitive without the separable prefix */
    val base: String = prefix?.let { infinitive.removePrefix(it) } ?: infinitive
    private val p3: String = entry.present3sg?.trim()?.split(" ")?.first() ?: ""
    private val pret: String = entry.preterite?.trim()?.split(" ")?.first() ?: ""
    val participle: String = entry.participleII?.trim()?.split(" ")?.last() ?: ""
    val auxIsSein: Boolean = entry.auxiliary?.trim() == "sein"

    private val stem: String = when {
        base.endsWith("eln") || base.endsWith("ern") -> base.dropLast(1)
        base.endsWith("en") -> base.dropLast(2)
        base.endsWith("n") -> base.dropLast(1)
        else -> base
    }
    private val elnErn = base.endsWith("eln") || base.endsWith("ern")
    /** e-insertion: arbeit-e-st, öffn-e-t, rechn-e-t */
    private val needsE: Boolean = stem.endsWith("t") || stem.endsWith("d") ||
        (stem.length >= 2 && (stem.last() == 'm' || stem.last() == 'n') && stem[stem.length - 2] !in "aeiouäöülrhmn")

    val usable: Boolean get() = p3.isNotBlank() && participle.isNotBlank() && pret.isNotBlank() && base.isNotBlank()

    /** finite present form of the base verb (without separable prefix) */
    fun present(p: Person): String {
        IRREGULAR_PRESENT[base]?.let { return it[p.form] }
        return when (p.form) {
            0 -> if (base.endsWith("eln")) stem.dropLast(2) + "le" else stem + "e"
            1 -> duPresent()
            2 -> p3
            3, 5 -> base
            else -> if (elnErn) stem + "t" else stem + (if (needsE) "et" else "t")
        }
    }

    private fun duPresent(): String {
        if (!p3.endsWith("t")) return p3 + "st"
        val b = p3.dropLast(1)
        return when {
            stem.endsWith("t") && !p3.endsWith("et") -> p3 + "st"           // hält -> hältst
            stem.endsWith("d") && !p3.endsWith("et") -> b + "st"            // lädt -> lädst
            b.endsWith("s") || b.endsWith("ß") || b.endsWith("z") || b.endsWith("x") -> b + "t" // heißt, liest, isst
            else -> b + "st"                                                // fährst, gibst, arbeitest
        }
    }

    /** Präteritum, persons ich / er,sie / wir / sie,Sie only (du/ihr forms of strong verbs are rare and awkward) */
    fun preterite(p: Person): String? {
        val weak = pret.endsWith("te")
        return when (p.form) {
            0, 2 -> pret
            3, 5 -> if (pret.endsWith("e")) pret + "n" else pret + "en"
            1 -> if (weak) pret + "st" else null
            else -> if (weak) pret + "t" else null
        }
    }

    /** du-imperative: gib, lies, fahr, arbeite, steh (auf) */
    fun imperativeDu(): String? {
        IRREGULAR_IMPERATIVE[base]?.let { return it }
        if (base in IRREGULAR_PRESENT) return null
        val p3Base = if (p3.endsWith("t")) p3.dropLast(1) else p3
        val umlautChange = p3.any { it in "äöü" } && stem.none { it in "äöü" }
        val eToI = !umlautChange && p3Base != stem && p3Base != stem + "e" && p3Base.contains("i") && stem.contains("e")
        return when {
            eToI -> p3Base                     // gibt -> gib, liest -> lies, isst -> iss, nimmt -> nimm
            elnErn -> present(Person.ICH)
            needsE -> stem + "e"
            // the -e form is the standard written one after inseparable prefixes and vowel/h stems
            stem.endsWith("ig") || stem.last() in "sßzxhaeiouäöü" || INSEPARABLE.any { base.startsWith(it) && base.length > it.length + 3 } -> stem + "e"
            else -> stem
        }
    }

    /** the other accepted du-imperative (hör ↔ höre), or null when only one form exists (gib, lies) */
    fun imperativeDuAlternative(): String? {
        val main = imperativeDu() ?: return null
        if (base in IRREGULAR_PRESENT || base in IRREGULAR_IMPERATIVE || elnErn || needsE) return null
        return when {
            main == stem + "e" -> stem
            main == stem -> stem + "e"
            else -> null
        }
    }

    /** the verb as it stands at the end of a subordinate clause: prefix glued on */
    fun presentJoined(p: Person) = (prefix ?: "") + present(p)

    companion object {
        val IRREGULAR_PRESENT: Map<String, List<String>> = mapOf(
            "sein" to listOf("bin", "bist", "ist", "sind", "seid", "sind"),
            "haben" to listOf("habe", "hast", "hat", "haben", "habt", "haben"),
            "werden" to listOf("werde", "wirst", "wird", "werden", "werdet", "werden"),
            "wissen" to listOf("weiß", "weißt", "weiß", "wissen", "wisst", "wissen"),
            "tun" to listOf("tue", "tust", "tut", "tun", "tut", "tun"),
        )
        private val INSEPARABLE = listOf("be", "er", "ver", "ent", "zer", "ge", "emp", "miss")
        private val IRREGULAR_IMPERATIVE = mapOf("sein" to "sei", "haben" to "hab", "tun" to "tu")

        val MODALS: Map<String, List<String>> = mapOf(
            "können" to listOf("kann", "kannst", "kann", "können", "könnt", "können"),
            "müssen" to listOf("muss", "musst", "muss", "müssen", "müsst", "müssen"),
            "wollen" to listOf("will", "willst", "will", "wollen", "wollt", "wollen"),
            "möchten" to listOf("möchte", "möchtest", "möchte", "möchten", "möchtet", "möchten"),
            "sollen" to listOf("soll", "sollst", "soll", "sollen", "sollt", "sollen"),
            "dürfen" to listOf("darf", "darfst", "darf", "dürfen", "dürft", "dürfen"),
        )
        val MODAL_PRETERITE: Map<String, String> = mapOf("können" to "konnte", "müssen" to "musste", "wollen" to "wollte", "sollen" to "sollte", "dürfen" to "durfte")
        val WERDEN = listOf("werde", "wirst", "wird", "werden", "werdet", "werden")
        val WUERDE = listOf("würde", "würdest", "würde", "würden", "würdet", "würden")
        val HABEN = IRREGULAR_PRESENT.getValue("haben")
        val SEIN = IRREGULAR_PRESENT.getValue("sein")

        /** weak preterite endings on a stem like "konnte" */
        fun weakPast(stem: String, p: Person) = when (p.form) { 0, 2 -> stem; 1 -> stem + "st"; 4 -> stem + "t"; else -> stem + "n" }
    }
}
