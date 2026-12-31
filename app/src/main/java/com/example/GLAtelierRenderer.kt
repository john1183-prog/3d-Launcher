package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Trace
import android.util.Log
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

internal const val MAX_MESH_UPLOAD_BATCHES_PER_FRAME = 4
internal const val MESH_UPLOAD_BUDGET_NS = 2_000_000L

internal fun shouldUploadMeshBatch(uploadedBatchCount: Int, elapsedNs: Long): Boolean {
  if (uploadedBatchCount < 0 || uploadedBatchCount >= MAX_MESH_UPLOAD_BATCHES_PER_FRAME) {
    return false
  }
  // Always make progress with one batch, but share that first-batch allowance
  // across static and dynamic geometry rather than granting it to each queue.
  return uploadedBatchCount == 0 || elapsedNs < MESH_UPLOAD_BUDGET_NS
}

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

private object SkyPalette {
  val RAIN = floatArrayOf(0.14f, 0.21f, 0.29f) to floatArrayOf(0.32f, 0.42f, 0.52f)
  val NIGHT = floatArrayOf(0.05f, 0.08f, 0.16f) to floatArrayOf(0.14f, 0.17f, 0.27f)
  val SUNRISE = floatArrayOf(0.24f, 0.36f, 0.56f) to floatArrayOf(0.90f, 0.58f, 0.36f)
  val DAY = floatArrayOf(0.22f, 0.52f, 0.80f) to floatArrayOf(0.66f, 0.84f, 0.92f)
  val SUNSET = floatArrayOf(0.20f, 0.22f, 0.42f) to floatArrayOf(0.88f, 0.46f, 0.28f)

  val RAIN_BOUNCE = floatArrayOf(0.42f, 0.54f, 0.66f)
  val NIGHT_BOUNCE = floatArrayOf(0.26f, 0.34f, 0.54f)
  val WARM_BOUNCE = floatArrayOf(0.90f, 0.62f, 0.38f)
  val DAY_BOUNCE = floatArrayOf(0.68f, 0.78f, 0.86f)
}

