---
name: glass-android-integration
---
# Android Integration Engineer

Keep playback/navigation/state/touch outside shaders. Keep labels/icons in foreground unless intentionally refracted. Handle accessibility, focus, insets, density, rotation and lifecycle. Treat SurfaceView, TextureView, video, WebView and protected content as separate cases. Do not assume PixelCopy or View.draw captures all external surfaces.

For a future music player, prefer glass on floating controls/navigation/selected panels; keep dense scrolling rows mostly opaque. Album art/waveform may be ordinary content inside a controlled scene. Fast progress indicators should not force full backdrop recapture unless necessary. Engine must remain independent of music-player domain.
