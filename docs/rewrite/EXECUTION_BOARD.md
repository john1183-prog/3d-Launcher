package com.example

import android.app.ActivityManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.Trace
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.AtriumTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity() {
  private companion object {
    const val SCENE_READY_TRACE_NAME = "Atrium#3dReady"
    const val SCENE_READY_TRACE_COOKIE = 1
  }


  @Volatile private var hasCreatedGlContext = false
  private var sceneReady = false
  private var requestedViewMode = HomeViewMode.EASY_HOME

  private lateinit var baseWorld: AtelierWorld
  private lateinit var world: AtelierWorld
  private lateinit var router: AppRouterAndStorage
  private lateinit var widgetPosterStore: WidgetAndPosterStore
  private lateinit var customizationStore: RoomCustomizationStore
  private lateinit var renderer: GLAtelierRenderer
  private lateinit var glTextureView: GLTextureView

  private val uiState = MutableStateFlow(AtriumUiState())
  private var receiversRegistered = false
  private var launcherAppsCallbackRegistered = false
  private var audioPlaybackCallbackRegistered = false
  private var thermalListenerRegistered = false
  private var lastMusicPlaying = false
  private var lastPosePersistElapsedMs = 0L
  private var isForegroundResumed = false
  private var lastHomeIntentElapsedMs = -1L
  @Volatile private var spatialRendererAvailable = true
  // Static capability baseline; frame-time adaptation will refine this after measurement.
  private var adaptiveQualityBase = QualityPreset.BALANCED
  private var adaptiveQualityCurrent = QualityPreset.BALANCED
  private var hasQualityBaseline = false
  private var hasReceivedFrameQualityObservation = false
  private var lastQualityProfile = DeviceCapabilityProfile(
    apiLevel = null,
    supportsGles3 = null,
    maxTextureSize = null,
    memoryClassMb = null,
    isLowRamDevice = null,
    refreshRateHz = null,
  )

  private var pendingBindAppWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
  private var pendingBindProvider: AppWidgetProviderInfo? = null
  private var pendingBindProviderComponent: String? = null
  private var pendingBindWallSlot: WidgetWallSlot = WidgetWallSlot.NONE
  private var pendingSystemWidgetPickId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
  private var pendingSystemWidgetPickWallSlot: WidgetWallSlot = WidgetWallSlot.NONE
  private var pendingPhotoPosterPropId: String? = null
  private var sceneIconLoadJob: Job? = null
  private var appsRefreshJob: Job? = null
  private val appsRefreshGate = CatalogRefreshGate()
  private var widgetProvidersRefreshJob: Job? = null
  private val widgetProvidersRefreshGate = CatalogRefreshGate()
  private var hasReportedInitialShellDraw = false
  private var sceneIconLoadGeneration = 0L
  private var isSceneReadyTraceOpen = false

  private fun fallBackToEasyHome(reason: String) {
    if (isFinishing || isDestroyed) return
    spatialRendererAvailable = false
    sceneReady = false
    requestedViewMode = HomeViewMode.EASY_HOME
    router.setHomeViewMode(HomeViewMode.EASY_HOME)
    if (::glTextureView.isInitialized) {
      glTextureView.visibility = View.GONE
      glTextureView.contentDescription = "3D environment unavailable"
    }
    endSceneReadyTrace()
    releaseSpatialRenderer()
    uiState.update {
      it.copy(
        viewMode = HomeViewMode.EASY_HOME,
        isRoomDockOpen = false,
        isMoreToolsOpen = false,
        isEyeLevelPanelOpen = false,
        statusBanner = reason,
      )
    }
  }

  /**
   * Invalidates worker publication, then hands renderer-owned GL-thread references
   * back only after GLTextureView has completed EGL teardown.
   */
  private fun releaseSpatialRenderer() {
    if (!::renderer.isInitialized) {
      if (::glTextureView.isInitialized) glTextureView.stopRendering()
      return
    }
    renderer.release()
    if (::glTextureView.isInitialized) {
      glTextureView.stopRenderingAndRun { renderer.onRenderThreadStopped() }
    } else {
      renderer.onRenderThreadStopped()
    }
  }

  private fun beginSceneReadyTrace() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isSceneReadyTraceOpen) {
      Trace.beginAsyncSection(SCENE_READY_TRACE_NAME, SCENE_READY_TRACE_COOKIE)
      isSceneReadyTraceOpen = true
    }
  }

  private fun endSceneReadyTrace() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isSceneReadyTraceOpen) {
      Trace.endAsyncSection(SCENE_READY_TRACE_NAME, SCENE_READY_TRACE_COOKIE)
      isSceneReadyTraceOpen = false
    }
  }

  private val wallWidgetSnapshots = mutableMapOf<String, Bitmap>()
  private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
  private val audioPlaybackCallback: Any? by lazy {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
          syncAudioPlaybackState()
        }
      }
    } else {
      null
    }
  }
  private val thermalStatusListener: Any? by lazy {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      PowerManager.OnThermalStatusChangedListener {
        mainHandler.post { syncPowerAndThermalState() }
      }
    } else {
      null
    }
  }

  private val pickPosterPhotoLauncher = registerForActivityResult(
    ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    val targetPropId = pendingPhotoPosterPropId ?: uiState.value.editingPosterPropId
    pendingPhotoPosterPropId = null
    if (targetPropId == null || uri == null) return@registerForActivityResult
    lifecycleScope.launch {
      val fileName = withContext(Dispatchers.IO) {
        widgetPosterStore.savePosterPhotoFromUri(targetPropId, uri)
      }
      if (fileName != null) {
        val current = widgetPosterStore.getPoster(targetPropId)
        val updated = current.copy(
          mode = PosterMode.PHOTO,
          photoFileName = fileName,
        )
        widgetPosterStore.savePoster(updated)
        uiState.update {
          it.copy(
            wallPosters = widgetPosterStore.getPosters(),
            statusBanner = "Updated wall poster photo",
          )
        }
        pushWallPostersToRendererAsync()
      } else {
        Toast.makeText(this@MainActivity, "Could not load selected photo", Toast.LENGTH_SHORT).show()
      }
    }
  }

  private val bindWidgetConsentLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val appWidgetId = pendingBindAppWidgetId
    val provider = pendingBindProvider
    val wallSlot = pendingBindWallSlot
    clearPendingWidgetBind()
    if (shouldFinalizeWidgetConsentResult(
        resultCode = result.resultCode,
        resultOk = RESULT_OK,
        allocatedAppWidgetId = appWidgetId,
        providerAvailable = provider != null,
      ) && provider != null
    ) {
      finalizeBoundWidget(appWidgetId, provider, wallSlot)
    } else if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
      // A canceled consent flow or a provider removed during recreation must not
      // leave an allocated AppWidgetHost ID behind.
      widgetPosterStore.deallocateAppWidgetId(appWidgetId)
    }
  }

  private val systemWidgetPickLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val allocatedId = pendingSystemWidgetPickId
    pendingSystemWidgetPickId = AppWidgetManager.INVALID_APPWIDGET_ID
    val returnedId = result.data?.getIntExtra(
      AppWidgetManager.EXTRA_APPWIDGET_ID,
      AppWidgetManager.INVALID_APPWIDGET_ID,
    ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
    val acceptedId = resolveSystemWidgetPickResultId(
      resultCode = result.resultCode,
      resultOk = RESULT_OK,
      allocatedAppWidgetId = allocatedId,
      returnedAppWidgetId = returnedId,
    )
    if (acceptedId != AppWidgetManager.INVALID_APPWIDGET_ID) {
      val info = widgetPosterStore.getProviderInfo(acceptedId)
      val wallSlot = pendingSystemWidgetPickWallSlot
      pendingSystemWidgetPickWallSlot = WidgetWallSlot.NONE
      finalizeBoundWidget(acceptedId, info, wallSlot)
    } else if (allocatedId != AppWidgetManager.INVALID_APPWIDGET_ID) {
      // The system picker may return no Intent on cancellation. Always release the
      // ID allocated by this Activity, not only an ID echoed in result.data.
      widgetPosterStore.deallocateAppWidgetId(allocatedId)
    }
    pendingSystemWidgetPickWallSlot = WidgetWallSlot.NONE
  }

  private val configureWidgetLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) {
    refreshWidgetsState()
  }

  private val packageReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      val pkg = intent?.data?.schemeSpecificPart
      if (!pkg.isNullOrBlank()) router.invalidateAppIcons(pkg)
      when (intent?.action) {
        Intent.ACTION_PACKAGE_ADDED -> if (!pkg.isNullOrBlank()) router.recordPackageAdded(pkg)
        Intent.ACTION_PACKAGE_REMOVED -> {
          val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
          if (!replacing && !pkg.isNullOrBlank()) router.recordPackageRemoved(pkg)
        }
      }
      refreshAppsAndCompoundAsync()
      refreshWidgetProvidersAsync()
    }
  }

  private val launcherAppsCallback = object : LauncherApps.Callback() {
    override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
      if (!packageName.isNullOrBlank()) {
        router.recordPackageRemoved(packageName)
        router.invalidateAppIcons(packageName)
      }
      refreshAppsAndCompoundAsync()
      refreshWidgetProvidersAsync()
    }

    override fun onPackageAdded(packageName: String?, user: UserHandle?) {
      if (!packageName.isNullOrBlank()) {
        router.recordPackageAdded(packageName)
        router.invalidateAppIcons(packageName)
      }
      refreshAppsAndCompoundAsync()
      refreshWidgetProvidersAsync()
    }

    override fun onPackageChanged(packageName: String?, user: UserHandle?) {
      if (!packageName.isNullOrBlank()) router.invalidateAppIcons(packageName)
      refreshAppsAndCompoundAsync()
      refreshWidgetProvidersAsync()
    }

    override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
      packageNames?.forEach(router::invalidateAppIcons)
      refreshAppsAndCompoundAsync()
      refreshWidgetProvidersAsync()
    }

    override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
      refreshAppsAndCompoundAsync()
      refreshWidgetProvidersAsync()
    }
  }

  private val telemetryReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
        syncPowerAndThermalState()
      }
      pushTelemetryToRendererAsync()
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    pendingSystemWidgetPickId = savedInstanceState?.getInt(
      "pending_system_widget_pick_id",
      AppWidgetManager.INVALID_APPWIDGET_ID,
    ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
    pendingSystemWidgetPickWallSlot = savedInstanceState?.getString("pending_system_widget_pick_wall_slot")
      ?.let { runCatching { WidgetWallSlot.valueOf(it) }.getOrDefault(WidgetWallSlot.NONE) }
      ?: WidgetWallSlot.NONE
    pendingPhotoPosterPropId = savedInstanceState?.getString("pending_photo_poster_prop_id")
    pendingBindAppWidgetId = savedInstanceState?.getInt(
      "pending_widget_bind_id",
      AppWidgetManager.INVALID_APPWIDGET_ID,
    ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
    pendingBindProviderComponent = savedInstanceState?.getString("pending_widget_bind_provider")
    pendingBindWallSlot = savedInstanceState?.getString("pending_widget_bind_wall_slot")
      ?.let { runCatching { WidgetWallSlot.valueOf(it) }.getOrDefault(WidgetWallSlot.NONE) }
      ?: WidgetWallSlot.NONE
    enableEdgeToEdge()

    Trace.beginSection("Atrium#parseMetadata")
    baseWorld = try {
      AtelierWorldConfig.parseMetadata()
    } finally {
      Trace.endSection()
    }
    router = AppRouterAndStorage(this)
    widgetPosterStore = WidgetAndPosterStore(this)
    pendingBindProvider = if (pendingBindAppWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
      pendingBindProviderComponent?.let { flattenedProvider ->
        widgetPosterStore.getInstalledWidgetProviders().firstOrNull {
          it.provider.flattenToString() == flattenedProvider
        }
      }
    } else {
      null
    }
    customizationStore = RoomCustomizationStore(this)
    val initialCustomizations = customizationStore.getRoomCustomizations()
    val initialSkyMood = customizationStore.getSkyMoodPreset()
    val initialVistas = customizationStore.getSavedVistas()
    world = baseWorld.applyCustomizations(initialCustomizations)

    val initialLamp = router.getLampPreset()
    val initialEyeHeight = router.getEyeHeight()
    val initialAutoLevelPitch = router.isAutoLevelPitchEnabled()
    val initialViewMode = router.getHomeViewMode()
    requestedViewMode = initialViewMode
    val savedPose = router.getLastCameraPose()
    val initialPoseX = savedPose?.x ?: world.spawnX
    val initialPoseZ = savedPose?.z ?: world.spawnZ
    val initialYaw = savedPose?.yawDeg ?: world.spawnYawDeg
    val initialPitch = savedPose?.pitchDeg ?: world.spawnPitchDeg
    val initialZone = NavigationAndPhysics.findZoneAt(initialPoseX, initialPoseZ, world.zones)
      ?: world.zones.firstOrNull()

    renderer = GLAtelierRenderer(
      initialWorld = world,
      onGazeTargetChanged = { station, zone ->
        val resolvedName = station?.let { s ->
          when (s.action) {
            PropAction.LAUNCH_CAMERA -> "System Camera"
            PropAction.OPEN_DRAWER -> "All Installed Apps"
            PropAction.OPEN_DOOR -> world.zones.firstOrNull { it.id == s.targetZoneId }?.compactLabel ?: "Enter Room"
            PropAction.CYCLE_WEATHER -> uiState.value.skyMoodPreset.weatherFx.badgeLabel
            PropAction.OPEN_SETTINGS -> "System Settings"
            PropAction.TOGGLE_LAMP -> uiState.value.lampPreset.label
            PropAction.OPEN_WIDGETS -> "Tap to customize"
            PropAction.EDIT_POSTER -> uiState.value.wallPosters[s.id]?.title?.ifBlank { "Edit Poster" }
            PropAction.LAUNCH_ARRIVAL ->
              router.getArrivalApp(uiState.value.installedApps)?.displayName ?: "No recent install"
            PropAction.LAUNCH_HALO_SLOT,
            PropAction.LAUNCH_BIOMETRIC_CONFIRMATION,
            PropAction.LAUNCH_STATION_APP ->
              router.resolveAppForStation(s, uiState.value.installedApps)?.displayName
          }
        }
        uiState.update {
          it.copy(
            currentZone = zone ?: it.currentZone,
            targetedStation = station,
            targetedStationResolvedName = resolvedName,
          )
        }
      },
      onTapResult = { station, _ ->
        if (station != null) {
          runOnUiThread { handleStationTapped(station) }
        }
      },
      onInspectResult = { station ->
        runOnUiThread {
          if (station.action == PropAction.LAUNCH_HALO_SLOT ||
            station.action == PropAction.LAUNCH_STATION_APP ||
            station.action == PropAction.LAUNCH_BIOMETRIC_CONFIRMATION
          ) {
            uiState.update {
              it.copy(
                stationPendingAppPick = station,
                statusBanner = "Swap app for ${station.title}",
              )
            }
          } else {
            uiState.update { it.copy(statusBanner = "Focused on ${station.title}") }
          }
        }
      },
      onPoseChanged = { x, z, yaw, pitch ->
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastPosePersistElapsedMs >= 1400L) {
          lastPosePersistElapsedMs = nowMs
          router.saveLastCameraPose(x, z, yaw, pitch)
        }
        uiState.update {
          if (it.playerX == x && it.playerZ == z && it.playerYawDeg == yaw && it.playerPitchDeg == pitch) it
          else it.copy(playerX = x, playerZ = z, playerYawDeg = yaw, playerPitchDeg = pitch)
        }
      },
      onAutoStairChanged = { active, label ->
        uiState.update {
          it.copy(
            isAutoStairActive = active,
            autoStairLabel = label,
          )
        }
        if (::glTextureView.isInitialized) {
          glTextureView.requestWake()
        }
      },
    )
    if (spatialRendererAvailable) renderer.setAmbientBoost(initialLamp.ambientBoost)
    if (spatialRendererAvailable) renderer.setSkyMoodPreset(initialSkyMood)
    if (spatialRendererAvailable) renderer.setActiveAiPropId(router.getLastLaunchedAiPropId())
    if (spatialRendererAvailable) renderer.setEyeHeight(initialEyeHeight)
    if (spatialRendererAvailable) renderer.setAutoLevelPitchEnabled(initialAutoLevelPitch)
    if (savedPose != null) {
      if (spatialRendererAvailable) renderer.restorePose(initialPoseX, initialPoseZ, initialYaw, initialPitch)
    }
    if (initialLamp.windowBrightness >= 0f) {
      applyWindowBrightness(initialLamp)
    }

    glTextureView = GLTextureView(
      context = this,
      renderer = renderer,
      onRendererUnavailable = { reason ->
        runOnUiThread {
          fallBackToEasyHome("3D mode unavailable. 2D home is active. $reason")
        }
      },
      onGlContextCreated = {
        // onResume already performs the full initial visual-state sync. Only replay after
        // a subsequent EGL context recreation to avoid duplicating startup queries/uploads.
        if (hasCreatedGlContext) {
          runOnUiThread {
            if (isFinishing || isDestroyed || !spatialRendererAvailable) return@runOnUiThread
            // GPU resources were recreated. Re-query lightweight source data and regenerate
            // transient bitmaps rather than retaining duplicate bitmap caches across context loss.
            refreshAppsAndCompoundAsync()
            pushTelemetryToRendererAsync()
            pushWallWidgetsToRenderer()
            pushWallPostersToRendererAsync()
            syncPowerAndThermalState()
          }
        } else {
          hasCreatedGlContext = true
          // The first successful ES3 context is the earliest reliable point to read
          // GL_MAX_TEXTURE_SIZE. Refresh the initial capability profile once here.
          runOnUiThread {
            if (!isFinishing && !isDestroyed && spatialRendererAvailable) {
              syncPowerAndThermalState()
            }
          }
        }
      },
    ).apply {
      contentDescription = "3D environment loading"
      importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
      renderer.setRenderWakeCallback { requestWake() }
      renderer.setWorldGeometryReadyCallback {
        runOnUiThread {
          if (isFinishing || isDestroyed || !spatialRendererAvailable) return@runOnUiThread
          sceneReady = true
          glTextureView.contentDescription = "3D environment ready"
          endSceneReadyTrace()
          val targetMode = requestedViewMode
          uiState.update {
            it.copy(
              viewMode = targetMode,
              statusBanner = if (targetMode == HomeViewMode.SPATIAL_3D) "Full 3D Atelier" else it.statusBanner,
            )
          }
          glTextureView.setPowerSaveOrThermal(
            isPowerSave = uiState.value.powerSaveActive,
            isThermalThrottled = uiState.value.thermalWarningLabel != null,
            isReducedBackdrop = targetMode == HomeViewMode.EASY_HOME,
          )
          requestWake()
        }
      }
      renderer.setWorldGeometryFailureCallback { failure ->
        runOnUiThread {
          if (!isFinishing && !isDestroyed && spatialRendererAvailable) {
            android.util.Log.e("Atrium", "Static 3D scene generation failed", failure)
            fallBackToEasyHome("3D scene could not be prepared. 2D home is active.")
          }
        }
      }
      setActivityChecker { spatialRendererAvailable && renderer.isRenderAnimationActive() }
      setQualityObservationListener(::applyFrameQualityObservation)
      setPowerSaveOrThermal(
        isPowerSave = false,
        isThermalThrottled = false,
        // The interactive 2D shell remains the startup surface while scene
        // geometry is prepared away from the main thread.
        isReducedBackdrop = true,
      )
    }

    uiState.update {
      it.copy(
        currentZone = initialZone,
        activeStations = world.stations,
        lampPreset = initialLamp,
        skyMoodPreset = initialSkyMood,
        worldCustomizations = initialCustomizations,
        savedVistas = initialVistas,
        notificationAccessGranted = ActiveNotificationRegistry.isListenerEnabled(this),
        stationBindings = router.getBindings(),
        widgets = widgetPosterStore.getWidgets(),
        wallPosters = widgetPosterStore.getPosters(),
        playerX = initialPoseX,
        playerZ = initialPoseZ,
        playerYawDeg = initialYaw,
        playerPitchDeg = initialPitch,
        eyeHeight = initialEyeHeight,
        autoLevelPitch = initialAutoLevelPitch,
        viewMode = HomeViewMode.EASY_HOME,
      )
    }

    lifecycleScope.launch {
      ActiveNotificationRegistry.activePackages.collectLatest {
        refreshAlertStationGlows()
      }
    }

    // Android O+ provides playback-change callbacks. Poll only on older releases
    // where that callback API does not exist, and keep the fallback deliberately slow.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.RESUMED) {
          while (isActive) {
            syncAudioPlaybackState()
            delay(3_000L)
          }
        }
      }
    }

    val composeOverlay = ComposeView(this).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        AtriumTheme {
          val state by uiState.collectAsStateWithLifecycle()

          LaunchedEffect(state.statusBanner) {
            if (state.statusBanner != null) {
              delay(2200L)
              uiState.update { it.copy(statusBanner = null) }
            }
          }

          val opaqueCovered = state.isDrawerOpen ||
            state.isWidgetsOpen ||
            state.isRoomCustomizerOpen ||
            state.editingPosterPropId != null
          LaunchedEffect(opaqueCovered, state.viewMode, state.powerSaveActive, state.thermalWarningLabel) {
            glTextureView.setOpaqueOverlayCover(opaqueCovered)
            glTextureView.setPowerSaveOrThermal(
              isPowerSave = state.powerSaveActive,
              isThermalThrottled = state.thermalWarningLabel != null,
              isReducedBackdrop = state.viewMode == HomeViewMode.EASY_HOME,
            )
            glTextureView.requestWake()
          }

          BackHandler(
            enabled = state.isDrawerOpen ||
              state.isWidgetsOpen ||
              state.isRoomCustomizerOpen ||
              state.isMoreToolsOpen ||
              state.editingPosterPropId != null ||
              state.appPendingStationBind != null ||
              state.stationPendingAppPick != null ||
              state.isRoomDockOpen ||
              state.isEyeLevelPanelOpen ||
              (state.viewMode == HomeViewMode.EASY_HOME && state.searchQuery.isNotBlank())
          ) {
            uiState.update {
              when {
                it.appPendingStationBind != null -> it.copy(appPendingStationBind = null)
                it.stationPendingAppPick != null -> it.copy(stationPendingAppPick = null)
                it.editingPosterPropId != null -> it.copy(editingPosterPropId = null)
                it.isWidgetsOpen -> it.copy(isWidgetsOpen = false, widgetFocusSlot = null)
                it.isRoomCustomizerOpen -> it.copy(isRoomCustomizerOpen = false, customizingZoneId = null)
                it.isDrawerOpen -> it.copy(isDrawerOpen = false, searchQuery = "")
                it.isMoreToolsOpen -> it.copy(isMoreToolsOpen = false, isEyeLevelPanelOpen = false)
                it.isEyeLevelPanelOpen -> it.copy(isEyeLevelPanelOpen = false)
                it.viewMode == HomeViewMode.EASY_HOME && it.searchQuery.isNotBlank() -> it.copy(searchQuery = "")
                else -> it.copy(isRoomDockOpen = false)
              }
            }
          }

          AtriumOverlay(
            state = state,
            world = world,
            onMoveInput = { strafe, forward ->
              if (spatialRendererAvailable) renderer.setMoveInput(strafe, forward)
              glTextureView.requestWake()
            },
            onLookDelta = { dyaw, dpitch ->
              if (spatialRendererAvailable) renderer.addLookDelta(dyaw, dpitch)
              glTextureView.requestWake()
            },
            onSurfaceTap = { x, y ->
              if (spatialRendererAvailable) renderer.handleTap(x, y)
              glTextureView.requestWake()
            },
            onInspectAt = { x, y ->
              if (spatialRendererAvailable) renderer.handleInspectTap(x, y)
              glTextureView.requestWake()
            },
            onInspectStation = { station ->
              if (spatialRendererAvailable) renderer.focusStation(station)
              glTextureView.requestWake()
              uiState.update { it.copy(statusBanner = "Focused on ${station.title}") }
            },
            onCycleRoomStation = { step ->
              val zoneId = uiState.value.currentZone?.id ?: world.zones.first().id
              val nextStation = NavigationAndPhysics.adjacentStationInRoom(
                currentStationId = uiState.value.targetedStation?.id,
                zoneId = zoneId,
                stations = uiState.value.activeStations.ifEmpty { world.stations },
                step = step,
              )
              if (nextStation != null) {
                if (spatialRendererAvailable) renderer.focusStation(nextStation)
                glTextureView.requestWake()
                uiState.update { it.copy(statusBanner = nextStation.title) }
              }
            },
            onVisitStation = { station ->
              if (spatialRendererAvailable) renderer.focusStation(station)
              glTextureView.requestWake()
              uiState.update {
                it.copy(
                  isDrawerOpen = false,
                  searchQuery = "",
                  statusBanner = "Jumped to ${station.title}",
                )
              }
            },
            onQuickCamera = { launchCameraWithFeedback() },
            onQuickPhone = { launchPhoneWithFeedback() },
            onResetSpawn = {
              if (spatialRendererAvailable) renderer.glideToSpawn()
              glTextureView.requestWake()
              val bridge = world.zones.firstOrNull { it.id == "bridge" }
              uiState.update {
                it.copy(
                  isRoomDockOpen = false,
                  isMoreToolsOpen = false,
                  isEyeLevelPanelOpen = false,
                  statusBanner = "Returning to ${bridge?.name ?: "The Ship Deck"}",
                )
              }
            },
            onOpenRoomDock = {
              if (spatialRendererAvailable) renderer.setMoveInput(0f, 0f)
              uiState.update { it.copy(isRoomDockOpen = true) }
            },
            onCloseRoomDock = {
              uiState.update { it.copy(isRoomDockOpen = false, isEyeLevelPanelOpen = false) }
            },
            onOpenMoreTools = {
              uiState.update { it.copy(isRoomDockOpen = false, isMoreToolsOpen = true) }
            },
            onCloseMoreTools = {
              uiState.update { it.copy(isMoreToolsOpen = false, isEyeLevelPanelOpen = false) }
            },
            onOpenDrawer = { uiState.update { it.copy(isDrawerOpen = true, isRoomDockOpen = false, isMoreToolsOpen = false) } },
            onCloseDrawer = { uiState.update { it.copy(isDrawerOpen = false, searchQuery = "") } },
            onOpenWidgets = { slot ->
              uiState.update { it.copy(isWidgetsOpen = true, isMoreToolsOpen = false, widgetFocusSlot = slot) }
              refreshWidgetProvidersAsync()
            },
            onCloseWidgets = { uiState.update { it.copy(isWidgetsOpen = false, widgetFocusSlot = null) } },
            onOpenPosterEditor = { propId -> uiState.update { it.copy(editingPosterPropId = propId) } },
            onClosePosterEditor = { uiState.update { it.copy(editingPosterPropId = null) } },
            onSavePoster = { config ->
              widgetPosterStore.savePoster(config)
              uiState.update {
                it.copy(
                  wallPosters = widgetPosterStore.getPosters(),
                  editingPosterPropId = null,
                  statusBanner = "Saved to wall frame",
                )
              }
              pushWallPostersToRendererAsync()
            },
            onPickPosterPhoto = { propId ->
              pendingPhotoPosterPropId = propId
              pickPosterPhotoLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            loadPosterPhotoBitmap = { fileName -> widgetPosterStore.loadPosterBitmap(fileName) },
            createHostView = { item -> widgetPosterStore.createHostView(item) },
            onWidgetSnapshotCaptured = { item, bmp ->
              wallWidgetSnapshots[item.id]?.recycle()
              wallWidgetSnapshots[item.id] = bmp
              pushWallWidgetsToRenderer()
            },
            onAddSystemWidgetPicker = { launchSystemWidgetPicker() },
            onPickWidgetProvider = { info, wallSlot -> bindWidgetProvider(info, wallSlot) },
            onAddSmartWidget = { kind, wallSlot ->
              widgetPosterStore.addSmartWidget(
                kind = kind,
                label = "Custom Note",
                header = "ATELIER NOTE",
                note = "Tap Customize to edit text, frame style, size, and wall mount.",
                style = WidgetFrameStyle.TERRACOTTA,
                targetWallSlot = wallSlot,
              )
              refreshWidgetsState()
            },
            onUpdateWidget = { updated ->
              widgetPosterStore.updateWidgetCustomization(updated)
              refreshWidgetsState()
            },
            onConfigureAndroidWidget = { item -> launchWidgetConfiguration(item) },
            onRemoveWidget = { item ->
              wallWidgetSnapshots.remove(item.id)?.recycle()
              widgetPosterStore.removeWidget(item.id)
              refreshWidgetsState()
            },
            onSearchChange = { q -> uiState.update { it.copy(searchQuery = q) } },
            onLaunchApp = { app -> launchAppAndRefresh(app) },
            loadAppIcon = { app -> withContext(Dispatchers.IO) { router.loadAppIcon(app) } },
            onStartBindAppToStation = { app -> uiState.update { it.copy(appPendingStationBind = app) } },
            onConfirmBindAppToStation = { station, app ->
              router.bindAppToStation(station.id, app)
              val nextBindings = router.getBindings()
              val nextMap = computeAppToStationMap(uiState.value.activeStations, uiState.value.installedApps)
              uiState.update {
                it.copy(
                  stationBindings = nextBindings,
                  appToStationMap = nextMap,
                  appPendingStationBind = null,
                  statusBanner = "Bound ${app.displayName} to ${station.title}",
                )
              }
              pushHaloAndSocketsToRenderer()
              refreshAlertStationGlows()
            },
            onDismissBindSheet = { uiState.update { it.copy(appPendingStationBind = null) } },
            onPickAppForStation = { station, app ->
              router.bindAppToStation(station.id, app)
              val nextBindings = router.getBindings()
              val nextMap = computeAppToStationMap(uiState.value.activeStations, uiState.value.installedApps)
              uiState.update {
                it.copy(
                  stationBindings = nextBindings,
                  appToStationMap = nextMap,
                  stationPendingAppPick = null,
                )
              }
              pushHaloAndSocketsToRenderer()
              refreshAlertStationGlows()
              launchAppWithStationRecord(station, app)
            },
            onDismissStationPicker = { uiState.update { it.copy(stationPendingAppPick = null) } },
            onTogglePinApp = { app ->
              router.togglePinApp(app)
              refreshFrequentAppsOnly()
            },
            onWalkToZone = { zone ->
              if (spatialRendererAvailable) renderer.walkToZone(zone, instant = true)
              glTextureView.requestWake()
              uiState.update {
                it.copy(
                  isRoomDockOpen = false,
                  isMoreToolsOpen = false,
                  isEyeLevelPanelOpen = false,
                  statusBanner = "Teleported to ${zone.name}",
                )
              }
            },
            onTravelToZone = { zone, _ ->
              if (spatialRendererAvailable) renderer.walkToZone(zone, instant = true)
              glTextureView.requestWake()
              uiState.update {
                it.copy(
                  isRoomDockOpen = false,
                  isMoreToolsOpen = false,
                  isEyeLevelPanelOpen = false,
                  statusBanner = "Teleported to ${zone.name}",
                )
              }
            },
            onSelectVista = { vista ->
              val zone = world.zones.firstOrNull { it.id == vista.zoneId }
              if (spatialRendererAvailable) renderer.teleportToPose(vista.x, vista.z, vista.yawDeg, vista.pitchDeg, zone)
              glTextureView.requestWake()
              uiState.update {
                it.copy(
                  isRoomDockOpen = false,
                  isEyeLevelPanelOpen = false,
                  statusBanner = "Jumped to ${vista.name}",
                )
              }
            },
            onSaveVista = {
              val s = uiState.value
              val zone = s.currentZone ?: world.zones.first()
              val existingInZone = s.savedVistas.count { it.zoneId == zone.id } + 1
              val label = "${zone.compactLabel} #$existingInZone"
              val vista = CameraVista(
                id = "vista_${System.currentTimeMillis()}",
                name = label,
                zoneId = zone.id,
                x = s.playerX,
                z = s.playerZ,
                yawDeg = s.playerYawDeg,
                pitchDeg = s.playerPitchDeg,
              )
              val nextVistas = customizationStore.addVista(vista)
              uiState.update {
                it.copy(
                  savedVistas = nextVistas,
                  statusBanner = "Saved vista: $label",
                )
              }
            },
            onDeleteVista = { vista ->
              val nextVistas = customizationStore.deleteVista(vista.id)
              uiState.update {
                it.copy(
                  savedVistas = nextVistas,
                  statusBanner = "Removed ${vista.name}",
                )
              }
            },
            onOpenRoomCustomizer = { zoneId ->
              uiState.update {
                it.copy(
                  isRoomCustomizerOpen = true,
                  isRoomDockOpen = false,
                  isMoreToolsOpen = false,
                  customizingZoneId = zoneId ?: it.currentZone?.id ?: "bridge",
                )
              }
            },
            onCloseRoomCustomizer = {
              uiState.update { it.copy(isRoomCustomizerOpen = false, customizingZoneId = null) }
            },
            onSaveRoomCustomization = { custom ->
              customizationStore.saveRoomCustomization(custom)
              applyWorldCustomizationsUpdate()
            },
            onResetRoomCustomization = { zoneId ->
              customizationStore.resetRoomCustomization(zoneId)
              applyWorldCustomizationsUpdate()
              val resetZoneName = world.zones.firstOrNull { it.id == zoneId }?.compactLabel ?: zoneId
              uiState.update { it.copy(statusBanner = "Reset $resetZoneName to Atelier default") }
            },
            onSelectSkyMood = { mood ->
              customizationStore.setSkyMoodPreset(mood)
              if (spatialRendererAvailable) renderer.setSkyMoodPreset(mood)
              uiState.update {
                it.copy(
                  skyMoodPreset = mood,
                  statusBanner = "Sky lighting: ${mood.label}",
                )
              }
            },
            onCycleSkyMood = { cycleWeatherAndSkyMood() },
            onOpenSettings = {
              if (!router.openSystemSettings()) {
                Toast.makeText(this@MainActivity, "Settings unavailable", Toast.LENGTH_SHORT).show()
              }
            },
            onOpenNotificationAccess = {
              runCatching {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
              }.onFailure {
                Toast.makeText(this@MainActivity, "Notification listener settings unavailable", Toast.LENGTH_SHORT).show()
              }
            },
            onToggleEyeLevelPanel = {
              uiState.update { it.copy(isEyeLevelPanelOpen = !it.isEyeLevelPanelOpen) }
            },
            onEyeHeightChange = { newHeight ->
              val clamped = newHeight.coerceIn(AppRouterAndStorage.MIN_EYE_HEIGHT, AppRouterAndStorage.MAX_EYE_HEIGHT)
              router.setEyeHeight(clamped)
              if (spatialRendererAvailable) renderer.setEyeHeight(clamped)
              uiState.update { it.copy(eyeHeight = clamped) }
            },
            onToggleAutoLevelPitch = {
              val next = !uiState.value.autoLevelPitch
              router.setAutoLevelPitchEnabled(next)
              if (spatialRendererAvailable) renderer.setAutoLevelPitchEnabled(next)
              glTextureView.requestWake()
              uiState.update {
                it.copy(
                  autoLevelPitch = next,
                  statusBanner = if (next) "Auto-level horizon enabled" else "Free look pitch locked",
                )
              }
            },
            onToggleViewMode = {
              val next = if (requestedViewMode == HomeViewMode.SPATIAL_3D) {
                HomeViewMode.EASY_HOME
              } else {
                HomeViewMode.SPATIAL_3D
              }
              requestedViewMode = next
              router.setHomeViewMode(next)
              if (next == HomeViewMode.SPATIAL_3D && !spatialRendererAvailable) {
                requestedViewMode = HomeViewMode.EASY_HOME
                router.setHomeViewMode(HomeViewMode.EASY_HOME)
                uiState.update { it.copy(viewMode = HomeViewMode.EASY_HOME, statusBanner = "3D mode is unavailable") }
              } else if (!sceneReady && next == HomeViewMode.SPATIAL_3D) {
                // Keep the complete 2D launcher usable until the static scene is uploaded.
                uiState.update { it.copy(viewMode = HomeViewMode.EASY_HOME, statusBanner = "3D space is preparing") }
              } else {
                if (spatialRendererAvailable) renderer.setMoveInput(0f, 0f)
                glTextureView.setPowerSaveOrThermal(
                  isPowerSave = uiState.value.powerSaveActive,
                  isThermalThrottled = uiState.value.thermalWarningLabel != null,
                  isReducedBackdrop = next == HomeViewMode.EASY_HOME,
                )
                glTextureView.requestWake()
                uiState.update {
                  it.copy(
                    viewMode = next,
                    isRoomDockOpen = false,
                    isMoreToolsOpen = false,
                    isEyeLevelPanelOpen = false,
                    searchQuery = "",
                    statusBanner = if (next == HomeViewMode.EASY_HOME) "Easy Navigation Mode" else "Full 3D Atelier",
                  )
                }
              }
            },
            isPinned = { appKey -> router.isPinned(appKey) },
          )
        }
      }
    }

    val rootContainer = FrameLayout(this).apply {
      layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      )
      addView(
        glTextureView,
        FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        ),
      )
      addView(
        composeOverlay,
        FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        ),
      )
    }
    Trace.beginSection("Atrium#setContentView")
    try {
      setContentView(rootContainer)
    } finally {
      Trace.endSection()
    }

    // The 2D home is intentionally usable before optional 3D scene preparation
    // completes. Report fully-drawn only after that first shell has drawn once.
    reportFullyDrawnAfterInitialShellDraw(rootContainer)

    // Only navigation metadata is needed to compose the 2D launcher. Build the
    // room architecture, stations and collision indexes off the UI thread.
    // This async slice ends only after the final static mesh batch reaches the GPU.
    beginSceneReadyTrace()
    lifecycleScope.launch {
      try {
        val completedBaseWorld = withContext(Dispatchers.Default) {
          Trace.beginSection("Atrium#completeScene")
          try {
            AtelierWorldConfig.completeScene(baseWorld)
          } finally {
            Trace.endSection()
          }
        }
        if (isFinishing || isDestroyed) return@launch

        baseWorld = completedBaseWorld
        // Read customizations at completion time so edits made while loading are retained.
        world = baseWorld.applyCustomizations(customizationStore.getRoomCustomizations())
        val latestState = uiState.value
        val activeStations = world.stations + latestState.activeStations.filter { it.isDynamicSocket }
        val updatedCurrentZone = world.zones.firstOrNull { it.id == latestState.currentZone?.id }
          ?: world.zones.firstOrNull()
        uiState.update {
          it.copy(
            viewMode = HomeViewMode.EASY_HOME,
            currentZone = updatedCurrentZone,
            activeStations = activeStations,
            appToStationMap = computeAppToStationMap(activeStations, it.installedApps),
            zoneAppCounts = computeZoneAppCounts(activeStations, it.installedApps),
          )
        }
        if (spatialRendererAvailable) renderer.updateWorldGeometry(world)
        glTextureView.setPowerSaveOrThermal(
          isPowerSave = uiState.value.powerSaveActive,
          isThermalThrottled = uiState.value.thermalWarningLabel != null,
          isReducedBackdrop = requestedViewMode == HomeViewMode.EASY_HOME,
        )
        glTextureView.requestWake()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        if (isFinishing || isDestroyed) return@launch
        android.util.Log.e("Atrium", "3D scene preparation failed; retaining the 2D home", error)
        fallBackToEasyHome("3D scene could not be prepared. 2D home is active.")
      }
    }
  }

  private fun reportFullyDrawnAfterInitialShellDraw(root: View) {
    if (hasReportedInitialShellDraw) return
    root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
      override fun onPreDraw(): Boolean {
        if (root.viewTreeObserver.isAlive) {
          root.viewTreeObserver.removeOnPreDrawListener(this)
        }
        if (!hasReportedInitialShellDraw) {
          hasReportedInitialShellDraw = true
          root.post {
            if (!isFinishing && !isDestroyed) {
              Trace.beginSection("Atrium#reportFullyDrawn")
              try {
                reportFullyDrawn()
              } finally {
                Trace.endSection()
              }
            }
          }
        }
        return true
      }
    })
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    val nowMs = SystemClock.elapsedRealtime()
    val isHomeIntent = intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)
    val shouldReturnToDeck = isHomeIntent && HomePressPolicy.shouldResetToDeck(
      wasAlreadyForeground = isForegroundResumed,
      lastHomeElapsedMs = lastHomeIntentElapsedMs,
      nowElapsedMs = nowMs,
    )
    if (isHomeIntent) {
      lastHomeIntentElapsedMs = if (shouldReturnToDeck) -1L else nowMs
    }

    uiState.update {
      it.copy(
        isRoomDockOpen = false,
        isMoreToolsOpen = false,
        isRoomCustomizerOpen = false,
        customizingZoneId = null,
        isEyeLevelPanelOpen = false,
        isDrawerOpen = false,
        isWidgetsOpen = false,
        widgetFocusSlot = null,
        editingPosterPropId = null,
        searchQuery = "",
        appPendingStationBind = null,
        stationPendingAppPick = null,
      )
    }

    if (shouldReturnToDeck) {
      if (spatialRendererAvailable) renderer.glideToSpawn()
      glTextureView.requestWake()
      uiState.update { it.copy(statusBanner = "Returning to Ship Deck") }
    } else {
      glTextureView.requestWake()
    }
  }

  override fun onStart() {
    super.onStart()
    glTextureView.post {
      if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
        widgetPosterStore.startListening()
      }
    }
  }

  override fun onResume() {
    super.onResume()
    isForegroundResumed = true
    glTextureView.onResume()
    registerReceivers()
    syncPowerAndThermalState()
    uiState.update {
      it.copy(notificationAccessGranted = ActiveNotificationRegistry.isListenerEnabled(this))
    }
    refreshAppsAndCompoundAsync()
    refreshWidgetProvidersAsync()
    pushTelemetryToRendererAsync()
    pushWallWidgetsToRenderer()
    pushWallPostersToRendererAsync()
    refreshAlertStationGlows()
  }

  override fun onPause() {
    isForegroundResumed = false
    val s = uiState.value
    router.saveLastCameraPose(s.playerX, s.playerZ, s.playerYawDeg, s.playerPitchDeg)
    unregisterReceivers()
    glTextureView.onPause()
    super.onPause()
  }

  override fun onStop() {
    widgetPosterStore.stopListening()
    super.onStop()
  }

  override fun onSaveInstanceState(outState: Bundle) {
    outState.putInt("pending_system_widget_pick_id", pendingSystemWidgetPickId)
    outState.putString("pending_system_widget_pick_wall_slot", pendingSystemWidgetPickWallSlot.name)
    outState.putString("pending_photo_poster_prop_id", pendingPhotoPosterPropId)
    outState.putInt("pending_widget_bind_id", pendingBindAppWidgetId)
    outState.putString("pending_widget_bind_provider", pendingBindProviderComponent)
    outState.putString("pending_widget_bind_wall_slot", pendingBindWallSlot.name)
    super.onSaveInstanceState(outState)
  }

  override fun onDestroy() {
    endSceneReadyTrace()
    releaseSpatialRenderer()
    super.onDestroy()
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
      level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
    ) {
      if (wallWidgetSnapshots.isNotEmpty()) {
        wallWidgetSnapshots.values.forEach { runCatching { it.recycle() } }
        wallWidgetSnapshots.clear()
      }
    }
  }

  private fun cycleWeatherAndSkyMood() {
    val moods = SkyMoodPreset.entries
    val nextIdx = (moods.indexOf(uiState.value.skyMoodPreset) + 1) % moods.size
    val nextMood = moods[nextIdx]
    customizationStore.setSkyMoodPreset(nextMood)
    if (spatialRendererAvailable) renderer.setSkyMoodPreset(nextMood)
    uiState.update {
      it.copy(
        skyMoodPreset = nextMood,
        statusBanner = "Weather Mood: ${nextMood.label} (${nextMood.weatherFx.badgeLabel})",
      )
    }
  }

  private fun handleStationTapped(station: StationProp) {
    when (station.action) {
      PropAction.LAUNCH_CAMERA -> launchCameraWithFeedback()
      PropAction.OPEN_DRAWER -> uiState.update { it.copy(isDrawerOpen = true) }
      PropAction.OPEN_DOOR -> {
        val targetZone = world.zones.firstOrNull { it.id == station.targetZoneId }
        if (targetZone != null) {
          if (spatialRendererAvailable) renderer.walkToZone(targetZone, instant = false)
          uiState.update {
            it.copy(
              isRoomDockOpen = false,
              isEyeLevelPanelOpen = false,
              statusBanner = "Entering ${targetZone.name}",
            )
          }
        }
      }
      PropAction.CYCLE_WEATHER -> cycleWeatherAndSkyMood()
      PropAction.OPEN_WIDGETS -> {
        val slot = if (station.id == "sanctuary_widget_board") {
          WidgetWallSlot.SANCTUARY_WALL
        } else {
          WidgetWallSlot.BRIDGE_WALL
        }
        uiState.update { it.copy(isWidgetsOpen = true, widgetFocusSlot = slot) }
        refreshWidgetProvidersAsync()
      }
      PropAction.EDIT_POSTER -> {
        uiState.update { it.copy(editingPosterPropId = station.id) }
      }
      PropAction.OPEN_SETTINGS -> {
        if (!router.openSystemSettings()) {
          Toast.makeText(this, "Settings unavailable", Toast.LENGTH_SHORT).show()
        }
      }
      PropAction.TOGGLE_LAMP -> {
        val next = router.cycleLampPreset()
        if (spatialRendererAvailable) renderer.setAmbientBoost(next.ambientBoost)
        applyWindowBrightness(next)
        uiState.update {
          it.copy(
            lampPreset = next,
            statusBanner = "Library Lamp: ${next.label}",
          )
        }
      }
      PropAction.LAUNCH_ARRIVAL -> {
        val arrival = router.getArrivalApp(uiState.value.installedApps)
        if (arrival != null) {
          launchAppAndRefresh(arrival)
        } else {
          uiState.update { it.copy(isDrawerOpen = true, statusBanner = "Arrival Tray empty — choose an app") }
        }
      }
      PropAction.LAUNCH_BIOMETRIC_CONFIRMATION -> {
        val matched = router.resolveAppForStation(station, uiState.value.installedApps)
        if (matched != null) {
          router.launchAfterBiometricConfirmation(
            activity = this,
            stationTitle = station.title,
            app = matched,
            onNotice = { msg ->
              uiState.update { it.copy(statusBanner = msg) }
            },
            onLaunched = { ok ->
              refreshFrequentAppsOnly()
              if (!ok) {
                Toast.makeText(this, "Unable to launch ${matched.displayName}", Toast.LENGTH_SHORT).show()
              }
            },
          )
        } else {
          uiState.update { it.copy(stationPendingAppPick = station) }
        }
      }
      PropAction.LAUNCH_HALO_SLOT,
      PropAction.LAUNCH_STATION_APP -> {
        val matched = router.resolveAppForStation(station, uiState.value.installedApps)
        if (matched != null) {
          launchAppWithStationRecord(station, matched)
        } else {
          uiState.update { it.copy(stationPendingAppPick = station) }
        }
      }
    }
  }

  private fun launchAppWithStationRecord(station: StationProp, app: LaunchableApp) {
    if (station.isAiCrystal) {
      router.recordAiPropLaunched(station.id)
      if (spatialRendererAvailable) renderer.setActiveAiPropId(station.id)
    }
    launchAppAndRefresh(app)
  }

  private fun clearPendingWidgetBind() {
    pendingBindAppWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    pendingBindProvider = null
    pendingBindProviderComponent = null
    pendingBindWallSlot = WidgetWallSlot.NONE
  }

  private fun bindWidgetProvider(info: AppWidgetProviderInfo, wallSlot: WidgetWallSlot) {
    if (pendingBindAppWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID ||
      pendingSystemWidgetPickId != AppWidgetManager.INVALID_APPWIDGET_ID
    ) return
    val appWidgetId = widgetPosterStore.allocateAppWidgetId()
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      Toast.makeText(this, "Unable to allocate widget slot", Toast.LENGTH_SHORT).show()
      return
    }
    if (widgetPosterStore.tryBindWidget(appWidgetId, info.provider)) {
      finalizeBoundWidget(appWidgetId, info, wallSlot)
    } else {
      pendingBindAppWidgetId = appWidgetId
      pendingBindProvider = info
      pendingBindProviderComponent = info.provider.flattenToString()
      pendingBindWallSlot = wallSlot
      runCatching {
        bindWidgetConsentLauncher.launch(widgetPosterStore.createBindIntent(appWidgetId, info.provider))
      }.onFailure {
        clearPendingWidgetBind()
        widgetPosterStore.deallocateAppWidgetId(appWidgetId)
        Toast.makeText(this, "Widget permission unavailable", Toast.LENGTH_SHORT).show()
      }
    }
  }

  private fun launchSystemWidgetPicker() {
    if (pendingSystemWidgetPickId != AppWidgetManager.INVALID_APPWIDGET_ID ||
      pendingBindAppWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
    ) return
    val appWidgetId = widgetPosterStore.allocateAppWidgetId()
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
    pendingSystemWidgetPickId = appWidgetId
    pendingSystemWidgetPickWallSlot = uiState.value.widgetFocusSlot ?: WidgetWallSlot.NONE
    runCatching {
      systemWidgetPickLauncher.launch(widgetPosterStore.createSystemPickIntent(appWidgetId))
    }.onFailure {
      pendingSystemWidgetPickId = AppWidgetManager.INVALID_APPWIDGET_ID
      pendingSystemWidgetPickWallSlot = WidgetWallSlot.NONE
      widgetPosterStore.deallocateAppWidgetId(appWidgetId)
      Toast.makeText(this, "System widget picker unavailable", Toast.LENGTH_SHORT).show()
    }
  }

  private fun finalizeBoundWidget(
    appWidgetId: Int,
    info: AppWidgetProviderInfo?,
    wallSlot: WidgetWallSlot,
  ) {
    val item = widgetPosterStore.addAndroidWidget(appWidgetId, info, wallSlot)
    refreshWidgetsState()
    if (info?.configure != null) {
      launchWidgetConfiguration(item)
    }
  }

  private fun launchWidgetConfiguration(item: CustomWidgetItem) {
    val info = widgetPosterStore.getProviderInfo(item.appWidgetId) ?: return
    val configureComp = info.configure ?: return
    val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
      component = configureComp
      putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, item.appWidgetId)
    }
    runCatching {
      configureWidgetLauncher.launch(intent)
    }.onFailure {
      Toast.makeText(this, "Widget has no extra settings", Toast.LENGTH_SHORT).show()
    }
  }

  private fun refreshWidgetsState() {
    uiState.update { it.copy(widgets = widgetPosterStore.getWidgets()) }
    pushWallWidgetsToRenderer()
  }

  private fun pushWallWidgetsToRenderer() {
    val all = widgetPosterStore.getWidgets()
    val bridgeW = all.firstOrNull { it.wallSlot == WidgetWallSlot.BRIDGE_WALL }
    val sanctuaryW = all.firstOrNull { it.wallSlot == WidgetWallSlot.SANCTUARY_WALL }
    val bridgeSnap = bridgeW?.let { w -> wallWidgetSnapshots[w.id]?.let { it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) } }
    val sanctuarySnap = sanctuaryW?.let { w -> wallWidgetSnapshots[w.id]?.let { it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) } }
    if (spatialRendererAvailable) renderer.updateWallWidgets(
      WallWidgetRenderPayload(
        bridgeWidget = bridgeW,
        sanctuaryWidget = sanctuaryW,
        bridgeSnapshot = bridgeSnap,
        sanctuarySnapshot = sanctuarySnap,
      )
    )
  }

  private fun pushWallPostersToRendererAsync() {
    lifecycleScope.launch {
      val items = withContext(Dispatchers.IO) {
        val posters = widgetPosterStore.getPosters()
        listOf(
          "bridge_poster_0" to TextureKind.POSTER_0,
          "studio_poster_0" to TextureKind.POSTER_1,
          "sanctuary_poster_0" to TextureKind.POSTER_2,
        ).map { (propId, texKind) ->
          val cfg = posters[propId] ?: widgetPosterStore.getPoster(propId)
          val bmp = if (cfg.mode == PosterMode.PHOTO) widgetPosterStore.loadPosterBitmap(cfg.photoFileName) else null
          WallPosterRenderItem(texKind, cfg, bmp)
        }
      }
      if (spatialRendererAvailable) renderer.updateWallPosters(items)
    }
  }

  private fun refreshWidgetProvidersAsync() {
    // Package broadcasts and LauncherApps profile callbacks overlap. Collapse bursts
    // into one provider scan plus at most one follow-up if another event arrives mid-scan.
    widgetProvidersRefreshGate.request()
    if (widgetProvidersRefreshJob?.isActive == true) return

    widgetProvidersRefreshJob = lifecycleScope.launch {
      try {
        do {
          widgetProvidersRefreshGate.consume()
          delay(180L)
          val providers = withContext(Dispatchers.IO) {
            widgetPosterStore.getInstalledWidgetProviders()
          }
          if (isFinishing || isDestroyed) return@launch
          uiState.update {
            it.copy(
              widgetProviders = providers,
              widgetHostRevision = it.widgetHostRevision + 1,
            )
          }
        } while (widgetProvidersRefreshGate.hasPending())
      } finally {
        widgetProvidersRefreshJob = null
      }
    }
  }

  private fun launchPhoneWithFeedback() {
    if (!router.launchPhone()) {
      Toast.makeText(this, "No dialer app found on this device", Toast.LENGTH_SHORT).show()
    }
  }

  private fun launchCameraWithFeedback() {
    if (!router.launchCamera(uiState.value.installedApps)) {
      Toast.makeText(this, "No camera app found on this device", Toast.LENGTH_SHORT).show()
    }
  }

  private fun launchAppAndRefresh(app: LaunchableApp) {
    val ok = router.launchApp(app)
    uiState.update { it.copy(isDrawerOpen = false, searchQuery = "") }
    refreshFrequentAppsOnly()
    if (!ok) {
      Toast.makeText(this, "Unable to launch ${app.displayName}", Toast.LENGTH_SHORT).show()
    }
  }

  private fun refreshAppsAndCompoundAsync() {
    // LauncherApps and package broadcasts can report the same install/change several
    // times. Keep one catalog scan in flight and collapse bursts into one follow-up.
    appsRefreshGate.request()
    if (appsRefreshJob?.isActive == true) return

    appsRefreshJob = lifecycleScope.launch {
      try {
        do {
          appsRefreshGate.consume()
          delay(180L)
          val worldSnapshot = world
          val (apps, frequent, sockets) = withContext(Dispatchers.IO) {
            val queried = router.queryInstalledApps()
            router.syncWithInstalledApps(queried)
            val freq = router.computeFrequentApps(queried, limit = 6)
            val dynSockets = router.buildDynamicSockets(worldSnapshot, queried)
            Triple(queried, freq, dynSockets)
          }

          // A customization update may replace the world while the package scan runs.
          // Discard that mixed-generation result and rebuild against the current world.
          if (world !== worldSnapshot) {
            appsRefreshGate.request()
            continue
          }

          val bindings = router.getBindings()
          val activeStations = worldSnapshot.stations + sockets
          val appToStation = computeAppToStationMap(activeStations, apps)
          val zoneCounts = computeZoneAppCounts(activeStations, apps)
          uiState.update {
            it.copy(
              installedApps = apps,
              frequentApps = frequent,
              stationBindings = bindings,
              activeStations = activeStations,
              appToStationMap = appToStation,
              zoneAppCounts = zoneCounts,
            )
          }
          pushHaloAndSocketsToRenderer(frequent, apps, bindings, sockets, zoneCounts)
          refreshAlertStationGlows()
        } while (appsRefreshGate.hasPending())
      } finally {
        appsRefreshJob = null
      }
    }
  }

  private fun refreshFrequentAppsOnly() {
    val apps = uiState.value.installedApps
    val frequent = router.computeFrequentApps(apps, limit = 6)
    val appToStation = computeAppToStationMap(uiState.value.activeStations, apps)
    val zoneCounts = computeZoneAppCounts(uiState.value.activeStations, apps)
    uiState.update {
      it.copy(
        frequentApps = frequent,
        appToStationMap = appToStation,
        zoneAppCounts = zoneCounts,
      )
    }
    val sockets = uiState.value.activeStations.filter { it.isDynamicSocket }
    pushHaloAndSocketsToRenderer(frequent, apps, uiState.value.stationBindings, sockets, zoneCounts)
    refreshAlertStationGlows()
  }

  private fun applyWorldCustomizationsUpdate() {
    val nextCustomizations = customizationStore.getRoomCustomizations()
    world = baseWorld.applyCustomizations(nextCustomizations)
    if (spatialRendererAvailable) renderer.updateWorldGeometry(world)
    val currentZoneId = uiState.value.currentZone?.id
    val updatedCurrentZone = world.zones.firstOrNull { it.id == currentZoneId } ?: world.zones.firstOrNull()
    val existingSockets = uiState.value.activeStations.filter { it.isDynamicSocket }
    val updatedStations = world.stations + existingSockets
    val zoneCounts = computeZoneAppCounts(updatedStations, uiState.value.installedApps)
    uiState.update {
      it.copy(
        worldCustomizations = nextCustomizations,
        currentZone = updatedCurrentZone,
        activeStations = updatedStations,
        appToStationMap = computeAppToStationMap(updatedStations, it.installedApps),
        zoneAppCounts = zoneCounts,
      )
    }
    pushHaloAndSocketsToRenderer(
      frequent = uiState.value.frequentApps,
      installed = uiState.value.installedApps,
      bindings = uiState.value.stationBindings,
      sockets = existingSockets,
      zoneCounts = zoneCounts,
    )
  }

  private fun computeZoneAppCounts(
    stations: List<StationProp>,
    apps: List<LaunchableApp>,
  ): Map<String, Int> {
    val perZoneKeys = HashMap<String, HashSet<String>>()
    for (st in stations) {
      if (st.action != PropAction.LAUNCH_STATION_APP &&
        st.action != PropAction.LAUNCH_BIOMETRIC_CONFIRMATION &&
        st.action != PropAction.LAUNCH_HALO_SLOT
      ) continue
      val app = router.resolveAppForStation(st, apps) ?: continue
      perZoneKeys.getOrPut(st.zoneId) { HashSet() }.add(app.key)
    }
    return perZoneKeys.mapValues { it.value.size }
  }

  private fun computeAppToStationMap(
    stations: List<StationProp>,
    apps: List<LaunchableApp>,
  ): Map<String, StationProp> {
    if (apps.isEmpty() || stations.isEmpty()) return emptyMap()
    val result = LinkedHashMap<String, StationProp>()
    for (st in stations) {
      if (st.action != PropAction.LAUNCH_STATION_APP &&
        st.action != PropAction.LAUNCH_BIOMETRIC_CONFIRMATION &&
        st.action != PropAction.LAUNCH_HALO_SLOT
      ) continue
      val app = router.resolveAppForStation(st, apps) ?: continue
      result.putIfAbsent(app.key, st)
    }
    return result
  }

  private fun isSystemAudioPlaying(): Boolean {
    return runCatching {
      val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        audioManager.isMusicActive || audioManager.activePlaybackConfigurations.isNotEmpty()
      } else {
        audioManager.isMusicActive
      }
    }.getOrDefault(false)
  }

  private fun syncAudioPlaybackState() {
    val playing = isSystemAudioPlaying()
    if (spatialRendererAvailable) renderer.setAudioPlaying(playing)
    if (playing != lastMusicPlaying) {
      lastMusicPlaying = playing
      refreshAlertStationGlows()
    }
  }

  private fun refreshAlertStationGlows() {
    val activePkgs = ActiveNotificationRegistry.activePackages.value
    val musicPlaying = isSystemAudioPlaying()
    if (spatialRendererAvailable) renderer.setAudioPlaying(musicPlaying)
    lastMusicPlaying = musicPlaying

    val installed = uiState.value.installedApps
    val stations = uiState.value.activeStations.ifEmpty { world.stations }
    val alertIds = HashSet<String>()
    for (st in stations) {
      if (musicPlaying && (st.id == "arena_jukebox" || st.id == "studio_media_player")) {
        alertIds.add(st.id)
        continue
      }
      if (activePkgs.isNotEmpty()) {
        val resolvedPkg = router.resolveAppForStation(st, installed)?.packageName
        if (resolvedPkg != null && activePkgs.contains(resolvedPkg)) {
          alertIds.add(st.id)
        }
      }
    }
    if (spatialRendererAvailable) renderer.setActiveAlertStationIds(alertIds)
    uiState.update {
      it.copy(
        activeAlertStationIds = alertIds,
        activeAlertPackages = activePkgs,
      )
    }
    if (::glTextureView.isInitialized) {
      glTextureView.requestWake()
    }
  }

  private fun pushHaloAndSocketsToRenderer(
    frequent: List<LaunchableApp> = uiState.value.frequentApps,
    installed: List<LaunchableApp> = uiState.value.installedApps,
    bindings: Map<String, String> = uiState.value.stationBindings,
    sockets: List<StationProp> = uiState.value.activeStations.filter { it.isDynamicSocket },
    zoneCounts: Map<String, Int> = uiState.value.zoneAppCounts,
    loadMissingIcons: Boolean = true,
  ) {
    val sceneIconTargets = LinkedHashMap<String, LaunchableApp>()
    fun trackSceneIcon(app: LaunchableApp?) {
      if (app != null) sceneIconTargets.putIfAbsent(app.key, app)
    }
    val slotColors = intArrayOf(
      0xFFE2A84B.toInt(),
      0xFF4BB6B8.toInt(),
      0xFFD9794A.toInt(),
      0xFF70967B.toInt(),
    )
    val byKey = installed.associateBy { it.key }
    val byPkg = installed.associateBy { it.packageName }
    val haloSlots = List(4) { idx ->
      val boundKey = bindings["bridge_halo_$idx"]
      val boundApp = boundKey?.let { byKey[it] ?: byPkg[it] }
      val app = boundApp ?: frequent.getOrNull(idx)
      trackSceneIcon(app)
      HaloVisualSlot(
        appName = app?.label,
        iconBitmap = app?.rawIconBitmap,
        accentColor = slotColors[idx],
      )
    }
    if (spatialRendererAvailable) renderer.updateHaloSlots(haloSlots)

    val arrival = router.getArrivalApp(installed)
    trackSceneIcon(arrival)
    if (spatialRendererAvailable) renderer.updateArrivalTray(
      ArrivalVisualPayload(
        appName = arrival?.label,
        iconBitmap = arrival?.rawIconBitmap,
      )
    )

    val socketVisuals = sockets.mapNotNull { sock ->
      val app = router.resolveAppForStation(sock, installed) ?: return@mapNotNull null
      trackSceneIcon(app)
      val accent = when (sock.zoneId) {
        "aicore" -> 0xFF4BB6B8.toInt()
        "foundry" -> 0xFFE2A84B.toInt()
        "studio" -> 0xFFD9794A.toInt()
        "sanctuary" -> 0xFF70967B.toInt()
        "vault" -> 0xFFE2A84B.toInt()
        "arena" -> 0xFFDF6B52.toInt()
        else -> 0xFFE2A84B.toInt()
      }
      SocketVisualSlot(
        socketPropId = sock.id,
        appName = app.label,
        iconBitmap = app.rawIconBitmap,
        accentColor = accent,
      )
    }
    if (spatialRendererAvailable) renderer.updateDynamicSockets(sockets, socketVisuals)

    val aiCrystalVisuals = world.stations
      .filter { it.isAiCrystal }
      .map { crystal ->
        val resolvedApp = router.resolveAppForStation(crystal, installed)
        trackSceneIcon(resolvedApp)
        AiCrystalVisualSlot(
          propId = crystal.id,
          displayTitle = resolvedApp?.label ?: crystal.title,
          iconBitmap = resolvedApp?.rawIconBitmap,
          accentColor = crystal.accentColor,
          isWorkProfile = crystal.preferWorkProfile == true || resolvedApp?.isWorkProfile == true,
        )
      }
    if (spatialRendererAvailable) renderer.updateAiCrystals(aiCrystalVisuals)

    // Scene props need only a small subset of installed-app icons. Decode those lazily
    // off the UI thread, then submit a second payload with real icons when ready.
    if (loadMissingIcons && sceneIconTargets.values.any { it.rawIconBitmap == null }) {
      val requestGeneration = ++sceneIconLoadGeneration
      sceneIconLoadJob?.cancel()
      val targets = sceneIconTargets.values.filter { it.rawIconBitmap == null }
      sceneIconLoadJob = lifecycleScope.launch {
        val loaded = withContext(Dispatchers.IO) {
          targets.mapNotNull { app ->
            router.loadAppIconBitmap(app)?.let { app.key to it }
          }.toMap()
        }
        if (requestGeneration != sceneIconLoadGeneration || loaded.isEmpty()) return@launch
        val installedWithIcons = installed.map { app ->
          loaded[app.key]?.let { app.copy(rawIconBitmap = it) } ?: app
        }
        val byKeyWithIcons = installedWithIcons.associateBy { it.key }
        val frequentWithIcons = frequent.map { byKeyWithIcons[it.key] ?: it }
        pushHaloAndSocketsToRenderer(
          frequent = frequentWithIcons,
          installed = installedWithIcons,
          bindings = bindings,
          sockets = sockets,
          zoneCounts = zoneCounts,
          loadMissingIcons = false,
        )
      }
    }

    val zonesById = world.zones.associateBy { it.id }
    val doorBadges = listOf(
      "bridge" to TextureKind.DOOR_BRIDGE,
      "arena" to TextureKind.DOOR_GARAGE,
      "aicore" to TextureKind.DOOR_AI,
      "sanctuary" to TextureKind.DOOR_LIBRARY,
      "foundry" to TextureKind.DOOR_WORKSHOP,
      "studio" to TextureKind.DOOR_STUDIO,
      "vault" to TextureKind.DOOR_VAULT,
    ).mapNotNull { (zoneId, texKind) ->
      val zone = zonesById[zoneId] ?: return@mapNotNull null
      DoorBadgePayload(
        textureKind = texKind,
        roomName = zone.compactLabel,
        subtitle = RoomThemeArchetype.forZone(zoneId).doorSubtitle,
        accentColor = zone.accentColor,
        appCount = zoneCounts[zoneId] ?: 0,
      )
    }
    if (spatialRendererAvailable) renderer.updateDoorBadges(doorBadges)
  }

  private fun pushTelemetryToRendererAsync() {
    lifecycleScope.launch {
      val snapshot = withContext(Dispatchers.IO) {
        router.readTelemetrySnapshot()
      }
      if (spatialRendererAvailable) renderer.updateTelemetry(snapshot)
      uiState.update { it.copy(telemetry = snapshot) }
      if (::glTextureView.isInitialized) {
        glTextureView.requestWake()
      }
    }
  }

  private fun syncPowerAndThermalState() {
    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
    val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val powerSave = pm?.isPowerSaveMode == true
    val animatorZero = runCatching {
      Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

    val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      when (pm?.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> ThermalStatus.NONE
        PowerManager.THERMAL_STATUS_LIGHT -> ThermalStatus.LIGHT
        PowerManager.THERMAL_STATUS_MODERATE -> ThermalStatus.MODERATE
        PowerManager.THERMAL_STATUS_SEVERE -> ThermalStatus.SEVERE
        PowerManager.THERMAL_STATUS_CRITICAL -> ThermalStatus.CRITICAL
        PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalStatus.EMERGENCY
        PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalStatus.SHUTDOWN
        else -> ThermalStatus.UNKNOWN
      }
    } else {
      ThermalStatus.UNKNOWN
    }

    val thermalLabel = when (thermalStatus) {
      ThermalStatus.SEVERE,
      ThermalStatus.CRITICAL,
      ThermalStatus.EMERGENCY,
      ThermalStatus.SHUTDOWN -> "THERMAL ECO"
      ThermalStatus.MODERATE -> "WARM"
      else -> null
    }

    val profile = DeviceCapabilityProfile(
      apiLevel = Build.VERSION.SDK_INT,
      // The production view requests an OpenGL ES 3 context; a failed renderer is
      // handled separately by the existing 2D fallback path.
      supportsGles3 = true,
      // Read by GLAtelierRenderer on the active ES3 context; null until that context exists.
      maxTextureSize = if (::renderer.isInitialized) renderer.getMaxTextureSize() else null,
      memoryClassMb = activityManager?.memoryClass,
      isLowRamDevice = activityManager?.isLowRamDevice,
      refreshRateHz = runCatching { windowManager.defaultDisplay.refreshRate }.getOrNull(),
      rendererHealthy = spatialRendererAvailable,
      thermalStatus = thermalStatus,
      powerSaveEnabled = powerSave,
    )
    val textureLimitBecameAvailable =
      lastQualityProfile.maxTextureSize == null && profile.maxTextureSize != null
    lastQualityProfile = profile
    if (!hasQualityBaseline || (textureLimitBecameAvailable && !hasReceivedFrameQualityObservation)) {
      adaptiveQualityBase = QualityPolicy.initialPreset(profile.copy(
        thermalStatus = ThermalStatus.NONE,
        powerSaveEnabled = false,
      ))
      adaptiveQualityCurrent = adaptiveQualityBase
      hasQualityBaseline = true
    }
    val decision = QualityPolicy.decide(
      profile = profile,
      preference = QualityPreference.AUTO,
      current = adaptiveQualityCurrent,
    )
    adaptiveQualityCurrent = decision.preset
    if (::renderer.isInitialized && spatialRendererAvailable) {
      renderer.setQualityPreset(decision.preset)
    }

    val thermalThrottled = thermalLabel == "THERMAL ECO" || animatorZero
    uiState.update {
      it.copy(
        powerSaveActive = powerSave,
        thermalWarningLabel = thermalLabel,
      )
    }
    if (::glTextureView.isInitialized) {
      glTextureView.setPowerSaveOrThermal(
        isPowerSave = powerSave,
        isThermalThrottled = thermalThrottled,
        isReducedBackdrop = uiState.value.viewMode == HomeViewMode.EASY_HOME,
      )
    }
  }

  private fun applyFrameQualityObservation(observation: QualityObservation) {
    if (!isForegroundResumed || !spatialRendererAvailable || !::renderer.isInitialized) return
    hasReceivedFrameQualityObservation = true
    val decision = QualityPolicy.decide(
      profile = lastQualityProfile,
      preference = QualityPreference.AUTO,
      current = adaptiveQualityCurrent,
      observation = observation,
    )
    if (decision.preset != adaptiveQualityCurrent) {
      adaptiveQualityCurrent = decision.preset
      renderer.setQualityPreset(decision.preset)
    }
  }

  private fun applyWindowBrightness(preset: LampPreset) {
    val lp = window.attributes
    lp.screenBrightness = preset.windowBrightness
    window.attributes = lp
  }

  private fun registerReceivers() {
    if (!receiversRegistered) {
      val pkgFilter = IntentFilter().apply {
        addAction(Intent.ACTION_PACKAGE_ADDED)
        addAction(Intent.ACTION_PACKAGE_REMOVED)
        addAction(Intent.ACTION_PACKAGE_CHANGED)
        addDataScheme("package")
      }
      ContextCompat.registerReceiver(
        this,
        packageReceiver,
        pkgFilter,
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )

      val sysFilter = IntentFilter().apply {
        addAction(Intent.ACTION_BATTERY_CHANGED)
        addAction(Intent.ACTION_TIME_TICK)
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
      }
      ContextCompat.registerReceiver(
        this,
        telemetryReceiver,
        sysFilter,
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      receiversRegistered = true
    }

    if (!launcherAppsCallbackRegistered) {
      val la = getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
      if (la != null) {
        runCatching {
          la.registerCallback(launcherAppsCallback)
          launcherAppsCallbackRegistered = true
        }
      }
    }

    if (!audioPlaybackCallbackRegistered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      val cb = audioPlaybackCallback as? AudioManager.AudioPlaybackCallback
      if (audioManager != null && cb != null) {
        runCatching {
          audioManager.registerAudioPlaybackCallback(cb, mainHandler)
          audioPlaybackCallbackRegistered = true
        }
      }
    }

    if (!thermalListenerRegistered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
      val listener = thermalStatusListener as? PowerManager.OnThermalStatusChangedListener
      if (pm != null && listener != null) {
        runCatching {
          pm.addThermalStatusListener(listener)
          thermalListenerRegistered = true
        }
      }
    }
    syncAudioPlaybackState()
  }

  private fun unregisterReceivers() {
    if (receiversRegistered) {
      runCatching { unregisterReceiver(packageReceiver) }
      runCatching { unregisterReceiver(telemetryReceiver) }
      receiversRegistered = false
    }
    if (launcherAppsCallbackRegistered) {
      val la = getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
      runCatching { la?.unregisterCallback(launcherAppsCallback) }
      launcherAppsCallbackRegistered = false
    }
    if (audioPlaybackCallbackRegistered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      val cb = audioPlaybackCallback as? AudioManager.AudioPlaybackCallback
      if (audioManager != null && cb != null) {
        runCatching { audioManager.unregisterAudioPlaybackCallback(cb) }
      }
      audioPlaybackCallbackRegistered = false
    }
    if (thermalListenerRegistered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
      val listener = thermalStatusListener as? PowerManager.OnThermalStatusChangedListener
      if (pm != null && listener != null) {
        runCatching { pm.removeThermalStatusListener(listener) }
      }
      thermalListenerRegistered = false
    }
  }
}

