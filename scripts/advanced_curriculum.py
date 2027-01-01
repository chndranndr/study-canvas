"""Validate authored JLPT-oriented packs and synchronize their Android asset mirrors.

N5 keeps its existing reviewed-source compiler; higher-level curated content
uses authored, deterministic answer keys (not generated sentence templates).
"""
from __future__ import annotations

import argparse
from collections import Counter
import json
from pathlib import Path
import re
import sys

from curriculum_schema import require, text, unique_object

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "data"
ASSETS = ROOT / "android/app/src/main/assets/content"
LEVELS = ("N4", "N3", "N2", "N1")
JAPANESE = re.compile(r"[ぁ-ゖァ-ヺ一-龯々]")
KANJI = re.compile(r"[一-龯㐀-䶿]")
SVG_PATH = re.compile(r"[Mm][0-9., +\-eEac h l m q s t v z A C H L M Q S T V Z]+", re.ASCII)


def read(path: Path):
    return json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique_object)


def entries(value, path, minimum=1):
    require(isinstance(value, list) and len(value) >= minimum, f"{path}: too few entries")
    return value


def unique(items, path):
    require(len(items) == len(set(items)), f"{path}: duplicate values")


def string(obj, key, path):
    value = obj.get(key)
    text(value, f"{path}.{key}")
    return value


def validate_grammar(pack, level):
    path = f"{level} grammar"
    meta = pack["meta"]
    require(meta["jlpt_level"] == level, f"{path}: incorrect metadata level")
    lessons = entries(pack["lessons"], path)
    require(meta["lesson_count"] == len(lessons), f"{path}: incorrect lesson count")
    ids, patterns = [], []
    example_count = quiz_count = 0
    answer_positions = Counter()
    for lesson in lessons:
        id_ = string(lesson, "id", path)
        require(re.fullmatch(f"grammar:{level.lower()}:[A-Za-z0-9_-]+", id_), f"{path}: invalid id {id_}")
        ids.append(id_)
        require(lesson["level"] == level, f"{id_}: incorrect level")
        for key in ("title", "category", "pattern", "explanation"):
            string(lesson, key, id_)
        patterns.append(lesson["pattern"])
        examples = entries(lesson["examples"], f"{id_}.examples", 2)
        example_count += len(examples)
        for example in examples:
            jp = string(example, "jp", id_)
            require(JAPANESE.search(jp), f"{id_}: example lacks Japanese")
            require(not re.search(r"[～〜]|\{[^}]+\}", jp), f"{id_}: uninstantiated example")
            for key in ("en", "romaji"):
                string(example, key, id_)
        unique([e["jp"] for e in examples], f"{id_}.examples")
        quizzes = entries(lesson["quiz"], f"{id_}.quiz", 3)
        quiz_count += len(quizzes)
        unique([q["id"] for q in quizzes], f"{id_}.quiz IDs")
        for q in quizzes:
            loc = f"{id_}.quiz.{q['id']}"
            require(type(q["id"]) is int and q["id"] > 0, f"{loc}: invalid quiz id")
            for key in ("type", "question_en"):
                string(q, key, loc)
            if "question_jp" in q:
                string(q, "question_jp", loc)
            choices = entries(q["choices"], loc, 2)
            plain = entries(q["choices_raw"], loc, 2)
            for group in (choices, plain):
                for choice in group:
                    text(choice, loc)
                unique(group, loc)
            require(len(choices) == len(plain), f"{loc}: mismatching choice lengths")
            answer, raw = string(q, "answer", loc), string(q, "answer_raw", loc)
            require(answer in choices and raw in plain, f"{loc}: answer outside choices")
            require(choices.index(answer) == plain.index(raw), f"{loc}: answer index mismatch")
            answer_positions[choices.index(answer)] += 1
    unique(ids, path)
    unique(patterns, f"{path}: patterns")
    if quiz_count >= 20:
        require(max(answer_positions.values()) <= quiz_count * 0.5, f"{path}: biased answer positions {dict(answer_positions)}")
    return len(lessons), example_count, quiz_count, ids


