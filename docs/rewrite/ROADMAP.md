# Atrium v2: rewrite roadmap and working agreement

## Branch and safety

- Base: `main` at `1151f8922de11ccbec4e9ed28d946744e6b6935f`.
- Working branch: `rewrite/atrium-lightweight-v2`.
- Keep main intact. No force-push, history rewrite, destructive cleanup or merge without explicit approval.
- Preserve old implementation as reference until new behavior is verified.
- Work in small reviewable milestones. Do not ask an agent to generate a large set of unrelated files in one shot.

## Milestone 0: baseline inventory, security and instrumentation
- Build current main and record CI result, APK size, manifest, dependencies, app startup and key flows.
- Create a feature parity matrix from PRODUCT_SPEC.md.
- Inspect current renderer and app integration for ownership/threading/lifecycle coupling.
- Record baseline performance on target hardware if available.
- Audit manifest/component exports, permission declarations, package visibility, backup rules, notification listener, biometric-gate semantics and system-setting side effects.
- Add security/privacy and accessibility acceptance tests; create a permission/data inventory.
- Output: baseline report, known defects, confirmed feature inventory, security/accessibility checklist and tests.

## Milestone 1: renderer bake-off and device-adaptive foundation
- Follow ADR-002: one architecture across low-end, mid-range and high-performance devices; no device-specific product forks.
- Build a small capability profile and testable quality policy after the renderer contract is stable.
- Build minimal equivalent GLES and Filament prototypes.
- Use the same small room, props, card panels, movement and interaction workload.
- Measure all ADR-001 metrics and record exact dependencies/artifact size.
- Validate across low-end, alternate-vendor/older, mid-range and high-performance device classes as devices become available.
- Keep 2D app search/launch independent of the 3D renderer.
- Do not start full-world implementation until renderer decision is documented.
- Vulkan remains a conditional investigation only.

## Milestone 2: vertical slice
- HOME launcher shell with 2D fallback, search, quick dock, Camera and Phone.
- One polished room, one portal/second room stub, one app station.
- Deterministic app catalog and launch flow.
- Renderer lifecycle, context loss, pause/resume and performance telemetry.
- Pass startup and frame pacing gates.

## Milestone 3: scene and navigation foundation
- Versioned world model and room streaming.
- Stable camera pose, safe movement, collision, tap-to-travel and reset.
- App routing and arrival tray.
- No customization expansion until navigation and launch are reliable.

## Milestone 4: customization
- Edit mode and command-based undo/redo.
- Wall card templates, posters, photo frames and app shortcut cards.
- Versioned persistence and migration tests.
- Add furniture/props and themes using reusable definitions.

## Milestone 5: feature parity
- Integrate remaining rooms and app zones.
- Live widgets, system telemetry, notifications and audio-active visuals behind explicit lifecycle/permission controls.
- Verify each preserved feature against the parity register.
- Add optional playful details only after performance headroom is demonstrated.

## Milestone 6: security, accessibility, optimization and release candidate
- Run target-device benchmarks and 10-15 minute thermal session.
- Verify app launch/return, package changes, data migration, security gates, TalkBack/Switch Access, large text, high contrast and reduced-motion.
- Verify permission revocation, backup/import recovery, malformed intents/assets and OEM system gestures.
- Produce signed/debug test APK through CI and release notes.
- User tests final candidate on phone; do not declare ready based on CI build alone.

## Definition of done

A milestone is done only when:
1. Code compiles and tests pass.
2. Relevant behavior is demonstrated, not merely implemented.
3. Performance is measured against the appropriate budget.
4. No unrelated feature was removed.
5. UI works with touch, accessibility and 2D fallback.
6. The diff is reviewed for unnecessary dependencies, allocations, permissions and complexity.
7. The branch and commit SHA are reported clearly.

## Agent execution rules

- Inspect before editing. Read repository instructions and current code first.
- State the intended change and files before broad implementation.
- Implement one vertical slice at a time.
- Never invent test results or claim device verification without running it.
- Do not modify main or protected instructions.
- Do not use broad destructive Git commands.
- User is mobile-only for this work and expects a testable final optimized launcher, not frequent requests to run commands locally. Use CI/build automation where possible, but be transparent about anything that requires physical-device validation.
