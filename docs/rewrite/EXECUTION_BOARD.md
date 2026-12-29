# Atrium execution board

**Working branch:** `rewrite/atrium-lightweight-v2`  
**Strategic plan:** [ROADMAP.md](ROADMAP.md)  
**Finalisation gates:** [FINALISATION_PLAN.md](FINALISATION_PLAN.md)  
**Last reconciled:** 2026-12-29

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
| CI-02 | Skip full Android build for documentation-only commits | DONE | `0c8f2eb9daa1682f83697cb1a1359dfacc3c78e8`; code-path trigger confirmed by later successful runs |
| CI-03 | Verify startup and renderer pipeline batch | DONE | CI #175 passed on `cc5f57e152d1e03955310729239bdca016e008d8`; unit tests, launcher build, all four renderer-host builds and all six artifacts uploaded |
| CI-04 | Compile Macrobenchmark target and instrumentation APK | DONE | CI #182 passed with benchmark module, app benchmark variant, Macrobenchmark instrumentation APK, unit tests and launcher/renderer APK build matrix |
| CAT-01 | Metadata-first catalog, indexed lookups and frequent-app caching | DONE* | `d28361c`, `835a931`, `1cf9894` and subsequent CI |
| CAT-02 | Lazy bounded icon cache and launcher descriptor reuse | DONE* | `fc4205b`, `6d26d17`, `0acdee1`, `95cb4ea`, `e715167`, `43a8e30`; CI #132 passed |
| CAT-03 | Coalesce duplicate package/profile refresh events | DONE | `a3f8e76299269aae1c308776459b18f2308d1762`; CI #138 passed |
| SEC-01 | Remove DND side effect from visual lamp preset | DONE | `42ab8448ac6f7a91e99d990cf19fb1f250455461` and regression coverage |
| SEC-02 | Make biometric shortcut confirmation fail closed and accurately scoped | DONE | `19ddbcd5f0556afc3a4242a37f3f59adef45dd60`, `190f3aa84e0e2fe98c0427daf42e096aca9779a5`, `1272338564867eb627ef1c5dfc016e3a97d81b47` |

\* Historical completion evidence is recorded; the current catalog batch remains open until its call sites and lifecycle are audited end-to-end.

## Active batch: startup and catalog correctness

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| CAT-04 | Audit refresh single-flight state, callback threading, cancellation and lifecycle | DONE | `7cd181edf00a580e4f8af384cc011fb8eacf8e49`; atomic gate preserves mid-scan requests and coalesces concurrent events; CI #177 passed |
| CAT-05 | Verify icon-loader dispatch and profile-safe cache invalidation | DONE | `7cd181edf00a580e4f8af384cc011fb8eacf8e49`; main-thread decode guard, IO call-site audit and Robolectric regression test; CI #177 passed |
| START-01 | Trace cold-start critical path to first interactive 2D shell | IN PROGRESS | Cold/warm Macrobenchmark suite added with TTID/TTFD and PSS metrics; physical-device measurements remain outstanding |
| START-02 | Move optional world parsing/geometry preparation off critical path where safe | DONE | Metadata, room geometry and static mesh/direct-buffer preparation run off main/GL threads; GL upload is frame-budgeted on the GL owner thread; 2D shell remains active until complete scene publication; CI #175 passed |
| START-03 | Add startup milestone instrumentation | DONE* | Android Trace sections distinguish metadata parse, setContentView, scene completion, CPU static-mesh preparation and GL upload; fully-drawn callback follows first 2D shell draw; no device values claimed |

\* Instrumentation is source-verified; Macrobenchmark and physical-device capture remain blocked until device access.

### Verified startup implementation

- `AtelierWorldConfig.parseMetadata()` now parses spawn/navigation metadata without constructing room architecture, station props, socket rails or collision indexes.
- `AtelierWorldConfig.completeScene()` builds those scene structures separately; the existing synchronous `parse()` API remains as a compatibility wrapper.
- `MainActivity` now creates the 2D shell with metadata first, then runs scene completion on `Dispatchers.Default`. The preferred 3D mode is restored only after the scene is ready; a user preference change while loading is retained.
- `AtelierWorldConfigSplitTest` checks metadata deferral, equality with the legacy synchronous world, and deterministic CPU mesh output in direct buffers without a GLES context.
- `GLAtelierRenderer` now prepares static mesh geometry and direct upload buffers on a single background worker. A one-entry discard-oldest queue and generation token prevent obsolete scene requests from accumulating or publishing over newer scenes.
- The GL thread uploads prepared batches incrementally, capped at four batches and a 2 ms soft budget per frame. The existing scene remains visible until every replacement batch has uploaded, then the list is swapped atomically and the previous GPU batches are deleted. Stale prepared results are discarded; EGL context recreation schedules a fresh build for the latest requested world. The worker is stopped when the Activity is destroyed.
- The render loop sleeps while CPU preparation is in progress, wakes when prepared buffers are published, and remains active only while GL upload chunks remain. This avoids continuously rendering an empty scene while background preparation runs.
- The 2D home remains active until a non-empty complete world has uploaded. A readiness callback then restores the requested spatial mode. The worker explicitly wakes the GL render loop when preparation completes.
- Trace sections now separate metadata parsing, shell attachment, world completion, CPU mesh preparation and GL upload.
- Startup split commit: `25da57d7510c65038e8b28a578172cac7c9f4e80`. Test correction: `197867d2c215ec87e7450da668d26040b7f9d80`; CI #147 passed. Static renderer pipeline commits include `2cb87cdbb18916225031427c11b22452800b3883`, `f226002d0d2af4539ccb2c33135f51d45b65c149`, `1b1f34ed6586a0f6fa267cb8730aa14963bd506a`, `09c20dcabd9d647165f1092a68b3146f0266fa0d`, `dae0a3536a31c0d75ce5da4a5ff867f133b01ec9`, `16c7be5009dce8c386cd040981baa0cb6604c758`, and `cc5f57e152d1e03955310729239bdca016e008d8`. CI #175 passed with unit tests, launcher and four renderer-host APK builds, plus all six artifacts. Source-level startup work is verified; actual cold-start and frame-time improvement remains unmeasured on hardware.

