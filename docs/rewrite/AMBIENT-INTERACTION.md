# Atrium: ambient interaction and JARVIS-inspired experience

**Status:** Product direction accepted; implementation is staged behind core launcher and performance gates.  
**Scope:** Interaction design, platform signals, contextual suggestions, audio response, privacy and resource policy.

## 1. Product principle: ambient responsiveness

Atrium should feel like a capable digital environment that is attentive to the user and responsive to meaningful activity on the phone. The reference is the *quality* of interaction associated with Iron Man's JARVIS: low-friction, context-aware, calm, immediate and useful. This is not a request to imitate a film UI, add a chat persona, or fill the screen with holograms.

The environment acknowledges useful context, makes relevant actions easy to reach, and then gets out of the way. It must never make ordinary phone use slower than a conventional launcher.

**Core rule:** the world adapts to the user; the user is never required to serve the world.

## 2. Interaction model

Atrium has one shared world and several ways to interact with it:

- **Spatial view:** rooms, anchors, app stations, wall cards and environmental feedback.
- **Ambient overlay:** translucent, layered panels for apps, media controls, notes, suggestions and notifications. Overlays do not require leaving the current room.
- **Universal access surface:** dock, search, All Apps, Glyph gestures and essential shortcuts remain available from every room.
- **Direct command surface:** local typed commands first; optional voice input may be explored later with explicit microphone permission and visible activation.
- **2D fallback:** app search, launching and essential controls work independently of renderer startup or failure.

Spatial navigation is optional, not a prerequisite for finding or launching anything.

## 3. Ambient signals and responses

Atrium may react to platform signals that are available through supported Android APIs and user-granted permissions:

| Signal | Appropriate response | Boundary |
|---|---|---|
| Media playback active/paused | Reveal media controls; subtly animate a media station or architectural accent | Playback state is not an audio waveform |
| Track / artist metadata | Update a media card or restrained artwork panel | Respect media-session availability and privacy |
| Headset or audio-route change | Make media controls easier to reach | No intrusive scene transition |
| Time of day | Slowly adjust ambient palette and relevant suggestions | No frequent polling |
| Charging / battery state | Update a small status element; surface genuine warnings | Coalesce callbacks; no fake precision |
| User-selected usage patterns | Offer contextual app suggestions | Opt-in, local-first, dismissible and never auto-launch |
| Calendar / reminders | Show relevant glance cards when configured | Ask permission only when feature is invoked |
| Notifications | Show permission-gated, minimal notification affordances | Never scrape notifications or duplicate the system shade |

Responses must be proportional. A critical battery warning can interrupt. A song change should not rearrange the room.

## 4. Music and audio-reactive design

Audio reactivity has two levels:

### Level A: default, lightweight media awareness

Use Android media-session/platform callbacks where available to learn playback state and metadata. Drive small, deterministic visual responses from those events:

- a restrained pulse on a media station or nearby light strip;
- track title / artist / artwork in a media card when available;
- playback controls in the ambient overlay;
- a gradual, low-frequency atmosphere shift while playback is active, if enabled.

This is event-driven animation. It does not need audio capture, continuous FFT analysis, microphone access or a background service.

### Level B: optional waveform experiment

Actual beat/spectrum response is a separate opt-in experiment, not a baseline dependency. Android does not expose arbitrary third-party playback waveforms through ordinary media-session metadata or AudioManager callbacks. Any future capture path must use supported Android capture APIs, meet platform policy and source-app capture restrictions, obtain explicit user consent where required, and be disabled by default. If unavailable, Atrium must fall back honestly to playback-state-driven visuals rather than inventing a waveform.

No microphone listening, hidden recording, or always-on audio analysis.

## 5. Contextual intelligence

Contextual suggestions should be local-first and explainable:

- rank candidates from explicit pins, recent launcher actions and user-approved routine signals;
- use time-of-day patterns only after sufficient observations;
- show suggestions without automatically launching apps;
- let users dismiss, pin, disable or reset suggestions;
- provide per-app exclusions and a clear history/privacy control;
- work without network access or cloud AI.

Android usage access is sensitive and may require a separate user-granted special access permission. Do not request it during first launch. Start with signals Atrium already observes through explicit user actions; ask for additional access only when the user enables a feature that needs it.

Never silently move app stations, change room layouts, or infer sensitive personal attributes.

