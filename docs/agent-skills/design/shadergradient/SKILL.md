---
name: shadergradient
description: Soft animated 3-colour gradient in the manner of ruucm/shadergradient, ported to Android AGSL. Use for no-cover artwork, lyrics background and audio-reactive ambient.
---

# ShaderGradient (ruucm) — Android port rules

Source: ruucm/shadergradient (MIT). The original is React/three.js: a
noise-displaced 3D mesh (plane, sphere or waterPlane) shaded with three
colours, plus lighting and film grain. Do NOT embed three.js/WebView.
Port the mechanism and parameter model to one AGSL fragment shader:
a height field from animated noise, three palette colours mixed by
height/position, a lighting term from the height gradient (fake normal),
optional fine grain. The soft flowing look comes from displaced-surface
lighting, not from blurred flat blobs.

## Parameter model (official names, official defaults)

- `type`: plane | sphere | waterPlane. For this app: waterPlane feel
  (gentle surface), full-bleed background.
- `color1/color2/color3`: exactly three colours, taken from the cover
  palette extraction (dominant / vibrant / muted). Never hand-picked
  per song, never more than three stops.
- `uSpeed` (default 0.4): animation speed. This app wants SOFT and
  SLOW: start at 0.15-0.25, never above 0.4.
- `uStrength` (default 4): noise displacement height. Soft look:
  moderate, 2.5-4; too high reads harsh and wrinkled.
- `uDensity` (default 1.3): noise density. Soft look: 1.0-1.4.
- `uFrequency` (default 5.5): noise frequency. Soft look: 4-5.5;
  higher = busier, harsher.
- `uAmplitude` (default 1): spiral amplitude, keep 1.
- `brightness` (default 1.2) with `lightType='3d'` ambient lighting.
- `reflection` (default 0.1): keep low, 0.1.
- `grain`: on, subtle film grain; `grainBlending` low. Grain must not
  shimmer: static or near-static pattern, never per-frame random noise.
- Camera (cDistance 3.6, cPolarAngle 90, cAzimuthAngle 180, fov 45):
  in the AGSL port these become the view tilt/scale of the height
  field; keep the surface reading as a gently tilted plane, not flat
  wallpaper and not a sphere.

Presets in the original (halo, pensive, mint, interstella, nightyNight,
violaOrientalis, universe, sunset, mandarin, cottonCandy) are parameter
sets in this same model; borrow their parameter ranges, not their
colours — colours here always come from the cover palette.

## Softness rules (user verdict: harsh = failure)

- Colour transitions are wide and smooth (smoothstep over a broad
  height range); no hard bands, no sharp ridges, no posterisation.
- Lighting term is gentle: brightness variation across the surface is
  a soft sheen, not specular highlights.
- Motion is slow drift; a full visible change takes many seconds.
- Verify softness on device screenshots, not from parameter values.

## Audio-reactive visualizer (this app)

- The gradient animates only while music plays; on pause it eases to a
  stop at the current phase (never resets time, never jumps).
- Low-frequency energy (kick/bass band, roughly 20-150 Hz) from the
  app's own playback PCM drives brightness and excitement STRICTLY
  PROPORTIONALLY to bass magnitude: small bass = small change, large
  bass = larger change. The level follows the magnitude through a
  smoothing envelope in BOTH directions (no instant attack), so the
  surface never blinks, flashes or pulses on the beat. Brightness
  modulation is capped at about +8% and `uStrength` lift is slight;
  if a viewer can point to a flash on a kick, it is wrong.
- No microphone permission: analyse the app's own audio stream only.
- Reduced-motion setting disables reactivity and drift.

## Performance law

- One AGSL shader, bounded octaves, no per-frame allocation, frame
  rate capped (30 fps is enough for this softness), zero frames at
  rest/paused, nothing running on hidden screens.
- Gradient only where nothing is copied: no-cover artwork slot and
  lyrics background. With a cover, artwork is feathered into ambient
  colour extracted from that cover.

## Chosen preset: 00 Halo (user screenshots, 2026-12-08)

Use these exact parameter values as the app's gradient settings.
Colours are the preset's example only; in the app the three colours
come from the cover palette in the same roles.

- Shape: type `plane`, Noise Strength (`uStrength`) 2.4,
  Noise Density (`uDensity`) 0.5, Pixel Density 0.4.
  (An earlier screenshot the same minute showed density 1.5 / pixel
  1.3 before the user tuned them down; the later values win.)
- Colours: color1 `#ff5005`, color2 `#dbba95`, color3 `#d0bce1`
  (example roles), Grain on, Environment on, Brightness 1.3.
- Motion: Animate on, Speed (`uSpeed`) 0.2, Range on, range 0-20.
- View: Distance (`cDistance`) 1.96, Camera azimuth 180, polar 90,
  Object Position x -1.4, y 0, z 0, Object Rotation x 0, y 10, z 50,
  Field of view 90.

In the AGSL port, map View values to the height-field tilt/scale so
the surface reads the same: close camera (1.96), wide fov (90),
surface offset left (-1.4) and rotated (y 10, z 50). Pixel Density
0.4 is also the performance model: render the gradient at reduced
resolution and upscale; softness hides it and it stays light.

## Sensitivity (standard visualizer values, softened for gradient)

- Bass band 20-140 Hz, FFT window 4096 samples, level normalised in
  dB to 0..1, then smoothed with factor 0.85
  (`level = 0.85*prev + 0.15*now`) — the standard bass smoother.
- Reaction gain is deliberately below visualizer norms (backgrounds
  may swing 10-30% there): brightness at most +8%, surface lift
  slight, both strictly proportional to the smoothed level. Not so
  sensitive that it is constantly bright or reacts to every small
  bass note; only fat bass/kick moves it visibly.
- This animated, bass-sensitive gradient exists ONLY where there is
  no cover: no-cover Now Playing and the lyrics background. With a
  cover, Now Playing is static: feathered cover edge over palette
  ambient, no motion, no bass reaction.