## Phase B: renderer and resource efficiency

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| RENDER-01 | Map CPU scene preparation, mesh generation, GL upload and render-thread ownership | DONE | Static world pipeline split into CPU preparation/direct-buffer packing and GL-context upload; dynamic socket path tracked separately |
| RENDER-02 | Move static world CPU mesh preparation off GL thread and budget static uploads | DONE | Single-worker bounded latest-wins preparation; direct buffers built off-thread; at most 4 batches / 2 ms soft budget per frame; atomic swap only after full upload; CI #175 passed |
| RENDER-03 | Audit render-loop allocations, state churn and idle wakeups | IN PROGRESS | Source scan found no direct per-frame collection/array construction in `onDrawFrame`; remaining helper calls and device allocation/frame traces still need verification |
| RENDER-04 | Verify EGL/context/surface lifecycle and partial resource cleanup | IN PROGRESS | Reviewed EGL retry/teardown and deferred `SurfaceTexture` release; commit `d4d253d7e6fee91101d76b7960a2830f3e6b28bb` makes AI-crystal texture replacement transactional and guarantees generated/snapshot bitmap cleanup on upload failure; CI #189 passed |
| RENDER-05 | Benchmark equivalent GLES/Filament host variants | BLOCKED-DEVICE | Same workload, device/build metadata, repeated frame-time and memory samples |
| RENDER-06 | Make static world mesh replacement latest-wins and context-safe | DONE | Generation guards, synchronized publication, stale-result rejection, atomic batch swap, latest requested world retained across EGL recreation, worker release on Activity destruction; CI #175 passed |
| RENDER-07 | Move dynamic socket CPU mesh preparation off GL thread | DONE | `46566787b1e16de8352805e183277b3bca993bd1`; dedicated bounded latest-wins worker, direct-buffer CPU batches, 4-batch/2 ms GL upload chunks, existing transactional texture replacement retained; CI #176 passed |
| RENDER-08 | Instrument static texture atlas initialization | DONE | `Atrium#initStaticTextures` trace section now spans CPU bitmap creation and GL texture upload during initial context creation/recreation; CI #214 passed; duration not yet measured on device |

## Phase C: architecture and interaction

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| ARCH-01 | Reduce Activity ownership through testable services and stable state boundaries | QUEUED | Lifecycle wiring only where practical; behavior tests before refactor |
| UX-01 | Verify search, dock, Camera and Phone independently of 3D readiness | IN PROGRESS | Phone quick action and permission-free ACTION_DIAL route; callback pass-through corrected; CI #184 passed. First-touch, TalkBack and 2D/3D readiness parity remain open |
| UX-02 | Audit gestures, touch targets, TalkBack and 2D fallback | IN PROGRESS | App pin and Easy Home desk-jump use separate 48 dp controls below the app icon to avoid stealing launch taps; saved-vista delete uses a 48 dp header control. Remaining interactive surfaces, TalkBack traversal and full 2D/3D parity still require audit |
| UX-03 | Verify app routing, profile distinction and arrival behavior | IN PROGRESS | Found and fixed a work-profile fallback that could otherwise route through the personal-profile PackageManager path; regression test added. CI #186 passed on `afd76cc6ad1de08c58fe59a9d36e16af21398a83` |

## Phase D: security, reliability and parity

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| SEC-03 | Audit exported components, intent validation, PendingIntents and URI/file boundaries | IN PROGRESS | Poster IDs and photo filenames use an allowlist/strict generated-name pattern; content-URI-only import, 100 MP decode ceiling, canonical-path check and malformed-name tests added in `955f2cdfd6fc1044759f980cdc781989b65dd7f0` / `bb787f0f8c501e8e2e3bb3c661b213a0a5787ee4`; CI #188 passed. Dynamic package receiver is now non-exported |
| SEC-04 | Replace placeholder backup policy with explicit allowlist and restore validation | QUEUED | No accidental backup of transient/sensitive state; migration/recovery tests |
| REL-01 | Test package/profile changes, permission revocation and process recreation | QUEUED | No stale state/crash; graceful degradation |
| REL-02 | Verify widget lifecycle, provider updates and memory limits | IN PROGRESS | Host listening is tied to Activity start/stop; provider refresh now invalidates cached host-view creation attempts so a previously unavailable provider can recover. Widget JSON parsing now isolates malformed records; Robolectric regression added. Restore/provider-change/teardown audit remains open |
| PARITY-01 | Build feature parity acceptance register | QUEUED | Every preserved feature has observable acceptance evidence |

## Phase E: measured optimization and release candidate

| ID | Task | Status | Acceptance criteria |
|---|---|---|---|
| PERF-01 | Measure startup, frame timing, PSS, idle wakeups and thermal behavior on target hardware | BLOCKED-DEVICE | Repeatable device/build-specific results and trace evidence |
| PERF-02 | Profile realistic app counts, room complexity and widget/poster loads | BLOCKED-DEVICE | No regressions at agreed workload; memory/frame budgets documented |
| REL-03 | Long-session, rotation/process-death, low-memory and context-loss soak tests | QUEUED | No leaks, deadlocks, stale surfaces or unrecoverable state |
| RELEASE-01 | Release candidate, feature parity and security/accessibility gate | IN PROGRESS | CI #188 produced a testable debug APK and all four renderer-host APKs; accessibility, device acceptance and signed-release checks remain open |

## Latest CI regression and correction

