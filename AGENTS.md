# AGENTS.md — read this first, every session

You are a coding agent working in this repo (Kotlin/Compose music
player). You receive no images. Every visual requirement reaches you
as numbers, states and checks. Standing rules live here; the task
prompt only adds the task.

Words: a **phase** is one step of the project (Phase 1..5, see
`docs/agent-skills/INDEX.md`). An **animation phase** is the time
position inside a motion or shader. Terms: `docs/GLOSSARY.md`.

## 1. Session start (before any work)

1. Run and report: `git branch --show-current`, `git rev-parse HEAD`
   (full SHA), `git status --short`.
2. A session is identified by the branch it can push to. If you
   cannot push to the branch named in the prompt, stop and report.
3. Check that every skill/file the prompt names exists at its path.
   If one is missing, report the absence. Do not improvise it.
4. If the prompt lists assets in `assets-src/`, decode them and
   verify SHA-256 against that folder's README before anything else.

## 2. What to read

Always: this file, `docs/KNOWN-PITFALLS.md`,
`docs/specs/performance.md`, `docs/specs/design-tokens.json`.
Then only the slice the prompt names:

| Need | Path |
|---|---|
| Skills for the phase | `docs/agent-skills/INDEX.md` |
| Engineering skills | `docs/agent-skills/<name>/SKILL.md` |
| Design skills (distilled) | `docs/agent-skills/design/<name>/SKILL.md` |
| Per-component specs | `docs/specs/<component>.md` |
| Terms | `docs/GLOSSARY.md` |
| User acceptance list | `docs/acceptance/phase-<N>.md` |
| Encoded assets | `assets-src/` |

Do not read the whole repo. Root `docs/agent-skills/SKILL.md` is stale
(View-system era); ignore it.

## 3. Conflict order

When sources disagree, the higher one wins:

1. User decisions stated in the prompt
2. Performance law (`docs/specs/performance.md`)
3. Skill defaults

Examples: anti-slop glass caps never delete required capsules.
Generic animation timing never overrides the named motion standard.
A visual element the user deleted stays deleted.
If two sources at the same level disagree, or a number in a prompt
differs from `design-tokens.json`, report it. Do not pick silently.

## 4. Rules that always apply

- **Numbers, not adjectives.** If a requirement has no number, state,
  or check, report it as underspecified. Do not guess a value.
- **One source for numbers.** Read values from `design-tokens.json`.
  Do not hardcode a value that already has a token.
- **Skills.** A design skill is a distilled `SKILL.md` carrying
  `source:`, `verified:` (date) and `conflicts:` lines. A skill you
  could not read in full is absent. Never claim to have followed it.
- **Pitfalls.** Run `scripts/check-pitfalls.sh <phase>` before
  reporting. For every applicable `P-NNN`, give the check and its
  output. A failed automated check means the phase is not finished.
- **CI is not acceptance.** Green CI means it compiles. Visual
  acceptance is the user's phone screenshots and frame numbers.
- **Evidence over attribution.** Back claims with file:line, test
  output or diffs. Do not write "skill X produced decision Y".
- **Honesty.** Never say a file or skill was added without its path
  and commit. Label your own claims as claims. State what each test
  does not prove.

## 5. Phase workflow

Work foundation to facade, one phase at a time:

1. Read the phase's skills from the prompt.
2. Implement only inside the prompt's "files you may touch" list.
3. Audit against the prompt's checks and `docs/KNOWN-PITFALLS.md`.
4. Run `scripts/check-pitfalls.sh <phase>`.
5. Commit, push, report (format below). Then stop. The next phase is
   a new prompt.

## 6. Report format

```
Receipt:    branch / HEAD before / HEAD after (full SHAs)
Done:       list
Not done:   list, with reason
Evidence:   file:line, test output, diffs (no prose-only claims)
Pitfalls:   P-NNN -> check -> result (all applicable IDs)
Script:     pasted output of scripts/check-pitfalls.sh <phase>
Not proven: what the tests above do not show
Claims:     anything you believe but did not verify
For user:   items from docs/acceptance/phase-<N>.md needing screenshots
```

Always read: AGENTS.md + docs/KNOWN-PITFALLS.md. Everything else: only the current phase slice.

## Self-verification before user phone check
Before asking the user to test, run every automated check yourself:
`scripts/check-pitfalls.sh`, unit/pixel tests, synthetic-signal tests,
benchmark p95 frame time, contrast calculation, golden screenshots
where the toolchain allows. Report numbers, not adjectives. The
user's phone is the final visual acceptance, not the first test.

## 7. Library API verification (Context7)

Before writing code against any library API (Jetpack Compose, AndroidX,
Kotlin, Media3/ExoPlayer, AGSL/RuntimeShader, and Gradle), look up current
documentation via Context7 (`https://github.com/upstash/context7`, e.g.
`npx ctx7 setup` / `ctx7` CLI when reachable in the environment) or official
documentation when Context7 cannot be reached in the environment (and state
that inability in the report). Never guess an API signature, parameter, or
version from memory. Always check against the exact library versions pinned
in `gradle/libs.versions.toml` rather than assuming latest APIs, and record
in each phase report which APIs were verified through Context7 or official
docs.

Boundaries: Context7 is for library API facts only. It never overrides the
pinned `mohamedalsamrai/liquidum` source for glass/motion, never overrides
§5/§6 product/gradient numbers, and is not a justification to upgrade or add
dependencies (any dependency or version change requires explicit justification
in the phase report).
