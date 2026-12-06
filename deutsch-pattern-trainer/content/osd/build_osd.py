#!/usr/bin/env python3
"""Builds app/src/main/assets/content/osd_mock.json: mock exams in the format of ÖSD Zertifikat A1 / A2.

Format facts (subtests, minutes, points, score tables, pass marks) come from the public ÖSD documents:
  ZA1: https://www.osd.at/wp-content/uploads/2024/09/ZA1-Modellsatzbroschure_WEB.pdf
       https://www.osd.at/wp-content/uploads/2024/02/ZA1_Folder.pdf
  ZA2: https://osd.at/wp-content/uploads/2023/07/ZA2-Modellsatz.pdf
       https://www.osd.at/wp-content/uploads/2024/02/ZA2_Folder.pdf
All texts below are original (written for this app, not copied from ÖSD material). Pictures of the real
exam are replaced by one-line picture descriptions. Values the public documents do not state carry
"approximate": true (rubrics, the split of the oral points, the ZA2 module pass marks).

usage: python3 -I content/osd/build_osd.py <out.json>
"""
import json
import os
import sys

ABC = "ABCDEFGHIJK"

# official tables, index = number of correct answers
T5_10 = [0, 2, 4, 6, 8, 10]
T6_10 = [0, 0, 2, 4, 6, 8, 10]
T10_5 = [0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5]
T5_15 = [0, 3, 6, 9, 12, 15]
T4_10 = [0, 1, 4, 7, 10]


def letters(opts):
    return [f"{ABC[i]}: {o}" for i, o in enumerate(opts)]


def items(prefix, prompts, answers, options=None):
    return [{"id": f"{prefix}-{n}", "prompt": p, **({"options": options[n - 1]} if options else {}),
             "answer": a if isinstance(a, list) else [a]}
            for n, (p, a) in enumerate(zip(prompts, answers), 1)]


EMAIL_A1 = [
    {"name": "Aufgabe", "nameFa": "انجام تکلیف", "max": 4, "descriptionFa": "به هر سه پرسش راهنما پاسخ داده شده؟ (هر پرسشِ بی‌پاسخ = از دست دادن امتیاز)"},
    {"name": "Kommunikation", "nameFa": "ساختار ارتباطی", "max": 3, "descriptionFa": "خطاب، جمله‌های مرتبط، خداحافظی و نام در پایان"},
    {"name": "Sprache", "nameFa": "درستی زبانی", "max": 3, "descriptionFa": "خطاها فهم را مختل نمی‌کنند؛ جای فعل و صرف فعل درست است"},
]
EMAIL_A2 = [
    {"name": "Aufgabe", "nameFa": "انجام تکلیف", "max": 6, "descriptionFa": "به همهٔ پرسش‌های ایمیل پاسخ داده شده، حدود ۵۰ کلمه"},
    {"name": "Kommunikation", "nameFa": "ساختار و انسجام", "max": 4, "descriptionFa": "خطاب و سلام پایانی، جمله‌ها با und/aber/denn/weil/dann به هم وصل شده‌اند"},
    {"name": "Wortschatz", "nameFa": "واژگان", "max": 2, "descriptionFa": "واژه‌ها مناسب و متنوع‌اند"},
    {"name": "Grammatik", "nameFa": "دستور و املا", "max": 3, "descriptionFa": "جای فعل، حالت‌ها، حرف بزرگ اسم‌ها"},
]
SPEAK = [
    {"name": "Aufgabe", "nameFa": "انجام تکلیف", "max": 3, "descriptionFa": "همهٔ نکته‌ها گفته شد، پاسخ‌ها مرتبط"},
    {"name": "Flüssigkeit", "nameFa": "روانی", "max": 2, "descriptionFa": "بدون مکث‌های طولانی؛ جمله‌های کامل"},
    {"name": "Sprache", "nameFa": "درستی و واژگان", "max": 3, "descriptionFa": "صرف فعل و جای فعل درست، واژه‌های مناسب"},
    {"name": "Aussprache", "nameFa": "تلفظ", "max": 1, "descriptionFa": "قابل فهم برای شنوندهٔ آلمانی‌زبان"},
]


def speak_rubric(points):
    """scale the speaking rubric to the task's points (keeps the proportions)"""
    total = sum(r["max"] for r in SPEAK)
    out, left = [], points
    for i, r in enumerate(SPEAK):
        m = left if i == len(SPEAK) - 1 else max(1, round(r["max"] * points / total))
        left -= m
        out.append({**r, "max": m})
    return out


