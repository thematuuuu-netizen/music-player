# LESSONS-SKILL — proven failures, read before any code

The coding agent has no memory between sessions; this file is its
memory. Read it before any code (see the lesson-loop rule in
`docs/LIVE-RULES.md` on main). Update it as the final step of every
round: date, the user's phone verdict, the proven root cause, the rule
that prevents a repeat, and the guard/test that enforces it. Lessons
only from evidence — a phone verdict, a crash trace, a proven root
cause — never speculation, never the agent grading its own work.
Repeating a lesson below is a defect, not bad luck.

## 2026-12-17 — Stage 3 Search required Prismal glass, then a Search-only interaction exception
- Phone verdicts: Stage 3 (`4947e15`) and Stage 3C were REJECTED for a
  uniform white disc / flat circle and an ineffective drag light. Stage 3E
  opened Search, but its disc looked white/clear instead of grey like the
  QWEA0 hamburger and its press light washed the whole button.
- Proven root causes: early app-side discs lacked Prismal's backdrop
  blur/refraction/specular stack. Stage 3E used that glass stack, but left
  the tint absent and inherited Prismal's internal `PrismalPressRipple`
  fixed full-surface wash plus 1.5× radius. Verified against PrismalAGSL
  `v1.0.8` commit `0970141d2a77f2e7fc5ce9f5acd2cd82aead7e04`, especially
  `PrismalGlassButton.kt:124-208`, `PrismalGlassSurface.kt:81-158`, and
  `interactive/PrismalPressRipple.kt:66-99`. QWEA0's actual clear-button
  tint is white at alpha 0.14 in dark mode / 0.24 in light mode
  (`Qwea0GlassHost.kt:182`); this is the source for Search, not an invented
  grey.
- Rule: retain Prismal's public glass draw/effect/specular stack and backdrop.
  For Search only, the user's Stage 3F2 authorization permits an app-side
  interaction/ripple composition: no whole-disc wash, 0.6× radius with
  continuously transparent-ended mist, source spring (0.5/300), tracked
  drag, and a stationary glow center through release fade. Do not generalize
  this exception or restore the prior QWEA0 overlay.
- Guard: `TopRightPersistentChrome` routes only Search to
  `PrismalSearchGlassButton`; the hamburger remains `LiquidumGlassButton`.
  `scripts/check-pitfalls.sh` passes its 24 checks and `build-spike` compiles
  the release APK. `test-design` remains red; its exact failing test names
  could not be recovered from the CI log/artifact endpoints. The phone
  checklist remains the visual/performance acceptance gate for grey match,
  local drag light, release behavior, repeated presses, and Search opening
  the console. Stage 3F2 has not yet received a phone verdict.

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
  deleted in Stage 3E with the rejected overlay implementation; the current
  guard is the pinned Prismal component/backdrop integration and one-button
  phone gate.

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
