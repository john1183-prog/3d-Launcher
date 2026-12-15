# Baseline audit: Atrium v1

**Audit date:** 2026-12-15  
**Audited ref:** `rewrite/atrium-lightweight-v2` at baseline `1151f8922de11ccbec4e9ed28d946744e6b6935f` plus rewrite documentation commit.  
**Scope:** repository structure, Android configuration, core source ownership, rendering loop, app discovery/routing, persistence, tests and CI configuration.  
**Important:** this is a source audit. No physical-device profiling has been performed in this environment. APK size, startup time, PSS, GPU cost, battery drain and thermal behavior remain unmeasured.

## Executive summary

The existing product contains a valuable amount of functionality and several thoughtful performance measures. It also has a high integration cost: rendering, platform callbacks, app catalog, world configuration, persistence, widget hosting and Compose UI are tightly coordinated through a very large Activity and several large source files.

The most important rewrite opportunity is not simply replacing OpenGL. It is separating concerns, removing avoidable startup work and allocations, and giving the renderer a small, stable scene model.

## Verified repository facts

- One Android application Gradle module (`:app`); no existing renderer abstraction or benchmark module.
- 19 Kotlin source files under the main source tree, approximately 559 KB of source text.
- Main source file sizes:
  - `MainActivity.kt`: 1,512 lines / 57.8 KB.
  - `AtelierWorldConfig.kt`: 1,931 lines / 77.3 KB.
  - `GLAtelierRenderer.kt`: 1,230 lines / 44.8 KB.
  - `DynamicTextureAtlas.kt`: 1,324 lines / 49.9 KB.
  - `NavigationHudComponents.kt`: 1,559 lines / 55.1 KB.
  - `AtriumHudAndDrawer.kt`: 1,414 lines / 52.2 KB.
  - `MainActivity.kt` also owns Android receivers, launcher callbacks, audio/thermal callbacks, widget activity results, app launch handling, world updates and UI event wiring.
- Existing rendering is a custom GLES renderer hosted by a custom `TextureView` / EGL14 render thread, not a plain `GLSurfaceView`. The custom view owns EGL context/surface creation, render-thread synchronization, pause/resume and frame pacing.
- `GLAtelierRenderer.onDrawFrame` drains queued GL actions, updates smoothed playback-active state, processes at most one pending dynamic texture batch per frame, and renders the world.
- Dynamic texture generation uses Android `Bitmap` / `Canvas` and uploads through `GLUtils.texImage2D`. Despite its class name, the current `DynamicTextureAtlas` primarily manages many individual texture IDs in maps; it is not one consolidated atlas for all content.
- `AtelierWorldConfig.parse()` parses an embedded JSON world description, then builds architecture boxes, stations, socket rails, colliders and other world collections. `MainActivity.onCreate()` calls it synchronously.
- App discovery uses `LauncherApps` across `UserManager.userProfiles` and a PackageManager fallback. It materializes 96x96 ARGB icons for discovered apps and retains bitmap/image representations in each `LaunchableApp`.
- App placement supports explicit bindings, profile preferences, keyword matching and category fallback. `resolveAppForStation` rebuilds app lookup maps on each call. Category routing depends partly on `ApplicationInfo.category`.
- Room preferences, camera pose, app bindings, launch counts, widget definitions and posters use SharedPreferences/JSON stores. Poster photos are copied and downscaled to a maximum dimension of 512 px.
- Existing features include spatial zones, app stations, personal/work-profile distinction, quick/frequent apps, app arrival tracking, wall posters, custom widgets, room palettes, sky moods, saved camera vistas, movement/teleport, audio-active lighting, thermal/power-save signals and notification-listener integration.
- Manifest declares GLES 3.0 as required. The custom EGL host also attempts an ES 2 context fallback, but the renderer uses GLES30 APIs and the manifest excludes devices without GLES 3.0. This is not a functioning 2D fallback.
- `app/build.gradle.kts` sets minSdk 24, targetSdk 36, release minification off, and includes Compose Material Icons Extended. Google Services and Secrets Gradle plugins are applied even though Firebase runtime dependencies are commented out.
- Gradle JVM heap and worker settings are build-host configuration, not runtime application memory.
- Existing tests include world/navigation tests, router/widget/UI tests and a small unit test suite. The current workflow only assembles a debug APK; it does not run unit tests.
- Existing workflow push filter only includes `main` and `master`, so pushes to the rewrite branch do not trigger it. There is no pull-request trigger in the current workflow.

