# Known bugs and hard prevention rules

This is the single bug register for the rebuild. Re-read it before every phase. Each entry records the observed/proven cause where known and the guard that must exist before the corresponding claim can be made. Historical metrics below come from the attached user prompt or its legacy register; they are not measurements of the rebuilt app. Green CI is not phone acceptance.

## 1. Launch crash: RuntimeShader on a software canvas — release blocker

**Observed cause:** The phone trace is `IllegalArgumentException: Software rendering doesn't support RuntimeShader` through `BaseCanvas.throwIfHasHwFeaturesInSwMode` and `Canvas.drawRect`. The shipped path assigned a `RuntimeShader` to a `Paint`, then drew it into `Canvas(Bitmap)` from an offscreen Halo bitmap. A bitmap-backed Android `Canvas` is software; Android rejects that draw. It ran on frame one because the first mini-player song had no cover. This is the proven launch-crash cause; the separate AGSL parser failure in §2 is real but is not the cause of this trace.

**Prevention/guard:** All RuntimeShader draws pass through one hardware-canvas gate. The gate checks `Canvas.isHardwareAccelerated` and otherwise draws a matte fallback without throwing. The first frame uses no shader; shader material may fade in only after a hardware canvas has been observed. Backdrop uses a hardware `RenderNode`/Compose `GraphicsLayer` path, or a documented non-shader fallback—never a software bitmap capture feeding a shader. Audit every offscreen capture, bitmap, `Picture`, `GraphicsLayer`, and backdrop edge. Add a CI source guard with a self-test that catches the shipped pattern, plus a CI launch smoke check. Keep crash capture, the last screen/phase, and readable stack traces. The phone verdict is still required before saying the app launches on the user's device.

## 2. AGSL reserved identifier — independent first-frame crash risk

**Observed cause:** Legacy AGSL declared `float2 half = ...`; `half` is an SkSL/AGSL type keyword. Eager `RuntimeShader` construction can fail while drawing the first frame. This is distinct from §1.

**Prevention/guard:** Treat AGSL strings as source code. No reserved type keyword may be used as an identifier. A CI lexical test scans every shader and has a self-test that rejects the shipped `float2 half` pattern. Keep a hardware-phone launch check for every new shader; APK assembly and JVM tests alone cannot prove runtime shader compilation.

## 3. Flat glass, missing refraction, and mixed material paths

**Observed causes:** Blur/tint alone produced a flat gray plate. In the legacy code the leading, **unproven** diagnosis was that the lens sampled already-frosted content, leaving little detail to bend. A second cause was swapping to a flat rest drawing or dropping the lens when motion settled. A third was allowing different glass/motion kits per component.

**Prevention/guard:** Keep the required layer model: matte blurred base → crisp text/icons → clear selection lens refracting the base and detailed foreground. Capture the crisp content needed by the lens; leave the matte base unchanged under it. Refract with a real shader path, not a tint or blur-only imitation. Use the same material at rest and in motion; state may change its parameters, not replace it. Liquidum is the only glass/motion source; QWEA0 and other kits are out. Legacy register values such as frost sigma 2.9 and lens warp 9 are leads, not permission to copy: verify every adopted value against the pinned source and include its file:line in the code table. Do not restore the deleted archisvaze specular rim as a second material. Test over fine lines, readable text, an icon grid, and detailed artwork—not only over a smooth gradient. The frosted/refraction hypothesis is not considered proven until that test visibly demonstrates the bend.

## 4. Selection geometry, atlas, migration, and swell defects

**Observed causes:** The legacy selection shipped with an empty/oversized pill, selected-style atlas colors bleeding outside the lens, inverted clipping, a double-negated offset, a lifted lens taller than its parent row, icon swell disconnected from the capsule, and programmatic selection inflating icons. Stored V1/V4 variants could also restore a flat selection after upgrade; changing a default alone did not change existing installs.

**Prevention/guard:** No atlas/raster selection. Keep one coordinate space and convert dp↔px in one place. Never clip the lens inside a smaller parent. Selection is one translated liquidum lens; tab glyphs stay in their slots, sharp and optically aligned. The target icon alone may respond while the finger awakens and moves the lens; programmatic selection leaves glyph scale at 1. The capsule, lens, and any permitted swell share one scale. Add geometry/state tests for rest, press, drag, release, bounds and density; add a per-pixel clip test for every state and a phone screenshot check. Add an explicit one-time upgrade migration; labels default OFF on fresh installs and upgrades, and retired flat variants cannot resurrect.

