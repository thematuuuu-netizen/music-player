# Fix 5 — liquidum interaction port and verification record

## Inspection provenance

- Liquidum repository: `https://github.com/mohamedalsamrai/liquidum`
- Exact commit inspected: `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66` (checked out detached in `/tmp/liquidum-src`; matches the pin already recorded in `LiquidumSourceMap.kt`).
- README/guide read: `README.md:1-30,175-228,244-246` (project/source intent, controls, and tab bar lift/follow description).
- Liquidum source files and sections read for this port:
  - `lib/src/tab_bar/tab_bar.dart:254-378,380-425,2012-2074,2471-2560` — tab-bar state/ticker/wake/pointer handling, shared capture and lens pass, content atlas, tab painting.
  - `lib/src/tab_bar/physics.dart:181-233,267-338,804-835` — platter swell/stretch, catch-up, lens lift, bounds, flex, press glow.
  - `lib/src/lens/lens_flex.dart:31-118` — velocity smoothing, flex limits, scale/drift spring.
  - `lib/src/lens/lens.dart:77-126` — liquidum's large/small lens optics and 17.5pt/7pt tab-lens settings.
  - `lib/src/tab_bar/spring.dart:1-98` — physical spring conversion and frame-rate-independent integration.
  - `lib/src/glass_press.dart:55-108,128-210` — glass-button press spring, glow positioning, stretch and drift.
  - `lib/src/tab_bar/minimize.dart:20-80,226-247` — page fade and search-open/press springs.
  - `lib/src/glass_menu.dart:148-185` — Liquid Morph source/target, vertical sag, narrowing, blur and melt-spacing constants.
- Approved press-glow source additionally read: PrismalAGSL commit `8f9d1160305f9becb2755e490b9c1038fe87b6ec`, `Prismal/src/commonMain/kotlin/com/styropyr0/prismal/interactive/PrismalPressRipple.kt:35-100,102-128` and `Prismal/src/commonMain/agsl/press_ripple.agsl:1-10`.

## Material and icon substitution map

| Liquidum dependency | App substitution | Boundary |
|---|---|---|
| Liquidum `Glass` / glass-group material | Existing QWEA0 `LiquidGlassView` regular capsule and clear button/lens (`Qwea0GlassHost.kt`, `FloatingGlassDock.kt`) | QWEA0 material/shader is unchanged; no Liquidum glass code is copied. |
| Liquidum Cupertino glyphs / content atlas | Existing `AppIcons` and app labels (`FloatingGlassDock.kt`) | Current icon assets remain the app's. This branch does not replace icon artwork. |
| Liquidum tab selection motion/physics | Existing `TabBarPhysics` (`design/.../TabBarPhysics.kt`) and its ticker (`FloatingGlassDock.kt`) | Pinned values and wake path remain sourced from the pre-existing liquidum port. Device feel is not claimed. |
| Liquidum button glass press | QWEA0 clear glass + app's existing `GlassPressPhysics` scale/drift and the newly layered Prismal wash/radial glow in `LiquidumGlassButton.kt` | The overlay is draw-phase only; it starts no backdrop capture. |
| Liquidum two-pass shared atlas | Existing QWEA0 nested source arrangement: lens reads `hosts.rootGlass` (glass capsule + crisp icon content) in `FloatingGlassDock.kt` | QWEA0 capture limitation is recorded below. A separate per-icon or per-button capture was not added. |

## Ported values and landing points

