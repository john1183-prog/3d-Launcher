package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.util.EnumMap

data class DoorBadgePayload(
  val textureKind: TextureKind,
  val roomName: String,
  val subtitle: String,
  val accentColor: Int,
  val appCount: Int,
)

class DynamicTextureAtlas {

  private val textureIds = EnumMap<TextureKind, Int>(TextureKind::class.java)
  private val socketTextureIds = HashMap<String, Int>()
  private val aiCrystalTextureIds = HashMap<String, Int>()

  /**
   * A GL-thread-owned replacement transaction. Staged texture IDs are invisible
   * to socketTextureId() until commit, so the previous complete set stays usable.
   */
  class DynamicSocketTextureUpdate internal constructor(
    internal val slots: List<SocketVisualSlot>,
  ) {
    internal val replacementIds = HashMap<String, Int>(slots.size)
    internal val allocatedIds = ArrayList<Int>(slots.size)
    internal var nextSlotIndex = 0
    internal var finished = false
  }
  private data class TextureSize(val width: Int, val height: Int)
  private val textureSizes = HashMap<Int, TextureSize>()
  // Reuse the audio meter's CPU surface and drawing primitives between 75 ms updates.
  private var liveAudioVuBitmap: Bitmap? = null
  private var liveAudioVuCanvas: Canvas? = null
  private val audioVuRect = RectF()
  private val audioVuBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = 4f
  }
  private val audioVuBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFF21262D.toInt()
  }
  private val audioVuBarPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val audioVuCapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFF4FD1C5.toInt()
  }
  private val audioVuHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFFF0ECE4.toInt()
    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    textAlign = Paint.Align.CENTER
  }
  private val audioVuStatusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    textAlign = Paint.Align.CENTER
  }

  /**
   * Drops CPU references after the owning EGL context has already been destroyed.
   * Deliberately performs no GLES calls: there is no current GL context here.
   */
  fun releaseCpuResourcesAfterContextDestroyed() {
    liveAudioVuBitmap?.let { bitmap ->
      if (!bitmap.isRecycled) bitmap.recycle()
    }
    liveAudioVuBitmap = null
    liveAudioVuCanvas = null
    textureIds.clear()
    socketTextureIds.clear()
    aiCrystalTextureIds.clear()
    textureSizes.clear()
  }

  fun initStaticTextures() {
    textureIds.clear()
    socketTextureIds.clear()
    aiCrystalTextureIds.clear()
    // A new GL context owns a fresh namespace; cached dimensions from the old one are invalid.
    textureSizes.clear()
    uploadStaticTexture(TextureKind.CONCRETE_FLOOR, createConcreteFloorBitmap(), repeat = true)
    uploadStaticTexture(TextureKind.CONCRETE_WALL, createConcreteWallBitmap(), repeat = true)
    uploadStaticTexture(TextureKind.OAK_TIMBER, createOakTimberBitmap(), repeat = true)
    uploadStaticTexture(TextureKind.GRID_STEEL, createGridSteelBitmap(), repeat = true)
    uploadStaticTexture(TextureKind.GARAGE_FLOOR, createGarageFloorBitmap(), repeat = true)
    uploadStaticTexture(TextureKind.BOOK_SPINES, createBookSpinesBitmap(), repeat = true)
    uploadStaticTexture(TextureKind.GLASS_SKY, createGlassSkyBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.CAMERA_BADGE, createCameraLensBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.MAP_TOPO, createTopoMapBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.COMMS_PANEL, createPanelBitmap("COMMS HUB", "TELEGRAM • DISCORD • MAIL", 0xFF4BB6B8.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.SOCIAL_PANEL, createPanelBitmap("BROADCAST", "LINKEDIN • X • SOCIAL", 0xFFD9794A.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.BROWSER_VISOR, createPanelBitmap("WEB VISOR", "CHROME • BRAVE • SEARCH", 0xFFE2A84B.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.FABRICATOR_SCREEN, createPanelBitmap("FABRICATOR", "STORES • PACKAGES", 0xFF4BB6B8.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.DEV_TERMINAL, createTerminalBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.GITHUB_MATRIX, createCommitMatrixBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.KINEMATICS_DECK, createPanelBitmap("KINEMATICS", "TIMELINE • RIGS • EDIT", 0xFFE2A84B.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.DRAFTING_CANVAS, createDraftingBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.AUDIO_VU, createAudioVuBitmap(audioLevel = 0f, phaseSec = 0f), repeat = false)
    uploadStaticTexture(TextureKind.SANCTUARY_LECTERN, createSanctuaryCardBitmap("SANCTUARY", "STUDY • SCRIPTURE • NOTES"), repeat = false)
    uploadStaticTexture(TextureKind.SANCTUARY_SHELF, createSanctuaryCardBitmap("ARCHIVE PRESS", "BOOKS • PDF • DOCS"), repeat = false)
    uploadStaticTexture(TextureKind.SAFE_VAULT, createPanelBitmap("BIOMETRIC SAFE", "FINANCE • AUTH • GUARD", 0xFFE2A84B.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.TELECOM_PATCH, createPanelBitmap("PATCH BAY", "CARRIER • TUNNEL • VPN", 0xFF4BB6B8.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.RACING_COCKPIT, createPanelBitmap("APEX RIG", "ASPHALT • RACING", 0xFFDF6B52.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.WAR_TABLE, createPanelBitmap("ARENA TABLE", "STRATEGY • CHESS • BOARD", 0xFF4BB6B8.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.CINEMA_WALL, createPanelBitmap("CINEMA WALL", "YOUTUBE • VIDEO • STREAM", 0xFFD9794A.toInt()), repeat = false)
    uploadStaticTexture(TextureKind.JUKEBOX_TOWER, createAudioVuBitmap(audioLevel = 0.62f, phaseSec = 0.4f), repeat = false)
    uploadStaticTexture(TextureKind.AI_CRYSTAL_CORE, createCrystalCoreBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_PORTAL, createDoorBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.DECK_LOGBOOK, createDeckLogbookBitmap(), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_BRIDGE, createDoorPlaqueBitmap("SHIP DECK", "RETURN TO HELM", 0xFFE2A84B.toInt(), appCount = 4, isGarage = false, isAi = false), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_GARAGE, createDoorPlaqueBitmap("PIT-LANE GARAGE", "RACING & CINEMA", 0xFFDF6B52.toInt(), appCount = 0, isGarage = true, isAi = false), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_AI, createDoorPlaqueBitmap("AI OBSERVATORY", "12 NEURAL CRYSTALS", 0xFF4BB6B8.toInt(), appCount = 12, isGarage = false, isAi = true), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_LIBRARY, createDoorPlaqueBitmap("TIMBER LIBRARY", "READING & NOTES", 0xFF70967B.toInt(), appCount = 0, isGarage = false, isAi = false), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_WORKSHOP, createDoorPlaqueBitmap("CRAFT WORKSHOP", "TERMINAL & CODE", 0xFFE2A84B.toInt(), appCount = 0, isGarage = false, isAi = false), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_STUDIO, createDoorPlaqueBitmap("ACOUSTICS STUDIO", "ART & AUDIO", 0xFFD9794A.toInt(), appCount = 0, isGarage = false, isAi = false), repeat = false)
    uploadStaticTexture(TextureKind.DOOR_VAULT, createDoorPlaqueBitmap("CAPTAIN'S SAFE", "FINANCE & GUARD", 0xFFE2A84B.toInt(), appCount = 0, isGarage = false, isAi = false), repeat = false)
    uploadStaticTexture(TextureKind.SOCKET_DEFAULT, createPanelBitmap("SOCKET", "EXPANSION BAY", 0xFF4BB6B8.toInt()), repeat = false)
  }

  fun updateDoorBadgeTextures(badges: List<DoorBadgePayload>) {
    for (badge in badges) {
      val bmp = createDoorPlaqueBitmap(
        roomName = badge.roomName,
        subtitle = badge.subtitle,
        accentColor = badge.accentColor,
        appCount = badge.appCount,
        isGarage = badge.textureKind == TextureKind.DOOR_GARAGE,
        isAi = badge.textureKind == TextureKind.DOOR_AI,
      )
      uploadOwnedTexture(badge.textureKind, bmp, repeat = false)
    }
  }

  fun updateAudioVuTexture(audioLevel: Float, phaseSec: Float) {
    val reusable = liveAudioVuBitmap?.takeIf {
      !it.isRecycled && it.width == 256 && it.height == 192
    }
    val bmp = reusable ?: Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val canvas = if (reusable != null) liveAudioVuCanvas ?: Canvas(bmp) else Canvas(bmp)
    createAudioVuBitmap(
      audioLevel = audioLevel,
      phaseSec = phaseSec,
      reusable = bmp,
      reusableCanvas = canvas,
    )
    liveAudioVuBitmap = bmp
    liveAudioVuCanvas = canvas
    uploadTexture(TextureKind.AUDIO_VU, bmp, repeat = false)
  }

  fun updateClockTexture(timeText: String, dateText: String) {
    val bmp = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF171310.toInt())

    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE2A84B.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 7f
    }
    c.drawRoundRect(RectF(10f, 10f, 502f, 246f), 16f, 16f, border)

    val hdr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF4BB6B8.toInt()
      textSize = 22f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    c.drawText("SHIP DECK • CHRONO", 256f, 48f, hdr)

    val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF5EFE6.toInt()
      textSize = 86f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    c.drawText(timeText, 256f, 148f, timePaint)

    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFB8AA99.toInt()
      textSize = 26f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    c.drawText(dateText, 256f, 206f, datePaint)

    uploadOwnedTexture(TextureKind.CLOCK_SCREEN, bmp, repeat = false)
  }

  fun updateReactorTexture(
    batteryPct: Int,
    isCharging: Boolean,
    thermalLabel: String,
    storageUsedPct: Int,
    storageLabel: String,
  ) {
    val bmp = Bitmap.createBitmap(512, 320, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF171412.toInt())

    val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFD9794A.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 6f
    }
    c.drawRoundRect(RectF(8f, 8f, 504f, 312f), 14f, 14f, frame)

    val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE2A84B.toInt()
      textSize = 24f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    c.drawText("REACTOR TELEMETRY • LIVE STATUS", 26f, 46f, title)

    val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF5EFE6.toInt()
      textSize = 25f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
    val chg = if (isCharging) " [CHG]" else ""
    c.drawText("CELL: $batteryPct%$chg   TEMP: $thermalLabel", 26f, 94f, sub)

    val barBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B241F.toInt() }
    val batColor = when {
      batteryPct <= 20 -> 0xFFDF6B52.toInt()
      batteryPct <= 45 -> 0xFFE2A84B.toInt()
      else -> 0xFF4BB6B8.toInt()
    }
    val batFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = batColor }
    c.drawRoundRect(RectF(26f, 112f, 486f, 142f), 8f, 8f, barBg)
    c.drawRoundRect(RectF(26f, 112f, 26f + 460f * (batteryPct.coerceIn(0, 100) / 100f), 142f), 8f, 8f, batFill)

    c.drawText("STORAGE: $storageLabel", 26f, 198f, sub)
    val stoFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE2A84B.toInt() }
    c.drawRoundRect(RectF(26f, 214f, 486f, 244f), 8f, 8f, barBg)
    c.drawRoundRect(RectF(26f, 214f, 26f + 460f * (storageUsedPct.coerceIn(0, 100) / 100f), 244f), 8f, 8f, stoFill)

    val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF4BB6B8.toInt()
      textSize = 18f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    c.drawText("TAP CONSOLE FOR DEVICE CARE", 26f, 288f, foot)

    uploadOwnedTexture(TextureKind.REACTOR_SCREEN, bmp, repeat = false)
  }

  fun updateArrivalTrayTexture(arrivalAppName: String?, iconBitmap: Bitmap?) {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF141B22.toInt())

    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF38C6D9.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 6f
    }
    c.drawRoundRect(RectF(10f, 10f, 246f, 246f), 18f, 18f, border)

    val hdr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF38C6D9.toInt()
      textSize = 20f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    c.drawText("ARRIVAL TRAY", 128f, 44f, hdr)

    if (iconBitmap != null && !iconBitmap.isRecycled) {
      c.drawBitmap(iconBitmap, null, RectF(78f, 64f, 178f, 164f), Paint(Paint.FILTER_BITMAP_FLAG))
    } else {
      val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8A849.toInt()
        textSize = 54f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
      c.drawText("+", 128f, 134f, glyph)
    }

    val lbl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF2EFE9.toInt()
      textSize = 22f
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    c.drawText((arrivalAppName ?: "Ready for new installs").take(18), 128f, 214f, lbl)

    uploadOwnedTexture(TextureKind.ARRIVAL_TRAY, bmp, repeat = false)
  }

  fun updateHaloSlotTexture(slotIndex: Int, appName: String?, iconBitmap: Bitmap?, accentColor: Int) {
    val kind = when (slotIndex) {
      0 -> TextureKind.HALO_0
      1 -> TextureKind.HALO_1
      2 -> TextureKind.HALO_2
      3 -> TextureKind.HALO_3
      else -> TextureKind.HALO_4
    }
    val bmp = renderAppCartridgeBitmap(appName ?: "Pin App", iconBitmap, accentColor)
    uploadOwnedTexture(kind, bmp, repeat = false)
  }

  fun beginDynamicSocketTextureUpdate(
    slots: List<SocketVisualSlot>,
  ): DynamicSocketTextureUpdate {
    val seen = HashSet<String>(slots.size)
    slots.forEach { slot ->
      check(seen.add(slot.socketPropId)) {
        "Duplicate dynamic socket texture id: ${slot.socketPropId}"
      }
    }
    return DynamicSocketTextureUpdate(slots.toList())
  }

  /**
   * Generates and uploads at most one socket texture. Callers can spread a
   * large replacement across frames without exposing a partially updated set.
   */
  fun uploadNextDynamicSocketTexture(update: DynamicSocketTextureUpdate): Boolean {
    check(!update.finished) { "Dynamic socket texture update is already finished" }
    if (update.nextSlotIndex >= update.slots.size) return true

    val slot = update.slots[update.nextSlotIndex]
    val bmp = try {
      renderAppCartridgeBitmap(slot.appName, slot.iconBitmap, slot.accentColor)
    } catch (failure: Throwable) {
      abortDynamicSocketTextureUpdate(update)
      throw failure
    }
    try {
      val ids = IntArray(1)
      GLES30.glGenTextures(1, ids, 0)
      check(ids[0] != 0) {
        "Unable to allocate GLES texture for socket ${slot.socketPropId}"
      }
      // Track ownership before upload: even a partially failed GL upload must
      // be reclaimed by abortDynamicSocketTextureUpdate().
      update.allocatedIds += ids[0]
      uploadBitmapToId(ids[0], bmp, repeat = false)
      update.replacementIds[slot.socketPropId] = ids[0]
      update.nextSlotIndex++
      return update.nextSlotIndex >= update.slots.size
    } catch (failure: Throwable) {
      abortDynamicSocketTextureUpdate(update)
      throw failure
    } finally {
      if (!bmp.isRecycled) bmp.recycle()
    }
  }

  /** Atomically publishes the fully uploaded replacement and retires old IDs. */
  fun commitDynamicSocketTextureUpdate(update: DynamicSocketTextureUpdate) {
    check(!update.finished) { "Dynamic socket texture update is already finished" }
    check(update.nextSlotIndex == update.slots.size) {
      "Cannot commit an incomplete dynamic socket texture update"
    }

    val previousIds = socketTextureIds.values.filter { it != 0 }
    socketTextureIds.clear()
    socketTextureIds.putAll(update.replacementIds)
    update.finished = true

    val retiredIds = previousIds.filter { it !in update.replacementIds.values }
    if (retiredIds.isNotEmpty()) {
      val ids = retiredIds.toIntArray()
      GLES30.glDeleteTextures(ids.size, ids, 0)
      retiredIds.forEach(textureSizes::remove)
    }
    update.allocatedIds.clear()
  }

  /** Idempotently deletes every staged texture without touching the visible set. */
  fun abortDynamicSocketTextureUpdate(update: DynamicSocketTextureUpdate) {
    if (update.finished) return
    if (update.allocatedIds.isNotEmpty()) {
      val ids = update.allocatedIds.toIntArray()
      GLES30.glDeleteTextures(ids.size, ids, 0)
      update.allocatedIds.forEach(textureSizes::remove)
      update.allocatedIds.clear()
    }
    update.replacementIds.clear()
    update.finished = true
  }

  fun updateDynamicSocketTextures(slots: List<SocketVisualSlot>) {
    val update = beginDynamicSocketTextureUpdate(slots)
    try {
      while (!uploadNextDynamicSocketTexture(update)) {
        // Compatibility path for callers that require a synchronous transaction.
      }
      commitDynamicSocketTextureUpdate(update)
    } catch (failure: Throwable) {
      abortDynamicSocketTextureUpdate(update)
      throw failure
    }
  }

  fun updateAiCrystalTextures(slots: List<AiCrystalVisualSlot>) {
    // Keep the previous crystal set visible until every replacement texture is ready.
    val replacementIds = HashMap<String, Int>(slots.size)
    val allocatedIds = ArrayList<Int>(slots.size)
    try {
      for (slot in slots) {
        check(!replacementIds.containsKey(slot.propId)) {
          "Duplicate AI crystal texture id: ${slot.propId}"
        }
        val bmp = renderAiCrystalPlaqueBitmap(slot)
        try {
          val ids = IntArray(1)
          GLES30.glGenTextures(1, ids, 0)
          check(ids[0] != 0) {
            "Unable to allocate GLES texture for AI crystal ${slot.propId}"
          }
          allocatedIds += ids[0]
          uploadBitmapToId(ids[0], bmp, repeat = false)
          replacementIds[slot.propId] = ids[0]
        } finally {
          if (!bmp.isRecycled) bmp.recycle()
        }
      }
    } catch (failure: Throwable) {
      if (allocatedIds.isNotEmpty()) {
        val ids = allocatedIds.toIntArray()
        GLES30.glDeleteTextures(ids.size, ids, 0)
        allocatedIds.forEach(textureSizes::remove)
      }
      throw failure
    }

    val previousIds = aiCrystalTextureIds.values.filter { it != 0 }
    aiCrystalTextureIds.clear()
    aiCrystalTextureIds.putAll(replacementIds)
    val retiredIds = previousIds.filter { it !in replacementIds.values }
    if (retiredIds.isNotEmpty()) {
      val ids = retiredIds.toIntArray()
      GLES30.glDeleteTextures(ids.size, ids, 0)
      retiredIds.forEach(textureSizes::remove)
    }
  }

  private fun renderAiCrystalPlaqueBitmap(slot: AiCrystalVisualSlot): Bitmap {
    val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF10151C.toInt())

    val topBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = slot.accentColor }
    c.drawRect(0f, 0f, 192f, 14f, topBar)

    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = slot.accentColor
      style = Paint.Style.STROKE
      strokeWidth = 6f
    }
    c.drawRoundRect(RectF(5f, 5f, 187f, 187f), 16f, 16f, border)

    val haloFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = slot.accentColor
      alpha = 46
    }
    c.drawRoundRect(RectF(42f, 28f, 150f, 128f), 22f, 22f, haloFill)

    val haloStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = slot.accentColor
      alpha = 180
      style = Paint.Style.STROKE
      strokeWidth = 3f
    }
    c.drawRoundRect(RectF(42f, 28f, 150f, 128f), 22f, 22f, haloStroke)

    val icon = slot.iconBitmap
    if (icon != null && !icon.isRecycled) {
      c.drawBitmap(icon, null, RectF(52f, 34f, 140f, 122f), Paint(Paint.FILTER_BITMAP_FLAG))
    } else {
      val initials = slot.displayTitle
        .replace("(", " ")
        .replace(")", " ")
        .trim()
        .split(" ")
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "AI" }
      val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF2EFE9.toInt()
        textSize = 44f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
      c.drawText(initials, 96f, 94f, glyph)
    }

    if (slot.isWorkProfile) {
      val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8A849.toInt() }
      c.drawRoundRect(RectF(122f, 18f, 180f, 40f), 8f, 8f, badgeBg)
      val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF121519.toInt()
        textSize = 13f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }
      c.drawText("WORK", 151f, 33f, badgeText)
    }

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF0ECE4.toInt()
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val displayTitle = slot.displayTitle.take(18)
    titlePaint.textSize = fitTextSize(titlePaint, displayTitle, maxWidth = 160f, maxSize = 21f, minSize = 12f)
    c.drawText(displayTitle, 96f, 166f, titlePaint)
    return bmp
  }

  private fun renderAppCartridgeBitmap(appName: String, iconBitmap: Bitmap?, accentColor: Int): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF181B20.toInt())

    val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    c.drawRect(0f, 0f, 256f, 16f, bar)

    val box = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accentColor
      alpha = 36
    }
    c.drawRoundRect(RectF(52f, 38f, 204f, 174f), 24f, 24f, box)

    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accentColor
      style = Paint.Style.STROKE
      strokeWidth = 4f
    }
    c.drawRoundRect(RectF(52f, 38f, 204f, 174f), 24f, 24f, stroke)

    if (iconBitmap != null && !iconBitmap.isRecycled) {
      c.drawBitmap(iconBitmap, null, RectF(74f, 52f, 182f, 160f), Paint(Paint.FILTER_BITMAP_FLAG))
    } else {
      val initials = appName
        .trim()
        .split(" ")
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "+" }
      val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF0ECE4.toInt()
        textSize = 56f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
      c.drawText(initials, 128f, 126f, glyph)
    }

    val lbl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF0ECE4.toInt()
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val safeName = appName.take(18)
    lbl.textSize = fitTextSize(lbl, safeName, maxWidth = 220f, maxSize = 24f, minSize = 13f)
    c.drawText(safeName, 128f, 222f, lbl)
    return bmp
  }

  fun updateWallWidgetTexture(
    kind: TextureKind,
    widget: CustomWidgetItem?,
    liveSnapshot: Bitmap?,
  ) {
    val bmp = Bitmap.createBitmap(512, 320, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val bgColor = widget?.frameStyle?.bgColor ?: 0xFF1A2027.toInt()
    val borderColor = widget?.frameStyle?.borderColor ?: 0xFFE8A849.toInt()
    c.drawColor(bgColor)

    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = borderColor
      style = Paint.Style.STROKE
      strokeWidth = 10f
    }
    c.drawRoundRect(RectF(10f, 10f, 502f, 310f), 16f, 16f, border)

    if (widget == null) {
      val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8A849.toInt()
        textSize = 28f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
      c.drawText("ATELIER WIDGET BOARD", 256f, 138f, title)
      val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA7B0BA.toInt()
        textSize = 21f
        textAlign = Paint.Align.CENTER
      }
      c.drawText("Tap to mount & customize widgets", 256f, 182f, sub)
      uploadOwnedTexture(kind, bmp, repeat = false)
      return
    }

    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = borderColor
      textSize = 22f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val headerText = widget.customHeader.ifBlank { widget.label.uppercase() }.take(26)
    c.drawText(headerText, 28f, 48f, headerPaint)

    val spanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFA7B0BA.toInt()
      textSize = 18f
      textAlign = Paint.Align.RIGHT
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
    c.drawText(widget.span.label.uppercase(), 484f, 46f, spanPaint)

    if (liveSnapshot != null && !liveSnapshot.isRecycled) {
      val dst = RectF(24f, 64f, 488f, 276f)
      val src = Rect(0, 0, liveSnapshot.width, liveSnapshot.height)
      c.drawBitmap(liveSnapshot, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
    } else {
      val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
      c.drawRoundRect(RectF(26f, 68f, 486f, 266f), 12f, 12f, cardPaint)

      val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF2EFE9.toInt()
        textSize = 29f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
      c.drawText(widget.label.take(24), 44f, 114f, titlePaint)

      val bodyText = widget.customNote.ifBlank { "Mounted widget. Tap frame to customize." }
      val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD5DCE2.toInt()
        textSize = 23f
      }
      val layout = StaticLayout.Builder.obtain(bodyText, 0, bodyText.length, tp, 412)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setMaxLines(4)
        .build()
      c.save()
      c.translate(44f, 134f)
      layout.draw(c)
      c.restore()
    }

    val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFA7B0BA.toInt()
      textSize = 17f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    c.drawText("TAP FRAME TO CUSTOMIZE", 28f, 294f, footer)

    uploadOwnedTexture(kind, bmp, repeat = false)
  }

  fun updateWallPosterTexture(
    kind: TextureKind,
    config: WallPosterConfig,
    photoBitmap: Bitmap?,
  ) {
    val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)

    when (config.mode) {
      PosterMode.PHOTO -> {
        c.drawColor(0xFFF2EFE9.toInt())
        val inner = RectF(34f, 34f, 478f, 434f)
        if (photoBitmap != null && !photoBitmap.isRecycled) {
          val src = centerCropRect(photoBitmap.width, photoBitmap.height, inner.width(), inner.height())
          c.drawBitmap(photoBitmap, src, inner, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
          val emptyBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD0D5DC.toInt() }
          c.drawRect(inner, emptyBg)
          val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF272E38.toInt()
            textSize = 26f
            textAlign = Paint.Align.CENTER
          }
          c.drawText("TAP TO PICK PHOTO", 256f, 236f, txt)
        }
        val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF121519.toInt()
          textSize = 24f
          typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
          textAlign = Paint.Align.CENTER
        }
        c.drawText(config.title.ifBlank { "GALLERY PRINT" }.take(26), 256f, 476f, caption)
      }

      PosterMode.PRESET_ART -> {
        drawArtPreset(c, config.artPreset, config.title)
      }

      PosterMode.WRITE_UP -> {
        val theme = config.theme
        c.drawColor(theme.bgColor)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = theme.accentColor
          style = Paint.Style.STROKE
          strokeWidth = 10f
        }
        c.drawRect(22f, 22f, 490f, 490f, border)
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
        c.drawRect(48f, 52f, 148f, 62f, rule)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = theme.titleColor
          textSize = 42f
          typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleText = config.title.ifBlank { "ATELIER NOTE" }.take(36)
        val titleLayout = StaticLayout.Builder.obtain(titleText, 0, titleText.length, titlePaint, 412)
          .setMaxLines(2)
          .build()
        c.save()
        c.translate(48f, 84f)
        titleLayout.draw(c)
        c.restore()

        val bodyText = config.body.ifBlank { "Tap frame to edit your wall write-up, preset print, or photo." }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = theme.bodyColor
          textSize = 28f
        }
        val bodyLayout = StaticLayout.Builder.obtain(bodyText, 0, bodyText.length, bodyPaint, 412)
          .setLineSpacing(6f, 1.05f)
          .setMaxLines(7)
          .build()
        c.save()
        c.translate(48f, 200f)
        bodyLayout.draw(c)
        c.restore()

        val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = theme.accentColor
          textSize = 18f
          typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        c.drawText("TAP FRAME TO EDIT", 48f, 464f, foot)
      }
    }

    uploadOwnedTexture(kind, bmp, repeat = false)
  }

  private fun drawArtPreset(c: Canvas, preset: PosterArtPreset, title: String) {
    when (preset) {
      PosterArtPreset.SUNBURST_ARCH -> {
        c.drawColor(0xFFF4ECDF.toInt())
        val arch = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD97745.toInt() }
        c.drawArc(RectF(86f, 64f, 426f, 404f), 180f, 180f, true, arch)
        c.drawRect(86f, 234f, 426f, 410f, arch)
        val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8A849.toInt() }
        c.drawCircle(256f, 210f, 76f, sun)
        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF121519.toInt() }
        c.drawRect(156f, 286f, 356f, 410f, base)
      }
      PosterArtPreset.BAUHAUS_LOFT -> {
        c.drawColor(0xFF1C2128.toInt())
        val cyan = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF38C6D9.toInt() }
        val copper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD97745.toInt() }
        val amber = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8A849.toInt() }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2EFE9.toInt() }
        c.drawCircle(170f, 170f, 96f, copper)
        c.drawRect(256f, 74f, 438f, 320f, cyan)
        c.drawCircle(347f, 320f, 70f, amber)
        c.drawRect(74f, 310f, 240f, 410f, ink)
      }
      PosterArtPreset.SAGE_HORIZON -> {
        c.drawColor(0xFF36463D.toInt())
        val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEFE6D6.toInt() }
        c.drawRect(36f, 36f, 476f, 270f, sky)
        val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8A849.toInt() }
        c.drawCircle(340f, 148f, 66f, sun)
        val hill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF6F947E.toInt() }
        c.drawArc(RectF(36f, 180f, 356f, 420f), 180f, 180f, true, hill)
      }
      PosterArtPreset.NOCTURNE_GRID -> {
        c.drawColor(0xFF121519.toInt())
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF273442.toInt()
          strokeWidth = 4f
        }
        for (i in 1..6) {
          val p = i * 72f
          c.drawLine(p, 36f, p, 416f, grid)
          c.drawLine(36f, p, 476f, p, grid)
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF38C6D9.toInt()
          style = Paint.Style.STROKE
          strokeWidth = 14f
        }
        c.drawCircle(256f, 224f, 108f, ring)
      }
    }
    val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDD121519.toInt() }
    c.drawRect(36f, 430f, 476f, 482f, labelBg)
    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF2EFE9.toInt()
      textSize = 22f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    c.drawText(title.ifBlank { preset.label }.uppercase().take(28), 256f, 464f, label)
  }

  private fun centerCropRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): Rect {
    val srcRatio = srcW.toFloat() / srcH.coerceAtLeast(1)
    val dstRatio = dstW / dstH.coerceAtLeast(1f)
    return if (srcRatio > dstRatio) {
      val newW = (srcH * dstRatio).toInt()
      val left = ((srcW - newW) / 2).coerceAtLeast(0)
      Rect(left, 0, left + newW, srcH)
    } else {
      val newH = (srcW / dstRatio).toInt()
      val top = ((srcH - newH) / 2).coerceAtLeast(0)
      Rect(0, top, srcW, top + newH)
    }
  }

  fun getTextureId(kind: TextureKind): Int = textureIds[kind] ?: 0

  fun getSocketTextureId(socketPropId: String?): Int {
    if (socketPropId == null) return 0
    return socketTextureIds[socketPropId] ?: 0
  }

  fun getAiCrystalTextureId(propId: String?): Int {
    if (propId == null) return 0
    return aiCrystalTextureIds[propId] ?: 0
  }

  /** Uploads a generated one-shot bitmap and releases its CPU-side pixels immediately. */
  private fun uploadStaticTexture(kind: TextureKind, bitmap: Bitmap, repeat: Boolean) {
    uploadOwnedTexture(kind, bitmap, repeat)
  }

  private fun uploadOwnedTexture(kind: TextureKind, bitmap: Bitmap, repeat: Boolean) {
    try {
      uploadTexture(kind, bitmap, repeat)
    } finally {
      if (!bitmap.isRecycled) bitmap.recycle()
    }
  }

  private fun uploadTexture(kind: TextureKind, bitmap: Bitmap, repeat: Boolean) {
    val existing = textureIds[kind]
    val texId = if (existing != null && existing != 0) {
      existing
    } else {
      val ids = IntArray(1)
      GLES30.glGenTextures(1, ids, 0)
      check(ids[0] != 0) { "Unable to allocate GLES texture for ${kind}" }
      textureIds[kind] = ids[0]
      ids[0]
    }
    uploadBitmapToId(texId, bitmap, repeat)
  }

  private fun uploadBitmapToId(texId: Int, bitmap: Bitmap, repeat: Boolean) {
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
    GLES30.glTexParameteri(
      GLES30.GL_TEXTURE_2D,
      GLES30.GL_TEXTURE_WRAP_S,
      if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE,
    )
    GLES30.glTexParameteri(
      GLES30.GL_TEXTURE_2D,
      GLES30.GL_TEXTURE_WRAP_T,
      if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE,
    )
    GLES30.glTexParameteri(
      GLES30.GL_TEXTURE_2D,
      GLES30.GL_TEXTURE_MIN_FILTER,
      if (repeat) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR,
    )
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    val nextSize = TextureSize(bitmap.width, bitmap.height)
    if (textureSizes[texId] == nextSize) {
      // Preserve the existing GPU allocation when only the pixels have changed.
      GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, bitmap)
    } else {
      GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
      textureSizes[texId] = nextSize
    }
    if (repeat) {
      GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    }
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
  }

  private fun createConcreteFloorBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFFC2C7CE.toInt())
    val seam = Paint().apply {
      color = 0xFF9EA6B0.toInt()
      strokeWidth = 3f
    }
    c.drawLine(0f, 128f, 256f, 128f, seam)
    c.drawLine(128f, 0f, 128f, 256f, seam)
    val speck = Paint().apply { color = 0xFFAEB5BE.toInt() }
    for (i in 0 until 24) {
      val x = ((i * 53) % 240).toFloat()
      val y = ((i * 97) % 240).toFloat()
      c.drawCircle(x, y, 2.5f, speck)
    }
    return bmp
  }

  private fun createConcreteWallBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFFCBCFD6.toInt())
    val tie = Paint().apply {
      color = 0xFFA3ABB5.toInt()
      strokeWidth = 2f
    }
    c.drawLine(0f, 85f, 256f, 85f, tie)
    c.drawLine(0f, 170f, 256f, 170f, tie)
    c.drawCircle(64f, 42f, 4f, tie)
    c.drawCircle(192f, 42f, 4f, tie)
    c.drawCircle(64f, 212f, 4f, tie)
    c.drawCircle(192f, 212f, 4f, tie)
    return bmp
  }

  private fun createOakTimberBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFFDDCBB5.toInt())
    val seam = Paint().apply {
      color = 0xFFB09B82.toInt()
      strokeWidth = 3f
    }
    val grain = Paint().apply {
      color = 0xFFCCB8A0.toInt()
      strokeWidth = 2f
    }
    val plankHeight = 64f
    for (row in 0 until 4) {
      val y = row * plankHeight
      c.drawLine(0f, y, 256f, y, seam)
      val offset = if (row % 2 == 0) 64f else 192f
      c.drawLine(offset, y, offset, y + plankHeight, seam)
      c.drawLine(0f, y + 20f, 256f, y + 20f, grain)
      c.drawLine(0f, y + 44f, 256f, y + 44f, grain)
    }
    return bmp
  }

  private fun createGridSteelBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFFDCE4EA.toInt())
    val line = Paint().apply {
      color = 0xFFB0C4D0.toInt()
      strokeWidth = 4f
    }
    for (i in 0..4) {
      val p = i * 64f
      c.drawLine(p, 0f, p, 256f, line)
      c.drawLine(0f, p, 256f, p, line)
    }
    return bmp
  }

  private fun createGlassSkyBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val grad = Paint().apply {
      shader = LinearGradient(
        0f, 0f, 0f, 256f,
        0xFFFFFFFF.toInt(), 0xFFD8E9F0.toInt(),
        Shader.TileMode.CLAMP,
      )
    }
    c.drawRect(0f, 0f, 256f, 256f, grad)
    val mullion = Paint().apply {
      color = 0xFF3A4452.toInt()
      strokeWidth = 6f
    }
    c.drawLine(85f, 0f, 85f, 256f, mullion)
    c.drawLine(170f, 0f, 170f, 256f, mullion)
    c.drawLine(0f, 128f, 256f, 128f, mullion)
    return bmp
  }

  private fun createCameraLensBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF121519.toInt())
    val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE8A849.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 10f
    }
    c.drawCircle(64f, 64f, 50f, outer)
    val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF38C6D9.toInt() }
    c.drawCircle(64f, 64f, 32f, glass)
    val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB8FFFFFF.toInt() }
    c.drawCircle(52f, 52f, 10f, glint)
    return bmp
  }

  private fun createTopoMapBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF0E1D24.toInt())
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF38C6D9.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 3f
    }
    for (r in 24..110 step 22) {
      c.drawCircle(138f, 114f, r.toFloat(), ring)
    }
    val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE8A849.toInt()
      textSize = 22f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    c.drawText("TOPO MAPS", 18f, 232f, txt)
    return bmp
  }

  private fun createPanelBitmap(title: String, sub: String, accent: Int): Bitmap {
    val bmp = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF14171C.toInt())
    val bar = Paint().apply { color = accent }
    c.drawRect(0f, 0f, 256f, 18f, bar)
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accent
      style = Paint.Style.STROKE
      strokeWidth = 5f
    }
    c.drawRoundRect(RectF(8f, 8f, 248f, 184f), 12f, 12f, border)
    val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF0ECE4.toInt()
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    tPaint.textSize = fitTextSize(tPaint, title, maxWidth = 216f, maxSize = 26f, minSize = 14f)
    c.drawText(title, 128f, 92f, tPaint)
    val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accent
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    val safeSub = sub.take(28)
    sPaint.textSize = fitTextSize(sPaint, safeSub, maxWidth = 216f, maxSize = 15f, minSize = 10f)
    c.drawText(safeSub, 128f, 136f, sPaint)
    return bmp
  }

  private fun createTerminalBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF0E1412.toInt())
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF4FD1C5.toInt()
      textSize = 20f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    c.drawText("$> FOUNDRY_SHELL", 16f, 38f, p)
    p.color = 0xFF7AE582.toInt()
    p.textSize = 18f
    c.drawText("TERMUX • PY • C++", 16f, 80f, p)
    c.drawText("ACODE • DEV RIG", 16f, 114f, p)
    p.color = 0xFFD98A4E.toInt()
    c.drawText("_ READY", 16f, 152f, p)
    return bmp
  }

  private fun createCommitMatrixBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF12161B.toInt())
    val cell = Paint()
    val palette = intArrayOf(0xFF1E262E.toInt(), 0xFF285E6B.toInt(), 0xFF4FD1C5.toInt(), 0xFFD98A4E.toInt())
    for (row in 0 until 5) {
      for (col in 0 until 9) {
        cell.color = palette[(row * 7 + col * 3) % palette.size]
        val x = 18f + col * 24f
        val y = 52f + row * 24f
        c.drawRoundRect(RectF(x, y, x + 18f, y + 18f), 4f, 4f, cell)
      }
    }
    val hdr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF0ECE4.toInt()
      textSize = 20f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    c.drawText("GITHUB MATRIX", 18f, 34f, hdr)
    return bmp
  }

  /**
   * Gamma-balanced cyber-industrial architectural drafting mat replacing the blown-out white quad.
   */
  private fun createDraftingBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF1A1E24.toInt())

    val gridPaint = Paint().apply {
      color = 0xFF28303A.toInt()
      strokeWidth = 1.5f
    }
    for (x in 16..240 step 24) {
      c.drawLine(x.toFloat(), 14f, x.toFloat(), 178f, gridPaint)
    }
    for (y in 16..176 step 24) {
      c.drawLine(14f, y.toFloat(), 242f, y.toFloat(), gridPaint)
    }

    val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFD98A4E.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 4f
    }
    c.drawRoundRect(RectF(10f, 10f, 246f, 182f), 10f, 10f, frame)

    val cyanStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF4FD1C5.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 3f
    }
    c.drawCircle(92f, 96f, 44f, cyanStroke)
    c.drawRect(RectF(124f, 54f, 224f, 146f), cyanStroke)
    c.drawLine(40f, 96f, 232f, 96f, Paint().apply { color = 0x55D98A4E; strokeWidth = 2f })
    c.drawLine(92f, 36f, 92f, 156f, Paint().apply { color = 0x55D98A4E; strokeWidth = 2f })

    val copperDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD98A4E.toInt() }
    c.drawCircle(92f, 96f, 8f, copperDot)
    c.drawCircle(174f, 100f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE8A65D.toInt()
      alpha = 190
    })

    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF0ECE4.toInt()
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    label.textSize = fitTextSize(label, "DRAFTING MAT • 01", maxWidth = 212f, maxSize = 14f, minSize = 10f)
    c.drawText("DRAFTING MAT • 01", 20f, 168f, label)
    return bmp
  }

  private fun createAudioVuBitmap(
    audioLevel: Float = 0f,
    phaseSec: Float = 0f,
    reusable: Bitmap? = null,
    reusableCanvas: Canvas? = null,
  ): Bitmap {
    val bmp = reusable?.takeIf {
      !it.isRecycled && it.width == 256 && it.height == 192
    } ?: Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val c = reusableCanvas ?: Canvas(bmp)
    c.drawColor(0xFF14161A.toInt())

    val clampedLevel = audioLevel.coerceIn(0f, 1f)
    val isActive = clampedLevel > 0.02f

    audioVuBorderPaint.color = if (isActive) 0xFFD98A4E.toInt() else 0xFF323842.toInt()
    audioVuRect.set(6f, 6f, 250f, 186f)
    c.drawRoundRect(audioVuRect, 12f, 12f, audioVuBorderPaint)

    val baselineY = 164f
    val bandCount = 10
    for (i in 0 until bandCount) {
      val left = 20f + i * 22f
      audioVuRect.set(left, 62f, left + 15f, baselineY)
      c.drawRoundRect(audioVuRect, 3f, 3f, audioVuBackgroundPaint)
      val wave = if (isActive) {
        val raw = kotlin.math.sin(phaseSec * (4.2 + i * 0.55) + i * 0.85).toFloat() * 0.5f + 0.5f
        val harm = kotlin.math.cos(phaseSec * 2.9 - i * 0.6).toFloat() * 0.5f + 0.5f
        ((0.18f + 0.62f * raw + 0.20f * harm) * clampedLevel).coerceIn(0.08f, 1f)
      } else {
        0.07f
      }
      audioVuBarPaint.color = when {
        !isActive -> 0xFF4A5360.toInt()
        i % 3 == 0 -> 0xFF4FD1C5.toInt()
        i % 2 == 0 -> 0xFFE8A65D.toInt()
        else -> 0xFFD98A4E.toInt()
      }
      val top = baselineY - wave * 96f
      audioVuRect.set(left, top, left + 15f, baselineY)
      c.drawRoundRect(audioVuRect, 3f, 3f, audioVuBarPaint)
      if (isActive) {
        audioVuRect.set(
          left,
          (top - 6f).coerceAtLeast(58f),
          left + 15f,
          (top - 2f).coerceAtLeast(62f),
        )
        c.drawRoundRect(audioVuRect, 2f, 2f, audioVuCapPaint)
      }
    }

    audioVuHeaderPaint.textSize = fitTextSize(
      audioVuHeaderPaint,
      "ACOUSTICS DECK",
      maxWidth = 220f,
      maxSize = 18f,
      minSize = 12f,
    )
    c.drawText("ACOUSTICS DECK", 128f, 32f, audioVuHeaderPaint)

    val statusText = if (isActive) "LIVE AUDIO • SYNCED" else "STANDBY • FLAT IDLE"
    audioVuStatusPaint.color = if (isActive) 0xFF4FD1C5.toInt() else 0xFF9AA3AE.toInt()
    audioVuStatusPaint.textSize = fitTextSize(
      audioVuStatusPaint,
      statusText,
      maxWidth = 220f,
      maxSize = 12f,
      minSize = 9f,
    )
    c.drawText(statusText, 128f, 50f, audioVuStatusPaint)
    return bmp
  }

  private fun createSanctuaryCardBitmap(title: String, sub: String): Bitmap {
    val bmp = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF28342E.toInt())
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF6F947E.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 6f
    }
    c.drawRoundRect(RectF(10f, 10f, 246f, 182f), 14f, 14f, border)
    val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF2EFE9.toInt()
      textSize = 26f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    c.drawText(title, 128f, 88f, tPaint)
    val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFB8CEBF.toInt()
      textSize = 16f
      textAlign = Paint.Align.CENTER
    }
    c.drawText(sub, 128f, 128f, sPaint)
    return bmp
  }

  private fun createCrystalCoreBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(128, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val grad = Paint().apply {
      shader = LinearGradient(
        0f, 0f, 128f, 256f,
        0xFFFFFFFF.toInt(), 0xFF88D4E2.toInt(),
        Shader.TileMode.CLAMP,
      )
    }
    c.drawRect(0f, 0f, 128f, 256f, grad)
    val line = Paint().apply {
      color = 0x88FFFFFF.toInt()
      strokeWidth = 4f
    }
    c.drawLine(64f, 0f, 64f, 256f, line)
    c.drawLine(0f, 128f, 128f, 128f, line)
    return bmp
  }

  private fun createDoorBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 512, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF1F262E.toInt())
    val trim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF38C6D9.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 8f
    }
    c.drawRect(22f, 22f, 234f, 490f, trim)
    val plaque = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF121519.toInt() }
    c.drawRoundRect(RectF(36f, 188f, 220f, 270f), 12f, 12f, plaque)
    val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE8A849.toInt()
      textSize = 26f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    c.drawText("APP MATRIX", 128f, 238f, txt)
    return bmp
  }

  private fun createGarageFloorBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val darkTile = Paint().apply { color = 0xFF282B33.toInt() }
    val lightTile = Paint().apply { color = 0xFF4B5160.toInt() }
    val tile = 64f
    for (row in 0 until 4) {
      for (col in 0 until 4) {
        val paint = if ((row + col) % 2 == 0) darkTile else lightTile
        c.drawRect(col * tile, row * tile, (col + 1) * tile, (row + 1) * tile, paint)
      }
    }
    val stripe = Paint().apply {
      color = 0xFFDF6B52.toInt()
      strokeWidth = 3f
    }
    c.drawLine(0f, 2f, 256f, 2f, stripe)
    return bmp
  }

  private fun createBookSpinesBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF332318.toInt())
    val spineColors = intArrayOf(
      0xFF8C3B32.toInt(),
      0xFF335B49.toInt(),
      0xFF2E4663.toInt(),
      0xFF7D5836.toInt(),
      0xFF5A394D.toInt(),
      0xFF9C7235.toInt(),
    )
    val shelfPaint = Paint().apply { color = 0xFF4D3523.toInt() }
    val bookPaint = Paint()
    val bandPaint = Paint().apply { color = 0xFFE2A84B.toInt() }
    for (shelf in 0 until 3) {
      val topY = 8f + shelf * 84f
      val bottomY = topY + 68f
      var x = 6f
      var idx = shelf * 5
      while (x < 246f) {
        val w = 14f + ((idx * 7) % 10)
        val hTrim = ((idx * 11) % 12).toFloat()
        bookPaint.color = spineColors[idx % spineColors.size]
        c.drawRect(x, topY + hTrim, (x + w - 2f).coerceAtMost(250f), bottomY, bookPaint)
        c.drawRect(x + 1f, topY + hTrim + 10f, (x + w - 3f).coerceAtMost(249f), topY + hTrim + 14f, bandPaint)
        x += w
        idx++
      }
      c.drawRect(0f, bottomY, 256f, bottomY + 12f, shelfPaint)
    }
    return bmp
  }

  private fun createDeckLogbookBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF2B1C14.toInt())

    val brass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE2A84B.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 10f
    }
    c.drawRoundRect(RectF(12f, 12f, 244f, 244f), 14f, 14f, brass)

    val parchment = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF5EFE6.toInt() }
    c.drawRoundRect(RectF(36f, 28f, 224f, 224f), 10f, 10f, parchment)

    val spine = Paint().apply { color = 0xFF5D3A24.toInt() }
    c.drawRect(18f, 18f, 44f, 238f, spine)

    val compass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF4BB6B8.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 5f
    }
    c.drawCircle(134f, 92f, 34f, compass)
    c.drawLine(134f, 52f, 134f, 132f, compass)
    c.drawLine(94f, 92f, 174f, 92f, compass)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF1E1814.toInt()
      typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    titlePaint.textSize = fitTextSize(titlePaint, "DECK LOGBOOK", maxWidth = 172f, maxSize = 23f, minSize = 14f)
    c.drawText("DECK LOGBOOK", 134f, 168f, titlePaint)

    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF8C4E27.toInt()
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    subPaint.textSize = fitTextSize(subPaint, "ALL APPS • TAP", maxWidth = 172f, maxSize = 17f, minSize = 11f)
    c.drawText("ALL APPS • TAP", 134f, 200f, subPaint)
    return bmp
  }

  private fun createDoorPlaqueBitmap(
    roomName: String,
    subtitle: String,
    accentColor: Int,
    appCount: Int,
    isGarage: Boolean,
    isAi: Boolean,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(384, 224, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val bgColor = if (isAi) 0xFF0E1D25.toInt() else 0xFF16181D.toInt()
    c.drawColor(bgColor)

    if (isGarage) {
      val checkLight = Paint().apply { color = 0xFFF0ECE4.toInt() }
      val checkDark = Paint().apply { color = 0xFF1A1D22.toInt() }
      val sq = 24f
      for (col in 0 until 16) {
        c.drawRect(col * sq, 0f, (col + 1) * sq, 18f, if (col % 2 == 0) checkLight else checkDark)
      }
    } else {
      val topRibbon = Paint().apply { color = accentColor }
      c.drawRect(0f, 0f, 384f, 14f, topRibbon)
    }

    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accentColor
      style = Paint.Style.STROKE
      strokeWidth = 7f
    }
    c.drawRoundRect(RectF(8f, 8f, 376f, 216f), 16f, 16f, border)

    val badgeText = if (appCount > 0) "$appCount APPS" else "PORTAL"
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accentColor
      alpha = 46
    }
    c.drawRoundRect(RectF(108f, 28f, 276f, 60f), 999f, 999f, badgePaint)
    val badgeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accentColor
      style = Paint.Style.STROKE
      strokeWidth = 2.5f
    }
    c.drawRoundRect(RectF(108f, 28f, 276f, 60f), 999f, 999f, badgeStroke)

    val badgeLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accentColor
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    badgeLabel.textSize = fitTextSize(badgeLabel, badgeText, maxWidth = 148f, maxSize = 18f, minSize = 11f)
    c.drawText(badgeText, 192f, 50f, badgeLabel)

    val displayRoomName = roomName.uppercase().take(24)
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFF0ECE4.toInt()
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    titlePaint.textSize = fitTextSize(titlePaint, displayRoomName, maxWidth = 332f, maxSize = 31f, minSize = 15f)
    c.drawText(displayRoomName, 192f, 118f, titlePaint)

    val safeSub = subtitle.take(32)
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF9AA3AE.toInt()
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    subPaint.textSize = fitTextSize(subPaint, safeSub, maxWidth = 332f, maxSize = 18f, minSize = 11f)
    c.drawText(safeSub, 192f, 162f, subPaint)

    val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accentColor
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    foot.textSize = fitTextSize(foot, "TAP DOOR TO ENTER", maxWidth = 332f, maxSize = 16f, minSize = 11f)
    c.drawText("TAP DOOR TO ENTER", 192f, 196f, foot)
    return bmp
  }

  companion object {
    /**
     * Scales text downward via Paint.measureText() so bench, panel, and door plaques
     * always fit inside their horizontal padding without clipping.
     */
    internal fun fitTextSize(
      paint: Paint,
      text: String,
      maxWidth: Float,
      maxSize: Float,
      minSize: Float = 11f,
    ): Float {
      if (text.isBlank()) return maxSize
      var size = maxSize
      paint.textSize = size
      while (size > minSize && paint.measureText(text) > maxWidth) {
        size -= 1f
        paint.textSize = size
      }
      return size.coerceAtLeast(minSize)
    }
  }
}
