# Atrium execution board

**Working branch:** `rewrite/atrium-lightweight-v2`  
**Strategic plan:** [ROADMAP.md](ROADMAP.md)  
**Last reconciled:** 2026-12-21

This board records evidence, not optimism. A task is complete only when its acceptance checks pass and commit/CI evidence is recorded.

## Operating rules

1. Keep `main` untouched. Work only on the rewrite branch; no merge or release without explicit approval.
2. Prefer one coherent, reviewable batch per commit. Avoid trivial commits.
3. Inspect call sites, ownership, threading, lifecycle and tests before changing code. Define a falsifiable hypothesis and acceptance criteria.
4. Run focused tests, then relevant CI. Wait for a run to finish before pushing another batch because the workflow cancels an older run on the same ref.
5. Review the full diff for correctness, regressions, allocations, thread violations, permissions, dependencies and accessibility.
6. Parallelize at most two tasks only when files and assumptions are independent. Integrate and run combined verification before completion.
7. Never claim device performance, visual parity or physical behavior from a successful compile.
8. Update this board in the same commit as each substantial implementation batch. Record SHA and CI run number.

## Status key

- **DONE**: acceptance criteria met; commit and CI evidence recorded.
- **IN PROGRESS**: actively inspected or implemented.
- **QUEUED**: ready after dependencies.
- **BLOCKED-DEVICE**: needs physical-device validation.
- **DEFERRED**: intentionally postponed with reason.

## Verified state

| ID | Work | Status | Evidence |
|---|---|---|---|
| CI-01 | Rewrite branch build and unit-test workflow | DONE | CI #138 passed on `a3f8e76299269aae1c308776459b18f2308d1762`; CI #142 also passed after catalog changes |
| CI-02 | Skip full Android build for documentation-only commits | DONE | `0c8f2eb9daa1682f83697cb1a1359dfacc3c78e8`; workflow syntax/trigger still requires the next code-path CI run for end-to-end confirmation |
| CAT-01 | Metadata-first catalog, indexed lookups and frequent-app caching | DONE* | `d28361c`, `835a931`, `1cf9894` and subsequent CI |
| CAT-02 | Lazy bounded icon cache and launcher descriptor reuse | DONE* | `fc4205b`, `6d26d17`, `0acdee1`, `95cb4ea`, `e715167`, `43a8e30`; CI #132 passed |
| CAT-03 | Coalesce duplicate package/profile refresh events | DONE | `a3f8e76299269aae1c308776459b18f2308d1762`; CI #138 passed |
| SEC-01 | Remove DND side effect from visual lamp preset | DONE | `42ab8448ac6f7a91e99d990cf19fb1f250455461` and regression coverage |
| SEC-02 | Make biometric shortcut confirmation fail closed and accurately scoped | DONE | `19ddbcd5f0556afc3a4242a37f3f59adef45dd60`, `190f3aa84e0e2fe98c0427daf42e096aca9779a5`, `1272338564867eb627ef1c5dfc016e3a97d81b47` |

\* Historical completion evidence is recorded; the current catalog batch remains open until its call sites and lifecycle are audited end-to-end.

## Active batch: startup and catalog correctness

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| CAT-04 | Audit refresh single-flight state, callback threading, cancellation and lifecycle | IN PROGRESS | Source audit underway; CI #142 passed, but dedicated deterministic coalescing/cancellation tests remain outstanding |
| CAT-05 | Verify icon-loader dispatch and profile-safe cache invalidation | QUEUED | Visible icons load off main; bounded memory; stale generations cannot publish; work-profile identity/badging preserved |
| START-01 | Trace cold-start critical path to first interactive 2D shell | IN PROGRESS | Confirmed full world parsing/geometry derivation runs before `setContentView`; metadata still parses synchronously |
| START-02 | Move optional world parsing/geometry preparation off critical path where safe | IN PROGRESS | Split metadata from geometry; background scene preparation and delayed spatial-mode readiness implemented, pending CI verification |
| START-03 | Add startup milestone instrumentation | QUEUED | TTID, first interactive and first 3D distinguished; no fabricated device values |

### Current startup implementation under verification

