package com.example

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.theme.AnodizedSlate
import com.example.ui.theme.ArchitecturalCharcoal
import com.example.ui.theme.BrushedCopper
import com.example.ui.theme.ConcentricRadii
import com.example.ui.theme.CyberMotion
import com.example.ui.theme.HairlineBevel
import com.example.ui.theme.MachinedChassis
import com.example.ui.theme.MachinedInk
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.SanctuarySage
import com.example.ui.theme.SteelEtch
import com.example.ui.theme.TabularMonoStyle
import com.example.ui.theme.cyberCornerBrackets
import com.example.ui.theme.cyberTapScale
import com.example.ui.theme.luminousTopRim
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure glowing bottom curve handle — swipe up or tap to reveal the horizontal room teleporter & 4 primary actions.
 * Leaves the 3D viewport completely unobstructed at rest.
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
      .width(128.dp)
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
        .width(112.dp)
        .height(20.dp),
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
      drawPath(
        path = path,
        color = ArchitecturalCharcoal.copy(alpha = 0.78f),
        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
      )
      drawPath(
        path = path,
        brush = Brush.horizontalGradient(
          colors = listOf(
            BrushedCopper.copy(alpha = 0.90f),
            PhosphorCyan.copy(alpha = 0.96f),
            MachinedInk.copy(alpha = 0.85f),
            BrushedCopper.copy(alpha = 0.90f),
          )
        ),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
      )
    }
  }
}

/**
 * Compact persistent HUD pill switching seamlessly between Full 3D Mode and Easy Navigation Mode.
 */
@Composable
fun HudModeSwitchPill(
  viewMode: HomeViewMode,
  onToggleViewMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isEasy = viewMode == HomeViewMode.EASY_HOME
  val accent = if (isEasy) PhosphorCyan else BrushedCopper

  Surface(
    shape = RoundedCornerShape(999.dp),
    color = ArchitecturalCharcoal.copy(alpha = 0.62f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.68f)),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .cyberTapScale(interactionSource)
      .clip(RoundedCornerShape(999.dp))
      .luminousTopRim(16.dp, accentColor = accent, rimAlpha = 0.42f)
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(color = accent),
        onClick = onToggleViewMode,
      )
      .testTag("hud_mode_toggle_pill"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
      Icon(
        imageVector = if (isEasy) Icons.Filled.ViewInAr else Icons.Filled.GridView,
        contentDescription = if (isEasy) "Switch to Full 3D Mode" else "Switch to Easy Mode",
        tint = accent,
        modifier = Modifier.size(15.dp),
      )
      Text(
        text = if (isEasy) "3D VIEW" else "EASY",
        style = TabularMonoStyle,
        fontWeight = FontWeight.Bold,
        color = MachinedInk,
      )
    }
  }
}

/**
 * Lower-screen floating 360-degree analog thumb stick with soft cardinal assist.
 * Invisible at rest; renders a crisp cyan-copper directional ring only while dragging.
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
  val maxRadiusPx = with(density) { 54.dp.toPx() }

  var rootOrigin by remember { mutableStateOf(Offset.Zero) }
  var activeAnchor by remember { mutableStateOf<Offset?>(null) }
  var activeStick by remember { mutableStateOf(0f to 0f) }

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
                val (strafe, forward) = NavigationAndPhysics.computeAnalogMoveStick(
                  rawStrafe = rawStrafe,
                  rawForward = rawForward,
                  deadzone = 0.12f,
                  cardinalAssistDeg = 14f,
                )
                activeStick = strafe to forward
                onMoveInput(strafe, forward)
                change.consume()
              }
            }
          }

          activeAnchor = null
          activeStick = 0f to 0f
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
    val (strafe, forward) = activeStick
    if (anchor != null && (abs(strafe) > 0.01f || abs(forward) > 0.01f)) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val ringRadius = 34.dp.toPx()
        drawCircle(
          color = ArchitecturalCharcoal.copy(alpha = 0.56f),
          radius = ringRadius,
          center = anchor,
        )
        drawCircle(
          color = PhosphorCyan.copy(alpha = 0.45f),
          radius = ringRadius,
          center = anchor,
          style = Stroke(width = 1.5.dp.toPx()),
        )

        val maxOffset = 22.dp.toPx()
        val tip = Offset(
          anchor.x + strafe * maxOffset,
          anchor.y - forward * maxOffset,
        )
        drawLine(
          color = PhosphorCyan.copy(alpha = 0.92f),
          start = anchor,
          end = tip,
          strokeWidth = 2.5.dp.toPx(),
          cap = StrokeCap.Round,
        )
        drawCircle(
          color = BrushedCopper.copy(alpha = 0.96f),
          radius = 5.5.dp.toPx(),
          center = tip,
        )
      }
    }
  }
}

/**
 * Smoked 60% Glass Bottom-Curve Dock:
 * - Semi-transparent dark glass (alpha ~0.60) letting the live 3D room shine cleanly behind it.
 * - Crisp Cyan + Brushed Copper corner L-brackets + 1px luminous top rim + concentric radii.
 * - Horizontal row of Saved Vistas + Frosted Dark Crystal Diorama cards + quick Easy Mode toggle.
 * - Ruthless Subtraction: strictly 4 primary buttons (Camera, All Apps, Ship Deck, Settings)
 *   + 1 "More" button opening the MoreToolsOverflowSheet.
 */
