# Phase 1 — clean rebuild boundary acceptance

## Automated checks

- The legacy app/design UI, glass, ambient, atlas, and selection implementations
  and their implementation-pinning tests are absent.
- Preserved untouched: `AGENTS.md`, `docs/RULES.md`, `docs/agent-skills/**`,
  `assets-src/default-covers/**`, all seven decoded cover assets,
  `SyntheticLibrary.kt`, `AppIcons.kt`, and `CrashCapture.kt`.
- `LiquidumSourceMap.kt` remains audit metadata only; it is not a product
  rendering implementation.
- The Phase 1 launch shell centers `Music Player` at 24sp Medium. Light theme:
  `#E9E9E6` background / `#262625` text; night theme: `#1F1F1D` background /
  `#F2F2EF` text. The launch window and Compose root use the same background
  resource. The user reported blank white on `085b580`; this change has not yet
  been retested on the phone.
- Exactly one launcher activity and one `applicationId` remain; release has an
  `arm64-v8a` ABI filter and CI's `:app:assembleRelease` succeeds. Inspect the
  uploaded APK bytes for APK count, package ID, and native ABI entries before
  marking the one-app/release check complete. The sandbox's one retry on the
  current artifact returned EOF from the artifact-storage host, so inspection
  is still pending.
- `:design` remains available to the existing test-design workflow, but does
  not contain legacy product code or depend on the removed glass libraries.
- `scripts/check-pitfalls.sh 1` passes.
- Existing CI workflows are unchanged. A CI build result is recorded in
  `BUILD_CHECKLIST.md`; local compilation is not claimed without a toolchain.

## Not acceptance

This phase does not claim the rebuilt app's product UI, glass behavior, device
launch, visual quality, or performance. Those require their later-phase checks
and POCO X6 Pro evidence.
