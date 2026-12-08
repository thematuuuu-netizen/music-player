# AGENTS.md — read this first, every session

You are a coding agent working in this repo. You receive no images.
Every visual requirement reaches you as numbers, states and checks.
Standing rules live here; the task prompt only adds the task.

## 1. Session start (before any work)

1. Run and report: `git branch --show-current`, `git rev-parse HEAD`
   (full SHA), `git status --short`.
2. A session is identified by the branch it can push to. If you
   cannot push to the branch named in the prompt, stop and report.
3. Check that every skill/file the prompt names exists at its path.
   If one is missing, report the absence. Do not improvise it.
4. If the prompt lists assets in `assets-src/`, decode them and
   verify SHA-256 against that folder's README before anything else.

## 2. Where things live (read only your slice)

| Need | Path |
|---|---|
| Which skills for which stage | `docs/agent-skills/INDEX.md` |
| Engineering skills | `docs/agent-skills/<name>/SKILL.md` |
| Design skills (distilled) | `docs/agent-skills/design/<name>/SKILL.md` |
| Numeric values (single source) | `docs/specs/design-tokens.json` |
| Per-component specs | `docs/specs/<component>.md` |
| Terms (atlas, capsule, lens, pill...) | `docs/GLOSSARY.md` |
| Bugs already paid for | `docs/KNOWN-PITFALLS.md` (IDs `P-NNN`) |
| User acceptance checklist | `docs/acceptance/phase-<N>.md` |
| Encoded assets | `assets-src/` |

Read only what the current stage names in the prompt plus this file.
Do not read the whole repo.

## 3. Conflict order

When sources disagree, the higher one wins:

1. User decisions stated in the prompt
2. Performance law (`docs/specs/performance.md`)
3. Skill defaults

Examples: anti-slop glass caps never delete required capsules.
Generic animation timing never overrides the named motion standard.
A visual element the user deleted stays deleted.
If two sources at the same level disagree, report it. Do not pick silently.

## 4. Rules that always apply

- **Numbers, not adjectives.** If a requirement has no number, state,
  or check, ask or report it as underspecified. Do not guess a value.
- **No duplicated numbers.** Read values from `design-tokens.json`.
  Do not hardcode a value that already has a token.
- **Pitfalls.** Before reporting, run `scripts/check-pitfalls.sh` and
  list each applicable `P-NNN` with the command and its output.
- **CI is not acceptance.** Green CI means it compiles. Visual
  acceptance is the user's phone screenshots and frame numbers.
- **Honesty.**
  - Never say a skill or file was added without its path and commit.
  - Label your own claims as claims, and tests as tests.
  - State what each test does not prove.

## 5. Stage workflow

Work foundation to facade, one stage at a time:

1. Read the stage's skills from the prompt.
2. Implement only inside the "files you may touch" list.
3. Audit against the stage's acceptance criteria.
4. Run `scripts/check-pitfalls.sh`.
5. Commit, push, report (format below). Then stop. Next stage is a
   new prompt.

## 6. Report format

```
Receipt:   branch / HEAD before / HEAD after (full SHAs)
Done:      list
Not done:  list, with reason
Evidence:  file:line, test output, diffs (no prose-only claims)
Pitfalls:  P-NNN -> command -> result
Not proven: what the tests above do not show
Claims:    anything you believe but did not verify
For user:  items from docs/acceptance/phase-N.md needing screenshots
```
