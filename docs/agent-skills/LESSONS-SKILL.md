# LESSONS-SKILL — proven failures, read before any code

The coding agent has no memory between sessions; this file is its
memory. Read it before any code (see the lesson-loop rule in
`docs/LIVE-RULES.md` on main). Update it as the final step of every
round: date, the user's phone verdict, the proven root cause, the rule
that prevents a repeat, and the guard/test that enforces it. Lessons
only from evidence — a phone verdict, a crash trace, a proven root
cause — never speculation, never the agent grading its own work.
Repeating a lesson below is a defect, not bad luck.

## 2026-12-18 — Search press-light experiment rejected; remove it and close the phase
- Phone verdicts: at `ec9d9de`, Search was white instead of hamburger grey
  and its light was invisible. At `0af076b`, the replacement spot was still
  not visible on the glass.
- Proven root cause for the first failure: a white tint at light-mode alpha
  0.24 over a light page made the disc white; a white spot peaking at 0.20
  had no contrast there. The restart used the QWEA0 disc unchanged and tried
  a white 0.22 peak, 0.55× radius, transparent-ended Gaussian-style stops,
  bounded progress, and 0.5/300 spring; the phone verdict still rejected the
  light. No root cause for that second invisibility is claimed.
- Removal order: the user ordered the press light removed entirely and
  declared the phase closed; do not implement another version or propose
  alternatives.
- Guard: restore Search exactly to the no-light QWEA0 state at `466a990`;
  no press-light state, draw layer, or opt-in remains in `app/` or `design/`.
  The Search icon/callback and every other surface remain unchanged.
  `scripts/check-pitfalls.sh` passes 24 checks; this phase is closed by the
  user's phone verdict and removal order.


## 2026-12-18 — press glow rendered as a raw white square
- Phone verdict: REJECTED (build `362855f`). Pressing a glass button
  showed a hard white square instead of a soft round glow under the
  finger.
- Proven root cause: the Prismal press light was reimplemented with a
  Compose radial-gradient brush instead of Prismal's AGSL smoothstep
  falloff. Exact source verified at PrismalAGSL master commit
  `8f9d1160305f9becb2755e490b9c1038fe87b6ec`: wash/highlight/spring/fallback
  in `PrismalPressRipple.kt:41-44,71-96`; imported shader in
  `internal/PrismalAgslShaders.kt:40-41`, whose
  `agsl/press_ripple.agsl:6-9` contains the circular smoothstep.
- Rule: never substitute the mechanism when porting an interaction.
  Use the exact AGSL and spring behind the central hardware gate; use
  the plain-white fallback only when the shader is unavailable. If an
  exact port is impossible, stop and report rather than inventing a
  replacement.
- Historical guard: the Stage 3 `PrismalPressGlowTest` asserted that
  overlay's source values and Search-only opt-in. It was intentionally
  deleted in Stage 3E with the rejected overlay implementation. The later
  Prismal integration was removed in restart commit `466a990`; the current
  implementation is the isolated QWEA0 Search spot documented above.

## 2026-12-18 — every glass disc displaced from its icon
- Phone verdict: REJECTED (build `362855f`). All glass discs sat
  down-right of their icons; icons appeared at the discs' top-left
  corners (exit, like, shuffle, repeat, queue, settings, search,
  hamburger).
- Proven root cause: the cross-stack joining layer (Flutter liquidum
  motion + Android-View QWEA0 material + Compose) applied offsets the
  source never had. One shared glass-button coordinate bug, everywhere.
- Rule: a shared component change is tested on ONE instance on the
  phone before it ships to every instance. Coordinate discipline:
  disc centre = icon centre, always, verified visually.
- Guard: phone screenshot check of centred discs before acceptance.

## 2026-12-18 — Now Playing cover deleted and resized
- Phone verdict: REJECTED (build `362855f`). The sharp square cover
  became a blank tall rounded rectangle, even for songs whose artwork
  showed in the list and mini-player.
- Proven root cause: the morph/presentation rewrite touched the
  settled Now Playing page it was ordered to leave unchanged.
- Rule: an entry animation never changes the settled page. Cover is
  sharp and square at its original size; presentation work that needs
  to touch settled layout stops and reports first.
- Guard: settled-page screenshot comparison in the phone checklist.

## 2026-12-18 — hamburger tap crashed the app (latest mistake)
- Phone verdict: Stage 1 rollback build `78fd6d7` mostly correct, but
  tapping the hamburger on the main page exited the app; it did not do
  this before the rollback.
- Crash trace: `IllegalStateException: Recording currently in
  progress - missing #endRecording() call?` in
  `RenderNode.beginRecording` during `View.draw`.
- Proven root cause (Stage 2 audit, `docs/audits/stage2-rollback-bug-audit.md`):
  rollback Group 6 set the tempo bubble's QWEA0 backdrop source to
  `LocalView.current` — the modal ComposeView hosting the drawer and
  sheets, whose default drawer section contains the speed ruler. The
  glass capture therefore recorded a RenderNode containing itself
  during draw. Fixed in `b0ef551` by restoring the sibling backdrop
  source (`backdrop?.backdropView`), keeping the bubble.
- Rule: a glass element's backdrop source must never be a host that
  contains the glass element itself. Capture sources are siblings,
  never ancestors. Audit every capture path for re-entry before
  shipping, not only the one that crashed.
- Guard: repeatedly open/close the hamburger drawer in the phone
  checklist; capture-path inventory in the audit doc.

## 2026-12-18 — overscroll fling over-stretched, ~2s return
- Phone verdict: pulling overscroll while already at the top was
  correct, but a hard fling from deep in a list to the top stretched
  far too much and took about 2 seconds to spring back.
- Proven root cause: fling edge deltas accumulated in `rawOffsetPx`
  and residual release velocity was fed into the spring (introduced
  by `530804d`, not by the rollback). Fixed in `278cdf4`: keep only
  the latest unconsumed edge delta, discard residual fling velocity,
  direct drag unchanged.
- Rule: a fling hitting an edge must produce the same maximum stretch
  and the same spring return as pulling at that edge. Velocity beyond
  the cap is discarded, never accumulated.
- Guard: hard-fling test to both edges in the phone checklist.