- CI #195 passed on `d4cfd8b778fa4d6f46766ed1c756cb7b932b8d68`; launcher and renderer unit tests passed, all five APK outputs built, and test reports uploaded. Artifacts include the 17.2 MB debug launcher APK, two ~8.47 MB GLES host APKs, and two ~27.4 MB Filament host APKs.
- Accessibility target audit found three custom controls below the Android 48dp target. App pin, Easy Home jump-to-desk, and saved-vista delete targets are now 48dp while retaining their smaller visual glyphs. The Easy Home integration test now asserts the jump target's actual layout bounds are at least 48dp before tapping it.

- CI #194 passed on `ca71cf3db2c958153d5b6bdcdd49eea78775d133`; all workflow steps completed and six artifacts were uploaded, including the launcher debug APK and four renderer-host APKs.
- Widget restore audit found that one malformed widget JSON entry aborted parsing of every later entry. Parsing now isolates errors per record and has a Robolectric regression test. The embedded Easy Home widget card also cached a null host view indefinitely; provider refresh now changes an explicit revision key so it retries creation after a provider/profile becomes available.
- CI #191 failed one Robolectric interaction assertion after the app-pin target was moved below the icon. The test long-pressed the geometric center of the full tile; that center now correctly lands on the separate pin control, not the app icon. The renderer benchmark unit tests passed; 76 of 77 launcher tests passed.
- The first correction attempt failed at test compilation because it referenced an unscoped touch size and an unimported dp extension. Replaced that with a density-scaled point inside the icon's 52 dp region. This is test-only; the pin target remains separate. CI must verify the coordinates and interaction. This is a test-coordinate correction, not a rollback of the accessible pin target. The follow-up CI run must pass before this batch is accepted.

## Next execution order (governed by FINALISATION_PLAN.md)

1. **Gate 1 — Build integrity: DONE.** CI #282 attempt 2 passed on `a1ad7e9fbae7216eb6b00e3c5d40d7806ed32879`; unit tests, launcher/instrumentation APK builds and Android 15 lifecycle instrumentation all succeeded. The downloaded XML was inspected: 4 tests, 0 failures, 0 errors, 0 skipped. The test source confirms two consecutive Activity recreations, each followed by a successful EGL presentation. Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52381764162.
2. **Gate 2 — Renderer correctness: IN PROGRESS.** Audit detach/reattach, resize, context-loss, shutdown and failure recovery; add deterministic tests for uncovered races and rerun CI. CI #282 establishes the existing lifecycle suite on the stale size-callback guard, but does not directly inject an obsolete size callback or stress rapid surface replacement.
3. **Gate 3 — Feature and UX parity:** build a source-grounded feature acceptance register, then close navigation, launch, gestures, widgets, settings, 2D fallback and accessibility checks.
4. **Gate 4 — Reliability/security:** close exported-component, intent, backup/restore, process-death, permission-revocation, provider-recovery and low-memory gaps with tests.
5. **Gate 5 — Performance evidence:** finish source audit, then measure startup, frame pacing, memory, idle activity and thermal behavior on target hardware. Remains BLOCKED-DEVICE until performed.
6. **Gate 6 — Release candidate:** full regression, final diff/security/accessibility review and reproducible update-compatible signing. Requires explicit user approval before merge/release.

Do not work ahead into later gates except for independent source inspection that does not supersede an active CI run. Reorder only when new evidence justifies it, and record the reason in both plan and board.

## Device-validation boundary

Repository inspection and GitHub Actions can verify source consistency, JVM tests and APK builds. They cannot establish actual cold-start latency, display-present latency, GPU frame time, native/GPU memory, battery use or thermal behavior on the Tecno device. These remain **BLOCKED-DEVICE** until measured on hardware.


### Dynamic socket and catalog follow-up

- Dynamic socket topology now follows the same CPU/GPU ownership boundary as static world geometry. CPU mesh accumulation and direct-buffer packing run on a dedicated single-worker, one-entry latest-wins queue. GL object creation remains on the GL thread, uploads are chunked to four batches / a 2 ms soft budget per frame, and the existing staged texture transaction is retained. EGL recreation re-prepares the latest requested socket payload; Activity destruction stops the worker.
- CI #176 passed after this change: unit tests and all five APK builds succeeded, with six artifacts uploaded. The new CPU-only socket test verifies direct buffers, positive index counts and dynamic-socket metadata without a GLES context.
- Catalog refresh request state is being extracted into an atomic coalescing gate. Tests cover burst coalescing, a new event arriving during a scan and concurrent package/profile event bursts.
- Icon bitmap decoding now explicitly rejects main-thread calls. The active scene icon path already switches to `Dispatchers.IO`; a Robolectric regression test checks main-thread rejection and safe background resolution.


### Catalog completion evidence

- CI #177 passed after the catalog changes: all JVM/Robolectric and renderer unit tests passed; launcher and four renderer-host APKs built and uploaded.
- CAT-04 now has an atomic coalescing gate with deterministic burst, mid-flight and concurrent-event tests.
- CAT-05 enforces off-main-thread icon decoding. The visible scene path already uses `Dispatchers.IO`; the regression test verifies main-thread rejection and background-safe resolution.


### Signing boundary

- CI #188 passed on `bb787f0f8c501e8e2e3bb3c661b213a0a5787ee4`: launcher and renderer unit tests passed; Atrium debug APK plus GLES/Filament SurfaceView/TextureView prototypes were uploaded.
- The debug APK is for testing only. `app/build.gradle.kts` signs release builds with the `upload` key alias and requires `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD`. No signing keystore is tracked in the repository.
- The repository now ignores `*.jks`, `*.keystore` and `key.properties`. Do not generate a replacement upload key or change the application ID as a shortcut; preserve the existing app identity and use the owner's existing signing credentials for an update-compatible release.


### Widget-provider refresh and accessibility regression follow-up

