"""Offline pack and integrity regression tests. No network access or Android SDK."""
import json
import unittest
from copy import deepcopy

from build_advanced_kanji import COUNTS, ROOT, validate, verify


class AdvancedKanjiTest(unittest.TestCase):
    def test_all_packs_source_hashes_mirrors_and_n5_disjoint(self):
        verify()

    def test_corrupt_data_rejected(self):
        pack = json.loads((ROOT / "data/kanji_n4.json").read_text(encoding="utf-8"))
        for edit in (
            lambda row: row.update(id="kanji-1"),
            lambda row: row.update(stroke_count=0),
            lambda row: row.update(strokes=["not a path"] * row["stroke_count"]),
            lambda row: row.update(onyomi="", kunyomi=""),
            lambda row: row.update(meaning_en=""),
        ):
            bad = deepcopy(pack)
            edit(bad["kanji"][0])
            with self.assertRaises(ValueError):
                validate(bad, 4, set())
        with self.assertRaises(ValueError):
            validate(pack, 4, {pack["kanji"][0]["kanji"]})

    def test_not_publishing_disputed_default_or_masquerading_as_n5(self):
        self.assertEqual(sum(COUNTS.values()), 2131)
        rows = json.loads((ROOT / "data/kanji_n1.json").read_text(encoding="utf-8"))["kanji"]
        self.assertNotIn("衷", {r["kanji"] for r in rows})
        self.assertTrue(all(r["id"].startswith("kanji:n1:") for r in rows))
