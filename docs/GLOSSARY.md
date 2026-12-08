# Glossary

Use these terms exactly. If a prompt uses a term not listed here,
report it as undefined.

## Process
- **phase**: one project step (Phase 1..5, `docs/agent-skills/INDEX.md`).
- **animation phase**: the time position inside a motion or shader.
  "Freeze at the current animation phase" means never reset it to 0.
- **performance law**: `docs/specs/performance.md`. Single source.
- **receipt**: branch, HEAD and full SHA reported before any work.

## Sources (who owns what)
- **liquidum**: the **single glass source** — capsule and button glass,
  selection/lens motion, refraction, frost, press feel, the toggle
  animation and the share-button go/return animation. Mapped in
  `docs/specs/liquidum-mapping.md` with a file:line for every value.
- **QWEA0** (Liquid-Glass-Android): **retired as a glass source.** User
  decision: "the tab bar must be EXACTLY liquidum" and "QWEA0 glass is
  OUT". Its values survive only as history in
  `docs/specs/qwea0-mapping.md`. Never introduce it again.
- **motion standard**: liquidum for everything. One source, one
  element — never mixed.
- **archisvaze rim**: a specular rim effect. Deleted by user decision;
  it must stay deleted (P-011).

## UI parts
- **capsule**: pill-shaped floating bar (mini-player, tab bar) with
  liquidum glass.
- **pill**: the moving selection shape inside the tab capsule.
- **selection / lens**: the pill while it is moving ("awakened") and
  at rest. It is one material at different parameters (P-002).
- **atlas** (selected-style icon atlas): one texture holding all tab
  icons in accent colour. It must always be clipped to the pill (P-001).
- **material**: a shader surface (glass or gradient). Distinct from
  motion.
- **feather**: a static gradient alpha mask that dissolves the cover
  edge into the ambient colour.
- **halo**: ambient shader effect configured by `halo` in
  `design-tokens.json`.

## Gradient terms
- **FBM**: fractal Brownian motion, layered noise octaves. Limit in
  `fbmOctavesMax`.
- **domain warp**: distorting the noise input coordinates with
  another noise.
- **Oklab / iLerp**: perceptual colour mixing / saturation-preserving
  interpolation. Required instead of plain RGB mixing.
- **jank**: a frame that misses its budget (`performance` in tokens).
- liquidum: the only glass and motion source; capsules, buttons, selection and toggle glass all come from it.
- QWEA0: retired glass source, superseded by liquidum; never reintroduce.
- archisvaze: deleted specular rim source; must never return.
- atlas: sprite sheet of tab icons; selected atlas clipped to pill.
- pill: selection indicator shape inside capsule.
- halo: shadergradient preset used for no-cover/lyrics.
- FBM: fractal Brownian motion noise. iLerp: inverse lerp.
