# Fix 5 — liquidum interaction port and verification record

## Inspection provenance

- Liquidum repository: `https://github.com/mohamedalsamrai/liquidum`
- Exact commit inspected: `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66` (checked out detached in `/tmp/liquidum-src`; matches the pin already recorded in `LiquidumSourceMap.kt`).
- README/guide read: `README.md:1-30,175-228,244-246` (project/source intent, controls, and tab bar lift/follow description).
- Liquidum source files and sections read for this port:
  - `lib/src/bars/transition.dart:31-80` — enter/exit springs and behavior for changing glass platters, back buttons, and toolbars.
  - `lib/src/tab_bar/tab_bar.dart:254-378,380-425,2012-2074,2471-2560` — tab-bar state/ticker/wake/pointer handling, shared capture and lens pass, content atlas, tab painting.
  - `lib/src/tab_bar/physics.dart:181-233,267-338,804-835` — platter swell/stretch, catch-up, lens lift, bounds, flex, press glow.
  - `lib/src/lens/lens_flex.dart:31-118` — velocity smoothing, flex limits, scale/drift spring.
  - `lib/src/lens/lens.dart:77-126` — liquidum's large/small lens optics and 17.5pt/7pt tab-lens settings.
  - `lib/src/tab_bar/spring.dart:1-98` — physical spring conversion and frame-rate-independent integration.
  - `lib/src/glass_press.dart:55-108,128-210` — glass-button press spring, glow positioning, stretch and drift.
  - `lib/src/tab_bar/minimize.dart:20-80,226-247` — page fade and search-open/press springs.
  - `lib/src/glass_menu.dart:148-185` — Liquid Morph source/target, vertical sag, narrowing, blur and melt-spacing constants.
- Approved PrismalAGSL sources additionally read at commit `8f9d1160305f9becb2755e490b9c1038fe87b6ec`:
  - `Prismal/src/commonMain/kotlin/com/styropyr0/prismal/interactive/PrismalPressRipple.kt:35-100,102-128` and `Prismal/src/commonMain/agsl/press_ripple.agsl:1-10` — press glow.
  - `Prismal/src/commonMain/kotlin/com/styropyr0/prismal/components/PrismalRulerSelector.kt:62-75,78-109,148-190,199-220` — ruler geometry, fixed center droplet, tick sizing, and live scroll selection.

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
| Ruler: fixed center/value droplet; 10dp tick spacing; minor/major heights 14/24dp; 1.5dp strokes; major every 5; range and step supplied by caller | Prismal `PrismalRulerSelector.kt:62-75,78-109,148-190,199-220` | Existing `PlaybackSpeedRulerCard` in `ChromeAndSettingsOverlays.kt:993-1148` substitutes a QWEA0 clear-glass value bubble, theme-token colors, fixed center needle, and drag-linked scale `0.01x` per 10dp. The app draws a magnification arc (up to 24dp major / 14dp minor at center tapering to 5dp at edges), clamps to the existing 0.25–1.75 range, formats exactly two decimals, and keeps the 1.00x reset. No Prismal glass, haptics, or scroll/snap dependency is imported; the app's speed control remains continuous rather than integer-stepped.
| Existing glass-button press swell/stretch/drift | Liquidum `glass_press.dart:74-108,143-210` | Existing `GlassPressPhysics` use in `LiquidumGlassButton.kt`; this change leaves its motion and the app's icon/state glyphs intact. |
| Tab bar wake on pointer events | Liquidum `tab_bar.dart:374-425` | Existing `FloatingGlassDock.kt` pointer handler sets its animation ticker active; no extra idle ticker is introduced. |
| Platter press scale 1.0355; rise 541.54208/29.088821; release 304.61742/20.943951; catch-up 0.405s/0.85 after 24ms | Liquidum `physics.dart:181-233` | Existing `TabBarPhysics` and `FloatingGlassDock.kt` apply platter/lens transforms. |
| Lens wake delay 15ms; lift spring 631.654682/50.265482; quick-tap hang 0.22s; lens bounds grow 8pt each side | Liquidum `physics.dart:267-295,804-835` | Existing `TabBarPhysics` `liftProgress` and `lensRectDp`; QWEA0 clear lens receives `alpha = lift * 4`. |
| Lens flex: gain 0.0173, smoothing 0.02s, ±0.46 state, x gain 0.6, drift -0.16×width, 0.314s/1.15 spring | Liquidum `lens_flex.dart:31-118` | Existing flex output in `TabBarPhysics`; not replaced with invented motion values. |
| Search open response 0.3/damping 0.78; press target 79/62 | Liquidum `minimize.dart:53-70,235-247` | Search merge still needs implementation in this Fix 5 workstream. |
| Liquid Morph progress, vertical-center sag/kick, source narrow and 20pt melt spacing | Liquidum `glass_menu.dart:148-185` | No new morph implementation is made in this partial Fix 5 commit; QWEA0 Liquid Merge remains the material-side candidate. |
| UIKit page fade spring 0.255/0.86 and blur radius 4pt | Liquidum `minimize.dart:36-40` | Fix 6 page-transition workstream, not implemented by this partial commit. |