- CI #196 exposed a test compilation error: Compose test bounds are a `DpRect`, not a width/height object. The 48dp assertion now measures the rectangle from its left/right and top/bottom edges, keeping the threshold in dp and avoiding density conversion mistakes.
- Work-profile `LauncherApps.Callback` events for package added, removed, changed, packages available and packages unavailable now refresh the widget-provider catalogue as well as the app catalogue. This closes the path where a work-profile widget provider could remain marked unavailable after profile/package recovery.
- Widget-provider refreshes now use an atomic coalescing gate and a short burst window. Duplicate package broadcast and LauncherApps events collapse into one scan; an event arriving during a scan schedules one follow-up. The provider revision still increments after each completed scan so embedded widget hosts retry creation.
- CI #196 failed before APK builds because of the DpRect test assertion compile error; no test or app runtime failure was observed in that run. This correction and callback coverage require the next CI run.

- Follow-up source review caught one more type mismatch in the corrected bounds assertion: `Dp` must be compared through its `.value` in this test. The assertion now compares the measured dp edge lengths as floats. The retry of CI #197 was superseded by this compile-safety correction before its result was accepted.


### Backup policy and latest verified build

- CI #198 passed on `c53eff3390d948247f87eac4fcc7843137727077`. The launcher and renderer unit-test job completed successfully; the workflow uploaded the 17.2 MB Atrium debug APK, two ~8.47 MB GLES renderer hosts, two ~27.4 MB Filament renderer hosts, and test reports. This is build/test evidence, not physical-device acceptance.
- Replaced the untouched sample backup templates with explicit durable-state rules: include shared preferences and app-private files for both cloud backup and device transfer. This preserves user preferences/bindings and imported poster images under `filesDir/posters`; Android's cache and no-backup exclusions remain in effect. No blanket data exclusion was introduced.
- App-widget host IDs can be invalid after restore or transfer. Their user configuration is intentionally preserved; provider/host recovery remains a reliability test item rather than deleting records on restore.
- Manifest review: the HOME/LAUNCHER Activity is intentionally exported for launcher selection. The notification listener is exported only so Android can bind it and is protected by `BIND_NOTIFICATION_LISTENER_SERVICE`. No broad package-visibility permission is present; queries are limited to required intent categories. This source review does not replace platform-level permission and device checks.


### CI #199 and follow-up source audit

- CI #199 passed on `f31d4dfe8cce8b69894d50088aaf11d37c3c90d0`: launcher and renderer unit tests passed; all five APK outputs and the test report artifact uploaded. Atrium debug APK: 17,240,494 bytes, SHA-256 `f431d89415bafa593c117d60a0c8b70250ff67017820107d128a9d96e5feb470`. The artifact expires 2027-01-05.
- Follow-up Activity lifecycle review: GL rendering is explicitly paused in `onPause`, resumed in `onResume`, and the render thread is stopped/joined on view detachment; widget-host listening starts/stops with Activity visibility. The GL thread owns EGL surface/context teardown. Source-level review only; repeated background/foreground and process recreation still need device validation.
- Manifest review: HOME and launcher entry points are exported by design; notification listener export is constrained by the platform `BIND_NOTIFICATION_LISTENER_SERVICE` permission. Package visibility uses specific intent queries rather than `QUERY_ALL_PACKAGES`; dynamic package/telemetry receivers are non-exported. User notification access remains opt-in through Android settings.
- Interaction audit confirms the Easy Home app tile uses a combined click/long-click action (launch/bind), with a separate 48dp desk-jump target and 48dp pin target; dock actions and close controls use Material minimum interactive sizing. Remaining work is TalkBack traversal/announcement testing and a complete feature-by-feature 2D/3D parity pass; source inspection is not acceptance evidence for those behaviors.
- No new source defect was confirmed in this pass. Do not mark UX-01/UX-02, REL-03, PERF-01/02 or RELEASE-01 complete on the basis of CI alone.


### Widget consent recovery and CI #200

- CI #200 passed on `ae28525d4cc7ff5bf0b9734a7586cf824b73c12b`: launcher and renderer unit tests passed; the Atrium debug APK and all four renderer-host prototypes built and uploaded. This verifies the system-picker cancellation cleanup from the preceding change.
- Provider-consent state is now included in Activity saved state: allocated host ID, flattened provider component identity and target wall slot. On recreation, the provider is re-resolved from the installed-provider catalogue after the widget store is initialized; the non-Parcelable `AppWidgetProviderInfo` object itself is not serialized.
- Consent completion now requires a successful result, a valid allocated ID and a successfully re-resolved provider. Cancellation, provider disappearance or failed restoration releases the allocated host ID rather than finalizing an incomplete widget. Launch failure clears pending state and deallocates the ID.
- Provider-consent and system-picker flows are mutually exclusive to prevent concurrent pending IDs from overwriting one another. A deterministic helper test covers success, cancellation, missing provider and invalid ID. CI must verify this patch before it is accepted; Activity recreation still needs a platform/device exercise.


### External Activity result state and CI #201

- CI #201 passed on `e47fd98763b7d10f859b329badde1c7de9bbb7e3`: launcher and renderer-benchmark unit tests passed; the launcher debug APK and all four renderer-host prototype APKs built and uploaded. Debug APK artifact: 17,241,890 bytes. Artifacts expire January 6, 2027.
- Saved the target wall slot for the system widget picker alongside its allocated host ID, so Activity recreation no longer relies on transient Compose UI state to decide placement. The picker result clears both pending values on success, cancellation or invalid result; launch failure also clears both.
- Saved the target poster prop ID while the system photo picker is open. The result callback consumes and clears that target before processing the selected URI, including cancellation.
- Removed `android:stateNotNeeded="true"` from MainActivity. This flag explicitly opts the Activity out of saved-state restoration and contradicted the pending external-flow recovery implemented for widgets and poster photos.
- Provider-consent state restoration from `e47fd98` remains covered by CI #201. The new picker-slot/photo-target and manifest changes require the next CI run; system-driven Activity recreation and process death still need real-device acceptance.


