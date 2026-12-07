# Liquidum selection — extracted value table (source of truth for the port)

Source: `https://github.com/mohamedalsamrai/liquidum` (MIT, © 2026 Mohammed AL-Samarraie),
cloned at read time into `.spike-refs/liquidum`. Every number below was read from that
checkout; each row cites its source file (and line where known). **No value here is
invented.** Items not found in liquidum are listed in §10.

Scope: the **tab-bar selection system only** (glass platter + lens + motion + optics that
the selection depends on). Port target: Compose behind the pinned `Backdrop` lens in
`GlassBackend` (Dart/GLSL are not pasteable — values and formulas are ported).

---

## 1. Reading inventory (Section 0)

Read word-for-word (selection system):

| File | Lines |
|---|---|
| `lib/src/tab_bar/tab_bar.dart` (widget, state, layout, `_RenderGlassTabBar`, paint, atlas, uniforms) | 2810 |
| `lib/src/tab_bar/physics.dart` (all motion) | 858 |
| `lib/src/tab_bar/spring.dart` (exact damped oscillator) | 99 |
| `lib/src/tab_bar/appearance.dart` (adaptive optics inputs) | 420 |
| `lib/src/tab_bar/style.dart`, `tint.dart`, `decoration.dart`, `decoration_paint.dart` | 107/131/90/120 |
| `lib/src/tab_bar/tab_content.dart` (TabLayer, layout, label, badge) | 298 |
| `lib/src/tab_bar/item.dart`, `glyphs.dart`, `debug.dart` (optics mask) | 53/83/148 |
| `lib/src/lens/lens_flex.dart` (soft-body flex) | 158 |
| `lib/src/frame_sampler.dart`, `lib/src/glass_backdrop.dart`, `lib/src/shader_program.dart` | 98/483/44 |
| `shaders/backdrop.frag` (3-pass selection shader), `glass_material.glsl`, `lens_material.glsl`, `field.frag` | 620/217/176/85 |
| `test/tab_bar_physics_test.dart`, `appearance_test.dart`, `tint_test.dart`, `lens_test.dart`, `frame_sampling_test.dart` | 391/166/78/134/236 |
| `example/lib/tabs.dart`, `example/lib/native_tab_bar.dart` | 46/94 |
| `README.md` (full), `AGENTS.md` (full) | 534/— |

Enumerated but **not** read line-by-line (out of scope for this task, see §10):
`tint_table.dart` (345-line measured data grid for arbitrary tints), `minimize.dart`
(bar minimize/search features), `lens.dart`/`lens_physics.dart`/`lens_flex` consumers in
`controls*` + `shaders/lens.frag` + `shaders/glass.frag` + `glass_render.dart` (Glass
widget and lens controls — not the tab bar), remaining widget/harness tests and example
apps (`playground`, `comparison`, `showcase`, …), `doc/comparison/*` measurement folders.

## 2. Architecture (must be preserved exactly)

- **Two passes over ONE shared backdrop capture.** Bar pass takes the capture (before any
  of the bar's glass); lens pass reads the *same* capture (`BackdropKey`), so it reaches
  content far outside itself but never sees the bar's glass, the tabs, or itself.
  `tab_bar.dart:949-955`, keys at `tab_bar.dart:1242-1243` (`_sharedCapture`),
  passes wired at `tab_bar.dart` (pass 0 `_barPass`, pass 1 `_lensPass` with
  `backdropKey = _sharedCapture`).
- **Passes**: 0 = bar (platter glass + normal tabs + wash + glow + shadows),
  1 = lens (resting selection → clear lens + content + rim + lens shadow),
  3 = frost light blur (drawn into the backdrop *before* pass 0 captures it),
  2 = inspector (debug only). `backdrop.frag` `main()`.
- **Frost = two blurs of one capture** of its own: heavy blur drawn natively first, light
  blur (pass 3, shader) over it; both read `_frostCapture`
  (`tab_bar.dart:1258`, `_paintFrost` `tab_bar.dart:2124-2154`).
  - Heavy sigma **2.9 pt** (`_frostHeavySigma`, `tab_bar.dart:2111`), scaled by platter
    scale; Reduce Transparency → **20 pt** (`tab_bar.dart:2116`).
  - Light blur: sigma `kFrostLight * k` = **0.46 pt** (`backdrop.frag:102`), fading
    `0.5 − 0.5·pow(clamp((depth−1)/(31−1),0,1), 0.72)` — half at the edge, none **31 pt**
    in (`backdrop.frag:568`, `kFrostFullDepth=31`, `kFrostRamp=0.72`, `backdrop.frag:103-104`).
  - Frost inset **2 px** (`_frostInset`, `tab_bar.dart:2120`; `kFrostInset`, `backdrop.frag:101`).
  - liquidum comment (`tab_bar.dart:2101-2112`): UIKit mixes its heavy blur into a
    **quarter-scale** capture; liquidum's own capture is not scaled down (native heavy
    blur instead). Our dock-strip capture keeps the OEM architecture's quarter-scale
    downscale + this two-blur recipe.
