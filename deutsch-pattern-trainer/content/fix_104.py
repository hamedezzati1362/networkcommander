#!/usr/bin/env python3
"""Content v1.0.4 — Austrian standard German for A1–A2 (ÖSD texts use Austrian words).

1. vocabulary: content/austria/austrian_a1a2.psv -> entries "AT-0001…" (variety "AT", standardDe),
   added to the lesson's vocabulary.newIds, so they appear in the lesson's word list, word drill and reviews
2. each lesson gets a controlled block "<lesson>-at-c": recognition in context (Austrian word -> German-German word)
   and production (German-German word -> Austrian word)
3. answers: wherever an A1–A2 answer contains a word with an Austrian equivalent of the same gender
   (Januar/Jänner, Kartoffeln/Erdäpfel, Stuhl/Sessel …), the Austrian form is accepted too
Idempotent.  usage: python3 -I content/fix_104.py <course.json> <out.json>
"""
import json
import os
import random
import re
import sys

src, dst = sys.argv[1:3]
d = json.load(open(src, encoding="utf-8"))
here = os.path.dirname(os.path.abspath(__file__))
L = {l["id"]: l for l in d["lessons"]}

VERBS = {
    "sich verkühlen": dict(present3sg="verkühlt sich", preterite="verkühlte sich", participleII="verkühlt", auxiliary="haben", verbFlags=["r", "x"]),
    "angreifen": dict(present3sg="greift an", preterite="griff an", participleII="angegriffen", auxiliary="haben", verbFlags=["s", "t"]),
    "sich ausgehen": dict(present3sg="geht sich aus", preterite="ging sich aus", participleII="ausgegangen", auxiliary="sein", verbFlags=["s", "t", "x"]),
}
CAT = {"N": "Nomen", "V": "Verben", "A": "Adjektive und Adverbien", "D": "Adjektive und Adverbien",
       "R": "Redemittel und idiomatische Ausdrücke", "S": "Sonstige Wortarten und Ausdrücke"}
GENDER = {"der": "maskulin", "die": "feminin", "das": "neutral"}

rows = []
for line in open(os.path.join(here, "austria", "austrian_a1a2.psv"), encoding="utf-8"):
    line = line.rstrip("\n")
    if not line.strip() or line.startswith("#"):
        continue
    f = line.split("|")
    if len(f) != 12:
        sys.exit(f"bad line ({len(f)}): {line}")
    rows.append([x.strip() for x in f])

# 1. vocabulary ---------------------------------------------------------------------------------
d["vocabulary"] = [v for v in d["vocabulary"] if not v["id"].startswith("AT-")]
for l in d["lessons"]:
    voc = l.get("vocabulary")
    if voc:
        voc["newIds"] = [i for i in voc["newIds"] if not i.startswith("AT-")]
        voc["count"] = len(voc["newIds"])
entries = []
for n, (lid, lemma, pos, art, plural, std, fa, defin, exde, exfa, coll, note) in enumerate(rows, 1):
    if lid not in L or L[lid]["status"] != "written":
        sys.exit(f"{lemma}: lesson {lid} missing")
    e = {"id": f"AT-{n:04d}", "lemma": lemma, "pos": pos, "category": CAT[pos], "lessonId": lid, "termId": L[lid]["termId"],
         "cefr": L[lid]["cefr"], "definitionDe": defin, "glossFa": fa, "example": {"de": exde, "fa": exfa},
         "collocations": [c for c in coll.split(";") if c], "variety": "AT", "standardDe": std}
    if pos == "N":
        if art not in GENDER:
            sys.exit(f"{lemma}: article {art}")
        e.update(article=art, gender=GENDER[art])
        if plural and plural != "—":
            e["plural"] = plural
    if pos == "V":
        if lemma not in VERBS:
            sys.exit(f"{lemma}: verb forms missing")
        e.update(VERBS[lemma])
    if note:
        e["note"] = note
    entries.append(e)
    L[lid].setdefault("vocabulary", {"newIds": [], "count": 0})["newIds"].append(e["id"])
    L[lid]["vocabulary"]["count"] = len(L[lid]["vocabulary"]["newIds"])
d["vocabulary"].extend(entries)

# 2. recognition / production blocks ------------------------------------------------------------
def headword(e):
    return f"{e['article']} {e['lemma']}" if e["pos"] == "N" else e["lemma"]

rnd = random.Random(104)
by_lesson = {}
for e in entries:
    by_lesson.setdefault(e["lessonId"], []).append(e)
for l in d["lessons"]:
    ex = l.get("exercises") or {}
    if "controlled" in ex:
        ex["controlled"] = [b for b in ex["controlled"] if not b["id"].endswith("-at-c")]
