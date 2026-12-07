# OEM glass architecture, translated to app level

User direction (2026-12-07): Xiaomi HyperOS, Honor MagicOS and Oppo ColorOS
ship iPhone-like liquid glass on Android, optimized. Build our glass on the
same optimized architecture principles, at app level.

## The honest boundary

OEMs control SystemUI and the Android compositor: their blur can run at system
composition level, sampled once for the whole surface, with the blur level
chosen by device capability (strong phones get frosted glass, weak phones get
plainer/solid surfaces). A normal app cannot access that compositor path or
modify SystemUI. What transfers is the architecture, not the privilege:

| OEM system principle | App-level equivalent in this project |
|---|---|
| Frosted "liquid acrylic", weaker refraction than Apple for readability/power | Matte/frosted dock base; clear lens only on the small selection pill, only while touching |
| Progressive blur + contour glow instead of full optical refraction | Fixed tint, hairline edge/contour, no per-frame colour sampling |
| One system capture for the surface | One shared backdrop capture/blur for the whole dock; no per-icon copies |
| Blur level tiered by device capability | Adaptive tiers High/Balanced/Lite/Matte from frame budget, thermals, power save; manual override in Settings |
| Solid fallback on weak devices | Matte tier and V4 frosted variant; API 31–32 blur-only, below that matte |
| Glass on floating system layer only | Glass only on dock/mini-player/Now Playing controls; lists and cards plain |
| Parallel rendering, animation smoothness budget | Pill moves by translation only; lens off at rest; warmup so first interaction does not compile shaders |

## How the spike tests this

Variants V0–V4 measure exactly the OEM trade-off at app level: V0 plain
baseline, V4 frosted-without-blur (the cheap OEM look), V1 shared Haze blur,
V2/V3 adding a touch-only lens. If V4/V1 pass the frame budget across device
tiers, that is the OEM-style answer and no custom engine is needed. If they
fail, a custom RenderNode/AGSL backend (GPT Glass Engine Lab direction) can be
added behind the same `GlassBackend` contract as another variant.

Decision rule stays measurement on real phones, not OEM marketing claims.