## 5. Declared-but-unapplied material tokens and weak frost

**Observed cause:** Legacy material/tier tokens existed but were not wired to the rendered surface; the dock frost was too weak for its intended privacy/readability.

**Prevention/guard:** Every material token must have a visible, tested effect or be deleted. Prove blur is actually applied over detailed content and that the dock obscures underlying list text as required. A name in a token file or parameter object is not evidence that a draw path uses it.

## 6. Halo and cover ambient rendered as a hard/frozen/flat fill

**Observed causes:** A square edge, frozen phase, clipped/white output, and an absent-on-phone shader all reduced the Halo to a flat fill. Cover ambient was reduced to a flat brown palette wash rather than artwork-derived ambient.

**Prevention/guard:** Keep the two states separate. With a cover: static art-derived ambient from four twisted/blurred/oversaturated artwork copies at 25/50/80/125% viewport size, with a static feathered cover edge (25–33% per side); no motion or bass reaction. Without a cover and behind lyrics: animated Halo using exactly the user §6 settings—colors `#ff5005` / `#dbba95` / `#d0bce1`; plane; strength 2.4; noise density 0.5; pixel density 0.4; grain and environment on; brightness 1.3; speed 0.2; range 0–20; distance 1.96; azimuth 180°; polar 90°; position `(-1.4, 0, 0)`; rotation `(0, 10, 50)`; FOV 90°. Use noise + FBM capped by `fbmOctavesMax` + at least one domain warp; mix in Oklab or iLerp, not RGB blobs, and use only the artwork palette for cover-derived ambience. Keep a soft edge, grain, no hard square or flat fill. Bass response is only proportional to 20–140Hz low-frequency magnitude, smoothing 0.85, brightness increase capped at about 8%, never blinking/flashing. Freeze at the current phase when hidden/paused; never reset time. Extract/calculate cover-derived ambient once per song and cache it. Validate screenshots on device; shader parameter values alone do not prove appearance.

## 7. Performance regressions and the predecessor's heat/jank

**Observed history in the user prompt:** Per-icon/per-surface backdrop copies cost 1.78–3.15× compared with 0.99–1.08× for one shared capture; roughly 70 glass surfaces remained alive on hidden tabs; roughly 1,800 backdrop samples/second ran at rest; a gradient redrew at 60 fps forever; frame/gesture/spring allocations caused GC jank; raster work reached about 30 ms/frame and 100% jank. The predecessor mini-glass app was reported laggy, color-drifting, slow to type, hot, and about 27.6 FPS on glass scroll (raster ≈30.5 ms average, spikes 92.8/105 ms against an 8.3 ms 120 Hz budget). UI-thread rebuilds from ≈39.6 ms to ≈17–25 ms did not fix raster at ≈27 ms. These are historical prompt figures, not rebuilt-app measurements.

**Prevention/guard:** From day one: one shared backdrop capture for the screen/dock; invalidate/re-capture only when content under it changes, preferably only the changed region; no per-icon/button captures. At rest: zero shader work, tickers, backdrop samples, frame-loop allocations or animation-driven recompositions. Hidden pages own no active glass/tickers. Dense scroll lists stay opaque; glass is limited to the dock, mini-player, Now Playing controls and small floating elements. Read animation state in draw/layout/layer phases, not whole-screen composition. Compile shaders once; decode artwork at display size and cache it. Measure p50/p95/p99, jank, recompositions, capture/ticker counts and thermal state on hardware. Under weak GPU/thermal pressure, fall back to simpler fast glass; do not silently kill the required lens on the acceptance device and do not ship a slow tier.

## 8. More than one installable app or release debug surface

**Observed cause:** A benchmark variant/package gave the user a second icon/install.

**Prevention/guard:** One app, one application package, one release APK. Any showcase is debug-only inside the same app and excluded from release. No benchmark APK, second launcher icon, or measurement/debug panel in release. Verify release package contents; Gradle compilation alone is not enough.