## Selection diagnosis and rebuild

Source inspection showed that the app already called `Qwea0GlassConfigs.applySelectionLens` for a real QWEA0 `CLEAR` view and used `hosts.rootGlass` as its backdrop source. `TabBarPhysics` already supplies the wake/lift/flex/travel springs, and the selected icons are drawn once in a dedicated `ComposeView` beneath the glass. The proven visual defect was the resting indicator: `TabBarCrispContent` painted a fixed dark/light `drawRoundRect` while the actual QWEA0 lens was hidden whenever `lift == 0`; this guaranteed a flat grey oval at rest. A second performance defect was repeated `applySelectionLens` configuration and lens invalidation on every parent recomposition.

The rebuild removes that painted indicator and keeps the QWEA0 CLEAR lens mounted at the selected pill geometry even at rest; lifting grows and moves that same lens using the existing `TabBarPhysics.lensRectDp`. Its opacity uses the maximum of Liquidum's resting-selection fade `(1 - lift)` and lifted lens fade `(4 * lift)`, so the resting selection never disappears into a flat fallback. Its clear refraction (17.5pt depth, 7pt bevel, 3.68 aberration, no tint/blur, full rim) refracts the page and crisp app icon under it, so the selection reads as actual glass rather than a disc. The QWEA0 configuration is applied only when its stable theme/source key changes; bounds/translation update during motion and the lens invalidates only while the physics is active. The tab icon ComposeView is not explicitly invalidated during the lens frame loop; theme/selection state changes update its snapshot. No independent per-icon view or capture is added.

### QWEA0 render-path boundary and closest supported two-pass path

QWEA0 `Liquid-Glass-Android` at `v2.0.11` (pinned source `09006632f03cd07eb5341a27b16175eee0fcd1ab`) has a private `BackdropCapture` instance per `GlassLensRenderer` (`GlassLensRenderer.kt:347`) and captures its own configured backdrop during each view's render (`LiquidGlassView.kt:1896-1913`; `BackdropCapture.kt:61-90`). The app uses a two-pass hierarchy: (1) `rootGlass` renders the QWEA0 REGULAR capsule against the page with its crisp `ComposeView` tab content; (2) the QWEA0 CLEAR selection lens reads `rootGlass` as its parent source, so its capture contains the capsule and icon beneath it. This is one shared *source hierarchy* and one precomposed icon host, not a shared Bitmap/RenderNode reused by both passes. The library exposes no public shared GPU-capture handle.

The apparent alternative, `setCustomBackdropCapture`, is not an equivalent GPU optimization: QWEA0 returns false from its hardware shader/hardware blur paths when custom capture is installed (`LiquidGlassView.kt:1422-1437,1775-1792`) and invokes the callback from its synchronous CPU capture path on each draw (`:1857-1913`). Calling `setSecondaryShape` on the regular capsule also calls `invalidate()` (`:1111-1115`) and the next draw recaptures its backdrop (`:1896-1913`); it cannot independently configure the secondary shape as CLEAR glass while leaving the REGULAR base unchanged. Therefore the exact Liquidum one-Bitmap shared-capture path cannot be reproduced through the pinned QWEA0 public GPU API without falling back to repeated CPU captures or changing the base material. The closest real refraction is the QWEA0 CLEAR child lens above the unchanged REGULAR capsule, with no per-icon captures and a precomposed crisp-icon host. This limitation is explicit; no claim of one underlying QWEA0 bitmap shared between the two glass views is made.

