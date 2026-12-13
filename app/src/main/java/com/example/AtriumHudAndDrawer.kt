package com.example

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.ConcreteObsidian
import com.example.ui.theme.CopperPrimary
import com.example.ui.theme.CyanConduit
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.SteelElevated
import com.example.ui.theme.SteelOutline
import com.example.ui.theme.TitaniumInk
import com.example.ui.theme.TitaniumMuted
import kotlin.math.hypot

data class AtriumUiState(
  val currentZone: ZoneConfig? = null,
  val targetedStation: StationProp? = null,
  val targetedStationResolvedName: String? = null,
  val activeStations: List<StationProp> = emptyList(),
  val isRoomDockOpen: Boolean = false,
  val isRoomCustomizerOpen: Boolean = false,
  val customizingZoneId: String? = null,
  val isDrawerOpen: Boolean = false,
  val isWidgetsOpen: Boolean = false,
  val widgetFocusSlot: WidgetWallSlot? = null,
  val editingPosterPropId: String? = null,
  val searchQuery: String = "",
  val installedApps: List<LaunchableApp> = emptyList(),
  val frequentApps: List<LaunchableApp> = emptyList(),
  val stationBindings: Map<String, String> = emptyMap(),
  val appToStationMap: Map<String, StationProp> = emptyMap(),
  val activeAlertStationIds: Set<String> = emptySet(),
  val widgets: List<CustomWidgetItem> = emptyList(),
  val widgetProviders: List<AppWidgetProviderInfo> = emptyList(),
  val wallPosters: Map<String, WallPosterConfig> = emptyMap(),
  val appPendingStationBind: LaunchableApp? = null,
  val stationPendingAppPick: StationProp? = null,
  val lampPreset: LampPreset = LampPreset.BALANCED,
  val skyMoodPreset: SkyMoodPreset = SkyMoodPreset.AUTO,
  val worldCustomizations: Map<String, RoomCustomization> = emptyMap(),
  val savedVistas: List<CameraVista> = emptyList(),
  val notificationAccessGranted: Boolean = false,
  val statusBanner: String? = null,
  val playerX: Float = 0f,
  val playerZ: Float = 2.55f,
  val playerYawDeg: Float = 0f,
  val playerPitchDeg: Float = -6f,
  val eyeHeight: Float = AtelierWorldConfig.EYE_HEIGHT,
  val autoLevelPitch: Boolean = true,
  val isEyeLevelPanelOpen: Boolean = false,
  val zoneAppCounts: Map<String, Int> = emptyMap(),
)

