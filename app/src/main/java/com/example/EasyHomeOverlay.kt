package com.example

import android.appwidget.AppWidgetHostView
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AnodizedSlate
import com.example.ui.theme.ArchitecturalCharcoal
import com.example.ui.theme.BrushedCopper
import com.example.ui.theme.ConcentricRadii
import com.example.ui.theme.HairlineBevel
import com.example.ui.theme.MachinedChassis
import com.example.ui.theme.MachinedInk
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.SanctuarySage
import com.example.ui.theme.SignalTerracotta
import com.example.ui.theme.SteelEtch
import com.example.ui.theme.TabularMonoStyle
import com.example.ui.theme.cyberCornerBrackets
import com.example.ui.theme.cyberTapScale
import com.example.ui.theme.luminousTopRim

/**
 * Easy Navigation Mode: a smoked 62% glass everyday-phone dashboard layered over the live 3D room.
 * Combines zero-friction traditional launcher speed (search, quick actions, alerts, room-grouped shelves,
 * live widgets, work-profile filter) with instant 1-tap jumps to any 3D Atelier room or desk.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EasyHomeOverlay(
  state: AtriumUiState,
  world: AtelierWorld,
  onToggleViewMode: () -> Unit,
  onSearchChange: (String) -> Unit,
  onLaunchApp: (LaunchableApp) -> Unit,
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap? = { null },
  onLongPressApp: (LaunchableApp) -> Unit,
  onVisitStation: (StationProp) -> Unit,
  onSelectRoom: (ZoneConfig) -> Unit,
  onQuickCamera: () -> Unit,
  onQuickPhone: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenRoomCustomizer: () -> Unit,
  onOpenWidgets: () -> Unit,
  onOpenDrawer: () -> Unit,
  onOpenGlyphLauncher: () -> Unit = {},
  onResetSpawn: () -> Unit,
  onOpenNotificationAccess: () -> Unit,
  createHostView: (CustomWidgetItem) -> AppWidgetHostView? = { null },
  widgetHostRevision: Int = 0,
  modifier: Modifier = Modifier,
) {
  var selectedZoneFilter by remember { mutableStateOf<String?>(null) }
  var workProfileOnly by remember { mutableStateOf(false) }

  val filteredApps = remember(state.installedApps, state.searchQuery, workProfileOnly) {
    val q = state.searchQuery.trim()
    state.installedApps.filter { app ->
      val profileMatch = !workProfileOnly || app.isWorkProfile
      val queryMatch = q.isEmpty() ||
        app.displayName.contains(q, ignoreCase = true) ||
        app.packageName.contains(q, ignoreCase = true)
      profileMatch && queryMatch
    }
  }

  val hasWorkApps = remember(state.installedApps) {
    state.installedApps.any { it.isWorkProfile }
  }

  // Group apps cleanly by the 3D Atelier room their bound station lives in; unassigned apps go to "Other"
  val appsByRoom = remember(filteredApps, state.appToStationMap, world.zones) {
    val buckets = LinkedHashMap<String, MutableList<Pair<LaunchableApp, StationProp?>>>()
    for (zone in world.zones) {
      buckets[zone.id] = ArrayList()
    }
    buckets["other"] = ArrayList()
    for (app in filteredApps) {
      val st = state.appToStationMap[app.key]
      val zId = st?.zoneId
      if (zId != null && buckets.containsKey(zId)) {
        buckets[zId]!!.add(app to st)
      } else {
        buckets["other"]!!.add(app to st)
      }
    }
    buckets
  }

  val alertApps = remember(state.activeAlertPackages, state.installedApps) {
    if (state.activeAlertPackages.isEmpty()) emptyList()
    else state.installedApps.filter { it.packageName in state.activeAlertPackages }.take(8)
  }

  val isSearching = state.searchQuery.isNotBlank()
  val spatialMatches = remember(state.searchQuery, world.zones, state.activeStations, world.stations) {
    findLauncherSpatialMatches(
      state.searchQuery,
      world.zones,
      state.activeStations.ifEmpty { world.stations },
    )
  }
  val zonesToShow = remember(world.zones, selectedZoneFilter, appsByRoom, isSearching, state.currentZone?.id) {
    if (selectedZoneFilter != null) {
      world.zones.filter { it.id == selectedZoneFilter }
    } else {
      world.zones.filter {
        (appsByRoom[it.id]?.isNotEmpty() == true) || (!isSearching && it.id == state.currentZone?.id)
      }.let { matched ->
        if (matched.isNotEmpty() || isSearching) matched else world.zones
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            ArchitecturalCharcoal.copy(alpha = 0.54f),
            ArchitecturalCharcoal.copy(alpha = 0.64f),
            ArchitecturalCharcoal.copy(alpha = 0.70f),
          )
        )
      )
      .testTag("easy_mode_dashboard"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp)
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      // Top Smoked Cyber-Glass Telemetry Header + Seamless 3D Mode Switch
      Surface(
        shape = RoundedCornerShape(ConcentricRadii.SheetOuter),
        color = MachinedChassis.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.36f)),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(ConcentricRadii.SheetOuter))
          .luminousTopRim(ConcentricRadii.SheetOuter, accentColor = PhosphorCyan, rimAlpha = 0.48f)
          .cyberCornerBrackets(
            bracketLength = 12.dp,
            strokeWidth = 1.4.dp,
            inset = 6.dp,
            topColor = PhosphorCyan,
            bottomColor = BrushedCopper,
            alpha = 0.85f,
          ),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = state.telemetry?.timeText ?: "ATRIUM",
                style = MaterialTheme.typography.headlineMedium,
                color = MachinedInk,
                maxLines = 1,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (state.telemetry != null) {
                  Text(
                    text = state.telemetry.dateText,
                    style = TabularMonoStyle,
                    color = SteelEtch,
                    maxLines = 1,
                  )
                }
                Text(
                  text = (state.currentZone?.compactLabel ?: "Ship Deck").uppercase(),
                  style = TabularMonoStyle,
                  color = PhosphorCyan,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onOpenGlyphLauncher,
                modifier = Modifier
                  .size(48.dp)
                  .semantics { contentDescription = "Open letter glyph app launcher" }
                  .testTag("easy_glyph_launcher_button"),
              ) {
                Text("A", style = MaterialTheme.typography.titleLarge, color = PhosphorCyan)
              }
              HudModeSwitchPill(
                viewMode = HomeViewMode.EASY_HOME,
                onToggleViewMode = onToggleViewMode,
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // Power, Thermal & Battery Telemetry Strip
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            state.telemetry?.let { tel ->
              val batTint = when {
                tel.isCharging -> SanctuarySage
                tel.batteryPct <= 20 -> SignalTerracotta
                else -> PhosphorCyan
              }
              TelemetryChip(
                icon = if (tel.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                label = "${tel.batteryPct}%",
                tint = batTint,
              )
            }
            if (state.powerSaveActive) {
              TelemetryChip(
                icon = Icons.Filled.BatterySaver,
                label = "ECO 30FPS",
                tint = AmberGlow,
              )
            }
            if (state.thermalWarningLabel != null) {
              TelemetryChip(
                icon = Icons.Filled.Thermostat,
                label = state.thermalWarningLabel,
                tint = SignalTerracotta,
              )
            }
            Spacer(modifier = Modifier.weight(1f))
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = AnodizedSlate.copy(alpha = 0.70f),
              border = BorderStroke(1.dp, BrushedCopper.copy(alpha = 0.55f)),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onResetSpawn)
                .testTag("easy_ship_deck_pill"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              ) {
                Icon(Icons.Filled.Home, contentDescription = null, tint = BrushedCopper, modifier = Modifier.size(13.dp))
                Text("DECK", style = TabularMonoStyle, color = MachinedInk)
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Live Search Bar + Work Profile Toggle
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OutlinedTextField(
          value = state.searchQuery,
          onValueChange = onSearchChange,
          singleLine = true,
          placeholder = { Text("Search apps, rooms, desks…", color = SteelEtch) },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = PhosphorCyan) },
          trailingIcon = {
            if (state.searchQuery.isNotEmpty()) {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = SteelEtch)
              }
            }
          },
          shape = RoundedCornerShape(16.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MachinedInk,
            unfocusedTextColor = MachinedInk,
            focusedBorderColor = PhosphorCyan,
            unfocusedBorderColor = HairlineBevel,
            focusedContainerColor = MachinedChassis.copy(alpha = 0.66f),
            unfocusedContainerColor = MachinedChassis.copy(alpha = 0.58f),
          ),
          modifier = Modifier
            .weight(1f)
            .testTag("easy_search_input"),
        )
        if (hasWorkApps) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (workProfileOnly) PhosphorCyan.copy(alpha = 0.25f) else MachinedChassis.copy(alpha = 0.60f),
            border = BorderStroke(1.dp, if (workProfileOnly) PhosphorCyan else HairlineBevel),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(14.dp))
              .clickable { workProfileOnly = !workProfileOnly }
              .testTag("easy_work_filter"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
              Icon(
                imageVector = Icons.Filled.Work,
                contentDescription = "Filter Work Apps",
                tint = if (workProfileOnly) PhosphorCyan else SteelEtch,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Scrollable Dashboard Body
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
      ) {
        if (isSearching && spatialMatches.rooms.isNotEmpty()) {
          item(key = "spatial_room_matches") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("ROOM MATCHES", style = TabularMonoStyle, color = BrushedCopper)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(spatialMatches.rooms, key = { "search_room_" + it.id }) { zone ->
                  SpatialSearchResultChip(
                    title = zone.name,
                    detail = zone.shortCode,
                    accent = Color(zone.accentColor or 0xFF000000.toInt()),
                    testTag = "easy_search_room_" + zone.id,
                    onClick = { onSelectRoom(zone) },
                  )
                }
              }
            }
          }
        }

        if (isSearching && spatialMatches.desks.isNotEmpty()) {
          item(key = "spatial_desk_matches") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("DESK MATCHES", style = TabularMonoStyle, color = PhosphorCyan)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(spatialMatches.desks.take(6), key = { "search_desk_" + it.id }) { station ->
                  val zoneLabel = world.zones.firstOrNull { it.id == station.zoneId }?.compactLabel
                    ?: station.zoneId
                  SpatialSearchResultChip(
                    title = station.title,
                    detail = zoneLabel,
                    accent = Color(station.accentColor or 0xFF000000.toInt()),
                    testTag = "easy_search_desk_" + station.id,
                    onClick = { onVisitStation(station) },
                  )
                }
              }
            }
          }
        }

        if (isSearching && filteredApps.isEmpty() && spatialMatches.rooms.isEmpty() && spatialMatches.desks.isEmpty()) {
          item(key = "no_spatial_search_results") {
            Text(
              text = "No matching apps, rooms or desks",
              style = MaterialTheme.typography.bodyMedium,
              color = SteelEtch,
              modifier = Modifier.padding(vertical = 12.dp),
            )
          }
        }

        // 1. Quick Actions Strip (hidden while actively searching so matches surface immediately)
        if (!isSearching) {
          item(key = "quick_actions") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                EasyActionChip("Camera", Icons.Filled.CameraAlt, AmberGlow, "easy_action_camera", onQuickCamera)
              }
              item {
                EasyActionChip("Phone", Icons.Filled.Phone, PhosphorCyan, "easy_action_phone", onQuickPhone)
              }
              item {
                EasyActionChip("All Apps", Icons.Filled.Apps, PhosphorCyan, "easy_action_drawer", onOpenDrawer)
              }
              item {
                EasyActionChip("Widgets", Icons.Filled.Widgets, SanctuarySage, "easy_action_widgets", onOpenWidgets)
              }
              item {
                EasyActionChip("Rooms", Icons.Filled.Palette, BrushedCopper, "easy_action_customize", onOpenRoomCustomizer)
              }
              item {
                EasyActionChip("Settings", Icons.Filled.Settings, SteelEtch, "easy_action_settings", onOpenSettings)
              }
            }
          }
        }

        // 2. Active Notifications Strip (hidden during active search)
        if (!isSearching && (alertApps.isNotEmpty() || !state.notificationAccessGranted)) {
          item(key = "alerts_strip") {
            if (alertApps.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "ACTIVE ALERTS (${alertApps.size})",
                  style = TabularMonoStyle,
                  color = BrushedCopper,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(alertApps, key = { "alert_${it.key}" }) { app ->
                    val station = state.appToStationMap[app.key]
                    val locked = station?.action == PropAction.LAUNCH_BIOMETRIC_CONFIRMATION
                    Surface(
                      shape = RoundedCornerShape(14.dp),
                      color = MachinedChassis.copy(alpha = 0.66f),
                      border = BorderStroke(1.dp, BrushedCopper.copy(alpha = 0.72f)),
                      modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onLaunchApp(app) }
                        .testTag("easy_alert_${app.packageName}"),
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                      ) {
                        Icon(
                          imageVector = if (locked) Icons.Filled.Lock else Icons.Filled.NotificationsActive,
                          contentDescription = null,
                          tint = if (locked) AmberGlow else BrushedCopper,
                          modifier = Modifier.size(15.dp),
                        )
                        Text(
                          text = app.displayName,
                          style = MaterialTheme.typography.labelMedium,
                          color = MachinedInk,
                          maxLines = 1,
                        )
                      }
                    }
                  }
                }
              }
            } else {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MachinedChassis.copy(alpha = 0.56f),
                border = BorderStroke(1.dp, HairlineBevel),
                modifier = Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable(onClick = onOpenNotificationAccess),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                  Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = PhosphorCyan, modifier = Modifier.size(16.dp))
                  Text(
                    text = "Enable live notification badges in Easy & 3D rooms",
                    style = MaterialTheme.typography.bodySmall,
                    color = SteelEtch,
                  )
                }
              }
            }
          }
        }

        // 3. Pinned & Frequent Row (hidden during active search)
        if (state.searchQuery.isBlank() && state.frequentApps.isNotEmpty()) {
          item(key = "frequent_row") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "FREQUENT & PINNED",
                style = TabularMonoStyle,
                color = PhosphorCyan,
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.frequentApps, key = { "easy_freq_${it.key}" }) { app ->
                  val station = state.appToStationMap[app.key]
                  EasyAppIconCard(
                    app = app,
                    station = station,
                    loadAppIcon = loadAppIcon,
                    onClick = { onLaunchApp(app) },
                    onLongClick = { onLongPressApp(app) },
                  )
                }
              }
            }
          }
        }

        // 4. Embedded Live Widgets Strip (capped at 2 lightweight panels when not searching)
        if (state.searchQuery.isBlank() && state.widgets.isNotEmpty()) {
          item(key = "widgets_strip") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "ATELIER PANELS",
                style = TabularMonoStyle,
                color = SanctuarySage,
              )
              state.widgets.take(2).forEach { w ->
                EasyEmbeddedWidgetCard(
                  item = w,
                  createHostView = createHostView,
                  hostRevision = widgetHostRevision,
                )
              }
            }
          }
        }

        // 5. Room Filter Chips (hidden during search so matching desks sit immediately below input)
        if (!isSearching) {
          item(key = "room_filters") {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
              RoomFilterPill(
                label = "All Spaces",
                accent = PhosphorCyan,
                selected = selectedZoneFilter == null,
                onClick = { selectedZoneFilter = null },
                tag = "easy_filter_all",
              )
            }
            items(world.zones, key = { "filter_${it.id}" }) { zone ->
              val accent = Color(zone.accentColor or 0xFF000000.toInt())
              RoomFilterPill(
                label = zone.compactLabel,
                accent = accent,
                selected = selectedZoneFilter == zone.id,
                onClick = {
                  selectedZoneFilter = if (selectedZoneFilter == zone.id) null else zone.id
                },
                tag = "easy_filter_${zone.id}",
              )
            }
          }
          }
        }

        // 6. Room-Mapped App Shelves (each room with instant Jump-to-Room button + assigned apps)
        items(zonesToShow, key = { "shelf_${it.id}" }) { zone ->
          val roomEntries = appsByRoom[zone.id].orEmpty()
          val accent = Color(zone.accentColor or 0xFF000000.toInt())
          EasyRoomShelfCard(
            title = zone.name,
            subtitle = RoomThemeArchetype.forZone(zone.id).doorSubtitle,
            accent = accent,
            entries = roomEntries,
            onEnterRoom = { onSelectRoom(zone) },
            onLaunchApp = onLaunchApp,
            loadAppIcon = loadAppIcon,
            onLongPressApp = onLongPressApp,
            onVisitStation = onVisitStation,
            testTag = "easy_room_shelf_${zone.id}",
          )
        }

        // 7. Unassigned / Other Installed Apps shelf
        val otherEntries = appsByRoom["other"].orEmpty()
        if (selectedZoneFilter == null && otherEntries.isNotEmpty()) {
          item(key = "shelf_other") {
            EasyRoomShelfCard(
              title = "Library Overflow",
              subtitle = "Long-press any app to dock it onto a 3D desk or wall rail",
              accent = SteelEtch,
              entries = otherEntries,
              onEnterRoom = null,
              onLaunchApp = onLaunchApp,
              loadAppIcon = loadAppIcon,
              onLongPressApp = onLongPressApp,
              onVisitStation = onVisitStation,
              testTag = "easy_room_shelf_other",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TelemetryChip(
  icon: ImageVector,
  label: String,
  tint: Color,
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = ArchitecturalCharcoal.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
      Text(label, style = TabularMonoStyle, color = MachinedInk)
    }
  }
}

@Composable
private fun EasyActionChip(
  label: String,
  icon: ImageVector,
  tint: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MachinedChassis.copy(alpha = 0.64f),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.50f)),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .cyberTapScale(interactionSource)
      .clip(RoundedCornerShape(14.dp))
      .luminousTopRim(14.dp, accentColor = tint, rimAlpha = 0.34f)
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(color = tint),
        onClick = onClick,
      )
      .testTag(testTag),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(17.dp))
      Text(label, style = MaterialTheme.typography.labelMedium, color = MachinedInk)
    }
  }
}

@Composable
private fun RoomFilterPill(
  label: String,
  accent: Color,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = if (selected) accent.copy(alpha = 0.28f) else MachinedChassis.copy(alpha = 0.58f),
    border = BorderStroke(1.dp, if (selected) accent else HairlineBevel),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
      .testTag(tag),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = if (selected) MachinedInk else SteelEtch,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
    )
  }
}

@Composable
private fun EasyRoomShelfCard(
  title: String,
  subtitle: String,
  accent: Color,
  entries: List<Pair<LaunchableApp, StationProp?>>,
  onEnterRoom: (() -> Unit)?,
  onLaunchApp: (LaunchableApp) -> Unit,
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap?,
  onLongPressApp: (LaunchableApp) -> Unit,
  onVisitStation: (StationProp) -> Unit,
  testTag: String,
) {
  val shape = RoundedCornerShape(ConcentricRadii.CrystalOuter)
  Surface(
    shape = shape,
    color = MachinedChassis.copy(alpha = 0.60f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .luminousTopRim(ConcentricRadii.CrystalOuter, accentColor = accent, rimAlpha = 0.36f)
      .cyberCornerBrackets(
        bracketLength = 10.dp,
        strokeWidth = 1.2.dp,
        inset = 5.dp,
        topColor = accent,
        bottomColor = BrushedCopper,
        alpha = 0.72f,
      )
      .testTag(testTag),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MachinedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = SteelEtch,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (onEnterRoom != null) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = accent.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onEnterRoom),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            ) {
              Icon(Icons.Filled.Place, contentDescription = "Jump into $title", tint = accent, modifier = Modifier.size(14.dp))
              Text("ENTER", style = TabularMonoStyle, color = MachinedInk)
            }
          }
        }
      }

      if (entries.isEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "No matching apps docked in this space",
          style = MaterialTheme.typography.bodySmall,
          color = SteelEtch,
        )
      } else {
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          items(entries, key = { (app, _) -> "shelf_app_${app.key}" }) { (app, station) ->
            EasyAppIconCard(
              app = app,
              station = station,
              loadAppIcon = loadAppIcon,
              onClick = { onLaunchApp(app) },
              onLongClick = { onLongPressApp(app) },
              onJumpDesk = station?.let { st -> { onVisitStation(st) } },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EasyAppIconCard(
  app: LaunchableApp,
  station: StationProp?,
  loadAppIcon: suspend (LaunchableApp) -> ImageBitmap?,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onJumpDesk: (() -> Unit)? = null,
) {
  val isLocked = station?.action == PropAction.LAUNCH_BIOMETRIC_CONFIRMATION
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .width(78.dp)
      .clip(RoundedCornerShape(14.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      )
      .padding(vertical = 4.dp, horizontal = 3.dp)
      .testTag("easy_app_${app.key}"),
  ) {
    Box {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = AnodizedSlate.copy(alpha = 0.80f),
        border = BorderStroke(1.dp, if (isLocked) AmberGlow.copy(alpha = 0.65f) else HairlineBevel),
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
            color = BrushedCopper,
          )
        }
      }
      if (isLocked) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .size(18.dp)
            .clip(CircleShape)
            .background(ArchitecturalCharcoal),
        ) {
          Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = "Biometric confirmation required for ${app.displayName}",
            tint = AmberGlow,
            modifier = Modifier.size(11.dp),
          )
        }
      }
    }
    if (!isLocked && onJumpDesk != null && station != null) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(48.dp)
          .align(Alignment.CenterHorizontally)
          .clickable(onClick = onJumpDesk)
          .testTag("easy_jump_${station.id}"),
      ) {
        Box(
          modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(ArchitecturalCharcoal.copy(alpha = 0.92f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Place,
            contentDescription = "Jump to ${station.title} in 3D",
            tint = PhosphorCyan,
            modifier = Modifier.size(14.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = app.displayName,
      style = MaterialTheme.typography.labelSmall,
      color = MachinedInk,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun EasyEmbeddedWidgetCard(
  item: CustomWidgetItem,
  createHostView: (CustomWidgetItem) -> AppWidgetHostView?,
  hostRevision: Int,
) {
  val borderTint = Color(item.frameStyle.borderColor)
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MachinedChassis.copy(alpha = 0.62f),
    border = BorderStroke(1.dp, borderTint.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
        text = item.customHeader.ifBlank { item.label },
        style = TabularMonoStyle,
        color = borderTint,
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(6.dp))
      when (item.kind) {
        WidgetKind.ANDROID_APP_WIDGET -> {
          val hostView = remember(item.appWidgetId, item.span, hostRevision) { createHostView(item) }
          if (hostView != null) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp, max = 140.dp)
                .clip(RoundedCornerShape(10.dp)),
            ) {
              AndroidView(
                factory = {
                  (hostView.parent as? ViewGroup)?.removeView(hostView)
                  hostView
                },
                modifier = Modifier.fillMaxSize(),
              )
            }
          } else {
            Text(
              text = item.label,
              style = MaterialTheme.typography.bodyMedium,
              color = SteelEtch,
            )
          }
        }
        WidgetKind.SMART_NOTE -> {
          Text(
            text = item.customNote.ifBlank { "Open Widgets to pin a daily note." },
            style = MaterialTheme.typography.bodyMedium,
            color = MachinedInk,
          )
        }
        WidgetKind.SMART_FOCUS -> {
          Text(
            text = item.customNote.ifBlank { "Focus sprint panel active in Atelier Widgets." },
            style = MaterialTheme.typography.bodyMedium,
            color = MachinedInk,
          )
        }
      }
    }
  }
}
