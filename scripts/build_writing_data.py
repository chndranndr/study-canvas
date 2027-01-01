#!/usr/bin/env python3
"""Build enriched Kana (Gojuon, Dakuten, Handakuten, Yoon) and N5 Kanji writing datasets with KanjiVG strokes."""

from __future__ import annotations

import concurrent.futures
import json
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "data"
ASSETS = ROOT / "android" / "app" / "src" / "main" / "assets" / "content"
# All 80 bundled kanji and 148 kana/small-kana path sequences match r20260714.
KANJIVG_REV = "d95a97627fd9fe5b2c8d06ca81e38149609c0c1e"
KANJIVG_URL = f"https://raw.githubusercontent.com/KanjiVG/kanjivg/{KANJIVG_REV}/kanji/{{code:05x}}.svg"
STROKE_CREDIT = {
    "stroke_source": "KanjiVG (CC BY-SA 3.0)",
    "stroke_author": "Ulrich Apel / KanjiVG",
    "stroke_project": "https://kanjivg.tagaini.net/",
    "stroke_license": "https://creativecommons.org/licenses/by-sa/3.0/",
    "stroke_revision": KANJIVG_REV,
}

HIRAGANA_GOJUON = [
    ("a-row", "あ行 (A)", [("あ", "a"), ("い", "i"), ("う", "u"), ("え", "e"), ("お", "o")]),
    ("ka-row", "か行 (Ka)", [("か", "ka"), ("き", "ki"), ("く", "ku"), ("け", "ke"), ("こ", "ko")]),
    ("sa-row", "さ行 (Sa)", [("さ", "sa"), ("し", "shi"), ("す", "su"), ("せ", "se"), ("そ", "so")]),
    ("ta-row", "た行 (Ta)", [("た", "ta"), ("ち", "chi"), ("つ", "tsu"), ("て", "te"), ("と", "to")]),
    ("na-row", "な行 (Na)", [("な", "na"), ("に", "ni"), ("ぬ", "nu"), ("ね", "ne"), ("の", "no")]),
    ("ha-row", "は行 (Ha)", [("は", "ha"), ("ひ", "hi"), ("ふ", "fu"), ("へ", "he"), ("ほ", "ho")]),
    ("ma-row", "ま行 (Ma)", [("ま", "ma"), ("み", "mi"), ("む", "mu"), ("め", "me"), ("も", "mo")]),
    ("ya-row", "や行 (Ya)", [("や", "ya"), ("ゆ", "yu"), ("よ", "yo")]),
    ("ra-row", "ら行 (Ra)", [("ら", "ra"), ("り", "ri"), ("る", "ru"), ("れ", "re"), ("ろ", "ro")]),
    ("wa-row", "わ行 (Wa/N)", [("わ", "wa"), ("を", "wo"), ("ん", "n")]),
]

HIRAGANA_DAKUTEN = [
    ("ga-row", "が行 (Ga)", "dakuten", [("が", "ga"), ("ぎ", "gi"), ("ぐ", "gu"), ("げ", "ge"), ("ご", "go")]),
    ("za-row", "ざ行 (Za)", "dakuten", [("ざ", "za"), ("じ", "ji"), ("ず", "zu"), ("ぜ", "ze"), ("ぞ", "zo")]),
    ("da-row", "だ行 (Da)", "dakuten", [("だ", "da"), ("ぢ", "di"), ("づ", "du"), ("で", "de"), ("ど", "do")]),
    ("ba-row", "ば行 (Ba)", "dakuten", [("ば", "ba"), ("び", "bi"), ("ぶ", "bu"), ("べ", "be"), ("ぼ", "bo")]),
    ("pa-row", "ぱ行 (Pa)", "handakuten", [("ぱ", "pa"), ("ぴ", "pi"), ("ぷ", "pu"), ("ぺ", "pe"), ("ぽ", "po")]),
]

