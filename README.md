# study-canvas

Tablet-first Japanese learning workspace built around a large zoomable canvas, stylus handwriting, progressive hints, deterministic local checking, deterministic lexicon-and-template sentence generation, and optional generation-only AI enrichment.

> Curated JSON owns curriculum facts, reviewed lesson content, and lexicon/template data. Sentence-production practice is generated deterministically on-device by default (with Gemini AI kept as an optional generation-only mode). Recognition and grading are 100% deterministic and local.

The product is designed as an **Android-only, local-first app** for the MVP. Learner state, lesson state, ink, attempts, and review scheduling live on-device. The bundled curriculum and lexicon JSON files are the curriculum source of truth.
## Product spec

- [`docs/PRD.md`](docs/PRD.md) — product requirements, learning model, UX principles, MVP phases, and definition of done
- [`docs/architecture.md`](docs/architecture.md) — local-first Android architecture and layer boundaries
- [`docs/deterministic-sentence-generator-plan.md`](docs/deterministic-sentence-generator-plan.md) — implementation and verification notes ([#13](https://github.com/chndranndr/study-canvas/issues/13)) for offline lexicon enrichment, deterministic sentence generation (N5 shipped on this branch, N4–N1 deferred), E2E scenarios, and formal verification

## Architecture

```text
Android tablet
Kotlin + Jetpack Compose
  |
  |-- zoomable lesson/practice canvas
  |-- Jetpack Ink stylus capture + rendering
  |-- ML Kit Digital Ink recognition (local)
  |-- DeterministicAnswerChecker (local NFKC & exact matching)
  |-- Room -> SQLite (persists ink, attempts, generated snapshots)
  `-- GrammarLessonGenerator (validated generation-only boundary)
       |-- DeterministicGrammarLessonGenerator (default: local lexicon + conjugator + templates)
       `-- GeminiGrammarLessonGenerator (optional, requires a key and the Settings switch)
```

### Core stack

- **Kotlin + Jetpack Compose** — Android tablet UI
- **Jetpack Ink** — low-latency stylus capture and vector stroke rendering
- **ML Kit Digital Ink** — Japanese handwriting recognition
- **Room + SQLite** — on-device durable state
- **Coroutines / Flow** — async and reactive application state
- **GrammarLessonGenerator** — validated generation-only boundary for supplemental enrichment notes and 10 English-prompted sentence-production exercises (local deterministic lexicon-and-template engine by default; Gemini optional)
- **DeterministicAnswerChecker** — local, deterministic answer evaluation (Kanji, full-Kana, and grammatical variants) with zero model calls

No custom application backend is required for the MVP.

All persistence, deterministic sentence generation, and optional AI generation live directly in the Android app. No backend server is required.

## Product principles

### Practice first

The canvas should maximize writable space. Avoid wrapping every exercise, recognition result, hint, and feedback line in separate cards.

A learner should be able to complete many exercises on the same canvas with minimal navigation or UI chrome.

### Curated JSON owns curriculum facts; generation is bounded and validated

Curated JSON owns:

- canonical grammar entries (`GrammarEntry`: 72 N5 lessons first, with phased expansion toward N4–N1);
- canonical titles, categories, patterns, base explanations, reviewed examples, and 3 curated quizzes per lesson (`choices_raw` and `answer_raw`);
- enriched JLPT vocabulary (morphology, semantic tags, valency frames, clean English glosses) and grammar sentence templates.

`GrammarLessonGenerator` (local deterministic default, optional Gemini mode) is generation-only:

- produces supplemental enrichment notes grounded in the selected `GrammarEntry`;
- generates exactly 10 English-prompted sentence-production handwriting exercises with progressive hints and dual-script (Kanji + full-Kana) accepted Japanese variants;
- must pass `GeneratedLessonValidator` before rendering or Room persistence;
- must not grade learner answers, decide next actions, control navigation, or mutate curriculum/database state directly.

Local deterministic code owns:

- lexicon-and-template sentence synthesis and Japanese conjugation (`DeterministicGrammarLessonGenerator`);
- ML Kit handwriting recognition candidate collection;
- `DeterministicAnswerChecker` (Unicode NFKC, whitespace removal, terminal punctuation stripping);
- curated quiz validation against `answer_raw`;
- Room persistence of layouts, ink strokes, attempts, and generated snapshots.

## Practice on a tablet

Open **Study** and choose one of the 72 N5 lessons. The first visit creates ten exercises locally. Reopening the lesson restores the saved batch. Use **View lesson** to expand the native reference text or **More → Jump to quiz** for the curated questions.

Write on the answer line with the pen. **Hint** reveals vocabulary, the grammar pattern, then a kana reading. **Check** grades the recognized text locally. Use a finger to pan or two fingers to zoom. Freehand notes and highlights stay separate from graded ink. Undo and redo apply to notes.

Choose **More → Generate 10 offline** for a fresh batch. Earlier attempts stay in history and do not count toward the new batch. To use Gemini for explicit regeneration, configure a key in **Settings** and turn on the Gemini switch. A failed request leaves the previous batch available.

## N5 handwriting on a phone or tablet

Open **Study → Kanji N5**. **Mulai/Lanjut** opens the next unfinished character. Open a set to choose among at most six kanji, or use **Cari** to find a glyph, English meaning or reading. Only the active character is on the page. Each kanji counts once after a successful check in any mode. Clearing the current pad does not erase that history.

**Trace** checks the N5 guide's shape, order and direction locally, even on a fresh install without the Japanese recognition model. Other practice modes use the existing on-device recognizer (one initial model download). A missing model is not a failed answer.

On phones finger ink is on by default; tablets default to stylus only. Change this under **Settings → Tulis dengan jari** or **Alat** in character practice. Scroll *outside* the character pad; inside, one contact owns the stroke and extra contacts cannot scroll or take over. In grammar notebooks with finger ink on, select **Pan** explicitly to move the page. Android-reported cancellations discard the pending stroke, and a real stylus has priority. A palm reported as an ordinary first finger cannot always be distinguished from intentional ink.

## N5 curriculum

The writing dataset contains 738 entries. The generator uses 179 reviewed entries with slot constraints and English glosses. See the [N5 template audit](docs/n5-template-audit.md) for coverage and bilingual examples. N4 through N1 are outside this release.

Edit the N5 grammar, vocabulary, lexicon and template inputs in `data/raw/`, then run these commands from the repository root.

```text
python scripts/curriculum_pipeline.py
python scripts/curriculum_pipeline.py --verify
python scripts/repo.py eval
```

The pipeline writes matching JSON files to `data/` and `android/app/src/main/assets/content/`. Commit both copies together with their inputs. The doctor check rejects byte drift.

## Run Android

Open `android/` in the latest stable Android Studio, sync Gradle, then run on an Android phone, tablet or emulator.

The current Android client targets `compileSdk 36`, Compose BOM `2026.06.01`, Room `2.6.1`, Jetpack Ink `1.0.0`, and ML Kit Digital Ink `19.0.0`.

The Japanese Digital Ink model is downloaded on demand on first use and requires network access for the initial model download. Finger gestures remain available for canvas navigation while the pen authoring layer accepts stylus input.

## Agent commands

From the repository root, use the single dependency-free command surface:

```text
python scripts/repo.py setup
python scripts/repo.py dev
python scripts/repo.py format
python scripts/repo.py check
python scripts/repo.py test
python scripts/repo.py eval
python scripts/repo.py doctor
python scripts/repo.py gc --dry-run
```

See [`docs/index.md`](docs/index.md) for the repository map, source-of-truth links, smoke path, and maintenance workflow. `doctor` is the required pre-handoff check; `gc --dry-run` reports only reproducible Android build/cache output.

On Windows, `dev` starts the configured tablet emulator; on other hosts it builds the debug APK through the Gradle wrapper.
