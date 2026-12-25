# Atrium: competitive, security, accessibility and compatibility review

**Review date:** 2026-12-20  
**Reviewed branch:** `rewrite/atrium-lightweight-v2`  
**Purpose:** Capture reusable launcher patterns, platform obligations, threat boundaries and release acceptance checks.  
**Status:** Initial source/research review; not a formal penetration test or device accessibility certification.

## 1. Executive decisions

Atrium should borrow proven launcher workflows, not copy another launcher's visual identity or dependency graph.

1. Keep spatial rooms as an optional discovery and personalization layer. A conventional 2D app list/search, dock, folders and app shortcuts remain first-class.
2. Adopt Niagara's low-friction app access and alphabet/wave navigation as evidence that a letter-based app index is learnable. Atrium's Glyph should improve on this with configurable drawn gestures, not replace ordinary search.
3. Adopt Kvaesitso's search-first philosophy: one universal search surface should find apps and launcher-owned content (rooms, notes, cards, commands) locally.
4. Adopt Nova's configurable gesture actions, notification dots/badges (only with explicit notification access), and robust backup/restore expectations.
5. Adopt Lawnchair's use of AOSP Launcher3 as a reference for Android launcher semantics, package lifecycle, shortcuts and widget-host integration. Do not fork Launcher3 blindly: Atrium's renderer and scene model have different needs.
6. Adopt Smart Launcher's modular pages/categories, user-controlled arrangement, widget sizing and theme customization, but keep Atrium's spatial model coherent and avoid a maze of settings.
7. Treat app inventory, usage history, notifications, profile identities, custom photos and layout backups as user data. Minimize collection, explain optional access, keep data local by default, and provide export/reset/delete controls.
8. Never represent a launcher-side biometric prompt as app-level protection. A third-party launcher cannot prevent a protected app from being opened through another launcher, notification, deep link, recents or another route.
9. Accessibility is a product requirement, not a later polish pass. Every essential 3D action must have a discoverable 2D/semantic alternative.
10. Preserve Android and OEM system gestures/features rather than competing with them.

## 2. Competitive research

This review uses official product pages, public source repositories and Android documentation. Feature descriptions are not endorsements, security audits or proof of internal implementation quality.

| Launcher | Proven pattern worth studying | Atrium decision |
|---|---|---|
| Nova Launcher | Configurable gestures, folders/drawer groups, hide/show organization, notification badges, backup/restore | Build a gesture/action registry, app organization, optional badges and versioned backup/restore |
| Niagara Launcher | Minimal favorite list, wave alphabet app access, low-clutter home, pop-up folders/widgets and usage-breaker concepts | Borrow fast alphabetical access, contextual pop-ups and restrained hierarchy; Glyph must have conventional fallback |
| Kvaesitso | Search-first launcher; local search across apps and other useful content; built from its own interaction model | Build a universal local search across apps, room names, cards, notes and registered commands |
| Lawnchair | Launcher3 foundation, Pixel-like behavior, local search, customization and explicit pragmatic boundary between AOSP internals and modern UI | Use Launcher3/AOSP as a behavior/reference corpus and test oracle; keep our own architecture lean |
| Smart Launcher | Automatic app categories, modular pages, fluid grids, theme adaptation, widget composition and private-space features | Provide optional categories and flexible layouts; do not make automatic classification override user placement |

### Research implications

- **Search must be universal.** App-only search is insufficient once rooms, cards, notes, actions and widgets exist. Search results should be local-first, ranked predictably and keyboard/TalkBack navigable.
- **Gestures need discoverability and conflict handling.** A gesture registry should expose available gestures, conflict warnings, enable/disable controls, sensitivity and per-action assignment. Never require learning hidden gestures to access essentials.
- **Backups are a core launcher feature.** A launcher stores far more user arrangement than a typical app. Export/import should be versioned, validated, previewable and recoverable; never overwrite a user's current layout without confirmation.
- **Customization needs a safe default.** Offer starter layouts and easy reset, but preserve the user's own room arrangement and app placement across updates.
- **Widgets are not decoration.** They have their own host IDs, provider lifecycles, updates and resource costs. Treat widgets as potentially expensive third-party UI; pause or snapshot off-screen widgets and preserve provider interactions.
- **The home screen must remain legible.** Spatial exploration is additive. Search, folders, app drawer, recent/frequent apps and familiar app launch behavior are not optional.
- **Notification badges are permission-sensitive.** Do not request notification-listener access just to make the home screen look alive. If enabled, explain what data is read and retain only the minimum state needed.

