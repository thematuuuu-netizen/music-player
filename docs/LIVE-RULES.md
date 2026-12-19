# LIVE-RULES.md — canonical rules, always read the latest from `main`

Updated: 2026-12-10 (Tehran). Owner: the user + Muse (orchestrator).
Source of this update: external system review (Gemini, brief-only),
each suggestion accepted or rejected by Muse; only accepted rules are
below. Rejected suggestions are listed at the end so no session
reintroduces them.

## How every session gets the latest rules (any branch)

This file lives on `main` and is the canonical, always-current rules
update channel for this repo, independent of which `arena/*` branch a
session was assigned.

1. At session start, before any edit, and again before each new phase:
   `git fetch origin main` then read the newest version with
   `git show origin/main:docs/LIVE-RULES.md`. If your branch already
   contains this file, still compare against `origin/main` and follow
   the newer dated version.
2. Report in your receipt: the `Updated:` date of the LIVE-RULES
   version you read. If you cannot fetch `main`, say so plainly in the
   receipt and follow your branch copy; never silently use stale rules.
3. Precedence on conflict: user decisions in the task prompt >
   this file (newest dated) > `AGENTS.md` > `docs/RULES.md` > skill
   defaults. Performance law and phone acceptance are never overridden.
4. Rule updates are committed to `main` by Muse/the user only.
   Coding-agent sessions never edit this file on their arena branch;
   they propose rule changes in their phase report instead. When an
   accepted arena branch is merged into `main`, this file comes with
   the merge unchanged.

## Current base (2026-12-10)

The phone-tested rebuild was accepted by the user as the base and
merged into `main` (PR #1, main HEAD `f3796f8`, containing rebuild
`b165014`). `main` is now the canonical base: every new session starts
based on main and must contain `f3796f8`. The old arena branch is
deleted when the next session starts. Known defects (battery, Now
Playing layout, toggle, theme lag, mini-player bug) are tracked in
the task prompt / KNOWN-BUGS; acceptance as base does not mean fixed.

## Glass decision (2026-12-10, supersedes liquidum-only glass)

Glass MATERIAL comes from the real QWEA0/Liquid-Glass-Android library
(JitPack `com.github.QWEA0:liquidglass:v2.0.11`, or its `:liquidglass`
module vendored verbatim) — never a hand-written imitation shader.
Capsules (tab bar, mini-player, Now Playing big capsule) use frosted
REGULAR material; buttons use clear low-blur CLEAR material.
Animations, springs, selection motion, icons and toggle behaviour
stay exactly liquidum (github.com/mohamedalsamrai/liquidum); changing
the material must not change motion or icons. The previous liquidum
glass material code is removed and replaced behind the glass
boundary, nothing else touched. Icons: white in dark mode, black in
light mode. The user may attach exactly two Now Playing reference
images (clean + colour-marked); that is the only image input.
Real phone music (MediaStore) is the primary library; the synthetic
50 are fallback only.

Local compile checks: if the agent environment actually has a working
Gradle/Kotlin toolchain, run a compile check before pushing and report
its output. If it does not (no wrapper, no Gradle), say so once and
let CI compile — never fake a local check, and never build on Muse's
VM. CI remains the APK builder; the phone remains acceptance.

## Accepted rules (2026-12-09)

1. **Honest self-QA.** Never claim a visual side-by-side comparison
   you cannot actually see. You receive only the images the task
   prompt names (2026-12-10: two Now Playing references). Produce renders/
   screenshots for the user where the toolchain allows, report the
   numeric checks behind them, and leave visual judgement to the
   user's phone. A fabricated visual pass is a failed phase.
2. **Automated guards over prose.** Mechanical pitfalls are enforced
   by `scripts/check-pitfalls.sh` and CI, not by re-reading prose:
   banned imports (Material, WebView), unguarded RuntimeShader draws
   that can reach a software canvas, launch smoke test, layout and
   library invariants (exactly 50 songs, 7 with covers, 43 coverless).
   `docs/KNOWN-PITFALLS.md` keeps the subtle shader/design traps with
   cause + guard; every mechanical rule that can be scripted, is.
