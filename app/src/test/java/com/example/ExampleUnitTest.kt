package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun catalogRefreshGateCoalescesBurstsAndPreservesMidFlightRequests() {
    val gate = CatalogRefreshGate()
    repeat(40) { gate.request() }

    assertTrue(gate.consume())
    assertFalse(gate.consume())

    gate.request()
    assertTrue(gate.hasPending())
    assertTrue(gate.consume())
    assertFalse(gate.hasPending())
  }

  @Test
  fun catalogRefreshGateCoalescesConcurrentPackageEvents() {
    val gate = CatalogRefreshGate()
    val workers = List(4) { Thread { repeat(250) { gate.request() } } }
    workers.forEach(Thread::start)
    workers.forEach { it.join(5_000) }

    assertTrue(workers.none { it.isAlive })
    assertTrue(gate.consume())
    assertFalse(gate.consume())
  }

  @Test
  fun `4-way cardinal lock snaps diagonal drags strictly to one axis`() {
    assertEquals(0f to 0f, NavigationAndPhysics.lockToCardinal4Way(0.05f, 0.05f))

    val (sFwd, fFwd) = NavigationAndPhysics.lockToCardinal4Way(0.25f, 0.80f)
    assertEquals(0f, sFwd, 0.001f)
    assertTrue(fFwd > 0.5f)
    assertEquals(NavigationAndPhysics.CardinalDirection.FORWARD, NavigationAndPhysics.cardinalDirectionOf(sFwd, fFwd))

    val (sBack, fBack) = NavigationAndPhysics.lockToCardinal4Way(-0.30f, -0.75f)
    assertEquals(0f, sBack, 0.001f)
    assertTrue(fBack < -0.5f)
    assertEquals(NavigationAndPhysics.CardinalDirection.BACKWARD, NavigationAndPhysics.cardinalDirectionOf(sBack, fBack))

    val (sLeft, fLeft) = NavigationAndPhysics.lockToCardinal4Way(-0.85f, 0.30f)
    assertEquals(0f, fLeft, 0.001f)
    assertTrue(sLeft < -0.5f)
    assertEquals(NavigationAndPhysics.CardinalDirection.LEFT, NavigationAndPhysics.cardinalDirectionOf(sLeft, fLeft))

    val (sRight, fRight) = NavigationAndPhysics.lockToCardinal4Way(0.85f, -0.20f)
    assertEquals(0f, fRight, 0.001f)
    assertTrue(sRight > 0.5f)
    assertEquals(NavigationAndPhysics.CardinalDirection.RIGHT, NavigationAndPhysics.cardinalDirectionOf(sRight, fRight))
  }

  @Test
  fun `viewing buffers enforce station standoff while sliding across connected floor zones`() {
    val floorZones = listOf(
      FloorZone("bridge", "bridge", -4f, -4f, 4f, 4f, 0f, 0f, FloorSlopeAxis.NONE),
      FloorZone("ramp", "aicore", -1.5f, 4f, 1.5f, 6.2f, 0f, -0.8f, FloorSlopeAxis.Z),
    )
    val desk = Aabb2D(minX = -1.0f, minZ = -1.5f, maxX = 1.0f, maxZ = -0.5f)

    // Walking straight North into desk stops outside 0.48m viewing buffer
    val (stopX, stopZ) = NavigationAndPhysics.moveWithViewingBuffers(
      currentX = 0f,
      currentZ = 0.20f,
      deltaX = 0f,
      deltaZ = -0.50f,
      floorZones = floorZones,
      stationBuffers = listOf(desk),
    )
    assertEquals(0f, stopX, 0.001f)
    assertEquals(0.20f, stopZ, 0.001f)

    // Diagonal step toward desk slides cleanly along X rather than snagging dead
    val (slideX, slideZ) = NavigationAndPhysics.moveWithViewingBuffers(
      currentX = 0f,
      currentZ = 0.05f,
      deltaX = 0.40f,
      deltaZ = -0.35f,
      floorZones = floorZones,
      stationBuffers = listOf(desk),
    )
    assertEquals(0.40f, slideX, 0.001f)
    assertEquals(0.05f, slideZ, 0.001f)

    // Stepping South across Bridge -> AI Core ramp boundary passes seamlessly
    val (portalX, portalZ) = NavigationAndPhysics.moveWithViewingBuffers(
      currentX = 0f,
      currentZ = 3.90f,
      deltaX = 0f,
      deltaZ = 0.40f,
      floorZones = floorZones,
      stationBuffers = listOf(desk),
    )
    assertEquals(0f, portalX, 0.001f)
    assertEquals(4.30f, portalZ, 0.001f)
  }

  @Test
  fun `ray AABB intersection detects station hit and miss`() {
    val posterBox = Aabb3(-1.0f, 1.0f, -2.5f, 1.0f, 2.2f, -2.35f)
    val hitRay = Ray(Vec3(0f, 1.6f, 0f), Vec3(0f, 0f, -1f))
    val dist = NavigationAndPhysics.rayIntersectsAabb(hitRay, posterBox)
    assertNotNull(dist)
    assertEquals(2.35f, dist!!, 0.01f)

    val missRay = Ray(Vec3(0f, 1.6f, 0f), Vec3(0f, 1f, 0f))
    assertNull(NavigationAndPhysics.rayIntersectsAabb(missRay, posterBox))
  }

  @Test
  fun `multi-level floor zones support custom eye height and horizon pitch glide`() {
    val zones = listOf(
      FloorZone("bridge", "bridge", -4f, -4f, 4f, 4f, 0f, 0f, FloorSlopeAxis.NONE),
      FloorZone("ramp", "sanctuary", -4f, -9f, -2f, -4f, 2.2f, 0.0f, FloorSlopeAxis.Z),
      FloorZone("sanctuary", "sanctuary", -11f, -9f, -4f, -4f, 2.2f, 2.2f, FloorSlopeAxis.NONE),
    )
    val midRampY = NavigationAndPhysics.resolveFloorElevation(-3f, -6.5f, zones, 0.5f)
    assertEquals(1.1f, midRampY, 0.01f)

    val topY = NavigationAndPhysics.resolveFloorElevation(-7f, -6.5f, zones, 2.0f)
    assertEquals(2.2f, topY, 0.01f)

    val highEyeY = NavigationAndPhysics.smoothCameraElevation(1.62f, 2.2f, 0.4f, eyeHeight = 2.30f)
    assertTrue(highEyeY > 1.62f && highEyeY <= 4.50f)

    val lowEyeY = NavigationAndPhysics.smoothCameraElevation(1.62f, 0.0f, 0.4f, eyeHeight = 1.00f)
    assertTrue(lowEyeY < 1.62f && lowEyeY >= 1.00f)

    val glidedFromUp = NavigationAndPhysics.glidePitchTowardEyeLevel(36f, -4f, 0.25f)
    assertTrue(glidedFromUp in -4f..35f)
    val snapped = NavigationAndPhysics.glidePitchTowardEyeLevel(-4.15f, -4f, 0.016f)
    assertEquals(-4f, snapped, 0.001f)
  }

  @Test
  fun `widget wall slots and poster options map to Atelier board prop IDs`() {
    assertEquals("bridge_widget_board", WidgetWallSlot.BRIDGE_WALL.propId)
    assertEquals("sanctuary_widget_board", WidgetWallSlot.SANCTUARY_WALL.propId)
    assertNull(WidgetWallSlot.NONE.propId)
    assertEquals(5, PosterTheme.entries.size)
    assertEquals(4, PosterArtPreset.entries.size)
    assertEquals(9, AppCategoryBucket.entries.size)
  }

  @Test
  fun `compass bearings and shortest angle deltas handle 360 degree wraparound`() {
    assertEquals(0f, NavigationAndPhysics.bearingYawDeg(0f, 0f, 0f, -5f), 0.1f)
    assertEquals(90f, NavigationAndPhysics.bearingYawDeg(0f, 0f, 5f, 0f), 0.1f)
    assertEquals(180f, NavigationAndPhysics.bearingYawDeg(0f, 0f, 0f, 5f), 0.1f)
    assertEquals(270f, NavigationAndPhysics.bearingYawDeg(0f, 0f, -5f, 0f), 0.1f)

    assertEquals(20f, NavigationAndPhysics.shortestAngleDeltaDeg(350f, 10f), 0.1f)
    assertEquals(-20f, NavigationAndPhysics.shortestAngleDeltaDeg(10f, 350f), 0.1f)
  }

  @Test
  fun `room customization presets and sky lighting moods have expected options`() {
    assertEquals(6, RoomPalettePreset.entries.size)
    assertEquals(5, RoomFloorFinish.entries.size)
    assertEquals(7, RoomAccentColor.entries.size)
    assertEquals(5, SkyMoodPreset.entries.size)
    assertNull(SkyMoodPreset.AUTO.forcedHour)
    assertNotNull(SkyMoodPreset.DUSK.forcedHour)
    assertEquals(WeatherFxMode.RAIN, SkyMoodPreset.RAIN.weatherFx)
  }

  @Test
  fun `live music conduit reactivity scopes strictly to acoustics studio and ship deck`() {
    assertTrue(GLAtelierRenderer.isAudioReactiveZone("studio"))
    assertTrue(GLAtelierRenderer.isAudioReactiveZone("bridge"))
    assertTrue(!GLAtelierRenderer.isAudioReactiveZone("sanctuary"))
    assertTrue(!GLAtelierRenderer.isAudioReactiveZone("foundry"))
    assertTrue(!GLAtelierRenderer.isAudioReactiveZone("vault"))
    assertTrue(!GLAtelierRenderer.isAudioReactiveZone("aicore"))
    assertTrue(!GLAtelierRenderer.isAudioReactiveZone("arena"))
    assertTrue(!GLAtelierRenderer.isAudioReactiveZone(null))
  }
}
