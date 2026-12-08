# BUILD_CHECKLIST — MUSIC PLAYER glass spike

## Session 2026-12-08 — MASTER PROMPT: Liquid Glass UI, layout, Now Playing

Session branch: `arena/0ba8fb49-music-player`. The prompt names
`arena/5f186ed5-music-player` as the branch with the latest work; this session
cannot push to another branch, so per the prompt's own instruction the session
branch was first made to *contain* the verified HEAD (`9cac06b`) before any
work.

- [x] Phase 0 — gate + receipt. Verify: repo, branch, full HEAD SHA, proof the
  tree contains `9cac06b` recorded here.
  - Repo: `thematuuuu-netizen/music-player` (origin verified via `git ls-remote`).
  - Session branch: `arena/0ba8fb49-music-player` (only push target).
  - Base commit of the session: `75318cd2805d3a4125e42b00094e886030fdbae5` (`main`).
  - Verified HEAD required by the prompt: `9cac06bf543396c61230b54cab2b63dde392a4db`.
  - **Receipt**: `git merge --ff-only origin/arena/5f186ed5-music-player`
    fast-forwarded the session branch `75318cd… → 9cac06bf…` (48 commits, no
    local work lost — the branch had no commits of its own).
    `git rev-parse HEAD` = `9cac06bf543396c61230b54cab2b63dde392a4db` ✓.
    `git rev-parse HEAD^{tree}` = `git rev-parse 9cac06b^{tree}` =
    `b7c9350550dbec3dc74829bdbdfc3cd9ecf3adfd` ✓ — identical tree, so the
    session branch's tree **contains** the verified HEAD exactly.
    `git merge-base --is-ancestor 75318cd 9cac06b` → true, so `main` is a
    verified ancestor (nothing from main is missing).
  - Files read this session before any code: `AGENTS.md`, `docs/RULES.md`,
    `README.md`, `BUILD_CHECKLIST.md`, `docs/liquidum-selection-values.md`,
    `docs/oem-glass-architecture.md`, `docs/gpt-research-review.md`, all 11
    `docs/agent-skills/*.md`, and the current source of `:design` (glass,
    selection, quality) + `:app` (app shell, dock, screens, theme, data,
    settings) + both CI workflows (read-only).
  - Reference checkouts read this session (`/tmp/refs`, outside the repo):
    liquidum (`mohamedalsamrai/liquidum`, MIT), QWEA0
    (`QWEA0/Liquid-Glass-Android`, MIT), shadergradient
    (`ruucm/shadergradient`). Placed outside the repo so the 61–89 MB
    checkouts never enter Git.
  - Risks recorded: (1) QWEA0 is a View-system library whose docs say not to
    wrap it in `AndroidView` for Compose — the port must stay a single-pass
    AGSL mechanism inside our one shared capture; (2) the prompt's ambient
    palette extraction needs a per-song palette pass that must never run per
    frame; (3) the 5-tab responsive capsule formula must be derived from the
    prototype measurements, not hard-coded to 284 dp.

Resume from the first unchecked box. `[x]` only when the verify line is met.
Update this file in the same commits as the work.

## FIX 1: tab bar broken on the phone (build #67) — 2026-12-08

- [x] Phase 0 — repo/branch/HEAD receipt. Verify: exact branch + HEAD SHA recorded.
  - Repo: `thematuuuu-netizen/music-player` (origin verified).
  - Branch: `arena/5f186ed5-music-player` (only push target).
  - Prompt expects live HEAD `7581567c79a87b2e9434e36887b1057a403eb854`.
  - Verified 2026-12-08: local HEAD = `7581567c79a87b2e9434e36887b1057a403eb854`
    ✓, tree clean ✓. Matches the prompt — proceeding.
  - Scope guard: repair Causes 1–4 only; Songs/Artists/Settings/data,
    testTags, extras and `.github/workflows/` untouched; the selection
    system is repaired, not rebuilt.
- [x] Cause 1 — app must launch in V3 for this test build (default variant
  V1 meant the liquidum path never ran). Verify: SettingsRepository default
  = V3 + run-id evidence.
  - Fixed in `f70d4c6`; CI green: build
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47956670449
    + test
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47956670452.
  - Verified at `7581567`: `SettingsRepository.kt:26` default `V1`,
    `:38` stored-value fallback `toEnum(GlassVariant.V1)`; consumed at
    `GlassSpikeApp.kt:65` (`launch.variant ?: settings.variant`); V1 pill =
    `HazeBackend.kt:52` → `GlassDraw.kt:21-24` flat `.background+.border`
    — the exact grey capsule in the screenshot. All four claims true.
  - Fixed: both defaults now `V3` (test-only default; picker untouched —
    `SettingsScreen.kt:34` still lists all five variants). CI pending →
    box stays unchecked.
