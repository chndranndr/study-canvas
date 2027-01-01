# Supplemental N4–N1 kanji writing packs

The existing N5 writing track and character identities are retained; its reading corrections are documented in the N5 audit. These additional **unofficial** study groupings enable local tracing and practice; they do not claim to cover an exam, vocabulary, or grammar. They match the assigned character sets in the owner's NihonCode study packs, with the single withheld glyph below. The build does not copy NihonCode's prose, listening/audio/quiz material, or WaniKani fields.

| Pack | Assigned in upstream | Published guides | Source disagreement withheld |
|---|---:|---:|---|
| N4 | 166 | 166 | none |
| N3 | 367 | 367 | none |
| N2 | 367 | 367 | none |
| N1 | 1232 | 1231 | 衷: canonical drawing has 9 strokes; pinned dictionary expects 10 |

We do **not** substitute the 10-stroke *Hyougai* alternative for the primary drawing of 衷. Revisit the exceptions when refreshing sources. All published characters have at least one reading and an English gloss, contiguous primary SVG stroke IDs and matching vector/dictionary stroke counts; subsets are disjoint from one another and N5. These checks do not certify every reading pedagogically or every stroke on physical hardware.

- Canonical files: `data/kanji_n{4,3,2,1}.json`; byte-identical assets in `android/app/src/main/assets/content/`. IDs use the character itself (e.g. `kanji:n4:員`), not position or display translation. The existing Android repository divides each level into six-character sets. Packing order sorts by dictionary frequency and then character, not WaniKani progression.
- The printed kun-reading dot is a boundary, not an extra sound. Learners can see the explanation and attribution under **Settings → Kanji sources & licences**.
- Source and [licence notices](../android/app/src/main/assets/licenses/kanji/NOTICE.txt) are packaged in the APK. Third-party stroke geometry and adapted dictionary components have their own terms, not MITNC. KanjiVG stroke geometry: © Ulrich Apel et al. (CC BY-SA 3.0); KANJIDIC readings/glosses: James William Breen/EDRDG (CC BY-SA 4.0); unofficial assignments: Jonathan Waller/Tanos (CC BY); conversion: David Gouveia (MIT software).
- Source pins: [dictionary conversion](https://github.com/davidluzgouveia/kanji-data/tree/00fd7079c3890f430759536f91aa5e854ec0ca4f) and [KanjiVG](https://github.com/KanjiVG/kanjivg/tree/9b39713b8901dbd8ac7fc69d27935168e3e44553). The build reads the canonical primary SVG for each glyph, not stylized or historical variants.

### Verification and refresh

`python scripts/build_advanced_kanji.py --verify` checks the committed mirrors, hashes, identities, shape/count coverage and supported stroke syntax without network access. To reproduce, checkout the two upstream repositories at the pins (no tracked edits), then run:

    python scripts/build_advanced_kanji.py --kanji-data /path/to/kanji-data --kanjivg /path/to/kanjivg
    python -m unittest discover -s scripts -p test_advanced_kanji.py

For regular dictionary refreshes, compare current KANJIDIC2 with the conversion and current KanjiVG before each release; regenerate and independently check updates before changing the pins/digests. If the conversion lags, update from KANJIDIC2 itself rather than assuming it is current. Review new readings/count disagreements and group ordering; do not reuse an existing learner's saved group identity for a different set. Do not auto-accept a new quantity, digest or quarantined glyph just because compilation succeeds.