HIRAGANA_YOON = [
    ("kya-row", "きゃ行 (Kya)", [("きゃ", "kya"), ("きゅ", "kyu"), ("きょ", "kyo")]),
    ("sha-row", "しゃ行 (Sha)", [("しゃ", "sha"), ("しゅ", "shu"), ("しょ", "sho")]),
    ("cha-row", "ちゃ行 (Cha)", [("ちゃ", "cha"), ("ちゅ", "chu"), ("ちょ", "cho")]),
    ("nya-row", "にゃ行 (Nya)", [("にゃ", "nya"), ("にゅ", "nyu"), ("にょ", "nyo")]),
    ("hya-row", "ひゃ行 (Hya)", [("ひゃ", "hya"), ("ひゅ", "hyu"), ("ひょ", "hyo")]),
    ("mya-row", "みゃ行 (Mya)", [("みゃ", "mya"), ("みゅ", "myu"), ("みょ", "myo")]),
    ("rya-row", "りゃ行 (Rya)", [("りゃ", "rya"), ("りゅ", "ryu"), ("りょ", "ryo")]),
    ("gya-row", "ぎゃ行 (Gya)", [("ぎゃ", "gya"), ("ぎゅ", "gyu"), ("ぎょ", "gyo")]),
    ("ja-row", "じゃ行 (Ja)", [("じゃ", "ja"), ("じゅ", "ju"), ("じょ", "jo")]),
    ("bya-row", "びゃ行 (Bya)", [("びゃ", "bya"), ("びゅ", "byu"), ("びょ", "byo")]),
    ("pya-row", "ぴゃ行 (Pya)", [("ぴゃ", "pya"), ("ぴゅ", "pyu"), ("ぴょ", "pyo")]),
]

KATAKANA_GOJUON = [
    ("a-row", "ア行 (A)", [("ア", "a"), ("イ", "i"), ("ウ", "u"), ("エ", "e"), ("オ", "o")]),
    ("ka-row", "カ行 (Ka)", [("カ", "ka"), ("キ", "ki"), ("ク", "ku"), ("ケ", "ke"), ("コ", "ko")]),
    ("sa-row", "サ行 (Sa)", [("サ", "sa"), ("シ", "shi"), ("ス", "su"), ("セ", "se"), ("ソ", "so")]),
    ("ta-row", "タ行 (Ta)", [("タ", "ta"), ("チ", "chi"), ("ツ", "tsu"), ("テ", "te"), ("ト", "to")]),
    ("na-row", "ナ行 (Na)", [("ナ", "na"), ("ニ", "ni"), ("ヌ", "nu"), ("ネ", "ne"), ("ノ", "no")]),
    ("ha-row", "ハ行 (Ha)", [("ハ", "ha"), ("ヒ", "hi"), ("フ", "fu"), ("ヘ", "he"), ("ホ", "ho")]),
    ("ma-row", "マ行 (Ma)", [("マ", "ma"), ("ミ", "mi"), ("ム", "mu"), ("メ", "me"), ("モ", "mo")]),
    ("ya-row", "ヤ行 (Ya)", [("ヤ", "ya"), ("ユ", "yu"), ("ヨ", "yo")]),
    ("ra-row", "ラ行 (Ra)", [("ラ", "ra"), ("リ", "ri"), ("ル", "ru"), ("レ", "re"), ("ロ", "ro")]),
    ("wa-row", "ワ行 (Wa/N)", [("ワ", "wa"), ("ヲ", "wo"), ("ン", "n")]),
]

KATAKANA_DAKUTEN = [
    ("ga-row", "ガ行 (Ga)", "dakuten", [("ガ", "ga"), ("ギ", "gi"), ("グ", "gu"), ("ゲ", "ge"), ("ゴ", "go")]),
    ("za-row", "ザ行 (Za)", "dakuten", [("ザ", "za"), ("ジ", "ji"), ("ズ", "zu"), ("ゼ", "ze"), ("ゾ", "zo")]),
    ("da-row", "ダ行 (Da)", "dakuten", [("ダ", "da"), ("ヂ", "di"), ("ヅ", "du"), ("デ", "de"), ("ド", "do")]),
    ("ba-row", "バ行 (Ba)", "dakuten", [("バ", "ba"), ("ビ", "bi"), ("ブ", "bu"), ("ベ", "be"), ("ボ", "bo")]),
    ("pa-row", "パ行 (Pa)", "handakuten", [("パ", "pa"), ("ピ", "pi"), ("プ", "pu"), ("ペ", "pe"), ("ポ", "po")]),
]

