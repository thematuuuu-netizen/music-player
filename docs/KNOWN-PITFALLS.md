# Known pitfalls — read before every phase

This file is the project's memory of problems already paid for. If you
hit one of these, the answer is here; do not rediscover it, do not work
around it silently, and do not ship a phase that reintroduces it.
Every phase report must list each applicable ID with its check and the
evidence (see `AGENTS.md`, report format).

Check types: **auto** = `scripts/check-pitfalls.sh` covers it;
**manual** = the agent gives test output or file:line evidence, and the
user verifies on a phone where marked.
Numbers live in `docs/specs/design-tokens.json`, not here.

## 0. Skills (what is actually in this repo)

### P-010 Skill named in a prompt but absent from the repo
- [P-001] Rule: a skill named in a prompt must exist as a file at its path in
  `docs/agent-skills/INDEX.md`. If absent, report it. Never improvise.
- [P-002] Rule: a design skill is a distilled `SKILL.md` with `source:`,
  `verified:` and `conflicts:` lines. A skill you could not read in
  full is absent; never claim to have followed it.
- [P-003] Check: **auto**.

Conflicts between sources are resolved by the order in `AGENTS.md`
section 3. Specifically: anti-slop glass-dose caps do not delete the
capsules/buttons; generic animation timing tables do not override
liquidum selection/toggle/share motion or press feel; no Material
components (P-012); the archisvaze specular rim stays deleted (P-011).

## 1. Selection / tab bar (phone-verified defects, 2026-12-08)

### P-001 Selection atlas unclipped at rest — release-blocking
- [P-004] Symptom: every icon turned accent-coloured about 1-2 s after the
  selection settled.
- [P-005] Cause: the selected-style icon atlas holds ALL tabs in accent
  colour and was drawn unclipped at rest.
- [P-006] Rule: clip it to the pill shape in EVERY state: motion, rest,
  press, drag, release, quality-tier change.
- [P-007] Check: **manual**. Pixel-level test per state, not by eye.
  User confirms on phone.

### P-002 Active/rest material swap
- [P-008] Symptom: switching between an active lens and a flat resting pill
  (or a press wash) changes the background and kills refraction at
  rest.
- [P-009] Rule: one selection material. Rest is the same material at rest
  parameters, not a different drawing.
- [P-010] Check: **manual**. Show the single draw path in code and a test
  that rest and motion use the same material.

