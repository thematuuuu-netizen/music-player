# Design tokens — spacing, radius, type, colour (Phase 1)

Source of truth for every dimension in the app UI. Screens take values from
`AppTokens` / `AppLook`; a literal `dp` in a screen is a defect unless it is
inside a token definition or a math constant with a named reason.

## Why this file exists

The app had colours and text styles only; every screen and widget carried its
own magic numbers (`8.dp`, `16.dp`, `12.dp` radius, `52.dp` rows …). Phase 1
adds the scales below, migrates the call sites, and keeps one debug-only
showcase that renders every component at three viewport sizes.

## Spacing — 4 pt base, 4/8/12/16/20/24/32/40

| Token | dp | Typical use |
|---|---|---|
| `space2` | 2 | hairline insets, switch padding |
| `space4` | 4 | icon/label gaps, avatar cell inset |
| `space6` | 6 | section label bottom |
| `space8` | 8 | row gaps, dock internal gap |
| `space12` | 12 | list row icon→text, group corner padding |
| `space16` | 16 | screen margins, row padding |
| `space20` | 20 | section top |
| `space24` | 24 | large block separation |
| `space32` | 32 | section label leading inset (iOS 20 + 16 group margin) |
| `space40` | 40 | top-of-sheet breathing room |

Touch targets never go below 48 dp: `AppTokens.minTouch = 48.dp`.

## Radius — with concentric corners

`inner = outer − padding`, clamped at 0. A group card with radius 12 and a
row padding of 16 has a square inner region; a card with radius 12 and 8 dp
padding gives inner 4. One helper computes it so no screen subtracts by hand.

| Token | dp | Use |
|---|---|---|
| `radiusXS` | 6 | small chips, switch track inner |
| `radiusS` | 10 | search field, small fields |
| `radiusM` | 12 | settings/list group cards |
| `radiusL` | 20 | sheets, large cards |
| `radiusCapsule` | 50 % | dock capsules, pill, glass buttons |

The dock capsule and the selection pill are true capsules (radius = half the
short side); the remaining radius scale is for rectangular cards only.

## Type — sizes in sp, weights from one place

| Token | size / weight | Use |
|---|---|---|
| `displayLarge` | 34 / Bold | page large title (collapses on scroll, Phase 5) |
| `titleLarge` | 22 / SemiBold | Now Playing title |
| `titleMedium` | 17 / SemiBold | section titles, drawer group headers |
| `body` | 16 / Normal | rows, fields |
| `bodyMedium` | 15 / Normal | secondary rows |
| `caption` | 13 / Normal | row subtitles, times |
| `captionStrong` | 13 / Medium | section labels (uppercased) |
| `micro` | 11 / Medium | time stamps under the seek bar |
| `tabLabel` | 10 / Medium | optional tab labels, selected = same size, accent colour |

Font scale comes from the system; nothing here hard-codes a px size. Icons
are 24 dp line icons at a 1.75 dp stroke; the tab bar uses 26 dp (liquidum,
`docs/liquidum-selection-values.md` §3).

## Colour

- One accent: `#FA243C` (the app's existing red), used for selected tab
  glyph, like state, and the seek-bar progress.
- Light/dark pairs: background, primary text, secondary text, separator,
  grouped background, field background. All from `AppLook`.
- The dock glass uses `GlassPalette` (fixed tint, never sampled per frame).
- The ambient gradient palette is **not** a token set: Phase 4 extracts it
  from the cover at runtime, cached per song, with a deterministic fallback.
  Nothing in the UI hard-codes a gradient.

## Scale discipline

- Max content width for tablets: `AppTokens.contentMaxWidth = 700.dp`; lists
  centre inside it (Phase 5 applies it to every page).
- Sheet/card padding: `space16` horizontal, `space12` vertical; corner radius
  follows the concentric rule.
- The responsive Now Playing formula (cover size, control sizes) is defined in
  Phase 3 next to the screen that uses it, in dp fractions of the viewport,
  clamped by tokens — never positioned against the 407×904 reference.

## Showcase (debug only)

`app/src/debug/.../ShowcaseActivity.kt` renders every token and every
component in light/dark, with the three viewports (compact 320×640,
reference 407×904, large 412×1000) side by side. It is a debug variant asset:
`assembleBenchmark` / `assembleRelease` cannot contain it, which the CI
artifact check verifies by listing the APK's classes.

### Anti-slop checklist (applies to each screen, recorded in the phase report)

- No generic purple-blue gradient anywhere; backgrounds are the neutral
  palette (Phase 4 adds cover-derived colour only where specified).
- No emoji icons; all icons are the 24 dp line set in `AppIcons`.
- No identical filler card grids; lists show real (synthetic but varied)
  content with names, times, artwork.
- Real alignment grid: one 16 dp margin, 32 dp section-label inset, rows
  aligned to the same baseline.
- Optical icon alignment: glyphs are centred in 48 dp targets, not on their
  bounding box.
- Consistent stroke and size: one stroke width per icon set, selected tab
  glyph one size step up only through colour, not geometry.
- Designed empty/loading/error states: Songs has an empty search state with
  a label and an action hint; Artists grid has a skeleton row count matching
  the viewport; no bare "0 items".
- Side-by-side comparison vs the approved prototype is a **phone step**; the
  showcase is the comparison surface until the user screenshots the device.
