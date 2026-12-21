# Atrium v2 rewrite dossier

This directory is the product and engineering source of truth for the lightweight Atrium rewrite.

## Documents
- [Product specification](PRODUCT_SPEC.md): product promise, UX, workflows, scope and preservation requirements.
- [Architecture decision record](ADR-RENDERER.md): renderer options and mandatory prototype bake-off.
- [System architecture](ARCHITECTURE.md): module boundaries, data flow, rendering, customization and Android integration.
- [Performance requirements](PERFORMANCE.md): budgets, benchmark protocol and release gates.
- [Creative UX and customization](EXPERIENCE.md): visual direction, wall cards, fun interactions and interaction rules.
- [Ambient interaction](AMBIENT-INTERACTION.md): JARVIS-inspired responsiveness, media awareness, contextual suggestions, commands, privacy and resource limits.
- [Security and accessibility research](SECURITY-ACCESSIBILITY-RESEARCH.md): competitor research, Android security, privacy, accessibility, OEM compatibility and release gates.
- [Baseline audit](BASELINE_AUDIT.md): verified source findings, risks and unmeasured items.
- [Renderer spike plan](RENDERER_SPIKE_PLAN.md): isolated prototype design and measurement protocol.
- [Rewrite roadmap](ROADMAP.md): staged implementation, verification and handoff protocol.
- [Execution board](EXECUTION_BOARD.md): live task queue, status, acceptance criteria, commit/CI evidence and device-only blockers.

## Current baseline
- Repository: `john1183-prog/3d-Launcher`
- Baseline branch: `main`
- Baseline commit: `1151f8922de11ccbec4e9ed28d946744e6b6935f`
- Rewrite branch: `rewrite/atrium-lightweight-v2`
- The baseline is a Kotlin Android app using a custom GLES renderer and Compose UI. The source tree includes a large integration Activity, world configuration, renderer, navigation/physics, app routing/storage, dynamic texture atlas, widget/poster store and customization UI.
- These documents do not claim that every described feature is currently bug-free. Existing features are preservation candidates and must be verified against code and device behavior before migration.

## Non-negotiable engineering rules
1. Do not modify `main` during the rewrite.
2. Do not choose a renderer by taste or marketing. Prototype and benchmark first.
3. Keep a usable 2D path and critical shortcuts available at all times.
4. No feature is considered preserved until its behavior has an acceptance test or an explicit manual verification record.
5. Do not trade reliability, accessibility or app-launch speed for visual effects.
6. Avoid dependencies, permissions, background work and runtime allocations unless they earn their cost.
7. No commits to `main`, force pushes, destructive history rewrites or deletion of the old implementation as part of early milestones.