## Findings and implications

### P0: establish branch CI and execute tests
The rewrite branch currently has no automatic build/test feedback. CI must run for rewrite branch pushes and pull requests. Unit tests should run before APK assembly, and reports should be retained. This audit adds that coverage to the workflow.

### P1: decouple the Android shell from product behavior
The Activity currently coordinates app discovery, user preferences, widget host lifecycle, package events, audio/thermal telemetry, camera pose persistence, UI state, renderer updates and navigation actions. The rewrite should reduce Activity to lifecycle and dependency wiring. Domain services must be testable without Activity or GLES.

### P1: remove expensive work from first-frame path
World JSON parsing and world construction occur in `onCreate`. The home shell should become interactive before optional scene data, icons and decoration are ready. A static, validated world definition should be prepared off the main thread or compiled into immutable data; the decision should be measured. Camera, search and dock must not wait for full scene loading.

### P1: redesign icon/catalog memory
The current catalog retains raw bitmaps and Compose ImageBitmap representations for every discovered app. Use metadata-first discovery, a bounded icon cache, display-size decoding and lazy icon requests for visible drawer/station items. Do not repeatedly decode all icons on every resume. Keep personal/work identity explicit and stable.

### P1: make routing deterministic and indexed
Build an immutable app catalog index once per refresh (by AppKey, package/activity, profile, normalized label and category). Resolve placements without rebuilding maps on each station query. User assignments outrank defaults. New or unmatched apps go to an arrival/inbox tray. Never silently move user content. Use category only as a weak hint.

### P1: separate scene data from rendering and content generation
World geometry, collision shapes, app placement and decorative objects currently live in large Kotlin configuration/build functions. Define stable IDs and a renderer-independent scene model. Separate render mesh, collision shape and UI interaction metadata. Stream/cull room chunks rather than keeping every decorative item in the active render set.

### P1: bound texture and bitmap work
Canvas bitmap creation and GL uploads are currently coordinated in the render loop. Move CPU rasterization/decoding off the GL thread, upload only changed visible assets, use bounded caches and avoid full texture reallocation when dimensions are unchanged. Prototype a real atlas versus individual textures; measure upload hitches and GPU memory. Do not assume an atlas is always faster for every texture type.

### P1: prove render host and backend choices
The existing custom TextureView/EGL thread exists partly to avoid reported SurfaceView synchronization issues on newer Android versions. It also creates a large correctness burden around EGL lifecycle, context loss, locking and pacing. Prototype:
1. GLES 3.0 on GLSurfaceView/SurfaceView.
2. GLES 3.0 on TextureView with the existing/custom EGL approach.
3. Filament on the best-supported host selected from the same device tests.
Compare equivalent scene and overlays. Do not choose Vulkan unless a measured bottleneck justifies its complexity.

### P2: fix idle pacing semantics in v2
When the current renderer reports no animation, normal mode still wakes and renders every 350 ms. That is about 2.9 frames/second while otherwise static. This may be acceptable for some subtle environmental effects but is not render-on-demand. V2 should sleep until a real state change when no animation is visible, and use explicit bounded animation windows for clock, weather and audio effects.

### P1: remove misleading security and system-control coupling
The Library Lamp action currently calls `cycleLampPreset()`, which also changes the device's Do Not Disturb interruption filter when notification-policy access is granted. Visual ambience must never silently alter notification policy. Separate those controls and request DND access only for an explicitly named DND feature.

The Biometric Safe path is not a reliable security boundary: the biometric helper falls back to direct app launch when biometrics are unavailable, and non-cancellation authentication errors also trigger direct launch. Do not market this as app locking or vault protection. Either remove the security implication or implement a clearly consented, robust local gate with secure failure behavior and tests. Atrium cannot secure third-party apps against launching them elsewhere.

