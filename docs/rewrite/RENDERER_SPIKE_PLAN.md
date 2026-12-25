# Renderer prototype: implementation and measurement plan

**Status:** Planned; this prototype must precede full-world implementation.  
**Target branch:** `rewrite/atrium-lightweight-v2`  
**Purpose:** decide the rendering backend and surface host using comparable evidence.

## 1. Prototype boundary

Create a separate `:renderer-bench` Android application module. It is not the production launcher and must not change the production applicationId. Keep the benchmark app isolated so a Filament dependency cannot accidentally ship in the final launcher unless the ADR explicitly selects it.

Use product flavors so the same app shell and scene can be built as separate APKs:
- renderer: `gles`, `filament`
- surface: `surfaceview`, `textureview`

Initial candidates:
- GLES + GLSurfaceView/SurfaceView.
- GLES + TextureView/custom EGL14.
- Filament + SurfaceView.
- Filament + TextureView if the official integration supports the same interaction/overlay setup without extra copying or lifecycle hazards.

Use Filament 1.81.2 as the initial candidate version, pinned in the version catalog. Recheck latest stable at implementation time. Keep the exact runtime dependencies visible in the Filament flavor only.

Do not implement custom Vulkan in this spike. Filament should initially use its OpenGL backend where possible for a controlled comparison. Vulkan is a separate optional test only if measured CPU/driver overhead gives a concrete reason.

## 2. Shared scene workload

All variants must render the same scene description and use the same content:
- one 10 m x 10 m atrium room;
- one visible portal and one adjacent room stub;
- 24 static architecture/furniture pieces made from reusable primitives;
- 30 app-station props, including a mix of small icon panels and larger wall consoles;
- 12 wall cards: four poster/photo frames, four app shortcuts, two note/clock cards and two widget-like panels;
- one moving camera, tap picking, selection highlight and a modest ambient accent animation;
- identical resolution, camera FOV, textures, card content and UI overlay layout.

No external 3D assets are required for the first spike. Use procedural geometry and simple material definitions. The scene should resemble the intended Atrium design, not a primitive-only triangle demo.

## 3. Required interactions

- Tap an app station and receive a stable object ID.
- Drag-look and move through the room with bounded collision.
- Open/close the same compact Compose overlay and app-drawer mock.
- Enter card-edit mode and drag one wall card to a new anchor.
- Pause/resume, background/foreground, resize and recreate the surface.
- Trigger a simulated app launch/return transition.
- Toggle Eco and Balanced quality modes.
- Static idle state with no continuous decorative animation.

The spike does not need actual PackageManager discovery, Android widgets, notification listener, account/profile APIs or real app launching. Those belong to production integration and must not contaminate the renderer comparison.

## 4. Renderer contract exercised by the prototype

The shared app/scene layer must not import GLES or Filament classes. Define a small interface with:
- create/destroy surface;
- resize viewport;
- render a frame snapshot;
- update scene content by stable IDs;
- request a pick result;
- pause/resume and context-loss recovery;
- report backend/device capabilities and diagnostic counters.

Scene definitions and card positions must be backend-neutral. Each renderer translates them into its own GPU resources. Do not pass Compose state or Android Activity objects into renderer classes.

## 5. Measurement scenarios

Run at least five repetitions per variant after controlled warm-up where device access permits.

1. Cold launch to first frame and first interactive frame.
2. Static idle for 5 minutes.
3. Continuous movement/look for 60 seconds.
4. Repeated portal transitions for 20 cycles.
5. Card editing and drag for 60 seconds.
6. Overlay/app-drawer open/close for 60 seconds.
7. Background/foreground for 10 cycles.
8. Surface resize/context recreation.
9. Ten-minute mixed workload to observe thermal behavior.

Collect:
- APK download and installed size per ABI.
- cold TTID, first frame, first interactive frame and warm resume.
- frame-time p50/p90/p95/p99, dropped/janky frames and input-to-visible response.
- Java/Kotlin PSS, native PSS, total PSS, bitmap memory and estimated GPU texture memory.
- CPU/GPU load, allocation rate and GC pauses.
- static-idle wakeups and battery delta where physical instrumentation is available.
- thermal status before/after sustained workload.
- renderer initialization/shutdown correctness and crashes.

Use Macrobenchmark for startup/frame timing where possible, Perfetto/system traces for diagnosis, and `dumpsys meminfo` plus profiler data for memory. Record device model, Android build, GPU/driver, refresh rate, build SHA and APK flavor with every result.

CI/emulator measurements are smoke/performance-regression signals only. They do not substitute for physical GPU, battery and thermal validation on the user's phone.

## 6. Decision rubric

A candidate must:
- render the scene without visual corruption or lifecycle crashes;
- preserve tap picking and Compose overlay behavior;
- pass the target frame-time floor and startup budgets in PERFORMANCE.md;
- stay within APK/memory budgets or present a measured, approved trade-off;
- support static-idle rendering without unnecessary periodic frames;
- remain maintainable by a small team.

Score eligible candidates on:
- 30% frame pacing and input latency;
- 20% memory/texture footprint;
- 15% cold/warm startup;
- 15% APK/installed size;
- 10% idle power and thermal behavior;
- 10% implementation complexity and lifecycle reliability.

Do not select the fastest variant if it breaks overlay composition, context recovery or device compatibility. Do not select the smallest variant if it requires a fragile custom graphics stack that the team cannot maintain.

## 7. Deliverables

- Four flavor APKs (or a documented subset if a host is not supported).
- A repeatable benchmark script/scenario list.
- Raw results and summary under `docs/performance/renderer-spike/`.
- Screenshots of the same camera pose and scene from each backend.
- Updated ADR-001 with chosen backend/host, rejected alternatives and evidence.
- Explicit approval checkpoint before full-world renderer implementation.

## 8. Exit condition

The prototype is complete only when results are recorded, the decision is justified, and the renderer-independent scene contract is demonstrated. A successful compile alone is not a renderer decision.
