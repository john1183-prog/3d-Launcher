package com.example.atrium.bench

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import kotlin.math.hypot

class MainActivity : ComponentActivity() {
  private lateinit var renderer: BenchRenderer
  private val mainHandler = Handler(Looper.getMainLooper())
  private lateinit var telemetry: BenchTelemetry
  private var stats by mutableStateOf(BenchStats())
  private var selected by mutableStateOf("Drag to look • tap a station or wall card")
  private var animating by mutableStateOf(false)
  private var workload by mutableStateOf(BenchWorkload.A)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.statusBarColor = android.graphics.Color.rgb(15, 22, 28)
    window.navigationBarColor = android.graphics.Color.rgb(15, 22, 28)

    telemetry = BenchTelemetry(this)
    renderer = RendererFactory.create(this) { next ->
      mainHandler.post {
        val process = telemetry.snapshot()
        stats = next.copy(
          totalPssMb = process.totalPssMb,
          nativePssMb = process.nativePssMb,
          javaHeapMb = process.javaHeapMb,
          nativeHeapMb = process.nativeHeapMb,
          thermalStatus = process.thermalStatus,
        )
      }
    }

    val root = FrameLayout(this)
    root.addView(
      renderer.view,
      FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT,
      ),
    )

    val overlay = ComposeView(this).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        BenchOverlay(
          backend = if (BuildConfig.BACKEND == "filament") "FILAMENT / OPENGL" else "GLES 3.0",
          surface = BuildConfig.SURFACE,
          scheduler = when {
            BuildConfig.BACKEND == "filament" -> "Choreographer / UI thread"
            BuildConfig.SURFACE == "textureview" -> "EGL render thread"
            else -> "GLSurfaceView GL thread"
          },
          stats = stats,
          selected = selected,
          animating = animating,
          workload = workload,
          onToggleWorkload = {
            workload = if (workload == BenchWorkload.A) BenchWorkload.B else BenchWorkload.A
            renderer.setWorkload(workload)
          },
          onToggleAnimation = {
            animating = !animating
            renderer.setAnimating(animating)
          },
          onAddCard = {
            val count = renderer.addCard()
            selected = "Wall cards: $count / 20"
          },
          onReset = {
            renderer.resetCamera()
            selected = "Camera reset • drag to look around"
          },
        )
      }
      isClickable = false
      isFocusable = false
    }
    root.addView(
      overlay,
      FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT,
      ),
    )
    setContentView(root)
    installTouchHandling(renderer.view)
    renderer.requestFrame()
  }

  private fun installTouchHandling(target: View) {
    var downX = 0f
    var downY = 0f
    var lastX = 0f
    var lastY = 0f
    var moved = false
    val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop.toFloat()

    target.setOnTouchListener { v, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          downX = event.x
          downY = event.y
          lastX = event.x
          lastY = event.y
          moved = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          if (hypot(event.x - downX, event.y - downY) > slop) moved = true
          if (moved) {
            renderer.look(event.x - lastX, event.y - lastY)
            lastX = event.x
            lastY = event.y
          }
          true
        }
        MotionEvent.ACTION_UP -> {
          if (!moved) {
            selected = renderer.pick(event.x, event.y, v.width, v.height)
              ?: "No station selected"
          }
          true
        }
        MotionEvent.ACTION_CANCEL -> true
        else -> false
      }
    }
  }

  override fun onResume() {
    super.onResume()
    if (::renderer.isInitialized) renderer.onResume()
  }

  override fun onPause() {
    if (::renderer.isInitialized) renderer.onPause()
    super.onPause()
  }

  override fun onDestroy() {
    if (::renderer.isInitialized) renderer.release()
    super.onDestroy()
  }
}
