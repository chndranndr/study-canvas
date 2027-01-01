"""Rebuild N4–N1 vocabulary from two pinned, attributed upstream files.

Provide local inputs; no network access or dictionary dependency at app runtime.
See docs/advanced-vocabulary.md for input URLs, checksums, attribution and exclusions.
"""
from __future__ import annotations

import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import json
from pathlib import Path
import re
import tarfile
from unicodedata import normalize

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets/content"
CSV_HASH = "810c776c7a72fe9a6860d8629e7f4d3903545808e6cbcff8dde3b52b01800f24"
TGZ_HASH = "d2f07cd5df3115ebdf93475378f1495e55eb514bee869c2ffabb14315eb2301b"
TAG = "3.6.2+20261228215504"
TANOS_REF = "4358f932937ad0232194a36e9f4f875094910c6b"
# These spurious line splits also produced real shorts in the PDF conversion.
OCR_FRAGMENTS = {("アイ", "アイ"), ("ディア", "ディア")}
WRITTEN = re.compile(r"[ぁ-ゖァ-ヺー一-龯々ヵヶ]+")
READING = re.compile(r"[ぁ-ゖァ-ヺー]+")
EXCLUDED_STYLES = {"arch", "obs", "obsc", "vulg", "derog", "sl", "X"}
# Do not teach extracted fragments or unusual senses for a likely different
# intended meaning. A CSV pair has no English context to resolve these cases.
QUARANTINE = {("尤も", "もっとも"), ("東", "あずま")}
# A source-linked, manually disambiguated word/sense. Fail closed if it disappears.
REVIEWED = {
    ("空く", "あく"): ("1586270", 4),
    ("チェック", "チェック"): ("1077550", 2),
    ("いたずら", "いたずら"): ("1151580", 1),
}
LEVELS = ("4", "3", "2", "1")


def verify_hash(path, expected):
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise ValueError(f"Upstream input does not match pinned SHA256: {path.name}")


def allowed(values, item):
    return "*" in values or item in values


def records(tgz):
    with tarfile.open(tgz, "r:gz") as archive:
        stream = archive.extractfile("jmdict-eng-3.6.2.json")
        if stream is None:
            raise ValueError("Missing expected dictionary member")
        # This pinned release puts one word per line. No untrusted archive path is extracted.
        for line in stream:
            if line.startswith(b'{"id":'):
                yield json.loads(line.rstrip().removesuffix(b",").removesuffix(b"]"))


def matches(entry, wanted_by_reading):
    acceptable_spellings = {x["text"] for x in entry["kanji"] if not x["tags"]}
    for kana in entry["kana"]:
        reading = kana["text"]
        if set(kana["tags"]) - {"gikun"} or reading not in wanted_by_reading:
            continue
        for word in wanted_by_reading[reading]:
            if word != reading and (word not in acceptable_spellings
                                    or not allowed(kana["appliesToKanji"], word)):
                continue
            pinned = REVIEWED.get((word, reading))
            if pinned and entry["id"] != pinned[0]:
                continue
            for number, sense in enumerate(entry["sense"], start=1):
                if pinned and number != pinned[1]:
                    continue
                if not allowed(sense["appliesToKana"], reading):
                    continue
                if word == reading:
                    # A kana-only spelling that the source itself selected is
                    # too ambiguous if the dictionary normally writes it in kanji.
                    if entry["kanji"] and "uk" not in sense["misc"]:
                        continue
                    if "*" not in sense["appliesToKanji"]:
                        continue
                elif not allowed(sense["appliesToKanji"], word):
                    continue
                if set(sense["misc"]) & EXCLUDED_STYLES or sense["dialect"]:
                    continue
                # JMdict sometimes puts spelling preferences in prose rather
                # than stagk (e.g. 空く vs 開く). An unrestricted sense is not
                # necessarily appropriate for every heterographic spelling.
                preferred = []
                for info in sense["info"]:
                    if info.startswith(("esp. ", "usu. ")) and re.search(r"[一-龯]", info):
                        preferred.extend(re.findall(r"[一-龯々ぁ-ゖァ-ヺー]+", info))
                explicit_spelling = word in preferred or word in sense["appliesToKanji"]
                if preferred and word != reading and not explicit_spelling and not pinned:
                    continue
                if (word != reading and entry["kanji"] and word != entry["kanji"][0]["text"]
                        and not explicit_spelling and not pinned):
                    continue
                # Do not fall through an excluded archaic primary sense into
                # e.g. an unrelated abbreviation merely to keep an extra row.
                if (number > 1 and not explicit_spelling and not pinned
                        and set(entry["sense"][0]["misc"]) & EXCLUDED_STYLES):
                    continue
                # Use the first applicable neutral sense. Retain two synonyms at most.
                glosses = [g["text"] for g in sense["gloss"]
                           if g["lang"] == "eng" and g["type"] is None]
                if glosses:
                    yield (word, reading), (entry["id"], number, "; ".join(glosses[:2]))
                    break