The QWEA0 lens source already records supported parameters and gaps in `Qwea0GlassHost.kt`'s `applySelectionLens` KDoc: 17.5pt inner refraction and 7pt bevel, clear/no-tint/no-blur, and 3.68 aberration are carried across. QWEA0's falloff is its own 2.0 profile rather than Liquidum's circular-sag profile; the Liquidum 9pt warp, 14pt dispersion depth, SDR tone and exact drop shadow have no QWEA0 parameters and are not fabricated. The source path is documented in KNOWN-BUGS §25 and the executable lens-source contract test. The lens rebuild landed in `a0fd6b6066839c93441cc0cbefbbbaa151be7389`; [design tests passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50185260437) and [APK build passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50185260621). The CI results validate source-contract/build behavior only; they cannot verify visible magnification, tracking, or frame cost on the user's phone. Because QWEA0 exposes no exact shared GPU capture API, the mandated one-Bitmap optimization is not claimed as met; the implemented closest path is the nested QWEA0 source hierarchy described above, and this remains a Fix 5 acceptance boundary.

## Glass-button/capsule interaction inventory (audit complete)

The audit covered the app's UI call sites and custom pointer handlers, not just the shared button composable. Upstream enter/exit behavior was read from Liquidum `lib/src/bars/transition.dart:31-80`; press mechanics and wake values are mapped above.

| App surface and source | Material / current interaction | Fix 5 treatment and exclusion boundary |
|---|---|---|
| Persistent Search and Menu buttons: `ChromeAndSettingsOverlays.kt:116-179` | QWEA0 CLEAR via `LiquidumGlassButton`; top toolbar has its own scale/alpha enter/exit. | Must retain app icons, gain common press deformation/glow. Search later gets the separate merge transition. |
| Now Playing Exit, Lyrics, Music Settings: `NowPlayingScreen.kt:509-518,871-888` | QWEA0 CLEAR `LiquidumGlassButton`, control-layer visibility springs. | Press deformation/glow; no changes to Fix 1 entry-only morph, settled page or exit. |
| Now Playing Like, Shuffle, Repeat: `NowPlayingScreen.kt:695-705,798-851` | QWEA0 CLEAR `LiquidumGlassButton`; existing icon/fill/state animation is rendered from current player state. | Button press deformation/glow only. Icon assets, fill/state animation and toggle semantics stay untouched. |
| Now Playing previous/play/next and Settings close: `NowPlayingScreen.kt:808-834`; `ChromeAndSettingsOverlays.kt:583-590` | Existing crisp app icons through `LiquidumPressIconButton`; no glass material. | Preserve the current icon artwork and apply shared Liquidum press deformation; Prismal glass glow is not added because these are not QWEA0 glass surfaces. |
| Mini-player capsule/open target: `FloatingGlassDock.kt:138-145,320-449,470-517` | QWEA0 REGULAR capsule; `MiniPlayerVisibilityPhysics` for enter/exit and `GlassPressPhysics` for opening. | Capsule must retain its layout and Now Playing entry behavior; the audit identified no finger-follow Prismal glow overlay here yet. |
| Mini-player Play/Pause and Next: `FloatingGlassDock.kt:568-631` | Two app-icon click targets inside the capsule, currently plain `clickable`; no per-control press physics or finger-follow glow. | This is an interaction gap to close using the common press system; preserve the progress-ring drawing and actions. |
| Tab capsule and selected lens: `FloatingGlassDock.kt:636-807`; `Qwea0GlassHost.kt:258-335` | QWEA0 REGULAR capsule, existing `TabBarPhysics`; custom touch overlay; QWEA0 CLEAR lens now stays present at rest and while lifted. | Tab bar is explicitly excluded from Prismal press glow. Its Liquidum selection spring/lift/flex behavior and clear refraction are preserved; exact one-Bitmap GPU sharing is not exposed by the pinned QWEA0 API, as proven above. |
| Settings toggle: `LiquidumSwitch.kt:73-302` | Existing Liquidum switch, with its own track/thumb/lens interaction. | Explicitly excluded from this port; keep unchanged. |
| Playback speed ruler: `ChromeAndSettingsOverlays.kt:993-1148` | Custom continuous ruler and QWEA0 bubble. | Explicitly excluded from button press glow; ruler source audit and value mapping are above. |
| Search console Done/Clear and settings/row actions | Compose surface controls, not QWEA0 glass action buttons. | Retain their current behaviors; no per-button glass capture or glow is introduced. |

