# Glossary

Use these terms consistently. If a prompt uses an undefined term, report it
rather than silently assigning a meaning.

## Process

- **phase**: one ordered rebuild step in `BUILD_CHECKLIST.md`.
- **animation phase**: a motion or shader's time position. “Freeze at the
  current animation phase” means preserve that position rather than reset it.
- **performance law**: `docs/specs/performance.md`.
- **receipt**: the current branch, full HEAD SHA, and worktree state before work.

## Sources

- **Liquidum**: the only glass and motion reference. It owns the capsule,
  selection lens, refraction, frost, press, buttons, switches, and any adopted
  motion values. The pinned-source value table is in
  `app/src/main/kotlin/com/spike/glass/app/LiquidumSourceMap.kt`.
- **QWEA0**: retired; do not use as a material or motion source.
- **Ponytail**: the small-change engineering skill in
  `docs/agent-skills/ponytail/SKILL.md`; it applies every phase.

## UI and rendering

- **capsule**: one floating pill-shaped surface, such as the tab bar or
  mini-player. The tab capsule and mini-player capsule are separate surfaces.
- **selection lens**: the single Liquidum-derived selection surface that moves
  between fixed tab slots. The icons remain sharp in their own slots; there is
  no raster/atlas selection path.
- **shared backdrop**: one captured page/content source reused by its floating
  glass surfaces; never one capture per icon or button.
- **cover ambient**: static, artwork-derived color/texture behind a track with
  cover art.
- **Halo**: the specified animated ambient treatment for the no-cover/lyrics
  state. It is distinct from cover ambient and must stop when hidden or paused.
- **feather**: a static alpha transition that softens the edge of cover art.

## Image and color terms

- **FBM**: fractal Brownian motion built from layered noise octaves.
- **domain warp**: distortion of noise coordinates using another noise field.
- **Oklab / iLerp**: perceptual or inverse-lerp color interpolation; use the
  method required by the current component brief rather than assuming RGB
  interpolation is equivalent.
- **jank**: a frame that misses the device's frame-time budget.
