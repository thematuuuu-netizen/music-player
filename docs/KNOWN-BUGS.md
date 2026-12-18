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

**Prevention/guard:** Use real `QWEA0/Liquid-Glass-Android` (`com.github.QWEA0:liquidglass:v2.0.11` via JitPack, or verbatim `:liquidglass` vendored with MIT attribution only if CI cannot reach JitPack) embedded via `AndroidView` with `setBackdropSource(...)` pointing to the sibling non-glass content root (`BackdropCapture` GPU path, never `setCustomBackdropCapture` CPU capture). Apply the exact parameter formulas verified against QWEA0 `ProfessionalDemoActivity.kt:869-904` + `GlassTextPrototypeView.kt:198-240` + `LiquidGlassView.kt:475-566,1322,1480-1522`. Use `GlassMaterial.REGULAR` exclusively on the 3 glass capsules (tab bar, mini-player, Now Playing capsule) and `GlassMaterial.CLEAR` on the existing five floating actions (top Search, top Settings/Menu, NP Exit, NP Lyrics, NP Music Settings) plus the Phase 5 Now Playing Like, Shuffle, and Repeat actions. Delete the reimplemented Compose glass shaders (`PLATTER_AGSL`, `LENS_AGSL`, `GLASS_BUTTON_AGSL`, `COVER_AMBIENT_AGSL`, `FEATHER_COVER_AGSL`); keep Liquidum animations, springs, icons, and switch physics completely intact around the glass boundary.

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


## 23. Redo Round — defects observed on rejected branch `arena/2e2c7682-music-player` (phone-tested 2026-12-11), re-registered for this clean round

Scope: the six defects of the 2026-12-11 redo prompt. Except the local-music permission/loading fix (salvaged separately per the prompt), the rejected branch is discarded; these entries record the OBSERVED behaviour and the REQUIRED behaviour. Causes marked "pending diagnosis" are proven or disproven in the named phase before any fix — no guessed fix ships under a root-cause claim.

### A. Coverless Now Playing flickers/tears black-and-colour while PLAYING (redo §3)

**Observed (phone):** a coverless track in Now Playing flickers/tears black-and-colour, like interference, repeatedly while PLAYING. With a cover it is fine. Paused coverless does not tear. It may be the whole page, not only the gradient.

**Required:** find and prove the root cause (line-by-line covered-vs-coverless comparison, each suspect ruled in/out with file:line evidence) before any fix; then fix ONLY the proven mechanism: one stable page, shader/backdrop/View created once and reused, no per-frame restart or re-capture, no black frame between states. Regression tests for the changed state logic. Diagnosis is written to this register before the fix; only the phone can prove the flicker is gone.

### B. Pause darkened the whole screen (redo §4)

**Observed (phone, rejected behaviour):** pause darkened the WHOLE screen at once — cover, text, icons and glass included (a full-screen dim overlay).

**Required:** only the gradient underneath changes. Its palette colours ease smoothly into dark monochrome (desaturate + darken the palette colours themselves) with an ease — never instant, never a black overlay above cover/text/icons/capsule, never removing the gradient. Resume eases the same colours back. One animated factor, fully at rest when finished; paused = no ticker, no shader work at rest.

### C. Fake generated lyrics fill the Now Playing capsule (redo §5)

**Observed:** `LyricsCatalog.linesFor` generates twelve invented stanza lines for every track (`LyricsCatalog.kt:14-41`), and the capsule top area renders them as a multi-line block.