- **Tabs under the lens are drawn by the lens shader from a pre-rendered atlas** (icons
  static; atlas rebuilt only when content/layout changes — `_contentDirty`,
  `tab_bar.dart:2467-2522`; comment `2784`/README “Keep tab icons static”).
  Atlas: rows = `TabLayer` (selected template 0, normal template 1, selected original 2,
  normal original 3), `tabLayerCount = 4` (`tab_content.dart`); slot =
  `pillWidth + 2·12` (`_atlasMargin = 12`, `tab_bar.dart:2472`), pitch = slot + 2;
  **1 pt-high tint strip** under the rows holds each tab's selected color
  (`tab_bar.dart:2505-2516`); rendered at device pixel ratio, `FilterQuality.low` sampler
  (`tab_bar.dart:1954`).
- **Ticker stops when settled**: `_tick` stops the ticker unless
  `physics.tick | appearance.tick | minimize.tick` return true (`tab_bar.dart:313-319`);
  `isActive` = pressed || pending touches || hang window || any spring unsettled
  (`physics.dart` `isActive`). Appearance sampler: **50 ms** interval, post-frame driven,
  no timers/readback while no frames (`frame_sampler.dart`, interval set at
  `tab_bar.dart` `FrameSampler(interval: Duration(milliseconds: 50))`).
- **Page-level sharing** (context): `GlassShare` gives all glass over one backdrop
  `frostKey` + `glassKey` — “Two reads in all, instead of two for each glass”
  (`glass_backdrop.dart` `GlassShare`).
- **Adaptive appearance sampling**: quarter-resolution snapshot (`_ratio = 0.25`,
  `glass_backdrop.dart:160`), mean luma Rec.709 premultiplied
  (0.2126/0.7152/0.0722, `glass_backdrop.dart:475`), over the bar's `sampleArea`
  (bar grown 21 pt sides/bottom, 12.4 pt top — `appearance.dart` `sampleArea`).

## 3. Geometry

