# Cycle 4 — liquidum-only glass foundation, gradient fix, then stop

```
Receipt:    branch arena/0ba8fb49-music-player
            HEAD before  0fac7ad  (the SHA the prompt named — verified)
            HEAD after   60b25ed (this file's commit)
            working tree clean, 18 commits this cycle, all pushed
            build-spike  run 48176871964 @ 60b25ed — success
            test-design  run 48176809772 @ 60b25ed — success
            artifact     glass-spike-release
            gate         check-pitfalls.sh 2 -> OK (phase 2, 24 checks)
```

**Nothing here is a device claim. No screen was measured, no frame timed, no
phone touched.**

---

## 0. Receipt, and the sandbox note

The prompt said live HEAD `0fac7ad`; the checkout I received was at `75318cd`
with 81 uncommitted files — the sandbox had been re-cloned. I fetched, compared
full tree hashes (local `41bf1eb…` = origin `41bf1eb…`), proved nothing was lost,
and reset to `0fac7ad` before any work. **This happened twice in this session**;
the second time cost one uncommitted change set, which I recovered by comparing
trees again (12 files, all mine, nothing else).

## 1. Step 1 — the mapping doc (done)

`docs/specs/liquidum-mapping.md`, commit `12b4b88`. Read from liquidum at pinned
commit `de1a6e1`, MIT (notice reproduced in the doc §9). Every value carries the
`file:line` it came from. **All 58 citations were re-checked against the source
and every one now lands on a non-blank line naming that thing** (`7b2f8a2`,
`b9fff2f`). Two were wrong at first and both mattered — the lens-capture switch,
and the 40 pt overlap.

### The finding that reshapes the work

My first draft said the refraction had to be rebuilt because it was missing.
**That was wrong, and the source says so.** Kyant's `circleMap(x) = 1 − √(1−x²)`
is algebraically identical to liquidum's `sag()`, and `BackdropBackend` already
feeds it liquidum's constants (WARP 9, WARP_HEIGHT 36). The mechanism is present.

Three things explain why you see no refraction, in order of importance:

