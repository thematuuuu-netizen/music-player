# BUILD_CHECKLIST — MUSIC PLAYER glass spike

Resume from the first unchecked box. `[x]` only when the verify line is met.
Update this file in the same commits as the work.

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
- [ ] AGP/catalog versions and compileSdk DSL resolve. Verify: Gradle sync/configure passes on CI.
- [ ] activity-compose / datastore versions resolve.

## Phase 2 — green CI
- [ ] `:app:assembleBenchmark` artifact produced. Verify: CI run link recorded here.
- [ ] `:benchmark:assembleBenchmark` artifact produced. Verify: CI run link recorded here.
- [ ] Governor unit tests green.

## Phase 3 — phone-ready
- [ ] Intent extras (`glass_variant`, `glass_tier`, `start_tab`) match benchmark module.
- [ ] testTags match benchmark module.
- [ ] Debug APK installs and opens on the user's phone. Verify: user screenshot.
- [ ] Release/benchmark APK clean (no measurement panel). Verify: user screenshot.

## Phase 4 — measurement (user's phone)
- [ ] V0–V4 scroll/tab/artists measured; results table filled with real numbers.
- [ ] Decision recorded: keep Haze/Backdrop variant or add custom RenderNode/AGSL variant.
