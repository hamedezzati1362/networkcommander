package de.trainer.app

import de.trainer.core.practice.sections
import android.app.Application
import android.content.Context
import de.trainer.app.ai.LanguageToolChecker
import de.trainer.app.data.AppDatabase
import de.trainer.app.data.ProgressRepository
import de.trainer.app.data.SettingsRepository
import de.trainer.app.speech.PiperEngine
import de.trainer.app.speech.SpeechController
import de.trainer.app.speech.SpeechInput
import de.trainer.app.speech.VoiceInstaller
import de.trainer.core.ai.AiServices
import de.trainer.core.check.AnswerChecker
import de.trainer.core.content.CourseIndex
import de.trainer.core.content.CourseLoader
import de.trainer.core.practice.LessonPlanner
import de.trainer.core.practice.LessonStep
import de.trainer.core.practice.PracticeItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Content loaded once: course index, planner, checker, item registry. */
class Course(
    val index: CourseIndex,
    val bank: de.trainer.core.patterns.PatternBank,
    /** ÖSD-format mock exams (ZA1 / ZA2) */
    val osd: de.trainer.core.osd.OsdFile = de.trainer.core.osd.OsdFile("0"),
) {
    val planner = LessonPlanner(index)
    private val sectionCache = java.util.concurrent.ConcurrentHashMap<String, List<de.trainer.core.practice.LessonSection>>()
    /** the six learner-facing sections of a lesson (computed once per lesson) */
    fun sections(lessonId: String): List<de.trainer.core.practice.LessonSection> =
        index.lessonsById[lessonId]?.takeIf { it.isWritten }?.let { l ->
            sectionCache.getOrPut(lessonId) { planner.sections(l, bank) }
        }.orEmpty()
    /** fresh sentences for a pattern from the learner's own vocabulary */
    val generator by lazy { de.trainer.core.gen.SentenceGenerator(index, bank) }

    /** a practice item by id: from the course, or rebuilt from a generated id */
    fun item(id: String): PracticeItem? = items[id] ?: generator.fromId(id)?.let { g ->
        generator.toPracticeItem(g, g.patternIds.firstNotNullOfOrNull { bank.byId[it]?.lessonId } ?: "")
    }

    fun patternsOfItem(id: String): List<String> = if (id.startsWith("gen:")) generator.patternsOfId(id) else bank.itemPatterns[id].orEmpty()

    val checker = AnswerChecker(index.course.matching)
    /** every practice item of every written lesson by id — used by reviews and the error book */
    val items: Map<String, PracticeItem> by lazy {
        buildMap {
            for (l in index.course.lessons.filter { it.isWritten }) for (s in planner.plan(l)) {
                val list = when (s) {
                    is LessonStep.Drill -> s.items
                    is LessonStep.ReadingListening -> s.items
                    is LessonStep.MasteryTest -> s.items
                    else -> emptyList()
                }
                list.forEach { putIfAbsent(it.id, it) }
            }
        }
    }
}

class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db = AppDatabase.build(context)
    val progress = ProgressRepository(db.progress())
    val settings = SettingsRepository(context)
    val osdResults = de.trainer.app.data.OsdResultsRepository(context)
    val lessonParts = de.trainer.app.data.LessonPartsRepository(context)
    val backup by lazy {
        de.trainer.app.data.BackupRepository(db, settings, osdResults, lessonParts,
            appVersion = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty(),
            contentVersion = { course.await().index.course.content.contentVersion })
    }
    val installer = VoiceInstaller(context, scope)
    val speech = SpeechController(context, scope, installer, PiperEngine(installer, context.cacheDir))
    val speechInput = SpeechInput(context)
    /** Language model: chosen in Settings (none by default; Claude with the learner's own key). */
    private val llmRouter = de.trainer.app.ai.LlmRouter()
    val ai = AiServices(grammar = LanguageToolChecker(), llm = llmRouter)

    /** per-pattern mastery, shared by every screen (one computation per change of the answer history) */
    val patternProgress: kotlinx.coroutines.flow.StateFlow<Map<String, de.trainer.core.patterns.PatternProgress>> by lazy {
        kotlinx.coroutines.flow.flow { val c = course.await(); emitAll(progress.patternProgress(c.bank, c::patternsOfItem)) }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyMap())
    }

    val course: Deferred<Course> = scope.async(Dispatchers.IO) {
        val idx = context.assets.open("content/german_course.content.json").use { CourseIndex(CourseLoader.parse(it)) }
        val bank = context.assets.open("content/pattern_bank.json").use { de.trainer.core.patterns.PatternBank.parse(it) }
        val osd = context.assets.open("content/osd_mock.json").use { de.trainer.core.osd.OsdScoring.parse(it) }
        Course(idx, bank, osd).also { c -> scope.launch { c.items.size; c.generator.frames.size } } // warm up in the background
    }

    /** the speaking course: lessons from assets/sprechkurs (plain-text files) */
    val speak: Deferred<de.trainer.core.speak.SpeakCourse> = scope.async(Dispatchers.IO) {
        val names = context.assets.list("sprechkurs").orEmpty()
        de.trainer.core.speak.SpeakParser.parseAll(names.associateWith { n ->
            context.assets.open("sprechkurs/$n").bufferedReader().use { it.readText() }
        })
    }

    init {
        scope.launch { settings.settings.collectLatest { speech.updateSettings(it); llmRouter.update(it) } }
    }
}

class TrainerApp : Application() {
    lateinit var container: AppContainer
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val Context.container: AppContainer get() = (applicationContext as TrainerApp).container