- [x] Cause 2 — normal icons drawn OUTSIDE the lens (clip fixed). Verify:
  all three icons visible at rest + run-id evidence.
  - Fixed in `fde8119`; CI green: build
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47957347704
    + test
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47957347649.
  - Verified at `7581567`: `TabBar.kt:228` builds row + lens with
    `PathFillType.EvenOdd` — fill = **row − lens** (outside region:
    crossing count 1 inside the row only, 2 inside the lens) — then
    `TabBar.kt:242` clipped with `ClipOp.Difference` = canvas − path =
    **inside the lens only**, i.e. exactly the region the pill covers.
    Muse's cause is correct.
  - Fixed: `clipPath(path)` (Compose default = `ClipOp.Intersect`) keeps
    the atlas in the outside-lens region. `ClipOp` import dropped.
  - Screenshot description to expect: at rest on Songs, three icons across
    the dock — the Songs icon is absent from the row layer (it lives under
    the pill, drawn by the pill's selected-style atlas), Artists and
    Settings icons crisp and fully visible; the pill area shows no normal
    icon bleeding. CI pending → box stays unchecked.
- [x] Cause 3 — atlas offset negated exactly once. Verify: selected icon
  centred in pill + run-id evidence.
  - Fixed in `66eefa3`; CI green: build
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47958080295
    + test
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47958079983.
  - Verified at `7581567`: `TabSelection.kt:115` stored
    `Offset(-lens.left, -lens.top)` (already the row→pill translation),
    while `TabBar.kt:333` (rest pill) and `BackdropBackend.kt:151`
    (lens effect layer) both did `translate(-o.x, -o.y)` — a second
    negation shifting the atlas by `+lens.left/+lens.top`, i.e. out of
    the pill, where `clip(PillShape)` cut it away. Muse's cause is correct.
  - Fixed: negation lives ONLY in `TabSelection.sync()`; both draw sites
    now apply `translate(o.x * density, o.y * density)` as-is. The meaning
    is documented at the declaration (`TabSelection.kt`) and on
    `PillSpec.atlasOffset` (`GlassBackend.kt`).
  - Expected screenshot: the selected icon centred inside the pill
    (equal margins all round), accent-coloured; no ghost icon outside
    the pill edge. CI pending → box stays unchecked.
- [x] Cause 4 — pill/lens fits inside the 56 dp row, never cut off.
  Verify: geometry check + run-id evidence.
  - Fixed in `a41e74a`; CI green: build
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47958789452
    + test
    https://github.com/thematuuuu-netizen/music-player/actions/runs/47958783532.
  - Verified at `7581567`: `GlassDock.kt:32` `TabBarHeight = 56.dp`;
    `TabSelectionPhysics.kt:71` `pillHeight = height − 2·inset = 48`;
    `:640-641` `up = down = LIFT_OUTSET(8)·g` → lens 64 dp at full lift;
    `lensInPlatter` centres it at `tabMiddle = 28` → rect −4..60 in a
    56 dp row (pressed platter scale ×1.0355 makes it 66). Muse's cause
    is correct. Resting pill alone fits (4..52, 4 dp margins).
  - Fixed: display-layer clamp in `TabSelection.sync()` — all four edges
    coerced into `[0,rowW]×[0,rowH]` (atlasOffset computed from the
    clamped rect, so pill, icon clip and atlas stay aligned). Physics
    keeps the liquidum-exact geometry → `TabSelectionPhysicsTest`
    expectations untouched.
  - Expected screenshot: pill fully inside the dock at all times (bottom
    edge never sliced), resting pill with margins top and bottom; while
    lifted the lens reaches at most the row edges. CI pending → box
    stays unchecked.
- [x] CI green with run links recorded here. Verify: run links recorded.
  - Every push ran both workflows green (build-spike + test-design):
    gate `47955801915`/`47955801907`, Cause 1 `47956670449`/`47956670452`,
    Cause 2 `47957347704`/`47957347649`, Cause 3 `47958080295`/`47958079983`,
    Cause 4 `47958789452`/`47958783532`. `build-spike.yml` untouched
    (no workflow files changed in this fix — diff `7581567..HEAD` is
    checklist + the four causes' source files only).
- [ ] Report: per cause file:line verified, files/commits, SKILLS USED,
  RULES COMPLIANCE — then stop and wait for the user's phone verdict.

## Task: tab-bar selection replacement (liquidum) — 2026-12-08

Scope: ONLY the tab-bar selection system (liquidum selection, real blur).
Nothing else in the app may change.

- [x] Phase 0 — repo/branch/HEAD receipt. Verify: exact branch + HEAD SHA recorded.
  - Repo: `thematuuuu-netizen/music-player` (origin verified).
  - Branch: `arena/5f186ed5-music-player` (only push target).
  - Live HEAD expected by the task prompt: `8d148e87bcfca359cff5b810c48ff12944e3f77d`.
  - Verified 2026-12-08: `origin/arena/5f186ed5-music-player` =
    `8d148e87bcfca359cff5b810c48ff12944e3f77d` ✓. The local workspace had been
    reset to the branch base `a5f7406…` carrying the same file content as
    uncommitted changes; reconciled with `git reset --hard` to the remote (diff
    against the remote commit was empty — no work lost). Tree clean at the
    expected SHA before any new work.
  - Scope guard: selection + tab bar only; Songs/Artists/Settings/data untouched.
- [x] Section 0 reading done in order: in-repo docs + all named skills
  (master, modular-architecture, backdrop, AGSL, optics, performance, quality,
  testing, integration, EXTERNAL-SKILLS) and the whole liquidum repo read
  word for word (code, guide/README, tests, example).
  - In-repo: `AGENTS.md` + `docs/RULES.md` re-read; all 10 named skill files
    batch-read (this session).
  - liquidum clone `.spike-refs/liquidum` (69 M, MIT verified). Word-for-word:
    every file that defines the selection system — `tab_bar/` all 15 files
    (`tab_bar.dart` 2810, `physics.dart` 858, `spring.dart`, `appearance.dart`,
    `style`, `tint`, `decoration(+_paint)`, `tab_content`, `item`, `glyphs`,
    `debug`, `field`, `minimize`, `tint_table` structure), `lens/lens_flex.dart`,
    `frame_sampler.dart`, `glass_backdrop.dart`, `shader_program.dart`;
    shaders `backdrop.frag` 620, `glass_material.glsl`, `lens_material.glsl`,
    `field.frag`; tests `tab_bar_physics_test` 391, `appearance_test`,
    `tint_test`, `lens_test`, `frame_sampling_test`; examples `tabs.dart`,
    `native_tab_bar.dart`; `README.md` 534; liquidum `AGENTS.md`.
  - Remaining repo files enumerated (full `lib/`+`shaders/` inventory taken)
    and classified out of scope: other widgets (Glass button/menu/sheet/alert/
    popover/date/press/render, bars/, controls/, lens controls, tab_scaffold,
    minimize/search features) + harness examples + `doc/comparison/*` —
    recorded in `docs/liquidum-selection-values.md` §1/§10.
- [x] Liquidum value table extracted before coding — optics, geometry,
  springs/motion, icon colour change, in-lens bending — every value citing its
  liquidum source file; missing values reported, never invented.
  - Delivered as `docs/liquidum-selection-values.md` (11 sections): architecture
    (two passes/one key, two-blur frost σ2.9, quarter-scale note, atlas),
    geometry, every spring with response/damping/tolerance, press-drag-release
    behaviour, shader optics constants (warp 9/36, inner 17.5/7, aberration,
    content lens 17.5/11.2/14 + growth 0.16, material fade ×4, frost ramp 31/0.72),
    colours/appearance (systemBlue #0088FF/#0091FF, selected matrix
    `0.5·under + tint − 0.5`, thresholds 0.210/0.492/0.584/0.867), press glow
    (93/46.5/0.2845), UIKit-fitted test values, and §10 “not found / not
    ported” (no icon pack — SF/Cupertino mapping listed; tint grid data;
    minimize/search/accessory out of scope).
- [x] New selection system implemented behind its contract: liquidum selection,
  real blur of one shared dock-strip capture (quarter-scale, two-blur frost,
  sigma 2.9pt), exactly two passes (bar + lens on the same BackdropKey),
  pre-rendered tab atlas, exact damped-oscillator springs, lens only while
  pressed/dragging/settling, icon colour change on selection arrival.
  Verify: both CI workflows green at `3a81d85` — build-spike
  https://github.com/thematuuuu-netizen/music-player/actions/runs/47950895910
  (APKs) and test-design
  https://github.com/thematuuuu-netizen/music-player/actions/runs/47950895987
  (`:design:testDebugUnitTest` green: `QualityGovernorTest` + the 11 ported
  `TabSelectionPhysicsTest` cases — first-ever execution of that suite, so
  nothing was served from cache).
  - Written this session:
    `design/.../selection/` = `GlassSpring` (exact 3-branch damped oscillator),
    `TabSelectionPhysics` (all liquidum springs/touch/tick, size-relative
    geometry), `LensFlex` (soft-body flex), `SelectionValues` (every cited
    constant); `design/src/test/.../selection/TabSelectionPhysicsTest.kt`
    (11 tests ported from liquidum's `tab_bar_physics_test.dart`).
    `GlassBackend.PillSpec` gains `lift`/`atlas`/`atlasOffset` (State-based,
    read in effect/draw phases — no per-frame recomposition);
    `BackdropBackend` = quarter-scale two-blur frost AGSL over ONE capture
    exported via `exportedBackdrop` (pass 1) + `lens(36pt, 9pt·lift, CA)` /
    rim highlight 45° / `kLensShadow` / fill fade 4× on that same export
    (pass 2), atlas drawn inside the effect layer; other variants untouched.
    `app/.../dock/TabSelection.kt` (state mirror + frame ticker that stops
    when settled) replaces `PillState.kt`; `TabBar.kt` rewritten: dual
    pre-rendered atlases (normal/selected style, rebuilt only on
    size/labels/theme change), icons clipped outside the lens, wash+glow,
    lens-rect pill layout, semantics Row keeps the exact testTags/roles.
    `GlassDock` warmup pill now lifts=1 so the lens shader compiles first frame.
- [x] CI green with run link recorded here. Verify: run links recorded.
  - build-spike https://github.com/thematuuuu-netizen/music-player/actions/runs/47950895910
    → `success` (`:app:assembleBenchmark` + `:benchmark:assembleBenchmark`,
    artifact `spike-apks`) at `3a81d85`.
  - test-design https://github.com/thematuuuu-netizen/music-player/actions/runs/47950895987
    → `success` (design unit tests) at `3a81d85`.
  - The three red build runs on the way (47948440533, 47949686229,
    47950395748) were real compile errors found by CI — record API signature
    mismatch, IntSize/Float elvis, Painter member-extension — each fixed in
    its own commit (f77ad4e, b60d0c9, 3a81d85). Measure, never claim.
- [ ] Report delivered: what was wrong, files/commits, value table with
  sources, SKILLS USED, RULES COMPLIANCE — then stop and wait for the user's
  phone verdict (POCO X6 Pro vs liquidum).

## Phase 0 — gate
- [x] Repo/branch/HEAD receipt written here. Verify: exact branch + HEAD SHA recorded.
  - Repo: `thematuuuu-netizen/music-player`
  - Branch: `arena/5f186ed5-music-player` (session branch, no push to any other branch)
  - Base `main` HEAD (prompt v2, live-verified 2026-12-07):
    `75318cd2805d3a4125e42b00094e886030fdbae5` — merged into the session branch
    (merge commit `25b6b4b0da066a7bb896ddafc4e0bae1bcd3e9ba`); tree matches this main.
  - Prior gate receipt (prompt v1 base `a5f7406…`) superseded by this one.
- [x] Tree matches README layout. Verify: `:design`, `:app`, `:benchmark` present.
  - `design/`, `app/`, `benchmark/` all present with sources; root `build.gradle.kts`,
    `settings.gradle.kts`, `gradle/libs.versions.toml` present; new
    `docs/agent-skills/EXTERNAL-SKILLS.md` present from the merged main.

## Phase 1 — compile
- [x] Haze 2.2.0 signatures verified against tagged source, fixed in `HazeBackend.kt` only.
  - Cloned `chrisbanes/haze` tag `2.2.0` (commit `d90493dd…`); checked `hazeSource`,
    `HazeInput.Backdrop`, `HazePerformanceMode.Default`, `hazeBlur`, `hazeGlass`,
    `HazeBlurStyle`. Only mismatch: `HazeStyle(blurRadius, noiseFactor)` does not exist
    in 2.2.0 — replaced with `HazeBlurStyle { blurRadius(...); noiseFactor(0f) }`.
    No other file touched.
- [x] Backdrop 2.0.2 signatures verified against tagged source, fixed in `BackdropBackend.kt` only.
  - Cloned `Kyant0/AndroidLiquidGlass` tag `2.0.2` (commit `e09a0cb0…`); checked
    `rememberLayerBackdrop`/`layerBackdrop`, `drawBackdrop(backdrop, shape, effects,
    onDrawSurface)`, `blur(radius)`, `lens(height, amount)` — all signatures match the
    file as written; `io.github.kyant0:backdrop:2.0.2` coordinates confirmed from the
    tag's `mavenPublishing` block. No code change required; no other file touched.
- [x] AGP/catalog versions and compileSdk DSL resolve. Verify: Gradle sync/configure passes on CI.
  - CI evidence: run `47914860046` (2026-12-07) completed **success**; configuration and
    task execution passed. Fixes along the way, each its own commit:
    AGP `9.0.0 → 9.1.0` (AAR metadata of compose 1.13.0 / core 1.19.1 / lifecycle 2.11.0
    requires AGP ≥ 9.1.0 — captured from `:app:checkBenchmarkAarMetadata`),
    `android.overrideVersionCheck=true` (AGP 9.1.0 needs Gradle ≥ 9.3.1; workflow pins
    9.1.0 immutably — BooleanOption downgrades the check to a warning),
    Kotlin `2.2.21 → 2.4.21` (haze/backdrop/stdlib carry metadata 2.4.0 which the 2.2.x
    compiler cannot read; catalog comment already said to raise it when metadata complains),
    invalid `matchParentSize` imports removed (BoxScope member, not importable),
    missing `getValue` import for State delegates in `Widgets.kt`.
    `compileSdk { version = release(37) { minorApiLevel = 1 } }` resolves on AGP 9.1.0;
    the runner image preinstalls `platforms;android-37.1`.
- [x] activity-compose / datastore versions resolve.
  - CI evidence: run `47914860046` success — `activity-compose 1.11.0` and
    `datastore-preferences 1.1.7` resolved and compiled into the green build.

## Phase 2 — green CI
- [x] `:app:assembleBenchmark` artifact produced. Verify: CI run link recorded here.
  - https://github.com/thematuuuu-netizen/music-player/actions/runs/47914860046
    (conclusion `success`; artifact `spike-apks`, 35,809,185 bytes).
- [x] `:benchmark:assembleBenchmark` artifact produced. Verify: CI run link recorded here.
  - Same run `47914860046`: both APK paths matched in `app/build/outputs/apk/benchmark/`
    and `benchmark/build/outputs/apk/benchmark/` — the `spike-apks` upload step succeeded
    only because both globs produced files.
- [x] Governor unit tests green. Verify: test run link recorded.
  - Decision (2026-12-08): `build-spike.yml` stays byte-identical (its green
    history remains meaningful). Added a separate `.github/workflows/test-design.yml`
    (same triggers) running `gradle :design:testDebugUnitTest`.
  - Green run: https://github.com/thematuuuu-netizen/music-player/actions/runs/47950895987
    — `QualityGovernorTest` and `TabSelectionPhysicsTest` (liquidum's
    UIKit-fitted expectations: 107.5pt pill, swell peak 1.0384, lift 0.25s
    critical, press 0.93@100ms, glow 96.3→193.6→372, frame-rate independence)
    all pass. Earlier green runs: 47948440748, 47949686096, 47950395928.

## Phase 3 — phone-ready
- [x] Intent extras (`glass_variant`, `glass_tier`, `start_tab`) match benchmark module.
  - Static match 2026-12-07: wire strings identical on both sides
    (`SpikeLaunchConfig.EXTRA_*` vs `Spike.EXTRA_*`); values `V0..V4`,
    `High/Balanced/Lite/Matte`, `Songs/Artists/Settings` parse case-insensitively on
    the app side; benchmark `launchSpike` callers pass exactly those names.
- [x] testTags match benchmark module.
  - Static match: `songs_list`, `artists_grid`, `settings_list`, `tab_songs`,
    `tab_artists`, `tab_settings` identical in app `testTag(...)` calls and
    `Spike.TAG_*`; `Spike.tagSelector` regex `(.*[:/])?` + quoted tag resolves them.
- [x] List/scroll code checked against skydoves/compose-performance-skills
  (`lists/optimizing-lazy-layouts`, Apache-2.0). Result: both lazy surfaces already
  carry stable `key = { it.id }` and `contentType`, `LocalLook` is hoisted above the
  list, covers/avatars come from the prebuilt `CoverPool` (no per-item allocation in
  the items lambda), rows are plain (no glass on lists). No cost fix needed —
  nothing was changed, so nothing unmeasured is claimed.
- [ ] Debug APK installs and opens on the user's phone. Verify: user screenshot.
- [ ] Release/benchmark APK clean (no measurement panel). Verify: user screenshot.

## Phase 4 — measurement (user's phone)
- [ ] V0–V4 scroll/tab/artists measured; results table filled with real numbers.
- [ ] Decision recorded: keep Haze/Backdrop variant or add custom RenderNode/AGSL variant.

## Session 2026-12-08 (second) — MASTER PROMPT phases 1–6, branch `arena/0ba8fb49-music-player`

Resume point for this session. Receipt for the branch gate is the Phase 0
entry at the top of this file (`2c07dbc`, tree = verified `9cac06b`).
Full per-phase reports with the 13-item audit: `docs/phase-reports.md`.

- [x] Phase 0 — gate + receipt (see top entry). Commit `2c07dbc`.
- [x] Phase 1 — design tokens + debug showcase (light/dark, viewport sizes).
  `AppTokens`, `AppLook`, `ProvideLook`, `docs/design-tokens.md`.
  Commit `1051bce`; CI green after `7a8bb2f`.
- [x] Phase 2 — two dock capsules (0.698 / 0.818 widths, 56 dp, gap 7),
  5 tabs Songs-centred, labels off + explicit migration, platter swell.
  Commits `7a8bb2f`, `b226c06`; CI green (48053631904).
- [x] Phase 3 — Now Playing: feather cover, glass transport, QWEA0/liquidum
  press laws (`GlassPress.kt`), like motion, seek, responsive formula.
  Commits `03ab0ec`, `a768569`; CI green (48061891110).
- [x] Phase 4 — ambient palette (pure `ArgbColor` core + tests), 30×30
  per-cover cache, AGSL gradient, no-cover artwork slots, lyrics surface.
  Drift **bounded** so idle = zero frames (`40309cf`).
  Commits `58a4837`, `feb9952`, `92a608d`, `40309cf`; CI green.
- [x] Phase 5 — detail pages + spring push, global search, collapsing large
  title, drawer pages. Commits `c9c06eb`…`fa26a18`, `5b4e6b7`, `d7e794f`.
  CI green (48059599019).
- [ ] Phase 6 — **device acceptance open**: CI cannot measure frames. Debug
  frame meter built (`src/debug`, never in release). Needs the user's POCO
  X6 Pro: p50/p95/p99, jank %, recompositions for the six interactions and
  the at-rest zero-frame check.
- [x] Open audit item closed: 38 raw `dp` literals folded into `AppTokens`
  geometry (`ef13d71`, fixed import `8070a02`); `grep` for a literal `dp`
  outside token definitions in `ui/*.kt` now returns zero hits.
- [x] Drawer destinations Playing queue (`83f25f9`) and About (`c608f0a`)
  are real pages.
- [ ] Drawer destinations Folders / Equalizer / Listening stats / Scan media
  / Donate are still listed but disabled ("Soon") — not implemented.
- [x] Favourites are real in-memory state (`a42077c`); Favorites page lists
  liked ids. Persistence across launches is not built yet.

## Session 2026-12-08 (third) — CORRECTION PROMPT (phone verdict)

Branch `arena/0ba8fb49-music-player`. Receipt at start:
`git rev-parse HEAD` = `a5e18bbf48eed60c0112b1b1275e342561089e07` = remote
`refs/heads/arena/0ba8fb49-music-player` ✓, tree `87a5f08…`, clean tree ✓.
The workspace was behind the remote (user's own skill + asset commits); it was
fast-forwarded with `git reset --hard origin/arena/…` — no local work lost,
everything below is built on top of it.

Skill availability (KNOWN-PITFALLS §0): all 14 design skill folders exist but
each contains **only** `SKILL.md` — no `references/` folders. Per §0 those
skills are therefore *partially* present: their distilled rules are readable and
were read, but their reference files are absent and this report says so instead
of pretending a full skill was followed.

- [x] Phase 1 — covers and library.
  - Decoded `assets-src/default-covers/` into `app/src/main/assets/covers/`
    (chunked 01/03 concatenated before decoding). **All 7 SHA-256 values match
    the manifest exactly** (4a8d1567…, 4063a1a1…, aaa51856…, aedd889c…,
    8973b737…, a1860a2c…, bf1051fb…); sizes 2102779/110502/1028942/257878/
    358664/252586/260522 bytes.
  - Library is **exactly 50 songs** (`SONG_COUNT = 50`), 12 albums, 18 artists.
  - **Exactly 7 songs carry a cover** (ids 3, 9, 16, 22, 30, 38, 45 → cover-01…07,
    an explicit table, not a modulus); the other **43 have none**.
  - `CoverArt.kt`: bitmaps decoded once, centre `Rect` cover-fit crop to a square
    (never stretched), capped at 1024 px, display-sized at 900 px for the
    300 dp Now Playing slot at 3×.
  - Palette extraction per cover already exists (`CoverPaletteCache`, keyed by
    cover index, 30×30 sample, cached) and now runs on the real covers.
  - Commits: `3d54e36`, `7ba8d35`, `ea8a823`. CI build **48097100541 → failure**
    (private constructor, missing import, `AVATAR_DP` removed) → fixed →
    `ea8a823` build **success**.

---

## Cycle 4 — liquidum-only glass foundation (2026-12-08)

Prompt: "STOP: liquidum-only glass foundation, gradient fix, then wait".
Base `0fac7ad`, HEAD `d26186c` + report commit. **Decision recorded: QWEA0 is
OUT; liquidum is the single glass source.** Steps 1 and 3 are done; Step 2 is
deliberately partial (see below); Step 4's measurable part is done.

### Done

- [x] **Step 1** — `docs/specs/liquidum-mapping.md`: every ported value and
      mechanism with a liquidum `file:line`, at pinned commit `de1a6e1`.
      Includes the licence notice and an explicit "not ported" list.
- [x] **Step 3 (part)** — Halo gradient: edge feather (no more hard square),
      drift no longer freezes at 14 s, no more clipping to white, and the camera
      fov no longer silently doubles `uDensity`.
- [x] **Geometry** — five tabs overlap 33 pt (was 40, a 1.4 dp-per-pill error);
      capsules 62 pt with liquidum's 4 pt inset (was 64 with no source).
- [x] **Dead tokens** — `REST_BLUR` 2.22 now blurs the resting selection;
      `halo.pixelDensity` and `qwea0.*` removed because nothing applied them.
- [x] **QWEA0 removed** — package, token block, mapping doc retired, glossary,
      P-003 and P-014 rewritten. `LiquidumCapsule.kt` replaces the material.
- [x] **Guards** — `AgslSyntaxTest` now scans `HALO_AGSL` from source;
      `HaloShaderCostTest` pins 81 hash/pixel.
- [x] **CI** — `:app` tests run in the existing job (task edge, no workflow
      edit); `:app` test output reaches the annotation.

### Not done, and why

- [ ] **Step 2's full rebuild.** User decision this cycle: land the verified
      defects and the foundation, then stop. The glass is *reshaped*, not yet
      rebuilt: one material, but the content atlas / lens-grown icons from
      liquidum §4 are not implemented.
- [ ] **No refraction seen on a phone yet.** The mapping doc's §2.1 finding —
      that the lens refracts the *already frosted* export, so there are no edges
      left to bend — is the leading explanation for "no refraction". It is
      diagnosed, not fixed. Next cycle's first job.
- [ ] **Bass producer** (Phase 5): the uniform is wired correctly and receives 0
      because nothing produces a level. Not built.
- [ ] **No device measurement** of anything. No frame times, no recomposition
      counts — there is no Compose test harness in this repo and no phone here.

### First job next cycle

Give the lens something to refract: capture the page content *under* the pill
before the bar's frost pass, per liquidum's `_lensOwnCapture` path
(`tab_bar.dart:2036-2040`, selected by `shareBackdrop` — `:1088-1094`), instead
of feeding the lens `dockExport`, which is already frosted to sigma 2.9.
