package com.example

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.BatteryManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.Looper
import android.os.StatFs
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Collapses package/profile refresh bursts into one follow-up pass without losing
 * an event that arrives while a catalog scan is running.
 */
internal class CatalogRefreshGate {
  private val requested = AtomicBoolean(false)

  fun request() {
    requested.set(true)
  }

  fun consume(): Boolean = requested.getAndSet(false)

  fun hasPending(): Boolean = requested.get()
}

enum class AppCategoryBucket {
  GAME,
  AUDIO,
  VIDEO,
  IMAGE,
  SOCIAL,
  NEWS,
  MAPS,
  PRODUCTIVITY,
  OTHER,
}

data class LaunchableApp(
  val key: String,
  val packageName: String,
  val activityName: String,
  val label: String,
  val category: AppCategoryBucket,
  val isWorkProfile: Boolean,
  val userHandle: UserHandle?,
  val icon: ImageBitmap?,
  val rawIconBitmap: Bitmap?,
) {
  val displayName: String get() = if (isWorkProfile) "$label (Work)" else label
}

enum class LampPreset(val label: String, val ambientBoost: Float, val windowBrightness: Float) {
  BALANCED("Balanced", 1.0f, -1f),
  DAYLIGHT("Bright Atelier", 1.22f, 0.92f),
  NIGHT_DIM("Amber Night", 0.72f, 0.25f),
}

enum class TravelMode(val label: String) {
  GLIDE("Glide"),
  WARP("Warp"),
}

enum class HomeViewMode(val label: String) {
  SPATIAL_3D("3D"),
  EASY_HOME("EASY"),
}

data class SavedCameraPose(
  val x: Float,
  val z: Float,
  val yawDeg: Float,
  val pitchDeg: Float,
)

internal fun createPhoneDialIntent(): Intent =
  Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }

internal fun biometricConfirmationCanProceed(
  apiLevel: Int,
  biometricAvailable: Boolean,
): Boolean = apiLevel >= Build.VERSION_CODES.Q && biometricAvailable

