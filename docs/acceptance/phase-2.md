# Phase 2 — liquidum glass core and dock acceptance

## Automated checks

- Phase 2 receipt recorded in `BUILD_CHECKLIST.md`: branch `arena/68af2179-music-player`, starting HEAD `74abeae5f6746132f1f2221c8ec3e8e1b5b4f6b4`.
- `docs/references/levyra-reference.md` pins `LUC4N3X/Levyra-deepsound` @ `641727f9137e4a5ec3c3ab538636c95057211201` (GPL-3.0), capturing layout/control placement only with strict zero-code/asset/skin/dependency boundary.
- Root `AGENTS.md` contains the Context7 library-API verification standing rule without removing or altering existing entries.
- `:design` unit tests (`gradle :design:testDebugUnitTest`) verify:
  - `AgslValidator` scans every AGSL shader string and includes a self-test rejecting `float2 half = ...`.
  - `HardwareShaderGate` blocks any `RuntimeShader` draw when canvas is not hardware-accelerated (`isHardwareAccelerated == false`) and holds frame 1 shader-free until hardware acceleration is observed; source guard verifies no `RuntimeShader` / `createRuntimeShaderEffect` draw call bypasses `HardwareShaderGate`.
  - `TabBarPhysics` (6 tabs, `33dp` overlap, `4dp` inset, `54dp` pill height, `1.0355` swell, `8dp` lift outset, `0.22s` quick-tap hang, `0.405s/0.85` catch-up, `LensFlex`), `MiniPlayerVisibilityPhysics` (Addition 2 spring appear/disappear with mid-flight reversal preserving position + velocity, `0` work when absent), `GlassAppearance`, `GlassPressPhysics`, and `SwitchPhysics` pass deterministic state/physics/bounds checks.
- One shared backdrop capture serves both capsules (`uPlatter` + `uMini`) with a single shared blur pass (`2.9dp` heavy sigma) and no per-icon or per-capsule copies.
- Selection lens sits over crisp static icons (`Artists / Albums / Home / Songs / Playlists / Favorites`, labels default OFF, `Home` and `Songs` center pair) with zero atlas/raster selection and no parent clipping of the `+8dp` lifted lens.
- Mini-player capsule obeys Addition 2: visible only when a track is loaded and playing or paused; hidden before first playback and after Stop + Clear Queue; removed from composition once exit settles.
- Persistent top-right Search and Settings buttons (`>= 48dp` target), Liquidum buttons, and `LiquidumSwitch` use Liquidum glass/press/lens physics with `androidx.compose.material*` absent.
- `scripts/check-pitfalls.sh 2` passes, and CI `:app:assembleRelease` + `:design:testDebugUnitTest` succeed.

## Visual & device acceptance (pending user POCO X6 Pro check)

- Refraction visibly bends crisp underlying content/list text/icons over detailed content (not just smooth gradients), with crisp static glyphs inside the lens and blurred list text under the frosted capsules.
- Light/dark appearance, touch swell, drag wake, mid-animation mini-player toggle, and zero at-rest frame churn verified on POCO X6 Pro.
