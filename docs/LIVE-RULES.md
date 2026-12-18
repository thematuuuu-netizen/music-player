# LIVE-RULES.md — canonical rules, always read the latest from `main`

Updated: 2026-12-18 (Tehran). Owner: the user + Muse (orchestrator).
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


## Approved interaction sources — exact addresses (2026-12-18)

These are the ONLY approved external sources for the interactions
below. Read the named source file yourself before implementing; cite
file:line for every ported value. Never copy another repo's glass
material: glass stays QWEA0, icons stay the app's own.

- **Press glow on glass buttons — PrismalAGSL.**
  Repo: https://github.com/styropyr0/PrismalAGSL (MIT, 76 stars when
  checked 2026-12-17; inspected commit `8f9d116`, 2026-12-16).
  Exact file:
  `Prismal/src/commonMain/kotlin/com/styropyr0/prismal/interactive/PrismalPressRipple.kt`
  Behaviour to port exactly: light appears in the glass at the finger,
  follows the finger, flat wash + radial highlight, spring in/out
  (damping 0.5, stiffness 300; wash alpha 0.08, highlight alpha 0.15,
  radius 1.5x min dimension; non-AGSL fallback wash alpha 0.25).
  Apply to ALL glass buttons EXCEPT tab bar, toggle, and the ruler
  speed slider. Layer on QWEA0 glass; do not import Prismal glass.
  Live demo: https://styropyr0.github.io/PrismalAGSL/
- **Ruler speed slider — PrismalAGSL ruler selector** (same repo).
  Exact file:
  `Prismal/src/commonMain/kotlin/com/styropyr0/prismal/components/PrismalRulerSelector.kt`
  Behaviour: tick ruler slides under a fixed centre needle, ticks
  magnify near centre, pill value bubble.
  Range 0.25x-1.75x continuous, two-decimal readout, reset 1.00x.
- **Selection, springs, press motion, toggle — liquidum.**
  Repo: https://github.com/mohamedalsamrai/liquidum (MIT).
  Tab bar/selection/springs in `lib/src/tab_bar/` and `lib/src/lens/`;
  sheet presentation in `lib/src/glass_sheet.dart`; menu liquid morph
  in `lib/src/glass_menu.dart` (`_MorphSprings`). Substitute QWEA0
  glass + app icons for liquidum glass/icons at every dependency.
- **Now Playing entry morph + search merge.** Motion/springs:
  liquidum `lib/src/glass_menu.dart` (`_MorphSprings`, Liquid Morph)
  for the capsule morphing up when a song is tapped, and liquidum
  `lib/src/tab_bar/minimize.dart` (search circle grows into the field,
  searchOpen response 0.3 damping 0.78) for search opening. Glass melt
  neck: QWEA0 Liquid Merge `setSecondaryShape` on the app's own QWEA0
  glass. Never merge/interfere with the tab-bar capsule. Settled Now
  Playing/search states stay exactly as specified; morph is transition
  only. Drag-linked backdrop blur/dim/scale (Control-Center style) is
  implemented as alpha/scale of a pre-blurred backdrop tied to drag
  progress, never animated blur radius per frame.
- **Tab page transition.** liquidum UIKit crossfade: outgoing page
  fades/blurs to radius 4pt, fade spring response 0.255 damping 0.86
  (`lib/src/tab_bar/minimize.dart`); tab bar/selection/mini-player
  untouched, per-tab scroll/state preserved.
- **Overscroll, all tabs — compose-cupertino.**
  `CupertinoOverscrollEffect` (example app,
  `example/composeApp/src/commonMain/kotlin/CupertinoOverscrollEffect.kt`).
  One rubber-band overscroll on every scrollable tab, not Songs only.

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

## Lesson loop — the repo is the agent's memory (added 2026-12-18)

The coding agent has no memory between sessions; this repo is its
memory. Binding on every session, every round:

1. Before any code, read `docs/agent-skills/LESSONS-SKILL.md` on your
   working branch if it exists. Its lessons are proven failures from
   the user's phone verdicts; repeating one is a defect, not bad luck.
2. As the final step of every round, create or update that file with
   this round's lessons and commit/push it with the round's work.
   One short entry per lesson: date, the user's phone verdict, the
   proven root cause, the rule that prevents a repeat, and the
   guard/test that enforces it.
3. Lessons come only from evidence — a phone verdict, a crash trace,
   a proven root cause. Never from speculation, and never the agent
   grading its own work. A lesson a later verdict overturns is
   corrected in place, not duplicated.
