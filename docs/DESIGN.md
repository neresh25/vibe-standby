# Vibe design system

_The design spec, written 2026-11-23 before the redesign was built. Most of it is built; §12 lists what changed or is still open. References such as "D10" point to a private decision log that is not part of this repository._

**What this keeps.** The look you have already tuned on the S23 stays: Inter, the type scale, the 1.3 text scale, the springs, the glass values and the radii. This spec mostly *removes* the parallel versions, and adds the three things that are missing: one background, one glass component, and night and portrait rules.

---

## 1. Principles (the tie-breakers)

1. **Glanceable from across a room.** Big type, high contrast, nothing under 16 sp (design sp) at any time, and nothing under 30 sp on the face cards.
2. **One background, many pages.** The background is a single layer behind everything. Pages are transparent sheets of content that slide over it.
3. **Glass floats; it isn't wallpaper.** Glass is for things that sit *above* the background: widgets, controls, sheets, the customise UI. Text never sits on bare glass without its contrast floor (§6.4).
4. **Nothing pops.** Everything that appears, disappears or changes colour does so with a motion token.
5. **Calm by default.** On a screen that stays on for hours, the only motion at rest is the clock, plus a slow, cheap drift. Nothing redraws unless its content changed.

---

## 2. Colour tokens

Screens read **roles** from `LocalRoles`. They never use hex values. There are three role sets:

| Role | Dark | Light | Night |
| --- | --- | --- | --- |
| `inkPrimary` | `#FFFFFF` | `#1C1C1E` | `#FF453A` at 85% |
| `inkSecondary` | white 70% → **raised to 80%** (Neresh found 70% hard to read on the face cards) | `#6E6E73` | `#FF453A` at 60% |
| `inkTertiary` | white 50% | `#AEAEB4` | `#FF453A` at 40% |
| `inkDisabled` | white 38% | ink 38% | `#FF453A` at 25% |
| `fillSubtle` / `fillStrong` | white 14% / 22% | ink 6% / 12% | red 8% / 12% |
| `hairline` | white 16% | ink 8% | red 12% |
| `selected` / `onSelected` | white / `#1C1C1E` | white / `#1C1C1E` | red 30% / black |
| `surface` (tonal, no blur) | `#1C1C1E` | `#F2F2F5` | `#0A0000` |
| `surfaceSheet` | `#1C1C1E` 95% | `#F7F7F9` 95% | `#000000` 95% |

**Accents.** There are four, and each has one meaning:

| Accent | Value | Meaning |
| --- | --- | --- |
| Red | `#FF3B30` | today, live, end, error |
| Orange | `#FF9F0A` | timers, warnings (already decided, Q3) |
| Green | `#30D158` | OK, savings |
| Yellow | `#FFD60A` | the weekday |

- `accentInk` gives darker versions for light scenes (already in `Roles.kt`).
- In Night, every accent becomes the night ink.

**Scene seed tones.** `SceneTones.of(seed)` stays the only place where colours are derived from the face or artwork colour.

**Removed:**
- `HvColors.textSecondary`, `glassFill`, `glassEdge`, `surfaceDark` and `weekdayYellow`.
- The per-screen palettes (`CalendarSeed` and the like become *scene definitions*, §5).
- All 80 `Color(0x…)` literals in `screens/`.

What may stay raw: **clock swatch colours and the weather sky.** Those are art, not UI, and they live in the clock and sky data files.

---

## 3. Typography

- **Families.** Inter for everything. Rubik only for the three Rubik clock styles (Stacked, Shape, Outline). That makes two families, the maximum.
- **Scale.** Unchanged (`Type.kt`):

| Group | Style | Size |
| --- | --- | --- |
| Numerals | `numeralXL` | 400 |
| | `numeralL` | 256 |
| | `numeralM` | 168 |
| | `numeralS` | 88 |
| Running text (× 1.3) | `display` | 56 |
| | `title1` | 40 |
| | `title2` | 32 |
| | `headline` | 26 |
| | `body` | 22 |
| | `label` | 20 |
| | `caption` | 18 |
| | `micro` | 16 |
| | `eyebrow` | 18 caps |

