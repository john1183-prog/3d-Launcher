# Atrium v2: system architecture

## 1. Architectural style

Use a modular monolith: one Android launcher application, explicit boundaries, no service decomposition and no unnecessary framework layers. The renderer is behind an interface so the bake-off can compare implementations without rewriting product/domain logic.

Prefer a small number of Gradle modules only when they enforce meaningful dependency boundaries. Initially use feature-oriented packages in the app module; split modules when build time, ownership or dependency isolation provides a measurable benefit.

## 2. Proposed boundaries

- **app-shell**: Activity, HOME intent, lifecycle, window/insets, Compose host, navigation and system integration.
- **launcher-domain**: app identity, app catalog, user bindings, room/zone IDs, slots, card definitions, layout validation and routing rules. No Android UI or GL types.
- **launcher-platform**: PackageManager/LauncherApps adapters, app launch, camera intent, widgets, permissions, package change events, battery/network/time signals.
- **world-model**: serializable scene graph, rooms, portals, anchors, props, materials, card placement and interaction metadata.
- **world-renderer-api**: renderer contract, camera, render snapshot, resource handles, picking result and capability reporting.
- **renderer-gles**: optional GLES backend, shaders, mesh buffers, texture atlas, batching, culling and context recovery.
- **renderer-filament**: prototype-only until ADR-001 selects it.
- **navigation**: movement integration, collision, ramp/step elevation, tap-to-travel and camera pose.
- **customization**: edit mode, wall cards, poster/photo frame selection, furniture placement, themes, undo/redo and layout persistence.
- **launcher-ui**: Compose quick dock, app drawer/search, settings, edit panels, onboarding and accessibility overlays.
- **persistence**: versioned user layout, preferences, app assignments, card metadata and migrations.
- **telemetry**: opt-in local diagnostics and benchmark instrumentation; never log private app usage by default.

Avoid one giant MainActivity. It should assemble dependencies, forward lifecycle and host UI/renderer surfaces. It must not own routing algorithms, scene construction, persistence rules or graphics resource details.

## 3. Core domain model

Use stable identifiers rather than display names or list indices:
- AppKey: package name + activity component + profile/user scope where Android exposes it.
- RoomId, AnchorId, SlotId, CardId, LayoutId and AssetId.
- AppPlacement: AppKey, destination SlotId, source (default/user), pinned state and ordering.
- WorldItem: stable ID, type, transform, bounds, material/asset reference and interaction target.
- WallCard: stable ID, card type, content reference, anchor/wall placement, size preset, z-order, style and visibility.
- UserLayout: schema version, room/prop placements, app overrides, card placements, theme and camera spawn pose.

The routing engine must be deterministic:
1. retain explicit user assignments;
2. retain valid pinned placements;
3. apply curated package rules with confidence and explainability;
4. put unknown/unmatched apps in an Unsorted/Arrival tray;
5. enforce uniqueness unless the user explicitly chooses a shortcut mirror.
Never silently move a user-customized app when a package label or heuristic changes.

Do not rely on ApplicationInfo.category as a complete classifier. It may be undefined or too broad. Package-specific rules and user assignment take priority.

## 4. Rendering and scene model

- Scene configuration is data, not a 70KB+ Kotlin constant full of embedded imperative behavior.
- Represent rooms as chunks connected by portals and anchors.
- Load nearby chunks; cull rooms and props outside visibility/frustum/portal reach.
- Static geometry is batched by material/mesh where practical. Dynamic props remain separate only when they need independent motion or interaction.
- Reuse parametric mesh primitives and material definitions. Avoid one unique complex mesh per app.
- Separate visible surfaces from collision geometry and text plaques.
- Use texture atlases or small reusable textures; bound atlas dimensions and cache lifetime.
- Use baked/vertex lighting, ambient occlusion approximations and restrained emissive accents first. No real-time global shadows in the default quality tier.
- Render text through legible UI overlays when possible, not tiny labels baked into world textures.
- Keep renderer resource creation/deletion on the render thread. Pass immutable snapshots or bounded command queues across threads.
- On context loss, rebuild GPU resources from CPU-side descriptors/assets, not from stale handles.

## 5. Renderer contract

The product layer sends a frame snapshot containing camera pose, visible world items, selection, effects state and viewport. The renderer returns picking/interaction information and capability/health state. It must not query PackageManager, read preferences or mutate app routing.

Required lifecycle: create surface/context, resize, render(snapshot), pause, resume, release, context-lost recovery. Expose supported capabilities (texture formats, max texture size, quality tier) without leaking backend-specific types into domain logic.

## 6. Navigation and collision

- Treat the user camera as a capsule/circle footprint with explicit radius and eye height.
- Use continuous or swept collision for movement; simple expanded AABBs alone create square corner artifacts and are not exact rounded-circle collision.
- Use swept circle/capsule against wall segments/rounded corners, or conservative substeps with bounded displacement and stable sliding resolution.
- Keep collision geometry separate from render meshes.
- Represent ramps/stairs with a continuous floor-height function and explicit transition regions. Interpolate camera height independently from view pitch.
- Tap-to-travel uses a room/portal graph and safe waypoints. It must be cancellable by touch and must not clip through walls.
- Provide reset-to-spawn and one-tap exit to 2D mode.

