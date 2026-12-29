package com.example

import org.junit.Assert.assertTrue
import org.junit.Test

class GLAtelierRendererReleaseTest {
  @Test
  fun releaseWaitsForRenderThreadExitBeforeDroppingGlOwnedSceneReferences() {
    val world = AtelierWorldConfig.parse()
    val renderer = GLAtelierRenderer(
      initialWorld = world,
      onGazeTargetChanged = { _, _ -> },
      onTapResult = { _, _ -> },
    )

    assertTrue(world.zones.isNotEmpty())
    assertTrue(readField<AtelierWorld>(renderer, "currentWorld").zones.isNotEmpty())

    renderer.release()

    // release() must not race the still-running GL owner by clearing its state.
    assertTrue(readField<AtelierWorld>(renderer, "currentWorld").zones.isNotEmpty())

    renderer.onRenderThreadStopped()

    assertTrue(readField<AtelierWorld>(renderer, "currentWorld").zones.isEmpty())
    assertTrue(readField<AtelierWorld>(renderer, "requestedWorld").zones.isEmpty())
    assertTrue(readField<List<*>>(renderer, "staticBatches").isEmpty())
    assertTrue(readField<List<*>>(renderer, "dynamicSocketBatches").isEmpty())
    assertTrue(readField<List<*>>(renderer, "mergedStations").isEmpty())
    assertTrue(readField<Any?>(renderer, "pendingWorldUpload") == null)
    assertTrue(readField<Any?>(renderer, "pendingDynamicSocketUpload") == null)
    assertTrue(readField<Any?>(renderer, "pendingWallPosters") == null)

    // The terminal handoff is idempotent.
    renderer.onRenderThreadStopped()
  }

  @Suppress("UNCHECKED_CAST")
  private inline fun <reified T> readField(target: Any, name: String): T {
    val field = target.javaClass.getDeclaredField(name)
    field.isAccessible = true
    return field.get(target) as T
  }
}