| Value | Source |
|---|---|
| Bar height **62 pt**, floats **21 pt** from sides/bottom; 274 pt for three tabs when hugging | `tab_bar.dart:32-36` |
| Tab/pill height **54 pt**, inset **4 pt** all round (`_rowHeight = 62`) | `physics.dart:37,41`; `tab_bar.dart:1220-1222` |
| Lens outgrows pill **8 pt each side** when lifted (`liftOutset = 8`); rises **4 pt** past bar top/bottom at default padding (`liftOutset − inset`) | `physics.dart:49`; `lensInPlatter` in `physics.dart` |
| Pill width = `(w − padding.horizontal + overlap)/count`; overlap: ≤3 tabs **8·(count−1)**, 4 tabs **40**, 5+ **33** (with search circle: 3→20, else 22) | `physics.dart` `pillWidth`/`_overlap` |
| Natural width: tab = `max(94, label + 39)`; 4+ tabs fill; (1,30)→102, (2,30)→188, (3,30)→274 | `physics.dart` `naturalWidth`; `tab_bar_physics_test.dart` |
| Tab centers: first at `padding.left + pill/2`, last at `w − padding.right − pill/2`, evenly between | `physics.dart` `tabCenter` |
| Icon size **26**; icon center **24 pt** below bar top; label top **38.7**, line **12 pt**, overhang 20; badge top 6, overlap 5; badge capsule height **20⅓**, pad 4, text 12 w500 white | `tab_bar.dart` (`IconThemeData(size: 26)`); `tab_content.dart` `_TabLayout`, `TabBadge` |
| Label style: **10 pt**, selected w600 / else w500, letterSpacing **0.1**, height 1.2 | `tab_content.dart` `labelStyle` |
| Rounded shape = capsule (radius = half short side), **ovalization 0.5** for SDF normals | `tab_bar.dart:2409`; `glass_material.glsl` `roundOutward` |
| Apple continuous corners: inset ≤ 0.017·r over 0.52·r of side (fitted coefficients 0.0128, 0.55) | `glass_material.glsl` `continuousInset` |
| Clip margins for shadow passes: platter **48**, lens **18** | `tab_bar.dart:2365,2369` |
| Crossfade blur sigma **3.3** (radius-4pt equivalent) | `tab_bar.dart:2350` |
| Search/accessory/minimize metrics (48 pt circles, 8/12 pt gaps, field icon 23.3/17.5÷22.3) — **not ported** (out of scope) | `tab_bar.dart:2271-2272` etc. |

## 4. Springs — exact damped oscillator (`spring.dart`)

`GlassSpring.step(dt)` = closed-form solution (frame-rate independent), three branches:
critical `|z−1| < 1e-4`, underdamped `z < 1`, overdamped. Settled when
`|value−target| ≤ tol && |velocity| ≤ tol·10` (`spring.dart`). Physical constructor:
`response = 2π/√(k/m)`, `dampingRatio = c/(2√(km))`.

| Spring | response (s) / damping | tol | purpose | source |
|---|---|---|---|---|
| swell (press up) | physical k=**541.54208**, c=**29.088821** → r≈0.27, z≈0.625 | 1e-5 | platter swell to **1.0355** (peak 1.0384 @0.2 s) | `physics.dart:186-198` |
| unswell (release) | k=**304.61742**, c=**20.943951** (z≈0.9·… undershoot ~9%) | 1e-5 | fall back, dips `1 − 0.0355·0.094` | `physics.dart:190-193`; test |
| stretch X/Y | **0.314 / 1.0** | 1e-6 | area-preserving stretch toward finger | `physics.dart:208-217` |
| lens catch-up & settle | **0.405 / 0.85** (`_catchUp = _settle`) | default | lens moves to touch/tap/release (fitted to UIKit) | `physics.dart:224-226` |
| trailing shadow (flex input) | **0.2618 / 0.75**, delay **8 ms** | — | shadow/anchor trail used for flex velocity | `physics.dart:232-233` |
| offset & shadow fallback | **0.5 / 0.75** | 0.02 | idle configure | `physics.dart:256-264` |
| lift (clear optics) | physical k=**631.654682**, c=**50.265482** → response **0.25 s**, z=1 | 1e-4 | lift progress 0→1 | `physics.dart:276-284`; test asserts r=0.25, z=1 |
| lens growth (while held) | same as lift | 1e-4 | bounds grow with lift | `physics.dart:290-295` |
| lens growth (hang after tap) | k=**157.91367**, z via `_r` → **1.0** critical | 1e-4 | slower growth during hang | `physics.dart:290` |
| press (wash+glow) | rise **0.181 / 0.865**, fall **0.499 / 1.0** | 1e-3 | up <0.18 s, down ~0.5 s | `physics.dart:313-314,325-328` |
| glow spread | **0.53 / 0.96** | 1e-3 | ×2 once lens leaves start tab, ×4 after release | `physics.dart:315,330-333` |
| flex state (soft body) | physical k=**157.91367**, c=**25.132741** (critical) | 1e-5 | kicked by screen-velocity changes | `lens_flex.dart:51-52` |
| flex scale/drift ease | **0.314 / 1.15** (x, y, shift) | 1e-5/1e-3 | eased flex output | `lens_flex.dart:44,56-71` |
| appearance glass values (11) | **0.5 / 1.0** | 1e-4 | face/rim/shadow follow luma | `appearance.dart:284-293` |
| appearance pill values (3) | **0.24 / 1.0** | 1e-4 | resting-selection matrix quicker | `appearance.dart:286-297` |

