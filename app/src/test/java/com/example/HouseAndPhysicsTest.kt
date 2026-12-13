package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HouseAndPhysicsTest {

  private val world = AtelierWorldConfig.parse()

  @Test
  fun `atelier world config parses all seven multi-level zones and core stations`() {
    assertEquals(7, world.zones.size)
    val zoneIds = world.zones.map { it.id }.toSet()
    assertEquals(
      setOf("bridge", "aicore", "foundry", "studio", "sanctuary", "vault", "arena"),
      zoneIds,
    )

    val byZone = world.zones.associateBy { it.id }
    assertEquals(0.0f, byZone.getValue("bridge").baseFloorY, 0.001f)
    assertEquals(-0.8f, byZone.getValue("aicore").baseFloorY, 0.001f)
    assertEquals(2.2f, byZone.getValue("sanctuary").baseFloorY, 0.001f)
    assertEquals(-2.4f, byZone.getValue("arena").baseFloorY, 0.001f)
    assertTrue(byZone.getValue("sanctuary").isSanctuary)

    val stationIds = world.stations.map { it.id }.toSet()
    assertTrue(stationIds.contains("bridge_camera"))
    assertTrue(stationIds.contains("bridge_halo_0"))
    assertTrue(stationIds.contains("bridge_halo_1"))
    assertTrue(stationIds.contains("bridge_halo_2"))
    assertTrue(stationIds.contains("bridge_halo_3"))
    assertTrue(!stationIds.contains("bridge_halo_4"))
    assertTrue(stationIds.contains("bridge_arrival_tray"))
    assertTrue(stationIds.contains("bridge_portal_door"))
    assertTrue(stationIds.contains("bridge_ocean_window"))
    assertTrue(stationIds.contains("bridge_widget_board"))
    assertTrue(stationIds.contains("bridge_poster_0"))
    assertTrue(stationIds.contains("ai_gemini"))
    assertTrue(stationIds.contains("ai_claude_personal"))
    assertTrue(stationIds.contains("ai_claude_work"))
    assertEquals(12, world.stations.count { it.isAiCrystal })
    assertTrue(stationIds.contains("foundry_termux"))
    assertTrue(stationIds.contains("studio_drafting"))
    assertTrue(stationIds.contains("studio_poster_0"))
    assertTrue(stationIds.contains("sanctuary_lectern"))
    assertTrue(stationIds.contains("sanctuary_widget_board"))
    assertTrue(stationIds.contains("sanctuary_poster_0"))
    assertTrue(stationIds.contains("vault_finance_safe"))
    assertTrue(stationIds.contains("vault_reactor_wall"))
    assertTrue(stationIds.contains("arena_racing_rig"))
    assertTrue(stationIds.contains("arena_cinema_wall"))
    assertEquals(7, world.socketRails.size)
  }

  @Test
  fun `spawn gaze ray hits bridge camera without walking`() {
    val camProp = world.stations.first { it.id == "bridge_camera" }
    val dx = camProp.hitBox.centerX - world.spawnX
    val dy = camProp.hitBox.centerY - world.spawnY
    val dz = camProp.hitBox.centerZ - world.spawnZ
    val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    val ray = Ray(Vec3(world.spawnX, world.spawnY, world.spawnZ), Vec3(dx / len, dy / len, dz / len))

    val hit = NavigationAndPhysics.pickNearestStation(ray, world.stations)
    assertNotNull(hit)
    assertEquals("bridge_camera", hit?.prop?.id)
  }

  @Test
  fun `ship deck has 6 bespoke doors, 6 return doors, weather window raycast, logbook drawer, and concealed settings`() {
    val zoneIds = world.zones.map { it.id }.toSet()
    val deckDoors = listOf(
      "door_to_sanctuary" to "sanctuary",
      "door_to_vault" to "vault",
      "door_to_foundry" to "foundry",
      "door_to_studio" to "studio",
      "door_to_aicore" to "aicore",
      "door_to_arena" to "arena",
    )
    for ((doorId, targetZone) in deckDoors) {
      val door = world.stations.firstOrNull { it.id == doorId }
      assertNotNull("Expected Ship Deck door $doorId", door)
      assertEquals(PropAction.OPEN_DOOR, door?.action)
      assertEquals(targetZone, door?.targetZoneId)
      assertTrue(zoneIds.contains(door?.targetZoneId))
    }

    val returnDoors = listOf(
      "door_to_bridge_aicore",
      "door_to_bridge_foundry",
      "door_to_bridge_studio",
      "door_to_bridge_sanctuary",
      "door_to_bridge_vault",
      "door_to_bridge_arena",
    )
    for (doorId in returnDoors) {
      val door = world.stations.firstOrNull { it.id == doorId }
      assertNotNull("Expected return door $doorId", door)
      assertEquals(PropAction.OPEN_DOOR, door?.action)
      assertEquals("bridge", door?.targetZoneId)
    }

    // Settings must stay hidden until swipe-up dock; even reactor console stays device-care only
    assertTrue(world.stations.none { it.action == PropAction.OPEN_SETTINGS })
    val reactor = world.stations.first { it.id == "vault_reactor_wall" }
    assertEquals(PropAction.LAUNCH_STATION_APP, reactor.action)

    // Deck Logbook opens All Apps drawer
    val logbook = world.stations.first { it.id == "bridge_portal_door" }
    assertEquals(PropAction.OPEN_DRAWER, logbook.action)

    // Bow Ocean Window cycles weather mood and is raycastable from spawn
    val oceanWindow = world.stations.first { it.id == "bridge_ocean_window" }
    assertEquals(PropAction.CYCLE_WEATHER, oceanWindow.action)
    val dx = oceanWindow.hitBox.centerX - world.spawnX
    val dy = oceanWindow.hitBox.centerY - world.spawnY
    val dz = oceanWindow.hitBox.centerZ - world.spawnZ
    val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    val ray = Ray(Vec3(world.spawnX, world.spawnY, world.spawnZ), Vec3(dx / len, dy / len, dz / len))
    val windowHit = NavigationAndPhysics.pickNearestStation(ray, world.stations)
    assertEquals("bridge_ocean_window", windowHit?.prop?.id)
  }

  @Test
  fun `floor zone elevation interpolates smoothly along sanctuary and ai core ramps`() {
    val yBridge = NavigationAndPhysics.resolveFloorElevation(0f, 2f, world.floorZones, 0f)
    assertEquals(0.0f, yBridge, 0.01f)

    // Midpoint on AI Core ramp Z = 4.2..6.2 -> -0.4m
    val yAiMid = NavigationAndPhysics.resolveFloorElevation(0f, 5.2f, world.floorZones, 0f)
    assertEquals(-0.4f, yAiMid, 0.05f)

    // Sanctuary mezzanine floor -> +2.2m
    val ySanctuary = NavigationAndPhysics.resolveFloorElevation(-7.5f, -6.8f, world.floorZones, 2.0f)
    assertEquals(2.2f, ySanctuary, 0.01f)

    // Arena lower level -> -2.4m
    val yArena = NavigationAndPhysics.resolveFloorElevation(7.6f, 10.8f, world.floorZones, -2.2f)
    assertEquals(-2.4f, yArena, 0.01f)
  }

  @Test
  fun `12 AI crystals have unique colors, holographic plaques, and unblocked doorways`() {
    val aiCrystals = world.stations.filter { it.isAiCrystal }
    assertEquals(12, aiCrystals.size)
    assertEquals(12, aiCrystals.map { it.accentColor }.toSet().size)
    assertTrue(aiCrystals.all { st -> st.parts.any { it.texture == TextureKind.AI_CRYSTAL_CORE } })

    // Verify spawn and ALL 7 room teleport waypoints are walkable & outside station viewing buffers
    assertTrue(
      "Spawn must be inside walkable floor",
      NavigationAndPhysics.isInsideWalkableFloor(world.spawnX, world.spawnZ, world.floorZones),
    )
    assertTrue(
      "Spawn must be outside all station viewing buffers",
      !NavigationAndPhysics.isInsideStationViewingBuffer(world.spawnX, world.spawnZ, world.stationBuffers),
    )
    for (zone in world.zones) {
      assertTrue(
        "Zone ${zone.id} waypoint (${zone.waypointX}, ${zone.waypointZ}) must be on walkable floor",
        NavigationAndPhysics.isInsideWalkableFloor(zone.waypointX, zone.waypointZ, world.floorZones),
      )
      assertTrue(
        "Zone ${zone.id} waypoint (${zone.waypointX}, ${zone.waypointZ}) must be outside station viewing buffers",
        !NavigationAndPhysics.isInsideStationViewingBuffer(zone.waypointX, zone.waypointZ, world.stationBuffers),
      )
    }

    // Verify central Bridge walkway (X=0, Z=2.35 -> 0.0) & all portals remain clear even with viewing buffers
    val walkwaySamples = listOf(
      0.0f to 2.0f,   // Spawn corridor
      0.0f to 0.9f,   // Between Map Table & Broadcast Visor
      0.0f to 0.0f,   // Center Bridge hub
      -3.2f to -3.6f, // Sanctuary ramp entrance
      2.3f to -3.8f,  // Vault portal
      4.0f to 0.2f,   // Studio archway
      -4.0f to 0.2f,  // Foundry archway
      0.0f to 4.2f,   // AI Core ramp threshold
    )
    for ((px, pz) in walkwaySamples) {
      assertTrue(
        "Walkway/portal ($px, $pz) must remain inside walkable floor",
        NavigationAndPhysics.isInsideWalkableFloor(px, pz, world.floorZones),
      )
      assertTrue(
        "Walkway/portal ($px, $pz) must remain outside station viewing buffers",
        !NavigationAndPhysics.isInsideStationViewingBuffer(px, pz, world.stationBuffers),
      )
    }

    // Verify Arena vestibule -> ramp opening (X=4.15..4.35, Z=4.2..6.2) is open
    val arenaRampBlocked = world.wallColliders.any { c ->
      4.25f in c.minX..c.maxX && 5.2f in c.minZ..c.maxZ
    }
    assertTrue("Arena ramp entrance should not be sealed", !arenaRampBlocked)

    // Verify ramp floor raycast hits AI Core ramp midpoint (0, -0.40, 5.20) cleanly
    val rdz = 5.20f - 2.35f
    val rdy = -0.40f - 1.62f
    val rlen = kotlin.math.sqrt(rdz * rdz + rdy * rdy)
    val rampRay = Ray(Vec3(0f, 1.62f, 2.35f), Vec3(0f, rdy / rlen, rdz / rlen))
    val rampHit = NavigationAndPhysics.raycastFloorPoint(rampRay, world)
    assertNotNull(rampHit)
    assertEquals("aicore", rampHit?.zone?.id)
  }

  @Test
  fun `waypoint path from bridge to arena routes behind L-baffle wall`() {
    val arena = world.zones.first { it.id == "arena" }
    val path = NavigationAndPhysics.computeZoneWaypointPath(
      startX = world.spawnX,
      startZ = world.spawnZ,
      startCameraY = world.spawnY,
      targetZone = arena,
      world = world,
    )
    assertTrue("Path should navigate through L-baffle vestibule and descending ramp", path.size >= 4)
    assertEquals(arena.waypointX, path.last().first, 0.001f)
    assertEquals(arena.waypointZ, path.last().second, 0.001f)
  }

  @Test
  fun `arena baffle wall blocks direct sightline from bridge spawn`() {
    val cinema = world.stations.first { it.id == "arena_cinema_wall" }
    val dx = cinema.hitBox.centerX - world.spawnX
    val dy = cinema.hitBox.centerY - world.spawnY
    val dz = cinema.hitBox.centerZ - world.spawnZ
    val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    val ray = Ray(Vec3(world.spawnX, world.spawnY, world.spawnZ), Vec3(dx / len, dy / len, dz / len))

    val cinemaDist = NavigationAndPhysics.rayIntersectsAabb(ray, cinema.hitBox)
    assertNotNull(cinemaDist)
    val wallHitBeforeCinema = world.wallColliders.any { c ->
      val wallBox = Aabb3(c.minX, -2.5f, c.minZ, c.maxX, 4.0f, c.maxZ)
      val d = NavigationAndPhysics.rayIntersectsAabb(ray, wallBox)
      d != null && d < cinemaDist!!
    }
    assertTrue("Bridge spawn sightline to Arena Cinema Wall must be occluded", wallHitBeforeCinema)
  }

  @Test
  fun `ray miss returns null`() {
    val ray = Ray(Vec3(0f, 1.62f, 2.35f), Vec3(0f, 1f, 0f))
    val hit = NavigationAndPhysics.pickNearestStation(ray, world.stations)
    assertNull(hit)
  }

  @Test
  fun `exact floor raycast and waypoint path target tapped floor point across zones`() {
    assertTrue(world.zones.all { it.compactLabel.isNotBlank() })
    val studio = world.zones.first { it.id == "studio" }
    val targetX = 8.4f
    val targetZ = 1.6f
    val dx = targetX - world.spawnX
    val dy = studio.baseFloorY - world.spawnY
    val dz = targetZ - world.spawnZ
    val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    val ray = Ray(Vec3(world.spawnX, world.spawnY, world.spawnZ), Vec3(dx / len, dy / len, dz / len))

    val floorHit = NavigationAndPhysics.raycastFloorPoint(ray, world)
    assertNotNull(floorHit)
    assertEquals("studio", floorHit?.zone?.id)
    assertEquals(targetX, floorHit!!.hitX, 0.05f)
    assertEquals(targetZ, floorHit.hitZ, 0.05f)

    val path = NavigationAndPhysics.computeZoneWaypointPathToPoint(
      startX = world.spawnX,
      startZ = world.spawnZ,
      startCameraY = world.spawnY,
      targetZone = floorHit.zone,
      targetX = floorHit.hitX,
      targetZ = floorHit.hitZ,
      world = world,
    )
    assertTrue(path.size >= 2)
    assertEquals(floorHit.hitX, path.last().first, 0.01f)
    assertEquals(floorHit.hitZ, path.last().second, 0.01f)
  }

  @Test
  fun `station focus pose places user on walkable floor outside buffers facing every station`() {
    for (station in world.stations) {
      val pose = NavigationAndPhysics.computeStationFocusPose(station, world)
      assertTrue(
        "Focus pose for ${station.id} (${pose.x}, ${pose.z}) must be on walkable floor",
        NavigationAndPhysics.isInsideWalkableFloor(pose.x, pose.z, world.floorZones),
      )
      assertTrue(
        "Focus pose for ${station.id} (${pose.x}, ${pose.z}) must be outside viewing buffers",
        !NavigationAndPhysics.isInsideStationViewingBuffer(pose.x, pose.z, world.stationBuffers),
      )
    }
  }

  @Test
  fun `room station carousel steps cleanly with wraparound and room customizations stay isolated`() {
    val bridgeStations = NavigationAndPhysics.roomStationsInOrder("bridge", world.stations)
    assertTrue(bridgeStations.size >= 3)
    val first = bridgeStations.first()
    val second = NavigationAndPhysics.adjacentStationInRoom(first.id, "bridge", world.stations, 1)
    assertEquals(bridgeStations[1].id, second?.id)
    val wrappedBack = NavigationAndPhysics.adjacentStationInRoom(first.id, "bridge", world.stations, -1)
    assertEquals(bridgeStations.last().id, wrappedBack?.id)

    val customized = world.applyCustomizations(
      mapOf(
        "foundry" to RoomCustomization(
          zoneId = "foundry",
          customName = "Forge Deck",
          palette = RoomPalettePreset.WARM_OAK,
          floorFinish = RoomFloorFinish.OAK,
          accentOverride = RoomAccentColor.ROSE,
          quietMute = true,
        )
      )
    )
    val foundry = customized.zones.first { it.id == "foundry" }
    val bridge = customized.zones.first { it.id == "bridge" }
    assertEquals("Forge Deck", foundry.name)
    assertEquals(RoomPalettePreset.WARM_OAK.wallColor, foundry.wallColor)
    assertEquals(RoomAccentColor.ROSE.colorInt, foundry.accentColor)
    assertEquals(TextureKind.OAK_TIMBER, foundry.floorTexture)
    assertEquals(true, foundry.isSanctuary)

    assertEquals("The Ship Deck", bridge.name)
    assertEquals(false, bridge.isSanctuary)
    assertTrue(
      customized.architectureBoxes
        .filter { it.zoneId == "foundry" && it.isConduit }
        .all { it.color == RoomAccentColor.ROSE.colorInt }
    )
  }
}
