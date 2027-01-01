"""Compile the reviewed N5 pack. Only reviewed entries may fill sentence slots."""
import argparse
import itertools
import json
from pathlib import Path
import re
import sys

from curriculum_schema import (
    grammar_schema, lexicon_schema, require, template_schema, unique_object, vocabulary_schema,
)

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "data"
ASSETS = ROOT / "android/app/src/main/assets/content"
TOKEN = re.compile(r"\{([^}:]+)(?::([a-z_]+))?\}")
GODAN = dict(zip("うくぐすつぬぶむる", "u ku gu su tsu nu bu mu ru".split()))
SPECIAL = {"行く": "godan_iku", "ある": "godan_aru", "有る": "godan_aru",
           "問う": "godan_tou", "来る": "kuru_verb", "いい": "i_adj_ii",
           "勉強": "suru_noun", "掃除": "suru_noun"}
FRAMES = {
    "読む": ["readable", "script"], "書く": ["script"], "食べる": ["food", "meal"],
    "飲む": ["drink"], "歩く": ["path"], "話す": ["language"], "する": ["activity"],
    "買う": ["portable", "publication"], "売る": ["portable"],
    "借りる": ["reusable"], "使う": ["tool"], "持つ": ["carry"],
}
VERBS = {
    "go": ("goes", "went", "going"), "come": ("comes", "came", "coming"),
    "buy": ("buys", "bought", "buying"), "drink": ("drinks", "drank", "drinking"),
    "read": ("reads", "read", "reading"), "write": ("writes", "wrote", "writing"),
    "eat": ("eats", "ate", "eating"), "sell": ("sells", "sold", "selling"),
    "carry": ("carries", "carried", "carrying"), "do": ("does", "did", "doing"),
    "study": ("studies", "studied", "studying"), "sleep": ("sleeps", "slept", "sleeping"),
    "speak": ("speaks", "spoke", "speaking"), "become": ("becomes", "became", "becoming"),
    "return home": ("returns home", "returned home", "returning home"),
}
LEGACY = "本 水 猫 犬 車 山 川 学校 先生 学生 友達 今日 明日 昨日 時間 食べる 飲む 行く 来る 見る".split()

# Correcting a displayed reading must not orphan an existing learner's Room
# records. These opaque IDs identify the five cards, not accepted answers.
N5_PUBLISHED_IDS = {
    "四つ": "vocab:n5:四つ|よつ", "六つ": "vocab:n5:六つ|むつ",
    "八つ": "vocab:n5:八つ|やつ", "伯父": "vocab:n5:伯父|おじさん",
    "～人": "vocab:n5:～人|～じん",
}


def read(name, level):
    path = DATA / "raw" / f"{name}_{level}.json"
    return json.loads(path.read_text(encoding="utf8"), object_pairs_hook=unique_object)


def classify(word, raw, category):
    if word.startswith("～"):
        return "counter" if category == "numbers" else "affix"
    if word in SPECIAL:
        return SPECIAL[word]
    if word in "ああ もしもし はい いいえ あれ これ それ この その あの ええ さあ じゃあ".split():
        return "expression"
    if word in "もっと ゆっくり 少し もう まだ よく いつも とても 時々 すぐに".split():
        return "adverb"
    kind = raw.get("conjugationClass")
    if kind == "godan":
        return "godan_" + GODAN[word[-1]]
    if kind == "irregular":
        require(word.endswith("する"), word)
        return "suru_verb"
    if kind:
        return {"ichidan": "ichidan", "i": "i_adj", "na": "na_adj"}[kind]
    return "noun"


COUNTABLE = {"portable", "place", "room", "furniture", "readable", "building", "location",
             "alive", "event", "vehicle", "interior", "path", "attribute", "product"}


def gloss(base, pos, tags):
    result = {"base": base}
    countable = pos == "noun" and COUNTABLE.intersection(tags)
    if countable or pos == "adjective":
        result["article"] = "an" if re.match(r"[aeiou]", base, re.I) and not base.startswith("uni") else "a"
    if pos == "verb":
        third, past, gerund = VERBS.get(base, (base + "s", base.removesuffix("e") + "ed",
                                              base.removesuffix("e") + "ing"))
        result.update(thirdSingular=third, past=past, gerund=gerund)
    elif countable:
        plural = {"child": "children", "knife": "knives", "shelf": "shelves",
                  "bookshelf": "bookshelves", "leaf": "leaves"}.get(base)
        if not plural:
            plural = base[:-1] + "ies" if re.search("[^aeiou]y$", base) else (
                base + "es" if base.endswith(("s", "x", "ch", "sh")) else base + "s")
        result.update(singular=base, plural=plural)
    return result


