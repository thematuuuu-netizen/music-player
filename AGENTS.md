# AGENTS.md — master instruction for this repo

Read this first, before any phase. Then `docs/RULES.md` (read once, remember
always, check every push against it), `README.md`,
`docs/oem-glass-architecture.md`, `docs/gpt-research-review.md`, and the
relevant skill in `docs/agent-skills/` for the phase you are doing
(`modular-architecture-SKILL.md` for any structural change).

## Rules

- Modular separation of concerns: each concern (glass, quality, dock,
  lists/scroll, animation, data, settings, benchmark) lives in its own
  module/package behind a small contract. A bug is fixed in its own place
  without touching the rest. Never merge concerns into shared files; never
  create new Gradle modules without measured need — package boundaries first.
- Save-as-you-go: commit AND push after every completed phase/step, before
  the next. Never wait for a build/APK/CI to push. WIP-push incomplete work.
  Unpushed work is lost when the session/credits end.
- Auto-CI: after every push, attempt to dispatch
  `.github/workflows/build-spike.yml` via the GitHub API. If dispatch fails
  (403/no permission), say so plainly, do not retry repeatedly, do not block
  the next phase. Never modify `.github/workflows/` — the user applies
  workflow changes via the web UI.
- CI is Android arm64-v8a only. Other platforms' failures do not matter.
- Builds happen on GitHub CI, never locally on the VM.
- Update `BUILD_CHECKLIST.md` in the same commits as the work; `[x]` only
  when that step's verify line is met. Resume from the first unchecked box;
  never redo finished work; never rebuild from zero unless the user
  explicitly says so.
- No duplicated, heavy, or incomprehensible code; no invented APIs/numbers;
  no fake errors or fake verification. See `docs/RULES.md`.
- Measurement/DevTools panels are debug-only, never in release. Install
  order for a successful build: debug first, then release.
- Acceptance is the user's phone test/screenshots, not green CI. Never claim
  visual verification or performance wins you did not measure.
- Design comes from the docs/skills, never invention. Glass code comes
  exactly from the pinned libraries behind `GlassBackend`; verify signatures
  against tagged source, check license before copying any reference code.
- Optimization reduces cost, never the look: one shared blur, no per-icon
  backdrop copies, fixed tint, lens only while touching, pill by
  translation only.
- Branch gate: before the first push of a session, confirm repo, current
  branch and HEAD, and write the receipt into `BUILD_CHECKLIST.md`.
