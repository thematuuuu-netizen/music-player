# BUILD_CHECKLIST — MUSIC PLAYER glass spike

Resume from the first unchecked box. `[x]` only when the verify line is met.
Update this file in the same commits as the work.

## Phase 0 — gate
- [x] Repo/branch/HEAD receipt written here. Verify: exact branch + HEAD SHA recorded.
  - Repo: `thematuuuu-netizen/music-player`
  - Branch: `arena/5f186ed5-music-player` (session branch, no push to any other branch)
  - HEAD at gate: `a5f74065177aded1d4e4ced693a9d8abeac0b2d1` — matches required
    `main` HEAD exactly; tree was clean before this edit.
- [x] Tree matches README layout. Verify: `:design`, `:app`, `:benchmark` present.
  - `design/`, `app/`, `benchmark/` all present with sources; root `build.gradle.kts`,
    `settings.gradle.kts`, `gradle/libs.versions.toml` present.

## Phase 1 — compile
- [ ] Haze 2.2.0 signatures verified against tagged source, fixed in `HazeBackend.kt` only.
- [ ] Backdrop 2.0.2 signatures verified against tagged source, fixed in `BackdropBackend.kt` only.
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