KATAKANA_YOON = [
    ("kya-row", "キャ行 (Kya)", [("キャ", "kya"), ("キュ", "kyu"), ("キョ", "kyo")]),
    ("sha-row", "シャ行 (Sha)", [("シャ", "sha"), ("シュ", "shu"), ("ショ", "sho")]),
    ("cha-row", "チャ行 (Cha)", [("チャ", "cha"), ("チュ", "chu"), ("チョ", "cho")]),
    ("nya-row", "ニャ行 (Nya)", [("ニャ", "nya"), ("ニュ", "nyu"), ("ニョ", "nyo")]),
    ("hya-row", "ヒャ行 (Hya)", [("ヒャ", "hya"), ("ヒュ", "hyu"), ("ヒョ", "hyo")]),
    ("mya-row", "ミャ行 (Mya)", [("ミャ", "mya"), ("ミュ", "myu"), ("ミョ", "myo")]),
    ("rya-row", "リャ行 (Rya)", [("リャ", "rya"), ("リュ", "ryu"), ("リョ", "ryo")]),
    ("gya-row", "ギャ行 (Gya)", [("ギャ", "gya"), ("ギュ", "gyu"), ("ギョ", "gyo")]),
    ("ja-row", "ジャ行 (Ja)", [("ジャ", "ja"), ("ジュ", "ju"), ("ジョ", "jo")]),
    ("bya-row", "ビャ行 (Bya)", [("ビャ", "bya"), ("ビュ", "byu"), ("ビョ", "byo")]),
    ("pya-row", "ピャ行 (Pya)", [("ピャ", "pya"), ("ピュ", "pyu"), ("ピョ", "pyo")]),
]

SMALL_KANA = ["ゃ", "ゅ", "ょ", "ャ", "ュ", "ョ"]

CONFUSABLE_GROUPS = {
    "hiragana": [
        {
            "id": "hiragana-confuse-ao",
            "title": "あ vs お",
            "tip": "あ ends with a flowing loop; お has a separate dot on the right.",
            "characters": ["あ", "お"],
        },
        {
            "id": "hiragana-confuse-numene",
            "title": "ぬ vs め vs ね",
            "tip": "ぬ and ね have a tail loop at the bottom-right; め stops without a loop.",
            "characters": ["ぬ", "め", "ね"],
        },
        {
            "id": "hiragana-confuse-warene",
            "title": "わ vs れ vs ね",
            "tip": "わ curves smoothly inward; れ flicks outward; ね finishes with a loop.",
            "characters": ["わ", "れ", "ね"],
        },
        {
            "id": "hiragana-confuse-ruro",
            "title": "る vs ろ",
            "tip": "る finishes with a closed loop; ろ stays open.",
            "characters": ["る", "ろ"],
        },
        {
            "id": "hiragana-confuse-saki",
            "title": "さ vs き vs ち",
            "tip": "さ has one horizontal bar; き has two; ち mirrors さ with a downward curve.",
            "characters": ["さ", "き", "ち"],
        },
        {
            "id": "hiragana-confuse-hahima",
            "title": "は vs ほ vs ま",
            "tip": "は has one bar + left vertical; ほ has two bars inside; ま has two bars crossing the vertical.",
            "characters": ["は", "ほ", "ま"],
        },
    ],
    "katakana": [
        {
            "id": "katakana-confuse-shitsuson",
            "title": "シ vs ツ vs ソ vs ン",
            "tip": "シ & ン: dots stack vertically, final stroke sweeps UP-RIGHT. ツ & ソ: dots align horizontally, final stroke sweeps DOWN-LEFT.",
            "characters": ["シ", "ツ", "ソ", "ン"],
        },
        {
            "id": "katakana-confuse-kuketa",
            "title": "ク vs ケ vs タ",
            "tip": "ク has 2 strokes; タ adds a short cross tick inside; ケ has a horizontal bar with a center drop.",
            "characters": ["ク", "ケ", "タ"],
        },
        {
            "id": "katakana-confuse-koyuyo",
            "title": "コ vs ユ vs ヨ",
            "tip": "コ has 2 strokes; ユ extends its bottom bar past the corner; ヨ has a middle bar.",
            "characters": ["コ", "ユ", "ヨ"],
        },
        {
            "id": "katakana-confuse-uwafu",
            "title": "ウ vs ワ vs フ",
            "tip": "フ is 1 stroke; ワ adds a left vertical; ウ adds a top vertical tick.",
            "characters": ["ウ", "ワ", "フ"],
        },
        {
            "id": "katakana-confuse-nomena",
            "title": "ノ vs メ vs ナ",
            "tip": "ノ is 1 diagonal sweep; メ crosses it with a short diagonal; ナ uses horizontal + curved vertical.",
            "characters": ["ノ", "メ", "ナ"],
        },
    ],
}


