# Atrium v2: visual experience and customization direction

## 1. Art direction: a living architectural instrument

Keep Atrium's architectural identity, but reduce the heavy "everything is a giant industrial block" look. Think tactile, crafted, warm and slightly futuristic: architectural concrete, smoked glass, brushed metal, soft indirect color, carefully placed plants, illuminated signage and a few surprising details.

The world should feel designed, not crowded. Give each room one memorable silhouette, one dominant material and one accent color. Avoid using a unique neon color for every object.

The desired interaction quality is JARVIS-like in the broad sense: responsive, composed, context-aware and low-friction. Do not imitate a movie HUD literally or make the interface constantly speak. Atrium should feel attentive because it reacts appropriately, not because it is always moving.

## 2. Spatial composition

- **Atrium / central hub:** spawn point, quick desk, Camera, Phone, clock/date, search and clear room portals.
- **Workshop:** code, utilities and technical tools.
- **Studio:** art, design, media creation and audio tools.
- **Library:** reading, study and reference.
- **Lounge / arcade:** games and entertainment.
- **Vault / systems room:** device settings, file management and sensitive utilities.

These are starter concepts, not a fixed seven-room mandate. Build only as many spaces as the app inventory and navigation budget justify. Rooms can be added later without changing the domain model.

## 3. Always-visible controls

A restrained overlay should provide:
- compact quick dock with user-selected essentials;
- Camera and Phone quick actions (configurable);
- Search/All Apps;
- room/waypoint navigation;
- edit-mode entry;
- optional media status and battery/time glance.

The overlay must respect safe areas and never cover the center selection reticle or critical card controls. Toasts must not overlap navigation chips. Avoid turning the HUD into a dashboard full of telemetry.

## 4. Wall cards: first-class objects

Cards are a major product feature, not decorative stickers.

### Card types
- App shortcut / folder card.
- Android live widget.
- Clock/date and calendar glance.
- Note or checklist.
- Photo/poster/frame.
- Weather card (optional network permission/data source).
- Media control/status card only when platform APIs support the requested behavior.

### Editing behavior
- Tap selects; long-press enters edit or opens a contextual menu.
- Drag moves with snap guides and wall-boundary preview.
- Resize uses clear presets and handles; avoid tiny freeform handles.
- Rotate is optional and constrained.
- Duplicate, pin/lock, hide, remove, undo and reset.
- Show placement preview and collision feedback before commit.
- Save after a deliberate action or debounced edit completion, not every frame.
- Offer a starter gallery of tasteful card styles and room layouts.

### Layout rules
- Cards align to a subtle grid but allow limited free placement.
- Maintain spacing, avoid overlap and protect doors, controls and sightlines.
- Text remains legible at realistic viewing distance.
- Live widgets are capped and can be paused when off-screen.
- A card never launches an app accidentally while the user is editing it.

## 5. Fun without performance debt

Ideas for optional details:
- a tiny maintenance robot that occasionally rolls along a visible route;
- a plant that grows through stages over days, with no high-frequency timer;
- a fish tank or terrarium with low-cost idle motion;
- a weather-responsive window or skylight;
- desk toys that react to taps;
- subtle room-entry sound, toggleable and disabled by default;
- ambient lighting that changes slowly with time of day;
- music-active visual pulses on conduits or acoustic panels;
- collectible decorative objects unlocked through exploration, never through ads or manipulative streaks;
- a customizable mascot or companion that can be hidden entirely.

Rules: no random movement near controls, no blocking app launch targets, no surprise audio, no constant particle emitters, no network dependency for fun, and no animation when the room is not visible.

## 6. Visual design system

- Use a small semantic palette: base, surface, elevated surface, text, muted text, accent, success, warning and danger.
- Use typography hierarchy: one display face for room titles, one highly legible UI family, one optional mono face for technical details.
- Reserve glow for active/selected/interactable states.
- Prefer silhouette, spacing and material contrast over piles of labels.
- Use consistent icon framing and card corner radii.
- Provide light/dark or day/night variants only if contrast remains controlled.
- Make settings and edit UI native Compose surfaces for accessibility and text scaling.

## 7. Interaction quality bar

- Every interactive object has a visible affordance and a reliable hit area.
- Every action has immediate feedback and a predictable result.
- Movement is interruptible; tap-to-travel cannot trap the camera.
- Selection highlight and labels never obscure the object or reticle.
- Back always dismisses the topmost overlay before leaving the world.
- Long press is never the only way to perform an essential action.
- Provide haptics only when enabled and supported.

## 8. Ambient presence and media response

The environment should feel like a capable instrument, not a game scene running behind the launcher.

- When music becomes active, a media station can wake, reveal playback controls and gently animate nearby emissive details.
- Track metadata and artwork may appear in a compact card when available. A track change must not trigger a room transition or rearrange objects.
- Actual waveform visualization is not implied by playback metadata. Keep it out of the default experience; any future capture experiment is opt-in, permission-aware and separately benchmarked.
- Panels should arrive from consistent directions, settle quickly and remain interruptible. Focus and selection feedback should be immediate.
- Contextual suggestions should appear in relevant locations or the universal overlay, be clearly suggestions, and never auto-launch apps.
- The world may subtly respond to time, charging, reminders or other enabled signals, but warnings and interruptions must be reserved for genuinely important events.
- No constant narration, surprise sound, random motion near controls or effects that compete with the content.

For platform, privacy, lifecycle and performance rules, see [AMBIENT-INTERACTION.md](AMBIENT-INTERACTION.md).

## 9. Motion and visual hierarchy

- Idle scenes are static unless a meaningful state or user action requires a change.
- Motion communicates cause and destination; it must not be decorative noise.
- Primary app targets and system controls always win visual contrast over ambient effects.
- Keep one dominant focal point per view and a restrained number of simultaneously active highlights.
- Respect reduced-motion, Eco mode, visibility and thermal/memory pressure.
