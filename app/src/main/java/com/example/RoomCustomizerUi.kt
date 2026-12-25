package com.example

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.ConcreteObsidian
import com.example.ui.theme.CopperPrimary
import com.example.ui.theme.CyanConduit
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.SanctuarySage
import com.example.ui.theme.SteelElevated
import com.example.ui.theme.SteelOutline
import com.example.ui.theme.TitaniumInk
import com.example.ui.theme.TitaniumMuted

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomCustomizerSheet(
  zones: List<ZoneConfig>,
  initialZoneId: String,
  customizations: Map<String, RoomCustomization>,
  skyMoodPreset: SkyMoodPreset,
  notificationAccessGranted: Boolean,
  onSaveCustomization: (RoomCustomization) -> Unit,
  onResetRoom: (String) -> Unit,
  onSelectSkyMood: (SkyMoodPreset) -> Unit,
  onOpenNotificationAccess: () -> Unit,
  onClose: () -> Unit,
) {
  var activeZoneId by remember(initialZoneId) { mutableStateOf(initialZoneId) }
  val activeZone = zones.firstOrNull { it.id == activeZoneId } ?: zones.first()
  val activeCustom = customizations[activeZoneId] ?: RoomCustomization(zoneId = activeZoneId)
  var nameDraft by remember(activeZoneId, activeCustom.customName) {
    mutableStateOf(activeCustom.customName.orEmpty())
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .imePadding(),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(ConcreteObsidian.copy(alpha = 0.56f))
        .clickable(onClick = onClose)
    )
    Surface(
      color = ConcreteObsidian.copy(alpha = 0.96f),
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      border = BorderStroke(1.dp, CyanConduit.copy(alpha = 0.5f)),
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 700.dp)
        .fillMaxHeight(0.86f)
        .pointerInput(Unit) { detectTapGestures { } }
        .testTag("room_customizer_sheet"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Customize Rooms & Mood",
              style = MaterialTheme.typography.headlineSmall,
              color = TitaniumInk,
            )
            Text(
              text = "Tailor each room's materials, lighting, and name live in 3D",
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
              .testTag("room_customizer_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close Room Customizer",
              tint = TitaniumInk,
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Room selector strip
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(vertical = 2.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          items(zones, key = { it.id }) { z ->
            val selected = z.id == activeZoneId
            val accent = Color(z.accentColor or 0xFF000000.toInt())
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (selected) accent.copy(alpha = 0.24f) else GunmetalSurface,
              border = BorderStroke(1.dp, if (selected) accent else SteelOutline.copy(alpha = 0.7f)),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable { activeZoneId = z.id }
                .testTag("room_custom_tab_${z.id}"),
            ) {
              Text(
                text = z.compactLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) TitaniumInk else TitaniumMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
          verticalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        ) {
          // Custom Room Name
          OutlinedTextField(
            value = nameDraft,
            onValueChange = { next ->
              nameDraft = next
              onSaveCustomization(
                activeCustom.copy(
                  zoneId = activeZoneId,
                  customName = next.trim().takeIf { it.isNotEmpty() },
                )
              )
            },
            singleLine = true,
            label = { Text("Custom Name for ${activeZone.compactLabel}") },
            placeholder = { Text(activeZone.name, color = TitaniumMuted) },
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
              .testTag("room_name_input"),
          )

          // Architectural Material Palette
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Architectural Material Palette",
              style = MaterialTheme.typography.labelMedium,
              color = CyanConduit,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(RoomPalettePreset.entries) { preset ->
                val selected = activeCustom.palette == preset
                val floorSwatch = Color(preset.floorColor)
                val wallSwatch = Color(preset.wallColor)
                val accentSwatch = Color(preset.accentColor)
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = if (selected) SteelElevated else GunmetalSurface,
                  border = BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    if (selected) accentSwatch else SteelOutline.copy(alpha = 0.65f),
                  ),
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                      onSaveCustomization(
                        activeCustom.copy(zoneId = activeZoneId, palette = preset)
                      )
                    }
                    .testTag("room_palette_${preset.name}"),
                ) {
                  Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      Box(
                        modifier = Modifier
                          .size(14.dp)
                          .clip(CircleShape)
                          .background(floorSwatch)
                          .border(1.dp, TitaniumMuted.copy(alpha = 0.4f), CircleShape)
                      )
                      Box(
                        modifier = Modifier
                          .size(14.dp)
                          .clip(CircleShape)
                          .background(wallSwatch)
                          .border(1.dp, TitaniumMuted.copy(alpha = 0.4f), CircleShape)
                      )
                      Box(
                        modifier = Modifier
                          .size(14.dp)
                          .clip(CircleShape)
                          .background(accentSwatch)
                      )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = preset.label,
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      color = TitaniumInk,
                    )
                  }
                }
              }
            }
          }

          // Floor Finish
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Floor Surface Material",
              style = MaterialTheme.typography.labelMedium,
              color = CyanConduit,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              RoomFloorFinish.entries.forEach { finish ->
                val selected = activeCustom.floorFinish == finish
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (selected) CyanConduit.copy(alpha = 0.22f) else GunmetalSurface,
                  border = BorderStroke(
                    1.dp,
                    if (selected) CyanConduit else SteelOutline.copy(alpha = 0.68f),
                  ),
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                      onSaveCustomization(
                        activeCustom.copy(zoneId = activeZoneId, floorFinish = finish)
                      )
                    }
                    .testTag("room_floor_${finish.name}"),
                ) {
                  Text(
                    text = finish.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) TitaniumInk else TitaniumMuted,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                  )
                }
              }
            }
          }

          // Accent Conduit Glow
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Conduit & Trim Glow",
              style = MaterialTheme.typography.labelMedium,
              color = CyanConduit,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              RoomAccentColor.entries.forEach { colorOpt ->
                val selected = activeCustom.accentOverride == colorOpt
                val dot = colorOpt.colorInt?.let { Color(it) } ?: TitaniumMuted
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (selected) dot.copy(alpha = 0.24f) else GunmetalSurface,
                  border = BorderStroke(
                    1.dp,
                    if (selected) dot else SteelOutline.copy(alpha = 0.65f),
                  ),
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                      onSaveCustomization(
                        activeCustom.copy(zoneId = activeZoneId, accentOverride = colorOpt)
                      )
                    }
                    .testTag("room_accent_${colorOpt.name}"),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dot)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = colorOpt.label,
                      style = MaterialTheme.typography.labelSmall,
                      color = TitaniumInk,
                    )
                  }
                }
              }
            }
          }

          // Calm Focus Screen Mute toggle
          val isMuted = activeCustom.quietMute ?: activeZone.isSanctuary
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = GunmetalSurface,
            border = BorderStroke(1.dp, SteelOutline.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Calm Focus Screens",
                  style = MaterialTheme.typography.titleSmall,
                  color = TitaniumInk,
                )
                Text(
                  text = "Dim bright social visors while standing in this room",
                  style = MaterialTheme.typography.bodySmall,
                  color = TitaniumMuted,
                )
              }
              Switch(
                checked = isMuted,
                onCheckedChange = { checked ->
                  onSaveCustomization(
                    activeCustom.copy(zoneId = activeZoneId, quietMute = checked)
                  )
                },
                colors = SwitchDefaults.colors(
                  checkedThumbColor = ConcreteObsidian,
                  checkedTrackColor = SanctuarySage,
                ),
                modifier = Modifier.testTag("room_quiet_mute_toggle"),
              )
            }
          }

          // Global Sky & Time Lighting Mood
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.WbTwilight,
                contentDescription = null,
                tint = AmberGlow,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Global Sky & Time Lighting",
                style = MaterialTheme.typography.labelMedium,
                color = AmberGlow,
              )
            }
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SkyMoodPreset.entries.forEach { mood ->
                val selected = skyMoodPreset == mood
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (selected) AmberGlow.copy(alpha = 0.24f) else GunmetalSurface,
                  border = BorderStroke(
                    1.dp,
                    if (selected) AmberGlow else SteelOutline.copy(alpha = 0.68f),
                  ),
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelectSkyMood(mood) }
                    .testTag("sky_mood_${mood.name}"),
                ) {
                  Text(
                    text = mood.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) TitaniumInk else TitaniumMuted,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                  )
                }
              }
            }
          }

          // Optional Diegetic Notification Glow Opt-In
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = GunmetalSurface,
            border = BorderStroke(
              1.dp,
              if (notificationAccessGranted) SanctuarySage else SteelOutline.copy(alpha = 0.65f),
            ),
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(16.dp))
              .clickable { onOpenNotificationAccess() }
              .testTag("notification_glow_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Filled.NotificationsActive,
                  contentDescription = null,
                  tint = if (notificationAccessGranted) SanctuarySage else AmberGlow,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = "Diegetic Station Glows",
                    style = MaterialTheme.typography.titleSmall,
                    color = TitaniumInk,
                  )
                  Text(
                    text = if (notificationAccessGranted) {
                      "Enabled — unread apps & active audio pulse their 3D desks"
                    } else {
                      "Optional — allow notification access so desks glow for unread apps"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TitaniumMuted,
                  )
                }
              }
              Text(
                text = if (notificationAccessGranted) "ON" else "Enable",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (notificationAccessGranted) SanctuarySage else CyanConduit,
              )
            }
          }

          OutlinedButton(
            onClick = {
              nameDraft = ""
              onResetRoom(activeZoneId)
            },
            border = BorderStroke(1.dp, CopperPrimary.copy(alpha = 0.75f)),
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("reset_room_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = null,
              tint = CopperPrimary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Reset ${activeZone.compactLabel} to Atelier Default",
              color = CopperPrimary,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
        }
      }
    }
  }
}
