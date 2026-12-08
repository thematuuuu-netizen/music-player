package com.spike.glass.app

/**
 * Liquidum source map for the rebuild. Sole glass/button/motion reference:
 * `mohamedalsamrai/liquidum` MIT commit `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66`.
 * Lengths are carried as logical dp in Compose; dp-to-pixel conversion belongs at
 * one draw boundary (user brief §3.13(e), not a Liquidum value).
 *
 * | Concern | Adopted Liquidum value/mechanism | Source at the pinned commit |
 * |---|---|---|
 * | Tab capsule | 62pt bar / 54pt row / 4pt inset; full allowed width at 4+ tabs; six-tab overlap is 33pt total; 21pt side/bottom margin adjusted for system insets. | `lib/src/tab_bar/tab_bar.dart:32-37,153-159`; `lib/src/tab_bar/physics.dart:67-88,114-127`; `lib/src/tab_scaffold.dart:239-251,446-458` |
 * | Tab content | 26pt icon, center 24pt below top; optional 10pt label at 38.7pt (labels default off by user brief §5). | `lib/src/tab_bar/tab_content.dart:64-74,108-118,194-228` |
 * | Capsule shape | Capsule corner radius = half the short side; frost clips 2px inside that outline. | `shaders/glass_material.glsl:20-25,73-90`; `lib/src/tab_bar/tab_bar.dart:2118-2136` |
 * | Platter frost | Heavy blur sigma 2.9pt; Reduce Transparency sigma 20pt with no light pass; inset 2px. Platter refraction 49.6pt / 15.5pt high; light frost sigma 0.46pt, half at edge to zero at 31pt with ramp 0.72. | `lib/src/tab_bar/tab_bar.dart:2101-2120`; `shaders/backdrop.frag:89-104,565-569` |
 * | Clear lens | Warp 9pt / 36pt high; inner refraction 17.5pt / 7pt high; dispersion fades over 14pt; material fade 4x lift; SDR tone 0.97; lens shadow strength 0.1086. | `shaders/lens_material.glsl:16-39,49-51`; `shaders/backdrop.frag:523-539`; `lib/src/lens/lens.dart:122-127` |
 * | Glass light | Rec.709 luma (0.2126, 0.7152, 0.0722); 1pt rim; platter rim curvature 0.7 and shadow (8,16.4,0.85)pt / reach 39.06pt; lens rim curvature 0.8 and shadow (7,5.49,0.05)pt / reach 9.21pt. | `shaders/glass_material.glsl:8-16,182-211`; `shaders/backdrop.frag:118-138`; `shaders/lens_material.glsl:41-57` |
 * | Adaptive colors | Luma thresholds 0.210/0.492 (light) and 0.584/0.867 (dark), 1/32 steps; color spring 0.5s and pill spring 0.24s. Contrast chroma 0.8/1.1; Reduce Transparency 0.9/1.1 with no refraction. Face/fill/shadow/rim/symbol matrices follow Liquidum's formulas; default selected tint is dynamic system blue. | `lib/src/tab_bar/appearance.dart:5-16,47-51,101-103,169-204,223-288,300-343`; `lib/src/tab_bar/style.dart:18-33` |
 * | Selection motion | Bar swell 1.0355; rise spring 541.54208/29.088821, release 304.61742/20.943951; catch-up 0.405s/0.85 after 24ms; lens lift after 15ms on 631.654682/50.265482, 0.22s quick-tap hang, bounds +8pt/side. | `lib/src/tab_bar/physics.dart:181-199,220-233,267-295,816-830` |
 * | Lens flex | Gain 0.0173, velocity smoothing 0.02s, state limit ±0.46, x scale gain 0.6, drift −0.16 × lens width; response 0.314s / damping 1.15. | `lib/src/lens/lens_flex.dart:31-44,49-70,89-118` |
 * | Tab press | Rise 0.181s/0.865, fall 0.499s/1, spread 0.53s/0.96; glow 93pt diameter, sigma 46.5pt, peak alpha 0.2845. | `lib/src/tab_bar/physics.dart:304-334,798-814` |
 * | Glass buttons | Large button 50.33pt high with 22pt icon; press rise 0.095s/1, fall 0.499s/1, spread 0.53s/0.96; drag stretch ≤0.1 and drift 0.025pt/pt capped at 3pt. The ≥48dp hit target is user brief §5. | `lib/src/glass_button.dart:8-20,139-147`; `lib/src/glass_press.dart:74-86,191-209` |
 * | Settings switch | Track 63×28pt, thumb 37×24pt, lifted lens 58×38.33pt, rubber-band 0.31; travel 452/44.8, sweep 49/14, lift 800/31, unlift 209/19.5, tap lift 0.15s; source light/dark track colors and disabled alpha 0.5. | `lib/src/controls/switch.dart:53-93` |
 * | Small lens | `LensOptics.small(38.33)`: inner h/2 by 0.18h; blur 1.25pt fading by 10pt; shadow 1.8×bar; face black 0.1, saturation 1.11, no top shade; rim 0.43 / shade 0.49; warp 9pt; dispersion h/70. | `lib/src/lens/lens.dart:83-120` |
 * | Capture / idle | One shared bar+lens capture; snapshots are shared and at most once per drawn frame; luma sampling is frame-driven, throttled to 50ms while drawing; animation ticker stops when settled. | `lib/src/tab_bar/tab_bar.dart:308-332,1240-1244,2012-2040`; `lib/src/glass_backdrop.dart:44-68,196-230`; `lib/src/frame_sampler.dart:6-13,42-73` |
 *
 * Reference-only, not app values: Liquidum's scroll-edge mask sigma 18pt / blur
 * 1.72pt and bar-minimize turn 8pt are not Android fling-decay values and are
 * not used to move library content under the status bar (`lib/src/bars/scroll_edge.dart:35-42`;
 * `lib/src/tab_scaffold.dart:362-393`; user brief §5:327-334).
 *
 * User-only, not Liquidum values: the separate mini-player's ~64dp shell,
 * 48–56dp artwork, 7dp gap, ~92% target width, Halo settings and app palettes
 * come from brief §§5–6. Liquidum's accessory is 8pt above its bar
 * (`lib/src/tab_scaffold.dart:253-256`); that accessory layout is not used.
 * The brief's static crisp icons/no-atlas rule (§5) overrides Liquidum's
 * selected-content atlas (`lib/src/tab_bar/tab_bar.dart:2021-2037,2461-2520`).
 * Liquidum's showcase toggles heart state and opens a Share menu, not a
 * dedicated like/share bounce (`example/lib/showcase/studio.dart:147-177`).
 * Its page-transition constants morph navigation-bar platters, not a full
 * Now Playing route; it defines no Android fling-decay law
 * (`lib/src/bars/transition.dart:31-80`). Do not invent Liquidum values for
 * those behaviors; record any Compose/Android divergence when implemented.
 */
internal object LiquidumSourceMap {}
