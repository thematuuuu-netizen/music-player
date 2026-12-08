> **RETIRED.** QWEA0 is no longer a glass source. User decision: "the tab bar
> must be EXACTLY liquidum" and "QWEA0 glass is OUT". The material was replaced
> by `design/.../glass/LiquidumCapsule.kt`; the live mapping is
> `docs/specs/liquidum-mapping.md`.
>
> This file is kept unedited below, as the record of values that were in use and
> of how they were derived, so the change is auditable. Nothing here is applied
> by the app any more.

# QWEA0 → app parameter mapping

Source of the panel values: the user's screenshot of QWEA0's demo settings
panel, transcribed into `docs/specs/design-tokens.json` → `qwea0`. They are
**target look values**, not QWEA0 source fields, so each one is mapped here to
the QWEA0 field or shader term it most closely corresponds to, with its unit,
its reference length, and the value that results at our capsule height.

Reference checkout: `QWEA0/Liquid-Glass-Android` @ `main`, cloned
2026-12-08. Paths below are relative to that repo root.

The panel is `GlassTextPrototypeView`'s own parameter set — confirmed because
its `param_blur` slider range is `0..60`, which is the only QWEA0 slider whose
range tops out at the panel's `blur = 60`, and because `specular = 2.49`
equals that class's `specStrength` default **exactly**
(`app/src/main/java/com/example/liquidglass/GlassTextPrototypeView.kt:224`).
Slider rows: `app/.../ProfessionalDemoActivity.kt:877-903`.

## Reference length

Two panel values are **ratios × a reference length**:

- in QWEA0's text prototype the reference is the text size
  (`autoBevel = textSizePx * bevelFactor`, `autoRefract = textSizePx * refractFactor`,
  `GlassTextPrototypeView.kt:237,239`);
- for a capsule the matching reference is its **short side**, because that is
  the axis the bevel/refraction bands run along. At `capsuleHeightDp = 64`
  the short side is 64 dp.

This substitution is a **claim**, not a QWEA0-documented rule: QWEA0 defines
the ratio against its own reference, and the capsule is a different shape.
It is the part of this mapping most in need of a phone screenshot.

## Table

`px` values are device pixels; the reference device is 3.0× (407×904 dp).

| token | panel | QWEA0 field / shader term (file:line) | unit | denominator | value at 64 dp capsule |
|---|---|---|---|---|---|
| `blur` | 60 | `blurRadius` (`GlassTextPrototypeView.kt:219`), slider `param_blur` 0..60 (`ProfessionalDemoActivity.kt:880`) | device px | — (px is the field's own unit) | **60 px** = 20 dp @3× |
| `bevel` | 0.04 | `bevelFactor` (`:198`), slider 2..30 ÷100 (`:883`) | ratio × reference | short side | **2.56 dp** = 7.7 px @3× |
| `refraction` | 0.66 | `refractFactor` (`:212`), slider 2..70 ÷100 (`:886`) | ratio × reference | short side, then QWEA0's adaptive cap | raw **42.24 dp**, capped to **26.07 dp** (see below) |
| `dispersion` | 0.23 | `dispersion` (`:222`), slider 0..60 ÷100 (`:889`) | unitless | — | **0.23** |
| `specular` | 2.49 | `specStrength` (`:224`), slider 0..400 ÷100 (`:892`) | unitless multiplier | — | **2.49** (identical to QWEA0's default) |
| `innerShadow` | 2.07 | `innerShadow` (`:228`), slider 0..250 ÷100 (`:895`) | unitless multiplier | — | **2.07** |
| `saturationPercent` | 167 | `saturation` (`:230`), slider 50..220 (`:898`); 100 = original | percent | — | **satFactor 1.67** |
| `tintAlphaPercent` | 86 | `tint` alpha (`:232` `Color.argb(58,255,255,255)`), slider 0..120 (`:901`) | alpha | — | **a = 0.86 white** — user's chosen value, kept |

### Refraction cap (why 42 dp becomes 26 dp)

QWEA0 does not use `refractionHeight` raw on small shapes; with
`adaptiveLensScale` it clamps
(`liquidglass/.../LiquidGlassView.kt:1487-1489`):

```
refPx     = 110dp * density
refractCap = 0.7 * minDim * min(1, minDim / refPx)
```

At `minDim = 64 dp`: `min(1, 64/110) = 0.582`, so
`cap = 0.7 × 64 × 0.582 = 26.07 dp`. The panel ratio's raw result (42.24 dp)
is above that cap, so the cap wins — this is QWEA0's own small-control
behaviour, which is exactly the "do not copy demo-scene numbers" the prompt
asks for. `bevel` is likewise capped by QWEA0 at `0.3 × minDim = 19.2 dp`;
2.56 dp is far below it, so no clamp applies.

## Where each value lives in our code

| token | our constant | file |
|---|---|---|
| all eight | `Qwea0Values` | `app/src/main/kotlin/com/spike/glass/app/ui/glass/Qwea0Material.kt` |
| shader terms | `Qwea0CapsuleShader` (AGSL) | same file |

The shader is a port of QWEA0's optic chain in `GlassLensRenderer.kt`
`LENS_AGSL` (rounded-box SDF → thickness profile → screen-space normal →
refraction → dispersion → symmetric rim lobes + facing-side glow), with the
two terms QWEA0 only has in its text prototype added by name:
`innerShadow` (its band `col *= 1 − 0.45·ish`, `GlassTextPrototypeView.kt:164-165`)
and `specStrength` as the rim multiplier.

## Deliberate deviations, stated

1. **Not a blur-then-shader pipeline.** QWEA0 records a backdrop, applies
   `RenderEffect` blur, then runs the lens shader. We keep our single shared
   capture and do the blur inside our existing frost pass, feeding the lens.
   Same optic order, one capture, no second effect node (performance law).
2. **`tintAlpha` 86 % is high.** QWEA0's own tints are 14.1 % / 7.8 %
   (`GlassMaterial.kt` `baseTint`). 86 % white will read as near-white frosted
   glass and will hide most of the backdrop. It is kept because the user chose
   it; it is the single value most likely to need a phone correction.
3. **Liquid merge (`smin` between two shapes) is not ported** — the user set it
   aside. The shader keeps the single-shape path only.
