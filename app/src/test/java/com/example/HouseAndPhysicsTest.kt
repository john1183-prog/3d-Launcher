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

  @Test
  fun `chamfered pit-lane garage stairwell slides smoothly around L-turn corners`() {
    // Approach inside wall at top of descending Pit-Lane ramp with an oblique push
    val (sx1, sz1) = NavigationAndPhysics.moveWithViewingBuffers(
      currentX = 4.28f,
      currentZ = 6.18f,
      deltaX = -0.35f,
      deltaZ = 0.28f,
      floorZones = world.floorZones,
      stationBuffers = world.stationBuffers,
    )
    assertTrue("Chamfered slide around upper stairwell corner must advance", sx1 != 4.28f || sz1 != 6.18f)
    assertTrue(
      "Sliding step must remain on walkable floor",
      NavigationAndPhysics.isInsideWalkableFloor(sx1, sz1, world.floorZones),
    )

    // Walk onto descending ramp & lower landing smoothly
    val rampMidY = NavigationAndPhysics.resolveFloorElevation(5.3f, 7.2f, world.floorZones, -0.5f)
    assertTrue("Descending ramp should slope smoothly below 0m toward -2.4m", rampMidY < -0.2f && rampMidY > -2.4f)

    // Lower stairwell exit at (6.5, 8.2) should remain clear and walkable
    assertTrue(NavigationAndPhysics.isInsideWalkableFloor(6.5f, 8.2f, world.floorZones))
    val (sx2, sz2) = NavigationAndPhysics.moveWithViewingBuffers(
      currentX = 6.45f,
      currentZ = 8.15f,
      deltaX = 0.35f,
      deltaZ = 0.35f,
      floorZones = world.floorZones,
      stationBuffers = world.stationBuffers,
    )
    assertTrue("Exit into Pit-Lane Garage should not snag", sz2 > 8.15f)
  }

  @Test
  fun `plaque auto-fit scales long labels inside max width and studio has acoustic baffle accents`() {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
      typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
    }
    val plaques = listOf("WORKSHOP", "PIT-LANE GARAGE", "ACOUSTICS STUDIO", "KINEMATICS", "BIOMETRIC SAFE")
    for (title in plaques) {
      val maxWidth = 216f
      val fitted = DynamicTextureAtlas.fitTextSize(paint, title, maxWidth = maxWidth, maxSize = 31f, minSize = 11f)
      paint.textSize = fitted
      assertTrue("Plaque '$title' must fit within ${maxWidth}px (was ${paint.measureText(title)})", paint.measureText(title) <= maxWidth)
    }

    assertTrue(
      "Acoustics Studio should define subtle acoustic baffle accent meshes",
      world.architectureBoxes.any { it.zoneId == "studio" && it.isAcousticAccent },
    )
    val drafting = world.stations.first { it.id == "studio_drafting" }
    assertTrue(
      "Drafting canvas emissive must stay calibrated (<= 0.30)",
      drafting.parts.filter { it.texture == TextureKind.DRAFTING_CANVAS }.all { it.emissive <= 0.30f },
    )
  }

  @Test
  fun `passThroughStations lets user walk cleanly through app pedestals, AI crystals, and desks`() {
    // Walk straight North through the center Ship Deck pedestal (-0.63, -1.55)
    var px = -0.63f
    var pz = -0.70f
    repeat(6) {
      val next = NavigationAndPhysics.moveWithViewingBuffers(
        currentX = px,
        currentZ = pz,
        deltaX = 0f,
        deltaZ = -0.35f,
        floorZones = world.floorZones,
        stationBuffers = world.stationBuffers,
        passThroughStations = true,
      )
      px = next.first
      pz = next.second
    }
    assertTrue("User must pass cleanly north past deck pedestal (z=$pz)", pz < -2.2f)

    // Walk straight across AI Observatory Holo-Table & crystal ring in AI Lab
    var ax = 0f
    var az = 8.0f
    repeat(8) {
      val next = NavigationAndPhysics.moveWithViewingBuffers(
        currentX = ax,
        currentZ = az,
        deltaX = 0f,
        deltaZ = 0.40f,
        floorZones = world.floorZones,
        stationBuffers = world.stationBuffers,
        passThroughStations = true,
      )
      ax = next.first
      az = next.second
    }
    assertTrue("User must pass cleanly through AI Lab holo-table/crystals (z=$az)", az > 10.8f)

    // Walkable exterior room bounds must still hold (e.g. cannot leave Workshop West wall)
    val clamped = NavigationAndPhysics.moveWithViewingBuffers(
      currentX = -10.85f,
      currentZ = 0f,
      deltaX = -0.50f,
      deltaZ = 0f,
      floorZones = world.floorZones,
      stationBuffers = world.stationBuffers,
      passThroughStations = true,
    )
    assertTrue("Exterior Workshop floor edge must remain bounded", clamped.first >= -11.0f)
  }

  @Test
  fun `ship deck ocean horizon window sits cleanly in front of recessed vault steel wall with clear sightline`() {
    val oceanGlass = world.architectureBoxes.first { it.zoneId == "bridge" && it.isSkyGlass && it.minZ < -3.0f }
    val vaultSouthWall = world.architectureBoxes.first {
      it.zoneId == "vault" && it.minZ >= -4.5f && it.maxZ <= -4.25f && it.maxX > 0f
    }
    assertTrue(
      "Vault steel backing (maxZ=${vaultSouthWall.maxZ}) must stay behind Ship Deck ocean glass (minZ=${oceanGlass.minZ})",
      vaultSouthWall.maxZ < oceanGlass.minZ,
    )

    // Verify ray from Bridge spawn to left, center, and right of the ocean window hits nothing before the glass
    val sampleXs = listOf(-1.4f, -0.3f, 0.9f)
    for (tx in sampleXs) {
      val dx = tx - world.spawnX
      val dy = 2.25f - world.spawnY
      val dz = oceanGlass.maxZ - world.spawnZ
      val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
      val ray = Ray(Vec3(world.spawnX, world.spawnY, world.spawnZ), Vec3(dx / len, dy / len, dz / len))
      val glassHitDist = NavigationAndPhysics.rayIntersectsAabb(
        ray,
        Aabb3(oceanGlass.minX, oceanGlass.minY, oceanGlass.minZ, oceanGlass.maxX, oceanGlass.maxY, oceanGlass.maxZ),
      )
      assertNotNull("Expected Ship Deck ray at x=$tx to hit ocean glass", glassHitDist)

      val wallOccluded = world.architectureBoxes.any { box ->
        if (box.isSkyGlass || box.isConduit) return@any false
        val d = NavigationAndPhysics.rayIntersectsAabb(
          ray,
          Aabb3(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ),
        )
        d != null && d < glassHitDist!! - 0.02f
      }
      assertTrue("Ocean window sightline at x=$tx must not be covered by any wall", !wallOccluded)
    }
  }

  @Test
  fun `entering any room or returning to ship deck places camera just inside the doorway facing inward`() {
    val byId = world.zones.associateBy { it.id }

    // Wing entry coordinates stay right inside their respective doorways facing inward
    assertEquals(-4.85f, byId.getValue("foundry").waypointX, 0.01f)
    assertEquals(0.0f, byId.getValue("foundry").waypointZ, 0.01f)
    assertEquals(-90.0f, byId.getValue("foundry").arrivalYawDeg, 0.01f)

    assertEquals(4.85f, byId.getValue("studio").waypointX, 0.01f)
    assertEquals(0.0f, byId.getValue("studio").waypointZ, 0.01f)
    assertEquals(90.0f, byId.getValue("studio").arrivalYawDeg, 0.01f)

    assertEquals(-4.85f, byId.getValue("sanctuary").waypointX, 0.01f)
    assertEquals(-8.30f, byId.getValue("sanctuary").waypointZ, 0.01f)
    assertEquals(-90.0f, byId.getValue("sanctuary").arrivalYawDeg, 0.01f)

    assertEquals(2.55f, byId.getValue("vault").waypointX, 0.01f)
    assertEquals(-4.95f, byId.getValue("vault").waypointZ, 0.01f)
    assertEquals(0.0f, byId.getValue("vault").arrivalYawDeg, 0.01f)

    assertEquals(0.0f, byId.getValue("aicore").waypointX, 0.01f)
    assertEquals(6.50f, byId.getValue("aicore").waypointZ, 0.01f)
    assertEquals(180.0f, byId.getValue("aicore").arrivalYawDeg, 0.01f)

    assertEquals(5.35f, byId.getValue("arena").waypointX, 0.01f)
    assertEquals(8.75f, byId.getValue("arena").waypointZ, 0.01f)

    // Contextual returns to Ship Deck land inside the corresponding doorway facing inward
    val bridge = byId.getValue("bridge")
    val fromFoundry = NavigationAndPhysics.resolveZoneArrivalPose(-9.0f, 0.0f, 1.62f, bridge, world)
    assertEquals(-3.45f, fromFoundry.x, 0.01f)
    assertEquals(0.0f, fromFoundry.z, 0.01f)
    assertEquals(90.0f, fromFoundry.yawDeg, 0.01f)

    val fromVault = NavigationAndPhysics.resolveZoneArrivalPose(2.0f, -8.0f, 1.62f, bridge, world)
    assertEquals(2.55f, fromVault.x, 0.01f)
    assertEquals(-3.45f, fromVault.z, 0.01f)
    assertEquals(180.0f, fromVault.yawDeg, 0.01f)

    val fromSanctuary = NavigationAndPhysics.resolveZoneArrivalPose(-7.5f, -7.0f, 3.82f, bridge, world)
    assertEquals(-3.20f, fromSanctuary.x, 0.01f)
    assertEquals(-3.45f, fromSanctuary.z, 0.01f)
    assertEquals(180.0f, fromSanctuary.yawDeg, 0.01f)

    for (wing in listOf("foundry", "studio", "sanctuary", "vault", "aicore", "arena")) {
      val w = byId.getValue(wing)
      val ret = NavigationAndPhysics.resolveZoneArrivalPose(w.waypointX, w.waypointZ, w.baseFloorY + 1.62f, bridge, world)
      assertTrue(
        "Contextual return from $wing (${ret.x}, ${ret.z}) must be on walkable Bridge floor",
        NavigationAndPhysics.isInsideWalkableFloor(ret.x, ret.z, world.floorZones),
      )
    }
  }

  @Test
  fun `every dynamic socket rail slot clears all stations and interior furniture without wall overlap`() {
    assertEquals(7, world.socketRails.size)
    val zonesById = world.zones.associateBy { it.id }

    fun boxesOverlap(a: Aabb3, b: Aabb3): Boolean {
      return a.minX < b.maxX && a.maxX > b.minX &&
        a.minY < b.maxY && a.maxY > b.minY &&
        a.minZ < b.maxZ && a.maxZ > b.minZ
    }

    for (rail in world.socketRails) {
      val zone = zonesById.getValue(rail.zoneId)
      val zoneStations = world.stations.filter { it.zoneId == rail.zoneId }
      val interiorProps = world.architectureBoxes.filter { box ->
        box.zoneId == rail.zoneId &&
          !box.isSkyGlass &&
          (box.maxY - box.minY) < 3.0f && // skip full-height perimeter walls
          box.minY > zone.baseFloorY - 0.1f // skip floor slabs
      }

      for (idx in 0 until rail.maxSlots) {
        val sx = rail.originX + rail.stepX * idx
        val sy = rail.originY
        val sz = rail.originZ + rail.stepZ * idx
        val half = 0.22f
        val depth = 0.08f
        val minX = sx - if (rail.normalX == 0f) half else depth
        val maxX = sx + if (rail.normalX == 0f) half else depth
        val minZ = sz - if (rail.normalZ == 0f) half else depth
        val maxZ = sz + if (rail.normalZ == 0f) half else depth
        val slotBox = Aabb3(minX - 0.05f, sy - 0.25f, minZ - 0.05f, maxX + 0.05f, sy + 0.25f, maxZ + 0.05f)

        assertTrue(
          "Socket ${rail.id}[$idx] at ($sx, $sy, $sz) must stay inside ${rail.zoneId} bounds",
          sx in (zone.minX + 0.15f)..(zone.maxX - 0.15f) &&
            sz in (zone.minZ + 0.15f)..(zone.maxZ - 0.15f) &&
            sy > zone.baseFloorY + 0.8f,
        )

        for (station in zoneStations) {
          assertTrue(
            "Socket ${rail.id}[$idx] overlaps station ${station.id}",
            !boxesOverlap(slotBox, station.hitBox),
          )
        }

        for (prop in interiorProps) {
          val pBox = Aabb3(prop.minX, prop.minY, prop.minZ, prop.maxX, prop.maxY, prop.maxZ)
          assertTrue(
            "Socket ${rail.id}[$idx] overlaps interior prop (${prop.minX}..${prop.maxX}, ${prop.minY}..${prop.maxY}, ${prop.minZ}..${prop.maxZ})",
            !boxesOverlap(slotBox, pBox),
          )
        }
      }
    }
  }

  @Test
  fun `decramped library and garage preserve clear walking aisles around doorways`() {
    val byId = world.zones.associateBy { it.id }
    val sanctuaryDoor = byId.getValue("sanctuary")
    val docPress = world.stations.first { it.id == "sanctuary_doc_press" }
    val notesDesk = world.stations.first { it.id == "sanctuary_notes_desk" }
    assertTrue("Library doc press must clear South-East doorway aisle", docPress.hitBox.minZ > sanctuaryDoor.waypointZ + 1.0f || docPress.hitBox.maxX < sanctuaryDoor.waypointX - 0.5f)
    assertTrue("Library notes desk must stay clear of doorway", notesDesk.hitBox.maxZ - notesDesk.hitBox.minZ <= 1.5f)

    val arenaDoor = byId.getValue("arena")
    val warTable = world.stations.first { it.id == "arena_war_table" }
    val distToTable = kotlin.math.hypot(
      (warTable.hitBox.centerX - arenaDoor.waypointX).toDouble(),
      (warTable.hitBox.centerZ - arenaDoor.waypointZ).toDouble(),
    )
    assertTrue("Garage war table should sit well into the room (dist=$distToTable)", distToTable >= 1.6)
  }

  @Test
  fun `automatic stairway traversal detects all three stairways in both directions and respects 360 stick`() {
    // 1. AI Core ramp descending South -> North
    val aiDown = NavigationAndPhysics.detectAutoStairTraverse(
      prevX = 0f,
      prevZ = 4.65f,
      curX = 0f,
      curZ = 4.72f,
      currentFloorY = 0.0f,
      world = world,
    )
    assertNotNull("Expected auto-stair plan descending into AI Lab", aiDown)
    assertEquals("aicore", aiDown!!.targetZoneId)
    val aiEnd = aiDown.waypoints.last()
    assertTrue(NavigationAndPhysics.resolveFloorElevation(aiEnd.first, aiEnd.second, world.floorZones, -0.8f) < -0.5f)

    // AI Core ramp ascending North -> South
    val aiUp = NavigationAndPhysics.detectAutoStairTraverse(
      prevX = 0f,
      prevZ = 5.75f,
      curX = 0f,
      curZ = 5.65f,
      currentFloorY = -0.8f,
      world = world,
    )
    assertNotNull("Expected auto-stair plan ascending out of AI Lab", aiUp)
    assertEquals("bridge", aiUp!!.targetZoneId)
    val bridgeFromAi = aiUp.waypoints.last()
    assertEquals(0f, NavigationAndPhysics.resolveFloorElevation(bridgeFromAi.first, bridgeFromAi.second, world.floorZones, 0.0f), 0.01f)

    // 2. Timber Library ramp ascending & descending
    val libUp = NavigationAndPhysics.detectAutoStairTraverse(
      prevX = -3.2f,
      prevZ = -4.55f,
      curX = -3.2f,
      curZ = -4.65f,
      currentFloorY = 0.0f,
      world = world,
    )
    assertNotNull("Expected auto-stair plan ascending to Timber Library", libUp)
    assertEquals("sanctuary", libUp!!.targetZoneId)
    val libEnd = libUp.waypoints.last()
    assertEquals(2.2f, NavigationAndPhysics.resolveFloorElevation(libEnd.first, libEnd.second, world.floorZones, 2.2f), 0.01f)

    val libDown = NavigationAndPhysics.detectAutoStairTraverse(
      prevX = -3.8f,
      prevZ = -8.3f,
      curX = -3.65f,
      curZ = -8.3f,
      currentFloorY = 2.2f,
      world = world,
    )
    assertNotNull("Expected auto-stair plan descending from Timber Library", libDown)
    assertEquals("bridge", libDown!!.targetZoneId)

    // 3. Pit-Lane Garage L-bend descending & ascending
    val garageDown = NavigationAndPhysics.detectAutoStairTraverse(
      prevX = 3.2f,
      prevZ = 4.65f,
      curX = 3.2f,
      curZ = 4.75f,
      currentFloorY = 0.0f,
      world = world,
    )
    assertNotNull("Expected auto-stair plan descending to Pit-Lane Garage", garageDown)
    assertEquals("arena", garageDown!!.targetZoneId)
    val garageEnd = garageDown.waypoints.last()
    assertEquals(-2.4f, NavigationAndPhysics.resolveFloorElevation(garageEnd.first, garageEnd.second, world.floorZones, -2.4f), 0.01f)

    val garageUp = NavigationAndPhysics.detectAutoStairTraverse(
      prevX = 5.35f,
      prevZ = 7.90f,
      curX = 5.35f,
      curZ = 7.80f,
      currentFloorY = -2.4f,
      world = world,
    )
    assertNotNull("Expected auto-stair plan ascending from Pit-Lane Garage", garageUp)
    assertEquals("bridge", garageUp!!.targetZoneId)

    // 4. Backward or idle delta does not trigger auto-climb
    assertNull(
      NavigationAndPhysics.detectAutoStairTraverse(
        prevX = 0f,
        prevZ = 4.72f,
        curX = 0f,
        curZ = 4.72f,
        currentFloorY = 0.0f,
        world = world,
      )
    )

    // 5. 360 Analog Move Stick tests
    assertEquals(0f to 0f, NavigationAndPhysics.computeAnalogMoveStick(0.05f, 0.06f))
    val nearNorth = NavigationAndPhysics.computeAnalogMoveStick(0.06f, 0.90f)
    assertEquals(0f, nearNorth.first, 0.0001f)
    assertTrue(nearNorth.second > 0.7f)
    val diagonal = NavigationAndPhysics.computeAnalogMoveStick(0.75f, 0.75f)
    assertEquals(diagonal.first, diagonal.second, 0.01f)
    assertTrue(diagonal.first > 0.5f)
  }

  @Test
  fun `movement output buffer matches compatibility API and safely reuses storage`() {
    val out = FloatArray(2)

    fun assertSameResult(
      x: Float,
      z: Float,
      dx: Float,
      dz: Float,
      passThroughStations: Boolean = false,
    ) {
      val expected = NavigationAndPhysics.moveWithViewingBuffers(
        currentX = x,
        currentZ = z,
        deltaX = dx,
        deltaZ = dz,
        floorZones = world.floorZones,
        stationBuffers = world.stationBuffers,
        passThroughStations = passThroughStations,
      )
      NavigationAndPhysics.moveWithViewingBuffersInto(
        currentX = x,
        currentZ = z,
        deltaX = dx,
        deltaZ = dz,
        floorZones = world.floorZones,
        stationBuffers = world.stationBuffers,
        passThroughStations = passThroughStations,
        out = out,
      )
      assertEquals(expected.first, out[0], 0.000001f)
      assertEquals(expected.second, out[1], 0.000001f)
    }

    // Open floor, chamfered stairwell corner, and station pass-through all reuse the same buffer.
    assertSameResult(world.spawnX, world.spawnZ, 0.08f, -0.04f)
    assertSameResult(4.28f, 6.18f, -0.35f, 0.28f)
    assertSameResult(-0.63f, -0.70f, 0f, -0.35f, passThroughStations = true)
    assertSameResult(6.45f, 8.15f, 0.35f, 0.35f)
  }

  @Test
  fun `walkable floor allocation-free probes preserve five-point boundary semantics`() {
    fun reference(x: Float, z: Float, floorZones: List<FloorZone>, margin: Float): Boolean {
      if (floorZones.isEmpty()) return x in -11.0f..11.2f && z in -11.0f..14.0f
      val samples = arrayOf(
        x to z,
        (x - margin) to z,
        (x + margin) to z,
        x to (z - margin),
        x to (z + margin),
      )
      return samples.all { (sx, sz) -> floorZones.any { it.contains(sx, sz) } }
    }

    val margins = listOf(0f, 0.24f, 0.75f, 1.5f, -0.35f)
    for (xStep in -24..24) {
      val x = xStep * 0.5f
      for (zStep in -24..28) {
        val z = zStep * 0.5f
        for (margin in margins) {
          assertEquals(
            "Floor probe mismatch at ($x, $z) with margin $margin",
            reference(x, z, world.floorZones, margin),
            NavigationAndPhysics.isInsideWalkableFloor(x, z, world.floorZones, margin),
          )
        }
      }
    }

    // Preserve the legacy rectangular fallback when no explicit floor zones exist.
    for ((x, z) in listOf(-11.1f to 0f, -11f to 0f, 11.2f to 14f, 11.21f to 0f, 0f to 14.01f)) {
      assertEquals(
        reference(x, z, emptyList(), 0.24f),
        NavigationAndPhysics.isInsideWalkableFloor(x, z, emptyList()),
      )
    }
  }

  @Test
  fun `forward vector remains unit length across camera yaw and pitch`() {
    val forward = NavigationAndPhysics.forwardVector(0f, 0f)
    assertEquals(0f, forward.x, 0.0001f)
    assertEquals(0f, forward.y, 0.0001f)
    assertEquals(-1f, forward.z, 0.0001f)

    val right = NavigationAndPhysics.forwardVector(90f, 0f)
    assertEquals(1f, right.x, 0.0001f)
    assertEquals(0f, right.y, 0.0001f)
    assertEquals(0f, right.z, 0.0001f)

    val angled = NavigationAndPhysics.forwardVector(37f, 28f)
    val length = kotlin.math.sqrt(
      angled.x * angled.x + angled.y * angled.y + angled.z * angled.z
    )
    assertEquals(1f, length, 0.0001f)
  }

  @Test
  fun `reused forward vector components match Vec3 camera direction across angle grid`() {
    val scratch = FloatArray(3)
    for (yaw in -180..180 step 15) {
      for (pitch in -80..80 step 10) {
        NavigationAndPhysics.forwardVectorInto(yaw.toFloat(), pitch.toFloat(), scratch)
        val expected = NavigationAndPhysics.forwardVector(yaw.toFloat(), pitch.toFloat())
        assertEquals(expected.x, scratch[0], 0.000001f)
        assertEquals(expected.y, scratch[1], 0.000001f)
        assertEquals(expected.z, scratch[2], 0.000001f)
      }
    }
  }

  @Test
  fun `scalar gaze picking preserves NaN ray miss behavior`() {
    val origin = Vec3(world.spawnX, world.spawnY, world.spawnZ)
    val invalidDirections = listOf(
      Vec3(Float.NaN, 0f, -1f),
      Vec3(0f, Float.NaN, -1f),
      Vec3(0f, 0f, Float.NaN),
    )
    for (direction in invalidDirections) {
      val legacy = NavigationAndPhysics.pickNearestStation(
        Ray(origin, direction), world.stations,
      )?.prop
      val scalar = NavigationAndPhysics.findNearestStation(
        origin.x, origin.y, origin.z,
        direction.x, direction.y, direction.z,
        world.stations,
      )
      assertEquals(legacy?.id, scalar?.id)
      assertEquals(null, scalar)
    }
  }

  @Test
  fun `scalar gaze picking matches Ray picking across origins and directions`() {
    val origins = listOf(
      Vec3(world.spawnX, world.spawnY, world.spawnZ),
      Vec3(0f, 1.62f, 0f),
      Vec3(-5f, 2.5f, -5f),
      Vec3(5f, -1.0f, 8f),
    )
    val directions = listOf(
      Vec3(0f, 0f, -1f),
      Vec3(1f, 0f, 0f),
      Vec3(0f, -0.25f, -1f),
      Vec3(-0.7f, 0.2f, 0.6f),
      Vec3(0.3f, 0.8f, -0.5f),
      Vec3(0f, 1f, 0f),
    )
    for (origin in origins) {
      for (raw in directions) {
        val length = kotlin.math.sqrt(raw.x * raw.x + raw.y * raw.y + raw.z * raw.z)
        val direction = Vec3(raw.x / length, raw.y / length, raw.z / length)
        val expected = NavigationAndPhysics.pickNearestStation(
          Ray(origin, direction), world.stations, maxDistance = 8.5f,
        )?.prop
        val actual = NavigationAndPhysics.findNearestStation(
          origin.x, origin.y, origin.z,
          direction.x, direction.y, direction.z,
          world.stations, maxDistance = 8.5f,
        )
        assertEquals(expected?.id, actual?.id)
      }
    }
  }

  @Test
  fun `zone lookup selects the zone at the matching floor elevation`() {
    val bridge = world.zones.first { it.id == "bridge" }
    val x = (bridge.minX + bridge.maxX) * 0.5f
    val z = (bridge.minZ + bridge.maxZ) * 0.5f
    val found = NavigationAndPhysics.findZoneAt(
      x = x,
      z = z,
      zones = world.zones,
      cameraY = bridge.baseFloorY + AtelierWorldConfig.EYE_HEIGHT,
    )
    assertEquals("bridge", found?.id)
  }

  @Test
  fun `floor elevation lookup preserves current elevation outside all floor zones`() {
    assertEquals(
      1.25f,
      NavigationAndPhysics.resolveFloorElevation(100f, 100f, world.floorZones, 1.25f),
      0.0001f,
    )
  }

  @Test
  fun `gl frame pacer and home press policy respect battery thermal and double-tap home rules`() {
    assertEquals(
      FramePacingAction.SLEEP_INDEFINITE,
      GLFramePacer.decide(isAnimating = true, isPowerSave = false, isThermalThrottled = false, isReducedBackdrop = false, isOpaqueCovered = true).action,
    )
    assertEquals(
      FramePacingAction.SLEEP_INDEFINITE,
      GLFramePacer.decide(isAnimating = false, isPowerSave = true, isThermalThrottled = false, isReducedBackdrop = false, isOpaqueCovered = false).action,
    )
    val idleNormal = GLFramePacer.decide(isAnimating = false, isPowerSave = false, isThermalThrottled = false, isReducedBackdrop = false, isOpaqueCovered = false)
    assertEquals(FramePacingAction.SLEEP_INDEFINITE, idleNormal.action)
    assertEquals(-1L, idleNormal.delayMs)

    val ecoActive = GLFramePacer.decide(isAnimating = true, isPowerSave = true, isThermalThrottled = false, isReducedBackdrop = false, isOpaqueCovered = false)
    assertEquals(FramePacingAction.ACTIVE_INTERVAL_MS, ecoActive.action)
    assertEquals(33L, ecoActive.delayMs)

    val normalActive = GLFramePacer.decide(isAnimating = true, isPowerSave = false, isThermalThrottled = false, isReducedBackdrop = false, isOpaqueCovered = false)
    assertEquals(16L, normalActive.delayMs)

    assertTrue(!HomePressPolicy.shouldResetToDeck(wasAlreadyForeground = false, lastHomeElapsedMs = 100L, nowElapsedMs = 400L))
    assertTrue(!HomePressPolicy.shouldResetToDeck(wasAlreadyForeground = true, lastHomeElapsedMs = -1L, nowElapsedMs = 400L))
    assertTrue(!HomePressPolicy.shouldResetToDeck(wasAlreadyForeground = true, lastHomeElapsedMs = 1000L, nowElapsedMs = 2200L))
    assertTrue(HomePressPolicy.shouldResetToDeck(wasAlreadyForeground = true, lastHomeElapsedMs = 1000L, nowElapsedMs = 1450L))
  }
}
