# Prompt template (docs/prompts/TEMPLATE.md)

Standing rules are in `AGENTS.md`. Do not repeat them here.
Write the technical parts in English with terms from `docs/GLOSSARY.md`.
Delete any section that does not apply.

---

## Stage
`<N> — <name>` (foundation → facade). One stage per prompt.

## Goal
One or two sentences: what exists after this stage that does not now.

## Read first
Only these skills and docs, by path:
- `docs/agent-skills/...`
- `docs/specs/<component>.md`
If a path does not exist, report it. Do not improvise.

## Requirements
One block per component. Each block has:
- **Structure:** order, relative position, proportions
- **Values:** token names from `design-tokens.json` (not raw numbers),
  plus any new number with its unit
- **States:** rest / press / drag / release / motion / disabled
- **Behaviour:** what changes, what must not change
- **Check:** a measurable pass/fail test (pixel test, frame-delta
  assertion, grep, benchmark threshold)

## Decisions already made (cannot be reopened)
- e.g. "Bass glow stays; flat pill selection is deleted."

## Out of scope
What must not be touched or changed in this stage.

## Files you may touch
Paths or globs. Anything else needs a report, not an edit.

## Pitfalls to check
IDs from `docs/KNOWN-PITFALLS.md`, e.g. `P-003, P-007`.

## Done means
Checklist the agent can verify itself. Then list what the user must
verify (from `docs/acceptance/phase-<N>.md`).

---

## Filled example (from the existing excerpts)

**Stage:** 3 — bottom bar selection

**Requirements — selection icon atlas**
- Structure: selected icon clipped to the pill in every state.
- States: motion, rest, press, drag, release. At rest only the
  selected icon uses `accent`.
- Behaviour: one selection material in motion and rest. No swap
  between active-lens and flat pill. Glass is captured and refracted
  with cylindrical edge refraction, never replaced by a flat fill.
- Check: pixel-level test per state asserting the clip and the single
  accent-coloured icon.

**Requirements — bass reaction**
- Values: band 20–140 Hz, FFT 4096, dB-normalised 0..1, smoothing 0.85
  both directions, brightness cap +8%.
- Behaviour: reaction strictly proportional to bass magnitude. Runs
  only while playing. Pause eases to stop at the current phase and
  never resets time.
- Check: unit test with synthetic kick pulses; assert max
  frame-to-frame brightness delta ≤ `<threshold token>` and no
  brightness above base +8%.

**Pitfalls to check:** P-001 (selection/atlas), P-006 (bass blinking)
