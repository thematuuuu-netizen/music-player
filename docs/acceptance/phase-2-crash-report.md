# Phase 2 rejection cycle — report

```
Receipt:    branch arena/0ba8fb49-music-player
            HEAD before c50402f6d16ca06de86635818661a2865ee21abe
            HEAD after  2cd4da40864a2cd9ee76c49c3ecfe3d58f480c65
            working tree clean
```

## First, a sandbox note (read this)

The sandbox was re-cloned: local history was gone and the branch sat at
`75318cd` with every earlier commit present only as uncommitted files. I fetched
`origin`, compared tree hashes (`7f0e2ff…` both sides) to prove nothing was lost,
and reset the branch to `c50402f` before touching anything. No work was
recreated or reordered.

## Done

1. **Root cause found and fixed.** `QWEA0_CAPSULE_AGSL` declared
   `float2 half = uSize * 0.5;`. `half` is an SkSL/AGSL **type keyword** (as in
   `half4`), so the program does not compile. `RuntimeShader`'s constructor
   throws, and Kyant Backdrop calls it eagerly from `runtimeShaderEffect`
   (`effects/RenderEffect.kt:28-31` → `RuntimeShaderCache.kt:14-16`) inside the
   backdrop node's **draw** pass — i.e. while drawing frame one. Nothing is ever
   presented. Renamed to `halfSize`; every number and expression is unchanged.
   — `12620a8`
2. **Diagnosis committed before the fix**, with the ruled-out list. —
   `790b6a5`, `docs/diagnosis/launch-crash-2026-12-08.md`
3. **Regression guard that runs in existing CI.** `AgslSyntaxTest`
   (`:design`, runs in `test-design.yml`) lexes every shader string in the module
   and fails if a reserved type name is used as a declared name. Two self-tests
   prove the scanner catches the shipped bug and accepts legal `half3`/`half4`,
   so it cannot pass vacuously. — `12620a8`
4. **Crash capture for the next phone run.** `CrashCapture.kt`, first line of
   `MainActivity.onCreate`: logcat tag `GlassCrash`, a file at
   `Android/data/com.spike.glass/files/crash/last-crash.txt`, and the clipboard,
   then the default handler kills the process exactly as before. — `12620a8`
5. **One app only.** The `benchmark` build type is gone; `release` is the only
   build type and the only APK. `benchmark/` module, `app/src/benchmark/` and
   `app/src/debug/` (the showcase activity — a second launcher-capable activity)
   are deleted; `settings.gradle.kts` includes only `:design` and `:app`. —
   `b3fc784`
6. **The gate is honest.** P-015 moved above the exit; the phase argument is
   implemented (`1..5`, omitted = all, unknown = exit 2); the summary prints the
   phase and how many checks ran; P-012 now matches imports rather than the word
   in a comment; a P-020 check was added. — `35c01d7`
7. **P-020 recorded** in `docs/KNOWN-PITFALLS.md` with symptom, proven cause and
   the guard that now catches it.

## Not done

1. **`build-spike` is red at final HEAD — by design, waiting on you.**
   Its command still names `:app:assembleBenchmark :benchmark:assembleBenchmark`.
   Both are deleted, so Gradle stops before compiling anything. I may not edit
   `.github/workflows/`, and you asked for the exact lines instead. They are
   below and in `docs/acceptance/phase-2-crash.md`.
2. **No `:app` compile evidence since the variant removal.** This is the honest
   hole. `test-design.yml` compiles `:design` only; `build-spike.yml` fails at
   task selection, before any Kotlin compiles. The last run that actually
   compiled `:app` was `790b6a5` (green), which contains the `halfSize` fix and
   `CrashCapture`'s first version. Since then `:app` changed in:
   `app/build.gradle.kts`, deletion of three files in `app/src/debug/` and one
   in `app/src/benchmark/`, two comment-only edits, and one real fix
   (`Build.SDK_INT` → `Build.VERSION.SDK_INT`). The deletions cannot break
   compilation (nothing referenced them; `grep` = 0 hits). The remaining risk is
   the `build.gradle.kts` build-type edit. That is unproven until the workflow is
   fixed and a build runs.
3. **I pushed a broken `:app` and did not check.** `12620a8` failed to compile
   (`Unresolved reference 'SDK_INT'`) and I only read the annotation two steps
   later. The prompt says never wait for a build to push; it does not say never
   look at the result. I should have checked before the next commit. Fixed in
   `2cd4da4`.
4. Phase 3/4/5 untouched, per scope. Per-icon enlargement still not drawn (open
   Phase 2 item, not claimed).

## Evidence

- Root cause: `docs/diagnosis/launch-crash-2026-12-08.md`;
  `design/.../qwea0/Qwea0Capsule.kt:110` before, `:110-118` after.
- Library path: `backdrop/.../effects/RenderEffect.kt:20-33` (eager
  `RuntimeShader(...)`), `RuntimeShaderCache.kt:14-16` (`getOrPut` → constructor).
