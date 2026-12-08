# Prompt template (docs/prompts/TEMPLATE.md)

Standing rules are in `AGENTS.md`. Do not repeat them here.
Write the technical parts in English with terms from `docs/GLOSSARY.md`.
Delete any section that does not apply.

---

## Phase
`Phase <N> — <name>` (numbers as in `docs/agent-skills/INDEX.md`).
One phase per prompt.

## Goal
One or two sentences: what exists after this phase that does not now.

## Read first
Only these skills and docs, by full path:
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
- **Source:** which source owns it (liquidum or QWEA0), see GLOSSARY
- **Check:** a measurable pass/fail test (pixel test, frame-delta
  assertion, grep, benchmark threshold)

## Decisions already made (cannot be reopened)
- e.g. "Bass glow stays; flat pill selection is deleted."

## Out of scope
What must not be touched or changed in this phase.

## Files you may touch
Paths or globs. Anything else needs a report, not an edit.

## Pitfalls to check
IDs from `docs/KNOWN-PITFALLS.md`, e.g. `P-001, P-002`.

## Done means
Checklist the agent can verify itself. Then list what the user must
verify (from `docs/acceptance/phase-<N>.md`).

---

## Filled examples (illustrative)

### Phase 2 — tab bar selection

**Selection icon atlas**
- Structure: selected icon clipped to the pill in every state.
- States: motion, rest, press, drag, release. At rest only the
  selected icon uses the accent colour.
- Behaviour: one selection material in motion and rest. No swap
  between active lens and flat pill. Glass is captured and refracted
  with cylindrical edge refraction, never replaced by a flat fill.
- Source: liquidum (selection motion), QWEA0 (capsule glass).
- Check: pixel-level test per state asserting the clip and the single
  accent-coloured icon.

**Pitfalls to check:** P-001, P-002, P-003, P-004, P-013, P-014

### Bass reaction (belongs to the phase that owns the ambient effect)

- Values: `bass.*` from `design-tokens.json`
  (band, FFT size, smoothing, brightness cap).
- Behaviour: dB-normalised 0..1, reaction strictly proportional to
  bass magnitude. Runs only while playing. Pause eases to stop at the
  current animation phase and never resets time.
- Check: unit test with synthetic kick pulses; assert max
  frame-to-frame brightness delta ≤ `proposed.bassBrightnessDeltaPerFrameMax`
  and brightness never above base + `bass.brightnessCapPercent`.

**Pitfalls to check:** P-006, P-008, P-019
