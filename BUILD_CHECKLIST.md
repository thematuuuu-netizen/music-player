# Music Player rebuild — phase checklist

Resume from the first unchecked box. `[x]` means its verify line has evidence. This checklist is updated in the same commit as each step.

## Phase 0 — receipt and source study

- [x] **Branch/base gate and receipt pushed before product code.** Verify: exact branch, full base SHA, source pin, prompt read, and keep/delete boundary are recorded here; receipt commit is pushed to the assigned branch.
  - Repository: `thematuuuu-netizen/music-player` (`origin` is `https://github.com/thematuuuu-netizen/music-player.git`).
  - Assigned work branch: `arena/0e22bcf4-music-player`.
  - Base branch: `arena/0ba8fb49-music-player`.
  - Full base/starting HEAD: `42492042a71c6a36c5ea2b980611e9123522398c`; verified ancestor of the assigned branch. The checkout is shallow/grafted at that commit.
  - Attached `پرامپت بازسازی نهایی (2).md`: read in full (430 lines) before editing.
  - Glass/motion source pinned: `mohamedalsamrai/liquidum` commit `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66` (`main` HEAD when fetched); MIT. The checkout and actual source were read, including `AGENTS.md`, tab bar/selection physics and rendering, glass backdrop/sampler, button press, switch, scroll/minimize, page-bar transitions and frame-loop lifecycle. This pin is the sole glass/motion source for the rebuild; source divergences from Flutter/Impeller will be called out, not silently treated as equivalent.
  - Legacy-code study (read-only; not a base): `app/.../ui/dock/TabBar.kt`, `TabSelection.kt`, `GlassDock.kt`, `design/.../BackdropBackend.kt`, existing tests and relevant prior acceptance/checklist notes. The old implementation's intended cost controls were one shared dock capture; two cached normal/selected icon atlases; atlas recording only on layout/content or quantized swell changes (six swell levels instead of one record per frame); frame state observed outside composition; and a selection ticker that stops when the spring settles. These are source-level intentions, not measurements. No benchmark module/APK or standalone showcase app exists in this checkout; `project-tree.txt` and `part3-guide-and-results.html` are stale benchmark proposals. No current device/frame-time result proves those code comments or optimizations are faster; performance remains unmeasured.
  - **DELETE/rebuild in Phase 1:** all existing `app` and `design` UI/glass source and tests that pin it, old tab/selection/material/button/gradient/ambient implementations, dead variants, atlas/raster selection machinery, and obsolete docs describing old code as current. Remove any benchmark/test/showcase app code if found (none is a separate app/module in this checkout). Recreate only product and guards required by the prompt. Keep existing Gradle module/workflow entry points where needed so CI can still run; do not edit `.github/workflows/`.
  - **KEEP untouched:** `AGENTS.md`, `docs/RULES.md`, existing `docs/agent-skills/**` files, CI workflows, `assets-src/default-covers/**`, seven decoded cover assets, and `SyntheticLibrary.kt` (deterministic 50-song/7-covered/43-coverless library). `CrashCapture.kt` is retained as required by §3.1. `AppIcons.kt` is retained untouched as vector icon artwork (not atlas/raster machinery); it is not authority for the new glass or dock. Keep Gradle/app manifest/resource scaffolding until the rebuilt app is wired. No cover files changed: all seven decoded images matched the SHA-256 values in `assets-src/default-covers/README.md`.
  - Prompt-named engineering and design/motion/ambient skills exist under `docs/agent-skills/` and were read for the requested scope. Ponytail source was cloned and read at `DietrichGebert/ponytail` commit `ebd8654c2c627f721eb8f9c0d1bd4090a29f9e10` (MIT).
  - Receipt commit: `1678ccb5a51b1cc3850285b679343a01c10e65a9`, pushed to the assigned branch before product edits. Its `build-spike` and `test-design` dispatches both succeeded: [build 48188843930](https://github.com/thematuuuu-netizen/music-player/actions/runs/48188843930), [tests 48188843875](https://github.com/thematuuuu-netizen/music-player/actions/runs/48188843875). Push-triggered runs also succeeded: [build 48188831522](https://github.com/thematuuuu-netizen/music-player/actions/runs/48188831522), [tests 48188831557](https://github.com/thematuuuu-netizen/music-player/actions/runs/48188831557). After docs commit `c49a5d4`, both push and dispatch `build-spike` and `test-design` runs succeeded: builds [48189622644](https://github.com/thematuuuu-netizen/music-player/actions/runs/48189622644), [48189630171](https://github.com/thematuuuu-netizen/music-player/actions/runs/48189630171); tests [48189622744](https://github.com/thematuuuu-netizen/music-player/actions/runs/48189622744), [48189630101](https://github.com/thematuuuu-netizen/music-player/actions/runs/48189630101).
- [x] **Known-bug register merged before deletion.** Verify: `docs/KNOWN-BUGS.md` records all 13 prompt failure modes with causes/prevention plus the legacy pitfalls without duplicate entries; `docs/KNOWN-PITFALLS.md` now redirects to the single register. `docs/KNOWN-BUGS.md` was reviewed against §3 and the old pitfalls before deletion.
- [x] **Ponytail skill added.** Verify: `docs/agent-skills/ponytail/SKILL.md` adapts the requested rules, records source/pin/date/conflicts, and includes MIT attribution/license text.
- [x] **Liquidum source map embedded in code.** Verify: a single concise code comment table cites liquidum file:line for every adopted glass/motion value; non-liquidum values cite the relevant user requirement/skill and are not presented as liquidum values. Complete the relevant source-line audit before glass code. Evidence: `app/src/main/kotlin/com/spike/glass/app/LiquidumSourceMap.kt` names the pinned MIT source and maps tab layout, glass/frost/refraction, selection/flex/press, buttons/switch, capture/cache and idle behavior to exact pinned source lines. User-only dock/Halo values are separated; Liquidum's atlas and accessory are explicitly not adopted where §5 conflicts. Source review records that Liquidum has no Android fling-decay law, full Now Playing route timing, or dedicated like/share bounce. The Ponytail skill is now in the every-phase index. No glass implementation has started.

## Phase 1 — clean rebuild boundary

- [x] Old app/design implementation and stale-current docs removed in a dedicated commit. Verify: delete/rebuild list in the receipt is met; only the named assets, library data, crash capture, retained vector icons and scaffolding survive as specified. Evidence: legacy `app` UI/ambient/player/settings/theme and `design` glass/selection/palette/quality sources plus their app/design tests are deleted; obsolete current-state reports, mappings, and benchmark proposals are removed. The retained Kotlin inventory is `CrashCapture.kt`, `LiquidumSourceMap.kt` (Phase 0 audit metadata), minimal `MainActivity.kt`, `CoverCount.kt` (the seven-cover constant still required by the unchanged library), untouched `SyntheticLibrary.kt`, and untouched `AppIcons.kt`; all seven protected cover assets and resource/manifest scaffolding remain. Protected paths and workflows were checked unchanged.
- [ ] One app/package/release APK only, arm64-v8a. Verify: release Gradle config and APK/package inspection; no benchmark app or second launcher icon.
- [ ] Rebuilt app compiles, or the commit records the exact outstanding build blocker. Verify: existing CI workflow result; workflows unchanged.

## Phase 2 — liquidum glass core and dock

- [ ] Shared backdrop and hardware-only shader gate. Verify: one shared capture path; guard self-test catches a shader-to-software-canvas pattern; first frame is shader-free until a hardware canvas is observed.
- [ ] Six-tab capsule, moving/swellable liquidum selection lens, separate mini-player capsule, transport/button/toggle material. Verify: values trace to liquidum source lines; no atlas selection; test over detailed content; same material at rest and motion; all controls ≥48dp.
- [ ] User/device verdict pending. Verify: no claim of glass acceptance before POCO X6 Pro screenshots.

## Phase 3 — library screens and settings

- [ ] Home, Albums, Songs, Playlists, Artists, Favorites, search, drawer and Settings. Verify: persistent top-right Search/Settings on every tab; exact tab order; opaque lists; last row clears the dock; defaults/migrations cover existing installs.
- [ ] Product features. Verify: persisted palettes/font/favorites/playlists/cover selection; playback transport changes position and track; sharing action; pitch/speed/EQ controls have a live audio effect or are explicitly marked unsupported.

## Phase 4 — Now Playing and ambient

- [ ] Responsive Now Playing, lyrics and cover/no-cover visuals. Verify: required control order and touch targets; cover state is static with feathered art-derived ambient; no-cover/lyrics Halo uses §6 settings and stops when hidden/paused as specified.
- [ ] Reduced-motion/accessibility and shader fallback. Verify: all controls remain usable; no RuntimeShader reaches a software canvas.

## Phase 5 — performance and self-QA

- [ ] Run source guards, unit/synthetic-signal tests, and available screenshot/previews. Verify: list-scroll, tab-drag/swell, button press and Now Playing open/close checked over detailed content; visible differences recorded.
- [ ] Device performance measurement. Verify: POCO X6 Pro frame P50/P95/P99, jank, recompositions for specified interactions, and at-rest capture/ticker/recomposition counts. If no device is available, leave unchecked and report unverified; do not substitute estimates.

## Phase 6 — final guard

- [ ] Re-read `docs/KNOWN-BUGS.md`; each bug has a code guard/check. Verify: one package, one release APK, arm64-v8a, release contains no debug showcase/measurement panel, source checks and CI results recorded.
- [ ] Final report. Verify: deletion/build summary, liquidum pin/mapping, guards, measured metrics (or explicit no-device gap), skills used, rules compliance, remaining phone acceptance, and ordered user test steps.
