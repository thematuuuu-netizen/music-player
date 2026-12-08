# PHASE REPORTS — MUSIC PLAYER glass spike

Per-phase reports in the fixed format required by the master prompt:
files changed; branch/HEAD receipt; what was built; measurements or
screenshots; what the evidence does NOT prove; CI run link (or the plain
reason dispatch failed); next smallest step. Claims are labelled as claims.
Reference-repo demo numbers are never presented as our measurements.

Audit list = the 13 items under “Mandatory audit after EVERY phase”. Each
gets pass / fail / not-applicable with the evidence that proves it.

Branch for the whole session: `arena/0ba8fb49-music-player`, based on
`main@75318cd` and fast-forwarded to contain the verified HEAD
`9cac06bf543396c61230b54cab2b63dde392a4db` (receipt in `BUILD_CHECKLIST.md`).

---

## Phase 1 — design tokens + debug showcase

**Files changed**
- `app/.../theme/AppTokens.kt` (new): spacing 2/4/6/8/12/16/20/24/32/40,
  `minTouch = 48 dp`, radius 6/10/12/20, `contentMaxWidth = 700 dp`,
  three viewports (320×640, 407×904, 412×1000), `concentric(outer, padding)`.
- `app/.../theme/AppTheme.kt`: one accent (`#FA243C`), light + dark `AppLook`,
  type scale (largeTitle 34 → tabLabel 10), `ProvideLook` for the showcase.
- `docs/design-tokens.md` (new): the token table and the “no literal dp in a
  screen” rule.
- `app/src/debug/.../showcase/ShowcaseActivity.kt`, `ShowcaseScreen.kt`:
  debug-only showcase; sections for tokens, components, viewport sizes,
  playback states and empty/lyrics states, now rendered **twice** (dark, light).

**Receipt**: commits `1051bce` … `a768569` on `arena/0ba8fb49-music-player`.

**What was built**: the token layer every later phase consumes, and a
debug-only surface that shows each component in light and dark, with and
without cover art, at three viewport widths.

**Measurements**: tokens are exact by construction (`AppTokens`); the
showcase renders at 320 / 407 / 412 dp widths. No screenshots of a physical
device exist for this phase.

**What the evidence does NOT prove**: that the type scale *looks* right on the
POCO X6 Pro; the showcase proves compilation and the token values only. There
is no golden-image test.

**Audit (13 items)**
1. One shared backdrop capture — **pass**: token phase adds no capture.
2. No raster/atlas/per-frame bitmap — **pass**: none added.
3. No allocations in draw/gesture hot paths — **pass**: no draw code added.
4. No ticker at rest — **pass**: `ShowcaseActivity` has no animation loop.
5. No animation state read in composition — **n/a** this phase.
6. No GPU waste — **n/a** this phase.
7. No dirty code / magic dp in screens — **pass (after fix)**: 38 raw `dp`
   literals existed across `ui/*.kt` at Phase 1 (sizes: tiles, bars,
   switch, glyphs). They were folded into named `AppTokens` geometry
   (`barHeight`, `rowHeight`, `songRowHeight`, `rowArtwork`, `smallArtwork`,
   `glyph`, `switch*`, `shelfTile`, `artistAvatar`, `detailArtMax`,
   `gridMin`) in commit `ef13d71`/`8070a02`; `grep` for a literal `dp` in
   `ui/*.kt` now returns zero hits outside token definitions.
8. No banned patterns — **pass**.
9. Tests/build pass — **pass**: build-spike + test-design green at `1051bce`
   after the `7a8bb2f` fix.
10–13 (glass-specific items) — **n/a** this phase.

**CI**: `7a8bb2f` → build run 48052930461, test run 48052930383 (both green).

**Next smallest step**: derive the dock from the prototype measurements.

---

## Phase 2 — dock capsules, selection lens, labels migration

**Files changed**: `ui/dock/{GlassDock,MiniPlayer,TabBar}.kt`,
`settings/SettingsRepository.kt`, `GlassSpikeApp.kt`,
`design/.../selection/TabSelection.kt`, `docs/liquidum-selection-values.md`.

**Receipt**: commits `7a8bb2f`, `b226c06` on the session branch.

**What was built**
- Two floating capsules: mini-player above (56 dp), tab capsule below
  (56 dp), gap 7 dp, total content height 119 dp.
