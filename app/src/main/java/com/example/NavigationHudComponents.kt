package com.example

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CompassTeal
import com.example.ui.theme.ConcreteObsidian
import com.example.ui.theme.CopperPrimary
import com.example.ui.theme.CyanConduit
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.SailclothInk
import com.example.ui.theme.SanctuarySage
import com.example.ui.theme.ShipBrass
import com.example.ui.theme.SteelElevated
import com.example.ui.theme.SteelOutline
import com.example.ui.theme.TitaniumInk
import com.example.ui.theme.TitaniumMuted
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure glowing bottom curve handle — swipe up or tap to reveal the horizontal room teleporter & utilities.
 * Has zero rectangular button framing so the 3D viewport stays uncluttered.
 */
@Composable
fun BottomCurveHandle(
  onOpenDock: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val view = LocalView.current
  val density = LocalDensity.current
  val swipeThresholdPx = with(density) { 18.dp.toPx() }
  val tapSlopPx = with(density) { 10.dp.toPx() }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .width(124.dp)
      .height(48.dp)
      .semantics { contentDescription = "Swipe up for rooms and launcher dock" }
      .testTag("bottom_dock_handle")
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = true)
          val startPos = down.position
          val startTime = System.currentTimeMillis()
          var maxMove = 0f
          var triggered = false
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
              if (!triggered && dy < -swipeThresholdPx && abs(dy) >= abs(dx)) {
                triggered = true
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onOpenDock()
                change.consume()
                break
              }
              change.consume()
            }
          }

          val elapsed = System.currentTimeMillis() - startTime
          if (!triggered && maxMove < tapSlopPx && elapsed < 260L) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onOpenDock()
          }
        }
      },
  ) {
    Canvas(
      modifier = Modifier
        .width(116.dp)
        .height(22.dp),
    ) {
      val path = Path().apply {
        moveTo(size.width * 0.08f, size.height * 0.72f)
        quadraticTo(
          size.width * 0.50f,
          size.height * 0.14f,
          size.width * 0.92f,
          size.height * 0.72f,
        )
      }
      // Soft espresso backdrop halo for readability over any timber/steel floor shader
      drawPath(
        path = path,
        color = ConcreteObsidian.copy(alpha = 0.68f),
        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
      )
      // Glowing Nautilus Ship Brass -> Compass Teal -> Sailcloth refractive arc
      drawPath(
        path = path,
        brush = Brush.horizontalGradient(
          colors = listOf(
            ShipBrass.copy(alpha = 0.90f),
            CompassTeal.copy(alpha = 0.96f),
            SailclothInk.copy(alpha = 0.88f),
            ShipBrass.copy(alpha = 0.90f),
          )
        ),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
      )
    }
  }
}

/**
 * Lower-screen 4-way cardinal motion zone.
 * Remains completely invisible at rest and shows a subtle directional reticle only while dragging.
 */
