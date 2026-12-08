---
name: ambient-artwork
description: Cover artwork dissolving into its own ambient background — feathered edge over a twisted, blurred artwork backdrop (Apple Music technique). Use for Now Playing artwork and lyrics background.
---

# Ambient artwork: feathered cover over twisted artwork backdrop

Sources: reverse engineering of Apple Music's background (aadishv.dev,
building on Sam Henri Gold's analysis) and standard feather/gradient
mask practice. No ready-made agent skill for this exact effect was
found; this file is the project's distilled specification.

## How Apple Music actually does it (not palette sampling)

The flowing background is NOT extracted palette colours blended
together. It is copies of the artwork itself, layered and twisted,
with a blur shader on top:

1. Stack 4 square copies of the artwork sized 25%, 50%, 80% and 125%
   of viewport width. The two largest only rotate in place; the two
   smallest rotate while moving along circular tracks.
2. Twist: rotate coordinates within a radius around an offset, angle
   growing with the squared ratio of distance to radius:
   `ratio = (radius - dist) / radius; angleMod = ratio*ratio*angle`.
3. Gaussian/Kawase blur over the stack.
4. Oversaturate the artwork copies so the result stays vivid after
   blur.
5. Cap at 15 fps, low-power rendering, respect reduced motion.

Port to one AGSL shader sampling the cover texture: same layering,
twist and blur approximation, reduced resolution (pixel density 0.4
model), zero frames when paused/hidden.

## Feathered cover edge (the cover itself)

- The sharp cover sits over the ambient backdrop with a feathered
  gradient alpha mask: fully opaque in the centre, fading to fully
  transparent at all four edges, feather width roughly 25-33% of
  cover size per side, smoothstep falloff (never linear, never a
  narrow band).
- No square boundary, corner or hard line may be visible; edge
  colours mix into the backdrop because the backdrop is the same
  artwork, twisted and blurred.
- The mask is static and computed in the shader from UV distance to
  edge; never rebuilt per frame, no extra raster pass.
- Corners feather as a rounded-rectangle distance field, not four
  independent linear fades (which leave corner artifacts).

## Rules

- With a cover: feathered artwork over twisted-artwork ambient.
- Without a cover: shadergradient Halo settings (see that skill).
- Lyrics background: the ambient backdrop alone, dimmed for legibility,
  contrast measured on the actual surface.
- Bass reactivity, if applied, is proportional and never blinking
  (see shadergradient skill).

## Static when a cover exists (user, 2026-12-08)

With a cover, Now Playing does not move: feathered cover edge
dissolving into palette ambient, no animation, no bass reaction.
The animated bass-sensitive gradient replaces it only when the song
has no cover, and in the lyrics background.
