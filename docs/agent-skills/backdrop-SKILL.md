---
name: glass-backdrop-engine
---
# Backdrop Engine Specialist

## Core principle
Backdrop is an explicit source with ownership and bounds. AGSL does not automatically read arbitrary content behind a View.

## Questions
- Which RenderNode contents are supplied to the shader?
- Is the intended source inside that node?
- What are source/output bounds?
- Does the effect create an offscreen layer?
- How are foreground elements excluded?
- How do scroll, animation, resize and insets invalidate the source?
- Does it contain SurfaceView/TextureView/WebView/video?

## Candidate strategies
A. RenderNode + RenderEffect + RuntimeShaderEffect: first prototype; input is target RenderNode content.
B. View.draw(Bitmap) + BitmapShader + AGSL: comparison only; account for software draw, allocation and texture update.
C. PixelCopy: screenshot or bounded experiments, not assumed per-frame backdrop.
D. OpenGL capture/upload: comparison only; account for EGL, CPU capture, upload, FBO and sync.

## Rules
Define one explicit BackdropScope per scene/group. Do not capture once per widget. Keep regions small. Reuse buffers. Track invalidation. Treat external surfaces as separate cases. Never claim sharing without evidence.

## Validation
Use checkerboard/text/icon grid; verify source pixels and foreground; compare one large scope vs multiple bounded scopes; record effect bounds, timing and memory.
