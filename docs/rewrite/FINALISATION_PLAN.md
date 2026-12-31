# Atrium finalisation plan

**Working branch:** `rewrite/atrium-lightweight-v2`  
**Created:** 2026-12-28  
**Authority:** This is the ordered execution plan for the remaining rewrite. The execution board records evidence and current status. Do not skip gates because a later task is more interesting.

## Product acceptance target

Atrium is a capable 3D Android launcher that remains stable and responsive on constrained devices. The DOOM Principle is a design constraint, not permission to remove features: bounded CPU/GPU work, compact data, predictable memory use, lifecycle-correct resource ownership, low idle activity and graceful fallback must coexist with the intended spatial experience.

Target hardware includes the user's Tecno Spark 30C (Android 14) and the broader budget-device class. The repository and GitHub Actions can establish source correctness and emulator behavior, but cannot establish target-device frame pacing, battery use, thermal behavior or vendor EGL reliability.

## Execution rules

1. Work only on `rewrite/atrium-lightweight-v2`. Do not merge, publish a release, change the application identity or replace signing credentials without explicit approval.
2. One coherent implementation batch at a time. Inspect relevant code, call sites and ownership before editing.
3. Every batch needs a stated failure hypothesis, acceptance criteria, focused tests and a full diff review.
4. Wait for CI to finish before pushing another code batch on the same ref. Documentation-only changes are acceptable only when they do not supersede an active code verification run.
5. A CI failure must be classified from logs: source/test failure, infrastructure/dependency failure, emulator instability or test-harness defect. Retry external failures; do not label them code regressions or passes.
6. Keep an explicit distinction between source-reviewed, unit-tested, emulator-tested and physically device-tested.
7. Do not claim measured performance without target-device measurements. Do not treat emulator SwiftShader/gfxinfo output as hardware performance.
8. Do not merge or release until all software gates pass and device-dependent gates are either completed or explicitly accepted as release limitations by the user.

## Gate 1 — Build integrity and current lifecycle patch

**Status: DONE**

Scope:
- Verify the stale `onSurfaceTextureSizeChanged` identity guard.
- Complete launcher unit tests, debug/verification APK builds and Android 15 lifecycle instrumentation.
- Inspect the actual instrumentation XML and test log, not only the workflow summary.
- Confirm permanent shutdown, normal stop/start and two consecutive Activity recreations still pass.
- Classify Maven Central HTTP 429 failures as infrastructure and retry without changing source.

Exit criteria:
- All required build/test jobs pass on a commit containing the latest lifecycle patch.
- Instrumentation report shows zero failures/errors/skips for the required suite.
- Exact commit SHA and CI run are recorded in the execution board.

## Gate 2 — Renderer correctness and resource ownership

**Status: DONE for software verification; physical vendor-driver validation remains in Gate 5**

Initial source audit (2026-12-29): `GLTextureView` surface state is lock-guarded and EGL handles are GL-thread-confined in the reviewed implementation. A shared identity predicate backs stale-size, stale-destroy and deferred-release comparisons. CI #285 passed on exact source commit `a77c1980a4417039095bab1d9b361ff70b4f8c29`: 101 unit tests, 0 failures, 0 skipped; Android 15 lifecycle instrumentation 4 tests, 0 failures, 0 errors, 0 skipped. The two new identity tests cover exact-instance acceptance, equal-but-distinct rejection and null-current rejection. Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52404641249. The current Activity instrumentation still does not inject stale callbacks directly. Remaining stress work includes detach/reattach during EGL retry, overlapping old/new surface handoff, repeated context loss and slow callback/pause behavior. The 250 ms EGL retry, 500 ms detach join, 300 ms destroy wait and 300 ms pause acknowledgement are bounded, but bounded waits alone do not prove prompt or complete teardown under a stalled renderer/driver.