items_total = 0
for lid, es in by_lesson.items():
    items = []
    for e in es:
        others = [o for o in entries if o["id"] != e["id"] and o["standardDe"] != e["standardDe"]]
        same_kind = [o for o in others if o["pos"] == e["pos"]]
        if len(same_kind) < 2:
            same_kind = [o for o in others if o["pos"] != "N"] if e["pos"] != "N" else others
        d1 = rnd.sample(same_kind, 2)
        opts = [e["standardDe"]] + [o["standardDe"] for o in d1]
        rnd.shuffle(opts)
        items.append({"id": f"{lid}-at-c-{len(items) + 1}", "type": "single-choice",
                      "prompt": f"🇦🇹 „{e['example']['de']}“ — „{e['lemma']}“ heißt in Deutschland:",
                      "options": opts, "answer": {"primary": e["standardDe"], "alternatives": [], "alternativesOrigin": "none", "keywords": []},
                      "topicIds": [], "feedbackFa": f"{headword(e)} (اتریش) = {e['standardDe']} (آلمان): {e['glossFa']}"})
        d2 = rnd.sample(same_kind, 2)
        opts2 = [headword(e)] + [headword(o) for o in d2]
        rnd.shuffle(opts2)
        items.append({"id": f"{lid}-at-c-{len(items) + 1}", "type": "single-choice",
                      "prompt": f"In Österreich sagt man für „{e['standardDe']}“:",
                      "options": opts2, "answer": {"primary": headword(e), "alternatives": [], "alternativesOrigin": "none", "keywords": []},
                      "topicIds": [], "feedbackFa": f"{e['glossFa']}: در اتریش {headword(e)}"})
    L[lid].setdefault("exercises", {}).setdefault("controlled", []).append(
        {"id": f"{lid}-at-c", "title": "آلمانیِ اتریشی (برای ÖSD)", "items": items})
    items_total += len(items)

# 3. accept Austrian forms in answers -----------------------------------------------------------
SWAP = [("Januar", "Jänner"), ("Februar", "Feber"), ("Tomaten", "Paradeiser"), ("Kartoffeln", "Erdäpfel"),
        ("Aprikosen", "Marillen"), ("Aprikose", "Marille"), ("Quark", "Topfen"), ("Krankenhaus", "Spital"),
        ("Stuhl", "Sessel"), ("Stühle", "Sessel"), ("Schrank", "Kasten"), ("Kasse", "Kassa"), ("Blumenkohl", "Karfiol"),
        ("Mülleimer", "Mistkübel"), ("Bürgersteig", "Gehsteig"), ("Treppe", "Stiege"), ("Treppen", "Stiegen"),
        ("Pflaume", "Zwetschke"), ("Pflaumen", "Zwetschken"), ("Johannisbeeren", "Ribiseln"), ("Meerrettich", "Kren"),
        ("Auberginen", "Melanzani"), ("Mais", "Kukuruz"), ("Hähnchen", "Hendl"), ("Grundschule", "Volksschule"),
        ("Guten Tag", "Grüß Gott"), ("Auf Wiedersehen", "Auf Wiederschauen"), ("Pilze", "Schwammerl")]
rx = [(re.compile(rf"(?<![\wäöüÄÖÜß]){re.escape(a)}(?![\wäöüÄÖÜß])"), b) for a, b in SWAP]


def austrian(s):
    out = s
    for r, b in rx:
        out = r.sub(b, out)
    return out if out != s else None


added = 0
for l in d["lessons"]:
    if not l["termId"].startswith(("A1", "A2")) or l["status"] != "written":
        continue

    def walk(o):
        global added
        if isinstance(o, dict):
            a = o.get("answer")
            if isinstance(a, dict) and isinstance(a.get("primary"), str) and o.get("type") != "single-choice":
                alts = a.setdefault("alternatives", [])
                for base in [a["primary"]] + list(alts):
                    v = austrian(base)
                    if v and v not in alts and v != a["primary"]:
                        alts.append(v)
                        added += 1
                        if a.get("alternativesOrigin") == "none":
                            a["alternativesOrigin"] = "author"
            for v in o.values():
                walk(v)
        elif isinstance(o, list):
            for v in o:
                walk(v)
    walk(l)

d["content"]["changelog"] = [c for c in d["content"]["changelog"] if c["version"] != "1.0.4"]
d["content"]["changelog"].append({"version": "1.0.4", "date": "2026-12-06", "changes": [
    f"{len(entries)} Austrian standard German words/phrases (variety AT) in {len(by_lesson)} A1–A2 lessons, with lesson word lists and reviews",
    f"{items_total} recognition/production items (blocks <lesson>-at-c)",
    f"{added} answer alternatives with the Austrian form (Jänner, Erdäpfel, Sessel …) — ÖSD accepts all standard varieties"]})
d["content"]["contentVersion"] = "1.0.4"
json.dump(d, open(dst, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(entries), "entries,", items_total, "items,", added, "alternatives")
