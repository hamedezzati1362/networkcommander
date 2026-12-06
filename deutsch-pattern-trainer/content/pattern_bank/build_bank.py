#!/usr/bin/env python3
"""Builds the pattern bank from pattern_bank.src.psv + topics_new.psv.

Outputs
  app/src/main/assets/content/pattern_bank.json - the bank as the app reads it (patterns, new topics,
                         lesson-pattern mapping, item -> pattern mapping)
  docs/Pattern_Bank.md - review table by term and grammar family

Item mapping: every exercise / mastery / error-hunt item of a written lesson is linked, for each of its
grammar topics, to the bank pattern of that topic (introduced at or before the lesson) whose formula
words best match the item's answer. The app derives per-pattern mastery from the answers to these items.

Mapping: each existing lesson pattern (mode = introduced) is compared with the bank patterns of
the topics its lesson introduces or deepens (word overlap of formula + examples). Below the
threshold it is classified as a chunk (communicative phrase, not a sentence structure).

usage: python3 -I content/pattern_bank/build_bank.py app/src/main/assets/content/german_course.content.json
"""
import collections
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
course = json.load(open(sys.argv[1], encoding="utf-8"))
lessons = {l["id"]: l for l in course["lessons"]}
topics = {t["id"]: t for t in course["grammarTopics"]}
families = {f["code"]: f for f in course["grammarFamilies"]}


def rows(name):
    for line in open(os.path.join(HERE, name), encoding="utf-8"):
        line = line.rstrip("\n")
        if line.strip() and not line.startswith("#"):
            yield [c.strip() for c in line.split("|")]


new_topics = {}
for tid, fam, name, pre in rows("topics_new.psv"):
    new_topics[tid] = {"id": tid, "family": fam, "name": name, "prerequisites": [p for p in pre.split(",") if p], "isNew": True}

bank, errors = [], []
for r in rows("pattern_bank.src.psv"):
    if r[0].startswith("##"):
        continue
    if len(r) != 6:
        errors.append(f"bad line: {r}")
        continue
    pid, tid, lesson, formula, example, fa = r
    topic = topics.get(tid) or new_topics.get(tid)
    if not topic:
        errors.append(f"{pid}: unknown topic {tid}")
        continue
    lid = topic.get("introducedIn") if lesson == "=" else lesson
    if lid not in lessons:
        errors.append(f"{pid}: unknown lesson {lid}")
        continue
    bank.append({
        "id": pid, "topicId": tid, "family": topic["family"], "lessonId": lid, "termId": lessons[lid]["termId"],
        "order": lessons[lid]["globalIndex"], "formula": formula,
        "examples": [e.strip() for e in re.split(r"(?<=[.!?])\s+(?=[A-ZÄÖÜ])", example) if e.strip()],
        "nameFa": fa,
    })
ids = [b["id"] for b in bank]
dups = [i for i, n in collections.Counter(ids).items() if n > 1]
if dups:
    errors.append(f"duplicate ids: {dups}")
if errors:
    sys.exit("\n".join(errors))
bank.sort(key=lambda b: (b["order"], b["id"]))

# topics with no pattern at all = gaps
covered = {b["topicId"] for b in bank}
missing_topics = [t for t in topics if t not in covered]

# ---- map existing lesson patterns -------------------------------------------------------------
STOP = set("der die das den dem des ein eine einen einem einer und oder ist sind ich du er sie es wir ihr + / … ( ) nomen verb subjekt".split())


def words(s):
    return {w for w in re.findall(r"[a-zäöüß]+", s.lower()) if w not in STOP and len(w) > 1}


mapping, chunks = [], []
for l in course["lessons"]:
    if l["status"] != "written":
        continue
    g = l.get("grammar") or {}
    cand_topics = set(g.get("introduces", [])) | set(g.get("deepens", []))
    cands = [b for b in bank if b["topicId"] in cand_topics or b["lessonId"] == l["id"]]
    for p in l.get("patterns", []):
        if p.get("mode") != "introduced":
            continue
        pw = words(p.get("formula", "") + " " + " ".join(e.get("de", "") for e in p.get("examples", [])))
        scored = []
        for b in cands:
            bw = words(b["formula"] + " " + " ".join(b["examples"]))
            inter = len(pw & bw)
            if inter:
                scored.append((inter / max(1, min(len(bw), 12)), b["id"]))
        scored.sort(reverse=True)
        best = [i for s, i in scored if s >= 0.25][:2]
        entry = {"lessonPatternId": p["id"], "lessonId": l["id"], "formula": p.get("formula", ""), "bankIds": best}
        (mapping if best else chunks).append(entry)

# ---- map practice items to bank patterns -----------------------------------------------------------
def toks(s):
    return set(re.findall(r"[a-zäöüß]+", s.lower()))


bank_tok = {b["id"]: (toks(b["formula"]), toks(" ".join(b["examples"]))) for b in bank}
by_topic = collections.defaultdict(list)
for b in bank:
    by_topic[b["topicId"]].append(b)


def lesson_items(l):
    ex = l.get("exercises") or {}
    for blocks in ex.values():
        for bl in blocks:
            for it in bl.get("items", []) + bl.get("steps", []):
                yield it["id"], it.get("answer", {}).get("primary", ""), it.get("topicIds", [])
    for p in l.get("patterns", []):
        for it in p.get("transformations", []):
            yield it["id"], it.get("answer", {}).get("primary", ""), it.get("topicIds", [])
    for ce in l.get("commonErrors", []):
        yield ce["id"], ce.get("right", ""), ce.get("topicIds", [])
    for sec in (l.get("mastery") or {}).get("sections", []):
        for it in sec.get("items", []):
            yield it["id"], it.get("answer", {}).get("primary", ""), it.get("topicIds", [])