- Reachability: `SettingsRepository.kt` default `V3` + rung 3; `GlassTier.kt:41-43`
  (`lensAllowed = SDK_INT ≥ 33`); `BackdropBackend.kt:67-69` → `qwea0Capsule`.
- Guard: `design/src/test/.../qwea0/AgslSyntaxTest.kt`; `test-design.yml:28`.
  Green run: `test` @ `2cd4da4` = success.
- One app: `settings.gradle.kts:32` (`listOf("app")`), `app/build.gradle.kts:24-36`
  (single `release`), `grep -rn "assembleBenchmark\|src/benchmark\|:benchmark"
  --include=*.kts --include=*.kt` → only comments.
- `grep -rn "FrameJankMeter\|ShowcaseActivity\|ShowcaseScreen\|com.spike.glass.benchmark"`
  → 0 hits.
- Gate failures proven on scratch copies (below).

## Pitfalls

```
P-011  archisvaze rim            -> grep specularRim              -> PASS
P-012  Material components       -> import match                  -> PASS
P-015  raw literals in screens   -> now reachable, grep           -> PASS
P-020  AGSL type keyword as name -> AgslSyntaxTest (CI) + grep    -> PASS (fixed this cycle)
P-010  skills present            -> 14 files                      -> PASS
P-005  migration                 -> unchanged this cycle          -> not re-run
```

## Script

```
$ sh scripts/check-pitfalls.sh 2
check-pitfalls: OK (phase 2, 24 checks)
```

Gate proven able to fail (scratch copies, real repo untouched):

```
# P-011 reintroduced
P-011 FAIL rim
check-pitfalls: FAILED (phase 2, 24 checks)          exit=1

# P-015 — the check that used to be dead code
P-015 FAIL raw colour literal
check-pitfalls: FAILED (phase 2, 24 checks)          exit=1

# P-020 — a shader naming a variable 'half'
P-020 FAIL AGSL type keyword used as a name
check-pitfalls: FAILED (phase 2, 24 checks)          exit=1

# phase argument respected: same P-015 violation, phase 1
check-pitfalls: OK (phase 1, 23 checks)              exit=0   (P-015 is phase-2)
```

## ⚠️ Workflow change only you can make

`.github/workflows/build-spike.yml`, replace lines 22–30 with:

```yaml
      - name: Build the app APK
        run: gradle :app:assembleRelease --no-daemon

      - uses: actions/upload-artifact@v4
        with:
          name: glass-spike-release
          path: app/build/outputs/apk/release/*.apk
```

Old line 22–23: `- name: Build app + benchmark APKs` /
`run: gradle :app:assembleBenchmark :benchmark:assembleBenchmark --no-daemon`
Old lines 27–30: `name: spike-apks` with the two `apk/benchmark/*.apk` paths.

`test-design.yml` needs no change.

**Until you apply it, CI cannot produce an APK at all**, so criterion 3 and
criterion 5 cannot both be met this cycle. That is a consequence of the
no-workflow-edit rule, not a missing implementation.

## The artifact for the phone retest

After the workflow edit, the single artifact is **`glass-spike-release`**
containing `app-release.apk` (`applicationId com.spike.glass`). There is exactly
one launcher icon. There is no run link yet — the current HEAD produces none, and
I will not point you at a stale one.

## Not proven

- **The crash is not proven fixed on device.** The mechanism is proven from code
  and library source; that this throw is what the POCO hit is not. The next run
  decides, and if it still exits, `crash/last-crash.txt` and the clipboard will
  carry the real stack.
- **`:app` compiles at this HEAD.** No CI job compiles it (see Not done 2).
- **The release APK works.** It has never been built (only `benchmark` was), it
  is R8-minified, and if the crash has a second cause the capture will show it.
- **`AgslSyntaxTest` covers `HaloGradient.kt`.** It does not — that file is in
  `:app`, which has no CI test task. Checked by hand with the same scanner;
  clean, but a one-off, not a guard.

## Claims

- I believe `half` is rejected by SkSL as a variable name. The AGSL/SkSL source
  (`ramose` issue language: "an SkSL keyword, type or builtin, such as flat,
  half or sin") and the fact that a type keyword cannot be an identifier support
  it, but I could not execute SkSL here to watch it fail.
- I believe the deletion of `app/src/debug` and `app/src/benchmark` is
  compile-safe: nothing references them and the manifests only added non-launcher
  or profileable entries. Unverified by a compiler.
- I believe R8 on `release` without tree-shaking rules for Kyant Backdrop is a
  latent risk (reflection-free here, so probably fine) — unproven either way.

## For user

1. **Apply the workflow edit above.** Nothing else can be retested before it.
2. Then install the single `app-release.apk` and retest launch.
3. If it still exits immediately: open the crash file at
   `Android/data/com.spike.glass/files/crash/last-crash.txt` (or paste the
   clipboard — press and hold in any text field) and send it. That is the one
   thing I cannot get any other way.
4. Tell me whether the *single* icon now installs and appears — the second-app
   complaint should be gone, but that is your call on the phone.