| Behavior/value | Approved source | App landing |
|---|---|---|
| Button glow spring: damping 0.5, stiffness 300 | Prismal `PrismalPressRipple.kt:41-49` | `LiquidumGlassButton.kt`, `spring(dampingRatio = 0.5f, stiffness = 300f)` for press-in/out. |
| Flat wash alpha 0.08; radial highlight alpha 0.15; radius 1.5× minimum dimension; highlight follows pointer | Prismal `PrismalPressRipple.kt:66-89`; shader's smoothstep falloff `press_ripple.agsl:6-10` | `LiquidumGlassButton.kt` draw-only `drawWithContent` overlay; touch position updates `glowCenter`. The Compose radial brush preserves center, radius and alpha; its interpolation is Compose's radial gradient rather than Prismal's AGSL smoothstep. |
| Existing glass-button press swell/stretch/drift | Liquidum `glass_press.dart:74-108,143-210` | Existing `GlassPressPhysics` use in `LiquidumGlassButton.kt`; this change leaves its motion and the app's icon/state glyphs intact. |
| Tab bar wake on pointer events | Liquidum `tab_bar.dart:374-425` | Existing `FloatingGlassDock.kt` pointer handler sets its animation ticker active; no extra idle ticker is introduced. |
| Platter press scale 1.0355; rise 541.54208/29.088821; release 304.61742/20.943951; catch-up 0.405s/0.85 after 24ms | Liquidum `physics.dart:181-233` | Existing `TabBarPhysics` and `FloatingGlassDock.kt` apply platter/lens transforms. |
| Lens wake delay 15ms; lift spring 631.654682/50.265482; quick-tap hang 0.22s; lens bounds grow 8pt each side | Liquidum `physics.dart:267-295,804-835` | Existing `TabBarPhysics` `liftProgress` and `lensRectDp`; QWEA0 clear lens receives `alpha = lift * 4`. |
| Lens flex: gain 0.0173, smoothing 0.02s, ±0.46 state, x gain 0.6, drift -0.16×width, 0.314s/1.15 spring | Liquidum `lens_flex.dart:31-118` | Existing flex output in `TabBarPhysics`; not replaced with invented motion values. |
| Search open response 0.3/damping 0.78; press target 79/62 | Liquidum `minimize.dart:53-70,235-247` | Search merge still needs implementation in this Fix 5 workstream. |
| Liquid Morph progress, vertical-center sag/kick, source narrow and 20pt melt spacing | Liquidum `glass_menu.dart:148-185` | No new morph implementation is made in this partial Fix 5 commit; QWEA0 Liquid Merge remains the material-side candidate. |
| UIKit page fade spring 0.255/0.86 and blur radius 4pt | Liquidum `minimize.dart:36-40` | Fix 6 page-transition workstream, not implemented by this partial commit. |

## Selection diagnosis and change to date

Source inspection shows the app already calls `Qwea0GlassConfigs.applySelectionLens` for a real QWEA0 `CLEAR` view, and supplies `hosts.rootGlass` as `backdropSource` (the capsule and its child ComposeView, not the page). The physics already has wake, lift and flex inputs, and the dock invalidates the lens while it is moving. The mismatch visible in source was the selected-state fallback: `TabBarCrispContent` painted a fixed dark/light `drawRoundRect` at rest, while the QWEA0 lens was hidden at `lift == 0`. That guaranteed a flat grey oval at rest irrespective of the refraction settings. This patch removes that flat canvas indicator; the icon's existing selected/unselected tint remains. It also removes a redundant explicit `contentView.invalidate()` from the moving-lens update; selection/theme changes still update the ComposeView state.

The QWEA0 lens source already records supported parameters and gaps in `Qwea0GlassHost.kt`'s `applySelectionLens` KDoc: 17.5pt inner refraction and 7pt bevel, clear/no-tint/no-blur, and 3.68 aberration are carried across. QWEA0's falloff is its own 2.0 profile rather than Liquidum's circular-sag profile; the Liquidum 9pt warp, 14pt dispersion depth, SDR tone and exact drop shadow have no QWEA0 parameters and are not fabricated. The source path is documented in KNOWN-BUGS §25 and the executable lens-source contract test.

## Current completion boundary

This document is a living required Fix 5 deliverable. The changes currently recorded are the Prismal press glow on `LiquidumGlassButton` and removal of the flat resting oval. They do **not** close Fix 5. The following prompt requirements remain to be implemented/verified before Fix 5 can be marked complete: all other button/capsule enter/exit interactions; liquidum selection-lens wake/swell/counter-motion plus atlas/render-path review; QWEA0 search-button-to-search-field merge and reverse; drag-progress backdrop dim/scale using a pre-blurred layer; and the required no-per-frame-recomposition/performance guards. No phone verification is claimed. Do not treat this partial note as Fix 5 acceptance.
