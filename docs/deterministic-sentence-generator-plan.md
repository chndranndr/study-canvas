# Deterministic Sentence Generator Implementation Plan

Tracking issue: [#13 — Add deterministic lexicon-and-template sentence generator (N5 foundation, optional Gemini)](https://github.com/chndranndr/study-canvas/issues/13)

## Goal

Replace the runtime LLM requirement for sentence-production practice with an **offline-first, deterministic lexicon-and-template sentence generator** backed by the curated JLPT vocabulary datasets in `data/raw/`.

Every grammar lesson must be able to generate **10 novel, semantically coherent, dual-script (Kanji + Kana) Japanese sentence-production exercises** locally on-device in under 50 ms with zero network calls—while preserving `GeminiGrammarLessonGenerator` as an opt-in mode in Settings and shipping **N5 end-to-end first** on a multi-level-ready (N5–N1) pipeline and engine foundation.

---

## Acceptance criteria

### Data pipeline and bundled assets

- [x] `scripts/curriculum_pipeline.py` deterministically builds enriched `vocabulary_n5.json` (from the 738-entry `data/raw/vocabulary_n5.json`), canonical `grammar_n5.json`, and `grammar_templates_n5.json` into both `data/` and `android/app/src/main/assets/content/`.
- [x] `scripts/curriculum_pipeline.py --verify` (invoked by `python scripts/repo.py doctor`) fails on any schema defect, untagged usable lexeme, dirty English gloss, or byte drift between `data/` and `android/app/src/main/assets/content/`.
- [x] Canonical N5 grammar lesson IDs `"1"` through `"72"` are preserved without breaking existing Room persistence or [GrammarDatasetTest.kt](../android/app/src/test/java/dev/studycanvas/app/grammar/GrammarDatasetTest.kt).
- [x] [VocabularyWritingRepository.kt](../android/app/src/main/java/dev/studycanvas/app/writing/VocabularyWritingRepository.kt) works against the unified enriched `vocabulary_n5.json` dataset, replacing the 20-word stub [data/vocabulary_n5.json](../data/vocabulary_n5.json).

### Deterministic conjugation and sentence engine

- [x] `JapaneseConjugator` handles all N5–N1 foundational verb, `i`-adjective, `na`-adjective, and noun+copula inflections (including irregulars `行く`, `ある`, `買う`, `いい`, `する`, `来る`, and `-い`-ending `na`-adjectives such as `きれい`, `嫌い`, and `有名`) and outputs both Kanji and `IsHan`-free Kana surfaces.
- [x] `TemplateSentenceEngine` generates **10 unique, semantically coherent exercises** per lesson with natural English `promptEn`, grounded `hints.vocabulary`, exact `hints.pattern == grammar.pattern`, `hints.readingFallback`, and dual-script `acceptedAnswers` (Kanji + full Kana + grammatical variants).
- [x] All N5 templates draw strictly from N5-level eligible vocabulary (`usableInTemplates == true`).
- [x] Regeneration increments a deterministic ordinal/seed so learners receive a fresh 10-sentence batch on each regenerate action, while fixed-seed unit tests remain 100% deterministic.

### App wiring and optional Gemini mode

- [x] `DeterministicGrammarLessonGenerator` is the **default** generator in [StudyCanvasScreen.kt](../android/app/src/main/java/dev/studycanvas/app/ui/StudyCanvasScreen.kt), working 100% offline with zero API key setup.
- [x] Settings provides an explicit opt-in toggle to use `GeminiGrammarLessonGenerator` when a Gemini API key is configured, without blocking default offline practice when unconfigured.
- [x] [LocalCanvasRepository.kt](../android/app/src/main/java/dev/studycanvas/app/canvas/LocalCanvasRepository.kt) bumps `CURRENT_GENERATOR_VERSION` from `"v2-grounded"` to `"v3-lexicon-deterministic"`, purging stale repeated-example snapshots while preserving saved `(x, y)` coordinates of canonical lesson elements.
- [x] Regenerated exercise batches use snapshot-scoped `exerciseInstanceId`s so previous attempt evidence does not leak into new exercises.

### Formal verification, E2E scenarios, and documentation

- [x] **FV-1..FV-4** automated verification suites pass across all usable N5 vocabulary entries and all 72 N5 lessons x 5 seeds (3,600 generated exercises verified for validator compliance, round-trip persistence, batch uniqueness, pure-Kana fallback presence, and `DeterministicAnswerChecker` reflexivity).
- [x] Automated E2E unit tests cover offline cold-start generation + dual-script grading, regeneration freshness + evidence isolation, optional Gemini mode boundary, and `"v2-grounded"` -> `"v3-lexicon-deterministic"` snapshot upgrade.
- [x] [PRD.md](PRD.md), [architecture.md](architecture.md), and [knowledge-base.md](knowledge-base.md) reflect default local deterministic generation, optional Gemini mode, and the resolved curriculum sync command debt.
- [x] `python scripts/repo.py eval` and `python scripts/repo.py doctor` pass with exit code `0`.

---

## Scope / non-goals

### In scope (Milestone 1)

- Multi-level-ready Python enrichment and sync pipeline (`scripts/curriculum_pipeline.py`) covering vocabulary morphology, semantic tags, valency frames, clean English glosses, and zero-drift asset verification.
- Pure-Kotlin dual-surface conjugation engine (`JapaneseConjugator`), English prompt realizer (`PromptRealizer`), and seeded constraint-based template engine (`TemplateSentenceEngine`).
- Complete N5 lexicon enrichment (738 raw entries) and complete N5 grammar template catalog (all 72 canonical lessons).
- Wiring default local deterministic generation + optional Gemini toggle into Android repositories and Study UI.
- Formal verification gates (`FV-1`..`FV-5`) and E2E test suite integrated into [scripts/repo.py](../scripts/repo.py).

### Non-goals (Milestone 1)

- Exposing unverified N4–N1 grammar lessons in the Study Library UI before N4–N1 template packs pass formal verification in follow-up milestones.
- Deleting `GeminiGrammarLessonGenerator` or `ApiKeyStorage` (kept as an opt-in mode in Settings).
- Fuzzy/semantic LLM answer grading ([AnswerChecker.kt](../android/app/src/main/java/dev/studycanvas/app/checker/AnswerChecker.kt) remains the sole deterministic grading authority).
- Adding a backend server, external runtime NLP binaries, or parallel task runners.

---

## Baseline before implementation

Baseline audit of `data/raw/`, `data/`, and `android/app/src/` identified five concrete constraints:

1. **Vocabulary metadata gap across levels**:
   - `data/raw/vocabulary_n5.json` (738 entries) includes `pos` and coarse `conjugationClass` (`godan`, `ichidan`, `irregular`, `i`, `na`), but `godan` requires consonant-stem refinement (e.g., `行く` irregular `て`-form vs `書く -> 書いて`, `-う` godan `買う -> 買わない`, and `-ru` godan vs ichidan).
   - `data/raw/vocabulary_n4..n1.json` (6,058 entries: N4=652, N3=2,101, N2=1,694, N1=2,676) contain only `id`, `kana`, `kanji`, `meaning`, and `romaji` — lacking `pos`, `conjugationClass`, semantic tags, and clean English glosses.
   - Counters/affixes (`～か月`, `～冊`, `～員`) and interjections (`ああ`, `もしもし`) appear inside `numbers`/`nouns` categories and must be excluded from noun slots.
2. **Bundled vs raw vocabulary schema mismatch**:
   - [VocabularyWritingRepository.kt](../android/app/src/main/java/dev/studycanvas/app/writing/VocabularyWritingRepository.kt) currently reads a 20-word stub [data/vocabulary_n5.json](../data/vocabulary_n5.json) (`vocabulary[].{id, word, reading, meaning_en}`), whereas `data/raw/vocabulary_n*.json` uses `categories[].entries[]`.
3. **Lesson ID backward compatibility and N3–N1 raw defects**:
   - Bundled [data/grammar_n5.json](../data/grammar_n5.json) uses IDs `"1"`..`"72"`, which are persisted as foreign keys in Room (`lessons`, `lesson_elements`, `ink_strokes`, `exercise_attempts`, `generated_lessons`) and asserted in [GrammarDatasetTest.kt](../android/app/src/test/java/dev/studycanvas/app/grammar/GrammarDatasetTest.kt). Raw files use `"grammar:n5:1"`..`"grammar:n1:251"` across 832 total lessons (N5=72, N4=130, N3=182, N2=197, N1=251).
   - Raw N3–N1 grammar files contain 447 lessons with populated `defects` (`grammar.uninstantiatedTilde`, `grammar.genericStem`, `grammar.duplicateExample`) and 2–3 examples per lesson that must be sanitized when N3–N1 packs are promoted.
4. **Strict validator and snapshot invariants**:
   - `GeneratedLessonValidator` in [GrammarLessonGenerator.kt](../android/app/src/main/java/dev/studycanvas/app/tutor/GrammarLessonGenerator.kt) and `parseGeneratedExercises` in [LocalCanvasRepository.kt](../android/app/src/main/java/dev/studycanvas/app/canvas/LocalCanvasRepository.kt) enforce: exactly 10 exercises, non-placeholder vocabulary and reading hints, `hints.pattern == grammar.pattern` (whitespace-normalized), and Japanese script in every `acceptedAnswers` item.
5. **Harness and architecture boundaries**:
   - Per [AGENTS.md](../AGENTS.md) and [scripts/repo.py](../scripts/repo.py), Room imports must stay strictly inside `dev.studycanvas.app.data`, and [.harness/manifest.json](../.harness/manifest.json) must keep its 8 canonical command slots.

---

## Plan

```mermaid
flowchart LR
    subgraph Offline["Phase 1: Build-Time Python Pipeline (scripts/)"]
        RAW_V["data/raw/vocabulary_n5..n1.json"]
        RAW_G["data/raw/grammar_n5..n1.json"]
        LEX_REF["Lexical Rules + Curated Overrides"]
        TPL_SPEC["data/raw/grammar_templates_n5.json"]
        PIPE["scripts/curriculum_pipeline.py"]
        RAW_V --> PIPE
        RAW_G --> PIPE
        LEX_REF --> PIPE
        TPL_SPEC --> PIPE
    end

    subgraph Assets["Canonical Bundled JSON (data/ & assets/content/)"]
        OUT_V["vocabulary_n5.json (Enriched)"]
        OUT_G["grammar_n5.json (Canonical IDs 1..72)"]
        OUT_T["grammar_templates_n5.json"]
        PIPE --> OUT_V
        PIPE --> OUT_G
        PIPE --> OUT_T
    end

    subgraph Runtime["Phases 2-3: On-Device Android Engine"]
        LEX["LexiconRepository"]
        CONJ["JapaneseConjugator (Kanji + Kana)"]
        ENG["TemplateSentenceEngine + PromptRealizer"]
        VAL["GeneratedLessonValidator + AnswerChecker"]
        OUT_V --> LEX
        OUT_G --> ENG
        OUT_T --> ENG
        LEX --> ENG
        CONJ --> ENG
        ENG --> VAL
    end
```

### Phase 1: Offline Data Enrichment & Canonical Sync Pipeline (`scripts/curriculum_pipeline.py`)

1. **Unified Multi-Level Vocabulary Enrichment**:
   - Build a dependency-free Python script `scripts/curriculum_pipeline.py` supporting N5–N1 lexical normalization and emitting enriched `vocabulary_n5.json` to both `data/` and `android/app/src/main/assets/content/`.
   - Assign fine-grained `pos` and `inflectionClass`:
     - Verbs: `godan_u`, `godan_ku`, `godan_iku`, `godan_gu`, `godan_su`, `godan_tsu`, `godan_nu`, `godan_bu`, `godan_mu`, `godan_ru`, `godan_aru`, `godan_tou`, `ichidan`, `suru_verb`, `kuru_verb`.
     - Adjectives & Nouns: `i_adj`, `i_adj_ii`, `na_adj`, `noun`, `suru_noun`, `adverb`, `counter`, `affix`, `expression`.
   - Set `usableInTemplates = false` on counters/affixes (`～か月`, `～冊`), interjections (`ああ`, `もしもし`), and bare demonstratives handled directly by templates.
   - Attach `semanticTags` (`person`, `animate`, `place`, `institution`, `food`, `drink`, `concrete_object`, `readable`, `media`, `clothing`, `vehicle`, `time_past`, `time_present`, `time_future`, `weather`, `activity`) and `verbFrame` (`transitivity`, `objectParticle`, `allowedObjectTags`).
   - Extract clean English prompt glosses (`glossEn`: noun `singular`/`plural`/`article`; verb `base`/`thirdSingular`/`past`/`gerund`; adjective gloss) so raw dictionary definitions never leak into `promptEn`.
2. **Grammar Asset Preservation & N5 Template Catalog**:
   - Preserve N5 lesson IDs `"1"`..`"72"` in `grammar_n5.json` (while preparing namespaced IDs `"n4:1"`..`"n1:251"` and defect sanitization for future N4–N1 promotion).
   - Author declarative templates in `grammar_templates_n5.json` for all 72 N5 lessons using reusable template families (adjective/noun predication, noun modification, existence `います`/`あります`, particle roles, verb conjugation & aspect, desire/request/permission/obligation, subordinate clauses) plus lesson-specific constraints where needed.
   - Ensure every template produces at least 15 distinct valid sentence realizations over the N5 lexicon.

### Phase 2: Pure-Kotlin Deterministic Sentence Engine (`dev.studycanvas.app.generator`)

1. **Dual-Surface Inflection Engine (`JapaneseConjugator.kt`)**:
   - Operate on `LexemeSurface(kanji: String, kana: String)` and emit `InflectedSurface(kanji: String, kana: String, alternatives: List<InflectedSurface>)`.
   - Support all foundational N5–N1 inflection targets (`dict`, `masu_aff`, `masu_neg`, `masu_past_aff`, `masu_past_neg`, `masu_stem`, `te`, `ta`, `nai`, `nakatta`, `nakute`, `naide`, `tai_*`, `potential_*`, `volitional_*`, `ba`, `tara`, `imperative`, `prohibitive`, `passive_*`, `causative_*`, adjective tense/polarity/adverbial/conditional forms, and noun copula forms).
   - Explicitly handle morphological edge cases: `行く -> 行って`, `ある -> ない`, `-う` godan `買う -> 買わない`, `問う -> 問うて`, `いい -> よくない/よかった`, `きれい/嫌い/有名` as `na_adj`, `する`-nouns, and `来る` reading shifts (`くる -> きます/きて/こられる`).
2. **English Prompt Realizer (`PromptRealizer.kt`)**:
   - Assemble grammatically clean English prompts (`a`/`an` article selection, subject-verb agreement, tense alignment, sentence-initial capitalization).
3. **Seeded Constraint Solver & Variant Expander (`TemplateSentenceEngine.kt`)**:
   - Compute deterministic seed `hash(grammar.id, generationOrdinal)` so `ordinal = 0` is 100% repeatable in tests while user-triggered regeneration increments the ordinal to produce 10 fresh exercises.
   - Enforce level ceiling (`vocab.level <= grammar.level`), distinct normalized primary answers across all 10 slots, and per-lexeme repetition bounds.
   - Expand `acceptedAnswers` across Kanji+Okurigana surface, pure-Kana surface (`IsHan`-free), vocabulary `kanaVariants` (e.g., `くらい`/`ぐらい`), and grammatical surface equivalents (`に`/`へ`, `くないです`/`くありません`, `じゃないです`/`ではありません`).
   - Build `GeneratedExerciseHints` complying strictly with `GeneratedLessonValidator`.

### Phase 3: Android Repositories, Snapshot Upgrade & Optional Gemini UI Wiring

1. **Repositories**:
   - Add `LexiconRepository` to load and index enriched vocabulary assets.
   - Update [VocabularyWritingRepository.kt](../android/app/src/main/java/dev/studycanvas/app/writing/VocabularyWritingRepository.kt) to read from the unified enriched `vocabulary_n5.json` schema while maintaining backward-compatible prompt generation.
2. **Generator & Canvas Persistence**:
   - Upgrade `DeterministicGrammarLessonGenerator` in [GrammarLessonGenerator.kt](../android/app/src/main/java/dev/studycanvas/app/tutor/GrammarLessonGenerator.kt) to delegate to `TemplateSentenceEngine`.
   - Bump `CURRENT_GENERATOR_VERSION` in [LocalCanvasRepository.kt](../android/app/src/main/java/dev/studycanvas/app/canvas/LocalCanvasRepository.kt) from `"v2-grounded"` to `"v3-lexicon-deterministic"` and pass a monotonic `generationOrdinal` on regeneration.
3. **UI & Settings**:
   - Update [StudyCanvasScreen.kt](../android/app/src/main/java/dev/studycanvas/app/ui/StudyCanvasScreen.kt) so `DeterministicGrammarLessonGenerator` is the default offline generator without requiring an API key.
   - Add an explicit Settings toggle between `Local Deterministic (Default)` and `Gemini AI (Optional)` (backed by `ApiKeyStorage` and `GeminiGrammarLessonGenerator`).

### Phase 4: End-to-End Testing Scenarios

| ID | Scenario | Flow | Expected Outcome |
| --- | --- | --- | --- |
| **E2E-1** | **Offline Cold-Start Generation & Dual-Script Grading** | Open N5 lesson `"54"` (`Vたいです`) with no API key -> `generateAndSaveLesson` -> persist strokes in `LocalInkRepository` -> check Kanji answer, full-Kana answer, and wrong-tense answer via `DeterministicAnswerChecker` -> persist attempts. | 10 unique exercises generated offline in <50 ms; both Kanji and full-Kana candidates pass; wrong tense fails; progressive hints 1 -> 2 -> 3 match validator rules. |
| **E2E-2** | **Regeneration Freshness & Evidence Isolation** | Complete 3 generated exercises -> record attempts in `AttemptDao` -> trigger regeneration -> compute `LearningEvidence`. | Second run produces new exercises with newer `generatedAt` and new `exerciseInstanceId`s; prior attempt rows do not inflate progress on the new batch. |
| **E2E-3** | **Optional Gemini Mode & Fallback Safety** | Toggle generator mode in Settings between `Local Deterministic` and `Gemini AI`; simulate Gemini HTTP/validation failure. | Default mode makes zero network calls; optional Gemini mode validates responses via `GeneratedLessonValidator` and preserves prior valid snapshots on failure. |
| **E2E-4** | **Legacy `v2-grounded` Snapshot Migration** | Seed Room with a `"v2-grounded"` snapshot plus custom `(x, y)` positions on canonical lesson elements -> call `loadLesson`. | Stale `"v2-grounded"` snapshot is purged automatically; user's custom `(x, y)` coordinates on canonical elements remain intact. |
| **E2E-5** | **Tablet Emulator Interactive Smoke** | Build APK via `scripts/build-apk.bat debug` -> run on tablet emulator via `scripts/run-tablet-emulator.bat` -> verify `StudyCanvas` startup logcat event -> generate exercises, write with stylus, check answers, pan/zoom. | Zero crashes, responsive world-space pan/zoom, native read-only lesson text, instant offline exercise generation, accurate local grading. |

---

## Implementation progress

- [x] Audit `data/raw/` (N5–N1 vocabulary & grammar), bundled `data/` & `assets/content/`, generator contracts, and repository harness rules.
- [x] Confirm product and rollout decisions (default local deterministic + optional Gemini, English prompts, phased rollout starting with N5).
- [x] Open tracking GitHub issue ([#13](https://github.com/chndranndr/study-canvas/issues/13)) and check in repository execution plan.
- [x] Phase 1: Implement `scripts/curriculum_pipeline.py`, enrich N5 lexicon, author 72 N5 grammar templates, and pass **FV-1**.
- [x] Phase 2: Implement `JapaneseConjugator`, `PromptRealizer`, and `TemplateSentenceEngine`, and pass **FV-2..FV-4**.
- [x] Phase 3: Wire `LexiconRepository`, `VocabularyWritingRepository`, `LocalCanvasRepository` (`v3-lexicon-deterministic`), and Settings generator mode toggle.
- [x] Phase 4 & 5: Execute E2E test suite, tablet emulator smoke verification, documentation updates, and `python scripts/repo.py doctor`.

---

## Decisions

1. **Local Deterministic by Default, Gemini Kept Optional**:
   `DeterministicGrammarLessonGenerator` is the out-of-the-box default so core practice has zero network or API-key friction. `GeminiGrammarLessonGenerator` and `ApiKeyStorage` remain available via an explicit opt-in Settings toggle.
2. **English Prompt Realization (`promptEn`)**:
   Generated exercise prompts remain in English to match the canonical `grammar_n5..n1.json` and `vocabulary_n5..n1.json` datasets and `GeneratedGrammarExercise.promptEn`.
3. **Phased JLPT Rollout Starting with N5**:
   The enrichment script and Kotlin engine are designed for multi-level N5–N1 schemas immediately, while Milestone 1 ships and formally verifies N5 (72 lessons, IDs `"1"`..`"72"`, 738 vocabulary entries) end-to-end before promoting N4–N1 template packs.
4. **Canonical N5 ID Stability**:
   Bundled N5 lessons retain IDs `"1"`..`"72"` to avoid breaking existing on-device Room foreign keys (`lessons`, `ink_strokes`, `exercise_attempts`, `generated_lessons`). Future N4–N1 lessons will use level-prefixed IDs (`"n4:1"`, etc.).

---

## Verification

Formal verification gates execute deterministically across the finite lexicon and template state space in Python (`scripts/curriculum_pipeline.py --verify`) and JUnit (`python scripts/repo.py eval` and `python scripts/repo.py doctor`):

```mermaid
flowchart TD
    FV1["FV-1: Lexicon Totality & Zero-Drift Asset Proof (Python)"] --> FV2["FV-2: Conjugation Algebra Totality & Oracle Proof (JUnit)"]
    FV2 --> FV3["FV-3: Template Slot Satisfiability & Deadlock-Freedom Proof (Python + JUnit)"]
    FV3 --> FV4["FV-4: Exhaustive 72-Lesson x 5-Seed Soundness & Reflexivity Proof (JUnit)"]
    FV4 --> FV5["FV-5: Repository Doctor & Architecture Boundary Gate (scripts/repo.py doctor)"]
```

1. **FV-1 — Lexicon Totality & Zero-Drift Asset Proof**:
   - Every lexeme with `usableInTemplates == true` has a defined `pos`, valid `inflectionClass` (for verbs/adjectives), non-empty `semanticTags`, and artifact-free `glossEn` (no `"--"`, `";"`, `"～"`, `"counter for"`, or unbalanced parentheses).
   - `curriculum_pipeline.py --verify` proves `data/*.json` and `android/app/src/main/assets/content/*.json` are byte-identical to pipeline output.
2. **FV-2 — Conjugation Algebra Totality & Morphological Oracle (`JapaneseConjugatorVerificationTest`)**:
   - Exhaustively conjugate every usable verb and adjective across every supported `InflectionForm`: assert zero exceptions, non-blank `kanji` and `kana` surfaces, valid Japanese characters only, and **zero `IsHan` characters** in `kana` outputs.
   - Verify 100% match against a golden morphological oracle table covering all 9 godan consonant endings plus `行く`, `ある`, `買う`, `問う`, `する`, `勉強する`, `来る`, `高い`, `いい`, `静か`, `きれい`, and `学生`.
3. **FV-3 — Template Satisfiability & Termination Proof (`TemplateSatisfiabilityTest`)**:
   - Prove every canonical lesson $g \in \{1 \dots 72\}$ maps to a valid template whose filtered N5 slot domains satisfy $|D_i(g)| \ge 1$ for every slot $i$ and $\prod_i |D_i(g)| \ge 15$, guaranteeing bounded termination for 10 unique exercises without starvation.
4. **FV-4 — Exhaustive Multi-Seed Soundness & Grading Reflexivity (`ExhaustiveGeneratorVerificationTest`)**:
   - Execute `DeterministicGrammarLessonGenerator.generate(lesson, 10)` across **all 72 N5 lessons x 5 seeds = 3,600 generated exercises** and assert:
     - 100% `GeneratedLessonValidator.validate` pass rate.
     - 100% `LocalCanvasRepository` JSON serialization -> `parseGeneratedExercises` round-trip survival.
     - 10 pairwise-distinct normalized primary answers per batch.
     - **Grading reflexivity**: every string $a \in \text{acceptedAnswers}$ passes `DeterministicAnswerChecker.check(listOf(a), acceptedAnswers)`.
     - **Dual-script guarantee**: every exercise includes at least one pure-Kana accepted answer (`IsHan`-free) and zero leaked furigana parentheses `(` / `)` or unresolved `{slot}` tokens.
5. **FV-5 — Repository Harness & CI Gate**:
   - `python scripts/repo.py format`, `python scripts/repo.py eval`, `python scripts/repo.py check`, and `python scripts/repo.py doctor` pass cleanly.

---

## Verification notes

Run `python scripts/curriculum_pipeline.py --verify` to check the generated files, `python scripts/repo.py eval` for the focused generator suite, and `python scripts/repo.py doctor` for the full repository check. The verified scope is the N5 pack. The [N5 template audit](n5-template-audit.md) records the complete combination check, language review and per-lesson regression baseline. A physical-device latency bound remains open.

The offline generator uses 179 reviewed N5 lexemes from the full 738-entry writing dataset. The other levels remain gated. The JVM suite exercises all 72 lessons at five consecutive ordinals and checks the emitted answers, hints, grading, persistence and regeneration. It measures generator execution after the lexicon is available. A sampled Android debug regeneration completed in 38 ms on the API 34 tablet emulator. This sample does not establish a worst-case latency bound on physical tablets.

The emulator smoke used a separate Pixel Tablet AVD because the configured StudyCanvasTablet profile lacked its config file. Gemini error tests inject a failing transport and malformed responses without sending a live request.

## Remaining risks

- **Unnatural collocations despite valid POS/valency**: Coarse tags (e.g., `concrete_object`) can still allow odd combinations with specific verbs. Mitigation: keep `allowedObjectTags` narrow per verb frame (`food`, `drink`, `readable`, `clothing`, `media`) and audit sampled outputs per template family during Phase 1/2.
- **English prompt awkwardness on edge-case glosses**: Multi-word dictionary meanings can produce clumsy English sentences if naively concatenated. Mitigation: store explicit curated `glossEn` forms (`base`, `thirdSingular`, `past`, `gerund`, `singular`, `plural`) in the enriched vocabulary JSON and validate gloss hygiene in **FV-1**.
- **N2–N1 idiomatic grammar scaling (future milestones)**: Higher-level discourse patterns (`～ざるを得ない`, `～にかたくない`) have tighter lexical collocations than N5–N3 patterns. Mitigation: support Tier B constrained clause-pair frames in the template schema so N2–N1 packs remain natural without redesigning the engine.