Delays/time constants: lift delay **15 ms**, catch-up delay **24 ms**, trail delay **8 ms**,
hang time **0.22 s**, first idle step **1/120 s**, touch-time acceptance window
`[now−0.1, now+0.05]`, spring slicing **≤4 ms** while flex kicks, finger-velocity window
**50 ms** (`physics.dart` `_step`, `tick`).

## 5. Press / drag / release behaviour

- **Down**: anchor = finger x clamped to `[pill/2, w−pill/2]`; offset spring re-seeded
  (`value = lensX − anchor`, current velocity) on catch-up (0.405/0.85); glow center =
  finger; start tab recorded; spread snaps 0. (`physics.dart` `_apply` down)
- **Move**: anchor follows finger (clamped); shadow reconfigured to trail (0.2618/0.75);
  anchor log (0.1 s). Lens x = anchor + offset; while pressed the *drawn* lens sits at the
  platter point under the finger (`_lensAnchor` via `_fromBarX`). (`physics.dart`)
- **Up**: choose `nearestTab(clamp(fromBarX(reported)))`; if held < **0.22 s** → hang
  window `t + 0.22` (lens stays clear/lifted); release re-seeds offset to
  `tabCenter(selected)` — spring **0.405/0.85** (catch-up if `|offset| > 20`, else settle).
  If the widget's `selectedIndex` isn't updated, a post-frame callback snaps selection
  back (`tab_bar.dart` pointer-up handling).
- **Reduce Motion**: no lift, no swell/stretch/flex — selection slides only
  (`physics.dart` `_step` guards + `reduceMotion` field).
- **Selected colour timing**: symbols/labels switch at once; glass inputs on 0.5 s
  spring; resting selection on 0.24 s (`appearance.dart` doc header).

## 6. Optics constants (shader)

| Constant | Value | Meaning | Source |
|---|---|---|---|
| `kWarp` / `kWarpHeight` | **9.0 / 36.0** | lens warp pushes samples outward ≤9 pt at full lift, sag over 36 pt | `lens_material.glsl:18-19` |
| `kLensInner` / `kLensInnerHeight` | **17.5 / 7.0** | lens material inner refraction | `lens_material.glsl:22-23` |
| `kPlatterInner` / `kPlatterInnerHeight` | **49.6 / 15.5** | platter inner refraction | `backdrop.frag:99-100` |
| `kAberrationDepth` / `kAberration` | **14.0** / mat2(**−1.499, 2.235, 5.925, 0.706**) | chromatic dispersion (7 taps), full at edge, none 14 pt in | `lens_material.glsl:31-32` |
| `kRestBlur` | **2.22** | resting selection's extra blur (radius 2 at quarter scale) | `lens_material.glsl:36` |
| `kMaterialFade` | **4.0** | clear material fades in at 4× lift progress | `lens_material.glsl:39` |
| `kContentLens` / heights | **17.5**, **11.2**, **14.0** | in-lens content bending: two displacement maps pulling inward near edge | `backdrop.frag:113-115` |
| `kContentGrowth` | **0.16** | selected tabs grow **16 %** about center at full lift | `backdrop.frag:116` |
| rim curvature | platter **0.7**, lens **0.8**; band **1 pt**; light dir (0.7071, 0.7071) | rim highlight `|n·l|·(1−curvature·u)` | `backdrop.frag:127`; `lens_material.glsl:44`; `glass_material.glsl` |
| `kPlatterShadow` / reach | (**8.0, 16.4, 0.85**), reach **39.06** | gaussian edge of outline moved down 8 pt | `backdrop.frag:134-135` |
| `kLensShadow` / strength / reach | (**7.0, 5.49, 0.05**), **0.1086**, **9.21** | lens shadow | `lens_material.glsl:49-51` |
| `kLensTopShade` | **0.06** | material darkens just inside top edge, none past 15 pt | `lens_material.glsl:57` |
| `kWash` | **0.8448** | press wash amount; `wash = c + a·(0.2·(c−L) + 0.05)` | `backdrop.frag:138`; `glass_material.glsl` `wash` |
| `kGlassTone` / `kLensTone` | **0.97** | SDR holding tone | `glass_material.glsl`; `lens_material.glsl:26` |
| luma vector | (**0.2126, 0.7152, 0.0722**) | Rec.709 | `glass_material.glsl` |
| sag profile | `1 − √(1−u²)`, `u = clamp(1 − depth/height)` | displacement falloff | `glass_material.glsl` `sag` |
| `sag`/frost light ramp | `0.5 − 0.5·pow(…, 0.72)` over 31 pt | frost depth mix | `backdrop.frag:568` |
| optics stage bits | warp 1, inner 2, dispersion 4, platter 8, rest 16, content 32, rim 64, shadow 128, press 256 (all 511) | debug mask | `debug.dart` `GlassTabBarOptics` |