- **Two new styles replace the one-off sizes:**
  - `cardValue`: the face-card temperature and big numbers on cards. **124 sp**, Medium.
  - `cardText`: everything else on the face cards. **30 sp** min, with the rule "nothing under 30 sp on the face cards". This replaces FaceWidgets' private `sized()` helper.
- **Ink comes from roles.** The styles will no longer bake in white: `HvType.*` gets `Color.Unspecified`, and a `ProvideTextStyle`-like local supplies `roles.inkPrimary`. That fixes the white-on-white risk at its root.
- **Clock digits.** Always tabular, with `clockStyle()` = `"tnum, case"`. Already done.
- **System font scale.** The canvas keeps its fixed scale for numerals and layout. Running text follows the system font scale on top of TextScale, but **the total is capped at 1.6×** the base size, so a large system font can't break the layouts. This is new, and is tested in Phase 4.
- **One title per concept:**

| Concept | Style |
| --- | --- |
| Now Playing title | `title1` (Main), `title2` (Lyrics), `display` (Ambient) — one per view, by rule |
| Hero temperature | `numeralM` on Weather and the home screen, `cardValue` on the face card |

---

## 4. Space, radius, elevation and icons

- **Space.** `HvSpace` only: 4, 8, 12, 16, 24, 32, 48, 64. `HvDimens.gridMargin` (32) and `contentMargin` (48) stay. `HvDimens.tileRadius` is removed (it duplicated `HvRadius.tile`).
- **Radius.**

| Token | Value | Used for |
| --- | --- | --- |
| `tile` | 36 | widgets, panels, sheets, the dock |
| `card` | 28 | small cards, hero art |
| `inner` | 20 | thumbnails, icons, a thumb in a panel |
| `small` | 12 | badges, small art |
| `full` | — | pills, chips, thumbs |

  - Nested radius = outer − padding, never under 8.
  - The off-token 2, 10, 38, 46 and 48 dp radii go away. The `TimerPill` morph runs between `full` (a pill) and `tile`.
