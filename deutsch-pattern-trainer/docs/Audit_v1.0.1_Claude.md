# ممیزی مستقل محتوای دورهٔ آلمانی — از دید «تغذیهٔ اپ اندروید»

تاریخ: ۲۰۲۶-۱۲-۰۵ · ورودی: `german_course.content.v1.json` (schema 1.0.0) · خروجی: `german_course.content.v1.0.1.json`

گزارش ممیزی قبلی (`German_Course_Audit_Report.md`) محتوا را برای خواندن در HTML سنجیده بود. این ممیزی محتوا را برای **تصحیح خودکار در اپ** می‌سنجد: آیا اپ می‌تواند جواب زبان‌آموز را منصفانه قضاوت کند و یک ساختار را با واژه‌های متنوع تمرین بدهد؟

## خلاصه
| # | یافته | شدت | شمار | وضعیت |
|---|---|---|---|---|
| 1 | تمرین جایگزینی بی‌اثر است: شکل صرف‌شده داخل کروشه آمده و جواب = کپی پرامپت | **بحرانی برای روش** | ۱۲۵۸ از ۱۳۴۳ (۹۴٪) | باید تصمیم گرفته شود (بخش ۲) |
| 2 | پرامپت مبهم با یک جواب یکتا: نشانه فقط یک برچسب فارسی است (`[+ جملهٔ دوم]`) اما فقط یک جملهٔ مشخص پذیرفته می‌شود | **بحرانی برای تصحیح خودکار** | ۱۴۱۲ از ۲۴۷۰ آیتم گسترش/تبدیل (۵۷٪) | باید تصمیم گرفته شود |
| 3 | پاسخ جایگزین تقریباً وجود ندارد | زیاد | فقط ۳ آیتم `authored` | با موتور تصحیح در اپ جبران می‌شود |
| 4 | ۵۲ پرامپت جایگزینی خراب (یک نشانهٔ ترکیبی در همهٔ جای‌خالی‌ها تکرار شده بود: `[Lesen – laut] Sie das Wort [Lesen – laut].`) | متوسط | ۵۲ | **اصلاح شد** |
| 5 | ۶ اسلات الگو خالی بود (پرکننده‌ها در فیلد `name` ذخیره شده بودند) | متوسط | ۶ (A1.2-L03-P3، A1.2-L13-P2، A1.2-L17-P1) | **اصلاح شد** |
| 6 | پرکننده‌های اسلات کم‌اند | متوسط | میانگین ۳٫۶ پرکننده؛ ۱۹ اسلات تک‌پرکننده | موتور تولید جمله در اپ (بخش ۳) |
| 7 | فعل‌ها جدول صرف کامل ندارند (فقط `present3sg`، `preterite`، `participleII`) | متوسط | ۵۶۰ فعل | برای فعل‌های بی‌قاعده و Modal باید `presentForms` اضافه شود |
| 8 | قاعدهٔ «فقط واژه‌های قبلاً آموخته‌شده» در مثال‌ها همیشه رعایت نشده | کم | ۲۶۹ مورد (۱۷۲ در A1.1؛ مثلاً `Guten Tag` در L01 درحالی‌که واژه‌اش در L02 است) | اپ برای تولید جمله فقط واژه‌های آموخته‌شده را برمی‌دارد؛ اصلاح محتوا اختیاری است |
| 9 | طبیعی‌بودن (نمونهٔ تصادفی ۴۵ جمله که دستی خوانده شد) | کم | ۳ مورد | پیشنهاد اصلاح (بخش ۴) |

## ۱. اصلاح‌های اعمال‌شده (نسخهٔ 1.0.1)
- ۵۲ پرامپت: `prompt` = `frame` + نشانه. مثال: `___ Sie das Wort ___.  [Lesen – laut]`.
- ۶ اسلات: پرکننده‌ها به `fillers[]` منتقل شدند و اسلات‌ها نام گرفتند (`Zeitangabe (jed-)`، `Adjektiv`، `Ort`، …).
- `schemaVersion` = `1.0.1` و `content.changelog` اضافه شد. خروجی با Schema اعتبارسنجی شد: ۰ خطا.
- محتوای آموزشی (جمله، ترجمه، پاسخ) تغییر نکرد.

## ۲. دو تصمیم پیش از ساخت
**الف) تمرین جایگزینی (۹۴٪ بی‌اثر).** نمونه: پرامپت `Ich helfe [dem Besucher].` و پاسخ `Ich helfe dem Besucher.` در این تمرین فکری لازم نیست.
پیشنهاد: اپ نشانه را از **شکل پایه** می‌سازد (`der Besucher`) و زبان‌آموز باید خودش صرف کند (`dem Besucher`). نشانهٔ پایه از جدول واژگان به‌دست می‌آید (آرتیکل، جمع، n-Deklination). داده‌های فعلی برای این کار کافی است.