### Accessibility label correction

- Source review found a stale Easy Home lock-icon announcement ("Biometric Vault Safe") left over from the earlier security wording correction. It now announces that biometric confirmation is required for the specific shortcut, without implying vault or app-lock protection.
- App-drawer pin actions now include the app's display name in their TalkBack description ("Pin [app] to Hot-Desk Halo" / "Unpin [app]"), instead of the ambiguous generic "Pin app".
- Added a Compose semantics regression assertion for the named pin action. This test and the preceding external Activity saved-state patch are awaiting CI verification.


### Shared renderer upload budget correction

- Source audit found static-world and dynamic-socket mesh upload loops each owned an independent four-batch / 2 ms allowance. When both queues were active, the renderer could spend nearly twice the documented per-frame mesh-upload budget.
- Both loops now consume one shared frame counter and one shared timer. The four-batch cap and 2 ms soft budget apply across both queues together; the first batch is still allowed to guarantee forward progress, but only once per frame across the combined workload.
- Added deterministic unit coverage for first-batch progress, time-budget cutoff, combined batch cap and invalid counters. This validates scheduling policy, not actual GPU duration; hardware frame-time profiling remains required.
- Implementation is awaiting CI verification.


### Camera-look input queue coalescing

- Source audit confirmed `addLookDelta` allocated and enqueued one closure for every touch delta, while `onDrawFrame` drained the queue without a per-frame cap. Other discrete GL actions remain individually queued because their ordering and payloads matter.
- Camera-look deltas now accumulate behind one queued drain task per pending burst. The first event preserves the burst's position relative to other GL actions; subsequent pointer events add only two floats under a short lock and do not allocate additional queue entries.
- The drain resets its queued flag while holding the same lock, so input arriving during consumption schedules a fresh task instead of being lost. Added tests for burst coalescing, accumulated rotation and subsequent scheduling.
- This bounds look-input queue growth and closure allocation; it does not cap unrelated discrete actions or prove a measured frame-time improvement. CI run #51301923111 (attempt 2) passed on `a00a115f388b18201716a52608563516eab19e13`: launcher and renderer unit tests passed, the Atrium debug APK and all four renderer-host prototypes built, and test reports uploaded. The first attempt was blocked by Maven Central HTTP 429; the successful retry completed all jobs. Device touch-latency and frame-time measurements remain outstanding.


- Follow-up correctness refinement: the original auto-stair interruption rule triggers if **any individual** look event exceeds 1.2 degrees on either axis. Coalescing now preserves that event-level boolean instead of applying the threshold to the summed delta, so aggregation does not silently change the interruption behavior.


- A second behavioral review found that summing pitch deltas and clamping only once would differ from the original per-event clamp when input briefly hit a pitch limit and then reversed. The coalescer now composes pitch clamping as an offset plus a bounded interval, preserving sequential clamp results; a regression test covers the limit-and-reverse case. The original per-event auto-stair interruption threshold is also preserved as an accumulated boolean.


### Static texture initialization trace and CI #213

- CI #213 passed on `39d5da0da6f000a17938cbf5bf01b04d29b3bb29`: launcher and renderer-benchmark unit tests passed; the Atrium debug APK and all four renderer-host prototype APKs built; test reports and APK artifacts uploaded.
- The audio VU update now reuses its 256×192 bitmap, canvas, paints and drawing rectangle across active 75 ms updates. The canvas is recreated whenever its backing bitmap changes, preserving the required bitmap/canvas ownership relationship.
- Camera-look coalescing and the shared static/dynamic mesh-upload budget remain covered by their earlier passing CI runs.
- Static texture atlas initialization is now enclosed in an Android trace section, including bitmap generation and GL upload during context creation/recreation. This provides a measurable aggregate slice in Perfetto without changing threading or texture ownership. It does not yet separate CPU bitmap generation from GL upload; device trace capture is still required.
- No startup, frame-time or memory improvement is claimed from these source changes without target-device measurements.
- Follow-up CI #214 passed on `1052d0f3bc4db00a812d2425af91b2192cd1207a`; the trace instrumentation builds and all current launcher/renderer unit tests pass. This verifies instrumentation integration only, not a measured texture-init duration.


### GL lifecycle and accessibility source audit (2026-12-23)

- Re-reviewed the custom EGL render-thread shutdown path. EGLSurface/context teardown remains owned by the render thread in its `finally` block; surface destruction is acknowledged before deferred SurfaceTexture release; a detached thread that outlives the bounded join is not replaced until its EGL teardown completes. This is source review, not device stress verification.
- Activity pause requests renderer pause before returning; Activity destruction invalidates renderer build generations and shuts down both bounded CPU geometry executors. Repeated background/foreground, Activity recreation, context loss and detach/reattach still require target-device stress tests.
- Audited all `IconButton` instances in the Easy Home, drawer/HUD and navigation HUD source files. Each currently has a non-empty spoken content description. This does not certify every clickable parent, TalkBack traversal order, switch access or contrast; the broader accessibility acceptance task remains open.
- Backup rules intentionally include shared preferences and app files to preserve user settings and imported poster artwork. No credential or authentication-token store was identified in the inspected router/storage paths; validate any future sensitive-data feature before expanding backup scope.


### Dynamic texture upload cost audit (2026-12-23)

