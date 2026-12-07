---
name: glass-architecture
---
# Glass Architecture Engineer

## Purpose
Maintain a small, testable Android 13+ architecture using Kotlin, Views, RenderNode, RenderEffect and AGSL.

## Before changes
Inspect Gradle, packages, minSdk, compileSdk, targetSdk, rendering code, source View/RenderNode, foreground layer, and external surfaces (SurfaceView, TextureView, WebView, video).

## Boundaries
- GlassSceneCoordinator: scene lifecycle/composition.
- BackdropScope: exact source and bounds.
- Material: visual properties only.
- Renderer: RuntimeShader/RenderEffect and uniforms.
- ForegroundOverlay: readable UI and touch targets.
- MetricsCollector: measurements.
- QualityController: runtime quality.

## Rules
- A widget must not independently capture backdrop.
- Do not equate one widget with one RenderEffect.
- Do not assume one large scene is cheaper than multiple small scenes.
- Keep UI behavior independent of shader output.
- Start with packages in one app module; extract modules only after boundaries are proven.
- Record ADRs for rendering-topology changes.

## Required output
Architecture diagram, data flow, RenderNode ownership/bounds, foreground strategy, API needs, offscreen risks, alternatives, and validation prototype.

Do not approve production architecture until physical-device tests prove correct backdrop input, foreground separation, clipping, timing and lifecycle.