## 2026-12-17 — tempo bubble sampled the Songs page, tempo was misplaced
- Phone verdict: Stage 2 fixed the hamburger crash and overscroll, but the tempo bubble still showed the Songs list through it and Playback Speed remained in the wrong place.
- Proven root cause: `PlaybackSpeedRulerCard` used `backdrop?.backdropView`, which is `backdropContentView` behind the modal. The Now Playing music-settings sheet is drawn in `modalOverlayView`, so the bubble sampled the page instead of the card surface beneath it. The same ruler was also composed in the hamburger drawer and the separate audio sheet.
- Rule: a modal glass element samples a dedicated sibling surface inside that sheet, behind the glass; never the modal host containing it and never the global page backdrop. Tempo appears only in the intended Now Playing Music Settings sheet.
- QWEA0 structure: tag `v2.0.11`, `LiquidGlassButton.kt:48-60` embeds its label in the glass view; `LiquidGlassView.kt:756-768,780-805` captures an explicitly assigned source view and warns against self/descendant sources.
- Guard: source-contract test asserts a sheet-card sibling is created before the QWEA0 view, only one `PlaybackSpeedRulerCard` call remains in Now Playing, and neither the Drawer nor standalone audio sheet contains a speed ruler. Phone checklist checks the sheet-surface refraction and drawer placement.

## 2026-12-17 — fling release timing and search-list scope
- Phone verdicts: the 2.5A hard-fling stretch was absent; 2.5B restored
  the approved 12% cap but held it for about two seconds before release.
  Direct at-edge pulls remained approved. Search-console pulls moved the
  whole page; only the results list should move.
- Proven root cause of the hold: at `8578edf`,
  `SongListOverScroll.kt:68-78` applied the capped offset during SideEffect,
  while `:91-96` started its spring only in `onPostFling`, after the child
  fling completed. Proven root cause of whole-page movement: before 2.5C,
  `ChromeAndSettingsOverlays.kt:289-302` attached the connection and
  translation to the outer Column containing search chrome and the list.
- Rule: start the same zero-velocity release spring at first edge contact,
  preserve the approved cap and direct-pull path, and attach search overscroll
  only to the results LazyColumn—not its containing console.
- Guard: source-contract tests require the edge spring in SideEffect, no
  deferred edge spring in onPostFling, and search transform/nested-scroll
  modifiers on the LazyColumn while the console remains unshifted. Phone
  checklist checks immediate return and a stationary search page.

## Method lesson — 2026-12-18
Six fixes shipped with no phone gate between them and the whole round
had to be selectively rolled back. Binding method now: one
interaction, one commit, phone gate, then the next. If the phone
verdict is wrong, only that one commit reverts; previously accepted
phases are never rolled back.

## 2026-12-19 Helium/glasmio/tab-bar errors
- Verify Helium complete-file returns before push: declaration-name diff vs current, brace balance, and tail check (markdown fence/checklist appended at FloatingGlassDock.kt:3174 caused syntax error).
- ImageVector path builder: curveTo, not cubicTo.
- Glasmio needs GlasmioBackdropHost or crashes; minSdk 31; +80MB with icons; heavier than liquidum selection. Reverted.
- SfSymbol package io.github.neoruaa.glasmio.icons; GlasmioTabItem param symbol=.
- Dock signature changes break MainActivity call site; keep defaults.
- Imitation from screenshots fails; give exact source files.

- Main was an incomplete copy of press-light-helium-test 239c5cd (missing PlaybackSessionService, AudioPermissionFlow, Halo files, truncated LiquidumGlassButton/Chrome): main builds red with unresolved imports. Before pushing to main, diff full tree vs phone-approved branch and verify no dropped declarations/imports and overlay call sites.

## 2026-12-21 — every ambient loop ran at display rate; one shared clock now owns them all
- Evidence (Perfetto 2026-12-21 17:49, same sequence as prior traces): while PLAYING,
  full-screen Drawing 110–118/s in Now Playing and 115/s in Library; RenderThread
  Running 58% NP cover / 73% coverless / 80% Library; actual frame avg 17.4ms, 0
  on-time frames, Buffer Stuffing dominant. PAUSED drops to 24–30 Drawing/s, RT 19%.
  Backdrop recapture was already throttled (`backdrop.invalidateAll` ~24/s,
  `lens.np.draw` ~26/s) and dock lens capture was 0 while NP covered the dock, so the
  remaining 120 Hz work was the ambient frame loops themselves.
- Proven root cause (code inventory at `e96abf6`): nine independent continuous loops
  ran while playing — three `rememberSpeedPhase` gradient drivers, the capsule
  ping-pong angle driver, the speed-adjusted halo integrator, two `HaloFrameStepper`
  owners of `haloPhase`, and the `stepClock` position sampler — each waking on every
  vsync even when its publish was throttled to 30/s. No shared rate existed anywhere.
- Rule (Phase 3, `perf/AmbientClock.kt`): ALL continuous ambient animation rides ONE
  deterministic `withFrameNanos` loop; divisor `round(16.7/measuredVsyncPeriodMs)`
  (120 Hz ⇒ 2 ⇒ 60 Hz ambient); phase is a pure function of wall-clock tick time;
  tick state is read only inside draw lambdas; consumers register only while
  playing + visible + foreground, and at zero consumers the loop is fully cancelled.
  Touch/entry/press springs stay off this clock. A new continuous loop that bypasses
  the shared clock repeats this defect.
- Guard: trace markers `ambient.tick` + `ambient.src.<name>` (coverBg, topScrim,
  bottomScrim, capsule, halo, libraryHalo) and debug log of measured vsync/divisor/
  consumers/ticks-per-second. Phone verdict on gradient smoothness, capsule angle and
  glass-edge judder at debug divisors 1/2/4 is PENDING at time of writing.

## 2026-12-21 — Phase 3 silently doubled the backdrop invalidation rate (found by diff review)
- Evidence: pre-Phase-3 Perfetto (2026-12-21 17:49) measured `backdrop.invalidateAll`
  ~24/s and `lens.np.draw` ~26/s idle playing. The old drivers published at 30 Hz
  (`rememberSpeedPhase`/`HaloFrameStepper` accumulated >= 1/30 s before invoking
  `onFrameTick`/`onTicked`). Phase 3 (`a8a9a90`) moved STEPPING to the 60 Hz shared
  tick and invoked `backdrop.invalidateAllGlassViews()` on EVERY tick on both paths
  (NP halo `invalidateTick`, static-gradient collector) — `GlassBackdrop` has no
  internal throttle, so invalidation could double to ~60/s, violating the Phase 3
  acceptance (<= 30/s) and cancelling part of the win. Found by diff review before
  phone test; no trace yet confirms the doubling — code-inspected, trace-pending.
