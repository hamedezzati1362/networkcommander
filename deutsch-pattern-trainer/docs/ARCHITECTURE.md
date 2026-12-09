# Architecture

```
assets/content/german_course.content.json ──► CourseLoader ──► CourseIndex
                                                               │
             ┌───────────────── core (pure JVM, unit-tested) ──┼─────────────────────────┐
             │ LessonPlanner → LessonStep[]   PracticeBuilder → PracticeItem (mode, hint)│
             │ AnswerChecker → CheckResult(Outcome, Issue[ErrorKind])                     │
             │ Fsrs (FSRS-4.5)   ProductionEvaluator   AiServices{GrammarChecker, Llm}    │
             │ RolePrompts (partner / examiner / tutor — restricted to learned material)  │
             └──────────────────────────────────────────────────────────────────────────────┘
             ┌───────────────── app (Android) ─────────────────────────────────────────────┐
             │ UI (Compose, RTL): Home · Term · Lesson(steps) · Review · ErrorBook ·        │
             │                    Voices · Settings · Exam · PartnerChat                    │
             │ data: Room {attempt, error_entry, srs_card, lesson_progress} + DataStore     │
             │ speech: SpeechController → PiperEngine (sherpa-onnx, offline) | Android TTS  │
             │         SpeechInput (SpeechRecognizer de-DE)  VoiceInstaller (HF downloads)  │
             │ ai: LanguageToolChecker (free)  LlmRouter → ClaudeProvider (opt-in, own key) │
             └──────────────────────────────────────────────────────────────────────────────┘
```

## Learning loop
1. **Lesson steps** come from the content in a fixed pedagogical order; drills before the optional explanation (“pattern first, rule later”).
   The learner does not see the raw steps: `LessonPlanner.sections()` groups them into six sections (start, words, patterns, practice, use, test),
   each with a one-line *what* and numbered *how*. Every exercise gets an `ExerciseGuide` (what / how / a worked example taken from its own
   first item), and every question a plain instruction (`ExerciseGuide.instruction`), a labelled prompt and cue, and the block's task (`taskFa`,
   e.g. “حال ← Perfekt”). UI: overview → section → part (guide → questions → result → next). Finished parts are kept in the `lesson_parts`
   DataStore (included in backups). `cleanFa()` removes internal topic codes (SB01 …) from learner-facing text.
2. **Every answer** → `ProgressRepository.record`: attempt row; on error an `error_entry` (resolved after 3 correct in a row) and an ERROR card in FSRS.
3. **Mastery test** (test mode, weighted) passes → the lesson's new words and patterns become VOCAB/PATTERN cards due tomorrow. All written lessons are open from the start; passing only marks the lesson as passed.
4. **Review** replays due cards: items as the original exercise, words as fa→de recall (typed or spoken), patterns as “say this sentence”.

## Pattern bank and per-pattern mastery
* `assets/content/pattern_bank.json` (built by `content/pattern_bank/build_bank.py` from `pattern_bank.src.psv`) lists every sentence structure of the course (386 in v1) and links each of the ~8,500 practice items to the patterns it exercises (by grammar topic + formula words).
* `PatternMastery` (core) derives the state of each pattern from the raw answer history — nothing is stored, so rule changes re-evaluate the past. MASTERED = ≥4 different sentences correct, on ≥3 different days, ≥1 spoken, ≥80 % of the last 10 answers, no open error. Once mastered, a later slip makes it SHAKY (needs review).
* UI: «نقشهٔ الگوها» (by term, filter by state), pattern detail (examples, checklist of what is missing, targeted drill), the lesson intro lists the structures the lesson introduces.

## Sentence generator (fresh sentences, implicit vocabulary)
* `SentenceGenerator` (core) takes the course's verb collocations (705 natural verb + complement frames such as "Musik hören", "früh aufstehen") and rebuilds them with grammar only: person, tense (Präsens, Perfekt, Präteritum, Futur), modal verbs, questions, imperative, würde, kein-negation, time-first inversion, weil/dass/ob clauses. `VerbForms` conjugates from the vocabulary data (3rd person, Präteritum, Partizip II, auxiliary, separable prefix) plus a small table of irregular paradigms; unit-tested.
* Words come from lessons the learner has reached; about one sentence in four may bring one word from the next two lessons (🆕, with gloss). Answering it correctly adds the word to the word reviews.
* Generated ids encode every choice (`gen:PERF:<verbId>:<collocation>:<person>:<modal>`): items are rebuilt from the id for the error book and reviews, and count for their pattern's mastery. A learner can block an odd sentence (🚩).
* Used by: pattern detail («جمله‌های تازه»), the daily pattern session (`DailyPatternPlan`: shaky → least mastered → taught-but-new → a few mastered for upkeep), and PATTERN review cards (a new sentence each review instead of the same example).