- Widths as viewport fractions taken from the prototype: tab bar 0.698,
  mini 0.818 of the viewport, both centred, padding h = 8 dp.
- Five tabs, Songs centred, icon-only by default.
- Selection: liquidum lens + platter swell (`platterSwell` ←
  `physics.platterScale`, applied in `graphicsLayer`), drag along the bar.
- Labels default **off** with an explicit one-shot migration
  (`DEFAULT_SHOW_TAB_LABELS = false`, `LABELS_MIGRATION_VERSION = 2`,
  `SettingsRepository.migrate()` writing once via the `MIGRATIONS` key).
- Settings moved behind the top-left hamburger drawer.

**Measurements**: capsule fractions are exactly 0.698 / 0.818 (asserted in
code, not measured on the phone). Gap 7 dp, both capsules 56 dp.

**What the evidence does NOT prove**: that the QWEA0 capsule material blurs
the list text behind it *on the device* (CI compiles; it cannot read pixels),
and that the pill reads as proportionate to the eye. Both need the user's
screenshot verdict.

**Audit (13 items)**
1. One shared capture — **pass**: single `backend.glassSource()` in
   `GlassSpikeApp.kt:97`, forwarded to the dock; no second capture exists.
2. No raster tricks / atlas per frame — **pass**: the atlas is a
   `rememberGraphicsLayer` recorded only when `rowSize/showLabels/dark`
   change (`TabBar.kt:145`), not per frame.
3. No allocations in hot paths — **pass by inspection** of the drag path
   (`TabSelection.sync()` writes into preallocated members).
4. No ticker at rest — **pass**: no `rememberInfiniteTransition`; the lens
   only animates while pressed/dragging/settling.
5. No animation read that recomposes — **pass**: swell and lens read inside
   `graphicsLayer` / `drawBehind`.
6. No GPU waste — **pass**: the glow paint is created once and only its
   `maskFilter` is rebuilt when sigma changes by > 0.01 (`TabBar.kt:262`).
7. Magic dp — **partial**: dock uses tokens; `TabBar`/`TabSelection` hold
   liquidum-derived numeric values, which is the reference discipline, and
   `docs/liquidum-selection-values.md` records them.
8. Banned patterns (profile, lens clipped, tier silently disabling lens) —
   **pass**: the lens is clamped to the row, not clipped by the parent; no
   tier branch disables it.
9. Tests/build — **pass**: `b226c06` → build 48053631904, test-design green.
10. Frame-time spot check — **not recorded** (no device this phase).

**CI**: `b226c06` → build 48053631904; test-design run for the same SHA green.

**Next smallest step**: the mini-player ⇄ Now Playing transition.

---

## Phase 3 — mini-player ⇄ Now Playing

**Files changed**: `ui/nowplaying/{NowPlayingScreen,NowPlayingLayout,
NowPlayingHost,FeatheredArtwork,GlassButton,GlassPress,SheetScaffold}.kt`,
`ui/dock/MiniPlayer.kt`, `player/PlaybackState.kt`.

**Receipt**: commits `1051bce`, `7a8bb2f`, `03ab0ec`, `a768569`.

**What was built**
- Expand ⇄ collapse spring (open 0.86/380, close 1.0/520, 72 dp travel,
  scrim 0.35).
- Feathered large cover: two `DstIn` gradients on one offscreen layer.
- Glass transport (play 80 dp at the reference width, formula
  `clamp(0.197·w, 64, 88)`) and the bottom glass row
  (lyrics / like / sleep / queue / more). No format or quality line.
- QWEA0/liquidum press feel ported as **values** in `GlassPress.kt`:
  ultra-small band → 16 pt swell, rise spring (541.54, 29.09), fall spring
  (246.74, 11.78), wash rise 0.095 s / fall 0.499 s.
- liquidum like motion: spreading-spring ring (0.53 s / 0.96, our ring
  composition) + lift-spring glyph pop; drawn in `drawBehind`, so the row
  does not recompose.
- Seek by horizontal drag on the progress track.
- Responsive formula against the 407×904 reference; every target ≥ 48 dp
  (`touchTarget = max(48, 0.6·play)`).

