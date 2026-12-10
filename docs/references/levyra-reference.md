# Levyra Layout & Control Placement Reference

- **Upstream repository:** `https://github.com/LUC4N3X/Levyra-deepsound`
- **Pinned commit read:** `641727f9137e4a5ec3c3ab538636c95057211201`
- **Upstream license:** `GPL-3.0` (`LICENSE` verified in local reference study)

## Strict License & Scope Boundary

1. **Zero GPL-3.0 code or assets copied:** No Kotlin files, shader code, drawables, vector paths, icons, font files, color skins, or strings are copied from Levyra. All implementation is written cleanly from scratch for `com.spike.glass`.
2. **Zero dependency additions:** No libraries or dependencies are added because of Levyra.
3. **Glass, motion, dock, mini-player, and icons stay Liquidum + §5/§6:** Liquidum (`mohamedalsamrai/liquidum` @ `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66`) remains the sole authority for glass optics, springs, selection lens physics, buttons, switches, and mini-player transition timing. Project tokens (`docs/specs/design-tokens.json`) and prompt §5/§6 govern all fixed sizing, tab order, persistent top-right Search/Settings controls, Halo settings, and static cover ambient. Levyra contributes layout hierarchy and control placement only.

---

## Adopted Layout & Control Placement Inspiration

### 1. Top-Level Screen Chrome & Persistent Navigation (Phase 2 & Phase 3)
*Observed in `LevyraApp.kt`, `AppleMusicChrome.kt`, `AppleMusicHome.kt`, `AppleMusicLibrary.kt`.*

- **Persistent Top Header Zone:** Screens reserve safe status-bar inset at the top and place a clean title header on the leading side with consistent action buttons pinned in the trailing top-right corner. Per §5, our app pins **Search** and **Settings (hamburger)** side by side in the top-right on every top-level tab (`Artists`, `Albums`, `Home`, `Songs`, `Playlists`, `Favorites`) without shifting or hiding between tabs.
- **Floating Bottom Dock Zone:** Navigation sits in a floating bottom capsule row clear of navigation-bar insets; when a track is loaded (playing or paused), a compact mini-player capsule floats directly above the tab capsule, separated by a fixed vertical gap (`7dp` per §5). Scrollable lists reserve bottom padding matching the active dock stack height so the final row clears both capsules.
- **Opaque Scrollable Lists:** Library and list surfaces stay opaque and crisp while scrolling under the translucent dock and top bar; glass is reserved for the floating chrome and player controls.

### 2. Library & Discovery Screens (Phase 3)
*Observed in `LevyraApp.kt` (`LibraryScreen`, `SettingsOverlay`), `AppleMusicHome.kt`, `AppleMusicLibrary.kt`.*

- **Home:** Scrollable vertical showcase organized into clear editorial sections: quick-access favorites/recent picks strip, album spotlight carousel/row, featured songs section, and quick playlist shortcuts—with section titles leading-aligned and crisp spacing rhythm.
- **Songs:** Dense, opaque vertical list with compact track rows (`artwork thumbnail + title + single-line artist/album subtitle + duration + quick action/more button`), supporting sort/filter chips at the top.
- **Albums:** Clean 2-column artwork card grid (square cover-fit artwork or generated gradient placeholder, album title, artist/track count) opening an album detail sheet/view with header artwork, play/shuffle actions, and ordered track list.
- **Artists:** Clean artist list/grid rows with circular artist portrait thumbnails, artist name, and track/album count, opening an artist detail view listing their songs and albums.
- **Playlists:** Summary header with prominent "+ New Playlist" creation action followed by playlist rows showing track counts, leading into an editable playlist detail view (add/remove/reorder tracks).
- **Favorites:** Dedicated filtered collection sharing the crisp song-row grammar, with immediate un-favorite toggle and play-all/shuffle-all header actions.
- **Search Overlay/Screen:** Top-aligned search input bar with clear/close controls, live filtering across songs, albums, artists, and playlists, and immediate tap-to-play / quick-action access.
- **Drawer & Searchable Settings Hub:**
  - Hamburger/Settings opens a clean drawer/settings navigation structure.
  - Settings adopts Levyra's **searchable category hub -> focused detail subpage** organization: top header + search filter field + grouped rounded option cards separated into **Appearance** (Show tab labels toggle [default OFF], theme light/dark, color palettes, app font) and **Audio / Playback** (Playback speed/tempo, pitch shift, simple EQ bands & preset chips), plus **Animations / Accessibility** and **Library/Data** controls (persisted cover overrides, reset/migrations).

