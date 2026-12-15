package com.example.atrium.bench

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.View

object RendererFactory {
  fun create(context: Context, onStats: (BenchStats) -> Unit): BenchRenderer =
    GlesBenchRenderer(context, onStats)
}

private class GlesBenchRenderer(
  context: Context,
  onStats: (BenchStats) -> Unit,
) : BenchRenderer {
  private val sceneRenderer = GlesSceneRenderer(onStats)
  private val glView: GLSurfaceView?
  private val textureView: BenchmarkTextureView?

  override val view: View

  init {
    if (BuildConfig.SURFACE == "textureview") {
      glView = null
      textureView = BenchmarkTextureView(context, sceneRenderer).apply {
        setActivityChecker { sceneRenderer.isAnimating }
      }
      view = textureView
    } else {
      textureView = null
      glView = GLSurfaceView(context).apply {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = false
        setRenderer(sceneRenderer)
        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
      }
      view = glView
    }
  }

  override fun onResume() {
    glView?.onResume()
    textureView?.onResume()
    requestFrame()
  }

  override fun onPause() {
    glView?.onPause()
    textureView?.onPause()
  }

  override fun release() = Unit

  override fun requestFrame() {
    glView?.requestRender()
    textureView?.requestWake()
  }

  override fun setAnimating(enabled: Boolean) {
    sceneRenderer.setAnimating(enabled)
    glView?.renderMode = if (enabled) GLSurfaceView.RENDERMODE_CONTINUOUSLY else GLSurfaceView.RENDERMODE_WHEN_DIRTY
    textureView?.requestWake()
    requestFrame()
  }

  override fun addCard(): Int {
    val count = sceneRenderer.addCard()
    requestFrame()
    return count
  }

  override fun look(deltaX: Float, deltaY: Float) {
    sceneRenderer.look(deltaX, deltaY)
    requestFrame()
  }

  override fun pick(x: Float, y: Float, width: Int, height: Int): String? {
    val result = sceneRenderer.pick(x, y, width, height)
    requestFrame()
    return result
  }

  override fun resetCamera() {
    sceneRenderer.resetCamera()
    requestFrame()
  }
}
