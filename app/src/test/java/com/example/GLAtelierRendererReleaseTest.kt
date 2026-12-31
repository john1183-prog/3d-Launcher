package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GLAtelierRendererReleaseTest {
  @Test
  fun releaseDefersGlOwnedReferencesUntilTerminalHandoff() {
    val zone = ZoneConfig(
      id = "test",
      name = "Test Zone",
      shortCode = "TEST",
      compactLabel = "Test",
      minX = -1f,
      minZ = -1f,
      maxX = 1f,
      maxZ = 1f,
      baseFloorY = 0f,
      ceilingY = 3f,
      waypointX = 0f,
      waypointZ = 0f,
      floorColor = 0xFF000000.toInt(),
      wallColor = 0xFF111111.toInt(),
      ceilingColor = 0xFF222222.toInt(),
      accentColor = 0xFFE2A84B.toInt(),
      floorTexture = TextureKind.SOLID,
      neighbors = emptyList(),
    )
    val world = AtelierWorld(
      spawnX = 0f,
      spawnY = 0f,
      spawnZ = 0f,
      spawnYawDeg = 0f,
      spawnPitchDeg = 0f,
      zones = listOf(zone),
      floorZones = emptyList(),
      portalSteps = emptyMap(),
    )
    val renderer = GLAtelierRenderer(
      initialWorld = world,
      onGazeTargetChanged = { _, _ -> },
      onTapResult = { _, _ -> },
    )

    assertTrue(world.zones.isNotEmpty())
    var wakeCalls = 0
    renderer.setRenderWakeCallback { wakeCalls++ }
    renderer.setAudioPlaying(true)
    assertEquals(1, wakeCalls)
    assertTrue(readField<AtelierWorld>(renderer, "currentWorld").zones.isNotEmpty())

    renderer.release()

    // release() invalidates work but defers GL-thread-owned references until the terminal handoff.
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

    // Late Activity updates must not repopulate released renderer state.
    renderer.updateTelemetry(
      TelemetrySnapshot(
        timeText = "00:00",
        dateText = "TEST",
        batteryPct = 50,
        isCharging = false,
        thermalLabel = "TEST",
        storageUsedPct = 10,
        storageLabel = "TEST",
        hourOfDay = 0f,
      )
    )
    renderer.setRenderWakeCallback {}
    renderer.setAudioPlaying(false)
    renderer.setActiveAiPropId("late-update")
    renderer.resetToSpawn()
    renderer.glideToSpawn()
    renderer.teleportToPose(1f, 1f, 0f, 0f, null)
    assertTrue(readField<Any?>(renderer, "pendingTelemetry") == null)
    assertTrue(readField<Any?>(renderer, "renderWakeCallback") == null)
    assertTrue(readField<Any?>(renderer, "activeAiPropId") == null)
    assertEquals(1, wakeCalls)
    assertTrue(readField<java.util.concurrent.ArrayBlockingQueue<*>>(renderer, "glActions").isEmpty())

    // The terminal handoff is idempotent.
    renderer.onRenderThreadStopped()
  }

  @Test
  fun queuedGlActionsDoNotExecuteAfterTerminalRelease() {
    val zone = ZoneConfig(
      id = "test",
      name = "Test Zone",
      shortCode = "TEST",
      compactLabel = "Test",
      minX = -1f,
      minZ = -1f,
      maxX = 1f,
      maxZ = 1f,
      baseFloorY = 0f,
      ceilingY = 3f,
      waypointX = 0f,
      waypointZ = 0f,
      floorColor = 0xFF000000.toInt(),
      wallColor = 0xFF111111.toInt(),
      ceilingColor = 0xFF222222.toInt(),
      accentColor = 0xFFE2A84B.toInt(),
      floorTexture = TextureKind.SOLID,
      neighbors = emptyList(),
    )
    val world = AtelierWorld(
      spawnX = 0f,
      spawnY = 0f,
      spawnZ = 0f,
      spawnYawDeg = 0f,
      spawnPitchDeg = 0f,
      zones = listOf(zone),
      floorZones = emptyList(),
      portalSteps = emptyMap(),
    )
    var poseCallbacks = 0
    val renderer = GLAtelierRenderer(
      initialWorld = world,
      onGazeTargetChanged = { _, _ -> },
      onTapResult = { _, _ -> },
      onPoseChanged = { _, _, _, _ -> poseCallbacks++ },
    )

    renderer.resetToSpawn()
    val actions = readField<java.util.concurrent.ArrayBlockingQueue<() -> Unit>>(
      renderer,
      "glActions",
    )
    assertEquals(1, actions.size)

    renderer.release()
    assertEquals(1, drainGlActions(actions, maxActions = 8, budgetNs = Long.MAX_VALUE))
    assertEquals("A queued callback must not run after release", 0, poseCallbacks)

    renderer.onRenderThreadStopped()
    assertTrue(actions.isEmpty())
  }

  @Suppress("UNCHECKED_CAST")
  private inline fun <reified T> readField(target: Any, name: String): T {
    val field = target.javaClass.getDeclaredField(name)
    field.isAccessible = true
    return field.get(target) as T
  }
}