Final software evidence (2026-12-31):
- CI #301 passed on `3d534efa8e8bff943021c8b0d85130637f386d65`: 105 unit tests and 6 Android 15 instrumentation tests, all passing; launcher and instrumentation APK builds passed. Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52912206170.
- The instrumentation suite includes a deterministic detach/reattach overlap test. It blocks the retiring render thread inside its first draw, verifies that the old thread is still alive after the bounded detach join, reattaches the same view, releases the old draw, and verifies that the replacement thread presents frames.
- The renderer release regression test confirms queued GL actions do not execute after terminal release. Queue capacity is 128 and the per-frame drain is capped at 8 actions or a 1 ms soft budget.
- Callback and lifecycle review found no synchronous renderer-release re-entry from callbacks reachable through queued actions. MainActivity teardown/fallback is the renderer release owner. The wake callback signals the GLTextureView condition and does not synchronously call back into renderer teardown.
- Software Gate 2 is closed. Physical vendor EGL stalls, repeated context loss and real-device handoff behavior remain unverified and are explicitly retained as Gate 5 device-validation items.


Scope:
- Review GL thread ownership, EGLSurface/context teardown, SurfaceTexture identity and deferred release.
- Exercise repeated detach/attach, rapid replacement, resize callbacks, pause/resume, context recreation and permanent stop.
- Review stale generation handling and latest-wins CPU preparation for static world and dynamic sockets.
- Verify transactional mesh/texture replacement, cleanup on every failure path, executor shutdown and fallback behavior.
- Inspect texture upload work separately from mesh upload work; do not invent a general scheduler unless evidence supports it.

Exit criteria:
- Each identified race/failure mode has a deterministic test where practical, or a documented device-only test.
- No stale surface can clear or resize a replacement surface.
- No EGL object is used or destroyed from the wrong thread.
- No unbounded queue, retained obsolete generation or leaked staged GL resource is found in reviewed paths.
- CI passes after the batch.

## Gate 3 — Feature and UX parity

**Status: IN PROGRESS**


Initial source and Compose-test inventory is recorded in [GATE_3_FEATURE_INVENTORY.md](./GATE_3_FEATURE_INVENTORY.md). The seven-zone 3D world, spatial controls, station/app binding, Easy Home fallback, room dock, vistas, widgets, posters and room customization are present and have relevant Robolectric Compose interaction tests. Two material gaps are now explicit: letter-glyph app launching is absent, and search labels promise room/desk matching while current filtering only matches app display names and package names. Accessibility semantics/focus and actual visual validation remain open.


Scope:
- Create an explicit inventory of user-visible launcher capabilities from the actual code and product intent.
- Verify first-run, Home/default-launcher flow, app catalogue, profile-aware app launch, search, dock, navigation, room/zone movement, gestures, app sockets, widgets, posters, audio/visual states, saved views, settings and Easy Home fallback.
- Audit 2D and 3D mode parity: fallback must remain usable and must not silently lose user actions or settings.
- Audit touch target sizes, TalkBack labels/traversal, keyboard/switch access where supported, focus order, contrast and permission prompts.
- Test empty states, denied permissions, missing providers, removed apps and work-profile changes.

Exit criteria:
- Every preserved feature has an observable acceptance check and status.
- Critical launch/navigation flows work with and without 3D readiness.
- Accessibility issues are fixed or explicitly documented with rationale.
- No feature is marked complete solely from source presence or APK compilation.
- CI passes after changes.

## Gate 4 — Reliability, privacy and recovery

**Status: QUEUED**

Scope:
- Audit exported Activities/services/receivers/providers, intent validation, PendingIntent mutability and URI/file boundaries.
- Review notification listener and widget binding permissions and user-consent flows.
- Review backup/restore allowlists and migration behavior; preserve user preferences and imported poster artwork without backing up transient or inappropriate state.
- Test Activity recreation, process death/recovery, package/profile updates, permission revocation, widget-provider disappearance and malformed stored records.
- Review low-memory behavior, worker cancellation, lifecycle leaks and long-session cleanup.
- Add failure-injection tests for scene preparation, GL upload and optional providers where feasible.