class AppRouterAndStorage(
  private val context: Context,
  prefs: SharedPreferences? = null,
  usagePrefs: SharedPreferences? = null,
) {
  private val migrateLegacyUsageOnInit = prefs == null && usagePrefs == null
  private val prefs: SharedPreferences =
    prefs ?: context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val usagePrefs: SharedPreferences =
    usagePrefs ?: if (migrateLegacyUsageOnInit) {
      context.getSharedPreferences(USAGE_PREFS_NAME, Context.MODE_PRIVATE)
    } else {
      this.prefs
    }

  init {
    if (migrateLegacyUsageOnInit) migrateLegacyUsagePreferences()
  }

  private fun migrateLegacyUsagePreferences() {
    val legacyCounts = prefs.all[KEY_COUNTS]
    val legacyArrivals = prefs.all[KEY_ARRIVALS]
    // Unexpected legacy types are preserved rather than silently discarded.
    if ((legacyCounts != null && legacyCounts !is String) ||
      (legacyArrivals != null && legacyArrivals !is String)
    ) return
    if (legacyCounts == null && legacyArrivals == null) return

    val editor = usagePrefs.edit()
    if (!usagePrefs.contains(KEY_COUNTS) && legacyCounts is String) {
      editor.putString(KEY_COUNTS, legacyCounts)
    }
    if (!usagePrefs.contains(KEY_ARRIVALS) && legacyArrivals is String) {
      editor.putString(KEY_ARRIVALS, legacyArrivals)
    }
    // Remove legacy values only after the destination write is durable.
    if (editor.commit()) {
      prefs.edit().remove(KEY_COUNTS).remove(KEY_ARRIVALS).commit()
    }
  }

  private data class AppCatalogIndex(
    val source: List<LaunchableApp>,
    val byKey: Map<String, LaunchableApp>,
    val byPackage: Map<String, LaunchableApp>,
    val frequentByLimit: MutableMap<Int, Pair<Long, List<LaunchableApp>>> = mutableMapOf(),
  )

  private data class AppIconSource(
    val component: ComponentName,
    val isWorkProfile: Boolean,
    // Reuse the descriptor returned by the catalog scan instead of issuing a
    // second LauncherApps query for every icon that becomes visible.
    val launcherActivityInfo: LauncherActivityInfo? = null,
  )

  private val iconLock = Any()
  private val iconLoadLocks = HashMap<String, Any>()
  @Volatile private var iconSources: Map<String, AppIconSource> = emptyMap()
  @Volatile private var iconSourceRevision = 0L
  private val iconCache by lazy {
    val memoryClassMb = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.memoryClass ?: 128
    val maxBytes = (memoryClassMb * 1024 * 1024 / 64).coerceIn(1024 * 1024, 4 * 1024 * 1024)
    object : LruCache<String, Bitmap>(maxBytes) {
      override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
  }

  @Volatile private var cachedAppIndex: AppCatalogIndex? = null
  private var rankingRevision = 0L

  private fun appIndexFor(apps: List<LaunchableApp>): AppCatalogIndex {
    cachedAppIndex?.takeIf { it.source === apps }?.let { return it }
    return synchronized(this) {
      cachedAppIndex?.takeIf { it.source === apps } ?: AppCatalogIndex(
        source = apps,
        byKey = apps.associateBy { it.key },
        byPackage = apps.associateBy { it.packageName },
      ).also { cachedAppIndex = it }
    }
  }

  private var stationBindings: MutableMap<String, String> = loadBindings()
  private var pinnedKeys: MutableList<String> = loadPinned()
  private var launchCounts: MutableMap<String, Int> = loadLaunchCounts()
  private var arrivalPackages: MutableList<String> = loadArrivals()

  fun getLampPreset(): LampPreset {
    val ordinal = prefs.getInt(KEY_LAMP_PRESET, 0).coerceIn(0, LampPreset.entries.lastIndex)
    return LampPreset.entries[ordinal]
  }

  fun cycleLampPreset(): LampPreset {
    val next = (getLampPreset().ordinal + 1) % LampPreset.entries.size
    prefs.edit().putInt(KEY_LAMP_PRESET, next).apply()
    // A visual lamp preset must never mutate Android's global Do Not Disturb policy.
    // Notification policy is a separate system-level control requiring explicit user intent.
    return LampPreset.entries[next]
  }

  fun getTravelMode(): TravelMode {
    val name = prefs.getString(KEY_TRAVEL_MODE, TravelMode.GLIDE.name)
    return runCatching { TravelMode.valueOf(name ?: TravelMode.GLIDE.name) }.getOrDefault(TravelMode.GLIDE)
  }

  fun setTravelMode(mode: TravelMode) {
    prefs.edit().putString(KEY_TRAVEL_MODE, mode.name).apply()
  }

  fun isWalkStickVisible(): Boolean = prefs.getBoolean(KEY_WALK_STICK_VISIBLE, false)

  fun setWalkStickVisible(visible: Boolean) {
    prefs.edit().putBoolean(KEY_WALK_STICK_VISIBLE, visible).apply()
  }

  fun getEyeHeight(): Float {
    return prefs.getFloat(KEY_EYE_HEIGHT, DEFAULT_EYE_HEIGHT).coerceIn(MIN_EYE_HEIGHT, MAX_EYE_HEIGHT)
  }

  fun setEyeHeight(height: Float) {
    prefs.edit().putFloat(KEY_EYE_HEIGHT, height.coerceIn(MIN_EYE_HEIGHT, MAX_EYE_HEIGHT)).apply()
  }

  fun isAutoLevelPitchEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_LEVEL_PITCH, true)

  fun setAutoLevelPitchEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_AUTO_LEVEL_PITCH, enabled).apply()
  }

  fun getHomeViewMode(): HomeViewMode {
    val raw = prefs.getString(KEY_HOME_VIEW_MODE, HomeViewMode.SPATIAL_3D.name)
    return runCatching { HomeViewMode.valueOf(raw ?: HomeViewMode.SPATIAL_3D.name) }
      .getOrDefault(HomeViewMode.SPATIAL_3D)
  }

  fun setHomeViewMode(mode: HomeViewMode) {
    prefs.edit().putString(KEY_HOME_VIEW_MODE, mode.name).apply()
  }

  fun saveLastCameraPose(x: Float, z: Float, yawDeg: Float, pitchDeg: Float) {
    prefs.edit()
      .putBoolean(KEY_HAS_SAVED_POSE, true)
      .putFloat(KEY_POSE_X, x)
      .putFloat(KEY_POSE_Z, z)
      .putFloat(KEY_POSE_YAW, yawDeg)
      .putFloat(KEY_POSE_PITCH, pitchDeg)
      .apply()
  }

  fun getLastCameraPose(): SavedCameraPose? {
    if (!prefs.getBoolean(KEY_HAS_SAVED_POSE, false)) return null
    return SavedCameraPose(
      x = prefs.getFloat(KEY_POSE_X, 0f),
      z = prefs.getFloat(KEY_POSE_Z, 2.55f),
      yawDeg = prefs.getFloat(KEY_POSE_YAW, 0f),
      pitchDeg = prefs.getFloat(KEY_POSE_PITCH, -6f),
    )
  }

  fun getLastLaunchedAiPropId(): String? = prefs.getString(KEY_LAST_AI_PROP, null)

  fun recordAiPropLaunched(propId: String) {
    prefs.edit().putString(KEY_LAST_AI_PROP, propId).apply()
  }

  fun recordPackageAdded(packageName: String) {
    if (packageName == context.packageName) return
    arrivalPackages.remove(packageName)
    arrivalPackages.add(0, packageName)
    if (arrivalPackages.size > 10) {
      arrivalPackages = arrivalPackages.take(10).toMutableList()
    }
    saveArrivals()
  }

  fun recordPackageRemoved(packageName: String) {
    if (arrivalPackages.remove(packageName)) {
      saveArrivals()
    }
  }

  fun getArrivalApp(allApps: List<LaunchableApp>): LaunchableApp? {
    for (pkg in arrivalPackages) {
      val match = allApps.firstOrNull { it.packageName == pkg }
      if (match != null) return match
    }
    return null
  }

  fun queryInstalledApps(): List<LaunchableApp> {
    val selfPkg = context.packageName
    val pm = context.packageManager
    val seen = HashSet<String>()
    val result = ArrayList<LaunchableApp>()
    val personalPackages = HashSet<String>()
    val nextIconSources = HashMap<String, AppIconSource>()

    // 1. Multi-profile querying via LauncherApps (supports Personal & Work profile instances)
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
    val myHandle = Process.myUserHandle()

    if (launcherApps != null && userManager != null) {
      val profiles = runCatching { userManager.userProfiles }.getOrDefault(listOf(myHandle))
      for (profile in profiles) {
        val isWork = profile != myHandle
        val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
        for (info in activities) {
          val comp = info.componentName
          val pkg = comp.packageName
          if (pkg == selfPkg) continue
          if (!isWork) personalPackages.add(pkg)
          val key = makeAppKey(pkg, isWork, comp.className)
          if (!seen.add(key)) continue
          val label = info.label.toString().trim().ifEmpty { pkg }
          val cat = mapCategory(info.applicationInfo)
          nextIconSources[key] = AppIconSource(comp, isWork, info)
          result.add(
            LaunchableApp(
              key = key,
              packageName = pkg,
              activityName = comp.className,
              label = label,
              category = cat,
              isWorkProfile = isWork,
              userHandle = profile,
              icon = null,
              rawIconBitmap = null,
            )
          )
        }
      }
    }

    // 2. Supplement/Fallback via PackageManager for single-profile or test environments
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolveInfos = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
    for (info in resolveInfos) {
      val act = info.activityInfo ?: continue
      val pkg = act.packageName ?: continue
      if (pkg == selfPkg) continue
      // Avoid rescanning the growing catalog for every PackageManager fallback entry.
      if (pkg in personalPackages) continue
      val key = makeAppKey(pkg, false, act.name)
      if (!seen.add(key)) continue
      val label = info.loadLabel(pm).toString().trim().ifEmpty { pkg }
      val cat = mapCategory(act.applicationInfo)
      val component = ComponentName(pkg, act.name)
      nextIconSources[key] = AppIconSource(component, false)
      result.add(
        LaunchableApp(
          key = key,
          packageName = pkg,
          activityName = act.name,
          label = label,
          category = cat,
          isWorkProfile = false,
          userHandle = myHandle,
          icon = null,
          rawIconBitmap = null,
        )
      )
    }

    synchronized(iconLock) {
      // A normal resume/refresh is not an icon-content change. Retain decoded
      // icons for still-installed component/profile keys and prune only removals.
      val removedKeys = iconSources.keys.filter { it !in nextIconSources }
      for (key in removedKeys) {
        iconCache.remove(key)
        iconLoadLocks.remove(key)
      }
      iconSources = nextIconSources
      // In-flight decodes from the previous catalog generation must not publish.
      iconSourceRevision++
    }
    return result.sortedBy { it.displayName.lowercase(Locale.getDefault()) }
  }

  /**
   * Invalidates every profile instance of a package after an install, update or removal.
   * The revision also prevents an in-flight decode from repopulating an invalidated icon.
   */
  fun invalidateAppIcons(packageName: String) {
    if (packageName.isBlank()) return
    synchronized(iconLock) {
      val keys = iconSources.filterValues { it.component.packageName == packageName }.keys.toSet()
      for (key in keys) {
        iconCache.remove(key)
        iconLoadLocks.remove(key)
      }
      // Remove the source too: a visible item must not decode the old descriptor
      // in the window between invalidation and the replacement catalog scan.
      if (keys.isNotEmpty()) iconSources = iconSources - keys
      iconSourceRevision++
    }
  }

  /**
   * Resolves an app icon only when a visible UI item or scene prop needs it.
   * Call from a background dispatcher; the decoded bitmap is held in a small byte-bounded LRU.
   */
  fun loadAppIconBitmap(app: LaunchableApp): Bitmap? {
    check(Looper.myLooper() != Looper.getMainLooper()) {
      "App icon decoding must run off the main thread"
    }
    // Visible surfaces can request the same icon concurrently. Coalesce only
    // identical app requests, leaving unrelated icon decodes independent.
    val keyLock = synchronized(iconLock) {
      iconLoadLocks.getOrPut(app.key) { Any() }
    }

    return synchronized(keyLock) {
      val cached = synchronized(iconLock) { iconCache.get(app.key) }
      if (cached != null) return@synchronized cached

      val snapshot: Pair<AppIconSource, Long>? = synchronized(iconLock) {
        val source = iconSources[app.key]
        if (source == null) null else source to iconSourceRevision
      }
      val (source, revision) = snapshot ?: return@synchronized null

      // Reuse the LauncherActivityInfo captured during catalog discovery.
      val drawable = source.launcherActivityInfo?.let { info ->
        runCatching { info.getBadgedIcon(0) }.getOrNull()
      } ?: if (!source.isWorkProfile) {
        runCatching { context.packageManager.getActivityIcon(source.component) }.getOrNull()
      } else {
        null
      }
      val bitmap = drawable?.let { runCatching { drawableToBitmap(it) }.getOrNull() }
        ?: return@synchronized null

      // Discard work if the catalog was replaced while Android decoded it.
      synchronized(iconLock) {
        if (iconSourceRevision != revision || iconSources[app.key] != source) {
          return@synchronized null
        }
        iconCache.put(app.key, bitmap)
        bitmap
      }
    }
  }

  fun loadAppIcon(app: LaunchableApp): ImageBitmap? = loadAppIconBitmap(app)?.asImageBitmap()

  @Synchronized
  fun syncWithInstalledApps(apps: List<LaunchableApp>) {
    val validKeys = apps.map { it.key }.toSet()
    val validPkgs = apps.map { it.packageName }.toSet()
    var changed = false

    val iter = stationBindings.entries.iterator()
    while (iter.hasNext()) {
      val v = iter.next().value
      if (v !in validKeys && v !in validPkgs) {
        iter.remove()
        changed = true
      }
    }
    if (pinnedKeys.removeAll { it !in validKeys && it !in validPkgs }) {
      changed = true
      rankingRevision++
    }
    if (arrivalPackages.removeAll { it !in validPkgs }) {
      saveArrivals()
    }
    if (changed) {
      saveBindings()
      savePinned()
    }
  }

  fun getBindings(): Map<String, String> = stationBindings.toMap()

  fun bindAppToStation(stationId: String, app: LaunchableApp) {
    stationBindings[stationId] = app.key
    saveBindings()
  }

  @Synchronized
  fun togglePinApp(app: LaunchableApp) {
    if (pinnedKeys.contains(app.key)) {
      pinnedKeys.remove(app.key)
    } else {
      if (pinnedKeys.size >= 6) {
        pinnedKeys.removeAt(pinnedKeys.lastIndex)
      }
      pinnedKeys.add(0, app.key)
    }
    rankingRevision++
    savePinned()
  }

  fun isPinned(appKey: String): Boolean = pinnedKeys.contains(appKey)

  @Synchronized
  fun recordAppLaunch(app: LaunchableApp) {
    launchCounts[app.key] = (launchCounts[app.key] ?: 0) + 1
    rankingRevision++
    saveLaunchCounts()
  }

  @Synchronized
  fun computeFrequentApps(allApps: List<LaunchableApp>, limit: Int = 4): List<LaunchableApp> {
    if (allApps.isEmpty() || limit <= 0) return emptyList()
    val index = appIndexFor(allApps)
    index.frequentByLimit[limit]?.takeIf { it.first == rankingRevision }?.let { return it.second }
    val byKey = index.byKey
    val byPkg = index.byPackage
    val result = ArrayList<LaunchableApp>(limit)
    val used = HashSet<String>()
    fun finish(): List<LaunchableApp> = result.toList().also {
      index.frequentByLimit[limit] = rankingRevision to it
    }

    for (pin in pinnedKeys) {
      val app = byKey[pin] ?: byPkg[pin]
      if (app != null && used.add(app.key)) {
        result.add(app)
        if (result.size >= limit) return finish()
      }
    }

    val byCount = allApps
      .filter { (launchCounts[it.key] ?: 0) > 0 && it.key !in used }
      .sortedByDescending { launchCounts[it.key] ?: 0 }
    for (app in byCount) {
      if (used.add(app.key)) {
        result.add(app)
        if (result.size >= limit) return finish()
      }
    }

    val defaults = listOf(
      "phone", "dialer", "messages", "whatsapp", "chrome", "photos", "gallery", "settings", "clock",
    )
    for (kw in defaults) {
      val match = allApps.firstOrNull { app ->
        app.key !in used && (app.label.contains(kw, ignoreCase = true) || app.packageName.contains(kw, ignoreCase = true))
      }
      if (match != null && used.add(match.key)) {
        result.add(match)
        if (result.size >= limit) return finish()
      }
    }

    for (app in allApps) {
      if (used.add(app.key)) {
        result.add(app)
        if (result.size >= limit) return finish()
      }
    }
    return finish()
  }

  @Synchronized
  fun resolveAppForStation(station: StationProp, allApps: List<LaunchableApp>): LaunchableApp? {
    val index = appIndexFor(allApps)
    val byKey = index.byKey
    val byPkg = index.byPackage

    val explicit = stationBindings[station.id]
    if (explicit != null) {
      val found = byKey[explicit] ?: byPkg[explicit]
      if (found != null) return found
    }

    if (station.action == PropAction.LAUNCH_HALO_SLOT && station.dockIndex >= 0) {
      return computeFrequentApps(allApps, 4).getOrNull(station.dockIndex)
    }

    if (station.action == PropAction.LAUNCH_ARRIVAL) {
      return getArrivalApp(allApps)
    }

    if (station.keywords.isNotEmpty()) {
      // Pass 1: respect profile preference if specified (e.g., Claude Work vs Personal)
      if (station.preferWorkProfile != null) {
        for (kw in station.keywords) {
          val match = allApps.firstOrNull { app ->
            app.isWorkProfile == station.preferWorkProfile &&
              (app.label.contains(kw, ignoreCase = true) || app.packageName.contains(kw, ignoreCase = true))
          }
          if (match != null) return match
        }
      }
      // Pass 2: match any profile
      for (kw in station.keywords) {
        val match = allApps.firstOrNull { app ->
          app.label.contains(kw, ignoreCase = true) || app.packageName.contains(kw, ignoreCase = true)
        }
        if (match != null) return match
      }
    }

    // Category fallback for non-AI stations
    return when (station.categoryHint) {
      "games" -> allApps.firstOrNull { it.category == AppCategoryBucket.GAME }
      "audio" -> allApps.firstOrNull { it.category == AppCategoryBucket.AUDIO }
      "video" -> allApps.firstOrNull { it.category == AppCategoryBucket.VIDEO }
      "media" -> allApps.firstOrNull { it.category == AppCategoryBucket.IMAGE }
      "social" -> allApps.firstOrNull { it.category == AppCategoryBucket.SOCIAL }
      "maps" -> allApps.firstOrNull { it.category == AppCategoryBucket.MAPS }
      "productivity" -> allApps.firstOrNull { it.category == AppCategoryBucket.PRODUCTIVITY }
      else -> null
    }
  }

  /**
   * Automatically spawns expandable modular sockets along each zone's wall rail
   * for overflow apps or newly installed apps categorized via ApplicationInfo.category.
   */
  fun buildDynamicSockets(world: AtelierWorld, allApps: List<LaunchableApp>): List<StationProp> {
    if (allApps.isEmpty()) return emptyList()

    val primaryMatchedKeys = HashSet<String>()
    for (st in world.stations) {
      if (st.action == PropAction.LAUNCH_STATION_APP ||
        st.action == PropAction.LAUNCH_BIOMETRIC_CONFIRMATION
      ) {
        resolveAppForStation(st, allApps)?.let { primaryMatchedKeys.add(it.key) }
      }
    }

    val overflowApps = allApps.filter { it.key !in primaryMatchedKeys }
    val usedInSockets = HashSet<String>()
    val result = ArrayList<StationProp>()

    for (rail in world.socketRails) {
      val matching = overflowApps.filter { app ->
        app.key !in usedInSockets && matchesRail(app, rail)
      }.take(rail.maxSlots)

      matching.forEachIndexed { idx, app ->
        usedInSockets.add(app.key)
        val sx = rail.originX + rail.stepX * idx
        val sy = rail.originY
        val sz = rail.originZ + rail.stepZ * idx
        val half = 0.22f
        val depth = 0.08f
        val minX = sx - if (rail.normalX == 0f) half else depth
        val maxX = sx + if (rail.normalX == 0f) half else depth
        val minZ = sz - if (rail.normalZ == 0f) half else depth
        val maxZ = sz + if (rail.normalZ == 0f) half else depth

        val socketId = "socket_${rail.id}_$idx"
        stationBindings.putIfAbsent(socketId, app.key)
        result.add(
          StationProp(
            id = socketId,
            zoneId = rail.zoneId,
            title = app.displayName,
            subtitle = "Modular Socket • ${rail.zoneId.uppercase(Locale.US)}",
            categoryHint = app.category.name.lowercase(Locale.US),
            action = PropAction.LAUNCH_STATION_APP,
            isDynamicSocket = true,
            hitBox = Aabb3(minX - 0.05f, sy - 0.25f, minZ - 0.05f, maxX + 0.05f, sy + 0.25f, maxZ + 0.05f),
            parts = listOf(
              BoxSpec(minX, sy - 0.20f, minZ, maxX, sy + 0.20f, maxZ, 0xFF38C6D9.toInt(), TextureKind.SOCKET_DEFAULT, emissive = 0.42f),
            ),
          )
        )
      }
    }
    return result
  }

  private fun matchesRail(app: LaunchableApp, rail: SocketRailSpec): Boolean {
    val cat = app.category
    val text = "${app.label} ${app.packageName}".lowercase(Locale.US)
    return when (rail.zoneId) {
      "aicore" -> listOf("ai", "gpt", "claude", "gemini", "llm", "copilot", "poe").any { text.contains(it) }
      "foundry" -> listOf("termux", "code", "git", "python", "c++", "droid", "dev", "adb", "shell").any { text.contains(it) }
      "studio" -> cat == AppCategoryBucket.IMAGE || cat == AppCategoryBucket.AUDIO ||
        listOf("paint", "draw", "photo", "music", "audio", "edit", "video", "studio").any { text.contains(it) }
      "sanctuary" -> cat == AppCategoryBucket.PRODUCTIVITY ||
        listOf("bible", "book", "pdf", "note", "read", "doc", "sheet", "learn", "study").any { text.contains(it) }
      "vault" -> listOf("bank", "pay", "wallet", "vpn", "file", "setting", "auth", "vault", "shield").any { text.contains(it) }
      "arena" -> cat == AppCategoryBucket.GAME || cat == AppCategoryBucket.VIDEO ||
        listOf("game", "chess", "race", "tv", "stream", "tube", "play").any { text.contains(it) }
      "bridge" -> cat == AppCategoryBucket.SOCIAL || cat == AppCategoryBucket.NEWS || cat == AppCategoryBucket.MAPS ||
        listOf("mail", "chat", "browser", "store", "map", "news").any { text.contains(it) }
      else -> false
    }
  }

  fun launchApp(app: LaunchableApp): Boolean {
    // A work-profile app must only be launched through LauncherApps with its
    // exact UserHandle. Falling back to PackageManager would cross profile
    // boundaries and could launch the personal copy of the same package.
    if (app.isWorkProfile) {
      val userHandle = app.userHandle ?: return false
      val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        ?: return false
      val launched = runCatching {
        launcherApps.startMainActivity(
          ComponentName(app.packageName, app.activityName),
          userHandle,
          null,
          null,
        )
        true
      }.getOrDefault(false)
      if (launched) recordAppLaunch(app)
      return launched
    }

    val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)?.apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    } ?: Intent(Intent.ACTION_MAIN).apply {
      setClassName(app.packageName, app.activityName)
      addCategory(Intent.CATEGORY_LAUNCHER)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)
    if (launched) recordAppLaunch(app)
    return launched
  }

  fun launchAfterBiometricConfirmation(
    activity: Activity,
    stationTitle: String,
    app: LaunchableApp,
    onNotice: (String) -> Unit,
    onLaunched: (Boolean) -> Unit,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      onNotice("Biometric confirmation is unavailable on this Android version; app not launched")
      return
    }

    val biometricManager = activity.getSystemService(BiometricManager::class.java)
    val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      biometricManager?.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
          BiometricManager.Authenticators.BIOMETRIC_STRONG
      )
    } else {
      @Suppress("DEPRECATION")
      biometricManager?.canAuthenticate()
    }

    if (!biometricConfirmationCanProceed(Build.VERSION.SDK_INT, status == BiometricManager.BIOMETRIC_SUCCESS)) {
      onNotice("Biometric confirmation unavailable; app not launched")
      return
    }

    val signal = CancellationSignal()
    val prompt = BiometricPrompt.Builder(activity)
      .setTitle("Confirm before launch")
      .setSubtitle("This confirms this launcher shortcut only; it does not lock the app.")
      .setNegativeButton("Cancel", activity.mainExecutor) { _, _ ->
        onNotice("Launch cancelled")
      }
      .build()

    prompt.authenticate(
      signal,
      activity.mainExecutor,
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
          onLaunched(launchApp(app))
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
          onNotice("Biometric confirmation failed; app not launched")
        }
      },
    )
  }

  fun launchPhone(): Boolean {
    val intent = createPhoneDialIntent()
    if (intent.resolveActivity(context.packageManager) == null) return false
    return runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  fun launchCamera(allApps: List<LaunchableApp>): Boolean {
    val stillIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (stillIntent.resolveActivity(context.packageManager) != null) {
      if (runCatching { context.startActivity(stillIntent) }.isSuccess) return true
    }
    val captureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (captureIntent.resolveActivity(context.packageManager) != null) {
      if (runCatching { context.startActivity(captureIntent) }.isSuccess) return true
    }
    val camApp = allApps.firstOrNull {
      it.packageName.contains("camera", ignoreCase = true) ||
        it.label.contains("camera", ignoreCase = true)
    }
    return if (camApp != null) launchApp(camApp) else false
  }

  fun openSystemSettings(): Boolean {
    val intent = Intent(Settings.ACTION_SETTINGS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  fun readTelemetrySnapshot(): TelemetrySnapshot {
    val now = Date()
    val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
    val dateText = SimpleDateFormat("EEE • MMM d", Locale.getDefault()).format(now).uppercase(Locale.getDefault())

    val cal = Calendar.getInstance()
    val hourFloat = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f

    val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val tempTenths = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
    val tempC = tempTenths / 10f
    val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
      status == BatteryManager.BATTERY_STATUS_FULL

    val thermalText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val pm = context.getSystemService(PowerManager::class.java)
      when (pm?.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_MODERATE -> "WARM"
        PowerManager.THERMAL_STATUS_SEVERE,
        PowerManager.THERMAL_STATUS_CRITICAL -> "HOT"
        else -> String.format(Locale.US, "%.0f°C NOMINAL", tempC)
      }
    } else {
      String.format(Locale.US, "%.0f°C NOMINAL", tempC)
    }

    val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
    val totalBytes = stat?.totalBytes ?: 1L
    val availBytes = stat?.availableBytes ?: 0L
    val usedPct = if (totalBytes > 0L) (((totalBytes - availBytes) * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
    val freeGb = availBytes / (1024.0 * 1024.0 * 1024.0)
    val storageLabel = String.format(Locale.US, "%.1f GB FREE", freeGb)

    return TelemetrySnapshot(
      timeText = timeText,
      dateText = dateText,
      batteryPct = batteryPct,
      isCharging = isCharging,
      thermalLabel = thermalText,
      storageUsedPct = usedPct,
      storageLabel = storageLabel,
      hourOfDay = hourFloat,
    )
  }

  private fun mapCategory(appInfo: ApplicationInfo?): AppCategoryBucket {
    if (appInfo == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return AppCategoryBucket.OTHER
    }
    return when (appInfo.category) {
      ApplicationInfo.CATEGORY_GAME -> AppCategoryBucket.GAME
      ApplicationInfo.CATEGORY_AUDIO -> AppCategoryBucket.AUDIO
      ApplicationInfo.CATEGORY_VIDEO -> AppCategoryBucket.VIDEO
      ApplicationInfo.CATEGORY_IMAGE -> AppCategoryBucket.IMAGE
      ApplicationInfo.CATEGORY_SOCIAL -> AppCategoryBucket.SOCIAL
      ApplicationInfo.CATEGORY_NEWS -> AppCategoryBucket.NEWS
      ApplicationInfo.CATEGORY_MAPS -> AppCategoryBucket.MAPS
      ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategoryBucket.PRODUCTIVITY
      else -> AppCategoryBucket.OTHER
    }
  }

  private fun drawableToBitmap(drawable: Drawable): Bitmap {
    val size = 96
    if (drawable is BitmapDrawable && drawable.bitmap != null &&
      drawable.bitmap.width <= size && drawable.bitmap.height <= size
    ) {
      return drawable.bitmap
    }
    val created = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(created)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return created
  }

  private fun makeAppKey(pkg: String, isWork: Boolean, activity: String): String {
    return if (isWork) "$pkg|work|$activity" else pkg
  }

  private fun loadBindings(): MutableMap<String, String> {
    val raw = prefs.getString(KEY_BINDINGS, null) ?: return mutableMapOf()
    val map = mutableMapOf<String, String>()
    runCatching {
      val obj = JSONObject(raw)
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        map[k] = obj.getString(k)
      }
    }
    return map
  }

  private fun saveBindings() {
    val obj = JSONObject()
    for ((k, v) in stationBindings) obj.put(k, v)
    prefs.edit().putString(KEY_BINDINGS, obj.toString()).apply()
  }

  private fun loadPinned(): MutableList<String> {
    val raw = prefs.getString(KEY_PINNED, null) ?: return mutableListOf()
    val list = mutableListOf<String>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) list.add(arr.getString(i))
    }
    return list
  }

  private fun savePinned() {
    val arr = JSONArray()
    for (p in pinnedKeys) arr.put(p)
    prefs.edit().putString(KEY_PINNED, arr.toString()).apply()
  }

  private fun loadLaunchCounts(): MutableMap<String, Int> {
    val raw = usagePrefs.getString(KEY_COUNTS, null) ?: return mutableMapOf()
    val map = mutableMapOf<String, Int>()
    runCatching {
      val obj = JSONObject(raw)
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        map[k] = obj.getInt(k)
      }
    }
    return map
  }

  private fun saveLaunchCounts() {
    val obj = JSONObject()
    for ((k, v) in launchCounts) obj.put(k, v)
    usagePrefs.edit().putString(KEY_COUNTS, obj.toString()).apply()
  }

  private fun loadArrivals(): MutableList<String> {
    val raw = usagePrefs.getString(KEY_ARRIVALS, null) ?: return mutableListOf()
    val list = mutableListOf<String>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) list.add(arr.getString(i))
    }
    return list
  }

  private fun saveArrivals() {
    val arr = JSONArray()
    for (a in arrivalPackages) arr.put(a)
    usagePrefs.edit().putString(KEY_ARRIVALS, arr.toString()).apply()
  }

  companion object {
    private const val PREFS_NAME = "atrium_atelier_router_prefs"
    private const val USAGE_PREFS_NAME = "atrium_usage_prefs"
    private const val KEY_BINDINGS = "station_bindings_json"
    private const val KEY_PINNED = "pinned_keys_json"
    private const val KEY_COUNTS = "launch_counts_json"
    private const val KEY_ARRIVALS = "arrival_pkgs_json"
    private const val KEY_LAMP_PRESET = "lamp_preset_idx"
    private const val KEY_LAST_AI_PROP = "last_ai_prop_id"
    private const val KEY_TRAVEL_MODE = "travel_mode"
    private const val KEY_WALK_STICK_VISIBLE = "walk_stick_visible"
    private const val KEY_EYE_HEIGHT = "camera_eye_height"
    private const val KEY_AUTO_LEVEL_PITCH = "auto_level_pitch"
    private const val KEY_HOME_VIEW_MODE = "home_view_mode"
    private const val KEY_HAS_SAVED_POSE = "has_saved_camera_pose"
    private const val KEY_POSE_X = "pose_x"
    private const val KEY_POSE_Z = "pose_z"
    private const val KEY_POSE_YAW = "pose_yaw"
    private const val KEY_POSE_PITCH = "pose_pitch"
    const val MIN_EYE_HEIGHT = 0.90f
    const val MAX_EYE_HEIGHT = 2.50f
    const val DEFAULT_EYE_HEIGHT = AtelierWorldConfig.EYE_HEIGHT
  }
}