# ---------------------------------------------------------------- ZA1 ----------------------------------------------------------------
ZA1 = {
    "id": "za1-mock-1", "level": "A1", "title": "ÖSD Zertifikat A1 — Probeprüfung 1", "afterTermId": "A1.2",
    "writtenMax": 75, "writtenPass": 38, "oralMax": 25, "oralPass": 12,
    "writtenGrades": [{"min": 66, "label": "sehr gut"}, {"min": 56, "label": "gut"}, {"min": 38, "label": "bestanden"}],
    "oralGrades": [{"min": 22, "label": "sehr gut"}, {"min": 19, "label": "gut"}, {"min": 12, "label": "bestanden"}],
    "subtests": [
        {"key": "lesen", "module": "written", "minutes": 25, "minPoints": 6,
         "noteFa": "۲۵ دقیقه، ۳۰ امتیاز. کمتر از ۶ امتیاز = کل بخش کتبی رد.",
         "tasks": [
             {"id": "za1-l1", "type": "match", "points": 10, "scoreTable": T5_10,
              "instructionDe": "Lesen Sie die Situationen 1–5 und die Anzeigen A–H. Welche Anzeige passt zu welcher Situation? Drei Anzeigen passen nicht.",
              "instructionFa": "برای هر موقعیت، آگهی مناسب را انتخاب کنید. سه آگهی اضافه‌اند.",
              "options": letters([
                  "Fahrradladen Huber: Reparatur in 24 Stunden. Mo–Fr 8–18 Uhr.",
                  "Deutschkurs am Abend: Dienstag und Donnerstag, 18:30–20:00 Uhr, Volkshochschule.",
                  "Zimmer frei! 1 Zimmer in einer WG, 15 m², 320 € warm, ab 1. März.",
                  "Babysitterin (20) sucht Arbeit am Wochenende. Tel. 0664 123 45 67.",
                  "Pizzeria Roma: Wir liefern auch nach Hause! Jeden Tag 11–23 Uhr.",
                  "Flohmarkt im Park: Samstag, 9–15 Uhr. Alte Bücher, Kleidung, Spielzeug.",
                  "Hallenbad Nord: Schwimmkurse für Kinder ab 5 Jahren. Anmeldung an der Kasse.",
                  "Zahnarzt Dr. Berger: Notdienst am Sonntag, 10–12 Uhr.",
              ]),
              "items": items("za1-l1", [
                  "Sie arbeiten am Tag und möchten am Abend Deutsch lernen.",
                  "Ihr Fahrrad ist kaputt. Sie brauchen es schnell wieder.",
                  "Sie haben am Sonntag starke Zahnschmerzen.",
                  "Sie möchten heute Abend nicht kochen und nicht aus dem Haus gehen.",
                  "Sie suchen billige Kinderbücher.",
              ], ["B", "A", "H", "E", "F"])},
             {"id": "za1-l2", "type": "truefalse", "points": 10, "scoreTable": T6_10,
              "instructionDe": "Lesen Sie die drei Texte. Sind die Aussagen richtig oder falsch?",
              "instructionFa": "سه متن را بخوانید. هر جمله درست است یا غلط؟ (بیش از یک علامت برای یک جمله = غلط)",
              "texts": [
                  {"label": "Text 1", "title": "Notiz an der Tür", "body": "Liebe Nachbarn, am Freitag feiere ich meinen Geburtstag. Die Party beginnt um 20 Uhr. Es wird vielleicht ein bisschen laut, aber um Mitternacht ist Schluss. Sie sind auch herzlich eingeladen! Wohnung 7, Sabine"},
                  {"label": "Text 2", "title": "SMS", "body": "Hallo Tom, ich stehe im Stau und komme 30 Minuten später. Kannst du bitte schon Brot und Milch kaufen? Das Geld gebe ich dir heute Abend. Danke! Lena"},
                  {"label": "Text 3", "title": "Information im Museum", "body": "Das Stadtmuseum ist von Dienstag bis Sonntag von 10 bis 17 Uhr geöffnet. Am Montag ist es geschlossen. Studenten bezahlen 4 Euro, Kinder unter 12 Jahren bezahlen nichts. Fotografieren ist nicht erlaubt."},
              ],
              "items": items("za1-l2", [
                  "Text 1: Sabine macht am Freitag eine Party.",
                  "Text 1: Die Nachbarn dürfen nicht kommen.",
                  "Text 2: Lena ist schon zu Hause.",
                  "Text 2: Tom soll einkaufen.",
                  "Text 3: Am Montag kann man das Museum nicht besuchen.",
                  "Text 3: Im Museum darf man Fotos machen.",
              ], ["richtig", "falsch", "falsch", "richtig", "richtig", "falsch"],
                  [["richtig", "falsch"]] * 6)},
             {"id": "za1-l3", "type": "match", "points": 10, "scoreTable": T5_10,
              "instructionDe": "Lesen Sie die Texte 1–5. Welches Bild A–F passt? Ein Bild passt nicht.",
              "instructionFa": "هر متن کوتاه با کدام تصویر جور است؟ (تصویرها با یک جمله توصیف شده‌اند) یک تصویر اضافه است.",
              "options": letters([
                  "Bild: Ein Schild an einer Tür: „Heute geschlossen“.",
                  "Bild: Eine Frau im Supermarkt an der Kasse.",
                  "Bild: Zwei Personen warten an einer Bushaltestelle im Regen.",
                  "Bild: Ein Mann liegt mit Fieber im Bett.",
                  "Bild: Eine Familie isst im Garten.",
                  "Bild: Ein Kind fährt Fahrrad im Park.",
              ]),
              "items": items("za1-l3", [
                  "Liebe Frau Kraus, ich bin krank und bleibe heute zu Hause. Ich komme morgen wieder ins Büro.",
                  "Wegen Krankheit bleibt unser Geschäft heute zu. Ab morgen sind wir wieder für Sie da.",
                  "Der Bus Nummer 12 kommt heute 15 Minuten später. Wir bitten um Entschuldigung.",
                  "Das Wetter ist super! Wir grillen heute draußen. Kommst du auch?",
                  "Bitte bezahlen Sie hier. Wir nehmen auch Karten.",
              ], ["D", "A", "C", "E", "B"])},
         ]},
        {"key": "hoeren", "module": "written", "minutes": 10, "minPoints": 6,
         "noteFa": "حدود ۱۰ دقیقه، ۳۰ امتیاز. متن‌های ۱ و ۳ فقط یک بار، متن ۲ دو بار پخش می‌شود. کمتر از ۶ امتیاز = رد.",
         "tasks": [
             {"id": "za1-h1", "type": "match", "points": 10, "scoreTable": T5_10, "plays": 1,
              "instructionDe": "Sie hören fünf Texte. Welcher Text passt zu welchem Bild? Ein Bild ist zu viel. Sie hören jeden Text einmal.",
              "instructionFa": "پنج گفت‌وگو می‌شنوید. هر کدام با کدام تصویر جور است؟ هر متن فقط یک بار.",
              "options": letters([
                  "Bild: Am Bahnhof — eine Frau kauft eine Fahrkarte.",
                  "Bild: Beim Arzt — ein Mann zeigt auf seinen Hals.",
                  "Bild: Im Kleidergeschäft — eine Frau probiert eine Jacke.",
                  "Bild: In der Küche — zwei Personen kochen Suppe.",
                  "Bild: Im Hotel — ein Mann an der Rezeption.",
                  "Bild: Im Park — ein Hund spielt mit einem Ball.",
              ]),
              "texts": [
                  {"label": "Text 1", "body": "A: Einmal nach Salzburg, bitte.\nB: Hin und zurück?\nA: Nein, nur hin. Wann fährt der Zug?\nB: Um 10 Uhr 15, von Gleis 4."},
                  {"label": "Text 2", "body": "A: Die ist schön, aber ein bisschen zu klein.\nB: Möchten Sie Größe 40 probieren?\nA: Ja, gern. Haben Sie die auch in Blau?"},
                  {"label": "Text 3", "body": "A: Guten Abend. Ich habe ein Zimmer reserviert. Mein Name ist Wagner.\nB: Ja, Herr Wagner, Zimmer 214. Das Frühstück ist von 7 bis 10 Uhr."},
                  {"label": "Text 4", "body": "A: Was fehlt Ihnen denn?\nB: Mein Hals tut weh, und ich habe Fieber.\nA: Seit wann haben Sie das?\nB: Seit gestern."},
                  {"label": "Text 5", "body": "A: Die Kartoffeln sind fertig. Gibst du mir bitte das Salz?\nB: Hier. Und die Zwiebeln? Soll ich sie schneiden?"},
              ],
              "items": items("za1-h1", ["Text 1", "Text 2", "Text 3", "Text 4", "Text 5"], ["A", "C", "E", "B", "D"])},
             {"id": "za1-h2", "type": "fill", "points": 10, "scoreTable": T5_10, "plays": 2,
              "instructionDe": "Sie hören eine Nachricht auf dem Anrufbeantworter. Schreiben Sie die wichtigsten Informationen auf den Notizzettel. Sie hören den Text zweimal.",
              "instructionFa": "پیامی روی پیغام‌گیر می‌شنوید. اطلاعات مهم را یادداشت کنید (دو بار پخش). ساعت و شماره تلفن باید کاملاً درست باشند.",
              "texts": [{"label": "Nachricht", "body": "Hallo, hier ist Petra Lang von der Sprachschule Linden. Ihr Deutschkurs beginnt nicht am Montag, sondern erst am Mittwoch, dem 7. Oktober. Der Kurs ist jetzt im Raum 23 im zweiten Stock. Er beginnt um 17 Uhr 30. Bitte bringen Sie ein Foto für den Kursausweis mit. Bei Fragen rufen Sie mich an: 0732 48 15 90. Danke und auf Wiederhören!"}],
              "items": items("za1-h2", [
                  "Kursbeginn: Wochentag",
                  "Raum Nummer",
                  "Uhrzeit",
                  "Mitbringen",
                  "Telefonnummer",
              ], [["Mittwoch", "Mi", "am Mittwoch"], ["23", "dreiundzwanzig"], ["17:30", "17.30", "17 30", "17 Uhr 30", "halb sechs"],
                  ["Foto", "ein Foto", "Foto für den Kursausweis"], ["0732 48 15 90", "0732481590", "0732 481590"]])},
             {"id": "za1-h3", "type": "mc", "points": 10, "scoreTable": T5_10, "plays": 1,
              "instructionDe": "Sie hören fünf Personen auf der Straße. Frage: „Wie kommen Sie zur Arbeit?“ Kreuzen Sie die richtige Antwort an. Pro Person gibt es nur eine Antwort. Sie hören die Texte einmal.",
              "instructionFa": "پنج نفر در خیابان می‌گویند چطور سر کار می‌روند. برای هر نفر فقط یک پاسخ. یک بار پخش.",
              "options": ["Auto", "Bus", "Fahrrad", "zu Fuß"],
              "texts": [
                  {"label": "Person 1", "body": "Ich habe kein Auto. Ich wohne nur fünf Minuten von meiner Firma, also gehe ich immer zu Fuß. Das ist gesund."},
                  {"label": "Person 2", "body": "Früher bin ich mit dem Bus gefahren. Aber jetzt fahre ich mit dem Fahrrad, auch im Winter."},
                  {"label": "Person 3", "body": "Ich muss jeden Tag 40 Kilometer fahren. Es gibt keinen Bus und keinen Zug. Ich brauche mein Auto."},
                  {"label": "Person 4", "body": "Mein Fahrrad ist leider kaputt. Darum nehme ich im Moment den Bus. Er hält direkt vor meinem Haus."},
                  {"label": "Person 5", "body": "Mit dem Auto? Nein, in der Stadt gibt es keine Parkplätze. Ich fahre Rad, das ist am schnellsten."},
              ],
              "items": items("za1-h3", ["Person 1", "Person 2", "Person 3", "Person 4", "Person 5"],
                             ["zu Fuß", "Fahrrad", "Auto", "Bus", "Fahrrad"], [["Auto", "Bus", "Fahrrad", "zu Fuß"]] * 5)},
         ]},
        {"key": "schreiben", "module": "written", "minutes": 20,
         "noteFa": "۲۰ دقیقه، ۱۵ امتیاز. در تکلیف ۲ (ایمیل) حداقل ۴ از ۱۰ لازم است.",
         "tasks": [
             {"id": "za1-s1", "type": "form", "points": 5, "scoreTable": T10_5,
              "instructionDe": "Lesen Sie den Text. Ihr Freund Karim Haddad möchte einen Schwimmkurs machen. Füllen Sie das Formular für ihn aus.",
              "instructionFa": "متن را بخوانید و فرم را برای دوستتان پر کنید. ۱۰ پاسخ = ۵ امتیاز.",
              "texts": [{"body": "Karim Haddad ist am 3. Mai 1994 in Beirut geboren. Er wohnt jetzt in Graz, in der Annenstraße 15, 8020 Graz. Er möchte im Juli einen Schwimmkurs für Anfänger machen, am liebsten am Abend. Er bezahlt mit Kreditkarte. Seine Handynummer ist 0676 555 21 30. Er braucht ein Handtuch vom Schwimmbad."}],
              "items": items("za1-s1", [
                  "Familienname", "Vorname", "Geburtsdatum", "Wohnort", "Postleitzahl", "Monat",
                  "Kurs: Anfänger / Fortgeschrittene", "Zeit: Vormittag / Abend", "Bezahlung: bar / Kreditkarte", "Handtuch leihen: ja / nein",
              ], [["Haddad"], ["Karim"], ["3. Mai 1994", "3.5.1994", "03.05.1994", "3. 5. 1994", "3/5/1994"], ["Graz"], ["8020"],
                  ["Juli", "Jul"], ["Anfänger"], ["Abend"], ["Kreditkarte"], ["ja"]],
                  [[], [], [], [], [], [], ["Anfänger", "Fortgeschrittene"], ["Vormittag", "Abend"], ["bar", "Kreditkarte"], ["ja", "nein"]])},
             {"id": "za1-s2", "type": "email", "points": 10, "minPoints": 4, "minWords": 30, "approximate": True,
              "instructionDe": "Ihre Freundin Jana fragt: „Ich komme nächste Woche in deine Stadt. Wann hast du Zeit? Wo können wir uns treffen? Was können wir zusammen machen?“ Schreiben Sie Jana eine E-Mail (ca. 30 Wörter). Beantworten Sie alle drei Fragen.",
              "instructionFa": "به ایمیل یانا پاسخ دهید (حدود ۳۰ کلمه) و به هر سه پرسش جواب دهید. خطاب و سلام پایانی فراموش نشود.",
              "prompts": ["Wann haben Sie Zeit?", "Wo treffen Sie sich?", "Was machen Sie zusammen?"],
              "rubric": EMAIL_A1,
              "model": "Liebe Jana,\ndanke für deine E-Mail! Ich habe am Samstag Zeit. Wir können uns um 11 Uhr am Bahnhof treffen. Dann gehen wir zusammen in die Altstadt und essen im Café Kranz Kuchen. Ich freue mich!\nViele Grüße\nAli"},
         ]},
        {"key": "sprechen", "module": "oral", "minutes": 10, "prepMinutes": 10,
         "noteFa": "حدود ۱۰ دقیقه + ۱۰ دقیقه آمادگی، ۲۵ امتیاز؛ قبولی ≥ ۱۲. تقسیم امتیاز بین سه تکلیف در اسناد عمومی ÖSD نیامده و تقریبی است.",
         "tasks": [
             {"id": "za1-sp1", "type": "speak", "points": 7, "approximate": True,
              "instructionDe": "Sich vorstellen: Wählen Sie vier der sechs Themen und sprechen Sie zu jedem Thema ein paar Sätze.",
              "instructionFa": "معرفی خود: چهار موضوع از شش موضوع را انتخاب کنید و دربارهٔ هر کدام چند جمله بگویید.",
              "prompts": ["Name", "Land / Wohnort", "Sprachen", "Beruf / Arbeit", "Familie", "Hobbys"],
              "rubric": speak_rubric(7),
              "model": "Ich heiße Ali Ahmadi. Ich komme aus dem Iran und wohne jetzt in Wien. Ich spreche Persisch, Englisch und ein bisschen Deutsch. Ich bin Netzwerktechniker. In meiner Freizeit lese ich gern und ich spiele Fußball."},
             {"id": "za1-sp2", "type": "speak", "points": 9, "approximate": True,
              "instructionDe": "Ein Bild beschreiben: Wählen Sie ein Bild. Sagen Sie: Wer ist auf dem Bild? Wo sind die Personen? Was machen sie? Was gibt es noch auf dem Bild?",
              "instructionFa": "یک تصویر را انتخاب و توصیف کنید: چه کسانی، کجا، چه می‌کنند، چه چیز دیگری در تصویر هست.",
              "prompts": ["Bild 1: Eine Familie macht ein Picknick im Park. Es gibt Brot, Obst und Getränke. Ein Kind spielt mit einem Ball.",
                          "Bild 2: Zwei Freunde kochen in einer kleinen Küche. Auf dem Tisch liegen Tomaten, Nudeln und Käse.",
                          "Bild 3: Eine Frau kauft auf dem Markt Gemüse. Der Verkäufer lacht. Es ist sonnig."],
              "rubric": speak_rubric(9),
              "model": "Auf dem Bild sehe ich eine Familie. Sie ist im Park. Die Eltern sitzen auf einer Decke und essen Brot und Obst. Ein Kind spielt mit einem Ball. Das Wetter ist schön, die Sonne scheint."},
             {"id": "za1-sp3", "type": "speak", "points": 9, "approximate": True,
              "instructionDe": "Rollenspiel zum gleichen Bild: Die Prüferin / der Prüfer spielt eine Person auf dem Bild. Stellen Sie Fragen und antworten Sie.",
              "instructionFa": "نقش‌آفرینی دربارهٔ همان تصویر: ممتحن نقش یکی از افراد تصویر را بازی می‌کند. سؤال کنید و جواب دهید (اگر Claude تنظیم شده باشد، در «همراه گفت‌وگو» تمرین کنید).",
              "prompts": ["Fragen Sie: Was möchten Sie kaufen / essen?", "Fragen Sie nach dem Preis oder der Uhrzeit.", "Machen Sie einen Vorschlag: Wollen wir …?"],
              "rubric": speak_rubric(9),
              "model": "A: Entschuldigung, was kosten die Tomaten?\nB: Ein Kilo kostet 2 Euro 50.\nA: Gut, ich nehme ein Kilo. Haben Sie auch Gurken?\nB: Ja, natürlich. Wie viele möchten Sie?\nA: Zwei, bitte."},
         ]},
    ],
}

