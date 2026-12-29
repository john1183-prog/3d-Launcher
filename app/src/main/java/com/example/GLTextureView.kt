package com.example

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.TextureView
import androidx.annotation.Keep
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Pure-SDK TextureView + EGL14 OpenGL ES 3.0 view.
 * Avoids SurfaceView / BLASTBufferQueue SurfaceSyncGroup timeouts on Android 14-16
 * while rendering directly into the window's hardware-accelerated DisplayList.
 */
internal fun <T : Any> isCurrentSurfaceCallback(current: T?, callback: T): Boolean =
  current === callback

class GLTextureView(
  context: Context,
  private val renderer: GLSurfaceView.Renderer,
  private val onRendererUnavailable: (String) -> Unit = {},
  private val onGlContextCreated: () -> Unit = {},
) : TextureView(context), TextureView.SurfaceTextureListener {

  private val lock = ReentrantLock()
  private val condition = lock.newCondition()

  private var renderThread: GLRenderThread? = null
  private var isAttachedToWindow = false
  private var restartWhenThreadExits = false
  private var hasSurface = false
  private var surfaceTexture: SurfaceTexture? = null
  private var surfaceWidth = 0
  private var surfaceHeight = 0
  private var sizeChanged = false
  private var paused = true
  private var shouldExit = false
  private var isPausedAck = true
  // Surface ownership is tracked by identity, not a shared boolean: an old
  // render thread must never acknowledge a newer TextureView surface.
  private var renderThreadSurfaceTexture: SurfaceTexture? = null
  // GL must destroy the EGLSurface before any deferred SurfaceTexture is released.
  private var surfaceDestroyRequested = false
  private val deferredSurfaceTextureReleases = ArrayList<SurfaceTexture>()
  // Callbacks run only after this thread has destroyed its EGL context and stopped using renderer state.
  private val renderThreadExitCallbacks = ArrayList<() -> Unit>()

  @Volatile private var rendererUnavailable = false
  @get:Keep
  internal val isPermanentlyStopped: Boolean get() = rendererUnavailable
  @get:Keep
  internal val hasLiveRenderThread: Boolean get() = lock.withLock { renderThread?.isAlive == true }
  @get:Keep
  internal val presentedFrameCount: Long get() = framesPresented
  @Volatile private var framesPresented = 0L
  @Volatile private var powerSaveActive = false
  @Volatile private var thermalThrottled = false
  @Volatile private var reducedBackdrop = false
  @Volatile private var opaqueOverlayCovered = false
  @Volatile private var activityChecker: (() -> Boolean)? = null
  @Volatile private var qualityObservationListener: ((QualityObservation) -> Unit)? = null
  // Accessed only by GLRenderThread; bounded and allocation-light between windows.
  private val frameTimeQualityMonitor = FrameTimeQualityMonitor()
  private val qualityMonitorResetRequested = AtomicBoolean(true)
  private var wakeRequested = false
  private var warmupFramesRemaining = 4

  init {
    isOpaque = true
    surfaceTextureListener = this
  }

  fun setActivityChecker(checker: () -> Boolean) {
    activityChecker = checker
    requestWake()
  }

  fun setQualityObservationListener(listener: (QualityObservation) -> Unit) {
    qualityObservationListener = listener
  }

  fun setPowerSaveOrThermal(
    isPowerSave: Boolean,
    isThermalThrottled: Boolean,
    isReducedBackdrop: Boolean = this.reducedBackdrop,
  ) {
    val changed = powerSaveActive != isPowerSave ||
      thermalThrottled != isThermalThrottled ||
      reducedBackdrop != isReducedBackdrop
    powerSaveActive = isPowerSave
    thermalThrottled = isThermalThrottled
    reducedBackdrop = isReducedBackdrop
    if (changed) {
      requestWake()
    }
  }

  fun setOpaqueOverlayCover(covered: Boolean) {
    if (opaqueOverlayCovered != covered) {
      opaqueOverlayCovered = covered
      requestWake()
    }
  }

  fun requestWake() {
    if (rendererUnavailable) return
    lock.withLock {
      wakeRequested = true
      condition.signalAll()
    }
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    lock.withLock {
      isAttachedToWindow = true
      if (!rendererUnavailable) {
        if (renderThread == null || !renderThread!!.isAlive) {
          shouldExit = false
          restartWhenThreadExits = false
          renderThread = GLRenderThread().apply { start() }
        } else if (shouldExit) {
          // A previous thread may still be unwinding after the bounded detach join.
          // Let it start exactly one replacement after its EGL resources are gone.
          restartWhenThreadExits = true
        }
      }
    }
  }

  override fun onDetachedFromWindow() {
    val threadToJoin: GLRenderThread?
    lock.withLock {
      isAttachedToWindow = false
      shouldExit = true
      hasSurface = false
      surfaceTexture = null
      condition.signalAll()
      threadToJoin = renderThread
    }
    if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
      runCatching { threadToJoin.join(500L) }
    }
    super.onDetachedFromWindow()
  }

  /**
   * Permanently stops this view after a renderer failure or an intentional 2D fallback.
   * Visibility alone does not guarantee that a TextureView releases its SurfaceTexture.
   */
  @Keep
  fun stopRendering() {
    stopRenderingInternal(null)
  }

  /**
   * Permanently stops rendering and invokes [onRenderThreadStopped] only after EGL teardown.
   * If no render thread is alive, the callback runs immediately because no GL owner remains.
   */
  @Keep
  fun stopRenderingAndRun(onRenderThreadStopped: () -> Unit) {
    stopRenderingInternal(onRenderThreadStopped)
  }

  private fun stopRenderingInternal(onStopped: (() -> Unit)?) {
    var callbackNow: (() -> Unit)? = null
    lock.withLock {
      rendererUnavailable = true
      paused = true
      shouldExit = true
      hasSurface = false
      surfaceTexture = null
      if (onStopped != null) {
        if (renderThread?.isAlive == true) {
          renderThreadExitCallbacks.add(onStopped)
        } else {
          callbackNow = onStopped
        }
      }
      condition.signalAll()
    }
    callbackNow?.let { callback ->
      runCatching { callback() }
        .onFailure { Log.e(TAG, "Render-thread exit callback failed", it) }
    }
  }

  @Keep
  fun onResume() {
    if (rendererUnavailable) return
    qualityMonitorResetRequested.set(true)
    lock.withLock {
      paused = false
      wakeRequested = true
      warmupFramesRemaining = maxOf(warmupFramesRemaining, 3)
      if (!rendererUnavailable && (renderThread == null || !renderThread!!.isAlive)) {
        shouldExit = false
        renderThread = GLRenderThread().apply { start() }
      }
      condition.signalAll()
    }
  }

  fun onPause() {
    qualityMonitorResetRequested.set(true)
    lock.withLock {
      paused = true
      condition.signalAll()
      val deadline = System.nanoTime() + 300_000_000L
      while (!shouldExit && !isPausedAck && renderThread?.isAlive == true) {
        val rem = deadline - System.nanoTime()
        if (rem <= 0L) break
        runCatching { condition.awaitNanos(rem) }
      }
    }
  }

  override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
    lock.withLock {
      surfaceTexture = surface
      surfaceWidth = width
      surfaceHeight = height
      hasSurface = true
      sizeChanged = true
      warmupFramesRemaining = maxOf(warmupFramesRemaining, 4)
      wakeRequested = true
      condition.signalAll()
    }
  }

  override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
    lock.withLock {
      // TextureView can deliver a late callback for a surface being retired.
      // Never let its dimensions overwrite the replacement surface's viewport.
      if (!isCurrentSurfaceCallback(surfaceTexture, surface)) return
      surfaceWidth = width
      surfaceHeight = height
      sizeChanged = true
      warmupFramesRemaining = maxOf(warmupFramesRemaining, 3)
      wakeRequested = true
      condition.signalAll()
    }
  }

  override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
    lock.withLock {
      // A callback for an older surface must not clear a newer surface that has
      // already been delivered by TextureView.
      if (isCurrentSurfaceCallback(surfaceTexture, surface)) {
        hasSurface = false
        surfaceTexture = null
      }

      // If the GL thread never acquired this exact object, it cannot be using it.
      // Surface identity also prevents an older thread from acknowledging a newer one.
      if (!isCurrentSurfaceCallback(renderThreadSurfaceTexture, surface)) return true

      surfaceDestroyRequested = true
      condition.signalAll()
      val deadline = System.nanoTime() + 300_000_000L
      while (isCurrentSurfaceCallback(renderThreadSurfaceTexture, surface) && renderThread?.isAlive == true) {
        val rem = deadline - System.nanoTime()
        if (rem <= 0L) break
        runCatching { condition.awaitNanos(rem) }
      }

      // Returning false transfers release ownership to us until the GL thread has
      // destroyed the EGLSurface that references this exact SurfaceTexture.
      if (isCurrentSurfaceCallback(renderThreadSurfaceTexture, surface) && renderThread?.isAlive == true) {
        deferredSurfaceTextureReleases.add(surface)
        return false
      }
      return true
    }
  }

  private fun releaseDeferredSurfaceTexturesIfReady() {
    val surfaces = lock.withLock {
      if (deferredSurfaceTextureReleases.isEmpty()) {
        emptyList()
      } else {
        // A deferred older surface can be released while a newer surface is active.
        // Only the exact object currently owned by EGL must remain retained.
        val releasable = deferredSurfaceTextureReleases.filter {
          !isCurrentSurfaceCallback(renderThreadSurfaceTexture, it)
        }
        deferredSurfaceTextureReleases.removeAll(releasable.toSet())
        releasable
      }
    }
    surfaces.forEach { surface ->
      runCatching { surface.release() }
        .onFailure { Log.w(TAG, "Deferred SurfaceTexture release failed", it) }
    }
  }

  override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

  private inner class GLRenderThread : Thread("AtriumGLThread") {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null
    private var needSurfaceCreated = true
    private var consecutiveEglFailures = 0
    private var failureReported = false

    override fun run() {
      try {
        while (true) {
          var st: SurfaceTexture? = null
          var w = 0
          var h = 0
          var needResize = false
          var shouldDestroySurface = false

          lock.withLock {
            while (true) {
              if (shouldExit) {
                return
              }
              if (surfaceDestroyRequested && renderThreadSurfaceTexture != null) {
                shouldDestroySurface = true
                break
              }
              val canDrawNow = hasSurface && !paused && surfaceWidth > 0 && surfaceHeight > 0 &&
                (!opaqueOverlayCovered || sizeChanged || warmupFramesRemaining > 0)
              if (canDrawNow) {
                isPausedAck = false
                st = surfaceTexture
                renderThreadSurfaceTexture = st
                w = surfaceWidth
                h = surfaceHeight
                needResize = sizeChanged
                sizeChanged = false
                wakeRequested = false
                break
              }
              if (paused || opaqueOverlayCovered) {
                isPausedAck = paused
              }
              condition.signalAll()
              runCatching { condition.await() }
            }
          }

          if (shouldDestroySurface) {
            val destroyedTexture = lock.withLock { renderThreadSurfaceTexture }
            destroySurface()
            lock.withLock {
              if (destroyedTexture != null &&
                isCurrentSurfaceCallback(renderThreadSurfaceTexture, destroyedTexture)
              ) {
                renderThreadSurfaceTexture = null
              }
              surfaceDestroyRequested = false
              condition.signalAll()
            }
            releaseDeferredSurfaceTexturesIfReady()
            continue
          }

          val activeTexture = st ?: continue

          if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglContext == EGL14.EGL_NO_CONTEXT) {
            if (!initEgl()) {
              val error = EGL14.eglGetError()
              consecutiveEglFailures++
              if (consecutiveEglFailures >= MAX_EGL_RECOVERY_FAILURES) {
                reportRendererUnavailable("OpenGL ES 3.0 could not be initialized after $consecutiveEglFailures attempts (EGL error $error).")
                return
              }
              sleepQuietly(EGL_RETRY_DELAY_MS)
              continue
            }
            needSurfaceCreated = true
          }

          if (eglSurface == EGL14.EGL_NO_SURFACE) {
            eglSurface = createWindowSurface(activeTexture)
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
              val error = EGL14.eglGetError()
              consecutiveEglFailures++
              if (consecutiveEglFailures >= MAX_EGL_RECOVERY_FAILURES) {
                reportRendererUnavailable("The launcher could not create its OpenGL display surface after $consecutiveEglFailures attempts (EGL error $error).")
                return
              }
              sleepQuietly(EGL_RETRY_DELAY_MS)
              continue
            }
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
              val error = EGL14.eglGetError()
              consecutiveEglFailures++
              destroyEgl()
              if (consecutiveEglFailures >= MAX_EGL_RECOVERY_FAILURES) {
                reportRendererUnavailable("The OpenGL display context could not be activated after $consecutiveEglFailures attempts (EGL error $error).")
                return
              }
              sleepQuietly(EGL_RETRY_DELAY_MS)
              continue
            }
            needResize = true
          }

          if (needSurfaceCreated) {
            frameTimeQualityMonitor.reset()
            qualityMonitorResetRequested.set(false)
            renderer.onSurfaceCreated(null, null)
            needSurfaceCreated = false
            onGlContextCreated()
          }

          if (needResize) {
            renderer.onSurfaceChanged(null, w, h)
          }

          val frameStartNs = System.nanoTime()
          renderer.onDrawFrame(null)
          val swapped = EGL14.eglSwapBuffers(eglDisplay, eglSurface)
          if (!swapped) {
            val error = EGL14.eglGetError()
            consecutiveEglFailures++
            if (error == EGL14.EGL_CONTEXT_LOST) {
              destroyEgl()
            } else {
              destroySurface()
            }
            if (consecutiveEglFailures >= MAX_EGL_RECOVERY_FAILURES) {
              reportRendererUnavailable("OpenGL could not present a frame after $consecutiveEglFailures recovery attempts (EGL error $error).")
              return
            }
            sleepQuietly(EGL_RETRY_DELAY_MS)
            continue
          }
          consecutiveEglFailures = 0
          // Count only frames successfully handed to EGL's window surface.
          // Lifecycle tests use this as a readiness signal, not thread existence.
          framesPresented++

          val isWarmup = lock.withLock {
            if (warmupFramesRemaining > 0) {
              warmupFramesRemaining--
              true
            } else {
              false
            }
          }

          val renderAndPresentMs = (System.nanoTime() - frameStartNs) / 1_000_000f
          if (qualityMonitorResetRequested.getAndSet(false)) {
            frameTimeQualityMonitor.reset()
          }
          if (!isWarmup) {
            frameTimeQualityMonitor.recordFrame(renderAndPresentMs)?.let { observation ->
              qualityObservationListener?.let { listener ->
                post { listener(observation) }
              }
            }
          }
          val elapsedMs = renderAndPresentMs.toLong()
          val animating = isWarmup || (activityChecker?.invoke() ?: true)
          val decision = GLFramePacer.decide(
            isAnimating = animating,
            isPowerSave = powerSaveActive,
            isThermalThrottled = thermalThrottled,
            isReducedBackdrop = reducedBackdrop,
            isOpaqueCovered = opaqueOverlayCovered,
          )

          when (decision.action) {
            FramePacingAction.SLEEP_INDEFINITE -> awaitConditionSleep(-1L)
            FramePacingAction.ACTIVE_INTERVAL_MS -> {
              val remaining = decision.delayMs - elapsedMs
              if (remaining > 0L) {
                awaitConditionSleep(remaining)
              }
            }
          }
        }
      } catch (error: Exception) {
        Log.e(TAG, "Renderer stopped after an unrecoverable failure", error)
        reportRendererUnavailable("The 3D renderer stopped unexpectedly: ${error.message ?: error.javaClass.simpleName}.")
      } finally {
        destroyEgl()
        lock.withLock {
          isPausedAck = true
          // destroyEgl() above released every EGL reference owned by this thread.
          // A replacement surface may already be waiting for the next thread.
          renderThreadSurfaceTexture = null
          surfaceDestroyRequested = false
          condition.signalAll()
        }
        releaseDeferredSurfaceTexturesIfReady()
        val exitCallbacks = lock.withLock {
          if (restartWhenThreadExits && isAttachedToWindow && !rendererUnavailable) {
            restartWhenThreadExits = false
            shouldExit = false
            GLRenderThread().also {
              renderThread = it
              it.start()
            }
            emptyList()
          } else {
            if ((!isAttachedToWindow || rendererUnavailable) && renderThread === this) {
              renderThread = null
            }
            if (rendererUnavailable) {
              renderThreadExitCallbacks.toList().also { renderThreadExitCallbacks.clear() }
            } else {
              emptyList()
            }
          }
        }
        exitCallbacks.forEach { callback ->
          runCatching { callback() }
            .onFailure { Log.e(TAG, "Render-thread exit callback failed", it) }
        }
      }
    }

    private fun awaitConditionSleep(ms: Long) {
      lock.withLock {
        if (shouldExit || paused || !hasSurface || wakeRequested || sizeChanged) return
        if (ms < 0L) {
          while (!shouldExit && !paused && hasSurface && !wakeRequested && !sizeChanged) {
            val stillAnimating = activityChecker?.invoke() == true
            if (stillAnimating && !opaqueOverlayCovered) break
            runCatching { condition.await() }
          }
        } else {
          var remainingNs = ms * 1_000_000L
          while (remainingNs > 0L && !shouldExit && !paused && hasSurface && !wakeRequested && !sizeChanged) {
            remainingNs = runCatching { condition.awaitNanos(remainingNs) }.getOrDefault(0L)
          }
        }
      }
    }

    private fun initEgl(): Boolean {
      val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
      if (display == EGL14.EGL_NO_DISPLAY) return false
      val version = IntArray(2)
      if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
        // eglGetDisplay can return a handle even when initialization fails.
        // Release that handle before retrying so repeated recovery attempts do not
        // accumulate uninitialized display references.
        EGL14.eglTerminate(display)
        return false
      }

      val config = chooseEglConfig(display)
      if (config == null) {
        EGL14.eglTerminate(display)
        return false
      }
      val context = EGL14.eglCreateContext(
        display,
        config,
        EGL14.EGL_NO_CONTEXT,
        intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
        0,
      )
      if (context == EGL14.EGL_NO_CONTEXT) {
        val error = EGL14.eglGetError()
        Log.e(TAG, "Unable to create OpenGL ES 3.0 EGL context: $error")
        EGL14.eglTerminate(display)
        return false
      }

      eglDisplay = display
      eglConfig = config
      eglContext = context
      return true
    }

    private fun chooseEglConfig(display: EGLDisplay): EGLConfig? {
      val attribsList = listOf(
        intArrayOf(
          EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
          EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
          EGL14.EGL_RED_SIZE, 8,
          EGL14.EGL_GREEN_SIZE, 8,
          EGL14.EGL_BLUE_SIZE, 8,
          EGL14.EGL_ALPHA_SIZE, 8,
          EGL14.EGL_DEPTH_SIZE, 16,
          EGL14.EGL_NONE,
        ),
      )

      val configs = arrayOfNulls<EGLConfig>(1)
      val numConfigs = IntArray(1)
      for (attribs in attribsList) {
        if (EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) &&
          numConfigs[0] > 0 && configs[0] != null
        ) {
          return configs[0]
        }
      }
      return null
    }

    private fun createWindowSurface(st: SurfaceTexture): EGLSurface {
      val cfg = eglConfig ?: return EGL14.EGL_NO_SURFACE
      return runCatching {
        EGL14.eglCreateWindowSurface(
          eglDisplay,
          cfg,
          st,
          intArrayOf(EGL14.EGL_NONE),
          0,
        )
      }.getOrDefault(EGL14.EGL_NO_SURFACE)
    }

    private fun reportRendererUnavailable(reason: String) {
      if (failureReported) return
      failureReported = true
      rendererUnavailable = true
      Log.e(TAG, reason)
      lock.withLock {
        shouldExit = true
        hasSurface = false
        condition.signalAll()
      }
      post { onRendererUnavailable(reason) }
    }

    private fun destroySurface() {
      if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglSurface != EGL14.EGL_NO_SURFACE) {
        EGL14.eglMakeCurrent(
          eglDisplay,
          EGL14.EGL_NO_SURFACE,
          EGL14.EGL_NO_SURFACE,
          EGL14.EGL_NO_CONTEXT,
        )
        EGL14.eglDestroySurface(eglDisplay, eglSurface)
      }
      eglSurface = EGL14.EGL_NO_SURFACE
    }

    private fun destroyEgl() {
      destroySurface()
      if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
        if (eglContext != EGL14.EGL_NO_CONTEXT) {
          EGL14.eglDestroyContext(eglDisplay, eglContext)
        }
        EGL14.eglTerminate(eglDisplay)
      }
      eglContext = EGL14.EGL_NO_CONTEXT
      eglDisplay = EGL14.EGL_NO_DISPLAY
      eglConfig = null
      needSurfaceCreated = true
    }

    private fun sleepQuietly(ms: Long) {
      if (ms <= 0L) return
      try {
        sleep(ms)
      } catch (_: InterruptedException) {
      }
    }
  }

  companion object {
    private const val TAG = "GLTextureView"
    private const val EGL_OPENGL_ES3_BIT = 0x0040
    private const val MAX_EGL_RECOVERY_FAILURES = 3
    private const val EGL_RETRY_DELAY_MS = 250L
  }
}

enum class FramePacingAction {
  SLEEP_INDEFINITE,
  ACTIVE_INTERVAL_MS,
}

data class FramePacingDecision(
  val action: FramePacingAction,
  val delayMs: Long,
)

object GLFramePacer {
  fun decide(
    isAnimating: Boolean,
    isPowerSave: Boolean,
    isThermalThrottled: Boolean,
    isReducedBackdrop: Boolean,
    isOpaqueCovered: Boolean,
  ): FramePacingDecision {
    if (isOpaqueCovered) {
      return FramePacingDecision(FramePacingAction.SLEEP_INDEFINITE, -1L)
    }
    if (!isAnimating) {
      return FramePacingDecision(FramePacingAction.SLEEP_INDEFINITE, -1L)
    }
    val intervalMs = if (isPowerSave || isThermalThrottled || isReducedBackdrop) 33L else 16L
    return FramePacingDecision(FramePacingAction.ACTIVE_INTERVAL_MS, intervalMs)
  }
}
