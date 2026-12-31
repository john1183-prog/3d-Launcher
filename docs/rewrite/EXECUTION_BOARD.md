# Atrium execution board

**Working branch:** `rewrite/atrium-lightweight-v2`  
**Plan:** [FINALISATION_PLAN.md](./FINALISATION_PLAN.md)  
**Last updated:** 2026-12-31  
**Current code commit:** `3d534efa8e8bff943021c8b0d85130637f386d65`

This board tracks evidence against the committed finalisation plan. A green CI run is not a substitute for physical-device validation or the final comparison against the original Atrium concept.

## Gate status

| Gate | Status | Evidence / remaining work |
|---|---|---|
| 1. Build integrity and lifecycle patch | **DONE** | CI #282 retry passed on `a1ad7e9`; unit tests, APK builds and Android 15 lifecycle instrumentation passed. |
| 2. Renderer correctness and resource ownership | **DONE** | CI #301 passed on `3d534ef`: 105 unit tests and 6 Android 15 instrumentation tests. Bounded GL-action queue, stale callback, detach/reattach overlap and terminal-release guard verified. Remaining vendor-specific EGL behavior is documented as device validation, not an emulator claim. |
| 3. Feature and UX parity | **IN PROGRESS** | Added [GATE_3_FEATURE_INVENTORY.md](./GATE_3_FEATURE_INVENTORY.md). Source and Compose-test review confirms core flows; missing letter-glyph launch, search promise mismatch and accessibility/visual validation remain. |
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
- The original W-to-WhatsApp letter-glyph gesture is **not implemented**. Existing camera-look and two-finger drawer gestures are not substitutes.
- Both Easy Home and app drawer search currently match app display names/package names. Easy Home's “apps, rooms, desks” placeholder overpromises; desk jumps are derived from app matches and room names are not directly searched.
- Existing Compose/Robolectric tests cover major navigation, drawer, Easy Home, room customization, widgets and posters. They do not replace TalkBack, keyboard/focus or real-device visual validation.
- The reopened sandbox has no attached ADB device and no installed emulator binary. Do not claim a live UI walkthrough from it.

## Project-wide completion requirements

- Keep working only on `rewrite/atrium-lightweight-v2`. No merge, release, identity change or signing-key replacement without approval.
- Do not claim physical-device performance from emulator output or source inspection.
- At completion, perform **two separate final audits**:
  1. Results versus every gate and acceptance criterion in the finalisation plan.
  2. Feature-by-feature comparison of the finished launcher against the original Atrium concept: navigable 3D rooms/zones; spatial look/turn/move; gesture app launching; Monolith Atelier aesthetic with JARVIS/Iron Man influence; contextual/AR-like overlays and dynamic app sockets; native Kotlin/OpenGL ES implementation; and the DOOM principle of preserving capability through efficient engineering.
- Report what was delivered, changed, omitted, and what remains unverified. Do not declare completion from CI alone.
