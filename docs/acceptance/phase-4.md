# Phase 4 Acceptance & Verification Record

- **Branch:** `arena/68af2179-music-player`
- **Skills read & applied:** `emil-animate`, `emil-design-engineering`, `antislop-ui`, `frontend-design`, `ambient-artwork`, `shadergradient`, `shader-dev`, `agsl-SKILL.md`, `better-colors`, `ponytail`, `docs/KNOWN-BUGS.md`, `docs/specs/performance.md`.

## Implemented Scope
1. **Strict Mutual Exclusion of §6 Ambient States (`NowPlayingScreen.kt`, `AgslShaders.kt`, `HardwareShaderHost.kt`):**
   - **With Cover (Static Apple Method):** `COVER_AMBIENT_AGSL` stacks 4 rotated, quadratically twisted square cover layers (`25%`, `50%`, `80%`, `125%` viewport width) and oversaturates (`1.72x`) prior to a chained `42dp` GPU blur (`RenderEffect.createChainEffect(blur, ambient)`), paired with `FEATHER_COVER_AGSL` (`28%` per-side rounded-rectangle distance-field smoothstep edge feather). Zero motion, zero bass reactivity.
   - **Without Cover & Behind Lyrics (Animated Halo):** `HALO_AGSL` implements exact §6 constants (`#ff5005` / `#dbba95` / `#d0bce1`, plane, `uStrength = 2.4`, `uDensity = 0.5`, pixel density `0.4`, grain on, environment on, `brightness = 1.3`, `uSpeed = 0.2`, range `0..20`, distance `1.96`, azimuth `180`, polar `90`, position `(-1.4, 0, 0)`, rotation `(0, 10, 50)`, FOV `90`) using 4-octave FBM + domain warp + perceptual Oklab color mixing. Steps at `<= 30 fps` only while visible and playing; freezes at current phase when paused/hidden; bass modulation smoothed at `0.85` over `20–140 Hz` and strictly capped (`+8%` max, `<= 2%/frame`).
   - All shaders run exclusively through `HardwareShaderHost` (`isHardwareAccelerated` + Frame 1 `MATTE_FALLBACK` lock + non-shader gradient/DstIn software fallbacks).
2. **Responsive No-Scroll Now Playing, Synced Lyrics & Modal Sheets (`NowPlayingScreen.kt`, `MainActivity.kt`):**
   - Exact §5 order: Collapse top bar -> Flexible `weight(1f)` Artwork/Lyrics stage -> Title/Artist/Album (no codec/format line) -> Interactive Seek Bar + Times -> 5-button Transport (`Repeat / Previous / Play-Pause / Next / Shuffle`) -> 5-button Bottom Row (`Lyrics / Like / Sleep / Queue / More`).
   - Time-synced lyrics stage with tap-to-seek, adjustable font scale (`0.8x..1.6x`), and 3 animation styles (`Smooth Glide`, `Line Snap`, `Minimal`).
   - Full Queue management (jump, reorder, remove, Clear -> dismisses Now Playing & mini-player), Sleep Timer (`15/30/45/60m`, `End of track`, cancel), Audio EQ/Pitch/Speed modal, and interruptible spring open/close transition unmounting underlying dock cleanly once settled (`0` ghosting).

## Verification
- `AgslValidatorTest` passes all 6 production AGSL shaders cleanly.
- `NowPlayingAndHaloTest` verifies §6 Halo parameters, `>= 4.5:1` WCAG contrast of bottom/lyrics scrims even over pure `#FFFFFF`/`#DBBA95`, and no-scroll vertical fit on `407x904dp` and `360x640dp` viewports.
- `bash scripts/check-pitfalls.sh 4` clean; CI commit `2aad7ba` passed (`test-design` `48327185937`, `build-spike` `48327185857`); device screenshots pending POCO X6 Pro test.
