package com.example

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AnodizedSlate
import com.example.ui.theme.ArchitecturalCharcoal
import com.example.ui.theme.BrushedCopper
import com.example.ui.theme.ConcentricRadii
import com.example.ui.theme.ConcreteObsidian
import com.example.ui.theme.CopperPrimary
import com.example.ui.theme.CyanConduit
import com.example.ui.theme.CyberMotion
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.HairlineBevel
import com.example.ui.theme.MachinedChassis
import com.example.ui.theme.MachinedInk
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.SteelElevated
import com.example.ui.theme.SteelEtch
import com.example.ui.theme.SteelOutline
import com.example.ui.theme.TabularMonoStyle
import com.example.ui.theme.TitaniumInk
import com.example.ui.theme.TitaniumMuted
import com.example.ui.theme.luminousTopRim
import kotlin.math.hypot

@Composable
internal fun AppIconImage(
  app: LaunchableApp,
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap?,
  modifier: Modifier = Modifier,
  fallback: @Composable () -> Unit,
) {
  val icon by produceState<ImageBitmap?>(initialValue = app.icon, key1 = app.key, key2 = app.icon) {
    if (value == null) {
      value = withContext(Dispatchers.IO) { loadAppIcon(app) }
    }
  }
  if (icon != null) {
    Image(bitmap = icon!!, contentDescription = app.displayName, modifier = modifier)
  } else {
    Box(modifier = modifier, contentAlignment = Alignment.Center) { fallback() }
  }
}

