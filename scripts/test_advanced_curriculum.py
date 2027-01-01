import copy
import unittest
from advanced_curriculum import validate_grammar, validate_kanji, validate_vocabulary


def sample_grammar():
    return {
        "meta": {"jlpt_level": "N4", "lesson_count": 1},
        "lessons": [{
            "id": "grammar:n4:1", "level": "N4",
            "title": "Before doing", "pattern": "前に", "category": "Time",
            "explanation": "An action that occurs before another action.",
            "examples": [
                {"jp": "寝る前に歯を磨く。", "en": "I brush my teeth before bed.", "romaji": "Neru mae ni ha o migaku."},
                {"jp": "出かける前に鍵を確認する。", "en": "I check my keys before going out.", "romaji": "Dekakeru mae ni kagi o kakunin suru."},
            ],
            "quiz": [
                {"id": i, "type": "mc_usage", "question_en": f"Question {i}", "choices": ["前に", "後で"],
                 "choices_raw": ["前に", "後で"], "answer": "前に", "answer_raw": "前に"}
                for i in range(1, 4)
            ],
        }],
    }


class AdvancedCurriculumValidation(unittest.TestCase):
    def test_grammar_valid_and_invalid_mutations(self):
        original = sample_grammar()
        self.assertEqual(validate_grammar(original, "N4")[:3], (1, 2, 3))
        for mutation in (
            lambda p: p["meta"].update(lesson_count=0),
            lambda p: p["lessons"][0].update(id="1"),
            lambda p: p["lessons"][0].update(level="N3"),
            lambda p: p["lessons"][0]["examples"][0].update(jp="～"),
            lambda p: p["lessons"][0]["quiz"][0].update(answer_raw="後で"),
            lambda p: p["lessons"][0]["quiz"][0].update(choices=["前に", "前に"]),
            lambda p: p["lessons"][0]["quiz"].pop(),
        ):
            changed = copy.deepcopy(original)
            mutation(changed)
            with self.assertRaises(ValueError):
                validate_grammar(changed, "N4")

    def test_vocabulary_names_and_duplicate_keys(self):
        row = {"id": "vocab:n4:1", "level": "N4", "word": "経験", "reading": "けいけん", "meaning_en": "experience"}
        pack = {"level": "N4", "vocabulary": [row]}
        self.assertEqual(validate_vocabulary(pack, "N4")[0], 1)
        pack["vocabulary"].append(dict(row, id="vocab:n4:2"))
        with self.assertRaises(ValueError):
            validate_vocabulary(pack, "N4")

    def test_kanji_stroke_integrity(self):
        row = {"id": "kanji:n4:1", "kanji": "二", "onyomi": "ニ", "kunyomi": "ふた",
               "meaning_en": "two", "group_id": "one", "group_name": "One", "stroke_count": 2,
               "strokes": ["M10,20L30,20", "M10,50L90,50"]}
        pack = {"level": "N4", "meta": {"entry_count": 1, "viewbox_size": 109}, "kanji": [row]}
        self.assertEqual(validate_kanji(pack, "N4")[0], 1)
        row["strokes"][0] = "javascript:example"
        with self.assertRaises(ValueError):
            validate_kanji(pack, "N4")
        row["strokes"].pop()
        with self.assertRaises(ValueError):
            validate_kanji(pack, "N4")


if __name__ == "__main__":
    unittest.main()
