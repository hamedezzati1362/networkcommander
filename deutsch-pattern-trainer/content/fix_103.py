#!/usr/bin/env python3
"""Content v1.0.3 — practice for the A1–A2 bank patterns that the written lessons did not practise.

Source: content/pattern_bank/supplement_a1a2.psv (one line per item). Each pattern gets one block in
the lesson that introduces it (pattern bank: lessonId):
  typed items  -> exercises.transformation, block "<lesson>-bank-<pattern>"
  choice items -> exercises.controlled,     block "<lesson>-bank-<pattern>-c"
Item ids contain "-bank-<pattern>-", which build_bank.py maps to that pattern explicitly.
Idempotent: existing bank blocks are replaced.

usage: python3 -I content/fix_103.py <course.json> <pattern_bank.json> <out.json>
"""
import json
import os
import re
import sys

src, bank_path, dst = sys.argv[1:4]
d = json.load(open(src, encoding="utf-8"))
bank = {p["id"]: p for p in json.load(open(bank_path, encoding="utf-8"))["patterns"]}
L = {l["id"]: l for l in d["lessons"]}
here = os.path.dirname(os.path.abspath(__file__))

rows = []
for line in open(os.path.join(here, "pattern_bank", "supplement_a1a2.psv"), encoding="utf-8"):
    line = line.rstrip("\n")
    if not line.strip() or line.startswith("#"):
        continue
    f = line.split("|")
    if len(f) != 8:
        sys.exit(f"bad line ({len(f)} fields): {line}")
    rows.append(f)

errors = []
by_pattern = {}
for pid, kind, prompt, cue, answer, alts, options, fb in rows:
    if pid not in bank:
        errors.append(f"unknown pattern {pid}")
        continue
    if kind not in ("t", "c"):
        errors.append(f"{pid}: kind {kind}")
    opts = [o.strip() for o in options.split(";") if o.strip()]
    if kind == "c" and answer not in opts:
        errors.append(f"{pid}: answer '{answer}' not among options {opts}")
    by_pattern.setdefault(pid, []).append((kind, prompt.strip(), cue.strip(), answer.strip(),
                                           [a.strip() for a in alts.split(";") if a.strip()], opts, fb.strip()))
if errors:
    sys.exit("\n".join(errors))


def tokens(s):
    return re.findall(r"[a-zäöüß0-9]+", s.lower())


# remove blocks of an earlier run
for l in d["lessons"]:
    ex = l.get("exercises") or {}
    for k in ("transformation", "controlled"):
        if k in ex:
            ex[k] = [b for b in ex[k] if "-bank-" not in b["id"]]

log = []
for pid, items in by_pattern.items():
    p = bank[pid]
    lesson = L[p["lessonId"]]
    if lesson["status"] != "written":
        sys.exit(f"{pid}: lesson {lesson['id']} is not written")
    ex = lesson.setdefault("exercises", {})
    typed = [i for i in items if i[0] == "t"]
    choice = [i for i in items if i[0] == "c"]
    title = f"الگو: {p['nameFa']}"
    if typed:
        bid = f"{lesson['id']}-bank-{pid}"
        ex.setdefault("transformation", []).append({"id": bid, "title": title, "items": [
            {"id": f"{bid}-{n}", "type": "transformation", "prompt": prompt, "cue": cue or None,
             "answer": {"primary": ans, "alternatives": alts, "alternativesOrigin": "author" if alts else "none",
                        "keywords": [], "tokens": tokens(ans)},
             "topicIds": [p["topicId"]], "feedbackFa": fb or None}
            for n, (_, prompt, cue, ans, alts, _, fb) in enumerate(typed, 1)]})
    if choice:
        bid = f"{lesson['id']}-bank-{pid}-c"
        ex.setdefault("controlled", []).append({"id": bid, "title": title, "items": [
            {"id": f"{bid}-{n}", "type": "single-choice", "prompt": prompt, "options": opts,
             "answer": {"primary": ans, "alternatives": [], "alternativesOrigin": "none", "keywords": []},
             "topicIds": [p["topicId"]], "feedbackFa": fb or None}
            for n, (_, prompt, _, ans, _, opts, fb) in enumerate(choice, 1)]})
    log.append(f"{lesson['id']}: {len(items)} items for bank pattern {pid} ({p['nameFa']})")

# drop None values (the schema has no nulls)
for l in d["lessons"]:
    for k, blocks in (l.get("exercises") or {}).items():
        for b in blocks:
            for it in b.get("items", []):
                for key in [k2 for k2, v in it.items() if v is None]:
                    del it[key]

d["content"]["changelog"] = [c for c in d["content"]["changelog"] if c["version"] != "1.0.3"]
d["content"]["changelog"].append({"version": "1.0.3", "date": "2026-12-06",
                                  "changes": [f"{len(rows)} practice items for {len(by_pattern)} A1–A2 sentence patterns the lessons did not practise"] + log})
d["content"]["contentVersion"] = "1.0.3"
json.dump(d, open(dst, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(f"{len(rows)} items, {len(by_pattern)} patterns")