@Composable
fun BottomMotionZone(
  onMoveInput: (strafe: Float, forward: Float) -> Unit,
  onTapAt: (x: Float, y: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val view = LocalView.current
  val density = LocalDensity.current
  val dragSlopPx = with(density) { 8.dp.toPx() }
  val maxRadiusPx = with(density) { 56.dp.toPx() }

  var rootOrigin by remember { mutableStateOf(Offset.Zero) }
  var activeAnchor by remember { mutableStateOf<Offset?>(null) }
  var activeDir by remember { mutableStateOf(NavigationAndPhysics.CardinalDirection.NONE) }

  Box(
    modifier = modifier
      .onGloballyPositioned { coords ->
        rootOrigin = coords.positionInRoot()
      }
      .testTag("bottom_motion_zone")
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val downPos = down.position
          val downTime = System.currentTimeMillis()
          var maxMove = 0f
          var isDragging = false

          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null || !change.pressed) {
              event.changes.forEach { it.consume() }
              break
            }
            if (change.positionChanged()) {
              val dx = change.position.x - downPos.x
              val dy = change.position.y - downPos.y
              val dist = hypot(dx, dy)
              maxMove = maxOf(maxMove, dist)

              if (!isDragging && dist > dragSlopPx) {
                isDragging = true
                activeAnchor = downPos
              }

              if (isDragging) {
                val rawStrafe = (dx / maxRadiusPx).coerceIn(-1f, 1f)
                val rawForward = (-dy / maxRadiusPx).coerceIn(-1f, 1f)
                val (lockedStrafe, lockedForward) = NavigationAndPhysics.lockToCardinal4Way(
                  rawStrafe = rawStrafe,
                  rawForward = rawForward,
                  deadzone = 0.14f,
                )
                activeDir = NavigationAndPhysics.cardinalDirectionOf(lockedStrafe, lockedForward)
                onMoveInput(lockedStrafe, lockedForward)
                change.consume()
              }
            }
          }

          activeAnchor = null
          activeDir = NavigationAndPhysics.CardinalDirection.NONE
          onMoveInput(0f, 0f)

          val elapsed = System.currentTimeMillis() - downTime
          if (!isDragging && maxMove <= dragSlopPx && elapsed < 280L) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onTapAt(rootOrigin.x + downPos.x, rootOrigin.y + downPos.y)
          }
        }
      },
  ) {
    val anchor = activeAnchor
    val dir = activeDir
    if (anchor != null && dir != NavigationAndPhysics.CardinalDirection.NONE) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val ringRadius = 32.dp.toPx()
        drawCircle(
          color = ConcreteObsidian.copy(alpha = 0.42f),
          radius = ringRadius,
          center = anchor,
        )
        drawCircle(
          color = CyanConduit.copy(alpha = 0.36f),
          radius = ringRadius,
          center = anchor,
          style = Stroke(width = 1.5.dp.toPx()),
        )

        val offsetDist = 20.dp.toPx()
        val tip = when (dir) {
          NavigationAndPhysics.CardinalDirection.FORWARD -> Offset(anchor.x, anchor.y - offsetDist)
          NavigationAndPhysics.CardinalDirection.BACKWARD -> Offset(anchor.x, anchor.y + offsetDist)
          NavigationAndPhysics.CardinalDirection.LEFT -> Offset(anchor.x - offsetDist, anchor.y)
          NavigationAndPhysics.CardinalDirection.RIGHT -> Offset(anchor.x + offsetDist, anchor.y)
          NavigationAndPhysics.CardinalDirection.NONE -> anchor
        }
        drawLine(
          color = CyanConduit.copy(alpha = 0.85f),
          start = anchor,
          end = tip,
          strokeWidth = 2.5.dp.toPx(),
          cap = StrokeCap.Round,
        )
        drawCircle(
          color = AmberGlow.copy(alpha = 0.92f),
          radius = 5.dp.toPx(),
          center = tip,
        )
      }
    }
  }
}