## 7. Colours, appearance, icon colour on selection arrival

- Selected tint default **systemBlue**: light `#0088FF`, dark `#0091FF`, light-HC
  `#1E6EF4`, dark-HC `#5CB8FF` (`style.dart:20-27`); badge systemRed `#FF383C`/`#FF4245`.
- Unselected symbol/label colors through glass: light `#191919`, dark `#F3F3F3`
  (`tab_content.dart` `_normalLight/_normalDark`).
- **Selected symbol colour when selection arrives** (`backdrop.frag` `selectedOver`):
  template coverage `t.a` → `lit = clamp(0.5·under + tint + uSelected.x, 0, 1)`,
  i.e. **half of the glass below + the tint − 0.5 in light appearance** (−0.5 unit;
  dark: 0) — `uSelected.x = _contentDark ? 0 : −0.5`, set at `tab_bar.dart`
  (`selected.set(...)`). Tint comes per-tab from the atlas strip. Increase Contrast:
  `uSelected.z = 1` → colour drawn as-is. Unselected symbols: `vibrant(under,
  (1, uPill.w, uLensRim.w))` = chroma ×1, luma weight + lift from symbol matrix:
  light (**0.1, 0**), dark (**0.05, 0.95**) (`appearance.dart:281-282`).
- Face matrix: `black = clamp(1.032·L − 0.15, 0.1, 0.85)`; `white = black+0.6`
  (clamp 0.9 dark / 1.03 light); fill alpha light `clamp(0.75 − 0.517·L, 0.25, 0.6)`,
  dark `clamp(0.25 + 0.367·L, 0.25, 0.5)`; fill gray dark 0 / light 1
  (`appearance.dart:229-235`).
- Rims: platter light (**1.5, 0.1, 0.9**), dark (**3.0, 1.35, 0.15**); lens light
  (**1.5, 0.4374, 1.125**), dark (**1.5, 0.5, 0.75**); resting pill light
  (**1.2, 1.1294, −0.2**), dark (**1.116, 0.958, 0.135**) (`appearance.dart:268-277`).
- Shadow opacity by height: `t = clamp(h−48,0,112)/2240`; light `0.5−5t`, dark `0.4−3t`
  → at 62 pt: **0.46875 / 0.38125**; strength `opacity·(0.093 + 0.966·fill)`
  (`appearance.dart:243-256`).
- Adaptive switch (mean luma, hysteresis): system-light → dark **< 0.210**, light
  **> 0.492**; system-dark → light **> 0.867**, dark **< 0.584**; luma stepped **1/32**;
  sample latency **50 ms**, glass aim lag **1/60 s** (`appearance.dart:50-51,125-126`).
- Reduce Transparency: chroma ×(0.9/1.1), refraction **0**, light face maps to 0.9,
  frost sigma **20**. Increase Contrast: chroma ×(0.8/1.1), light fill 80 % white,
  shadow fill 0.12 (`appearance.dart` `chroma`, `refraction`, `_filled`).
