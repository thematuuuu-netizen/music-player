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