def payload(text):
    return (json.dumps(text, ensure_ascii=False, indent=2) + "\n").encode("utf8")


def run(table, tgz, verify=False):
    verify_hash(table, CSV_HASH)
    verify_hash(tgz, TGZ_HASH)
    wanted = defaultdict(set)
    levels = {}
    logs = defaultdict(Counter)
    with table.open(newline="", encoding="utf-8-sig") as source:
        for row in sorted(csv.DictReader(source), key=lambda r: int(r["Level"]), reverse=True):
            level = row["Level"]
            if level not in LEVELS:
                continue
            word, reading = (normalize("NFC", row[k].strip()) for k in ("Kanji", "Reading"))
            logs[level]["source_rows"] += 1
            if (word, reading) in QUARANTINE:
                logs[level]["editorially_quarantined"] += 1
                continue
            if (word, reading) in OCR_FRAGMENTS or not WRITTEN.fullmatch(word) or not READING.fullmatch(reading):
                logs[level]["invalid_or_fragment"] += 1
                continue
            if (word, reading) in levels:
                logs[level]["duplicate_pair"] += 1
                continue
            levels[word, reading] = level
            wanted[reading].add(word)
    candidates = defaultdict(set)
    for entry in records(tgz):
        for key, match in matches(entry, wanted):
            candidates[key].add(match)
    n5 = json.loads((ROOT / "data/vocabulary_n5.json").read_text(encoding="utf8"))["vocabulary"]
    existing = {(r["word"], r["reading"]) for r in n5}
    out = defaultdict(list)
    for key, level in levels.items():
        word, reading = key
        found = candidates[key]
        if key in existing:
            logs[level]["already_in_n5"] += 1
        elif len(found) != 1:
            logs[level]["ambiguous" if found else "no_match"] += 1
        else:
            entry_id, sense_number, gloss = next(iter(found))
            out[level].append(dict(id=f"vocab:n{level}:{word}|{reading}", level="N"+level,
                                   word=word, reading=reading, meaning_en=gloss,
                                   jmdict_id=entry_id, sense=sense_number))
    for level in LEVELS:
        rows = sorted(out[level], key=lambda x: (x["reading"], x["word"]))
        if not rows:
            raise ValueError(f"No matches for N{level}")
        counts = logs[level]
        counts["accepted"] = len(rows)
        if sum(x for k,x in counts.items() if k != "source_rows") != counts["source_rows"]:
            raise ValueError(f"Import accounting mismatch N{level}")
        doc = dict(level="N"+level, meta=dict(source=f"Tanos via Bluskyo {TANOS_REF}; JMdict {TAG}",
                   license="CC BY-SA 4.0 (adapted vocabulary data)", credit="Jonathan Waller; James William Breen and EDRDG",
                   source_counts=dict(sorted(counts.items()))), vocabulary=rows)
        content = payload(doc)
        for parent in (ROOT / "data", ASSETS):
            path = parent / f"vocabulary_n{level}.json"
            if verify:
                if path.read_bytes() != content:
                    raise ValueError(f"Out of date: {path}")
            else:
                path.write_bytes(content)
        print(f"N{level}: {dict(counts)}")
    return out


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--csv", type=Path, required=True)
    cli.add_argument("--jmdict-tgz", type=Path, required=True)
    cli.add_argument("--verify", action="store_true")
    opts = cli.parse_args()
    run(opts.csv, opts.jmdict_tgz, opts.verify)