### P-003 Weak frost capsule, no cylindrical refraction
- [P-011] Symptom: text readable through the capsule over a white page.
- [P-012] Rule: capsule glass needs cylindrical edge refraction/reflection from
  liquidum's model — frost (σ 2.9), inner refraction (`sag(depth, height)`, warp
  9/36), 45° rim — with every value cited in
  `docs/specs/liquidum-mapping.md`. Capsule glass is not a clipped rectangle.
  A flat fill plus a hairline border IS the defect this pitfall names, however
  correct the geometry is (it shipped once; see P-021's cycle report).
- [P-013] Check: **manual**. Token values used (file:line) + user screenshot
  over a white page.

### P-004 Capsule/icon swell scale mismatch
- [P-014] Symptom: icons inflate inside a dead capsule.
- [P-015] Rule: capsule surface, icons and pill swell with ONE shared scale
  value.
- [P-016] Check: **manual**. Show the single scale variable driving all three.

### P-013 Programmatic selection inflates icons
- Rule: icon enlargement happens only when the awakened selection
  passes over that icon under touch, exactly as liquidum.
  Programmatic selection changes must not inflate icons.
- Check: **manual**. Test: programmatic select leaves icon scale at 1.

### P-014 Mixed motion/material sources per element
- Rule: **liquidum is the single source for glass and motion** — capsule,
  buttons, selection, toggle, share, press feel. QWEA0 is retired and must not
  return (user decision: "QWEA0 glass is OUT"). Each component spec names the
  liquidum file:line it ports.
- Check: **manual**. Review against the component spec.

### P-005 Stored settings override new defaults
- Symptom: a changed default has no effect for existing users.
  Paid for twice: variant and tab labels.
- Rule: changing a default is not a migration. Ship an explicit
  one-time migration and test the upgrade state, not only fresh
  install.
- Check: **manual**. Upgrade-path test output.

## 2. Performance (mini-glass lessons)

The law itself is `docs/specs/performance.md`. These are the failures
that produced it.

### P-007 Per-surface backdrop captures, raster/atlas heaviness
- History: measured about 30.5 ms average frame and 100% jank in the
  previous app.
- Rule: one shared backdrop capture for capsules and buttons. No
  per-icon, per-button or per-surface captures; no extra blur passes.
- Check: **manual**. Capture-call count per frame (trace) +
  benchmark numbers vs `performance.*` tokens, on a phone.

### P-019 Frame-loop discipline
- Rule: no allocation in the frame loop; no shader/timer work at rest
  or on hidden tabs; zero frames scheduled when idle; animation is
  transform/alpha only; no layout animation; no page recomposition
  during animation; no gradient redraw at 60 fps with extra passes
  on touch.
- Check: **manual**. Trace or test output showing zero frames at rest.

## 3. Gradient / ambient

### P-008 Flat-blob gradient, time-reset jump
- Rule: a real gradient is noise + FBM (at most `fbmOctavesMax`) +
  at least one domain warp, mixed in Oklab or iLerp, colours only
  from the cover palette. Three Gaussian blobs mixed in RGB is a
  failure (muddy, flat).
- Rule: motion is bounded and stops cleanly: freeze at the current
  animation phase. Never reset time to zero (visible jump).
- Rule: the gradient shader runs only where nothing is copied: the
  no-cover artwork slot and the lyrics background.
- Check: **manual**. Shader code evidence + user video/frames.

### P-017 Hard-edged artwork
- Rule: with a cover, artwork is feathered into the ambient colour
  with a static alpha mask. Never a hard-edged square; never a
  gradient square replacing existing artwork.
- Check: **manual**. Mask code + user screenshot.

### P-006 Bass reaction blinking/flashing
- Rule: values from `bass.*` tokens. Reaction is strictly proportional
  to bass magnitude, never blinking, only while playing; pause eases
  to a stop at the current animation phase.
- Check: **manual**. Synthetic kick-pulse unit test asserting max
  frame-to-frame brightness delta and the brightness cap. User
  confirms on phone.

## 4. Layout / navigation / type

### P-015 Raw literals in screen code
- Rule: spacing, type, colour, font and radius come from tokens.
  Raw literals in screen code: zero hits.
- Check: **auto** (colour/font literals fail; dp literals warn).

### P-016 Hierarchy, contrast, accessibility
- Rule: one hierarchy lever per element (size OR weight OR darkness).
  Accent colour has exactly one meaning app-wide and appears only at
  key moments. Contrast is measured on the actual glass/gradient
  surface against `contrastRatioMin`.
- Rule: touch targets and gaps at least `touchTargetMinDp` and
  `touchGapMinDp`; every icon-only control has an accessibility
  label; every animation has a reduced-motion variant.
- Check: **manual**. Measured contrast numbers + a11y label list.

### P-009 Dead navigation
- Rule: Home and Settings reachable from every page; search and
  hamburger are circular glass buttons on every page, not only Home.
  Bottom navigation is exactly five tabs, Songs centred.
- Check: **manual**. Navigation test enumerating every page.

### P-018 Layout not proportional / clipped / bad Now Playing order
- Rule: main dimensions are fractions of viewport width/height with
  min/max clamps (reference viewport in tokens), so the layout reads
  the same on every phone. Nothing clipped; bottom rows inside the
  safe area with token spacing.
- Rule: Now Playing vertical order: cover, title/artist, transport
  row, seek bar with times, bottom icon row. Remaining height is
  distributed by token gaps; no single huge empty gap; bottom row
  never clipped.
- Check: **manual**. Layout values + user screenshots.

### P-011 Deleted archisvaze rim returns
- Rule: the user deleted it. It stays deleted.
- Check: **auto**.

### P-012 Material components return
- Rule: no `androidx.compose.material*` in app code.
- Check: **auto**.

### P-020 AGSL names a variable with an SkSL type keyword — launch crash
- Symptom: fresh install, tap the icon, no screen ever appears, the process
  exits immediately. Seen on the POCO X6 Pro against run 48113553931.
- Proven cause: `QWEA0_CAPSULE_AGSL` declared `float2 half = uSize * 0.5;`.
  `half` is a **type keyword** in SkSL/AGSL (as in `half4`), so the program does
  not compile. Kyant Backdrop's `runtimeShaderEffect` constructs
  `RuntimeShader(string)` eagerly (`effects/RenderEffect.kt:28-31` →
  `RuntimeShaderCache.kt:14-16`), and the constructor throws. That call happens
  from the backdrop modifier node's **draw** pass, so the throw lands while
  drawing the first frame — nothing is ever presented. On a fresh install the
  variant defaults to `V3`, `lens` is true for API 33+, so the branch always
  runs on that device.
- Rule: an AGSL program is code, not a string. No identifier may be an SkSL
  type name (`half`, `float`, `int`, `vec2`, `mat2`, …). Legal use is a type:
  `half4 x`, `float2(1.0)`; illegal use is a name: `float2 half = …`.
- Check: **auto** — `AgslSyntaxTest` in `:design` (runs in `test-design.yml`)
  lexes every shader string in the module and fails on a reserved type name in
  declaration position. It also asserts the scanner catches the shipped bug, so
  the guard cannot pass vacuously.
- Not covered: shaders in `:app` (`HaloGradient.kt`). `:app` has no CI test task
  and the agent may not add a workflow; checked by hand, currently clean.
- Also: a shader failure on the first frame is invisible to `assemble`, to JVM
  tests and to R8. Every new shader needs the lexical guard plus one phone run.

### P-021 RuntimeShader drawn into a software canvas — launch crash
- Symptom: fresh install, tap the icon, the process exits before any frame is
  presented. Same symptom as P-020, so P-020's fix did not stop it.
- Exact exception (device trace, POCO X6 Pro):
  `java.lang.IllegalArgumentException: Software rendering doesn't support
  RuntimeShader` at `android.graphics.BaseCanvas.throwIfHasHwFeaturesInSwMode`
  ← `BaseCanvas.drawRect` ← `Canvas.drawRect`, then R8-renamed frames.
- Proven mechanism: `HaloGradient.render()` created a `RuntimeShader`, assigned
  it to `Paint.shader`, and called `Canvas(bmp).drawRect(...)` where
  `bmp = Bitmap.createBitmap(...)`. A `Canvas` built from a `Bitmap` is a
  **software** canvas; Android throws for hardware-only features on it. The dock
  composes the no-cover mini player on the first frame (song 0 has no cover), so
  this ran while drawing frame one.
- Sites found by the full audit (`docs/audits/software-canvas-audit.md`): **one**
  crashing site — the Halo offscreen render. The QWEA0 capsule and the Kyant
  backdrop path use `RenderEffect`/`GraphicsLayer` and cannot produce this; the
  other two `Canvas(bitmap)` sites (`CoverArt`, `CoverPaletteCache`) draw no
  shader. 12 shader/effect sites were audited in total.
- Rule: a `RuntimeShader` may only be drawn on a **hardware-accelerated**
  canvas. Never into `Canvas(Bitmap)`, a `Picture`, or any CPU raster target.
  In Compose, draw it with `ShaderBrush` inside a `DrawScope` (hardware window
  canvas) or apply it as a `RenderEffect` on a `GraphicsLayer`. This is what
  QWEA0 (`renderNode.setRenderEffect`) and Kyant (`RenderEffect` chain) do; the
  one place we diverged was the Halo, and it crashed.
- Check: **auto** — `SoftwareCanvasGuardTest` in `:design`
  (`test-design.yml`) scans `:app` + `:design` sources and fails when a file both
  creates a `RuntimeShader` and rasterises into a bitmap canvas. Self-tests prove
  it catches the shipped pattern and accepts the fixed one, and it fails rather
  than skipping if it cannot find the sources.
- Not covered: a shader created in one file and drawn in another, or a software
  canvas reached through a third-party library. Those need the manual audit.

## 5. Process
- Work phase by phase, foundation to facade. Finish, audit, commit,
  push and report one phase before the next. A phase with a failed
  audit item is not finished.
- Receipt (branch, HEAD, full SHA) before any work. A session is
  identified by the branch it can push to.
- The coding agent receives no images. Every requirement is an exact,
  self-contained specification (order, proportions, spacing, states,
  numbers) verifiable from code and layout values.
- Green CI proves compilation only. Phone screenshots and frame
  numbers are the acceptance test. Never report visual quality from CI.