## 9. Documents and citations replacing product work

**Observed cause:** Prior cycles accumulated mapping documents, citation fixes, and test pins while the phone result barely changed.

**Prevention/guard:** Product code and visible behavior first. This rebuild adds only `docs/KNOWN-BUGS.md`, `BUILD_CHECKLIST.md`, and one short final report (plus the explicitly requested Ponytail skill). Do not make citation-churn commits or claim a phase from documentation alone. Put the concise source-value table in code as requested.

## 10. Numbers without provenance

**Observed cause:** Values such as a 64dp selection capsule and 40pt overlap were previously invented. The pinned liquidum source instead reports a 62pt bar, 4pt inset, and 33pt overlap for five-or-more tabs (verify the exact pinned lines before porting).

**Prevention/guard:** Every glass/motion number must map to liquidum file:line in one short in-code table. Layout numbers explicitly set by user §5/§6 cite that requirement; Halo/ambient values cite their specified skill or user section, never liquidum by implication. Reconcile the requested ≈64dp mini-player/capsule sizing with the liquidum 62pt tab geometry in the receipt and preserve liquidum's mechanism/proportions. Do not borrow Apple/OEM values from memory. A value without a source is not used.

## 11. Unproven claims and Compose/Impeller divergence

**Known uncertainties:** (a) “the lens samples already-frosted content” is the leading explanation for missing refraction, not a proven diagnosis; test it over detailed content. (b) The old AGSL `half`→`halfSize` rename may have corrected a shader compile defect but was never proven to fix the launch crash; the software-canvas trace in §1 is proven. (c) A prior Step 4 recomposition claim had no Compose harness or device measurement. (d) Liquidum uses Flutter/Impeller-managed backdrop/shader behavior; Compose does not. Similar quality at lower cost is a goal, not a pixel-perfect guarantee—record every implementation divergence and its measured cost. (e) OEM “glass kits” are closed/system-side; no reusable effect values are established. Quality tiers must not silently remove the lens on the test device; thermal/weak-GPU fallback must remain fast.

**Prevention/guard:** Label evidence as source-observed, hypothesis, test result, or hardware measurement. Never promote a hypothesis or code comment into a measured fact. Record unverified behavior and the exact next test.

## 12. Liquidum material, drawing, icon, and accessibility rules

**Observed risk:** Copying values without the source/capture mechanism creates a tint-only/flat pill; wrapping glass in a compositing layer can erase refraction or add offscreen passes; icons can move/distort with the lens; and hard-coded accessibility settings can make the result unusable.

**Prevention/guard:** Port the mechanism before its values. Paint glass after the content it floats over. Do not wrap glass in Opacity/alpha, ShaderMask, or save-layer paths. Keep tab icons static in their slots while the lens translates; keep them sharp and avoid duplicate/highlight bleed. Provide rich detailed content behind refraction. Honor Reduce Transparency/Reduce Motion and other accessibility settings actually passed by the platform; never hard-code them away. Keep icon-only semantics, ≥48dp touch targets, contrast and reduced-motion variants. Do not restore the deleted archisvaze specular rim, and do not import `androidx.compose.material*`; every Settings toggle stays in the liquidum-only glass/motion path.

## 13. Compose-porting trap coverage map

The prompt's ten destructive traps are handled once in the rules above: Flutter/Impeller capture divergence → §§1/3; alpha, opacity, clip/save-layer wrapping → §12; per-icon capture → §7; refracting pre-blurred content → §3; coordinate/density/sign errors → §4; composition reads during animation → §7; shader compilation and draw-loop allocation → §§1/7; idle or hidden tickers → §7; unproven values → §10; smooth-background-only validation → §3. Phase 6 must verify each mapped guard in code.

## 14. Legacy pitfalls folded into the rules above

These existing IDs are merged here, not kept as a second bug list: old P-001 atlas bleed → §4; P-002 material swap, P-003 weak refraction and P-014 mixed sources → §§3/12; P-004 swell mismatch, P-005 migrations and P-013 programmatic swell → §4; P-006 bass flashing and P-008 gradient phase/flat blobs → §6; P-007/P-019 performance → §7; P-020/P-021 shader crashes → §§1/2; P-017 hard artwork edge → §6; P-009 navigation, P-015 raw literals, P-016 hierarchy/accessibility, P-018 proportional layout → §15 below; P-011 deleted rim and P-012 Material → §12.