### Sources

- Nova official feature list: https://www.novalauncher.com/ and https://novalauncher.com/faq/
- Niagara official features: https://niagaralauncher.com/ and https://niagaralauncher.com/niagara-pro-features/
- Kvaesitso public repository: https://github.com/MM2-0/Kvaesitso
- Lawnchair source repository: https://github.com/LawnchairLauncher/lawnchair and design patterns: https://github.com/LawnchairLauncher/docs/blob/main/developers/architecture/lawnchair-design-patterns.md
- Smart Launcher official features: https://www.smartlauncher.net/ and https://www.smartlauncher.net/features

## 3. Current source-level findings

This is a focused source review of the rewrite branch, not a complete code audit.

### 3.1 Biometric Safe was not a security boundary — fail-open behavior fixed; scope limitation remains

The source review found that the old `launchWithBiometricGate()` launched the target app directly if biometrics were unavailable or most authentication errors occurred. It also used "Vault Safe" and "unlock" wording despite protecting only one launcher route.

**Fix committed:** `19ddbcd5f0556afc3a4242a37f3f59adef45dd60` changes the action to biometric confirmation, removes direct-launch fallback, and fails closed when the platform cannot authenticate or the prompt reports an error. `190f3aa84e0e2fe98c0427daf42e096aca9779a5` extracts the availability decision into a pure policy; `1272338564867eb627ef1c5dfc016e3a97d81b47` adds regression tests. Visible station labels now state that confirmation applies only to that shortcut and is not an app lock.

**Remaining limitation:** even a successful biometric prompt only gates this Atrium shortcut. The same app can still be opened through search, another launcher, notifications, deep links, Recents or other system routes. Never market this as app lock, vault protection or secure app access. For actual private app storage, rely on supported Android Private Space / profile mechanisms where available, not a launcher overlay.

### 3.2 Visual lamp control changed Do Not Disturb — fixed

The source review found that `AppRouterAndStorage.cycleLampPreset()` changed Android's global interruption filter when notification-policy access was already granted. A visual lighting control must not silently change notification policy.

**Fix committed:** `42ab8448ac6f7a91e99d990cf19fb1f250455461` removes the NotificationManager side effect. Lamp cycling now persists only the Atrium lamp preset; a regression test covers the preset cycle and persistence. DND remains outside the lamp feature and must be a separate, clearly named user action with a visible current-state indicator and explicit confirmation if ever added.

### 3.3 Manifest and component exposure

Current `AndroidManifest.xml` has:
- exported `MainActivity`, required for HOME/LAUNCHER entry points;
- exported `AtriumNotificationListener`, protected by `BIND_NOTIFICATION_LISTENER_SERVICE`, which is the platform binding contract;
- no other declared exported app components in the inspected manifest;
- narrow `<queries>` declarations for launcher activities, camera, HTTPS VIEW and system settings; no `QUERY_ALL_PACKAGES` permission;
- `allowBackup="true"` with placeholder backup/data-extraction rule files;
- `USE_BIOMETRIC` permission.

The HOME activity and notification-listener service exports are expected for their platform roles, but they still require intent handling and permission-boundary tests. Any future receiver, provider, service or deep-link activity must declare export status deliberately. Do not add broad exported components for convenience.

### 3.4 App inventory is sensitive data

The launcher queries app activities through `LauncherApps`, including available profiles. Installed-app inventory and work/personal profile associations can reveal sensitive information. Current manifest uses targeted package-visibility queries, not `QUERY_ALL_PACKAGES`.

