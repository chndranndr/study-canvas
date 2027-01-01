import unittest
from import_advanced_vocabulary import matches


def sense(word="*", reading="*", gloss="eligible gloss", tags=None):
    return dict(appliesToKanji=[word], appliesToKana=[reading], misc=tags or [], dialect=[], info=[],
                gloss=[dict(lang="eng", type=None, text=gloss)])


class ExactWordAndReadingTests(unittest.TestCase):
    def test_written_and_reading_restrictions_and_claimed_sense_number(self):
        record = dict(id="123", kanji=[dict(text="仮", tags=[]), dict(text="借", tags=[])],
                      kana=[dict(text="かり", tags=[], appliesToKanji=["仮"])],
                      sense=[sense(word="借"), sense(reading="か"),
                             sense(gloss="obsolete", tags=["obs"]), sense(word="仮")])
        self.assertEqual([(("仮", "かり"), ("123", 4, "eligible gloss"))],
                         list(matches(record, {"かり": {"仮", "借", "かり"}})))

    def test_kana_only_requires_appropriate_spelling_and_sense(self):
        record = dict(id="123", kanji=[dict(text="仮", tags=[])],
                      kana=[dict(text="かり", tags=[], appliesToKanji=["*"])],
                      sense=[sense(word="仮", tags=["uk"]), sense(tags=["uk"])])
        self.assertEqual([(("かり", "かり"), ("123", 2, "eligible gloss"))],
                         list(matches(record, {"かり": {"かり"}})))

    def test_skip_tagged_variants_and_non_english_glosses(self):
        record = dict(id="123", kanji=[dict(text="仮", tags=["sK"])],
                      kana=[dict(text="かり", tags=[], appliesToKanji=["*"])],
                      sense=[sense(tags=["uk"])])
        record["sense"][0]["gloss"][0]["lang"] = "ger"
        self.assertEqual([], list(matches(record, {"かり": {"仮", "かり"}})))

    def test_spelling_preference_notes_and_no_archaic_fallthrough(self):
        record = dict(id="567", kanji=[dict(text="開く", tags=[]), dict(text="明く", tags=[])],
                      kana=[dict(text="あく", tags=[], appliesToKanji=["*"])],
                      sense=[sense(gloss="to open"), sense(gloss="to dawn")])
        record["sense"][0]["info"] = ["esp. 開く"]
        record["sense"][1]["info"] = ["esp. 明く"]
        self.assertEqual([(("明く", "あく"), ("567", 2, "to dawn"))],
                         list(matches(record, {"あく": {"明く"}})))
        record["sense"] = [sense(tags=["arch"]), sense(gloss="obscure secondary meaning")]
        self.assertEqual([], list(matches(record, {"あく": {"開く"}})))

    def test_standard_gikun_reading_is_not_a_typo(self):
        record = dict(id="1151580", kanji=[dict(text="悪戯", tags=[])],
                      kana=[dict(text="いたずら", tags=["gikun"], appliesToKanji=["*"])],
                      sense=[sense(gloss="mischief", tags=["uk"])])
        self.assertEqual([(("いたずら", "いたずら"), ("1151580", 1, "mischief"))],
                         list(matches(record, {"いたずら": {"いたずら"}})))