/**
 * Swipe-up Room Teleporter & Utility Dock.
 * Houses the horizontal room strip (Bridge, AI Core, Foundry, Studio, Sanctuary, Vault, Arena)
 * plus compact 1-tap Camera, Apps Drawer, Widgets, Wall Art, Eye Level, and Home Spawn tools.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomTeleportDock(
  zones: List<ZoneConfig>,
  currentZone: ZoneConfig?,
  eyeHeight: Float,
  autoLevelPitch: Boolean,
  isEyeLevelPanelOpen: Boolean,
  onSelectRoom: (ZoneConfig) -> Unit,
  onQuickCamera: () -> Unit,
  onOpenDrawer: () -> Unit,
  onOpenWidgets: () -> Unit,
  onOpenWallArt: () -> Unit,
  onResetSpawn: () -> Unit,
  onToggleEyeLevelPanel: () -> Unit,
  onEyeHeightChange: (Float) -> Unit,
  onToggleAutoLevelPitch: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  savedVistas: List<CameraVista> = emptyList(),
  skyMoodPreset: SkyMoodPreset = SkyMoodPreset.AUTO,
  currentTargetedStation: StationProp? = null,
  zoneAppCounts: Map<String, Int> = emptyMap(),
  onSelectVista: (CameraVista) -> Unit = {},
  onSaveVista: () -> Unit = {},
  onDeleteVista: (CameraVista) -> Unit = {},
  onOpenRoomCustomizer: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onCycleSkyMood: () -> Unit = {},
  onCycleRoomStation: (Int) -> Unit = {},
) {
  val density = LocalDensity.current
  val swipeDownThresholdPx = with(density) { 42.dp.toPx() }

  Surface(
    shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    color = ConcreteObsidian.copy(alpha = 0.86f),
    border = BorderStroke(
      width = 1.2.dp,
      brush = Brush.linearGradient(
        colors = listOf(
          SailclothInk.copy(alpha = 0.34f),
          CompassTeal.copy(alpha = 0.45f),
          ShipBrass.copy(alpha = 0.42f),
        ),
      ),
    ),
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 720.dp)
      .heightIn(max = 540.dp)
      .testTag("room_teleport_dock"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(top = 8.dp, bottom = 12.dp),
    ) {
      // Swipe-down dismiss drag handle & active room header
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .fillMaxWidth()
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val startY = down.position.y
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) break
                if (change.position.y - startY > swipeDownThresholdPx) {
                  change.consume()
                  onClose()
                  break
                }
              }
            }
          }
          .padding(horizontal = 16.dp),
      ) {
        Box(
          modifier = Modifier
            .width(48.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(ShipBrass.copy(alpha = 0.65f)),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = currentZone?.name ?: "The Ship Deck",
              style = MaterialTheme.typography.titleMedium,
              color = TitaniumInk,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Crystal room preview • Tap any crystal room to teleport or walk through its door",
              style = MaterialTheme.typography.bodySmall,
              color = TitaniumMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = onClose,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("room_dock_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close Room Dock",
              tint = TitaniumInk,
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f, fill = false)
          .verticalScroll(rememberScrollState()),
      ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Horizontal List of Saved Camera Vistas + 7 Liquid-Glass Crystal Rooms
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("room_teleport_list"),
        ) {
          items(savedVistas, key = { "vista_${it.id}" }) { vista ->
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = ShipBrass.copy(alpha = 0.16f),
              border = BorderStroke(1.dp, ShipBrass.copy(alpha = 0.72f)),
              modifier = Modifier
                .width(148.dp)
                .height(126.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(20.dp))
                .clickable { onSelectVista(vista) }
                .testTag("teleport_vista_${vista.id}"),
            ) {
              Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                  .fillMaxSize()
                  .padding(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Bookmark,
                      contentDescription = "Saved Vista",
                      tint = AmberGlow,
                      modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = "VISTA",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = AmberGlow,
                    )
                  }
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(22.dp)
                      .clip(CircleShape)
                      .clickable { onDeleteVista(vista) }
                      .testTag("delete_vista_${vista.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Close,
                      contentDescription = "Remove Vista",
                      tint = TitaniumMuted,
                      modifier = Modifier.size(13.dp),
                    )
                  }
                }
                Column {
                  Text(
                    text = vista.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TitaniumInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "Tap to jump angle",
                    style = MaterialTheme.typography.bodySmall,
                    color = TitaniumMuted,
                    maxLines = 1,
                  )
                }
              }
            }
          }

          items(zones, key = { it.id }) { zone ->
            val isCurrent = zone.id == currentZone?.id
            val accent = Color(zone.accentColor or 0xFF000000.toInt())
            val floorTint = Color(zone.floorColor or 0xFF000000.toInt())
            val archetype = RoomThemeArchetype.forZone(zone.id)
            val appCount = zoneAppCounts[zone.id] ?: 0
            LiquidGlassCrystalRoomCard(
              zone = zone,
              archetype = archetype,
              accent = accent,
              floorTint = floorTint,
              isCurrent = isCurrent,
              appCount = appCount,
              onClick = { onSelectRoom(zone) },
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Station Carousel Stepper for the Current Room (Prev / Next Desk)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = GunmetalSurface,
            border = BorderStroke(1.dp, SteelOutline.copy(alpha = 0.7f)),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable { onCycleRoomStation(-1) }
              .testTag("dock_prev_station_button"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous Desk", tint = CyanConduit, modifier = Modifier.size(16.dp))
              Text("Prev Desk", style = MaterialTheme.typography.labelSmall, color = TitaniumInk)
            }
          }
          Text(
            text = currentTargetedStation?.title ?: "${currentZone?.compactLabel ?: "Bridge"} Stations",
            style = MaterialTheme.typography.labelMedium,
            color = TitaniumMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = GunmetalSurface,
            border = BorderStroke(1.dp, SteelOutline.copy(alpha = 0.7f)),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable { onCycleRoomStation(1) }
              .testTag("dock_next_station_button"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              Text("Next Desk", style = MaterialTheme.typography.labelSmall, color = TitaniumInk)
              Icon(Icons.Filled.ChevronRight, contentDescription = "Next Desk", tint = CyanConduit, modifier = Modifier.size(16.dp))
            }
          }
        }

        AnimatedVisibility(visible = isEyeLevelPanelOpen) {
          Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(8.dp))
            EyeLevelControlCard(
              eyeHeight = eyeHeight,
              autoLevelPitch = autoLevelPitch,
              onEyeHeightChange = onEyeHeightChange,
              onToggleAutoLevel = onToggleAutoLevelPitch,
              onClose = onToggleEyeLevelPanel,
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Quick Launcher Tools Grid (compact so all tools stay reachable even on budget phones)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        ) {
          DockUtilityChip(
            label = "Camera",
            icon = Icons.Filled.CameraAlt,
            tint = AmberGlow,
            onClick = onQuickCamera,
            testTag = "dock_camera_button",
          )
          DockUtilityChip(
            label = "Apps",
            icon = Icons.Filled.Apps,
            tint = CyanConduit,
            onClick = onOpenDrawer,
            testTag = "dock_apps_button",
          )
          DockUtilityChip(
            label = "Widgets",
            icon = Icons.Filled.Widgets,
            tint = SanctuarySage,
            onClick = onOpenWidgets,
            testTag = "dock_widgets_button",
          )
          DockUtilityChip(
            label = "Wall Art",
            icon = Icons.Filled.Image,
            tint = AmberGlow,
            onClick = onOpenWallArt,
            testTag = "dock_art_button",
          )
          DockUtilityChip(
            label = "Customize",
            icon = Icons.Filled.Palette,
            tint = CyanConduit,
            onClick = onOpenRoomCustomizer,
            testTag = "dock_customize_room_button",
          )
          DockUtilityChip(
            label = "Save Vista",
            icon = Icons.Filled.BookmarkAdd,
            tint = AmberGlow,
            onClick = onSaveVista,
            testTag = "dock_save_vista_button",
          )
          DockUtilityChip(
            label = skyMoodPreset.label,
            icon = Icons.Filled.WbTwilight,
            tint = AmberGlow,
            onClick = onCycleSkyMood,
            testTag = "dock_sky_mood_button",
          )
          DockUtilityChip(
            label = String.format(Locale.US, "Eye %.1fm", eyeHeight),
            icon = Icons.Filled.Height,
            tint = if (isEyeLevelPanelOpen) AmberGlow else CyanConduit,
            highlighted = isEyeLevelPanelOpen,
            onClick = onToggleEyeLevelPanel,
            testTag = "dock_eye_level_button",
          )
          DockUtilityChip(
            label = "Ship Deck",
            icon = Icons.Filled.Home,
            tint = CopperPrimary,
            onClick = onResetSpawn,
            testTag = "dock_spawn_button",
          )
          DockUtilityChip(
            label = "Settings",
            icon = Icons.Filled.Settings,
            tint = ShipBrass,
            onClick = onOpenSettings,
            testTag = "dock_settings_button",
          )
        }
      }
    }
  }
}

/**
 * Liquid-Glass Crystal Room Card:
 * Translucent refractive glass housing + lightweight Compose Canvas miniature crystal diorama
 * visually representing each room's distinct identity without expensive blur/offscreen overhead.
 */
