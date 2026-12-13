package com.example

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.BrassAccent
import com.example.ui.theme.ErrorTerracotta
import com.example.ui.theme.OutlineWarm
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.TerracottaPrimary
import com.example.ui.theme.WalnutDeep
import com.example.ui.theme.WalnutElevated
import com.example.ui.theme.WalnutSurface
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun WidgetsSheet(
  widgets: List<CustomWidgetItem>,
  providers: List<AppWidgetProviderInfo>,
  focusWallSlot: WidgetWallSlot?,
  createHostView: (CustomWidgetItem) -> AppWidgetHostView?,
  onSnapshotCaptured: (CustomWidgetItem, Bitmap) -> Unit,
  onAddSystemWidgetPicker: () -> Unit,
  onPickProvider: (AppWidgetProviderInfo, WidgetWallSlot) -> Unit,
  onAddSmartWidget: (WidgetKind, WidgetWallSlot) -> Unit,
  onUpdateWidget: (CustomWidgetItem) -> Unit,
  onConfigureAndroidWidget: (CustomWidgetItem) -> Unit,
  onRemoveWidget: (CustomWidgetItem) -> Unit,
  onClose: () -> Unit,
) {
  var showProviderBrowser by remember { mutableStateOf(false) }
  var expandedCustomizeId by remember { mutableStateOf<String?>(null) }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(WalnutDeep.copy(alpha = 0.50f))
        .clickable(onClick = onClose)
    )
    Surface(
      color = WalnutDeep.copy(alpha = 0.95f),
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      border = BorderStroke(1.dp, OutlineWarm),
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 700.dp)
        .fillMaxHeight(0.88f)
        .imePadding()
        .testTag("widgets_sheet"),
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
              text = "App Widgets",
              style = MaterialTheme.typography.headlineMedium,
              color = ParchmentLight,
            )
            Text(
              text = focusWallSlot?.let { "Mounted board: ${it.label}" }
                ?: "Add Android widgets, resize, style & mount to walls",
              style = MaterialTheme.typography.bodyMedium,
              color = ParchmentMuted,
            )
          }
          IconButton(
            onClick = onClose,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("widgets_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close Widgets",
              tint = ParchmentLight,
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Button(
            onClick = { showProviderBrowser = !showProviderBrowser },
            colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("add_android_widget_button"),
          ) {
            Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (showProviderBrowser) "Hide Widget List" else "Add Android Widget")
          }
          OutlinedButton(
            onClick = {
              onAddSmartWidget(
                WidgetKind.SMART_NOTE,
                focusWallSlot ?: WidgetWallSlot.NONE,
              )
            },
            border = BorderStroke(1.dp, BrassAccent),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("add_smart_widget_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = BrassAccent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Smart Note", color = BrassAccent)
          }
        }

        AnimatedVisibility(visible = showProviderBrowser) {
          WidgetProviderBrowser(
            providers = providers,
            onOpenSystemPicker = onAddSystemWidgetPicker,
            onPickProvider = { info ->
              showProviderBrowser = false
              onPickProvider(info, focusWallSlot ?: WidgetWallSlot.NONE)
            },
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (widgets.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "No widgets yet. Tap Add Android Widget or Smart Note above.",
              style = MaterialTheme.typography.bodyLarge,
              color = ParchmentMuted,
            )
          }
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .testTag("widgets_list"),
          ) {
            items(widgets, key = { it.id }) { item ->
              val isCustomizing = expandedCustomizeId == item.id
              CustomizableWidgetCard(
                item = item,
                isCustomizing = isCustomizing,
                createHostView = createHostView,
                onSnapshotCaptured = { bmp -> onSnapshotCaptured(item, bmp) },
                onToggleCustomize = {
                  expandedCustomizeId = if (isCustomizing) null else item.id
                },
                onUpdateWidget = onUpdateWidget,
                onConfigureAndroidWidget = { onConfigureAndroidWidget(item) },
                onRemove = { onRemoveWidget(item) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WidgetProviderBrowser(
  providers: List<AppWidgetProviderInfo>,
  onOpenSystemPicker: () -> Unit,
  onPickProvider: (AppWidgetProviderInfo) -> Unit,
) {
  val pm = LocalContext.current.packageManager
  var filter by remember { mutableStateOf("") }
  val filtered = remember(providers, filter) {
    val q = filter.trim()
    if (q.isEmpty()) providers
    else providers.filter {
      it.loadLabel(pm).contains(q, ignoreCase = true) ||
        it.provider.packageName.contains(q, ignoreCase = true)
    }
  }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = WalnutSurface,
    border = BorderStroke(1.dp, BrassAccent.copy(alpha = 0.5f)),
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 10.dp)
      .heightIn(max = 260.dp),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Installed Widgets (${filtered.size})",
          style = MaterialTheme.typography.titleSmall,
          color = BrassAccent,
        )
        OutlinedButton(
          onClick = onOpenSystemPicker,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text("System Picker", style = MaterialTheme.typography.labelSmall, color = ParchmentLight)
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      OutlinedTextField(
        value = filter,
        onValueChange = { filter = it },
        singleLine = true,
        placeholder = { Text("Search widgets…", color = ParchmentMuted) },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(8.dp))
      LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(filtered, key = { "${it.provider.packageName}/${it.provider.className}" }) { info ->
          val label = remember(info) { info.loadLabel(pm) }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = WalnutElevated,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clickable { onPickProvider(info) },
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = ParchmentLight)
                Text(
                  text = info.provider.packageName,
                  style = MaterialTheme.typography.bodyMedium,
                  color = ParchmentMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text = "Add",
                style = MaterialTheme.typography.labelMedium,
                color = TerracottaPrimary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CustomizableWidgetCard(
  item: CustomWidgetItem,
  isCustomizing: Boolean,
  createHostView: (CustomWidgetItem) -> AppWidgetHostView?,
  onSnapshotCaptured: (Bitmap) -> Unit,
  onToggleCustomize: () -> Unit,
  onUpdateWidget: (CustomWidgetItem) -> Unit,
  onConfigureAndroidWidget: () -> Unit,
  onRemove: () -> Unit,
) {
  val frameColor = Color(item.frameStyle.borderColor)
  val bgColor = Color(item.frameStyle.bgColor).copy(alpha = item.tintAlpha)

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = bgColor,
    border = BorderStroke(1.5.dp, frameColor),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("widget_card_${item.id}"),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.customHeader.ifBlank { item.label },
            style = MaterialTheme.typography.titleSmall,
            color = frameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val mountText = if (item.wallSlot != WidgetWallSlot.NONE) " • ${item.wallSlot.label}" else ""
          Text(
            text = "${item.span.label}$mountText",
            style = MaterialTheme.typography.labelSmall,
            color = ParchmentMuted,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onToggleCustomize,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("customize_widget_${item.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.Tune,
              contentDescription = "Customize Widget",
              tint = if (isCustomizing) BrassAccent else ParchmentLight,
            )
          }
          IconButton(
            onClick = onRemove,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.Delete,
              contentDescription = "Remove Widget",
              tint = ErrorTerracotta,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      when (item.kind) {
        WidgetKind.ANDROID_APP_WIDGET -> {
          val hostView = remember(item.appWidgetId, item.span) { createHostView(item) }
          if (hostView != null) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(item.span.heightDp.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(WalnutDeep.copy(alpha = 0.45f)),
            ) {
              AndroidView(
                factory = {
                  (hostView.parent as? ViewGroup)?.removeView(hostView)
                  hostView
                },
                modifier = Modifier.fillMaxSize(),
              )
            }
            LaunchedEffect(hostView, item.wallSlot) {
              if (item.wallSlot != WidgetWallSlot.NONE) {
                delay(450L)
                captureViewBitmap(hostView)?.let(onSnapshotCaptured)
              }
            }
          } else {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = WalnutElevated,
              modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                Text(
                  text = "${item.label} (re-bind or customize)",
                  style = MaterialTheme.typography.bodyMedium,
                  color = ParchmentMuted,
                )
              }
            }
          }
        }

        WidgetKind.SMART_NOTE -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = WalnutDeep.copy(alpha = 0.45f),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = item.span.heightDp.dp),
          ) {
            Text(
              text = item.customNote.ifBlank { "Tap Customize to write your daily focus or checklist." },
              style = MaterialTheme.typography.bodyLarge,
              color = ParchmentLight,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        WidgetKind.SMART_FOCUS -> {
          SmartFocusWidgetContent(
            heightDp = item.span.heightDp,
            accent = frameColor,
          )
        }
      }

      AnimatedVisibility(visible = isCustomizing) {
        WidgetCustomizerPanel(
          item = item,
          onUpdateWidget = onUpdateWidget,
          onConfigureAndroidWidget = onConfigureAndroidWidget,
        )
      }
    }
  }
}

@Composable
private fun SmartFocusWidgetContent(
  heightDp: Int,
  accent: Color,
) {
  var remainingSeconds by remember { mutableIntStateOf(25 * 60) }
  var running by remember { mutableStateOf(false) }

  LaunchedEffect(running) {
    while (running && remainingSeconds > 0) {
      delay(1000L)
      remainingSeconds -= 1
    }
    if (remainingSeconds == 0) running = false
  }

  val mins = remainingSeconds / 60
  val secs = remainingSeconds % 60
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = WalnutDeep.copy(alpha = 0.45f),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = heightDp.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = String.format(Locale.US, "%02d:%02d", mins, secs),
          style = MaterialTheme.typography.headlineMedium,
          color = ParchmentLight,
        )
        Text(
          text = if (running) "Focus session active" else "Tap Start for 25m sprint",
          style = MaterialTheme.typography.bodyMedium,
          color = ParchmentMuted,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = { running = !running },
          colors = ButtonDefaults.buttonColors(containerColor = accent),
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(if (running) "Pause" else "Start", color = WalnutDeep)
        }
        OutlinedButton(
          onClick = {
            running = false
            remainingSeconds = 25 * 60
          },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Text("Reset", color = ParchmentLight)
        }
      }
    }
  }
}

