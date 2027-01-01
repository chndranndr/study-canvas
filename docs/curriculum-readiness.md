# JLPT curriculum readiness

Study Canvas previously shipped N5 only. The higher levels are now separate
study packs; their coverage is deliberately reported as the actual included
content, never as a guarantee of passing an exam.

The [JLPT level descriptions](https://www.jlpt.jp/e/about/levelsummary.html)
describe competence; the [official FAQ](https://www.jlpt.jp/e/faq/index.html)
explains why the current JLPT does not publish exhaustive lists of grammar,
kanji and vocabulary. Level assignments in this app are unofficial.

## Source audit

The owner's NihonCode repository at revision
[9a726290](https://github.com/chndranndr/NihonCode/tree/9a726290488168451e4224ffdcc0108637211090)
had 130 N4, 182 N3, 197 N2 and 251 N1 grammar candidates, respectively.
Of these, 0, 115, 126 and 206 were marked with defects or ungraded.
The material had different schemas and source permissions; it was not copied
wholesale into this app. New higher-level lesson explanations, bilingual
examples and curated questions are original authored study material.

## Included content

| Level | Grammar lessons | Examples | Curated questions | Vocabulary | Kanji |
| --- | ---: | ---: | ---: | ---: | ---: |
| N5 | 72 | 288 | 216 | 738 | 80 |
| N4 | 20 | 80 | 60 | 579 | 166 |
| N3 | 20 | 80 | 60 | 1653 | 367 |
| N2 | 20 | 40 | 60 | 1598 | 367 |
| N1 | 20 | 40 | 60 | 3065 | 1231 |
| Total | 152 | 528 | 456 | 7633 | 2211 |

The N4–N1 grammar lessons are an initial, independently checked selection of
common patterns; the corpus is not the full 760-candidate set inventoried
above. Vocabulary entries are word/reading pairs, filtered against applicable
JMdict senses. See [advanced vocabulary sources and rebuild](advanced-vocabulary.md)
for provenance and omitted rows. One N1 kanji (衷) is withheld due to differing
stroke counts between the pinned data sources. The N5 offline generator
continues to generate ten exercises per grammar lesson.

## Scope and validation

- N5 retains its original numeric lesson and vocabulary IDs, generator,
  kana and writing tracks. The latest [N5 audit](n5-template-audit.md)
  documents corrections and removal of the answer-position bias.
- N4–N1 use deterministic curated questions with explicit answer keys, not
  arbitrary recombinations of N5 lexicon templates.
- Vocabulary and kanji are level-scoped. The licensed sources and licence
  notices are included alongside their data; see [advanced kanji](advanced-kanji.md).
- The curriculum validator checks metadata, identities, nonempty examples and
  quizzes, matching answer indices, option distribution, strokes, and byte
  equality with packaged assets. These checks do not replace a native Japanese
  teacher's review of every example. This is not a complete JLPT course in
  reading comprehension or listening.
- No account, network or paid model is required for curated grammar or
  vocabulary review. Existing optional N5 Gemini generation and local ML Kit
  handwriting model installation remain separate.

See also [repository commands](index.md).
