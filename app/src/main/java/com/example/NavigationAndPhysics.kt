package com.example

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class Ray(val origin: Vec3, val direction: Vec3)

data class PropHit(val prop: StationProp, val distance: Float)

data class FloorHit(
  val zone: ZoneConfig,
  val hitX: Float,
  val hitZ: Float,
  val distance: Float,
)

object NavigationAndPhysics {

  fun forwardVector(yawDeg: Float, pitchDeg: Float): Vec3 {
    val yawRad = Math.toRadians(yawDeg.toDouble())
    val pitchRad = Math.toRadians(pitchDeg.toDouble())
    val cosPitch = cos(pitchRad)
    val fx = (sin(yawRad) * cosPitch).toFloat()
    val fy = sin(pitchRad).toFloat()
    val fz = (-cos(yawRad) * cosPitch).toFloat()
    return normalize(Vec3(fx, fy, fz))
  }

  fun screenPointToRay(
    touchX: Float,
    touchY: Float,
    viewportWidth: Int,
    viewportHeight: Int,
    invViewProjMatrix: FloatArray,
  ): Ray {
    val w = viewportWidth.coerceAtLeast(1).toFloat()
    val h = viewportHeight.coerceAtLeast(1).toFloat()
    val ndcX = (2f * touchX / w) - 1f
    val ndcY = 1f - (2f * touchY / h)

    val nearWorld = FloatArray(4)
    val farWorld = FloatArray(4)
    Matrix.multiplyMV(nearWorld, 0, invViewProjMatrix, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
    Matrix.multiplyMV(farWorld, 0, invViewProjMatrix, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)

    val near = perspectiveDivide(nearWorld)
    val far = perspectiveDivide(farWorld)
    val dir = normalize(Vec3(far.x - near.x, far.y - near.y, far.z - near.z))
    return Ray(near, dir)
  }

  private fun perspectiveDivide(v: FloatArray): Vec3 {
    val w = if (abs(v[3]) < 1e-6f) 1f else v[3]
    return Vec3(v[0] / w, v[1] / w, v[2] / w)
  }

  fun rayIntersectsAabb(ray: Ray, box: Aabb3): Float? {
    var tMin = 0.0f
    var tMax = 38.0f

    fun axisCheck(origin: Float, dir: Float, minB: Float, maxB: Float): Boolean {
      if (abs(dir) < 1e-6f) {
        return origin in minB..maxB
      }
      val invD = 1.0f / dir
      var t0 = (minB - origin) * invD
      var t1 = (maxB - origin) * invD
      if (t0 > t1) {
        val tmp = t0
        t0 = t1
        t1 = tmp
      }
      tMin = maxOf(tMin, t0)
      tMax = minOf(tMax, t1)
      return tMax >= tMin
    }

    if (!axisCheck(ray.origin.x, ray.direction.x, box.minX, box.maxX)) return null
    if (!axisCheck(ray.origin.y, ray.direction.y, box.minY, box.maxY)) return null
    if (!axisCheck(ray.origin.z, ray.direction.z, box.minZ, box.maxZ)) return null

    return if (tMin > 0f) tMin else tMax
  }

  fun pickNearestStation(
    ray: Ray,
    stations: List<StationProp>,
    maxDistance: Float = 8.5f,
  ): PropHit? {
    var best: PropHit? = null
    for (station in stations) {
      val d = rayIntersectsAabb(ray, station.hitBox) ?: continue
      if (d <= maxDistance && (best == null || d < best.distance)) {
        best = PropHit(station, d)
      }
    }
    return best
  }

  fun raycastFloorPoint(ray: Ray, world: AtelierWorld): FloorHit? {
    val zonesById = world.zones.associateBy { it.id }
    var bestHit: FloorHit? = null

    for (fz in world.floorZones) {
      val zone = zonesById[fz.zoneId] ?: continue
      val ox = ray.origin.x
      val oy = ray.origin.y
      val oz = ray.origin.z
      val dx = ray.direction.x
      val dy = ray.direction.y
      val dz = ray.direction.z

      val (num, denom) = when (fz.slopeAxis) {
        FloorSlopeAxis.NONE -> (fz.yStart - oy) to dy
        FloorSlopeAxis.X -> {
          val span = (fz.maxX - fz.minX).coerceAtLeast(0.01f)
          val slope = (fz.yEnd - fz.yStart) / span
          ((fz.yStart + slope * (ox - fz.minX)) - oy) to (dy - slope * dx)
        }
        FloorSlopeAxis.Z -> {
          val span = (fz.maxZ - fz.minZ).coerceAtLeast(0.01f)
          val slope = (fz.yEnd - fz.yStart) / span
          ((fz.yStart + slope * (oz - fz.minZ)) - oy) to (dy - slope * dz)
        }
      }

      if (denom >= -1e-4f) continue
      val t = num / denom
      if (t <= 0.25f || t > 26f) continue
      val hitX = ox + dx * t
      val hitZ = oz + dz * t
      if (fz.contains(hitX, hitZ)) {
        if (bestHit == null || t < bestHit.distance) {
          val margin = if (fz.slopeAxis == FloorSlopeAxis.NONE) 0.30f else 0.12f
          val minSafeX = fz.minX + margin
          val maxSafeX = fz.maxX - margin
          val minSafeZ = fz.minZ + margin
          val maxSafeZ = fz.maxZ - margin
          val safeX = if (minSafeX <= maxSafeX) hitX.coerceIn(minSafeX, maxSafeX) else (fz.minX + fz.maxX) * 0.5f
          val safeZ = if (minSafeZ <= maxSafeZ) hitZ.coerceIn(minSafeZ, maxSafeZ) else (fz.minZ + fz.maxZ) * 0.5f
          bestHit = FloorHit(zone, safeX, safeZ, t)
        }
      }
    }

    if (bestHit != null || world.floorZones.isNotEmpty()) return bestHit

    if (ray.direction.y >= -0.02f) return null
    for (zone in world.zones) {
      val t = (zone.baseFloorY - ray.origin.y) / ray.direction.y
      if (t <= 0.25f || t > 26f) continue
      val hitX = ray.origin.x + ray.direction.x * t
      val hitZ = ray.origin.z + ray.direction.z * t
      if (hitX in zone.minX..zone.maxX && hitZ in zone.minZ..zone.maxZ) {
        if (bestHit == null || t < bestHit.distance) {
          val safeX = hitX.coerceIn(zone.minX + 0.35f, zone.maxX - 0.35f)
          val safeZ = hitZ.coerceIn(zone.minZ + 0.35f, zone.maxZ - 0.35f)
          bestHit = FloorHit(zone, safeX, safeZ, t)
        }
      }
    }
    return bestHit
  }

  fun raycastFloorZone(ray: Ray, world: AtelierWorld): ZoneConfig? = raycastFloorPoint(ray, world)?.zone

  const val STATION_VIEWING_BUFFER = 0.48f
  const val FLOOR_EDGE_MARGIN = 0.24f

  enum class CardinalDirection {
    NONE,
    FORWARD,
    BACKWARD,
    LEFT,
    RIGHT,
  }

  /**
   * Snaps a 2D drag vector strictly onto a single cardinal direction (Forward, Backward, Left, or Right).
   * Returns (strafe, forward) where one component is always 0f to prevent accidental diagonal drift.
   */
  fun lockToCardinal4Way(
    rawStrafe: Float,
    rawForward: Float,
    deadzone: Float = 0.14f,
  ): Pair<Float, Float> {
    val mag = hypot(rawStrafe, rawForward)
    if (mag < deadzone) return 0f to 0f
    val clampedMag = ((mag - deadzone) / (1f - deadzone).coerceAtLeast(0.01f)).coerceIn(0.30f, 1f)
    return if (abs(rawForward) >= abs(rawStrafe)) {
      0f to (if (rawForward >= 0f) clampedMag else -clampedMag)
    } else {
      (if (rawStrafe >= 0f) clampedMag else -clampedMag) to 0f
    }
  }

  fun cardinalDirectionOf(strafe: Float, forward: Float): CardinalDirection {
    if (abs(strafe) < 0.05f && abs(forward) < 0.05f) return CardinalDirection.NONE
    return if (abs(forward) >= abs(strafe)) {
      if (forward >= 0f) CardinalDirection.FORWARD else CardinalDirection.BACKWARD
    } else {
      if (strafe >= 0f) CardinalDirection.RIGHT else CardinalDirection.LEFT
    }
  }

  fun isInsideWalkableFloor(
    x: Float,
    z: Float,
    floorZones: List<FloorZone>,
    margin: Float = FLOOR_EDGE_MARGIN,
  ): Boolean {
    if (floorZones.isEmpty()) return x in -11.0f..11.2f && z in -11.0f..14.0f
    val samples = arrayOf(
      x to z,
      (x - margin) to z,
      (x + margin) to z,
      x to (z - margin),
      x to (z + margin),
    )
    return samples.all { (sx, sz) -> floorZones.any { fz -> fz.contains(sx, sz) } }
  }

  fun isInsideStationViewingBuffer(
    x: Float,
    z: Float,
    stationBuffers: List<Aabb2D>,
    bufferRadius: Float = STATION_VIEWING_BUFFER,
  ): Boolean {
    return stationBuffers.any { box ->
      x > (box.minX - bufferRadius) &&
        x < (box.maxX + bufferRadius) &&
        z > (box.minZ - bufferRadius) &&
        z < (box.maxZ + bufferRadius)
    }
  }

  fun moveWithViewingBuffers(
    currentX: Float,
    currentZ: Float,
    deltaX: Float,
    deltaZ: Float,
    floorZones: List<FloorZone>,
    stationBuffers: List<Aabb2D>,
    bufferRadius: Float = STATION_VIEWING_BUFFER,
    edgeMargin: Float = FLOOR_EDGE_MARGIN,
  ): Pair<Float, Float> {
    fun canStandAt(x: Float, z: Float): Boolean {
      if (!isInsideWalkableFloor(x, z, floorZones, edgeMargin)) return false
      if (isInsideStationViewingBuffer(x, z, stationBuffers, bufferRadius)) return false
      return true
    }

    val targetX = (currentX + deltaX).coerceIn(-11.0f, 11.2f)
    val targetZ = (currentZ + deltaZ).coerceIn(-11.0f, 14.0f)

    if (canStandAt(targetX, targetZ)) return targetX to targetZ

    // Slide smoothly along X or Z independently so desks/walls guide the user rather than snagging
    val canSlideX = abs(deltaX) > 1e-5f && canStandAt(targetX, currentZ)
    val canSlideZ = abs(deltaZ) > 1e-5f && canStandAt(currentX, targetZ)
    if (canSlideX && (!canSlideZ || abs(deltaX) >= abs(deltaZ))) {
      return targetX to currentZ
    }
    if (canSlideZ) {
      return currentX to targetZ
    }

    // If somehow already inside a buffer, gently step toward nearest free edge if target moves outward
    val curBlocked = !canStandAt(currentX, currentZ)
    if (curBlocked) {
      val curPen = bufferPenetrationScore(currentX, currentZ, stationBuffers, bufferRadius)
      val nextPen = bufferPenetrationScore(targetX, targetZ, stationBuffers, bufferRadius)
      if (isInsideWalkableFloor(targetX, targetZ, floorZones, edgeMargin) && nextPen < curPen) {
        return targetX to targetZ
      }
    }
    return currentX to currentZ
  }

  private fun bufferPenetrationScore(
    x: Float,
    z: Float,
    stationBuffers: List<Aabb2D>,
    bufferRadius: Float,
  ): Float {
    var worst = 0f
    for (box in stationBuffers) {
      val dx = minOf(x - (box.minX - bufferRadius), (box.maxX + bufferRadius) - x)
      val dz = minOf(z - (box.minZ - bufferRadius), (box.maxZ + bufferRadius) - z)
      if (dx > 0f && dz > 0f) {
        worst = maxOf(worst, minOf(dx, dz))
      }
    }
    return worst
  }

  @Suppress("UNUSED_PARAMETER")
  fun moveWithWallSliding(
    currentX: Float,
    currentZ: Float,
    deltaX: Float,
    deltaZ: Float,
    colliders: List<Aabb2D>,
    radius: Float = 0.30f,
  ): Pair<Float, Float> {
    val nx = (currentX + deltaX).coerceIn(-11.0f, 11.2f)
    val nz = (currentZ + deltaZ).coerceIn(-11.0f, 14.0f)
    return nx to nz
  }

  fun resolveFloorElevation(
    x: Float,
    z: Float,
    floorZones: List<FloorZone>,
    currentFloorY: Float,
  ): Float {
    val matches = floorZones.filter { it.contains(x, z) }
    if (matches.isEmpty()) return currentFloorY
    return matches.minByOrNull { abs(it.elevationAt(x, z) - currentFloorY) }
      ?.elevationAt(x, z) ?: currentFloorY
  }

  fun smoothCameraElevation(
    currentEyeY: Float,
    targetFloorY: Float,
    dt: Float,
    eyeHeight: Float = AtelierWorldConfig.EYE_HEIGHT,
  ): Float {
    val desiredEyeY = targetFloorY + eyeHeight
    val alpha = 1f - exp(-10f * dt)
    return currentEyeY + (desiredEyeY - currentEyeY) * alpha
  }

  fun glidePitchTowardEyeLevel(
    currentPitchDeg: Float,
    restingPitchDeg: Float = -4.0f,
    dt: Float,
  ): Float {
    val diff = restingPitchDeg - currentPitchDeg
    if (abs(diff) <= 0.25f) return restingPitchDeg
    val alpha = 1f - exp(-2.2f * dt)
    return (currentPitchDeg + diff * alpha).coerceIn(-64f, 64f)
  }

  fun findZoneAt(
    x: Float,
    z: Float,
    zones: List<ZoneConfig>,
    cameraY: Float = AtelierWorldConfig.EYE_HEIGHT,
    eyeHeight: Float = AtelierWorldConfig.EYE_HEIGHT,
  ): ZoneConfig? {
    val footY = cameraY - eyeHeight
    return zones
      .filter { x in it.minX..it.maxX && z in it.minZ..it.maxZ }
      .minByOrNull { abs(it.baseFloorY - footY) }
  }

  fun computeZoneWaypointPathToPoint(
    startX: Float,
    startZ: Float,
    startCameraY: Float,
    targetZone: ZoneConfig,
    targetX: Float,
    targetZ: Float,
    world: AtelierWorld,
  ): List<Pair<Float, Float>> {
    val startZone = findZoneAt(startX, startZ, world.zones, startCameraY) ?: world.zones.first()
    if (startZone.id == targetZone.id) {
      return listOf(targetX to targetZ)
    }

    val byId = world.zones.associateBy { it.id }
    val queue = ArrayDeque<String>()
    val parent = HashMap<String, String?>()
    queue.add(startZone.id)
    parent[startZone.id] = null

    while (queue.isNotEmpty()) {
      val cur = queue.removeFirst()
      if (cur == targetZone.id) break
      val curZone = byId[cur] ?: continue
      for (next in curZone.neighbors) {
        if (!parent.containsKey(next)) {
          parent[next] = cur
          queue.add(next)
        }
      }
    }

    if (!parent.containsKey(targetZone.id)) {
      return listOf(targetX to targetZ)
    }

    val chain = ArrayList<String>()
    var cur: String? = targetZone.id
    while (cur != null) {
      chain.add(cur)
      cur = parent[cur]
    }
    chain.reverse()

    val waypoints = ArrayList<Pair<Float, Float>>()
    for (i in 0 until chain.lastIndex) {
      val from = chain[i]
      val to = chain[i + 1]
      val steps = world.portalSteps[from to to]
      if (steps != null) {
        waypoints.addAll(steps)
      }
      if (i == chain.lastIndex - 1) {
        waypoints.add(targetX to targetZ)
      } else {
        byId[to]?.let { waypoints.add(it.waypointX to it.waypointZ) }
      }
    }
    return waypoints
  }

  fun computeZoneWaypointPath(
    startX: Float,
    startZ: Float,
    startCameraY: Float,
    targetZone: ZoneConfig,
    world: AtelierWorld,
  ): List<Pair<Float, Float>> {
    return computeZoneWaypointPathToPoint(
      startX = startX,
      startZ = startZ,
      startCameraY = startCameraY,
      targetZone = targetZone,
      targetX = targetZone.waypointX,
      targetZ = targetZone.waypointZ,
      world = world,
    )
  }

  fun bearingYawDeg(fromX: Float, fromZ: Float, toX: Float, toZ: Float): Float {
    val dx = toX - fromX
    val dz = toZ - fromZ
    val deg = Math.toDegrees(atan2(dx.toDouble(), (-dz).toDouble())).toFloat()
    return ((deg % 360f) + 360f) % 360f
  }

  fun shortestAngleDeltaDeg(fromDeg: Float, toDeg: Float): Float {
    var delta = (toDeg - fromDeg) % 360f
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    return delta
  }

  data class StationFocusPose(
    val x: Float,
    val z: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
  )

  fun computeStationFocusPose(
    station: StationProp,
    world: AtelierWorld,
    eyeHeight: Float = AtelierWorldConfig.EYE_HEIGHT,
  ): StationFocusPose {
    val zone = world.zones.firstOrNull { it.id == station.zoneId } ?: world.zones.first()
    val zoneFloorZones = world.floorZones.filter { it.zoneId == zone.id }.ifEmpty { world.floorZones }
    val cx = station.hitBox.centerX
    val cy = station.hitBox.centerY
    val cz = station.hitBox.centerZ
    val roomCenterX = (zone.minX + zone.maxX) * 0.5f
    val roomCenterZ = (zone.minZ + zone.maxZ) * 0.5f

    val boxHalfX = (station.colliderBox?.let { (it.maxX - it.minX) * 0.5f }
      ?: ((station.hitBox.maxX - station.hitBox.minX) * 0.5f)).coerceAtLeast(0.25f)
    val boxHalfZ = (station.colliderBox?.let { (it.maxZ - it.minZ) * 0.5f }
      ?: ((station.hitBox.maxZ - station.hitBox.minZ) * 0.5f)).coerceAtLeast(0.25f)

    val dirToCenterX = roomCenterX - cx
    val dirToCenterZ = roomCenterZ - cz
    val centerLen = hypot(dirToCenterX, dirToCenterZ).coerceAtLeast(0.001f)
    val idealDirX = dirToCenterX / centerLen
    val idealDirZ = dirToCenterZ / centerLen

    val radii = floatArrayOf(0.85f, 1.15f, 1.48f, 1.85f, 2.25f)
    var bestX = zone.waypointX
    var bestZ = zone.waypointZ
    var bestScore = Float.NEGATIVE_INFINITY

    for (extraDist in radii) {
      for (step in 0 until 16) {
        val angle = (step / 16.0) * (Math.PI * 2.0)
        val dx = sin(angle).toFloat()
        val dz = cos(angle).toFloat()
        val px = cx + dx * (boxHalfX + STATION_VIEWING_BUFFER + extraDist * 0.55f)
        val pz = cz + dz * (boxHalfZ + STATION_VIEWING_BUFFER + extraDist * 0.55f)

        if (!isInsideWalkableFloor(px, pz, zoneFloorZones)) continue
        if (isInsideStationViewingBuffer(px, pz, world.stationBuffers)) continue

        val floorY = resolveFloorElevation(px, pz, zoneFloorZones, zone.baseFloorY)
        val camY = floorY + eyeHeight
        val rayDir = normalize(Vec3(cx - px, cy - camY, cz - pz))
        val ray = Ray(Vec3(px, camY, pz), rayDir)
        val stationDist = rayIntersectsAabb(ray, station.hitBox) ?: continue

        val occluded = world.wallColliders.any { c ->
          val wallBox = Aabb3(c.minX, floorY - 0.5f, c.minZ, c.maxX, floorY + 3.8f, c.maxZ)
          val hitD = rayIntersectsAabb(ray, wallBox)
          hitD != null && hitD < stationDist - 0.12f
        }
        if (occluded) continue

        val alignScore = dx * idealDirX + dz * idealDirZ
        val distPenalty = abs(stationDist - 1.55f) * 0.45f
        val score = alignScore * 2.0f - distPenalty
        if (score > bestScore) {
          bestScore = score
          bestX = px
          bestZ = pz
        }
      }
    }

    val finalFloorY = resolveFloorElevation(bestX, bestZ, zoneFloorZones, zone.baseFloorY)
    val finalCamY = finalFloorY + eyeHeight
    val horizDist = hypot(cx - bestX, cz - bestZ).coerceAtLeast(0.2f)
    val yawDeg = bearingYawDeg(bestX, bestZ, cx, cz)
    val pitchDeg = Math.toDegrees(atan2((cy - finalCamY).toDouble(), horizDist.toDouble()))
      .toFloat()
      .coerceIn(-28f, 18f)

    return StationFocusPose(x = bestX, z = bestZ, yawDeg = yawDeg, pitchDeg = pitchDeg)
  }

  fun roomStationsInOrder(zoneId: String, stations: List<StationProp>): List<StationProp> {
    return stations.filter { it.zoneId == zoneId }
  }

  fun adjacentStationInRoom(
    currentStationId: String?,
    zoneId: String,
    stations: List<StationProp>,
    step: Int,
  ): StationProp? {
    val roomList = roomStationsInOrder(zoneId, stations)
    if (roomList.isEmpty()) return null
    val curIdx = roomList.indexOfFirst { it.id == currentStationId }
    if (curIdx < 0) return if (step >= 0) roomList.first() else roomList.last()
    val nextIdx = ((curIdx + step) % roomList.size + roomList.size) % roomList.size
    return roomList[nextIdx]
  }

  private fun normalize(v: Vec3): Vec3 {
    val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1e-6f)
    return Vec3(v.x / len, v.y / len, v.z / len)
  }
}
