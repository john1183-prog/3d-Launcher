# Atrium v2: measurable performance requirements

These are initial engineering budgets, not claims about the current build. Validate on the actual target phone and revise only with measured evidence and product-owner approval.

## 1. Target device matrix

Atrium is for a diverse Android audience, not one handset. The Tecno Spark 30C is the initial low-end reference, not the sole optimization target.

Validate at least four classes as hardware is available:
- **Low-end / low-memory:** constrained CPU/GPU, memory and thermal headroom; initial reference is Tecno Spark 30C-class hardware.
- **Older / alternate-vendor low-end:** a second device with a different GPU/vendor or older Android build to expose compatibility gaps.
- **Mainstream mid-range:** representative everyday Android hardware.
- **High-performance:** stronger CPU/GPU and higher refresh-rate display to validate that optional visual headroom is used sensibly.

Record exact model, Android build/API, GPU/driver, RAM class, display resolution/refresh rate, quality preset and commit SHA for every result. Do not infer performance from brand or chipset names alone.

## 2. Release gates

| Metric | Target | Hard failure |
|---|---:|---:|
| Cold TTID (first useful shell frame) | p50 <= 500 ms | p95 > 900 ms |
| Time to usable home (critical controls interactive) | p50 <= 900 ms | p95 > 1.5 s |
| Warm return to home | p95 <= 250 ms | > 500 ms |
| Static idle frame behavior | on-demand or <= 5 fps when no animation | continuous 60 fps with no user-visible need |
| Active navigation frame pacing | p95 <= 33.3 ms (30 fps floor) | sustained < 30 fps |
| Preferred frame pacing | p95 <= 16.7 ms on supported quality tier | repeated severe jank |
| Total app PSS after stable home | target <= 120 MB | > 160 MB without explicit approval |
| Incremental renderer native memory | measured; target <= 35 MB | > 50 MB without approval |
| Download APK (universal debug excluded) | target <= 25 MB | > 35 MB without approval |
| Launcher idle battery | no continuous polling; GPU idle when static | measurable sustained drain attributable to idle loop |
| First interactive frame | <= 1.2 s cold | > 2 s |
| Crash-free scripted session | 100% across test run | any reproducible crash/data loss |

These targets are deliberately framed as budgets to validate. Android PSS varies by OS, vendor, process state and measurement tool; it is not a universal LMK threshold. Do not use a simplistic fixed "Android kills apps above X MB" rule.

## 3. Frame-time and scene budgets

- Primary performance target is stable frame pacing, not a peak FPS screenshot.
- Measure p50/p90/p95/p99 frame times in idle, movement, room transition, drawer, card editing and widget scenarios.
- Default scene target: <= 150 visible draw submissions, <= 20 material/texture state changes, <= 500 visible low-poly props. These are provisional caps; batch and profile actual workloads.
- Default animation count is small and bounded. Decorative animations pause when off-screen or reduced-motion is enabled.
- Use frustum/portal culling and room chunk loading. Never instantiate all room meshes and all app icons into the active render set.
- Texture memory budget: target <= 24 MB for active scene textures on the default tier; cap dynamic atlas and image thumbnails. Decode images to display size.
- Avoid per-frame object creation, bitmap allocation, shader compilation and synchronous disk I/O.

## 4. Benchmark protocol

1. Build a release-like APK with R8/minification configuration representative of release.
2. Fix screen brightness, refresh rate, battery state and thermal starting condition as far as practical.
3. Run at least 5 repetitions; report median, p90/p95 and worst observed result.
4. Record device model, Android build, GPU/driver, display resolution/refresh rate, build variant and commit SHA.
5. Use Android Macrobenchmark/StartupTimingMetric where supported, Perfetto frame timeline/system traces, `dumpsys meminfo`, Android Studio profiler and battery/thermal observations.
6. Separate cold process start, warm process resume and return from an external app.
7. Test after 10-15 minutes to expose thermal throttling; do not benchmark only a cool device.
8. Keep raw traces and a short summary in `docs/performance/results/<device>/<commit>/`.

## 5. Idle and lifecycle requirements

- When home is static, prefer render-on-demand. If the renderer requires a continuous loop, cap it aggressively and document why.
- No periodic work solely to animate decorative elements.
- Pause GL rendering when the launcher is not visible; resume without reconstructing domain state.
- Stop audio-reactive animation when no supported playback activity is present.
- Coalesce battery/network/time updates; do not poll at high frequency.
- No foreground service for home-screen decoration.
- Verify CPU/GPU behavior while static for 30 minutes and during app launch/return.

## 6. Quality tiers

- **Eco:** minimal geometry, no particles, static lighting, low animation, render-on-demand.
- **Balanced (default):** modest movement and ambient effects, bounded dynamic lights, 30-60 fps based on device capability.
- **Expressive:** optional extra effects and higher frame rate on capable hardware; never changes core interaction behavior.

Quality selection should use measured capability and thermal state with a manual override. It must not change app placements or hide features.

## 7. Performance acceptance checklist

- [ ] Cold and warm startup budgets pass.
- [ ] Camera, search and dock are interactive before world decoration finishes loading.
- [ ] No long main-thread disk/asset work.
- [ ] No recurring allocation/GC spikes during idle navigation.
- [ ] Static idle does not continuously render without a reason.
- [ ] Room streaming and texture caches have hard bounds.
- [ ] Card editor remains responsive with the maximum supported card count.
- [ ] App list refresh does not freeze the UI or renderer.
- [ ] Returning from an app preserves pose and layout.
- [ ] Thermal session does not collapse below the 30 fps active floor.
- [ ] PSS, APK size and battery results are recorded on target hardware.


## 7. Device-adaptive quality policy

The default setting is **Auto**. A startup capability profile may use Android API/graphics support, GPU limits, memory class/low-RAM signals, display capability and renderer health to choose an initial Eco, Balanced or Expressive preset. Sustained frame-time and thermal observations may lower optional visual cost at runtime. Use hysteresis and gradual recovery so the quality level does not oscillate.

The profile is a hint, not a guarantee. Unknown devices start in Balanced with conservative bounded budgets. Manual Eco/Balanced/Expressive settings persist and are respected, except temporary protective reductions under critical thermal or memory pressure.

Adaptive controls may reduce render scale, texture detail/cache budget, decorative geometry, particles and optional animation cadence. They must never remove apps, cards, widgets, rooms, user placements, essential controls, accessibility or navigation paths. 2D search and app launching remain independent of the 3D renderer.

Do not ship separate low/mid/high app forks or bundle multiple production renderers without a measured reason. See [ADR-002](ADR-DEVICE-ADAPTATION.md).


## 8. Startup Macrobenchmark harness

The `:macrobenchmark` module contains cold- and warm-start tests using AndroidX Macrobenchmark, `StartupTimingMetric` and `MemoryUsageMetric`. The app's benchmark variant is non-debuggable and profileable, and the first usable 2D shell reports fully drawn after its first completed view draw. This makes TTFD describe the interactive fallback shell, not the later optional 3D scene.

Build validation compiles the benchmark target and instrumentation APK. Run measurements on a physical API 28+ device, preferably API 34+, with:

```bash
./gradlew :macrobenchmark:connectedCheck
```

Do not treat hosted-emulator measurements as target-device performance. Keep the five-iteration cold/warm results, device metadata and Perfetto traces together. The existing emulator smoke script remains a CI regression signal, not a substitute for the physical-device benchmark.
