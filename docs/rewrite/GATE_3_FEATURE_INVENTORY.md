# Gate 3 — Feature and UX inventory

**Branch:** `rewrite/atrium-lightweight-v2`  
**Review date:** 2027-01-01  
**Code reviewed:** `8304a0b389798b7a56827d3dd2aa745915321304`  
**Evidence level:** source review + passing Robolectric/Compose UI tests. No Android device is attached to the reopened Vercel sandbox; no live visual or physical-device walkthrough is claimed.

## 1. Original Atrium concept parity

| Original concept | Current status | Evidence and remaining gap |
|---|---|---|
| Navigable 3D room/zone environment | **Implemented** | Native Kotlin/OpenGL ES world with seven named zones: Ship Deck, Smart AI Observatory, Craft & Code Workshop, Acoustics & Art Studio, Timber Library & Sanctuary, Captain's Safe & Reactor, and Pit-Lane Garage & Cinema. Doors, room rails, teleport dock and saved vistas connect the spaces. |
| Spatial look, turn and move | **Implemented** | Upper 72% look/tap surface; lower 28% four-way motion zone; camera pose, pitch, eye-height and auto-level controls; station gaze targeting and focus. Robolectric gesture tests exercise these surfaces. |
| Gesture-based app launching | **Implemented, with interaction validation outstanding** | Tap/long-press station interaction, two-finger swipe-up drawer, app-to-station binding, and a separate A–Z single-stroke glyph launcher exist. Trace W to find WhatsApp. It auto-launches only when the recognizer is highly confident and exactly one installed app matches; ambiguous matches show a choice list, and no-match states retain text-search fallback. The glyph launcher is available from More Tools and Easy Home, so camera-look gestures are not hijacked. Compose/Robolectric tests cover W recognition, ambiguity handling, modal dismissal semantics and the More Tools entry point. |
| Monolith Atelier / JARVIS-inspired aesthetic | **Implemented in source** | Dark architectural chassis, copper and phosphor-cyan accents, diegetic labels, telemetry, custom surfaces and motion. Display typography uses Barlow Condensed, body typography Space Grotesk, and telemetry typography JetBrains Mono. No claim of live visual validation on the target phone. |
| Contextual / AR-like overlays | **Partial** | Center reticle, gaze-target label, alert glow, auto-stair indicator and contextual station actions are present. These are spatial HUD overlays, not camera-passthrough augmented reality. |
| Dynamic app stations | **Implemented** | Station props, app bindings, dynamic sockets, app pickers, launch actions, profile preference and desk-jump results are present. |
| Rich experience under the DOOM Principle | **Architecture present; hardware result unverified** | Bounded GL action queue, coalesced look input, bounded mesh uploads, idle render waiting, staged texture replacement and 2D fallback exist. Real frame pacing, memory, thermals and battery still require physical hardware. |

## 2. User-visible surfaces and flows

### Spatial 3D home

- The renderer sits behind a Compose overlay in a two-child Activity root.
- One-finger drag on the upper look surface rotates the camera; short tap selects a station; a press of roughly 360 ms inspects it.
- Two-finger upward swipe opens the app drawer. Single-finger upward swipe is intentionally still camera look.
- The lower motion zone provides four-way movement. A bottom handle opens the room teleport dock.
- Gaze targeting, a center reticle, auto-stair feedback and station actions provide contextual feedback.
- Room doors and station rails are world objects, not just a flat room list.

### Easy Home and renderer failure fallback

- Easy Home is a Compose launcher surface with telemetry, search, work-profile filtering, quick camera/phone/all-apps/widgets/room-customization/settings actions, active notification apps, frequent apps, up to two embedded widgets, room filters and room-grouped app shelves.
- Room shelves support app launch, long-press binding and direct jumps to mapped 3D stations.
- If 3D becomes unavailable, MainActivity hides the GL view, releases the renderer and leaves Easy Home active. This is a real fallback path, not merely a reduced graphics preset.
- Easy Home search uses `findLauncherSpatialMatches` and returns separate app, room and desk result groups. Room results select a room; desk results visit a station. The app drawer remains intentionally app-only. Its app search matches installed app display names/package names and can expose desk jumps derived from app matches. Do not describe Easy Home as app-only or rebuild its existing spatial search.

### App drawer and app binding

- Drawer has app search, all-app grid, pin/unpin, long-press binding, work-profile-aware app models and up to six mapped desk-jump results.
- Work-profile launch must not silently fall back to a personal-profile package manager launch; this behavior has a dedicated unit test.
- App tile pin controls and app launch/long-press are distinct actions. Verify nested touch and TalkBack semantics before changing the layout.

### Room navigation and saved views

- Room dock lists zones for direct travel, has previous/next station controls, reset-to-spawn, quick camera/phone, and access to More Tools.
- More Tools includes widgets, wall art, room customization, save vista, weather/sky mood and eye-level controls.
- Saved vistas can be selected/deleted; storage caps saved vistas at eight.
- The room dock supports swipe-down dismissal.

