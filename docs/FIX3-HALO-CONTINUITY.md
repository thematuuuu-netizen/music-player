# Fix 3 — coverless mini-player Halo phase continuity

## Diagnosis

Before this fix, `AudioPlaybackController.selectIndexAndPlay` reseeded `haloPhase` from each song ID when the song changed (`AudioPlaybackController.kt`, previous implementation around `selectIndexAndPlay`), so a coverless-to-coverless transition visibly jumped. `HaloFrameStepper` also stopped immediately on pause because it only ran while `isPlaying`; the shared phase owner itself was otherwise the controller's `haloPhase` consumed by both mini-player and Now Playing Halo surfaces.

## Change

- Removed the song-id seed and all track-selection writes to `haloPhase`. The controller remains the sole persistent phase owner; song changes update track metadata/artwork only.
- Added pure `HaloPhaseMotion` math. The phase rate approaches 1 while playing and eases exponentially to 0 over a 0.30s time constant on pause; it never resets the phase. Reduce Motion stops phase movement immediately.
- `HaloFrameStepper` runs only while an eligible visible Halo surface is mounted, including paused state for the short velocity settle. It terminates once the phase rate is at rest, preserving the previous zero-at-rest behavior.
- Covered-artwork and Now Playing transitions can unmount the mini-player ticker without changing `haloPhase`; when a coverless mini-player returns, it resumes from the same phase. There is no per-track clock or seed.

## Verification boundary

`PlaybackAndLibraryMathTest.haloPhaseClockEasesVelocityToRestWithoutReseedingOnTrackSelection` checks pause-rate monotonicity, resting phase delta, reduce-motion stop, and source invariants against track-selection writes. `git diff --check` and `scripts/check-pitfalls.sh` (all 24 checks) pass. Fix 3 commits: `410a654` (phase owner and tests) and `4c42677` (stop loop after ease). Final-head CI passed: [build 50170054274](https://github.com/thematuuuu-netizen/music-player/actions/runs/50170054274), [design tests 50170054261](https://github.com/thematuuuu-netizen/music-player/actions/runs/50170054261). The first build run for `410a654` caught a prohibited return inside `withFrameNanos`; `4c42677` changes it to a loop flag and final-head CI is green. This source test cannot show the animation on the phone: visual continuity across coverless/covered/coverless transitions, pause-easing feel, and reduced-motion feel remain user device checks.
