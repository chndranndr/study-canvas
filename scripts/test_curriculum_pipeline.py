"""Regression checks for the same N5 compiler and byte comparison used by --verify."""
import json
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest.mock import patch

import curriculum_pipeline as pipeline


class CurriculumValidationTest(unittest.TestCase):
    def reject(self, name, mutate):
        read = pipeline.read

        def corrupted(source, level):
            data = read(source, level)
            if source == name:
                mutate(data)
            return data

        # Compile before comparing bytes. A drift error alone would mask validation gaps.
        with patch.object(pipeline, "read", corrupted), self.assertRaises(ValueError):
            pipeline.compile_pack("n5")

    def test_quiz_schema(self):
        for key, value in [
            ("type", ""), ("type", "  "), ("type", "unrecognized"), ("type", None),
            ("id", True), ("id", 2), ("question_en", ""), ("hint_en", 123),
            ("choices", "not a list"), ("choices_raw", []), ("question_jp", "unexpected"),
            ("choices", ["a", "b", "a", "c"]), ("answer_raw", "not a choice"), ("extra", "unknown"),
        ]:
            with self.subTest(key=key, value=value):
                self.reject("grammar", lambda data: data["lessons"][0]["quiz"][0].update({key: value}))
        self.reject("grammar", lambda d: d["lessons"][0]["quiz"][0].pop("type"))
        self.reject("grammar", lambda d: d["lessons"][0]["quiz"][1].pop("question_jp"))
        self.reject("grammar", lambda d: d["lessons"][0]["quiz"][0]["choices_raw"].reverse())

    def test_lesson_schema(self):
        for edit in [
            lambda d: d["meta"].update(reviewed=False),
            lambda d: d["meta"].update(lesson_count="72"),
            lambda d: d["lessons"][0].update(graded=1),
            lambda d: d["lessons"][0].update(defects=["unsolved"]),
            lambda d: d["lessons"][0]["examples"][0].update(jp="English only"),
            lambda d: d["lessons"][0]["examples"][0].pop("romaji"),
            lambda d: d["lessons"][0].update(title=""),
            lambda d: d["lessons"][1].update(id="grammar:n5:1"),
        ]:
            with self.subTest(line=edit.__code__.co_firstlineno):
                self.reject("grammar", edit)

    def test_vocabulary_and_glosses(self):
        for key, value in [("pos", "noun"), ("conjugationClass", "unknown"), ("kana", "漢字"),
                           ("id", "vocab:n4:test"), ("romaji", ""), ("meaning", None)]:
            with self.subTest(key=key):
                self.reject("vocabulary", lambda d: d["categories"][2]["entries"][0].update({key: value}))
        for field, word in [("gloss", "本"), ("skills", "料理"), ("pathPhrases", "道")]:
            for dirty in ["", "bad -- text", "bad; gloss", "counter for cups", "～", "bad(", "foo\nbar"]:
                with self.subTest(field=field, dirty=dirty):
                    self.reject("lexicon", lambda d: d[field].update({word: dirty}))
        self.reject("lexicon", lambda d: d["pools"]["creative_work"].remove("作文"))
        self.reject("lexicon", lambda d: d["pools"]["food"].append("～冊"))
        self.reject("lexicon", lambda d: d["variants"].update({"明日": ["漢字"]}))
        self.reject("lexicon", lambda d: d["pools"].update({"": ["本"]}))

    def test_template_schema_and_domains(self):
        for key, value in [
            ("slots", {}), ("slots", {"a": "unknown", "b": "i_size"}),
            ("variants", [""]), ("variants", "single string"), ("lessonId", 1),
            ("english", "This {a} is {b:te}."), ("japanese", "この{a}は{b:masu_aff}"),
            ("japanese", "この{a}は{missing}"), ("japanese", "この{a}は{b:typo}"),
            ("english", "This {a} is {b} {open."), ("pattern", "wrong lesson"),
        ]:
            with self.subTest(key=key, value=value):
                self.reject("grammar_templates", lambda d: d["templates"][0].update({key: value}))

    def test_both_mirrors_and_corrupt_source(self):
        with tempfile.TemporaryDirectory() as tmp:
            data, assets = Path(tmp) / "data", Path(tmp) / "assets"
            (data / "raw").mkdir(parents=True)
            assets.mkdir()
            for name in ("grammar", "vocabulary", "lexicon", "grammar_templates"):
                shutil.copy(pipeline.DATA / "raw" / f"{name}_n5.json", data / "raw")
            with patch.object(pipeline, "DATA", data), patch.object(pipeline, "ASSETS", assets):
                pipeline.sync("n5", verify=False)
                pipeline.sync("n5", verify=True)
                for path in [*data.glob("*.json"), *assets.glob("*.json")]:
                    with self.subTest(mirror=path):
                        original = path.read_bytes()
                        path.write_bytes(original + b" ")
                        with self.assertRaisesRegex(ValueError, "Curriculum drift"):
                            pipeline.sync("n5", verify=True)
                        path.write_bytes(original)
                source = data / "raw/grammar_n5.json"
                raw = json.loads(source.read_bytes())
                raw["lessons"][0]["quiz"][0]["type"] = ""
                source.write_text(json.dumps(raw), encoding="utf8")
                for verify in (False, True):
                    with self.assertRaisesRegex(ValueError, r"quiz\[1\]\.type"):
                        pipeline.sync("n5", verify)
                source.write_text('{"meta": {}, "meta": {}}', encoding="utf8")
                with self.assertRaisesRegex(ValueError, "Duplicate JSON field"):
                    pipeline.sync("n5", verify=True)