**Measurements**: the responsive formula is exact at the reference width
(cover 240…, play 80 dp, margin 22 dp, cover radius 24 dp at 407 dp). The
press numbers are liquidum's published spring constants, not our
measurements.

**What the evidence does NOT prove**: that the swell/wash *feel* like the
reference on the phone; the constants are faithful, the perception is not
verified. No frame-time capture exists.

**Audit (13 items)**
1. One shared capture — **pass**: Now Playing adds no capture.
2. No per-frame offscreen — **pass**: `FeatheredArtwork` uses one offscreen
   layer per draw, required by the `DstIn` mask, and allocates nothing.
3. Hot-path allocations — **pass by inspection**: press animations use
   `animateFloatAsState`; the like burst uses three coroutines in one scope
   and stops on its own.
4. Ticker at rest — **pass**: no infinite transitions; `Animatable` settles.
5. Animation read in composition — **pass**: all scales are read in
   `graphicsLayer` / `drawBehind`.
6. GPU waste — **pass**: `saveLayer` twice maximum for one feathered cover.
7. Magic numbers — **partial**: the glass button spec alphas
   (`0x2EFFFFFF`…) are named constants from QWEA0; layout values come from
   `NowPlayingLayout`.
8. Banned patterns — **pass**: no format/quality line, no inverted clip, no
   double negation.
9. Tests/build — **pass**: `a768569` → build 48061891110 green.
10. Frame-time spot check — see Phase 6 (meter only; no device numbers yet).

**CI**: `a768569` → build 48061891110 (green).

**Next smallest step**: palette extraction.

---

## Phase 4 — ambient colour from the cover

**Files changed**: `design/.../palette/{AmbientPalette,ArgbColor,
ArgbConversions,PaletteExtractor}.kt`, `design/src/test/.../
PaletteExtractorTest.kt`, `app/.../ambient/{CoverPaletteCache,
AmbientGradient}.kt`, `ui/ArtworkSlot.kt`, `ui/nowplaying/LyricsView.kt`,
`data/SyntheticLibrary.kt` (`Song.coverIndex: Int?`), screens that show art.

**Receipt**: commits `58a4837`, `feb9952`, `92a608d`, `40309cf`.

**What was built**
- `PaletteExtractor` over pure `ArgbColor` (no Compose in the core, so
  `:design` unit tests run on plain JVM): 12 hue buckets × 3 light bands →
  dominant / vibrant / muted + mean luma, with `fallback(seed)` on a golden
  angle for songs with no cover.
- `CoverPaletteCache`: one 30×30 sample per cover, cached by `coverIndex`
  (`-1` = no cover), cross-faded with `tween(650)`.
- `AmbientGradient`: one AGSL program compiled once, three soft blobs,
  12 fps quantised clock, API < 33 static dominant fallback.
- The gradient appears **only** where nothing is copied: no-cover artwork
  slots (Now Playing, mini-player, Home tiles) and the full-screen lyrics
  surface. Lists and rows keep the neutral glyph.

**Measurements**: extractor has unit tests (bucketing, fallback determinism,
light/dark text decision). 30×30 sampling = 900 px per cover, once.

**What the evidence does NOT prove**: that the extracted palettes *look*
good on real cover art (the pool is synthetic), or that the 12 fps drift
reads as smooth on the POCO. Not verified on device.

**Audit (13 items)**
1. One shared capture — **pass**: no capture added.
2. Raster tricks — **pass**: extraction allocates one 30×30 bitmap per cover,
   once, cached; nothing per frame.
3. Hot-path allocations — **pass**: the gradient's mix runs on `Color`
   values in the draw phase, no lists allocated.
4. Ticker at rest — **FAIL found and fixed in the same phase**: the drift
   loop originally ran forever while a surface was visible. Fixed in
   `40309cf` — drift is bounded to 14 s after a palette change, then the
   loop returns and the clock latches to a deterministic phase, so an idle
   screen schedules **zero** frames.
5. Animation read in composition — **pass**: `time` is read inside
   `drawBehind`.
6. GPU waste — **pass**: shader rebuilt never (uniforms only), clock
   quantised to 12 fps.
7. Magic numbers — **pass**: drift duration, publish interval and blob
   constants are named.
8. Banned patterns — **pass**: fallback palette is deterministic; nothing
   silently disables itself.
