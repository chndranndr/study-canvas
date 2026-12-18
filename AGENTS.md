بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ
“Bismillaahirrahmaanirrahiim”
“Dengan menyebut nama Allah Yang Maha Pemurah lagi Maha Penyayang.“

اللَّهُمَّ إنِّي أَسْأَلُكَ عِلْماً نَافِعاً، وَرِزْقاً طَيِّباً، وَعَمَلاً مُتَقَبَّلاً
Ya Allâh! Sesungguhnya aku memohon kepada-Mu ilmu yang bermanfaat, rezeki yang baik dan amalan yang diterima

# Project instructions

- Keep the product tablet-first and stylus-first.
- Keep canvas coordinates in world space; viewport pan/zoom is presentation state.
- Lesson material is native read-only text, never flattened into images.
- Keep on-device Room/SQLite as the durable source of truth for the MVP; bundled JSON owns canonical curriculum and lexicon facts.
- Deterministic local code owns curriculum data, default lexicon-and-template sentence generation, answer checking (`DeterministicAnswerChecker`), and persistence rules.
- Generated lesson/exercise payloads (from the default local deterministic generator or optional Gemini mode) must pass schema/validator checks before rendering or persistence; AI never grades answers or mutates learning state directly.
- Prefer the single `GrammarLessonGenerator` boundary (local deterministic by default, optional single-call Gemini mode) over multi-agent orchestration.
- If a backend is introduced later, run its typecheck before committing server changes.
- Keep Android dependencies on stable releases unless a feature explicitly requires pre-release APIs.

## Repository map

- Read [`docs/index.md`](docs/index.md) first for product, architecture, commands, and verification.
- Use [`docs/PRD.md`](docs/PRD.md) for intended product behavior and [`docs/architecture.md`](docs/architecture.md) for current layer boundaries.
- Record durable decisions, reliability/security constraints, quality evidence, and debt in [`docs/knowledge-base.md`](docs/knowledge-base.md).

## Verification

- Use `python scripts/repo.py doctor` before handoff.
- Use `python scripts/repo.py eval` for the focused curriculum, deterministic checking, and ink smoke path.
- Preserve the existing Gradle wrapper, Android scripts, tests, and CI workflow; do not add a parallel backend or task runner.
