package com.example

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

@Composable
internal fun GlyphLaunchSheet(
  apps: List<LaunchableApp>,
  loadAppIcon: suspend (LaunchableApp) -> androidx.compose.ui.graphics.ImageBitmap?,
  onLaunchApp: (LaunchableApp) -> Unit,
  onOpenAppDrawer: () -> Unit,
  onClose: () -> Unit,
) {
  var stroke by remember { mutableStateOf(emptyList<GlyphPoint>()) }
  var recognition by remember { mutableStateOf<GlyphRecognition?>(null) }
  val candidates = remember(apps, recognition?.letter) {
    val letter = recognition?.letter
    if (letter == null) emptyList() else apps
      .filter { it.displayName.trimStart().firstOrNull()?.uppercaseChar() == letter }
      .sortedBy { it.displayName.lowercase() }
  }

  LaunchedEffect(recognition, candidates) {
    val match = recognition
    if (match != null && match.score >= 0.92f && candidates.size == 1) {
      onLaunchApp(candidates.single())
    }
  }

  Box(Modifier.fillMaxSize()) {
    Box(
      Modifier.fillMaxSize()
        .background(ArchitecturalCharcoal.copy(alpha = 0.76f))
        .semantics {
          contentDescription = "Dismiss letter glyph launcher"
        }
        .clickable(role = Role.Button, onClick = onClose)
        .testTag("glyph_launcher_scrim"),
    )
    Surface(
      modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().widthIn(max = 560.dp)
        .safeDrawingPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .semantics { paneTitle = "Letter glyph app launcher" }
        .testTag("glyph_launcher_sheet"),
      shape = RoundedCornerShape(26.dp),
      color = MachinedChassis.copy(alpha = 0.98f),
      border = androidx.compose.foundation.BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.48f)),
      shadowElevation = 18.dp,
    ) {
      Column(
        Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState())
          .padding(16.dp).testTag("glyph_launcher_content"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("GLYPH ACCESS", style = MaterialTheme.typography.titleMedium, color = MachinedInk)
            Text("Draw a letter to launch or choose an app", style = MaterialTheme.typography.bodySmall, color = SteelEtch)
          }
          IconButton(onClick = onClose, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "Close glyph launcher", tint = MachinedInk)
          }
        }

        Canvas(
          Modifier.fillMaxWidth().height(174.dp).clip(RoundedCornerShape(18.dp))
            .background(ArchitecturalCharcoal.copy(alpha = 0.92f))
            .pointerInput(Unit) {
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                stroke = listOf(GlyphPoint(down.position.x, down.position.y))
                recognition = null
                while (true) {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id } ?: break
                  if (!change.pressed) {
                    change.consume()
                    break
                  }
                  if (change.positionChanged()) {
                    val point = GlyphPoint(change.position.x, change.position.y)
                    val previous = stroke.lastOrNull()
                    if (previous == null || kotlin.math.hypot(point.x - previous.x, point.y - previous.y) >= 2.5f) {
                      if (stroke.size < 320) stroke = stroke + point
                    }
                    change.consume()
                  }
                }
                recognition = GlyphGestureRecognizer.recognize(stroke)
              }
            }
            .semantics { contentDescription = "Draw one capital letter in this area" }
            .testTag("glyph_drawing_pad"),
        ) {
          val midY = size.height / 2f
          drawLine(SteelEtch.copy(alpha = 0.22f), Offset(18f, midY), Offset(size.width - 18f, midY), 1.dp.toPx())
          if (stroke.size > 1) {
            val path = Path().apply {
              moveTo(stroke.first().x, stroke.first().y)
              for (index in 1 until stroke.size) {
                lineTo(stroke[index].x, stroke[index].y)
              }
            }
            drawPath(path, PhosphorCyan, style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round))
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          if (recognition != null) {
            Text(recognition!!.letter.toString(), style = MaterialTheme.typography.headlineLarge, color = PhosphorCyan)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
              Text("LETTER MATCH", style = MaterialTheme.typography.labelMedium, color = PhosphorCyan)
              Text("${candidates.size} matching installed apps", style = MaterialTheme.typography.bodySmall, color = SteelEtch)
            }
          } else {
            Text(
              if (stroke.isEmpty()) "ONE STROKE · A–Z" else "NO CLEAR LETTER MATCH",
              style = MaterialTheme.typography.labelMedium,
              color = if (stroke.isEmpty()) SteelEtch else BrushedCopper,
              modifier = Modifier.weight(1f),
            )
          }
        }

        if (recognition != null && candidates.isNotEmpty()) {
          LazyColumn(Modifier.fillMaxWidth().heightIn(max = 176.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(candidates, key = { it.key }) { app ->
              Surface(
                color = SteelElevated.copy(alpha = 0.72f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                  .clickable(role = Role.Button) { onLaunchApp(app) }
                  .testTag("glyph_app_${app.key}"),
              ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                  AppIconImage(app, loadAppIcon, Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Apps, contentDescription = null, tint = PhosphorCyan)
                  }
                  Spacer(Modifier.width(12.dp))
                  Text(app.displayName, style = MaterialTheme.typography.bodyLarge, color = MachinedInk)
                }
              }
            }
          }
        } else if (recognition != null) {
          Text("No installed app starts with ${recognition!!.letter}. Use app search instead.", color = SteelEtch, style = MaterialTheme.typography.bodySmall)
        } else {
          Text(
            if (stroke.isEmpty()) "Example: draw W to find WhatsApp. Your existing app drawer remains available."
            else "Try a larger, cleaner capital letter in one continuous stroke.",
            color = SteelEtch,
            style = MaterialTheme.typography.bodySmall,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(onClick = onOpenAppDrawer, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Text("OPEN APP SEARCH")
          }
          Button(onClick = { stroke = emptyList(); recognition = null }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Text("CLEAR GLYPH")
          }
        }
      }
    }
  }
}
