# ADR-002: Device-adaptive architecture and quality policy

- **Status:** Accepted as an architectural constraint; numeric thresholds remain provisional until measured.
- **Date:** 2026-12-15
- **Decision:** One product architecture and one source of truth, with runtime-adaptive rendering quality. Do not create separate low-end/high-end launcher forks.

## Context

Atrium may be installed by many people on devices with different Android versions, CPU/GPU combinations, memory limits, screen sizes, refresh rates, thermal behavior and vendor drivers. The Tecno Spark 30C is one useful low-end reference device, not the definition of the whole audience.

Optimizing only for one phone risks both under-serving capable hardware and excluding users on weaker or unusual devices. Conversely, shipping every renderer and every visual asset to every device can increase package size, memory use, initialization cost and failure surface.

## Decisions

### 1. One modular application, not device-specific forks

- Keep one domain model, app catalog, navigation system, customization model, persistence format and interaction contract.
- Use a renderer interface and capability report. Product logic must never branch on renderer brand or device model.
- Do not maintain separate low/mid/high feature implementations or divergent data models.
- Ship one selected production renderer by default. Keep alternative renderer implementations in benchmark/prototype variants until a measured decision justifies shipping more than one.
- Use Android's conventional 2D launcher UI as a first-class, renderer-independent access path and graceful fallback. Search, app launch, dock, essential controls and layout recovery must remain usable if 3D initialization fails.

### 2. Runtime capability profile

Build a small immutable `DeviceCapabilityProfile` at startup from supported platform signals:
- Android API level and required graphics capabilities/extensions.
- GPU vendor/renderer and maximum supported texture dimensions, where available.
- Available memory class and low-RAM device signal.
- Screen dimensions, density and refresh-rate capability.
- Current thermal status and power-save state, updated through throttled platform callbacks.
- Renderer initialization/health and observed frame-time behavior.

Do not hardcode device-model allowlists or assume a chipset name guarantees performance. Treat reported hardware capability as an initial estimate; observed runtime behavior and thermal state can lower quality. Do not repeatedly poll hardware properties.

### 3. Quality policy is adaptive, bounded and user-overridable

Use three quality presets with a small number of independently adjustable knobs:

- **Eco:** low scene complexity, minimal texture resolution, no optional particles, restrained animation, on-demand rendering whenever possible.
- **Balanced:** default on unknown devices; modest effects and animation, bounded scene/texture budgets, target stable 30-60 fps according to observed headroom.
- **Expressive:** optional visual detail and effects only when sustained headroom exists.

The policy may adjust:
- Render resolution scale within safe bounds.
- Texture/thumbnail resolution and cache budgets.
- Visible decorative prop and particle counts.
- Optional lighting/material complexity.
- Animation frequency and nonessential effect cadence.

The policy must never remove, relocate or hide user apps, wall cards, widgets, rooms, accessibility controls or essential functionality. Core interactions and content semantics remain identical at every quality level.

Respect a manual user preference (Eco/Balanced/Expressive/Auto). Auto is the default. A user's explicit quality choice is honored unless a critical thermal or memory condition requires temporary protective reduction; restore gradually with hysteresis to avoid oscillation.

### 4. Graceful degradation order

When performance, thermal or memory pressure appears, reduce cost in this order:
1. Pause off-screen and purely decorative animation.
2. Reduce particles and optional environmental effects.
3. Lower render scale and texture detail within readable limits.
4. Reduce distant decorative geometry and update frequency.
5. Switch to the independent 2D home/search surface if the renderer becomes unhealthy.

Never sacrifice touch responsiveness, app-launch correctness, text legibility, user content integrity, accessibility or navigation escape routes to preserve visual effects.

### 5. Renderer and host selection remains evidence-based

- Finish equivalent GLES and Filament prototype comparisons before choosing the production renderer.
- Evaluate the host separately from the backend.
- Prefer the simplest backend/host combination that meets quality, lifecycle, memory, startup, package-size, battery and maintenance budgets across the device matrix.
- Do not ship both renderers as runtime choices merely to avoid making a decision.
- Do not adopt custom Vulkan unless profiling proves a bottleneck that a Vulkan implementation can reasonably solve.
- A renderer failure must not prevent the user from launching apps through the 2D path.

### 6. Device validation matrix

At minimum validate:
- Low-end / low-memory device (Tecno Spark 30C is the initial reference).
- A second low-end or older Android device with a different GPU/vendor where available.
- A mainstream mid-range device.
- A higher-performance reference device.

Record exact model, Android build/API, GPU/driver, RAM class, display resolution/refresh rate, build SHA and quality preset. Do not generalize from one vendor or one phone.

## Acceptance criteria

1. The same app catalog, saved layout, cards, rooms and navigation behavior work across all device classes.
2. Auto selects a safe starting preset on unknown devices and reacts to sustained frame-time, thermal and memory pressure without rapid oscillation.
3. Manual Eco/Balanced/Expressive settings work and persist.
4. Lower quality never deletes or hides user content or essential controls.
5. 2D app search and launch remain available when 3D is unsupported, disabled or crashed.
6. Cold startup, warm resume, p95/p99 frame time, PSS, renderer native memory, APK size and battery/thermal behavior are measured on the device matrix.
7. No device-specific forks or model-name allowlists are introduced without a documented, reproducible hardware defect and a narrowly scoped compatibility workaround.

## Consequences

This architecture adds a small capability/policy layer and a little runtime measurement, but avoids multiplying product implementations. It lets weak devices stay responsive while stronger devices can opt into richer presentation. The visual environment is adaptive; the user's launcher remains the same product.

## Related decisions

- [ADR-001: Renderer and surface host](ADR-RENDERER.md)
- [System architecture](ARCHITECTURE.md)
- [Performance budgets](PERFORMANCE.md)
- [Product specification](PRODUCT_SPEC.md)
