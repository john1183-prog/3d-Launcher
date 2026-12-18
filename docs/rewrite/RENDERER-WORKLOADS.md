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
- Apply the same modest emissive accent and roughness/material parameters to corresponding surfaces in both backends. If a parameter cannot be matched exactly, document the difference rather than pretending equivalence.
- Keep lighting and post-processing disabled for the first matched texture pass. A later lighting workload can be added separately.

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

Workload A remains the active rendered workload. The deterministic RGBA8 atlas generator is implemented in `ProceduralAtlas.kt`, with coverage for byte count, deterministic output, opaque alpha, pattern variation, and UV tile mapping. The shared scene mesh now carries UV0 in a nine-float position/color/UV layout, with tests for UV bounds, index validity, and the built-in card count. Backend texture upload, sampling, workload selection, and physical-device measurement are not yet implemented, so Workload B is not runnable. The atlas generator passed an independent Kotlin sandbox smoke check; this is not an Android Gradle build or device validation. No renderer winner is declared until both workloads have valid device measurements.