## ÖSD mock exams (ZA1 / ZA2)
* `assets/content/osd_mock.json` is built and validated by `content/osd/build_osd.py` (totals per module, score-table lengths, answers among the options). Texts are original; the format follows the public ÖSD model sets — see `docs/OSD_Exams.md`.
* `de.trainer.core.osd` (core): `OsdScoring.score` applies the official point tables per task type (match, mc, true/false, fill, form, multiselect with the over-marking penalty, grid 2/1/0 per row); `evaluate` gives each module's total, failed minimums (Lesen, Hören, the ZA1 e-mail) and grade band. `examinerPrompt` / `parseExaminer` let the AI score writing and speaking per rubric line (JSON, clamped); unit-tested in `OsdExamTest`.
* UI (`OsdScreens.kt`): exam list with a readiness bar (share of mastered patterns up to the exam's term), each subtest with its official timer (auto hand-in at 0), listening limited to 1 or 2 plays with the script shown only after hand-in, writing/speaking with word count, LanguageTool, AI examiner or self-assessment, model answer. Results are kept in their own DataStore (`osd_results`), with history.

## Listening and speaking realism
* Exam listening (`OsdScreens.ListeningPlayer`): natural speed by default (`SpeechController.speakSequence(rate = 1.0)`, ignoring the learner's slower setting), 4 s pauses between texts like the recording, play limit 1 or 2; a switch returns to the personal speed for practice.
* Pronunciation (`core/check/PronunciationCheck`): the expected sentence is aligned (LCS) with the recogniser's top hypothesis; each word is CLEAR, UNCLEAR (only in a lower-ranked hypothesis) or MISSED, letters compared exactly (schon ≠ schön). Shown under every spoken drill answer (`Drill.PronunciationLine`), tap a word to hear it slowly. It is a recognition proxy, not phoneme scoring; the answer check itself still accepts any hypothesis.

## Standards alignment (content 1.0.5)
* `content/wortliste/*.psv` → `WL-…` vocabulary entries: the words of the official A1/A2 word lists the course lacked, placed in thematically fitting lessons (so they get the lesson's word step, vocab drill and reviews).
* `Lesson.canDo` (`content/cando/cando_a1a2.psv`): two CEFR can-do statements per A1–A2 lesson with skill and GER scale; shown in the lesson intro and as a per-term checklist (ticked by passed lessons).
* Report: `docs/Standards_Coverage.md`.

## App icon
Adaptive icon (`res/mipmap-anydpi-v26/ic_launcher.xml`): gradient background, foreground = speech bubble holding a sentence pattern (chips in black/red/gold, one empty slot `___` = the substitution drill) with a red-white-red badge (Austria / ÖSD), monochrome layer for themed icons (Android 13+). All vectors, foreground inside the 66 dp safe zone. Preview: `docs/app_icon.png`.

## Why substitution drills are rewritten at runtime
The content often stores the cue already inflected (`[dem Lehrer]`), so the drill required no decision. `PracticeBuilder.baseFormCue` turns it back into a base form using the course vocabulary (`(der Lehrer)`, `(arbeiten)`, `(warm)`, `d- + Stuhl`), forcing article, case and conjugation choices. Items with no decision left become oral drills. Current content: 694 of 1197 substitution items require a decision; content 1.0.5 corrected or removed 41 sentences that were grammatical but meaningless.

## AI slot (for higher terms)
* `LlmProvider` is vendor-neutral; prompts live in `RolePrompts` with the course, not with the vendor.
* `ClaudeProvider` uses the official Anthropic Java SDK, model `claude-opus-5-5`, server-side refusal fallback. It is active only when Settings → AI = Claude and a key is saved (DataStore, app-private).
* Planned uses: free conversation partner (done: `PartnerChat`, in the dialogue step), examiner for writing/speaking rubrics (done for the ÖSD mock exams: `OsdScoring.examinerPrompt`), tutor “why?” questions, generation of fresh sentences for patterns whose drills are exhausted.

## Content pipeline
`content/fix_10x.py` scripts are idempotent transformations with a changelog entry in `content.changelog`. `CourseContentTest` guards integrity: every item accepts its own answer, cue coverage, anchors.