@Composable
fun RoomTeleportDock(
  zones: List<ZoneConfig>,
  currentZone: ZoneConfig?,
  onSelectRoom: (ZoneConfig) -> Unit,
  onQuickCamera: () -> Unit,
  onOpenDrawer: () -> Unit,
  onResetSpawn: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenMoreTools: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  viewMode: HomeViewMode = HomeViewMode.SPATIAL_3D,
  onToggleViewMode: () -> Unit = {},
  savedVistas: List<CameraVista> = emptyList(),
  zoneAppCounts: Map<String, Int> = emptyMap(),
  onSelectVista: (CameraVista) -> Unit = {},
  onDeleteVista: (CameraVista) -> Unit = {},
) {
  val density = LocalDensity.current
  val swipeDownThresholdPx = with(density) { 42.dp.toPx() }
  val dockShape = RoundedCornerShape(
    topStart = ConcentricRadii.DockOuterTop,
    topEnd = ConcentricRadii.DockOuterTop,
  )

  Surface(
    shape = dockShape,
    color = ArchitecturalCharcoal.copy(alpha = 0.60f),
    border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.34f)),
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 720.dp)
      .heightIn(max = 420.dp)
      .clip(dockShape)
      .background(
        Brush.verticalGradient(
          colors = listOf(
            MachinedChassis.copy(alpha = 0.56f),
            ArchitecturalCharcoal.copy(alpha = 0.68f),
          )
        )
      )
      .luminousTopRim(
        cornerRadius = ConcentricRadii.DockOuterTop,
        accentColor = PhosphorCyan,
        rimAlpha = 0.54f,
      )
      .cyberCornerBrackets(
        bracketLength = 15.dp,
        strokeWidth = 1.6.dp,
        inset = 8.dp,
        topColor = PhosphorCyan,
        bottomColor = BrushedCopper,
        alpha = 0.85f,
      )
      .testTag("room_teleport_dock"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(top = 8.dp, bottom = ConcentricRadii.DockPadding),
    ) {
      // Swipe-down dismiss header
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
          .padding(horizontal = ConcentricRadii.DockPadding),
      ) {
        Box(
          modifier = Modifier
            .width(44.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(
              Brush.horizontalGradient(
                listOf(BrushedCopper.copy(alpha = 0.85f), PhosphorCyan.copy(alpha = 0.90f))
              )
            ),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = (currentZone?.name ?: "The Ship Deck").uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MachinedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (currentZone != null) {
                Text(
                  text = currentZone.shortCode,
                  style = TabularMonoStyle,
                  color = PhosphorCyan,
                  maxLines = 1,
                )
              }
            }
            Text(
              text = "Smoked deck optics • Tap any space to teleport",
              style = MaterialTheme.typography.bodySmall,
              color = SteelEtch,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = AnodizedSlate.copy(alpha = 0.72f),
              border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.55f)),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable { onToggleViewMode() }
                .testTag("dock_easy_mode_toggle"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.GridView,
                  contentDescription = "Easy Navigation Mode",
                  tint = PhosphorCyan,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = if (viewMode == HomeViewMode.EASY_HOME) "3D MODE" else "EASY MODE",
                  style = TabularMonoStyle,
                  color = MachinedInk,
                )
              }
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
                tint = MachinedInk,
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Horizontal List of Saved Camera Vistas + 7 Frosted Dark Crystal Diorama Cards
      LazyRow(
        contentPadding = PaddingValues(horizontal = ConcentricRadii.DockPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("room_teleport_list"),
      ) {
        items(savedVistas, key = { "vista_${it.id}" }) { vista ->
          val vistaInteraction = remember { MutableInteractionSource() }
          Surface(
            shape = RoundedCornerShape(ConcentricRadii.CrystalOuter),
            color = MachinedChassis.copy(alpha = 0.60f),
            border = BorderStroke(1.dp, BrushedCopper.copy(alpha = 0.68f)),
            modifier = Modifier
              .width(150.dp)
              .height(126.dp)
              .cyberTapScale(vistaInteraction)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(ConcentricRadii.CrystalOuter))
              .luminousTopRim(ConcentricRadii.CrystalOuter, accentColor = BrushedCopper, rimAlpha = 0.42f)
              .cyberCornerBrackets(
                bracketLength = 9.dp,
                strokeWidth = 1.2.dp,
                inset = 4.dp,
                topColor = BrushedCopper,
                bottomColor = PhosphorCyan,
                alpha = 0.72f,
              )
              .clickable(
                interactionSource = vistaInteraction,
                indication = androidx.compose.material3.ripple(color = BrushedCopper),
              ) { onSelectVista(vista) }
              .testTag("teleport_vista_${vista.id}"),
          ) {
            Column(
              verticalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier
                .fillMaxSize()
                .padding(ConcentricRadii.CrystalPadding),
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
                    style = TabularMonoStyle,
                    color = AmberGlow,
                  )
                }
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(48.dp)
                    .clickable { onDeleteVista(vista) }
                    .testTag("delete_vista_${vista.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Remove Vista",
                    tint = SteelEtch,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Column {
                Text(
                  text = vista.name,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MachinedInk,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "Tap to jump angle",
                  style = MaterialTheme.typography.bodySmall,
                  color = SteelEtch,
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
          FrostedDarkCrystalRoomCard(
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

      Spacer(modifier = Modifier.height(10.dp))

      // Ruthless Subtraction: 4 primary controls (Camera, All Apps, Ship Deck, Settings) + 1 More Tools trigger
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = ConcentricRadii.DockPadding),
      ) {
        DockPrimaryActionButton(
          label = "Camera",
          icon = Icons.Filled.CameraAlt,
          tint = AmberGlow,
          onClick = onQuickCamera,
          testTag = "dock_camera_button",
          modifier = Modifier.weight(1f),
        )
        DockPrimaryActionButton(
          label = "All Apps",
          icon = Icons.Filled.Apps,
          tint = PhosphorCyan,
          onClick = onOpenDrawer,
          testTag = "dock_apps_button",
          modifier = Modifier.weight(1f),
        )
        DockPrimaryActionButton(
          label = "Ship Deck",
          icon = Icons.Filled.Home,
          tint = BrushedCopper,
          onClick = onResetSpawn,
          testTag = "dock_spawn_button",
          modifier = Modifier.weight(1f),
        )
        DockPrimaryActionButton(
          label = "Settings",
          icon = Icons.Filled.Settings,
          tint = SteelEtch,
          onClick = onOpenSettings,
          testTag = "dock_settings_button",
          modifier = Modifier.weight(1f),
        )
        DockPrimaryActionButton(
          label = "More",
          icon = Icons.Filled.MoreHoriz,
          tint = PhosphorCyan,
          onClick = onOpenMoreTools,
          testTag = "dock_more_button",
          highlighted = true,
          modifier = Modifier.weight(0.92f),
        )
      }
    }
  }
}

/**
 * Single Overflow Sheet holding secondary spatial customization & ergonomics tools
 * (Widgets, Wall Art, Room Customizer, Save Vista, Weather Mood, Eye Level, and Room Desk Stepper).
 */
@Composable
fun MoreToolsOverflowSheet(
  currentZone: ZoneConfig?,
  eyeHeight: Float,
  autoLevelPitch: Boolean,
  isEyeLevelPanelOpen: Boolean,
  skyMoodPreset: SkyMoodPreset,
  currentTargetedStation: StationProp?,
  onOpenWidgets: () -> Unit,
  onOpenWallArt: () -> Unit,
  onOpenRoomCustomizer: () -> Unit,
  onSaveVista: () -> Unit,
  onCycleSkyMood: () -> Unit,
  onToggleEyeLevelPanel: () -> Unit,
  onEyeHeightChange: (Float) -> Unit,
  onToggleAutoLevelPitch: () -> Unit,
  onCycleRoomStation: (Int) -> Unit,
  onOpenGlyphLauncher: () -> Unit = {},
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val sheetShape = RoundedCornerShape(
    topStart = ConcentricRadii.SheetOuter,
    topEnd = ConcentricRadii.SheetOuter,
  )

  val scrollState = rememberScrollState()
  LaunchedEffect(isEyeLevelPanelOpen) {
    if (isEyeLevelPanelOpen) {
      scrollState.animateScrollTo(scrollState.maxValue)
    }
  }

  Surface(
    shape = sheetShape,
    color = ArchitecturalCharcoal.copy(alpha = 0.64f),
    border = BorderStroke(1.dp, BrushedCopper.copy(alpha = 0.36f)),
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 680.dp)
      .heightIn(max = 560.dp)
      .clip(sheetShape)
      .luminousTopRim(ConcentricRadii.SheetOuter, accentColor = BrushedCopper, rimAlpha = 0.50f)
      .cyberCornerBrackets(
        bracketLength = 14.dp,
        strokeWidth = 1.5.dp,
        inset = 8.dp,
        topColor = BrushedCopper,
        bottomColor = PhosphorCyan,
        alpha = 0.82f,
      )
      .testTag("more_tools_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(ConcentricRadii.SheetPadding)
        .verticalScroll(scrollState),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "MORE TOOLS",
            style = MaterialTheme.typography.titleMedium,
            color = MachinedInk,
          )
          Text(
            text = "Space customization, wall mounts & camera ergonomics",
            style = MaterialTheme.typography.bodySmall,
            color = SteelEtch,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = onOpenGlyphLauncher,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = "Open letter glyph app launcher" }
            .testTag("dock_glyph_launcher_button"),
        ) {
          Text("A", style = MaterialTheme.typography.titleLarge, color = PhosphorCyan)
        }
        IconButton(
          onClick = onClose,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("more_tools_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Close More Tools",
            tint = MachinedInk,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Room Station Stepper (Prev / Next Desk)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        val prevInteraction = remember { MutableInteractionSource() }
        Surface(
          shape = RoundedCornerShape(ConcentricRadii.SheetInnerRow),
          color = MachinedChassis,
          border = BorderStroke(1.dp, HairlineBevel),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .cyberTapScale(prevInteraction)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(ConcentricRadii.SheetInnerRow))
            .clickable(
              interactionSource = prevInteraction,
              indication = androidx.compose.material3.ripple(color = PhosphorCyan),
            ) { onCycleRoomStation(-1) }
            .testTag("dock_prev_station_button"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous Desk", tint = PhosphorCyan, modifier = Modifier.size(18.dp))
            Text("Prev", style = MaterialTheme.typography.labelMedium, color = MachinedInk)
          }
        }
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = currentTargetedStation?.title ?: "${currentZone?.compactLabel ?: "Bridge"} Stations",
            style = MaterialTheme.typography.labelLarge,
            color = MachinedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "ACTIVE DESK FOCUS",
            style = TabularMonoStyle,
            color = SteelEtch,
          )
        }
        val nextInteraction = remember { MutableInteractionSource() }
        Surface(
          shape = RoundedCornerShape(ConcentricRadii.SheetInnerRow),
          color = MachinedChassis,
          border = BorderStroke(1.dp, HairlineBevel),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .cyberTapScale(nextInteraction)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(ConcentricRadii.SheetInnerRow))
            .clickable(
              interactionSource = nextInteraction,
              indication = androidx.compose.material3.ripple(color = PhosphorCyan),
            ) { onCycleRoomStation(1) }
            .testTag("dock_next_station_button"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Text("Next", style = MaterialTheme.typography.labelMedium, color = MachinedInk)
            Icon(Icons.Filled.ChevronRight, contentDescription = "Next Desk", tint = PhosphorCyan, modifier = Modifier.size(18.dp))
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Secondary Tools Grid (2 columns x 3 rows, all >= 48dp touch targets & concentric 14.dp corners)
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OverflowToolTile(
          title = "Widgets",
          subtitle = "Mount live panels",
          icon = Icons.Filled.Widgets,
          tint = SanctuarySage,
          onClick = onOpenWidgets,
          testTag = "dock_widgets_button",
          modifier = Modifier.weight(1f),
        )
        OverflowToolTile(
          title = "Wall Art",
          subtitle = "Edit frames & notes",
          icon = Icons.Filled.Image,
          tint = AmberGlow,
          onClick = onOpenWallArt,
          testTag = "dock_art_button",
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OverflowToolTile(
          title = "Customize",
          subtitle = currentZone?.compactLabel ?: "Room Finish",
          icon = Icons.Filled.Palette,
          tint = PhosphorCyan,
          onClick = onOpenRoomCustomizer,
          testTag = "dock_customize_room_button",
          modifier = Modifier.weight(1f),
        )
        OverflowToolTile(
          title = "Save Vista",
          subtitle = "Bookmark camera",
          icon = Icons.Filled.BookmarkAdd,
          tint = BrushedCopper,
          onClick = onSaveVista,
          testTag = "dock_save_vista_button",
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OverflowToolTile(
          title = "Weather",
          subtitle = skyMoodPreset.label,
          icon = Icons.Filled.WbTwilight,
          tint = AmberGlow,
          onClick = onCycleSkyMood,
          testTag = "dock_sky_mood_button",
          modifier = Modifier.weight(1f),
        )
        OverflowToolTile(
          title = "Eye Level",
          subtitle = String.format(Locale.US, "%.2fm", eyeHeight),
          icon = Icons.Filled.Height,
          tint = PhosphorCyan,
          highlighted = isEyeLevelPanelOpen,
          onClick = onToggleEyeLevelPanel,
          testTag = "dock_eye_level_button",
          modifier = Modifier.weight(1f),
        )
      }

      AnimatedVisibility(
        visible = isEyeLevelPanelOpen,
        enter = expandVertically(animationSpec = CyberMotion.easeOutTween()) + fadeIn(animationSpec = CyberMotion.easeOutTween(160)),
        exit = shrinkVertically(animationSpec = CyberMotion.easeOutTween(180)) + fadeOut(animationSpec = CyberMotion.easeOutTween(140)),
      ) {
        Column {
          Spacer(modifier = Modifier.height(10.dp))
          EyeLevelControlCard(
            eyeHeight = eyeHeight,
            autoLevelPitch = autoLevelPitch,
            onEyeHeightChange = onEyeHeightChange,
            onToggleAutoLevel = onToggleAutoLevelPitch,
            onClose = onToggleEyeLevelPanel,
          )
        }
      }
    }
  }
}

