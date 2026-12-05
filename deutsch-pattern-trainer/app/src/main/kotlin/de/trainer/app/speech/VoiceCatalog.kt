package de.trainer.app.speech

enum class Gender(val fa: String, val emoji: String) { MALE("مرد", "👨"), FEMALE("زن", "👩") }

/**
 * Offline German voices (Piper / VITS models converted for sherpa-onnx, hosted on Hugging Face).
 * Each voice = one .onnx model + tokens.txt. The espeak-ng pronunciation data is shared and bundled in the APK.
 * Sizes are the model file sizes measured on 2026-12-05.
 */
data class VoiceInfo(
    val id: String,
    val name: String,
    val gender: Gender,
    val quality: String,           // x_low / low / medium / high (Piper quality levels)
    val hfRepo: String,
    val modelFile: String,
    val sizeMb: Int,
    val noteFa: String = "",
) {
    val tokensFile get() = "tokens.txt"
}

object VoiceCatalog {
    private const val ORG = "csukuangfj"

    val voices = listOf(
        VoiceInfo("thorsten-medium", "Thorsten", Gender.MALE, "medium", "$ORG/vits-piper-de_DE-thorsten-medium",
            "de_DE-thorsten-medium.onnx", 63, "پیشنهادی: طبیعی‌ترین صدای مرد با سرعت خوب"),
        VoiceInfo("thorsten-high", "Thorsten HD", Gender.MALE, "high", "$ORG/vits-piper-de_DE-thorsten-high",
            "de_DE-thorsten-high.onnx", 114, "کیفیت بالاتر، کندتر و حجیم‌تر؛ برای گوشی قوی"),
        VoiceInfo("karlsson-low", "Karlsson", Gender.MALE, "low", "$ORG/vits-piper-de_DE-karlsson-low",
            "de_DE-karlsson-low.onnx", 63),
        VoiceInfo("pavoque-low", "Pavoque", Gender.MALE, "low", "$ORG/vits-piper-de_DE-pavoque-low",
            "de_DE-pavoque-low.onnx", 63),
        VoiceInfo("kerstin-low", "Kerstin", Gender.FEMALE, "low", "$ORG/vits-piper-de_DE-kerstin-low",
            "de_DE-kerstin-low.onnx", 63, "پیشنهادی برای صدای زن"),
        VoiceInfo("ramona-low", "Ramona", Gender.FEMALE, "low", "$ORG/vits-piper-de_DE-ramona-low",
            "de_DE-ramona-low.onnx", 63),
        VoiceInfo("eva_k-x_low", "Eva", Gender.FEMALE, "x_low", "$ORG/vits-piper-de_DE-eva_k-x_low",
            "de_DE-eva_k-x_low.onnx", 21, "کم‌حجم، کیفیت پایین‌تر"),
    )

    fun byId(id: String) = voices.firstOrNull { it.id == id }

    fun fileUrl(v: VoiceInfo, file: String) = "https://huggingface.co/${v.hfRepo}/resolve/main/$file"
}
