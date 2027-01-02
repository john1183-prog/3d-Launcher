# Atrium execution board

**Working branch:** `rewrite/atrium-lightweight-v2`  
**Plan:** [FINALISATION_PLAN.md](./FINALISATION_PLAN.md)  
**Last updated:** 2027-01-02  
**Latest implementation commit:** `3d09b4b53b5c2bd477c6fa8a6a48cce51e8851de` (short-screen glyph sheet scrolling and safe-area handling; CI #317 running)

This board tracks evidence against the committed finalisation plan. A green CI run is not a substitute for physical-device validation or the final comparison against the original Atrium concept.

## Gate status

| Gate | Status | Evidence / remaining work |
|---|---|---|
| 1. Build integrity and lifecycle patch | **DONE** | CI #282 retry passed on `a1ad7e9`; unit tests, APK builds and Android 15 lifecycle instrumentation passed. |
| 2. Renderer correctness and resource ownership | **DONE** | CI #301 passed on `3d534ef`: 105 unit tests and 6 Android 15 instrumentation tests. Bounded GL-action queue, stale callback, detach/reattach overlap and terminal-release guard verified. Remaining vendor-specific EGL behavior is documented as device validation, not an emulator claim. |
| 3. Feature and UX parity | **IN PROGRESS** | Letter-glyph launcher is implemented and unit/UI-tested; Easy Home already searches apps, rooms and desks while the app drawer remains app-only. Accessibility semantics are added. A short-screen correction now applies safe-drawing insets and makes sheet content vertically scrollable; CI #317 is running. Focus-order, integrated-flow and physical visual validation remain. See [GATE_3_FEATURE_INVENTORY.md](./GATE_3_FEATURE_INVENTORY.md). |
| 4. Reliability, privacy and recovery | **IN PROGRESS** | Separated transient usage history from durable router settings, added legacy migration, narrowed cloud/device backup allowlists and added regression tests. CI #316 passed: 122 unit tests and 6 Android 15 instrumentation tests, all with zero failures/skips; both APK builds passed. Continue poster-file lifecycle, widget-provider restore and permission/process-death audits. |
| 5. Performance evidence | **BLOCKED-DEVICE for physical measurements** | Source audit can proceed. Actual frame pacing, memory, battery and thermal results require the target phone or equivalent physical hardware. |
| 6. Release candidate and approval | **QUEUED** | Requires software gates, device evidence or explicit acceptance of limitations, reproducible signing and user approval. |

## Latest CI evidence

### CI #301 — renderer release and detach/reattach verification

- Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52912206170
- Code commit: `3d534efa8e8bff943021c8b0d85130637f386d65`
- Result: **success**. JDK 21 setup, Android SDK setup, unit tests, APK builds, Android 15 instrumentation and report uploads all completed.
- Unit report: **105 tests, 0 failures, 0 skipped**. The new `queuedGlActionsDoNotExecuteAfterTerminalRelease` regression test passed.
- Android 15 instrumentation report: **6 tests, 0 failures, 0 errors, 0 skipped**. The six passing tests cover installed package identity, permanent stop, stop/start and Activity recreation, HOME intent registration, stale SurfaceTexture callbacks, and `rendererRecoversAfterViewDetachAndReattachDuringUnwind`.
- The detach/reattach test explicitly asserts that the retiring GL thread is still alive after the bounded detach join before the same view is reattached. It therefore exercises an actual overlapping unwind/handoff rather than only sequential detach/attach.
- Launcher APK and instrumentation APK builds passed. This is emulator verification, not physical-device validation.

### CI #309 — glyph launcher accessibility and current lifecycle rerun

- Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/53123851040
- Code commit: `8304a0b389798b7a56827d3dd2aa745915321304`
- Unit-test and APK-build stages passed on the initial attempt. The reports include 18 `ExampleRobolectricTest` cases and 5 `GlyphLaunchSheetTest` cases, all passing. The new semantics checks verify the named modal, dismiss action, and More Tools entry-point accessibility label.
- Android 15 instrumentation initially passed 5/6 tests. The existing `rendererSurvivesStopStartAndActivityRecreation` test failed when ActivityScenario could not return the Activity to `RESUMED` after stop/start. The test log shows severe Android emulator system-service contention and no Atrium fatal exception in that test log. This is classified as an inconclusive emulator/lifecycle test failure, not a proven production regression.
- The failed job was rerun on the same code commit and **passed**. The rerun unit report contains **119 tests, 0 failures, 0 skipped**. Android 15 instrumentation contains **6 tests, 0 failures, 0 errors, 0 skipped**, including the previously unstable Activity stop/start/recreation test and the detach/reattach unwind stress test. APK and instrumentation APK builds passed. The instrumentation exit code is `0`.
- Debug APK artifact from the initial run: [atrium-debug-apk](https://github.com/john1183-prog/3d-Launcher/actions/runs/53123851040/artifacts/18396196258). This is a CI artifact, not a release candidate or evidence of physical-device behavior.

### CI #309 rerun artifacts

- Unit report artifact: `18398352019`.
- Android instrumentation report artifact: `18398990559`.
- Both artifacts were downloaded and inspected; the test counts above come from the actual Gradle HTML and Android instrumentation reports, not just the workflow summary.

### Gate 2 source-review conclusion

- `glActions` is now a bounded `ArrayBlockingQueue` with capacity 128; the frame drain remains capped at 8 actions or a 1 ms soft budget. Overload is counted and logged. The look-delta coalescer can recover when enqueue is rejected. Other actions can still be rejected under extreme overload; this is a documented trade-off to revisit during Gate 3 input/interaction prioritisation, not a claim of lossless input.
- Queued actions now acquire `lifecycleLock` and check terminal release state before executing. `release()` uses the same lock, so it waits for a currently executing action and prevents queued actions from running after the terminal flag is published.
- MainActivity callbacks reachable from queued actions were reviewed. Tap/inspect and scene-ready/failure callbacks post to the UI thread; pose/gaze/stair callbacks update UI state or request a wake and do not synchronously call renderer release. The release call site is Activity teardown/fallback, outside these callbacks. No callback-to-release re-entry path was found.
- `setAudioPlaying` and the other lifecycle-sensitive setters serialize against terminal cleanup. `requestWake()` only signals the GLTextureView condition; it does not synchronously invoke renderer teardown.
- SurfaceTexture identity guards and deferred release remain in place. EGL handles remain render-thread-owned; renderer-held CPU/GL metadata references are cleared only after the render-thread stop handoff.
- Source review plus Android 15 emulator tests close the software Gate 2 criteria. Vendor-specific EGL driver stalls, repeated context loss on physical GPUs, and actual hardware detach/reattach behavior remain device-validation limitations under Gate 5.

### Earlier evidence retained

- CI #297 passed with 104 unit tests and 5 Android 15 instrumentation tests after the bounded queue and lifecycle setter guards.
- CI #288 passed with 5 Android 15 instrumentation tests, including stale callback injection.
- CI #285 passed with 101 unit tests and 4 Android 15 instrumentation tests.
- CI #282 retry passed and closed Gate 1. Its first attempt was blocked by Maven Central HTTP 429; retry passed without source changes.


### CI #316 — backup privacy and usage migration

- Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/53272159758
- Code commit: `4828b681b9c710f16347228a7c7effcc9cbcd0d6`
- Result: **success**. Unit tests, launcher APK build, instrumentation APK build, Android 15 instrumentation and report uploads all completed.
- Unit report: **122 tests, 0 failures, 0 skipped**. The new `BackupAndUsageStorageTest` contains 3 passing cases covering legacy migration, destination precedence/injected stores, and exact backup/device-transfer allowlists.
- Android 15 instrumentation: **6 tests, 0 failures, 0 errors, 0 skipped**. All lifecycle, stale-surface and detach/reattach tests passed. Exit code: `0`.
- Debug APK artifact: [atrium-debug-apk](https://github.com/john1183-prog/3d-Launcher/actions/runs/53272159758/artifacts/18466368342). This is a CI debug artifact, not a release candidate or physical-device evidence.

### CI #317 — glyph launcher short-screen correction

- Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/53309815574
- Code commit: `3d09b4b53b5c2bd477c6fa8a6a48cce51e8851de`
- Change: glyph sheet now applies safe-drawing insets and caps its content height with vertical scrolling, so controls remain reachable on short displays.
- CI is queued/running. No test-pass claim is made yet.

## Gate 4 current findings

- `AppRouterAndStorage` now stores launch counts and recent package history in `atrium_usage_prefs`, not the durable router preference file. The default constructor migrates legacy JSON values to the new store and removes old keys only after a successful destination commit. Existing destination values win. Explicitly injected preference stores retain their previous same-store behavior for tests. A follow-up correction makes the migration-selection flag explicit so constructor parameter/property shadowing cannot accidentally select the durable store.
- `backup_rules.xml` and both cloud-backup/device-transfer sections in `data_extraction_rules.xml` now include only `atrium_atelier_router_prefs.xml`, `atrium_widgets_posters_prefs.xml`, `atrium_room_customization_prefs.xml`, and `files/posters/`. Transient usage history is excluded.
- `BackupAndUsageStorageTest` covers legacy migration, existing-destination precedence, injected-store semantics and both XML allowlists. These tests are committed but have not yet been executed by CI. The GitHub file-write commits did not produce a workflow run, so no test-pass claim is made for this batch.
- Poster import is content-URI-only, bounds the source image at 100 million pixels, decodes with sampling, downsizes to at most 512 px and stores generated JPEGs under app-private `files/posters/`. Load-time filename validation and canonical-parent checks are present. Remaining review: replacement/deletion cleanup of orphaned imported images and provider identity validation for restored Android widgets.

## Gate 3 current findings

- The feature inventory confirms seven spatial zones, spatial look/move, station-based app launching, Easy Home fallback, room navigation, saved vistas, app binding, widgets, posters and room customization.
- The A–Z glyph launcher is implemented as a separate trace mode. W auto-launches only with high confidence and a unique installed-app match; ambiguous matches show explicit choices. Text-search fallback remains.
- Easy Home search already returns app, room and desk matches. The app drawer remains app-only; its desk jumps are derived from app matches. The two search surfaces have different intentional scopes.
- Glyph launcher semantics and entry-point labels are covered by Compose tests. Source review finds the sheet's content column is not vertically scrollable and the bottom-aligned sheet does not apply safe-drawing/navigation-bar insets; short displays can clip controls. TalkBack focus isolation, full focus order, narrow-screen layout and physical visual validation remain open.
- The reopened sandbox has no attached ADB device. CI Android 15 emulator tests are available, but they do not replace a live walkthrough on the Tecno target device.

## Project-wide completion requirements

- Keep working only on `rewrite/atrium-lightweight-v2`. No merge, release, identity change or signing-key replacement without approval.
- Do not claim physical-device performance from emulator output or source inspection.
- At completion, perform **two separate final audits**:
  1. Results versus every gate and acceptance criterion in the finalisation plan.
  2. Feature-by-feature comparison of the finished launcher against the original Atrium concept: navigable 3D rooms/zones; spatial look/turn/move; gesture app launching; Monolith Atelier aesthetic with JARVIS/Iron Man influence; contextual/AR-like overlays and dynamic app sockets; native Kotlin/OpenGL ES implementation; and the DOOM principle of preserving capability through efficient engineering.
- Report what was delivered, changed, omitted, and what remains unverified. Do not declare completion from CI alone.