**Required:** delete the fake/generated text. A lyric appears in the capsule top area ONLY when a real lyric for the track exists (the app's music lyrics folder / `LyricsCatalog.kt` existing mechanism, or a user-uploaded one); it appears automatically. Compact: the current line, small, single-line, never tall multi-line text filling the capsule. No lyric = no text, no placeholder.

### D. Tab-bar selection lens samples the wrong layer (redo §6)

**Observed (phone):** the selection does not load the glass and icon beneath it; it shows the list text behind the tab bar, with no refraction.

**Required:** prove the actual layer/capture tree with file:line evidence first. Then rebuild the SELECTION ONLY from liquidum's original source (pinned commit; every value cites liquidum file:line). Layer truth: layer 1 = page; layer 2 = QWEA0 glass capsule; layer 3 = crisp tab icons; layer 4 = selection lens sampling layers 2+3, NEVER raw layer-1 list text. Refraction at the rim; icon readable in light and dark theme. HARD GUARD: if the rendered QWEA0 View genuinely cannot be sampled without a fake copy, second blur system, screenshot/atlas, solid colour, or capsule-material replacement — stop and report proof + real options; a truthful stop beats another rejected selection.

### E. Scrollable library pages need Cupertino rubber-band + tab page motion (Fix 6)

**Observed:** overscroll previously existed only on Songs and was reported as a linear clamp; other tabs lacked the rubber-band. Tab changes had no page transition.

**Required:** apply the dimension-aware `c = 0.55` rubber-band on all tab/detail scrollables through one host-level nested-scroll route; accumulate unconsumed edge delta, unwind on reverse movement, spring/bounce to rest, and translate one clipped page without platform stretch/glow. Tab changes use liquidum's page fade spring and preserve every tab's scroll state; tab bar and mini-player stay fixed. See `docs/FIX6-OVERSCROLL-PAGE-TRANSITION.md` for pinned source/implementation and phone acceptance limits.

### F. Mini-player capsule press compression (redo §7b)

**Observed (rejected behaviour):** the round compressed the mini-player capsule far too much on press.

**Required:** take the press behaviour from liquidum's original source code exactly (file:line for scale and spring), applied to the capsule as one piece. If liquidum has no capsule press behaviour to copy, REMOVE press compression entirely and report that — never invent a scale. Drag keeps liquidum spring physics, clamped, springs back, fully at rest after the gesture.

## 24. Redo Round — §23 A flicker root-cause diagnosis (written before any fix)

Method: covered vs coverless code paths compared line by line; every §3 suspect ruled in/out with file:line evidence against `main` @ `8ed831b` + the salvage port. Labels: source-observed / hypothesis / test result.

**S1 — Halo shader creation / time / bass state: RULED IN as the correlation driver, not the black source.** `HaloFrameStepper` (`HaloSurface.kt:129-169`) runs at <=30 fps only while `active && isPlaying && !reduceMotion`; its tick writes `player.haloPhase`, `bassBrightnessMultiplier`, `bassEnergyNormalized` (`AudioPlaybackController.kt:391-400`), which are read in composition at the `AnimatedHaloSurface` call sites (`NowPlayingScreen.kt:202-208,272-278`) and in `MiniPlayerDisplayState` construction (`MainActivity.kt:761-763`) — a 30 fps recomposition of both layers while playing-coverless only. The shader itself is created once and cached (`HardwareShaderHost.kt:87-89`); `HALO_AGSL` output is fully procedural and opaque (`AgslShaders.kt:main()` returns `half4(outSrgb..., 1.0)`) and cannot itself emit black frames.

**S2 — Hardware-shader gate falling back and recovering: RULED OUT.** `frame2Unlocked` latches once via `postOnAnimation` (`GlassBackdrop.kt:135-140`, `HardwareShaderHost.kt:44-63`) and `HardwareShaderPolicy.hardwareObserved` latches once (`HardwareShaderGate.kt:29-50`; `reset()` is never called in production). Mode goes MATTE → RUNTIME_SHADER exactly once per process; it cannot oscillate per frame.

**S3 — QWEA0 AndroidView creation/update/re-creation: RULED OUT for re-creation, RULED IN for redundant redraw.** Factories run once per composition slot (`NowPlayingScreen.kt:520-523`, `FloatingGlassDock.kt:444-465`, `LiquidumGlassButton.kt:196-202`); QWEA0 setters are same-value idempotent (`QWEA0 LiquidGlassView.kt:780-791` `if (field === value) return`). But every `update` ends with an unconditional `glassView.invalidate()` (`NowPlayingScreen.kt:550`, `FloatingGlassDock.kt:470,679`, `LiquidumGlassButton.kt:221`), so at 30 fps recomposition every glass view redraws and each redraw live-draws the whole backdrop into its capture (see S4).

**S4 — Shared backdrop capture invalidation / multi-pass mutation of shared draw-layer state: RULED IN — THE PROVEN MECHANISM (source-observed).** `AnimatedHaloSurface` keeps two remembered `GraphicsLayer`s reused across every draw pass (`HaloSurface.kt:47-48`). `haloBaseLayer` records a pure BLACK rect (`HaloSurface.kt:68-70` `drawRect(Color.Black)`); colour exists only while `haloEffectLayer.renderEffect = fx` shades it (`HaloSurface.kt:96-106`). These layers are mutated on EVERY pass that draws the backdrop: (a) the window's draw pass records `drawLayer(haloEffectLayer)` into the ComposeView display list (`HaloSurface.kt:106`); (b) each QWEA0 glass redraw live-draws the entire `backdropContentView` into its own capture RenderNode (QWEA0 `BackdropCapture.drawContent` → `host.draw(canvas)`; `GlassLensRenderer.recordBackdrop` at `GlassLensRenderer.kt:431-447`) — which re-executes `AnimatedHaloSurface`'s draw lambda, RE-RECORDING both shared layers and REASSIGNING `renderEffect` mid-frame, after the main display list already holds a reference; (c) the fallback branch NULS the shared layer's effect (`HaloSurface.kt:111-112` `haloEffectLayer.renderEffect = null`), leaving any recorded `drawLayer` to execute the layer's un-effected content = the literal black rect. A RenderNode whose content/RenderEffect is re-recorded from within another RenderNode's recording in the same frame is the classic producer of one-frame-stale/void layer output; when that output is void, what shows is the black base rect (S5). While playing-coverless this multi-pass mutation runs at 30 fps (`onTicked = invalidateAllGlassViews()` `NowPlayingScreen.kt:162`, `GlassBackdrop.kt:117-124` + S3 update-invalidates); covered or paused, the stepper and the storm stop — matching the phone conditions exactly.

**S5 — theme/window background between frames: RULED OUT as a generator, RULED IN as the black seen.** The NP page paints `bgBase` beneath the halo (`NowPlayingScreen.kt:165-172`); it never alternates while playing, but it is near-black — so any frame where the halo layer yields nothing shows black-then-colour across the whole page ("may be the WHOLE PAGE" — the halo IS the page background).

**S6 — cover loader null/loading flipping: RULED OUT.** For coverless sources `hasArt=false`, `rememberCoverBitmap` never starts work and stays null (`CoverLoader.kt:347-361`); `showHaloBackdrop` cannot flip mid-track.

**S7 — position ticker recomposing the screen: RULED OUT.** `stepClock` writes `positionMs` at 60 fps (`MainActivity.kt:512-522`, `AudioPlaybackController.kt:369-388`), but every read is draw-phase (`NowPlayingScreen.kt:647`), a provider lambda (`NowPlayingScreen.kt:241,612`; `FloatingGlassDock.kt` `progressProvider`), or `derivedStateOf` invalidating only on value change (`NowPlayingScreen.kt:336-338,895,925-927`). Covered+playing shares this path with no tearing.

**S8 — entry transition / AnimatedVisibility: RULED OUT.** NP layers are plain `graphicsLayer { alpha = transitionProgress; translationY }` (`NowPlayingScreen.kt:165-170,364-369`) settling at 1 under the sheet spring (`MainActivity.kt:493-508`); no `AnimatedVisibility` wraps them; the phone tears repeatedly at rest.

**S9 — state written during composition/draw: RULED OUT as the black source.** Dock writes during composition (`FloatingGlassDock.kt:322-343`) stay dock-local; `AnimatedHaloSurface` writes no app state during draw.

**THE ONE MECHANISM:** S4 + S5 — the Halo's reused `GraphicsLayer` pair whose un-effected content is a pure black rect (`HaloSurface.kt:68-70`) and whose effect is mutated (reassigned at `:97`, nulled at `:112`) by every nested glass-capture pass of the backdrop each frame (30 fps only while playing-coverless). It is the only code path that (a) runs exclusively in the phone's failing condition, (b) contains a literal black fill where a frame can go black, and (c) mutates already-referenced draw state mid-frame.

**Honesty:** source-observed facts above are file:line proven; the exact HWUI execution artifact (stale/void RenderNode content) is a **hypothesis** consistent with the mechanism and the phone evidence — only the POCO X6 Pro can prove the flicker is gone. Per §3, debug-only instrumentation (never in release: gated on `ApplicationInfo.FLAG_DEBUGGABLE`) counts halo draw passes per frame, mode transitions and fallback occurrences so a phone run can confirm the pass/mutation counts match the tear rate.

**Fix scope (this round, after this entry):** only the S4/S5 mechanism — never render a black base rect (base layer carries the matte gradient), never null the shared effect in fallback, and stop redundant per-recomposition glass invalidations (S3) that multiply the nested passes; shader/backdrop/View stay created once and reused; regression tests cover the changed state logic and the source contracts. No guessed fix is shipped under a root-cause claim: the mechanism is removed so no black frame between states is possible from this path whatever HWUI does.

### §24 addendum — user hypothesis check (2026-12-11): "coverless gradient keeps retrying cover-colour extraction" — DISPROVEN, no code changed

Checked in actual source (labels: source-observed). The hypothesis predicted: cover load returns null → palette state never settles → effect re-runs → gradient switches off/on while searching for a colour that does not exist.

- **No palette extraction runs at all for coverless.** `NowPlayingScreen.kt:144-150`: `coverPalette = CoverLoader.rememberCoverPalette(coverSrc, coverBitmap != null)` — for coverless `coverBitmap` is null, so `enabled = false`; `CoverLoader.kt:363-381` then initializes palette to `null` and its `LaunchedEffect` body (`if (enabled && palette == null && source.hasArt)`) is skipped entirely. Palette settles to null once and never runs again.
- **No cover-load retry loop.** `CoverLoader.kt:347-361` (`rememberCoverBitmap`): `resolved` is a `remember(source, targetPx)` state; the `LaunchedEffect(source, targetPx)` runs exactly once per (source,targetPx) — a `LaunchedEffect` never re-executes after completing, and its keys (`source` = `remember(song.id, resolvedCoverIndex, songCoverOverrides)`, `NowPlayingScreen.kt:144`) do not change mid-track. For a synthetic coverless song `CoverSource()` has `hasArt == false` (`CoverLoader.kt:46`), so the load body is skipped and `resolved` stays null — a FINAL state, not a flapping one.
- **Even the failing-art path settles after one attempt.** A real MediaStore track with `contentUri` but no art gets `CoverSource(artUri = song.albumArtUri, fallbackContentUri = song.contentUri)` (`CoverLoader.kt:73-82`); `loadBitmap` tries once and on failure marks `missingArtCache.put(identity, true)` (`CoverLoader.kt:148`), after which `isKnownMissing` (`CoverLoader.kt:118-122`) blocks every future attempt; `invalidateCaches()` (`CoverLoader.kt:189-193`) is never called from app code. At most one transient settle (halo → gradient) can be seen when art arrives asynchronously — never a repeat loop.
- **Coverless colours are fixed constants, not searched.** The coverless path renders `AnimatedHaloSurface` with fixed `HaloConfig` colours `#ff5005` / `#dbba95` / `#d0bce1` (`DesignTokens.kt:241-243` = `docs/specs/design-tokens.json` halo colors). No cover-colour extraction or fallback-to-null exists in it.
- **No off/on switching source.** `showHaloBackdrop = showLyrics || coverBitmap == null` (`NowPlayingScreen.kt:150`) flips only if `coverBitmap` flips, which is monotonic (null → bitmap at most once) per the two bullets above. The pause/playing difference is the `HaloFrameStepper` ticker (`HaloSurface.kt`, `shouldRun = active && isPlaying && !reduceMotion`), not any cover retry.

Verdict: the hypothesis is wrong for this codebase — coverless settles exactly once. The proven S4/S5 mechanism (§24) remains the code-supported root cause. Only the POCO X6 Pro proves the flicker is gone.

## 25. Selection lens samples the wrong layer (task §6) — layer/capture tree proof + fix (redo Phase 5)

Status: layer tree proven below BEFORE the fix (redo round 2026-12-11); fix in the p5b commit. Source-observed facts; phone test confirms the final look.

**The bug (file:line):** the tab-bar selection lens (`FloatingGlassDock.kt:656` `droplet = BatterySafeLiquidGlassView`, the `CLEAR` selection droplet) is configured by `Qwea0GlassConfigs.applyTabDroplet` (`FloatingGlassDock.kt:713-720`) with `backdropSource = hosts.contentView` — the tab-icons `ComposeView` (`FloatingGlassDock.kt:125-129, 641-655`). That capture is crisp icons over TRANSPARENT pixels; wherever the capture is transparent the lens output is transparent, so the user sees straight through the lens to the page behind it — the song list text of the full-page background, with NO refraction. The lens is effectively built from Layer 1, not from the real glass/icon surfaces.

**Layer/capture tree (L1–L4, file:line):**

| Layer | What | File:line |
|---|---|---|
| **L1** — full-page background (the light or dark screen), behind EVERYTHING | `backdropContentView`, the opaque library/search/NowPlaying backdrop (the list text lives here). It is the shared backdrop source every glass view refracts. | `MainActivity.kt:228` (created), `MainActivity.kt:233-235` (the strict 3-layer comment: "Child 0: backdropContentView (opaque library/search/NowPlaying backdrop; 0 glass views)"), `MainActivity.kt:272-274` (`GlassBackdropState(...).apply { backdropView = backdropContentView }`) |
| **L2** — the whole big Now Playing QWEA0 glass capsule, the ONLY glass surface the lens may sample | `npCapsuleGlass` — the 88%-width REGULAR capsule of the Now Playing screen (its rendered glass surface is "the real glass surface") | `NowPlayingScreen.kt:556` (`BatterySafeLiquidGlassView(ctx).also { npCapsuleGlassRef = it }`), configured by `Qwea0GlassConfigs.applyRegularCapsule` (protected §3 values); composed into `glassOverlayView` via `NowPlayingGlassOverlay` (`MainActivity.kt:803-825`) |
| **L3** — crisp non-glass content ABOVE the capsule (all icons, text) | the capsule's crisp `capsuleContent` (Heart, times, Seekbar, 5 transport buttons), the artist/title header text, the three CLEAR buttons, the dock's crisp icons — everything crisp in the chrome layer, drawn over the glass surfaces | `NowPlayingScreen.kt` (`capsuleContent`, `BasicText` header blocks, `LiquidumPressIconButton` blocks), `FloatingGlassDock.kt` (`TabBarCrispContent`) — all inside `glassOverlayView` (`MainActivity.kt:717-827` `GlassChromeLayer`) |
| **L4** — the selection lens | the `CLEAR` tab-bar selection droplet (long-press/drag follow-the-finger behaviour via `TabBarPhysics`, capsule radius `cornerRadius = 999f` = half the short side) | `FloatingGlassDock.kt:656-668` (created), `FloatingGlassDock.kt:703-730` (positioned by `tabPhysics.lensRectDp`/`liftProgress`), `TabBarPhysics.kt:478-491` (lens rect, `physics.dart:818-832` mapping kept as-is) |

**Required end state (task §6):** L4 samples ONLY L2 + L3 (the `glassOverlayView` chrome layer: the capsule's real glass surface + the crisp icons/text above it), NEVER L1 (`backdropContentView`).

**§6.4 hard-guard technical proof — the QWEA0 glass View CAN be sampled into the lens (no stop needed):**
1. `GlassLensRenderer.recordBackdrop` (QWEA0 `GlassLensRenderer.kt:431-447`) records the backdrop source into the lens's own capture `RenderNode`, translating so the glass's position within the source maps correctly (`GlassLensRenderer.kt:380-384`); its comment (`GlassLensRenderer.kt:435-437`) states that self-skip and cross-level ancestor re-entrancy/loop handling all live in `BackdropCapture`.
2. `BackdropCapture.draw(canvas, source, glass)` (QWEA0 `BackdropCapture.kt:60-62`) accepts ANY canvas and any source; when the source is not an ancestor of the glass ("跨层级/跨 window 的背景来源") there is no re-entrancy risk and the whole tree draws as usual (`BackdropCapture.kt:64-70`); when the source IS an ancestor, only the glass's own branch is hidden and the rest draws (`BackdropCapture.kt:64-86`, `BackdropCapture.kt:88-113`).
3. `LiquidGlassView.draw(canvas)` (QWEA0 `LiquidGlassView.kt:1099-1104`) renders its full glass output into whatever canvas hosts it — the guards only suppress re-entrant capture (`isCapturingBackdrop`), they do not require a window canvas. A nested QWEA0 glass (L2) therefore renders its REAL surface (including its own backdrop refraction) inside the lens capture. Software canvases degrade gracefully to the linear saturation matrix (`LiquidGlassView.kt:1292-1300` comment), and the lens capture is a RenderNode recording that plays back hardware-accelerated.

⇒ Sampling L2 into L4 is supported by the pinned QWEA0 v2.0.11 capture path; the hard guard does not trigger. The lens is rebuilt with `backdropSource = glassOverlayView` (L2+L3) and its optical values from liquidum `e38c6f7f…` (every number cited in `applySelectionLens`).

§25 fix (p5b): `applySelectionLens` captures `hosts.rootGlass` (L2+L3 — capsule glass + the icon under it, `FloatingGlassDock.kt` droplet update block), never the page (L1). Optics rebuilt from liquidum `e38c6f7f…` with per-value file:line (see `Qwea0GlassHost.applySelectionLens` doc); divergences recorded in code. The settings-switch thumb lens keeps `applyTabDroplet` unchanged (DO-NOT-TOUCH toggle).

## 26. Phone verdict 2026-12-17 — Phase 0 diagnosis inventory (no app code changed)

All line references below are source observations at the Phase 0 start HEAD `845650d45cbfa200d63c9a9463e31afb78a7a4e6`. This inventory is diagnosis evidence, not a claim that a specific sound or visual artifact was reproduced in this sandbox.

### Media session / notification starting state

- `AudioPlaybackController` owns one `ExoPlayer?` and one `MediaSession?` (`app/src/main/kotlin/com/spike/glass/app/player/AudioPlaybackController.kt:142-143`). It creates the player and `MediaSession.Builder(ctx, player).build()` together at `:455-509`; MediaSession is therefore currently an in-process controller object, not a persistent playback service.
- Real MediaStore tracks use that ExoPlayer and set Media3 `MediaMetadata` title/artist/album/art URI (`AudioPlaybackController.kt:425-445`). Synthetic fallback tracks instead start the `AudioTrack` PCM worker (`:449-452,:512-557`) and do not use the MediaSession. `release()` releases both objects (`:403-410`).
- The manifest has only audio-read permissions and the launcher Activity (`app/src/main/AndroidManifest.xml:1-23`): there is no service declaration, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, or `POST_NOTIFICATIONS` permission. No `MediaSessionService`, playback notification service, or notification permission request exists under `app/src` (source search at Phase 0).
- Diagnosis: the code has a MediaSession object for the real-track path but lacks the Media3 foreground-service/notification route; synthetic fallback is not attached to it. This is sufficient to explain why the app has no managed playback notification/lock-screen control surface. Service lifecycle, Android 13+ permission, notification artwork/progress, and external-control synchronization remain Phase 1 work.

### Search state, grouping, scroll, and return ownership

- Search overlay owns `rememberTextFieldState()` locally at `ui/ChromeAndSettingsOverlays.kt:221-222`; its `LazyColumn` has no hoisted `LazyListState` (`:349-352`). There is no `rememberLazyListState` or search-state holder in the current app source.
- Search results are presently emitted in the order Artists (`:353-381`), Albums (`:383-411`), Playlists (`:413-435`), then Songs (`:438-455`), opposite the requested Songs → Albums → Artists order. Empty-query quick songs are retained; playlist results are also included. The source filters and result keying are at `:224-247`.
- `MusicPlayerAppState` owns only `searchOpen`, not query or scroll state (`MainActivity.kt:116-123`). The underlying library/search content is only composed while `npProgress < 0.99f` (`MainActivity.kt:589-699`); Now Playing is a separate layer above it (`:702-713`). Search local state can therefore be removed from composition when Now Playing reaches its open endpoint. Back priority currently handles search before `nowPlayingOpen` (`MainActivity.kt:838-860`).
- Diagnosis: grouping/order and exact search restoration are not implemented. Search state and list position need an owner above the overlay/Now Playing composition boundary; phone verification is still required for actual scroll restoration.

### Now Playing morph and drag

- `MusicPlayerAppState` owns `Animatable(0f)` (`MainActivity.kt:132`). `BackdropCoordinatorAndContent` targets it from `nowPlayingOpen` and animates show/dismiss with a spring; current values are damping `0.96`, stiffness `327.6` entering and `560` exiting, scaled by the chosen motion style (`MainActivity.kt:511-530`). These are current implementation values, not approval for new values.
- Backdrop and chrome layers each currently use bottom translation plus alpha keyed to the same progress (`NowPlayingScreen.kt:198-205,427-436`). Exit button sets `nowPlayingOpen = false` (`:454-462`, wired `MainActivity.kt:815`); the system Back handler sets it false only after earlier modal/search conditions (`MainActivity.kt:838-860`).
- Pointer handling on the Now Playing capsule is Liquidum press physics (`NowPlayingScreen.kt:519-541`); the seek bar also owns its own interaction. No drag-to-dismiss detector is attached to the empty background/gradient area. No drag fraction feeds backdrop blur. The current opening is a shared progress-driven layer transition, not a mini-capsule geometry morph; no pointer-velocity threshold path exists.
- Diagnosis: the requested page/capsule morph, empty-area-only downward drag, direct blur-vs-drag relationship, 15% threshold, and velocity dismissal are absent. Whether the existing shared-backdrop pipeline can produce the requested revealed-background blur without a second pass must be proved before implementation; no fallback gray overlay is approved.

### Pitch/speed chain and evidence limits

- Real-track chain: ExoPlayer's renderer factory adds the app's `EqAndBassAudioProcessor` to `DefaultAudioSink` and disables audio-output playback-parameter handling (`AudioPlaybackController.kt:455-481,459-470`). That processor accepts decoded PCM16 only, retains the input sample rate/channel count and rebuilds per-channel EQ processors at that rate (`EqAndBassAudioProcessor.kt:51-68`), then applies EQ and hands samples onward (`:70-113`). The controller supplies `PlaybackParameters(speed, pitch)` on start/resume and on every setter call (`AudioPlaybackController.kt:238-239,318-325,430-443`); parameter changes are assigned directly, with no app-level ramp/smoothing state.
- The settings/UI path currently uses both values as continuous ratios in `0.5..2.0` (`PrefsStore.kt:117-118,173-178`); settings steppers change by `0.05` (`ChromeAndSettingsOverlays.kt:779-797`). Pitch is not currently expressed as semitones and no `2^(n/12)` mapping is present. Track playback parameters are also used in the synthetic fallback: its own PCM generator multiplies oscillator frequencies by `pitch` and advances musical time by `speed` (`AudioPlaybackController.kt:575-612`); that is not a real-media time-stretcher.
- The EQ implementation allows up to ±12 dB and clamps output samples to `[-0.98,0.98]` after processing (`design/src/main/kotlin/com/spike/glass/design/player/PlaybackMath.kt:129-170`); the Media3 bridge then converts to signed 16-bit PCM with integer saturation (`EqAndBassAudioProcessor.kt:105-111`). This establishes a clipping/saturation point under EQ boost, but does not establish that EQ clipping caused the user's report or occurred during the phone test.
- Source evidence establishes a direct, unsmoothed app-level parameter assignment and ratio-based pitch UI; it does NOT by itself prove the perceptual root cause of “harsh and dirty,” the exact Media3 Sonic behavior for the pinned version, sample-by-sample clipping during the user's settings, latency, or CPU cost. Those must be established against Media3 1.11.1 official/pinned source and measured signals before any audio fix or optimization claim. No audio quality or performance result is claimed here.

### Gradient-surface inventory and phase ownership

| Surface | Current implementation / owner | Animation clock / phase |
|---|---|---|
| Now Playing cover-palette background | Static Compose vertical `Brush` from extracted palette (`NowPlayingScreen.kt:207-227`). | No gradient animation clock. Palette changes with track/artwork. |
| Now Playing top/bottom scrim | Static vertical Compose `Brush` (`NowPlayingScreen.kt:240-255`). | None. |
| Now Playing lyrics backdrop | `AnimatedHaloSurface` (`NowPlayingScreen.kt:229-237,306-318`) with `HaloConfig`/AGSL; pause factor affects colors. | Reads `player.haloPhase`; `HaloFrameStepper` runs only when active, playing, foreground, and motion allowed (`HaloSurface.kt:223-259`; NP call `NowPlayingScreen.kt:185-190`). |
| Mini-player coverless artwork circle | `AnimatedHaloSurface` (`FloatingGlassDock.kt:499-520`). | Same `player.haloPhase`; `MainActivity.kt:730-739` activates the mini stepper only when mounted, coverless and foreground. `AudioPlaybackController.selectIndexAndPlay` reseeds phase on a new song ID (`:412-419`), so this is not continuous across track changes. Pause stops the stepper immediately; it does not ease the speed factor. |
| Coverless song/album artwork thumbnails | Static song-seeded `Brush.linearGradient` in `SongArtworkBox` (`LibraryScreens.kt:1610-1651`), based on `CoverLoader.coverlessGradient`. | None. |
| Coverless artist portrait | Static `Brush.linearGradient` for artist rows (`LibraryScreens.kt:867-908`). | None. |
| Shared Halo shader and matte fallback | `AnimatedHaloSurface` plus `HaloBrushCache` (`HaloSurface.kt:44-76,128-215`); this is shared by the two animated contexts above, not an additional independent gradient surface. | AGSL phase is `player.haloPhase`; `uSpeed` comes from `HaloConfig` (`HaloSurface.kt:173-184`). Cache regenerates radial brushes when dimensions or pause factor change. |

Phase 7 now provides separately persisted settings for the three animated Halo contexts (Now Playing coverless backdrop, Now Playing lyrics/coverless artwork, mini-player circle), plus independent static cover-palette, Now Playing scrim, song/album placeholder, and artist placeholder sections. Halo controls target only uniforms actually mapped by `HardwareShaderHost`; render size, live phase, and config-only/unmapped camera/audio values are not presented as editable uniforms. Static brushes have their own color, stop, alpha/mix, and supported geometry controls rather than invented Halo shader parameters. See `BUILD_CHECKLIST.md` Phase 7 for the per-surface inventory, ranges/increments, omissions, and current verification limitations.

### Existing glass button boundary

- `LiquidumGlassButton` is the existing QWEA0 CLEAR low-blur circular/capsule glass component (`glass/LiquidumGlassButton.kt:47-64`), and its header explicitly reserves it for Search, Menu/Settings, Now Playing Exit, Lyrics, and Music Settings; other icons use `LiquidumPressIconButton` (`:50-52`). It sets a minimum target from `DesignTokens.MIN_TOUCH_TARGET_DP` (`:125-132`) and runs the shared Liquidum press physics/ticker (`:76-120`).
- This is the identified implementation to reuse for the three explicitly approved like/shuffle/repeat discs. The shared backdrop is read through `LocalGlassBackdrop` and passed to the QWEA0 clear material (`:65-66,207-225`); no per-button capture should be introduced.

### Phase 0 conclusion

No app code changed during this inventory. The exact perceptual audio root cause and whether revealed-background blur can be composed from the existing shared capture remain unresolved questions, not grounds for guessed fixes. Phase 1 must use official documentation for the pinned Media3 version and extend the existing controller/player rather than adding a second playback engine.

## 27. Phone verdict 2026-12-17 — Phase 3 preflight and audio lifecycle spec

### Now Playing transform / blur pipeline diagnosis (before Phase 3 app edits)

- The window uses exactly three full-size sibling ComposeViews: `backdropContentView` (opaque content), `glassOverlayView` (QWEA0 glass), and `modalOverlayView` (`MainActivity.kt:256-263`). `GlassBackdropState` stores one `backdropView` and registers existing glass views for invalidation (`glass/GlassBackdrop.kt:28-47,83-104,117-133`).
- Now Playing page backdrop currently changes only alpha and vertical translation at `NowPlayingScreen.kt:198-205`; its header/capsule/control overlay has a separate full-screen translation/alpha root at `NowPlayingScreen.kt:427-438`. The screen progress is driven by one `Animatable` / spring in `MainActivity.kt:550-570`. No drag-to-dismiss callback or page blur parameter is present in these paths (search across `NowPlayingScreen.kt`, `MainActivity.kt`, and `GlassBackdrop.kt`).
- QWEA0 blur exists on an individual material `BatterySafeLiquidGlassView` configured by `Qwea0GlassHost.applyRegularCapsule` (`:83-113`); this blurs only the material's captured backdrop, not the entire revealed library. No shared page-level blur/render effect exists in `GlassBackdropState` (`:33-145`).
- **Initial constraint finding and updated authorization:** the existing capture is QWEA0 per-material and cannot blur the whole revealed page (`Qwea0GlassHost.kt:83-113`); no page-level effect exists in the shared capture owner (`GlassBackdrop.kt:33-145`). On 2026-12-17 the user explicitly authorized a narrow exception: first reuse the existing shared capture if technically possible; otherwise add exactly one full-page blur pass for Now Playing only, active during drag/morph and removed at rest. No per-button/per-surface passes, gray overlay, or changes to the QWEA0 blur split. The implementation is to be isolated in its own revertible commit. This authorizes a single page-level Compose blur effect on the underlying library content, not a second QWEA0 capture. If device testing reports visible jank, stop/rollback this piece and report measured evidence; no performance claim can be made without phone measurement.

### Mandatory audio/session specification completed before Now Playing work

- **Playback ownership/lifecycle:** one service-owned `ExoPlayer` + `MediaSession` in `PlaybackSessionService.kt`; `AudioPlaybackController` binds with a `MediaController`, mirrors UI/queue state and does not own the service player (`AudioPlaybackController.kt:49-57,489-610`). Media3 1.11.1 source pin: AndroidX media tag `1.11.1`, commit `8c6678b657ede1e7883fc164ef73ed483c7796c3` (Phase 1 source table in `BUILD_CHECKLIST.md`). Service configures an `EqAndBassAudioProcessor` in its audio sink (`PlaybackSessionService.kt:36-55`); synthetic fallback is also a session DataSource; local MediaStore URIs use Android's default source. No screen may instantiate another player.
- **Processing chain and pitch/speed limitation:** decoded PCM16 → `EqAndBassAudioProcessor` (rebuilds per-channel `FiveBandEqProcessor` for input format and pushes mono samples to bass tracker) → output buffer (`EqAndBassAudioProcessor.kt:51-111`). Controller sets `PlaybackParameters(speed, pitch)` when connecting/resuming and directly on setters (`AudioPlaybackController.kt:338-350,565-602`); settings clamp both ratios to `0.5..2.0` (`PrefsStore.kt:117-120`); the implementation has no app-level ramp or semitone mapping. This is a diagnosis only; “harsh/dirty” cause and time-stretch quality remain unmeasured.
- **Cover bitmap limits:** `CoverLoader` caches up to 48 decoded bitmaps, 256 missing-art identities, and 32 palettes (`data/CoverLoader.kt:37-39`). Bitmap buckets are 128/256/768 px (`:193-197`); Now Playing requests 768 px (`ui/NowPlayingScreen.kt:159`) and mini-player uses 160 px (`MainActivity.kt:783`); notification artwork is bounded by Media3 `SizeLimitedBitmapLoader` to platform size per the pinned provider source (Phase 1). Loading is moved to `Dispatchers.IO` (`CoverLoader.kt:344-360`). Do not increase cache limits or create per-frame bitmaps during visual work.
- **Library and persistence:** real tracks are scanned from `MediaStore` (`data/LocalMusicRepository.kt:47-85`); scan result is held in `MusicPlayerAppState.localSnapshot` and rescanned at app start/permission or explicit rescan (`MainActivity.kt:101-124,536-548`), not serialized as a library snapshot. User settings, playlists, favorites, and audio preferences persist in `PrefsStore`/SharedPreferences (`data/PrefsStore.kt:1-42,44-60,108-128`). Playback queue and current position remain in the foreground service's in-memory player/session; no cross-process queue persistence is present. Keep that boundary explicit; no persistence redesign is authorized by Phase 3.

### Phase 3 implementation follow-up — completed in code, phone acceptance pending

- Commit `fbcc0f49b2e7e9a6bae2f044ed77bd2f7ec06f65` completes the follow-up requested after the historical implementation: `FloatingGlassDock.kt` reports the mini-player bounds in window coordinates; `NowPlayingScreen.kt` converts those to its root and animates the backdrop scale, translation, alpha, and rounded clipping from the capsule geometry to the full page. Central artwork/lyrics-stage bounds are reported for gesture exclusion.
- `NowPlayingDragBlur.kt` now maps remaining page progress linearly to a bounded radius (`16dp * progress` by default). The shared library layer receives the one cached blur node only during active downward drag or close morph; the open resting state and the closed resting state are unblurred. For the close direction, progress falls with the page, so blur decreases monotonically to clear. `NowPlayingDragBlurTest.kt` samples a sequence of increasing drag fractions and verifies every adjacent blur value is non-increasing, bounded by 16dp, with a near-full blur at a 2% drag and zero at full departure.
- Drag recognition is no longer restricted to 6%-width gutters. It can begin in eligible empty gradient areas at any horizontal position; it rejects the top and bottom control-safe bands, requires an unconsumed pointer down, and rejects points inside the measured central artwork/lyrics bounds. Seekbar and bottom controls are inside the excluded bottom band. Existing distance/fling thresholds remain `15%` of page height and `900dp/s`.
- Automated evidence: `scripts/check-pitfalls.sh 3` passed (20 checks); `git diff --check` passed. Push build `50103826523`, push tests `50103826719`, dispatch build `50104532456`, and dispatch tests `50104528380` all succeeded. The local checkout has no Gradle wrapper and no installed `gradle`; compilation and unit tests were run by GitHub Actions. No phone test, frame-time capture, or jank measurement has been performed; green CI is not phone acceptance.

## 28. Pitch control granularity, finite bounds, and independent speed/pitch state

**Observed risk:** The audio controls exposed pitch as arbitrary 0.05x ratio nudges, which are not equal musical intervals, and settings/controller clamps used `coerceIn` directly so a corrupt non-finite persisted float could remain non-finite. Perceptual time-stretch quality is not measured by these controls or source-level checks.

**Prevention/guard:** `PlaybackRateMath` is the single finite-safe ratio boundary (`0.5x..2.0x`, invalid values return neutral `1.0x`) and maps pitch to equal-tempered semitones (`−12..+12`, 1-semitone increments, `0 st` reset). Speed remains its separate `0.05x` ratio step. Now Playing and Settings use the same pitch mapping; `AudioPlaybackController` continues applying `PlaybackParameters(speed, pitch)` without multiplying the controls together, and `PrefsStore` clamps on load and save. `PlaybackAndLibraryMathTest` covers all 25 semitone offsets, boundary ratios, step directions, invalid values, and source wiring. CI build and unit tests passed at `fcbf61262ac2e34f6bfbc9db77f40787706f5405`; phase pitfalls check passed (20 checks). This establishes math, bounds, and wiring only—not the audible quality of Media3 time stretching or device playback. No phone listening/measurement has occurred.

## 29. Now Playing Like, Shuffle, and Repeat material consistency

**Observed risk:** These three stateful Now Playing actions were still rendered as ordinary crisp press buttons even though the requested control phase calls for circular `CLEAR` glass; this left them as exceptions to the floating CLEAR action material. The capsule transport controls Previous, Play/Pause, and Next are intentionally still crisp press icons.

**Prevention/guard:** Render Like, Shuffle, and Repeat through the existing `LiquidumGlassButton` (QWEA0 `CLEAR`) at 48dp, preserving their state-specific icon tint and callbacks. They reuse the existing sibling `backdropContentView` source and do not add any per-button capture or shader. The source-contract assertion in `NowPlayingAndHaloTest.phaseFiveActionsUseCircularClearGlassWithoutReplacingCoreTransport` checks the six CLEAR buttons inside Now Playing (Exit, Like, Shuffle, Repeat, Lyrics, Settings) and that shuffle/repeat callbacks remain. CI build `50108519735`, tests `50108519787`, and `scripts/check-pitfalls.sh 5` passed. No phone visual/refraction or performance measurement was performed.

## 30. Pause/resume gradient color continuity under invalid progress

**Observed risk:** A non-finite pause factor could poison the ARGB channel interpolation; the pause/resume easing already retargets one shared factor, but there was no sample-by-sample test guarding palette continuity at its endpoints.

**Prevention/guard:** `PauseColorMath.monoDarkenArgb` treats non-finite factors as identity and clamps finite factors to `[0,1]`. The three cover-palette stops continue to receive the same single animated pause factor before the one vertical gradient draw; no pause overlay or cover/art mutation is introduced. `PauseAndRealLyricsTest` verifies finite monotonic darkening, non-finite identity, exact start/end values, ≤4 channel levels per 1% factor step across pause and reverse playback, and all three gradient stops wired to the shared factor. At commit `3a1cd85c13c30c83a2d9e55f5661961eafd8cbfa`, push build `50109504070`, tests `50109504725`, and all 24 available pitfalls checks passed. No device screenshot/colorimeter/frame measurement was performed.

## 31. Fix 2 follow-up — continuous speed ruler and pitch-range/audio-route revision

The earlier §28 record remains historical for the previous `−12..+12` pitch and `0.05x` speed stepper controls; Fix 2 supersedes those settings. Current implementation uses a 0.25–1.75x continuous Prismal-source ruler, 0.01x ruler ticks with continuous pointer mapping, token colors, and a QWEA0 CLEAR value bubble. Pitch is now −24..+24 semitones (ratio 0.25–4.0), while speed/pitch use separate finite-safe clamps and remain independent. Shared controls are present in the drawer and both Now Playing audio settings surfaces.

**Audio-path finding:** pre-fix `PlaybackSessionService.kt` explicitly set `setEnableAudioOutputPlaybackParameters(false)`, forcing PCM speed/pitch through Media3's Sonic audio processor path; see `docs/FIX2-PITCH-SPEED-NOTES.md` for pinned Media3 1.11.1 source evidence. Fix 2 enables the output playback-parameter path while keeping float output disabled and the custom PCM16 EQ processor attached. This is a source-grounded route change, not proof that it caused or fixes the reported POCO X6 Pro hang. Device verification of the original ±4 hang, pitch extremes, audio audibility, and speed remains pending the user's phone test.

No new player or dependency was added. Fix 2 commits `2ca7c23` and `eeed31f` are pushed; `git diff --check` and Phase 4 pitfalls checks passed. Final-head CI passed: build [50167980078](https://github.com/thematuuuu-netizen/music-player/actions/runs/50167980078), design tests [50167980232](https://github.com/thematuuuu-netizen/music-player/actions/runs/50167980232). Phone acceptance remains pending.

## 32. Fix 3 — coverless mini-player phase reseeding removed

Previously `selectIndexAndPlay` assigned a song-ID-derived seed into the shared `haloPhase`, causing a discrete phase/color jump on track changes. The same phase was already read by the mini-player and Now Playing surfaces; the gap was reseeding and immediate stop on pause. Fix 3 removes track-selection phase assignment, introduces pure exponential velocity decay to rest on pause, and keeps the Halo frame ticker mounted only for an eligible visible Halo. `docs/FIX3-HALO-CONTINUITY.md` records the source contract and acceptance boundary. Phone visual continuity (including through a covered track) and pause/resume feel remain unverified until user testing.
