# دورهٔ گفتاری (Sprechkurs)

هدف: الگوهای جملهٔ آلمانی آن‌قدر شنیده و گفته شوند که **بی‌فکر** از دهان بیرون بیایند؛ گرامر و واژه بدون درس گرامر جذب می‌شوند.
اولویت با **گوش دادن و حرف زدن** است؛ خواندن و نوشتن بعداً در بلوک‌های جدا اضافه می‌شوند.

## یک درس (حدود ۳۰ دقیقه، در سه بخش قابل توقف)
| بخش | مرحله | چه می‌کنی |
|---|---|---|
| ۱. بشنو و بفهم | واژه‌های تازه (۱۲ تا ۲۲) | هر واژه و یک جمله از همان درس پخش می‌شود؛ بلند تکرار می‌کنی |
| | داستان | ۱) فقط گوش دادن بدون متن ۲) با متن (ترجمه اختیاری) ۳) سؤال‌های بله/نه شنیداری با جملهٔ جواب |
| ۲. تکرار کن، الگو بساز | سایه‌خوانی | جمله از آخر ساخته می‌شود (backward build-up)؛ در مکث «حالا تو» تکرار می‌کنی |
| | سه دریل الگو | نشانه ← نوار زمان (۵ ثانیه) ← پاسخ صوتی ← خودارزیابی ✔ روان / 〰 با مکث / ✘ نشد |
| ۳. خودت حرف بزن | پرسش و پاسخ | سؤال شنیداری، جواب کامل؛ سؤال‌های شخصی با پاسخ نمونه |
| | ترجمهٔ سریع | جملهٔ فارسی ← بی‌درنگ آلمانی |

* «💡 چرا؟» (توضیح کوتاه دستوری) **بعد** از دریل‌ها می‌آید و اختیاری است.
* کارت «✘ نشد» سه کارت بعد برمی‌گردد. میکروفون اختیاری است (جملهٔ شنیده‌شده کنار پاسخ نمایش داده می‌شود).
* **🎧 بدون دست**: پاسخ دو بار با مکث پخش می‌شود و کارت بعد خودکار می‌آید (پیاده‌روی، رانندگی).
* **مرور گفتاری روزانه** (حداکثر ۲۰ کارت): واژه‌های هر درس از فردا؛ پرسش‌ها و ترجمه‌ها با ارزیابی خودت؛ از دریل‌ها فقط کارت‌های «با مکث/نشد». زمان‌بندی FSRS.
* صدای هر گوینده بر اساس جنسیتش انتخاب می‌شود (اگر یک صدای مرد و یک صدای زن نصب شده باشد).

## فایل درس
هر درس یک فایل متنی در `app/src/main/assets/sprechkurs/` است (مثلاً `A1-01.txt`)؛ قالب کامل در توضیح `SpeakParser`:
```
#lesson A1-01
#title Neu in Wien | تازه‌وارد در وین
#pattern Ich heiße … ‖ Ich komme aus …
#why جملهٔ فارسی ‖ German example.
#words
heißen | نام داشتن | heiße heißt
#story Der erste Tag | روز اول
#cast Carmen f ‖ Reza m
Carmen: Hallo! Bist du neu hier? | سلام! تو اینجا تازه‌واردی؟
? Kommt Carmen aus dem Iran? | nein | آیا کارمن اهل ایران است؟ | Nein, sie kommt aus Spanien.
#shadow
Ich komme / aus dem Iran. | من اهل ایرانم.
#drill عنوان | دستور فارسی
= [er] Ich heiße Reza. > Er heißt Reza. | اسم او رضاست.
#qa
* Wie heißen Sie? | اسم شما چیست؟ > Ich heiße Reza Ahmadi. | اسم من رضا احمدی است.
#translate
اسم من رضاست. > Ich heiße Reza. || Mein Name ist Reza.
```

## دروازهٔ کیفیت (`SpeakCourseTest`)
* مقدار کافی برای ۳۰ دقیقه: واژه ۱۲–۲۲، داستان ≥۱۰ خط و ≥۵ سؤال، سایه‌خوانی ≥۶، سه دریل با ≥۳۰ کارت، پرسش ≥۸، ترجمه ≥۱۲.
* هیچ فارسی در فیلد آلمانی و هیچ آلمانی در جملهٔ فارسیِ «چرا؟» و دستور دریل.
* **هر واژهٔ آلمانی شناخته‌شده است**: از فهرست پایه (`_basis.txt`: ضمیر، حرف اضافه، عدد، روزها، اسم‌ها) یا واژهٔ تازهٔ همین درس یا درس‌های قبل (پایانه‌های صرفی شناخته می‌شوند؛ شکل‌های بی‌قاعده کنار واژه نوشته می‌شوند).
* هر واژهٔ تازه در درس به کار رفته است؛ هر جمله علامت پایانی دارد؛ پاسخ دریل فقط تکرار نشانه نیست.