- Rule: when migrating a publish rate, inventory EVERY callback that rode the old
  rate, not just the visible animation step. Any callback whose rate is an acceptance
  bound must be re-gated explicitly at its old rate, gated on elapsed tick TIME
  (33.3 ms), never on tick counts — tick counts break under divisor overrides.
- Guard: `BackdropInvalidationGate` in `NowPlayingScreen.kt` (one shared gate, both
  invalidation paths; stepping stays on the full 60 Hz tick). Next trace must show
  `backdrop.invalidateAll` <= 30/s idle playing. Phone verdict pending.

## 2026-12-21 — per-tick backgrounds + unisolated invalidation redrew the whole screen
- Evidence (Perfetto 2026-12-21 19:23, build `227d0d8`, steady NP playing, 4 s window):
  full-screen Drawing ~91/s; ambient.tick ~90/s (not clean 60 Hz); ambient.src.capsule
  718/4s (~2x tick: two traced tick reads per capsule draw — angle + mid-stop providers);
  ambient.src.coverBg 370/4s (background subscribed to tick despite design intent that
  only the NP capsule gradient rotates); 6 button lenses + capsule lens ~90/s each while
  backdrop capture stayed 23-25/s. Paused NP entries: inner glass black 40-80 ms, only
  3-4 backdrop.invalidateAll in 500 ms (3 of 6 entries first capture ~350 ms late) while
  Drawing frames were present — backdrop starvation because every invalidation path was
  tick-driven and the tick is frozen while paused.
- Proven root causes (code at `227d0d8`): (1) background Canvases subscribed to tickNanos
  in draw, so they repainted every tick; capture/lens work followed. (2) The clock EMA fed
  raw frame deltas: missed vsyncs (16.7 ms at 120 Hz = TWO periods) pushed EMA past
  ~11.2 ms, flipping divisor round(16.7/ema) to 1 — tick rate oscillated 60/120 Hz (~90/s).
  (3) All invalidateAll paths were tick-fed, hence 0/s while paused during entry.
  Ruled out by source: QWEA0 v2.0.11 self-invalidation exists only under
  enableDynamicBackground (false in every apply* here); buttons capture only
  backdropContentView, never the capsule gradient (other ComposeView) — lens redraw is
  parent invalidation, not capture.
- Rule (Phase 4): the changed region must equal the only animated surface. Backgrounds
  draw once per song/state change and never subscribe to the tick; the rotating capsule
  gradient lives in its own clip layer with draw-phase-only reads and exactly one traced
  tick read per draw; backdrop recapture fires only on real backdrop changes (song/cover,
  entry/exit transition — forced through the 33.3 ms gate on WALL-CLOCK time so paused
  entries capture from the first frame), never from the tick. Measure divisors from
  missed-vsync-normalized periods, never raw deltas.
- Guard: next trace must show ambient.tick clean 60/s, ambient.src.coverBg 0/s steady,
  ambient.src.capsule <= 60/s, backdrop.invalidateAll 0/s steady playing,
  lens.button.draw ~0/s steady, paused-entry first capture within one frame. Phone
  verdict pending at time of writing.

## 2026-12-21 — EMA divisor logic oscillated ~90/s then stuck at 120/s; fixed slot gate is deterministic
- Evidence (Perfetto 2026-12-21 22:24, build `e1e2ab1`, user phone-verified): steady NP
  playing ambient.tick / ambient.src.capsule / Drawing ~118-120/s instead of clean 60 Hz —
  the Phase 4 missed-vsync normalization still left the divisor effectively 1: the EMA
  decision `round(16.7/ema)` has a self-sustaining basin at divisor 1 (once ema > ~11.13 ms,
  a 16.7 ms delta rounds to ONE missed period, feeding 16.7 ms back into the EMA). Any
  measured-period feedback loop whose output feeds its own measurement will find such a
  basin under load. Same trace: NP entry still jumped (43-49 Drawing frames/500 ms, entry
  Drawing avg 8-9.9 ms, 11-13 forced captures/500 ms, recompose every transition frame)
  because the spring value was read in composition across coordinator, chrome and both NP
  layers. Paused-entry black glass stayed fixed (Phase 4 win, kept).
- Rule (Phase 5): never derive a tick divisor from a measured-period EMA. Use a fixed
  time-slot grid on frameTimeNanos (33_333_333 ns = clean 30 Hz at 120 Hz, still 30 Hz at
  60 Hz display; 40 Hz fallback is a one-line constant change, user-decided only). Entry
  progress belongs in draw-phase providers + collected edge booleans, never composition
  reads. Freeze animated gradients during sheet transitions and resume on effective time
  (real tick minus accumulated frozen duration) so the angle cannot jump.
- Guard: next trace must show ambient.tick 29-31/s clean, Drawing ~30/s steady, entry
  frames/500ms up toward 55-60 with captures <= 4-5/500ms and first capture on frame one.
  Phone verdict (30 vs 40 Hz stepping) pending at time of writing.

## 2026-12-21 — thinning entry captures did not help; the captures themselves were the cost
- Evidence (Perfetto 2026-12-21 23:10, build `c3412d4`, 87 s, 11 entries, phone+video
  verified): steady NP playing PASSES (tick/capsule/Drawing 30/s, backdrop/button-lens 0/s).
  Entry REGRESSED vs Phase 4: 38-45 Drawing frames/500 ms (was 43-49), Drawing avg
  8.5-10.15 ms, max 13.2-20.9 ms — despite backdrop thinning 33.3 ms -> 100 ms. Entry
  backdrop.invalidateAll measured 6-8/500 ms AND the first capture landed 33-45 ms AFTER
  np.spring.to1 in every entry, disproving the Phase 5 "first capture immediate" claim:
  the collector lives in NowPlayingBackdropLayer, which composes only after the
  coordinator collector flips npLayerVisible — spring frame -> snapshot apply -> collector
  write -> recompose -> layer compose -> effect -> collect -> invalidate = 4-5 frames.
  lens.button.draw measured 37-44 sections/500 ms during entry ≈ 8 registered CLEAR-button
  lenses x ~5-6 capture invalidations each (aggregate count, not per-lens rate) — every
  capture invalidates every visible lens, and each lens onDraw LIVE-DRAWS the entire
  backdropSource (backdropContentView) into its RenderNode (QWEA0 v2.0.11
  GlassLensRenderer.recordBackdrop), so 6-8 captures x ~9 lenses = 50+ full-tree draws
  per entry. Dark band on the capsule's lower half + shuffle/repeat during entry (clears
  at settle) and the top Search button stuck one frame over NP also traced to this window.