- Confirmed that transient bitmap ownership is explicit: generated bitmaps are recycled after upload; wall-widget snapshots and poster photos are also recycled by the renderer after consumption. Do not introduce a persistent bitmap cache for these paths without a clear ownership and memory budget.
- The renderer's comment at the dynamic Canvas-to-GL upload section says “1 batch per frame”, but this is not a true per-texture budget: telemetry uploads two textures in one branch, four Halo slots in another, and widget/poster branches may upload multiple textures. The mesh-upload budget does not cover these texture uploads. Treat this as a real frame-hitch risk to measure and, if confirmed, split into bounded per-texture work while preserving latest-wins replacement and bitmap cleanup.
- Telemetry is event-driven (power/thermal broadcasts, initial resume/context setup), not a per-frame timer. Therefore its two-texture update is not currently a reason to add a scheduler or persistent bitmap pool. Avoid that complexity unless traces show meaningful cost.
- Audio VU remains the only confirmed recurring Canvas upload (75 ms while audio is active); its bitmap, Canvas, Paints and RectF are reused. Other dynamic texture generators allocate owned bitmaps only when their corresponding state changes.
- Priority: measure the dynamic texture upload section with trace slices and frame-time data first. If one branch is consistently over budget, introduce a small resumable upload cursor for that branch rather than a general-purpose texture job framework.



### Renderer failure containment and CI #262 (2026-12-27)

- CI #261 passed after an emulator ADB-offline retry on commit `a0ff30f5f2b0d7fc6d6af04b3798950008e5665a`. Unit tests, launcher/instrumentation APK builds, Android 15 lifecycle instrumentation and artifact uploads all completed successfully.
- Static world CPU preparation, executor rejection and static GPU upload failures now reach a renderer failure callback. The Activity routes failures to a single Easy Home fallback path; cancellation is rethrown rather than misclassified as a renderer fault.
- The fallback permanently stops the GL view before hiding it. EGL teardown remains on the GL thread. The render-thread reference is cleared after permanent shutdown, while normal detach/reattach retains its restart behavior.
- CI #262 passed on `2918ce1da4c6c49d58f26cf609e8403706d9393a`: launcher unit tests, launcher and instrumentation APK builds, Android 15 lifecycle instrumentation and artifact uploads all succeeded.
- Test boundary: CI #262 verifies the existing lifecycle suite, not injected CPU/GPU scene failure or the permanent fallback path itself. Do not mark failure-recovery instrumentation complete until that path has a deterministic test.
- No target-device crash rate, startup, frame-time, memory or battery claim is made. Physical-device acceptance remains blocked.


### Permanent GL shutdown verification follow-up (2026-12-28)

- CI #270 on `db476d75b098af3774866c1cffbee47371174eee` passed launcher unit tests and both APK builds, but Android 15 instrumentation failed in `permanentRendererStopCannotBeUndoneByResume`: the GL render thread remained alive after the test's 2-second deadline.
- This is a real failed assertion, not an R8 retention failure. The other three lifecycle instrumentation tests completed. The logs do not establish whether the thread was still processing first-frame work or blocked in teardown.
- Source review found that the test waited for thread liveness and then performed its shutdown polling inside `ActivityScenario.onActivity`, sleeping on the main thread. That can starve main-thread TextureView callbacks while the GL thread is unwinding, so the test did not isolate renderer shutdown from UI-thread starvation.
- Commit `b54d118dca5cef9cbdba14f7d5572c271e20a6cd` moves the polling to the instrumentation thread and waits for the scene-ready accessibility state before requesting permanent stop. The stop deadline is now 5 seconds to accommodate an in-flight frame while still bounding the test.
- This is a test-isolation correction, not proof that the renderer now terminates correctly. Re-run Android 15 release-verification instrumentation and inspect the exact XML testcase result before marking permanent shutdown verified.
- No device-level shutdown, frame-time, memory or battery claim is made.

### Permanent GL shutdown verification and CI #277 (2026-12-28)

- CI #275 on `799dcad9299fa855c6128196792a1e0770cc7169` passed unit tests and APK builds but failed two Android 15 lifecycle tests. `permanentRendererStopCannotBeUndoneByResume` observed a live GL render thread after its 5-second termination deadline; `rendererSurvivesStopStartAndActivityRecreation` observed the recreated Activity remain in CREATED. These are recorded as actual test failures. The second may have been affected by shared emulator/test-process state, but that cause was not established.
- The test's readiness precondition only checked that a render thread existed. Thread liveness does not prove EGL initialization or successful presentation. Added a monotonically increasing successful EGL presentation counter to `GLTextureView`; the permanent-stop test now waits up to 30 seconds for a presented frame before requesting shutdown. This avoids issuing the shutdown request during renderer startup and provides a concrete readiness signal.
- Commits `51431779b436bdf925db57bee806525bc194bce0` and `e034e30fb108551f74d24e823c3d16d4b9f72282` implement the presentation counter and test precondition respectively.
- CI #276 was cancelled when the test follow-up superseded its commit; it is not a passing run.
- CI #277 passed on `e034e30fb108551f74d24e823c3d16d4b9f72282`. Unit tests, debug/verification APK builds and Android 15 release-verification lifecycle instrumentation passed. The downloaded instrumentation XML was inspected directly: 4 tests, 0 failures, 0 errors, 0 skipped. Both `permanentRendererStopCannotBeUndoneByResume` and `rendererSurvivesStopStartAndActivityRecreation` passed, as did application-context and HOME-intent tests.
- This establishes the tested emulator lifecycle paths for this commit, including a real presented-frame precondition before permanent stop. It does not establish physical-device behavior, GPU performance, idle power, memory footprint or frame pacing on budget hardware. The presentation counter is a test/readiness signal, not a performance metric.
- The CI emulator log contains substantial skipped-frame warnings during instrumentation and Activity setup. These are not valid Atrium target-device frame-time measurements and must not be presented as such.
- No merge or release was performed. Physical-device acceptance and broader stress testing (surface detach/reattach, repeated context loss, background/foreground cycling and injected scene-preparation failure) remain open.


### SurfaceTexture identity ownership and repeated recreation stress (CI #281, 2026-12-28)

