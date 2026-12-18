# Renderer benchmark protocol

## Purpose

Compare the current GLES 3.0 renderer path with the Filament backend without treating a single synthetic workload as a universal renderer ranking. Run the same protocol for each backend/surface combination:

- GLES + SurfaceView
- GLES + TextureView
- Filament + SurfaceView
- Filament + TextureView

## Comparison validity note

The current Filament benchmark calls `beginFrame` / `render` / `endFrame` from a Choreographer callback on the UI thread. GLES + SurfaceView renders on GLSurfaceView's GL thread, while GLES + TextureView owns a dedicated EGL render thread. These are different scheduling models, so results currently compare practical integration paths rather than isolating renderer-library overhead. Keep scheduler/thread placement visible in every report. Before claiming a renderer-only winner, either normalize the caller-thread model or explicitly limit the conclusion to the complete implementation path being measured. Filament's own engine also creates internal render/worker threads, but its Java `Renderer.render()` call still performs CPU-side work on the calling thread.

## Current workloads and limits

The checked-in scene is a deterministic room made from box geometry. Both backends consume the same position + RGBA + UV0 vertex layout (nine floats per vertex) and unsigned-short triangle indices. Workload A is untextured, unlit, and uses vertex colour; its shader/material ignores UV0. Workload B uses a separate textured shader/material and the shared procedural 256 x 256 RGBA8 atlas. Both B paths use one mip level, linear minification/magnification, and clamp-to-edge wrapping. The optional animation is a small pulse. Neither workload includes transparency, normal maps, shadows, post-processing, or realistic widget content.

Use the overlay selector to switch A/B. Every switch resets timing statistics and starts a fresh three-second warm-up. Workload B is implemented in both backends but remains unvalidated until Android builds and device runs confirm material compilation, upload, orientation, and visual parity. Neither workload alone is a complete simulation of the launcher.

## Run procedure

1. Build and install one flavor at a time. Use the same device, OS build, display resolution, refresh-rate setting, battery state, and app build.
2. Close background apps and allow the device to return to a comparable thermal state before each run. Record battery percentage and thermal status.
3. Keep the device unplugged during measurement unless all runs use the same charging condition.
4. Launch the app, select Workload A or B, and enable animation for the measured run. Allow the fresh 3-second warm-up after changing workload or animation, then record at least 60 seconds. Record A and B as separate scenarios; do not compare results from different workload selections as if they were the same test.
5. Repeat at the baseline scene and at the maximum supported card load of 20 total wall cards (the 12 built-in cards plus 8 added cards). Wait through the fresh warm-up after each animation restart.
6. Run each of the four backend/surface combinations at least five times per scene load. Alternate backend order between repetitions to reduce order and thermal bias.
7. Record the exact build variant, device model, Android build, screen refresh rate, ambient conditions, battery state, and thermal status with every result.
8. Reject runs with interruptions, incoming overlays, thermal escalation, context loss, or backgrounding. Repeat after the device cools.

## Metrics and interpretation

- FPS and frame interval percentiles describe presentation cadence, not GPU execution time.
- The overlay reports first-frame submission latency from renderer construction to its first submitted frame. This is not a display-present timestamp and should not be treated as exact time-to-visible-pixels.
- Process PSS, native PSS, Java heap, and thermal status are sampled asynchronously off the rendering thread. PSS is useful for process-footprint comparisons but does not guarantee visibility into all driver-managed GPU allocations.
- P50/P95/P99 are nearest-rank percentiles over a rolling 240-frame window; the overlay also reports the maximum interval in that window so isolated stalls are not hidden by P99.
- Valid frame intervals are not capped at 200 ms. Non-finite and non-positive samples are ignored rather than allowed to corrupt the statistics.
- The first 3 seconds are excluded as warm-up.
- CPU submit timing is backend-specific and its scope is explicitly disclosed in the overlay. GLES timing excludes framework buffer swap; Filament timing includes beginFrame through endFrame. Do not compare these CPU values as perfectly equivalent.
- CPU submit time is not GPU time. The GLES path reports GPU elapsed time only when `GL_EXT_disjoint_timer_query` is exposed; it uses a four-query ring, polls availability without waiting, and discards samples after a GPU-disjoint event. Otherwise it reports unavailable.
- The Filament path reads `Renderer.FrameInfo.gpuFrameDuration` from its bounded frame history. Filament can select native timer queries, fence-based timing, or a CPU fallback depending on backend capabilities, so the overlay discloses this as backend-dependent frame telemetry rather than claiming every value is a hardware GPU measurement. Compare it cautiously with GLES timer-query results.
- A SurfaceView and TextureView comparison includes their different composition and scheduling costs. Treat the surface variants as separate deployment choices, not merely renderer API measurements.

## Acceptance criteria for a renderer decision

A renderer is not selected from one run or one metric. Compare repeated-run medians and spread, P95/P99 frame intervals, sustained thermal behavior, memory use, startup/context-recovery reliability, and visual correctness. Prefer the backend that meets the launcher frame-time target with lower sustained power/thermal cost and reliable lifecycle behavior on the target low-end device.

## Known blockers before a production decision

- Validate matched Workload B texture orientation, Filament material compilation, pixel-buffer lifetime, and visual parity.
- Validate the benchmark build variants on Android and run the protocol on the target Tecno Spark 30C.
- Capture memory and thermal behavior over sustained sessions, including GPU/driver memory where the device exposes a reliable measurement.
- Confirm the Tecno exposes `GL_EXT_disjoint_timer_query`; otherwise the GLES GPU metric correctly remains unavailable. Record whether Filament reports valid frame-history timings on the same device.
- Verify all four variants visually and exercise pause/resume, surface recreation, context loss, and Activity destruction.

Until these checks are complete, results are preliminary and no renderer winner should be declared.