item_patterns = {}
for l in course["lessons"]:
    if l["status"] != "written":
        continue
    for iid, ans, tids in lesson_items(l):
        m = re.search(r"-bank-([A-Z]+[0-9]+-[0-9]+)-", iid)
        if m and m.group(1) in bank_tok:          # supplement items (fix_103): written for one pattern
            item_patterns[iid] = [m.group(1)]
            continue
        at = toks(ans)
        chosen = []
        for t in tids:
            cands = [b for b in by_topic.get(t, []) if b["order"] <= l["globalIndex"]]
            if not cands:
                continue
            def score(b):
                f, e = bank_tok[b["id"]]
                return (len(f & at) + 0.1 * len(e & at), b["lessonId"] == l["id"], b["order"], b["id"])
            chosen.append(max(cands, key=score)["id"])
        if chosen:
            item_patterns[iid] = sorted(set(chosen))

out = {
    "version": "1.0.0",
    "note": "Sentence-structure patterns of German, A1.1-C1.2. Chunks (fixed phrases) are not counted here.",
    "newTopics": list(new_topics.values()),
    "patterns": bank,
    "lessonPatternMapping": mapping,
    "lessonPatternChunks": chunks,
    "itemPatterns": item_patterns,
}
ROOT = os.path.join(HERE, "..", "..")
json.dump(out, open(os.path.join(ROOT, "app", "src", "main", "assets", "content", "pattern_bank.json"), "w", encoding="utf-8"),
          ensure_ascii=False, separators=(",", ":"))

# ---- review document --------------------------------------------------------------------------
supplemented = collections.Counter(v[0] for k, v in item_patterns.items() if "-bank-" in k)
term_order = [t["id"] for t in sorted(course["terms"], key=lambda t: t["order"])]
by_term = collections.defaultdict(list)
for b in bank:
    by_term[b["termId"]].append(b)
mapped_bank = collections.Counter(i for m in mapping for i in m["bankIds"])

md = ["# Pattern Bank (بانک الگو) v1.0.0", "",
      f"**{len(bank)} الگوی ساختاری** در {len(term_order)} ترم؛ عبارت‌های آماده (chunk) جدا هستند.", "",
      "| ترم | تعداد الگو | با درس‌های نوشته‌شده پوشش داده شده |", "|---|---|---|"]
for t in term_order:
    n = len(by_term[t])
    c = sum(1 for b in by_term[t] if mapped_bank[b["id"]])
    md.append(f"| {t} | {n} | {c if lessons and any(l['termId'] == t and l['status'] == 'written' for l in course['lessons']) else '—'} |")
fam_count = collections.Counter(b["family"] for b in bank)
md += ["", "| خانواده | تعداد |", "|---|---|"]
md += [f"| {families[f]['fa']} ({f}) | {n} |" for f, n in fam_count.most_common()]
md += ["", f"الگوهای فعلی درس‌ها (۴ ترم نوشته‌شده): {len(mapping) + len(chunks)} الگوی جدید → "
       f"{len(mapping)} به بانک وصل شد، {len(chunks)} «عبارت آماده» یا تکرار تشخیص داده شد (فهرست در JSON).", ""]
if missing_topics:
    md += ["مباحثی که هنوز الگو ندارند: " + ", ".join(missing_topics), ""]
md += ["## مباحث جدید (در نقشهٔ گرامر محتوا نبودند)", "", "| شناسه | مبحث |", "|---|---|"]
md += [f"| {t['id']} | {t['name']} |" for t in new_topics.values()]
for t in term_order:
    md += ["", f"## {t}", "", "| شناسه | درس | الگو | مثال | نام |", "|---|---|---|---|---|"]
    for b in by_term[t]:
        mark = "" if mapped_bank[b["id"]] or supplemented[b["id"]] or not any(l["termId"] == t and l["status"] == "written" for l in course["lessons"]) else " ⚠"
        md.append(f"| {b['id']}{mark} | {b['lessonId'].split('-')[-1]} | {b['formula'].replace('|', '/')} | {b['examples'][0]} | {b['nameFa']} |")
md += ["", "⚠ = الگو در بانک هست ولی درس‌های نوشته‌شدهٔ همان ترم آن را تمرین نمی‌دهند (کمبود محتوا)."]
open(os.path.join(ROOT, "docs", "Pattern_Bank.md"), "w", encoding="utf-8").write("\n".join(md) + "\n")

print(f"bank {len(bank)} | per term", {t: len(by_term[t]) for t in term_order})
print(f"lesson patterns mapped {len(mapping)}, chunks {len(chunks)} | topics without pattern {missing_topics}")
practised = collections.Counter(i for v in item_patterns.values() for i in v)
written_bank = [b for b in bank if b["termId"] in ("A1.1", "A1.2", "A2.1", "A2.2")]
print(f"items mapped {len(item_patterns)} | written-term patterns with practice items {sum(1 for b in written_bank if practised[b['id']])}/{len(written_bank)}")
print("written-term bank patterns not practised:", sum(1 for b in bank if b['termId'] in ('A1.1','A1.2','A2.1','A2.2') and not mapped_bank[b['id']] and not supplemented[b['id']]))
