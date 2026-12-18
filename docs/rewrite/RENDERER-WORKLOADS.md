# Renderer benchmark workloads

## Decision rule

Do not select a production renderer from the geometry-only baseline. A renderer decision requires both workloads below, repeated on the same physical device and under the same display, thermal, and power conditions.

## Workload A: geometry and submission baseline

- Deterministic room made from box geometry.
- Position + vertex-colour data, one material, one indexed draw submission. The shared mesh now also carries UV0, but Workload A's shaders/material ignore it.
- No texture sampling, transparency, shadows, or post-processing.
- Purpose: isolate baseline scene submission, vertex processing, and surface composition overhead.

This workload is intentionally simple. It is not representative of the final launcher by itself.

## Workload B: textured launcher surfaces

Implement as a second selectable scenario in the same benchmark APK. Both backends must consume the same generated asset and geometry inputs.

### Shared scene and assets

- Preserve the exact room layout, camera, object count, card count, animation toggle, and surface variants from Workload A.
- Add a deterministic 256 x 256 RGBA atlas generated in code at startup. Use a documented 4 x 4 tile layout with distinct restrained patterns: fine grid, diagonal hatch, dots, bands, and solid material swatches. No network or asset download.
- Use the same pixel bytes, UV coordinates, texture dimensions, mip policy, filtering, and wrap mode for GLES and Filament.
- Add UV0 to the shared mesh format. Every face uses a stable 0..1 UV rectangle; card faces map to atlas tiles deterministically from object ID. Keep UVs independent of camera and animation.
- Use opaque materials only in this workload. Transparency and blending would add a separate variable and should be a later workload.
- Keep a single atlas and a single material/batch where supported. Report actual draw/batch count; do not silently split one backend into more submissions.
- Enable mipmaps and trilinear minification only if both backends can use equivalent settings. Record the exact texture format and sampling configuration.

### Material variation

- Use the atlas to distinguish wall panels, desk surfaces, app stations, and wall cards.
- The first matched pass is intentionally unlit and uses atlas colour only. It does not claim to reproduce emissive accents, roughness, or physically based material response.
- Keep lighting and post-processing disabled for this first texture pass. Add matched emissive/roughness parameters only in a later workload with separately documented parity checks.

### Measurement

- Run the full four backend/surface combinations.
- Run baseline scene and maximum supported card load.
- Minimum five valid repetitions per combination and scene load, alternating backend order.
- Record frame interval P50/P95/P99/MAX, CPU submission timing, GPU timing source and percentiles when genuinely available, memory, startup, and thermal state.
- Capture screenshots from every variant and inspect texture orientation, atlas tile assignment, colour-space handling, mip selection, and visual parity.
- Reject runs with context loss, dropped surfaces, interruptions, or thermal escalation.

## Implementation safeguards

- Generate atlas pixels once from a shared pure Kotlin function. Tests must verify dimensions, byte count, deterministic output, tile boundaries, and UV ranges.
- Avoid per-frame texture upload, allocation, or atlas regeneration.
- Create GL textures and Filament texture resources only on their owning render/engine thread. Release them on that same lifecycle path.
- Recreate GPU resources after context loss; do not retain invalid GL names.
- Keep texture resource lifetime separate from geometry rebuilds so adding/selecting cards does not recreate the atlas.
- Verify all four build variants compile before recording results.

## Current status

Workload A remains the default untextured, unlit vertex-colour baseline. Workload B is now wired as a selectable scenario in the benchmark overlay. GLES compiles a separate textured shader program and lazily uploads the shared 256 x 256 RGBA8 atlas only after Workload B is selected. Filament lazily builds a separate UV-only unlit material and uploads the same atlas only on Workload B. Returning to Workload A releases the textured program/material and atlas so the baseline does not carry Workload B GPU allocations. Both B paths use one mip level, linear minification/magnification, and clamp-to-edge wrapping. Switching workloads resets the measurement window and starts a fresh three-second warm-up. The shared mesh retains identical geometry and UVs in both modes. The overlay also reports first-frame submission latency, process PSS/heap snapshots, and thermal status; telemetry collection runs on a separate worker so it does not deliberately add PSS sampling work to either renderer thread.

The implementation has not yet passed an Android Gradle build or physical-device validation. Texture orientation, Filament material compilation, pixel-buffer lifetime, context/surface recreation, and visual parity still require verification on all four variants. No renderer winner is declared until both workloads have valid repeated device measurements.