The old P-009 requirement for five tabs is superseded by the current user's six-tab order (Artists, Albums, Home, Songs, Playlists, Favorites), with Home/Songs as the center pair. The current prompt wins; no five-tab limit survives.

## 15. Layout, navigation, design, and skill-input pitfalls

**Observed risks:** Legacy requirements had five tabs and other values that conflict with the current six-tab/spacing brief; screen literals drifted away from tokens; hierarchy/contrast/accessibility could be asserted without measurement; navigation controls disappeared on some screens; list content hid under the dock; and a prompt-named skill could be absent or unread.

**Prevention/guard:** Follow the current user's six-tab order and persistent top-right Search/Settings controls on every tab, including Favorites; hamburger must reach Settings from every page. Use the prompt's spacing/type/color tokens and responsive safe-area dimensions with min/max clamps; screen code has zero raw color/font literals and no spacing/type value outside tokens. Keep status-bar and dock clearance and make list bottom padding clear both capsules. Now Playing stays in the requested no-scroll order: cover, title/artist, repeat/previous/play/next/shuffle, seek/times, lyrics/like/sleep/queue/more; test it against the reference logical viewport and safe insets. Use one hierarchy lever per element, reserve accent for one app-wide meaning, measure contrast on the actual surfaces, and give every icon-only button a semantic label, every animation a reduced-motion behavior, and every interactive control the required touch target/gap. A prompt-named skill must exist at its indexed path and be read in full; distilled design skills must declare `source:`, `verified:` and `conflicts:` (and phase applicability where the index requires it). If a file is absent/incomplete, report it instead of inventing its contents. `scripts/check-pitfalls.sh` must be run for the applicable phase and its output recorded.

## 16. Fix Round — Battery drain from always-on glass ticks, dynamic capture, and audio/Halo loops

**Observed causes:** (a) QWEA0 `LiquidGlassView` with `enableDynamicBackground = true` calls `invalidate()` at the end of every `onDraw()` frame (`LiquidGlassView.kt:1344`), triggering continuous full-hierarchy recapture/blur/shader passes even at complete rest; (b) `enableSensorHighlight = true` registers a 50 Hz gravity/accelerometer listener; (c) QWEA0's `BackdropLuminanceMeter` runs a `350ms` software `parent.draw(Canvas(Bitmap 24x24))` polling timer whenever a `REGULAR` glass view is attached with `enableAdaptiveTint = true` (`BackdropLuminanceMeter.kt:75-115`, `LiquidGlassView.kt:1632-1641`); (d) running Halo phase tickers, Media3/AudioTrack synthesis threads, 20–140 Hz bass analysis, or MediaStore `ContentObserver` watches while paused, hidden, or covered by a cover wastes CPU/GPU constantly.

**Prevention/guard:** Keep `enableSensorHighlight = false` globally and `enableDynamicBackground = false` at rest (activating only during active scroll/animation and immediately clearing on settle); unmount or disable adaptive sampling on hidden/paused glass capsules (`isAttached` / `isVisible`); pause Halo animation phase and bass analysis whenever Now Playing/mini-player is hidden, playback is paused/stopped, or artwork is present (static cover-palette gradient only); stop playback timers, audio worker threads, Media3 playback loops, and MediaStore `ContentObserver` cleanly on pause/stop/background (`ON_STOP`). Unit tests must assert zero active ticks (`tick == false`) across all controllers at rest and log/verify idle tick counters.

## 17. Fix Round — Reimplemented fake glass shader instead of real QWEA0 `LiquidGlassView`

**Observed cause:** Prior rebuild hand-wrote look-alike AGSL shaders (`PLATTER_AGSL`, `LENS_AGSL`, `GLASS_BUTTON_AGSL`) instead of embedding the real `QWEA0/Liquid-Glass-Android` (`v2.0.11`, commit `0900663`) library, producing flat dark grey plates in light theme and diverging from the user-accepted demo APK optics.

