---
name: glass-adaptive-quality
---
# Adaptive Quality Engineer

Tiers: Premium (refraction/Fresnel/highlight/limited dispersion; blur only within budget), Standard (moderate refraction/tint/highlight/controlled blur), Economy (reduced sampling/no dispersion/reduced blur), Fallback (tint/gradient/border/2D highlight).

Inputs: API and actual graphics capability, measured frame percentiles, missed deadlines, thermal, Battery Saver, refresh rate, accessibility and Reduce Motion.

Use hysteresis; never select solely by brand/chipset name; keep manual override; preserve control functionality; do not invent thresholds before device tests. Report tier, reason, triggering metrics and cooldown state.