- Proven from QWEA0 v2.0.11 source: capture geometry is screen-offset based and recomputed
  every draw (GlassLensRenderer.kt:381-385,431-461) with the full-screen source — the
  captured region always covers the lens's current rect; transparent-black exists only
  outside source bounds, so the dark band is NOT an empty-region artifact. The bottom
  scrim (NP_BOTTOM_SCRIM) is coverless-only and static — also not the band. Remaining
  code-consistent cause: each capture snapshots backdropContentView at current p
  (library above the sheet edge, cover-bg below) — lenses straddling the moving edge
  refract a two-region backdrop with a travelling seam; at settle the backdrop is uniform.
- Rule (Phase 6): during a sheet transition, do not capture at all — freeze every lens on
  its tap-time image and refresh once at settle. Freezing needs no library API: with
  enableDynamicBackground=false the lens RenderNode replays its last recording until the
  next onDraw, and the app owns every invalidation (GlassBackdropState). The first capture
  must be synchronous in the opening setter (tap), before the spring effect exists —
  never behind a snapshotFlow collector chain. Persistent chrome hides from the tap frame
  via an immediate transitioning flag (draw-phase skip + enabled=false), not a p<0.99 gate
  that leaves top buttons drawn over the risen sheet. Debug log added (invalidateAll
  timestamps rel. to motion start, debuggable-only) for band correlation.
- Guard: next trace must show entry backdrop.invalidateAll = 1 pre-capture at/before
  np.spring.to1 + settle refresh only, lens.button.draw ~0 during motion, entry frames/
  500 ms up toward 55-60 with Drawing avg <= 6.5-7.0 ms. Phone: band gone, no search leak,
  library blink-out at tap acceptable or vetoed.

## 2026-12-22 — a freeze is only as good as its source: tap-time pre-capture froze empty lenses
- Evidence (Perfetto 2026-12-22 00:14, build `b088abe`, user video every entry): Phase 6
  entry perf improved (43-57 frames/500 ms, Drawing avg 6.2-8.7 ms, backdrop 4-5/window,
  lens.button.draw 18/500 ms) but every entry showed the big capsule + buttons FULLY dark
  grey/black during the whole rise, bottom circles black, white blank band at top, exit
  button a small orange dot growing into a grey circle; at settle one refresh popped the
  capsule to correct peach and shifted bottom buttons slightly.
- Proven root cause (code order + geometry): NP lenses do not exist at the tap — the
  overlay composes only at p>0.001 (fresh AndroidViews per entry). Their first draw happens
  at screen rect = layout + (1-p)*H translation; the capsule (layout ~0.72H) at p~0.01 sits
  at ~1.7H, entirely BELOW the full-screen capture source, so GlassLensRenderer's recording
  samples outside the source = transparent -> dark, then the freeze replayed that empty
  recording for the whole rise. The exit button (composes at p>0.25, top area) captured the
  sheet-edge artwork at clearButtonsScale~0.2 (the designed Liquidum emerge spring) —
  orange dot -> grey at settle refresh. Layout bounds are p-independent (fixed dp; sheet
  motion is translationY only, scale=1), so the settle "shift" was the lens texture
  (ring + refraction) re-recording at correct geometry — capture-rect, not layout.
- Rule (Phase 7): a frozen lens must freeze the FINAL image. During entry NP lenses capture
  from a prepared source: the same NowPlayingBackdropLayer recorded once in an offscreen
  full-size view translated one screen down, progress pinned at 1 (resting coordinates).
  QWEA0 backdropSource accepts any view (screen-offset capture math is position-invariant),
  so retiring the source at settle (config-key change -> targeted recapture only) is
  pixel-identical to the live settled backdrop — no pop, no shift, zero live captures
  during the spring. Never let a lens's first (and, under freeze, only) capture happen
  off-screen or pre-composition.
- Guard: next trace+video must show capsule/buttons correct-colour from frame 1, no dark
  phase, no settle pop/shift, entry backdrop <=4-5/window, Drawing avg <=7.0 ms typical.
  Known residuals: spring endMotion still does one global invalidateAll round at settle
  (identical pixels, outside the 500 ms window); emerge-scale (clearButtonsScale<=300 ms)
  capture offset for bottom-row buttons is approximate (ancestor scale is not in
  getLocationOnScreen) — blurred backdrop, corrected at settle switch.

## 2026-12-22 — prepared source at +H samples L-pH: correct only at p=0; hold the spring there
- Evidence (build `23f6efe`, Perfetto 2026-12-22 10:47 + user video, REJECTED): entry
  still jumped and all NP lenses were black-ish (variable). Proven geometry: prepared
  source at translationY=+H, lens window Y = L+(1-p)H, so QWEA0's screen-offset sample
  local Y = L-pH — exact only at p=0. Lens first draws landed at p=0.099-0.57 (two compose
  waves: layer gate p>0.001, clearButtons gate p>0.25), sampling 270-1545 px above the
  resting band, then frozen. Phase 7's "refresh=false = no settle recapture" was false:
  THREE settle triggers fired — spring endMotion invalidateAll, the npChromeBelow99
  notifySceneChanged effect (runs after the 0.999 freeze lift, so the Phase 6 gate missed
  it), and the entryLensSource=null swap (QWEA0's backdropSource setter invalidates on
  identity change, LiquidGlassView.kt:789). Trace: two backdrop.invalidateAll at settle,
  12 button + 2-3 np lens draws, settle frames 6-24 ms.
- Rule (Phase 8): capture NP lenses exactly once at p=0. Compose NP layers from the tap
  (transitioning gate, off-screen at p=0) and hold the spring (signal-based, hard caps
  3 frames/50 ms) until all 7 lenses report their capture against the prepared source —
  sample=L by construction. Defer the source swap to NP close (prepared view tracks the
  current song, so deferral is pixel-safe all session and settle redraws nothing).
  Kill every settle trigger (endMotion(invalidateOnEnd=false) on entry, no notify on the
  0.99 edge, no source swap at settle). A freeze never stops a lens that composes later —
  first-draw capture happens whenever the lens is born, so birth must precede motion.
- Guard: debug log per entry (NpEntryCapture: p, lensWindowY, sourceWindowY, sampleY,
  expectedL, sourceNonEmpty) must show p=0.000, |err|<=1px x7; settle backdrop.invalidateAll
  = 0 in trace. Unruled-out Phase 7 alternative (HWUI-culled +H record) is disproven if
  sourceNonEmpty=true with correct offsets yet lenses stay dark -> then inspect the shader.

