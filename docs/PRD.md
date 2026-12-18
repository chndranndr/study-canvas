# Study Canvas — Product Requirements Document

**Status:** Draft v3
**Repository:** `chndranndr/study-canvas`
**Primary platform:** Android tablet
**Architecture:** Android-only, local-first, deterministic sentence generation + optional managed AI API
**Product type:** Japanese handwriting & production learning workspace

---

## 1. Product Summary

Study Canvas is a tablet-first Japanese learning application built around one primary interaction model: **one learning topic lives on one large, zoomable canvas**.

Instead of presenting Japanese lessons as linear screens, flashcards, or chat messages, Study Canvas treats each lesson as a spatial notebook. The learner can pan and zoom, move reference material, write directly with a stylus, reveal progressive hints, complete many production exercises on the same canvas, and receive concise feedback near their writing.

The product is intentionally **local-first**. Durable learner state lives on the Android device. The app does not require a custom Node/Fastify backend for the MVP.

> Curated JSON owns curriculum facts, reviewed lesson content, and enriched lexicon/template data. Sentence-production practice is generated deterministically on-device by default (with Gemini AI kept as an optional generation-only mode). Recognition and grading are 100% deterministic and local.

The bundled JSON datasets (`grammar_n5.json`, enriched `vocabulary_n5.json`, and `grammar_templates_n5.json`, rolling out N5 end-to-end first on a multi-level N5–N1 pipeline; see [deterministic-sentence-generator-plan.md](deterministic-sentence-generator-plan.md)) are the curriculum source of truth. Supplemental 10-exercise sentence-production practice (English prompts, progressive hints, dual-script Kanji + Kana accepted answers) is synthesized locally by `DeterministicGrammarLessonGenerator` by default, while `GeminiGrammarLessonGenerator` remains an opt-in Settings mode. Sentence generation and grading work offline by default. Handwriting recognition runs on device after the initial ML Kit language model download.

Core learning loop:

`Learn (Canonical JSON) -> Review Quizzes -> Handwrite -> Deterministic Check -> Concise Feedback`
---

## 2. Problem Statement

Most Japanese learning apps optimize for one or more of the following:

- recognition through multiple-choice questions;
- memorization through flashcards;
- fixed linear courses;
- generic AI chat;
- handwriting practice without adaptive teaching.

These approaches often fail to combine **active production**, **handwriting**, **personalized tutoring**, and **long-term learner memory** in one workspace.

Study Canvas focuses on repeated handwritten production. The learner should be able to keep writing and practicing without being interrupted by excessive navigation, card chrome, chat interfaces, or dashboard-style framing.

---

## 3. Product Vision

Create a Japanese learning environment that feels like a living notebook: the learner writes naturally, the tutor understands recurring weaknesses, and the lesson evolves around the learner's needs.

The product should feel closer to **a personal tutor annotating a notebook** than to a quiz app, LMS, or chatbot.

---

## 4. Product Principles

### 4.1 Production over recognition

Prefer tasks where the learner must produce Japanese from memory rather than select an answer from a list.

### 4.2 Handwriting is first-class input

Stylus writing is not decoration. It is a primary learning interaction and a measurable learning signal.

### 4.3 Practice surface over UI chrome

The lesson canvas should maximize writable space. Permanent controls stay small and unobtrusive.

Do not wrap every exercise, recognition result, hint, and AI response in a separate card. Use framing only when it improves hierarchy or selection.

### 4.4 Many exercises on one canvas

A learner should be able to work through several exercises without leaving the canvas.

The default practice experience should resemble:

```text
Practice 1
I want to go to Japan.
-----------------------------------------
[ large handwriting area ]

recognized text / concise feedback

Practice 2
I want to eat sushi.
-----------------------------------------
[ large handwriting area ]

Practice 3
...
```

### 4.5 Progressive assistance

Hints reveal information gradually instead of immediately exposing the answer.

### 4.6 Personalization optimizes learning, not comfort

If a learner frequently requests romaji, the tutor should not simply provide more romaji. It should infer possible kana weakness and adapt practice accordingly.

### 4.7 Curated JSON owns curriculum; generation is deterministic by default (AI optional); checking is deterministic

Curated JSON owns the canonical lessons (72 N5 lessons in Milestone 1, phased toward N4–N1), reviewed explanations, examples, curated quizzes, enriched JLPT vocabulary, and grammar templates.

