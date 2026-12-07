# MUSIC PLAYER — glass spike

Measurement spike for a native Android music player with an Apple Music-like layout.
Goal: prove the glass dock (mini-player + tab bar) stays light on every Android
chipset/GPU tier (MediaTek/Snapdragon/Exynos, Mali/Adreno/Xclipse, 60/90/120 Hz)
before building the full app. The previous Flutter attempt failed on glass cost;
this spike exists so that does not repeat.

## Status (2026-12-07)

Skeleton complete on paper, assembled from three staged deliveries. **Nothing has
been compiled, built, or measured yet.** Next step: CI build, fix compile errors,
install on a real phone, run the benchmark variants.

## Layout

- `:design` — `GlassBackend` contract, five variants V0–V4, adaptive quality
  tiers/governor (frame budget + thermals + power save), governor unit tests.
  Haze/Backdrop types never leave this module.
- `:app` — Songs (5,000 synthetic), Artists, Settings (DataStore: glass quality
  Auto/High/Balanced/Lite/Matte default Auto; Show tab labels default off;
  variant switch). One shared blur for the whole dock, icon-only iPhone-style
  tab bar, selection pill moves by translation only, lens only while touching.
  No Material components. Intent extras: `glass_variant` (V0–V4),
  `glass_tier` (High/Balanced/Lite/Matte), `start_tab` (Songs/Artists/Settings).
- `:benchmark` — Macrobenchmark for V0–V4 (Songs fling, tab switch, Artists
  first frame, thermal soak), FrameTimingMetric. See
  `part3-guide-and-results.html` for the assembly guide and empty results table.

Variants: V0 no glass (baseline), V1 Haze blur + plain pill, V2 Haze blur +
Haze Glass pill, V3 Kyant0 Backdrop blur + lens pill, V4 frosted matte.

## Unverified (fix at first build)

- Haze 2.2.0 imports/signatures — only in `design/.../glass/HazeBackend.kt`.
- Backdrop 2.0.2 imports/signatures — only in `design/.../glass/BackdropBackend.kt`.
- AGP 9.0.0, compileSdk 37.1 DSL, `isShrinkResources` — `gradle/libs.versions.toml`,
  module `build.gradle.kts` files.
- activity-compose 1.11.0, datastore-preferences 1.1.7 — version catalog.
- Whether the pill lens samples the right region while moving by translationX —
  device check only.
- Baseline Profile is half-in: generator class exists, full pipeline needs
  app-module changes (non-minified build type or baselineprofile plugin,
  profileinstaller dependency).
- No Gradle wrapper jar; CI uses setup-gradle 9.1.0 (unverified pairing with AGP 9).

## Rules for whoever works here

- Builds on GitHub CI only (Android arm64-v8a); never build locally on the VM.
- Commit and push after every completed step; WIP-push incomplete work.
- Glass only on the dock; lists/cards stay plain. One shared blur, no per-icon
  backdrop copies, fixed tint (no per-frame background sampling).
- Acceptance is the phone test, not green CI.
- A GPT research document is pending review and may amend this plan; check the
  latest handover note before large changes.