9. Tests/build — **pass**: `58a4837` build 48054588558 + test 48054588518;
   `40309cf` build 48060389928.
10. Frame-time spot check — not recorded (no device).

**CI**: `40309cf` → build 48060389928 (green).

**Next smallest step**: pages, search, collapse, transitions.

---

## Phase 5 — pages, navigation, search, collapse, transitions

**Files changed**: `ui/{CollapsingHeader,DetailScreen,SearchScreen,
CollectionScreens,SongsScreen,HomeScreen,ArtworkSlot}.kt`,
`icons/AppIcons.kt` (ChevronLeft), `GlassSpikeApp.kt`, `theme/AppTheme.kt`
(`ProvideLook`).

**Receipt**: commits `c9c06eb`, `9da9852`, `5b4e6b7`, `d7e794f`, `fa26a18`.

**What was built**
- Pages: Home, Artists, Albums, Songs (centre tab), Playlists, Favorites,
  Settings via the drawer; album/artist/playlist **detail pages** with a
  large cover header, count, play/shuffle, track list and a back control.
- Global **search** across songs, artists and albums, opened from Home and
  Songs, results grouped by section.
- iPhone-style collapsing large title on Songs: `derivedStateOf` over the
  list offsets drives one `graphicsLayer` translation/alpha at 44 dp; no
  relayout, no ticker.
- Spring page push/pop for detail pages (`spring(0.85, 380)`, translation
  read in `graphicsLayer`).
- Lists stay opaque; the only glass on a page is the dock.

**Measurements**: collapse distance 44 dp; push travel = page width; every
row ≥ 56 dp; the search field keeps a 48 dp target.

**What the evidence does NOT prove**: the feel of the push transition and
the legibility of the collapse against real content — both need the phone.

**Audit (13 items)**
1. One shared capture — **pass**.
2. Raster tricks — **pass**: no new layers; thumbnails reuse the cover pool.
3. Hot-path allocations — **pass**: search filters in `remember(query)`;
   collapse is a `derivedStateOf` over two ints.
4. Ticker at rest — **pass**: no loop; the collapse is scroll-driven.
5. Animation read in composition — **pass**: `DetailHost` reads `progress`
   inside `graphicsLayer`.
6. GPU waste — **pass**: detail page is one opaque background.
7. Magic dp — **pass**: the carried-over 38 literals were folded into
   `AppTokens` geometry at `8070a02`; a grep for literal `dp` in `ui/*.kt`
   returns zero hits.
8. Banned patterns — **pass**.
9. Tests/build — **pass**: `d7e794f` (48059599019), `fa26a18`
   (48056591352), `9da9852` (48057664330) green; failures at `92a608d`,
   `c9c06eb`, `5b4e6b7` were compile errors fixed in the following commit.
10. Drawer items: Folders / Playing queue / Equalizer / Listening stats /
    Scan media / About / Donate are present but disabled with “Soon” — they
    are **not** implemented. Stated, not hidden.

**CI**: `d7e794f` → build 48059599019 (green).

**Next smallest step**: Phase 6 device acceptance with the debug frame meter.

---

## Phase 6 — performance acceptance (open, needs the user's phone)

**Files changed**: `app/src/debug/.../debug/FrameJankMeter.kt` (debug source
set only), `ShowcaseActivity.kt`, `ShowcaseScreen.kt`.

**What was built**: a `Window.FrameMetrics` meter with a fixed 256-sample
ring buffer (no per-frame allocation), publishing p50/p95/p99 + jank % every
30 frames. It lives in `src/debug`, so release and benchmark builds never
compile it (protection rule: no measurement panel in release).

**What is still missing — and cannot be produced from CI**: the user's POCO
X6 Pro numbers (p50/p95/p99, jank %, recomposition counts) for scroll,
selection drag, capsule swell, Now Playing open/close, press/like, page
transitions; and the at-rest assertion (zero backdrop samples, zero tickers,
zero recompositions). CI has no device, so **no frame numbers are claimed
here**. The at-rest *design* is verifiable in code: the gradient drift is
bounded (Phase 4 audit), the playhead loop only runs while playing, and the
lens only animates while touched.

**Next smallest step**: install the debug APK from the `spike-apks`
artifact on the POCO, open the showcase, and read the meter during the six
interactions.