/**
 * Frosted Dark Crystal Diorama Card:
 * Translucent dark architectural chassis + 1px luminous top-edge rim + concentric inner crystal preview (20.dp = 12.dp + 8.dp).
 */
@Composable
private fun FrostedDarkCrystalRoomCard(
  zone: ZoneConfig,
  archetype: RoomThemeArchetype,
  accent: Color,
  floorTint: Color,
  isCurrent: Boolean,
  appCount: Int,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val elevText = when {
    zone.baseFloorY > 0.1f -> String.format(Locale.US, "+%.1fm", zone.baseFloorY)
    zone.baseFloorY < -0.1f -> String.format(Locale.US, "%.1fm", zone.baseFloorY)
    else -> "0.0m"
  }
  val frostedFill = Brush.verticalGradient(
    colors = listOf(
      if (isCurrent) accent.copy(alpha = 0.24f) else AnodizedSlate.copy(alpha = 0.46f),
      MachinedChassis.copy(alpha = 0.62f),
      floorTint.copy(alpha = 0.24f),
    ),
  )

  Surface(
    shape = RoundedCornerShape(ConcentricRadii.CrystalOuter),
    color = Color.Transparent,
    border = BorderStroke(
      width = if (isCurrent) 1.4.dp else 1.dp,
      color = if (isCurrent) accent.copy(alpha = 0.90f) else PhosphorCyan.copy(alpha = 0.24f),
    ),
    modifier = Modifier
      .width(154.dp)
      .height(126.dp)
      .cyberTapScale(interactionSource)
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(ConcentricRadii.CrystalOuter))
      .background(frostedFill)
      .luminousTopRim(
        cornerRadius = ConcentricRadii.CrystalOuter,
        accentColor = accent,
        rimAlpha = if (isCurrent) 0.72f else 0.40f,
      )
      .cyberCornerBrackets(
        bracketLength = 9.dp,
        strokeWidth = 1.2.dp,
        inset = 4.dp,
        topColor = accent,
        bottomColor = BrushedCopper,
        alpha = if (isCurrent) 0.95f else 0.62f,
      )
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(color = accent),
        onClick = onClick,
      )
      .testTag("teleport_room_${zone.id}"),
  ) {
    Column(
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxSize()
        .padding(ConcentricRadii.CrystalPadding),
    ) {
      // Inner Concentric Crystal Diorama Viewport (20.dp outer - 8.dp padding = 12.dp)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .clip(RoundedCornerShape(ConcentricRadii.CrystalInnerPreview))
          .background(
            Brush.verticalGradient(
              colors = listOf(
                ArchitecturalCharcoal.copy(alpha = 0.56f),
                floorTint.copy(alpha = 0.34f),
              ),
            )
          )
          .luminousTopRim(
            cornerRadius = ConcentricRadii.CrystalInnerPreview,
            accentColor = accent,
            rimAlpha = 0.24f,
          )
          .testTag("crystal_preview_${zone.id}"),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val w = size.width
          val h = size.height
          // Diagonal frosted refraction glint
          drawLine(
            color = MachinedInk.copy(alpha = 0.12f),
            start = Offset(w * 0.08f, 0f),
            end = Offset(w * 0.40f, h),
            strokeWidth = 6.dp.toPx(),
          )
          drawLine(
            color = MachinedInk.copy(alpha = 0.06f),
            start = Offset(w * 0.26f, 0f),
            end = Offset(w * 0.56f, h),
            strokeWidth = 2.dp.toPx(),
          )

          when (archetype) {
            RoomThemeArchetype.SHIP_DECK -> {
              drawRect(
                color = PhosphorCyan.copy(alpha = 0.24f),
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
              val cellW = w / 6f
              for (col in 0 until 6) {
                drawRect(
                  color = if (col % 2 == 0) MachinedInk.copy(alpha = 0.38f) else ArchitecturalCharcoal.copy(alpha = 0.78f),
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
                color = BrushedCopper,
                radius = 4.dp.toPx(),
                center = Offset(w * 0.50f, h * 0.52f),
              )
            }

            RoomThemeArchetype.AI_LAB -> {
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
              drawPath(path = diamond, color = MachinedInk.copy(alpha = 0.7f), style = Stroke(width = 1.2.dp.toPx()))
              drawOval(
                color = accent.copy(alpha = 0.48f),
                topLeft = Offset(w * 0.22f, h * 0.32f),
                size = Size(w * 0.56f, h * 0.36f),
                style = Stroke(width = 1.4.dp.toPx()),
              )
            }

            RoomThemeArchetype.LIBRARY -> {
              val spineCols = listOf(Color(0xFF9C4B3E), SanctuarySage, BrushedCopper, Color(0xFF4B6C8B))
              for (b in 0 until 6) {
                drawRoundRect(
                  color = spineCols[b % spineCols.size].copy(alpha = 0.85f),
                  topLeft = Offset(w * (0.14f + b * 0.12f), h * 0.24f),
                  size = Size(w * 0.085f, h * 0.56f),
                  cornerRadius = CornerRadius(2.dp.toPx()),
                )
              }
              drawCircle(
                color = BrushedCopper.copy(alpha = 0.35f),
                radius = 12.dp.toPx(),
                center = Offset(w * 0.82f, h * 0.28f),
              )
            }

            RoomThemeArchetype.WORKSHOP -> {
              for (row in 0 until 3) {
                val y = h * (0.28f + row * 0.20f)
                drawLine(
                  color = if (row == 0) accent else PhosphorCyan.copy(alpha = 0.72f),
                  start = Offset(w * 0.18f, y),
                  end = Offset(w * (0.82f - row * 0.16f), y),
                  strokeWidth = 2.6.dp.toPx(),
                  cap = StrokeCap.Round,
                )
              }
            }

            RoomThemeArchetype.STUDIO -> {
              val bars = floatArrayOf(0.38f, 0.78f, 0.55f, 0.88f, 0.48f, 0.70f)
              bars.forEachIndexed { idx, frac ->
                val bx = w * (0.18f + idx * 0.115f)
                val barH = h * 0.68f * frac
                drawRoundRect(
                  color = if (idx % 2 == 0) accent else PhosphorCyan,
                  topLeft = Offset(bx, h * 0.82f - barH),
                  size = Size(6.dp.toPx(), barH),
                  cornerRadius = CornerRadius(3.dp.toPx()),
                )
              }
            }

            RoomThemeArchetype.VAULT -> {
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
                  color = MachinedInk.copy(alpha = 0.62f),
                  start = Offset(center.x - dx, center.y - dy),
                  end = Offset(center.x + dx, center.y + dy),
                  strokeWidth = 1.4.dp.toPx(),
                )
              }
              drawCircle(color = PhosphorCyan, radius = 4.dp.toPx(), center = center)
            }
          }
        }

        // Tabular monospace badge pill in corner
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = ArchitecturalCharcoal.copy(alpha = 0.82f),
          border = BorderStroke(0.8.dp, accent.copy(alpha = 0.72f)),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(5.dp),
        ) {
          Text(
            text = if (isCurrent) "HERE" else if (appCount > 0) "$appCount" else elevText,
            style = TabularMonoStyle,
            color = if (isCurrent) accent else MachinedInk,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      Column(modifier = Modifier.padding(horizontal = 2.dp)) {
        Text(
          text = zone.compactLabel,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MachinedInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = archetype.doorSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = SteelEtch,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun DockPrimaryActionButton(
  label: String,
  icon: ImageVector,
  tint: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val shape = RoundedCornerShape(ConcentricRadii.DockInnerSection)
  Surface(
    shape = shape,
    color = if (highlighted) tint.copy(alpha = 0.24f) else MachinedChassis.copy(alpha = 0.64f),
    border = BorderStroke(1.dp, if (highlighted) tint.copy(alpha = 0.85f) else PhosphorCyan.copy(alpha = 0.22f)),
    modifier = modifier
      .heightIn(min = 54.dp)
      .cyberTapScale(interactionSource)
      .minimumInteractiveComponentSize()
      .clip(shape)
      .luminousTopRim(ConcentricRadii.DockInnerSection, accentColor = tint, rimAlpha = 0.38f)
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(color = tint),
        onClick = onClick,
      )
      .testTag(testTag),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MachinedInk,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun OverflowToolTile(
  title: String,
  subtitle: String,
  icon: ImageVector,
  tint: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val shape = RoundedCornerShape(ConcentricRadii.SheetInnerRow)
  Surface(
    shape = shape,
    color = if (highlighted) tint.copy(alpha = 0.22f) else MachinedChassis.copy(alpha = 0.66f),
    border = BorderStroke(1.dp, if (highlighted) tint else PhosphorCyan.copy(alpha = 0.22f)),
    modifier = modifier
      .heightIn(min = 56.dp)
      .cyberTapScale(interactionSource)
      .minimumInteractiveComponentSize()
      .clip(shape)
      .luminousTopRim(ConcentricRadii.SheetInnerRow, accentColor = tint, rimAlpha = 0.36f)
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(color = tint),
        onClick = onClick,
      )
      .testTag(testTag),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(tint.copy(alpha = 0.16f)),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = tint,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = MachinedInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = TabularMonoStyle,
          color = SteelEtch,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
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
    shape = RoundedCornerShape(ConcentricRadii.SheetInnerRow),
    color = MachinedChassis,
    border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.60f)),
    modifier = modifier
      .fillMaxWidth()
      .luminousTopRim(ConcentricRadii.SheetInnerRow, accentColor = PhosphorCyan, rimAlpha = 0.36f)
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
            tint = PhosphorCyan,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = String.format(Locale.US, "EYE %.2f m", eyeHeight),
            style = TabularMonoStyle,
            color = MachinedInk,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (autoLevelPitch) SanctuarySage.copy(alpha = 0.24f) else AnodizedSlate,
            border = BorderStroke(
              1.dp,
              if (autoLevelPitch) SanctuarySage else HairlineBevel,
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
              color = if (autoLevelPitch) MachinedInk else SteelEtch,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }

          IconButton(
            onClick = onClose,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("eye_level_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close Eye Level Controls",
              tint = SteelEtch,
              modifier = Modifier.size(18.dp),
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
            color = if (selected) PhosphorCyan.copy(alpha = 0.24f) else AnodizedSlate,
            border = BorderStroke(1.dp, if (selected) PhosphorCyan else HairlineBevel),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable { onEyeHeightChange(presetHeight) }
              .testTag(tag),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) PhosphorCyan else MachinedInk,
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
          thumbColor = BrushedCopper,
          activeTrackColor = PhosphorCyan,
          inactiveTrackColor = ArchitecturalCharcoal,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("eye_level_slider"),
      )
    }
  }
}