Lesson generation (`GrammarLessonGenerator`) is bounded and schema-validated:
- `DeterministicGrammarLessonGenerator` (default, 100% offline): synthesizes enrichment notes and exactly 10 English-prompted sentence-production handwriting exercises from the enriched lexicon, `JapaneseConjugator`, and grammar templates, emitting both Kanji and full-Kana accepted answers;
- `GeminiGrammarLessonGenerator` (optional opt-in mode in Settings): produces the exact same validated 10-exercise contract when a user saves a key and explicitly enables Gemini for regeneration.

Deterministic application logic owns:
- lexicon-and-template sentence synthesis and morphological inflection;
- ML Kit candidate recognition;
- `DeterministicAnswerChecker` (Unicode NFKC, whitespace stripping, punctuation stripping);
- curated quiz validation against `answer_raw`;
- attempt persistence;
- Room transactions.
### 4.8 The canvas is structured, not a rendered image

Lesson content, exercises, user ink, and AI annotations are native elements in world coordinates. They remain crisp at any zoom level and can be repositioned independently.

### 4.9 Local-first and YAGNI

For the MVP, keep product state on-device and avoid infrastructure that is not yet required.

Do not add a custom backend, remote database, authentication service, or multi-agent orchestration until a real requirement exists.

### 4.10 Curated knowledge over unconstrained generation

Grammar rules, vocabulary definitions, conjugation rules, and canonical curriculum dependencies should come from validated sources. AI teaches from those sources rather than inventing foundational knowledge.

---

## 5. Target Users

### Primary persona

A self-directed learner who:

- is learning Japanese from beginner to intermediate level;
- uses an Android tablet with a stylus;
- wants to practice writing kana and Japanese sentences;
- prefers active production over multiple-choice exercises;
- wants feedback tailored to recurring mistakes;
- wants a learning path that adapts over weeks or months.

### Initial target range

Milestone 1 ships complete JLPT N5 coverage end-to-end (72 lessons + 738 vocabulary entries) on a multi-level pipeline and engine designed for phased rollout across N4, N3, N2, and N1.

---

## 6. MVP Goals

1. Deliver a smooth zoomable and pannable lesson canvas on Android tablet.
2. Support movable read-only lesson/reference elements.
3. Support low-latency stylus handwriting.
4. Recognize Japanese handwriting from stroke data.
5. Let the learner complete many English-prompted sentence-production exercises on one open canvas.
6. Provide progressive hints without covering the writing area.
7. Check recognized Japanese answers deterministically against accepted Kanji, full-Kana, and grammatical variants with zero model calls.
8. Maintain persistent learner progress and attempt evidence locally.
9. Generate 10 novel sentence-production exercises offline by default from the enriched lexicon and grammar templates (`DeterministicGrammarLessonGenerator`).
10. Keep `GeminiGrammarLessonGenerator` available as an optional, schema-validated Settings mode.
11. Persist durable product state in on-device Room/SQLite.
12. Keep the entire core loop (reading, generating exercises, writing, recognition, and deterministic checking) 100% usable offline without AI configured.

---

## 7. Long-Term Goals

- personalized curriculum generation;
- spaced review driven by mastery evidence;
- kanji handwriting analysis;
- listening exercises;
- voice and speaking practice;
- adaptive lesson composition;
- richer AI annotations and diagrams on the canvas;
- cross-device synchronization;
- multi-user accounts.

These goals do not justify backend infrastructure in the MVP.

---

## 8. Non-Goals for MVP

The MVP will not include:

- social features;
- teacher/admin dashboards;
- leaderboards;
- complete N5–N1 content coverage;
- real-time collaboration;
- multi-agent orchestration;
- model fine-tuning per user;
- vector database or generic RAG framework;
- Kubernetes or microservices;
- PostgreSQL;
- a custom application backend;
- cross-device synchronization;
- offline local LLM inference;
- speech recognition;
- advanced calligraphy scoring.

---

## 9. Core User Experience

### 9.1 Home / Learning Hub

The home screen gives a compact view of:

- Continue Learning;
- Recommended Next;
- Today's Review;
- a small learning snapshot.

Analytics must remain secondary to learning actions.

### 9.2 One topic = one canvas

Examples:

- `～たいです`
- `に vs で`
- `て-form`
- katakana `シ / ツ / ソ / ン`

A lesson canvas can contain:

- lesson title;
- concise grammar explanation;
- examples;
- warnings and common mistakes;
- many exercises;
- user ink;
- recognition results;
- AI corrections;
- optional personal notes.

### 9.3 Canvas visual direction

The canvas background should be plain, quiet, and low-contrast.

Preferred characteristics:

- off-white or light neutral background;
- subtle optional dot/grid texture;
- minimal permanent chrome;
- floating pen/eraser/select/pan tools;
- minimal top bar;
- large uninterrupted writing areas;
- inline text instead of nested cards where possible.

Avoid:

- dashboard-like card grids inside the lesson;
- thick containers around every exercise;
- large AI panels;
- chatbot bubbles;
- decorative elements that compete with writing;
- modal transitions for routine practice actions.

### 9.4 Canvas interaction

The learner can:

- pinch to zoom;
- pan freely;
- select a movable element;
- drag lesson material to a new position;
- collapse or move reference material away;
- write with a stylus;
- erase strokes;
- complete multiple exercises on the same canvas;
- preserve layout and viewport state;
- reopen the lesson at the same layout.

Material text content is read-only, but its container can be repositioned.

### 9.5 World coordinates

All elements use world coordinates independent of screen pixels.

```text
screenX = worldX * scale + offsetX
screenY = worldY * scale + offsetY
```

Zooming must not mutate logical element coordinates or stored ink geometry.

---

## 10. Canvas Element Model

Initial element types:

```text
LessonTextElement
ExampleElement
ExerciseElement
InkElement
RecognitionElement
AiAnnotationElement
UserTextElement
```

Shared properties:

```text
id
lessonId
x
y
width
height
zIndex
type
movable
editable
selectable
locked
```

### LessonTextElement

- native rendered text;
- read-only content;
- movable;
- collapsible;
- selectable;
- persisted coordinates and width.

### ExerciseElement

Contains:

- prompt;
- target concept(s);
- semantic intent;
- vocabulary context;
- progressive hints;
- answer criteria;
- associated learner writing region.

The element does not need a visible card border in its normal state.

### InkElement

Contains vector stylus data, not a rendered PNG.

### RecognitionElement

Displays recognized Japanese text near the associated writing. It should be visually secondary to the handwriting.

### AiAnnotationElement

Contains concise AI feedback associated with an exercise, text range, or writing region.

---

## 11. Lesson Exercise Flow

Example prompt:

> I want to go to Japan.

Initial state:

```text
Practice 1
I want to go to Japan.

------------------------------------------------
large open handwriting space
------------------------------------------------

Hint
```

Learner writes:

```text
日本に行きたいです。
```

(or full-kana `にほんにいきたいです。` / directional variant `日本へ行きたいです。`)

End-to-end flow:

1. Android captures raw ink strokes with Jetpack Ink.
2. Raw strokes are persisted locally in Room.
3. ML Kit Digital Ink produces bounded Japanese recognition candidates locally.
4. `DeterministicAnswerChecker` normalizes candidates (Unicode NFKC, whitespace removal, terminal punctuation stripping) and matches them locally against the exercise's dual-script `acceptedAnswers` (zero AI / network calls).
5. Local deterministic persistence records the attempt and updates progress evidence.
6. Concise correct/incorrect feedback and matched/revealed answers appear inline near the writing.
7. The learner retries or continues directly to the next exercise on the same canvas.

Optional AI unavailability or failure never loses raw ink or blocks generating and checking local practice.

---

## 12. Progressive Hint System

### Hint 0 — Prompt only

```text
I want to go to Japan.
```

### Hint 1 — Vocabulary

```text
Japan = 日本, go = 行く
```

### Hint 2 — Grammar pattern

Exact canonical `grammar.pattern` for the lesson, e.g.:

```text
Vたいです
```

### Hint 3 — Reading aid

Kana reading fallback for key words (or romaji fallback where applicable), without revealing the full conjugated answer:

```text
日本 = にほん, 行く = いく
```

### Final fallback — Show answer

Only after explicit learner action.

### Hint presentation

Hints should appear inline or in a small anchored panel beside the current exercise. They must not cover the handwriting region.

### Hint usage as evidence

Each attempt records:

- hints opened;
- hint order;
- time before each hint;
- correctness after each hint;
- whether the learner later succeeded without the hint.

Correctness without hints contributes stronger mastery evidence than correctness after maximum assistance.

---

## 13. Grading Model

> **MVP Authority Rule:** Answer checking is 100% deterministic and local via `DeterministicAnswerChecker` (Unicode NFKC normalization, whitespace stripping, terminal punctuation stripping, and exact match against pre-generated Kanji, full-Kana, and grammatical `acceptedAnswers`). No LLM or network call is ever used to grade learner handwriting.

Future local diagnostic extensions may separate several dimensions without delegating correctness authority to an LLM:

### 13.1 Handwriting recognition confidence

How confident is the recognition pipeline that it correctly interpreted the strokes?

### 13.2 Meaning correctness

Does the answer express the requested meaning?

### 13.3 Grammar correctness

Are particles, conjugations, grammar, and word order acceptable?

### 13.4 Naturalness

Is the answer idiomatic or awkward while still understandable?

### 13.5 Target concept mastery

Did the learner demonstrate the specific lesson concept?

Example structured grade:

```json
{
  "correct": false,
  "meaningScore": 0.95,
  "grammarScore": 0.62,
  "naturalnessScore": 0.80,
  "errors": [
    {
      "type": "PARTICLE",
      "actual": "学校で行きます",
      "expected": "学校に行きます",
      "conceptId": "particle-ni-destination",
      "explanation": "Use に to mark the destination of movement."
    }
  ]
}
```

Feedback should remain concise by default. Deeper explanation appears only after the learner asks for it.

---

## 14. Probe System

The probe is an adaptive diagnostic, not a fixed placement test.

Its purpose is to identify the learner's **knowledge frontier**: what is reliable, what is fragile, and where performance begins to break down.

### MVP probe domains

1. kana recognition;
2. kana production/handwriting;
3. basic vocabulary;
4. particles;
5. verb conjugation;
6. sentence production.

### Adaptive behavior

The probe should not test every concept exhaustively.

```text
medium difficulty
      |
  correct?
  /     \
yes     no
 |       |
harder  easier
  \     /
   frontier
```

Probe scoring remains deterministic. AI may help choose a useful next question or explanation, but it must not invent mastery values.

---

## 15. Learner Model

### LearnerProfile

```text
nativeLanguage
targetLevel
learningGoal
studyPreferences
teachingPreferences
```

### KnowledgeState

```text
kana mastery
vocabulary mastery
grammar mastery
kanji mastery
production skill
```

### MistakeMemory

Examples:

```text
に vs で
は vs が
シ vs ツ
いる vs ある
```

### TeachingPolicy

Stores observed teaching preferences such as:

- preferred explanation depth;
- example-first vs rule-first preference;
- tolerance for romaji;
- useful topic domains;
- preferred exercise count.

These are observations, not hard constraints.

### SessionMemory

Stores recent learning activity, exercise history, and validated tutor decisions that are useful to retain.

---

## 16. Mastery Model

Mastery is deterministic and evidence-based.

A concept score may consider:

- answer correctness;
- attempts;
- hint level;
- response time;
- self-correction;
- retention over time;
- repeated error type;
- previous mastery;
- production vs recognition task type.

Example state:

```text
Concept: particle-ni
Mastery: 0.62
Attempts: 18
No-hint accuracy: 0.54
Hint-assisted accuracy: 0.81
Recent confusion: に vs で
```

AI may interpret these values but must not write arbitrary mastery numbers.

---

## 17. Curriculum Knowledge Graph

The curriculum is a canonical DAG stored locally in Room/SQLite.

### Node types

```text
kana
vocabulary
grammar
kanji
production
```

### Edge types

```text
PREREQUISITE
RELATED
CONFUSABLE_WITH
```

Example:

```text
basic particles
     |\
     | \
     v  v
     に  で
      \ /
       v
    に vs で
       |
       v
   movement verbs
       |
       v
     ～たい
```

The canonical graph defines valid learning dependencies. The personalized path is an overlay based on mastery, goals, mistakes, and review needs.

AI must not regenerate the canonical curriculum from scratch each session.

---

## 18. Personalized Learning Path

Path node statuses:

```text
LOCKED
READY
LEARNING
REVIEW
MASTERED
REMEDIAL
```

Possible tutor actions:

```text
NEXT_EXERCISE
RETRY
EXPLAIN
INSERT_PREREQUISITE
SCHEDULE_REVIEW
```

The set stays intentionally small for the MVP.

---

## 19. Learning Method / Tutor Loop

### Step 1 — Probe

Identify the learner's current frontier.

### Step 2 — Plan

Select relevant concepts based on:

- learner goal;
- prerequisites;
- mastery;
- mistakes;
- review schedule.

### Step 3 — Teach

Present a concise explanation grounded in curated data.

### Step 4 — Practice

Prefer active handwritten production and allow repeated exercises on the same canvas.

### Step 5 — Grade

Evaluate ML Kit handwriting recognition candidates deterministically against curated `answer_raw` or generated dual-script `acceptedAnswers` via `DeterministicAnswerChecker` (zero model calls).

### Step 6 — Update learner state

Deterministic engines update attempt evidence, mastery, mistakes, and review scheduling locally.

### Step 7 — Adapt

Local deterministic rules (or future bounded decision helpers) surface due reviews or fresh regenerated practice batches.

### Step 8 — Review

Weak or decaying concepts return to the learning queue.

---

## 20. Lesson Generation & Optional AI Boundary

The project does not use Pi Agent SDK or an LLM tutor loop in the MVP.

The Android app depends on a narrow, provider-neutral generation interface:

```text
GrammarLessonGenerator
  |-- DeterministicGrammarLessonGenerator (Default: offline lexicon + conjugator + templates)
  `-- GeminiGrammarLessonGenerator (Optional: opt-in Settings mode via user API key)
```

### Generation responsibilities

`GrammarLessonGenerator` (and optional Gemini mode when enabled) may only:

- produce concise supplemental grammar enrichment grounded in the selected `GrammarEntry`;
- generate exactly 10 English-prompted sentence-production handwriting exercises with validator-compliant hints (`vocabulary`, exact `grammar.pattern`, `readingFallback`) and dual-script Japanese `acceptedAnswers`.

### AI must never own

AI must not own:

- default offline exercise generation (`DeterministicGrammarLessonGenerator` owns the default offline path);
- answer grading or semantic correctness judgment;
- Room/SQLite access or persistence semantics;
- mastery or SRS interval calculation;
- canonical curriculum or vocabulary facts;
- arbitrary state mutation or application navigation.

### Generator modes

1. **Default mode (`Local Deterministic`)**: On-device `TemplateSentenceEngine` + `JapaneseConjugator` + enriched JLPT lexicon (`zero network`, `<50 ms`, formally verified across all bundled lessons).
2. **Optional mode (`Gemini AI`)**: User-configured API key stored via `ApiKeyStorage` in Settings; responses must pass `GeneratedLessonValidator` before Room snapshot persistence, and failures preserve the previous valid snapshot.

The domain layer does not depend on provider-specific response types.

---

## 21. Tutor Decision Contract

Keep model output narrow and structured.

Example:

```json
{
  "action": "RETRY",
  "message": "Use に for the destination of movement.",
  "targetConceptId": "particle-ni-destination",
  "reason": "The intended meaning is correct but the destination particle is wrong."
}
```

Allowed actions:

```text
NEXT_EXERCISE
RETRY
EXPLAIN
INSERT_PREREQUISITE
SCHEDULE_REVIEW
```

The response must be validated before local state changes occur.

---

## 22. Handwriting Architecture

### Android stack

- Jetpack Ink for low-latency stylus capture and vector strokes;
- ML Kit Digital Ink Recognition for Japanese handwriting recognition.

### Recognition pipeline

```text
Stylus
  |
Jetpack Ink
  |
vector strokes
  |
Room persistence
  |
ML Kit Digital Ink
  |
Japanese candidates
  |