**Prevention/guard:** Use real `QWEA0/Liquid-Glass-Android` (`com.github.QWEA0:liquidglass:v2.0.11` via JitPack, or verbatim `:liquidglass` vendored with MIT attribution only if CI cannot reach JitPack) embedded via `AndroidView` with `setBackdropSource(...)` pointing to the sibling non-glass content root (`BackdropCapture` GPU path, never `setCustomBackdropCapture` CPU capture). Apply the exact parameter formulas verified against QWEA0 `ProfessionalDemoActivity.kt:869-904` + `GlassTextPrototypeView.kt:198-240` + `LiquidGlassView.kt:475-566,1322,1480-1522`. Use `GlassMaterial.REGULAR` exclusively on the 3 glass capsules (tab bar, mini-player, Now Playing capsule) and `GlassMaterial.CLEAR` exclusively on the 5 glass buttons (top Search, top Settings/Menu, NP Exit, NP Lyrics, NP Music Settings). Delete the reimplemented Compose glass shaders (`PLATTER_AGSL`, `LENS_AGSL`, `GLASS_BUTTON_AGSL`, `COVER_AMBIENT_AGSL`, `FEATHER_COVER_AGSL`); keep Liquidum animations, springs, icons, and switch physics completely intact around the glass boundary.

## 18. Fix Round — Rejected Now Playing layout, feathered cover blur, washed icons & missing enter/exit/press motion

**Observed causes:** (a) `COVER_AMBIENT_AGSL` and `FEATHER_COVER_AGSL` blurred the cover into the background leaving ~55% empty gradient, two rows of opaque white discs, duplicated/ghosted icons, and invisible transport icons; (b) white/hardcoded ink on light themes reduced legibility; (c) buttons, search box, mini-player capsule, and Now Playing capsule lacked Liquidum enter/exit/press spring animations.

**Prevention/guard:** Delete `COVER_AMBIENT_AGSL` and `FEATHER_COVER_AGSL` completely. Rebuild Now Playing to match the two attached reference photos cleanly: palette-derived static background gradient with cover (animated Halo when coverless), top-left `CLEAR` Exit circle, top-center Artist (purple oval) above Song Title (dark-blue oval), sharp ~88%-width rounded square artwork card (or animated Halo card when coverless), one ~88%-width `REGULAR` frosted glass capsule below containing synced active lyric line (top center, only when synced lyrics exist), top-right Like/Heart icon button, seekbar with elapsed left / total right, and 5 non-disc crisp transport icons (`Repeat`, `Previous`, `Play/Pause`, `Next`, `Shuffle`), plus bottom-left `CLEAR` Lyrics button and bottom-right `CLEAR` Music-Settings button (`pitch`, `speed`, `EQ`, `edit title/artist/cover`). Keep icons strictly WHITE in dark mode and BLACK in light mode across the entire app, switching on the same frame as theme. Port missing enter/exit/press springs verbatim from `mohamedalsamrai/liquidum` (`glass_press.dart`, `tab_bar/minimize.dart`, `bars/transition.dart`, `glass_sheet.dart`) while leaving tab-bar selection motion untouched.

## 19. Fix Round — Settings EQ switch wrong-backdrop bleed, unbounded drag & clipped drawer controls

**Observed causes:** (a) `LiquidumSwitch` inside `DrawerAndSettingsPanel` read `backdrop.sceneLayer` (`LibraryScreenHost` behind the drawer), compositing stray `":30"` list track durations inside the lifted lens; (b) `SwitchPhysics.rubberOffsetDp` added unbounded horizontal drag offset (`over * TRAVEL_DP * RUBBER_BAND`), letting the thumb travel infinitely outside the `63x28dp` track; (c) fixed-width `Row`s inside `DrawerAndSettingsPanel` (`Theme`, `AudioParameterStepperCard`, chip rows) clipped buttons (`+ 0.05x`) and chips off the right edge.

**Prevention/guard:** `LiquidumSwitch` lens refracts strictly its own settings-card background and `63x28dp` track (never the library list behind the drawer); `SwitchPhysics` clamps thumb center strictly within `[INSET_DP + THUMB_WIDTH_DP / 2, TRACK_WIDTH_DP - INSET_DP - THUMB_WIDTH_DP / 2]` (`TRAVEL_DP = 22dp`, zero unbounded overshoot) and snaps cleanly with Liquidum's `(452, 44.8)` spring; unit tests assert drag bounds across extreme pointer offsets. Replace rigid overflowing rows in `DrawerAndSettingsPanel` with wrapping `FlowRow`s and `weight(1f)` steppers so no button or chip clips on compact (`<= 360dp`) or reference (`407dp`) widths.

