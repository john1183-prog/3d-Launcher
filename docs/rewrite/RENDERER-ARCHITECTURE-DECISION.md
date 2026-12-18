# Renderer architecture decision

**Status:** provisional production direction; hardware validation pending  
**Date:** 2026-12-18  
**Scope:** Android immersive launcher, budget-device-first, stylized architectural scene with interactive app stations and a small number of live surfaces.

## Decision

Prefer **direct Android OpenGL ES 3.x on GLSurfaceView / SurfaceView** as the production rendering path, with a deliberately small renderer and explicit ownership of GPU resources. Keep Filament as a benchmark/reference candidate until a valid device comparison is available. Do not ship both engines in the production app merely because both exist in the benchmark.

This is an architecture decision based on workload fit and documented platform behavior, not a claim that direct GLES has already won a device benchmark.

## Target-device implications

The primary known test target is the Tecno Spark 30C: public device listings identify a MediaTek Helio G81 with Mali-G52 MC2 and Android 14. One device database reports GLES 3.2 and Vulkan 1.1 for the KL5 variant, but this is not a manufacturer guarantee and the installed driver capabilities must be queried on-device before relying on them. The 720p display reduces pixel workload compared with higher-resolution phones, but the launcher must still budget for Android's own UI, widgets, and background services.

Android now positions Vulkan as its primary low-level graphics API and documents lower CPU driver overhead versus GLES. That makes Vulkan a legitimate future candidate, not an automatic replacement here: it adds explicit resource/synchronization complexity, while this project needs a small controlled scene and a robust fallback across budget devices. Keep the renderer API behind a narrow boundary so a Vulkan backend can be added later if measured CPU submission becomes the bottleneck.

## Why this is the leading choice

1. **The intended scene does not initially need a general PBR engine.** The launcher is a controlled, stylized environment: repeated architectural geometry, a few materials, a limited atlas, simple camera movement, and restrained lighting. A compact renderer can implement exactly those features without carrying a broader material, lighting, and scene abstraction.
2. **Direct GLES minimizes layers and gives precise control.** It avoids the Filament engine/material abstraction and its additional native runtime. That is a plausible advantage for CPU submission cost, startup, package size, and memory on budget hardware. It is not proof that every GLES frame will be faster; a well-optimized engine can outperform naïve custom code.
3. **SurfaceView is the stronger default for a full-screen opaque renderer.** Android's documentation explains that TextureView content is incorporated into the app's view hierarchy and can require an additional GPU composition/copy path, while SurfaceView uses a separate composition layer and is recommended as the general solution. The launcher HUD can remain ordinary Android UI above the SurfaceView. TextureView should only win if its clipping, alpha, rotation, or integration advantages are actually required.
4. **The project needs predictable lifecycle and power behavior more than maximal material features.** A small GLES renderer can explicitly stop rendering while idle, rebuild resources after EGL context loss, and use a limited set of shaders and buffers.

## Why Filament remains in the benchmark

Filament is explicitly designed for efficient mobile rendering and supports OpenGL ES 3.0+ on Android. It is not a heavyweight engine that can be dismissed by assumption. It provides a mature material system, lighting, post-processing, and Vulkan/OpenGL backends. If the final scene grows to require complex PBR materials, image-based lighting, shadows, or substantial scene management, its optimized pipeline may justify its runtime cost and could outperform a naïve custom renderer.

The benchmark must therefore compare the same geometry, material complexity, texture inputs, camera, surface type, animation, and device state. A result from the current simple geometry or atlas workload is evidence only for that workload.

## Surface decision

- **Production default:** SurfaceView.
- **TextureView:** retain as a benchmark control and only adopt if a real UX requirement needs view-level transforms, clipping, or alpha and the composition cost is acceptable.
- **Important:** the benchmark's current Filament path is driven by Choreographer on the UI thread, while GLES SurfaceView runs on GLSurfaceView's GL thread and the custom GLES TextureView path has its own render thread. This means current backend results are not a pure renderer-only comparison. Scheduler/thread placement is a confounding variable and must be normalized or reported explicitly before declaring a backend winner.

## Benchmark decision gates

A production choice should use at least five valid repetitions per backend/surface/workload/load combination, alternating order, and recording:

- frame interval P50/P95/P99/MAX;
- CPU submission P50/P95/P99/MAX with precisely documented timing scope;
- GPU timing only when the source is a genuine GPU timer/query, never a CPU fallback mislabeled as GPU;
- process PSS, Java/native heap, startup/first-frame submission latency, thermal state, and sustained behavior;
- visual parity, input latency, surface lifecycle, context-loss recovery, and idle power behavior.

Use the 20-card maximum workload and both geometry and textured scenarios. Compare P95/P99 and sustained thermal behavior, not just average FPS. A renderer that produces a slightly higher peak FPS but worse tail latency, memory footprint, or thermal throttling is not automatically the winner.

## Reversal conditions

Reconsider Filament if matched tests show it meets or beats the direct GLES path on sustained P95/P99 frame time and CPU submission without unacceptable startup, PSS, package-size, or idle-power penalties, or if production visual requirements make its PBR/material pipeline materially valuable.

Reconsider TextureView only if the product's actual UI composition requires its capabilities and measurements show the cost is acceptable.

## Research references

- Android TextureView API: https://developer.android.com/reference/android/view/TextureView
- Android graphics architecture: https://source.android.com/docs/core/graphics/architecture
- AOSP TextureView / SurfaceView composition guidance: https://source.android.com/docs/core/graphics/arch-tv
- Filament introduction and Android backend/features: https://google.github.io/filament/dup/intro.html
- Android OpenGL ES support: https://developer.android.com/develop/ui/views/graphics/opengl/about-opengl
- Android Vulkan overview (documents lower CPU driver overhead; context for future API review, not a current migration recommendation): https://developer.android.com/games/develop/vulkan/overview
- Tecno Spark 30C KL5 device capability listing (third-party, verify on-device): https://www.deviceinfo.app/devices/tecno/spark-30c/
