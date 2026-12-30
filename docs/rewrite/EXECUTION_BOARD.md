# Atrium execution board

**Working branch:** `rewrite/atrium-lightweight-v2`  
**Plan:** [FINALISATION_PLAN.md](./FINALISATION_PLAN.md)  
**Last updated:** 2026-12-30  
**Current code commit:** `c350f2b49f07ab6a301daf8b0532297b790d06e1`

This board tracks evidence against the committed finalisation plan. A green CI run is not a substitute for physical-device validation or the final comparison against the original Atrium concept.

## Gate status

| Gate | Status | Evidence / remaining work |
|---|---|---|
| 1. Build integrity and lifecycle patch | **DONE** | CI #282 retry passed on `a1ad7e9`; unit tests, APK builds and Android 15 lifecycle instrumentation passed. |
| 2. Renderer correctness and resource ownership | **IN PROGRESS** | CI #291 retry 2 passed: 102 unit tests and 5 Android 15 instrumentation tests. Renderer release handoff and stale-surface callback tests passed. Source audit still needs to close queue-bounding and detach/reattach stress questions. |
| 3. Feature and UX parity | **QUEUED** | Build an observable feature inventory and verify the actual launcher flows, accessibility and 2D fallback. Apply the bespoke UI architect workflow where UI work is needed. |
| 4. Reliability, privacy and recovery | **QUEUED** | Complete security, privacy, process-death, permission-revocation, malformed-state and low-memory audits. |
| 5. Performance evidence | **BLOCKED-DEVICE for physical measurements** | Source audit can proceed. Actual frame pacing, memory, battery and thermal results require the target phone or equivalent physical hardware. |
| 6. Release candidate and approval | **QUEUED** | Requires software gates, device evidence or explicit acceptance of limitations, reproducible signing and user approval. |

## Latest CI evidence

### CI #291 — renderer cleanup verification

- Run: https://github.com/john1183-prog/3d-Launcher/actions/runs/52595041522
- Commit: `c350f2b49f07ab6a301daf8b0532297b790d06e1`
- Attempt 1 was incomplete because the Android emulator disappeared during instrumentation. It is classified as emulator instability, not a source regression or pass.
- Attempt 2 completed successfully.
- Unit report: **102 tests, 0 failures, 0 skipped**. This includes `GLAtelierRendererReleaseTest` (1/1) and `SurfaceTextureCallbackIdentityTest` (2/2).
- Android 15 instrumentation report: **5 tests, 0 failures, 0 errors, 0 skipped**. The passing tests include permanent renderer stop, stop/start and Activity recreation, HOME intent registration, and stale SurfaceTexture callbacks.
- Launcher APK and instrumentation APK builds passed.
- The renderer release test confirms that renderer-owned references are retained until the terminal render-thread handoff, then cleared. It does not prove every driver-specific teardown race.

### Earlier renderer cleanup CI attempts

- CI #289: 101 passed, 1 failed because a new test called Android JSON APIs under the plain JVM runner. Test fixture defect.
- CI #290: 101 passed, 1 failed because constructing the renderer requires Android Paint framework shadows. Test runner configuration defect.
- The fixture was moved to the existing Robolectric runner. No production change was required for that correction.
- CI #291 attempt 1: unit tests and APK builds passed, but instrumentation was interrupted by emulator loss. Retry 2 passed as detailed above.

### Prior lifecycle evidence

- CI #285 passed on `a77c1980a4417039095bab1d9b361ff70b4f8c29`: 101 unit tests and 4 Android 15 instrumentation tests, all passing.
- CI #288 passed on `7ce7e7e8b542e0bae119f350d5292cc898fc52bd`: stale callback instrumentation was corrected to avoid an R8 synthetic default-argument constructor mismatch; 5 instrumentation tests passed.
- CI #282 retry passed on `a1ad7e9fbae7216eb6b00e3c5d40d7806ed32879`, closing Gate 1.

## Gate 2 source-review notes

### Confirmed in the reviewed source

- EGL display, context and surface handles are owned and torn down by the GL render thread.
- Surface size/destroy callbacks compare exact SurfaceTexture identity, so an old callback cannot resize or clear a replacement surface.
- Deferred SurfaceTexture release occurs after EGL teardown and is checked against the exact texture still owned by the render thread.
- Permanent stop callbacks run after EGL teardown. Renderer cleanup is idempotent and clears renderer-held world, mesh, upload, payload and Activity-capturing callback references.
- CPU world and dynamic-socket mesh preparation use single-worker executors with one queued slot and latest-generation checks.
- Dynamic socket texture replacement stages new IDs, keeps the old visible set until complete, and aborts staged IDs on upload failure.
- Reusable audio VU bitmap/Canvas references are cleared after context destruction; this cleanup performs no GLES calls after the context is gone.
- EGL retry, surface-destroy wait, pause acknowledgement and detach join are bounded.

### Remaining Gate 2 checks

1. `glActions` is a `ConcurrentLinkedQueue` drained at up to 8 actions per frame with a 1 ms soft budget. The per-frame drain is bounded, but the queue itself has no capacity limit. Review producer semantics and implement a safe bounded/coalescing policy if necessary; do not silently discard meaningful user actions.
2. Add or justify deterministic coverage for detach/reattach while the old GL thread is unwinding, especially during EGL retry and replacement-surface handoff.
3. Review the remaining lifecycle setters for callback races. In particular, `setAudioPlaying` currently checks release state and invokes the wake callback without using `lifecycleLock`; determine whether a callback can race terminal cleanup.
4. Document vendor-specific EGL/context-loss stress as physical-device acceptance where emulator tests cannot model it.

Do not close Gate 2 until these are resolved or explicitly scoped as device-only limitations with evidence.

## Project-wide completion requirements

- Keep working only on `rewrite/atrium-lightweight-v2`. No merge, release, identity change or signing-key replacement without approval.
- Do not claim physical-device performance from emulator output or source inspection.
- At completion, perform **two separate final audits**:
  1. Results versus every gate and acceptance criterion in the finalisation plan.
  2. Feature-by-feature comparison of the finished launcher against the original Atrium concept: navigable 3D rooms/zones; spatial look/turn/move; gesture app launching; Monolith Atelier aesthetic with JARVIS/Iron Man influence; contextual/AR-like overlays and dynamic app sockets; native Kotlin/OpenGL ES implementation; and the DOOM principle of preserving capability through efficient engineering.
- Report what was delivered, changed, omitted, and what remains unverified. Do not declare completion from CI alone.