### Customization, widgets and wall art

- Room customizer supports per-room name, palette, floor finish, accent color, quiet/mute state, reset, and global sky mood.
- Widgets sheet supports Android provider widgets and built-in smart widgets, widget configuration/style/size/mount and removal.
- Poster editor supports title/body, theme, photo selection and wall saving.
- These are diegetic room objects/panels and should remain spatially tied to their wall/station context.

### Settings and notifications

- “Settings” currently opens Android system Settings; Atrium does not expose a dedicated in-app settings screen through that action.
- Notification access is an explicit system-settings opt-in. Active notifications can surface as app alerts and station glow.
- Quick phone uses a dial intent, not the privileged direct-call permission. Quick camera tries camera intents before app fallback.

## 3. Visual language and physical analogue

The strongest product analogue is a compact spacecraft bridge/workshop, not a generic phone dashboard:

- **Primary spatial metaphor:** rooms are physical zones; doors, desks, rails and wall stations are navigation and app-launch surfaces.
- **Control metaphor:** the reticle and gaze label are targeting instruments; the lower motion zone is a movement control; the dock is a ship console for navigation and tools.
- **Typography:** Barlow Condensed for display hierarchy, Space Grotesk for readable interface copy, JetBrains Mono for telemetry and compact technical labels.
- **Palette:** architectural charcoal and machined surfaces form the base; brushed copper signals warmth/action; phosphor cyan marks active spatial/navigation state; steel etch and sanctuary sage provide secondary information.
- **Motion:** 100 ms tactile press acknowledgement; sheet transitions use roughly 240 ms enter and 190 ms exit timing. Motion should communicate state, not decorate every update.
- **Swap test:** removing the room names, spatial reticle, telemetry, station bindings and physical navigation would make this a generic app dashboard. Those domain cues are meaningful. Repeated surfaces are acceptable where they represent actual room panels, app shelves or tools, but should not become a universal card grid.

## 4. Existing UI test evidence

The passing `ExampleRobolectricTest` suite contains 17 tests, including Compose UI interaction coverage for:

- Single-finger look versus two-finger drawer gesture.
- Bottom motion zone, room dock, eye-height presets and auto-level toggle.
- Diegetic target label and previous/next station cycling.
- Saved-vista creation, selection and deletion.
- Room customization, sky mood and room reset.
- App drawer search and direct desk jumps.
- Easy Home mode switching, notification app launch and search-to-desk jump.
- Widget customization and poster editing.

CI #309's unit-test and APK-build stages passed on `8304a0b`; the report confirms 18 `ExampleRobolectricTest` cases and 5 `GlyphLaunchSheetTest` cases passed, including the new accessibility assertions. Its first Android 15 instrumentation attempt had 5/6 tests pass; the unrelated Activity stop/start/recreation case failed to return to `RESUMED` amid emulator system-service contention. The failed job was rerun on the same commit; final result is pending. This is not yet a complete visual/interaction walkthrough.

## 5. Gate 3 risks and acceptance work

1. **Glyph launcher validation:** the separate A–Z trace mode is implemented. Validate on a narrow physical display, confirm gesture discoverability and TalkBack focus/dismissal behavior, and verify recognizer false positives with a broader stroke corpus. Keep text search and ambiguous-app selection available.
2. **Spatial search integration:** Easy Home already searches apps, rooms and desks. Verify result selection, navigation and empty states on device; keep the app drawer app-focused unless a clear product reason justifies changing it.
3. **Accessibility:** add TalkBack/semantics and keyboard/focus checks for modal sheets, station targeting, gesture-only navigation and customizer color/material controls. Existing test tags and some 48 dp targets are not proof of full accessibility.
4. **Small-screen density:** Easy Home stacks quick actions, alerts, frequent apps, widgets, room filters and room shelves in one scroll. Validate the hierarchy and time-to-launch on a narrow 360 dp viewport and on the target Tecno display. Do not remove capability to solve density.
5. **Visual validation:** the current sandbox has no attached ADB device or installed emulator binary. Robolectric tests verify behavior but not GPU composition, real font rendering, clipping, contrast under device scaling or motion feel. Capture a reproducible screenshot set when a usable Android runtime is available.
6. **Feature completeness:** verify no station action, app binding, widget, poster, glyph entry point or fallback path is orphaned or only source-present.

## 6. Gate 3 next implementation order

1. Verify Easy Home's existing app/room/desk search contract and result navigation on device; preserve the app drawer's app-only role.
2. Validate the implemented glyph launcher end-to-end, including W→WhatsApp, ambiguity choices, no-match behavior, touch bounds and TalkBack.
3. Audit semantics, focus order, modal Back behavior, insets and small-screen scrolling; fix proven defects.
4. Re-run the full unit suite and Android lifecycle instrumentation, then repeat visual checks on real Android hardware when available.

No release or merge is implied by this inventory.
