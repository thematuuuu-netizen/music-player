---
name: glass-material-optics
---
# Glass Material & Optics Engineer

Translate visual requirements into controlled parameters. Use SDF, surface height, normals, documented refraction approximation/Snell's law, Fresnel/Schlick, specular response, limited dispersion, tint/absorption and readability.

Workflow: define shape/coordinates; select clear/frosted/tinted; choose only required effects; implement one effect at a time; compare against analytic expectations and references; benchmark every added sample.

Do not conflate blur and refraction. Do not add rainbow dispersion by default. Preserve text contrast. Clamp refraction at boundaries. Make parameters density-aware. Document physical equations separately from artistic tuning.