# ---------------------------------------------------------------- ZA2 ----------------------------------------------------------------
ZA2 = {
    "id": "za2-mock-1", "level": "A2", "title": "ÖSD Zertifikat A2 — Probeprüfung 1", "afterTermId": "A2.2",
    "writtenMax": 70, "writtenPass": 35, "oralMax": 20, "oralPass": 10, "passApproximate": True,
    "writtenGrades": [{"min": 62, "label": "sehr gut"}, {"min": 53, "label": "gut"}, {"min": 35, "label": "bestanden"}],
    "oralGrades": [{"min": 18, "label": "sehr gut"}, {"min": 15, "label": "gut"}, {"min": 10, "label": "bestanden"}],
    "subtests": [
        {"key": "lesen", "module": "written", "minutes": 30, "minPoints": 5,
         "noteFa": "۳۰ دقیقه، ۲۵ امتیاز. کمتر از ۵ امتیاز = کل بخش کتبی رد.",
         "tasks": [
             {"id": "za2-l1", "type": "match", "points": 15, "scoreTable": T5_15,
              "instructionDe": "Lesen Sie die Texte 1–5 und die Überschriften A–J. Welche Überschrift passt zu welchem Text? Fünf Überschriften passen nicht.",
              "instructionFa": "برای هر متن، تیتر مناسب را انتخاب کنید. پنج تیتر اضافه‌اند.",
              "options": letters([
                  "Neue Radwege in der Innenstadt",
                  "Bibliothek bleibt im August geschlossen",
                  "Mehr Platz für Kinder: Spielplatz wird größer",
                  "Konzert im Park fällt wegen Regen aus",
                  "Kostenlose Deutschkurse für Eltern",
                  "Busfahren wird teurer",
                  "Neuer Supermarkt öffnet am Sonntag",
                  "Stadtfest: Programm für die ganze Familie",
                  "Bauarbeiten: Straße für drei Wochen gesperrt",
                  "Schwimmbad mit neuer Sauna",
              ]),
              "texts": [
                  {"label": "Text 1", "body": "Ab dem 1. Mai kann man in der Innenstadt besser Fahrrad fahren. Die Stadt hat acht Kilometer neue Wege nur für Radfahrer gebaut. Autos dürfen dort nicht fahren."},
                  {"label": "Text 2", "body": "Wer im Sommer Bücher ausleihen möchte, muss sich beeilen: Vom 1. bis 31. August sind die Räume zu. Die Mitarbeiter renovieren und ordnen alle Bücher neu. Ab September ist wieder offen."},
                  {"label": "Text 3", "body": "Am Samstag und Sonntag feiert die Stadt im Zentrum. Es gibt Musik, Essen aus vielen Ländern und ein Theater für Kinder. Der Eintritt ist frei."},
                  {"label": "Text 4", "body": "Mütter und Väter, die Deutsch lernen möchten, können ab Oktober jeden Vormittag einen Kurs besuchen. Die Kinder spielen in dieser Zeit im Nebenraum. Der Kurs kostet nichts."},
                  {"label": "Text 5", "body": "Ab Januar kostet eine Fahrkarte für den Bus 2,80 Euro statt 2,50 Euro. Auch die Monatskarte wird um 5 Euro teurer. Die Stadt sagt, dass Benzin und Personal mehr kosten."},
              ],
              "items": items("za2-l1", ["Text 1", "Text 2", "Text 3", "Text 4", "Text 5"], ["A", "B", "H", "E", "F"])},
             {"id": "za2-l2", "type": "mc", "points": 10, "scoreTable": T5_10,
              "instructionDe": "Lesen Sie den Text und die Aufgaben 1–5. Kreuzen Sie die richtige Antwort an: A, B oder C.",
              "instructionFa": "متن را بخوانید و برای هر پرسش یک گزینهٔ درست (A، B یا C) انتخاب کنید.",
              "texts": [{"title": "Mein erstes Jahr in Linz", "body": "Vor einem Jahr bin ich aus Teheran nach Linz gekommen. Am Anfang war alles schwer: Ich habe nur wenig Deutsch gesprochen, und das Wetter war kalt und grau. Meine erste Wohnung war sehr klein und weit vom Zentrum entfernt. Jeden Morgen bin ich 40 Minuten mit dem Bus zur Arbeit gefahren.\nIm Frühling habe ich dann einen Deutschkurs an der Volkshochschule begonnen. Dort habe ich Maria aus Portugal und Ahmet aus der Türkei kennengelernt. Wir haben zusammen gelernt und am Wochenende Ausflüge gemacht, zum Beispiel an die Donau oder in die Berge. Seitdem fühle ich mich nicht mehr allein.\nSeit drei Monaten wohne ich in einer größeren Wohnung in der Nähe vom Hauptplatz. Jetzt fahre ich mit dem Fahrrad zur Arbeit, das dauert nur zehn Minuten. Mein Deutsch ist besser geworden, aber am Telefon verstehe ich die Leute noch nicht immer. Nächstes Jahr möchte ich die B1-Prüfung machen. Reza"}],
              "items": items("za2-l2", [
                  "Am Anfang …",
                  "Seine erste Wohnung …",
                  "Im Deutschkurs …",
                  "Jetzt fährt Reza zur Arbeit …",
                  "Was ist für Reza noch schwierig?",
              ], ["B", "C", "A", "B", "C"], [
                  ["A: hat Reza schon gut Deutsch gesprochen.", "B: war für Reza vieles schwierig.", "C: hat das Wetter Reza gut gefallen."],
                  ["A: war im Zentrum.", "B: war groß und hell.", "C: war klein und weit weg vom Zentrum."],
                  ["A: hat er Freunde gefunden.", "B: war er allein.", "C: hat er Ausflüge geplant, aber nicht gemacht."],
                  ["A: mit dem Bus.", "B: mit dem Rad.", "C: zu Fuß."],
                  ["A: Fahrrad fahren.", "B: eine Wohnung finden.", "C: Telefonieren auf Deutsch."],
              ])},
         ]},
        {"key": "hoeren", "module": "written", "minutes": 15, "minPoints": 6,
         "noteFa": "حدود ۱۵ دقیقه، ۳۰ امتیاز. متن ۲ دو بار، بقیه یک بار. کمتر از ۶ امتیاز = رد.",
         "tasks": [
             {"id": "za2-h1", "type": "multiselect", "points": 10, "scoreTable": T4_10, "overMarkPenalty": 3, "plays": 1,
              "instructionDe": "Sie hören zwei Texte mit derselben Information: eine Durchsage am Bahnhof und ein Gespräch. Welche vier Aussagen sind richtig? Kreuzen Sie genau vier an. Sie hören die Texte einmal.",
              "instructionFa": "دو متن با یک اطلاعات مشترک می‌شنوید. دقیقاً ۴ جملهٔ درست را علامت بزنید. ۵ علامت = ۳ امتیاز کسر؛ بیش از ۵ علامت = صفر.",
              "texts": [
                  {"label": "Durchsage", "body": "Achtung, eine Durchsage für die Fahrgäste nach München: Der Zug um 14 Uhr 20 fährt heute nicht von Gleis 3, sondern von Gleis 7. Der Zug hat etwa 15 Minuten Verspätung. Der Speisewagen ist heute leider geschlossen. Wir bitten um Ihr Verständnis."},
                  {"label": "Gespräch", "body": "A: Hast du das gehört? Unser Zug fährt von Gleis 7.\nB: Ja, und er kommt eine Viertelstunde später. Dann haben wir noch Zeit für einen Kaffee.\nA: Gute Idee, im Zug gibt es heute nämlich nichts zu essen.\nB: Ich kaufe uns auch zwei Brötchen."},
              ],
              "options": [
                  "Der Zug fährt nach München.", "Der Zug fährt von Gleis 3.", "Der Zug hat etwa 15 Minuten Verspätung.",
                  "Im Zug kann man heute essen.", "Die beiden Personen trinken noch einen Kaffee.", "Der Zug fährt um 14 Uhr 50.",
                  "Der Zug fährt heute von Gleis 7.", "Die Personen fahren mit dem Bus.",
              ],
              "items": [{"id": "za2-h1-1", "prompt": "Welche vier Aussagen sind richtig?",
                         "answer": ["Der Zug fährt nach München.", "Der Zug hat etwa 15 Minuten Verspätung.",
                                    "Die beiden Personen trinken noch einen Kaffee.", "Der Zug fährt heute von Gleis 7."]}]},
             {"id": "za2-h2", "type": "fill", "points": 10, "scoreTable": T5_10, "plays": 2,
              "instructionDe": "Sie hören eine Nachricht. Schreiben Sie die wichtigsten Informationen auf. Sie hören den Text zweimal.",
              "instructionFa": "پیام را بشنوید و یادداشت کنید (دو بار). ساعت و شماره تلفن باید کاملاً درست باشند.",
              "texts": [{"label": "Nachricht", "body": "Hallo, hier ist Jonas. Wir wollen doch am Samstag zusammen wandern gehen. Wir treffen uns nicht am Bahnhof, sondern am Parkplatz beim Stadion. Bitte sei um halb acht da, also 7 Uhr 30. Nimm bitte eine Regenjacke mit, am Nachmittag soll es regnen. Das Mittagessen bringe ich mit, du musst nur etwas zu trinken mitnehmen. Wenn du nicht kommen kannst, ruf mich bitte an: 0699 17 42 380. Tschüss!"}],
              "items": items("za2-h2", ["Treffpunkt", "Uhrzeit", "Kleidung mitnehmen", "selbst mitbringen", "Telefonnummer"],
                             [["Parkplatz", "Parkplatz beim Stadion", "Stadion"], ["7:30", "7.30", "7 30", "halb acht", "7 Uhr 30"],
                              ["Regenjacke", "eine Regenjacke"], ["Getränke", "etwas zu trinken", "Trinken", "Wasser"],
                              ["0699 17 42 380", "06991742380", "0699 1742380"]])},
             {"id": "za2-h3", "type": "grid", "points": 10, "plays": 1,
              "instructionDe": "Sie hören fünf Personen. Frage: „Was machen Sie in Ihrer Freizeit?“ Kreuzen Sie an. Es kann mehrere richtige Antworten pro Person geben. Sie hören die Texte einmal.",
              "instructionFa": "پنج نفر از اوقات فراغتشان می‌گویند. برای هر نفر هر چند گزینه که درست است علامت بزنید. هر ردیف: همه درست = ۲، یک اشتباه = ۱، بیشتر = ۰.",
              "options": ["Lesen", "Sport", "Kochen", "Musik", "Reisen"],
              "texts": [
                  {"label": "Person 1 (Frau)", "body": "In meiner Freizeit lese ich sehr viel, am liebsten Krimis. Und zweimal pro Woche gehe ich schwimmen."},
                  {"label": "Person 2 (Mann)", "body": "Ich spiele Gitarre in einer Band. Wir üben jeden Freitag. Sport? Nein, dafür habe ich keine Zeit."},
                  {"label": "Person 3 (Frau)", "body": "Ich koche gern für meine Freunde, vor allem italienisch. Und im Sommer fahre ich immer ans Meer oder in andere Länder."},
                  {"label": "Person 4 (Mann)", "body": "Ich laufe jeden Morgen fünf Kilometer. Am Abend höre ich dann gern Musik und entspanne mich."},
                  {"label": "Person 5 (Frau)", "body": "Ich bin oft unterwegs: Letztes Jahr war ich in Japan und in Kanada. Im Flugzeug lese ich immer ein Buch."},
              ],
              "items": items("za2-h3", ["Person 1", "Person 2", "Person 3", "Person 4", "Person 5"],
                             [["Lesen", "Sport"], ["Musik"], ["Kochen", "Reisen"], ["Sport", "Musik"], ["Reisen", "Lesen"]])},
         ]},
        {"key": "schreiben", "module": "written", "minutes": 30,
         "noteFa": "۳۰ دقیقه، ۱۵ امتیاز. ایمیل شخصی حدود ۵۰ کلمه؛ به همهٔ پرسش‌ها پاسخ دهید و در پایان سلام بنویسید.",
         "tasks": [
             {"id": "za2-s1", "type": "email", "points": 15, "minWords": 50, "approximate": True,
              "instructionDe": "Sie bekommen diese E-Mail von Ihrem Freund Paul: „Hallo! Ich ziehe nächsten Monat um und brauche Hilfe. Kannst du am Samstag, den 14., kommen? Hast du vielleicht ein Auto? Und was soll ich für das Mittagessen kaufen? Liebe Grüße\nPaul“ Antworten Sie Paul (ca. 50 Wörter). Beantworten Sie alle Fragen und schreiben Sie einen Gruß am Ende.",
              "instructionFa": "به ایمیل پاول جواب دهید (حدود ۵۰ کلمه): آیا شنبه می‌آیید، ماشین دارید یا نه، و برای ناهار چه بخرد. سلام پایانی فراموش نشود.",
              "prompts": ["Kommen Sie am Samstag?", "Haben Sie ein Auto?", "Was soll Paul für das Mittagessen kaufen?"],
              "rubric": EMAIL_A2,
              "model": "Lieber Paul,\nvielen Dank für deine E-Mail. Natürlich helfe ich dir gern! Am Samstag, den 14., habe ich Zeit. Ich komme um 9 Uhr zu dir. Leider habe ich kein Auto, aber mein Bruder kann uns seinen Kleinbus leihen. Zum Mittagessen kannst du Pizza bestellen, das ist einfach. Ich bringe Getränke mit.\nBis Samstag und viele Grüße\nAli"},
         ]},
        {"key": "sprechen", "module": "oral", "minutes": 10, "prepMinutes": 10,
         "noteFa": "حدود ۱۰ دقیقه + ۱۰ دقیقه آمادگی، حداکثر ۲۰ امتیاز (دونفره یا تکی). حد قبولی بخش شفاهی در اسناد عمومی نیامده؛ ۱۰ از ۲۰ تقریبی است.",
         "tasks": [
             {"id": "za2-sp1", "type": "speak", "points": 10, "approximate": True,
              "instructionDe": "Sich vorstellen: Sie bekommen ein Blatt mit sechs Fragen zu Ihrer Person. Wählen Sie fünf Themen und sprechen Sie zu jedem ein paar Sätze.",
              "instructionFa": "معرفی خود: پنج موضوع از شش موضوع را انتخاب کنید و دربارهٔ هر کدام چند جمله بگویید (گذشته و آینده هم به کار ببرید).",
              "prompts": ["Woher kommen Sie und wo wohnen Sie jetzt?", "Was arbeiten oder lernen Sie?", "Warum lernen Sie Deutsch?",
                          "Was haben Sie letztes Wochenende gemacht?", "Wie wohnen Sie?", "Was möchten Sie im nächsten Jahr machen?"],
              "rubric": speak_rubric(10),
              "model": "Ich komme aus dem Iran und wohne seit einem Jahr in Wien. Ich arbeite als Netzwerkadministrator in einer IT-Firma. Ich lerne Deutsch, weil ich hier arbeite und mit meinen Kollegen sprechen möchte. Letztes Wochenende habe ich Freunde besucht und wir sind an der Donau spazieren gegangen. Nächstes Jahr möchte ich die B1-Prüfung machen."},
             {"id": "za2-sp2", "type": "speak", "points": 10, "approximate": True,
              "instructionDe": "Etwas gemeinsam planen: Sie und Ihre Partnerin / Ihr Partner planen einen Ausflug mit Ihrem Deutschkurs. Besprechen Sie die Fragen und machen Sie Vorschläge.",
              "instructionFa": "برنامه‌ریزی مشترک یک گردش با هم‌کلاسی‌ها: دربارهٔ پرسش‌ها حرف بزنید، پیشنهاد بدهید، موافقت/مخالفت کنید (اگر Claude تنظیم شده باشد، با «همراه گفت‌وگو» تمرین کنید).",
              "prompts": ["Wohin?", "Wann?", "Wie fahren wir?", "Was nehmen wir mit?"],
              "rubric": speak_rubric(10),
              "model": "A: Wohin wollen wir fahren? Ich schlage den Wienerwald vor.\nB: Gute Idee! Wann hast du Zeit? Passt dir Samstag?\nA: Samstag geht leider nicht, aber Sonntag passt.\nB: Okay. Wie fahren wir? Mit dem Zug?\nA: Ja, der Zug ist billig. Was nehmen wir mit?\nB: Brote, Wasser und eine Regenjacke. Ich bringe auch Obst mit."},
         ]},
    ],
}

