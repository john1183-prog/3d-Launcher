# Atrium v2: Product specification

**Status:** Draft baseline for implementation planning  
**Product:** Atrium, a customizable spatial Android launcher  
**Rewrite branch:** `rewrite/atrium-lightweight-v2`

## 1. Product promise

Atrium turns the home screen into a personal, explorable environment where apps and useful information have places. It must remain a fast Android launcher first and an immersive 3D environment second.

The world is a spatial interface, not a game that users must play to reach their apps. The 3D environment should improve orientation, delight and personalization without making routine actions slower than a conventional launcher.

## 2. Target experience

- Immediate access to Camera, Phone, app search and pinned/frequent apps from every location.
- A calm, recognizable home/atrium with clear visual landmarks.
- Optional rooms or themed zones for work, study, creative tools, communication, system utilities and entertainment.
- Spatial app discovery for people who prefer memorable places over a long flat grid.
- A strong 2D drawer/search fallback that is always one gesture or tap away.
- Personal ownership: users can decorate, rearrange, resize, pin, hide and reset elements without editing configuration files.
- Ambient responsiveness: the environment acknowledges useful phone activity (especially media playback) and surfaces relevant controls or suggestions without interrupting the current task.

## 3. UX principles

1. **Utility before spectacle.** Launching an app should be faster than navigating the 3D world.
2. **One-tap critical access.** Camera and user-selected essentials remain reachable from every room.
3. **Progressive complexity.** New users see a coherent, uncluttered starting space. Advanced controls appear when requested.
4. **Spatial consistency.** A room, wall, station or shelf has a stable meaning and position. Do not shuffle apps unpredictably.
5. **Customization is reversible.** Every move/edit has undo or reset affordances. Avoid destructive gestures.
6. **Readable at phone scale.** Large labels, restrained HUD, strong contrast and touch targets of at least 48dp.
7. **No dead ends.** Back, Home, search and All Apps always behave predictably.
8. **Respect system conventions.** Status/navigation bars, app launch transitions, widgets, accessibility and Android lifecycle must remain dependable.
9. **Quiet by default.** Motion, audio-reactive visuals, particles and ambient effects are subtle, optional and automatically reduced under load.
10. **Honest telemetry.** Do not display fake audio spectrum, weather, battery or network detail that the platform does not actually provide.
11. **Ambient, not intrusive.** Suggestions are dismissible and never auto-launch apps; context never silently rearranges a user's world.
12. **Local-first intelligence.** Core commands and contextual suggestions work offline; sensitive usage access is optional and requested only when needed.

## 4. Core journeys

### First launch
1. Show a lightweight branded transition and the usable home environment quickly.
2. Explain the essential gestures with skippable, contextual hints.
3. Offer a few starter layouts rather than forcing a long setup wizard.
4. Ask for permissions only when the user invokes the feature that needs them.
5. Allow the user to start with the default layout and customize later.

### Everyday launch
- Tap a pinned dock item, Camera/Phone shortcut, wall card or app station.
- Swipe up or tap Search to open a fast 2D app drawer.
- Return from an app to the same home location and camera pose without a visible reload.
- Access media controls, suggestions and local commands without being forced to change rooms.

### Spatial exploration
- Use joystick/drag or tap-to-travel to reach a visible room anchor.
- Keep movement forgiving, bounded and interruptible.
- A room transition must never be required for app search or essential actions.

### Customization
- Long-press an editable surface or enter Edit Mode.
- Add a wall card, poster, widget, app shortcut, clock, photo frame or decorative object.
- Drag to move; resize with clear handles/presets; choose style/material; preview; save.
- Undo, duplicate, lock, remove and reset are available.
- Customization must persist across process death and app upgrades.

## 5. Feature preservation register

The following are explicit preservation requirements from the existing product and prior implementation discussions. The source tree confirms corresponding implementation areas exist; behavior and completeness still require verification.