@Composable
private fun LiquidGlassCrystalRoomCard(
  zone: ZoneConfig,
  archetype: RoomThemeArchetype,
  accent: Color,
  floorTint: Color,
  isCurrent: Boolean,
  appCount: Int,
  onClick: () -> Unit,
) {
  val elevText = when {
    zone.baseFloorY > 0.1f -> String.format(Locale.US, "Y+%.1fm", zone.baseFloorY)
    zone.baseFloorY < -0.1f -> String.format(Locale.US, "Y%.1fm", zone.baseFloorY)
    else -> "DECK"
  }
  val glassFill = Brush.linearGradient(
    colors = listOf(
      accent.copy(alpha = if (isCurrent) 0.28f else 0.14f),
      GunmetalSurface.copy(alpha = 0.80f),
      floorTint.copy(alpha = 0.24f),
    ),
  )
  val crystalRim = Brush.linearGradient(
    colors = listOf(
      SailclothInk.copy(alpha = if (isCurrent) 0.78f else 0.42f),
      accent.copy(alpha = if (isCurrent) 0.92f else 0.45f),
      SailclothInk.copy(alpha = 0.22f),
    ),
  )

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = Color.Transparent,
    border = BorderStroke(if (isCurrent) 1.6.dp else 1.dp, crystalRim),
    modifier = Modifier
      .width(154.dp)
      .height(126.dp)
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(20.dp))
      .background(glassFill)
      .clickable(onClick = onClick)
      .testTag("teleport_room_${zone.id}"),
  ) {
    Column(
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxSize()
        .padding(9.dp),
    ) {
      // Crystal Prism Miniature Viewport
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .clip(RoundedCornerShape(13.dp))
          .background(
            Brush.verticalGradient(
              colors = listOf(
                ConcreteObsidian.copy(alpha = 0.82f),
                floorTint.copy(alpha = 0.55f),
              ),
            )
          )
          .testTag("crystal_preview_${zone.id}"),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val w = size.width
          val h = size.height
          // Diagonal liquid-glass specular sheen
          drawLine(
            color = SailclothInk.copy(alpha = 0.20f),
            start = Offset(w * 0.08f, 0f),
            end = Offset(w * 0.42f, h),
            strokeWidth = 6.dp.toPx(),
          )
          drawLine(
            color = SailclothInk.copy(alpha = 0.10f),
            start = Offset(w * 0.26f, 0f),
            end = Offset(w * 0.58f, h),
            strokeWidth = 2.dp.toPx(),
          )

          when (archetype) {
            RoomThemeArchetype.SHIP_DECK -> {
              // Horizon window + bow swell + 4 brass pedestals
              drawRect(
                color = CompassTeal.copy(alpha = 0.28f),
                topLeft = Offset(w * 0.22f, h * 0.14f),
                size = Size(w * 0.56f, h * 0.38f),
              )
              drawLine(
                color = accent.copy(alpha = 0.85f),
                start = Offset(w * 0.12f, h * 0.72f),
                end = Offset(w * 0.88f, h * 0.72f),
                strokeWidth = 1.6.dp.toPx(),
              )
              for (p in 0 until 4) {
                val cx = w * (0.24f + p * 0.175f)
                drawRoundRect(
                  color = accent,
                  topLeft = Offset(cx - 4.dp.toPx(), h * 0.54f),
                  size = Size(8.dp.toPx(), h * 0.28f),
                  cornerRadius = CornerRadius(2.dp.toPx()),
                )
              }
            }

            RoomThemeArchetype.GARAGE -> {
              // Checkered Pit-Lane floor + racing red arch
              val cellW = w / 6f
              for (col in 0 until 6) {
                drawRect(
                  color = if (col % 2 == 0) SailclothInk.copy(alpha = 0.42f) else ConcreteObsidian.copy(alpha = 0.7f),
                  topLeft = Offset(col * cellW, h * 0.68f),
                  size = Size(cellW, h * 0.32f),
                )
              }
              drawArc(
                color = accent,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.20f, h * 0.18f),
                size = Size(w * 0.60f, h * 0.72f),
                style = Stroke(width = 3.dp.toPx()),
              )
              drawCircle(
                color = ShipBrass,
                radius = 4.dp.toPx(),
                center = Offset(w * 0.50f, h * 0.52f),
              )
            }

            RoomThemeArchetype.AI_LAB -> {
              // Faceted neural crystal core + orbital ring
              val cx = w * 0.5f
              val cy = h * 0.50f
              val diamond = Path().apply {
                moveTo(cx, cy - h * 0.34f)
                lineTo(cx + w * 0.14f, cy)
                lineTo(cx, cy + h * 0.34f)
                lineTo(cx - w * 0.14f, cy)
                close()
              }
              drawPath(path = diamond, color = accent.copy(alpha = 0.78f))
              drawPath(path = diamond, color = SailclothInk.copy(alpha = 0.7f), style = Stroke(width = 1.2.dp.toPx()))
              drawOval(
                color = accent.copy(alpha = 0.48f),
                topLeft = Offset(w * 0.22f, h * 0.32f),
                size = Size(w * 0.56f, h * 0.36f),
                style = Stroke(width = 1.4.dp.toPx()),
              )
            }

            RoomThemeArchetype.LIBRARY -> {
              // Warm timber bookcase spines + glowing reading dome
              val spineCols = listOf(Color(0xFF9C4B3E), Color(0xFF70967B), ShipBrass, Color(0xFF4B6C8B))
              for (b in 0 until 6) {
                drawRoundRect(
                  color = spineCols[b % spineCols.size].copy(alpha = 0.85f),
                  topLeft = Offset(w * (0.14f + b * 0.12f), h * 0.24f),
                  size = Size(w * 0.085f, h * 0.56f),
                  cornerRadius = CornerRadius(2.dp.toPx()),
                )
              }
              drawCircle(
                color = ShipBrass.copy(alpha = 0.35f),
                radius = 12.dp.toPx(),
                center = Offset(w * 0.82f, h * 0.28f),
              )
            }

            RoomThemeArchetype.WORKSHOP -> {
              // Terminal raster lines + anvil copper bar
              for (row in 0 until 3) {
                val y = h * (0.28f + row * 0.20f)
                drawLine(
                  color = if (row == 0) accent else CompassTeal.copy(alpha = 0.72f),
                  start = Offset(w * 0.18f, y),
                  end = Offset(w * (0.82f - row * 0.16f), y),
                  strokeWidth = 2.6.dp.toPx(),
                  cap = StrokeCap.Round,
                )
              }
            }

            RoomThemeArchetype.STUDIO -> {
              // Acoustic EQ bars inside brass frame
              val bars = floatArrayOf(0.38f, 0.78f, 0.55f, 0.88f, 0.48f, 0.70f)
              bars.forEachIndexed { idx, frac ->
                val bx = w * (0.18f + idx * 0.115f)
                val barH = h * 0.68f * frac
                drawRoundRect(
                  color = if (idx % 2 == 0) accent else ShipBrass,
                  topLeft = Offset(bx, h * 0.82f - barH),
                  size = Size(6.dp.toPx(), barH),
                  cornerRadius = CornerRadius(3.dp.toPx()),
                )
              }
            }

            RoomThemeArchetype.VAULT -> {
              // Biometric safe wheel & radial spokes
              val center = Offset(w * 0.5f, h * 0.5f)
              val r = h * 0.33f
              drawCircle(
                color = accent.copy(alpha = 0.85f),
                radius = r,
                center = center,
                style = Stroke(width = 2.4.dp.toPx()),
              )
              for (spoke in 0 until 4) {
                val rad = Math.toRadians(spoke * 45.0)
                val dx = (cos(rad) * r).toFloat()
                val dy = (sin(rad) * r).toFloat()
                drawLine(
                  color = SailclothInk.copy(alpha = 0.62f),
                  start = Offset(center.x - dx, center.y - dy),
                  end = Offset(center.x + dx, center.y + dy),
                  strokeWidth = 1.4.dp.toPx(),
                )
              }
              drawCircle(color = CompassTeal, radius = 4.dp.toPx(), center = center)
            }
          }
        }

        // Current-room crystal badge pill in corner
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = ConcreteObsidian.copy(alpha = 0.72f),
          border = BorderStroke(0.8.dp, accent.copy(alpha = 0.7f)),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(5.dp),
        ) {
          Text(
            text = if (isCurrent) "HERE" else if (appCount > 0) "$appCount apps" else elevText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isCurrent) accent else SailclothInk,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      Column {
        Text(
          text = zone.compactLabel,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = TitaniumInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = archetype.doorSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = TitaniumMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun DockUtilityChip(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: Color,
  onClick: () -> Unit,
  testTag: String,
  highlighted: Boolean = false,
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = if (highlighted) tint.copy(alpha = 0.22f) else SteelElevated,
    border = BorderStroke(
      1.dp,
      if (highlighted) tint else SteelOutline.copy(alpha = 0.72f),
    ),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(999.dp))
      .clickable { onClick() }
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(15.dp),
      )
      Spacer(modifier = Modifier.width(5.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = TitaniumInk,
      )
    }
  }
}