**Decision:** retain narrow visibility declarations and profile-aware stable app identities. Do not upload or log app lists, work profile membership, labels, usage counts or user app placements. Add package-visibility tests on Android 11+ and verify work-profile behavior without assuming every OEM exposes identical profile states.

### 3.5 Notification listener

The current listener publishes active package names to the launcher state; it does not need notification text for its current station-glow behavior.

**Decision:** preserve this minimal package-only design unless a user explicitly enables a feature that needs more. Do not persist notification content. Add clear onboarding explaining notification access, a one-tap disable path, and tests that no notification title/body/icon content is retained or logged.

### 3.6 Backup configuration requires an explicit data policy

Manifest enables backup and references rule files that still contain template comments/placeholders. Launcher data includes app assignments, usage counts, camera pose, room customization, wall cards, widget IDs and user-selected poster photos.

**Decision:** define an allowlist before release. Back up user-created layouts/cards/preferences and optionally user-selected media only if the user chooses; exclude transient caches, derived app inventories, notification state, diagnostic data and raw usage-history counters by default. Validate cloud backup and device-transfer behavior separately. Import must validate schema, file names, asset sizes, app identities and widget references before changing live state.

### 3.7 User-selected photo imports

Poster photo import uses Android's Photo Picker contract and decodes/downscales the selected URI into app-private storage. This is preferable to requesting broad media-library access.

**Decision:** keep the Photo Picker flow, bound decoded dimensions and file size, handle malformed/unsupported images, write atomically, clean up orphaned files and validate any persisted file reference before loading. Do not accept arbitrary filesystem paths from imported backup data.

### 3.8 Notification policy, biometric prompts, widgets and other platform privileges

No app should request special access just because it might be useful later. Every permission or settings grant must have:
- a user-visible feature that needs it;
- a short explanation at the moment the user invokes that feature;
- a graceful no-permission fallback;
- a way to revoke/disable it;
- a test proving the app does not access the feature after revocation.

Do not use AccessibilityService as a general-purpose automation or screen-scraping mechanism. Use it only if Atrium implements a genuine accessibility service for users with disabilities and complies with Android policy. Ordinary launcher gestures must be implemented inside Atrium's own window.

## 4. Security threat model and requirements

### Assets to protect

- app inventory, labels, launch frequency and personal/work profile distinction;
- user-created room layouts, notes, reminders and photos;
- notification-derived state;
- widget host IDs and provider interactions;
- backup archives and imported assets;
- app identity and launch intents;
- permission state and system settings;
- renderer/native resources and input state.

### Threat actors and failure modes

- malicious or compromised installed app sending crafted intents/broadcasts;
- malicious or malformed backup archive or image;
- buggy/compromised widget provider presenting misleading UI or sending unexpected actions;
- another app attempting to invoke exported components or read shared files;
- accidental data disclosure through logs, crash reports, backups or screenshots;
- stale package/activity references after uninstall/update/profile changes;
- user misunderstanding a cosmetic biometric gate as actual app security;
- UI gesture collision causing unintended actions or preventing system navigation.

### Required controls

