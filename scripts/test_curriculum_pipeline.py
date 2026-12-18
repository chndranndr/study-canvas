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