This inventory is complete as a source audit and landed in commit `e6b40d41918a18a399e3f8940e1d88972c865965`; [design tests passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50184203727) and [APK build passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50184203720). Its two identified gaps (mini-player capsule glow and individual mini-player action feedback) remain implementation items, not accepted behavior; they are still required before Fix 5 closes.

## Fix 5 follow-up implementation evidence

The Prismal ruler source has now been audited against the current app control. `PlaybackSpeedRulerCard` already implements the required value range, two-decimal readout, centered needle/bubble, theme-token tick colors, edge-clamped canvas ticks, 1.00x reset, and a low-sensitivity drag mapping of 0.01x per 10dp (`ChromeAndSettingsOverlays.kt:993-1148`). The source constants and fixed-droplet behavior are cited above. The adaptation is continuous in the app's floating-point speed setting; it does not import Prismal glass or its integer snap/haptic mechanism.

The press motion path was moved off forced per-frame composition in `LiquidumGlassButton.kt` by Fix 5b commit `650e871b62e3958fcf9ddf8272f0547da48f95d0`: the ticker writes the reusable `PressTransformFrame`'s snapshot floats, while the shared `liquidumPressLayer` reads them inside `graphicsLayer`. The old `animTick++` composition invalidator and `sceneDrawTick` composition read were removed. The same layer helper drives the glass view, app icon, and glass-less press icon control. Glow progress and touch position are read by the draw-phase overlay. The glass material still receives only its existing QWEA0 configuration; no new per-button backdrop capture was added. The earlier Fix 5a commit `3da8c05f56e4dcf4ab2aff6150da0c9005defda3` added the QWEA0 button glow and removed the resting oval. CI passed for Fix 5b: design tests [passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50179452042), APK build [passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50179452082). A later source review found `liquidumPressLayer` accidentally used `frame.scaleX` for both axes, masking the independent `frame.scaleY` spring. That axis mapping was corrected and explicit source-contract assertions added in the follow-up below. These are source-structure/build checks, not device frame-time measurements.

### Fix 5b axis-mapping correction

Follow-up review corrected the Y transform to use `frame.scaleY` independently of `frame.scaleX`; the design contract now asserts both exact axis mappings and rejects the former duplicated-X expression. This fixes the source mismatch without changing spring values, icons, toggle states, or QWEA0 material. Commit `a9bb7e6ca5d53511bd3357da104dcc3addecd63f` pushed; [design tests passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50185821403) and [APK build passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50185821535). This is source-contract evidence, not phone interaction verification.

## Current completion boundary

This document remains a living required Fix 5 deliverable. The inventory and the closest QWEA0 clear-refraction selection rebuild are now implemented, with the exact shared-Bitmap GPU path limitation proved above. Fix 5 still does **not** close: the identified mini-player capsule/action interaction gaps; remaining Liquidum enter/exit motion gaps; Search-button-to-field QWEA0 merge and reverse; drag-progress dim/scale over a pre-blurred layer; device/performance verification; and a final decision whether the documented QWEA shared-GPU-capture limitation is acceptable. No phone verification is claimed. Do not treat this partial note as Fix 5 acceptance.