1. **Least privilege:** no broad package, storage, contacts, calendar, microphone, location, notification or accessibility access by default. Request each only for an enabled feature.
2. **Component hardening:** explicitly set `android:exported` on every component. Keep internal activities/services/receivers/providers non-exported. Protect any necessary cross-app entry point with platform permissions, validated inputs and explicit intents.
3. **Intent safety:** validate action, component, package, URI scheme, MIME type, extras and caller assumptions. Do not trust arbitrary nested intents or serialized Java objects from external input. Use immutable PendingIntents unless mutability is specifically required.
4. **File safety:** keep private files in app-private storage; use FileProvider only when sharing is needed, with narrow paths and temporary URI grants. Reject traversal, absolute paths, symlinks and oversized assets during import.
5. **Backup/import safety:** version schemas, cap archive/asset size, validate all references and parse untrusted content defensively. Stage imports, preview changes, then atomically apply or roll back.
6. **Local data minimization:** keep app inventory, usage patterns, notification state and layout data local. No analytics by default. Redact package names, labels, notes, notification details and file paths from logs.
7. **Cryptographic boundaries:** Android app sandbox and device encryption protect app-private data at rest. If a future feature stores genuinely sensitive secrets, use Android Keystore-backed keys and authenticated encryption. Do not invent a home-grown vault or claim encryption merely because data is in SharedPreferences.
8. **Network:** core launcher must work offline. If network features are introduced, use HTTPS, explicit user controls, no cleartext traffic, and a documented data flow. No remote configuration that can silently change app launch behavior.
9. **Widget isolation:** use Android AppWidgetHost and system binding/consent flows. Treat RemoteViews/actions as external provider-controlled content. Cap active widgets, isolate failures and never let widget update work block input/rendering.
10. **No false security:** launcher-side biometric confirmation is not app locking. Do not market it as such.
11. **Permission revocation:** observe permission/access changes on resume and stop using data immediately when access is revoked.
12. **Safe defaults:** no notification listener, usage access, microphone, camera, contacts, location, DND policy access or accessibility service is required for first launch.

## 5. Accessibility requirements

A spatial interface creates risks for users who cannot perceive depth, color, motion, small labels or complex gestures. Atrium must not make its core functionality 3D-only.

### Required interaction parity

- Every app, room, card, widget and spatial control has a semantic 2D representation.
- Provide an accessible room/zone list and app list with stable ordering.
- Provide a text search and command route for every essential action.
- TalkBack can navigate controls in a logical order and announce names, roles, state and available actions.
- Switch Access and keyboard/D-pad navigation can reach and activate every essential control.
- Provide a visible alternative for every custom gesture; drawing Glyph is never the only app-search method.
- Drag, pinch, swipe, camera look and spatial selection have button/menu alternatives.
- Back, Home, notification shade, Quick Settings and edge navigation gestures remain available.
- Do not require precise 3D depth perception or motion-sickness-inducing camera movement.

### Visual and motor accessibility

- At least 48dp interactive targets for primary controls; larger where space allows.
- Scalable text in all 2D overlays/settings; don't bake essential text into tiny 3D textures.
- Support system font scale, display size and high-contrast settings where practical.
- Meet WCAG-inspired contrast targets for text and interactive states; test actual rendering over varied backgrounds.
- Never communicate status through color alone; use labels/icons/shapes.
- Reduced-motion mode disables camera easing, parallax, particles and nonessential transitions.
- Respect Android animator duration scale and system reduce-motion signals where available.
- Haptics and sound are optional and independently configurable.
- Avoid flashing effects and rapid luminance changes.
- Avoid gesture-only controls and hidden long-press-only actions.
- Allow one-handed use and configurable left/right-handed control placement.

### Accessibility testing

- Compose semantics/UI tests for accessible labels, roles, focus order and state.
- Android Accessibility Scanner / lint checks for touch targets and descriptions.
- Manual TalkBack pass on setup, home, search, app launch, room list, edit mode, widget interaction, settings and error recovery.
- Manual Switch Access / keyboard pass for essential flows.
- Test large font/display scaling, high contrast, color blindness simulation and reduced motion.
- Verify the renderer can be fully bypassed while the launcher remains usable.

## 6. Android/OEM compatibility requirements

- System back and predictive back must dismiss the topmost Atrium overlay before changing room or exiting.
- Do not broadly exclude screen edges from Android gesture navigation. Use edge gesture exclusion only for small, genuinely necessary controls.
- Avoid stealing the bottom Home/quick-switch gesture; Android does not allow apps to exclude those mandatory system gestures.
- Preserve Recents, split screen, PiP, app pinning/screen pinning, notification shade, Quick Settings and OEM app-info/uninstall flows wherever the OS exposes them.
- Do not replace the system notification shade or Settings.
- Use AppWidgetHost contracts, unique persistent host ID, per-widget IDs, binding consent and start/stop listening with lifecycle.
- Use launcher shortcuts APIs and user consent for pinning; never forge app shortcut intents.
- Handle app updates, uninstall/reinstall, disabled activities, profile pause/removal and duplicate package activities.
- Handle orientation, display size, cutouts, gesture insets, refresh rates, foldable/large-screen changes and external displays gracefully.
- Do not assume HiOS exposes every AOSP capability or that a third-party launcher can reproduce proprietary launcher-only actions. Verify each on the target device.