TYPES = {"match", "mc", "truefalse", "fill", "multiselect", "grid", "form", "email", "speak"}


def validate(exam):
    err = []
    tot = {"written": 0, "oral": 0}
    for s in exam["subtests"]:
        for t in s["tasks"]:
            tot[s["module"]] += t["points"]
            tid, ty = t["id"], t["type"]
            if ty not in TYPES:
                err.append(f"{tid}: type {ty}")
            if ty in ("match", "mc", "truefalse", "fill", "form", "multiselect") and t.get("scoreTable"):
                n = len(t["items"][0]["answer"]) if ty == "multiselect" else len(t["items"])
                if len(t["scoreTable"]) != n + 1 or t["scoreTable"][-1] != t["points"]:
                    err.append(f"{tid}: scoreTable {t['scoreTable']} for {n} answers / {t['points']} P")
            if ty == "match":
                letters_ok = {o.split(":")[0] for o in t["options"]}
                for it in t["items"]:
                    if it["answer"][0] not in letters_ok:
                        err.append(f"{it['id']}: answer {it['answer']} not an option")
                if len({it["answer"][0] for it in t["items"]}) != len(t["items"]):
                    err.append(f"{tid}: an option is used twice")
            if ty in ("mc", "truefalse"):
                for it in t["items"]:
                    keys = [o.split(":")[0] if ":" in o and len(o.split(":")[0]) == 1 else o for o in it["options"]]
                    if it["answer"][0] not in keys:
                        err.append(f"{it['id']}: answer {it['answer']} not in {keys}")
            if ty == "form":
                for it in t["items"]:
                    if it.get("options") and it["answer"][0] not in it["options"]:
                        err.append(f"{it['id']}: answer not in options")
            if ty in ("grid", "multiselect"):
                for it in t["items"]:
                    bad = [a for a in it["answer"] if a not in t["options"]]
                    if bad:
                        err.append(f"{it['id']}: {bad} not in columns")
            if ty == "grid" and t["points"] % len(t["items"]):
                err.append(f"{tid}: points not divisible by rows")
            if ty in ("email", "speak") and sum(r["max"] for r in t["rubric"]) <= 0:
                err.append(f"{tid}: empty rubric")
            if t.get("plays") and not t.get("texts"):
                err.append(f"{tid}: listening without script")
        if s.get("minPoints", 0) > sum(t["points"] for t in s["tasks"]):
            err.append(f"{s['key']}: minPoints too high")
    if tot["written"] != exam["writtenMax"] or tot["oral"] != exam["oralMax"]:
        err.append(f"{exam['id']}: totals {tot} vs {exam['writtenMax']}/{exam['oralMax']}")
    return err