1. **The lens refracts `dockExport`** — the bar's **already-frosted** output. By
   the time it refracts, the content is blurred to σ 2.9; refracting a blurred
   field produces almost no visible bend. Liquidum has a switch for exactly this
   (`_shareBackdrop`, `tab_bar.dart:1088-1094`; the "lens's own capture, taken
   after the bar's glass" path at `:2036-2040`). **We always take the frosted
   one.** This is the leading explanation and the first job next cycle.
2. `REST_REFRACTION = 0.34` cut the lens to a third at rest.
3. `pillRest` is a flat fill plus a hairline border — literally your description
   — on any backend without a lens.

I also corrected a second error of my own in the same doc: I had guessed the pill
fill was opaque and covering the lens. It is `0x29FFFFFF`, 16 % alpha. The fill
was never the problem.

## 2. Step 3 — the gradient (done, in part)

`329d9c7`. Three separate defects produced "a hard-edged square":

| Defect | Mechanism | Fix |
|---|---|---|
| Hard edge | the shader had **no edge term at all**; it returned an arbitrary colour at its rect boundary | compositing mask moving the field to its own mean colour at all edges and corners |
| Freezes after seconds | the drift loop ended after `DRIFT_SECONDS = 14` and the gradient stopped | loop runs while visible; 600 s is only the phase wrap |
| Flat plate look | `col × (0.86+0.28) × 1.3` = **1.48×**, so every bright region clipped to pure white | shoulder `x/(1+x)`: monotonic, hue-preserving, never clips |

Plus one silent mis-tuning: the camera fov multiplied the field coordinate, so
`uFov 90` **doubled** `uDensity` — the tuned 0.5 was never the density in use.
View parameters now only frame.

Not done in Step 3: the bass reaction (no producer until Phase 5 — see §6), the
readability/contrast pass, the seek bar rebuild.

## 3. Geometry and dead tokens (found by the mapping, not asked for)

| Item | Was | Now |
|---|---|---|
| Five-tab overlap | `40` for every count > 3 | `33`; each pill was **1.4 dp too wide** and every centre pushed outward (`b98c2e5`) |
| Capsule height | 64 dp, no source | 62 dp = liquidum's bar, with `capsuleInsetDp` 4 (`812a6d9`) |
| `REST_BLUR` 2.22 | defined, applied nowhere | blurs the resting selection, fading with lift (`219a7de`) |
| `bass` parameter | accepted, multiplied **and** dropped as literal `0` | passed once as its uniform (`219a7de`) |
| `halo.pixelDensity`, `qwea0.*` | tokens applied nowhere | removed |

## 4. QWEA0 removed (your decision, this cycle)

`d56dd9b` + `9ba5198`. The package, its token table and its two tests are gone.
`LiquidumCapsule.kt` replaces the material: frost → inner refraction → 45° rim →
tint, over the same single shared capture, behind the same `GlassBackend`
contract, so the boundary still leaks no backdrop type. API < 33 or no capture
falls back to a flat frosted fill in the same outline — nothing that can throw.

Docs corrected: `design-tokens.json`, `qwea0-mapping.md` (marked RETIRED, body
kept as audit history), `GLOSSARY.md`, `KNOWN-PITFALLS.md` P-003 and P-014, two
design skills' conflict lines.

**The consequence you will see, stated plainly:** QWEA0 blurred at a 60 px radius
(≈20 dp). liquidum frosts at σ 2.9. **The capsules will look much clearer than
they do now.** That is what "QWEA0 is OUT" means; it is not a regression and I
have not tuned it back.

## 5. Guards and measurement

- `AgslSyntaxTest` now scans `HALO_AGSL` **from source**. Its old test literally
  asserted `true` to document a coverage gap; that gap is closed.
- `HaloShaderCostTest` (`d26186c`) parses the shader's function bodies and pins
  **81 hash/pixel** (5 fbm × 4 octaves × 4 corners + 1 grain), verified against
  the source before pushing. Adding an fbm or an octave now fails a test.
  It also prints the dock circle's arithmetic: 8 495 px at 2×, 19 113 at 3×, so
  **8.3 / 18.6 M hash/s** at the 12 Hz publish rate. That is arithmetic on
  shader structure and app constants, **not** a frame-time measurement.

### What I could not measure, and will not claim

Zero. There is no Compose test harness in this repo (no `ui-test-junit4`) and no
phone here, so **no recomposition count and no frame time exists**. Step 4's
"zero recompositions at rest" is **unverified**. Building the harness is a
Gradle dependency change; I did not add it this cycle because it cannot run
anywhere I can observe.

## 6. Not done, with reasons

1. **Step 2's full rebuild** — your decision: land the verified defects and the
   foundation, stop. The glass is *reshaped*, not rebuilt. Liquidum's content
   atlas with lens-grown icons (`tab_bar.dart:2461-2540`) is not implemented.
2. **The lens-capture fix** (§1.1, item 1) — diagnosed, not fixed. It is the
   first job next cycle and it is a small change, not a rebuild.
3. **Bass producer** — Phase 5. The uniform is wired correctly and receives 0.
4. **Top safe-area and bottom content padding** — I read the code: `GlassSpikeApp`
   already computes `top = statusBars + 8 dp` and
   `bottom = ContentHeight + navBar + 8 dp` and passes them as `contentPadding`.
   I could not reproduce the video's complaint from source alone, and I will not
   claim a fix I could not verify. It needs your screenshot or a fresh look.
5. **Icon-only tabs, labels default off on upgrade** — `DEFAULT_SHOW_TAB_LABELS`
   is already `false` and migration rung 2 sets it; not touched, not re-verified
   on device.

## 7. Skills and rules

| Source | Used | What it changed |
|---|---|---|
| `docs/agent-skills/design/shadergradient/SKILL.md` | yes | the Halo parameters already came from it; the fov/density separation and the edge feather follow its "softness rules" |
| liquidum source (not a skill — primary source) | yes | every number in this cycle |
| `docs/RULES.md` | yes | save-as-you-go (17 pushes), no-invented-numbers (58 citations line-checked) |
| `docs/specs/performance.md` | yes | quantised atlas work, no per-frame allocation, 12 Hz publish preserved |
| No skill was used for the QWEA0 removal | — | it is a user decision plus a primary-source port; a skill would have been decoration |

## 8. Next step

Install `glass-spike-release` from run
[48176871964](https://github.com/thematuuuu-netizen/music-player/actions/runs/48176871964).

Check, in this order:
1. **Does the gradient still show a hard square edge?** It should now soften to
   a mean colour at its boundary. If a square edge is still visible, the seam is
   not in the shader and I need to know where the surface is clipped.
2. **Does the gradient still move after ~15 seconds?** It should never stop.
3. **Do the capsules look much clearer?** Expected — that is QWEA0 leaving.
4. **Do the five tabs sit better centred?** 1.4 dp per pill; subtle.

Phase 2 is still **not accepted**. I have not started Phase 3.
