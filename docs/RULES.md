# RULES — lessons carried into this repo

Read once, remember always. These are rules derived from the previous
project's failures; the failures themselves are not repeated here. Every
agent working in this repo checks its work against this file before pushing.

## Code quality
- No duplicated code: if the same logic appears twice, extract it behind one
  contract. Duplication is how fixes land in one copy and bugs survive in
  the other.
- No heavy code: one shared capture/blur for a surface, never a copy per
  element; no per-frame allocations, sampling timers, or shader recompiles;
  lazy lists, thumbnails decoded at display size.
- No incomprehensible code: small files, one responsibility each, names that
  say what the thing does. If a file needs a paragraph to explain, split it.
- No invented APIs, versions, or numbers. Verify signatures against tagged
  source; mark anything unverified explicitly and isolate it in one file.
- No fake errors or fake verification: report only what was actually run,
  measured, or seen. Green CI is not phone acceptance.

## Architecture
- Modular separation of concerns: glass, quality, dock, lists/scroll,
  animation, data, settings and benchmark each live in their own
  module/package behind a small contract. A scroll bug is fixed in the
  scroll section; it must not touch glass or animation.
- Package boundaries first; new Gradle modules only with measured need.
- Glass only on the floating layer (dock/mini-player/Now Playing controls).
  Lists and cards stay plain. Fixed tint; no per-frame background sampling.
- Adaptive quality by measured frame budget/thermals/power-save, never by
  brand or chipset name. Manual quality setting always available.

## Workflow
- Stage by stage: one phase at a time, in checklist order. Resume from the
  first unchecked box in `BUILD_CHECKLIST.md`; never redo finished work;
  never rebuild from zero unless the user explicitly says so.
- Save-as-you-go: commit AND push after every completed phase/step to the
  main repo branch, before starting the next. Never wait for a build, APK
  or CI run to push. WIP-push incomplete work.
- Auto-CI: after every push, attempt to dispatch the CI workflow; on failure
  say so plainly, do not retry repeatedly, do not block the next phase.
  Never modify `.github/workflows/`.
- Branch gate: confirm repo, branch and HEAD before the first push of a
  session and record the receipt in `BUILD_CHECKLIST.md`. Work on the wrong
  branch is wasted work.
- CI is Android arm64-v8a only. Builds on GitHub CI, never locally on the VM.
- Measurement/DevTools panels are debug-only, never in release. Install
  order: debug first, then release.
- Acceptance is the user's phone test/screenshots. State what a test does
  not prove before claiming success.