## 20. Fix Round — Theme-change glass color lag & light-mode flat grey glass

**Observed cause:** Changing Light/Dark mode waited on post-composition `LaunchedEffect` invalidation and smoothed `GlassAppearance` transitions, while reimplemented light-theme glass rendered opaque flat grey plates and low-contrast mini-player artist text.

**Prevention/guard:** Synchronously update QWEA0 `overLight = !isDark`, adaptive/tint settings, `GlassAppearance(..., snapImmediately = true)`, icon inks (`Color.White` dark / `Color.Black` light), and `backdropRootView` / glass view invalidation within the exact frame theme/palette state changes—zero fade lag, zero stale capture.

## 21. Fix Round — Album-page empty, unclickable mini-player capsule race

**Observed cause:** `FloatingGlassDock` derived `isMiniMounted` during composition from non-snapshot fields on `MiniPlayerVisibilityPhysics` mutated only inside post-composition `LaunchedEffect`, while `runningTicker` (`animTick++`) only invalidated the `Canvas` draw scope. When tapping a track on `AlbumDetailView`, `Canvas` drew the empty mini-player glass pill while the `Row` foreground (artwork, title, artist, controls, `.clickable(onOpenNowPlaying)`) remained unmounted or frozen invisible/disabled.

**Prevention/guard:** Drive mini-player mounted state, visibility alpha/translation/scale, track metadata, and click handler atomically from snapshot-backed Compose `State` (`MiniPlayerDisplayState` + `State`-backed `MiniPlayerVisibilityPhysics` progress) read consistently across composition, layout, `graphicsLayer`, and glass draw phases. Add a unit/UI regression test verifying play-from-album immediately exposes non-empty track metadata and active click readiness on the first playback frame.

## 22. Fix Round — MediaStore local music access, permission lifecycle & coverless Halo circle

**Observed cause:** App previously loaded only the 50 synthetic tracks with no device `MediaStore` scan, permission UI/grant handling, embedded album art caching, Media3 playback of real `content://` files, or `128px`-capped animated Halo inside coverless mini-player circles.

**Prevention/guard:** Request `READ_MEDIA_AUDIO` (API 33+) / `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`) after an explicit in-app explanation; handle denial cleanly (empty real-library prompt + Grant button + zero permission loop, clearly separated 50-song synthetic fallback only when denied or 0 real tracks); query MediaStore for title, artist, album, duration, album art URI, file URI, and date added (without hardcoding folder paths), rescan on start and active `ContentObserver` change; cache downsampled embedded artwork in bounded `LruCache` (`128px`/`256px`/`768px`); play real URIs through `Media3 ExoPlayer` + `MediaSession` + custom `AudioProcessor` wiring `FiveBandEqProcessor` + `BassEnergyTracker` (and `PlaybackParameters(speed, pitch)`); render coverless mini-player circular slots (`<= 128px`), Now Playing square cards, and lyrics backdrops with animated Halo pausing cleanly when hidden/paused.

## 23. Fix Round 2 — POCO phone-verdict defects (2026-12-10/11)

Scope is the new A–I report in the user's 2026-12-11 fix-round prompt. Causes below distinguish observed behavior from source-level hypotheses; no hypothesis or unmeasured frame claim is treated as proven. The explicitly removed older items in the prompt are not part of this round.

### A. Coverless Now Playing entry tears

**Observed:** Repeated black/white tearing occurs during Now Playing entry only for a coverless track while it is playing; the paused/darkened coverless state is reported tear-free. A real cover is reported tear-free. **Source diagnosis:** `NowPlayingBackdropLayer` started `HaloFrameStepper` as soon as `transitionProgress > 0.001` and supplied `onTicked = { backdrop.invalidateAllGlassViews() }`; each ~30 Hz Halo phase tick therefore invalidated every registered QWEA0 view while the shared backdrop was transitioning. The mini-player Halo stepper also remained active until `npProgress < 0.05`, overlapping the Now Playing stepper during entry. Both loops stop/gate while paused, matching the reported state distinction. `HardwareShaderHost` already caches the Halo `RuntimeShader`; the redundant glass invalidation and competing tickers, not shader construction, are the source-level faults. The visual tear itself cannot be reproduced or proven without the phone.