@Composable
fun EyeLevelControlCard(
  eyeHeight: Float,
  autoLevelPitch: Boolean,
  onEyeHeightChange: (Float) -> Unit,
  onToggleAutoLevel: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val presets = remember {
    listOf(
      Triple("Low 1.0m", 1.00f, "eye_preset_low"),
      Triple("Eye 1.6m", AppRouterAndStorage.DEFAULT_EYE_HEIGHT, "eye_preset_mid"),
      Triple("High 2.3m", 2.30f, "eye_preset_high"),
    )
  }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = GunmetalSurface.copy(alpha = 0.96f),
    border = BorderStroke(1.dp, CyanConduit.copy(alpha = 0.65f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("eye_level_panel"),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Height,
            contentDescription = null,
            tint = CyanConduit,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = String.format(Locale.US, "Eye Level • %.2f m", eyeHeight),
            style = MaterialTheme.typography.titleSmall,
            color = TitaniumInk,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (autoLevelPitch) SanctuarySage.copy(alpha = 0.28f) else SteelElevated,
            border = BorderStroke(
              1.dp,
              if (autoLevelPitch) SanctuarySage else SteelOutline.copy(alpha = 0.7f),
            ),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable { onToggleAutoLevel() }
              .testTag("auto_level_toggle"),
          ) {
            Text(
              text = if (autoLevelPitch) "Auto-Level ON" else "Auto-Level OFF",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = if (autoLevelPitch) TitaniumInk else TitaniumMuted,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }

          IconButton(
            onClick = onClose,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(32.dp)
              .testTag("eye_level_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close Eye Level Controls",
              tint = TitaniumMuted,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        for ((label, presetHeight, tag) in presets) {
          val selected = abs(eyeHeight - presetHeight) < 0.08f
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) CyanConduit.copy(alpha = 0.26f) else SteelElevated,
            border = BorderStroke(1.dp, if (selected) CyanConduit else SteelOutline.copy(alpha = 0.65f)),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable { onEyeHeightChange(presetHeight) }
              .testTag(tag),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) CyanConduit else TitaniumInk,
              )
            }
          }
        }
      }

      Slider(
        value = eyeHeight.coerceIn(AppRouterAndStorage.MIN_EYE_HEIGHT, AppRouterAndStorage.MAX_EYE_HEIGHT),
        onValueChange = onEyeHeightChange,
        valueRange = AppRouterAndStorage.MIN_EYE_HEIGHT..AppRouterAndStorage.MAX_EYE_HEIGHT,
        colors = SliderDefaults.colors(
          thumbColor = AmberGlow,
          activeTrackColor = CyanConduit,
          inactiveTrackColor = ConcreteObsidian,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("eye_level_slider"),
      )
    }
  }
}