- CI #281 passed on the rewrite branch after the render-thread surface ownership change and repeated Activity recreation test were added. Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52333912691.
- The instrumentation artifact was downloaded and its XML inspected directly: 4 tests, 0 failures, 0 errors, 0 skipped. The test log ends with `OK (4 tests)`.
- Passing tests: `applicationContextMatchesInstalledPackage`, `permanentRendererStopCannotBeUndoneByResume`, `rendererSurvivesStopStartAndActivityRecreation`, and `homeIntentFilterIsRegisteredByApplication`. The recreation test now performs two consecutive Activity recreations and waits for a successful EGL presentation after each replacement.
- The renderer tracks the exact `SurfaceTexture` currently owned by the GL thread instead of relying on a shared release acknowledgement. Destruction callbacks only wait for/defer the exact surface still owned by EGL; an old callback cannot clear a newer active surface. Deferred releases are filtered by object identity, and the old render thread clears only its own ownership during teardown.
- This closes the stale-acknowledgement race identified during source review for the tested lifecycle path. It is CI emulator evidence, not proof against every vendor EGL/TextureView race or physical-device lifecycle behavior.
- The CI log contains emulator-side ADB/storage cleanup warnings after instrumentation, but the test runner completed all four tests and Gradle reported BUILD SUCCESSFUL. These warnings did not fail the run.
- No FPS, battery, startup, GPU-memory or physical-device stability claim is made. Repeated context loss, rapid detach/reattach and long-session low-memory soak testing remain open. No merge or release was performed.


### Stale TextureView size callback guard (verified by CI #282)

- Follow-up review of the identity-based surface handoff found that `onSurfaceTextureSizeChanged` accepted callbacks without checking which `SurfaceTexture` emitted them. A late size callback from a retiring surface could overwrite the dimensions already recorded for its replacement and produce a stale viewport/aspect ratio.
- Commit `a1ad7e9fbae7216eb6b00e3c5d40d7806ed32879` now ignores size callbacks unless the callback's SurfaceTexture is the currently advertised object. This keeps viewport updates aligned with the same identity rule already used for destruction callbacks.
- CI #282 attempt 2 verifies this guard on the exact commit `a1ad7e9fbae7216eb6b00e3c5d40d7806ed32879`. Workflow run #282 passed unit tests, launcher and instrumentation APK builds, and Android 15 lifecycle instrumentation. The actual instrumentation XML was downloaded and inspected: 4 tests, 0 failures, 0 errors, 0 skipped. The test source confirms two consecutive Activity recreations and waits for a presented frame after each. Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52381764162.
- This validates the guard-containing build and existing lifecycle suite; it does not directly simulate a stale `onSurfaceTextureSizeChanged` callback arriving after replacement. Add a deterministic callback-identity regression test in Gate 2 if the callback can be driven without relying on nondeterministic device timing.

### Stale surface callback guard: CI #282 retry completed (2026-12-29)

- CI #282 attempt 1 was blocked before APK/instrumentation by Maven Central HTTP 429 resolving `org.robolectric:nativeruntime-dist-compat:1.0.18`; this was an external dependency failure, not a source/test regression.
- CI #282 attempt 2 completed successfully on `a1ad7e9fbae7216eb6b00e3c5d40d7806ed32879`: launcher unit tests passed, launcher and instrumentation APKs built, Android 15 release-verification lifecycle instrumentation passed, and reports/APK artifacts uploaded.
- The downloaded instrumentation XML was inspected directly: 4 tests, 0 failures, 0 errors, 0 skipped. Test log ends `OK (4 tests)`. Covered cases: application context/package identity, permanent renderer stop cannot be undone by resume, stop/start plus two consecutive Activity recreations with successful EGL presentation after each, and HOME intent registration.
- The test log and emulator log include skipped-frame / long-frame warnings during emulator setup and Activity recreation. They are not target-device performance evidence and do not change Gate 5's BLOCKED-DEVICE status.
- This closes Gate 1 for the guard-containing commit. Gate 2 begins with additional renderer ownership and race coverage. It does not prove physical-device behavior or directly force a late stale resize callback.


### Gate 2 initial renderer ownership audit (2026-12-29)

- Read the complete current `GLTextureView.kt` and its Android 15 lifecycle instrumentation source. Surface state (`surfaceTexture`, dimensions, flags and render-thread ownership) is read/written under the view's `ReentrantLock`; EGL display/context/surface handles are confined to `GLRenderThread`.
- The destroy callback only asks the GL thread to tear down the exact `SurfaceTexture` it owns. Deferred release excludes the exact currently EGL-owned object. A stale destroy callback cannot clear the replacement surface. The size callback now applies the same identity policy.
- Existing instrumentation exercises stop/start, permanent stop and two Activity recreations, but does not directly inject a late size callback or stale destroy callback. A small shared identity predicate now backs the callback guards and has a dedicated unit test for same-instance acceptance, equal-but-distinct rejection and null-current rejection. CI #285 is running on `a77c1980a4417039095bab1d9b361ff70b4f8c29`; do not count the new test as verified until that run completes.
- Current source review has not established an EGL thread-ownership violation. Remaining stress cases: rapid detach/reattach while EGL retry is sleeping, replacement arriving during old-surface teardown, repeated context loss, and pause/detach while renderer callbacks are slow.
- EGL retry sleeps are bounded at 250 ms; detach join is bounded at 500 ms and surface-destroy callback wait at 300 ms. These bounds avoid indefinite UI waits but do not prove prompt teardown under a stalled driver. The pause acknowledgement wait is also bounded at 300 ms and can return without an acknowledgement if rendering/callback work is slow. These paths need explicit stress evidence before Gate 2 closes.
- No target-device stability or performance claim is made.


### Gate 2 identity regression test verified (CI #285, 2026-12-29)