- Tints (`UIGlassEffect.tintColor`): luma → `dark + (bright−dark)·L` mixed at alpha;
  exact grays: dark `0.95·v`, bright `0.1 + 0.9·v`; full tint grid in `tint_table.dart`
  (data — not ported unless user tints are exposed).

## 8. Press glow (fingertip)

White disk **Ø 93 pt**, gaussian sigma **46.5 pt**, opacity **0.2845**; drawn as an
equivalent gaussian `α·(1 − r²/(2σ²))` peak/volume for the shader (`tab_bar.dart` glow
uniforms; `physics.dart:318-324`). Size on screen `93·(1+spread)·platterScaleX`
→ 96.3 pressed, 193.6 after leaving start tab, 372 after release; alpha halves when
spread ≥2 (`glowAlpha = 0.2845·press·(1 − min(spread,1)/2)`). Verified in
`tab_bar_physics_test.dart` (“a press washes and glows…”).

## 9. Verification values (UIKit-fitted, from liquidum's tests)

Bar 398×62, 4 tabs: pill **107.5**, centers **57.75 / 151.92 / … / 340.25**
(`tab_bar_physics_test.dart`). Press settle: platterScale **1.0355**, lens drawn
**127.89 × 72.49**, lift 1. Swell peak **1.0384 @0.2 s** (±0.0006); release dip
`1 − 0.0355·0.094`. Lens follows finger 1:1 after catch-up (ε1e-3); clamps at
`w − pill/2`. Stretch: `k = 2.77e−5·moved + 8.2e−5·outside`, drift `= 1.075·k·w`,
`scaleX = 1.0355·(1+k)`, `scaleY = 1.0355/(1+k)`. Tap: clear > 0.9 inside hang, < 0.01
after ~1.6 s, `isActive` false. Press curve: 0.93 @ 100 ms (±0.04), 1.0 by 0.6 s.
Springs frame-rate independent (12×1/120 ≡ 3×1/30, ε1e-9); lift response 0.25 s, z = 1.
Appearance: face @L=0.498 → black 0.3661, white 0.9661, fill 0.4919; white backdrop →
0.85 / 1.03 / 0.25, shadow `0.46875·(0.093+0.966·0.05)` (`appearance_test.dart`).

## 10. Not found / not ported (stated, not invented)

- **No icon-pack files** in liquidum: tabs use `CupertinoIcons` or SF Symbols
  (`example/lib/tabs.dart` maps `house.fill`, `square.grid.2x2.fill`,
  `dot.radiowaves.left.and.right`, `music.note.square.stack.fill` via
  `example/lib/sf_symbol.dart`). Port rule: iPhone-style **icon-only** tabs, 26 pt,
  template-tinted; labels 10 pt **default OFF** (Settings toggle in our app).
- `tint_table.dart` (measured tint grid) — data, skipped unless arbitrary tints needed.
- Minimize / search tab / accessory / `GlassTabScaffold` page features — out of scope.
- Lens controls (`lens.dart`, `lens_physics.dart`, `lens.frag`) and `Glass` widget
  (`glass.frag`, `glass_render.dart`) — different widgets; only shared helpers cited.
- “Light that follows the device tilt” — explicitly not done in liquidum (README limits).
- Reduced-resolution capture: liquidum's *luma* snapshot is 0.25×; its glass capture is
  full-res (native blur instead of quarter-scale). Our dock-strip capture keeps the OEM
  quarter-scale strip (per task + `docs/oem-glass-architecture.md`) and applies liquidum's
  two-blur recipe on top.

## 11. Porting constraints (from liquidum's own rules)

- Nothing expensive in a paint/frame hot path: reuse objects; no shader loads or text
  layout while painting; atlas rebuilds only when content changes (not per animation
  frame) — `AGENTS.md` “Rendering and performance”.
- Backdrop sampling follows drawn frames — no timers/polling scheduling frames while
  nothing changes (`AGENTS.md`; `frame_sampler.dart`).
- Uniform names/order must match the shader declarations (`AGENTS.md`).
- Every spring stops when settled; ticker/idle logic must be preserved.