recognized answer
```

Raw strokes should be preserved so recognition can be retried later with better context or models.

---

## 23. Android Responsibilities

The Android app owns both presentation and product state for the MVP.

Responsibilities:

- canvas rendering;
- viewport transformation;
- element selection;
- element movement;
- stylus capture;
- erasing;
- handwriting recognition;
- hint interaction;
- structured grading state;
- AI annotations;
- mastery engine;
- mistake memory;
- probe engine;
- curriculum graph;
- personalized learning path;
- review scheduling;
- local persistence;
- AI request orchestration.

Stack:

```text
Kotlin
Jetpack Compose
Material 3
Jetpack Ink
ML Kit Digital Ink
Coroutines / Flow
Room / SQLite
Firebase AI Logic / Gemini
kotlinx.serialization or equivalent validation layer
```

---

## 24. Local Persistence

Room/SQLite is the single durable source of truth for the MVP.

Core entities/tables:

```text
learner_profiles
knowledge_nodes
knowledge_edges
learner_mastery
lessons
lesson_elements
ink_strokes
exercise_attempts
hint_usage
mistake_memory
tutor_memories
review_schedule
```

### Ink storage

Ink should not be stored as one giant canvas JSON object.

Store strokes independently and associate them with the lesson and exercise/writing region.

Stroke data may use a compact serialized vector representation.

### Repository boundaries

Suggested repositories:

```text
LessonRepository
InkRepository
AttemptRepository
MasteryRepository
CurriculumRepository
ReviewRepository
TutorMemoryRepository
```

---

## 25. No Internal REST API

The Android app should not call a project-owned REST API for normal MVP operations.

Replace previous endpoints such as:

```text
/api/lessons
/api/ink
/api/tutor
/api/probe
```

with local repository/domain calls.

Only the external managed AI provider requires network access.

---

## 26. Lesson Content Strategy

Lesson content is structured, not stored as rendered images.

Material sections may include:

```text
title
shortExplanation
formationRule
examples
warnings
commonMistakes
relatedConcepts
```

Reference content may appear as movable/collapsible canvas elements.

Practice content should use as little framing as possible so the learner can dedicate most of the screen to handwriting.

AI may adapt examples and explanations, but canonical grammar facts come from validated reference data.

---

## 27. Personalization Signals

The system should collect locally:

- correctness;
- response time;
- hint level;
- retries;
- self-correction;
- handwriting recognition confidence;
- concept type;
- exercise type;
- recurring error category;
- retention after delay;
- learner-initiated review;
- skipped exercise;
- explanation requests.

These signals feed deterministic mastery and selected AI tutor context.

Do not send the entire local database to the model. Build the smallest context required for the current decision.

---

## 28. Spaced Review

The initial scheduler remains deterministic and local.

The scheduler decides **when** a concept is due. AI may decide **how** to review it.

Example:

```text
Scheduler:
particle-de is due today