### 3. Now Playing Screen & Sub-Sheets (Phase 4)
*Observed in `LevyraNowPlaying.kt`, `PlayerDeck.kt`, `PlayerTransportBar.kt`, `PlayerActionDock.kt`, `PlayerActionsSheet.kt`, `LevyraSleepTimerSheet.kt`, `QueueOverlay.kt`, `AudioSettingsPanel.kt`, `AppleLyricsOptionsSheet.kt`.*

- **No-Scroll Responsive Vertical Stack (`LevyraNowPlaying` arrangement, adapted to exact §5 order):**
  1. **Top Bar:** Collapse chevron (leading), active source/playing context title (centered, side-reserved for balance), and quick context trigger (trailing).
  2. **Flexible Square Artwork Stage:** Uses remaining vertical flex space (`weight(1f)` with square aspect clamp) so the entire screen fits cleanly without scrolling on `407×904dp` and smaller viewports alike. Displays either the static cover with feathered edge + artwork ambient (§6) or the animated Halo (§6) when coverless.
  3. **Metadata Block:** Song title (1–2 lines, crisp hierarchy) + artist name + album subtitle (NO technical codec/bitrate/format line, per §5!).
  4. **Progress Seekbar Block:** Full-width LTR seekbar with flanking elapsed (`mm:ss`) and total duration (`mm:ss`) timestamps directly below/aligned.
  5. **Primary 5-Slot Transport Row (strict §5 order, LTR):** `Repeat` | `Previous` | `Play / Pause` (prominent center button) | `Next` | `Shuffle`. Touch targets `>= 48dp`.
  6. **Bottom Segmented Action Row (strict §5 order):** `Lyrics` | `Like` | `Sleep` | `Queue` | `More`, arranged as balanced equal-width controls inside/along a compact bottom bar/dock (`>= 48dp` targets).
- **Lyrics View & Options:** Toggling `Lyrics` swaps/presents the music-synced scrolling lyrics view over the animated Halo background (§6), with adjustable font size & animation style controls placed in an options popover/sheet (inspired by `AppleLyricsOptionsSheet`: grouped clean card sections for typography scale and animation toggle).
- **Queue Overlay:** Sheet/overlay listing Current Playing track header + Up Next ordered list with drag/reorder or move/remove controls and Clear Queue action (which triggers stop + mini-player dismissal per Addition 2).
- **Sleep Timer Sheet:** Clean modal sheet offering preset countdown chips (`15m`, `30m`, `45m`, `60m`, `End of track`) and active timer cancel control.
- **More Actions Sheet (`PlayerActionsSheet` placement):** Modal sheet showing track header (cover + title + artist) followed by grouped action tiles/rows: **Add to Playlist**, **Share**, **Change Cover**, **Audio / EQ & Pitch / Speed**, **Go to Album**, **Go to Artist**, **Sleep Timer**, and **Stop & Clear**.
- **Audio Settings / EQ & Tempo-Pitch Sheet (`AudioSettingsPanel` placement):** Clean segmented sheet with two tabs matching our §5 scope:
  - **Equalizer:** Enable toggle (`GlassSwitch`), horizontal preset chips (`Flat`, `Bass Boost`, `Vocal`, `Warm`, `Bright`), and simple 5-band interactive vertical/pill EQ sliders + Reset.
  - **Playback:** **Speed / Tempo** (`0.50x .. 2.00x`, step `0.05x`) and **Pitch** (`0.50x .. 2.00x`, step `0.05x`) sliders + Reset.

---

## Parked Out-of-Scope Levyra Features (Do Not Build)

The following features observed in Levyra are outside the §5 specification and are explicitly parked (not implemented):
- YouTube Music / online catalog streaming, login, regional Top-50 charts, radio stations, and comments/engagement sheets.
- Jam / collaborative listening sessions and AudD / audio recognition.
- Last.fm / ListenBrainz scrobbling integrations.
- Canvas / local motion video playback mode (`isVideoMode` / `PlayerVisualMode` deck).
- Offline file downloader / simultaneous downloads manager / network & proxy settings.
- Multi-skin engine (`Atelier`, `AppleMusicStyle`, `MaterialYou` skin switcher) and floating sidebar navigation.
- Smart Listening (gentle wake / listening insights / yearly recap / mix chapters / vocal separation / pitch-audio-analysis).
- Format / bitrate / sample-rate technical badge on Now Playing (explicitly forbidden by §5).
