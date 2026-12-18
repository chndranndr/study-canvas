"""Closed input contracts for the reviewed N5 curriculum."""
from datetime import date
import re


def require(condition, message):
    if not condition:
        raise ValueError(message)


def fields(obj, path, required, optional=""):
    require(isinstance(obj, dict), f"{path}: expected object")
    missing = set(required.split()) - obj.keys()
    extra = obj.keys() - set((required + " " + optional).split())
    require(not missing and not extra, f"{path}: missing {sorted(missing)}, unexpected {sorted(extra)}")


def text(value, path, pattern=None):
    require(isinstance(value, str) and value and value == value.strip() and value.replace("　", " ").isprintable(),
            f"{path}: expected nonblank text without surrounding whitespace")
    if pattern:
        require(re.fullmatch(pattern, value), f"{path}: invalid syntax {value!r}")


def sequence(value, path, size=None):
    require(isinstance(value, list) and (size is None or len(value) == size), f"{path}: invalid array")


def strings(values, path, pattern=None, *, allow_empty=False):
    sequence(values, path)
    require(allow_empty or values, f"{path}: empty list")
    for i, item in enumerate(values):
        text(item, f"{path}[{i}]", pattern)
    require(len(set(values)) == len(values), f"{path}: duplicate value")


def unique_object(pairs):
    obj = {}
    for key, value in pairs:
        require(key not in obj, f"Duplicate JSON field {key}")
        obj[key] = value
    return obj


def english(value, path):
    text(value, path, r"[A-Za-zÀ-ÿ]+(?:[ '-][A-Za-zÀ-ÿ]+)*")
    require("counter for" not in value.lower(), f"{path}: dictionary artifact")


QUIZ_TYPES = set("""
    fill_target_form fill_blank fill_conjugation_chunk fill_copula_ending
    mc_target_usage mc_conjugation_time mc_formality_variant mc_masu_conjugation_time
    mc_target_form mc_meaning mc_copula_time mc_order mc_variant_formal_vs_neutral
    mc_reading mc_contrast mc_usage mc_polarity_variant
""".split())


def quiz_schema(quiz, path, index):
    fields(quiz, path, "id type question_en choices choices_raw answer answer_raw",
           "hint_en question_jp sentence_en target_jp")
    require(type(quiz["id"]) is int and quiz["id"] == index, f"{path}.id: expected {index}")
    for key in quiz.keys() - {"id", "choices", "choices_raw"}:
        text(quiz[key], f"{path}.{key}")
    kind = quiz["type"]
    require(kind in QUIZ_TYPES, f"{path}.type: unknown quiz type")
    require(kind.startswith("fill_") == ("question_jp" in quiz), f"{path}.question_jp")
    target = kind in {"mc_order", "mc_formality_variant", "mc_meaning", "mc_reading"}
    require(target == ("target_jp" in quiz), f"{path}.target_jp")
    translated = kind in {"fill_blank", "mc_formality_variant", "mc_polarity_variant"}
    require(translated == ("sentence_en" in quiz), f"{path}.sentence_en")
    if kind in {"mc_conjugation_time", "mc_masu_conjugation_time", "mc_copula_time"}:
        require("hint_en" in quiz, f"{path}.hint_en")
    if kind.startswith("fill_"):
        require(re.search(r"[（(]\s*[)）]|[_＿]", quiz["question_jp"]), f"{path}: missing blank")
    indices = []
    for suffix in ("", "_raw"):
        choices = quiz["choices" + suffix]
        strings(choices, path + ".choices" + suffix)
        answer = quiz["answer" + suffix]
        sizes = {3} if kind == "fill_blank" else {3, 4} if kind == "mc_formality_variant" else {4}
        require(len(choices) in sizes and answer in choices, f"{path}.answer{suffix}")
        indices.append(choices.index(answer))
    require(len(quiz["choices"]) == len(quiz["choices_raw"]) and indices[0] == indices[1],
            f"{path}: displayed and plain answers disagree")


