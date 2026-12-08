# Known pitfalls — read before every phase

This file is the project's memory of problems already paid for. If you hit
one of these, the answer is here; do not rediscover it, do not work around
it silently, and do not ship a phase that reintroduces it. Every phase
report must state, with evidence, that each applicable item below was
checked.

## 0. Skills: what is actually in this repo

- `docs/agent-skills/` contains engineering skills only (glass engine,
  AGSL, backdrop, optics, performance, architecture, modular architecture,
  integration, quality, testing, research audit) plus external Compose
  references. The main `SKILL.md` there is stale (View-system era); the
  app is Kotlin/Compose.
- Visual-design, anti-slop, gradient and micro-interaction skills must
  be present as full folders (including their `references/`) under
  `docs/agent-skills/design/` before any design phase starts. Until a
  folder is actually there, that skill is absent. A skill whose reference files are missing
  is NOT present — never claim to have followed a skill you could not read
  in full. If a named skill is absent from the repo, say so in the phase
  report instead of improvising.
- Read only the current phase's skills, in full, before writing code for
  that phase. Name in the report which skill produced which decision.
- Conflicts are resolved by the product brief, in this order: user
  decisions > performance law > skill defaults. In particular: anti-slop
  glass-dose caps do not delete the capsules/buttons; generic animation
  timing tables do not override liquidum selection/toggle/share motion or
  QWEA0 press feel; no Material components; the archisvaze specular rim
  stays deleted.

## 1. Selection / tab bar (phone-verified defects, 2026-12-08)

- The selected-style icon atlas contains ALL tabs in accent colour. It
  must be clipped to the pill shape in EVERY state: motion, rest, press,
  drag, release, quality-tier change. Drawing it unclipped at rest made
  every icon turn accent-coloured ~1-2 s after settling. This is a
  release-blocking bug; verify with a pixel-level check, not by eye.
- One selection material only. Switching between an active lens and a
  flat resting pill changes the background and kills refraction at rest.
  Rest is the same material at rest parameters, not a different drawing.
- Capsule surface, icons and pill swell with ONE shared scale value.
  Scaling only the tab content while the glass surface stays still reads
  as icons inflating inside a dead capsule.
- Icon enlargement happens only when the awakened selection passes over
  that icon under touch, exactly as liquidum. Programmatic selection
  changes must not inflate icons.
- Selection/motion source is liquidum only. Capsule glass material and
  all button glass + touch feel are QWEA0/Liquid-Glass-Android. Only the
  share-button go/return animation and toggle animation come from
  liquidum. Do not mix sources per element.
- Capsule glass is not a clipped rectangle: it needs cylindrical edge
  refraction/reflection, real backdrop blur and saturation from the
  QWEA0 parameter model (map units from QWEA0 source; do not blind-copy
  demo-scene numbers). Weak frost over a white page (text readable
  through the capsule) is a failure.
- Stored settings override new defaults. Changing a default is not a
  migration; ship an explicit one-time migration and test upgrade state,
  not only fresh install. (Paid for twice: variant and tab labels.)

## 2. Performance law (mini-glass lessons — do not repeat)

- One shared backdrop capture for both capsules and buttons. No per-icon,
  per-button or per-surface captures; no extra blur passes.
- No raster/atlas heaviness: measured ~30.5 ms average, 100% jank in the
  previous app. No allocation in the frame loop; no shader/timer work at
  rest or on hidden tabs; zero frames scheduled when idle.
- Animation is transform/alpha only. No layout animation, no page
  recomposition during animation, no gradient redrawing at 60 fps with
  extra passes on touch.
- Green CI proves compilation only. Phone screenshots and frame numbers
  are the acceptance test. Never report visual quality from CI.

## 3. Gradient / ambient

- A real gradient here means noise + FBM (<=4 octaves) + at least one
  domain warp, colours mixed in a perceptual space (Oklab or
  saturation-preserving iLerp), colours only from the cover palette.
  Three Gaussian blobs mixed in RGB is a failure (muddy, flat).
- Motion is bounded and stops cleanly: freeze at the current phase.
  Never reset time to zero (visible jump). Zero frames at rest.
- Gradient shader only where nothing is copied: no-cover artwork slot
  and lyrics background. With a cover, artwork is feathered into the
  ambient colour with a static alpha mask — never a hard-edged square,
  never a gradient square replacing existing artwork.

## 4. Layout / navigation / type

- Proportional layout: main dimensions are fractions of viewport width/
  height with min/max clamps, so the layout reads identically on every
  phone. Reference viewport ~407x904 dp. Nothing clipped; bottom rows
  inside the safe area with token spacing.
- Spacing only from the token scale (4/8/16/24/32/48/64); type only from
  the token scale (12/14/16/18/20/24/30/36), page title <=36. Raw
  colour/font/spacing/radius literals in screen code: zero grep hits.
- One hierarchy lever per element (size OR weight OR darkness); accent
  colour has exactly one meaning app-wide and appears only at key
  moments. Contrast measured on the actual glass/gradient surface.
- No dead navigation: Home and Settings reachable from every page;
  search and hamburger are circular glass buttons on every page, not
  only Home. Bottom navigation is exactly five tabs, Songs centred.
- Now Playing vertical order: cover, title/artist, transport row, seek
  bar with times, bottom icon row. Remaining height is distributed by
  token gaps; no single huge empty gap; bottom row never clipped.
- Touch targets >=48 dp, >=8 dp apart, every icon-only control has an
  accessibility label. Reduced-motion variant for every animation.

## 5. Process

- Work stage by stage, foundation to facade. Finish, audit, commit, push
  and report one stage before starting the next. The forbidden-pattern
  audit in this file stays live in every stage; a stage with a failed
  audit item is not finished.
- Verify branch, HEAD and full SHA receipt before any work. Identify a
  session by the branch it can push to.
- The coding agent receives no images. Every requirement must be an
  exact, self-contained specification (order, proportions, spacing,
  states, numbers) verifiable from code and layout values.

## Pitfall IDs
- P-001 selection atlas unclipped at rest (all icons accent)
- P-002 active/rest material swap, flat pill, press wash
- P-003 weak frost capsule, no cylindrical refraction
- P-004 capsule/icon swell scale mismatch
- P-005 stored settings overriding new defaults
- P-006 bass reaction blinking/flashing
- P-007 per-surface backdrop captures, raster/atlas heaviness
- P-008 flat-blob gradient, time-reset jump
- P-009 dead navigation (Home/Settings unreachable)
- P-010 naming skills absent from repo
- P-011 deleted archisvaze rim returning
- P-012 Material components returning
