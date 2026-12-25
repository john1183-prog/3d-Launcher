# ADR-001: Rendering technology and render-surface host for Atrium v2

- **Status:** Proposed; no backend or surface host selected for v2 until prototype evidence exists.
- **Date:** 2026-12-15
- **Decision owners:** Product owner and implementation team.

## Context

The current app uses a custom GLES renderer hosted by a custom TextureView/EGL14 render thread. This is not equivalent to the standard GLSurfaceView lifecycle. The rewrite must be light, responsive and visually expressive on entry-level Android devices while supporting modular rooms, wall cards, app props, selection feedback and modest animation.

There are two independent decisions:
1. Which rendering backend: custom OpenGL ES 3.0, Filament, or conditionally Vulkan?
2. Which Android surface host: SurfaceView/GLSurfaceView or TextureView/custom EGL?

Do not conflate a renderer backend with its Android surface host. Compare the same backend on candidate hosts where practical.

A rewrite must not choose by taste or marketing. Measure APK split size, first-frame latency, frame pacing, native memory, GPU behavior, composition cost, lifecycle correctness and maintenance cost.

## Backend candidates

### A. Custom OpenGL ES 3.0
**Advantages**
- Direct control over render loop, resource lifetime, draw batching and feature set.
- Existing code and knowledge provide a starting point.
- Can be small when scene/material scope is deliberately constrained.
- Broad Android device coverage relative to Vulkan.

**Costs / risks**
- We own shaders, material system, batching, texture upload, context-loss handling, scene loading, culling, lighting and diagnostics.
- Feature growth can recreate the current tightly coupled renderer unless boundaries are enforced.
- Visual quality and correctness depend on our own implementation and tests.

### B. Google Filament
**Advantages**
- Production-grade physically based rendering, material tooling and glTF ecosystem.
- Mature renderer abstraction can reduce bespoke graphics engineering.
- Android support and multiple graphics backends, subject to exact build/device configuration.

**Costs / risks**
- Adds native binaries, initialization/resource lifecycle and integration surface.
- More renderer capability than a deliberately stylized launcher may need.
- Package size and runtime memory vary by included libraries, ABI splits and features. Do not repeat unverified blanket claims such as a fixed 30-50 MB overhead. Measure the exact release build.
- Widget/card overlays and Android launcher integration still require custom application architecture.

### C. Vulkan
**Advantages**
- Explicit GPU resource and command submission control.
- Potential benefits for workloads with substantial parallel command generation or CPU driver overhead.

**Costs / risks**
- Much greater implementation and validation complexity.
- Device/API support varies and cannot be assumed on every supported phone.
- A small launcher scene is unlikely to justify this complexity before profiling proves GLES is CPU/driver bound.

### D. Conventional 2D rendering
Not the product direction, but it is the mandatory resilience and fast-access path. It must remain independently usable and is the baseline for launch latency, app search and idle cost.

## Surface-host candidates

1. **GLSurfaceView / SurfaceView:** standard Android GL lifecycle and a separate surface composition path. Potentially lower composition overhead, but test interaction with Compose overlays, z-order, system bars, screenshots and current Android SurfaceSyncGroup behavior.
2. **TextureView + custom EGL14 thread:** supports normal view hierarchy composition and overlay layering, but the app owns thread synchronization, EGL setup/teardown, context loss, pacing and surface lifecycle. Existing custom implementation is a reference, not an automatic winner.
3. **Filament's supported Android surface integration:** test on the same device and overlay configuration; do not assume it avoids host-level composition costs.

The old report of SurfaceView/BLASTBufferQueue timeouts is a test case to reproduce, not proof that all SurfaceView hosting is unsuitable.

## Mandatory prototype bake-off

Build an isolated prototype, not the full launcher. Same scene and workload across candidates:
- one room, one adjacent room/portal, 30 representative props, 12 wall cards;
- one dynamic icon/card panel, one animated accent, camera movement, tap selection;
- identical meshes, texture dimensions, resolution, visual target and Compose overlay content;
- cold initialization, warm resume, context loss, background/foreground and repeated room transitions.

