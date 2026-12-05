#!/usr/bin/env python3
"""Content fix v1.0.2 — findings of the manual audit + LanguageTool scan (see docs/Audit_v1.0.1_Claude.md).

1. Distractor blocks: substitution blocks whose wrong cues were stored as *correct* sentences
   (e.g. "Du sollen jeden Tag üben.") become one single-choice item in exercises.controlled.
2. Single ungrammatical items are fixed or removed.
3. Semantically nonsensical and duplicate substitution blocks move to lesson.quarantine
   (kept for rewriting, never shown by the app: the app ignores unknown keys).
4. Spelling / punctuation found by LanguageTool, after manual triage (false positives skipped).

usage: python3 -I content/fix_102.py <in.json> <out.json>
"""
import json
import sys

src, dst = sys.argv[1], sys.argv[2]
d = json.load(open(src, encoding="utf-8"))
L = {l["id"]: l for l in d["lessons"]}
log = []


def block(bid):
    lid = "-".join(bid.split("-")[:2])
    subs = L[lid]["exercises"]["substitution"]
    for i, b in enumerate(subs):
        if b["id"] == bid:
            return L[lid], subs, i, b
    raise KeyError(bid)


# 1. distractor blocks -> single choice. value: list of correct cues (first = primary), Persian feedback
TO_CHOICE = {
    "A2.2-L19-sub-1": (["schicken"], "بعد از فعل وجهی (könnten) فعل دوم به شکل مصدر و در آخر جمله می‌آید."),
    "A2.2-L19-sub-2": (["um"], "sich bewerben um + Akkusativ. (در زبان روزمره «auf eine Anzeige» هم شنیده می‌شود.)"),
    "A2.2-L19-sub-3": (["für"], "Danke für + Akkusativ."),
    "A2.2-L19-sub-4": (["Hallo"], "با «du» خطاب دوستانه است: Hallo/Liebe Anna. «Sehr geehrte» رسمی است و با Sie می‌آید."),
    "A2.2-L20-sub-1": (["bestanden"], "eine Prüfung / einen Test bestehen → bestanden."),
    "A2.2-L20-sub-2": (["zu"], "sich vornehmen, etwas zu tun: مصدر با zu."),
    "A2.2-L20-sub-3": (["solltest", "sollst"], "صرف با du همیشه -st دارد: du sollst / du solltest."),
    "A2.2-L20-sub-4": (["des"], "Genitiv مذکر: des Kurses."),
    "A2.1-L13-sub-4": (["darauf"], "warten auf → darauf."),
    "A2.1-L11-sub-3": (["war"], "hatte/konnte/musste بدون فعل دوم جمله را ناقص می‌کنند؛ «im Büro sein» → war."),
}
for bid, (correct, fb) in TO_CHOICE.items():
    lesson, subs, i, b = block(bid)
    cues = [it["cue"] for it in b["items"]]
    assert all(c in cues for c in correct), (bid, cues)
    item = {
        "id": bid.replace("-sub-", "-ctlx-") + "-1",
        "type": "single-choice",
        "prompt": b["frame"],
        "options": cues,
        "answer": {"primary": correct[0], "alternatives": correct[1:], "alternativesOrigin": "fix-1.0.2" if correct[1:] else "none", "keywords": []},
        "topicIds": b["items"][0].get("topicIds", []),
        "feedbackFa": fb,
        "multiCorrect": len(correct) > 1,
    }
    lesson["exercises"].setdefault("controlled", []).append(
        {"id": bid.replace("-sub-", "-ctlx-"), "title": "انتخاب درست (اصلاح ۱.۰.۲)", "items": [item]})
    subs.pop(i)
    log.append(f"{bid}: distractor block -> single choice {item['id']} ({'/'.join(correct)})")

# 2. single items
REMOVE_ITEMS = {
    "A2.1-L19-sub-2-2": "der Kinderzimmer (Kinderzimmer is neuter)",
    "A2.1-L10-sub-2-4": "blieb in das Schloss (bleiben + Dativ: im Schloss)",
    "A2.2-L08-sub-4-3": "den Zug lange gewartet (warten auf den Zug)",
}
for iid, why in REMOVE_ITEMS.items():
    _, _, _, b = block(iid.rsplit("-", 1)[0])
    b["items"] = [it for it in b["items"] if it["id"] != iid]
    log.append(f"{iid}: removed — {why}")

