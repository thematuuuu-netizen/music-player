# GPT research review — Glass Engine Lab v0.1 (2026-12-07)

Reviewed against the assembled spike. Verdict: good research, do not replace the
architecture with it.

## What it gets right (already in the spike)

- AGSL alone is not a backdrop: `RenderEffect.createRuntimeShaderEffect` feeds
  the shader the target RenderNode's own content, not arbitrary siblings behind
  a view. Correct and important.
- Controlled scene + separate crisp foreground = our shared dock blur with
  icons/text on top.
- Adaptive quality with hysteresis, no brand/chipset checks, thermal and
  battery-saver inputs, manual quality setting = our governor design.
- Benchmark discipline: baseline without glass, percentiles not average FPS,
  real-device matrix across GPU families, warm-up, thermal soak.

## Where it conflicts with our decisions

- Scope: it proposes a standalone Glass Engine Lab first (minSdk 33, Android
  View System, Compose only as a future adapter), explicitly not the music
  player. Adopting it wholesale discards the assembled Compose spike and turns
  the project into building our own glass engine — the extras/heaviness the
  user pivoted away from after mini-glass.
- Its RenderNode scene is an unproven hypothesis by its own admission; applying
  the effect to the backdrop content node risks shader cost over the full
  content bounds, versus our dock-bounded blur.
- minSdk 33 drops the API 31–32 blur-only tier; the user wants optimization
  across the whole Android range, not one tier.

## What to take from it

- Repos: QWEA0/Liquid-Glass-Android (verified real, 379 stars, View system,
  API 24+, updated 2026-12-07) is a genuinely new find worth studying;
  styropyr0/Prismal (69 stars) for SDF/optics math. Kyant0, sdegenaar and
  liquid_glass_renderer were already known. Performance claims in all of them
  are maintainer claims until measured here.
- Skill pack: 10 GPT-authored skills (main + architecture, backdrop, AGSL,
  optics, performance, quality, testing, integration, research-audit). Useful
  as checklists for the coding agent, not tested tooling.
- If Haze/Backdrop variants fail the benchmark, a custom RenderNode/AGSL
  backend can be added behind the existing `GlassBackend` contract as another
  variant instead of restarting the project.

Decision: keep the Compose spike, build on CI, measure V0–V4 on the phone, then
decide with data whether a custom engine variant is needed.
