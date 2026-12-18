package com.example.atrium.bench

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

class GlesSceneRenderer(
  context: Context,
  private val onStats: (BenchStats) -> Unit,
) : GLSurfaceView.Renderer {
  private val telemetry = BenchTelemetry(context)
  private val createdAtNs = System.nanoTime()
  private var firstFrameSubmitMs = 0f
  private var hasFirstFrame = false
  private val scene = BenchScene()
  private val camera = BenchCamera()
  @Volatile var isAnimating = false
    private set
  private var width = 1
  private var height = 1
  private var program = 0
  private var texturedProgram = 0
  private var atlasTexture = 0
  @Volatile private var workload = BenchWorkload.A
  private var texturedMvpLocation = -1
  private var texturedTimeLocation = -1
  private var texturedAnimationLocation = -1
  private var texturedAtlasLocation = -1
  private var mvpLocation = -1
  private var timeLocation = -1
  private var animationLocation = -1
  private var vertexBufferId = 0
  private var indexBufferId = 0
  private var indexCount = 0
  private var sceneVersion = -1
  private var selectedId = -1
  private var lastStatsNs = 0L
  @Volatile private var resetFrameTimingRequested = false
  @Volatile private var forceWarmupRequested = false
  private var lastFrameNs = 0L
  private var frameCount = 0
  private var frameTimeTotalMs = 0f
  private val frameTimes = FrameTimeWindow()
  private val cpuSubmitTimes = FrameTimeWindow()
  private val gpuFrameTimes = FrameTimeWindow()
  private val gpuQueries = IntArray(GPU_QUERY_COUNT)
  private val gpuQueryPending = BooleanArray(GPU_QUERY_COUNT)
  private val gpuQueryAvailable = IntArray(1)
  private val gpuQueryResult = IntArray(1)
  private val gpuDisjoint = IntArray(1)
  private var gpuTimerSupported = false
  private var gpuQueryWriteIndex = 0
  private var startNs = 0L
  private var warmupUntilNs = 0L
  private val mvp = FloatArray(16)
  private var lastMesh: BenchMeshData? = null

  override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
    program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    texturedProgram = 0
    atlasTexture = 0
    mvpLocation = GLES30.glGetUniformLocation(program, "uMvp")
    timeLocation = GLES30.glGetUniformLocation(program, "uTime")
    animationLocation = GLES30.glGetUniformLocation(program, "uPulseEnabled")
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glDisable(GLES30.GL_CULL_FACE)
    GLES30.glClearColor(0.025f, 0.035f, 0.045f, 1f)
    initializeGpuTimerQueries()
    // onSurfaceCreated runs for a newly created EGL context. Buffer names from
    // the previous context are invalid and may be reused by glGenBuffers here;
    // clear the stale names so rebuildMesh cannot delete its new allocations.
    vertexBufferId = 0
    indexBufferId = 0
    indexCount = 0
    lastMesh = null
    sceneVersion = -1
    startNs = System.nanoTime()
    warmupUntilNs = startNs + BENCH_WARMUP_DURATION_NS
    lastStatsNs = warmupUntilNs
    lastFrameNs = startNs
    frameCount = 0
    frameTimeTotalMs = 0f
    frameTimes.clear()
    cpuSubmitTimes.clear()
    rebuildMesh()
  }

  override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, w: Int, h: Int) {
    width = w.coerceAtLeast(1)
    height = h.coerceAtLeast(1)
    GLES30.glViewport(0, 0, width, height)
  }

  override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
    val now = System.nanoTime()
    if (resetFrameTimingRequested) resetFrameTiming(now, forceWarmupRequested)
    val dtMs = if (lastFrameNs == 0L || lastFrameNs < warmupUntilNs) 16f else ((now - lastFrameNs) / 1_000_000f).coerceAtLeast(0.1f)
    lastFrameNs = now
    if (scene.version != sceneVersion) rebuildMesh()

    // Include camera matrix generation in the CPU frame-submission window, matching Filament.
    val submitStartNs = System.nanoTime()
    pollGpuTimerQueries()
    val vp = camera.viewProjection(width, height)
    System.arraycopy(vp, 0, mvp, 0, 16)
    // Start immediately before GPU work; keep CPU-side camera math outside the query.
    val gpuQuerySlot = beginGpuTimerQuery(now >= warmupUntilNs)
    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    val useTexture = workload == BenchWorkload.B
    if (useTexture) {
      ensureTexturedProgram()
      if (atlasTexture == 0) createAtlasTexture()
    } else {
      // Keep Workload A free of Workload B GPU allocations during baseline measurements.
      if (atlasTexture != 0) {
        GLES30.glDeleteTextures(1, intArrayOf(atlasTexture), 0)
        atlasTexture = 0
      }
      if (texturedProgram != 0) {
        GLES30.glDeleteProgram(texturedProgram)
        texturedProgram = 0
      }
    }
    val activeProgram = if (useTexture) texturedProgram else program
    GLES30.glUseProgram(activeProgram)
    if (useTexture) {
      GLES30.glUniformMatrix4fv(texturedMvpLocation, 1, false, mvp, 0)
      GLES30.glUniform1f(texturedTimeLocation, (now - startNs) / 1_000_000_000f)
      GLES30.glUniform1f(texturedAnimationLocation, if (isAnimating) 1f else 0f)
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlasTexture)
      GLES30.glUniform1i(texturedAtlasLocation, 0)
    } else {
      GLES30.glUniformMatrix4fv(mvpLocation, 1, false, mvp, 0)
      GLES30.glUniform1f(timeLocation, (now - startNs) / 1_000_000_000f)
      GLES30.glUniform1f(animationLocation, if (isAnimating) 1f else 0f)
    }

    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vertexBufferId)
    val stride = 9 * 4
    GLES30.glEnableVertexAttribArray(0)
    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
    if (useTexture) {
      GLES30.glDisableVertexAttribArray(2)
      GLES30.glEnableVertexAttribArray(1)
      GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, 7 * 4)
    } else {
      GLES30.glEnableVertexAttribArray(2)
      GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 3 * 4)
      GLES30.glDisableVertexAttribArray(1)
    }
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, indexBufferId)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    endGpuTimerQuery(gpuQuerySlot)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    val frameSubmitNs = System.nanoTime()
    val cpuSubmitMs = (frameSubmitNs - submitStartNs) / 1_000_000f
    if (!hasFirstFrame) {
      firstFrameSubmitMs = (frameSubmitNs - createdAtNs) / 1_000_000f
      hasFirstFrame = true
    }

    if (now >= warmupUntilNs) {
      frameTimes.add(dtMs)
      cpuSubmitTimes.add(cpuSubmitMs)
      frameCount++
      frameTimeTotalMs += dtMs
    }
    if (now >= warmupUntilNs && now - lastStatsNs >= 1_000_000_000L) {
      val elapsed = (now - lastStatsNs).coerceAtLeast(1L)
      val fps = (frameCount * 1_000_000_000.0 / elapsed).toInt()
      val mesh = lastMesh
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
          gpuTimingSource = if (gpuTimerSupported) EXT_DISJOINT_TIMER_QUERY else "unavailable: extension absent",
          cpuSubmitMs = cpuTiming.averageMs,
          p95CpuSubmitMs = cpuTiming.p95Ms,
          objects = mesh?.objects?.size ?: 0,
          cards = mesh?.cardCount ?: 0,
          batches = if (indexCount > 0) 1 else 0,
        ),
      )
      frameCount = 0
      frameTimeTotalMs = 0f
      lastStatsNs = now
    }
  }

  fun setWorkload(next: BenchWorkload) {
    if (workload == next) return
    workload = next
    forceWarmupRequested = true
    resetFrameTimingRequested = true
  }

  fun setAnimating(enabled: Boolean) {
    if (isAnimating == enabled) return
    isAnimating = enabled
    resetFrameTimingRequested = true
  }

  fun addCard(): Int {
    val count = scene.addCard()
    return count
  }

  fun look(dx: Float, dy: Float) = camera.look(dx, dy)

  fun pick(x: Float, y: Float, viewWidth: Int, viewHeight: Int): String? {
    val hit = camera.pick(scene.snapshot(), x, y, viewWidth, viewHeight) ?: return null
    selectedId = hit.id
    sceneVersion = -1
    return hit.label
  }

  fun resetCamera() = camera.reset()

  private fun resetFrameTiming(now: Long, forceWarmup: Boolean = false) {
    resetFrameTimingRequested = false
    forceWarmupRequested = false
    lastFrameNs = now
    val warmup = isAnimating || forceWarmup
    warmupUntilNs = if (warmup) now + BENCH_WARMUP_DURATION_NS else 0L
    lastStatsNs = if (warmup) warmupUntilNs else now
    frameCount = 0
    frameTimeTotalMs = 0f
    frameTimes.clear()
    cpuSubmitTimes.clear()
    gpuFrameTimes.clear()
    gpuQueryPending.fill(false)
  }

  private fun initializeGpuTimerQueries() {
    gpuQueries.fill(0)
    gpuQueryPending.fill(false)
    gpuQueryWriteIndex = 0
    gpuFrameTimes.clear()
    val extensions = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty()
    gpuTimerSupported = extensions.split(' ').any { it == EXT_DISJOINT_TIMER_QUERY }
    if (!gpuTimerSupported) return
    GLES30.glGenQueries(GPU_QUERY_COUNT, gpuQueries, 0)
    if (gpuQueries.any { it == 0 }) {
      gpuTimerSupported = false
      gpuQueries.fill(0)
    }
  }

  private fun beginGpuTimerQuery(enabled: Boolean): Int {
    if (!enabled || !gpuTimerSupported) return -1
    val slot = gpuQueryWriteIndex
    if (gpuQueryPending[slot]) return -1
    GLES30.glBeginQuery(GL_TIME_ELAPSED_EXT, gpuQueries[slot])
    return slot
  }

  private fun endGpuTimerQuery(slot: Int) {
    if (slot < 0) return
    GLES30.glEndQuery(GL_TIME_ELAPSED_EXT)
    gpuQueryPending[slot] = true
    gpuQueryWriteIndex = (slot + 1) % GPU_QUERY_COUNT
  }

  private fun pollGpuTimerQueries() {
    if (!gpuTimerSupported) return
    GLES30.glGetIntegerv(GL_GPU_DISJOINT_EXT, gpuDisjoint, 0)
    if (gpuDisjoint[0] != 0) {
      gpuQueryPending.fill(false)
      gpuFrameTimes.clear()
      return
    }
    for (index in gpuQueries.indices) {
      if (!gpuQueryPending[index]) continue
      GLES30.glGetQueryObjectuiv(gpuQueries[index], GL_QUERY_RESULT_AVAILABLE, gpuQueryAvailable, 0)
      if (gpuQueryAvailable[0] == 0) continue
      GLES30.glGetQueryObjectuiv(gpuQueries[index], GL_QUERY_RESULT, gpuQueryResult, 0)
      val elapsedNs = gpuQueryResult[0].toLong() and 0xFFFF_FFFFL
      if (elapsedNs > 0L) gpuFrameTimes.add(elapsedNs / 1_000_000f)
      gpuQueryPending[index] = false
    }
  }
  private fun ensureTexturedProgram() {
    if (texturedProgram != 0) return
    texturedProgram = createProgram(TEXTURED_VERTEX_SHADER, TEXTURED_FRAGMENT_SHADER)
    texturedMvpLocation = GLES30.glGetUniformLocation(texturedProgram, "uMvp")
    texturedTimeLocation = GLES30.glGetUniformLocation(texturedProgram, "uTime")
    texturedAnimationLocation = GLES30.glGetUniformLocation(texturedProgram, "uPulseEnabled")
    texturedAtlasLocation = GLES30.glGetUniformLocation(texturedProgram, "uAtlas")
  }

  private fun createAtlasTexture() {
    val pixels = ProceduralAtlas.generateRgba()
    val buffer = ByteBuffer.allocateDirect(pixels.size).order(ByteOrder.nativeOrder())
    buffer.put(pixels).position(0)
    val ids = IntArray(1)
    GLES30.glGenTextures(1, ids, 0)
    check(ids[0] != 0) { "GLES failed to allocate atlas texture" }
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
    GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, ProceduralAtlas.WIDTH, ProceduralAtlas.HEIGHT, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
    val error = GLES30.glGetError()
    if (error != GLES30.GL_NO_ERROR) {
      GLES30.glDeleteTextures(1, ids, 0)
      throw IllegalStateException("GLES atlas upload failed (0x${error.toString(16)})")
    }
    atlasTexture = ids[0]
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
  }

  private fun rebuildMesh() {
    val mesh = scene.buildMesh(selectedId)
    val vertexBytes = ByteBuffer.allocateDirect(mesh.vertices.size * 4).order(ByteOrder.nativeOrder())
    val vertexFloats: FloatBuffer = vertexBytes.asFloatBuffer()
    vertexFloats.put(mesh.vertices).position(0)
    val indexBytes = ByteBuffer.allocateDirect(mesh.indices.size * 2).order(ByteOrder.nativeOrder())
    val indexShorts: ShortBuffer = indexBytes.asShortBuffer()
    indexShorts.put(mesh.indices).position(0)

    val replacement = IntArray(2)
    GLES30.glGenBuffers(2, replacement, 0)
    val nextVertexBufferId = replacement[0]
    val nextIndexBufferId = replacement[1]
    try {
      check(nextVertexBufferId != 0 && nextIndexBufferId != 0) {
        "GLES failed to allocate benchmark buffers"
      }
      // Clear pre-existing errors so this transaction reports only its own GL failures.
      while (GLES30.glGetError() != GLES30.GL_NO_ERROR) Unit
      GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, nextVertexBufferId)
      GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.vertices.size * 4, vertexFloats, GLES30.GL_STATIC_DRAW)
      checkGlError("upload benchmark vertices")
      GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, nextIndexBufferId)
      GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 2, indexShorts, GLES30.GL_STATIC_DRAW)
      checkGlError("upload benchmark indices")
    } catch (failure: Throwable) {
      GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
      GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
      if (nextVertexBufferId != 0) GLES30.glDeleteBuffers(1, intArrayOf(nextVertexBufferId), 0)
      if (nextIndexBufferId != 0) GLES30.glDeleteBuffers(1, intArrayOf(nextIndexBufferId), 0)
      throw failure
    }

    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    val previousVertexBufferId = vertexBufferId
    val previousIndexBufferId = indexBufferId
    vertexBufferId = nextVertexBufferId
    indexBufferId = nextIndexBufferId
    indexCount = mesh.indices.size
    sceneVersion = scene.version
    lastMesh = mesh
    if (previousVertexBufferId != 0) GLES30.glDeleteBuffers(1, intArrayOf(previousVertexBufferId), 0)
    if (previousIndexBufferId != 0) GLES30.glDeleteBuffers(1, intArrayOf(previousIndexBufferId), 0)
  }

  private fun checkGlError(operation: String) {
    val error = GLES30.glGetError()
    check(error == GLES30.GL_NO_ERROR) {
      "GLES failed to $operation (0x${error.toString(16)})"
    }
  }

  private fun createProgram(vertexSource: String, fragmentSource: String): Int {
    var vertexShader = 0
    var fragmentShader = 0
    var linkedProgram = 0
    try {
      vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
      fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
      linkedProgram = GLES30.glCreateProgram()
      check(linkedProgram != 0) { "GLES failed to allocate benchmark program" }
      GLES30.glAttachShader(linkedProgram, vertexShader)
      GLES30.glAttachShader(linkedProgram, fragmentShader)
      GLES30.glLinkProgram(linkedProgram)
      val status = IntArray(1)
      GLES30.glGetProgramiv(linkedProgram, GLES30.GL_LINK_STATUS, status, 0)
      check(status[0] != 0) {
        "GLES program link failed: ${GLES30.glGetProgramInfoLog(linkedProgram)}"
      }
      return linkedProgram
    } catch (failure: Throwable) {
      if (linkedProgram != 0) GLES30.glDeleteProgram(linkedProgram)
      throw failure
    } finally {
      if (vertexShader != 0) GLES30.glDeleteShader(vertexShader)
      if (fragmentShader != 0) GLES30.glDeleteShader(fragmentShader)
    }
  }

  private fun compileShader(type: Int, source: String): Int {
    val shader = GLES30.glCreateShader(type)
    check(shader != 0) { "GLES failed to allocate benchmark shader" }
    try {
      GLES30.glShaderSource(shader, source)
      GLES30.glCompileShader(shader)
      val status = IntArray(1)
      GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
      check(status[0] != 0) {
        "GLES shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}"
      }
      return shader
    } catch (failure: Throwable) {
      GLES30.glDeleteShader(shader)
      throw failure
    }
  }

  companion object {
    private const val GPU_QUERY_COUNT = 4
    private const val EXT_DISJOINT_TIMER_QUERY = "GL_EXT_disjoint_timer_query"
    private const val GL_TIME_ELAPSED_EXT = 0x88BF
    private const val GL_QUERY_RESULT = 0x8866
    private const val GL_QUERY_RESULT_AVAILABLE = 0x8867
    private const val GL_GPU_DISJOINT_EXT = 0x8FBB
    private const val TEXTURED_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec2 aUv;
uniform mat4 uMvp;
out vec2 vUv;
void main() {
  vUv = aUv;
  gl_Position = uMvp * vec4(aPosition, 1.0);
}
"""
    private const val TEXTURED_FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uAtlas;
uniform float uTime;
uniform float uPulseEnabled;
out vec4 fragColor;
void main() {
  float pulse = uPulseEnabled > 0.5 ? (0.96 + 0.04 * sin(uTime * 1.8)) : 1.0;
  fragColor = vec4(texture(uAtlas, vUv).rgb * pulse, 1.0);
}
"""
    private const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 2) in vec4 aColor;
uniform mat4 uMvp;
out vec4 vColor;
void main() {
  vColor = aColor;
  gl_Position = uMvp * vec4(aPosition, 1.0);
}
"""
    private const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec4 vColor;
uniform float uTime;
uniform float uPulseEnabled;
out vec4 fragColor;
void main() {
  float pulse = uPulseEnabled > 0.5 ? (0.96 + 0.04 * sin(uTime * 1.8)) : 1.0;
  fragColor = vec4(vColor.rgb * pulse, vColor.a);
}
"""
  }
}