- `AtelierWorldConfig.parseMetadata()` now parses spawn/navigation metadata without constructing room architecture, station props, socket rails or collision indexes.
- `AtelierWorldConfig.completeScene()` builds those scene structures separately; the existing synchronous `parse()` API remains as a compatibility wrapper.
- `MainActivity` now creates the 2D shell with metadata first, then runs scene completion on `Dispatchers.Default`. The preferred 3D mode is restored only after the scene is ready; a user preference change while loading is retained.
- `AtelierWorldConfigSplitTest` checks metadata deferral and equality between the split and legacy synchronous world results.
- Implementation commit: `25da57d7510c65038e8b28a578172cac7c9f4e80`. CI #146 failed because new JVM tests used Android's unmocked `org.json.JSONObject`; production Kotlin compilation succeeded, but 2 tests failed before exercising parsing. Test class now uses the repository's existing Robolectric dependency (`197867d2c215ec87e7450da668d26040b7f9d80`); CI #147 is queued. This is source-level critical-path work, not a measured cold-start improvement yet.

## Phase B: renderer and resource efficiency

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| RENDER-01 | Map CPU scene preparation, mesh generation, GL upload and render-thread ownership | QUEUED | Ownership/thread map plus trace-backed hotspots |
| RENDER-02 | Move CPU-only mesh/texture preparation off GL thread and bound upload batches | QUEUED | GL calls stay on context thread; bounded queue/memory; context-loss-safe uploads |
| RENDER-03 | Audit render-loop allocations, state churn and idle wakeups | QUEUED | Hot-path allocation audit; render-on-demand when static; correct animation windows |
| RENDER-04 | Verify EGL/context/surface lifecycle and partial resource cleanup | QUEUED | Pause/resume/recreate/failure paths recover and release exactly once |
| RENDER-05 | Benchmark equivalent GLES/Filament host variants | BLOCKED-DEVICE | Same workload, device/build metadata, repeated frame-time and memory samples |

## Phase C: architecture and interaction

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| ARCH-01 | Reduce Activity ownership through testable services and stable state boundaries | QUEUED | Lifecycle wiring only where practical; behavior tests before refactor |
| UX-01 | Verify search, dock, Camera and Phone independently of 3D readiness | QUEUED | Reliable first-touch flows; no renderer dependency |
| UX-02 | Audit gestures, touch targets, TalkBack and 2D fallback | QUEUED | Discoverable gestures, no system-nav conflicts, accessible equivalent actions |
| UX-03 | Verify app routing, profile distinction and arrival behavior | QUEUED | Deterministic routing; user bindings never silently overwritten |

## Phase D: security, reliability and parity

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| SEC-03 | Audit exported components, intent validation, PendingIntents and URI/file boundaries | QUEUED | Explicit trust boundaries and malformed-input tests |
| SEC-04 | Replace placeholder backup policy with explicit allowlist and restore validation | QUEUED | No accidental backup of transient/sensitive state; migration/recovery tests |
| REL-01 | Test package/profile changes, permission revocation and process recreation | QUEUED | No stale state/crash; graceful degradation |
| REL-02 | Verify widget lifecycle, provider updates and memory limits | QUEUED | Listening only when appropriate; bounded snapshots; safe teardown |
| PARITY-01 | Build feature parity acceptance register | QUEUED | Every preserved feature has observable acceptance evidence |

## Phase E: measured optimization and release candidate

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| PERF-01 | Measure startup, frame timing, PSS, idle wakeups and thermal behavior on target hardware | BLOCKED-DEVICE | Repeatable device/build-specific results and trace evidence |
| PERF-02 | Profile realistic app counts, room complexity and widget/poster loads | BLOCKED-DEVICE | No regressions at agreed workload; memory/frame budgets documented |
| REL-03 | Long-session, rotation/process-death, low-memory and context-loss soak tests | QUEUED | No leaks, deadlocks, stale surfaces or unrecoverable state |
| RELEASE-01 | Release candidate, feature parity and security/accessibility gate | QUEUED | Roadmap gates pass; APK/release notes; user device acceptance |

## Next execution order

1. CAT-04: inspect every refresh trigger and lifecycle/cancellation path; add deterministic coverage before altering implementation.
2. CAT-05: verify actual UI icon-loader dispatcher and profile/cache invalidation.
3. START-01: map process launch, Activity creation, Compose shell, world parsing and renderer readiness.
4. START-02/03: remove measured critical-path work and instrument milestones.
5. Start RENDER-01 after startup work is integrated and green. Independent research may run in parallel; overlapping production edits may not.

## Device-validation boundary

Repository inspection and GitHub Actions can verify source consistency, JVM tests and APK builds. They cannot establish actual cold-start latency, display-present latency, GPU frame time, native/GPU memory, battery use or thermal behavior on the Tecno device. These remain **BLOCKED-DEVICE** until measured on hardware.
