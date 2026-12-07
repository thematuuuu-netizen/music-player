---
name: modular-architecture
description: Organize this repo by separation of concerns so bugs stay isolated and fixes stay clean.
---

# Modular Architecture — Separation of Concerns

Study references (checked 2026-12-07; study, do not copy wholesale):
- felipechaux/kmp-compose-multiplatform-skill (85 stars) — clean architecture
  based on Now in Android and official Google/JetBrains docs. KMP/Koin/Ktor
  parts do NOT apply here; this is native Android only.
- liuyi0808/android-review (21 stars) — Android review skills: clean
  architecture, Compose best practices, performance.
No strong dedicated modular-architecture agent skill exists on GitHub; this
file is the project skill, written from those references and our own rules.

## Boundaries in this repo
- `:design` — glass contract + variants, quality governor. No app screens.
- `:app` packages — `ui` (screens/lists/scroll), `ui/dock` (dock, tab bar,
  pill animation), `data`, `settings`, `theme`, `icons`. One responsibility
  per package; screens never reach into glass internals.
- `:benchmark` — measurement only; no production code.

## Rules
1. One concern, one place. If a change needs edits in three packages, the
   boundary is wrong — fix the contract, not the call sites.
2. Depend on contracts (`GlassBackend`, settings flow, state holders), never
   on another package's internals. Library types (Haze/Backdrop) never leak
   out of `:design`.
3. Package boundaries first; promote to a Gradle module only when build
   time, reuse, or enforcement measurably demands it.
4. No duplicated logic across packages; extract shared code behind one
   contract instead of copying.
5. Keep files small and named by responsibility. A file that mixes scroll,
   animation and glass is a defect, even if it compiles.
6. New feature = new package (or module) with its own checklist section,
   tests, and verify line — never appended into an existing screen file.