def validate_vocabulary(pack, level):
    path = f"{level} vocabulary"
    require(pack["level"] == level, f"{path}: incorrect level")
    rows = entries(pack["vocabulary"], path)
    ids, words = [], []
    for row in rows:
        id_ = string(row, "id", path)
        require(row.get("level", level) == level, f"{id_}: incorrect level")
        ids.append(id_)
        word, reading = string(row, "word", id_), string(row, "reading", id_)
        require(JAPANESE.search(word) and JAPANESE.search(reading), f"{id_}: missing Japanese")
        string(row, "meaning_en", id_)
        words.append((word, reading))
    unique(ids, path)
    unique(words, path)
    return len(rows), ids


def validate_kanji(pack, level):
    path = f"{level} kanji"
    require(pack["level"] == level, f"{path}: incorrect level")
    rows = entries(pack["kanji"], path)
    require(pack["meta"]["entry_count"] == len(rows), f"{path}: bad entry count")
    require(pack["meta"]["viewbox_size"] == 109, f"{path}: unexpected viewbox")
    ids, characters = [], []
    for row in rows:
        id_ = string(row, "id", path)
        require(row.get("level", level) == level, f"{id_}: incorrect level")
        ids.append(id_)
        character = string(row, "kanji", id_)
        require(KANJI.fullmatch(character), f"{id_}: invalid kanji")
        characters.append(character)
        for key in ("group_id", "group_name", "meaning_en"):
            string(row, key, id_)
        require(row.get("onyomi", "").strip() or row.get("kunyomi", "").strip(), f"{id_}: missing readings")
        strokes = entries(row["strokes"], f"{id_}.strokes")
        require(type(row["stroke_count"]) is int and len(strokes) == row["stroke_count"], f"{id_}: stroke count mismatch")
        for stroke in strokes:
            require(isinstance(stroke, str) and SVG_PATH.fullmatch(stroke), f"{id_}: invalid SVG path")
    unique(ids, path)
    unique(characters, path)
    return len(rows), ids


def sync_all(verify, data=DATA, assets=ASSETS):
    grammar_ids, vocab_ids, kanji_ids = [], [], []
    counts = {}
    files = []
    for level in ("N5", *LEVELS):
        if level == "N5":
            grammar_ids.extend(r["id"] for r in read(data / "grammar_n5.json")["lessons"])
            vocab_ids.extend(r["id"] for r in read(data / "vocabulary_n5.json")["vocabulary"])
            kanji_ids.extend(r["id"] for r in read(data / "kanji_n5.json")["kanji"])
            continue
        suffix = level.lower()
        grammar = f"grammar_{suffix}.json"
        vocab = f"vocabulary_{suffix}.json"
        kanji = f"kanji_{suffix}.json"
        lessons, examples, quizzes, ids = validate_grammar(read(data / grammar), level)
        grammar_ids.extend(ids)
        words, ids = validate_vocabulary(read(data / vocab), level)
        vocab_ids.extend(ids)
        chars, ids = validate_kanji(read(data / kanji), level)
        kanji_ids.extend(ids)
        counts[level] = dict(lessons=lessons, examples=examples, quizzes=quizzes, vocabulary=words, kanji=chars)
        files.extend((grammar, vocab, kanji))
    unique(grammar_ids, "all grammar IDs")
    unique(vocab_ids, "all vocabulary IDs")
    unique(kanji_ids, "all kanji IDs")
    # Validate all source files before writing any generated asset.
    for name in files:
        source = (data / name).read_bytes()
        dest = assets / name
        if verify:
            require(dest.read_bytes() == source, f"Asset drift: {name}")
        else:
            dest.write_bytes(source)
    return counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", action="store_true")
    args = parser.parse_args()
    try:
        print(json.dumps(sync_all(args.verify), indent=2))
    except (KeyError, ValueError, TypeError, OSError) as exc:
        sys.exit(f"Advanced curriculum error: {exc}")


if __name__ == "__main__":
    main()