**ب) ۱۴۱۲ آیتم مبهم.** نمونه: `Lesen Sie das Wort. [مفعول عوض می‌شود]` ← فقط `Lesen Sie den Satz bitte noch einmal langsam.` پذیرفته می‌شود. نتیجه: جواب درست زبان‌آموز غلط حساب می‌شود و انگیزه از بین می‌رود.
سه راه:
1. بازنویسی نشانه‌ها با واژهٔ مشخص (`[+ den Satz]`): دقیق‌ترین راه، ولی کار محتوایی دارد.
2. حالت «مدل ← بازسازی» در اپ: جملهٔ هدف شنیده می‌شود و بعد زبان‌آموز آن را از حفظ بازمی‌سازد.
3. تصحیح با مدل زبانی (آنلاین): هر جملهٔ دستوری و مطابق الگو پذیرفته می‌شود.
پیشنهاد من: ۲ برای همه (آفلاین) + ۳ به‌صورت اختیاری. راه ۱ را تدریجی برای ترم‌های بعد در استاندارد محتوا بگذارید.

## ۳. پرکننده‌های کم ← موتور تولید جمله
روش «یک ساختار، ده‌ها واژه» به ده‌ها جملهٔ تازه برای هر الگو نیاز دارد، نه ۳ تا ۴ جمله. جدول واژگان برای اسم‌ها آرتیکل، جنس، جمع و Genitiv دارد و برای فعل‌ها `government` (+Akk/+Dat) و فعل کمکی. پس اپ می‌تواند اسلات‌ها را با واژه‌های **آموخته‌شده** پر کند و صرف را خودش انجام دهد. کمبود داده: جدول صرف Präsens برای فعل‌های بی‌قاعده و Modal (بند ۷) و برچسب معنایی برای جلوگیری از جملهٔ بی‌معنی مثل `Ich esse den Tisch` (پیشنهاد: فیلد اختیاری `semanticTags` روی اسم‌ها، مثل `food`، `person`، `place`).

## ۴. جمله‌های پیشنهادی برای اصلاح (نمونهٔ دستی)
| درس | فعلی | پیشنهاد | علت |
|---|---|---|---|
| A1.2-L16 | `Das Auto passt ihr.` | `Die Jacke passt ihr.` | `passen` برای اندازهٔ لباس طبیعی است؛ برای ماشین مبهم است |
| A2.1-L12 | `Und gute Gesundheit!` | `Und bleib gesund!` | آلمانی‌زبان‌ها در پایان گفت‌وگو `gute Gesundheit` نمی‌گویند |
| A1.2-L18 | `Ich trinke lieber Kaffee.` ← «قهوه را بیشتر دوست دارم» | «ترجیح می‌دهم قهوه بنوشم» | `lieber` در این جمله معنای ترجیح دارد |
نمونهٔ ۴۵ جمله‌ای فقط خطای پراکنده را نشان می‌دهد. بازبینی انسانی همهٔ جمله‌ها (بخش ۸ گزارش قبلی) هنوز لازم است.

## ۵. آنچه سالم است
- ساختار JSON، شناسه‌های پایدار، `topicIds`، `commonErrors` (۵۸۳)، معیار تسلط ۸۰٪ و مرور فاصله‌دار، همه برای اپ مناسب‌اند.
- اسم‌ها کامل‌اند (۸۶۰/۸۶۰ آرتیکل، جمع و Genitiv دارند). واژهٔ تکراری وجود ندارد.
- آیتم‌های انتخابی و درک مطلب (`keywords`) را می‌شود همین حالا خودکار تصحیح کرد.

## ۶. محدودیت‌ها
- فقط ۸۰ از ۲۰۰ درس نوشته شده است (A1.1 تا A2.2).
- هیچ فایل صوتی وجود ندارد و همهٔ صداها از TTS می‌آیند.
- محتوا را مدرس بومی بازبینی نکرده است.

---

## v1.0.2: fixes applied (content/fix_102.py)

* **10 distractor blocks** (wrong options stored as correct sentences: "Du sollen jeden Tag üben.", "Das Lernziel dem Kurses …", "Ich warte darüber.") → each turned into one single-choice item (`*-ctlx-*`) with Persian feedback.
* **3 ungrammatical items removed** (der Kinderzimmer, blieb in das Schloss, den Zug lange gewartet); "Hast du Prüfung?" → "Hast du eine Prüfung?"; 3 parenthesised answers in A1.1-L06-sub-4 fixed.
* **23 substitution blocks quarantined** (`lesson.quarantine.substitution`, hidden by the app, kept for rewriting): 20 semantically nonsensical, 3 duplicates.
* **LanguageTool scan** of every German string (1,387 hits; 1,250 are style rules such as repeated sentence openings in drills, ignored). After manual triage, fixed: comma after "Mit freundlichen Grüßen" (10×), kaputtgegangen/kaputtgeht, vorübergehen, herhat, "wenigeren", "(preview)", Doppel-L. False positives kept (e.g. "Ich schenke ihn ihr" is correct). Raw findings: `docs/languagetool_findings_v1.0.1.json`.
* **Still open:** review by a native German teacher (`humanReviewStatus` = NOT_REVIEWED); the 23 quarantined blocks need rewriting; terms B1–C1 are not written yet.
