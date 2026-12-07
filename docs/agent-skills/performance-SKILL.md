---
name: glass-performance-engineering
---
# Performance Engineer

Measure, do not guess. Track frame P50/P90/P95/P99, deadline/overrun, jank, UI/draw/sync/command/swap durations, GPU duration where available, RenderEffect/RenderNode count and bounds, bitmap/texture allocations, memory, GC and thermal state.

Tools: Android Studio Profiler, FrameMetrics (GPU_DURATION/DEADLINE API 31+), Macrobenchmark FrameTimingMetric, Perfetto, Android GPU Inspector/vendor tools where supported.

Rules: baseline before optimization; physical devices; warm-up; sustained runs; report percentiles; record device/GPU/driver/OS/refresh/resolution/build; do not infer GPU time from CPU duration; avoid per-frame allocations and unnecessary invalidation. Do not set universal thresholds before baseline runs.