Prototype A: GLES 3.0 with static batching, reusable/instanced props where appropriate, bounded texture atlas/cache, simple stylized materials, baked/vertex lighting and no real-time shadow maps.

Prototype B: minimal Filament Android integration with only required runtime artifacts and equivalent scene/quality.

Host spike: compare GLSurfaceView/SurfaceView and TextureView/custom EGL for GLES, then use the best-supported equivalent host for Filament. Capture visual correctness and input latency, not just FPS.

Do not implement a full Vulkan renderer initially. Only create a Vulkan spike if profiling shows a material CPU/driver bottleneck that Vulkan can plausibly address. Filament's Vulkan backend is not equivalent to a custom Vulkan implementation.

## Measurement protocol

Run release-like builds on the user's actual phone and at least one lower/mid-tier reference device if available. Repeat each test at least 5 times after controlled warm-up. Report median and p95/p99, not only best FPS.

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
- context-loss recovery, app launch/return, input latency and implementation complexity.

## Decision gates

A candidate is eligible only if it:
1. Meets mandatory budgets in PERFORMANCE.md on target hardware.
2. Has no worse p95 frame pacing than alternatives at equivalent visual quality.
3. Does not exceed APK and memory budgets without an approved trade-off.
4. Survives background/foreground, app launch/return, surface resize and context recreation.
5. Supports a renderer-independent scene model and clean overlay boundary.
6. Has acceptable maintenance cost for a small Android project.
7. Does not compromise the 2D fallback or critical one-tap controls.

Choose the simplest candidate that meets requirements. If GLES and Filament both pass, compare maintainability and visual quality rather than assuming one is automatically superior. Reject custom Vulkan unless measured evidence justifies it.

## Provisional direction

Keep existing GLES as a reference and build a minimal GLES prototype first because it is the lowest-risk baseline. This is **not** approval to commit the full rewrite to GLES. Filament and surface-host alternatives must receive fair equivalent tests. Full-world implementation is blocked until this ADR is updated with measured results and a chosen backend/host.


## Current research notes (2026-12-15)

- Filament's latest published release found during this audit is **1.81.2** (2026-12-09). Its Android AAR is listed at approximately 5.07 MB as a release artifact. This is a useful starting version for the spike, not a prediction of installed APK overhead; ABI splits, native libraries, R8, packaging and other dependencies affect the final delta.
- Android's TextureView documentation explicitly warns that TextureView may be slower than SurfaceView because the content is copied into the view. SurfaceView is the recommended general solution for surface rendering, but the existing project reports SurfaceView synchronization problems on recent Android versions. Reproduce that case rather than treating either source as universally decisive.
- Android's GLSurfaceView supports `RENDERMODE_WHEN_DIRTY` and `requestRender()`; its API documentation says this can improve battery life and system performance by allowing CPU/GPU idle between changes. The prototype must test this mode with Compose overlays and the real input/update model.
- Android Macrobenchmark provides startup, frame timing and trace metrics and can run in CI. Use it for repeatable launch/frame scenarios, then validate power, thermals and GPU behavior on physical target hardware.
- Actual system-wide playback capture is not a free extension of AudioManager callbacks: Android requires RECORD_AUDIO, user-approved MediaProjection, same-profile capture and the source app's capture policy. The v2 default remains playback-active ambience only.

## References

- [Filament releases](https://github.com/google/filament/releases)
- [Filament Android samples](https://google.github.io/filament/dup/android_samples.html)
- [GLSurfaceView API](https://developer.android.com/reference/android/opengl/GLSurfaceView)
- [TextureView API](https://developer.android.com/reference/android/view/TextureView)
- [Macrobenchmark overview](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview)
- [Audio playback capture](https://developer.android.com/media/platform/av-capture)