| Capability | Existing evidence / area | v2 requirement |
|---|---|---|
| Android HOME launcher and app launching | AndroidManifest, MainActivity, app router | Preserve HOME role, correct app launch, return-to-home behavior |
| 3D spatial environment and multiple zones | AtelierWorldConfig, GLAtelierRenderer | Preserve room-based identity; simplify geometry and stream/cull distant zones |
| Camera spawn view and pose persistence | AppRouterAndStorage, MainActivity | Restore reliably; essentials remain one tap away |
| Fast All Apps/search and Easy 2D mode | AtriumHudAndDrawer, EasyHomeOverlay | Preserve and make it first-class, not a hidden emergency fallback |
| App-to-room/station routing | AppRouterAndStorage, AtelierWorldConfig | Preserve user bindings; deterministic unique placement; no duplicate/missing apps |
| App discovery and package lifecycle updates | MainActivity / router integration | Preserve install, update, uninstall refresh with stable identity and safe fallbacks |
| Wall posters, cards and widgets | WidgetAndPosterStore, AtriumWidgetsAndPostersUi | Preserve; expand into a coherent drag/drop card system |
| Android live widgets | Widget UI / host integration in existing app | Preserve where supported; isolate host lifecycle and measure cost |
| Hot-Desk Halo / frequent-app shortcuts | Prior product implementation reports | Preserve configurable five-slot quick-access concept or improve without losing one-tap access |
| Room customization and themes | RoomCustomization, RoomCustomizerUi | Preserve and generalize into reusable edit-mode system |
| Navigation, teleport and gestures | NavigationAndPhysics, NavigationHudComponents | Preserve intent; rebuild collision and movement for reliability |
| Battery/network/system telemetry | Renderer/HUD integration reported in prior work | Preserve truthful, lightweight indicators; optional and throttled |
| Audio-reactive environment | Audio playback callback / renderer integration reported | Preserve honest playback-active response; waveform analysis is a separate opt-in experiment |
| Notifications integration | AtriumNotificationListener | Preserve only existing user-visible, permission-gated behavior; no notification scraping |
| Dynamic arrival tray / new app placement | Prior product discussions | Preserve concept; never silently rearrange user content |
| Fun environmental feedback | Prior visual/audio environment discussions | Preserve as optional, low-cost, non-blocking delight |

**Migration rule:** create a feature parity checklist with a test/verification method for every row before removing or replacing its old implementation. A file existing is not proof that its feature works.

## 6. New customization and delight requirements

- **Wall cards:** add, move, resize, rotate within sensible bounds, style, duplicate, lock and remove. Card types: shortcut, live Android widget, clock/date, weather (optional network), note, photo/poster, calendar glance, media control (where platform APIs allow).
- **Frames and galleries:** photo frames and poster walls with local image selection and cached thumbnails.
- **Furniture/stations:** move or swap a small catalog of reusable objects; assign apps to shelves, desks, panels and pedestals.
- **Themes:** palettes, materials, lighting presets, day/night ambience and accent color.
- **Layouts:** named room presets, backup/export/import and reset-to-default.
- **Playful details:** optional ambient particles, animated signage, tiny robots/mascots, plants, aquarium/terrarium, interactive desk toys, weather-reactive windows, subtle footstep/door sounds, music-reactive lights. These must be opt-in, throttled and never required for navigation.
- **Interaction feedback:** clear hover/selection glow, small tactile animation, sound toggle and reduced-motion setting.
- **Personal spaces:** allow a user-created room or themed corner after core performance and stability gates pass.

## 7. Non-goals for the first release

- A full 3D game, physics sandbox or multiplayer world.
- Real-time global illumination, expensive dynamic shadows or high-poly furniture.
- AI deciding where apps belong or generating factual information.
- A custom lock screen, replacement notification shade or system settings panel.
- Mandatory accounts, cloud sync or network access for core launcher behavior.
- Continuous background services solely to animate the home screen.
- Mandatory microphone access or hidden audio capture.
- Automatic rearrangement of the user's custom layout.

## 8. Security, privacy and accessibility

Follow [SECURITY-ACCESSIBILITY-RESEARCH.md](SECURITY-ACCESSIBILITY-RESEARCH.md) as a release requirement. In particular, app inventory and usage signals are sensitive local data; permissions are feature-specific and opt-in; notification access must remain minimal; backup/import must be versioned and validated; and launcher-side biometric prompts must never be represented as app-level security. Every essential spatial action needs an accessible 2D/semantic alternative.

## 9. Accessibility and graceful degradation

- 2D app drawer/search works independently of renderer availability.
- Provide reduced motion, reduced effects and high-contrast options.
- Expose meaningful labels and actions to TalkBack; do not make essential controls 3D-only.
- 48dp minimum touch targets where practical.
- Support font scaling for 2D surfaces and avoid text baked only into tiny textures.
- If GLES context/device capability fails, launch the 2D fallback rather than crash or strand the user.
- Provide a simple navigation mode and a way to reset camera pose if the user gets lost.

## 10. Ambient interaction contract

See [AMBIENT-INTERACTION.md](AMBIENT-INTERACTION.md) for the detailed JARVIS-inspired interaction model, platform-signal boundaries, music behavior, contextual suggestions, local commands, privacy requirements and acceptance criteria. The reference is responsiveness and low friction, not film-style visual imitation.
