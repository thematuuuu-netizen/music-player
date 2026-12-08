# Launch crash — diagnosis (Phase 2, phone verdict 2026-12-08)

Status: **root cause identified from code**. Not yet executed on a phone.

## Symptom

Fresh install of the arm64 artifact from CI run 48113553931, POCO X6 Pro
(arm64-v8a). No screen ever appears; tapping the icon immediately exits.
Both previous apps were deleted first, so this is not old data or migration
residue.

## Root cause

`design/src/main/kotlin/com/spike/glass/design/glass/qwea0/Qwea0Capsule.kt:110`

```agsl
half4 main(float2 coord) {
    float2 half = uSize * 0.5;     // <-- line 110
    float radius = min(half.x, half.y);
    float2 p = coord - half;
```

The shader declares a **variable named `half`**. `half` is a *type keyword*
in SkSL/AGSL (the 16-bit type, as in `half4`). SkSL rejects a type keyword used
as an identifier. The shader therefore fails to compile.

That compile is **eager and throws**:

- `Modifier.qwea0Capsule` calls `runtimeShaderEffect(...)` with
  `shaderString = QWEA0_CAPSULE_AGSL` — `Qwea0Capsule.kt:52-55`.
- Kyant Backdrop's `runtimeShaderEffect` constructs the shader immediately:
  `obtainRuntimeShader(key, shaderString)` → `RuntimeShaderCacheImpl.getOrPut`
  → `RuntimeShader(string)` — `backdrop/.../effects/RenderEffect.kt:28-31`,
  `backdrop/.../RuntimeShaderCache.kt:14-16`.
- `RuntimeShader(String)` compiles in its constructor; a program that does not
  compile throws at that moment. There is no fallback in the library.

## Why it is reached on the first frame of a fresh install

1. Fresh install → no stored settings → `SpikeSettings.variant` defaults to
   `GlassVariant.V3` (`SettingsRepository.kt:52-55`), and migration rung 3 also
   writes `V3` (`:163-170`).
2. `V3` selects `BackdropBackend` (`GlassBackendFactory.kt:20-27`).
3. `CapsuleSurface` asks `backend.capsuleMaterial(spec)` →
   `Modifier.qwea0Capsule` (`GlassDock.kt`, `BackdropBackend.kt:67-69`).
4. `spec.lens` comes from `runtime.paramsFor(tier).lens`, which is
   `lensAllowed` = `SDK_INT >= TIRAMISU` (`GlassTier.kt:41-43`,
   `DeviceProfile.kt:23`). POCO X6 Pro is API 34+, so `lens == true` and the
   shader branch runs.
5. The effect block is executed by the backdrop draw node during the **draw
   pass**, so the throw happens while drawing the first frame — before any
   pixels reach the screen. That matches "no screen loads, immediate exit".

The dock is composed unconditionally in `GlassSpikeApp`, so the path does not
depend on scrolling or on a user action.

## Why CI did not catch it

`RuntimeShader` compilation is a runtime GPU/driver-level operation. `gradle
assemble` and the JVM unit tests never construct one; no instrumented test
calls `Modifier.qwea0Capsule`. The shader string is a plain Kotlin
`String` as far as the compiler is concerned, so a syntax error inside it is
invisible to `:app:compileBenchmarkKotlin`, R8 and JUnit alike.

## Ruled out (checked, not the cause)

| Candidate | Why it is not the cause |
|---|---|
| Halo AGSL | Decoded: uses `half4`/`half3` only as *types*, never as a name; and it is lazily constructed inside `runCatching` (`HaloGradient.kt:84`). |
| Shader uniform mismatch | Every uniform set from Kotlin exists in its AGSL and has matching arity (checked mechanically for both shaders). |
| Missing cover assets | All 7 assets are tracked and present; decode is wrapped in `runCatching`. |
| `DataStore` migration | Runs inside `LaunchedEffect` after first composition, not before it; wrapped `catch` on `IOException`. |
| R8/minification stripping | `benchmark` variant minifies, but the crash is a draw-time shader compile, not a missing class. Noted separately as a risk. |
| `TabSelectionPhysics` `require(count > 0)` | `count = AppTab.entries.size = 5`. |
| Icon `PathBuilder` geometry | Built with typed DSL calls, no string path parsing. |

## What this diagnosis does NOT prove

That the throw is what the phone actually hit. I cannot construct a
`RuntimeShader` here: this sandbox has no Android runtime and no GPU, and the
device stack trace was not captured because nothing wrote it anywhere
reachable. The reasoning above is a code-level proof that *this path throws on
every API 34+ device*; the phone verdict is consistent with it but is not
independent evidence.

To make the next phone test conclusive, this cycle also adds a crash capture
(`CrashCapture`, step 2) that writes the throwable to logcat, to a file, and to
the clipboard before the process dies.