object HomePressPolicy {
  const val DOUBLE_TAP_WINDOW_MS = 900L

  fun shouldResetToDeck(
    wasAlreadyForeground: Boolean,
    lastHomeElapsedMs: Long,
    nowElapsedMs: Long,
  ): Boolean {
    if (!wasAlreadyForeground || lastHomeElapsedMs < 0L) return false
    val delta = nowElapsedMs - lastHomeElapsedMs
    return delta in 0L..DOUBLE_TAP_WINDOW_MS
  }
}


### Renderer cleanup CI #289 — test fixture correction

- Commit `5b734d788927efe4eb0560dbe14ede3d98f02d18` compiled successfully, but unit tests reported **101 passed, 1 failed**. The new release test called `AtelierWorldConfig.parse()` under the plain JVM runner; Android's `org.json.JSONObject` methods are intentionally unmocked there. This was a test-fixture defect, not a renderer assertion failure.
- The fixture is being replaced with a minimal in-memory `AtelierWorld` / `ZoneConfig`, avoiding Android JSON APIs. The review also caught two production hardening items before accepting the batch: preserve deferred SurfaceTexture release in the GL thread's `finally`, and serialize late payload/callback writes against the terminal cleanup handoff.
- The run is classified as a unit-test fixture failure. No APK build or instrumentation result was produced. Gate 2 remains open.


### Renderer cleanup CI #290 — Robolectric fixture requirement

- CI #290 compiled the updated renderer and test, then reported **101 passed, 1 failed**. The new test now uses a plain JVM runner, but constructing `GLAtelierRenderer` constructs `DynamicTextureAtlas`, whose Android `Paint` initialization requires framework shadows. The exact failure was `Method setStyle in android.graphics.Paint not mocked`.
- The test now runs under the repository's existing Robolectric test infrastructure (SDK 36). The failure is a test-runner configuration issue, not evidence of a renderer cleanup defect. APK builds and instrumentation were skipped because the unit-test task failed.
- Next verification: rerun unit tests, then APK builds and Android 15 lifecycle instrumentation. Gate 2 remains open.
