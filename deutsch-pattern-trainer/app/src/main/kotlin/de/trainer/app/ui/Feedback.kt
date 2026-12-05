package de.trainer.app.ui

import de.trainer.core.check.ErrorKind
import de.trainer.core.check.Issue

/** Persian explanation of a checker finding — short, concrete, with the words involved. */
fun Issue.explainFa(): String = when (kind) {
    ErrorKind.ARTICLE_OR_CASE -> "آرتیکل/حالت: به‌جای «$given» باید «$expected» بیاید. حالت (Nominativ/Akkusativ/Dativ) یا جنس اسم را دوباره ببینید."
    ErrorKind.ENDING -> "پایانهٔ کلمه: «$given» ← «$expected» (صرف فعل یا پسوند صفت/اسم)."
    ErrorKind.STEM_VOWEL -> "اومْلاوت / تغییر مصوت: «$given» ← «$expected»."
    ErrorKind.WORD_ORDER -> if (expected == given && expected != null) "جای کلمهٔ «$expected» درست نیست (ترتیب کلمات / جایگاه فعل)."
        else "همهٔ کلمه‌ها درست‌اند ولی ترتیبشان نه. جایگاه فعل را بررسی کنید (جایگاه ۲ در جملهٔ اصلی، آخر در جملهٔ فرعی)."
    ErrorKind.MISSING_WORD -> "کلمهٔ «$expected» جا افتاده است."
    ErrorKind.EXTRA_WORD -> "کلمهٔ «$given» اضافه است."
    ErrorKind.WRONG_WORD -> "«$given» به‌جای «$expected» آمده است."
    ErrorKind.SPELLING -> "غلط املایی کوچک: «$given» ← «$expected» (پذیرفته شد)."
    ErrorKind.CAPITALIZATION -> "اسم‌ها در آلمانی با حرف بزرگ شروع می‌شوند: «$expected» (پذیرفته شد)."
    ErrorKind.WRONG_CHOICE -> "گزینهٔ درست: «$expected»."
    ErrorKind.MISSING_KEYWORD -> "در پاسخ باید «$expected» بیاید."
}

fun ErrorKind.labelFa(): String = when (this) {
    ErrorKind.ARTICLE_OR_CASE -> "آرتیکل و حالت"
    ErrorKind.ENDING -> "پایانهٔ صرفی"
    ErrorKind.STEM_VOWEL -> "اومْلاوت"
    ErrorKind.WORD_ORDER -> "ترتیب کلمات"
    ErrorKind.MISSING_WORD -> "کلمهٔ جاافتاده"
    ErrorKind.EXTRA_WORD -> "کلمهٔ اضافه"
    ErrorKind.WRONG_WORD -> "کلمهٔ نادرست"
    ErrorKind.SPELLING -> "املا"
    ErrorKind.CAPITALIZATION -> "حرف بزرگ"
    ErrorKind.WRONG_CHOICE -> "انتخاب نادرست"
    ErrorKind.MISSING_KEYWORD -> "پاسخ ناقص"
}