## 7. Product features to add to the parity checklist

- [ ] Universal local search across apps, rooms, cards, notes and commands.
- [ ] Configurable gesture/action registry with conflict detection and discoverability.
- [ ] Versioned export/import/restore with preview, validation, rollback and user-controlled backup.
- [ ] Favorites, folders/pop-ups, optional categories and predictable alphabetical browsing.
- [ ] Optional notification dots/badges with minimal data retention.
- [ ] App shortcuts and pinned shortcut support through platform APIs.
- [ ] Work-profile distinction and pause/availability states.
- [ ] One-tap reset camera, reset room layout and global 2D fallback.
- [ ] Reduced motion, high contrast, font scaling and one-handed controls.
- [ ] Permission center listing each optional grant, why Atrium uses it and how to revoke it.
- [ ] Clear app privacy/data controls: export, reset suggestions/history, delete imported photos, clear layout/cache.
- [ ] Crash-safe layout migrations and recovery from corrupt preferences.
- [ ] Offline operation for core launcher features.

## 8. Release security and quality gates

- [ ] Manifest/component export audit on every release.
- [ ] No unneeded permissions or broad package visibility.
- [ ] No cleartext traffic; no network dependency for core launcher.
- [ ] Static analysis and dependency vulnerability/license review.
- [ ] Test crafted/invalid intents and malformed backup imports.
- [ ] Verify imported paths cannot escape app-private asset directories.
- [ ] Verify notification content, app inventory and user notes never appear in logs.
- [ ] Verify backup allowlist and device-transfer behavior.
- [ ] Verify no unexpected DND, brightness, permission or system-setting changes.
- [ ] Verify biometric prompt never implies protection it cannot provide.
- [ ] Verify permission revocation and no-permission fallbacks.
- [ ] Verify no crash/data loss when widget providers fail or disappear.
- [ ] Verify TalkBack, Switch Access, large text, high contrast and reduced motion.
- [ ] Verify Android gesture navigation and OEM multitasking on physical hardware.
- [ ] Run automated tests, lint, dependency scan and release-like build in CI.
- [ ] Complete physical-device smoke and thermal tests before declaring release-ready.

## 9. Implementation order

1. Fix misleading or unsafe existing behavior (DND side effect; biometric gate wording/semantics).
2. Add manifest/permission/component and backup-policy tests.
3. Establish accessible 2D shell and semantic interaction contract before adding more spatial controls.
4. Build universal local search and configurable gesture registry.
5. Implement versioned export/import and user-data controls.
6. Integrate widget and notification access with explicit permission lifecycle.
7. Add optional context features only after privacy and performance budgets pass.

## 10. References

- Android security best practices: https://developer.android.com/privacy-and-security/security-best-practices
- Android core app quality guidelines (component export, intents, PendingIntent, network): https://developer.android.com/docs/quality-guidelines/core-app-quality
- Android package visibility: https://developer.android.com/training/package-visibility and https://developer.android.com/training/package-visibility/declaring
- Android accessibility: https://developer.android.com/guide/topics/ui/accessibility/apps and https://developer.android.com/guide/topics/ui/accessibility/principles
- Android gesture navigation: https://developer.android.com/develop/ui/views/touch-and-input/gestures/gesturenav
- Android AppWidgetHost obligations: https://developer.android.com/develop/ui/views/appwidgets/host
- Android shortcuts: https://developer.android.com/develop/ui/compose/system/shortcuts
- Android Auto Backup: https://developer.android.com/identity/data/autobackup
- Android notification listener: https://developer.android.com/reference/android/service/notification/NotificationListenerService