def fetch_kanjivg_strokes(char: str) -> tuple[str, list[str]]:
    url = KANJIVG_URL.format(code=ord(char))
    req = urllib.request.Request(url, headers={"User-Agent": "StudyCanvas-Builder/1.0"})
    with urllib.request.urlopen(req, timeout=20) as response:
        svg_bytes = response.read()
    root = ET.fromstring(svg_bytes)
    strokes: list[str] = []
    for elem in root.iter():
        if elem.tag.endswith("path"):
            d = elem.attrib.get("d", "").strip()
            if d:
                strokes.append(re.sub(r"\s+", " ", d))
    if not strokes:
        raise ValueError(f"No strokes found in KanjiVG for {char!r} ({url})")
    return char, strokes


def fetch_all_strokes(chars: set[str]) -> dict[str, list[str]]:
    result: dict[str, list[str]] = {}
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        futures = {pool.submit(fetch_kanjivg_strokes, ch): ch for ch in sorted(chars)}
        for future in concurrent.futures.as_completed(futures):
            ch, strokes = future.result()
            result[ch] = strokes
    return result


def build_confusable_lookup(script: str) -> dict[str, list[str]]:
    lookup: dict[str, set[str]] = {}
    for group in CONFUSABLE_GROUPS[script]:
        chars = group["characters"]
        for c in chars:
            lookup.setdefault(c, set()).update(other for other in chars if other != c)
    return {k: sorted(v) for k, v in lookup.items()}


def build_kana(stroke_map: dict[str, list[str]]) -> dict:
    hira_conf = build_confusable_lookup("hiragana")
    kata_conf = build_confusable_lookup("katakana")

    hiragana = []
    for row_id, row_label, pairs in HIRAGANA_GOJUON:
        for ch, romaji in pairs:
            strokes = stroke_map[ch]
            hiragana.append({
                "character": ch,
                "romaji": romaji,
                "row": row_id,
                "row_label": row_label,
                "category": "gojuon",
                "stroke_count": len(strokes),
                "strokes": strokes,
                "confusables": hira_conf.get(ch, []),
            })

    hiragana_dakuten = []
    for row_id, row_label, category, pairs in HIRAGANA_DAKUTEN:
        for ch, romaji in pairs:
            strokes = stroke_map[ch]
            hiragana_dakuten.append({
                "character": ch,
                "romaji": romaji,
                "row": row_id,
                "row_label": row_label,
                "category": category,
                "stroke_count": len(strokes),
                "strokes": strokes,
                "confusables": [],
            })

    hiragana_yoon = []
    for row_id, row_label, pairs in HIRAGANA_YOON:
        for ch, romaji in pairs:
            components = list(ch)
            hiragana_yoon.append({
                "character": ch,
                "romaji": romaji,
                "row": row_id,
                "row_label": row_label,
                "category": "yoon",
                "components": components,
                "stroke_count": sum(len(stroke_map[c]) for c in components),
            })

    katakana = []
    for row_id, row_label, pairs in KATAKANA_GOJUON:
        for ch, romaji in pairs:
            strokes = stroke_map[ch]
            katakana.append({
                "character": ch,
                "romaji": romaji,
                "row": row_id,
                "row_label": row_label,
                "category": "gojuon",
                "stroke_count": len(strokes),
                "strokes": strokes,
                "confusables": kata_conf.get(ch, []),
            })

    katakana_dakuten = []
    for row_id, row_label, category, pairs in KATAKANA_DAKUTEN:
        for ch, romaji in pairs:
            strokes = stroke_map[ch]
            katakana_dakuten.append({
                "character": ch,
                "romaji": romaji,
                "row": row_id,
                "row_label": row_label,
                "category": category,
                "stroke_count": len(strokes),
                "strokes": strokes,
                "confusables": [],
            })

    katakana_yoon = []
    for row_id, row_label, pairs in KATAKANA_YOON:
        for ch, romaji in pairs:
            components = list(ch)
            katakana_yoon.append({
                "character": ch,
                "romaji": romaji,
                "row": row_id,
                "row_label": row_label,
                "category": "yoon",
                "components": components,
                "stroke_count": sum(len(stroke_map[c]) for c in components),
            })

    return {
        "meta": {
            **STROKE_CREDIT,
            "viewbox_size": 109,
        },
        "hiragana": hiragana,
        "hiragana_dakuten": hiragana_dakuten,
        "hiragana_yoon": hiragana_yoon,
        "katakana": katakana,
        "katakana_dakuten": katakana_dakuten,
        "katakana_yoon": katakana_yoon,
        "small_kana_strokes": {ch: stroke_map[ch] for ch in SMALL_KANA},
        "confusable_groups": CONFUSABLE_GROUPS,
    }


