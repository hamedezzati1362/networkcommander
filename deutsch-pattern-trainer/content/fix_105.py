#!/usr/bin/env python3
"""Content v1.0.5 — official A1/A2 word lists.

The A1/A2 word inventory (Goethe-/ÖSD-/telc-lists, the common reference for ÖSD ZA1/ZA2) was compared with the
course vocabulary; the words that were missing are authored in content/wortliste/*.psv (own definitions/examples)
and added as entries "WL-0001…" to thematically fitting lessons (vocabulary.newIds), so each appears in the
lesson's word list, word drill and spaced review.
Idempotent.  usage: python3 -I content/fix_105.py <course.json> <out.json>
"""
import json
import os
import re
import sys

src, dst = sys.argv[1:3]
d = json.load(open(src, encoding="utf-8"))
here = os.path.join(os.path.dirname(os.path.abspath(__file__)), "wortliste")
L = {l["id"]: l for l in d["lessons"]}
GENDER = {"der": "maskulin", "die": "feminin", "das": "neutral"}
CAT = {"N": "Nomen", "V": "Verben", "A": "Adjektive und Adverbien", "D": "Adjektive und Adverbien",
       "S": "Sonstige Wortarten und Ausdrücke"}


def rows(name, n):
    out = []
    for line in open(os.path.join(here, name), encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        f = [x.strip() for x in line.split("|")]
        if len(f) != n:
            sys.exit(f"{name}: {len(f)} fields: {line}")
        out.append(f)
    return out


# remove an earlier run
d["vocabulary"] = [v for v in d["vocabulary"] if not v["id"].startswith("WL-")]
for l in d["lessons"]:
    voc = l.get("vocabulary")
    if voc:
        voc["newIds"] = [i for i in voc["newIds"] if not i.startswith("WL-")]
        voc["count"] = len(voc["newIds"])
known = {v["lemma"] for v in d["vocabulary"]}

entries = []


def base(lid, lemma, pos, fa, defin, exde, exfa):
    if lid not in L or L[lid]["status"] != "written":
        sys.exit(f"{lemma}: lesson {lid} missing")
    if lemma in known:
        sys.exit(f"{lemma}: already in the course")
    known.add(lemma)
    return {"id": f"WL-{len(entries) + 1:04d}", "lemma": lemma, "pos": pos, "category": CAT[pos], "lessonId": lid,
            "termId": L[lid]["termId"], "cefr": L[lid]["cefr"], "definitionDe": defin, "glossFa": fa,
            "example": {"de": exde, "fa": exfa}, "collocations": [], "source": "wortliste"}


for lid, lemma, art, plural, fa, defin, exde, exfa in rows("nouns.psv", 8):
    e = base(lid, lemma, "N", fa, defin, exde, exfa)
    if art == "der/die":   # nominalised adjective (der/die Verwandte)
        e.update(article="der", gender="maskulin", note="auch: die " + lemma + " (Frau); ein Verwandter / eine Verwandte")
    elif art in GENDER:
        e.update(article=art, gender=GENDER[art])
    else:
        sys.exit(f"{lemma}: article {art}")
    if plural and plural != "—":
        e["plural"] = plural
    else:
        e["note"] = (e.get("note", "") + " nur Singular").strip()
    entries.append(e)

for lid, lemma, p3, pret, part, aux, flags, gov, fa, defin, exde, exfa, coll in rows("verbs.psv", 13):
    e = base(lid, lemma, "V", fa, defin, exde, exfa)
    e.update(present3sg=p3, preterite=pret, participleII=part, auxiliary=aux, government=gov,
             verbFlags=[f for f in flags.split(",") if f], collocations=[c for c in coll.split(";") if c])
    entries.append(e)

for lid, lemma, pos, comp, fa, defin, exde, exfa in rows("adjectives.psv", 8):
    e = base(lid, lemma, pos, fa, defin, exde, exfa)
    if pos == "A" and comp != "—":
        e["comparative"] = comp
    elif pos == "D":
        e["kind"] = comp
    elif pos == "S":
        e["subtype"] = comp
    entries.append(e)

for e in entries:
    voc = L[e["lessonId"]].setdefault("vocabulary", {"newIds": [], "count": 0})
    voc["newIds"].append(e["id"])
    voc["count"] = len(voc["newIds"])
d["vocabulary"].extend(entries)

# CEFR can-do statements -----------------------------------------------------------------------
cando = {}
for lid, skill, scale, de, fa in rows(os.path.join("..", "cando", "cando_a1a2.psv"), 5):
    if lid not in L:
        sys.exit(f"can-do: lesson {lid} missing")
    if skill not in ("Hören", "Lesen", "Schreiben", "Sprechen", "Interaktion"):
        sys.exit(f"can-do: skill {skill}")
    cando.setdefault(lid, []).append({"skill": skill, "scale": scale, "de": de, "fa": fa})
for l in d["lessons"]:
    if l["termId"].startswith(("A1", "A2")) and l["status"] == "written":
        if l["id"] not in cando:
            sys.exit(f"can-do missing for {l['id']}")
        l["canDo"] = cando[l["id"]]

# substitution items whose meaning was wrong ----------------------------------------------------
# (the grammar was right, the sentence was not: "Ich rufe dich an, wenn ich Hunger habe")
SUB_FIX = {   # item id -> new cue (the frame of the block stays)
    "A1.2-L13-sub-1-3": "gereist", "A1.2-L13-sub-1-4": "gekommen",
    "A1.2-L15-sub-3-4": "Mit fünf Jahren", "A1.2-L17-sub-2-4": "Darum",
    "A1.2-L19-sub-4-3": "die Aufgabe erledigt", "A1.2-L19-sub-4-4": "das Gehalt bekommen",
    "A2.1-L01-sub-2-2": "die Tasche", "A2.1-L08-sub-1-2": "Neuigkeiten", "A2.1-L08-sub-1-3": "die Adresse",
    "A2.1-L08-sub-3-3": "Hausordnung", "A2.1-L08-sub-3-4": "Ampel", "A2.1-L11-sub-2-3": "untersuchte",
    "A2.1-L12-sub-2-4": "Arme", "A2.1-L12-sub-3-4": "Auge", "A2.1-L18-sub-2-4": "abzufahren",
    "A2.2-L08-sub-2-4": "aufgestanden", "A2.2-L08-sub-4-4": "nicht mehr erreicht hatte",
    "A2.2-L10-sub-1-4": "das Angebot", "A2.2-L13-sub-1-3": "erst", "A2.2-L13-sub-3-2": "nur wenig",
    "A2.2-L13-sub-3-4": "doch", "A2.2-L13-sub-4-4": "immer noch", "A2.2-L16-sub-4-4": "jeden",
    "A2.2-L17-sub-3-4": "per", "A2.2-L14-sub-4-4": "einen Brief zu schreiben",
}
SUB_DROP = {"A1.1-L06-sub-4-3", "A1.1-L06-sub-4-4", "A1.1-L18-sub-4-3", "A1.1-L18-sub-4-4", "A1.2-L01-sub-2-2",
            "A1.2-L01-sub-2-4", "A1.2-L04-sub-1-4", "A1.2-L10-sub-4-2", "A1.2-L10-sub-4-4", "A2.2-L16-sub-2-3",
            "A2.2-L17-sub-2-3", "A2.2-L17-sub-2-4"}
SUB_FRAME = {"A1.1-L06-sub-3": ("___ gehe ich ins Kino.", ["Heute", "Morgen", "Am Sonntag", "Dann"])}


def sub_item(old, frame, cue):
    if frame.count("___") != 1:
        sys.exit(f"{old['id']}: frame {frame}")
    ans = frame.replace("___", cue)
    toks = [t.lower() for t in re.findall(r"[\wäöüÄÖÜß]+", ans)]
    it = dict(old)
    it.update(prompt=frame.replace("___", f"[{cue}]"), cue=cue,
              answer={"primary": ans, "alternatives": [], "alternativesOrigin": "none", "keywords": [], "tokens": toks})
    return it


done = set()
for l in d["lessons"]:
    for b in (l.get("exercises") or {}).get("substitution", []):
        if b["id"] in SUB_FRAME:
            frame, cues = SUB_FRAME[b["id"]]
            tpl = b["items"][0]
            b["frame"] = frame
            b["items"] = [sub_item(dict(tpl, id=f"{b['id']}-{i}"), frame, c) for i, c in enumerate(cues, 1)]
            done.add(b["id"])
        keep = []
        for it in b["items"]:
            if it["id"] in SUB_DROP:
                done.add(it["id"])
                continue
            if it["id"] in SUB_FIX:
                it = sub_item(it, b["frame"], SUB_FIX[it["id"]])
                done.add(it["id"])
            keep.append(it)
        b["items"] = keep
missing = (set(SUB_FIX) | SUB_DROP | set(SUB_FRAME)) - done
if missing and not all(i in done for i in SUB_FIX):   # second run: dropped ids are gone already
    sys.exit(f"substitution ids not found: {sorted(missing)}")

lessons = sorted({e["lessonId"] for e in entries})
d["content"]["changelog"] = [c for c in d["content"]["changelog"] if c["version"] != "1.0.5"]
d["content"]["changelog"].append({"version": "1.0.5", "date": "2026-12-06", "changes": [
    f"{len(entries)} words of the official A1/A2 word lists that were missing (Herr, Polizei, Wörterbuch, beschreiben, natürlich …), "
    f"in {len(lessons)} lessons, with word list, word drill and review",
    f"{len(SUB_FIX) + len(SUB_DROP) + 4} substitution sentences with a wrong meaning corrected or removed",
    f"{sum(map(len, cando.values()))} CEFR can-do statements (Ich kann …) for the {len(cando)} A1–A2 lessons"]})
d["content"]["contentVersion"] = "1.0.5"
json.dump(d, open(dst, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(entries), "entries in", len(lessons), "lessons")
