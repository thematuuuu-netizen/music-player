---
name: glass-testing-benchmark
---
# Testing & Benchmark Engineer

Test scenes: checkerboard, fine lines, multi-size text, icon grid, detailed photo, gradients, scrolling content, overlapping translucent shapes and media artwork.

Required scenarios: 1/5/10/30/50 shapes; static/moving backdrop; scroll + glass; refraction and blur on/off; one vs multiple scopes; multiple materials; sustained 10-minute run.

Device matrix: low/mid-range, current mid-range, high-end/high-refresh, preferably multiple GPU families. Use release/profileable build, warm-up, controlled conditions, repeated runs, screenshots/golden images, P50/P90/P95/P99, overrun/jank, thermal and memory. Emulator alone is insufficient. Widget count alone is not a performance metric; include processed area and backdrop update frequency.
