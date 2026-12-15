# ADR-001: Rendering technology for Atrium v2

- **Status:** Proposed; no renderer selected for v2 until prototype evidence exists.
- **Date:** 2026-12-15
- **Decision owners:** Product owner and implementation team.

## Context

The current launcher uses a custom OpenGL ES 3.0 renderer. The rewrite must be light, responsive and visually expressive on entry-level Android devices, while supporting modular rooms, wall cards, app props, selection feedback and modest animation.

A rewrite must not choose a renderer based on assumptions such as "custom GL is always smallest" or "Filament is always heavier". Actual APK split size, native memory, first-frame latency, frame pacing, GPU behavior, implementation complexity and maintenance cost must be measured on the target device class.

## Candidates

### A. Custom OpenGL ES 3.0
**Advantages**
- Direct control over rendering loop, resource lifetime, draw batching and feature set.
- Existing code and knowledge provide a starting point.
- Can be extremely small when the scene and material model are deliberately constrained.
- Broad Android hardware support relative to Vulkan.

**Costs / risks**
- We own shaders, material system, batching, texture upload, context-loss handling, scene loading, culling, lighting and diagnostics.
- Feature growth can recreate the current tightly coupled renderer unless boundaries are enforced.
- Visual quality and correctness depend on our own implementation and tests.

### B. Google Filament
**Advantages**
- Production-grade physically based rendering, material tooling and glTF ecosystem.
- Provides a mature rendering abstraction and can reduce bespoke graphics engineering.
- Supports Android and multiple graphics backends depending on device/build.

**Costs / risks**
- Adds native binaries, initialization/resource lifecycle and integration surface.
- More renderer capability than a deliberately stylized launcher may need.
- Package size and runtime memory vary by included libraries, ABI splits and features. Do not repeat unverified blanket claims such as "30–50 MB overhead"; measure the exact release configuration.
- Widget/card overlays and Android launcher integration still require custom application architecture.

### C. Vulkan
**Advantages**
- Explicit GPU resource and command submission control.
- Potential benefits for workloads with substantial parallel command generation or CPU driver overhead.

**Costs / risks**
- Much greater implementation and validation complexity.
- Device/API support varies; cannot be assumed on every supported phone.
- A small launcher scene is unlikely to justify this complexity before profiling proves GLES is CPU/driver bound.

### D. Conventional 2D-only rendering
Not the product direction, but it is the mandatory resilience and fast-access path. It must remain independently usable and should be benchmarked as the baseline for launch latency, app search and idle cost.

## Prototype bake-off (mandatory)

Build isolated prototypes with the same scene and workload:
- one room, one adjacent room/portal, 30 representative props, 12 wall cards, one dynamic atlas, one animated light accent, camera movement and tap selection;
- identical texture assets, resolution, visual quality target and device configuration;
- include cold initialization, warm resume, context loss, background/foreground and repeated room transitions.

Prototype A: GLES 3.0 implementation with batched static geometry, instanced/reused props where appropriate, texture atlas, simple materials, baked/vertex lighting and no real-time shadow maps.

Prototype B: minimal Filament Android integration with only required runtime artifacts, same scene and visual target. Record dependency graph and exact APK/AAB size contribution.

Prototype C: do not implement a full Vulkan renderer initially. First record Vulkan support on target devices and profile GLES. Only build a Vulkan spike if evidence shows a material CPU/driver bottleneck that Vulkan can plausibly address. Filament's Vulkan backend is not equivalent to a custom Vulkan implementation.

## Measurement protocol

Run release-like builds on the user's actual phone and at least one lower/mid-tier reference device if available. Repeat each test at least 5 times after a controlled warm-up. Record median and p95, not only best FPS.

Measure:
- cold TTID and time-to-usable-home;
- warm return-to-home time;
- first 3D frame and first interactive frame;
- frame-time p50/p90/p95/p99 while idle, walking, rotating, opening drawer, editing cards and switching rooms;
- Java/Kotlin PSS, native PSS, total PSS and peak memory;
- APK/AAB download size and installed size per ABI;
- GPU/CPU utilization and thermal state over a 10-minute scripted session;
- battery delta during 30-minute static idle and 15-minute active use;
- allocations/GC pauses and texture/GPU resource estimates;
- crash/context-loss recovery and implementation complexity.

## Decision gates

A renderer is eligible only if it:
1. Meets all mandatory budgets in PERFORMANCE.md on the target device.
2. Has no worse p95 frame pacing than the alternative at equivalent visual quality.
3. Does not exceed the v2 APK and memory budgets without a documented, approved trade-off.
4. Survives background/foreground, app launch/return, resize/orientation and GL/device context recreation tests.
5. Supports a clean renderer-independent scene model and UI overlay boundary.
6. Has acceptable maintenance cost for a small Android project.

Choose the simplest candidate that meets requirements. If GLES and Filament both pass, compare maintainability and visual quality rather than assuming one is automatically superior. Reject Vulkan unless a measured bottleneck and device coverage justify it.

## Provisional direction

Keep the existing GLES implementation as a reference and build a clean, minimal GLES prototype first because it is the lowest-risk baseline. This is **not** approval to commit the full rewrite to GLES. Filament must receive a fair, equivalent prototype. Renderer choice is an explicit gate before building the full world.