## 7. Android integration

- App discovery and launching use Android launcher APIs and intent resolution with package-visibility declarations appropriate to the actual use case.
- Treat app lists as private user data. Avoid logging them or uploading them.
- Work-profile support is opt-in and must use supported LauncherApps/profile APIs; do not assume personal and managed profile app identities can be collapsed into package name alone.
- Android widgets are hosted through AppWidgetHost with explicit lifecycle and user-permission flows. Widget rendering can be expensive; cap visible live widgets and provide static/paused previews when off-screen.
- Package add/remove/change events update the catalog incrementally, with a safe full refresh fallback.
- Camera shortcut launches an external camera intent; no camera permission is needed merely to open the camera app.
- AudioManager playback callbacks can indicate playback configuration/activity changes but do not expose another app's waveform. A truthful ambient "music active" state is allowed. Actual playback capture is a separate consent-based experiment with Android policy/source restrictions; it is not a default dependency.
- Notification listener behavior remains opt-in, permission-gated and minimal. No hidden notification content collection.

## 8. Customization architecture

Edit mode is a separate UI state, not scattered long-press branches.
- Hit testing selects editable objects.
- A command layer applies move/resize/style/add/remove operations.
- Commands support undo/redo.
- Layout validator prevents overlap with critical navigation areas and invalid wall bounds.
- Save through versioned persistence after a short debounce or explicit confirmation; never write on every pointer move.
- Wall cards use reusable templates and bounded content providers.
- Asset imports are copied to app-managed storage with size limits, thumbnails and cleanup.
- Layout import validates schema and resource references before applying.

## 9. Persistence

Use DataStore for small preferences. Use Room for structured layouts/cards/app assignments when relationships and migrations justify it. Do not store large binary images in the database; store app-private asset references and metadata.

All persisted formats have schema versions and deterministic migrations. Corrupt customization data must not prevent launcher startup: load a safe default layout and preserve the corrupt file for recovery/diagnostics where practical.

## 10. Threading and lifecycle

- Main thread: Android lifecycle, Compose state, input dispatch and system callbacks.
- Background dispatcher: app catalog refresh, image decode, scene parsing, persistence and asset preparation.
- Render thread: GL calls, GPU upload/deletion, frame rendering and renderer-owned caches.
- Cross-thread messages: immutable snapshots and bounded queues; coalesce repeated state updates.
- No unbounded coroutine collectors, per-frame allocations, repeated bitmap decoding or polling loops.
- Stop continuous rendering and unregister unnecessary callbacks when not visible; resume without rebuilding the entire world.


## 11. Security and privacy boundaries

- Keep Android components non-exported unless a documented platform entry point requires export; explicitly declare every component's exported state.
- Validate all externally supplied intents, URIs, widget results, imported layouts and asset references. Keep internal files app-private and use narrow temporary URI grants for sharing.
- App inventory, profile association, launch counts, notes, notifications and layouts are user data: local by default, excluded from logs and not uploaded.
- Use least-privilege package visibility; do not add QUERY_ALL_PACKAGES unless a platform/policy review proves it is necessary.
- Backups use an explicit allowlist and versioned import validation. Exclude caches, derived catalogs and transient notification/usage state by default.
- Optional access (notification listener, usage access, microphone, location, calendar, DND policy, accessibility service) is requested only when a user enables the feature that needs it, with a clear explanation and revocation path.
- A biometric prompt attached to a launcher shortcut is not app-level protection. Do not claim it is a vault or app lock.
- Widget providers and their RemoteViews/actions are treated as external content; isolate failures and bound resource use.

## 12. Device capability and adaptive quality

Atrium uses one product architecture across device classes. Introduce a small `DeviceCapabilityProfile` and `QualityPolicy` boundary rather than model-specific branches.

- Platform adapters collect supported signals once at startup: API/graphics support, GPU limits, memory class/low-RAM status, display capability and renderer health. Thermal and power-save signals update through callbacks, not polling.
- The profile is immutable input to a pure quality-policy decision. Keep Android APIs out of the policy itself so it can be unit-tested.
- The policy selects Auto's initial Eco/Balanced/Expressive preset and may adjust only bounded rendering-cost knobs as sustained frame-time or thermal pressure changes.
- Use hysteresis and gradual recovery. Do not switch presets on one slow frame or oscillate on transient load.
- Manual quality preference persists. Critical system pressure may temporarily reduce optional effects, then restore them when safe.
- The renderer reports capabilities and health; it does not inspect device identity or decide product behavior.
- Quality adaptation may change render scale, texture detail/cache budget, decorative geometry, particles and optional animation cadence. It must not change app catalog, app placement, card/widget/room existence, accessibility, touch targets or essential navigation.
- Keep the 2D dock, search, app drawer and launch flow independent of 3D initialization and failure.

Do not create separate low/mid/high product forks or ship multiple production renderers by default. Keep one chosen production renderer and the same scene/domain model. See [ADR-002](ADR-DEVICE-ADAPTATION.md) for policy and acceptance criteria.