**Prevention/guard:** Keep the full-screen Halo animation independent from the shared glass capture: no per-tick `invalidateAllGlassViews` callback and no Halo-owned `beginAnimationMotion`; retain the remembered Halo config/layers and cached shader; hand off the single Halo ticker at the Now Playing visibility threshold; and recapture only through normal content-change invalidations. The regression test repeats 10 playing-coverless and 10 paused-coverless entry frame plans, checks the tickers never overlap, and asserts the source path has no per-tick glass invalidation. Actual tear-free appearance remains a POCO X6 Pro check.

### B. Now Playing vertical rhythm

**Observed:** Artist/title sit too high, the cover sits too low, and the large glass capsule sits lower than intended, leaving dead space. **Source diagnosis:** the title used only an 8dp outer top pad, the artwork was centered in an asymmetric inset stage, and the bottom-weighted column left no explicit breathing gap after the capsule.

**Prevention/guard:** Use the existing spacing scale: title top pad 16dp (down 8dp), artwork card translated upward 8dp without changing its computed size, and a 24dp spacer after the capsule (raising it while preserving a definite gap above Lyrics/Settings). Keep the vertical layout in one `Column`, so elements cannot overlap. These token-based increments are provisional composition values, not phone-measured offsets; validate the finished rhythm on the POCO X6 Pro.

### C. Halo inside the cover square

**Observed:** The animated Halo must be outside the cover square; the square interior must remain empty when coverless. **Source diagnosis:** the coverless card branch placed a second `AnimatedHaloSurface` at `fillMaxSize()` inside the card, on top of the full-screen Halo.

**Prevention/guard:** Remove the inner Halo and mask the square with the existing page-base color, leaving the one animated Halo outside. A transparent QWEA0 pane is not added because no POCO X6 Pro frame-time measurement is available to establish that it is light; never place it over real artwork. The source regression verifies exactly one Halo surface in the backdrop layer and a plain base-filled coverless square. Phone performance and appearance remain unmeasured.

### D. Abrupt pause blackout

**Observed:** Pause abruptly removes/darkens the page, gradient, and cover. **Source diagnosis:** the app had no explicit page-dim overlay; the Halo phase ticker stopped on pause but the backdrop is not conditionally removed in source. The exact on-device blacking cause is therefore still unproven.

**Prevention/guard:** Keep all page content and the gradient mounted, animate one named dim amount from `0.0` while playing to the user-approved safe default `0.75` while paused with an overdamped Liquidum `GlassSpring` (source constants chosen to settle in about `400ms` at 60 Hz), and apply that single black-overlay alpha over the full Now Playing layer (cover, text, and icons included). Never remove the gradient or artwork on pause. The `0.75` endpoint is provisional and explicitly open for the user's phone verdict.

### E. Media permission grant crash / negative palette hue

**Observed:** The user reports a crash immediately after granting media permission with `IllegalArgumentException: HSL (-343.0, 0.42, 0.36) must be in range (0..360, 0..1, 0..1)`. **Source diagnosis:** `LocalMusicRepository` maps MediaStore IDs into positive app IDs up to roughly 1.07 billion; `SongArtworkBox` evaluates `CoverLoader.coverlessGradient(songId)` even when a real bitmap is present. `songId * 47` was performed as overflowing `Int`, then signed remainder `% 360` could produce the reported negative HSL hue. Separately, the permission rationale marked the system request as already attempted before invoking the first permission request; the routing guard could therefore jump directly to Settings instead of opening Android's first dialog. This is a source-level reproduction path, not a device crash reproduction.

