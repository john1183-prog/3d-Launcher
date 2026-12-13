package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class WallWidgetRenderPayload(
  val bridgeWidget: CustomWidgetItem?,
  val sanctuaryWidget: CustomWidgetItem?,
  val bridgeSnapshot: Bitmap?,
  val sanctuarySnapshot: Bitmap?,
)

data class WallPosterRenderItem(
  val textureKind: TextureKind,
  val config: WallPosterConfig,
  val photoBitmap: Bitmap?,
)

data class HaloVisualSlot(
  val appName: String?,
  val iconBitmap: Bitmap?,
  val accentColor: Int,
)

data class SocketVisualSlot(
  val socketPropId: String,
  val appName: String,
  val iconBitmap: Bitmap?,
  val accentColor: Int,
)

data class AiCrystalVisualSlot(
  val propId: String,
  val displayTitle: String,
  val iconBitmap: Bitmap?,
  val accentColor: Int,
  val isWorkProfile: Boolean = false,
)

data class ArrivalVisualPayload(
  val appName: String?,
  val iconBitmap: Bitmap?,
)

data class TelemetrySnapshot(
  val timeText: String,
  val dateText: String,
  val batteryPct: Int,
  val isCharging: Boolean,
  val thermalLabel: String,
  val storageUsedPct: Int,
  val storageLabel: String,
  val hourOfDay: Float,
)