data class AtriumUiState(
  val currentZone: ZoneConfig? = null,
  val targetedStation: StationProp? = null,
  val targetedStationResolvedName: String? = null,
  val activeStations: List<StationProp> = emptyList(),
  val isRoomDockOpen: Boolean = false,
  val isMoreToolsOpen: Boolean = false,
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
  val widgetHostRevision: Int = 0,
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
  val viewMode: HomeViewMode = HomeViewMode.SPATIAL_3D,
  val telemetry: TelemetrySnapshot? = null,
  val powerSaveActive: Boolean = false,
  val thermalWarningLabel: String? = null,
  val isAutoStairActive: Boolean = false,
  val autoStairLabel: String? = null,
  val activeAlertPackages: Set<String> = emptySet(),
  val isGlyphLauncherOpen: Boolean = false,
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
  onQuickPhone: () -> Unit = {},
  onResetSpawn: () -> Unit,
  onOpenRoomDock: () -> Unit = {},
  onCloseRoomDock: () -> Unit = {},
  onOpenMoreTools: () -> Unit = {},
  onCloseMoreTools: () -> Unit = {},
  onOpenGlyphLauncher: () -> Unit = {},
  onCloseGlyphLauncher: () -> Unit = {},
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
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap? = { null },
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
  onToggleViewMode: () -> Unit = {},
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
    state.isGlyphLauncherOpen ||
    state.editingPosterPropId != null ||
    state.appPendingStationBind != null ||
    state.stationPendingAppPick != null
  val modalOpen = secondaryModalOpen || state.isRoomDockOpen || state.isMoreToolsOpen
  val isSpatial3dActive = state.viewMode == HomeViewMode.SPATIAL_3D

  Box(modifier = Modifier.fillMaxSize()) {
    // Split Pure 3D Touch Surfaces: Top 72% = 360° Look + Prop Tap | Bottom 28% = 360° Analog Motion
    Column(modifier = Modifier.fillMaxSize()) {
      Box(
        modifier = Modifier
          .weight(0.72f)
          .fillMaxWidth()
          .testTag("navigation_touch_surface")
          .pointerInput(modalOpen, isSpatial3dActive) {
            if (modalOpen || !isSpatial3dActive) return@pointerInput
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

      if (!modalOpen && isSpatial3dActive) {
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

    // Unobstructed center gaze reticle (3D Mode only)
    if (!modalOpen && isSpatial3dActive) {
      Box(
        modifier = Modifier
          .align(Alignment.Center)
          .size(if (state.targetedStation != null) 11.dp else 7.dp)
          .clip(CircleShape)
          .background(
            if (state.targetedStation != null) PhosphorCyan.copy(alpha = 0.94f)
            else MachinedInk.copy(alpha = 0.56f)
          )
          .border(
            width = 1.5.dp,
            color = ArchitecturalCharcoal.copy(alpha = 0.88f),
            shape = CircleShape,
          )
      )
    }

    // Smoked 62% Easy Navigation Mode Dashboard layered cleanly over the live 3D room
    if (!modalOpen && state.viewMode == HomeViewMode.EASY_HOME) {
      EasyHomeOverlay(
        state = state,
        world = world,
        onToggleViewMode = onToggleViewMode,
        onSearchChange = onSearchChange,
        onLaunchApp = onLaunchApp,
        loadAppIcon = loadAppIcon,
        onLongPressApp = onStartBindAppToStation,
        onVisitStation = { station ->
          if (state.viewMode == HomeViewMode.EASY_HOME) {
            onToggleViewMode()
          }
          onVisitStation(station)
        },
        onSelectRoom = { zone ->
          if (state.viewMode == HomeViewMode.EASY_HOME) {
            onToggleViewMode()
          }
          onTravelToZone(zone, true)
        },
        onQuickCamera = onQuickCamera,
        onQuickPhone = onQuickPhone,
        onOpenSettings = onOpenSettings,
        onOpenRoomCustomizer = { onOpenRoomCustomizer(state.currentZone?.id) },
        onOpenWidgets = { onOpenWidgets(null) },
        onOpenDrawer = onOpenDrawer,
        onOpenGlyphLauncher = onOpenGlyphLauncher,
        onResetSpawn = onResetSpawn,
        onOpenNotificationAccess = onOpenNotificationAccess,
        createHostView = createHostView,
        widgetHostRevision = state.widgetHostRevision,
      )
    }

    // Persistent Top-Right Seamless Switch Pill (3D Mode -> Easy Mode)
    if (!modalOpen && isSpatial3dActive) {
      HudModeSwitchPill(
        viewMode = state.viewMode,
        onToggleViewMode = onToggleViewMode,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(top = 10.dp, end = 12.dp),
      )
    }

    // Auto-Stair Traversal Indicator Pill (active only while auto-gliding up/down a stairwell)
    AnimatedVisibility(
      visible = !modalOpen && isSpatial3dActive && state.isAutoStairActive,
      enter = fadeIn(animationSpec = CyberMotion.easeOutTween(160)),
      exit = fadeOut(animationSpec = CyberMotion.easeOutTween(150)),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(top = 58.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = ArchitecturalCharcoal.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.70f)),
        modifier = Modifier
          .luminousTopRim(16.dp, accentColor = PhosphorCyan, rimAlpha = 0.40f)
          .testTag("auto_stair_badge"),
      ) {
        Text(
          text = state.autoStairLabel ?: "AUTO-STAIRS • DRAG BACK TO CANCEL",
          style = TabularMonoStyle,
          color = MachinedInk,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
      }
    }

    // Bottom-docked Diegetic Telemetry Strip (keeps center sightline unobstructed; tap inspects, swipe steps room desks)
    AnimatedVisibility(
      visible = !modalOpen && isSpatial3dActive && state.targetedStation != null,
      enter = fadeIn(animationSpec = CyberMotion.easeOutTween(180)) +
        slideInVertically(animationSpec = CyberMotion.easeOutTween(220), initialOffsetY = { it / 2 }),
      exit = fadeOut(animationSpec = CyberMotion.easeOutTween(150)) +
        slideOutVertically(animationSpec = CyberMotion.easeOutTween(160), targetOffsetY = { it / 2 }),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(start = 16.dp, end = 16.dp, bottom = 58.dp),
    ) {
      val station = state.targetedStation
      if (station != null) {
        val hasAlert = state.activeAlertStationIds.contains(station.id)
        val telemetryAccent = when {
          hasAlert -> BrushedCopper
          station.action == PropAction.LAUNCH_BIOMETRIC_CONFIRMATION -> AmberGlow
          else -> PhosphorCyan
        }
        val subtitleLabel = buildString {
          val resolved = state.targetedStationResolvedName
          when (station.action) {
            PropAction.OPEN_DOOR -> append("Tap door to enter")
            PropAction.CYCLE_WEATHER -> append(resolved ?: "Tap to cycle weather")
            PropAction.OPEN_DRAWER -> append("All Apps Logbook")
            PropAction.LAUNCH_HALO_SLOT -> {
              if (!resolved.isNullOrBlank()) {
                append(resolved)
                append(" • Hold to swap")
              } else {
                append("Hold to assign")
              }
            }
            else -> {
              if (!resolved.isNullOrBlank()) {
                append(resolved)
              } else if (station.action == PropAction.LAUNCH_STATION_APP ||
                station.action == PropAction.LAUNCH_BIOMETRIC_CONFIRMATION
              ) {
                append("Tap to assign")
              } else {
                append(station.subtitle)
              }
            }
          }
        }
        val barShape = RoundedCornerShape(ConcentricRadii.TelemetryBarOuter)
        Surface(
          shape = barShape,
          color = ArchitecturalCharcoal.copy(alpha = 0.90f),
          border = BorderStroke(1.dp, telemetryAccent.copy(alpha = if (hasAlert) 0.85f else 0.55f)),
          modifier = Modifier
            .widthIn(max = 560.dp)
            .minimumInteractiveComponentSize()
            .clip(barShape)
            .luminousTopRim(ConcentricRadii.TelemetryBarOuter, accentColor = telemetryAccent, rimAlpha = 0.44f)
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
            modifier = Modifier
              .padding(
                horizontal = ConcentricRadii.TelemetryBarPadding + 4.dp,
                vertical = ConcentricRadii.TelemetryBarPadding + 2.dp,
              ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(ConcentricRadii.TelemetryBadgeInner),
              color = MachinedChassis,
              border = BorderStroke(0.8.dp, telemetryAccent.copy(alpha = 0.55f)),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              ) {
                if (hasAlert) {
                  Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = "Active alert or playback",
                    tint = BrushedCopper,
                    modifier = Modifier.size(13.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                } else if (station.action == PropAction.LAUNCH_BIOMETRIC_CONFIRMATION) {
                  Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = AmberGlow,
                    modifier = Modifier.size(13.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                  text = (state.currentZone?.compactLabel ?: station.zoneId).uppercase(),
                  style = TabularMonoStyle,
                  color = telemetryAccent,
                  maxLines = 1,
                )
              }
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
              Text(
                text = station.title,
                style = MaterialTheme.typography.titleSmall,
                color = MachinedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = subtitleLabel,
                style = MaterialTheme.typography.bodySmall,
                color = SteelEtch,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }

    // Transient Status Toast Banner (top-center so center reticle & bottom motion zone stay clear)
    AnimatedVisibility(
      visible = state.statusBanner != null && !secondaryModalOpen,
      enter = fadeIn(animationSpec = CyberMotion.easeOutTween(180)),
      exit = fadeOut(animationSpec = CyberMotion.easeOutTween(150)),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(top = 14.dp),
    ) {
      state.statusBanner?.let { msg ->
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = ArchitecturalCharcoal.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.65f)),
          modifier = Modifier.luminousTopRim(16.dp, accentColor = PhosphorCyan, rimAlpha = 0.35f),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.bodyMedium,
            color = MachinedInk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          )
        }
      }
    }

    // Pure Bottom Curve Swipe-Up Handle (Zero Persistent HUD Buttons on Main Viewport)
    if (!modalOpen && isSpatial3dActive) {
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

    // Swipe-Up Horizontal Room Teleporter & 4 Primary Controls Dock (Smoked 60% Glass)
    if (state.isRoomDockOpen && !secondaryModalOpen && !state.isMoreToolsOpen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(ArchitecturalCharcoal.copy(alpha = 0.24f))
          .clickable(onClick = onCloseRoomDock)
          .testTag("room_dock_scrim"),
      )
    }
    AnimatedVisibility(
      visible = state.isRoomDockOpen && !secondaryModalOpen && !state.isMoreToolsOpen,
      enter = slideInVertically(
        animationSpec = CyberMotion.easeOutTween(CyberMotion.SheetEnterMs),
        initialOffsetY = { it },
      ) + fadeIn(animationSpec = CyberMotion.easeOutTween(180)),
      exit = slideOutVertically(
        animationSpec = CyberMotion.easeOutTween(CyberMotion.SheetExitMs),
        targetOffsetY = { it },
      ) + fadeOut(animationSpec = CyberMotion.easeOutTween(150)),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      RoomTeleportDock(
        zones = world.zones,
        currentZone = state.currentZone,
        viewMode = state.viewMode,
        onToggleViewMode = onToggleViewMode,
        savedVistas = state.savedVistas,
        zoneAppCounts = state.zoneAppCounts,
        onSelectRoom = { zone ->
          onTravelToZone(zone, true)
          onCloseRoomDock()
        },
        onSelectVista = { vista ->
          onSelectVista(vista)
          onCloseRoomDock()
        },
        onDeleteVista = onDeleteVista,
        onQuickCamera = {
          onCloseRoomDock()
          onQuickCamera()
        },
        onOpenDrawer = {
          onCloseRoomDock()
          onOpenDrawer()
        },
        onResetSpawn = {
          onCloseRoomDock()
          onResetSpawn()
        },
        onOpenSettings = {
          onCloseRoomDock()
          onOpenSettings()
        },
        onOpenMoreTools = {
          onOpenMoreTools()
        },
        onClose = onCloseRoomDock,
      )
    }

    // Single More Tools Overflow Sheet (Widgets, Wall Art, Customizer, Save Vista, Weather Mood, Eye Level, Desk Stepper)
    if (state.isMoreToolsOpen && !secondaryModalOpen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(ArchitecturalCharcoal.copy(alpha = 0.30f))
          .clickable(onClick = onCloseMoreTools)
          .testTag("more_tools_scrim"),
      )
    }
    AnimatedVisibility(
      visible = state.isMoreToolsOpen && !secondaryModalOpen,
      enter = slideInVertically(
        animationSpec = CyberMotion.easeOutTween(CyberMotion.SheetEnterMs),
        initialOffsetY = { it },
      ) + fadeIn(animationSpec = CyberMotion.easeOutTween(180)),
      exit = slideOutVertically(
        animationSpec = CyberMotion.easeOutTween(CyberMotion.SheetExitMs),
        targetOffsetY = { it },
      ) + fadeOut(animationSpec = CyberMotion.easeOutTween(150)),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      MoreToolsOverflowSheet(
        currentZone = state.currentZone,
        eyeHeight = state.eyeHeight,
        autoLevelPitch = state.autoLevelPitch,
        isEyeLevelPanelOpen = state.isEyeLevelPanelOpen,
        skyMoodPreset = state.skyMoodPreset,
        currentTargetedStation = state.targetedStation,
        onOpenWidgets = {
          onCloseMoreTools()
          onOpenWidgets(null)
        },
        onOpenWallArt = {
          val defaultPoster = when (state.currentZone?.id) {
            "sanctuary" -> "sanctuary_poster_0"
            "studio" -> "studio_poster_0"
            else -> "bridge_poster_0"
          }
          onCloseMoreTools()
          onOpenPosterEditor(defaultPoster)
        },
        onOpenRoomCustomizer = {
          onCloseMoreTools()
          onOpenRoomCustomizer(state.currentZone?.id)
        },
        onSaveVista = {
          onSaveVista()
          onCloseMoreTools()
          onOpenRoomDock()
        },
        onCycleSkyMood = onCycleSkyMood,
        onToggleEyeLevelPanel = onToggleEyeLevelPanel,
        onEyeHeightChange = onEyeHeightChange,
        onToggleAutoLevelPitch = onToggleAutoLevelPitch,
        onCycleRoomStation = onCycleRoomStation,
        onOpenGlyphLauncher = {
          onCloseMoreTools()
          onOpenGlyphLauncher()
        },
        onClose = onCloseMoreTools,
      )
    }

    // Translucent 2D App Matrix Drawer with dismissible scrim
    if (state.isDrawerOpen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(ArchitecturalCharcoal.copy(alpha = 0.58f))
          .clickable(onClick = onCloseDrawer)
      )
    }
    AnimatedVisibility(
      visible = state.isDrawerOpen,
      enter = slideInVertically(
        animationSpec = CyberMotion.easeOutTween(CyberMotion.SheetEnterMs),
        initialOffsetY = { it / 2 },
      ) + fadeIn(animationSpec = CyberMotion.easeOutTween(180)),
      exit = slideOutVertically(
        animationSpec = CyberMotion.easeOutTween(CyberMotion.SheetExitMs),
        targetOffsetY = { it / 2 },
      ) + fadeOut(animationSpec = CyberMotion.easeOutTween(150)),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      AppDrawerSheet(
        state = state,
        world = world,
        onClose = onCloseDrawer,
        onSearchChange = onSearchChange,
        onLaunchApp = onLaunchApp,
        loadAppIcon = loadAppIcon,
        onVisitStation = { station ->
          onCloseDrawer()
          onVisitStation(station)
        },
        onVisitRoom = { zone ->
          onCloseDrawer()
          onWalkToZone(zone)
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
        loadAppIcon = loadAppIcon,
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

    if (state.isGlyphLauncherOpen) {
      GlyphLaunchSheet(
        apps = state.installedApps,
        loadAppIcon = loadAppIcon,
        onLaunchApp = { app ->
          onCloseGlyphLauncher()
          onLaunchApp(app)
        },
        onOpenAppDrawer = {
          onCloseGlyphLauncher()
          onOpenDrawer()
        },
        onClose = onCloseGlyphLauncher,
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
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap?,
  onVisitStation: (StationProp) -> Unit,
  onVisitRoom: (ZoneConfig) -> Unit,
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
  val spatialMatches = remember(state.searchQuery, world.zones, state.activeStations, world.stations) {
    findLauncherSpatialMatches(
      state.searchQuery,
      world.zones,
      state.activeStations.ifEmpty { world.stations },
    )
  }
  val deskJumpMatches = remember(filteredApps, state.appToStationMap, state.searchQuery, spatialMatches) {
    val q = state.searchQuery.trim()
    if (q.isEmpty()) emptyList()
    else filteredApps.mapNotNull { app ->
      val st = state.appToStationMap[app.key] ?: return@mapNotNull null
      app to st
    }.filterNot { (_, station) -> spatialMatches.desks.any { it.id == station.id } }
      .take(6)
  }

  Surface(
    color = ArchitecturalCharcoal.copy(alpha = 0.95f),
    shape = RoundedCornerShape(topStart = ConcentricRadii.DockOuterTop, topEnd = ConcentricRadii.DockOuterTop),
    border = BorderStroke(1.dp, HairlineBevel),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 680.dp)
      .fillMaxHeight(0.88f)
      .imePadding()
      .luminousTopRim(ConcentricRadii.DockOuterTop, accentColor = PhosphorCyan, rimAlpha = 0.42f)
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
              loadAppIcon = loadAppIcon,
              modifier = Modifier.width(76.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
      }

      if (spatialMatches.rooms.isNotEmpty()) {
        Text("ROOM MATCHES", style = MaterialTheme.typography.labelMedium, color = PhosphorCyan)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("drawer_room_matches_row"),
        ) {
          items(spatialMatches.rooms, key = { "drawer_room_" + it.id }) { zone ->
            SpatialSearchResultChip(
              title = zone.name,
              detail = zone.shortCode,
              accent = Color(zone.accentColor or 0xFF000000.toInt()),
              testTag = "drawer_room_match_" + zone.id,
              onClick = { onVisitRoom(zone) },
            )
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
      }

      if (spatialMatches.desks.isNotEmpty()) {
        Text("DESK MATCHES", style = MaterialTheme.typography.labelMedium, color = PhosphorCyan)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("drawer_spatial_desk_matches_row"),
        ) {
          items(spatialMatches.desks.take(6), key = { "drawer_desk_" + it.id }) { station ->
            SpatialSearchResultChip(
              title = station.title,
              detail = zoneNames[station.zoneId] ?: station.zoneId,
              accent = Color(station.accentColor or 0xFF000000.toInt()),
              testTag = "drawer_desk_match_" + station.id,
              onClick = { onVisitStation(station) },
            )
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
      }

      if (deskJumpMatches.isNotEmpty()) {
        Text(
          text = "APP-BOUND DESKS — VISIT DIRECTLY",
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
            text = if (spatialMatches.rooms.isEmpty() && spatialMatches.desks.isEmpty()) {
              "No matching apps, rooms or desks found"
            } else {
              "No matching apps"
            },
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
              loadAppIcon = loadAppIcon,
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
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap?,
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
        AppIconImage(
          app = app,
          loadAppIcon = loadAppIcon,
          modifier = Modifier.fillMaxSize().padding(6.dp),
        ) {
          Text(
            text = app.label.take(2).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            color = AmberGlow,
          )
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

    }
    Box(
      modifier = Modifier
        .size(48.dp)
        .align(Alignment.CenterHorizontally)
        .clickable { onTogglePin() }
        .testTag("app_pin_${app.key}"),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier = Modifier
          .size(22.dp)
          .clip(CircleShape)
          .background(if (pinned) CopperPrimary else ConcreteObsidian.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
          contentDescription = if (pinned) "Unpin ${app.displayName}" else "Pin ${app.displayName} to Hot-Desk Halo",
          tint = TitaniumInk,
          modifier = Modifier.size(13.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(2.dp))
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
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap?,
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
                AppIconImage(
                  app = app,
                  loadAppIcon = loadAppIcon,
                  modifier = Modifier.size(34.dp),
                ) {
                  Text(
                    text = app.label.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberGlow,
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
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
