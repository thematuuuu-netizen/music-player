# liquidum → Compose mapping (the one glass source)

Source: [mohamedalsamrai/liquidum](https://github.com/mohamedalsamrai/liquidum),
**MIT licence** (verified: `LICENSE`, "MIT License / Copyright (c) 2026 Mohammed
AL-Samarraie"). Porting mechanism and values is permitted; the licence notice is
reproduced in §9.

Pinned at commit `de1a6e1b2e99beef5b0f433b778582f83e2ec99a`. Every row below cites
the file and line **in that commit**. Nothing here is from memory, an article, or
a previous cycle's notes.

Companion to `docs/audits/software-canvas-audit.md` §reference comparison, which
established why the old path crashed. This document replaces the QWEA0 material as
the glass source.

---

## 0. Why this document exists

The phone verdict on the Phase-2 build: *no refraction — a grey-bordered capsule
with a flat grey selection pill*, and *the gradient shows as a hard-edged square*.

Both are failures of **mechanism**, not of tuning. The capsule had no refraction
because the material it used was a `RenderEffect` colour matrix, and the pill was
flat because the resting state drew a fill. liquidum does neither: it refracts by
**sampling the captured backdrop displaced inward near the edge**, and its resting
selection is a **blurred, tinted sample of that same backdrop**.

So this is a rebuild of the glass behind `GlassBackend`, not a retune.

---

## 1. Geometry

| Quantity | liquidum value | Source | Ours before | Action |
|---|---|---|---|---|
| Bar height | `62` pt | `tab_bar.dart:76` | 64 dp | set 62 |
| Platter inset | `4` pt all round | `physics.dart:37` (`inset`) | 7 dp | set 4 |
| Tab (resting pill) height | `54` pt (`62 − 2·4`) | `physics.dart:41` (`tabHeight`) | 52 dp | set 54 |
| Lens outgrow when lifted | `8` pt each side | `physics.dart:49` (`liftOutset`) | 0 | add |
| Tab overlap, n ≤ 2 w/ search, n ≤ 3 | `8 · (n−1)` | `physics.dart:83` | `8·(n−1)` for n≤3 | already correct |
| **Tab overlap, n = 4** | **`40`** | `physics.dart:86` | **`40` for all n > 3** | **bug** |
| **Tab overlap, n = 5** | **`33`** | `physics.dart:87` (`_`) | **`40`** | **bug — fix** |
| Tab overlap, n = 3 w/ search | `20` | `physics.dart:84` | n/a | not needed (no search tab) |
| Tab overlap, n ≥ 4 w/ search | `22` | `physics.dart:85` | n/a | not needed |
| Pill width | `(width − hPad + overlap) / count`, clamped to width | `physics.dart:76-80` | same formula, wrong overlap | fixed by the row above |
| Platter rect | centred, scaled by the platter spring | `physics.dart:770-774` | plain rect | add scale |

The five tabs here are icon-only, so the label-driven width rules
(`physics.dart:90-97`, "94pt wide or 39pt wider than its widest label") do not
apply. Recorded so that a future labelled variant knows they exist.

### 1.1 The overlap bug, stated plainly

`TabSelectionPhysics.pillWidth` used `40.0` as the overlap for **every** count
above three. liquidum's `switch` gives `40` only at `(4, false)` and `33` at the
catch-all that covers five tabs. For a 5-tab row this makes each pill
`(w − 8 + 40)/5` wide instead of `(w − 8 + 33)/5` — **1.4 pt too wide each**, and
because `tabCenter` derives from pill width, every centre is displaced outward
from the middle. The selected pill is therefore slightly oversized against its
capsule, which is one of the things the phone verdict called out.

---

## 2. The material (what makes it look like glass)

liquidum's bar is **two passes over one capture** (`glass.frag` header comment,
lines 1–16):

1. **Frost pass** — a light blur over a heavy one, inside the glass shape.
2. **Glass pass** — refracts that frost **inward near the edge**, colours it,
   lights its rim, shades around it.

| Mechanism | Value | Source |
|---|---|---|
| Heavy frost sigma | `2.9` pt | `tab_bar.dart:2111` (`_frostHeavySigma`) |
| Reduced-transparency frost | `20` pt | `tab_bar.dart:2116` |
| Frost inset inside the platter | `2` px | `tab_bar.dart:2120` |
| Lens inner refraction amount | `17.5` | `lens_material.glsl:22` (`kLensInner`) |
| Lens inner refraction height | `7.0` | `lens_material.glsl:23` (`kLensInnerHeight`) |
| Lens SDR holding tone | `0.97` | `lens_material.glsl:24` (`kLensTone`) |
| Lens vacuum warp, full lift | `9.0` | `lens_material.glsl:18` (`kWarp`) |
| Warp height | `36.0` | `lens_material.glsl:19` |
| Dispersion depth | `14` pt | `lens_material.glsl:31` (`kAberrationDepth`) |
| Dispersion matrix | `mat2(-1.499, 2.235, 5.925, 0.706)` | `lens_material.glsl:32` (`kAberration`) |
| Resting selection re-blur | `2.22` (gaussian, radius 2 at quarter scale) | `lens_material.glsl:36` (`kRestBlur`) |
| Material fade-in rate | `4×` lift progress | `lens_material.glsl:39` |
| Ovalization (distance field) | `0.5` | `tab_bar.dart:2409` |
| Glass spring | response `0.27`, damping `0.625` | `physics.dart:194-196` |

**This is what refraction is.** It is not a tint or a colour matrix. Each pixel
inside the glass looks *at a different pixel* of the captured backdrop, pulled
inward by `outward(p) · amount · sag(depth, height)` — so content near the edge
appears compressed and bent, which is what reads as curved glass. A translucent
fill can never produce it.

### 2.1 The mechanism was already ported — corrected after reading both sources

I first wrote here that the material must be rebuilt because the refraction was
missing. That was wrong, and the source says so:

| liquidum | Kyant Backdrop (already a dependency) |
|---|---|
| `sag(depth, height)`: `1 − sqrt(1 − u²)`, `u = clamp(1 − depth/height, 0, 1)` — `glass_material.glsl:95-98` | `circleMap(x)`: `1 − sqrt(1 − x²)` — `internal/Shaders.kt:63-65` |
| `innerSource`: `p − outward(p)·inner·k·sag(depth, height·k)` — `lens_material.glsl:145-147` | `d = circleMap(1 − (−sd)/refractionHeight) · refractionAmount; coord + d·grad` — `internal/Shaders.kt:73-80` |
| dispersion: 7 taps, `kAberrationDepth` 14 — `lens_material.glsl:26-30` | `RefractionWithDispersion` shader, `chromaticAberration = true` |

**These are the same function.** `sag` and `circleMap` are algebraically
identical, and both feed the distance field's inward pull. `BackdropBackend`
already passes liquidum's `WARP = 9`, `WARP_HEIGHT = 36` through
`effects.lens(refractionHeight = 36·density, refractionAmount = 9·density·amount,
chromaticAberration = true)`.

So the refraction was **not** missing from the pipeline. The phone verdict — *a
grey-bordered capsule with a flat grey selection pill* — describes what is drawn
**over** it. Three things sat on top:

1. `pillRestModifier` (`GlassDraw.kt:24-28`) is `background(fill) +
   border(Hairline)`. A flat fill and a hairline. That is the phone's description,
   verbatim, and it is the fallback branch at `TabBar.kt:304`.
2. `REST_REFRACTION = 0.34` (`BackdropBackend.kt:187`) scales the lens down at
   rest. At rest the glass displaces by a third of liquidum's warp.
3. The lens reads `dockExport` — the **bar's already-frosted output**
   (`BackdropBackend.kt:112`). By the time the lens refracts, the content behind
   it has been blurred to σ 2.9 pt. Refracting a blurred field by ~9 pt produces
   almost no visible bend: there are no edges left to bend.

Point 3 is the one I got wrong twice before reading it carefully, and it matters
most: **adding refraction strength will not make refraction appear.** The lens
needs something with structure to refract.

liquidum has exactly that switch. `_shareBackdrop` (`tab_bar.dart:1088-1094`)
chooses between `_sharedCapture` — the bar's own already-frosted capture — and
`_lensOwnCapture`, described in the code as *"lens's own capture, taken after the
bar's glass"* (`:2419`), selected at `:2036-2040`. We always take the frosted
one. That is the difference, and it is a one-line choice in the port.

The fill is not the culprit I first guessed: `pillFill = 0x29FFFFFF`, 16 %
alpha, which cannot occlude anything.

This changes the shape of the work: the job is to stop **occluding** the material
and to give rest the correct liquidum material (a blurred tinted sample,
`kRestBlur` 2.22), not to re-implement refraction that is already correct.

**Scope note.** Porting the *full* `glass.frag` (8 shapes, melt-together groups,
popover arrows, bleed matrices) is not this step. The subset this app needs is:
one platter shape, one lens shape, frost + inner refraction + rim + dispersion +
rest blur. Everything in `glass.frag` beyond that is for glass groups, menus,
sheets and popovers that do not exist here. §7 lists what is deliberately not
ported.

---

## 3. The lens (selection)

| Behaviour | liquidum | Source |
|---|---|---|
| Lift spring | stiffness `631.654682`, damping `50.265482`, mass `1` | `physics.dart:276-289` |
| Lift delay after touch | `0.015` s (platter starts at once) | `physics.dart:275` |
| Lens hang after a tap | `0.22` s | `physics.dart:272` |
| Lens bounds growth spring | stiffness `631.654682`, damping `50.265482` | `physics.dart:291-296` |
| Hang growth rate | `157.91367` | `physics.dart:290` |
| Lift progress | `_lift.value.clamp(0,1)` | `physics.dart:778` |
| Resting state | frosted pill, lift 0 | `physics.dart:776` comment |
| Lifted state | clear glass, lift 1 | same |

The lens is not a second widget. It is the same shape as the resting pill, grown
by `liftOutset` and re-materialised as clear glass, driven by one spring. At rest
it is a blurred tinted sample; at lift it refracts. One shape, two materials.

---

## 4. Icon magnification and the content atlas

**This corrects a false assumption in the old code.** There is no per-icon
enlargement spring in liquidum. From `debug.dart:45`:

> The lifted content: the selected tab **grown and lensed by the lens**.

The mechanism (`tab_bar.dart:2461-2540`): the selected-style tabs are rendered
into **one image** (`_contentAtlas`), one slot per tab, and that image is handed
to the lens shader, which grows and lenses each tab **about its own centre**. It
is re-rendered only when tabs or layout change — the comment says so explicitly:
*"Rendered again only when the tabs or their layout change, not every animation
frame."*

| Value | liquidum | Source |
|---|---|---|
| Atlas margin around each slot | `12` pt | `tab_bar.dart:2472` |
| Slot width | `pillWidth + 2·margin` | `tab_bar.dart:2473` (`_atlasSlot`) |
| Slot pitch | `slot + 2` | `tab_bar.dart:2474` (`_atlasPitch`) |
| Re-render trigger | tab/layout change only | `tab_bar.dart:2471-2476` |

**Consequence for this rebuild.** The previous cycle added a per-icon swell
(`TabSelection.iconSwell`, quantised atlas re-records) to satisfy a Phase-2
acceptance line. That mechanism is **not** liquidum's, and the prompt requires the
tab bar to be *exactly* liquidum. It must be replaced by the content atlas + lens
growth, not kept alongside it. Flagged here rather than silently changed, because
it was added one cycle ago on my own reading.

---

## 5. Press behaviour

| Behaviour | Value | Source |
|---|---|---|
| Pressed platter scale | `1.0355` | `physics.dart:185` |
| Press spring | response `0.181`, damping `0.865` | `physics.dart:325-327` |
| Fingertip glow diameter | `93` pt | `physics.dart:318` |
| Glow blur sigma | `46.5` | `physics.dart:321` |
| Glow opacity | `0.2845` | `physics.dart:324` |
| Glow | white disk, blurred, **clipped to the platter** | `tab_bar.dart:2374-2405` |
| Press wash | a wash over the platter, part of the press stage | `debug.dart:54-55` (`press`) |

The glow is clipped to the platter's rounded rect — it must never spill past the
capsule. That clip is the difference between a glow and a smudge.

---

## 6. Platter stretch

liquidum stretches the platter toward the finger as it moves:

| Value | Source |
|---|---|
| Stretch per moved point | `2.77e-5` | `physics.dart:205` |
| Stretch per point outside | `8.2e-5` | `physics.dart:206` |
| Drift per stretch | `1.075` | `physics.dart:207` |
| Catch-up delay | `0.024` s | `physics.dart:225` |
| Trail delay | `0.008` s | `physics.dart:233` |
| Stretch springs (x, y) | response `0.314`, damping `1` | `physics.dart:209-216` |
| Offset/shadow springs | response `0.5`, damping `0.75` | `physics.dart:256-263` |

---

## 7. What is deliberately NOT ported

Stated so nobody later mistakes absence for oversight:

1. **Glass groups / melt-together** (`glass.frag` `uShapes[8]`, `shapeJoins`).
   One platter, one lens — no shapes to melt.
2. **Search tab, search field, minimize morph** (`minimize.dart` 273 lines,
   `tab_bar.dart:1370-1400`). No search in the dock.
3. **Popover arrows, sheets, menus, alerts, date picker, context menu**
   (`glass_popover.dart`, `glass_sheet.dart`, `glass_menu.dart`, …). Out of scope.
4. **Reduce Transparency** (`_reducedFrostSigma` 20). We have no such setting; the
   quality governor's flat fallback covers weak GPUs instead.
5. **RTL tab order.** Not required by this app.
6. **Badges** (`style.dart:28-35`). No badge UI.

---

## 8. How each piece maps to Compose

liquidum is Flutter/Impeller. We are Compose/Android. The mechanisms that matter
have direct equivalents; three do not, and are named.

| liquidum | Compose equivalent | Status |
|---|---|---|
| `GlassBackdrop` capture (`RepaintBoundary.toImage`) | `Modifier.layerBackdrop` (Kyant) → `GraphicsLayer` capture | already in place, keep |
| Fragment shader on that capture | `RuntimeShader` via `RenderEffect` on a `GraphicsLayer` | in place, keep |
| `Canvas(bmp)` + shader (our old Halo) | **forbidden** — P-021 | removed already |
| `OffsetLayer.toImageSync` content atlas | `GraphicsLayer.record` → one texture | port directly |
| `GlassSpring` (mass/stiffness/damping) | `androidx.compose.animation.core.Spring` / `SpringSimulation` | direct |
| `MaskFilter.blur` glow | `Modifier.blur` or shader-side gaussian | direct |
| Impeller backdrop filter behaviour | Android `RenderEffect` — **differs in edge handling** | see below |
| `#include <flutter/runtime_effect.glsl>` | AGSL preamble | rewrite, small |
| `vec4 uShapes[8]` uniform arrays | AGSL supports arrays; keep sizes minimal | fine |

**The one real porting hazard:** Flutter's `runtime_effect.glsl` provides
`FlutterFragCoord()`; AGSL provides `sk_FragCoord`/`uSize`. Every shader gets its
coordinate line rewritten, and every one must be checked for the P-020 class of
error (reserved words) — `AgslSyntaxTest` covers `:design`, the P-021 guard covers
the software-canvas class.

**Second hazard, stated because it bit us:** these shaders require **API 33+**
(`RuntimeShader`). Below 33 there is no refraction at all, and the fallback must
be an honest flat glass, never a crash. `HaloRenderer.supported` already gates
this way; the new glass must do the same.

---

## 9. Licence notice

```
MIT License

Copyright (c) 2026 Mohammed AL-Samarraie

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## 10. What this document does not claim

- It does **not** claim the port reproduces liquidum pixel-for-pixel. Android's
  `RenderEffect` and Impeller's backdrop filter handle edges differently; that is
  the most likely visible divergence and it will be named in the report when
  measured.
- It does **not** claim any of it is verified on a device. Nothing here has run on
  the phone.
- Values are transcribed from the pinned commit by reading it. Where a value is
  derived by a formula rather than stated as a constant, the formula's line is
  cited instead.