AI tutor:
learner repeatedly confuses に and で
-> generate a contrastive sentence-production exercise
```

A future implementation may use FSRS.

---

## 29. Success Metrics

### Product metrics

- lesson completion rate;
- exercise completion rate;
- exercises completed per canvas session;
- handwriting recognition correction rate;
- average hint level per concept;
- no-hint accuracy;
- retry rate;
- mastery improvement over repeated sessions;
- review retention rate;
- tutor action completion rate;
- time from writing completion to visible feedback.

### UX quality metrics

- stylus latency feels natural;
- zoom/pan remains smooth with realistic lesson complexity;
- no accidental canvas movement while writing;
- learner can continue through several exercises without leaving the canvas;
- writable area dominates the practice screen;
- feedback appears near relevant writing;
- reopening a lesson restores expected spatial layout.

---

## 30. Performance Requirements

Initial expectations:

- stylus ink appears visually immediate;
- pan/zoom stays near display refresh rate under normal lesson complexity;
- handwriting recognition never blocks drawing UI;
- Room work does not block the main thread;
- AI requests never block local drawing or navigation;
- a normal lesson supports hundreds of elements/strokes without obvious degradation.

Exact budgets should be measured after the first working vertical slice.

---

## 31. Reliability Requirements

- raw learner ink must not be lost when AI grading fails;
- AI requests are retryable without duplicating local attempts;
- deterministic learner state updates are transactional;
- invalid AI responses fail validation instead of mutating storage;
- lesson material remains readable if AI is unavailable;
- handwriting recognition and local practice remain usable without AI;
- local database migration failures are surfaced clearly and do not silently discard data.

---

## 32. Privacy and Security

For MVP:

- do not embed production model-provider secrets in the APK;
- prefer Firebase AI Logic/App Check or another mobile-safe managed gateway;
- BYOK is acceptable only as an explicit personal/dev option;
- Room database files are not committed;
- logs avoid unnecessary learner content;
- only minimal context required for the current AI operation is transmitted;
- no account/auth system is required while the product remains single-user and local-first.

---

## 33. Observability

Keep observability lightweight for the MVP.

Useful local diagnostic events:

- session ID;
- lesson ID;
- attempt ID;
- recognition latency/confidence;
- AI request latency and result type;
- tutor action;
- mastery update result;
- persistence errors.

Never log provider secrets or full learner history unnecessarily.

---

## 34. MVP Vertical Slice

The first complete slice uses **～たいです**.

Required flow:

1. Open lesson canvas.
2. Display movable/collapsible reference material.
3. Pan and zoom.
4. Generate and show 10 English sentence-production prompts on the same open canvas offline via `DeterministicGrammarLessonGenerator`.
5. Write answers with a stylus (Kanji+Okurigana or full Kana).
6. Capture vector strokes with Jetpack Ink.
7. Persist strokes locally.
8. Recognize Japanese using ML Kit Digital Ink.
9. Show recognized text inline.
10. Check the answer locally via `DeterministicAnswerChecker` with zero model calls.
11. Update attempt and learning evidence state in Room.
12. Render concise feedback near the learner's answer.
13. Allow retry, regeneration of a fresh 10-sentence batch, or continuation directly to the next exercise on the same canvas.
14. Restore lesson state after reopening.

Initial exercise set: at least five `～たいです` exercises with particle variation.

---

## 35. MVP Implementation Phases

### Phase 1 — Canvas foundation — complete

- world coordinate model;
- pan/zoom;
- element selection;
- movable lesson text;
- persisted element layout.

### Phase 2 — Handwriting — complete

- Jetpack Ink stroke capture;
- eraser;
- InkElement persistence;
- ML Kit Japanese recognition;
- recognition debug/candidate view.

### Phase 2.5 — Local-first migration

Do this before building the remaining learning features.

- add Room entities/DAOs/repositories on Android;
- move lesson/layout persistence from server SQLite to Room;
- move ink persistence from REST to Room;
- remove `API_BASE_URL` dependency;
- add provider-neutral `AiTutorClient`;
- remove Pi SDK usage;
- remove Node/Fastify/Drizzle runtime from the target architecture;
- keep existing server code only temporarily until equivalent Android paths are working, then delete it.

### Phase 3 — Practice loop

- open low-frame exercise layout;
- multiple exercises on one canvas;
- progressive hints;
- attempt persistence;
- structured grade contract;
- inline recognition state;
- inline AI annotation rendering.

### Phase 4 — Learner model

- mastery engine;
- mistake memory;
- hint evidence;
- review schedule.

### Phase 5 — JSON-backed curriculum & deterministic checking — complete

- canonical 72-lesson N5 grammar dataset and 3 curated quizzes per lesson;
- non-grammar Kana, Vocabulary, and Kanji deterministic writing repositories;
- `GrammarLessonGenerator` + `GeneratedLessonValidator` contract;
- local `DeterministicAnswerChecker` with zero AI grading calls.

### Phase 5.5 — Deterministic lexicon-and-template sentence generator ([#13](https://github.com/chndranndr/study-canvas/issues/13)) — active plan

- `scripts/curriculum_pipeline.py` offline enrichment and zero-drift asset sync (`data/raw/` -> `data/` & `assets/content/`);
- `JapaneseConjugator`, `PromptRealizer`, and `TemplateSentenceEngine` (dual-script Kanji + Kana accepted answers, English `promptEn`);
- N5 end-to-end rollout first (72 lessons + 738 vocabulary entries) on a multi-level N5–N1 foundation;
- `Local Deterministic` as default offline generator, keeping `Gemini AI` as an optional Settings mode;
- formal verification gates (`FV-1`..`FV-5`) wired into `python scripts/repo.py eval` and `doctor`.

### Phase 6 — Probe

- adaptive probe session;
- six MVP probe domains;
- learner frontier output;
- initial personalized learning path.

### Phase 7 — Hardening

- error handling;
- Room migrations;
- AI retry behavior;
- persistence recovery;
- performance profiling;
- test coverage;
- release build.

---

## 36. Testing Strategy

### Android / domain

- coordinate transform unit tests;
- canvas state tests;
- stylus/gesture conflict tests;
- handwriting recognition adapter tests;
- hint progression UI tests;
- restore-state tests;
- Room DAO/repository tests;
- mastery engine unit tests;
- probe engine unit tests;
- curriculum traversal tests;
- tutor decision validation tests.

### AI regression evaluation

Maintain a small evaluation dataset containing:

- correct alternatives;
- particle mistakes;
- conjugation mistakes;
- unnatural but acceptable sentences;
- meaning-correct grammar-wrong answers;
- recognition/OCR-like errors.

AI provider or prompt changes should be checked against this set before release.

---

## 37. Target Repository Structure

```text
study-canvas/
├── android/
│   └── app/src/main/
│       ├── assets/content/          # mirrored canonical grammar, vocabulary, kana, kanji, templates
│       └── java/dev/studycanvas/app/
│           ├── canvas/              # world-space canvas models, ExerciseState, LocalCanvasRepository
│           ├── checker/             # AnswerNormalizer, DeterministicAnswerChecker
│           ├── data/                # Room AppDatabase, DAOs, entities, LearningEvidence
│           ├── generator/           # JapaneseConjugator, PromptRealizer, TemplateSentenceEngine (#13)
│           ├── grammar/             # GrammarModels, FuriganaUtils, GrammarContentRepository
│           ├── ink/                 # Jetpack Ink authoring, geometry, ML Kit recognizer, LocalInkRepository
│           ├── tutor/               # GrammarLessonGenerator, validator, Deterministic & optional Gemini adapters
│           ├── ui/                  # FantasyTheme, StudyCanvasScreen
│           └── writing/             # Kana, Vocabulary, and Kanji writing repositories
├── data/                            # raw N5-N1 datasets (data/raw/) and canonical mirrored JSON
├── docs/
│   ├── index.md
│   ├── PRD.md
│   ├── architecture.md
│   ├── knowledge-base.md
│   └── deterministic-sentence-generator-plan.md
├── scripts/
│   ├── repo.py
│   ├── curriculum_pipeline.py       # planned (#13): enrichment, sync, and --verify gate
│   ├── build-apk.bat
│   └── run-tablet-emulator.bat
└── README.md
```

---

## 38. Open Product Decisions

Resolved in [deterministic-sentence-generator-plan.md](deterministic-sentence-generator-plan.md) ([#13](https://github.com/chndranndr/study-canvas/issues/13)):
- **Default generator vs AI**: Local deterministic lexicon-and-template generation is the offline default; Gemini AI is kept as an optional Settings mode.
- **Exercise prompt language**: English (`promptEn`).
- **Curriculum rollout order**: Phased starting with complete N5 coverage end-to-end on a multi-level-ready N5–N1 pipeline.

Remaining open decisions (do not block Milestone 1):

1. Whether user-created freeform text notes become first-class canvas elements.
2. Exact handwriting stroke-order/calligraphy scoring beyond ML Kit recognition candidates.
3. Whether element movement is always enabled or uses an explicit layout/edit toggle.
4. Long-term mastery and SRS (e.g., FSRS) scheduling calibration once multi-level N4–N1 packs land.
5. Whether cross-device sync is ever necessary beyond single-tablet local storage.

---

## 39. Definition of MVP Done

The MVP is done when a learner can install the Android app on a tablet and complete this sequence completely offline (with no developer intervention or required API key):

1. browse the canonical N5 grammar library and non-grammar writing modes;
2. open a lesson canvas (e.g., `Vたいです`) with movable/collapsible native lesson text and 3 curated quizzes;
3. zoom and pan naturally in world coordinates while writing with palm rejection;
4. generate 10 novel English-prompted sentence-production exercises locally on the uncluttered canvas (and regenerate fresh 10-sentence batches on demand);
5. use progressive hints (vocabulary, exact grammar pattern, reading aid);
6. handwrite Japanese answers (in Kanji or full Kana) and receive inline ML Kit recognition + deterministic local checking (`DeterministicAnswerChecker`) with zero network calls;
7. optionally toggle Gemini AI generation in Settings when an API key is configured, without losing offline usability when unconfigured or offline;
8. have layouts, vector ink strokes, generated snapshots, and attempt evidence persisted locally in Room and restored after reopening the app.

At that point the core product hypothesis has been validated:

> **A stylus-first open practice canvas, deterministic lexicon-backed sentence generation and checking, and local Room persistence provide a fast, distraction-free Japanese production-learning experience without requiring a live LLM or backend in the critical loop.**