- CI #285 passed on exact source commit `a77c1980a4417039095bab1d9b361ff70b4f8c29`: https://github.com/john1183-prog/3d-Launcher/actions/runs/52404641249.
- The downloaded unit-test report was inspected: **101 tests, 0 failures, 0 skipped**. The new `SurfaceTextureCallbackIdentityTest` contributed 2 passing tests, covering exact-instance acceptance, equal-but-distinct rejection, and null-current rejection.
- The downloaded Android 15 instrumentation report was inspected: **4 tests, 0 failures, 0 errors, 0 skipped**; instrumentation log ends `OK (4 tests)`. Existing lifecycle coverage still verifies permanent stop, stop/start, two consecutive Activity recreations and successful EGL frame presentation.
- This verifies the identity helper and existing lifecycle suite. It is not a deterministic test that invokes the actual TextureView callbacks out of order, and does not yet close Gate 2.


### Gate 2 stale callback instrumentation and CI #286 (2026-12-29)

- Commit `7ca7877375b57e0f36b43e1d01f0ffbad3d87120` adds an Android instrumentation test that directly invokes `onSurfaceTextureAvailable`, then delivers size-change and destroy callbacks from the retired surface after a replacement is current. It asserts that the stale destroy callback does not clear the replacement and that its dimensions remain unchanged.
- CI #286 unit tests and APK builds passed. Its first Android 15 emulator attempt did not complete the instrumentation suite: only the first of five tests was reported, then the emulator became unavailable. The artifact XML records one failed/incomplete test and the platform error `device 'emulator-5554' not found`; logcat also records emulator service instability and a Bluetooth process SIGABRT. There is no completed assertion result for the new stale-callback test. Classify this attempt as emulator instability / incomplete instrumentation, not a source regression and not a pass.
- The failed instrumentation job was rerun without changing the tested commit. CI #286 attempt 2 is in progress. Gate 2 remains open until the retry's XML and logs are inspected.
- The new test uses a manually constructed SurfaceTexture and directly exercises the view callback methods. It validates the callback state guard, not a real asynchronous TextureView/driver handoff or EGL-owned surface teardown.


## Gate 2 verification update — 2026-12-29

- Code under test: `7ca7877375b57e0f36b43e1d01f0ffbad3d87120` (`test: exercise stale TextureView surface callbacks`).
- CI #286 attempt 1: unit tests and APK builds passed; emulator disappeared during instrumentation before the new test ran. Classified as emulator instability/incomplete, not a source failure.
- CI #286 attempt 2: unit report inspected directly: **101 tests, 0 failures, 0 skipped**; `SurfaceTextureCallbackIdentityTest`: **2 tests, 0 failures, 0 skipped**. All launcher and instrumentation APK build tasks passed. Android 15 instrumentation did not start: emulator boot consumed about 455 seconds, then ADB's post-boot input command failed with a broken pipe (exit 224). No instrumentation report was produced. This is a second infrastructure failure, not a pass and not evidence that the new Activity test failed.
- CI #286 attempt 3 was queued on the exact same code SHA; no source changes were made between attempts. Awaiting completion before another code batch.
- Workflow run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52504404609

Additional renderer ownership review:
- Confirmed a fallback cleanup gap worth addressing: `GLAtelierRenderer.release()` invalidates generations and shuts down both CPU builders, but it does not clear GL-thread-owned in-flight upload objects or the atlas's reusable audio bitmap. `fallBackToEasyHome()` keeps the Activity and renderer instance alive after stopping the GL view. In-flight prepared batches can therefore remain strongly referenced for the lifetime of the Easy Home Activity. This is a source-level retention finding, not yet a measured memory regression.
- Next batch after CI #286 completes: define a GL-thread-exit cleanup handoff, clear renderer-owned CPU staging references only after the render thread has stopped, and add deterministic lifecycle/cleanup coverage. Do not recycle or mutate GL-owned resources from the UI thread.
- Gate 2 remains **IN PROGRESS**. No performance claim, merge, or release is authorized by these results.


## CI #286 attempt 3 — instrumentation reached all five tests

- Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52504404609
- Code SHA tested: `7ca7877375b57e0f36b43e1d01f0ffbad3d87120`.
- Unit tests and both APK build tasks passed. Instrumentation executed all **5 tests**: **4 passed, 1 failed, 0 errors, 0 skipped**.
- The failure is now isolated to the newly added stale-callback test's construction of `GLTextureView`: `NoSuchMethodError` for Kotlin's synthetic default-argument constructor after R8 processing. The test used omitted default callback parameters, so the test APK invoked a synthetic constructor signature not present in the shrunk target APK. This is a test/variant ABI mismatch, not a demonstrated runtime failure in surface callback handling.
- Corrected in code commit `7ce7e7e8b542e0bae119f350d5292cc898fc52bd`: the test now passes both callback lambdas explicitly, invoking the primary constructor rather than its synthetic default-argument bridge.
- Next: run full CI on this corrected commit and inspect the actual five-test report. The stale callback behavior remains unverified until that run passes.
- Gate 2 remains **IN PROGRESS**. The prior renderer cleanup finding remains a separate source-audit task and must be validated before changing ownership.


## CI #288 — stale callback instrumentation verified (2026-12-29)

- Tested commit: `b19577644feccb5d683f0bfddc8f9f7944599913`.
- Workflow: https://github.com/john1183-prog/3d-Launcher/actions/runs/52574863752 — completed successfully.
- Downloaded unit report inspected: **101 tests, 0 failures, 0 skipped** across 12 test classes.
- Downloaded Android 15 release-verification XML inspected: **5 tests, 0 failures, 0 errors, 0 skipped**. The log ends `OK (5 tests)`.
- The newly added `staleSurfaceCallbacksCannotMutateReplacementSurface` now passes against the R8-shrunk verification APK. Lifecycle instrumentation also passes permanent stop, stop/start and repeated Activity recreation.
- CI artifacts uploaded successfully. This clears the current instrumentation blocker for Gate 2; it does not establish vendor-specific EGL stress behavior or target-device performance.
- Renderer resource cleanup remains a separate source-level finding. Next batch adds a terminal GL-thread-exit handoff so CPU references owned by the renderer are cleared only after EGL teardown. No GLES deletion will be attempted after the context is destroyed.