## درس‌های A1 (بازفعال‌سازی)
1. Neu in Wien — معرفی خود: heißen / kommen aus / wohnen in / arbeiten als / sprechen
2. Meine Familie — mein/meine، einen/eine/ein، kein، سؤال با haben/sein
3. Im Kaffeehaus — سفارش مؤدبانه، nehmen/essen، قیمت‌ها، zahlen
4. Kannst du mir helfen? — können/müssen/wollen + فعل در آخر، leider/natürlich
5. Mein Tag — فعل‌های جداشدنی، زمان در ابتدای جمله، ساعت (halb, Viertel)
6. Auf dem Markt — brauchen + einen/eine/ein، مقدارها (Kilo, Gramm, Flasche)، Was kostet/kosten …?، kein/keinen/keine؛ واژه‌های اتریشی (Paradeiser, Erdäpfel)
7. Wie komme ich zum Bahnhof? — neben/gegenüber/hinter + dem/der، zum/zur، راهنمایی با Sie، umsteigen/aussteigen (خط‌های واقعی مترو وین)
8. Meine Wohnung — es gibt + Akkusativ، صفت بعد از sein، متضادها، gefallen + mir/dir/ihm/ihr، طبقه با عدد ترتیبی
9. Was hast du am Wochenende gemacht? — گذشته با haben: ge…t، ge…en، فعل‌های جداشدنی (eingekauft)، بدون ge (telefoniert, besucht)، نفی با nicht/kein
10. Ein Ausflug nach Salzburg — گذشته با sein (gefahren, gegangen, aufgestanden, geblieben)، haben یا sein؟، Wie war …? Es war …، هوا
11. Beim Arzt — Mir tut der Kopf weh، Ich habe Fieber und Husten، Seit wann …? Seit gestern، توصیه با sollen، Gute Besserung (Ordination و E-Card)
12. Hast du am Freitag Zeit? — قرار گذاشتن، تاریخ با عدد ترتیبی (am zwölften Mai)، Passt dir das?، Geht es auch später?، Jänner در اتریش
13. Kleidung kaufen — Ich suche …، Welche Größe?، anprobieren، zu lang / zu eng، steht dir gut، Ich nehme ihn / sie / es
14. Was isst du gern? — gern / lieber / am liebsten، mögen + kein، وعده‌های غذا، Mahlzeit!
15. Im Gasthaus — رزرو میز، Was empfehlen Sie?، Als Vorspeise nehme ich …، schmecken + Dativ، Zahlen, bitte! Stimmt so (انعام)
16. Was machst du in deiner Freizeit? — gern، چند بار (zweimal in der Woche, jeden Tag, selten, nie)، Hast du Lust auf …?، Gehen wir … tanzen?، sich interessieren für، Das macht Spaß / Das finde ich langweilig
17. Ich lade dich ein! — einladen (جداشدنی)، für/ohne + Akkusativ، zu meiner Party / zum Essen، Soll ich etwas mitbringen?، Alles Gute zum Geburtstag، Gratuliere!
18. Im Büro — Darf ich …?، man darf / man darf nicht، امری با du (Hilf mir! Gib mir … Schick mir … Komm mit!)
19. Am Telefon — معرفی پشت تلفن، Kann ich mit … sprechen?، Ich verbinde Sie، Kann ich etwas ausrichten?، Er soll mich zurückrufen، هجی کردن و گفتن شماره، Tut mir leid, ich habe Sie nicht verstanden
20. Jahreszeiten und Wetter — Es regnet / schneit / ist windig، Es hat 25 Grad (اتریشی)، im Winter / im Juli، Am Wochenende soll es schneien، an den See / ans Meer
21. Mit dem Zug nach Graz — Zweimal nach Graz, hin und zurück، Wann fährt …?، Von welchem Gleis fährt der Zug ab?، umsteigen، Verspätung، Wie lange dauert die Reise?
22. Im Hotel — Ein Doppelzimmer für zwei Nächte، Ist das Frühstück inklusive?، Von wann bis wann …?، فرم پر کردن و امضا، Die Dusche funktioniert nicht / Die Heizung ist kaputt
23. Wo ist mein Schlüssel? — in/auf/unter/neben/hinter/vor/über/zwischen + Dativ، liegen / stehen / hängen، ضمیر er/sie/es به جای اسم
24. Am Magistrat — Meldezettel و ثبت نشانی ظرف سه روز، Familienname/Vorname، Ich bin am … in … geboren، نشانی وینی (Stiege, Tür, Postleitzahl)، Wartenummer و Ich bin dran
25. Bank und Post — Konto eröffnen، Geld abheben/einzahlen/überweisen، Bankomat و Bankomatkarte، Packerl/Paket nach … / in die Türkei schicken، bar oder mit Bankomatkarte، wiegen

## برنامهٔ ادامهٔ A1 (پیش‌نویس)
26. Im Supermarkt — Wo finde ich …?، تخفیف و مقایسهٔ ساده
27. Mit wem? — mit + Dativ (mit meiner Schwester, mit dem Bus)
28. Mein Leben — Ich bin in … geboren، seit، گذشته برای زندگی‌نامه
29. Bitten und Fragen — آمادگی بخش گفتاری ÖSD A1 (کارت واژه، درخواست مؤدبانه)
30. Wiederholung A1 — مرور همهٔ الگوها در گفت‌وگوهای تازه

بعد از هر پنج درس یک بلوک «خواندن و نوشتن» (متن کوتاه، فرم، پیام کوتاه در قالب ÖSD) و سپس A2.
