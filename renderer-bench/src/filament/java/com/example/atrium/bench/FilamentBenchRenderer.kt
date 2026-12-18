package com.example.atrium.bench

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.Matrix
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.PixelBufferDescriptor
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.VertexBuffer
import com.google.android.filament.Viewport
import com.google.android.filament.View as FilamentView
import com.google.android.filament.Renderer as FilamentRenderer
import com.google.android.filament.android.UiHelper
import com.google.android.filament.filamat.MaterialBuilder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.sin

class FilamentBenchRenderer(
  context: Context,
  private val onStats: (BenchStats) -> Unit,
) : BenchRenderer {
  companion object {
    init { Filament.init() }
  }

  private val telemetry = BenchTelemetry(context)
  private val createdAtNs = System.nanoTime()
  private var firstFrameSubmitMs = 0f
  private var hasFirstFrame = false
  private val sceneModel = BenchScene()
  private val cameraRig = BenchCamera()
  private val engine: Engine
  private val filamentRenderer: FilamentRenderer
  private val scene: Scene
  private val filamentView: FilamentView
  private val camera: Camera
  private val material: Material
  private val materialInstance: MaterialInstance
  private var texturedMaterial: Material? = null
  private var texturedMaterialInstance: MaterialInstance? = null
  private var atlasTexture: Texture? = null
  // Retain the direct upload buffer for the lifetime of the texture; Filament may consume it asynchronously.
  private var atlasPixelBuffer: ByteBuffer? = null
  private var workload = BenchWorkload.A
  private val skybox: Skybox
  private var vertexBuffer: VertexBuffer
  private var indexBuffer: IndexBuffer
  private var renderableEntity = 0
  private var swapChain: SwapChain? = null
  private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
  private val choreographer = Choreographer.getInstance()
  private var framePosted = false
  private var animating = false
  private var released = false
  private var selectedId = -1
  private var lastFrameNs = 0L
  private var lastStatsNs = 0L
  private var warmupUntilNs = 0L
  private var frameCount = 0
  private var frameTimeTotalMs = 0f
  private val frameTimes = FrameTimeWindow()
  private val cpuSubmitTimes = FrameTimeWindow()
  private val gpuFrameTimes = FrameTimeWindow()
  private val frameInfoHistory: Array<FilamentRenderer.FrameInfo>
  private var lastGpuFrameId = -1
  private var frameInfoPollFrames = 0
  private var viewportWidth = 1
  private var viewportHeight = 1

  override val view: View

  private val frameCallback = Choreographer.FrameCallback { frameTimeNanos ->
    framePosted = false
    if (!released) renderFrame(frameTimeNanos)
  }

  init {
    engine = Engine.create(Engine.Backend.OPENGL)
    filamentRenderer = engine.createRenderer()
    frameInfoHistory = Array(filamentRenderer.maxFrameHistorySize.coerceAtLeast(1)) { FilamentRenderer.FrameInfo() }
    scene = engine.createScene()
    filamentView = engine.createView()
    camera = engine.createCamera(engine.entityManager.create())
    filamentView.camera = camera
    filamentView.scene = scene
    filamentView.isPostProcessingEnabled = false
    skybox = Skybox.Builder().color(0.025f, 0.035f, 0.045f, 1f).build(engine)
    scene.skybox = skybox

    material = buildMaterial(textured = false)
    materialInstance = material.createInstance()
    val initialMesh = sceneModel.buildMesh(selectedId)
    vertexBuffer = createVertexBuffer(initialMesh)
    indexBuffer = createIndexBuffer(initialMesh)
    renderableEntity = createRenderable(initialMesh, vertexBuffer, indexBuffer)

    uiHelper.renderCallback = object : UiHelper.RendererCallback {
      override fun onNativeWindowChanged(surface: Surface) {
        swapChain?.let {
          engine.destroySwapChain(it)
          engine.flushAndWait()
          swapChain = null
        }
        swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
        warmupUntilNs = System.nanoTime() + BENCH_WARMUP_DURATION_NS
        lastFrameNs = 0L
        lastStatsNs = warmupUntilNs
        frameCount = 0
        frameTimeTotalMs = 0f
        frameTimes.clear()
        cpuSubmitTimes.clear()
        gpuFrameTimes.clear()
        lastGpuFrameId = -1
        frameInfoPollFrames = 0
        requestFrame()
      }

      override fun onDetachedFromSurface() {
        swapChain?.let {
          engine.destroySwapChain(it)
          engine.flushAndWait()
          swapChain = null
        }
      }

      override fun onResized(width: Int, height: Int) {
        updateViewport(width, height)
        requestFrame()
      }
    }

    if (BuildConfig.SURFACE == "textureview") {
      val texture = TextureView(context)
      texture.isOpaque = true
      view = texture
      uiHelper.attachTo(texture)
    } else {
      val surface = SurfaceView(context)
      view = surface
      uiHelper.attachTo(surface)
    }
    view.isClickable = true
  }

  override fun onResume() {
    requestFrame()
  }

  override fun onPause() {
    if (framePosted) {
      choreographer.removeFrameCallback(frameCallback)
      framePosted = false
    }
  }

  override fun release() {
    if (released) return
    released = true
    onPause()
    uiHelper.detach()
    swapChain?.let {
      engine.destroySwapChain(it)
      engine.flushAndWait()
      swapChain = null
    }
    if (renderableEntity != 0) {
      scene.remove(renderableEntity)
      engine.destroyEntity(renderableEntity)
      EntityManager.get().destroy(renderableEntity)
      renderableEntity = 0
    }
    engine.destroyVertexBuffer(vertexBuffer)
    engine.destroyIndexBuffer(indexBuffer)
    releaseTexturedResources()
    engine.destroyMaterialInstance(materialInstance)
    engine.destroyMaterial(material)
    engine.destroySkybox(skybox)
    engine.destroyCameraComponent(camera.entity)
    EntityManager.get().destroy(camera.entity)
    engine.destroyView(filamentView)
    engine.destroyScene(scene)
    engine.destroyRenderer(filamentRenderer)
    engine.destroy()
  }

  override fun requestFrame() {
    if (released || framePosted) return
    framePosted = true
    choreographer.postFrameCallback(frameCallback)
  }

  override fun setWorkload(next: BenchWorkload) {
    if (workload == next || released) return
    if (next == BenchWorkload.B) ensureAtlasTexture()
    workload = next
    rebuildGeometry()
    if (next == BenchWorkload.A) releaseTexturedResources()
    resetFrameTiming(System.nanoTime(), animating, forceWarmup = true)
    requestFrame()
  }

  override fun setAnimating(enabled: Boolean) {
    if (animating != enabled) resetFrameTiming(System.nanoTime(), enabled)
    animating = enabled
    requestFrame()
  }

  override fun addCard(): Int {
    val count = sceneModel.addCard()
    rebuildGeometry()
    requestFrame()
    return count
  }

  override fun look(deltaX: Float, deltaY: Float) {
    cameraRig.look(deltaX, deltaY)
    updateCamera()
    requestFrame()
  }

  override fun pick(x: Float, y: Float, width: Int, height: Int): String? {
    val hit = cameraRig.pick(sceneModel.snapshot(), x, y, width, height) ?: return null
    if (selectedId != hit.id) {
      selectedId = hit.id
      rebuildGeometry()
    }
    requestFrame()
    return hit.label
  }

  override fun resetCamera() {
    cameraRig.reset()
    updateCamera()
    requestFrame()
  }

  private fun buildMaterial(textured: Boolean): Material {
    MaterialBuilder.init()
    try {
      val builder = MaterialBuilder()
        .name(if (textured) "Atrium Atlas Workload" else "Atrium Geometry Workload")
        .platform(MaterialBuilder.Platform.MOBILE)
        .targetApi(MaterialBuilder.TargetApi.OPENGL)
        .shading(MaterialBuilder.Shading.UNLIT)
        .require(MaterialBuilder.VertexAttribute.POSITION)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "pulse")
      if (textured) {
        builder.require(MaterialBuilder.VertexAttribute.UV0)
          .parameter("atlas", MaterialBuilder.SamplerType.SAMPLER_2D)
          .material("""
            void material(inout MaterialInputs material) {
              prepareMaterial(material);
              material.baseColor = texture(materialParams_atlas, getUV0()) * materialParams.pulse;
            }
          """.trimIndent())
      } else {
        builder.require(MaterialBuilder.VertexAttribute.COLOR)
          .material("""
          void material(inout MaterialInputs material) {
            prepareMaterial(material);
            material.baseColor = getColor() * materialParams.pulse;
          }
        """.trimIndent())
      }
      val packageData = builder.optimization(MaterialBuilder.Optimization.SIZE).build(engine)
      check(packageData.isValid) { "Filament material compilation failed" }
      val buffer = packageData.buffer
      return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    } finally {
      MaterialBuilder.shutdown()
    }
  }

  private fun ensureAtlasTexture() {
    if (texturedMaterial == null) {
      val createdMaterial = buildMaterial(textured = true)
      texturedMaterial = createdMaterial
      texturedMaterialInstance = createdMaterial.createInstance()
    }
    if (atlasTexture != null) return
    val pixels = ProceduralAtlas.generateRgba()
    val buffer = ByteBuffer.allocateDirect(pixels.size).order(ByteOrder.nativeOrder())
    buffer.put(pixels).flip()
    val texture = Texture.Builder()
      .width(ProceduralAtlas.WIDTH)
      .height(ProceduralAtlas.HEIGHT)
      .levels(1)
      .sampler(Texture.Sampler.SAMPLER_2D)
      .format(Texture.InternalFormat.RGBA8)
      .build(engine)
    try {
      texture.setImage(engine, 0, PixelBufferDescriptor(buffer, Texture.Format.RGBA, Texture.Type.UBYTE))
      checkNotNull(texturedMaterialInstance).setParameter(
        "atlas", texture,
        TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE),
      )
      atlasPixelBuffer = buffer
      atlasTexture = texture
    } catch (failure: Throwable) {
      engine.destroyTexture(texture)
      throw failure
    }
  }

  private fun releaseTexturedResources() {
    texturedMaterialInstance?.let { engine.destroyMaterialInstance(it) }
    texturedMaterialInstance = null
    atlasTexture?.let { engine.destroyTexture(it) }
    atlasTexture = null
    atlasPixelBuffer = null
    texturedMaterial?.let { engine.destroyMaterial(it) }
    texturedMaterial = null
  }

  private fun createVertexBuffer(mesh: BenchMeshData): VertexBuffer {
    val source = mesh.vertices
    val stride = 9 * 4
    val buffer = ByteBuffer.allocateDirect(source.size * 4).order(ByteOrder.nativeOrder())
    val floats: FloatBuffer = buffer.asFloatBuffer()
    floats.put(source).position(0)
    val result = VertexBuffer.Builder()
      .bufferCount(1)
      .vertexCount(mesh.vertexCount)
      .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, stride)
      .attribute(VertexBuffer.VertexAttribute.COLOR, 0, VertexBuffer.AttributeType.FLOAT4, 3 * 4, stride)
      .attribute(VertexBuffer.VertexAttribute.UV0, 0, VertexBuffer.AttributeType.FLOAT2, 7 * 4, stride)
      .build(engine)
    try {
      result.setBufferAt(engine, 0, floats)
      return result
    } catch (failure: Throwable) {
      engine.destroyVertexBuffer(result)
      throw failure
    }
  }

  private fun createIndexBuffer(mesh: BenchMeshData): IndexBuffer {
    val buffer = ByteBuffer.allocateDirect(mesh.indices.size * 2).order(ByteOrder.nativeOrder())
    val shorts: ShortBuffer = buffer.asShortBuffer()
    shorts.put(mesh.indices).position(0)
    val result = IndexBuffer.Builder()
      .indexCount(mesh.indices.size)
      .bufferType(IndexBuffer.Builder.IndexType.USHORT)
      .build(engine)
    try {
      result.setBuffer(engine, shorts)
      return result
    } catch (failure: Throwable) {
      engine.destroyIndexBuffer(result)
      throw failure
    }
  }

  private fun createRenderable(
    mesh: BenchMeshData,
    vertices: VertexBuffer,
    indices: IndexBuffer,
  ): Int {
    val entity = EntityManager.get().create()
    try {
      RenderableManager.Builder(1)
        .boundingBox(Box(0f, 1.8f, -0.2f, 5.2f, 2.2f, 5.2f))
        .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vertices, indices, 0, mesh.indices.size)
        .material(0, if (workload == BenchWorkload.B) checkNotNull(texturedMaterialInstance) else materialInstance)
        .build(engine, entity)
      scene.addEntity(entity)
      return entity
    } catch (failure: Throwable) {
      engine.destroyEntity(entity)
      EntityManager.get().destroy(entity)
      throw failure
    }
  }

  private fun destroyRenderable(entity: Int) {
    if (entity == 0) return
    scene.remove(entity)
    engine.destroyEntity(entity)
    EntityManager.get().destroy(entity)
  }

  private fun rebuildGeometry() {
    val mesh = sceneModel.buildMesh(selectedId)
    var nextVertexBuffer: VertexBuffer? = null
    var nextIndexBuffer: IndexBuffer? = null
    var nextEntity = 0
    try {
      // Build the replacement completely before releasing the currently visible scene.
      val createdVertexBuffer = createVertexBuffer(mesh)
      nextVertexBuffer = createdVertexBuffer
      val createdIndexBuffer = createIndexBuffer(mesh)
      nextIndexBuffer = createdIndexBuffer
      nextEntity = createRenderable(mesh, createdVertexBuffer, createdIndexBuffer)
    } catch (failure: Throwable) {
      if (nextEntity != 0) destroyRenderable(nextEntity)
      nextIndexBuffer?.let { engine.destroyIndexBuffer(it) }
      nextVertexBuffer?.let { engine.destroyVertexBuffer(it) }
      throw failure
    }

    val replacementVertexBuffer = checkNotNull(nextVertexBuffer)
    val replacementIndexBuffer = checkNotNull(nextIndexBuffer)
    val previousEntity = renderableEntity
    val previousVertexBuffer = vertexBuffer
    val previousIndexBuffer = indexBuffer
    vertexBuffer = replacementVertexBuffer
    indexBuffer = replacementIndexBuffer
    renderableEntity = nextEntity

    destroyRenderable(previousEntity)
    engine.destroyVertexBuffer(previousVertexBuffer)
    engine.destroyIndexBuffer(previousIndexBuffer)
  }

  private fun updateViewport(width: Int, height: Int) {
    viewportWidth = width.coerceAtLeast(1)
    viewportHeight = height.coerceAtLeast(1)
    filamentView.viewport = Viewport(0, 0, viewportWidth, viewportHeight)
    camera.setProjection(58.0, viewportWidth.toDouble() / viewportHeight.toDouble(), 0.1, 60.0)
    updateCamera()
  }

  private fun updateCamera() {
    val p = cameraRig.lookAtParams()
    camera.lookAt(
      p[0].toDouble(), p[1].toDouble(), p[2].toDouble(),
      p[3].toDouble(), p[4].toDouble(), p[5].toDouble(),
      p[6].toDouble(), p[7].toDouble(), p[8].toDouble(),
    )
  }

  private fun renderFrame(frameTimeNanos: Long) {
    val chain = swapChain
    if (chain != null && uiHelper.isReadyToRender) {
      // Include beginFrame, camera setup, render submission, and endFrame in the CPU window.
      val submitStartNs = System.nanoTime()
      if (filamentRenderer.beginFrame(chain, frameTimeNanos)) {
        val seconds = frameTimeNanos / 1_000_000_000.0
        val pulse = if (animating) (0.96 + 0.04 * sin(seconds * 1.8)).toFloat() else 1f
        if (workload == BenchWorkload.B) {
          checkNotNull(texturedMaterialInstance).setParameter("pulse", pulse)
        } else {
          materialInstance.setParameter("pulse", pulse)
        }
        updateCamera()
        filamentRenderer.render(filamentView)
        filamentRenderer.endFrame()
        if (!hasFirstFrame) {
          firstFrameSubmitMs = (System.nanoTime() - createdAtNs) / 1_000_000f
          hasFirstFrame = true
        }
        collectGpuFrameTimesPeriodically()
        if (frameTimeNanos >= warmupUntilNs) {
          cpuSubmitTimes.add((System.nanoTime() - submitStartNs) / 1_000_000f)
        }
        recordFrame(frameTimeNanos)
      }
    }
    if (animating) requestFrame()
  }

  private fun resetFrameTiming(now: Long, active: Boolean, forceWarmup: Boolean = false) {
    lastFrameNs = now
    val warmup = active || forceWarmup
    warmupUntilNs = if (warmup) now + BENCH_WARMUP_DURATION_NS else 0L
    lastStatsNs = if (warmup) warmupUntilNs else now
    frameCount = 0
    frameTimeTotalMs = 0f
    frameTimes.clear()
    cpuSubmitTimes.clear()
    gpuFrameTimes.clear()
    frameInfoPollFrames = 0
  }
  private fun collectGpuFrameTimesPeriodically() {
    frameInfoPollFrames++
    if (frameInfoPollFrames < 4) return
    frameInfoPollFrames = 0

    // Filament exposes GPU frame durations asynchronously through a bounded history.
    // PENDING/INVALID entries are skipped; this path never waits for the GPU.
    val count = filamentRenderer.getFrameInfoHistory(frameInfoHistory)
      .coerceIn(0, frameInfoHistory.size)
    for (index in 0 until count) {
      val info = frameInfoHistory[index]
      if (info.frameId <= lastGpuFrameId) continue
      val durationNs = info.gpuFrameDuration
      if (durationNs > 0L) {
        gpuFrameTimes.add(durationNs / 1_000_000f)
        lastGpuFrameId = info.frameId
      }
    }
  }
  private fun recordFrame(now: Long) {
    if (now < warmupUntilNs) {
      lastFrameNs = now
      return
    }
    val dt = if (lastFrameNs == 0L || lastFrameNs < warmupUntilNs) 16f else ((now - lastFrameNs) / 1_000_000f).coerceAtLeast(0.1f)
    lastFrameNs = now
    frameTimes.add(dt)
    frameCount++
    frameTimeTotalMs += dt
    if (lastStatsNs == 0L) lastStatsNs = warmupUntilNs
    if (now - lastStatsNs >= 1_000_000_000L) {
      val fps = (frameCount * 1_000_000_000.0 / (now - lastStatsNs).coerceAtLeast(1L)).toInt()
      val timing = frameTimes.summary()
      val cpuTiming = cpuSubmitTimes.summary()
      val gpuTiming = gpuFrameTimes.summary()
      val process = telemetry.snapshot()
      onStats(
        BenchStats(
          fps = fps,
          frameMs = frameTimeTotalMs / frameCount.coerceAtLeast(1),
          p50FrameMs = timing.p50Ms,
          p95FrameMs = timing.p95Ms,
          p99FrameMs = timing.p99Ms,
          maxFrameMs = timing.maxMs,
          gpuFrameMs = gpuTiming.averageMs,
          p95GpuFrameMs = gpuTiming.p95Ms,
          maxGpuFrameMs = gpuTiming.maxMs,
          workload = if (workload == BenchWorkload.A) "A · untextured" else "B · atlas textured",
          firstFrameSubmitMs = firstFrameSubmitMs,
          javaHeapMb = process.javaHeapMb,
          nativeHeapMb = process.nativeHeapMb,
          thermalStatus = process.thermalStatus,
          gpuTimingSource = "Filament FrameInfo (backend-dependent)",
          cpuSubmitMs = cpuTiming.averageMs,
          p95CpuSubmitMs = cpuTiming.p95Ms,
          objects = sceneModel.objectCount(),
          cards = sceneModel.cardCount(),
          batches = 1,
        ),
      )
      frameCount = 0
      frameTimeTotalMs = 0f
      lastStatsNs = now
    }
  }
}