def main():
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    from sets_more import ZA1_2, ZA1_3, ZA2_2, ZA2_3, variant
    exams = [ZA1, variant(ZA1, 2, ZA1_2, items, letters), variant(ZA1, 3, ZA1_3, items, letters),
             ZA2, variant(ZA2, 2, ZA2_2, items, letters), variant(ZA2, 3, ZA2_3, items, letters)]
    errors = [e for x in exams for e in validate(x)]
    if errors:
        sys.exit("\n".join(errors))
    # mc / truefalse: store the answer as the full option text the learner taps
    for x in exams:
        for s in x["subtests"]:
            for t in s["tasks"]:
                if t["type"] == "mc":
                    for it in t["items"]:
                        if all(len(o) > 2 and o[1] == ":" for o in it["options"]):
                            it["answer"] = [o for o in it["options"] if o.startswith(it["answer"][0] + ":")]
    out = {"version": "1.0.0",
           "sourceNote": "Format nach den öffentlichen ÖSD-Modellsätzen ZA1/ZA2 (osd.at); alle Texte eigens für diese App geschrieben.",
           "exams": exams}
    json.dump(out, open(sys.argv[1], "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    for x in exams:
        print(x["id"], "tasks:", sum(len(s["tasks"]) for s in x["subtests"]))


main()