def vocabulary(level):
    lex = read("lexicon", level)
    lexicon_schema(lex)
    source = read("vocabulary", level)
    vocabulary_schema(source, level)
    tags = {}
    for tag, group in lex["pools"].items():
        require(tag and group and len(set(group)) == len(group), tag)
        for word in group:
            tags.setdefault(word, []).append(tag)
    require(set(tags) == set(lex["gloss"]), "Incomplete reviewed glosses")
    for tag, parent in (("reusable", "portable"), ("tool", "portable"), ("carry", "portable"),
                        ("travel_destination", "place"), ("recipient", "person"), ("contrast_food", "food"),
                        ("social_drink", "drink"), ("leisure", "drink")):
        require(set(lex["pools"][tag]) <= set(lex["pools"][parent]), tag)
    rows = []
    for category in source["categories"]:
        for raw in category["entries"]:
            word, kana = raw["kanji"], raw["kana"]
            require(all(raw[k].strip() for k in ("id", "kanji", "kana", "meaning")), word)
            kind = classify(word, raw, category["id"])
            pos = raw.get("pos", kind)
            if kind == "suru_noun":
                pos = "noun"
            eligible = word in tags
            if eligible:
                require(all(re.fullmatch("[ぁ-ゖァ-ヶー]+", v) for v in lex["variants"].get(word, [])), word)
                require(kind not in {"counter", "expression", "affix"} and
                        re.fullmatch("[ぁ-ゖァ-ヶー]+", kana), word)
            card_id = raw["id"]
            if level == "n5":
                card_id = N5_PUBLISHED_IDS.get(word, card_id)
                if word in LEGACY:
                    card_id = f"vocab-{LEGACY.index(word)+1}"
            row = dict(id=card_id,
                       level=level.upper(), word=word, reading=kana, meaning_en=raw["meaning"],
                       pos=pos, inflectionClass=kind, usableInTemplates=eligible,
                       semanticTags=tags.get(word, []), kanaVariants=lex.get("variants", {}).get(word, []))
            if eligible:
                row["glossEn"] = gloss(lex["gloss"][word], pos, tags[word])
                if word in {"目", "耳", "足", "手"}:
                    row["glossEn"].update(singular=lex["gloss"][word][:-1] if word != "足" else "foot",
                                          plural=lex["gloss"][word])
                if word in lex["pathPhrases"]:
                    row["glossEn"]["path"] = lex["pathPhrases"][word]
                if word in lex["skills"]:
                    row["glossEn"]["skill"] = lex["skills"][word]
                if pos == "verb" or kind == "suru_noun":
                    objects = FRAMES.get(word, [])
                    row["verbFrame"] = dict(transitivity="transitive" if objects else "intransitive",
                                            objectParticle="を" if objects else "", allowedObjectTags=objects)
            rows.append(row)
    require(len(rows) == len({r["id"] for r in rows}) == len({r["word"] for r in rows}), "Duplicate word")
    require(set(tags) <= {r["word"] for r in rows}, "Unknown lexeme")
    if level == "n5":
        require(len(rows) == 738, "Expected 738 words")
        rows.sort(key=lambda r: LEGACY.index(r["word"]) if r["word"] in LEGACY else len(LEGACY))
    return dict(level=level.upper(), vocabulary=rows)


