package com.example.atrium.bench

import android.view.View

data class BenchStats(
  val fps: Int = 0,
  val frameMs: Float = 0f,
  val objects: Int = 0,
  val cards: Int = 0,
  val drawCalls: Int = 0,
)

interface BenchRenderer {
  val view: View
  fun onResume()
  fun onPause()
  fun release()
  fun requestFrame()
  fun setAnimating(enabled: Boolean)
  fun addCard(): Int
  fun look(deltaX: Float, deltaY: Float)
  fun pick(x: Float, y: Float, width: Int, height: Int): String?
  fun resetCamera()
}