**Prevention/guard:** The rationale-dismissed flag is now separate from whether a system request was actually attempted; Continue launches the first system dialog, Not Now/back do not consume that first request, Android-eligible retries use the prompt, and a denied permanent state routes to app Details Settings. Grant triggers an in-place `MediaStore` rescan. `PaletteColorMath` normalizes Double hue modulo into `[0, 360)` (including overflow-safe seed multiplication) and clamps finite/non-finite HSL/HSV components before the coverless-gradient HSL constructors. Regression tests exercise `-343`, `-720`, `360`, and `720`, component bounds, permission routing, and source contracts for grant → immediate library refresh → real-cover palette resolution. No Android MediaStore/device palette integration test is available in this repository; POCO X6 Pro verification remains necessary.

### F. Tab-bar selection lens is opaque black

**Observed:** The selection is a solid black pill without the former clear refraction; black glyphs disappear beneath it in light mode. **Source diagnosis:** the QWEA0 `CLEAR` droplet's `backdropSource` was the icon-only `ComposeView`, whose off-glyph area is transparent; QWEA0 documents that a specified source is captured as that view's drawing content. The lens therefore lacked the real page pixels behind it and could sample transparent/empty content. The device's black output is not independently reproduced here.

**Prevention/guard:** Keep the current QWEA0 `CLEAR` material and all tint/refraction/blur values unchanged; point the existing droplet at `GlassBackdropState.backdropView`, the already-shared full scene source, rather than the transparent icon-only view. This adds no glass view, blur, or capture; `TabBarPhysics` and `LiquidumOptics` remain untouched. Source regression checks guard the shared source and clear material. Actual light/dark refraction and icon clarity still require POCO X6 Pro inspection over detailed content.

### G. Mini-player drag jitter

**Observed:** Vertical capsule dragging is reported as too fast, erratic, and jittery. **Source diagnosis:** the mini-player pointer handler previously treated all movement as press drift and only opened Now Playing on release; it had no vertical drag state, bounded displacement, direction decision, or return spring.

**Prevention/guard:** `MiniPlayerDragPhysics` owns one damped `0.72`-follow offset bounded to `±48dp`; upward/downward actions trigger at `24dp`, and short drags simply return. A critically/overdamped `GlassSpring` (`response=0.12s`, damping `1.15`, tolerance `0.05dp`) returns monotonically to the exact slot, source-model test settles within `<300ms`; the ticker is shared with the existing dock spring loop and stops at rest. Up opens Now Playing; down dismisses the mini-player for the current song; a new/cleared track restores it. Selection animation/physics are not modified. Finger feel, tap conflicts, and the full route transition still require phone verification.

### H. Songs-list edge overscroll tears

**Observed:** Pulling beyond either edge of the Songs list tears/duplicates rows; this is not the Now Playing screen. **Source trace:** `SongsTabView` uses a single keyed `LazyColumn` (`items(sorted, key = { it.id })`) and leaves AndroidX's default overscroll effect enabled; it contains no duplicate-row or per-row overscroll transform. The outer `MainActivity` nested-scroll connection only invalidates the shared glass scene for consumed scrolling and returns `Offset.Zero`. The reported tear is not reproduced here, so source inspection does not prove the platform effect is the device-side cause.

**Prevention/guard:** Disable the default effect for Songs only; consume unconsumed vertical edge deltas with one bounded `SongListOverscrollPhysics` resistance path, translate the list layer as a whole, and spring monotonically to exact zero after release. Opposing deltas unwind an existing stretch in pre-scroll before the LazyColumn consumes movement. Keep `items(sorted, key = { it.id })` unchanged; do not translate child rows or add another scroll container. `SongListOverscrollPhysicsTest` covers top/bottom resistance, bounds, tension unwind, exact spring return, stable-key/source wiring, and the idle-ticker contract. POCO X6 Pro top/bottom tear verification remains required.

### I. Cover-glass inset edge shadow

**Observed:** A subtle inset edge treatment is requested around the cover glass only. **Source trace:** the Now Playing artwork card had one uniform `0.75dp` border and its existing outer shadow; no inset gradient was present. **Prevention/guard:** the cover bitmap card alone now uses a remembered static `1dp` sweep-gradient border. It adds no blur, QWEA0 surface/shadow, animation ticker, or per-frame brush construction. `SongListOverscrollPhysicsTest` source checks the cover treatment stays static and blur-free. Frame cost is not measured here; remove the gradient if POCO X6 Pro measurement shows a cost.