- **Elevation.** `HvElevation` `none`, `level1`–`level4`, as today. Glass on a dark scene uses `none`, lit by its rim. Light scenes use `level1`.
- **Icons.** `GlyphIcon` from `HvIcons.kt` only: 2 dp rounded strokes on a 24 grid.
  - The glyphs hand-drawn inside screens (noise, battery, the dock's calendar and timer) move into `HvIcons`.
  - "1×" and "›" become glyphs.
  - Glyphs are built with `drawWithCache` (a performance fix).
  - The dock icons are redrawn as **our own** glyph-on-glass tiles. No copied icons.

---

## 5. Background (scene) system

This is the core of the "pages don't flow" fix. The reasoning is in DECISIONS D10.

### 5.1 One layer

```
DesignCanvas
└── SceneBackdrop            ← ONE layer, created once, lives for the whole session
    ├── scene A (cached, blurred copy kept)   } crossfade by alpha when the scene changes
    └── scene B (cached, blurred copy kept)   }
└── AppRoot / pager / overlays   ← transparent; content and glass only
```

- **Pages are transparent.** The face, the home screen and every app declare the scene they want: `RequestScene(Scene(kind, seed, appearance))`. They never paint a full-screen background themselves.
- **The backdrop draws the scene once into a cached layer, and keeps one blurred copy for the glass.** A Glass surface draws its own window of that blurred copy, and nothing else.
- **A scene change crossfades between the two cached layers**: the old scene's layer and blurred copy, and the new ones. Alpha only, using the `scene` motion token (600 ms, emphasised ease). No re-blur happens per frame during the fade.
- **Swiping between faces drives the crossfade from the pager offset.** Halfway through the swipe, the backdrop is halfway between the two faces' scenes. Following the finger like this is what makes the swipe feel continuous.
- **Opening an app.** The app's scene fades in under the zooming content. Calendar goes light, Timer blue, and Now Playing takes its artwork. The glass never re-renders abruptly, because it samples the same two cached layers the backdrop is blending.

### 5.2 Scene kinds

| Kind | What it draws | How it updates |
| --- | --- | --- |
| `Ambient` | The default. The seed's dark Atmosphere wash with 3–4 soft colour pools. | Pools **drift slowly**: one new position per minute, gliding over 2.5 s. During the glide the blurred copy is updated; between glides there are 0 redraws. This drift also protects against burn-in. |
| `Photo` | The user's photo, dimmed and blurred | Changes only when the photo changes |
| `Black` | Pure black (OLED and battery) | Never. Glass becomes tonal (§6.3). |
| `Artwork` | The current album art, dimmed and blurred | Once per track change |
| `Sky` | The Weather sky (AGSL on 13+, drawn below 13) | The sky animates at ≤ 24 fps, but **glass re-samples it at most once a second** (the frosted copy lags behind the clouds by under a second, which isn't visible) |

**What the user chooses** (Settings > Background):
- **(a) Ambient** (default)
- **(b) My photo**: picked with the system Photo Picker, which needs no storage permission
- **(c) Black**

The choice sets the scene for **the faces and the home screen**. Apps keep their own identity scene (light Calendar, artwork for Now Playing, sky for Weather), except that in **Black** mode every app uses Black, for real battery savings.

**The clock colour.**
- A clock face's colour swatch is the **scene seed**: it tints the Ambient wash, puts a light tint over the Photo, and colours only the digits in Black mode.
- Changing the face or the colour crossfades the backdrop with the `scene` token. The face itself paints no background any more.
- The existing per-face "Black background" option becomes simply "use Black for this face".

### 5.3 Images

- **Photos and artwork are downscaled before anything else**: to 1/4 of the canvas pixels for display, and 1/16 for the blurred copy.
- **They are decoded off the main thread** with `inSampleSize`.
- **They are cached on disk** in `cacheDir/scenes/`, one file per photo or art ID.
- **The blur is computed once per image**, never per frame.
- **Memory is capped**: at most 3 scene bitmaps in memory, with the LRU counting bytes.

### 5.4 Night (DECISIONS D12)

**When it turns on.** The light sensor (5/15 lux hysteresis, 20 s hold), or a schedule (default 22:00–06:00, editable). The sensor only listens while Vibe is visible.

**What happens:**
1. The roles switch to **Night** (§2).
2. The scene switches to **Black**.
3. Glass becomes **Minimal**: no blur, no sheen, a 1 dp red hairline at 12%.
4. Images (artwork, photo) are hidden, or shown through a red filter on that image only.
5. Brightness goes down to 0.15.
6. The change crossfades with the `scene` token (1.5 s for night).

**This replaces today's full-screen colour-matrix layer.** That layer cost a full-screen offscreen render every frame all night.

**The dim clock** (today's in-app "Standby", renamed so it isn't confused with starting on charge) stays: a huge, low-brightness clock that glides once a minute. It now appears after the set idle time **in any mode**, not only on the face.

---

## 6. Liquid Glass system

### 6.1 One component

The API (names only; it is built in Phase 2b):

```kotlin
GlassSurface(
    variant = Glass.Regular | Glass.Prominent | Glass.Subtle | Glass.Minimal,
    shape   = HvRadius.tile (default) | card | inner | full,
    onClick = null,             // pressable glass gets press scale + haptic
    content = { … },
)
```

- It is built from today's `GlassTile` and `GlassBackdropHost` (DECISIONS D2).
- **Removed:**
  - `GlassTile`, which becomes an internal implementation detail.
  - The old 22 dp path.
  - `Sheet`, `PillButton(Glass)`, the `TileHeader` bubble and `HomeIndicator`'s own fill.
  - All 12 hand-made chips.
  - `GlassScheme` and `LocalGlassTint`, replaced by `Scene`.
- **The rule: no glass on glass.** Inside a Regular or Prominent surface, children use `Subtle`, which is fill and hairline only, with no blur sampling.

### 6.2 Tokens

| Token | Subtle | Regular (content: widgets, panels) | Prominent (controls: buttons, dock, pills, sheets) | Minimal (night) |
| --- | --- | --- | --- | --- |
| Blur | none (sits on glass) | 8 dp shared (today's value) | 8 dp shared | none |
| Fill, dark | `fillSubtle` | white 3% + seed 5% + black 8% | white 8% + seed 6% + black 6% | black 60% |
| Fill, light | `fillSubtle` | white 42% + seed 6% | white 55% + seed 6% | — |
| Rim | `hairline` 1 dp | 1.5 dp gradient: white 85 → 16 → 10 → 42% | 1.5 dp gradient: white 95 → 22 → 12 → 50% | red 12%, 1 dp |
| Sheen | none | 18% top-left + 14% bottom-right | 22% + 16% | none |
| Lens (magnify) | none | 1.05× | 1.05× | none |
| Grain | none | 5% dark / 3% light | same | none |
| Shadow | none | scene default (`none` dark, `level1` light) | `level2` | none |
| Press | — | scale 0.98 | scale 0.96 + haptic tick | — |

These values are today's tuned values. Prominent is the only new set, so that controls read as different from content.

### 6.3 Android-version fallbacks (never "broken")

| Device | What glass does |
| --- | --- |
| Android 12+ | The shared `RenderEffect` blur of the backdrop (cached), as today |
| Android 13+ | The same, plus an **optional** AGSL rim refraction (a 6 dp edge band, magnified and slightly offset). Only if Phase 5 measures it at ≤ 1 ms GPU per frame; otherwise left off. |
| Android 8–11 | The backdrop is static between changes, so the blurred copy is a **pre-blurred downscaled bitmap** (a CPU stack blur at 1/16 size, done once per scene). It looks the same as on 12+ for every kind except `Sky`, where the Regular fill gains 10% to make up for it. |
| Black background, "Reduce transparency", or battery saver | **Tonal**: `roles.surface` at 92%, with the rim and sheen kept at half strength, so it still looks deliberate, not like a grey box |

### 6.4 Legibility (the contrast floor)

When a scene's cached layer is built, Vibe also computes the **average brightness under each glass surface**, from the 1/16 copy. That is a few hundred pixels, once per scene change. Based on that number:

- **The ink.** A surface over a bright area gets *Light* roles (dark text). Over a dark area it gets *Dark* roles. Today, Now Playing and Weather are always Dark.
- **The fill floor.** If the contrast between the ink and the blurred backdrop is under **4.5:1** (body text) or **3:1** (text ≥ 24 sp), the fill is raised in steps of 6% until it passes.

The calculation is a unit-tested function, so the floor is checked by tests, not by eye.

Two more details:
- **When it runs.** Surfaces move (pager, stagger), so the brightness is computed for each surface's resting rectangle once its position has settled, and cached by rectangle.
- **The clock digits get the same treatment.** On a Photo or Ambient scene, the dimming under the clock area is raised until the digits reach 3:1. A bright photo must never wash out the time.

### 6.5 Glass motion

- Glass shapes animate **size and corner radius together** with the `nav` spring. The TimerPill growing into its card is the model for this.
- Glass appears with a fade and a scale from 0.94 (`layerScale`, `overlay` spring). It never pops in.
- Because every surface samples the same backdrop layers, moving glass simply shows a different window of them. It never re-blurs.

---

## 7. Motion system (DECISIONS D13)

**Springs** (position, scale, size). These are today's values:

| Token | Damping / stiffness | About | Used for |
| --- | --- | --- | --- |
| `pressDown` / `pressUp` | 1.0/1800, 1.0/1200 | 155 / 190 ms | touch feedback |
| `toggle` | 1.0/800 | 235 ms | switches, segmented thumbs |
| `overlay` | 0.85/500 | 300 ms | sheets, the picker, the editor, glass appearing |
| `nav` | 0.9/380 | 350 ms | screens opening and closing, pager snap, glass morphs |
| `wheel` | 0.9/320 | 400 ms | the timer wheel |
| `lyric` | 1.0/120 | 600 ms | the lyric list |

**Tweens** (colour, alpha, things tied to the clock):

| Token | Duration and easing | Used for |
| --- | --- | --- |
| `effect` | 165 ms | colour and alpha on press or selection |
| `short` | 150 ms, standard ease | small fades, the reduced-motion replacement |
| `scene` | **600 ms, emphasised ease `(0.2, 0, 0, 1)`** | **the background crossfade, clock style and colour change** |
| `night` | 1500 ms, same ease | entering and leaving Night |
| `glide` | 2500 ms, standard ease | the once-a-minute drift (pixel shift, dim clock, Ambient pools) |
| `intro` | 1500 ms | the charging sweep, which uses `scene`'s ease (its own curve is removed) |

**Choreography.** The scales stay:

| Name | Scale | Used for |
| --- | --- | --- |
| `pressedScale` | 0.96 | pressed controls |
| `screenScale` | 0.90 | screens opening and leaving |
| `underScreenScale` | 0.96 | the screen under the top one |
| `layerScale` | 0.94 | panels, pickers, the face pager |
| `contentScale` | 0.98 | content swapping inside a screen |

Two more rules:
- **One stagger:** 35 ms steps, at most 8 items, rising 16 dp, on every app screen.
- **One navigation motion for every screen:** zoom from the tapped point with a fade (`nav`), while the screen underneath goes to 0.96 and dims 20%. Edge swipes drive the same value with the finger. Overlays use `overlay`. **Only content moves; the background crossfades and never slides.**

**Rules:**
- No raw `tween()` or `spring()` outside `Motion.kt`. A lint-style unit test greps for this.
- **Reduce motion.** When the system animation scale is 0 or "Remove animations" is on, every spring is replaced by `short` fades and the drift steps snap. The Ambient pools stop drifting, while pixel shift keeps running, because that is about burn-in and not decoration.
- Pixel shift moves **only the content layer**, never the backdrop, and runs on every screen, so leaving the face no longer causes a jump.

---

## 8. Layout

**The canvas.** The short side is always **800 dp**. The long side follows the screen.

| Shape | When | Canvas |
| --- | --- | --- |
| **Landscape** | width / height ≥ 1.25 | 800 tall × W (1280 on a 16:10 tablet, about 1716 on the S23) |
| **Portrait** | height / width ≥ 1.25 | 800 wide × H |
| **Squarish** (foldable inner screens) | in between | Landscape layout at 1280 × 800, letterboxed. The letterbox is the backdrop, so there are no black bars. |

**Safe areas.**
- `canvas.side(margin)` keeps content clear of the camera hole on the short edges.
- In Portrait the camera hole is at the top, so `canvas.top(margin)` is added.
- Edge-to-edge always, with system bars hidden (swipe to show).
- Keep-screen-on only while charging, or while the dim clock is up and charging.

**Breakpoints in Landscape:**
- `isWide` (≥ 1440 dp) adds columns, as today.
- 1280 is the tablet base.

**Portrait layouts** (built in Phase 4):

| Screen | Portrait layout |
| --- | --- |
| Clock face | Clock in the top 55%; cards stacked below at full width (weather, then Up Next) |
| Home face | Tiles in 2 columns |
| Home screen | Widgets in a 2 × 2 grid, dock at the bottom |
| Calendar | Month on top, day list below |
| Weather | Now, then hourly, then 7-day, as one column |
| Now Playing | Art on top, controls below |
| Timer | Wheel on top, presets below |

**Tablets and foldables** get the same layouts, larger, because the canvas scales. There is no separate tablet design. An "Allow rotation" setting is on by default (D9).

---

## 9. UX flow

```mermaid
flowchart TD
    subgraph Entry
      S1[Phone idle on charger → Screen saver starts Vibe] --> F
      S2[Open Vibe from the launcher] --> O{First run?}
      S3[Personal build: smart start, D7] --> F
    end
    O -->|yes| OB[Onboarding: 3 glass cards<br/>1 Welcome · 2 Start while charging guide · 3 Done]
    O -->|no| F
    OB --> F
    F[Faces pager<br/>swipe ← → = face] -->|tap| HS[Home screen<br/>widgets + dock]
    F -->|long-press| ED[Customise sheet<br/>style · colour · cards · background]
    HS -->|tap app| APP[App: Now Playing · Calendar · Weather · Timer · (personal: Ride Home)]
    HS -->|long-press a widget| ED2[Widget options sheet]
    HS -->|gear in dock| SET[Settings]
    F -->|idle N min| DIM[Dim clock]
    DIM -->|touch| F
    APP & HS & SET & ED & ED2 -->|back: swipe up / edge swipe / system back / pill| UP[one step back]
    F -->|unplug| X1[Activity: stays, screen may sleep · Screen saver: ends]
```

**Gestures.** These are the same everywhere:

| Gesture | Meaning |
| --- | --- |
| Tap | open or activate |
| Long-press | customise this thing (face, widget). There is always a sheet, and it always closes with Done, back or a tap outside. |
| Swipe up from above the bottom edge, swipe from the left edge, system back, or tap the pill | **one step back**, on every screen including Lyrics and Ambient (old Q8: back returns to Main) |
| Swipe ← → | only on the faces pager, and inside horizontal lists |
| Leave the screen saver | the same "back" gestures on the face, plus unplugging |
| The 60 s idle return to the face | kept; Now Playing can be locked |

**Settings** become a visible screen. You reach it from a **gear in the home-screen dock** and from the long-press sheet. The sections:
- **Background:** Ambient, Photo or Black.
- **Clock:** 12/24 h follows the system by default.
- **Night:** Auto (sensor), Schedule or Off; times.
- **Dim clock:** after N minutes, or off.
- **Start on charge:** guide, status and OEM tips.
- **Burn-in:** pixel shift, auto-dim.
- **Accessibility:** reduce transparency, reduce motion follows the system.
- **Weather:** location (device or city search), °C/°F.
- **Timers:** sound or vibrate.
- **Permissions:** each one with its status and a button.
- **About:** privacy policy, licences.

The developer panel stays, **but only in debug builds.**

**Permissions are requested just in time, explained first.** The empty state of each widget *is* the explanation: "Show your next event here — Allow calendar". Tapping it opens an explanation sheet, then the system dialog. Nothing is requested at launch. Onboarding asks for nothing except pointing to "Start while charging".

**Exit.**
- **Activity:** it stays open. Unplugging turns keep-screen-on off, so the phone sleeps normally.
- **Screen saver:** it ends on unplug, on the back gestures from the face, or when the phone is unlocked through the system.

There are no dead ends. Every screen except the face has the pill, and the face reaches everything with a tap or long-press.

**Empty, loading and error states** use one pattern: a Regular glass card with a glyph, one line saying what is missing, and one action button (Prominent). The cases are: no permission, no data, no network ("Showing weather from 14:05"), and loading (a shimmer of the rim only, which is cheap).

---

## 10. What changes in code (Phase 2b, after review)

1. `ui/theme`:
   - Roles get a Night set.
   - Type gets ink from roles, plus `cardValue` and `cardText`.
   - Motion gets `short`, `scene`, `night`, `glide` and `intro`, and the reduced-motion switch.
   - Dead tokens are removed.
2. `ui/kit`:
   - `SceneBackdrop` + `RequestScene` (the new single host).
   - `GlassSurface` (variants, fallbacks, contrast floor).
   - The hand-made chips, `Sheet`, `PillButton.Glass` and the old blur path are removed.
3. Screens move to `RequestScene` and `GlassSurface`: the faces and home screen first, then each app, then the overlays. Each step is a separate commit.
4. Settings and onboarding screens, and the dev panel moved to debug only.
5. The checks after each step:
   - Build.
   - The 29 unit tests, plus new tests for the contrast-floor maths and the "no raw tween/spring/Color" grep.
   - Screenshots on the emulator: landscape tablet shape, the phone shape, and portrait once Phase 4 adds it.

Out of scope for Phase 2: the flavours, the Spotify deletion and the package rename (Phase 3 consolidation), the charger smart start (Phase 3) and the portrait layouts (Phase 4).

---

## 11. Devil's-advocate pass on this spec

I assumed at least three problems were missed, and looked for them.

**Found and fixed in this spec:**
1. **System font scale on top of TextScale 1.3** could reach about 1.7× and break every card. It is now capped at 1.6× in total (§3).
2. **A bright user photo could wash out the clock digits.** The contrast floor covered glass only. It now covers the clock area too (§6.4).
3. **The contrast floor assumed surfaces don't move.** They do (pager, stagger). It is now computed on the resting rectangle and cached (§6.4).

**Found, not fixed yet (handled later):**
4. **The screen saver can't show permission dialogs.** Settings opened inside the screen saver has to hand off to the activity for permission buttons. Phase 3 (standby triggering).
5. **The Ambient drift re-blurs during its 2.5 s glide once a minute**, about 4% of the time. That is cheap at 1/16 size, but it must be measured (Phase 5) rather than assumed.
6. **The Play build's Home face loses Buds and Noise control** (left half empty). It needs new content or removal. This is a question for you, not a design call I should guess.
7. **The 60 s idle return to the face** makes "dim clock in any mode" mostly moot. That is harmless, and is kept for the Now Playing lock case.

**Checked and found not to be a problem:**
- Springs are time-based, so 60 Hz and 120 Hz behave the same.
- Inter plus Rubik stays within the two-family limit.
- The Photo Picker needs no storage permission.

---

## 12. Phase 2 build status (2026-11-23)

**Built and checked on the tablet emulator** (2560×1600, Android 16; screenshots taken for each item):

| # | Item | Commit |
| --- | --- | --- |
| 1 | Motion tokens. Every raw spring and tween is named, and a unit test enforces it. | `df7e909` |
| 2 | **One backdrop behind every page** (`SceneBackdrop`). Pages are transparent. A face swipe crossfades backgrounds with the finger, an app's scene fades in under its zoom, and a new clock colour fades in with `scene`. | `73da9b2`, `626f47b` |
| 3 | **Glass reads a pre-blurred picture** (`FrostBlur`): a ¼-size CPU blur, once per scene, or once a second for moving scenes. The same look on every Android version, so glass is now on below Android 12 too. | `73da9b2` |
| 4 | The screen underneath fades out as an app opens (no overlapping layouts). The backdrop is outside the pixel shift (no black strip at the edge). | `626f47b` |
| 5 | **Settings screen** (gear in the dock). The developer panel is now in debug builds only. The shared `HvSegmented` control. | `aacda07` |
| 6 | **Background modes**: Ambient (the clock colour with soft pools), Photo (system Photo Picker, stored at screen size) and Black (glass turns tonal). On Photo and Black the clock's colour moves to its numbers. | `5b447f7` |
| 7 | Night: the backdrop and the glass windows fade to black, and the red filter is on content only. | `c9fcecf` |
| 8 | Permissions are asked just in time, with an explanation sheet first. Calendar is no longer asked at launch. | `bf3b9db` |

**Built differently from the spec above, on purpose:**
- **The charging sweep keeps its own ease-in-out curve** (`HvMotion.intro()`). The emphasised ease starts too fast for a band of light. This differs from §7's line "intro uses scene's ease".
- **Night is a hybrid for now** (§5.4 says palette swap). The red night palette needs every screen on colour roles, and about 80 colour literals remain (AUDIT §6). Until the Phase 4 clean-up, the content keeps the red filter. The backdrop is no longer filtered.
- **Glass blur is one CPU path on every version** (D11's "measure, then simplify" outcome). The RenderEffect glass path is removed. RenderEffect is still used for the lyric blur, the album-art background and the overlay blur.

**Not built yet (left for the next step of Phase 2, or folded into Phase 4):**
- `GlassSurface` variants by name (Prominent, Subtle, Minimal), plus folding `Sheet`, `PillButton.Glass` and the hand-made chips into it.
- Text ink from roles (no white baked into `HvType`), and the red Night role set.
- The contrast floor (§6.4).
- The Ambient pools' slow drift, and wiring the `reduceMotion` flag to the system setting. The flag exists but is not set yet.
- First-run onboarding.
- Bluetooth still asks at launch (personal build only after Phase 3).
- Removing every hard-coded colour, size and font from the screens. This touches every screen and overlaps Phase 4 ("apply the design system to every screen").

### 12.1 Devil's-advocate pass on the Phase 2 build

Real problems found:
1. **Night text is too dim.** Dark red on near-black, measured by eye on the emulator: "Nothing scheduled" is hard to read. It is fixed by the red Night role set (not built yet). Until then it is a known regression risk for night readability.
2. **The "will not ask again" check uses timing.** If Android answers the calendar request in under 400 ms, the app assumes no dialog was shown and opens the app's settings. A very fast "Deny" tap could be mistaken for that. It is rare, and the result is harmless (the settings page opens).
3. **Moving scenes are re-captured every second while on screen.** That means Weather, and Now Playing when locked open for hours. The cost is one ¼-size snapshot plus a CPU blur per second, guessed at about 3 ms. It is not measured: Phase 5.
4. **Neighbouring pages are drawn at alpha 0 to get their frost ready** before a swipe. This relies on Compose recording a layer even when its alpha is 0. I haven't proven this on every version. If it fails, the glass on a page shows its plain colour for about 150 ms after the swipe starts, then fades in. Check on Android 8–11 images in Phase 8.
5. **Not verified on a phone or below Android 16.** Every check so far is on one emulator image.

Checked and found not to be a problem:
- The frost cache memory: 6 × about 1 MB.
- The one-frame delay before a new scene registers. It happens while the new screen's alpha is still 0.
- Thumbnails and previews. They draw their background inline, as before.

### 12.2 Phase 2 finished (2026-11-24, checked on the Medium Phone emulator, 2400×1080, Android 16)

| # | Item | Commit |
| --- | --- | --- |
| 9 | Text colour comes from the roles; the face-card text styles are tokens | `a8d1911`, `d0b4d46` |
| 10 | **Every screen on tokens.** Roles, HvType, HvRadius and HvSpace everywhere. About 250 strings are in `strings_*.xml`, with plurals. Times follow 12/24 h. Calendar rolls over at midnight. Weather hours no longer depend on English text. 48 dp targets and TalkBack labels. The dock is Prominent. Bluetooth is asked for on tap. The Now Playing empty state has an action. | `477ca3b` |
| 11 | Glass variants (Subtle, Regular, Prominent) and the **contrast floor** (4.5:1, unit tested) | `98788e2` |
| 12 | The Ambient pools drift once a minute (off with reduce motion). Night text gain is 0.85. | `7f66552` |
| 13 | First-run welcome over a blurred backdrop. Reduce motion follows the system. The Settings list fades at its edge. | `3529b21` |

**Counts after Phase 2:**
- 84 `Color(0x…)` literals remain in `screens/`. They are all grouped, labelled art: sky 21, Home artwork 15, dock icons 9, clock swatches 8, scene palettes 17, Now Playing placeholder art 6. Two more are in the dead `CanvasCheckScreen`, which is deleted in Phase 3.
- 3 inline `Text("…")` remain: 2 in the same dead screen, plus the profile initial "N", which is kept as agreed.
- 39 unit tests pass.

**Still open (moved to later phases, not dropped):**
- **The red Night palette as roles, and removing the content filter** (D12). It needs the faces' night look (clock swatch inks), so it is done with the Phase 4 polish.
- **`Sheet` (dialogs) stays a solid 95% tonal panel on purpose,** for reading. `PillButton.Glass` is visually the Subtle variant already. Both are documented, not converted.
- Portrait layouts (Phase 4), the build flavours and the Spotify removal (Phase 3), and the charger pop-up fix (Phase 3, D7).

### 12.3 Devil's-advocate pass on the finished Phase 2

**Found and fixed during the phone check:**
1. **The welcome card sat on a busy, sharp clock face.** The clock hands ran into the card. The backdrop is now blurred while it is up.
2. **The Now Playing empty state was a dead end.** It said "turn on notification access" with no way to do it. It now has the button.
3. **Settings was cut off hard** above the swipe-back band. It now fades out.

**Found, not fixed (listed):**
4. **The contrast floor's visual effect has not been seen on a bright photo yet.** The maths is unit tested, but no screenshot shows the veil at work. Check this with a bright Photo background in Phase 4.
5. **The sweep changed small things by up to 2 dp and a few percent of alpha** (listed in the helpers' reports: the card hour labels' weight, hairline 20→16%, Weather thumb 18→22%). None looked wrong in the screenshots. On the S23 you may notice the face cards' titles now use the Display cut of Inter.
6. **The data layer's messages are still English** ("Start a song in Spotify…", weather condition names come from the data), so localisation is not complete. Phase 3 moves those strings when it consolidates the data layer.
7. **Existing installs see the welcome once after updating**, including Neresh's S23. That's harmless; Skip ends it.