def split_readings(reading: str) -> tuple[str, str]:
    if "/" in reading:
        kun_part, on_part = [p.strip() for p in reading.split("/", 1)]
        return on_part, kun_part
    # Katakana-only reading is onyomi; hiragana-only is kunyomi.
    if re.search(r"[ァ-ヶ]", reading):
        return reading.strip(), ""
    return "", reading.strip()


def build_kanji_n5(stroke_map: dict[str, list[str]]) -> dict:
    raw_path = DATA / "raw" / "kanji_n5.json"
    raw = json.loads(raw_path.read_text(encoding="utf-8"))
    entries = []
    idx = 1
    for group in raw["groups"]:
        group_id = group["id"]
        group_name = group["name"]
        for item in group["entries"]:
            ch = item["kanji"]
            onyomi, kunyomi = split_readings(item["reading"])
            strokes = stroke_map[ch]
            entries.append({
                "id": f"kanji-{idx}",
                "kanji": ch,
                "onyomi": onyomi,
                "kunyomi": kunyomi,
                "meaning_en": item["meaning"],
                "stroke_count": len(strokes),
                "group_id": group_id,
                "group_name": group_name,
                "strokes": strokes,
            })
            idx += 1
    return {
        "level": "N5",
        "meta": {
            **STROKE_CREDIT,
            "viewbox_size": 109,
            "entry_count": len(entries),
        },
        "kanji": entries,
    }


def main() -> int:
    raw_kanji = json.loads((DATA / "raw" / "kanji_n5.json").read_text(encoding="utf-8"))
    chars_needed: set[str] = set(SMALL_KANA)
    for _, _, pairs in HIRAGANA_GOJUON + KATAKANA_GOJUON:
        chars_needed.update(ch for ch, _ in pairs)
    for _, _, _, pairs in HIRAGANA_DAKUTEN + KATAKANA_DAKUTEN:
        chars_needed.update(ch for ch, _ in pairs)
    for group in raw_kanji["groups"]:
        for item in group["entries"]:
            chars_needed.add(item["kanji"])

    print(f"Fetching KanjiVG stroke paths for {len(chars_needed)} characters...")
    stroke_map = fetch_all_strokes(chars_needed)
    print(f"Fetched {len(stroke_map)} characters successfully.")

    kana_payload = (json.dumps(build_kana(stroke_map), ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    kanji_payload = (json.dumps(build_kanji_n5(stroke_map), ensure_ascii=False, indent=2) + "\n").encode("utf-8")

    for root in (DATA, ASSETS):
        (root / "kana.json").write_bytes(kana_payload)
        (root / "kanji_n5.json").write_bytes(kanji_payload)

    print("Wrote kana.json and kanji_n5.json to data/ and android/app/src/main/assets/content/.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
