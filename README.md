# Music Player

Native Android music-player rebuild for the POCO X6 Pro acceptance device.

## Status

Phase 0 source audit is complete. Phase 1 is the clean rebuild boundary; the
product UI is intentionally not present yet. The launch shell displays only
“Music Player” on a neutral theme background. The retained source is limited to
the launch/crash-capture shell, the deterministic synthetic library, the custom
vector icon set, protected cover assets, and the Phase 0 Liquidum source map.
See [`BUILD_CHECKLIST.md`](BUILD_CHECKLIST.md) for the ordered rebuild and
verification status.

The package is configured as `com.spike.glass`; release has one app module and
an `arm64-v8a` NDK ABI filter. CI assembles the release artifact, but its APK
bytes have not yet been inspected. `:design` remains only as the existing
test-design workflow entry point until the new glass core is added.

## Project rules

- Read [`AGENTS.md`](AGENTS.md) and [`docs/RULES.md`](docs/RULES.md) before
  changing code.
- Liquidum is the sole glass/motion reference; its pinned source and adopted
  values are recorded in `app/src/main/kotlin/com/spike/glass/app/LiquidumSourceMap.kt`.
- The user's phone screenshots and measured frame data, not a green CI build,
  are the visual/performance acceptance.