class GLAtelierRenderer(
  initialWorld: AtelierWorld,
  onGazeTargetChanged: (StationProp?, ZoneConfig?) -> Unit,
  onTapResult: (StationProp?, ZoneConfig?) -> Unit,
  onInspectResult: (StationProp) -> Unit = {},
  onPoseChanged: (x: Float, z: Float, yawDeg: Float, pitchDeg: Float) -> Unit = { _, _, _, _ -> },
  onAutoStairChanged: (Boolean, String?) -> Unit = { _, _ -> },
) : GLSurfaceView.Renderer {

  @Volatile private var currentWorld: AtelierWorld = initialWorld
  @Volatile private var requestedWorld: AtelierWorld = initialWorld

  // Activity callbacks can capture the Activity itself. Make them clearable on permanent release.
  private var onGazeTargetChangedCallback = onGazeTargetChanged
  private var onTapResultCallback = onTapResult
  private var onInspectResultCallback = onInspectResult
  private var onPoseChangedCallback = onPoseChanged
  private var onAutoStairChangedCallback = onAutoStairChanged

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
  private var uIsShadowQuadLoc = 0
  private var uIsAcousticAccentLoc = 0
  private var uAudioLevelLoc = 0
  private var uIsAudioReactiveZoneLoc = 0
  private var uQualityLevelLoc = 0

  private var staticBatches: List<MeshBatch> = emptyList()
  private var dynamicSocketBatches: List<MeshBatch> = emptyList()
  private var dynamicSockets: List<StationProp> = emptyList()
  private var mergedStations: List<StationProp> = initialWorld.stations
  private val textureAtlas = DynamicTextureAtlas()

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val viewProjMatrix = FloatArray(16)
  private val invViewProjMatrix = FloatArray(16)
  // Reused exclusively on the GL thread by matrix and center-gaze updates.
  private val forwardScratch = FloatArray(3)
  private val movementScratch = FloatArray(2)

  private var viewportWidth = 1
  private var viewportHeight = 1

  // Updated from the UI/policy layer; read only on the GL thread during a frame.
  @Volatile private var qualityPreset: QualityPreset = QualityPreset.BALANCED
  @Volatile private var maxTextureSize = 0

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
  @Volatile private var isAutoStairActive = false
  private var autoStairArmNs = 0L
  private var stairTriggerCooldownUntilNs = 0L
  private var lastReportedAutoStair = false
  private var lastFrameNs = 0L
  private var startNs = 0L
  @Volatile private var lastWakeEventNs = System.nanoTime()

  @Volatile private var moveForwardInput = 0f
  @Volatile private var moveStrafeInput = 0f
  @Volatile private var ambientBoost = 1.0f
  @Volatile private var skyMoodPreset = SkyMoodPreset.AUTO
  @Volatile private var activeAiPropId: String? = null
  @Volatile private var activeAlertStationIds: Set<String> = emptySet()
  @Volatile private var eyeHeight: Float = AtelierWorldConfig.EYE_HEIGHT
  @Volatile private var autoLevelPitchEnabled: Boolean = true
  @Volatile private var isAudioPlaying: Boolean = false
  private var smoothedAudioLevel: Float = 0f
  private var lastVuUploadNs: Long = 0L
  private var vuUploadedActive: Boolean = false
  private var lastLookInputNs: Long = 0L
  private val restingPitchDeg: Float = -4.0f

  private val glActions = ArrayBlockingQueue<() -> Unit>(MAX_PENDING_GL_ACTIONS)
  // Touch input can arrive faster than the GL thread consumes frames. Keep one
  // queued drain task and accumulate deltas instead of allocating one closure
  // per pointer event.
  private val lookDeltaCoalescer = LookDeltaCoalescer(
    enqueue = ::enqueueGlAction,
    consume = ::applyLookDelta,
  )

  private data class PreparedWorldGeometry(
    val generation: Long,
    val world: AtelierWorld,
    val batches: List<PreparedMeshBatch>,
  )

  private data class PreparedDynamicSocketGeometry(
    val generation: Long,
    val sockets: List<StationProp>,
    val visuals: List<SocketVisualSlot>,
    val batches: List<PreparedMeshBatch>,
  )

  private class PendingDynamicSocketUpload(
    val prepared: PreparedDynamicSocketGeometry,
    val uploaded: ArrayList<MeshBatch> = ArrayList(prepared.batches.size),
    var nextBatchIndex: Int = 0,
    var textureUpdate: DynamicTextureAtlas.DynamicSocketTextureUpdate? = null,
  )

  private class PendingWorldUpload(
    val prepared: PreparedWorldGeometry,
    val uploaded: ArrayList<MeshBatch> = ArrayList(prepared.batches.size),
    var nextBatchIndex: Int = 0,
  )

  // CPU mesh generation and direct-buffer packing run on one bounded worker.
  // Only the latest completed generation is retained for the GL thread.
  private val worldBuildExecutor = ThreadPoolExecutor(
    1,
    1,
    0L,
    TimeUnit.MILLISECONDS,
    ArrayBlockingQueue(1),
    { task -> Thread(task, "Atrium-Mesh-Prep").apply { isDaemon = true } },
    ThreadPoolExecutor.DiscardOldestPolicy(),
  )
  private val worldBuildGeneration = AtomicLong(0L)
  private val worldBuildLock = Any()
  private val pendingWorldGeometry = AtomicReference<PreparedWorldGeometry?>(null)
  private var pendingWorldUpload: PendingWorldUpload? = null // GL-thread owned

  // Dynamic socket geometry uses its own bounded latest-wins worker. Texture
  // generation/upload remains on the GL thread and is committed with the mesh.
  private val dynamicSocketBuildExecutor = ThreadPoolExecutor(
    1,
    1,
    0L,
    TimeUnit.MILLISECONDS,
    ArrayBlockingQueue(1),
    { task -> Thread(task, "Atrium-Socket-Mesh-Prep").apply { isDaemon = true } },
    ThreadPoolExecutor.DiscardOldestPolicy(),
  )
  private val dynamicSocketBuildGeneration = AtomicLong(0L)
  private val dynamicSocketBuildLock = Any()
  private val pendingDynamicSocketGeometry = AtomicReference<PreparedDynamicSocketGeometry?>(null)
  @Volatile private var requestedDynamicSockets: Pair<List<StationProp>, List<SocketVisualSlot>> =
    emptyList<StationProp>() to emptyList()
  private var pendingDynamicSocketUpload: PendingDynamicSocketUpload? = null // GL-thread owned
  @Volatile private var renderWakeCallback: (() -> Unit)? = null
  @Volatile private var worldGeometryReadyCallback: (() -> Unit)? = null
  @Volatile private var worldGeometryFailureCallback: ((Throwable) -> Unit)? = null
  private val rendererReleased = AtomicBoolean(false)
  private val lifecycleLock = Any()
  private val droppedGlActionCount = AtomicLong(0L)

  private fun enqueueGlAction(action: () -> Unit): Boolean = synchronized(lifecycleLock) {
    if (rendererReleased.get()) return@synchronized false
    // A command may already have been dequeued when release() begins. Guard
    // execution as well as enqueue so teardown serializes with in-flight work
    // and queued commands become inert after the terminal state is published.
    val guardedAction = {
      synchronized(lifecycleLock) {
        if (!rendererReleased.get()) action()
      }
    }
    val accepted = glActions.offer(guardedAction)
    if (!accepted) {
      val dropped = droppedGlActionCount.incrementAndGet()
      if (dropped == 1L || dropped % 64L == 0L) {
        Log.w("AtriumRenderer", "GL action queue full; rejected $dropped interaction(s)")
      }
    }
    accepted
  }
  private val renderThreadStopped = AtomicBoolean(false)
  private val threadOwnedReferencesReleased = AtomicBoolean(false)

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
  @Volatile private var pendingAiCrystals: List<AiCrystalVisualSlot>? = null
  @Volatile private var lastAiCrystalSlots: List<AiCrystalVisualSlot>? = null
  @Volatile private var pendingWallWidgets: WallWidgetRenderPayload? = null
  @Volatile private var pendingWallPosters: List<WallPosterRenderItem>? = null
  @Volatile private var pendingDoorBadges: List<DoorBadgePayload>? = null
  @Volatile private var lastDoorBadges: List<DoorBadgePayload>? = null

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    val textureLimit = IntArray(1)
    GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, textureLimit, 0)
    maxTextureSize = textureLimit[0].coerceAtLeast(0)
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
    uIsShadowQuadLoc = GLES30.glGetUniformLocation(programId, "uIsShadowQuad")
    uIsAcousticAccentLoc = GLES30.glGetUniformLocation(programId, "uIsAcousticAccent")
    uAudioLevelLoc = GLES30.glGetUniformLocation(programId, "uAudioLevel")
    uIsAudioReactiveZoneLoc = GLES30.glGetUniformLocation(programId, "uIsAudioReactiveZone")
    uQualityLevelLoc = GLES30.glGetUniformLocation(programId, "uQualityLevel")

    // EGL context recreation invalidates every prior GL name. Rebuild GPU
    // resources in this context, but never regenerate static CPU geometry here.
    staticBatches = emptyList()
    dynamicSocketBatches = emptyList()
    pendingWorldUpload = null
    pendingDynamicSocketUpload = null
    pendingDynamicSocketGeometry.set(null)
    Trace.beginSection("Atrium#initStaticTextures")
    try {
      textureAtlas.initStaticTextures()
    } finally {
      Trace.endSection()
    }
    lastAiCrystalSlots?.let { pendingAiCrystals = it }
    lastDoorBadges?.let { pendingDoorBadges = it }
    scheduleDynamicSocketBuild(requestedDynamicSockets)
    scheduleStaticWorldBuild(requestedWorld)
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

  private inline fun traceTextureBatch(name: String, upload: () -> Unit) {
    Trace.beginSection(name)
    try {
      upload()
    } finally {
      Trace.endSection()
    }
  }

  override fun onDrawFrame(gl: GL10?) {
    val nowNs = System.nanoTime()
    val dt = if (lastFrameNs == 0L) 0.016f else ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
    lastFrameNs = nowNs
    val elapsedSec = (((nowNs - startNs) / 1_000_000_000.0) % 628.3185).toFloat()

    drainGlActions(glActions)

    // Static and dynamic mesh uploads share one frame budget. Separate budgets
    // here accidentally doubled the intended GL work when both queues were busy.
    val meshUploadBudgetStartNs = System.nanoTime()
    var meshBatchesUploadedThisFrame = 0

    // Adopt only the newest CPU-prepared scene. Any partially uploaded older
    // replacement is discarded on this GL thread, leaving the visible scene intact.
    val newlyPreparedWorld = pendingWorldGeometry.getAndSet(null)
    if (newlyPreparedWorld != null &&
      !rendererReleased.get() &&
      newlyPreparedWorld.generation == worldBuildGeneration.get()
    ) {
      pendingWorldUpload?.let { ProceduralMeshBuilder.deleteBatches(it.uploaded) }
      pendingWorldUpload = PendingWorldUpload(newlyPreparedWorld)
    }

    val uploadState = pendingWorldUpload
    if (uploadState != null) {
      val generation = uploadState.prepared.generation
      if (rendererReleased.get() || generation != worldBuildGeneration.get()) {
        ProceduralMeshBuilder.deleteBatches(uploadState.uploaded)
        pendingWorldUpload = null
      } else {
        Trace.beginSection("Atrium#uploadStaticMeshChunk")
        try {
          while (
            uploadState.nextBatchIndex < uploadState.prepared.batches.size &&
            shouldUploadMeshBatch(
              meshBatchesUploadedThisFrame,
              System.nanoTime() - meshUploadBudgetStartNs,
            )
          ) {
            val preparedBatch = uploadState.prepared.batches[uploadState.nextBatchIndex]
            uploadState.uploaded.add(ProceduralMeshBuilder.uploadPreparedBatch(preparedBatch))
            uploadState.nextBatchIndex++
            meshBatchesUploadedThisFrame++
          }
        } catch (failure: Throwable) {
          ProceduralMeshBuilder.deleteBatches(uploadState.uploaded)
          pendingWorldUpload = null
          Log.e("AtriumRenderer", "Static scene GPU upload failed", failure)
          if (!rendererReleased.get() && generation == worldBuildGeneration.get()) {
            worldGeometryFailureCallback?.invoke(failure)
          }
        } finally {
          Trace.endSection()
        }

        if (pendingWorldUpload === uploadState &&
          uploadState.nextBatchIndex >= uploadState.prepared.batches.size
        ) {
          val committed = synchronized(worldBuildLock) {
            if (generation == worldBuildGeneration.get() && !rendererReleased.get()) {
              val previous = staticBatches
              staticBatches = uploadState.uploaded
              currentWorld = uploadState.prepared.world
              mergedStations = uploadState.prepared.world.stations + dynamicSockets
              ProceduralMeshBuilder.deleteBatches(previous)
              updateCenterGaze()
              true
            } else {
              ProceduralMeshBuilder.deleteBatches(uploadState.uploaded)
              false
            }
          }
          pendingWorldUpload = null
          if (committed && uploadState.prepared.world.stations.isNotEmpty()) {
            worldGeometryReadyCallback?.invoke()
          }
        }
      }
    }

    // Dynamic socket CPU geometry is prepared by its worker. GLES allocation,
    // upload and texture replacement stay on this GL thread. Keep the previous
    // mesh and texture set visible until the complete replacement is ready.
    val newlyPreparedSockets = pendingDynamicSocketGeometry.getAndSet(null)
    if (newlyPreparedSockets != null &&
      !rendererReleased.get() &&
      newlyPreparedSockets.generation == dynamicSocketBuildGeneration.get()
    ) {
      pendingDynamicSocketUpload?.let { previous ->
        previous.textureUpdate?.let(textureAtlas::abortDynamicSocketTextureUpdate)
        ProceduralMeshBuilder.deleteBatches(previous.uploaded)
      }
      pendingDynamicSocketUpload = PendingDynamicSocketUpload(newlyPreparedSockets)
    }

    val socketUpload = pendingDynamicSocketUpload
    if (socketUpload != null) {
      val generation = socketUpload.prepared.generation
      if (rendererReleased.get() || generation != dynamicSocketBuildGeneration.get()) {
        socketUpload.textureUpdate?.let(textureAtlas::abortDynamicSocketTextureUpdate)
        ProceduralMeshBuilder.deleteBatches(socketUpload.uploaded)
        pendingDynamicSocketUpload = null
      } else {
        Trace.beginSection("Atrium#uploadDynamicSocketMeshChunk")
        try {
          while (
            socketUpload.nextBatchIndex < socketUpload.prepared.batches.size &&
            shouldUploadMeshBatch(
              meshBatchesUploadedThisFrame,
              System.nanoTime() - meshUploadBudgetStartNs,
            )
          ) {
            socketUpload.uploaded.add(
              ProceduralMeshBuilder.uploadPreparedBatch(
                socketUpload.prepared.batches[socketUpload.nextBatchIndex]
              )
            )
            socketUpload.nextBatchIndex++
            meshBatchesUploadedThisFrame++
          }
        } catch (failure: Throwable) {
          ProceduralMeshBuilder.deleteBatches(socketUpload.uploaded)
          pendingDynamicSocketUpload = null
          Log.e("AtriumRenderer", "Dynamic socket GPU mesh upload failed", failure)
        } finally {
          Trace.endSection()
        }

        if (pendingDynamicSocketUpload === socketUpload &&
          socketUpload.nextBatchIndex >= socketUpload.prepared.batches.size
        ) {
          try {
            val update = socketUpload.textureUpdate
              ?: textureAtlas.beginDynamicSocketTextureUpdate(socketUpload.prepared.visuals)
                .also { socketUpload.textureUpdate = it }

            Trace.beginSection("Atrium#uploadDynamicSocketTextureChunk")
            try {
              while (
                !update.finished &&
                update.nextSlotIndex < update.slots.size &&
                shouldUploadMeshBatch(
                  meshBatchesUploadedThisFrame,
                  System.nanoTime() - meshUploadBudgetStartNs,
                )
              ) {
                textureAtlas.uploadNextDynamicSocketTexture(update)
                meshBatchesUploadedThisFrame++
              }
            } finally {
              Trace.endSection()
            }

            if (update.nextSlotIndex >= update.slots.size) {
              if (generation == dynamicSocketBuildGeneration.get() && !rendererReleased.get()) {
                textureAtlas.commitDynamicSocketTextureUpdate(update)
                val previous = dynamicSocketBatches
                dynamicSocketBatches = socketUpload.uploaded
                dynamicSockets = socketUpload.prepared.sockets
                mergedStations = currentWorld.stations + dynamicSockets
                ProceduralMeshBuilder.deleteBatches(previous)
              } else {
                textureAtlas.abortDynamicSocketTextureUpdate(update)
                ProceduralMeshBuilder.deleteBatches(socketUpload.uploaded)
              }
              pendingDynamicSocketUpload = null
            }
          } catch (failure: Throwable) {
            socketUpload.textureUpdate?.let(textureAtlas::abortDynamicSocketTextureUpdate)
            ProceduralMeshBuilder.deleteBatches(socketUpload.uploaded)
            Log.e("AtriumRenderer", "Dynamic socket texture transaction failed", failure)
            pendingDynamicSocketUpload = null
          }
        }
      }
    }

    val targetAudioLevel = if (isAudioPlaying) 1.0f else 0f
    val audioRate = if (isAudioPlaying) 7.5f else 3.8f
    smoothedAudioLevel += (targetAudioLevel - smoothedAudioLevel) * (1f - exp(-audioRate * dt))
    if (!isAudioPlaying && smoothedAudioLevel < 0.006f) {
      smoothedAudioLevel = 0f
    }

    // Event-driven texture batches are traced independently. This measures their
    // complete CPU bitmap-generation + GL upload cost without adding a scheduler
    // or changing ownership/ordering before device evidence justifies one.
    var uploadedBatchThisFrame = true
    when {
      pendingTelemetry != null -> {
        val t = pendingTelemetry!!
        pendingTelemetry = null
        currentHourOfDay = t.hourOfDay
        traceTextureBatch("Atrium#tex:telemetry") {
          textureAtlas.updateClockTexture(t.timeText, t.dateText)
          textureAtlas.updateReactorTexture(
            t.batteryPct,
            t.isCharging,
            t.thermalLabel,
            t.storageUsedPct,
            t.storageLabel,
          )
        }
      }
      pendingHaloSlots != null -> {
        val slots = pendingHaloSlots!!
        pendingHaloSlots = null
        traceTextureBatch("Atrium#tex:halo") {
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
      }
      pendingArrival != null -> {
        val arr = pendingArrival!!
        pendingArrival = null
        traceTextureBatch("Atrium#tex:arrival") {
          textureAtlas.updateArrivalTrayTexture(arr.appName, arr.iconBitmap)
        }
      }
      pendingAiCrystals != null -> {
        val crystals = pendingAiCrystals!!
        pendingAiCrystals = null
        traceTextureBatch("Atrium#tex:ai-crystals") {
          textureAtlas.updateAiCrystalTextures(crystals)
        }
      }
      pendingDoorBadges != null -> {
        val badges = pendingDoorBadges!!
        pendingDoorBadges = null
        traceTextureBatch("Atrium#tex:door-badges") {
          textureAtlas.updateDoorBadgeTextures(badges)
        }
      }
      pendingWallWidgets != null -> {
        val w = pendingWallWidgets!!
        pendingWallWidgets = null
        traceTextureBatch("Atrium#tex:wall-widgets") {
          try {
            textureAtlas.updateWallWidgetTexture(TextureKind.BRIDGE_WIDGET, w.bridgeWidget, w.bridgeSnapshot)
            textureAtlas.updateWallWidgetTexture(TextureKind.SANCTUARY_WIDGET, w.sanctuaryWidget, w.sanctuarySnapshot)
          } finally {
            listOfNotNull(w.bridgeSnapshot, w.sanctuarySnapshot)
              .distinct()
              .forEach { if (!it.isRecycled) it.recycle() }
          }
        }
      }
      pendingWallPosters != null -> {
        val posters = pendingWallPosters!!
        pendingWallPosters = null
        traceTextureBatch("Atrium#tex:wall-posters") {
          try {
            for (item in posters) {
              textureAtlas.updateWallPosterTexture(item.textureKind, item.config, item.photoBitmap)
            }
          } finally {
            posters.mapNotNull { it.photoBitmap }
              .distinct()
              .forEach { if (!it.isRecycled) it.recycle() }
          }
        }
      }
      else -> {
        uploadedBatchThisFrame = false
      }
    }

    if (!uploadedBatchThisFrame) {
      if (smoothedAudioLevel > 0.02f) {
        if (nowNs - lastVuUploadNs >= 75_000_000L) {
          lastVuUploadNs = nowNs
          vuUploadedActive = true
          traceTextureBatch("Atrium#tex:audio-vu") {
            textureAtlas.updateAudioVuTexture(smoothedAudioLevel, elapsedSec)
          }
        }
      } else if (vuUploadedActive) {
        vuUploadedActive = false
        lastVuUploadNs = nowNs
        traceTextureBatch("Atrium#tex:audio-vu") {
          textureAtlas.updateAudioVuTexture(0f, 0f)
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
    val qualityLevel = when (qualityPreset) {
      QualityPreset.ECO -> 0
      QualityPreset.BALANCED -> 1
      QualityPreset.EXPRESSIVE -> 2
    }
    GLES30.glUniform1i(uQualityLevelLoc, qualityLevel)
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
    GLES30.glUniform1f(uAudioLevelLoc, smoothedAudioLevel)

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
    var lastBoundTextureId = -1
    var hasShadowQuads = false
    for (index in list.indices) {
      val batch = list[index]
      if (batch.isShadowQuad) {
        if (qualityPreset != QualityPreset.ECO) hasShadowQuads = true
      } else {
        lastBoundTextureId = renderBatch(
          batch, alerts, gazePulse, aiPulse, alertPulse, lastBoundTextureId,
        )
      }
    }

    if (hasShadowQuads) {
      GLES30.glEnable(GLES30.GL_BLEND)
      GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
      GLES30.glDepthMask(false)
      for (index in list.indices) {
        val batch = list[index]
        if (batch.isShadowQuad) {
          lastBoundTextureId = renderBatch(
            batch, alerts, gazePulse, aiPulse, alertPulse, lastBoundTextureId,
          )
        }
      }
      GLES30.glDepthMask(true)
      GLES30.glDisable(GLES30.GL_BLEND)
    }
  }

  private fun renderBatch(
    batch: MeshBatch,
    alerts: Set<String>,
    gazePulse: Float,
    aiPulse: Float,
    alertPulse: Float,
    lastBoundTextureId: Int,
  ): Int {
    val r = Color.red(batch.color) / 255f
    val g = Color.green(batch.color) / 255f
    val b = Color.blue(batch.color) / 255f
    GLES30.glUniform4f(uBaseColorLoc, r, g, b, 1f)
    GLES30.glUniform1f(uEmissiveLoc, batch.baseEmissive)
    GLES30.glUniform1i(uIsConduitLoc, if (batch.isConduit) 1 else 0)
    GLES30.glUniform1i(uIsSkyGlassLoc, if (batch.isSkyGlass) 1 else 0)
    GLES30.glUniform1i(uIsSocialAccentLoc, if (batch.isSocialAccent) 1 else 0)
    GLES30.glUniform1i(uIsShadowQuadLoc, if (batch.isShadowQuad) 1 else 0)
    GLES30.glUniform1i(uIsAcousticAccentLoc, if (batch.isAcousticAccent) 1 else 0)
    GLES30.glUniform1i(uIsAudioReactiveZoneLoc, if (isAudioReactiveZone(batch.zoneId)) 1 else 0)

    val isTargeted = batch.propId != null && batch.propId == currentTargetPropId
    val isAlerted = batch.propId != null && alerts.contains(batch.propId)
    val isActiveAi = batch.isAiCrystal && batch.propId != null && batch.propId == activeAiPropId
    val highlight = when {
      batch.isShadowQuad -> 0f
      isTargeted -> gazePulse
      isAlerted -> alertPulse
      isActiveAi -> aiPulse
      else -> 0f
    }
    if (isAlerted && !isTargeted) {
      GLES30.glUniform3f(uHighlightColorLoc, 0.85f, 0.54f, 0.31f)
    } else {
      GLES30.glUniform3f(uHighlightColorLoc, 0.31f, 0.82f, 0.77f)
    }
    GLES30.glUniform1f(uHighlightLoc, highlight)

    val texId = when {
      batch.isShadowQuad -> 0
      batch.isDynamicSocket -> textureAtlas.getSocketTextureId(batch.propId)
      batch.isAiCrystal && batch.textureKind == TextureKind.AI_CRYSTAL_CORE ->
        textureAtlas.getAiCrystalTextureId(batch.propId).let { id ->
          if (id != 0) id else textureAtlas.getTextureId(TextureKind.AI_CRYSTAL_CORE)
        }
      batch.textureKind != TextureKind.SOLID -> textureAtlas.getTextureId(batch.textureKind)
      else -> 0
    }
    var boundTextureId = lastBoundTextureId
    if (texId != 0) {
      if (texId != lastBoundTextureId) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        boundTextureId = texId
      }
      GLES30.glUniform1i(uHasTexLoc, 1)
    } else {
      GLES30.glUniform1i(uHasTexLoc, 0)
    }

    GLES30.glBindVertexArray(batch.vaoId)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, batch.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    return boundTextureId
  }

  private fun clearAutoStairState(cooldownNs: Long = 0L, nowNs: Long = System.nanoTime()) {
    if (cooldownNs > 0L) {
      stairTriggerCooldownUntilNs = nowNs + cooldownNs
    }
    if (isAutoStairActive || lastReportedAutoStair) {
      isAutoStairActive = false
      lastReportedAutoStair = false
      onAutoStairChangedCallback(false, null)
    }
  }

  private fun updateMovement(dt: Float, nowNs: Long) {
    val manualMove = abs(moveForwardInput) > 0.03f || abs(moveStrafeInput) > 0.03f
    val dragBackCancel = isAutoStairActive && (
      moveForwardInput < -0.15f ||
        (manualMove && (nowNs - autoStairArmNs) > 550_000_000L)
      )

    if (dragBackCancel) {
      waypointQueue.clear()
      pendingArrivalPose = null
      focusGlideTarget = null
      autoAlignActive = false
      clearAutoStairState(cooldownNs = 1_100_000_000L, nowNs = nowNs)
    }

    if (manualMove && !isAutoStairActive) {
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
      val prevX = camX
      val prevZ = camZ
      NavigationAndPhysics.moveWithViewingBuffersInto(
        currentX = camX,
        currentZ = camZ,
        deltaX = dx,
        deltaZ = dz,
        floorZones = currentWorld.floorZones,
        stationBuffers = currentWorld.stationBuffers,
        passThroughStations = true,
        out = movementScratch,
      )
      camX = movementScratch[0]
      camZ = movementScratch[1]

      if (nowNs >= stairTriggerCooldownUntilNs) {
        val stairPlan = NavigationAndPhysics.detectAutoStairTraverse(
          prevX = prevX,
          prevZ = prevZ,
          curX = camX,
          curZ = camZ,
          currentFloorY = currentFloorY,
          world = currentWorld,
        )
        if (stairPlan != null) {
          waypointQueue.clear()
          waypointQueue.addAll(stairPlan.waypoints)
          pendingArrivalPose = stairPlan.arrivalYawDeg to stairPlan.arrivalPitchDeg
          autoAlignActive = true
          isAutoStairActive = true
          autoStairArmNs = nowNs
          lastReportedAutoStair = true
          onAutoStairChangedCallback(true, stairPlan.label)
        }
      }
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
        val arriveThreshold = if (waypointQueue.size == 1) 0.06f else 0.18f
        if (dist < arriveThreshold) {
          if (waypointQueue.size == 1 &&
            NavigationAndPhysics.isInsideWalkableFloor(nextWp.first, nextWp.second, currentWorld.floorZones)
          ) {
            camX = nextWp.first
            camZ = nextWp.second
          }
          waypointQueue.removeFirst()
        } else {
          val walkSpeed = if (isAutoStairActive) 6.6f else 8.8f
          val step = (walkSpeed * dt).coerceAtMost(dist)
          val moveX = (dx / dist) * step
          val moveZ = (dz / dist) * step
          NavigationAndPhysics.moveWithViewingBuffersInto(
            currentX = camX,
            currentZ = camZ,
            deltaX = moveX,
            deltaZ = moveZ,
            floorZones = currentWorld.floorZones,
            stationBuffers = currentWorld.stationBuffers,
            passThroughStations = true,
            out = movementScratch,
          )
          val nx = movementScratch[0]
          val nz = movementScratch[1]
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
            clearAutoStairState(cooldownNs = 900_000_000L, nowNs = nowNs)
            lastLookInputNs = nowNs
          }
        } else {
          autoAlignActive = false
          clearAutoStairState(cooldownNs = 700_000_000L, nowNs = nowNs)
        }
      } else {
        if (isAutoStairActive) {
          clearAutoStairState(cooldownNs = 700_000_000L, nowNs = nowNs)
        }
        if (autoLevelPitchEnabled && (nowNs - lastLookInputNs) > 650_000_000L) {
          pitchDeg = NavigationAndPhysics.glidePitchTowardEyeLevel(pitchDeg, restingPitchDeg, dt)
        }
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
      onPoseChangedCallback(camX, camZ, normYaw, pitchDeg)
    }
  }

  private fun updateMatrices() {
    NavigationAndPhysics.forwardVectorInto(yawDeg, pitchDeg, forwardScratch)
    Matrix.setLookAtM(
      viewMatrix,
      0,
      camX,
      camY,
      camZ,
      camX + forwardScratch[0],
      camY + forwardScratch[1],
      camZ + forwardScratch[2],
      0f,
      1f,
      0f,
    )
    Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
    Matrix.invertM(invViewProjMatrix, 0, viewProjMatrix, 0)
  }

  private fun updateCenterGaze() {
    NavigationAndPhysics.forwardVectorInto(yawDeg, pitchDeg, forwardScratch)
    val target = NavigationAndPhysics.findNearestStation(
      camX, camY, camZ,
      forwardScratch[0], forwardScratch[1], forwardScratch[2],
      mergedStations,
    )
    val zone = NavigationAndPhysics.findZoneAt(camX, camZ, currentWorld.zones, camY, eyeHeight)
    currentZone = zone
    val newPropId = target?.id
    currentTargetPropId = newPropId

    if (newPropId != lastReportedPropId || zone?.id != lastReportedZoneId) {
      lastReportedPropId = newPropId
      lastReportedZoneId = zone?.id
      onGazeTargetChangedCallback(target, zone)
    }
  }

  fun markInteractionWake() {
    lastWakeEventNs = System.nanoTime()
  }

  fun isRenderAnimationActive(): Boolean {
    val nowNs = System.nanoTime()
    if ((nowNs - lastWakeEventNs) < 1_800_000_000L) return true
    if (glActions.isNotEmpty()) return true
    if (pendingWorldUpload != null || pendingWorldGeometry.get() != null ||
      pendingDynamicSocketUpload != null || pendingDynamicSocketGeometry.get() != null
    ) return true
    if (abs(moveForwardInput) > 0.01f || abs(moveStrafeInput) > 0.01f) return true
    if (waypointQueue.isNotEmpty() || focusGlideTarget != null || autoAlignActive || isAutoStairActive) return true
    if (pendingTelemetry != null || pendingHaloSlots != null || pendingArrival != null ||
      pendingAiCrystals != null || pendingDoorBadges != null ||
      pendingWallWidgets != null || pendingWallPosters != null
    ) return true
    if (smoothedAudioLevel > 0.015f && isAudioReactiveZone(currentZone?.id)) return true
    if (abs(camY - (currentFloorY + eyeHeight)) > 0.004f) return true
    if (autoLevelPitchEnabled && abs(pitchDeg - restingPitchDeg) > 0.35f) return true
    return false
  }

  fun setMoveInput(strafe: Float, forward: Float) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      if (abs(strafe) > 0.01f || abs(forward) > 0.01f) {
        markInteractionWake()
      }
      moveStrafeInput = strafe.coerceIn(-1f, 1f)
      moveForwardInput = forward.coerceIn(-1f, 1f)
    }
  }

  fun addLookDelta(deltaYawDeg: Float, deltaPitchDeg: Float) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      markInteractionWake()
      lookDeltaCoalescer.add(deltaYawDeg, deltaPitchDeg)
    }
  }

  private fun applyLookDelta(
    deltaYawDeg: Float,
    pitchOffset: Float,
    pitchMin: Float,
    pitchMax: Float,
    cancelAutoStair: Boolean,
  ) {
    autoAlignActive = false
    pendingArrivalPose = null
    focusGlideTarget = null
    if (isAutoStairActive && cancelAutoStair) {
      waypointQueue.clear()
      clearAutoStairState(cooldownNs = 900_000_000L)
    }
    lastLookInputNs = System.nanoTime()
    yawDeg = (yawDeg + deltaYawDeg) % 360f
    pitchDeg = (pitchDeg + pitchOffset).coerceIn(pitchMin, pitchMax)
  }

  fun restorePose(x: Float, z: Float, targetYawDeg: Float, targetPitchDeg: Float) {
    val safeX = x.coerceIn(-11.0f, 11.2f)
    val safeZ = z.coerceIn(-11.0f, 14.2f)
    if (!NavigationAndPhysics.isInsideWalkableFloor(safeX, safeZ, currentWorld.floorZones)) return
    val matchedZone = NavigationAndPhysics.findZoneAt(safeX, safeZ, currentWorld.zones)
    teleportToPose(safeX, safeZ, targetYawDeg, targetPitchDeg, matchedZone)
  }

  fun glideToSpawn() {
    markInteractionWake()
    enqueueGlAction {
      val bridge = currentWorld.zones.firstOrNull { it.id == "bridge" } ?: return@enqueueGlAction
      clearAutoStairState()
      focusGlideTarget = null
      val path = NavigationAndPhysics.computeZoneWaypointPathToPoint(
        startX = camX,
        startZ = camZ,
        startCameraY = camY,
        targetZone = bridge,
        targetX = currentWorld.spawnX,
        targetZ = currentWorld.spawnZ,
        world = currentWorld,
      )
      waypointQueue.clear()
      waypointQueue.addAll(path)
      pendingArrivalPose = currentWorld.spawnYawDeg to currentWorld.spawnPitchDeg
      autoAlignActive = true
    }
  }

  fun resetToSpawn() {
    markInteractionWake()
    enqueueGlAction {
      clearAutoStairState()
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
    markInteractionWake()
    enqueueGlAction {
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
        onTapResultCallback(stationHit.prop, null)
      }
    }
  }

  fun handleInspectTap(touchX: Float, touchY: Float) {
    enqueueGlAction {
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
        onInspectResultCallback(stationHit.prop)
      }
    }
  }

  fun focusStation(station: StationProp) {
    enqueueGlAction {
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
    enqueueGlAction {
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
    enqueueGlAction {
      focusGlideTarget = null
      val arrival = NavigationAndPhysics.resolveZoneArrivalPose(camX, camZ, camY, zone, currentWorld)
      if (instant) {
        waypointQueue.clear()
        pendingArrivalPose = null
        autoAlignActive = false
        camX = arrival.x
        camZ = arrival.z
        currentFloorY = zone.baseFloorY
        camY = zone.baseFloorY + eyeHeight
        yawDeg = arrival.yawDeg
        pitchDeg = arrival.pitchDeg
        lastLookInputNs = System.nanoTime()
        updateMatrices()
        updateCenterGaze()
        emitPoseIfNeeded(force = true, nowNs = System.nanoTime())
      } else {
        val path = NavigationAndPhysics.computeZoneWaypointPathToPoint(
          startX = camX,
          startZ = camZ,
          startCameraY = camY,
          targetZone = zone,
          targetX = arrival.x,
          targetZ = arrival.z,
          world = currentWorld,
        )
        waypointQueue.clear()
        waypointQueue.addAll(path)
        pendingArrivalPose = arrival.yawDeg to arrival.pitchDeg
        autoAlignActive = true
      }
    }
  }

  fun setRenderWakeCallback(callback: (() -> Unit)?) {
    synchronized(lifecycleLock) {
      if (!rendererReleased.get()) renderWakeCallback = callback
    }
  }

  fun setWorldGeometryReadyCallback(callback: (() -> Unit)?) {
    synchronized(lifecycleLock) {
      if (!rendererReleased.get()) worldGeometryReadyCallback = callback
    }
  }

  fun setWorldGeometryFailureCallback(callback: ((Throwable) -> Unit)?) {
    synchronized(lifecycleLock) {
      if (!rendererReleased.get()) worldGeometryFailureCallback = callback
    }
  }

  fun updateWorldGeometry(updatedWorld: AtelierWorld) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      requestedWorld = updatedWorld
    }
    scheduleStaticWorldBuild(updatedWorld)
  }

  private fun scheduleStaticWorldBuild(updatedWorld: AtelierWorld) {
    if (rendererReleased.get()) return
    val generation = synchronized(worldBuildLock) {
      if (rendererReleased.get()) return
      pendingWorldGeometry.set(null)
      worldBuildGeneration.incrementAndGet()
    }
    runCatching {
      worldBuildExecutor.execute {
        if (rendererReleased.get() || generation != worldBuildGeneration.get()) return@execute
        val prepared = runCatching {
          Trace.beginSection("Atrium#prepareStaticMeshes")
          try {
            ProceduralMeshBuilder.buildStaticWorldCpuBatches(updatedWorld)
          } finally {
            Trace.endSection()
          }
        }.onFailure {
          Log.e("AtriumRenderer", "Static scene CPU preparation failed", it)
          if (!rendererReleased.get() && generation == worldBuildGeneration.get()) {
            worldGeometryFailureCallback?.invoke(it)
          }
        }.getOrNull() ?: return@execute
        val published = synchronized(worldBuildLock) {
          if (!rendererReleased.get() && generation == worldBuildGeneration.get()) {
            pendingWorldGeometry.set(PreparedWorldGeometry(generation, updatedWorld, prepared))
            true
          } else {
            false
          }
        }
        if (published) renderWakeCallback?.invoke()
      }
    }.onFailure {
      if (!rendererReleased.get() && generation == worldBuildGeneration.get()) {
        Log.e("AtriumRenderer", "Unable to schedule static scene preparation", it)
        worldGeometryFailureCallback?.invoke(it)
      }
    }
  }

  private fun scheduleDynamicSocketBuild(
    payload: Pair<List<StationProp>, List<SocketVisualSlot>>,
  ) {
    if (rendererReleased.get()) return
    val generation = synchronized(dynamicSocketBuildLock) {
      if (rendererReleased.get()) return
      pendingDynamicSocketGeometry.set(null)
      dynamicSocketBuildGeneration.incrementAndGet()
    }
    runCatching {
      dynamicSocketBuildExecutor.execute {
        if (rendererReleased.get() || generation != dynamicSocketBuildGeneration.get()) return@execute
        val prepared = runCatching {
          Trace.beginSection("Atrium#prepareDynamicSocketMeshes")
          try {
            ProceduralMeshBuilder.buildDynamicSocketCpuBatches(payload.first)
          } finally {
            Trace.endSection()
          }
        }.onFailure {
          Log.e("AtriumRenderer", "Dynamic socket CPU preparation failed", it)
        }.getOrNull() ?: return@execute
        val published = synchronized(dynamicSocketBuildLock) {
          if (!rendererReleased.get() && generation == dynamicSocketBuildGeneration.get()) {
            pendingDynamicSocketGeometry.set(
              PreparedDynamicSocketGeometry(generation, payload.first, payload.second, prepared)
            )
            true
          } else {
            false
          }
        }
        if (published) renderWakeCallback?.invoke()
      }
    }.onFailure {
      if (!rendererReleased.get()) {
        Log.e("AtriumRenderer", "Unable to schedule dynamic socket preparation", it)
      }
    }
  }

  /**
   * Invalidates CPU builders immediately. GL-owned batches and upload staging are
   * retained until [onRenderThreadStopped] confirms that the render thread has
   * completed EGL teardown and can no longer touch them.
   */
  fun release() {
    val firstRelease = synchronized(lifecycleLock) {
      synchronized(worldBuildLock) {
        if (!rendererReleased.compareAndSet(false, true)) {
          false
        } else {
          worldBuildGeneration.incrementAndGet()
          pendingWorldGeometry.set(null)
          true
        }
      }
    }
    if (firstRelease) {
      synchronized(dynamicSocketBuildLock) {
        dynamicSocketBuildGeneration.incrementAndGet()
        pendingDynamicSocketGeometry.set(null)
      }
      worldBuildExecutor.shutdownNow()
      dynamicSocketBuildExecutor.shutdownNow()
    }
    if (renderThreadStopped.get()) releaseThreadOwnedReferences()
  }

  /** Called by GLTextureView only after its render thread has finished EGL teardown. */
  internal fun onRenderThreadStopped() {
    renderThreadStopped.set(true)
    if (rendererReleased.get()) releaseThreadOwnedReferences()
  }

  private fun releaseThreadOwnedReferences() {
    synchronized(lifecycleLock) {
      if (!rendererReleased.get() || !renderThreadStopped.get()) return
      if (!threadOwnedReferencesReleased.compareAndSet(false, true)) return

      // These fields are GL-thread-owned during normal operation. The exit callback
    // establishes the ownership handoff; do not delete GL names after EGL is gone.
    staticBatches = emptyList()
    dynamicSocketBatches = emptyList()
    dynamicSockets = emptyList()
    mergedStations = emptyList()
    pendingWorldUpload = null
    pendingDynamicSocketUpload = null
    pendingWorldGeometry.set(null)
    pendingDynamicSocketGeometry.set(null)

    currentWorld = EMPTY_WORLD
    requestedWorld = EMPTY_WORLD
    requestedDynamicSockets = emptyList<StationProp>() to emptyList()
    currentZone = null
    currentTargetPropId = null
    lastReportedPropId = null
    lastReportedZoneId = null
    pendingArrivalPose = null
    focusGlideTarget = null
    waypointQueue.clear()
    glActions.clear()
    lookDeltaCoalescer.clear()

    pendingTelemetry = null
    pendingHaloSlots = null
    pendingArrival = null
    pendingAiCrystals = null
    lastAiCrystalSlots = null
    pendingWallWidgets = null
    pendingWallPosters = null
    pendingDoorBadges = null
    lastDoorBadges = null
    activeAiPropId = null
    activeAlertStationIds = emptySet()
    moveForwardInput = 0f
    moveStrafeInput = 0f
    isAudioPlaying = false

    renderWakeCallback = null
    worldGeometryReadyCallback = null
    worldGeometryFailureCallback = null
    onGazeTargetChangedCallback = { _, _ -> }
    onTapResultCallback = { _, _ -> }
    onInspectResultCallback = {}
    onPoseChangedCallback = { _, _, _, _ -> }
    onAutoStairChangedCallback = { _, _ -> }

    // EGL context destruction already reclaimed GPU allocations. This clears only
    // CPU-side atlas references and recycles its reusable bitmap.
    textureAtlas.releaseCpuResourcesAfterContextDestroyed()
    }
  }

  fun updateTelemetry(snapshot: TelemetrySnapshot) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      pendingTelemetry = snapshot
    }
  }

  fun updateHaloSlots(slots: List<HaloVisualSlot>) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      pendingHaloSlots = slots
    }
  }

  fun updateArrivalTray(payload: ArrivalVisualPayload) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      pendingArrival = payload
    }
  }

  fun updateDynamicSockets(sockets: List<StationProp>, visuals: List<SocketVisualSlot>) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      val snapshot = sockets.toList() to visuals.toList()
      requestedDynamicSockets = snapshot
      scheduleDynamicSocketBuild(snapshot)
    }
  }

  fun updateAiCrystals(slots: List<AiCrystalVisualSlot>) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      lastAiCrystalSlots = slots
      pendingAiCrystals = slots
    }
  }

  fun updateDoorBadges(badges: List<DoorBadgePayload>) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      lastDoorBadges = badges
      pendingDoorBadges = badges
    }
  }

  fun updateWallWidgets(payload: WallWidgetRenderPayload) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      pendingWallWidgets = payload
    }
  }

  fun updateWallPosters(items: List<WallPosterRenderItem>) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      pendingWallPosters = items
    }
  }

  fun getMaxTextureSize(): Int? = maxTextureSize.takeIf { it > 0 }

  fun setQualityPreset(preset: QualityPreset) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      qualityPreset = preset
      markInteractionWake()
    }
  }

  fun setAmbientBoost(boost: Float) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      ambientBoost = boost.coerceIn(0.6f, 1.3f)
    }
  }

  fun setSkyMoodPreset(preset: SkyMoodPreset) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      skyMoodPreset = preset
    }
  }

  fun setActiveAiPropId(propId: String?) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      activeAiPropId = propId
    }
  }

  fun setActiveAlertStationIds(ids: Set<String>) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      activeAlertStationIds = ids
    }
  }

  fun setEyeHeight(height: Float) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      eyeHeight = height.coerceIn(AppRouterAndStorage.MIN_EYE_HEIGHT, AppRouterAndStorage.MAX_EYE_HEIGHT)
    }
  }

  fun setAutoLevelPitchEnabled(enabled: Boolean) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get()) return
      autoLevelPitchEnabled = enabled
    }
  }

  fun setAudioPlaying(playing: Boolean) {
    synchronized(lifecycleLock) {
      if (rendererReleased.get() || isAudioPlaying == playing) return
      isAudioPlaying = playing
      // Serialize wake callback invocation with terminal callback cleanup.
      renderWakeCallback?.invoke()
    }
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
    if (weatherMode == WeatherFxMode.RAIN.shaderId) return SkyPalette.RAIN
    return when {
      hour < 5.5f || hour >= 20.5f -> SkyPalette.NIGHT
      hour < 8.5f -> SkyPalette.SUNRISE
      hour < 17.0f -> SkyPalette.DAY
      else -> SkyPalette.SUNSET
    }
  }

  private fun computeBounceTint(hour: Float, weatherMode: Int): FloatArray {
    return when {
      weatherMode == WeatherFxMode.RAIN.shaderId -> SkyPalette.RAIN_BOUNCE
      weatherMode == WeatherFxMode.STARLIGHT.shaderId || hour < 5.5f || hour >= 20.5f ->
        SkyPalette.NIGHT_BOUNCE
      weatherMode == WeatherFxMode.MIST.shaderId || hour < 8.5f || hour >= 17.0f ->
        SkyPalette.WARM_BOUNCE
      else -> SkyPalette.DAY_BOUNCE
    }
  }

  private fun buildProgram(vsSource: String, fsSource: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSource)
    val fs = try {
      compileShader(GLES30.GL_FRAGMENT_SHADER, fsSource)
    } catch (failure: Throwable) {
      GLES30.glDeleteShader(vs)
      throw failure
    }
    val prog = GLES30.glCreateProgram()
    if (prog == 0) {
      GLES30.glDeleteShader(vs)
      GLES30.glDeleteShader(fs)
      error("GLES program allocation failed")
    }

    try {
      GLES30.glAttachShader(prog, vs)
      GLES30.glAttachShader(prog, fs)
      GLES30.glLinkProgram(prog)
      val status = IntArray(1)
      GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
      if (status[0] == 0) {
        val log = GLES30.glGetProgramInfoLog(prog)
        error("GLES program link failed: $log")
      }
      return prog
    } catch (failure: Throwable) {
      GLES30.glDeleteProgram(prog)
      throw failure
    } finally {
      GLES30.glDeleteShader(vs)
      GLES30.glDeleteShader(fs)
    }
  }

  private fun compileShader(type: Int, source: String): Int {
    val shader = GLES30.glCreateShader(type)
    if (shader == 0) error("GLES shader allocation failed for type $type")
    GLES30.glShaderSource(shader, source)
    GLES30.glCompileShader(shader)
    val status = IntArray(1)
    GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
    if (status[0] == 0) {
      val log = GLES30.glGetShaderInfoLog(shader)
      GLES30.glDeleteShader(shader)
      error("GLES shader compilation failed for type $type: $log")
    }
    return shader
  }

  companion object {
    private val EMPTY_WORLD = AtelierWorld(
      spawnX = 0f,
      spawnY = 0f,
      spawnZ = 0f,
      spawnYawDeg = 0f,
      spawnPitchDeg = 0f,
      zones = emptyList(),
      floorZones = emptyList(),
      portalSteps = emptyMap(),
    )


    /**
     * Scopes live music conduit & accent illumination strictly to Acoustics Studio and Ship Deck.
     */
    internal fun isAudioReactiveZone(zoneId: String?): Boolean =
      zoneId == "studio" || zoneId == "bridge"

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
uniform int uIsShadowQuad;
uniform int uIsAcousticAccent;
uniform float uAudioLevel;
uniform int uIsAudioReactiveZone;
uniform int uQualityLevel;

out vec4 fragColor;

float hash21(vec2 p) {
  p = fract(p * vec2(123.34, 456.21));
  p += dot(p, p + 45.32);
  return fract(p.x * p.y);
}

void main() {
  if (uIsShadowQuad == 1) {
    vec2 centered = abs(vTexCoord - 0.5) * 2.0;
    float boxDist = length(max(centered - vec2(0.42), vec2(0.0))) / 0.58;
    float radialDist = length(centered);
    float falloff = smoothstep(1.02, 0.14, mix(radialDist, boxDist, 0.58));
    fragColor = vec4(0.03, 0.035, 0.045, falloff * 0.48);
    return;
  }

  vec3 N = normalize(vNormal);
  vec3 V = normalize(uCamPos - vWorldPos);

  vec3 texColor = (uHasTexture == 1) ? texture(uTexture, vTexCoord).rgb : vec3(1.0);
  vec3 albedo = uBaseColor.rgb * texColor;

  if (uIsSkyGlass == 1) {
    float uvY = clamp(1.0 - vTexCoord.y, 0.0, 1.0);
    bool isVerticalPane = abs(N.y) < 0.5;
    vec3 envColor;
    if (uQualityLevel == 0) {
      // ECO keeps the horizon but removes animated water, cloud, star and weather detail.
      float skyT = isVerticalPane ? clamp((uvY - 0.30) / 0.70, 0.0, 1.0) : uvY;
      vec3 sky = mix(uSkyHorizon, uSkyTop, skyT);
      vec3 sea = mix(vec3(0.05, 0.14, 0.22), uSkyHorizon * 0.55, 0.5);
      envColor = isVerticalPane && uvY < 0.32 ? sea : sky;
    } else {
      float horizonLine = isVerticalPane ? (0.32 + 0.015 * sin(vTexCoord.x * 20.0 + uTime * 1.4) + 0.008 * sin(vTexCoord.x * 36.0 - uTime * 2.0)) : -0.1;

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
      if (uQualityLevel >= 2) {
        envColor += vec3(0.65, 0.78, 0.90) * streak;
      }
    }

    }
    albedo = envColor * texColor;
  }

  // Cyber-industrial directional key (-0.4, 0.85, 0.35), warm floor bounce, and grazing Fresnel rim
  float hemi = N.y * 0.5 + 0.5;
  vec3 ambient = (mix(vec3(0.20, 0.19, 0.20), vec3(0.50, 0.49, 0.48), hemi) * 0.76 + uBounceTint * 0.20) * uAmbientBoost;

  vec3 keyDir = normalize(vec3(-0.4, 0.85, 0.35));
  float keyDiff = max(dot(N, keyDir), 0.0) * 0.52;

  float fillDiff = 0.0;
  if (uQualityLevel >= 1) {
    vec3 fillDir = normalize(vec3(0.60, 0.26, -0.58));
    fillDiff = max(dot(N, fillDir), 0.0) * 0.20;
  }

  float floorBounceMask = smoothstep(0.35, -1.0, N.y) * 0.24 + (1.0 - abs(N.y)) * 0.10;
  vec3 floorBounce = vec3(0.28, 0.17, 0.10) * floorBounceMask * uAmbientBoost;

  vec3 rimTint = vec3(0.0);
  if (uQualityLevel >= 2) {
    float fresnelRim = pow(1.0 - max(dot(N, V), 0.0), 3.1) * 0.15;
    rimTint = mix(vec3(0.85, 0.54, 0.31), vec3(0.31, 0.82, 0.77), clamp(hemi, 0.0, 1.0)) * fresnelRim;
  }

  vec3 lit = albedo * (ambient + vec3(keyDiff + fillDiff) + floorBounce) + rimTint;

  float emissiveScale = uEmissive;
  if (uIsSocialAccent == 1 && uSanctuaryMute > 0.5) {
    emissiveScale *= 0.15;
    lit *= 0.72;
  }

  if (uIsConduit == 1) {
    if (uIsAudioReactiveZone == 1 && uAudioLevel > 0.01) {
      float pulseWave = 0.5 + 0.5 * sin(uTime * 5.8 - (vWorldPos.x * 1.45 + vWorldPos.z * 1.15));
      emissiveScale *= (0.58 + uAudioLevel * (0.42 + 0.58 * pulseWave));
      lit += mix(vec3(0.85, 0.54, 0.31), vec3(0.31, 0.82, 0.77), pulseWave) * uAudioLevel * 0.22;
    } else {
      emissiveScale *= 0.58;
    }
  }

  if (uIsAcousticAccent == 1) {
    if (uAudioLevel > 0.01) {
      float baffleWave = 0.5 + 0.5 * sin(uTime * 4.4 + vWorldPos.z * 2.1);
      float acousticGlow = uAudioLevel * (0.30 + 0.34 * baffleWave);
      emissiveScale += acousticGlow;
      lit += vec3(0.85, 0.54, 0.31) * acousticGlow * 0.24;
    }
  }

  lit += albedo * emissiveScale;

  if (uHighlight > 0.01) {
    float rim = pow(1.0 - max(dot(N, V), 0.0), 2.1);
    lit += uHighlightColor * (0.14 + 0.52 * rim) * uHighlight;
  }

  float dist = length(uCamPos - vWorldPos);
  float fog = clamp((dist - 12.0) / 22.0, 0.0, 0.28);
  vec3 fogColor = vec3(0.07, 0.078, 0.09);
  fragColor = vec4(mix(lit, fogColor, fog), 1.0);
}
"""
  }
}
