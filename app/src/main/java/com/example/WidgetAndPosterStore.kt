package com.example

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class PosterMode {
  WRITE_UP,
  PRESET_ART,
  PHOTO,
}

enum class PosterTheme(
  val label: String,
  val bgColor: Int,
  val titleColor: Int,
  val bodyColor: Int,
  val accentColor: Int,
) {
  PARCHMENT("Warm Parchment", 0xFFF4ECDF.toInt(), 0xFF241C17.toInt(), 0xFF4A3B31.toInt(), 0xFFD66847.toInt()),
  TERRACOTTA("Terracotta", 0xFFB85236.toInt(), 0xFFF6EFE4.toInt(), 0xFFF2DFD3.toInt(), 0xFFE0A94F.toInt()),
  SAGE("Sage Editorial", 0xFF4F6A58.toInt(), 0xFFF6EFE4.toInt(), 0xFFDCE6DF.toInt(), 0xFFE0A94F.toInt()),
  ESPRESSO("Walnut Dark", 0xFF211915.toInt(), 0xFFF6EFE4.toInt(), 0xFFCBBBA9.toInt(), 0xFFE0A94F.toInt()),
  BRASS("Brass & Slate", 0xFF2E3840.toInt(), 0xFFE0A94F.toInt(), 0xFFE4E8EC.toInt(), 0xFFD66847.toInt()),
}

enum class PosterArtPreset(val label: String) {
  SUNBURST_ARCH("Sunburst Arch"),
  BAUHAUS_LOFT("Mid-Century Geometry"),
  SAGE_HORIZON("Sage Horizon"),
  NOCTURNE_GRID("Nocturne Grid"),
}

data class WallPosterConfig(
  val propId: String,
  val mode: PosterMode,
  val title: String,
  val body: String,
  val theme: PosterTheme,
  val artPreset: PosterArtPreset,
  val photoFileName: String? = null,
)

enum class WidgetKind {
  ANDROID_APP_WIDGET,
  SMART_NOTE,
  SMART_FOCUS,
}

internal fun shouldFinalizeWidgetConsentResult(
  resultCode: Int,
  resultOk: Int,
  allocatedAppWidgetId: Int,
  providerAvailable: Boolean,
): Boolean {
  return resultCode == resultOk &&
    allocatedAppWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID &&
    providerAvailable
}

internal fun resolveSystemWidgetPickResultId(
  resultCode: Int,
  resultOk: Int,
  allocatedAppWidgetId: Int,
  returnedAppWidgetId: Int,
): Int {
  if (resultCode != resultOk ||
    allocatedAppWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID ||
    returnedAppWidgetId != allocatedAppWidgetId
  ) {
    return AppWidgetManager.INVALID_APPWIDGET_ID
  }
  return allocatedAppWidgetId
}

enum class WidgetFrameStyle(
  val label: String,
  val borderColor: Int,
  val bgColor: Int,
) {
  WALNUT("Walnut", 0xFF6E472B.toInt(), 0xFF241C17.toInt()),
  BRASS("Brushed Brass", 0xFFE0A94F.toInt(), 0xFF29211B.toInt()),
  TERRACOTTA("Terracotta", 0xFFD66847.toInt(), 0xFF2A1D19.toInt()),
  SAGE("Sage", 0xFF7D9B87.toInt(), 0xFF1D2620.toInt()),
  MINIMAL("Minimal Slate", 0xFF9BA6AE.toInt(), 0xFF1C2228.toInt()),
}

enum class WidgetSpan(val label: String, val heightDp: Int, val minWidthDp: Int) {
  COMPACT_1X1("Compact 1x1", 118, 150),
  WIDE_2X1("Wide 2x1", 132, 300),
  TALL_2X2("Large 2x2", 210, 300),
}

enum class WidgetWallSlot(val label: String, val propId: String?) {
  NONE("Sheet Only", null),
  BRIDGE_WALL("Bridge Wall", "bridge_widget_board"),
  SANCTUARY_WALL("Sanctuary Wall", "sanctuary_widget_board"),
}