_, _, _, b = block("A1.1-L08-sub-2")
for it in b["items"]:
    if it["id"] == "A1.1-L08-sub-2-6":
        it["cue"] = "eine Prüfung"
        it["prompt"] = "Hast du [eine Prüfung]?"
        it["answer"]["primary"] = "Hast du eine Prüfung?"
        log.append("A1.1-L08-sub-2-6: 'Hast du Prüfung?' -> 'Hast du eine Prüfung?'")

_, _, _, b = block("A1.1-L06-sub-4")
for it in b["items"]:
    p = it["answer"]["primary"]
    if p.startswith("("):
        s = p.strip("()").split(": ", 1)[1]
        it["answer"]["primary"] = s
        it["answer"]["alternatives"] = sorted(set(it["answer"].get("alternatives", [])) | {s.replace(", und", " und").replace(", oder", " oder")} - {s})
        log.append(f"{it['id']}: parenthesised answer -> '{s}'")

# 3. quarantine: nonsensical meaning or duplicate blocks
NONSENSE = """A1.1-L01-sub-3 A1.2-L01-sub-3 A1.2-L01-sub-4 A1.2-L17-sub-1 A1.2-L17-sub-3 A1.2-L18-sub-2 A1.2-L18-sub-3
A1.2-L20-sub-4 A2.1-L17-sub-2 A2.1-L17-sub-3 A2.1-L17-sub-4 A2.2-L12-sub-3 A2.2-L16-sub-1 A2.2-L16-sub-3
A2.2-L17-sub-1 A2.2-L17-sub-4""".split()
NONSENSE += [b["id"] for b in L["A2.2-L18"]["exercises"]["substitution"]]
DUPLICATE = ["A2.2-L08-sub-3", "A2.2-L09-sub-2", "A2.2-L09-sub-4"]
for bid, why in [(x, "nonsense") for x in NONSENSE] + [(x, "duplicate") for x in DUPLICATE]:
    lesson, subs, i, b = block(bid)
    b["quarantineReason"] = why
    lesson.setdefault("quarantine", {}).setdefault("substitution", []).append(subs.pop(i))
    log.append(f"{bid}: quarantined ({why})")

# 4. LanguageTool, triaged. Applied to every string in lessons, vocabulary, exams.
REPL = [
    ("Mit freundlichen Grüßen, ", "Mit freundlichen Grüßen\n"),
    ("Mit freundlichen Grüßen,", "Mit freundlichen Grüßen"),
    ("Mit freundlichen Grüßen. ", "Mit freundlichen Grüßen\n"),
    ("Liebe Grüße, Anna", "Liebe Grüße\nAnna"),
    ("Liebe Grüße.", "Liebe Grüße"),
    ("kaputt gegangen", "kaputtgegangen"),
    ("kaputt geht", "kaputtgeht"),
    ("die kaputte Autos und Maschinen wieder gut macht", "die kaputte Autos und Maschinen repariert"),
    ("vorüber gehen", "vorübergehen"),
    ("wo man es her hat", "wo man es herhat"),
    ("Zu den wenigeren Personen in einer Gruppe gehören.", "Zum kleineren Teil einer Gruppe gehören."),
    ("Absichtlich Raum im Tag für etwas lassen.", "Absichtlich Zeit für etwas frei lassen."),
    ("Er liebt seine Frau. (preview)", "Er liebt seine Frau."),
    ("doppel-L", "Doppel-L"),
]
counts = {a: 0 for a, _ in REPL}


def walk(x):
    if isinstance(x, dict):
        return {k: walk(v) for k, v in x.items()}
    if isinstance(x, list):
        return [walk(v) for v in x]
    if isinstance(x, str):
        for a, b2 in REPL:
            if a in x:
                counts[a] += x.count(a)
                x = x.replace(a, b2)
    return x


for key in ("lessons", "vocabulary", "exams"):
    d[key] = walk(d[key])
for a, n in counts.items():
    if n:
        log.append(f"LanguageTool: '{a}' -> fixed {n}x")

d["content"]["changelog"].append({"version": "1.0.2", "date": "2026-12-05", "changes": log})
d["content"]["contentVersion"] = "1.0.2"
json.dump(d, open(dst, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print("\n".join(log))
print(len(log), "changes")
