# Study Canvas repository map

Study Canvas is an Android-only, local-first Japanese learning workspace. This page is the shortest route to the current product, architecture, commands, and agent workflow.

## Product

- [README](../README.md) — product summary, stack, and quick start.
- [PRD](PRD.md) — product intent, UX principles, scope, and acceptance criteria.
- [Architecture](architecture.md) — runtime flow, layer boundaries, persistence, and AI contract.
- [Knowledge base](knowledge-base.md) — current decisions, quality, reliability, security, plans, and technical debt.
- [Deterministic sentence generator plan](deterministic-sentence-generator-plan.md) — implementation and verification plan for [#13](https://github.com/chndranndr/study-canvas/issues/13) (offline lexicon enrichment, conjugation/template engine, E2E scenarios, and formal verification).
- [Curriculum readiness and coverage](curriculum-readiness.md) — N5–N1 inventory, content boundaries, and validation.
- [Advanced kanji](advanced-kanji.md) — pinned source data and licence information.
- [N5 template audit](n5-template-audit.md) — per-lesson counts, examples and regression checks.

## Run and verify

From the repository root:

```text
python scripts/repo.py setup
python scripts/curriculum_pipeline.py --verify
python scripts/advanced_curriculum.py --verify
python scripts/build_advanced_kanji.py --verify
python scripts/repo.py check
python scripts/repo.py eval
python scripts/repo.py doctor
```

To rebuild both N5 curriculum mirrors after editing the reviewed inputs, run `python scripts/curriculum_pipeline.py`. For the new authored packs, update canonical `data/` files and run `python scripts/advanced_curriculum.py` to synchronize the Android mirrors. Kanji rebuilds additionally require the pinned upstream inputs described in the advanced-kanji document.

The Android-specific helpers remain available:

- `scripts/build-apk.bat [debug|release|check]` builds or checks the APK workflow.
- `scripts/run-tablet-emulator.bat [start|install|stop|status]` manages the configured tablet emulator on Windows.

`dev` starts the tablet emulator on Windows; on other hosts it builds the debug APK through the Gradle wrapper.

`doctor` verifies curriculum mirror bytes and validates this map, the manifest, documentation links, architecture boundaries, startup logging, and recorded checks. `gc --dry-run` reports only known reproducible Android build/cache output.

## Build and publish an APK with GitHub Actions

This workflow publishes a **public GitHub Release** with a signed APK.

1. Merge the changes to release into `main`. Leave the Gradle version unchanged.
2. Open [Release Android APK](https://github.com/chndranndr/study-canvas/actions/workflows/release-apk.yml), choose **Run workflow** on `main`, select **patch** (default), **minor**, or **major**, then click **Run workflow**. From `0.1.0` these produce `0.1.1`, `0.2.0`, or `1.0.0`. Each increments `versionCode` by one. After verifying the APK, the workflow pushes the Gradle version commit and tag together.
3. Once the run succeeds, download `study-canvas.apk` and its SHA-256 checksum from [Releases](https://github.com/chndranndr/study-canvas/releases).

For a manual tag push, first increment both Gradle fields yourself and push a new tag matching the release commit's `versionName` (for example, `v0.1.1`). Use only one trigger per version. Keep the existing `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD` repository secrets so updates use the same signing key.

## Agent workflow

1. Read [AGENTS.md](../AGENTS.md), this map, and the relevant source-of-truth document.
2. Reuse the existing Gradle wrapper, scripts, tests, and CI workflow.
3. Run `python scripts/repo.py doctor` before handoff.
4. Use `python scripts/repo.py eval` for the focused curriculum → checking → ink smoke path.
5. Record durable decisions or debt in [knowledge-base.md](knowledge-base.md), not in transient build output.