Exit criteria:
- No known high-severity security or data-loss defect remains.
- Recovery paths have regression tests or documented device acceptance procedures.
- Long-running work is bounded/cancellable and owned by the correct lifecycle.
- CI passes after changes.

## Gate 5 — Performance evidence

**Status: BLOCKED-DEVICE for physical measurements; source audit can proceed**

Scope:
- Source audit per-frame allocations, draw/state churn, texture uploads, bitmap lifetimes, queue bounds and idle wakeups.
- Ensure animation and audio-driven work stop when inactive; verify lifecycle pause and idle waits.
- Prepare a repeatable target-device protocol: build SHA, Android version, thermal state, battery state, app count, scene complexity, cold/warm starts and repeat count.
- Measure cold/warm startup, time to usable shell, time to first presented 3D frame, frame-time percentiles/jank, PSS/native/GPU memory where available, idle CPU/GPU/wakeups, battery and thermal response.
- Test realistic and stress workloads: app catalogue size, dynamic sockets, widgets, poster artwork and long sessions.
- Record raw evidence and methodology. Do not infer 60 FPS from a configured target or an emulator.

Exit criteria:
- Source-level budget audit is complete.
- Target-device measurements are reproducible and tied to exact build/device metadata, or remain explicitly blocked.
- Any claimed improvement is supported by before/after comparable measurements.
- No unresolved stability regression under the agreed workload.

## Gate 6 — Release candidate and approval

**Status: QUEUED**

Scope:
- Run the full regression suite on the final candidate commit.
- Review complete diff, dependency changes, manifest, backup rules, app identity and versioning.
- Verify release signing using the owner's existing compatible credentials; never generate a replacement key as a shortcut.
- Produce a reproducible candidate and document checksum, source SHA, CI run, known limitations and test evidence.
- Complete device acceptance and accessibility checks.
- Ask for explicit approval before merge, publication or release.

Exit criteria:
- All software gates pass.
- Device-dependent evidence is complete or the user explicitly accepts clearly stated limitations.
- Signed candidate is reproducible and update-compatible.
- User approves release. Until then, remain on the rewrite branch.

## Current known evidence and limitations

- CI #281 passed on the earlier identity-based SurfaceTexture ownership implementation. The inspected instrumentation report contained 4 tests, 0 failures, 0 errors and 0 skipped; the Activity recreation test performs two recreations.
- **Gate 1 closed:** CI #282 attempt 2 passed on the exact stale size-callback guard commit `a1ad7e9fbae7216eb6b00e3c5d40d7806ed32879`. Unit tests, launcher APK and instrumentation APK builds, and Android 15 lifecycle instrumentation all passed. Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52381764162.
- The downloaded instrumentation XML was inspected directly: 4 tests, 0 failures, 0 errors, 0 skipped; the test log ends `OK (4 tests)`. Covered cases include permanent renderer shutdown, normal stop/start, two consecutive Activity recreations with a successful EGL presentation after each, package identity and HOME intent registration.
- CI #282 attempt 1 was blocked before APK/instrumentation by Maven Central HTTP 429 resolving a Robolectric dependency. Attempt 2 recovered and completed successfully without a source change. This was an external dependency failure, not a source regression.
- Gate 1 verifies the existing lifecycle suite on the guard-containing commit. It does not directly inject a late stale size callback or prove every vendor TextureView/EGL race; those remain Gate 2 test/review targets.
- APK shrinking previously reduced the benchmark APK from 11.87 MB to 2.05 MB (82.7% file-size reduction). This is not installed-size, RAM, startup or battery evidence.
- Zero-frame idle waiting, bounded GL upload work, camera-input coalescing and dynamic texture staging are implemented at source level. Their target-device power/frame-time benefits remain unmeasured.
- No physical Tecno validation has been performed. No merge or release has been performed.

## Change control

If new evidence changes task order, update this plan and the execution board together and explain why. Do not silently skip or downgrade an acceptance criterion. A task may be marked DONE only with its evidence recorded; blocked tasks remain blocked rather than being declared complete.
