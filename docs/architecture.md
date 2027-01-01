# Architecture

Study Canvas is a **local-first Android tablet app**. The product does not require a custom application backend for the MVP.

> Curated JSON owns curriculum facts, reviewed lesson content, and lexicon/template data. N5 sentence-production practice (10 English-prompted handwriting exercises per lesson) is produced through `GrammarLessonGenerator` — using local deterministic lexicon-and-template generation by default ([deterministic-sentence-generator-plan.md](deterministic-sentence-generator-plan.md)), with Gemini AI kept as an optional opt-in mode. ML Kit recognizes handwriting on device after its initial model download. The local answer checker grades recognized candidates deterministically.
```text
Android tablet
Kotlin + Jetpack Compose
  |
  |-- UI / canvas
  |   |-- zoomable world canvas
  |   |-- movable lesson material
  |   |-- open practice surface
  |   |-- minimal floating tools
  |   `-- inline recognition + concise feedback
  |
  |-- handwriting
  |   |-- Jetpack Ink stroke capture/rendering
  |   `-- ML Kit Digital Ink recognition
  |
  |-- deterministic learning domain
  |   |-- GrammarContentRepository (bundled level-specific grammar JSON)
  |   |-- Kana/Vocabulary/Kanji writing & Lexicon repositories
  |   |-- JapaneseConjugator + TemplateSentenceEngine (local deterministic synthesis)
  |   |-- DeterministicAnswerChecker (local NFKC & exact matching)
  |   |-- progressive hints
  |   `-- attempt evidence
  |
  |-- local data
  |   `-- Room -> SQLite (persists layouts, ink strokes, attempts, generated snapshots)
  |
  `-- lesson generation boundary (validated)
      `-- GrammarLessonGenerator
           |-- DeterministicGrammarLessonGenerator (offline default, #13)
           `-- GeminiGrammarLessonGenerator (HTTPS Gemini — optional opt-in mode)
