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
    // The trigonometric construction is unit length by identity:
    // cos²(pitch) * (sin²(yaw) + cos²(yaw)) + sin²(pitch) = 1.
    // Avoid a redundant sqrt and second Vec3 allocation in the per-frame camera path.
    return Vec3(fx, fy, fz)
  }

  /** Writes the camera direction into caller-owned storage for allocation-free frame paths. */
  fun forwardVectorInto(yawDeg: Float, pitchDeg: Float, out: FloatArray) {
    require(out.size >= 3) { "Forward vector output must have at least three components" }
    val yawRad = Math.toRadians(yawDeg.toDouble())
    val pitchRad = Math.toRadians(pitchDeg.toDouble())
    val cosPitch = cos(pitchRad)
    out[0] = (sin(yawRad) * cosPitch).toFloat()
    out[1] = sin(pitchRad).toFloat()
    out[2] = (-cos(yawRad) * cosPitch).toFloat()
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
    val distance = rayAabbDistance(
      ray.origin.x, ray.origin.y, ray.origin.z,
      ray.direction.x, ray.direction.y, ray.direction.z,
      box,
    )
    return if (distance.isNaN()) null else distance
  }

  // NaN is an internal miss sentinel, avoiding nullable Float boxing in tight hit-test loops.
  private fun rayAabbDistance(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    box: Aabb3,
  ): Float {
    var tMin = 0.0f
    var tMax = 38.0f

    if (abs(dx) < 1e-6f) {
      if (ox !in box.minX..box.maxX) return Float.NaN
    } else {
      val invD = 1.0f / dx
      var t0 = (box.minX - ox) * invD
      var t1 = (box.maxX - ox) * invD
      if (t0 > t1) { val tmp = t0; t0 = t1; t1 = tmp }
      tMin = maxOf(tMin, t0)
      tMax = minOf(tMax, t1)
      if (tMax < tMin) return Float.NaN
    }

    if (abs(dy) < 1e-6f) {
      if (oy !in box.minY..box.maxY) return Float.NaN
    } else {
      val invD = 1.0f / dy
      var t0 = (box.minY - oy) * invD
      var t1 = (box.maxY - oy) * invD
      if (t0 > t1) { val tmp = t0; t0 = t1; t1 = tmp }
      tMin = maxOf(tMin, t0)
      tMax = minOf(tMax, t1)
      if (tMax < tMin) return Float.NaN
    }

    if (abs(dz) < 1e-6f) {
      if (oz !in box.minZ..box.maxZ) return Float.NaN
    } else {
      val invD = 1.0f / dz
      var t0 = (box.minZ - oz) * invD
      var t1 = (box.maxZ - oz) * invD
      if (t0 > t1) { val tmp = t0; t0 = t1; t1 = tmp }
      tMin = maxOf(tMin, t0)
      tMax = minOf(tMax, t1)
      if (tMax < tMin) return Float.NaN
    }

    return if (tMin > 0f) tMin else tMax
  }

  /** Returns only the nearest prop, avoiding Ray, Vec3, and PropHit allocations in per-frame gaze. */
  fun findNearestStation(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    stations: List<StationProp>,
    maxDistance: Float = 8.5f,
  ): StationProp? {
    var best: StationProp? = null
    var bestDistance = Float.POSITIVE_INFINITY
    for (station in stations) {
      val distance = rayAabbDistance(ox, oy, oz, dx, dy, dz, station.hitBox)
      if (!distance.isNaN() && distance <= maxDistance && distance < bestDistance) {
        best = station
        bestDistance = distance
      }
    }
    return best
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

  /**
   * 360-degree analog thumb stick with circular deadzone and soft cardinal stabilization (±14°),
   * enabling effortless straight corridor walking and fluid diagonal navigation.
   */
  fun computeAnalogMoveStick(
    rawStrafe: Float,
    rawForward: Float,
    deadzone: Float = 0.12f,
    cardinalAssistDeg: Float = 14f,
  ): Pair<Float, Float> {
    val rawMag = hypot(rawStrafe, rawForward)
    if (rawMag < deadzone) return 0f to 0f
    val normMag = ((rawMag - deadzone) / (1f - deadzone).coerceAtLeast(0.01f)).coerceIn(0.25f, 1f)
    val ux = rawStrafe / rawMag
    val uy = rawForward / rawMag
    val assistSin = sin(Math.toRadians(cardinalAssistDeg.toDouble())).toFloat()
    return when {
      abs(ux) <= assistSin && abs(uy) >= abs(ux) -> {
        0f to (if (uy >= 0f) normMag else -normMag)
      }
      abs(uy) <= assistSin && abs(ux) > abs(uy) -> {
        (if (ux >= 0f) normMag else -normMag) to 0f
      }
      else -> {
        (ux * normMag) to (uy * normMag)
      }
    }
  }

  data class StairAutoTraversePlan(
    val targetZoneId: String,
    val waypoints: List<Pair<Float, Float>>,
    val arrivalYawDeg: Float,
    val arrivalPitchDeg: Float,
    val label: String,
  )

  /**
   * Detects when manual walking steps onto any stairway or L-turn stair threshold and returns a
   * smooth multi-point traversal plan to glide cleanly up or down onto the opposite landing.
   */
  fun detectAutoStairTraverse(
    prevX: Float,
    prevZ: Float,
    curX: Float,
    curZ: Float,
    currentFloorY: Float,
    world: AtelierWorld,
  ): StairAutoTraversePlan? {
    val dx = curX - prevX
    val dz = curZ - prevZ
    if (hypot(dx, dz) < 0.0015f) return null

    // 1. AI Observatory Stairs (Z = 4.2..6.2, X = -1.5..1.5, Y = 0.0 -> -0.8)
    if (curX in -1.42f..1.42f) {
      if (curZ in 4.22f..4.95f && dz > 0.0015f && currentFloorY > -0.35f) {
        val ai = world.zones.firstOrNull { it.id == "aicore" }
        return StairAutoTraversePlan(
          targetZoneId = "aicore",
          waypoints = listOf((ai?.waypointX ?: 0.0f) to (ai?.waypointZ ?: 6.50f)),
          arrivalYawDeg = ai?.arrivalYawDeg ?: 180f,
          arrivalPitchDeg = ai?.arrivalPitchDeg ?: -8f,
          label = "AI Lab Stairs",
        )
      }
      if (curZ in 5.45f..6.18f && dz < -0.0015f && currentFloorY < -0.45f) {
        return StairAutoTraversePlan(
          targetZoneId = "bridge",
          waypoints = listOf(0.0f to 3.45f),
          arrivalYawDeg = 0f,
          arrivalPitchDeg = -6f,
          label = "Ship Deck Stairs",
        )
      }
    }

    // 2. Timber Library Mezzanine Stairs (X = -4.2..-2.2, Z = -9.4..-4.2, Y = 0.0 -> +2.2)
    if (curX in -4.16f..-2.24f && curZ in -5.20f..-4.22f && dz < -0.0015f && currentFloorY < 0.85f) {
      val sanctuary = world.zones.firstOrNull { it.id == "sanctuary" }
      return StairAutoTraversePlan(
        targetZoneId = "sanctuary",
        waypoints = listOf(-3.20f to -8.30f, (sanctuary?.waypointX ?: -4.85f) to (sanctuary?.waypointZ ?: -8.30f)),
        arrivalYawDeg = sanctuary?.arrivalYawDeg ?: -90f,
        arrivalPitchDeg = sanctuary?.arrivalPitchDeg ?: -6f,
        label = "Library Stairs",
      )
    }
    if (curZ in -9.32f..-7.25f && curX in -4.18f..-3.10f && dx > 0.0015f && currentFloorY > 1.55f) {
      return StairAutoTraversePlan(
        targetZoneId = "bridge",
        waypoints = listOf(-3.20f to -8.30f, -3.20f to -3.45f),
        arrivalYawDeg = 180f,
        arrivalPitchDeg = -6f,
        label = "Ship Deck Stairs",
      )
    }

    // 3. Pit-Lane Garage L-Bend & Stairs (Vestibule X=2.2..4.35 Z=4.15..6.15 -> Ramp X=4.15..6.45 Z=4.2..8.25, Y=0.0 -> -2.4)
    val arena = world.zones.firstOrNull { it.id == "arena" }
    val arenaEnd = (arena?.waypointX ?: 5.35f) to (arena?.waypointZ ?: 8.75f)
    if (curX in 2.22f..4.20f && curZ in 4.22f..5.10f && dz > 0.0015f && currentFloorY > -0.50f) {
      return StairAutoTraversePlan(
        targetZoneId = "arena",
        waypoints = listOf(3.20f to 5.20f, 5.35f to 5.20f, arenaEnd),
        arrivalYawDeg = arena?.arrivalYawDeg ?: 148f,
        arrivalPitchDeg = arena?.arrivalPitchDeg ?: -6f,
        label = "Garage Stairs",
      )
    }
    if (curX in 4.20f..6.40f && curZ in 4.85f..5.95f && dz > 0.0015f && currentFloorY > -0.80f) {
      return StairAutoTraversePlan(
        targetZoneId = "arena",
        waypoints = listOf(5.35f to 5.45f, arenaEnd),
        arrivalYawDeg = arena?.arrivalYawDeg ?: 148f,
        arrivalPitchDeg = arena?.arrivalPitchDeg ?: -6f,
        label = "Garage Stairs",
      )
    }
    if (curX in 4.22f..6.42f && curZ in 7.35f..8.22f && dz < -0.0015f && currentFloorY < -1.55f) {
      return StairAutoTraversePlan(
        targetZoneId = "bridge",
        waypoints = listOf(5.35f to 5.20f, 3.20f to 5.20f, 3.20f to 3.45f),
        arrivalYawDeg = 0f,
        arrivalPitchDeg = -6f,
        label = "Ship Deck Stairs",
      )
    }

    return null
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
    // Keep the center and four edge probes allocation-free. This path is evaluated
    // repeatedly during movement, so avoid temporary arrays, Pairs, and iterator chains.
    fun coveredByFloor(sampleX: Float, sampleZ: Float): Boolean {
      for (floorZone in floorZones) {
        if (floorZone.contains(sampleX, sampleZ)) return true
      }
      return false
    }

    return coveredByFloor(x, z) &&
      coveredByFloor(x - margin, z) &&
      coveredByFloor(x + margin, z) &&
      coveredByFloor(x, z - margin) &&
      coveredByFloor(x, z + margin)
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

  private val CHAMFER_OFFSETS_RAD = doubleArrayOf(
    Math.toRadians(30.0),
    Math.toRadians(-30.0),
    Math.toRadians(52.0),
    Math.toRadians(-52.0),
    Math.toRadians(76.0),
    Math.toRadians(-76.0),
  )

  fun moveWithViewingBuffers(
    currentX: Float,
    currentZ: Float,
    deltaX: Float,
    deltaZ: Float,
    floorZones: List<FloorZone>,
    stationBuffers: List<Aabb2D>,
    bufferRadius: Float = STATION_VIEWING_BUFFER,
    edgeMargin: Float = FLOOR_EDGE_MARGIN,
    passThroughStations: Boolean = false,
  ): Pair<Float, Float> {
    val out = FloatArray(2)
    moveWithViewingBuffersInto(
      currentX, currentZ, deltaX, deltaZ, floorZones, stationBuffers,
      bufferRadius, edgeMargin, passThroughStations, out,
    )
    return out[0] to out[1]
  }

  /** Writes the resolved movement position into caller-owned storage for allocation-free frame paths. */
  fun moveWithViewingBuffersInto(
    currentX: Float,
    currentZ: Float,
    deltaX: Float,
    deltaZ: Float,
    floorZones: List<FloorZone>,
    stationBuffers: List<Aabb2D>,
    bufferRadius: Float = STATION_VIEWING_BUFFER,
    edgeMargin: Float = FLOOR_EDGE_MARGIN,
    passThroughStations: Boolean = false,
    out: FloatArray,
  ) {
    if (out.size < 2) throw IllegalArgumentException("Movement output must have at least two components")
    val activeBuffers = if (passThroughStations) emptyList() else stationBuffers
    val targetX = (currentX + deltaX).coerceIn(-11.0f, 11.2f)
    val targetZ = (currentZ + deltaZ).coerceIn(-11.0f, 14.0f)

    if (canStandAt(targetX, targetZ, floorZones, activeBuffers, bufferRadius, edgeMargin)) {
      out[0] = targetX
      out[1] = targetZ
      return
    }

    // Slide smoothly along X or Z independently so desks/walls guide the user rather than snagging.
    val canSlideX = abs(deltaX) > 1e-5f &&
      canStandAt(targetX, currentZ, floorZones, activeBuffers, bufferRadius, edgeMargin)
    val canSlideZ = abs(deltaZ) > 1e-5f &&
      canStandAt(currentX, targetZ, floorZones, activeBuffers, bufferRadius, edgeMargin)
    if (canSlideX && (!canSlideZ || abs(deltaX) >= abs(deltaZ))) {
      out[0] = targetX
      out[1] = currentZ
      return
    }
    if (canSlideZ) {
      out[0] = currentX
      out[1] = targetZ
      return
    }

    // Chamfered corner-sliding preserves the established doorway/stairwell tangent order.
    // Pure orthogonal approaches into a station viewing buffer still stop squarely.
    val stepLen = hypot(deltaX, deltaZ)
    val hitFloorBoundary = !isInsideWalkableFloor(targetX, targetZ, floorZones, edgeMargin)
    val isObliquePush = abs(deltaX) > 1e-5f && abs(deltaZ) > 1e-5f
    if (stepLen > 1e-5f && (hitFloorBoundary || isObliquePush)) {
      val baseAngle = atan2(deltaZ.toDouble(), deltaX.toDouble())
      for (offset in CHAMFER_OFFSETS_RAD) {
        val ang = baseAngle + offset
        val cx = (currentX + (cos(ang) * stepLen * 0.85).toFloat()).coerceIn(-11.0f, 11.2f)
        val cz = (currentZ + (sin(ang) * stepLen * 0.85).toFloat()).coerceIn(-11.0f, 14.0f)
        if (canStandAt(cx, cz, floorZones, activeBuffers, bufferRadius, edgeMargin)) {
          out[0] = cx
          out[1] = cz
          return
        }
      }
    }

    // If already inside a buffer, allow movement outward when penetration decreases.
    val curBlocked = !canStandAt(currentX, currentZ, floorZones, activeBuffers, bufferRadius, edgeMargin)
    if (curBlocked) {
      val curPen = bufferPenetrationScore(currentX, currentZ, activeBuffers, bufferRadius)
      val nextPen = bufferPenetrationScore(targetX, targetZ, activeBuffers, bufferRadius)
      if (isInsideWalkableFloor(targetX, targetZ, floorZones, edgeMargin) && nextPen < curPen) {
        out[0] = targetX
        out[1] = targetZ
        return
      }
    }
    out[0] = currentX
    out[1] = currentZ
  }

  private fun canStandAt(
    x: Float,
    z: Float,
    floorZones: List<FloorZone>,
    activeBuffers: List<Aabb2D>,
    bufferRadius: Float,
    edgeMargin: Float,
  ): Boolean {
    if (!isInsideWalkableFloor(x, z, floorZones, edgeMargin)) return false
    if (isInsideStationViewingBuffer(x, z, activeBuffers, bufferRadius)) return false
    return true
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
    // Floor resolution can run repeatedly while planning movement. Scan in place instead
    // of allocating a filtered list and invoking minByOrNull with a selector lambda.
    var bestElevation = currentFloorY
    var bestDelta = Float.POSITIVE_INFINITY
    for (floorZone in floorZones) {
      if (!floorZone.contains(x, z)) continue
      val elevation = floorZone.elevationAt(x, z)
      val delta = abs(elevation - currentFloorY)
      if (delta < bestDelta) {
        bestDelta = delta
        bestElevation = elevation
      }
    }
    return bestElevation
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
    var bestZone: ZoneConfig? = null
    var bestFloorDelta = Float.POSITIVE_INFINITY
    for (zone in zones) {
      if (x !in zone.minX..zone.maxX || z !in zone.minZ..zone.maxZ) continue
      val floorDelta = abs(zone.baseFloorY - footY)
      if (floorDelta < bestFloorDelta) {
        bestZone = zone
        bestFloorDelta = floorDelta
      }
    }
    return bestZone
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

  /**
   * Resolves the doorway-threshold landing pose for entering [targetZone].
   * When returning to the Ship Deck ("bridge") from an adjacent wing, places the camera
   * just inside that wing's Ship Deck doorway facing inward across the deck.
   */
  fun resolveZoneArrivalPose(
    fromX: Float,
    fromZ: Float,
    fromCameraY: Float,
    targetZone: ZoneConfig,
    world: AtelierWorld,
  ): StationFocusPose {
    val startZoneId = findZoneAt(fromX, fromZ, world.zones, fromCameraY)?.id
    if (targetZone.id == "bridge" && startZoneId != null && startZoneId != "bridge") {
      return when (startZoneId) {
        "foundry" -> StationFocusPose(-3.45f, 0.0f, 90.0f, -6.0f)
        "studio" -> StationFocusPose(3.45f, 0.0f, -90.0f, -6.0f)
        "sanctuary" -> StationFocusPose(-3.20f, -3.45f, 180.0f, -6.0f)
        "vault" -> StationFocusPose(2.55f, -3.45f, 180.0f, -6.0f)
        "aicore" -> StationFocusPose(0.0f, 3.45f, 0.0f, -6.0f)
        "arena" -> StationFocusPose(3.20f, 3.45f, 0.0f, -6.0f)
        else -> StationFocusPose(targetZone.waypointX, targetZone.waypointZ, targetZone.arrivalYawDeg, targetZone.arrivalPitchDeg)
      }
    }
    return StationFocusPose(
      x = targetZone.waypointX,
      z = targetZone.waypointZ,
      yawDeg = targetZone.arrivalYawDeg,
      pitchDeg = targetZone.arrivalPitchDeg,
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
