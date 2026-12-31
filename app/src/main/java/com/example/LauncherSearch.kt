package com.example

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MachinedChassis
import com.example.ui.theme.MachinedInk
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.SteelEtch
import java.util.Locale

internal data class LauncherSpatialMatches(
  val rooms: List<ZoneConfig>,
  val desks: List<StationProp>,
)

internal fun findLauncherSpatialMatches(
  query: String,
  zones: List<ZoneConfig>,
  stations: List<StationProp>,
): LauncherSpatialMatches {
  val tokens = normalizeLauncherSearchText(query).split(' ').filter(String::isNotBlank)
  if (tokens.isEmpty()) return LauncherSpatialMatches(emptyList(), emptyList())

  fun matches(fields: List<String>): Boolean {
    val searchableFields = fields.map(::normalizeLauncherSearchText)
    return tokens.all { token -> searchableFields.any { token in it } }
  }

  val rooms = zones.filter { zone ->
    matches(listOf(zone.id, zone.name, zone.compactLabel, zone.shortCode))
  }
  val desks = stations.distinctBy { it.id }.filter { station ->
    matches(listOf(station.id, station.title, station.subtitle, station.categoryHint) + station.keywords)
  }
  return LauncherSpatialMatches(rooms, desks)
}

private fun normalizeLauncherSearchText(value: String): String =
  value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

@Composable
internal fun SpatialSearchResultChip(
  title: String,
  detail: String,
  accent: Color = PhosphorCyan,
  testTag: String,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(14.dp)
  Surface(
    shape = shape,
    color = MachinedChassis.copy(alpha = 0.76f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.52f)),
    modifier = Modifier
      .widthIn(min = 144.dp, max = 240.dp)
      .minimumInteractiveComponentSize()
      .clip(shape)
      .clickable(role = Role.Button, onClick = onClick)
      .testTag(testTag),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
    ) {
      Icon(Icons.Filled.Place, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(7.dp))
      Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MachinedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = SteelEtch, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}
