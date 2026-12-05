# استاندارد محتوای دورهٔ آلمانی (Schema 1.0.0)

فایل‌ها: `german_course.content.v1.json` (محتوا، ≈ ۹٫۵ MB) · `german_course.schema.v1.json` (JSON Schema draft 2020‑12).
مستقل از HTML است و برای خواندن مستقیم در اپ Kotlin (مثلاً `kotlinx.serialization`) طراحی شده. اعتبارسنجی: `python3 validate_content.py` (Schema + ارجاع‌ها + پاسخ‌ها؛ ۸۹۳۶ آیتم، ۲۴۰۰ واژه، ۲۰۰ درس: ۰ خطا).

## ساختار سطح بالا
| کلید | محتوا |
|---|---|
| `schemaVersion` | نسخهٔ استاندارد (`1.x.y`) |
| `content` | `id`، `version` (تاریخ ساخت)، `humanReviewStatus` (فعلاً `NOT_REVIEWED_BY_NATIVE_TEACHER`) |
| `matching` | سیاست مقایسهٔ پاسخ: بدون حساسیت به حروف بزرگ/کوچک، نادیده‌گرفتن نقطهٔ پایانی، فاصله‌های اضافه، معادل‌های ae/oe/ue/ss |
| `terms[]` | `id` (A1.1…C1.2)، `cefr`، `status` (`written`/`planned`)، `lessonIds`، `examId` |
| `grammarTopics[]` | `id` (مثل `KS04`)، `prerequisites`، `introducedIn`، `deepenedIn`، (اختیاری) `cefrAssessment` |
| `lessons[]` | هر درس: `status` = `written` یا `planned` (درس‌های B1–C1 فقط عنوان/مباحث؛ هیچ محتوای ساختگی) |
| `vocabulary[]` | ۲۴۰۰ واژه با `id` پایدار (`A2.1-0002`)، `lemma`، `pos`، `definitionDe`، `glossFa`، `example`، شکل‌های صرفی |
| `exams{}` | آزمون پایان ترم (۴ ترم کامل) با آیتم‌ها و rubric |
| `reviewSystem` | مرحله‌های مرور فاصله‌دار: روز ۱، ۳، ۶، ۱۳، ۲۹ پس از درس (R1–R5) |
| `assets[]` | دارایی‌های صوتی و تصویری: `id`، `kind`، `lessonId`، `educationalPurpose`، `status` |

## درس نوشته‌شده (`status: "written"`)
`id` (`A2.2-L05`) · `termId` · `number` · `globalIndex` · `title{de,fa}` · `theme` · `cefr` ·
`prerequisites{topicIds, lessonIds, previousLessonId}` · `grammar{introduces, deepens, noNewTopicReason}` ·
`goalsFa` · `preknowledge` · `discovery` · `explanations[]` (بلوک‌های `paragraph`/`note`/`table`) ·
**`patterns[]`**: `id` (`A2.2-L05-P1`)، `mode` (`introduced`/`review`)، `formula`، `usageFa`، `rolesFa`، **`slots[]`** (`name` + `fillers[]` = اجزای قابل جایگزینی)، **`constraintsFa`** (محدودیت‌ها)، `variations`، `examples[]`، `transformations[]` ·
`vocabulary{newIds, count, cumulativeRule, chunks}` — واژگان مجاز درس = همهٔ واژه‌هایی که `lesson.globalIndex ≤ این درس` (+ واژه‌های دستوری) ·
`exercises{substitution, expansion, transformation, controlled, production}` ·
`dialogues[]` · `reading` · `listening` · `speaking[]` · `writing[]` ·
`mastery{passCriterionFa, minPercentOverall, sections[]}` · `commonErrors[]` (`wrong`، `right`، `feedbackFa`) ·
`coverage[]` (مبحث ← شمارهٔ بخش توضیح) · `review{scheduleRef, patternIds, vocabIds}` · `assetIds`.

## آیتم تمرین و پاسخ‌های قابل قبول
```json
{ "id": "A2.2-L05-trf-1-1", "type": "transformation", "prompt": "Du musst mehr schlafen. (solltest)",
  "answer": { "primary": "Du solltest mehr schlafen.",
              "alternatives": [], "alternativesOrigin": "none",        // authored | derived | none
              "keywords": [],                                            // درک مطلب: همهٔ کلیدواژه‌ها باید بیایند
              "tokens": ["du","solltest","mehr","schlafen"] },           // همان کلمات با ترتیب دیگر ⇒ بازخورد ترتیب، نه پذیرش خودکار
  "topicIds": ["MD06"], "feedbackFa": "نصیحت: sollte." }
```
- `type`: `single-choice` · `short-answer` · `transformation` · `sentence-build` · `substitution` · `comprehension` · `open`.
- چندپاسخه (`multiCorrect: true`): همهٔ گزینه‌های درست در `primary` + `alternatives`.
- **تولید آزاد** (`exercises.production[]`): `validation.mode = "rubric"` با `checkCriteriaFa` و `minSentences`؛ `modelAnswers` فقط نمونه‌اند، نه پاسخ یکتا.
- وضعیت فعلی جایگزین‌ها: از ۸۶۵۶ آیتم درسی ۳ آیتم `authored`، ۳۳۲ آیتم `derived` (قاعده: مخفف حروف اضافه مثل `zum ↔ zu dem`)، ۵۹۲ آیتم درک مطلب با `keywords`. **جایگزین‌های طبیعی بیشتر را مدرس باید بنویسد**؛ تا آن زمان اپ باید جملات تولیدی را با الگو/slot و rubric بسنجد.

## IDها (پایدار؛ هرگز دوباره استفاده نمی‌شوند)
ترم `A2.2` · درس `A2.2-L05` · الگو `A2.2-L05-P1` · تمرین `A2.2-L05-trf-1-1` · واژه `A2.2-0033` (شمارهٔ ثابت از `data/vocab_ids_*.txt`) · مبحث `MD06` · آزمون `EXAM-A2.2` · دارایی `VIS-A2.2-L05-tense-formation` / `AUD-A2.2-L05-read`.

## تکامل برای B1، B2، C1
- افزودن ترم: ترم‌ها و ۲۰ درس هر ترم از قبل در `terms[]`/`lessons[]` با `status: planned` هستند؛ با نوشتن درس، فقط `status` به `written` تغییر می‌کند و فیلدهای محتوایی اضافه می‌شود (بدون تغییر ساختار).
- تغییرهای نسخهٔ جزئی (1.x) فقط فیلد **اختیاری** اضافه می‌کنند (`additionalProperties` باز است)؛ اپ باید فیلد ناشناخته را نادیده بگیرد. تغییر شکننده → `schemaVersion` 2.0.0 و نام فایل `…v2.json`.
- `humanReviewStatus` و `cefrAssessment.confirmedBy` را فقط پس از بررسی انسانی واقعی عوض کنید.

## محدودیت‌های شناخته‌شده
۱۲۰ درس B1–C1 بدون محتوا · هیچ فایل صوتی/تصویری تولید نشده (`assets[].status` = `tts-fallback`/`planned`) · پاسخ‌های جایگزین ناقص · محتوا بررسی انسانی نشده است (گزارش ممیزی، بخش ۸).
