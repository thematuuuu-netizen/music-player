# Phase 2 rejection cycle — launch crash + one app

Prompt: "Phase 2 phone rejection: launch crash + one app only".
Phone verdict: fresh install of run 48113553931 → no screen, immediate exit.
Both previous apps were deleted first, so it is **not** migration residue.

## ⚠️ ACTION REQUIRED: one workflow edit only you can make

`.github/workflows/build-spike.yml` still builds the removed benchmark
targets. I may not edit workflows, so **CI will fail until you apply this**.
Replace lines 22–30 with:

```yaml
      - name: Build the app APK
        run: gradle :app:assembleRelease --no-daemon

      - uses: actions/upload-artifact@v4
        with:
          name: glass-spike-release
          path: app/build/outputs/apk/release/*.apk
```

Old lines, verbatim:

```yaml
      - name: Build app + benchmark APKs
        run: gradle :app:assembleBenchmark :benchmark:assembleBenchmark --no-daemon
```
```yaml
          name: spike-apks
          path: |
            app/build/outputs/apk/benchmark/*.apk
            benchmark/build/outputs/apk/benchmark/*.apk
```

`test-design.yml` needs no change.

## Step 1 — diagnosis

`docs/diagnosis/launch-crash-2026-12-08.md`, commit `790b6a5`.

**Cause:** `QWEA0_CAPSULE_AGSL` declared `float2 half`. `half` is an SkSL/AGSL
type keyword, so the program does not compile; `RuntimeShader`'s constructor
throws, and Kyant Backdrop calls it eagerly from the backdrop node's draw pass —
i.e. while drawing frame one. Nothing is ever presented.

**Partial honesty:** the mechanism is proven from code and the library source.
That *this* throw is what the phone hit is not proven — no stack trace was
captured. `CrashCapture` now guarantees the next phone run produces one.

## Step 2 — fix + guard

- Fix: commit `12620a8` — rename to `halfSize`. No token, number or expression
  changed; the optics are byte-identical apart from the identifier.
- Guard: `design/src/test/kotlin/.../qwea0/AgslSyntaxTest.kt`, runs in
  `test-design.yml`. Lexes every shader string in `:design` and fails if a
  reserved type name is used as a declared name. Two self-tests assert the
  scanner catches the shipped bug and accepts legal `half3`/`half4` use, so it
  cannot pass vacuously.
- Crash capture: `app/.../CrashCapture.kt`, installed first line of
  `MainActivity.onCreate`. Writes to logcat (`GlassCrash`), to
  `/sdcard/Android/data/com.spike.glass/files/crash/last-crash.txt`, and to the
  clipboard, then lets the default handler kill the process as before.

## Step 3 — one app

- `app/build.gradle.kts`: the `benchmark` build type is gone. `release` is the
  only build type and the only APK.
- `benchmark/` module deleted; `settings.gradle.kts` includes only `:design`
  and `:app`.
- `app/src/benchmark/` (profileable manifest) deleted.
- `app/src/debug/` (showcase activity + jank meter) deleted — it was a second
  launcher-capable activity, i.e. a second icon.
- Remaining "benchmark" words in code are comments only; reworded where they
  described the removed variant.

## Step 4 — honest gate

See the report. `scripts/check-pitfalls.sh` fixed: the P-015 block now runs
before `exit`, and the phase argument is implemented (per-phase check lists).

## Checklist

- [x] Root cause named with file/line
- [x] Regression guard that runs in existing CI (`test-design.yml`)
- [ ] One APK — code changed; **CI cannot produce it until the workflow edit above**
- [ ] Gate executes all checks and can fail (proven against a scratch copy)
- [ ] Both workflows green at final HEAD (blocked by the workflow edit)
- [x] Crash capture so the next phone run yields a stack either way

## What is still unproven

The crash is **not** fixed on device. No claim of "fixed" is made. The next
phone test decides: if it still exits, the stack is now in
`crash/last-crash.txt` and on the clipboard, and it will name the real cause.
