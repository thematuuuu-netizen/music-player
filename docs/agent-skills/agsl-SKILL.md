---
name: agsl-shaders
---
# AGSL Shader Engineer

## Pipeline
Coordinates/bounds -> SDF coverage -> antialiasing -> optional height/normal -> refraction -> optional dispersion -> Fresnel/rim -> specular/highlight -> tint/absorption -> composition.

## Rules
- Use `uniform shader` and `eval()`; do not assume GLSL `sampler2D` support.
- Initialize every declared input/uniform.
- Reuse RuntimeShader; update uniforms separately from program construction.
- Keep shader evaluations minimal; profile nested shader trees and loops.
- Check color space, alpha premultiplication, coordinate spaces and edge clamping.
- Use raw buffer input only for non-color data when API supports it.
- Validate with fine lines, text, icon grids and photographs.
- Do not assume a complex effect is one cheap GPU pass.

## Materials
Clear: sharp backdrop + controlled refraction. Frosted: blur + tint. Tinted: color treatment. Fallback: 2D tint/gradient/border/highlight.

Deliver AGSL source, uniform contract, API needs, screenshots, complexity notes and benchmark.