## 2026-12-22 — co-moving source: sample=L at any p; predetermined origin/destination; no secondary capture
- Evidence (build `29f8f4d` Phase 8, phone verdict): p=0 capture was correct blue during
  the rise, but ALL lenses went black at settle — a recapture against the deferred source
  parked at +H samples L-H ("trigger unnamed" in the prompt; spring default
  visibilityThreshold=0.01 ~= 27px final snap on a 2712px sheet also suspected for the
  closing jump, plus emerge-scale container motion). QWEA0 offset math is screen-based
  (GlassLensRenderer: sample local Y = lensWindowY - sourceWindowY), freeze is NOT an
  immutable snapshot (RenderNode replay; child updates leak), and QWEA0's backdropSource
  setter invalidates on identity change (LiquidGlassView.kt:789) — every settle swap is a
  recapture round. QWEA0 capture path has NO OnPreDraw/OnGlobalLayout listener (only the
  unused LiquidGlassDialogBuilder does), so nothing recaptures on dy/location change
  unless the app invalidates.
- Rule (Phase 9): put the background leaf INSIDE the moving sheet as the earlier-z sibling
  of the overlay (zero lens views inside it). Source and lenses co-move, so
  (L+dy)-(0+dy)=L at ANY progress — correct during entry, at settle, and during exit, with
  one persistent source (armed once, never swapped/cleared). Build the sheet once and park
  it at origin translationY=+H: cover/glass/button positions are fixed in sheet
  coordinates, destination is translationY=0, and entry is translation ONLY — nothing is
  decided, laid out, captured, swapped, or resized during entry. Move the sheet with a
  synchronous pre-draw translationY (same-value guarded); never snapshotFlow-async (1-frame
  lag) and never mutate in onDraw.
- Spring end: visibilityThreshold = min(0.5f/sheetHeightPx, 0.0005f) so the final resting
  step is <=1px; visual duration unchanged, and the ~0.2s tiny tail must not block
  drag/re-open interruption. No secondary capture: kill ALL settle triggers (entry
  endMotion invalidateOnEnd=false, no notifySceneChanged on the 0.99 edge, no source swap,
  no p=0 hold, no pre-capture burst, no deferred clear). Keep the previous texture on bad
  samples at the capture-guard level (freeze), never ad-hoc in onDraw; log bad samples
  debuggable-only/rate-limited. Freeze recapture during translation; at most one clean
  ENTRY-scoped recapture when content flips while open (song/cover/lyrics/settings).
- Preload once, park: with a loaded foreground song, debounce 250-350ms (latest-only,
  never while flinging/background), build/refresh the parked sheet (cover decode
  off-main), verify non-empty, publish READY atomically. Parked = VISIBLE but inert
  (non-clickable, non-focusable, NO_HIDE_DESCENDANTS; tick/halo/gradient/live leaves off,
  0/s recompose/draw/capture). Log entryPath=parkedReady|fallback on device — the fallback
  (first-entry-frame capture) is still sample-correct with a co-moving source, palette
  fill until the texture lands, never black.
- Source-scoped invalidation: tag lenses by source (library vs entry) and invalidate by
  scope only — library scroll/dock motion must produce ZERO parked NP lens draws. No
  scattered isParked checks in callers; scoping lives in the invalidation chokepoint.
- Gradient phase is accumulative (phase += speed*dt per tick), never an absolute-clock
  read: freeze through entry, resume rest+150ms with a 600ms smoothstep speed ramp,
  re-arm on drag/press, reset on exit — no phase jump ever, stationary entry.

## 2026-12-22 — parked NP redrew on every library-scroll frame; gate by session state, split the tick
- Evidence (build `d82f024`, trace 2026-12-22, Phase 9 phone-accepted entry but scroll
  regressed): initial scroll Drawing 103.3/s avg 5.22ms; final scroll with parked NP
  77.9-78.0/s avg 11.6-12.0ms, labels backdrop.invalidateEntry ~75/s, lens.np.draw ~75/s,
  lens.button.draw ~525-541/s, np.pauseMist ~75/s, ambient.src.capsule ~73-75/s — pausing
  stopped ambient.tick but not these draws. Root cause in code: scroll called
  notifySceneChanged() every frame, which bumps sceneDrawTick — read by the NP capsule
  and every LiquidumGlassButton, so the parked NP tree recomposed per scroll frame — and
  invalidated ENTRY lenses whenever entryLensSource != null, which Phase 9 never clears.
  "Parked = 0/s" was thereby disproven.
