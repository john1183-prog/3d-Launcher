# Atrium execution board

**Working branch:** `rewrite/atrium-lightweight-v2`  
**Plan:** [FINALISATION_PLAN.md](./FINALISATION_PLAN.md)  
**Last updated:** 2027-01-01  
**Current code commit:** `8304a0b389798b7a56827d3dd2aa745915321304` (latest code; subsequent documentation-only inventory correction)

This board tracks evidence against the committed finalisation plan. A green CI run is not a substitute for physical-device validation or the final comparison against the original Atrium concept.

## Gate status

| Gate | Status | Evidence / remaining work |
|---|---|---|
| 1. Build integrity and lifecycle patch | **DONE** | CI #282 retry passed on `a1ad7e9`; unit tests, APK builds and Android 15 lifecycle instrumentation passed. |
| 2. Renderer correctness and resource ownership | **DONE** | CI #301 passed on `3d534ef`: 105 unit tests and 6 Android 15 instrumentation tests. Bounded GL-action queue, stale callback, detach/reattach overlap and terminal-release guard verified. Remaining vendor-specific EGL behavior is documented as device validation, not an emulator claim. |
| 3. Feature and UX parity | **IN PROGRESS** | Letter-glyph launcher is implemented and unit/UI-tested; Easy Home already searches apps, rooms and desks while the app drawer remains app-only. Accessibility semantics are added. Small-screen, focus-order, integrated-flow and physical visual validation remain. See [GATE_3_FEATURE_INVENTORY.md](./GATE_3_FEATURE_INVENTORY.md). |
| 4. Reliability, privacy and recovery | **QUEUED** | Complete security, privacy, process-death, permission-revocation, malformed-state and low-memory audits. |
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
- The failed job was rerun on the same code commit. The rerun's unit tests passed and APK build was in progress at the time of this update; Android 15 rerun result remains pending.
- Debug APK artifact from the initial run: [atrium-debug-apk](https://github.com/john1183-prog/3d-Launcher/actions/runs/53123851040/artifacts/18396196258). This is a CI artifact, not a release candidate or evidence of physical-device behavior.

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

## Gate 3 current findings

- The feature inventory confirms seven spatial zones, spatial look/move, station-based app launching, Easy Home fallback, room navigation, saved vistas, app binding, widgets, posters and room customization.
- The A–Z glyph launcher is implemented as a separate trace mode. W auto-launches only with high confidence and a unique installed-app match; ambiguous matches show explicit choices. Text-search fallback remains.
- Easy Home search already returns app, room and desk matches. The app drawer remains app-only; its desk jumps are derived from app matches. The two search surfaces have different intentional scopes.
- Glyph launcher semantics and entry-point labels are covered by Compose tests. TalkBack focus isolation, full focus order, narrow-screen layout and physical visual validation remain open.
- The reopened sandbox has no attached ADB device. CI Android 15 emulator tests are available, but they do not replace a live walkthrough on the Tecno target device.

## Project-wide completion requirements

- Keep working only on `rewrite/atrium-lightweight-v2`. No merge, release, identity change or signing-key replacement without approval.
- Do not claim physical-device performance from emulator output or source inspection.
- At completion, perform **two separate final audits**:
  1. Results versus every gate and acceptance criterion in the finalisation plan.
  2. Feature-by-feature comparison of the finished launcher against the original Atrium concept: navigable 3D rooms/zones; spatial look/turn/move; gesture app launching; Monolith Atelier aesthetic with JARVIS/Iron Man influence; contextual/AR-like overlays and dynamic app sockets; native Kotlin/OpenGL ES implementation; and the DOOM principle of preserving capability through efficient engineering.
- Report what was delivered, changed, omitted, and what remains unverified. Do not declare completion from CI alone.