@Composable
private fun WidgetCustomizerPanel(
  item: CustomWidgetItem,
  onUpdateWidget: (CustomWidgetItem) -> Unit,
  onConfigureAndroidWidget: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    OutlinedTextField(
      value = item.customHeader,
      onValueChange = { onUpdateWidget(item.copy(customHeader = it)) },
      label = { Text("Widget Header") },
      singleLine = true,
      colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = ParchmentLight,
        unfocusedTextColor = ParchmentLight,
        focusedBorderColor = BrassAccent,
        unfocusedBorderColor = OutlineWarm,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("widget_header_input_${item.id}"),
    )

    if (item.kind != WidgetKind.ANDROID_APP_WIDGET) {
      OutlinedTextField(
        value = item.customNote,
        onValueChange = { onUpdateWidget(item.copy(customNote = it)) },
        label = { Text("Widget Content") },
        maxLines = 3,
        colors = OutlinedTextFieldDefaults.colors(
          focusedTextColor = ParchmentLight,
          unfocusedTextColor = ParchmentLight,
          focusedBorderColor = BrassAccent,
          unfocusedBorderColor = OutlineWarm,
        ),
        modifier = Modifier.fillMaxWidth(),
      )
    }

    Text("Frame Style", style = MaterialTheme.typography.labelMedium, color = ParchmentMuted)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(WidgetFrameStyle.entries) { style ->
        val selected = item.frameStyle == style
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (selected) Color(style.borderColor) else WalnutElevated,
          border = BorderStroke(1.dp, Color(style.borderColor)),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onUpdateWidget(item.copy(frameStyle = style)) }
            .testTag("widget_style_${style.name}"),
        ) {
          Text(
            text = style.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) WalnutDeep else ParchmentLight,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }
    }

    Text("Widget Size", style = MaterialTheme.typography.labelMedium, color = ParchmentMuted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      WidgetSpan.entries.forEach { span ->
        val selected = item.span == span
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (selected) TerracottaPrimary else WalnutElevated,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onUpdateWidget(item.copy(span = span)) },
        ) {
          Text(
            text = span.label,
            style = MaterialTheme.typography.labelSmall,
            color = ParchmentLight,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }
    }

    Text("3D Wall Mount", style = MaterialTheme.typography.labelMedium, color = ParchmentMuted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      WidgetWallSlot.entries.forEach { slot ->
        val selected = item.wallSlot == slot
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (selected) SageSecondary else WalnutElevated,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onUpdateWidget(item.copy(wallSlot = slot)) },
        ) {
          Text(
            text = slot.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) WalnutDeep else ParchmentLight,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }
    }

    if (item.kind == WidgetKind.ANDROID_APP_WIDGET) {
      OutlinedButton(
        onClick = onConfigureAndroidWidget,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Open System Widget Settings", color = ParchmentLight)
      }
    }
  }
}

