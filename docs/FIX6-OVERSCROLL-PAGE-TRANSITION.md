# Fix 6 — all-tab rubber-band and page transition

## Source inspected

- `slanos/compose-cupertino`, exact inspected commit `a99ee52ec0a5f7827bdf2a6fa5fa1a2b1a2fb667`.
- File: `example/composeApp/src/commonMain/kotlin/CupertinoOverscrollEffect.kt`.
- Relevant line ranges read: `70-149` (effect state, visible offset, source mapping); `155-249` (edge-delta accumulation, reverse unwind, drag/fling dispatch); `251-264,323-397` (fling and spring handoff); `399-431` (RTL sign, dimension-aware rubber band, coefficient 0.55).
- Liquidum page-transition source already inspected at pinned commit `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66`: `lib/src/tab_bar/minimize.dart:36-40` (fade spring response 0.255/damping 0.86 and UIKit outgoing blur radius 4pt).

## Implementation

A single `SongListOverScrollState` now sits at `LibraryScreenHost`, above every tab and detail route; the previous Songs-only connection/translation was removed. It receives only unconsumed scroll deltas, lets reverse drag unwind the stored pull before content movement, applies the source rubber-band function `sign(v) * (1 - 1/(abs(v)*0.55/dimension + 1))*dimension`, and translates the library host as one clipped piece. It handles horizontal and vertical delta axes, uses a low-bouncy 400-stiffness spring when release follows a fling, and a critical 200-stiffness spring to settle. The built-in Compose overscroll factory is set to null for this subtree, so it does not layer Android stretch/glow over the Cupertino response. Source is adapted through the existing `NestedScrollConnection` integration; no dependency is added.

`LibraryScreenHost` now uses `AnimatedContent` for tab/detail page changes. The page content gets a subtle direction-aware slide (1/40 of the viewport), 0.985 incoming scale and fade on the pinned 0.255/0.86 spring (Compose stiffness 610 approximates that response). The tab bar and mini-player are siblings outside this host, so they do not move or re-animate. `rememberSaveableStateHolder` stores each tab/detail page under a stable key, retaining `LazyListState` when switching away and back.

Page blur is omitted. There is no existing pre-blurred page cache; the library content is a live LazyColumn/LazyRow/grid with artwork and multiple row surfaces. Applying an animated RenderEffect to the full page would add a full-page offscreen blur path during transition. The prompt explicitly permits alpha/scale-only when that is too expensive; no frame-time or phone performance is claimed, and the visual blur difference remains for device review.

## Verification boundary

Design source-contract tests assert host-level coverage, no default overscroll factory, the source coefficient/spring values, page-transition spring, and saveable per-page state. `git diff --check` and Phase 5 pitfalls passed for the correction commit `05f50b1d52bd2de1dd0662e893bda57d5b57369f`. The first Fix 6 CI runs exposed an `IntOffset` slide-spec mismatch, a missing `mutableStateOf` import, and a brittle source assertion expecting a literal settle spring assignment; each was corrected. On final Fix 6 head `05f50b1d52bd2de1dd0662e893bda57d5b57369f`, [design tests passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50177780946) and [APK build passed](https://github.com/thematuuuu-netizen/music-player/actions/runs/50177781057). No device test was run; edge fling bounce, transition feel, and scroll restoration require the user's phone acceptance.