### P2: preserve honest audio semantics
The current playback callback and `isMusicActive` provide playback activity, not a waveform or spectrum. The existing visual response is a music-active pulse. Preserve that accurately. True playback capture requires a separate permission/consent and source-policy investigation and should not be a default feature.

### P2: distinguish build-time and runtime optimization
The Gradle `-Xmx4g`, parallel workers and compiler settings affect builds only. Release minification is disabled, so unused bytecode may remain in release artifacts. Material Icons Extended, Gradle plugins and font assets should be measured in release output before removal. Remove unused dependencies/plugins after source/config usage audit; do not mistake a build-only plugin for runtime memory.

### P2: keep app identity stable
Current applicationId is `com.aistudio.atrium.vkmqrx`. Preserve it for the rewrite unless a package migration is explicitly planned, otherwise users may be unable to install the new build as an update over an existing Atrium install.

## Risks to test explicitly

- TextureView/EGL context loss and surface recreation while app is backgrounded or an external app is launched.
- Compose overlay + TextureView composition cost and touch/input ordering.
- ES2 context fallback inconsistency with GLES30 calls and manifest feature requirement.
- Main-thread state updates triggered by gaze/pose callbacks and Compose recomposition frequency.
- Shared mutable Bitmap ownership between Activity, renderer queues and texture uploads.
- App package/profile changes during app catalog refresh.
- AppWidgetHost lifecycle, widget snapshot cost, provider updates and bitmap memory.
- Wall poster/card layout migration and photo file cleanup.
- Navigation corner snagging, ramps, stair transitions and large-delta movement.
- Notification listener and battery/thermal callbacks being registered only while appropriate.
- Accessibility and 2D operation if GLES is unavailable or context creation fails.

## Baseline measurements still required

No physical device is attached to this audit. Before comparing renderers, collect:
- release APK size and installed size;
- cold TTID, first interactive frame and warm return-to-home;
- total PSS, native PSS, Java heap and GPU texture estimate;
- frame-time percentiles for idle, navigation, drawer, widgets and edit mode;
- static idle CPU/GPU wakeups and battery delta;
- 10-15 minute thermal session;
- catalog refresh duration and memory with realistic installed app count.

Use Macrobenchmark/Perfetto where possible and report device model, Android build, GPU/driver, resolution, refresh rate and build SHA with every result.


## Authoritative references used for this audit

- Android [GLSurfaceView API](https://developer.android.com/reference/android/opengl/GLSurfaceView): `RENDERMODE_WHEN_DIRTY` and `requestRender()` allow rendering only when requested and can improve battery/system performance.
- Android [TextureView API](https://developer.android.com/reference/android/view/TextureView): TextureView integrates with the normal view hierarchy, but may be slower than SurfaceView because its content is copied into the view.
- Android [Macrobenchmark overview](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview): startup, frame timing and trace metrics; supports CI workflows.
- Android [LauncherApps API](https://developer.android.com/reference/android/content/pm/LauncherApps): launcher-oriented discovery of launchable activities across associated visible managed profiles.
- Android [Package visibility guidance](https://developer.android.com/training/package-visibility/declaring): request the smallest package visibility surface necessary.
- Android [AppWidgetHost API](https://developer.android.com/reference/android/appwidget/AppWidgetHost): start and stop widget listening with visible Activity lifecycle.
- Android [audio playback capture guide](https://developer.android.com/media/platform/av-capture): actual playback capture requires RECORD_AUDIO, a user-approved MediaProjection token, same user profile and source-app capture policy.
- Android [bitmap memory guidance](https://developer.android.com/topic/performance/memory/bitmaps): oversized/duplicate bitmaps can cause jank and memory pressure; measure bitmap/native/graphics memory separately.
- Google [Filament releases](https://github.com/google/filament/releases): v1.81.2 was published 2026-12-09; the listed Android AAR is about 5.07 MB as a release artifact. This is not the measured incremental size of an Atrium APK.