3. **Every performance requirement has an owner.** Each perf claim in
   a report names its proof: CI test, script check, or user phone.
   Frame percentiles (p50/p95/p99) and jank % are claimed only when a
   real measurement tool (gfxinfo/Macrobenchmark) actually produced
   them. Otherwise: in-code zero-at-rest proofs (no backdrop samples,
   tickers or recompositions at rest) + phone feel. Unmeasured =
   unclaimed.
4. **Levyra is a note, never code.** Levyra (GPL) exists in this repo
   only as a written layout/control-placement reference. Zero Levyra
   source, asset or icon files in the repo — verify with
   `git ls-files` in the Phase 2 report. Glass material is QWEA0 (2026-12-10 decision above); motion,
   icons and toggle behaviour come from liquidum only.
5. **Delete superseded lines cleanly.** When a rule/spec line is
   replaced, remove the old line from repo docs instead of narrating
   its history to every session. Status summaries stay; archaeology
   goes. A prompt states current truth, not a museum of old rules.
6. **Checklist ticks are audited.** A `BUILD_CHECKLIST.md` box is
   ticked only when its verify line is met, and Muse audits ticks
   against the actual diff/commits. A tick without evidence is
   reverted to unchecked.
7. **Phase 4 audio spec first.** Before building Now Playing
   features, spec and record: Media3/ExoPlayer session wiring for EQ
   + pitch/speed, cover bitmap downsampling and cache limits, and
   library/state persistence. No audio feature is built on an
   unspecified lifecycle.
8. **Predictable phone-test tracks.** Inside the exact 50-song
   library, the cover, coverless+Halo and synced-lyrics cases must be
   reachable immediately (known positions, named in the phase
   report), so the user never hunts through 50 songs to test.
9. **Merge after acceptance.** After a phase is phone-accepted, its
   arena branch is merged into `main` and the next session bases on
   `main`'s new SHA. Never merge mid-work, never before acceptance.
   The hard gate (branch + HEAD ancestor check) always applies.
10. **One prompt, spec moves into the repo.** The user receives and
    forwards ONE self-contained prompt, never file-plus-text. As the
    full spec is committed into repo docs, future prompts shrink to
    an execution packet: hard gate, phase scope, exact slice paths to
    read, and new user decisions not yet in the repo. Until then, the
    single self-contained prompt is the truth and must not contradict
    repo docs; contradictions are reported, not silently resolved.
11. **Context7: one attempt, then fallback.** Try Context7 once per
    session for library API docs. If the lookup fails in the
    environment, record the failure once and use official docs.
    Never burn turns retrying, never guess an API signature.

12. **One live branch only (user order, 2026-12-09).** This repo keeps
    exactly two branches: `main` (canonical rules home, later the real
    base after merge) and ONE live arena branch the current coding
    session pushes to. Arena assigns a new branch per session, so when
    a new session/branch starts, the previous arena branch is deleted
    once its tip is contained in the new branch or merged into `main`.
    Old arena branches are never kept "just in case" — git history
    preserves the commits. Muse verifies the branch list after every
    cleanup and reports the remaining branches as evidence.

## Rejected suggestions — do not reintroduce

- Hard-stop after Phase 2 waiting for the phone test. The user ordered
  building everything without stopping; glass sits behind a boundary,
  so a rejected glass does not invalidate screens. The Phase 2 phone
  verdict still jumps the queue as the first fix.
- Deleting the Context7 rule. User-approved 2026-12-09; failure in
  one environment triggers the official-docs fallback (rule 11).
- Vendoring the whole liquidum source into this repo. Pinned upstream
  commit + file:line mapping table is the mechanism.
- Wholesale deletion of design skills, skill provenance, or the
  categorised skill tree. Sessions read only their phase slice;
  provenance exists because unverified skill claims broke trust once.