class GLAtelierRenderer(
  initialWorld: AtelierWorld,
  private val onGazeTargetChanged: (StationProp?, ZoneConfig?) -> Unit,
  private val onTapResult: (StationProp?, ZoneConfig?) -> Unit,
  private val onInspectResult: (StationProp) -> Unit = {},
  private val onPoseChanged: (x: Float, z: Float, yawDeg: Float, pitchDeg: Float) -> Unit = { _, _, _, _ -> },
) : GLSurfaceView.Renderer {

  @Volatile private var currentWorld: AtelierWorld = initialWorld

  private var programId = 0
  private var uMvpLoc = 0
  private var uBaseColorLoc = 0
  private var uEmissiveLoc = 0
  private var uHighlightLoc = 0
  private var uHighlightColorLoc = 0
  private var uHasTexLoc = 0
  private var uTexLoc = 0
  private var uCamPosLoc = 0
  private var uAmbientBoostLoc = 0
  private var uTimeLoc = 0
  private var uIsConduitLoc = 0
  private var uIsSkyGlassLoc = 0
  private var uIsSocialAccentLoc = 0
  private var uSanctuaryMuteLoc = 0
  private var uSkyTopLoc = 0
  private var uSkyHorizonLoc = 0
  private var uWeatherModeLoc = 0
  private var uBounceTintLoc = 0

  private var staticBatches: List<MeshBatch> = emptyList()
  private var dynamicSocketBatches: List<MeshBatch> = emptyList()
  private var dynamicSockets: List<StationProp> = emptyList()
  private var mergedStations: List<StationProp> = initialWorld.stations
  private val textureAtlas = DynamicTextureAtlas()

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val viewProjMatrix = FloatArray(16)
  private val invViewProjMatrix = FloatArray(16)

  private var viewportWidth = 1
  private var viewportHeight = 1

  // Camera state (owned on GL thread)
  private var camX = initialWorld.spawnX
  private var camY = initialWorld.spawnY
  private var currentFloorY = initialWorld.spawnY - AtelierWorldConfig.EYE_HEIGHT
  private var camZ = initialWorld.spawnZ
  private var yawDeg = initialWorld.spawnYawDeg
  private var pitchDeg = initialWorld.spawnPitchDeg

  private val waypointQueue = ArrayDeque<Pair<Float, Float>>()
  private var pendingArrivalPose: Pair<Float, Float>? = null
  private var focusGlideTarget: NavigationAndPhysics.StationFocusPose? = null
  private var autoAlignActive = false
  private var lastFrameNs = 0L
  private var startNs = 0L

  @Volatile private var moveForwardInput = 0f
  @Volatile private var moveStrafeInput = 0f
  @Volatile private var ambientBoost = 1.0f
  @Volatile private var skyMoodPreset = SkyMoodPreset.AUTO
  @Volatile private var activeAiPropId: String? = null
  @Volatile private var activeAlertStationIds: Set<String> = emptySet()
  @Volatile private var eyeHeight: Float = AtelierWorldConfig.EYE_HEIGHT
  @Volatile private var autoLevelPitchEnabled: Boolean = true
  private var lastLookInputNs: Long = 0L
  private val restingPitchDeg: Float = -4.0f

  private val glActions = ConcurrentLinkedQueue<() -> Unit>()

  private var lastReportedPropId: String? = "__init__"
  private var lastReportedZoneId: String? = "__init__"
  private var currentTargetPropId: String? = null
  private var currentZone: ZoneConfig? = initialWorld.zones.firstOrNull()
  private var currentHourOfDay: Float = 12f
  private var lastPoseEmitNs = 0L
  private var lastEmittedX = Float.NaN
  private var lastEmittedZ = Float.NaN
  private var lastEmittedYaw = Float.NaN
  private var lastEmittedPitch = Float.NaN

  @Volatile private var pendingTelemetry: TelemetrySnapshot? = TelemetrySnapshot(
    timeText = "12:00",
    dateText = "ATELIER",
    batteryPct = 100,
    isCharging = false,
    thermalLabel = "30°C NOMINAL",
    storageUsedPct = 30,
    storageLabel = "READY",
    hourOfDay = 12f,
  )
  @Volatile private var pendingHaloSlots: List<HaloVisualSlot>? = null
  @Volatile private var pendingArrival: ArrivalVisualPayload? = null
  @Volatile private var pendingDynamicSockets: Pair<List<StationProp>, List<SocketVisualSlot>>? = null
  @Volatile private var pendingAiCrystals: List<AiCrystalVisualSlot>? = null
  @Volatile private var lastAiCrystalSlots: List<AiCrystalVisualSlot>? = null
  @Volatile private var pendingWallWidgets: WallWidgetRenderPayload? = null
  @Volatile private var pendingWallPosters: List<WallPosterRenderItem>? = null
  @Volatile private var pendingDoorBadges: List<DoorBadgePayload>? = null
  @Volatile private var lastDoorBadges: List<DoorBadgePayload>? = null

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glClearColor(0.07f, 0.06f, 0.05f, 1.0f)
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glCullFace(GLES30.GL_BACK)

    programId = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    uMvpLoc = GLES30.glGetUniformLocation(programId, "uMvpMatrix")
    uBaseColorLoc = GLES30.glGetUniformLocation(programId, "uBaseColor")
    uEmissiveLoc = GLES30.glGetUniformLocation(programId, "uEmissive")
    uHighlightLoc = GLES30.glGetUniformLocation(programId, "uHighlight")
    uHighlightColorLoc = GLES30.glGetUniformLocation(programId, "uHighlightColor")
    uHasTexLoc = GLES30.glGetUniformLocation(programId, "uHasTexture")
    uTexLoc = GLES30.glGetUniformLocation(programId, "uTexture")
    uCamPosLoc = GLES30.glGetUniformLocation(programId, "uCamPos")
    uAmbientBoostLoc = GLES30.glGetUniformLocation(programId, "uAmbientBoost")
    uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
    uIsConduitLoc = GLES30.glGetUniformLocation(programId, "uIsConduit")
    uIsSkyGlassLoc = GLES30.glGetUniformLocation(programId, "uIsSkyGlass")
    uIsSocialAccentLoc = GLES30.glGetUniformLocation(programId, "uIsSocialAccent")
    uSanctuaryMuteLoc = GLES30.glGetUniformLocation(programId, "uSanctuaryMute")
    uSkyTopLoc = GLES30.glGetUniformLocation(programId, "uSkyTop")
    uSkyHorizonLoc = GLES30.glGetUniformLocation(programId, "uSkyHorizon")
    uWeatherModeLoc = GLES30.glGetUniformLocation(programId, "uWeatherMode")
    uBounceTintLoc = GLES30.glGetUniformLocation(programId, "uBounceTint")

    staticBatches = emptyList()
    dynamicSocketBatches = emptyList()
    textureAtlas.initStaticTextures()
    lastAiCrystalSlots?.let { pendingAiCrystals = it }
    lastDoorBadges?.let { pendingDoorBadges = it }
    staticBatches = ProceduralMeshBuilder.buildStaticWorldBatches(currentWorld)
    dynamicSocketBatches = if (dynamicSockets.isNotEmpty()) {
      ProceduralMeshBuilder.buildDynamicSocketBatches(dynamicSockets)
    } else {
      emptyList()
    }
    startNs = System.nanoTime()
    lastFrameNs = startNs
    lastLookInputNs = startNs
    emitPoseIfNeeded(force = true, nowNs = startNs)
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    viewportWidth = width.coerceAtLeast(1)
    viewportHeight = height.coerceAtLeast(1)
    GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
    val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
    Matrix.perspectiveM(projMatrix, 0, 62f, aspect, 0.08f, 48f)
  }

  override fun onDrawFrame(gl: GL10?) {
    val nowNs = System.nanoTime()
    val dt = if (lastFrameNs == 0L) 0.016f else ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
    lastFrameNs = nowNs
    val elapsedSec = (((nowNs - startNs) / 1_000_000_000.0) % 628.3185).toFloat()

    while (true) {
      val task = glActions.poll() ?: break
      task()
    }

    // Stagger dynamic Canvas-to-GL uploads (1 batch per frame) to avoid frame-sync hitches
    when {
      pendingTelemetry != null -> {
        val t = pendingTelemetry!!
        pendingTelemetry = null
        currentHourOfDay = t.hourOfDay
        textureAtlas.updateClockTexture(t.timeText, t.dateText)
        textureAtlas.updateReactorTexture(
          t.batteryPct,
          t.isCharging,
          t.thermalLabel,
          t.storageUsedPct,
          t.storageLabel,
        )
      }
      pendingHaloSlots != null -> {
        val slots = pendingHaloSlots!!
        pendingHaloSlots = null
        for (i in 0 until 4) {
          val slot = slots.getOrNull(i)
          textureAtlas.updateHaloSlotTexture(
            slotIndex = i,
            appName = slot?.appName,
            iconBitmap = slot?.iconBitmap,
            accentColor = slot?.accentColor ?: 0xFFE2A84B.toInt(),
          )
        }
      }
      pendingArrival != null -> {
        val arr = pendingArrival!!
        pendingArrival = null
        textureAtlas.updateArrivalTrayTexture(arr.appName, arr.iconBitmap)
      }
      pendingDynamicSockets != null -> {
        val (sockets, visuals) = pendingDynamicSockets!!
        pendingDynamicSockets = null
        ProceduralMeshBuilder.deleteBatches(dynamicSocketBatches)
        dynamicSockets = sockets
        mergedStations = currentWorld.stations + sockets
        dynamicSocketBatches = ProceduralMeshBuilder.buildDynamicSocketBatches(sockets)
        textureAtlas.updateDynamicSocketTextures(visuals)
      }
      pendingAiCrystals != null -> {
        val crystals = pendingAiCrystals!!
        pendingAiCrystals = null
        textureAtlas.updateAiCrystalTextures(crystals)
      }
      pendingDoorBadges != null -> {
        val badges = pendingDoorBadges!!
        pendingDoorBadges = null
        textureAtlas.updateDoorBadgeTextures(badges)
      }
      pendingWallWidgets != null -> {
        val w = pendingWallWidgets!!
        pendingWallWidgets = null
        textureAtlas.updateWallWidgetTexture(TextureKind.BRIDGE_WIDGET, w.bridgeWidget, w.bridgeSnapshot)
        textureAtlas.updateWallWidgetTexture(TextureKind.SANCTUARY_WIDGET, w.sanctuaryWidget, w.sanctuarySnapshot)
        w.bridgeSnapshot?.recycle()
        w.sanctuarySnapshot?.recycle()
      }
      pendingWallPosters != null -> {
        val posters = pendingWallPosters!!
        pendingWallPosters = null
        for (item in posters) {
          textureAtlas.updateWallPosterTexture(item.textureKind, item.config, item.photoBitmap)
          item.photoBitmap?.recycle()
        }
      }
    }

    updateMovement(dt, nowNs)
    updateMatrices()
    updateCenterGaze()
    emitPoseIfNeeded(force = false, nowNs = nowNs)

    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUseProgram(programId)

    GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, viewProjMatrix, 0)
    GLES30.glUniform3f(uCamPosLoc, camX, camY, camZ)
    val effectiveAmbient = (ambientBoost * skyMoodPreset.ambientMultiplier).coerceIn(0.55f, 1.38f)
    GLES30.glUniform1f(uAmbientBoostLoc, effectiveAmbient)
    GLES30.glUniform1f(uTimeLoc, elapsedSec)
    GLES30.glUniform1i(uTexLoc, 0)
    GLES30.glUniform1f(uSanctuaryMuteLoc, if (currentZone?.isSanctuary == true) 1.0f else 0.0f)

    val effectiveHour = skyMoodPreset.forcedHour ?: currentHourOfDay
    val weatherMode = computeWeatherMode(effectiveHour, skyMoodPreset)
    val (skyTop, skyHoriz) = computeSkyColors(effectiveHour, weatherMode)
    val bounceTint = computeBounceTint(effectiveHour, weatherMode)
    GLES30.glUniform3f(uSkyTopLoc, skyTop[0], skyTop[1], skyTop[2])
    GLES30.glUniform3f(uSkyHorizonLoc, skyHoriz[0], skyHoriz[1], skyHoriz[2])
    GLES30.glUniform1i(uWeatherModeLoc, weatherMode)
    GLES30.glUniform3f(uBounceTintLoc, bounceTint[0], bounceTint[1], bounceTint[2])

    val gazePulse = 0.72f + 0.28f * sin(elapsedSec * 5.0f)
    val aiPulse = 0.35f + 0.30f * sin(elapsedSec * 2.8f)
    val alertPulse = 0.44f + 0.34f * sin(elapsedSec * 4.2f)

    drawBatchList(staticBatches, gazePulse, aiPulse, alertPulse)
    drawBatchList(dynamicSocketBatches, gazePulse, aiPulse, alertPulse)
    GLES30.glBindVertexArray(0)
  }

  private fun drawBatchList(
    list: List<MeshBatch>,
    gazePulse: Float,
    aiPulse: Float,
    alertPulse: Float,
  ) {
    val alerts = activeAlertStationIds
    for (batch in list) {
      val r = Color.red(batch.color) / 255f
      val g = Color.green(batch.color) / 255f
      val b = Color.blue(batch.color) / 255f
      GLES30.glUniform4f(uBaseColorLoc, r, g, b, 1f)
      GLES30.glUniform1f(uEmissiveLoc, batch.baseEmissive)
      GLES30.glUniform1i(uIsConduitLoc, if (batch.isConduit) 1 else 0)
      GLES30.glUniform1i(uIsSkyGlassLoc, if (batch.isSkyGlass) 1 else 0)
      GLES30.glUniform1i(uIsSocialAccentLoc, if (batch.isSocialAccent) 1 else 0)

      val isTargeted = batch.propId != null && batch.propId == currentTargetPropId
      val isAlerted = batch.propId != null && alerts.contains(batch.propId)
      val isActiveAi = batch.isAiCrystal && batch.propId != null && batch.propId == activeAiPropId
      val highlight = when {
        isTargeted -> gazePulse
        isAlerted -> alertPulse
        isActiveAi -> aiPulse
        else -> 0f
      }
      if (isAlerted && !isTargeted) {
        GLES30.glUniform3f(uHighlightColorLoc, 0.91f, 0.66f, 0.29f)
      } else {
        GLES30.glUniform3f(uHighlightColorLoc, 0.22f, 0.78f, 0.85f)
      }
      GLES30.glUniform1f(uHighlightLoc, highlight)

      val texId = when {
        batch.isDynamicSocket -> textureAtlas.getSocketTextureId(batch.propId)
        batch.isAiCrystal && batch.textureKind == TextureKind.AI_CRYSTAL_CORE ->
          textureAtlas.getAiCrystalTextureId(batch.propId).let { id ->
            if (id != 0) id else textureAtlas.getTextureId(TextureKind.AI_CRYSTAL_CORE)
          }
        batch.textureKind != TextureKind.SOLID -> textureAtlas.getTextureId(batch.textureKind)
        else -> 0
      }
      if (texId != 0) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glUniform1i(uHasTexLoc, 1)
      } else {
        GLES30.glUniform1i(uHasTexLoc, 0)
      }

      GLES30.glBindVertexArray(batch.vaoId)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, batch.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    }
  }

  private fun updateMovement(dt: Float, nowNs: Long) {
    val manualMove = abs(moveForwardInput) > 0.03f || abs(moveStrafeInput) > 0.03f
    if (manualMove) {
      waypointQueue.clear()
      pendingArrivalPose = null
      focusGlideTarget = null
      autoAlignActive = false
      val yawRad = Math.toRadians(yawDeg.toDouble())
      val fwdX = sin(yawRad).toFloat()
      val fwdZ = -cos(yawRad).toFloat()
      val rightX = cos(yawRad).toFloat()
      val rightZ = sin(yawRad).toFloat()

      val speed = 3.8f
      val dx = (fwdX * moveForwardInput + rightX * moveStrafeInput) * speed * dt
      val dz = (fwdZ * moveForwardInput + rightZ * moveStrafeInput) * speed * dt
      val (nx, nz) = NavigationAndPhysics.moveWithViewingBuffers(
        currentX = camX,
        currentZ = camZ,
        deltaX = dx,
        deltaZ = dz,
        floorZones = currentWorld.floorZones,
        stationBuffers = currentWorld.stationBuffers,
      )
      camX = nx
      camZ = nz
    } else {
      val focusTarget = focusGlideTarget
      val nextWp = waypointQueue.firstOrNull()
      if (focusTarget != null) {
        val alpha = 1f - exp(-11.5f * dt)
        val dx = focusTarget.x - camX
        val dz = focusTarget.z - camZ
        val dyaw = NavigationAndPhysics.shortestAngleDeltaDeg(yawDeg, focusTarget.yawDeg)
        val dpitch = focusTarget.pitchDeg - pitchDeg
        camX += dx * alpha
        camZ += dz * alpha
        yawDeg = (yawDeg + dyaw * alpha) % 360f
        pitchDeg = (pitchDeg + dpitch * alpha).coerceIn(-64f, 64f)
        lastLookInputNs = nowNs
        if (sqrt(dx * dx + dz * dz) < 0.03f && abs(dyaw) < 0.8f && abs(dpitch) < 0.8f) {
          camX = focusTarget.x
          camZ = focusTarget.z
          yawDeg = focusTarget.yawDeg
          pitchDeg = focusTarget.pitchDeg
          focusGlideTarget = null
        }
      } else if (nextWp != null) {
        val dx = nextWp.first - camX
        val dz = nextWp.second - camZ
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 0.18f) {
          waypointQueue.removeFirst()
        } else {
          val walkSpeed = 8.8f
          val step = (walkSpeed * dt).coerceAtMost(dist)
          val moveX = (dx / dist) * step
          val moveZ = (dz / dist) * step
          val (nx, nz) = NavigationAndPhysics.moveWithViewingBuffers(
            currentX = camX,
            currentZ = camZ,
            deltaX = moveX,
            deltaZ = moveZ,
            floorZones = currentWorld.floorZones,
            stationBuffers = currentWorld.stationBuffers,
          )
          val moved = hypot(nx - camX, nz - camZ)
          if (moved < step * 0.15f &&
            NavigationAndPhysics.isInsideWalkableFloor(camX + moveX, camZ + moveZ, currentWorld.floorZones)
          ) {
            camX += moveX
            camZ += moveZ
          } else {
            camX = nx
            camZ = nz
          }
          if (autoAlignActive && dist > 0.35f) {
            val travelYaw = NavigationAndPhysics.bearingYawDeg(camX, camZ, nextWp.first, nextWp.second)
            val dyaw = NavigationAndPhysics.shortestAngleDeltaDeg(yawDeg, travelYaw)
            val turnAlpha = 1f - exp(-7.5f * dt)
            yawDeg = (yawDeg + dyaw * turnAlpha) % 360f
            pitchDeg = (pitchDeg + (restingPitchDeg - pitchDeg) * (1f - exp(-4f * dt))).coerceIn(-64f, 64f)
          }
        }
      } else if (autoAlignActive) {
        val targetPose = pendingArrivalPose
        if (targetPose != null) {
          val (targetYaw, targetPitch) = targetPose
          val dyaw = NavigationAndPhysics.shortestAngleDeltaDeg(yawDeg, targetYaw)
          val dpitch = targetPitch - pitchDeg
          val settleAlpha = 1f - exp(-10f * dt)
          yawDeg = (yawDeg + dyaw * settleAlpha) % 360f
          pitchDeg = (pitchDeg + dpitch * settleAlpha).coerceIn(-64f, 64f)
          if (abs(dyaw) < 0.8f && abs(dpitch) < 0.8f) {
            yawDeg = targetYaw
            pitchDeg = targetPitch
            pendingArrivalPose = null
            autoAlignActive = false
            lastLookInputNs = nowNs
          }
        } else {
          autoAlignActive = false
        }
      } else if (autoLevelPitchEnabled && (nowNs - lastLookInputNs) > 650_000_000L) {
        pitchDeg = NavigationAndPhysics.glidePitchTowardEyeLevel(pitchDeg, restingPitchDeg, dt)
      }
    }

    currentFloorY = NavigationAndPhysics.resolveFloorElevation(
      x = camX,
      z = camZ,
      floorZones = currentWorld.floorZones,
      currentFloorY = currentFloorY,
    )
    camY = NavigationAndPhysics.smoothCameraElevation(camY, currentFloorY, dt, eyeHeight)
  }

  private fun emitPoseIfNeeded(force: Boolean, nowNs: Long) {
    val normYaw = ((yawDeg % 360f) + 360f) % 360f
    val posDelta = if (lastEmittedX.isNaN()) 999f else abs(camX - lastEmittedX) + abs(camZ - lastEmittedZ)
    val yawDelta = if (lastEmittedYaw.isNaN()) 999f else abs(NavigationAndPhysics.shortestAngleDeltaDeg(lastEmittedYaw, normYaw))
    val pitchDelta = if (lastEmittedPitch.isNaN()) 999f else abs(pitchDeg - lastEmittedPitch)
    val elapsedMs = (nowNs - lastPoseEmitNs) / 1_000_000L
    if (force || (elapsedMs >= 45L && (posDelta > 0.06f || yawDelta > 1.5f || pitchDelta > 1.5f))) {
      lastPoseEmitNs = nowNs
      lastEmittedX = camX
      lastEmittedZ = camZ
      lastEmittedYaw = normYaw
      lastEmittedPitch = pitchDeg
      onPoseChanged(camX, camZ, normYaw, pitchDeg)
    }
  }

  private fun updateMatrices() {
    val fwd = NavigationAndPhysics.forwardVector(yawDeg, pitchDeg)
    Matrix.setLookAtM(
      viewMatrix,
      0,
      camX,
      camY,
      camZ,
      camX + fwd.x,
      camY + fwd.y,
      camZ + fwd.z,
      0f,
      1f,
      0f,
    )
    Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
    Matrix.invertM(invViewProjMatrix, 0, viewProjMatrix, 0)
  }

  private fun updateCenterGaze() {
    val fwd = NavigationAndPhysics.forwardVector(yawDeg, pitchDeg)
    val ray = Ray(Vec3(camX, camY, camZ), fwd)
    val hit = NavigationAndPhysics.pickNearestStation(ray, mergedStations)
    val zone = NavigationAndPhysics.findZoneAt(camX, camZ, currentWorld.zones, camY, eyeHeight)
    currentZone = zone
    val newPropId = hit?.prop?.id
    currentTargetPropId = newPropId

    if (newPropId != lastReportedPropId || zone?.id != lastReportedZoneId) {
      lastReportedPropId = newPropId
      lastReportedZoneId = zone?.id
      onGazeTargetChanged(hit?.prop, zone)
    }
  }

  fun setMoveInput(strafe: Float, forward: Float) {
    moveStrafeInput = strafe.coerceIn(-1f, 1f)
    moveForwardInput = forward.coerceIn(-1f, 1f)
  }

  fun addLookDelta(deltaYawDeg: Float, deltaPitchDeg: Float) {
    glActions.add {
      autoAlignActive = false
      pendingArrivalPose = null
      focusGlideTarget = null
      lastLookInputNs = System.nanoTime()
      yawDeg = (yawDeg + deltaYawDeg) % 360f
      pitchDeg = (pitchDeg + deltaPitchDeg).coerceIn(-64f, 64f)
    }
  }

  fun resetToSpawn() {
    glActions.add {
      waypointQueue.clear()
      pendingArrivalPose = null
      focusGlideTarget = null
      autoAlignActive = false
      camX = currentWorld.spawnX
      currentFloorY = currentWorld.spawnY - AtelierWorldConfig.EYE_HEIGHT
      camY = currentFloorY + eyeHeight
      camZ = currentWorld.spawnZ
      yawDeg = currentWorld.spawnYawDeg
      pitchDeg = currentWorld.spawnPitchDeg
      lastLookInputNs = System.nanoTime()
      updateMatrices()
      updateCenterGaze()
      emitPoseIfNeeded(force = true, nowNs = System.nanoTime())
    }
  }

  fun handleTap(touchX: Float, touchY: Float) {
    glActions.add {
      val ray = NavigationAndPhysics.screenPointToRay(
        touchX = touchX,
        touchY = touchY,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        invViewProjMatrix = invViewProjMatrix,
      )
      val stationHit = NavigationAndPhysics.pickNearestStation(ray, mergedStations)
      if (stationHit != null) {
        currentTargetPropId = stationHit.prop.id
        onTapResult(stationHit.prop, null)
      }
    }
  }

  fun handleInspectTap(touchX: Float, touchY: Float) {
    glActions.add {
      val ray = NavigationAndPhysics.screenPointToRay(
        touchX = touchX,
        touchY = touchY,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        invViewProjMatrix = invViewProjMatrix,
      )
      val stationHit = NavigationAndPhysics.pickNearestStation(ray, mergedStations)
      if (stationHit != null) {
        focusStationInternal(stationHit.prop)
        onInspectResult(stationHit.prop)
      }
    }
  }

  fun focusStation(station: StationProp) {
    glActions.add {
      focusStationInternal(station)
    }
  }

  private fun focusStationInternal(station: StationProp) {
    val pose = NavigationAndPhysics.computeStationFocusPose(station, currentWorld, eyeHeight)
    val targetZone = currentWorld.zones.firstOrNull { it.id == station.zoneId }
    waypointQueue.clear()
    pendingArrivalPose = null
    autoAlignActive = false
    val sameFloor = targetZone == null || abs(targetZone.baseFloorY - currentFloorY) < 0.35f
    val dist = sqrt((pose.x - camX) * (pose.x - camX) + (pose.z - camZ) * (pose.z - camZ))
    if (sameFloor && dist < 8.5f) {
      focusGlideTarget = pose
    } else {
      focusGlideTarget = null
      camX = pose.x
      camZ = pose.z
      if (targetZone != null) {
        currentFloorY = targetZone.baseFloorY
        camY = targetZone.baseFloorY + eyeHeight
      }
      yawDeg = pose.yawDeg
      pitchDeg = pose.pitchDeg
    }
    currentTargetPropId = station.id
    lastLookInputNs = System.nanoTime()
    updateMatrices()
    updateCenterGaze()
    emitPoseIfNeeded(force = true, nowNs = System.nanoTime())
  }

  fun teleportToPose(x: Float, z: Float, targetYawDeg: Float, targetPitchDeg: Float, zone: ZoneConfig?) {
    glActions.add {
      waypointQueue.clear()
      pendingArrivalPose = null
      focusGlideTarget = null
      autoAlignActive = false
      camX = x
      camZ = z
      val floorY = NavigationAndPhysics.resolveFloorElevation(
        x = x,
        z = z,
        floorZones = currentWorld.floorZones,
        currentFloorY = zone?.baseFloorY ?: currentFloorY,
      )
      currentFloorY = floorY
      camY = floorY + eyeHeight
      yawDeg = targetYawDeg
      pitchDeg = targetPitchDeg.coerceIn(-64f, 64f)
      lastLookInputNs = System.nanoTime()
      updateMatrices()
      updateCenterGaze()
      emitPoseIfNeeded(force = true, nowNs = System.nanoTime())
    }
  }

  fun walkToZone(zone: ZoneConfig, instant: Boolean = false) {
    glActions.add {
      focusGlideTarget = null
      if (instant) {
        waypointQueue.clear()
        pendingArrivalPose = null
        autoAlignActive = false
        camX = zone.waypointX
        camZ = zone.waypointZ
        currentFloorY = zone.baseFloorY
        camY = zone.baseFloorY + eyeHeight
        yawDeg = zone.arrivalYawDeg
        pitchDeg = zone.arrivalPitchDeg
        lastLookInputNs = System.nanoTime()
        updateMatrices()
        updateCenterGaze()
        emitPoseIfNeeded(force = true, nowNs = System.nanoTime())
      } else {
        val path = NavigationAndPhysics.computeZoneWaypointPath(camX, camZ, camY, zone, currentWorld)
        waypointQueue.clear()
        waypointQueue.addAll(path)
        pendingArrivalPose = zone.arrivalYawDeg to zone.arrivalPitchDeg
        autoAlignActive = true
      }
    }
  }

  fun updateWorldGeometry(updatedWorld: AtelierWorld) {
    glActions.add {
      currentWorld = updatedWorld
      mergedStations = updatedWorld.stations + dynamicSockets
      ProceduralMeshBuilder.deleteBatches(staticBatches)
      staticBatches = ProceduralMeshBuilder.buildStaticWorldBatches(updatedWorld)
      updateCenterGaze()
    }
  }

  fun updateTelemetry(snapshot: TelemetrySnapshot) {
    pendingTelemetry = snapshot
  }

  fun updateHaloSlots(slots: List<HaloVisualSlot>) {
    pendingHaloSlots = slots
  }

  fun updateArrivalTray(payload: ArrivalVisualPayload) {
    pendingArrival = payload
  }

  fun updateDynamicSockets(sockets: List<StationProp>, visuals: List<SocketVisualSlot>) {
    pendingDynamicSockets = sockets to visuals
  }

  fun updateAiCrystals(slots: List<AiCrystalVisualSlot>) {
    lastAiCrystalSlots = slots
    pendingAiCrystals = slots
  }

  fun updateDoorBadges(badges: List<DoorBadgePayload>) {
    lastDoorBadges = badges
    pendingDoorBadges = badges
  }

  fun updateWallWidgets(payload: WallWidgetRenderPayload) {
    pendingWallWidgets = payload
  }

  fun updateWallPosters(items: List<WallPosterRenderItem>) {
    pendingWallPosters = items
  }

  fun setAmbientBoost(boost: Float) {
    ambientBoost = boost.coerceIn(0.6f, 1.3f)
  }

  fun setSkyMoodPreset(preset: SkyMoodPreset) {
    skyMoodPreset = preset
  }

  fun setActiveAiPropId(propId: String?) {
    activeAiPropId = propId
  }

  fun setActiveAlertStationIds(ids: Set<String>) {
    activeAlertStationIds = ids
  }

  fun setEyeHeight(height: Float) {
    eyeHeight = height.coerceIn(AppRouterAndStorage.MIN_EYE_HEIGHT, AppRouterAndStorage.MAX_EYE_HEIGHT)
  }

  fun setAutoLevelPitchEnabled(enabled: Boolean) {
    autoLevelPitchEnabled = enabled
  }

  private fun computeWeatherMode(hour: Float, preset: SkyMoodPreset): Int {
    if (preset != SkyMoodPreset.AUTO) return preset.weatherFx.shaderId
    return when {
      hour < 5.5f || hour >= 20.5f -> WeatherFxMode.STARLIGHT.shaderId
      hour < 8.2f || hour >= 17.0f -> WeatherFxMode.MIST.shaderId
      else -> WeatherFxMode.CLEAR.shaderId
    }
  }

  private fun computeSkyColors(hour: Float, weatherMode: Int): Pair<FloatArray, FloatArray> {
    if (weatherMode == WeatherFxMode.RAIN.shaderId) {
      return floatArrayOf(0.14f, 0.21f, 0.29f) to floatArrayOf(0.32f, 0.42f, 0.52f)
    }
    return when {
      hour < 5.5f || hour >= 20.5f -> {
        floatArrayOf(0.05f, 0.08f, 0.16f) to floatArrayOf(0.14f, 0.17f, 0.27f)
      }
      hour < 8.5f -> {
        floatArrayOf(0.24f, 0.36f, 0.56f) to floatArrayOf(0.90f, 0.58f, 0.36f)
      }
      hour < 17.0f -> {
        floatArrayOf(0.22f, 0.52f, 0.80f) to floatArrayOf(0.66f, 0.84f, 0.92f)
      }
      else -> {
        floatArrayOf(0.20f, 0.22f, 0.42f) to floatArrayOf(0.88f, 0.46f, 0.28f)
      }
    }
  }

  private fun computeBounceTint(hour: Float, weatherMode: Int): FloatArray {
    return when {
      weatherMode == WeatherFxMode.RAIN.shaderId -> floatArrayOf(0.42f, 0.54f, 0.66f)
      weatherMode == WeatherFxMode.STARLIGHT.shaderId || hour < 5.5f || hour >= 20.5f ->
        floatArrayOf(0.26f, 0.34f, 0.54f)
      weatherMode == WeatherFxMode.MIST.shaderId || hour < 8.5f || hour >= 17.0f ->
        floatArrayOf(0.90f, 0.62f, 0.38f)
      else -> floatArrayOf(0.68f, 0.78f, 0.86f)
    }
  }

  private fun buildProgram(vsSource: String, fsSource: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSource)
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSource)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    GLES30.glDeleteShader(vs)
    GLES30.glDeleteShader(fs)
    return prog
  }

  private fun compileShader(type: Int, source: String): Int {
    val shader = GLES30.glCreateShader(type)
    GLES30.glShaderSource(shader, source)
    GLES30.glCompileShader(shader)
    return shader
  }

  companion object {
    private const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aTexCoord;

uniform mat4 uMvpMatrix;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vTexCoord;

void main() {
  vWorldPos = aPosition;
  vNormal = aNormal;
  vTexCoord = aTexCoord;
  gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
}
"""

    private const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vTexCoord;

uniform vec4 uBaseColor;
uniform float uEmissive;
uniform float uHighlight;
uniform vec3 uHighlightColor;
uniform int uHasTexture;
uniform sampler2D uTexture;
uniform vec3 uCamPos;
uniform float uAmbientBoost;
uniform float uTime;
uniform int uIsConduit;
uniform int uIsSkyGlass;
uniform int uIsSocialAccent;
uniform float uSanctuaryMute;
uniform vec3 uSkyTop;
uniform vec3 uSkyHorizon;
uniform int uWeatherMode;
uniform vec3 uBounceTint;

out vec4 fragColor;

float hash21(vec2 p) {
  p = fract(p * vec2(123.34, 456.21));
  p += dot(p, p + 45.32);
  return fract(p.x * p.y);
}

void main() {
  vec3 N = normalize(vNormal);
  vec3 V = normalize(uCamPos - vWorldPos);

  vec3 texColor = (uHasTexture == 1) ? texture(uTexture, vTexCoord).rgb : vec3(1.0);
  vec3 albedo = uBaseColor.rgb * texColor;

  if (uIsSkyGlass == 1) {
    float uvY = clamp(1.0 - vTexCoord.y, 0.0, 1.0);
    bool isVerticalPane = abs(N.y) < 0.5;
    float horizonLine = isVerticalPane ? (0.32 + 0.015 * sin(vTexCoord.x * 20.0 + uTime * 1.4) + 0.008 * sin(vTexCoord.x * 36.0 - uTime * 2.0)) : -0.1;

    vec3 envColor;
    if (isVerticalPane && uvY < horizonLine) {
      float depthT = clamp(uvY / max(horizonLine, 0.01), 0.0, 1.0);
      vec3 deepSea = mix(vec3(0.05, 0.14, 0.22), uSkyHorizon * 0.42, 0.45);
      vec3 swellSea = mix(vec3(0.10, 0.34, 0.44), uSkyHorizon * 0.72, 0.55);
      float ripple = 0.5 + 0.5 * sin(vTexCoord.x * 34.0 + uvY * 46.0 - uTime * 2.8);
      float glint = smoothstep(0.92, 1.0, ripple) * smoothstep(0.14, horizonLine, uvY) * 0.42;
      envColor = mix(deepSea, swellSea, depthT) + uSkyHorizon * glint;
    } else {
      float skyT = isVerticalPane ? clamp((uvY - 0.30) / 0.70, 0.0, 1.0) : uvY;
      envColor = mix(uSkyHorizon, uSkyTop, skyT);
      float cloud = 0.5 + 0.5 * sin(vTexCoord.x * 7.5 + uTime * 0.14) * cos(skyT * 8.5 + uTime * 0.08);
      if (uWeatherMode == 1) {
        envColor = mix(envColor, uSkyHorizon * 1.06, cloud * 0.36);
      } else if (uWeatherMode == 2) {
        envColor = mix(envColor, vec3(0.38, 0.44, 0.52), cloud * 0.44);
      } else if (uWeatherMode == 3) {
        vec2 starCell = floor(vec2(vTexCoord.x * 28.0, vTexCoord.y * 18.0));
        float starSeed = hash21(starCell);
        if (starSeed > 0.945 && skyT > 0.18) {
          float twinkle = 0.55 + 0.45 * sin(uTime * 3.1 + starSeed * 40.0);
          envColor += vec3(0.85, 0.90, 1.0) * twinkle * 0.72;
        }
      } else {
        envColor = mix(envColor, vec3(0.95, 0.94, 0.92), smoothstep(0.72, 0.98, cloud) * 0.22);
      }
    }

    if (uWeatherMode == 2) {
      float dropA = fract(vTexCoord.x * 26.0 + vTexCoord.y * 10.0 - uTime * 3.6);
      float dropB = fract(vTexCoord.x * 18.0 + vTexCoord.y * 7.0 - uTime * 2.8 + 0.43);
      float streak = smoothstep(0.92, 0.99, dropA) * 0.34 + smoothstep(0.94, 0.99, dropB) * 0.24;
      envColor += vec3(0.65, 0.78, 0.90) * streak;
    }

    albedo = envColor * texColor;
  }

  // Warm Nautilus hemisphere lighting with subtle exterior weather/time bounce
  float hemi = N.y * 0.5 + 0.5;
  vec3 ambient = (mix(vec3(0.22, 0.20, 0.20), vec3(0.54, 0.52, 0.50), hemi) * 0.80 + uBounceTint * 0.24) * uAmbientBoost;

  vec3 keyDir = normalize(vec3(0.38, 0.85, 0.35));
  float keyDiff = max(dot(N, keyDir), 0.0) * 0.46;

  vec3 fillDir = normalize(vec3(-0.62, 0.30, -0.58));
  float fillDiff = max(dot(N, fillDir), 0.0) * 0.24;

  vec3 lit = albedo * (ambient + vec3(keyDiff + fillDiff));

  float emissiveScale = uEmissive;
  if (uIsSocialAccent == 1 && uSanctuaryMute > 0.5) {
    emissiveScale *= 0.15;
    lit *= 0.72;
  }

  if (uIsConduit == 1) {
    float wave = 0.65 + 0.35 * sin(uTime * 3.4 - (vWorldPos.x + vWorldPos.z) * 1.4);
    emissiveScale *= wave;
  }

  lit += albedo * emissiveScale;

  if (uHighlight > 0.01) {
    float rim = pow(1.0 - max(dot(N, V), 0.0), 2.1);
    lit += uHighlightColor * (0.14 + 0.52 * rim) * uHighlight;
  }

  float dist = length(uCamPos - vWorldPos);
  float fog = clamp((dist - 12.0) / 22.0, 0.0, 0.28);
  vec3 fogColor = vec3(0.08, 0.07, 0.06);
  fragColor = vec4(mix(lit, fogColor, fog), 1.0);
}
"""
  }
}