class N5ContentRegressionTest(unittest.TestCase):
    def test_corrected_readings_preserve_published_writing_card_ids(self):
        from hashlib import sha256
        cards = pipeline.vocabulary("n5")["vocabulary"]
        # The ID sequence from the released pack. Progress must survive spelling
        # corrections; the app grades against word/reading, never the opaque ID.
        self.assertEqual("ecc25a376895b2685842cb34e95c6397fe5fc6a5e6bb67e021a532f9260afc82", sha256("\n".join(
            card["id"] for card in cards).encode()).hexdigest())
        by_word = {card["word"]: card for card in cards}
        for word, reading in {"四つ": "よっつ", "六つ": "むっつ", "八つ": "やっつ",
                              "伯父": "おじ", "～人": "～にん"}.items():
            with self.subTest(word=word):
                self.assertEqual(reading, by_word[word]["reading"])
        self.assertNotIn("arm", by_word["足"]["meaning_en"])

    def test_quizzes_give_enough_information_for_the_key(self):
        lessons = pipeline.compile_pack("n5")["grammar"]["lessons"]
        for lesson in lessons:
            for q in lesson["quiz"]:
                if q["type"] in {"mc_copula_time", "mc_masu_conjugation_time"}:
                    self.assertRegex(q["question_en"], r"(nonpast|past) (affirmative|negative)")
                # 7時ぐらい(に) is valid; it cannot be a false choice for ごろ.
                if lesson["id"] == "33" and q["id"] == 1:
                    self.assertEqual("ごろ", q["answer_raw"])
                    self.assertNotIn("ぐらい", q["choices_raw"])
        self.assertIn("topic", lessons[51]["quiz"][2]["question_en"])
        self.assertIn("いっしゅうかん", lessons[32]["examples"][2]["jp"])

    def test_quiz_choices_do_not_give_away_the_answer_position(self):
        from collections import Counter, defaultdict
        positions = defaultdict(Counter)
        for lesson in pipeline.compile_pack("n5")["grammar"]["lessons"]:
            for q in lesson["quiz"]:
                n = len(q["choices_raw"])
                i = q["choices_raw"].index(q["answer_raw"])
                self.assertEqual(q["choices"][i], q["answer"])
                positions[n][i] += 1
        # Previously 210/216 answers were first. Check each question width so
        # hiding one biased group inside another cannot silently pass.
        for n, counts in positions.items():
            self.assertEqual(set(range(n)), set(counts))
            self.assertLess(max(counts.values()), sum(counts.values()) / 2)

    def test_writing_sources_rebuild_both_bundled_mirrors_offline(self):
        import build_writing_data as writing
        from hashlib import sha256
        kanji = json.loads((pipeline.DATA / "kanji_n5.json").read_bytes())
        kana = json.loads((pipeline.DATA / "kana.json").read_bytes())
        rows = kanji["kanji"]
        self.assertEqual(80, len({r["kanji"] for r in rows}))
        self.assertTrue(all(r["stroke_count"] > 0 and r["stroke_count"] == len(r["strokes"]) for r in rows))
        # Ordered SVG paths matched KanjiVG at the pinned revision (not just counts).
        body = "\n".join(r["kanji"] + "\t" + "|".join(r["strokes"]) for r in rows)
        self.assertEqual("a7320516fd60396cef50743c32826a4fa3bf2a3193ecaa4e36134c41b7fba805",
                         sha256(body.encode()).hexdigest())
        seeds = {r["kanji"]: r["strokes"] for r in rows}
        for key in ("hiragana", "katakana", "hiragana_dakuten", "katakana_dakuten"):
            seeds.update({r["character"]: r["strokes"] for r in kana[key]})
        seeds.update(kana["small_kana_strokes"])
        for name, payload in [("kanji_n5", writing.build_kanji_n5(seeds)), ("kana", writing.build_kana(seeds))]:
            target = (json.dumps(payload, ensure_ascii=False, indent=2) + "\n").encode()
            for root in (pipeline.ASSETS, pipeline.DATA):
                self.assertEqual(target, (root / f"{name}.json").read_bytes())
        ki = next(r for r in rows if r["kanji"] == "気")
        self.assertEqual(("キ ケ", ""), (ki["onyomi"], ki["kunyomi"]))
