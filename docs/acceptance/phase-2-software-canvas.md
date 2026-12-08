# Cycle 3 — the real launch crash: RuntimeShader on a software canvas

```
Receipt:    branch arena/0ba8fb49-music-player
            HEAD before  c81363d   (audit only — the fix was not yet written)
            HEAD after   6af5f24
            working tree clean
            build-spike  run 48142182985 @ 6af5f24 — success
            test-design  run 48142113627 @ 6af5f24 — success
            artifact     glass-spike-release, 5,768,692 bytes
```

**Nothing below is a device claim. The app has not been launched on the phone by
me, and this cycle does not end until you install it and it stays on screen.**

---

## 1. The crash, with the site named

Phone trace:

```
java.lang.IllegalArgumentException: Software rendering doesn't support RuntimeShader
  at android.graphics.BaseCanvas.throwIfHasHwFeaturesInSwMode
  at android.graphics.BaseCanvas.drawRect
  at android.graphics.Canvas.drawRect
  at q2.i / at vv.R                 (R8-renamed)
```

The site is `app/src/main/kotlin/com/spike/glass/app/ambient/HaloGradient.kt` —
the no-cover Halo in the dock's mini player. It created a `RuntimeShader`,
assigned it to `Paint.shader`, and drew it with `Canvas(bmp).drawRect(...)` where
`bmp` was an `ARGB_8888` `Bitmap`. **A `Canvas` built from a `Bitmap` is a software
canvas**, and Android rejects hardware-only features on it with exactly that
message. The two `q2`/`vv` frames are `HaloGradient` and its caller after R8.

Why it happened on the very first frame: `PlaybackState` starts at
`initialIndex = 0`, song 0 is not in `COVERED_SONGS`, so the dock draws the
no-cover mini player — and therefore the Halo — while drawing frame one. No user
action was needed to crash.

## 2. Audit first, and what it cleared

`docs/audits/software-canvas-audit.md` was committed and pushed **before** the fix
(`c81363d`). It covers 12 shader/effect sites, every offscreen render, the
backdrop/capture path end to end, the manifest/window flags, the Halo pixel cap,
the QWEA0-via-Backdrop path, and the reference comparison.

Result: **one** site in the crashing class. Everything else is safe for a reason
that the audit states:

| Site | Target canvas | Verdict |
|---|---|---|
| `HaloGradient.kt` Halo | `Canvas(Bitmap)` — **software** | **crashing** (the trace) |
| QWEA0 capsule AGSL | `RenderEffect` on a `RenderNode` — hardware | safe |
| Kyant Backdrop chain | `GraphicsLayer` + `RenderEffect` — hardware | safe |
| `CoverArt.kt:74` | `Canvas(Bitmap)` — software, **no shader** | safe |
| `CoverPaletteCache` | software read-only `getPixels` | safe |
| `NowPlayingScreen.kt:271` SeekBar | Compose `DrawScope` — hardware | safe |

Manifest: no `hardwareAccelerated="false"`, no `setLayerType`, no software layer
anywhere. The software canvas was ours, not the platform's.

**Reference comparison, the part that predicts this bug:** QWEA0 only ever reaches
a shader through `renderNode.setRenderEffect` and its `Canvas(bmp)` sites use
plain `LinearGradient`/`RadialGradient`. Kyant records into a `GraphicsLayer` and
applies a `RenderEffect`, guarding with `isRuntimeShaderSupported()`; its one
shader paint draws on the window canvas. Both of them keep shaders on the GPU.
"For the capsule we match the references; for the Halo we invented a pattern no
reference uses." The one place we diverged is the one place that crashed.

On the previous `half` fix: it was a **real defect** and it is still fixed, but it
was not this crash. Two different faults, one of which the logs never showed
because the process died before it could print anything about the second.

## 3. The fix, one commit, one mechanism

`9a13ce0` — *Halo draws its RuntimeShader on the hardware canvas, not into
Canvas(Bitmap)*.

`HaloRenderer.draw(scope: DrawScope, …)` sets the uniforms and calls
`scope.drawRect(brush = ShaderBrush)` inside Compose's draw pass, so the shader
runs on the window's hardware canvas. That is the documented AGSL-in-Compose path
and the same GPU-side approach both references take. No token, expression or
uniform changed: same AGSL, same `halo.*` values.