data class CustomWidgetItem(
  val id: String,
  val kind: WidgetKind,
  val appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
  val providerPackage: String? = null,
  val providerClass: String? = null,
  val label: String,
  val customHeader: String = "",
  val customNote: String = "",
  val frameStyle: WidgetFrameStyle = WidgetFrameStyle.BRASS,
  val span: WidgetSpan = WidgetSpan.WIDE_2X1,
  val tintAlpha: Float = 0.92f,
  val wallSlot: WidgetWallSlot = WidgetWallSlot.NONE,
)

private val ALLOWED_POSTER_PROP_IDS = setOf(
  "bridge_poster_0",
  "sanctuary_poster_0",
  "studio_poster_0",
)

internal fun isSafePosterPhotoFileName(propId: String, fileName: String?): Boolean {
  if (propId !in ALLOWED_POSTER_PROP_IDS || fileName.isNullOrBlank()) return false
  return Regex("^${Regex.escape(propId)}_[0-9]{10,16}\\.jpg$").matches(fileName)
}

class WidgetAndPosterStore(
  private val context: Context,
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
) {

  private val appWidgetManager: AppWidgetManager? =
    runCatching { AppWidgetManager.getInstance(context) }.getOrNull()
  private val appWidgetHost: AppWidgetHost? =
    runCatching { AppWidgetHost(context.applicationContext, ATRIUM_HOST_ID) }.getOrNull()

  private val postersDir: File by lazy {
    File(context.filesDir, "posters").apply { if (!exists()) mkdirs() }
  }

  private var posters: MutableMap<String, WallPosterConfig> = loadPosters()
  private var widgets: MutableList<CustomWidgetItem> = loadWidgets()

  fun startListening() {
    runCatching { appWidgetHost?.startListening() }
  }

  fun stopListening() {
    runCatching { appWidgetHost?.stopListening() }
  }

  fun getPosters(): Map<String, WallPosterConfig> = posters.toMap()

  fun getPoster(propId: String): WallPosterConfig {
    return posters[propId] ?: defaultPosterFor(propId)
  }

  fun savePoster(config: WallPosterConfig) {
    if (config.propId !in ALLOWED_POSTER_PROP_IDS) return
    if (config.photoFileName != null &&
      !isSafePosterPhotoFileName(config.propId, config.photoFileName)
    ) return
    posters[config.propId] = config
    persistPosters()
  }

  fun savePosterPhotoFromUri(propId: String, uri: Uri): String? {
    if (propId !in ALLOWED_POSTER_PROP_IDS || uri.scheme != "content") return null
    return runCatching {
      val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOpts)
      } ?: return null

      val width = boundsOpts.outWidth
      val height = boundsOpts.outHeight
      if (width <= 0 || height <= 0 || width.toLong() * height.toLong() > 100_000_000L) {
        return null
      }

      val maxDim = maxOf(width, height)
      var sample = 1
      while (maxDim / sample > 768) sample *= 2

      val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
      val sourceBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return null
      var finalBitmap: Bitmap? = null
      var outFile: File? = null
      try {
        val scale = minOf(512f / sourceBitmap.width, 512f / sourceBitmap.height, 1f)
        val targetW = (sourceBitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (sourceBitmap.height * scale).toInt().coerceAtLeast(1)
        finalBitmap = if (targetW != sourceBitmap.width || targetH != sourceBitmap.height) {
          Bitmap.createScaledBitmap(sourceBitmap, targetW, targetH, true)
        } else {
          sourceBitmap
        }

        val fileName = "${propId}_${System.currentTimeMillis()}.jpg"
        if (!isSafePosterPhotoFileName(propId, fileName)) return null
        val directory = postersDir
        if (!directory.exists() && !directory.mkdirs()) return null
        outFile = File(directory, fileName)
        val compressed = FileOutputStream(outFile).use { fos ->
          finalBitmap!!.compress(Bitmap.CompressFormat.JPEG, 86, fos)
        }
        if (!compressed) {
          outFile.delete()
          return null
        }
        fileName
      } catch (error: Throwable) {
        outFile?.delete()
        throw error
      } finally {
        finalBitmap?.recycle()
        if (sourceBitmap !== finalBitmap) sourceBitmap.recycle()
      }
    }.getOrNull()
  }

  fun loadPosterBitmap(fileName: String?): Bitmap? {
    if (fileName.isNullOrBlank()) return null
    val propId = ALLOWED_POSTER_PROP_IDS.firstOrNull {
      fileName.startsWith("${it}_")
    } ?: return null
    if (!isSafePosterPhotoFileName(propId, fileName)) return null
    return runCatching {
      val directory = postersDir.canonicalFile
      val file = File(directory, fileName).canonicalFile
      if (file.parentFile != directory || !file.isFile) return null
      BitmapFactory.decodeFile(file.absolutePath)
    }.getOrNull()
  }

  fun getWidgets(): List<CustomWidgetItem> = widgets.toList()

  fun getInstalledWidgetProviders(): List<AppWidgetProviderInfo> {
    return runCatching {
      appWidgetManager?.installedProviders
        ?.sortedBy { it.loadLabel(context.packageManager).lowercase() }
        ?: emptyList()
    }.getOrDefault(emptyList())
  }

  fun allocateAppWidgetId(): Int {
    return runCatching { appWidgetHost?.allocateAppWidgetId() ?: AppWidgetManager.INVALID_APPWIDGET_ID }
      .getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
  }

  fun deallocateAppWidgetId(appWidgetId: Int) {
    if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
      runCatching { appWidgetHost?.deleteAppWidgetId(appWidgetId) }
    }
  }

  fun tryBindWidget(appWidgetId: Int, provider: ComponentName): Boolean {
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return false
    return runCatching {
      appWidgetManager?.bindAppWidgetIdIfAllowed(appWidgetId, provider) ?: false
    }.getOrDefault(false)
  }

  fun createBindIntent(appWidgetId: Int, provider: ComponentName): Intent {
    return Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
      putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
      putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
    }
  }

  fun createSystemPickIntent(appWidgetId: Int): Intent {
    return Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
      putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
    }
  }

  fun getProviderInfo(appWidgetId: Int): AppWidgetProviderInfo? {
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
    return runCatching { appWidgetManager?.getAppWidgetInfo(appWidgetId) }.getOrNull()
  }

  fun createHostView(item: CustomWidgetItem): AppWidgetHostView? {
    if (item.kind != WidgetKind.ANDROID_APP_WIDGET ||
      item.appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID
    ) {
      return null
    }
    val info = getProviderInfo(item.appWidgetId) ?: return null
    return runCatching {
      appWidgetHost?.createView(context, item.appWidgetId, info)?.apply {
        setAppWidget(item.appWidgetId, info)
        val opts = Bundle().apply {
          putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, item.span.minWidthDp)
          putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, item.span.minWidthDp + 40)
          putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, item.span.heightDp)
          putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, item.span.heightDp + 40)
        }
        updateAppWidgetOptions(opts)
      }
    }.getOrNull()
  }

  fun addAndroidWidget(
    appWidgetId: Int,
    info: AppWidgetProviderInfo?,
    targetWallSlot: WidgetWallSlot = WidgetWallSlot.NONE,
  ): CustomWidgetItem {
    val label = info?.loadLabel(context.packageManager) ?: "App Widget"
    val item = CustomWidgetItem(
      id = "aw_$appWidgetId",
      kind = WidgetKind.ANDROID_APP_WIDGET,
      appWidgetId = appWidgetId,
      providerPackage = info?.provider?.packageName,
      providerClass = info?.provider?.className,
      label = label,
      frameStyle = WidgetFrameStyle.BRASS,
      span = WidgetSpan.WIDE_2X1,
      wallSlot = targetWallSlot,
    )
    if (targetWallSlot != WidgetWallSlot.NONE) {
      clearWallSlotAssignment(targetWallSlot)
    }
    widgets.add(0, item)
    persistWidgets()
    return item
  }

  fun addSmartWidget(
    kind: WidgetKind,
    label: String,
    header: String,
    note: String,
    style: WidgetFrameStyle,
    targetWallSlot: WidgetWallSlot = WidgetWallSlot.NONE,
  ): CustomWidgetItem {
    val item = CustomWidgetItem(
      id = UUID.randomUUID().toString().take(8),
      kind = kind,
      label = label,
      customHeader = header,
      customNote = note,
      frameStyle = style,
      span = WidgetSpan.WIDE_2X1,
      wallSlot = targetWallSlot,
    )
    if (targetWallSlot != WidgetWallSlot.NONE) {
      clearWallSlotAssignment(targetWallSlot)
    }
    widgets.add(0, item)
    persistWidgets()
    return item
  }

  fun updateWidgetCustomization(updated: CustomWidgetItem) {
    if (updated.wallSlot != WidgetWallSlot.NONE) {
      clearWallSlotAssignment(updated.wallSlot, exceptId = updated.id)
    }
    val idx = widgets.indexOfFirst { it.id == updated.id }
    if (idx >= 0) {
      widgets[idx] = updated
      if (updated.kind == WidgetKind.ANDROID_APP_WIDGET &&
        updated.appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
      ) {
        val opts = Bundle().apply {
          putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, updated.span.minWidthDp)
          putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, updated.span.minWidthDp + 40)
          putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, updated.span.heightDp)
          putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, updated.span.heightDp + 40)
        }
        runCatching { appWidgetManager?.updateAppWidgetOptions(updated.appWidgetId, opts) }
      }
      persistWidgets()
    }
  }

  fun removeWidget(id: String) {
    val idx = widgets.indexOfFirst { it.id == id }
    if (idx >= 0) {
      val removed = widgets.removeAt(idx)
      if (removed.kind == WidgetKind.ANDROID_APP_WIDGET) {
        deallocateAppWidgetId(removed.appWidgetId)
      }
      persistWidgets()
    }
  }

  private fun clearWallSlotAssignment(slot: WidgetWallSlot, exceptId: String? = null) {
    for (i in widgets.indices) {
      val w = widgets[i]
      if (w.id != exceptId && w.wallSlot == slot) {
        widgets[i] = w.copy(wallSlot = WidgetWallSlot.NONE)
      }
    }
  }

  private fun defaultPosterFor(propId: String): WallPosterConfig {
    return when (propId) {
      "sanctuary_poster_0" -> WallPosterConfig(
        propId = propId,
        mode = PosterMode.WRITE_UP,
        title = "SANCTUARY NOTES",
        body = "Acoustic calm. Social badges muted. Tap this frame to post a note or print.",
        theme = PosterTheme.SAGE,
        artPreset = PosterArtPreset.SAGE_HORIZON,
      )
      "studio_poster_0" -> WallPosterConfig(
        propId = propId,
        mode = PosterMode.PRESET_ART,
        title = "STUDIO 01",
        body = "Studio reference wall. Tap to switch art, write-up, or pick a gallery photo.",
        theme = PosterTheme.TERRACOTTA,
        artPreset = PosterArtPreset.SUNBURST_ARCH,
      )
      else -> WallPosterConfig(
        propId = propId,
        mode = PosterMode.WRITE_UP,
        title = "MONOLITH ATELIER",
        body = "Tap any wall frame to post a daily note, architectural print, or personal photo.",
        theme = PosterTheme.PARCHMENT,
        artPreset = PosterArtPreset.NOCTURNE_GRID,
      )
    }
  }

  private fun loadPosters(): MutableMap<String, WallPosterConfig> {
    val map = mutableMapOf(
      "bridge_poster_0" to defaultPosterFor("bridge_poster_0"),
      "sanctuary_poster_0" to defaultPosterFor("sanctuary_poster_0"),
      "studio_poster_0" to defaultPosterFor("studio_poster_0"),
    )
    val raw = prefs.getString(KEY_POSTERS, null) ?: return map
    runCatching {
      val obj = JSONObject(raw)
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        if (k !in ALLOWED_POSTER_PROP_IDS) continue
        runCatching {
          val p = obj.optJSONObject(k) ?: return@runCatching
          val photoName = p.optString("photoFileName", "").ifEmpty { null }
          map[k] = WallPosterConfig(
            propId = k,
            mode = PosterMode.valueOf(p.optString("mode", PosterMode.WRITE_UP.name)),
            title = p.optString("title", "NOTE"),
            body = p.optString("body", ""),
            theme = PosterTheme.valueOf(p.optString("theme", PosterTheme.PARCHMENT.name)),
            artPreset = PosterArtPreset.valueOf(p.optString("artPreset", PosterArtPreset.SUNBURST_ARCH.name)),
            photoFileName = photoName?.takeIf { isSafePosterPhotoFileName(k, it) },
          )
        }
      }
    }
    return map
  }

  private fun persistPosters() {
    val root = JSONObject()
    for ((k, v) in posters) {
      val obj = JSONObject().apply {
        put("mode", v.mode.name)
        put("title", v.title)
        put("body", v.body)
        put("theme", v.theme.name)
        put("artPreset", v.artPreset.name)
        put("photoFileName", v.photoFileName ?: "")
      }
      root.put(k, obj)
    }
    prefs.edit().putString(KEY_POSTERS, root.toString()).apply()
  }

  private fun loadWidgets(): MutableList<CustomWidgetItem> {
    val raw = prefs.getString(KEY_WIDGETS, null)
    if (raw == null) {
      return mutableListOf(
        CustomWidgetItem(
          id = "smart_bridge_note",
          kind = WidgetKind.SMART_NOTE,
          label = "Command Brief",
          customHeader = "BRIDGE BRIEF",
          customNote = "Tap to customize frame, size, or mount live Android App Widgets.",
          frameStyle = WidgetFrameStyle.BRASS,
          span = WidgetSpan.WIDE_2X1,
          wallSlot = WidgetWallSlot.BRIDGE_WALL,
        ),
        CustomWidgetItem(
          id = "smart_sanctuary_timer",
          kind = WidgetKind.SMART_FOCUS,
          label = "Sanctuary Sprint",
          customHeader = "25 MIN FOCUS",
          customNote = "Quiet loft timer • Tap to customize or swap.",
          frameStyle = WidgetFrameStyle.SAGE,
          span = WidgetSpan.COMPACT_1X1,
          wallSlot = WidgetWallSlot.SANCTUARY_WALL,
        ),
      )
    }
    val list = mutableListOf<CustomWidgetItem>()
    val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return list
    for (i in 0 until arr.length()) {
      // A damaged or obsolete record must not hide every valid widget after it.
      val item = runCatching {
        val o = arr.getJSONObject(i)
        val rawSlot = o.optString("wallSlot", WidgetWallSlot.NONE.name)
        val migratedSlot = when (rawSlot) {
          "FOYER_WALL" -> WidgetWallSlot.BRIDGE_WALL
          "STUDY_WALL" -> WidgetWallSlot.SANCTUARY_WALL
          else -> runCatching { WidgetWallSlot.valueOf(rawSlot) }.getOrDefault(WidgetWallSlot.NONE)
        }
        CustomWidgetItem(
          id = o.getString("id"),
          kind = WidgetKind.valueOf(o.optString("kind", WidgetKind.SMART_NOTE.name)),
          appWidgetId = o.optInt("appWidgetId", AppWidgetManager.INVALID_APPWIDGET_ID),
          providerPackage = o.optString("providerPackage", "").ifEmpty { null },
          providerClass = o.optString("providerClass", "").ifEmpty { null },
          label = o.optString("label", "Widget"),
          customHeader = o.optString("customHeader", ""),
          customNote = o.optString("customNote", ""),
          frameStyle = WidgetFrameStyle.valueOf(o.optString("frameStyle", WidgetFrameStyle.BRASS.name)),
          span = WidgetSpan.valueOf(o.optString("span", WidgetSpan.WIDE_2X1.name)),
          tintAlpha = o.optDouble("tintAlpha", 0.92).toFloat(),
          wallSlot = migratedSlot,
        )
      }.getOrNull()
      if (item != null) list.add(item)
    }
    return list
  }

  private fun persistWidgets() {
    val arr = JSONArray()
    for (w in widgets) {
      arr.put(
        JSONObject().apply {
          put("id", w.id)
          put("kind", w.kind.name)
          put("appWidgetId", w.appWidgetId)
          put("providerPackage", w.providerPackage ?: "")
          put("providerClass", w.providerClass ?: "")
          put("label", w.label)
          put("customHeader", w.customHeader)
          put("customNote", w.customNote)
          put("frameStyle", w.frameStyle.name)
          put("span", w.span.name)
          put("tintAlpha", w.tintAlpha.toDouble())
          put("wallSlot", w.wallSlot.name)
        }
      )
    }
    prefs.edit().putString(KEY_WIDGETS, arr.toString()).apply()
  }

  companion object {
    private const val PREFS_NAME = "atrium_widgets_posters_prefs"
    private const val KEY_POSTERS = "wall_posters_json"
    private const val KEY_WIDGETS = "custom_widgets_json"
    private const val ATRIUM_HOST_ID = 0x41545249
  }
}
