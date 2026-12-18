"""Compile the reviewed N5 pack. Only reviewed entries may fill sentence slots."""
import argparse
import itertools
import json
from pathlib import Path
import re
import sys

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
    **{word: ["portable"] for word in "買う 借りる 使う 売る 持つ".split()},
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


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read(name, level):
    return json.loads((DATA / "raw" / f"{name}_{level}.json").read_text(encoding="utf8"))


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


def gloss(base, pos):
    require(base.strip() and not re.search(r"--|;|～|counter for|[(){}]", base, re.I), base)
    result = {"base": base, "article": "an" if re.match(r"[aeiou]", base, re.I)
              and not base.startswith("uni") else "a"}
    if pos == "verb":
        third, past, gerund = VERBS.get(base, (base + "s", base.removesuffix("e") + "ed",
                                              base.removesuffix("e") + "ing"))
        result.update(thirdSingular=third, past=past, gerund=gerund)
    elif pos == "noun":
        plural = {"child": "children", "knife": "knives", "shelf": "shelves",
                  "bookshelf": "bookshelves", "leaf": "leaves"}.get(base)
        if not plural:
            plural = base[:-1] + "ies" if re.search("[^aeiou]y$", base) else (
                base + "es" if base.endswith(("s", "x", "ch", "sh")) else base + "s")
        result.update(singular=base, plural=plural,
                      article="an" if re.match(r"[aeiou]", base, re.I) and not base.startswith("uni") else "a")
    return result


def vocabulary(level):
    lex = read("lexicon", level)
    tags = {}
    for tag, group in lex["pools"].items():
        require(tag and group and len(set(group)) == len(group), tag)
        for word in group:
            tags.setdefault(word, []).append(tag)
    require(set(tags) == set(lex["gloss"]), "Incomplete reviewed glosses")
    rows = []
    for category in read("vocabulary", level)["categories"]:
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
            row = dict(id=f"vocab-{LEGACY.index(word)+1}" if level == "n5" and word in LEGACY else raw["id"],
                       level=level.upper(), word=word, reading=kana, meaning_en=raw["meaning"],
                       pos=pos, inflectionClass=kind, usableInTemplates=eligible,
                       semanticTags=tags.get(word, []), kanaVariants=lex.get("variants", {}).get(word, []))
            if eligible:
                row["glossEn"] = gloss(lex["gloss"][word], pos)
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


def compile_pack(level):
    vocab = vocabulary(level)
    grammar = read("grammar", level)
    lessons = grammar["lessons"]
    pack = read("grammar_templates", level)
    require(pack["level"] == level.upper() == grammar["meta"]["jlpt_level"], level)
    require(len(lessons) == len(pack["templates"]) == grammar["meta"]["lesson_count"], level)
    if level == "n5":
        require(len(lessons) == 72, "Expected 72 lessons")
    eligible = {r["word"]: r for r in vocab["vocabulary"] if r["usableInTemplates"]}
    for i, (lesson, template) in enumerate(zip(lessons, pack["templates"]), 1):
        require(lesson["id"] == f"grammar:{level}:{i}" and not lesson.pop("defects"), i)
        lesson.pop("graded", None)
        lesson["id"] = str(i) if level == "n5" else f"{level}:{i}"
        require(lesson["id"] == template["lessonId"] and lesson["level"] == level.upper()
                and lesson["pattern"] == template["pattern"] and lesson["examples"] and lesson["quiz"], i)
        require(all(lesson[k].strip() for k in ("title", "pattern", "category", "explanation")), i)
        require(len(lesson["examples"]) == 4 and len(lesson["quiz"]) == 3, i)
        for example in lesson["examples"]:
            require(all(example[k].strip() for k in ("jp", "romaji", "en")), i)
        for quiz in lesson["quiz"]:
            require(quiz["question_en"].strip() and quiz["answer"] in quiz["choices"]
                    and quiz["answer_raw"] in quiz["choices_raw"], (i, quiz["id"]))
        slots = template["slots"]
        domains = {key: [w for w, r in eligible.items() if tag in r["semanticTags"]]
                   for key, tag in slots.items()}
        for text in [template["japanese"], *template["variants"], template["english"]]:
            literals = TOKEN.sub("", text)
            require(text.strip() and not re.search(r"[{}一-龯]", literals), (i, text))
            keys = set()
            for key, form in TOKEN.findall(text):
                if key in slots:
                    keys.add(key)
                else:
                    require(key in eligible and text != template["english"], (i, key))
                require(form in {"", "article", "skill", "path", "dict", "masu_aff", "masu_neg", "masu_past_aff",
                                 "masu_past_neg", "masu_stem", "te", "ta", "naide", "tai_polite",
                                 "volitional_polite", "potential_polite", "polite", "negative", "past",
                                 "past_negative", "attributive", "adverb"}, (i, form))
                if text != template["english"] and form:
                    words = domains[key] if key in domains else [key]
                    for word in words:
                        kind = eligible[word]["inflectionClass"]
                        nominal = kind in {"noun", "na_adj", "i_adj", "i_adj_ii"}
                        if form in {"polite", "negative", "past", "past_negative", "attributive", "adverb"}:
                            require(nominal, (i, word, form))
                        elif form not in {"te", "ta", "dict"}:
                            require(kind.startswith("godan_") or kind in
                                    {"suru_noun", "suru_verb", "kuru_verb", "ichidan"}, (i, word, form))
                if text == template["english"]:
                    require(all((form or "base") in eligible[w]["glossEn"] for w in domains[key]), (i, key))
            require(keys == set(slots), (i, keys))
        count = sum(len(set(combo)) == len(combo) for combo in itertools.product(*domains.values()))
        require(count >= 20, f"Insufficient choices for lesson {i}: {count}")
    return {"grammar": grammar, "vocabulary": vocab, "grammar_templates": pack}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", action="store_true")
    parser.add_argument("--level", choices=["n5"], default="n5")
    args = parser.parse_args()
    for name, content in compile_pack(args.level).items():
        payload = (json.dumps(content, ensure_ascii=False, indent=2) + "\n").encode()
        for root in (DATA, ASSETS):
            path = root / f"{name}_{args.level}.json"
            if args.verify:
                require(path.read_bytes() == payload, f"Curriculum drift: {path}")
            else:
                path.write_bytes(payload)
    print("Verified curriculum" if args.verify else "Built curriculum", args.level)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError) as error:
        sys.exit(f"Curriculum error: {error}")