def validate_slots(template, eligible):
    lesson = template["lessonId"]
    slots = template["slots"]
    domains = {key: [w for w, row in eligible.items() if tag in row["semanticTags"]]
               for key, tag in slots.items()}
    for key, domain in domains.items():
        require(domain, f"Lesson {lesson}: no eligible words for {key}")
        tag = slots[key]
        expected = {"i_size": "adjective", "na_quality": "adjective", "quality": "adjective",
                    "look": "adjective", "object_action": "verb"}.get(tag, "noun")
        require(tag != "fixed" and all(eligible[w]["pos"] == expected for w in domain),
                f"Lesson {lesson}: incorrect part of speech for {tag}")
        if expected == "adjective":
            kind = "na_adj" if tag == "na_quality" else "i_adj"
            require(all(eligible[w]["inflectionClass"] == kind for w in domain), tag)
    for language, pattern in [("en", template["english"]), ("jp", template["japanese"]),
                              *(("jp", variant) for variant in template["variants"])]:
        literal = TOKEN.sub("", pattern)
        if language == "en":
            require(re.fullmatch(r"[A-Za-zÀ-ÿ ,'.?!-]+", literal) and pattern[-1] in ".?"
                    and not re.search(r"--|counter for|  ", pattern, re.I), (lesson, pattern))
        else:
            require(re.fullmatch("[ぁ-ゖァ-ヶー、]*", literal), (lesson, pattern))
        keys = set()
        for key, form in TOKEN.findall(pattern):
            if key in slots:
                keys.add(key)
            else:
                require(language == "jp" and key in eligible and "fixed" in eligible[key]["semanticTags"],
                        (lesson, key))
            for word in domains.get(key, [key]):
                item = eligible[word]
                if language == "en":
                    require(form in {"", "article", "skill", "path"} and (form or "base") in item["glossEn"],
                            (lesson, word, form))
                    continue
                kind = item["inflectionClass"]
                if form == "hour":
                    require(key == "時" and "{時:hour}" in pattern and "hour" in slots.values(), lesson)
                elif form in {"polite", "negative", "past", "past_negative", "attributive", "adverb"}:
                    require(kind in {"noun", "na_adj", "i_adj", "i_adj_ii"}, (lesson, word, form))
                elif form:
                    require(form in {"dict", "masu_aff", "masu_neg", "masu_past_aff", "masu_past_neg",
                                     "masu_stem", "te", "ta", "naide", "tai_polite", "volitional_polite",
                                     "potential_polite"}, (lesson, word, form))
                    require(kind.startswith("godan_") or kind in {"suru_noun", "suru_verb", "kuru_verb", "ichidan"}
                            or (form == "te" and kind in {"na_adj", "i_adj", "i_adj_ii"}), (lesson, word, form))
        require(keys == set(slots), (lesson, keys))
    count = 0
    for combo in itertools.product(*domains.values()):
        if len(set(combo)) != len(combo):
            continue
        binding = dict(zip(domains, combo))
        if slots.get("b") == "object_action":
            allowed = eligible[binding["b"]]["verbFrame"]["allowedObjectTags"]
            if not set(allowed).intersection(eligible[binding["a"]]["semanticTags"]):
                continue
        count += 1
    require(count >= 20, f"Insufficient choices for lesson {lesson}: {count}")


def compile_pack(level):
    vocab = vocabulary(level)
    grammar = read("grammar", level)
    grammar_schema(grammar, level)
    lessons = grammar["lessons"]
    pack = read("grammar_templates", level)
    template_schema(pack, level)
    require(len(lessons) == len(pack["templates"]) == grammar["meta"]["lesson_count"], level)
    if level == "n5":
        require(len(lessons) == 72, "Expected 72 lessons")
    eligible = {r["word"]: r for r in vocab["vocabulary"] if r["usableInTemplates"]}
    for i, (lesson, template) in enumerate(zip(lessons, pack["templates"]), 1):
        del lesson["defects"], lesson["graded"]
        lesson["id"] = str(i) if level == "n5" else f"{level}:{i}"
        require(lesson["id"] == template["lessonId"] and lesson["pattern"] == template["pattern"],
                f"Template mismatch at lesson {i}")
        validate_slots(template, eligible)
    return {"grammar": grammar, "vocabulary": vocab, "grammar_templates": pack}


def sync(level, verify):
    for name, content in compile_pack(level).items():
        payload = (json.dumps(content, ensure_ascii=False, indent=2) + "\n").encode()
        for root in (DATA, ASSETS):
            path = root / f"{name}_{level}.json"
            if verify:
                require(path.read_bytes() == payload, f"Curriculum drift: {path}")
            else:
                path.write_bytes(payload)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", action="store_true")
    parser.add_argument("--level", choices=["n5"], default="n5")
    args = parser.parse_args()
    sync(args.level, args.verify)
    print("Verified curriculum" if args.verify else "Built curriculum", args.level)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, TypeError) as error:
        sys.exit(f"Curriculum error: {error}".encode("ascii", "backslashreplace").decode())
