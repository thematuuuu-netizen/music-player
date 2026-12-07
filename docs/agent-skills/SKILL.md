---
name: glass-engine-lab
version: 0.1
description: Orchestrates engineering work for a native Android glass-rendering engine.
---

# Glass Engine Lab — Main Skill

## Mission
Build a high-quality, performant native Android glass engine for Android 13+ (minSdk 33), balancing visual quality and frame performance.

## Fixed decisions
- Kotlin; Native Android View System/custom ViewGroup for v0.1.
- minSdk 33; AGSL/RuntimeShader available.
- RenderEffect.createRuntimeShaderEffect is a candidate input path for the contents of its target RenderNode.
- Compose is not the primary v0.1 implementation.
- OpenGL ES and NDK are not default dependencies; add only after measured need.
- Prove the lab before integrating into a music player.

## Evidence labels
Use: VERIFIED_API, REPOSITORY_OBSERVATION, HYPOTHESIS, MEASURED. Never present repository marketing claims as this project's measurements.

## Mandatory workflow
1. Inspect project and build configuration.
2. Read current official API docs.
3. State smallest plan and risks.
4. Implement one vertical slice.
5. Build and run on a physical Android 13+ device.
6. Capture visual output.
7. Benchmark before/after.
8. Report P50/P90/P95/P99, jank/overrun and memory where available.
9. Document limitations and rollback.
10. Expand only after validation.

## Non-negotiable constraints
- Never assume AGSL automatically samples arbitrary sibling Views or the whole screen.
- RuntimeShaderEffect receives the contents of its target RenderNode.
- Keep foreground text/icons outside the backdrop effect unless intentionally affected.
- No large Bitmap allocations per frame.
- No shader program recompilation every frame.
- No OpenGL/NDK solely because a README claims speed.
- Do not treat SurfaceFlinger/HWC as public widget-level backdrop APIs.
- Do not use legacy View drawing cache as architecture.
- Do not optimize from average FPS alone.
- Avoid premature Gradle multi-module decomposition.

## First vertical slice
A controlled GlassScene, one RenderNode/RenderEffect/RuntimeShader path, one rounded-rectangle mask, tint/highlight, separate foreground icon and metrics collection. Prove input and composition before refraction/blur.

## Required task report
Files changed; API assumptions; architecture impact; evidence labels; build/test result; benchmark or reason absent; limitations; next smallest step.
