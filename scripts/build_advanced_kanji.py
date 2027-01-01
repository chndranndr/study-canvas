"""Rebuild the supplemental kanji writing packs from two read-only pinned checkouts.

Default --verify is fully offline and does not need either upstream checkout.
See docs/advanced-kanji.md. Never generates or renumbers an N5 record.
"""
import argparse
import hashlib
import json
import re
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets/content"
MANIFEST = ROOT / "data/advanced_kanji_manifest.json"
KANJIVG = "9b39713b8901dbd8ac7fc69d27935168e3e44553"
DICTIONARY = "00fd7079c3890f430759536f91aa5e854ec0ca4f"
DICT_SHA256 = "561b72ea9df703c58fae0c68585812e172aaa7611d2fcee6719d55fd2dfd4fa4"
# These are counts of this particular unofficial classification; not test specifications.
COUNTS = {4: 166, 3: 367, 2: 367, 1: 1231}
# Primary Japanese glyph only. A variant must not silently stand in for it.
QUARANTINE = {"衷": (1, 10, 9)}
SVG = "{http://www.w3.org/2000/svg}"


def need(value, reason):
    if not value:
        raise ValueError(reason)


def digest(blob):
    return hashlib.sha256(blob).hexdigest()


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(obj):
    return (json.dumps(obj, ensure_ascii=False, separators=(",", ":")) + "\n").encode("utf-8")


def versioned_checkout(path, expected):
    def git(*args):
        return subprocess.check_output(["git", "-C", str(path), *args], text=True).strip()
    need(git("rev-parse", "HEAD") == expected, f"expected upstream revision {expected}")
    need(not git("status", "--porcelain", "--untracked-files=no"), "upstream checkout modified")


def katakana(text):
    return "".join(chr(ord(c) + 0x60) if "ぁ" <= c <= "ゖ" else c for c in text)


def paths_for(directory, char):
    code = f"{ord(char):05x}"
    svg = ET.parse(directory / f"{code}.svg").getroot()
    need(svg.get("viewBox", "").split() == ["0", "0", "109", "109"], f"{char}: viewBox")
    group = svg.find(f".//{SVG}g[@id='kvg:StrokePaths_{code}']")
    need(group is not None, f"{char}: missing canonical stroke group")
    paths = []
    for index, p in enumerate(group.iter(f"{SVG}path"), 1):
        need(p.get("id") == f"kvg:{code}-s{index}", f"{char}: non-contiguous stroke IDs")
        paths.append(" ".join(p.attrib["d"].split()))
    return paths


def validate(obj, level, occupied):
    """Reject bad identities, incomplete guides, missing readings and unsupported SVG commands."""
    need(obj["level"] == f"N{level}", "level metadata mismatch")
    rows = obj["kanji"]
    need(len(rows) == obj["meta"]["entry_count"] == COUNTS[level], f"N{level}: entry count")
    for row in rows:
        c = row["kanji"]
        need(len(c) == 1 and c not in occupied, f"N{level}: duplicate glyph {c}")
        occupied.add(c)
        need(row["id"] == f"kanji:n{level}:{c}", f"{c}: identity")
        need(row["group_id"] == "practice" and row["group_name"], f"{c}: group")
        need(row["meaning_en"].strip() and (row["onyomi"] or row["kunyomi"]), f"{c}: metadata")
        need(row["stroke_count"] == len(row["strokes"]) > 0, f"{c}: stroke count")
        for path in row["strokes"]:
            # These are the only commands in the pinned source's selected glyphs.
            need(isinstance(path, str) and re.fullmatch(r"[Mm][CcSsMm0-9.,+\- ]+", path), f"{c}: SVG path")
        need(c not in QUARANTINE, f"quarantined glyph {c}")


def build(dictionary, vectors):
    versioned_checkout(dictionary, DICTIONARY)
    versioned_checkout(vectors, KANJIVG)
    dictionary_file = dictionary / "kanji.json"
    need(digest(dictionary_file.read_bytes()) == DICT_SHA256, "dictionary checksum mismatch")
    source = read_json(dictionary_file)
    occupied = {v["kanji"] for v in read_json(ROOT / "data/kanji_n5.json")["kanji"]}
    hashes, quarantined = {}, set()
    for level in COUNTS:
        rows = []
        # Prefer frequent characters; use glyph as a stable tiebreaker. No WaniKani fields used.
        picks = sorted(((c, r) for c, r in source.items() if r["jlpt_new"] == level),
                       key=lambda pair: (pair[1]["freq"] or 1_000_000, pair[0]))
        for c, raw in picks:
            paths = paths_for(vectors / "kanji", c)
            if c in QUARANTINE:
                need((level, raw["strokes"], len(paths)) == QUARANTINE[c], f"{c}: reassess quarantine")
                quarantined.add(c)
                continue
            need(len(paths) == raw["strokes"], f"{c}: stroke count disagrees with dictionary")
            rows.append({
                "id": f"kanji:n{level}:{c}", "kanji": c,
                "onyomi": "、".join(dict.fromkeys(katakana(r) for r in raw["readings_on"])),
                "kunyomi": "、".join(dict.fromkeys(raw["readings_kun"])),
                "meaning_en": "; ".join(dict.fromkeys(raw["meanings"])), "stroke_count": len(paths),
                "group_id": "practice", "group_name": "Writing practice", "strokes": paths,
            })
        obj = {"level": f"N{level}", "meta": {
            "entry_count": len(rows), "viewbox_size": 109,
            "level_policy": "Unofficial Tanos study grouping, not an official syllabus.",
            "sources": "See licenses/kanji/NOTICE.txt in the APK.",
        }, "kanji": rows}
        validate(obj, level, occupied)
        data = write_json(obj)
        name = f"kanji_n{level}.json"
        for out in (ROOT / "data" / name, ASSETS / name):
            out.write_bytes(data)
        hashes[name] = digest(data)
    need(quarantined == QUARANTINE.keys(), "quarantine no longer matches source")
    MANIFEST.write_bytes(write_json({"kanjivg": KANJIVG, "dictionary": DICTIONARY, "sha256": hashes}))


def verify():
    manifest = read_json(MANIFEST)
    need(manifest["kanjivg"] == KANJIVG and manifest["dictionary"] == DICTIONARY, "source pins")
    occupied = {v["kanji"] for v in read_json(ROOT / "data/kanji_n5.json")["kanji"]}
    totals = []
    for level in COUNTS:
        name = f"kanji_n{level}.json"
        data = (ROOT / "data" / name).read_bytes()
        need(data == (ASSETS / name).read_bytes(), f"{name}: Android mirror differs")
        need(digest(data) == manifest["sha256"][name], f"{name}: source manifest mismatch")
        obj = json.loads(data)
        validate(obj, level, occupied)
        totals.append(f"N{level}: {len(obj['kanji'])}")
    print("Kanji writing packs verified: " + ", ".join(totals))


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--verify", action="store_true", help="verify committed packs offline (default)")
    p.add_argument("--kanji-data", type=Path)
    p.add_argument("--kanjivg", type=Path)
    args = p.parse_args()
    if args.kanji_data is not None or args.kanjivg is not None:
        if args.verify or not (args.kanji_data and args.kanjivg):
            p.error("provide both pinned checkouts to rebuild, or just --verify")
        build(args.kanji_data, args.kanjivg)
    verify()