@Composable
fun PosterEditorDialog(
  initialPropId: String,
  posters: Map<String, WallPosterConfig>,
  loadPhotoBitmap: (String?) -> Bitmap?,
  onPickPhoto: (String) -> Unit,
  onSavePoster: (WallPosterConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  val posterSlots = remember {
    listOf(
      "bridge_poster_0" to "Command Bridge",
      "studio_poster_0" to "Creative Studio",
      "sanctuary_poster_0" to "Sanctuary Loft",
    )
  }
  var activePropId by remember(initialPropId) { mutableStateOf(initialPropId) }
  val activeConfig = posters[activePropId] ?: WallPosterConfig(
    propId = activePropId,
    mode = PosterMode.WRITE_UP,
    title = "ATELIER NOTE",
    body = "",
    theme = PosterTheme.PARCHMENT,
    artPreset = PosterArtPreset.NOCTURNE_GRID,
  )

  var mode by remember(activePropId, activeConfig.mode) { mutableStateOf(activeConfig.mode) }
  var title by remember(activePropId, activeConfig.title) { mutableStateOf(activeConfig.title) }
  var body by remember(activePropId, activeConfig.body) { mutableStateOf(activeConfig.body) }
  var theme by remember(activePropId, activeConfig.theme) { mutableStateOf(activeConfig.theme) }
  var artPreset by remember(activePropId, activeConfig.artPreset) { mutableStateOf(activeConfig.artPreset) }
  val photoBmp = remember(activeConfig.photoFileName) {
    loadPhotoBitmap(activeConfig.photoFileName)
  }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(WalnutDeep.copy(alpha = 0.72f))
        .clickable(onClick = onDismiss)
    )
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = WalnutSurface,
      border = BorderStroke(1.dp, BrassAccent.copy(alpha = 0.65f)),
      modifier = Modifier
        .padding(18.dp)
        .fillMaxWidth()
        .widthIn(max = 560.dp)
        .heightIn(max = 620.dp)
        .imePadding()
        .testTag("poster_editor_dialog"),
    ) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Wall Write-Up & Poster",
            style = MaterialTheme.typography.titleMedium,
            color = ParchmentLight,
          )
          IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Filled.Close, contentDescription = "Close", tint = ParchmentLight)
          }
        }

        // Wall Frame selector chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(posterSlots) { (id, label) ->
            val selected = activePropId == id
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (selected) BrassAccent else WalnutElevated,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable { activePropId = id },
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) WalnutDeep else ParchmentLight,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              )
            }
          }
        }

        // Mode tabs
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val tabs = listOf(
            PosterMode.WRITE_UP to "Write-Up",
            PosterMode.PRESET_ART to "Art Preset",
            PosterMode.PHOTO to "Photo",
          )
          tabs.forEach { (tabMode, tabLabel) ->
            val selected = mode == tabMode
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) TerracottaPrimary else WalnutElevated,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clickable { mode = tabMode }
                .testTag("poster_mode_${tabMode.name}"),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                Text(
                  text = tabLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = ParchmentLight,
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Headline / Caption") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = ParchmentLight,
            unfocusedTextColor = ParchmentLight,
            focusedBorderColor = TerracottaPrimary,
            unfocusedBorderColor = OutlineWarm,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("poster_title_input"),
        )

        when (mode) {
          PosterMode.WRITE_UP -> {
            OutlinedTextField(
              value = body,
              onValueChange = { body = it },
              label = { Text("Wall Write-Up / Quote / Note") },
              minLines = 3,
              maxLines = 5,
              colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = ParchmentLight,
                unfocusedTextColor = ParchmentLight,
                focusedBorderColor = TerracottaPrimary,
                unfocusedBorderColor = OutlineWarm,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("poster_body_input"),
            )

            Text("Poster Theme", style = MaterialTheme.typography.labelMedium, color = ParchmentMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(PosterTheme.entries) { t ->
                val selected = theme == t
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(t.bgColor),
                  border = BorderStroke(if (selected) 2.5.dp else 1.dp, Color(t.accentColor)),
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { theme = t },
                ) {
                  Text(
                    text = t.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(t.titleColor),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  )
                }
              }
            }
          }

          PosterMode.PRESET_ART -> {
            Text("Mid-Century Art Prints", style = MaterialTheme.typography.labelMedium, color = ParchmentMuted)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              PosterArtPreset.entries.forEach { preset ->
                val selected = artPreset == preset
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (selected) SageSecondary else WalnutElevated,
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { artPreset = preset },
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Edit,
                      contentDescription = null,
                      tint = if (selected) WalnutDeep else BrassAccent,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                      text = preset.label,
                      style = MaterialTheme.typography.titleSmall,
                      color = if (selected) WalnutDeep else ParchmentLight,
                    )
                  }
                }
              }
            }
          }

          PosterMode.PHOTO -> {
            if (photoBmp != null) {
              Image(
                bitmap = photoBmp.asImageBitmap(),
                contentDescription = "Selected Wall Poster",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(160.dp)
                  .clip(RoundedCornerShape(14.dp)),
              )
            }
            OutlinedButton(
              onClick = { onPickPhoto(activePropId) },
              border = BorderStroke(1.dp, BrassAccent),
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("poster_pick_photo_button"),
            ) {
              Icon(Icons.Filled.Image, contentDescription = null, tint = BrassAccent)
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (photoBmp != null) "Change Gallery Photo" else "Choose Photo from Gallery",
                color = BrassAccent,
              )
            }
          }
        }

        Button(
          onClick = {
            onSavePoster(
              activeConfig.copy(
                propId = activePropId,
                mode = mode,
                title = title,
                body = body,
                theme = theme,
                artPreset = artPreset,
              )
            )
          },
          colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("poster_save_button"),
        ) {
          Text("Save to Wall", color = ParchmentLight)
        }
      }
    }
  }
}

private fun captureViewBitmap(view: View): Bitmap? {
  if (view.width <= 0 || view.height <= 0) return null
  return runCatching {
    val bmp = Bitmap.createBitmap(
      view.width.coerceAtMost(512),
      view.height.coerceAtMost(320),
      Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bmp)
    val scaleX = bmp.width.toFloat() / view.width
    val scaleY = bmp.height.toFloat() / view.height
    canvas.scale(scaleX, scaleY)
    view.draw(canvas)
    bmp
  }.getOrNull()
}
