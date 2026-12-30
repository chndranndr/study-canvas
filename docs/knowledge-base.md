# Knowledge base

This is the current-state index for agents. The PRD and architecture document product intent and system boundaries; this page records the decisions and operational evidence that should stay easy to find.

## Product specification

- Product intent and MVP scope: [PRD](PRD.md).
- Current implementation summary and quick start: [README](../README.md).
- Curated curriculum facts are mirrored in root `data/*.json` and bundled under `android/app/src/main/assets/content/*.json`; runtime loads the bundled assets, and tests validate the canonical dataset shape.

## Design decisions

- Android tablet is the only MVP product surface; no custom backend is required.
- Compose owns presentation, viewport pan/zoom, and world-to-screen rendering. Stored lesson and ink coordinates remain in world/local space; viewport state is presentation state.
- Jetpack Ink owns stylus stroke capture/rendering. Pointer events are mapped through the inverse viewport scale before authoring so wet and persisted strokes share the same coordinate space.
- Room/SQLite is the durable source of truth. Deterministic local code owns recognition candidates, answer checking, persistence rules, and the default lexicon-and-template sentence generator ([issue #13](https://github.com/chndranndr/study-canvas/issues/13)); Gemini AI generation remains an optional, schema-validated Settings mode.
- Generated sentence-production prompts use English (`promptEn`), dual-script (`Kanji` + pure `Kana`) accepted answers, and phased JLPT rollout starting with N5 (`"1"`..`"72"`) on a multi-level-ready N5–N1 pipeline.
- Lesson material remains native, read-only text rather than flattened images.
- The Android study workspace uses a white canvas with native lesson text on the left, practice on the right and a floating stylus toolbar. Freehand annotations use the separate canvas-notes ink key in world units. Only exercise strokes enter handwriting recognition. Lesson upserts preserve existing ink when exercises change.
- Generated exercise IDs are snapshot-scoped; progress projection filters attempts to canonical current exercise rows and keeps only the latest attempt per lesson/exercise, so regeneration cannot inherit stale evidence.

See [architecture.md](architecture.md) for the full boundary and runtime-flow contract.

## Execution plans and completed work

- N5 implementation and verification plan: [Deterministic sentence generator plan](deterministic-sentence-generator-plan.md) ([issue #13](https://github.com/chndranndr/study-canvas/issues/13)) — offline N5 data enrichment pipeline, on-device Kotlin conjugation/template sentence generator (N5 foundation first, optional Gemini mode), E2E scenarios, and formal verification gates.

Small changes use the task checklist and the review loop below; complex migrations create or update a plan in `docs/` using the Kuskus plan structure before implementation.

Completed milestones are represented by executable tests, CI, and the current source. Historical phase-gate files are ignored workspace artifacts and are not the current command or architecture source of truth.

## Quality

- Run `python scripts/curriculum_pipeline.py` after editing reviewed N5 inputs in `data/raw/`. Run `python scripts/curriculum_pipeline.py --verify` to compare both checked-in copies byte for byte. Doctor runs verification before Gradle.
- The N5 writing pack has 738 entries. The 179 entries in the reviewed pools are eligible for sentence generation. Only promote another level after reviewing its glosses, readings, word groups, grammar defects and template coverage.
- The first local batch uses ordinal zero. Each successful regeneration persists the next ordinal in the exercise JSON. Version `v3-lexicon-deterministic` invalidates earlier generated content while retaining canonical layout positions. Exercise IDs include the snapshot timestamp so previous attempts remain historical.
- The [N5 audit](n5-template-audit.md) covers 4,592 candidate bindings, 4,419 emitted exercises and 58,110 accepted answers. The test compares the complete output with a reviewed digest per lesson. Python regression tests corrupt temporary inputs and both mirrors, including the empty quiz type that used to pass verification.
- The generator suite checks 72 lessons across five ordinals, 3,600 exercises in total, including serialization, kana answers, grading, and separation between successive batches. Timings measure generation with the pack loaded. Device startup and Room I/O are separate costs.

- `python scripts/repo.py format` checks repository text hygiene without rewriting files.
- `python scripts/repo.py check` runs the complete Android JVM test task through the Gradle wrapper.
- `python scripts/repo.py eval` runs the representative lesson → ink persistence → deterministic grading → attempt persistence path, plus focused dataset, checker, and ink geometry tests.
- `python scripts/repo.py doctor` validates manifest/artifact/link/architecture evidence and then runs the recorded checks.
- `.github/workflows/android-ci.yml` runs the same repository doctor on pushes and pull requests to `main`.

The focused evaluation is intentionally behavior-oriented: it loads a canonical lesson, builds an exercise canvas, round-trips stylus ink through the local repository, grades a recognized answer deterministically, and persists the attempt. Device rendering and multi-touch remain an adapter-level manual check.

- Device smoke evidence (2026-09-10, Galaxy Tab SM-X700): APK installed with `adb install -r`; `MainActivity` launched in foreground with no crash; toolbar taps and finger pan remained stable; the user manually verified pinch and reported a palm-first S Pen pass with the palm down first, no palm ink or canvas shift, and the S Pen stroke visible.
- API 34 Pixel Tablet emulator, 2026-12-18. The debug APK started successfully, restored a lesson, generated a different offline batch, revealed all three hints, and returned retry feedback for an incorrect stylus stroke. The viewport zoomed from 67% to 97% and panned without moving stored content. The Gemini switch was disabled without a key.
- A debug regeneration sample took about 38 ms with assets loaded. This measures synthesis and validation only. Cold start and device variability still need physical-device measurements.

## Reliability

- Learner state, lesson state, ink, attempts, and review state persist locally through Room/SQLite.
- Ink saves and deletes use a process-wide repository lock; multi-stroke batches cannot interleave with clear, and initial hydration gates authoring so late loads cannot overwrite new strokes.
- Reading, writing, recognition, and deterministic checking remain usable when the optional AI service is unavailable.
- AI output must be schema-validated before it can be rendered or persisted; AI cannot grade answers or mutate learning state directly.
- Startup emits a structured `StudyCanvas` log event with `event`, `status`, and `surface` fields. Capture it with Android `logcat` when diagnosing a device run.

## Security

- Never embed a production provider API secret in the APK.
- `ApiKeyStorage` owns the local API-key boundary; generated content is bounded by the `GrammarLessonGenerator` contract.
- Deterministic grading and persistence stay outside the AI boundary.
- Keep local database and learner data on-device unless a future product requirement explicitly adds a reviewed sync path.
- Do not read or commit `.env`, credentials, tokens, private keys, or production data.

## Technical debt

| Item | Evidence | Smallest next action |
| --- | --- | --- |
| No maintained Android instrumented smoke suite | `android/app/src/androidTest` is empty; device QA uses the documented ADB/emulator adapter. | Add a focused `androidTest` only when a repeatable interactive regression needs automation. |
| Palm-first stylus input has no repeatable device check | Manual S Pen pass reported on Galaxy Tab SM-X700; `androidTest` is empty and ADB cannot reproduce a resting palm plus real stylus contact. | Add a focused instrumented gesture test or a repeatable hardware rig when available. |
| No Kotlin formatter/linter dependency | The repository uses Gradle/JVM tests plus the repository text-hygiene check. | Add one stable formatter/linter only when style drift becomes a recurring failure. |
| Historical ignored gate notes mention a removed server surface | `gates/` is ignored and contains stale server/npm commands. | Reconcile or remove those artifacts during an explicitly scoped maintenance task; do not use them as current checks. |

## Review loop

For non-trivial changes:

```text
implementation
→ repository doctor and focused evaluation
→ independent or primary-agent review
→ resolve findings
→ final doctor and relevant device/manual check
```

A finding is actionable only when it has repository evidence, a smallest remediation, and a verification path. Preserve user-owned work and avoid adding a parallel task runner or backend surface.

## Android releases

Run **Release Android APK** on main to create a tag from the APK version or push a matching vX.Y.Z tag. Manual runs bump both Gradle fields automatically after checking the latest published version. Tag pushes require a pre-versioned commit. If publishing fails after the atomic push, run the workflow on the existing tag to retry publication. The workflow checks the repository, signs the release APK using ANDROID_KEYSTORE_BASE64 and ANDROID_KEYSTORE_PASSWORD, then publishes study-canvas.apk and its SHA-256 checksum. Preserve the original signing key outside Git so installed copies can accept updates.

### N5 character writing on phones and tablets

- Study → Kanji N5 opens a continuation and an optional searchable, six-at-a-time picker over the existing bundled sets. One pad is active. A character is counted once after any successful mode, including historical attempts under the original group/character/mode IDs. Grammar evidence and database schema are unchanged. The writing route creates the parent lesson before enabling ink (foreign key).
- Trace checks ordered paths against the visible bundled guides, in pad-normalized coordinates, without a recognition model or network. Other modes use the Japanese handwriting model; first download requires connectivity. An unavailable recognizer is not a failed answer.
- On narrow devices finger writing defaults on; tablet default remains stylus-only. Change the input chip on a character pad or the grammar canvas overflow menu. In finger mode use the hand tool to pan the grammar canvas or scroll outside a character pad. A second contact is not promoted after the writer lifts; a pen preempts a finger. Android-classified palms and cancelled strokes are discarded. If hardware reports a first palm as an ordinary finger the two are not reliably distinguishable.
- Automated coverage: `KanjiPracticeTest`, `WritingPointerTest`, and the phone entrypoint instrumentation scenario `KanjiPhoneFlowTest` (run on a disposable phone with `cd android && ./gradlew connectedDebugAndroidTest`). Synthetic touches cannot verify digitizer palm classification. Also try simultaneous contacts inside/outside the pad, portrait and landscape, a physical stylus, moving the grammar canvas with the hand tool and reopening saved ink after a cold start.