The fix removes three things that only existed to serve the software bitmap — the
bitmap itself, its `Paint`, and the 128 px render cap — and the `pixelDensityCap`
parameter went with them (`44683db` also removes the now-unapplied
`halo.pixelDensity` token, so nothing claims a render scale that no longer exists).

**One consequence you should know before judging the screen:** the Halo used to be
rasterised at 128 px and upscaled. It now draws at full device resolution. The
AGSL is resolution-independent, so the intended look is the same — but the old cap
made it soft, and the new render is sharp. That is a visible difference, and it is
the one place this fix could change what you see. If you prefer the soft version,
say so and I will reproduce the upscale properly (a scaled node, not a shader on a
CPU canvas).

## 4. Guard, and proof it actually fails

`SoftwareCanvasGuardTest` in `:design` scans `:app` **and** `:design` sources,
strips comments and literals with a hand-written character scanner, and fails when
a file both creates a `RuntimeShader` and rasterises into a bitmap canvas. It
fails rather than skipping if it cannot find its inputs. P-021 records the symptom,
the exact exception, the mechanism, every site and the guard.

Proof it is not decorative — I created a temporary file recreating the shipped
pattern and let CI run (`7c9610d`), then reverted (`d434bfd`):

```
P-021 guard: shader files = 2 [HaloGradient.kt, P021ProofOfDetection.kt] ;
             offenders = 1 [.../app/tmp/P021ProofOfDetection.kt]
conclusion: failure
```

And at final HEAD:

```
P-021 guard: scanned 68 files under 2 source roots
P-021 guard: shader files = 1 [HaloGradient.kt] ; offenders = 0 []
P-021 guard: self-test shipped pattern caught = true
P-021 guard: self-test fixed pattern false-positive = false
P-021 guard: self-test prose leaks a shader = false
conclusion: success
```

`CrashCapture` is untouched and still first in `MainActivity.onCreate`, so if this
does not fix it, the next launch leaves the real trace in `last-crash.txt` and on
the clipboard.

## 5. Phase 1–2 items the audit found broken, fixed this cycle

| Item | Was | Now |
|---|---|---|
| Per-icon enlargement | computed every frame, **drawn by nobody** | baked into the atlas on 6 quantised levels (`4efef42`) |
| `ICON_FALLOFF` doc | claimed neighbours are inside the falloff at rest; at 5 tabs `spacing/pill ≈ 0.87 > 0.75`, so they are not | corrected; behaviour unchanged |
| `halo.pixelDensity` | a token applied nowhere | removed |
| `:app` unit tests | existed, ran in no CI job | `:design`'s job runs them too, via a task edge — no workflow file touched |
| "render capped at 128 px" | true, then false | `phase-2.md` corrected |

That last row is worth naming: the Phase-2 acceptance table was describing a
render path that had just been deleted. An audit that only lists what is still
broken will keep missing claims that quietly went stale.

**Deferred, with the phase named:** the bass pipeline (`bass.bandHz`, `fftSize`,
`smoothing`, `brightnessCapPercent`) has no producer — no `Visualizer`, no FFT.
That is Phase 5 work and it is not half-built here.

**Still blocked on you:** the R8 `mapping.txt` upload. Deobfuscated traces need a
one-line `upload-artifact` step in `build-spike.yml`; I may not edit workflows.

## 6. What I could not do

1. **I cannot read CI job logs.** Both `gh run view --log` and the test-report
   artifact redirect to `productionresultssa13.blob.core.windows.net`, which this
   environment cannot reach. Every CI statement above comes from check-run
   annotations on `api.github.com`, which do reach me. This is why the guard
   reports through `::notice::`, and why an early version failed in CI with a
   message I could not read — I had to rewrite the guard blind and verify the
   replacement locally before pushing it.
2. **No local JDK.** Nothing here was compiled on this machine. Each compile claim
   is a green run at that exact SHA.
3. **No phone.** The crash fix is unverified on hardware.

## 7. Next step, and it is yours

Install `glass-spike-release` from run
[48142182985](https://github.com/thematuuuu-netizen/music-player/actions/runs/48142182985)
and launch it.

- **It stays on screen** → tell me what the dock looks like, especially the Halo's
  sharpness (§3) and the tab drag (§5). Phase 2 is still not accepted until you say
  it is.
- **It still dies** → the trace is in `Android/data/com.spike.glass/files/crash/last-crash.txt`
  and on the clipboard. Send it. A trace that survives `CrashCapture` is the next
  thing I work on, and I will not guess at it again.