- Rule (Phase 9-fix A): a parked sheet must be unreachable from library notifications.
  Scroll-class events use a library-only notify (scene tick + LIBRARY lenses only, never
  the NP tick, never ENTRY invalidation). NP-session notifications bump a SEPARATE
  npSceneTick and invalidate ENTRY only while a real NP session is active
  (ENTERING/OPEN/EXITING from the prep-state machine — never inferred from
  entryLensSource != null, which is armed for the app's whole life). Buttons/capsule take
  an explicit tick source: library chrome reads sceneDrawTick, NP chrome reads
  npSceneTick. Parked refresh stays exactly one path: the prepare recapture on prep-key
  change. Gating invalidation alone is NOT enough — the tick read is the other half.

## 2026-12-22 — coverless blink was a one-frame frozen-to-stale bass step (NP bass is stale)
- Evidence (build `d82f024`, trace 2026-12-22): on all three coverless entries
  halo.record.base/effect fired at +456..466ms with NO backdrop invalidation. Cause:
  leafFrozen flips false at settle and halo brightness/bassLift jump in one frame from
  frozen values to player bass values — which are STALE, not live: HaloFrameStepper only
  runs for the mini coverless surface and is inactive under NP, and the NP coverless
  background phase never moves (static bgHaloPhase).
- Rule (Phase 9-fix B): do not switch a frozen uniform to a stale input at settle — either
  keep the frozen value for the whole session or ramp (never in the same build as the
  freeze removal). In Build 1 the NP coverless halo is pinned static (base brightness,
  bassLift 0, zero bass reads) parked/entering/open/exiting; slow movement after entry is
  a separate later build. The mini-player halo keeps its live bass behaviour.

## 2026-12-22 — QWEA0 scroll listener lives on the SOURCE's observer; detach it at the wrapper
- Evidence (QWEA0 v2.0.11 source proof, PR #3 comment 7949014462): LiquidGlassView
  registers `OnScrollChangedListener { invalidate() }` (unconditional body) on
  **`backdropSource.viewTreeObserver`** (LiquidGlassView.kt:798, 818-826); it is the only
  ViewTreeObserver listener in the class, and no pause/disable API exists
  (`enableDynamicBackground`, :855, is the inverse). Registration reads `backdropSource`
  directly (`:819`), not the `backdropView` parent-fallback (`:804-805`). Consequence:
  app-level invalidation scoping CANNOT stop parked-NP redraws on library scroll —
  Phase 9-fix A's gate killed the app-side paths (trace: backdrop.invalidateEntry=0) yet
  parked capsule/buttons/pauseMist still drew every scroll frame, because QWEA0
  invalidates the lens directly, bypassing GlassBackdropState entirely.
- Rule (Phase 9-fix scroll): when a library registers listeners on the backdrop source's
  observer, the source object itself is the control point. Wrap the NP source in a
  MATCH_PARENT FrameLayout at the identical origin whose `getViewTreeObserver()` returns
  ONE stable detached (floating) observer obtained from a never-attached dummy View —
  QWEA0's registration lands on an observer the window never dispatches to, at zero
  geometry cost (sample offset is a getLocationOnScreen top-left difference;
  GlassLensRenderer.kt:380-385, so a same-origin wrapper is byte-identical). Re-own the
  lost in-session refresh app-side: ONE session-gated OnScrollChangedListener on the real
  window observer, registered only while ENTERING/OPEN/EXITING (same prep-state provider
  as the tick gate) via DisposableEffect so removal is guaranteed on every exit path.
  Visibility toggles are not a substitute: LiquidGlassView has no visibility overrides
  and keeps all buffers across INVISIBLE (cleared only on detach `:2321-2327` / resize
  `:1222-1227`), so INVISIBLE parking would rely on platform draw-skip alone.

## 2026-12-22 — back to the `4fb0e79` cheap-morph baseline; backdrop defect = scale/pivot sampling shift
- Baseline restored by user decision: `4fb0e79` is the last verified cheap-morph
  version (steady scroll 118-120/s avg 5.5-6.5ms, parked NP 0 draws in scroll, first
  song doFrame 26.9ms / Drawing 29.2ms, no heavy shader_compile — max 2ms in its
  trace). Its ONLY remaining defect was the mini capsule first backdrop.
- Mechanism (proven): mini appear applies scale 0.2->1 + translation to the lens View
  itself about its center pivot; QWEA0 reads coordinates only via
  getLocationOnScreen (`GlassLensRenderer.kt:380-381`). Uncompensated, the sampled
  backdrop is shifted by `pivot*(1-scale)+translation` on X and Y — at s=0.2 the X
  error is ~0.4w (~160dp), about a third of the sample off-screen = dark/wrong
  backdrop, correcting at settle. Reduce-motion proof: backdrop correct. Fresh
  install (no morph) correct; exit/re-enter morph wrong. `daa8b0c` (Y-only
  compensation, incl. value-derived `offset != 0` activation and a `reportY` label)
  was phone-REJECTED and is NOT reintroduced.
- Fix (ported cleanly from `a6d905f`, whose backdrop was phone-correct there): while
  appearing, during onDraw ONLY, the lens reports actual location minus
  (pivotX*(1-scaleX)+translationX) on X and (pivotY*(1-scaleY)+translationY+appearTyPx)
  on Y, gated by the EXPLICIT `appearActive = !miniPhysics.isSettled` flag set before
  invalidate; settle edge clears it + exactly one sync invalidate. Trace
  `lens.mini.cap=x,y,w,h s= ty= a=0|1` on every mini draw — start vs settle within 1px.
  Pure coordinate math: no RenderEffect/RuntimeShader recreation, no shader/blur
  parameter variation during morph, no animation/spring/timing change.
- `55b64d4` (staged capsule-first preload) dropped by user decision: it exposed a
  318.6ms shader_compile cache_miss during capsule appear (Drawing 349.4ms) and was
  not phone-accepted. No DEFERRED state / np.preload labels / staged gating remain.
  NOTE: WHY the staged build produced that shader_compile is NOT established here —
  the `4fb0e79` baseline trace shows no such compile, so treat the staged build's
  compile as unattributed until a phone trace on THIS build says otherwise.
- Acceptance (phone + trace, NOT claimed): appear window zero heavy
  shader_compile/cache_miss (nothing >10ms); first-song doFrame ~26.9ms / Drawing
  ~29.2ms or better; `lens.mini.cap` start == end within 1px; steady scroll
  118-120/s avg <=6.5ms; parked `lens.np.draw=0` in scroll; NP entry zero black frames.

## 2026-12-23 — coverless gradient must stay fixed: per-song variance came from a seeded thumb hue + a song-keyed halo phase freeze
- User rule: switching between coverless songs must NOT change the gradient at all;
  the orange coverless gradient stays completely fixed (varied coverless colors are a
  later phase, NOT implemented here).
- Mechanism (file:line, build `6d6b801`): (1) List/artist thumbs called
  `CoverLoader.coverlessGradient(songId)` (`CoverLoader.kt:496` pre-fix) — hues seeded
  per song via `PaletteColorMath.hueFromSeed(songId, 47)` +42, sat/light (0.42/0.36,
  0.50/0.24): every coverless song got a different thumb gradient BY DESIGN (legacy).
  (2) NP background halo phase was `remember(song.id) { player.haloPhase }`
  (`NowPlayingScreen.kt` bgHaloPhase): Phase 5 (`c3412d4`) replaced the pre-Phase-5
  continuous clock (`rememberSpeedAdjustedPhase(player.haloPhase)`) with a per-song
  freeze that captures whatever the library halo clock had reached at entry — after
  library playback advanced it, each coverless song froze at a different phase. That
  is the regression behind "previously fixed". (3) NP capsule was already stable
  (fixed halo families 0xFFFF5005/0xFFDBBA95/0xFFD0BCE1 at 0.45/0.30/0.25 + dominant
  0xFFDBBA95); mini halo phase/brightness are continuous shared clocks (never reset
  or seeded on track change) so they do not restart on switch — left live, unchanged.
- Palette discipline: all NP palette entry points already gated coverless off
  (hasArt / coverBitmap != null) and extract returns null before compute for an empty
  source; the 186 `computePalette` calls in the 2026-12-23 coverless trace are NOT
  attributable to coverless paths from code (covered-song compositions in the same
  session are the remaining suspect — recorded as unproven). Terminally-missing art
  (`isKnownMissing`) now also short-circuits before decode in both extract functions.
- Fix: one immutable `CoverlessGradient` spec in design tokens carrying the exact
  current values (HaloConfig orange hexes, capsule families/weights, fixed phase 0,
  brightness base 1.3, thumb hues 47/89 with the same sat/light pairs); canonical
  artwork key collapses coverless (incl. terminally-missing) to a single `coverless`
  key; NP bg phase pinned to the spec constant; thumbs use the fixed pair keyed on
  the canonical key. Real-cover palette/harmony behaviour unchanged.
- Proof: `CoverlessGradientTest` (design unit tests) — 5 distinct coverless songs ->
  one identical spec + 0 palette computations; cover keys still compute per identity;
  coverless->cover->coverless returns the exact same spec. Acceptance (phone: rapid
  coverless switching pixel-identical on capsule/NP; trace: computePalette for
  coverless = 0) NOT claimed.

## 2026-12-23 (round 2) — coverless mini halo: bass influence removed, phase motion kept (option A)
- Phone-REJECTED round 1 (`a3fd084`): NP capsule still changed per coverless song (see
  next entry) and the mini gradient still varied. User decision round 2: gradient
  stays MOVING (continuous phase clock), but NO per-song influence; bass is set aside
  entirely (current brightness/bassLift inputs do not actually react to real bass and
  are themselves a problem; a proper bass phase comes later, not by keeping this path).
- Proven (file:line @31d3ee2): `MainActivity.kt:1470-1471` fed
  `player.bassBrightnessMultiplier` / `player.bassEnergyNormalized` into the mini halo;
  consumed only coverless (`FloatingGlassDock.kt` halo branch requires
  `coverBitmap == null`); `bassLift` alters shader colour spread (`AgslShaders.kt:136`
  strengthVal, `:148` bandVal). Phase (`MainActivity.kt:1469`) is the continuous shared
  clock, never reset/seeded per song — kept untouched.
- Fix: `CoverlessGradient.miniBrightness/miniBassLift` gate coverless (miniCoverBitmap
  == null, the exact consumption condition) to the fixed defaults 1.3 / 0 (dock
  `MiniPlayerDisplayState` defaults, `FloatingGlassDock.kt:314-316`); covered songs
  pass live values through byte-for-byte. No new bass reactivity; no bass system
  deleted (covered path + trackers untouched).
- Proof: `CoverlessGradientTest.miniHaloInputsAreFixedForCoverlessAndPassthroughForCovered`
  (5 varying live inputs -> identical fixed pair; covered passthrough exact). The
  Compose wiring itself cannot run in JVM CI (no local/Android runtime here); the
  tested functions are the exact decision points the app calls. Phone verdict pending.

## 2026-12-23 (round 2) — NP capsule: a local file with a URI but no embedded art is COVERLESS, not covered
- Correction to the round-1 entry above: "NP capsule already stable" holds only for
  empty-source coverless songs. For LOCAL device files (the user's test songs),
  `CoverSource.hasArt` is true merely because a URI exists (`CoverLoader.kt:55`,
  `resolvedCoverSource` fallback to contentUri), so the overlay treated the song as
  covered (`NowPlayingScreen` pre-fix `isHaloBg = showLyrics || !coverSrc.hasArt`):
  palette extraction fails (no embedded art), families stay null, and
  `targetCapsuleFamilies` stays null so `heldCapsuleFamilies` keeps the PREVIOUS
  song's harmony — history-dependent capsule colours, changing per song. That is the
  phone-rejected round-1 symptom on NP capsule.
- Fix: classification by USABLE art via the canonical key. `CoverLoader.artworkKey`
  (previously dead code — only mirrored in a design test) now delegates to the pure
  `CoverlessGradient.artworkKey(hasArt, knownMissing, identity)` and is wired into
  the overlay: `isHaloBg` uses the canonical key, palette enables use
  `hasUsableArt`, and the overlay subscribes to the new `coverMissingVersion` bump
  (terminal-miss signal) so the flip to coverless actually recomposes. Backdrop
  leaf readiness likewise resolves on terminal miss. Preload/parking untouched.
- Boundary: during the brief pending-decode window (before the terminal miss lands)
  the latched families can still show for a few frames; steady state is fixed-spec
  and history-independent. Phone verdict pending.

## 2026-12-23 (round 2) — morph slowness: trace labels only, no fix guessed
- Capsule morph slowness cause remains UNPROVEN (candidates from earlier traces: GC
  ~310-340ms, notification registration during first-song load, heaviest Drawing
  ~38-40ms). This commit adds ONLY trace sections so the next labelled trace can
  attribute every frame >12ms in the first second after click: `click.select`
  (MainActivity onPlayNow bracket around playSong), `click.setQueue`
  (AudioPlaybackController.playQueue bracket: queue replace + selectIndexAndPlay),
  `mini.create` (dock mini lens factory bracket), `mini.settled` (dock settle-edge
  marker), `np.prep.start` / `np.prep.ready` (prep driver PREPARING / READY markers).
  No logic, timing, ordering or allocation change beyond the section calls.
  Preload/parking untouched (the driver already waits out dock motion via its
  delay/fling gate — not redone here). Slowness fix decided from the labelled
  trace next round. Phone verdict pending.

## 2026-12-23 (build 1) — QWEA0 luminance sampler runs in release: class-name filter broken by R8 rename
- Evidence (trace + code): idle `np.lib.draw` repeats out-of-frame (~6/s before the
  capsule, ~12/s after; 307-774ms per trace, max slice 15.4ms; only ~10ms inside the
  morph window — this is idle smoothness/battery, NOT the morph jump). The app filter
  in `Qwea0GlassHost.kt:195` matches runnables by class name
  (`startsWith("com.example.liquidglass.BackdropLuminanceMeter")`, suppressing the
  meter's 350ms `parent.draw(24x24)` polling, comment :20-21). Release ships with
  `isMinifyEnabled = true` (`app/build.gradle.kts:29`), so R8 renames the class, the
  `startsWith` never matches, and every REGULAR LiquidGlassView's sampler stays ON
  (tab bar + gear always; mini capsule + compact circle after appear; NP capsule once
  the sheet exists; CLEAR buttons have none).
- Fix (build 1 of the agreed sequence, this commit only): one rule in
  `app/proguard-rules.pro` (the file the release build type consumes,
  `app/build.gradle.kts:31`):
  `-keepnames class com.example.liquidglass.BackdropLuminanceMeter**`
  The `**` is required — the filter sees the INNER class
  `BackdropLuminanceMeter$tick$1`; a plain keep naming only the outer class does not
  match. No code/filter/dependency/workflow change. Shader path does not consume
  sampler output, so no appearance change is expected (any stale backdrop on phone
  rejects and reverts this commit alone).
- Acceptance (phone + trace, second run without reinstall — first run has
  shader-compile noise): idle `np.lib.draw` = 0/s before and after capsule;
  scroll 118-120/s; NP entry/exit unchanged; no stale lens backdrop on theme/song
  change, scroll stop, or background return. NOT claimed.

## 2026-12-23 (shader commit 1) — STOPPED by the prompt's parity clause: exact parity is impossible with the offered simplifications (proven from source, no shader shipped)
- Structure (proven @a875566, `AgslShaders.kt`): `haloHeight` (:70) = 3x `fbm4`
  (2 warp + 1 main); `main` calls it 3x (h0/hx/hy, :139-142) = 9x fbm4 = 36
  `noise3d`/pixel (prompt arithmetic confirmed). Surfaces: mini coverless circle
  (`FloatingGlassDock.kt:1044`), NP background/lyrics halo (`NowPlayingScreen.kt:1060`);
  same compiled program, uniforms only (colours fixed HaloConfig hexes; phase
  uParams.z 0..20 continuous; brightness/bassLift per round-2 rules). The separate
  `CAPSULE_HALO_AGSL` (LiquidumGlassButton) is SDF-based, zero FBM — untouched.
- Why exact parity is impossible: the COLOUR field is `bandVal(h0)` (main, ~:148):
  h0 sums fbm4 octaves 0..3 (amps .5/.25/.125/.0625). Any 2-octave replacement
  changes h0 at every pixel (dropped octave terms, changed warp field), so w1/w2
  smoothsteps and the Oklab mix differ — amplitude renormalization (x0.9375/0.75)
  matches range/DC only, not the per-pixel field. A baked 2D tile sampled at animated
  offsets likewise cannot reproduce the tLoop-driven 3D warp evolution, and tiles repeat.
- Smallest visible differences (for the user's decision, NOT shipped): (a) offered
  2x2 renormalized — same large-scale layout/motion, octave-3/4 fine detail lost ->
  smoother bands (visible on close inspection, esp. sheen texture at 128px buffer);
  (b) NOT offered, parity-maximal — keep h0 bit-identical, derivatives hx/hy via
  warp-reuse single fbm4 each (36->20 noise evals): colours/bands/motion bit-identical,
  only sheen/gain shading differs minutely; but ~44% instruction cut likely leaves
  compile far above the <=30ms target (305-352ms baseline), so acceptance would fail.
- Action taken: STOPPED per the prompt's parity clause — no shader change shipped.
  A LESSONS-only commit records this. Recommendation to user/Helium: choose (a)
  accepting smoother bands (then measure compile; warm-up conditional per plan), or
  (b) + accept compile likely still >30ms, or accept a different structural route.
  Phone verdict pending on whichever is chosen next.

## 2026-12-23 (shader commit 1, Option A) — HALO_AGSL 4-octave -> 2-octave FBM x1.25, reversible test commit
- Context: exact parity was proven impossible at `bcc91ba` (colour field is a direct
  function of the 4-octave h0). The user consciously chose Option A on 2026-12-23 and
  pre-accepts softer bands / less fine texture. This is a reversible test commit:
  the phone eye decides whether the softer look stays.
- Change (only `AgslShaders.kt` HALO_AGSL + this entry): `fbm4` -> `fbm2`, loop
  `oct < 4` -> `oct < 2`, return `val * 1.25`. Renorm arithmetic: 4-octave amp sum
  .5+.25+.125+.0625 = .9375; 2-octave .5+.25 = .75; .9375/.75 = 1.25 exactly, which
  restores both range and mean (noise mean .5). Call structure unchanged (haloHeight
  3 calls x 3 heights = 9 fbm2 = 18 noise3d/pixel, half of 36). Colours, uniforms,
  defaults, motion/phase plumbing, CAPSULE_HALO_AGSL, sampler rule: untouched.
- Revert unit: this single commit on parent `bcc91ba`; `git revert <this-sha>`
  restores the exact pre-change shader with zero conflicts.
- Known test impact (reported, not edited — outside the revert unit's file scope):
  `NowPlayingAndHaloTest.kt:43` asserts the literal `oct < 4` loop and will now fail;
  the design suite was already red pre-existing (FlickerFixGuardTest invalidate count).
- Acceptance (phone + trace, NOT claimed): first-morph HALO shader_compile <=30ms,
  worst Drawing <=16.7ms, morph <=550ms, colours/layout/motion unchanged except
  softer bands. Colour shift/washout = rejection.
- 2026-12-23: benchmark variant did not exist in repo (no build type, no profileable manifest, CI release-only); created for profileable CPU stack sampling (release-identical benchmark build type + shell profileable overlay + CI artifact with APK+mapping.txt). Evidence only; phone trace pending.

## 2026-12-23 (commit 1 of fix order) — COMMAND_GET_TIMELINE denied to media notification controller only
- Evidence: Claude review of `docs/traces/2026-12-23/` (051017, warm shader cache): main thread
  blocked +32..+233ms after click, ~70ms of it Media3 processing/copying the whole 1000+ queue
  session-side (MediaItem.fromBundle/Uri parsing/timeline traversal +35..+65ms; timeline update +
  MediaSession.setQueue +125..+175ms). Codec and class load zero in that window.
- Change (this commit only): the app MediaController marks itself via connection hints
  (`com.spike.glass.OWN_CONTROLLER`); `PlaybackSessionService.onConnect` removes
  `COMMAND_GET_TIMELINE` only for a same-package controller definitely without that marker (the
  media notification controller). Marked own controller and all external controllers keep the
  `AcceptedResultBuilder(session, controller)` defaults — exactly today's commands. No other
  command, queue logic, or notification UI change.
- Why a marker: no custom `onConnect` existed (default granted everything), and the app controller
  reads the queue back from the session (`restoreQueueFromSession`
  `AudioPlaybackController.kt:477-505`, called :540; `hasServiceItem` :623-627) while the
  notification controller is same-package — package-only stripping would break queue restore.
  Fail-safe: unreadable/absent hints grant the command.
- Revert unit: this single commit; `git revert <this-sha>` restores exact prior behaviour.
- Acceptance NOT claimed: phone must verify queue restore after process kill, notification +
  lock-screen controls, and trace warm-cache targets (worst Drawing gap in morph <=33ms, was
  91ms; click->settled <=560ms; Drawing max <=17ms). Any breakage or no morph improvement:
  revert this commit alone.