## 6. Command interaction

A command surface may provide quick local actions such as:

- "Open my Bible."
- "Take me to the Workshop."
- "Show my tasks."
- "Pause music."
- "Find WhatsApp."

The first implementation should use deterministic local intent matching against app names, aliases, room IDs and registered actions. It must be faster and more predictable than opening a chatbot. Ambiguous commands show a short choice list. Commands that change settings or affect data require confirmation where appropriate.

Voice is optional and later-stage. It requires explicit user activation, visible listening state, an obvious stop/cancel action and permission-aware behavior. Core launcher commands must remain usable without a network connection or microphone.

## 7. Presence and feedback

The environment may acknowledge meaningful actions through:

- focus and selection responses on objects;
- panels entering from consistent spatial directions;
- subtle lighting changes near the active destination;
- short, interruptible transitions;
- remembered room, camera and object arrangements;
- optional haptics and sounds, disabled or reduced by user preference.

Avoid constant narration, random movement near controls, surprise sounds, decorative notification spam, or a mascot that demands attention. The system should feel attentive, not needy.

## 8. Resource and lifecycle contract

Ambient features must obey the same performance discipline as the renderer:

- no continuous rendering when the launcher is static;
- schedule animation only while visible and only while a relevant effect is active;
- use event callbacks rather than polling for media, battery, time and route changes;
- coalesce bursts of platform events into a bounded state update;
- use one small ambient state model consumed by UI/renderer snapshots;
- keep media metadata and suggestion ranking off the render thread;
- cap artwork dimensions, cache size and lifetime;
- stop optional effects when the launcher is not visible, under thermal pressure, or under memory pressure;
- discard reconstructible GPU resources when needed;
- never run a foreground service solely for ambient decoration;
- never let ambient effects delay app launch, touch response, search or system gestures.

Eco mode disables waveform experiments, particles and nonessential animation. Adaptive quality may reduce visual effects but must not remove user data, app access, controls or functionality.

## 9. Architecture boundary

Platform adapters publish normalized, permission-aware events to a small AmbientContext state holder. Domain logic converts these events into deterministic suggestions and scene/UI state. Compose overlays and the renderer consume immutable snapshots. The renderer never calls media, usage-statistics, notification, calendar or permission APIs directly.

Suggested conceptual boundaries:
- platform/media: media-session state and metadata adapter;
- platform/device: battery, power, thermal and audio-route events;
- ambient/context: normalized signals, lifecycle and event coalescing;
- ambient/suggestions: local ranking, dismissals, exclusions and privacy controls;
- ambient/commands: local command registry and deterministic matching;
- launcher-ui / world-renderer-api: presentation only.

Do not add modules or dependencies until an implementation slice demonstrates a real boundary need.

## 10. Acceptance criteria

- [ ] Media playback state can update a media card without continuous polling.
- [ ] Playback-state visuals are clearly distinguished from actual waveform analysis.
- [ ] Static home rendering returns to on-demand behavior after a short effect completes.
- [ ] Ambient effects stop when Atrium is not visible and resume without rebuilding user state.
- [ ] Media changes do not cause room rearrangement, app launches or disruptive transitions.
- [ ] Suggestions are dismissible, disableable and never auto-launch applications.
- [ ] No usage-history permission is requested during first launch.
- [ ] No microphone permission is needed for default media awareness.
- [ ] Local commands work offline and ambiguous commands do not launch the wrong app.
- [ ] Voice activation, if implemented, is explicit and visibly indicated.
- [ ] Ambient features cannot block app launch, search, dock, accessibility or Android system gestures.
- [ ] Memory, CPU/GPU, battery and startup costs are measured before enabling effects by default.
- [ ] Reduced-motion, Eco mode and user privacy settings are respected.

## 11. Delivery order

1. Media playback state and metadata card, using platform callbacks and no waveform capture.
2. Event-driven ambient visual response with strict idle/lifecycle behavior.
3. Local contextual suggestions from explicit launcher activity; optional usage access only after user opt-in.
4. Deterministic local command surface and Glyph integration.
5. Optional voice interaction and waveform experiments only after privacy, platform compatibility and performance review.

Every stage must pass the existing startup, frame pacing, memory, battery and accessibility gates in PERFORMANCE.md. CI success is not a substitute for physical-device profiling.
