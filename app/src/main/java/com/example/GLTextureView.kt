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
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Pure-SDK TextureView + EGL14 OpenGL ES 3.0 view.
 * Avoids SurfaceView / BLASTBufferQueue SurfaceSyncGroup timeouts on Android 14-16
 * while rendering directly into the window's hardware-accelerated DisplayList.
 */
class GLTextureView(
  context: Context,
  private val renderer: GLSurfaceView.Renderer,
) : TextureView(context), TextureView.SurfaceTextureListener {

  private val lock = ReentrantLock()
  private val condition = lock.newCondition()

  private var renderThread: GLRenderThread? = null
  private var hasSurface = false
  private var surfaceTexture: SurfaceTexture? = null
  private var surfaceWidth = 0
  private var surfaceHeight = 0
  private var sizeChanged = false
  private var paused = true
  private var shouldExit = false
  private var isPausedAck = true
  private var surfaceReleasedAck = true

  init {
    isOpaque = true
    surfaceTextureListener = this
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    lock.withLock {
      if (renderThread == null || !renderThread!!.isAlive) {
        shouldExit = false
        renderThread = GLRenderThread().apply { start() }
      }
    }
  }

  override fun onDetachedFromWindow() {
    val threadToJoin: GLRenderThread?
    lock.withLock {
      shouldExit = true
      hasSurface = false
      surfaceTexture = null
      condition.signalAll()
      threadToJoin = renderThread
      renderThread = null
    }
    if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
      runCatching { threadToJoin.join(500L) }
    }
    super.onDetachedFromWindow()
  }

  fun onResume() {
    lock.withLock {
      paused = false
      if (renderThread == null || !renderThread!!.isAlive) {
        shouldExit = false
        renderThread = GLRenderThread().apply { start() }
      }
      condition.signalAll()
    }
  }

  fun onPause() {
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
      surfaceReleasedAck = false
      condition.signalAll()
    }
  }

  override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
    lock.withLock {
      surfaceWidth = width
      surfaceHeight = height
      sizeChanged = true
      condition.signalAll()
    }
  }

  override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
    lock.withLock {
      hasSurface = false
      surfaceTexture = null
      condition.signalAll()
      val deadline = System.nanoTime() + 300_000_000L
      while (!shouldExit && !surfaceReleasedAck && renderThread?.isAlive == true) {
        val rem = deadline - System.nanoTime()
        if (rem <= 0L) break
        runCatching { condition.awaitNanos(rem) }
      }
    }
    return true
  }

  override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

  private inner class GLRenderThread : Thread("AtriumGLThread") {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null
    private var needSurfaceCreated = true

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
              if (!hasSurface && eglSurface != EGL14.EGL_NO_SURFACE) {
                shouldDestroySurface = true
                break
              }
              if (hasSurface && !paused && surfaceWidth > 0 && surfaceHeight > 0) {
                isPausedAck = false
                st = surfaceTexture
                w = surfaceWidth
                h = surfaceHeight
                needResize = sizeChanged
                sizeChanged = false
                break
              }
              if (paused) {
                isPausedAck = true
              }
              if (!hasSurface) {
                surfaceReleasedAck = true
              }
              condition.signalAll()
              runCatching { condition.await() }
            }
          }

          if (shouldDestroySurface) {
            destroySurface()
            lock.withLock {
              surfaceReleasedAck = true
              condition.signalAll()
            }
            continue
          }

          val activeTexture = st ?: continue

          if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglContext == EGL14.EGL_NO_CONTEXT) {
            if (!initEgl()) {
              sleepQuietly(32L)
              continue
            }
            needSurfaceCreated = true
          }

          if (eglSurface == EGL14.EGL_NO_SURFACE) {
            eglSurface = createWindowSurface(activeTexture)
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
              sleepQuietly(32L)
              continue
            }
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
              destroyEgl()
              sleepQuietly(32L)
              continue
            }
            needResize = true
          }

          if (needSurfaceCreated) {
            renderer.onSurfaceCreated(null, null)
            needSurfaceCreated = false
          }

          if (needResize) {
            renderer.onSurfaceChanged(null, w, h)
          }

          val frameStartNs = System.nanoTime()
          renderer.onDrawFrame(null)
          val swapped = EGL14.eglSwapBuffers(eglDisplay, eglSurface)
          if (!swapped) {
            val err = EGL14.eglGetError()
            if (err == EGL14.EGL_CONTEXT_LOST) {
              destroyEgl()
            } else {
              destroySurface()
            }
            continue
          }

          val elapsedMs = (System.nanoTime() - frameStartNs) / 1_000_000L
          if (elapsedMs < 16L) {
            sleepQuietly(16L - elapsedMs)
          }
        }
      } finally {
        destroyEgl()
        lock.withLock {
          isPausedAck = true
          surfaceReleasedAck = true
          condition.signalAll()
        }
      }
    }

    private fun initEgl(): Boolean {
      val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
      if (display == EGL14.EGL_NO_DISPLAY) return false
      val version = IntArray(2)
      if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false

      val config = chooseEglConfig(display) ?: return false
      var context = EGL14.eglCreateContext(
        display,
        config,
        EGL14.EGL_NO_CONTEXT,
        intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
        0,
      )
      if (context == EGL14.EGL_NO_CONTEXT) {
        context = EGL14.eglCreateContext(
          display,
          config,
          EGL14.EGL_NO_CONTEXT,
          intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
          0,
        )
      }
      if (context == EGL14.EGL_NO_CONTEXT) {
        Log.e(TAG, "Unable to create EGL context: ${EGL14.eglGetError()}")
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
        intArrayOf(
          EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
          EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
          EGL14.EGL_RED_SIZE, 8,
          EGL14.EGL_GREEN_SIZE, 8,
          EGL14.EGL_BLUE_SIZE, 8,
          EGL14.EGL_ALPHA_SIZE, 8,
          EGL14.EGL_DEPTH_SIZE, 16,
          EGL14.EGL_NONE,
        ),
        intArrayOf(
          EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
          EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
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
  }
}