```

## Architectural principles

### 1. Local-first

All durable product state lives on the Android device for the MVP:

- learner profile;
- curriculum/reference metadata;
- lesson state;
- canvas element positions;
- raw ink strokes;
- recognized text;
- attempts and hint usage;
- mastery and mistake history;
- review schedule;
- tutor memories that are worth persisting.

The app must remain usable for reading, writing, recognition, and deterministic review logic when the AI service is unavailable.

### 2. No custom backend for MVP

The MVP does not require:

- Node.js;
- Fastify;
- REST endpoints owned by this project;
- SSE;
- Drizzle ORM;
- a server-side SQLite database;
- Pi Agent SDK;
- an always-on server process.

If cross-device sync, multi-user accounts, or shared content become real requirements later, introduce backend infrastructure then rather than designing for it prematurely.

### 3. Deterministic code owns checking, curriculum, and default sentence synthesis

N4–N1 packs contain separate, authored grammar examples and offline quizzes, level-specific vocabulary, and licensed stroke-order guides. They do not use N5 sentence templates. The selected level is loaded lazily, and progress is filtered by its canonical lesson IDs. See [curriculum coverage](curriculum-readiness.md).

Build the reviewed pack with `python scripts/curriculum_pipeline.py`. The pipeline maps raw N5 IDs to the original numeric lesson IDs and preserves the original twenty vocabulary IDs. The app reads only the bundled copies. The Python compiler validates the four raw inputs against closed N5 schemas before writing or comparing either mirror. See the [N5 audit](n5-template-audit.md) for slot constraints and regression evidence. `python scripts/curriculum_pipeline.py --verify` validates the inputs and compares the emitted bytes to both mirrors.

`LexiconRepository` indexes eligible words by semantic group. `TemplateSentenceEngine` orders compatible bindings deterministically, excludes canonical examples, then takes ten bindings at the persisted generation ordinal. The same validator checks new batches and restored snapshots. Only valid batches replace the current snapshot. The optional Gemini switch controls explicit regeneration. First opening a lesson always uses local generation if there is no saved batch.


The bundled JSON datasets (mirrored between `data/*.json` and `android/app/src/main/assets/content/*.json` via a verified deterministic pipeline; see [deterministic-sentence-generator-plan.md](deterministic-sentence-generator-plan.md)) are the source of truth for lessons, curated quizzes, enriched vocabulary, and grammar templates.

On-device deterministic code owns:

- canonical grammar entries (72 N5 lessons preserving IDs `"1"`..`"72"`; higher-level curated lessons use namespaced IDs and deterministic keyed quizzes);
- enriched vocabulary morphology, semantic tags, valency frames, and dual-surface (`Kanji` + `Kana`) conjugation;
- default 10-exercise sentence-production synthesis (`DeterministicGrammarLessonGenerator`);
- curated quiz validation against `answer_raw`;
- handwriting answer checking via `DeterministicAnswerChecker`;
- attempt persistence;
- hint evidence;
- Room transactions.

Answer checking never calls Gemini or any other model.

### 4. AI is generation-only and optional

AI does not grade answers, make curriculum decisions, or control navigation, and is never required for offline sentence generation. When explicitly enabled as an optional mode in Settings, it only:

- produces optional supplemental enrichment notes grounded in the selected `GrammarEntry`;
- generates exactly 10 English-prompted sentence-production handwriting exercises with accepted Japanese variants.

The domain layer does not depend on Gemini-specific types. Both the default local deterministic generator and the optional Gemini adapter implement `GrammarLessonGenerator` and must pass `GeneratedLessonValidator` before persistence or rendering:
```text
GrammarLessonGenerator
  |-- DeterministicGrammarLessonGenerator (default: offline lexicon + conjugator + templates)
  `-- GeminiGrammarLessonGenerator (explicit Settings switch and API key)
        `-- generate(grammar: GrammarEntry, exerciseCount = 10, generationOrdinal = 0): Result<GeneratedGrammarLesson>
```

Alternative adapters may be added later:

- user-supplied API key for personal/dev builds;
- a tiny serverless proxy for another provider;
- another managed mobile-safe AI gateway.

Do not embed a production provider API secret in the APK.

## Layer boundaries

### UI / presentation owns

- Compose screens;
- world/screen coordinate transforms;
- pan and zoom;
- element selection and movement;
- stylus tool state;
- rendering ink;
- rendering recognition results;
- rendering AI feedback and hints;
- transient UI state.

### Handwriting owns

- Jetpack Ink stroke capture;
- vector stroke persistence format;
- eraser hit testing;
- ML Kit Digital Ink recognition;
- recognition candidates and confidence.

### Domain owns

- exercise evaluation evidence;
- mastery updates;
- recurring mistake detection;
- hint progression;
- adaptive probe rules;
- curriculum traversal;
- review scheduling;
- deciding what context is safe and useful to send to AI.

### Data owns

Room/SQLite is the single durable source of truth on-device.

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

Suggested core tables/entities:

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

### Optional AI boundary owns

When opted into via Settings, AI may only:

- generate optional supplemental grammar enrichment grounded in the selected `GrammarEntry`;
- generate exactly 10 new English-prompted sentence-production handwriting exercises with hints and accepted Japanese answers matching the `GeneratedGrammarLesson` contract.

AI does not own:

- default offline sentence generation (`DeterministicGrammarLessonGenerator` owns the default offline path);
- answer grading or correctness checking;
- Room/SQLite access;
- curriculum or lexicon source of truth;
- mastery or review state;
- application navigation.

## Grammar generation contract

Both `DeterministicGrammarLessonGenerator` (default) and `GeminiGrammarLessonGenerator` (optional) emit this narrow, schema-validated structure (`hints.pattern` must match `grammar.pattern`, and `acceptedAnswers` includes both Kanji and full-Kana Japanese variants):

```json
{
  "grammarId": "54",
  "enrichment": {
    "summary": "concise explanation",
    "formation": "pattern formation rule",
    "commonMistakes": ["mistake 1"],
    "notes": ["note 1"]
  },
  "exercises": [
    {
      "id": "generated-1",
      "promptEn": "I want to go to Japan.",
      "hints": {
        "vocabulary": "Japan = 日本, go = 行く",
        "pattern": "Place に/へ Vたいです",
        "readingFallback": "日本 = にほん, 行く = いく"
      },
      "acceptedAnswers": [
        "日本に行きたいです",
        "日本へ行きたいです",
        "にほんにいきたいです",
        "にほんへいきたいです"
      ]
    }
  ]
}
```

Validate the response before persisting or rendering.

## Practice canvas architecture

The lesson canvas is an **open writing workspace**, not a collection of dashboard cards.

```text
minimal top bar
floating pen tools

lesson reference material (movable / collapsible)

Practice 1 prompt
------------------------------------------------
large blank handwriting space

recognized text / concise feedback

Practice 2 prompt
------------------------------------------------
large blank handwriting space

Practice 3 ...
```

Rules:

- maximize writable area;
- keep permanent chrome small;
- do not wrap every exercise, recognition result, and feedback message in separate cards;
- use borders/background frames only when selection or hierarchy requires them;
- allow many exercises to coexist on one canvas;
- recognition and AI feedback appear inline near the relevant writing;
- lesson/reference content can be moved away or collapsed when the learner wants uninterrupted practice.

## Main runtime flow

```text
Stylus input
   |
Jetpack Ink
   |
raw vector strokes ---------------------> Room
   |
ML Kit Digital Ink
   |
bounded recognition candidates
   |
DeterministicAnswerChecker (local NFKC & exact match)
   |
acceptedAnswers from generated exercise or curated quiz
   |
local correct / incorrect feedback
   |
attempt persistence in Room
```

Checking an answer performs zero AI / network calls.
AI failure must never cause raw ink or attempt data to be lost.

## Android package structure

```text
android/app/src/main/java/dev/studycanvas/app/
├── MainActivity.kt
├── canvas/          # world-space models, ExerciseState, LocalCanvasRepository
├── checker/         # AnswerNormalizer, DeterministicAnswerChecker
├── data/            # Room AppDatabase, entities, DAOs, LearningEvidence (sole Room boundary)
├── generator/       # LexiconRepository, JapaneseConjugator, PromptRealizer, TemplateSentenceEngine
├── grammar/         # GrammarModels, FuriganaUtils, GrammarJsonDataSource, GrammarContentRepository
├── ink/             # Jetpack Ink authoring, geometry, ML Kit recognizer, LocalInkRepository
├── tutor/           # GrammarLessonGenerator, GeneratedLessonValidator, Deterministic & Gemini adapters, ApiKeyStorage
├── ui/              # FantasyTheme, StudyCanvasScreen
└── writing/         # Kana, Vocabulary, and Kanji deterministic writing repositories
```

## Deferred architecture

Do not add these until the product actually needs them:

- custom backend;
- authentication service;
- remote database;
- cross-device sync;
- multi-agent orchestration;
- vector database;
- Kubernetes/microservices;
- offline local LLM.