def grammar_schema(data, level):
    fields(data, "grammar", "meta lessons")
    meta = data["meta"]
    fields(meta, "meta", "created enriched jlpt_level lesson_count notes review_sources reviewed reviewed_at")
    for key in ("created", "reviewed_at"):
        text(meta[key], key, r"\d{4}-\d\d-\d\d")
        date.fromisoformat(meta[key])
    require(meta["reviewed"] is True and meta["enriched"] is True, "Unreviewed grammar")
    require(meta["jlpt_level"] == level.upper() and type(meta["lesson_count"]) is int, "Invalid meta")
    for key in ("notes", "review_sources"):
        strings(meta[key], key)
    sequence(data["lessons"], "lessons", meta["lesson_count"])
    for i, lesson in enumerate(data["lessons"], 1):
        path = f"lesson {i}"
        fields(lesson, path, "category defects examples explanation graded id level pattern quiz title")
        require(lesson["graded"] is True and lesson["defects"] == [], f"{path}: not ready")
        require(lesson["id"] == f"grammar:{level}:{i}" and lesson["level"] == level.upper(), path)
        for key in ("category", "explanation", "pattern", "title"):
            text(lesson[key], path + "." + key)
        sequence(lesson["examples"], path + ".examples", 4)
        for example in lesson["examples"]:
            fields(example, path + ".example", "jp en romaji")
            for key, value in example.items():
                text(value, path + ".example." + key)
            require(re.search("[ぁ-ゖァ-ヶ一-龯]", example["jp"]), f"{path}: expected Japanese example")
        require(len({e["jp"] for e in lesson["examples"]}) == 4, f"{path}: duplicate example")
        sequence(lesson["quiz"], path + ".quiz", 3)
        for j, quiz in enumerate(lesson["quiz"], 1):
            quiz_schema(quiz, f"{path}.quiz[{j}]", j)


def vocabulary_schema(data, level):
    fields(data, "vocabulary", "categories")
    sequence(data["categories"], "categories", 4)
    for category, name in zip(data["categories"], ("numbers", "nouns", "verbs", "adjectives")):
        fields(category, name, "id name entries")
        require(category["id"] == name and category["name"] == name.title(), name)
        sequence(category["entries"], name)
        require(category["entries"], f"{name}: empty")
        for i, row in enumerate(category["entries"]):
            path = f"{name}[{i}]"
            required = "id kana kanji meaning romaji"
            if name in ("verbs", "adjectives"):
                required += " pos conjugationClass"
            fields(row, path, required, "kanaVariants romajiVariants")
            for key in required.split():
                text(row[key], path + "." + key)
            word, kana = row["kanji"], row["kana"]
            text(word, path + ".kanji", "～?[ぁ-ゖァ-ヶー一-龯々]+")
            text(kana, path + ".kana", "～?[ぁ-ゖァ-ヶー]+")
            require(row["id"] == f"vocab:{level}:{word}|{kana}", f"{path}: stale ID")
            if "pos" in row:
                kind = row["conjugationClass"]
                endings = {"godan": "うくぐすつぬぶむる", "ichidan": "る", "irregular": None}
                if name == "adjectives":
                    endings = {"i": "い", "na": None}
                require(row["pos"] == name[:-1] and kind in endings, f"{path}: incompatible POS/class")
                if kind == "irregular":
                    require(word in {"する", "来る", "コピーする", "勉強", "掃除"}, path)
                elif endings[kind]:
                    require(word[-1] == kana[-1] and word[-1] in endings[kind], f"{path}: wrong ending")
            if "kanaVariants" in row:
                strings(row["kanaVariants"], path + ".kanaVariants", "～?[ぁ-ゖァ-ヶー]+")
                require(kana in row["kanaVariants"], path)
            if "romajiVariants" in row:
                strings(row["romajiVariants"], path + ".romajiVariants")
                require(len(row["romajiVariants"]) == len(row.get("kanaVariants", [])), path)


def lexicon_schema(lex):
    fields(lex, "lexicon", "pools gloss variants skills pathPhrases")
    for key, value in lex.items():
        require(isinstance(value, dict) and value, f"lexicon.{key}: expected nonempty map")
    for name, members in lex["pools"].items():
        text(name, "pool name", "[a-z][a-z_]*")
        strings(members, name)
    for name, tag in (("skills", "skill"), ("pathPhrases", "path")):
        require(set(lex[name]) == set(lex["pools"][tag]), f"{name}: incomplete or extra gloss")
    for name in ("gloss", "skills", "pathPhrases"):
        for word, value in lex[name].items():
            english(value, f"{name}.{word}")
    for word, readings in lex["variants"].items():
        require(word in lex["gloss"], f"Unknown variant {word}")
        strings(readings, word, "[ぁ-ゖァ-ヶー]+")


def template_schema(pack, level):
    fields(pack, "pack", "level templates")
    require(pack["level"] == level.upper(), "Wrong template level")
    sequence(pack["templates"], "templates")
    for i, row in enumerate(pack["templates"], 1):
        path = f"template {i}"
        fields(row, path, "lessonId pattern slots japanese english variants")
        for key in ("lessonId", "pattern", "japanese", "english"):
            text(row[key], f"{path}.{key}")
        slots = row["slots"]
        require(isinstance(slots, dict) and len(slots) in (1, 2, 3)
                and set(slots) == set("abc"[:len(slots)]), f"{path}.slots")
        for tag in slots.values():
            text(tag, path + ".tag", "[a-z][a-z_]*")
        strings(row["variants"], path + ".variants", allow_empty=True)
        require(row["japanese"] not in row["variants"], f"{path}: redundant variant")