@Composable
fun AtriumOverlay(
  state: AtriumUiState,
  world: AtelierWorld,
  onMoveInput: (strafe: Float, forward: Float) -> Unit,
  onLookDelta: (yawDeg: Float, pitchDeg: Float) -> Unit,
  onSurfaceTap: (x: Float, y: Float) -> Unit,
  onInspectAt: (x: Float, y: Float) -> Unit = { _, _ -> },
  onInspectStation: (StationProp) -> Unit = {},
  onCycleRoomStation: (Int) -> Unit = {},
  onVisitStation: (StationProp) -> Unit = {},
  onQuickCamera: () -> Unit,
  onResetSpawn: () -> Unit,
  onOpenRoomDock: () -> Unit = {},
  onCloseRoomDock: () -> Unit = {},
  onOpenDrawer: () -> Unit,
  onCloseDrawer: () -> Unit,
  onOpenWidgets: (WidgetWallSlot?) -> Unit = {},
  onCloseWidgets: () -> Unit = {},
  onOpenPosterEditor: (String) -> Unit = {},
  onClosePosterEditor: () -> Unit = {},
  onSavePoster: (WallPosterConfig) -> Unit = {},
  onPickPosterPhoto: (String) -> Unit = {},
  loadPosterPhotoBitmap: (String?) -> Bitmap? = { null },
  createHostView: (CustomWidgetItem) -> AppWidgetHostView? = { null },
  onWidgetSnapshotCaptured: (CustomWidgetItem, Bitmap) -> Unit = { _, _ -> },
  onAddSystemWidgetPicker: () -> Unit = {},
  onPickWidgetProvider: (AppWidgetProviderInfo, WidgetWallSlot) -> Unit = { _, _ -> },
  onAddSmartWidget: (WidgetKind, WidgetWallSlot) -> Unit = { _, _ -> },
  onUpdateWidget: (CustomWidgetItem) -> Unit = {},
  onConfigureAndroidWidget: (CustomWidgetItem) -> Unit = {},
  onRemoveWidget: (CustomWidgetItem) -> Unit = {},
  onSearchChange: (String) -> Unit,
  onLaunchApp: (LaunchableApp) -> Unit,
  onStartBindAppToStation: (LaunchableApp) -> Unit,
  onConfirmBindAppToStation: (StationProp, LaunchableApp) -> Unit,
  onDismissBindSheet: () -> Unit,
  onPickAppForStation: (StationProp, LaunchableApp) -> Unit,
  onDismissStationPicker: () -> Unit,
  onTogglePinApp: (LaunchableApp) -> Unit,
  onWalkToZone: (ZoneConfig) -> Unit = {},
  onTravelToZone: (ZoneConfig, Boolean) -> Unit = { zone, _ -> onWalkToZone(zone) },
  onSelectVista: (CameraVista) -> Unit = {},
  onSaveVista: () -> Unit = {},
  onDeleteVista: (CameraVista) -> Unit = {},
  onOpenRoomCustomizer: (String?) -> Unit = {},
  onCloseRoomCustomizer: () -> Unit = {},
  onSaveRoomCustomization: (RoomCustomization) -> Unit = {},
  onResetRoomCustomization: (String) -> Unit = {},
  onSelectSkyMood: (SkyMoodPreset) -> Unit = {},
  onCycleSkyMood: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onOpenNotificationAccess: () -> Unit = {},
  onToggleEyeLevelPanel: () -> Unit = {},
  onEyeHeightChange: (Float) -> Unit = {},
  onToggleAutoLevelPitch: () -> Unit = {},
  isPinned: (String) -> Boolean,
) {
  val view = LocalView.current
  val density = LocalDensity.current
  val tapSlopPx = with(density) { 12.dp.toPx() }
  val targetSwipePx = with(density) { 28.dp.toPx() }
  val twoFingerSwipeUpPx = with(density) { 60.dp.toPx() }

  val secondaryModalOpen = state.isDrawerOpen ||
    state.isWidgetsOpen ||
    state.isRoomCustomizerOpen ||
    state.editingPosterPropId != null ||
    state.appPendingStationBind != null ||
    state.stationPendingAppPick != null
  val modalOpen = secondaryModalOpen || state.isRoomDockOpen

  Box(modifier = Modifier.fillMaxSize()) {
    // Split Pure 3D Touch Surfaces: Top 72% = 360° Look + Prop Tap | Bottom 28% = 4-Way Cardinal Motion
    Column(modifier = Modifier.fillMaxSize()) {
      Box(
        modifier = Modifier
          .weight(0.72f)
          .fillMaxWidth()
          .testTag("navigation_touch_surface")
          .pointerInput(modalOpen) {
            if (modalOpen) return@pointerInput
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val downPos = down.position
              val downTime = System.currentTimeMillis()

              var lastPos = downPos
              var maxMove = 0f
              var isTwoFingerGesture = false
              var twoFingerStartAvgY = 0f
              var drawerTriggered = false

              while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                  event.changes.forEach { it.consume() }
                  break
                }

                if (pressed.size >= 2) {
                  val avgY = pressed.map { it.position.y }.average().toFloat()
                  if (!isTwoFingerGesture) {
                    isTwoFingerGesture = true
                    twoFingerStartAvgY = avgY
                  } else if (!drawerTriggered && (twoFingerStartAvgY - avgY) > twoFingerSwipeUpPx) {
                    drawerTriggered = true
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onOpenDrawer()
                    event.changes.forEach { it.consume() }
                    break
                  }
                  event.changes.forEach { it.consume() }
                  continue
                }

                if (isTwoFingerGesture) {
                  event.changes.forEach { it.consume() }
                  continue
                }

                val change = pressed.firstOrNull { it.id == down.id } ?: break
                if (change.positionChanged()) {
                  val cur = change.position
                  val totalDx = cur.x - downPos.x
                  val totalDy = cur.y - downPos.y
                  maxMove = maxOf(maxMove, hypot(totalDx, totalDy))

                  val dx = cur.x - lastPos.x
                  val dy = cur.y - lastPos.y
                  // Drag-world on both axes: swipe right pans scene right (yaw left), swipe down tilts camera up
                  onLookDelta(-dx * 0.24f, dy * 0.20f)
                  lastPos = cur
                  change.consume()
                }
              }

              val elapsed = System.currentTimeMillis() - downTime
              if (!drawerTriggered && !isTwoFingerGesture && maxMove < tapSlopPx) {
                if (elapsed >= 360L) {
                  view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                  onInspectAt(downPos.x, downPos.y)
                } else {
                  view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                  onSurfaceTap(downPos.x, downPos.y)
                }
              }
            }
          },
      )

      if (!modalOpen) {
        BottomMotionZone(
          onMoveInput = onMoveInput,
          onTapAt = onSurfaceTap,
          modifier = Modifier
            .weight(0.28f)
            .fillMaxWidth(),
        )
      } else {
        Spacer(
          modifier = Modifier
            .weight(0.28f)
            .fillMaxWidth(),
        )
      }
    }

    // Center subtle reticle
    if (!modalOpen) {
      Box(
        modifier = Modifier
          .align(Alignment.Center)
          .size(if (state.targetedStation != null) 12.dp else 7.dp)
          .clip(CircleShape)
          .background(
            if (state.targetedStation != null) CyanConduit.copy(alpha = 0.92f)
            else TitaniumInk.copy(alpha = 0.55f)
          )
          .border(
            width = 1.5.dp,
            color = ConcreteObsidian.copy(alpha = 0.8f),
            shape = CircleShape,
          )
      )
    }

    // Floating Diegetic Gaze Label (tap to snap/inspect desk, swipe left/right to step room carousel)
    AnimatedVisibility(
      visible = !modalOpen && state.targetedStation != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.Center)
        .padding(bottom = 84.dp),
    ) {
      val station = state.targetedStation
      if (station != null) {
        val hasAlert = state.activeAlertStationIds.contains(station.id)
        val label = buildString {
          append(station.title)
          val resolved = state.targetedStationResolvedName
          when (station.action) {
            PropAction.OPEN_DOOR -> append(" — Tap door to enter")
            PropAction.CYCLE_WEATHER -> append(" — ${resolved ?: "Tap to cycle weather"}")
            PropAction.OPEN_DRAWER -> append(" — All Apps Logbook")
            PropAction.LAUNCH_HALO_SLOT -> {
              if (!resolved.isNullOrBlank()) {
                append(" — ")
                append(resolved)
                append(" (Hold to swap)")
              } else {
                append(" — Hold to assign")
              }
            }
            else -> {
              if (!resolved.isNullOrBlank()) {
                append(" — ")
                append(resolved)
              } else if (station.action == PropAction.LAUNCH_STATION_APP ||
                station.action == PropAction.LAUNCH_BIOMETRIC_SAFE
              ) {
                append(" — Tap to assign")
              }
            }
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = ConcreteObsidian.copy(alpha = 0.88f),
          border = BorderStroke(
            1.dp,
            when {
              hasAlert -> AmberGlow.copy(alpha = 0.92f)
              station.action == PropAction.LAUNCH_BIOMETRIC_SAFE -> AmberGlow.copy(alpha = 0.8f)
              else -> CyanConduit.copy(alpha = 0.72f)
            },
          ),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .pointerInput(station.id) {
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                var maxMove = 0f
                var swiped = false
                down.consume()
                while (true) {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id }
                  if (change == null || !change.pressed) {
                    event.changes.forEach { it.consume() }
                    break
                  }
                  if (change.positionChanged()) {
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    maxMove = maxOf(maxMove, hypot(dx, dy))
                    if (!swiped && kotlin.math.abs(dx) > targetSwipePx && kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                      swiped = true
                      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                      onCycleRoomStation(if (dx > 0f) 1 else -1)
                      change.consume()
                      break
                    }
                    change.consume()
                  }
                }
                if (!swiped && maxMove < tapSlopPx) {
                  view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                  onInspectStation(station)
                }
              }
            }
            .testTag("diegetic_target_label"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (hasAlert) {
              Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = "Active alert or playback",
                tint = AmberGlow,
                modifier = Modifier.size(14.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
            } else if (station.action == PropAction.LAUNCH_BIOMETRIC_SAFE) {
              Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = AmberGlow,
                modifier = Modifier.size(14.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
              text = label,
              style = MaterialTheme.typography.titleSmall,
              color = TitaniumInk,
            )
          }
        }
      }
    }

    // Transient Status Toast Banner (top-center so center reticle & bottom motion zone stay clear)
    AnimatedVisibility(
      visible = state.statusBanner != null && !secondaryModalOpen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(top = 14.dp),
    ) {
      state.statusBanner?.let { msg ->
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = GunmetalSurface.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, CyanConduit.copy(alpha = 0.75f)),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.bodyMedium,
            color = TitaniumInk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          )
        }
      }
    }

    // Pure Bottom Curve Swipe-Up Handle (Zero HUD Buttons on Main Viewport)
    if (!modalOpen) {
      BottomCurveHandle(
        onOpenDock = {
          onMoveInput(0f, 0f)
          onOpenRoomDock()
        },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(bottom = 6.dp),
      )
    }

    // Swipe-Up Horizontal Room Teleporter & Utility Dock
    if (state.isRoomDockOpen && !secondaryModalOpen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(ConcreteObsidian.copy(alpha = 0.42f))
          .clickable(onClick = onCloseRoomDock)
          .testTag("room_dock_scrim"),
      )
    }
    AnimatedVisibility(
      visible = state.isRoomDockOpen && !secondaryModalOpen,
      enter = slideInVertically(
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        initialOffsetY = { it },
      ) + fadeIn(),
      exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      RoomTeleportDock(
        zones = world.zones,
        currentZone = state.currentZone,
        eyeHeight = state.eyeHeight,
        autoLevelPitch = state.autoLevelPitch,
        isEyeLevelPanelOpen = state.isEyeLevelPanelOpen,
        savedVistas = state.savedVistas,
        skyMoodPreset = state.skyMoodPreset,
        currentTargetedStation = state.targetedStation,
        zoneAppCounts = state.zoneAppCounts,
        onSelectRoom = { zone ->
          onTravelToZone(zone, true)
          onCloseRoomDock()
        },
        onSelectVista = { vista ->
          onSelectVista(vista)
          onCloseRoomDock()
        },
        onSaveVista = onSaveVista,
        onDeleteVista = onDeleteVista,
        onOpenRoomCustomizer = {
          onCloseRoomDock()
          onOpenRoomCustomizer(state.currentZone?.id)
        },
        onOpenSettings = {
          onCloseRoomDock()
          onOpenSettings()
        },
        onCycleSkyMood = onCycleSkyMood,
        onCycleRoomStation = onCycleRoomStation,
        onQuickCamera = {
          onCloseRoomDock()
          onQuickCamera()
        },
        onOpenDrawer = {
          onCloseRoomDock()
          onOpenDrawer()
        },
        onOpenWidgets = {
          onCloseRoomDock()
          onOpenWidgets(null)
        },
        onOpenWallArt = {
          val defaultPoster = when (state.currentZone?.id) {
            "sanctuary" -> "sanctuary_poster_0"
            "studio" -> "studio_poster_0"
            else -> "bridge_poster_0"
          }
          onCloseRoomDock()
          onOpenPosterEditor(defaultPoster)
        },
        onResetSpawn = {
          onCloseRoomDock()
          onResetSpawn()
        },
        onToggleEyeLevelPanel = onToggleEyeLevelPanel,
        onEyeHeightChange = onEyeHeightChange,
        onToggleAutoLevelPitch = onToggleAutoLevelPitch,
        onClose = onCloseRoomDock,
      )
    }

    // Translucent 2D App Matrix Drawer with dismissible scrim
    if (state.isDrawerOpen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(ConcreteObsidian.copy(alpha = 0.55f))
          .clickable(onClick = onCloseDrawer)
      )
    }
    AnimatedVisibility(
      visible = state.isDrawerOpen,
      enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
      exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      AppDrawerSheet(
        state = state,
        world = world,
        onClose = onCloseDrawer,
        onSearchChange = onSearchChange,
        onLaunchApp = onLaunchApp,
        onVisitStation = { station ->
          onCloseDrawer()
          onVisitStation(station)
        },
        onLongPressApp = onStartBindAppToStation,
        onTogglePinApp = onTogglePinApp,
        isPinned = isPinned,
      )
    }

    // Per-Room & Global Atmosphere Customizer Sheet
    if (state.isRoomCustomizerOpen) {
      RoomCustomizerSheet(
        zones = world.zones,
        initialZoneId = state.customizingZoneId ?: state.currentZone?.id ?: "bridge",
        customizations = state.worldCustomizations,
        skyMoodPreset = state.skyMoodPreset,
        notificationAccessGranted = state.notificationAccessGranted,
        onSaveCustomization = onSaveRoomCustomization,
        onResetRoom = onResetRoomCustomization,
        onSelectSkyMood = onSelectSkyMood,
        onOpenNotificationAccess = onOpenNotificationAccess,
        onClose = onCloseRoomCustomizer,
      )
    }

    // Long-press Station/Socket Binding Selector Sheet
    state.appPendingStationBind?.let { app ->
      StationBindingDialog(
        app = app,
        world = world,
        stations = state.activeStations.ifEmpty { world.stations },
        currentBindings = state.stationBindings,
        onSelectStation = { station -> onConfirmBindAppToStation(station, app) },
        onVisitStation = { station ->
          onDismissBindSheet()
          onCloseDrawer()
          onVisitStation(station)
        },
        onDismiss = onDismissBindSheet,
      )
    }

    // Unbound Station Quick App Picker Sheet
    state.stationPendingAppPick?.let { station ->
      StationAppPickerDialog(
        station = station,
        apps = state.installedApps,
        onSelectApp = { app -> onPickAppForStation(station, app) },
        onDismiss = onDismissStationPicker,
      )
    }

    // Customizable App Widgets Sheet
    if (state.isWidgetsOpen) {
      WidgetsSheet(
        widgets = state.widgets,
        providers = state.widgetProviders,
        focusWallSlot = state.widgetFocusSlot,
        createHostView = createHostView,
        onSnapshotCaptured = onWidgetSnapshotCaptured,
        onAddSystemWidgetPicker = onAddSystemWidgetPicker,
        onPickProvider = onPickWidgetProvider,
        onAddSmartWidget = onAddSmartWidget,
        onUpdateWidget = onUpdateWidget,
        onConfigureAndroidWidget = onConfigureAndroidWidget,
        onRemoveWidget = onRemoveWidget,
        onClose = onCloseWidgets,
      )
    }

    // Wall Poster & Write-Up Editor
    state.editingPosterPropId?.let { propId ->
      PosterEditorDialog(
        initialPropId = propId,
        posters = state.wallPosters,
        loadPhotoBitmap = loadPosterPhotoBitmap,
        onPickPhoto = onPickPosterPhoto,
        onSavePoster = onSavePoster,
        onDismiss = onClosePosterEditor,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppDrawerSheet(
  state: AtriumUiState,
  world: AtelierWorld,
  onClose: () -> Unit,
  onSearchChange: (String) -> Unit,
  onLaunchApp: (LaunchableApp) -> Unit,
  onVisitStation: (StationProp) -> Unit,
  onLongPressApp: (LaunchableApp) -> Unit,
  onTogglePinApp: (LaunchableApp) -> Unit,
  isPinned: (String) -> Boolean,
) {
  val searchFocusRequester = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    runCatching { searchFocusRequester.requestFocus() }
  }

  val filteredApps = remember(state.installedApps, state.searchQuery) {
    val q = state.searchQuery.trim()
    if (q.isEmpty()) state.installedApps
    else state.installedApps.filter {
      it.displayName.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
    }
  }
  val zoneNames = remember(world.zones) { world.zones.associate { it.id to it.compactLabel } }
  val deskJumpMatches = remember(filteredApps, state.appToStationMap, state.searchQuery) {
    val q = state.searchQuery.trim()
    if (q.isEmpty()) emptyList()
    else filteredApps.mapNotNull { app ->
      val st = state.appToStationMap[app.key] ?: return@mapNotNull null
      app to st
    }.take(6)
  }

  Surface(
    color = ConcreteObsidian.copy(alpha = 0.94f),
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    border = BorderStroke(1.dp, CyanConduit.copy(alpha = 0.45f)),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 680.dp)
      .fillMaxHeight(0.88f)
      .imePadding()
      .testTag("app_drawer_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Atrium Matrix",
            style = MaterialTheme.typography.headlineMedium,
            color = TitaniumInk,
          )
          Text(
            text = stringResource(R.string.drawer_bind_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = TitaniumMuted,
          )
        }
        IconButton(
          onClick = onClose,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("drawer_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Close Drawer",
            tint = TitaniumInk,
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      OutlinedTextField(
        value = state.searchQuery,
        onValueChange = onSearchChange,
        singleLine = true,
        placeholder = {
          Text(
            text = stringResource(R.string.drawer_search_hint),
            color = TitaniumMuted,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = CyanConduit,
          )
        },
        trailingIcon = {
          if (state.searchQuery.isNotEmpty()) {
            IconButton(onClick = { onSearchChange("") }) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Clear search",
                tint = TitaniumMuted,
              )
            }
          }
        },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedTextColor = TitaniumInk,
          unfocusedTextColor = TitaniumInk,
          focusedBorderColor = CyanConduit,
          unfocusedBorderColor = SteelOutline,
          focusedContainerColor = GunmetalSurface,
          unfocusedContainerColor = GunmetalSurface,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .focusRequester(searchFocusRequester)
          .testTag("drawer_search_input"),
      )

      Spacer(modifier = Modifier.height(14.dp))

      if (state.searchQuery.isBlank() && state.frequentApps.isNotEmpty()) {
        Text(
          text = stringResource(R.string.drawer_frequent_title),
          style = MaterialTheme.typography.labelMedium,
          color = AmberGlow,
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("frequent_apps_row"),
        ) {
          items(state.frequentApps, key = { "freq_${it.key}" }) { app ->
            AppTileItem(
              app = app,
              pinned = isPinned(app.key),
              onClick = { onLaunchApp(app) },
              onLongClick = { onLongPressApp(app) },
              onTogglePin = { onTogglePinApp(app) },
              modifier = Modifier.width(76.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
      }

      if (deskJumpMatches.isNotEmpty()) {
        Text(
          text = "3D Desk Matches — Visit Directly",
          style = MaterialTheme.typography.labelMedium,
          color = CyanConduit,
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("drawer_desk_jumps_row"),
        ) {
          items(deskJumpMatches, key = { (app, st) -> "jump_${app.key}_${st.id}" }) { (app, station) ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = SteelElevated,
              border = BorderStroke(1.dp, CyanConduit.copy(alpha = 0.55f)),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onVisitStation(station) }
                .testTag("visit_station_${station.id}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Place,
                  contentDescription = "Visit ${station.title}",
                  tint = CyanConduit,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                  Text(
                    text = app.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = TitaniumInk,
                    maxLines = 1,
                  )
                  Text(
                    text = "${zoneNames[station.zoneId] ?: station.zoneId} • ${station.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumMuted,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
      }

      Text(
        text = stringResource(R.string.drawer_all_apps_title) + " (${filteredApps.size})",
        style = MaterialTheme.typography.labelMedium,
        color = CyanConduit,
      )
      Spacer(modifier = Modifier.height(8.dp))

      if (filteredApps.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "No matching apps found",
            style = MaterialTheme.typography.bodyLarge,
            color = TitaniumMuted,
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 78.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .testTag("all_apps_grid"),
        ) {
          items(filteredApps, key = { it.key }) { app ->
            AppTileItem(
              app = app,
              pinned = isPinned(app.key),
              onClick = { onLaunchApp(app) },
              onLongClick = { onLongPressApp(app) },
              onTogglePin = { onTogglePinApp(app) },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTileItem(
  app: LaunchableApp,
  pinned: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onTogglePin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      )
      .padding(vertical = 6.dp, horizontal = 4.dp)
      .testTag("app_tile_${app.key}"),
  ) {
    Box {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = SteelElevated,
        modifier = Modifier.size(52.dp),
      ) {
        if (app.icon != null) {
          Image(
            bitmap = app.icon,
            contentDescription = app.displayName,
            modifier = Modifier
              .fillMaxSize()
              .padding(6.dp),
          )
        } else {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = app.label.take(2).uppercase(),
              style = MaterialTheme.typography.titleMedium,
              color = AmberGlow,
            )
          }
        }
      }
      if (app.isWorkProfile) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .size(18.dp)
            .clip(CircleShape)
            .background(CyanConduit),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Work,
            contentDescription = "Work Profile",
            tint = ConcreteObsidian,
            modifier = Modifier.size(11.dp),
          )
        }
      }
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .size(20.dp)
          .clip(CircleShape)
          .background(if (pinned) CopperPrimary else ConcreteObsidian.copy(alpha = 0.78f))
          .clickable { onTogglePin() },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
          contentDescription = if (pinned) "Unpin app" else "Pin to Hot-Desk Halo",
          tint = TitaniumInk,
          modifier = Modifier.size(11.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = app.displayName,
      style = MaterialTheme.typography.labelSmall,
      color = TitaniumInk,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun StationBindingDialog(
  app: LaunchableApp,
  world: AtelierWorld,
  stations: List<StationProp>,
  currentBindings: Map<String, String>,
  onSelectStation: (StationProp) -> Unit,
  onVisitStation: (StationProp) -> Unit,
  onDismiss: () -> Unit,
) {
  val bindableStations = remember(stations) {
    stations.filter {
      it.action != PropAction.TOGGLE_LAMP &&
        it.action != PropAction.OPEN_DRAWER &&
        it.action != PropAction.OPEN_DOOR &&
        it.action != PropAction.CYCLE_WEATHER &&
        it.action != PropAction.OPEN_SETTINGS &&
        it.action != PropAction.OPEN_WIDGETS &&
        it.action != PropAction.EDIT_POSTER &&
        it.action != PropAction.LAUNCH_CAMERA &&
        it.action != PropAction.LAUNCH_ARRIVAL
    }
  }
  val zoneNames = remember(world) { world.zones.associate { it.id to it.name } }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(ConcreteObsidian.copy(alpha = 0.78f))
        .clickable(onClick = onDismiss)
    )
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = GunmetalSurface,
      border = BorderStroke(1.dp, CyanConduit.copy(alpha = 0.65f)),
      modifier = Modifier
        .padding(20.dp)
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .heightIn(max = 540.dp)
        .testTag("prop_binding_dialog"),
    ) {
      Column(modifier = Modifier.padding(18.dp)) {
        Text(
          text = "Assign ${app.displayName}",
          style = MaterialTheme.typography.titleMedium,
          color = TitaniumInk,
        )
        Text(
          text = "Select any 3D station or modular socket in the Atelier:",
          style = MaterialTheme.typography.bodyMedium,
          color = TitaniumMuted,
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.testTag("prop_binding_list"),
        ) {
          items(bindableStations, key = { it.id }) { station ->
            val boundVal = currentBindings[station.id]
            val isBoundHere = boundVal == app.key || boundVal == app.packageName
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = SteelElevated,
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable { onSelectStation(station) }
                .testTag("bind_prop_${station.id}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = station.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TitaniumInk,
                  )
                  Text(
                    text = "${zoneNames[station.zoneId] ?: station.zoneId} • ${station.subtitle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitaniumMuted,
                  )
                }
                if (isBoundHere) {
                  Text(
                    text = "Bound",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanConduit,
                    fontWeight = FontWeight.Bold,
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                }
                IconButton(
                  onClick = { onVisitStation(station) },
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("visit_bind_prop_${station.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = "Visit ${station.title}",
                    tint = CyanConduit,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StationAppPickerDialog(
  station: StationProp,
  apps: List<LaunchableApp>,
  onSelectApp: (LaunchableApp) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val filtered = remember(apps, query) {
    if (query.isBlank()) apps
    else apps.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
  }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(ConcreteObsidian.copy(alpha = 0.78f))
        .clickable(onClick = onDismiss)
    )
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = GunmetalSurface,
      border = BorderStroke(1.dp, CopperPrimary),
      modifier = Modifier
        .padding(20.dp)
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .heightIn(max = 540.dp)
        .testTag("prop_app_picker_dialog"),
    ) {
      Column(modifier = Modifier.padding(18.dp)) {
        Text(
          text = "Assign App to ${station.title}",
          style = MaterialTheme.typography.titleMedium,
          color = TitaniumInk,
        )
        Text(
          text = station.subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = TitaniumMuted,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          singleLine = true,
          placeholder = { Text("Filter apps…", color = TitaniumMuted) },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(filtered, key = { it.key }) { app ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SteelElevated,
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable { onSelectApp(app) },
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (app.icon != null) {
                  Image(
                    bitmap = app.icon,
                    contentDescription = app.displayName,
                    modifier = Modifier.size(34.dp),
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                }
                Text(
                  text = app.displayName,
                  style = MaterialTheme.typography.bodyLarge,
                  color = TitaniumInk,
                )
              }
            }
          }
        }
      }
    }
  }
}
