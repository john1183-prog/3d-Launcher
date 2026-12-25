package com.example

import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin

data class Vec3(val x: Float, val y: Float, val z: Float)

data class Aabb3(
  val minX: Float,
  val minY: Float,
  val minZ: Float,
  val maxX: Float,
  val maxY: Float,
  val maxZ: Float,
) {
  val centerX: Float get() = (minX + maxX) * 0.5f
  val centerY: Float get() = (minY + maxY) * 0.5f
  val centerZ: Float get() = (minZ + maxZ) * 0.5f
}

data class Aabb2D(
  val minX: Float,
  val minZ: Float,
  val maxX: Float,
  val maxZ: Float,
)

enum class TextureKind {
  SOLID,
  CONCRETE_FLOOR,
  CONCRETE_WALL,
  OAK_TIMBER,
  GRID_STEEL,
  GARAGE_FLOOR,
  BOOK_SPINES,
  GLASS_SKY,
  CAMERA_BADGE,
  CLOCK_SCREEN,
  MAP_TOPO,
  COMMS_PANEL,
  SOCIAL_PANEL,
  BROWSER_VISOR,
  FABRICATOR_SCREEN,
  ARRIVAL_TRAY,
  REACTOR_SCREEN,
  DEV_TERMINAL,
  GITHUB_MATRIX,
  KINEMATICS_DECK,
  DRAFTING_CANVAS,
  AUDIO_VU,
  SANCTUARY_LECTERN,
  SANCTUARY_SHELF,
  SAFE_VAULT,
  TELECOM_PATCH,
  RACING_COCKPIT,
  WAR_TABLE,
  CINEMA_WALL,
  JUKEBOX_TOWER,
  AI_CRYSTAL_CORE,
  DOOR_PORTAL,
  DECK_LOGBOOK,
  DOOR_BRIDGE,
  DOOR_GARAGE,
  DOOR_AI,
  DOOR_LIBRARY,
  DOOR_WORKSHOP,
  DOOR_STUDIO,
  DOOR_VAULT,
  HALO_0,
  HALO_1,
  HALO_2,
  HALO_3,
  HALO_4,
  BRIDGE_WIDGET,
  SANCTUARY_WIDGET,
  POSTER_0,
  POSTER_1,
  POSTER_2,
  SOCKET_DEFAULT,
}

enum class PropAction {
  LAUNCH_CAMERA,
  LAUNCH_HALO_SLOT,
  LAUNCH_ARRIVAL,
  OPEN_DRAWER,
  OPEN_DOOR,
  CYCLE_WEATHER,
  OPEN_SETTINGS,
  TOGGLE_LAMP,
  LAUNCH_BIOMETRIC_CONFIRMATION,
  LAUNCH_STATION_APP,
  OPEN_WIDGETS,
  EDIT_POSTER,
}

enum class FloorSlopeAxis {
  NONE,
  X,
  Z,
}

data class FloorZone(
  val id: String,
  val zoneId: String,
  val minX: Float,
  val minZ: Float,
  val maxX: Float,
  val maxZ: Float,
  val yStart: Float,
  val yEnd: Float,
  val slopeAxis: FloorSlopeAxis = FloorSlopeAxis.NONE,
) {
  fun elevationAt(x: Float, z: Float): Float {
    return when (slopeAxis) {
      FloorSlopeAxis.NONE -> yStart
      FloorSlopeAxis.X -> {
        val t = ((x - minX) / (maxX - minX).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        yStart + (yEnd - yStart) * t
      }
      FloorSlopeAxis.Z -> {
        val t = ((z - minZ) / (maxZ - minZ).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        yStart + (yEnd - yStart) * t
      }
    }
  }

  fun contains(x: Float, z: Float): Boolean = x in minX..maxX && z in minZ..maxZ
}

data class ZoneConfig(
  val id: String,
  val name: String,
  val shortCode: String,
  val compactLabel: String,
  val minX: Float,
  val minZ: Float,
  val maxX: Float,
  val maxZ: Float,
  val baseFloorY: Float,
  val ceilingY: Float,
  val waypointX: Float,
  val waypointZ: Float,
  val arrivalYawDeg: Float = 0f,
  val arrivalPitchDeg: Float = -6f,
  val floorColor: Int,
  val wallColor: Int,
  val ceilingColor: Int,
  val accentColor: Int,
  val floorTexture: TextureKind,
  val isSanctuary: Boolean = false,
  val neighbors: List<String>,
)

data class BoxSpec(
  val minX: Float,
  val minY: Float,
  val minZ: Float,
  val maxX: Float,
  val maxY: Float,
  val maxZ: Float,
  val color: Int,
  val texture: TextureKind = TextureKind.SOLID,
  val emissive: Float = 0f,
  val collider: Boolean = false,
  val isConduit: Boolean = false,
  val isSkyGlass: Boolean = false,
  val isTerrainMesh: Boolean = false,
  val isAcousticAccent: Boolean = false,
  val isShadowQuad: Boolean = false,
  val zoneId: String? = null,
)

data class StationProp(
  val id: String,
  val zoneId: String,
  val title: String,
  val subtitle: String,
  val categoryHint: String,
  val action: PropAction,
  val dockIndex: Int = -1,
  val targetZoneId: String? = null,
  val keywords: List<String> = emptyList(),
  val preferWorkProfile: Boolean? = null,
  val isAiCrystal: Boolean = false,
  val isSocialAccent: Boolean = false,
  val isDynamicSocket: Boolean = false,
  val accentColor: Int = 0xFFE2A84B.toInt(),
  val hitBox: Aabb3,
  val colliderBox: Aabb2D? = null,
  val parts: List<BoxSpec>,
)

data class SocketRailSpec(
  val id: String,
  val zoneId: String,
  val originX: Float,
  val originY: Float,
  val originZ: Float,
  val stepX: Float,
  val stepZ: Float,
  val normalX: Float,
  val normalZ: Float,
  val maxSlots: Int,
  val categoryBuckets: List<String>,
)

data class AtelierWorld(
  val spawnX: Float,
  val spawnY: Float,
  val spawnZ: Float,
  val spawnYawDeg: Float,
  val spawnPitchDeg: Float,
  val zones: List<ZoneConfig>,
  val floorZones: List<FloorZone>,
  val architectureBoxes: List<BoxSpec> = emptyList(),
  val stations: List<StationProp> = emptyList(),
  val socketRails: List<SocketRailSpec> = emptyList(),
  val wallColliders: List<Aabb2D> = emptyList(),
  val stationBuffers: List<Aabb2D> = emptyList(),
  val portalSteps: Map<Pair<String, String>, List<Pair<Float, Float>>>,
)

object AtelierWorldConfig {

  const val EYE_HEIGHT = 1.62f

  const val DEFAULT_WORLD_JSON: String = """
{
  "spawn": { "x": 0.0, "y": 1.62, "z": 2.55, "yaw": 0.0, "pitch": -6.0 },
  "zones": [
    {
      "id": "bridge",
      "name": "The Ship Deck",
      "shortCode": "DECK • Y+0.0",
      "compactLabel": "Ship Deck",
      "minX": -4.2, "minZ": -4.2, "maxX": 4.2, "maxZ": 4.2,
      "baseFloorY": 0.0, "ceilingY": 4.0,
      "waypointX": 0.0, "waypointZ": 3.45,
      "arrivalYaw": 0.0, "arrivalPitch": -6.0,
      "floorColor": "#634631",
      "wallColor": "#28201A",
      "ceilingColor": "#1A1410",
      "accentColor": "#E2A84B",
      "floorTexture": "OAK_TIMBER",
      "isSanctuary": false,
      "neighbors": ["aicore", "foundry", "studio", "sanctuary", "vault", "arena"]
    },
    {
      "id": "aicore",
      "name": "Smart AI Observatory",
      "shortCode": "AI LAB • Y-0.8",
      "compactLabel": "AI Lab",
      "minX": -3.6, "minZ": 6.2, "maxX": 3.6, "maxZ": 12.6,
      "baseFloorY": -0.8, "ceilingY": 3.6,
      "waypointX": 0.0, "waypointZ": 6.50,
      "arrivalYaw": 180.0, "arrivalPitch": -8.0,
      "floorColor": "#141D26",
      "wallColor": "#18222D",
      "ceilingColor": "#101720",
      "accentColor": "#4BB6B8",
      "floorTexture": "GRID_STEEL",
      "isSanctuary": false,
      "neighbors": ["bridge"]
    },
    {
      "id": "foundry",
      "name": "Craft & Code Workshop",
      "shortCode": "WORKSHOP • Y+0.0",
      "compactLabel": "Workshop",
      "minX": -11.2, "minZ": -3.6, "maxX": -4.2, "maxZ": 3.6,
      "baseFloorY": 0.0, "ceilingY": 3.8,
      "waypointX": -4.85, "waypointZ": 0.0,
      "arrivalYaw": -90.0, "arrivalPitch": -6.0,
      "floorColor": "#24252A",
      "wallColor": "#282623",
      "ceilingColor": "#181614",
      "accentColor": "#E2A84B",
      "floorTexture": "CONCRETE_FLOOR",
      "isSanctuary": false,
      "neighbors": ["bridge"]
    },
    {
      "id": "studio",
      "name": "Acoustics & Art Studio",
      "shortCode": "STUDIO • Y+0.0",
      "compactLabel": "Studio",
      "minX": 4.2, "minZ": -3.6, "maxX": 11.2, "maxZ": 3.6,
      "baseFloorY": 0.0, "ceilingY": 3.8,
      "waypointX": 4.85, "waypointZ": 0.0,
      "arrivalYaw": 90.0, "arrivalPitch": -6.0,
      "floorColor": "#362B23",
      "wallColor": "#2F2621",
      "ceilingColor": "#1B1714",
      "accentColor": "#D9794A",
      "floorTexture": "OAK_TIMBER",
      "isSanctuary": false,
      "neighbors": ["bridge"]
    },
    {
      "id": "sanctuary",
      "name": "Timber Library & Sanctuary",
      "shortCode": "LIBRARY • Y+2.2",
      "compactLabel": "Library",
      "minX": -11.0, "minZ": -9.4, "maxX": -4.2, "maxZ": -4.2,
      "baseFloorY": 2.2, "ceilingY": 5.6,
      "waypointX": -4.85, "waypointZ": -8.3,
      "arrivalYaw": -90.0, "arrivalPitch": -6.0,
      "floorColor": "#6A4B34",
      "wallColor": "#344239",
      "ceilingColor": "#242D28",
      "accentColor": "#E2A84B",
      "floorTexture": "OAK_TIMBER",
      "isSanctuary": true,
      "neighbors": ["bridge"]
    },
    {
      "id": "vault",
      "name": "Captain's Safe & Reactor",
      "shortCode": "VAULT • Y+0.0",
      "compactLabel": "Vault",
      "minX": -1.8, "minZ": -11.2, "maxX": 4.6, "maxZ": -4.2,
      "baseFloorY": 0.0, "ceilingY": 3.8,
      "waypointX": 2.55, "waypointZ": -4.95,
      "arrivalYaw": 0.0, "arrivalPitch": -6.0,
      "floorColor": "#1C2127",
      "wallColor": "#24262B",
      "ceilingColor": "#14161A",
      "accentColor": "#E2A84B",
      "floorTexture": "GRID_STEEL",
      "isSanctuary": false,
      "neighbors": ["bridge"]
    },
    {
      "id": "arena",
      "name": "Pit-Lane Garage & Cinema",
      "shortCode": "GARAGE • Y-2.4",
      "compactLabel": "Garage",
      "minX": 4.2, "minZ": 8.2, "maxX": 11.4, "maxZ": 14.2,
      "baseFloorY": -2.4, "ceilingY": 2.4,
      "waypointX": 5.35, "waypointZ": 8.75,
      "arrivalYaw": 148.0, "arrivalPitch": -6.0,
      "floorColor": "#25262E",
      "wallColor": "#1E2028",
      "ceilingColor": "#111218",
      "accentColor": "#DF6B52",
      "floorTexture": "GARAGE_FLOOR",
      "isSanctuary": false,
      "neighbors": ["bridge"]
    }
  ],
  "floorZones": [
    { "id": "fz_bridge", "zoneId": "bridge", "minX": -4.2, "minZ": -4.2, "maxX": 4.2, "maxZ": 4.2, "yStart": 0.0, "yEnd": 0.0, "slopeAxis": "NONE" },
    { "id": "fz_ramp_aicore", "zoneId": "aicore", "minX": -1.5, "minZ": 4.2, "maxX": 1.5, "maxZ": 6.2, "yStart": 0.0, "yEnd": -0.8, "slopeAxis": "Z" },
    { "id": "fz_aicore", "zoneId": "aicore", "minX": -3.6, "minZ": 6.2, "maxX": 3.6, "maxZ": 12.6, "yStart": -0.8, "yEnd": -0.8, "slopeAxis": "NONE" },
    { "id": "fz_foundry", "zoneId": "foundry", "minX": -11.2, "minZ": -3.6, "maxX": -4.2, "maxZ": 3.6, "yStart": 0.0, "yEnd": 0.0, "slopeAxis": "NONE" },
    { "id": "fz_studio", "zoneId": "studio", "minX": 4.2, "minZ": -3.6, "maxX": 11.2, "maxZ": 3.6, "yStart": 0.0, "yEnd": 0.0, "slopeAxis": "NONE" },
    { "id": "fz_ramp_sanctuary", "zoneId": "sanctuary", "minX": -4.2, "minZ": -9.4, "maxX": -2.2, "maxZ": -4.2, "yStart": 2.2, "yEnd": 0.0, "slopeAxis": "Z" },
    { "id": "fz_sanctuary", "zoneId": "sanctuary", "minX": -11.0, "minZ": -9.4, "maxX": -4.2, "maxZ": -4.2, "yStart": 2.2, "yEnd": 2.2, "slopeAxis": "NONE" },
    { "id": "fz_vault", "zoneId": "vault", "minX": -1.8, "minZ": -11.2, "maxX": 4.6, "maxZ": -4.2, "yStart": 0.0, "yEnd": 0.0, "slopeAxis": "NONE" },
    { "id": "fz_arena_vestibule", "zoneId": "arena", "minX": 2.2, "minZ": 4.15, "maxX": 4.35, "maxZ": 6.15, "yStart": 0.0, "yEnd": 0.0, "slopeAxis": "NONE" },
    { "id": "fz_arena_chamfer_top", "zoneId": "arena", "minX": 3.85, "minZ": 4.15, "maxX": 4.65, "maxZ": 6.00, "yStart": 0.0, "yEnd": 0.0, "slopeAxis": "NONE" },
    { "id": "fz_ramp_arena", "zoneId": "arena", "minX": 4.15, "minZ": 4.2, "maxX": 6.45, "maxZ": 8.25, "yStart": 0.0, "yEnd": -2.4, "slopeAxis": "Z" },
    { "id": "fz_arena_chamfer_bot", "zoneId": "arena", "minX": 4.2, "minZ": 7.95, "maxX": 6.75, "maxZ": 8.55, "yStart": -2.4, "yEnd": -2.4, "slopeAxis": "NONE" },
    { "id": "fz_arena", "zoneId": "arena", "minX": 4.2, "minZ": 8.2, "maxX": 11.4, "maxZ": 14.2, "yStart": -2.4, "yEnd": -2.4, "slopeAxis": "NONE" }
  ],
  "portals": [
    { "from": "bridge", "to": "aicore", "via": [[0.0, 3.6], [0.0, 6.50]] },
    { "from": "aicore", "to": "bridge", "via": [[0.0, 6.50], [0.0, 3.45]] },
    { "from": "bridge", "to": "foundry", "via": [[-3.45, 0.0], [-4.85, 0.0]] },
    { "from": "foundry", "to": "bridge", "via": [[-4.85, 0.0], [-3.45, 0.0]] },
    { "from": "bridge", "to": "studio", "via": [[3.45, 0.0], [4.85, 0.0]] },
    { "from": "studio", "to": "bridge", "via": [[4.85, 0.0], [3.45, 0.0]] },
    { "from": "bridge", "to": "sanctuary", "via": [[-3.2, -3.5], [-3.2, -8.3], [-4.85, -8.3]] },
    { "from": "sanctuary", "to": "bridge", "via": [[-4.85, -8.3], [-3.2, -8.3], [-3.2, -3.45]] },
    { "from": "bridge", "to": "vault", "via": [[2.55, -3.45], [2.55, -4.95]] },
    { "from": "vault", "to": "bridge", "via": [[2.55, -4.95], [2.55, -3.45]] },
    { "from": "bridge", "to": "arena", "via": [[3.2, 3.5], [3.2, 5.2], [5.35, 5.2], [5.35, 8.75]] },
    { "from": "arena", "to": "bridge", "via": [[5.35, 8.75], [5.35, 5.2], [3.2, 5.2], [3.2, 3.45]] }
  ]
}
"""

  fun parse(jsonText: String = DEFAULT_WORLD_JSON): AtelierWorld =
    completeScene(parseMetadata(jsonText))

  /**
   * Parses only navigation metadata needed by the interactive 2D shell.
   * Architecture, station geometry and collider derivation are deliberately
   * deferred to [completeScene] so startup can schedule them off the main thread.
   */
  fun parseMetadata(jsonText: String = DEFAULT_WORLD_JSON): AtelierWorld {
    val root = JSONObject(jsonText)
    val spawn = root.getJSONObject("spawn")
    val spawnX = spawn.getDouble("x").toFloat()
    val spawnY = spawn.getDouble("y").toFloat()
    val spawnZ = spawn.getDouble("z").toFloat()
    val spawnYaw = spawn.getDouble("yaw").toFloat()
    val spawnPitch = spawn.getDouble("pitch").toFloat()

    val zones = mutableListOf<ZoneConfig>()
    val zonesArr = root.getJSONArray("zones")
    for (i in 0 until zonesArr.length()) {
      val z = zonesArr.getJSONObject(i)
      val neighborsArr = z.getJSONArray("neighbors")
      val neighbors = List(neighborsArr.length()) { idx -> neighborsArr.getString(idx) }
      zones.add(
        ZoneConfig(
          id = z.getString("id"),
          name = z.getString("name"),
          shortCode = z.getString("shortCode"),
          compactLabel = z.optString("compactLabel", z.getString("name")),
          minX = z.getDouble("minX").toFloat(),
          minZ = z.getDouble("minZ").toFloat(),
          maxX = z.getDouble("maxX").toFloat(),
          maxZ = z.getDouble("maxZ").toFloat(),
          baseFloorY = z.getDouble("baseFloorY").toFloat(),
          ceilingY = z.getDouble("ceilingY").toFloat(),
          waypointX = z.getDouble("waypointX").toFloat(),
          waypointZ = z.getDouble("waypointZ").toFloat(),
          arrivalYawDeg = z.optDouble("arrivalYaw", 0.0).toFloat(),
          arrivalPitchDeg = z.optDouble("arrivalPitch", -6.0).toFloat(),
          floorColor = parseColor(z.getString("floorColor")),
          wallColor = parseColor(z.getString("wallColor")),
          ceilingColor = parseColor(z.getString("ceilingColor")),
          accentColor = parseColor(z.getString("accentColor")),
          floorTexture = TextureKind.valueOf(z.getString("floorTexture")),
          isSanctuary = z.optBoolean("isSanctuary", false),
          neighbors = neighbors,
        )
      )
    }

    val floorZones = mutableListOf<FloorZone>()
    val fzArr = root.getJSONArray("floorZones")
    for (i in 0 until fzArr.length()) {
      val f = fzArr.getJSONObject(i)
      floorZones.add(
        FloorZone(
          id = f.getString("id"),
          zoneId = f.getString("zoneId"),
          minX = f.getDouble("minX").toFloat(),
          minZ = f.getDouble("minZ").toFloat(),
          maxX = f.getDouble("maxX").toFloat(),
          maxZ = f.getDouble("maxZ").toFloat(),
          yStart = f.getDouble("yStart").toFloat(),
          yEnd = f.getDouble("yEnd").toFloat(),
          slopeAxis = FloorSlopeAxis.valueOf(f.getString("slopeAxis")),
        )
      )
    }

    val portalSteps = mutableMapOf<Pair<String, String>, List<Pair<Float, Float>>>()
    val portalsArr = root.getJSONArray("portals")
    for (i in 0 until portalsArr.length()) {
      val p = portalsArr.getJSONObject(i)
      val viaArr = p.getJSONArray("via")
      val pts = List(viaArr.length()) { idx ->
        val pt = viaArr.getJSONArray(idx)
        pt.getDouble(0).toFloat() to pt.getDouble(1).toFloat()
      }
      portalSteps[p.getString("from") to p.getString("to")] = pts
    }

    return AtelierWorld(
      spawnX = spawnX,
      spawnY = spawnY,
      spawnZ = spawnZ,
      spawnYawDeg = spawnYaw,
      spawnPitchDeg = spawnPitch,
      zones = zones,
      floorZones = floorZones,
      architectureBoxes = emptyList(),
      stations = emptyList(),
      socketRails = emptyList(),
      wallColliders = emptyList(),
      stationBuffers = emptyList(),
      portalSteps = portalSteps,
    )
  }

  /**
   * Builds scene geometry and collision indexes from already-parsed metadata.
   * This function is pure Kotlin and may run on a background dispatcher.
   */
  fun completeScene(metadata: AtelierWorld): AtelierWorld {
    val archBoxes = buildArchitectureBoxes()
    val stations = buildPrimaryStations()
    val socketRails = buildSocketRails()

    val colliders = ArrayList<Aabb2D>(archBoxes.size + stations.size)
    for (box in archBoxes) {
      if (box.collider) colliders.add(Aabb2D(box.minX, box.minZ, box.maxX, box.maxZ))
    }
    val stationBuffers = ArrayList<Aabb2D>(stations.size + 1)
    // AI Core Holo-Table physical furniture footprint
    stationBuffers.add(Aabb2D(-1.0f, 8.4f, 1.0f, 10.4f))
    for (station in stations) {
      station.colliderBox?.let {
        colliders.add(it)
        stationBuffers.add(it)
      }
    }
    return metadata.copy(
      architectureBoxes = archBoxes,
      stations = stations,
      socketRails = socketRails,
      wallColliders = colliders,
      stationBuffers = stationBuffers,
    )
  }

  private fun buildArchitectureBoxes(): List<BoxSpec> {
    val walnutDark = 0xFF28201A.toInt()
    val walnutMid = 0xFF3A2D23.toInt()
    val oakTimber = 0xFF6B4C35.toInt()
    val shipBrass = 0xFFE2A84B.toInt()
    val copperTrim = 0xFFD9794A.toInt()
    val seaTeal = 0xFF4BB6B8.toInt()
    val steelTrim = 0xFF3A4452.toInt()
    val concreteMid = 0xFF282F39.toInt()
    val slateDark = 0xFF1A222B.toInt()
    val sanctuaryWall = 0xFF33433B.toInt()
    val studioWall = 0xFF2F2621.toInt()
    val vaultWall = 0xFF23262C.toInt()
    val arenaWall = 0xFF1D1F28.toInt()
    val racingRed = 0xFFDF6B52.toInt()
    val rubberTire = 0xFF181A1F.toInt()

    val boxes = mutableListOf<BoxSpec>()
    var currentWallZone = "bridge"

    fun wall(
      x0: Float, y0: Float, z0: Float,
      x1: Float, y1: Float, z1: Float,
      color: Int = walnutDark,
      tex: TextureKind = TextureKind.CONCRETE_WALL,
      collider: Boolean = true,
      emissive: Float = 0f,
      zone: String = currentWallZone,
    ) {
      boxes.add(BoxSpec(x0, y0, z0, x1, y1, z1, color, tex, emissive, collider, zoneId = zone))
    }

    // === 1. THE SHIP DECK (Warm Nautilus Bridge) ===
    currentWallZone = "bridge"
    // West wall (Archway open Z = -1.5..1.5 to Craft Workshop)
    wall(-4.35f, 0f, -4.2f, -4.1f, 4.0f, -1.5f, walnutMid, TextureKind.OAK_TIMBER)
    wall(-4.35f, 0f, 1.5f, -4.1f, 4.0f, 4.2f, walnutMid, TextureKind.OAK_TIMBER)
    wall(-4.35f, 2.85f, -1.5f, -4.1f, 4.0f, 1.5f, walnutDark, collider = false)
    // East wall (Archway open Z = -1.5..1.5 to Acoustics Studio)
    wall(4.1f, 0f, -4.2f, 4.35f, 4.0f, -1.5f, walnutMid, TextureKind.OAK_TIMBER)
    wall(4.1f, 0f, 1.5f, 4.35f, 4.0f, 4.2f, walnutMid, TextureKind.OAK_TIMBER)
    wall(4.1f, 2.85f, -1.5f, 4.35f, 4.0f, 1.5f, walnutDark, collider = false)
    // North Bow Bulkhead:
    // - NW opening X = [-4.2, -2.2] leads to Timber Library Ramp
    // - Center Panoramic Ocean Weather Window X = [-2.0, 1.4]
    // - NE Captain's Safe opening X = [1.4, 3.8]
    wall(-2.25f, 0f, -4.28f, -2.0f, 4.0f, -4.1f, shipBrass, collider = true)
    wall(-2.0f, 0f, -4.28f, 1.4f, 1.05f, -4.1f, walnutDark, TextureKind.OAK_TIMBER)
    wall(-2.0f, 3.55f, -4.28f, 1.4f, 4.0f, -4.1f, walnutMid, collider = false)
    // Bow Brass Rail below panoramic window
    boxes.add(BoxSpec(-1.95f, 1.05f, -4.08f, 1.35f, 1.13f, -3.98f, shipBrass, emissive = 0.25f, zoneId = "bridge"))
    // Panoramic Bow Ocean Window Glass (positioned cleanly in front of Vault's recessed steel backing)
    boxes.add(
      BoxSpec(
        minX = -2.0f, minY = 1.13f, minZ = -4.22f,
        maxX = 1.4f, maxY = 3.55f, maxZ = -4.12f,
        color = 0xFF88B4CC.toInt(),
        texture = TextureKind.GLASS_SKY,
        emissive = 0.72f,
        collider = false,
        isSkyGlass = true,
        zoneId = "bridge",
      )
    )
    // Wheelhouse Overhead Skylight Window
    boxes.add(
      BoxSpec(
        minX = -1.75f, minY = 3.92f, minZ = -1.75f,
        maxX = 1.75f, maxY = 4.02f, maxZ = 1.55f,
        color = 0xFF9AC8E0.toInt(),
        texture = TextureKind.GLASS_SKY,
        emissive = 0.68f,
        collider = false,
        isSkyGlass = true,
        zoneId = "bridge",
      )
    )
    // North-East lintel above Captain's Safe portal
    wall(1.4f, 2.85f, -4.35f, 3.8f, 4.0f, -4.1f, walnutMid, collider = false)
    wall(3.8f, 0f, -4.35f, 4.35f, 4.0f, -4.1f, walnutMid, TextureKind.OAK_TIMBER)

    // South Ship Deck Bulkhead:
    // - Center opening X = [-1.5, 1.5] leads down to Smart AI Observatory
    // - SE opening X = [2.2, 4.1] leads behind L-baffle to Pit-Lane Garage
    wall(-4.2f, 0f, 4.1f, -1.5f, 4.0f, 4.35f, walnutMid, TextureKind.OAK_TIMBER)
    wall(1.5f, 0f, 4.1f, 2.2f, 4.0f, 4.35f, walnutMid, TextureKind.OAK_TIMBER)
    wall(-1.5f, 2.85f, 4.1f, 1.5f, 4.0f, 4.35f, walnutDark, collider = false)
    wall(2.2f, 2.85f, 4.1f, 4.2f, 4.0f, 4.35f, walnutDark, collider = false)

    // Ship Deck Brass Inlay Compass Strips across walnut floor
    boxes.add(BoxSpec(-0.06f, 0.002f, -3.9f, 0.06f, 0.012f, 4.2f, shipBrass, emissive = 0.42f, isConduit = true, zoneId = "bridge"))
    boxes.add(BoxSpec(-4.2f, 0.002f, -0.06f, 4.2f, 0.012f, 0.06f, shipBrass, emissive = 0.42f, isConduit = true, zoneId = "bridge"))
    boxes.add(BoxSpec(-3.2f, 0.002f, -4.2f, -3.08f, 0.012f, -0.06f, seaTeal, emissive = 0.38f, isConduit = true, zoneId = "bridge"))
    boxes.add(BoxSpec(2.42f, 0.002f, -4.2f, 2.54f, 0.012f, -0.06f, shipBrass, emissive = 0.38f, isConduit = true, zoneId = "bridge"))

    // === 2. SMART AI OBSERVATORY (Y = -0.8, Z = 6.2..12.6) & STEPPED RAMP ===
    currentWallZone = "aicore"
    for (step in 0 until 5) {
      val sz0 = 4.2f + step * 0.4f
      val sz1 = sz0 + 0.42f
      val sy = -0.16f * (step + 1)
      wall(-1.5f, -0.95f, sz0, 1.5f, sy, sz1, slateDark, collider = false)
      boxes.add(BoxSpec(-1.45f, sy + 0.005f, sz0, 1.45f, sy + 0.02f, sz0 + 0.05f, seaTeal, emissive = 0.58f, isConduit = true, zoneId = "aicore"))
    }
    wall(-1.7f, -0.95f, 4.2f, -1.5f, 3.6f, 6.2f, steelTrim)
    wall(1.5f, -0.95f, 4.2f, 1.7f, 3.6f, 6.2f, steelTrim)
    wall(-3.75f, -0.95f, 6.2f, -3.55f, 3.6f, 12.7f, slateDark)
    wall(3.55f, -0.95f, 6.2f, 3.75f, 3.6f, 12.7f, slateDark)
    wall(-3.6f, -0.95f, 12.55f, 3.6f, 3.6f, 12.75f, slateDark)
    wall(-3.6f, -0.95f, 6.05f, -1.5f, 3.6f, 6.25f, slateDark)
    wall(1.5f, -0.95f, 6.05f, 3.6f, 3.6f, 6.25f, slateDark)
    // Frosted cyan smart-glass wall panels & luminous ceiling ring in AI Observatory
    boxes.add(BoxSpec(-3.54f, 0.35f, 7.4f, -3.48f, 2.35f, 11.4f, seaTeal, TextureKind.GLASS_SKY, emissive = 0.38f, isSkyGlass = true, zoneId = "aicore"))
    boxes.add(BoxSpec(3.48f, 0.35f, 7.4f, 3.54f, 2.35f, 11.4f, seaTeal, TextureKind.GLASS_SKY, emissive = 0.38f, isSkyGlass = true, zoneId = "aicore"))
    boxes.add(BoxSpec(-2.6f, -0.79f, 9.32f, 2.6f, -0.775f, 9.48f, seaTeal, emissive = 0.72f, isConduit = true, zoneId = "aicore"))
    boxes.add(BoxSpec(-0.08f, -0.79f, 6.5f, 0.08f, -0.775f, 11.8f, shipBrass, emissive = 0.62f, isConduit = true, zoneId = "aicore"))
    // Central Neural Nexus Holo-Table
    wall(-1.0f, -0.8f, 8.4f, 1.0f, -0.02f, 10.4f, steelTrim)
    boxes.add(BoxSpec(-0.85f, -0.01f, 8.55f, 0.85f, 0.04f, 10.25f, seaTeal, emissive = 0.62f, isConduit = true, zoneId = "aicore"))

    // === 3. CRAFT & CODE WORKSHOP (West Wing, X = -11.2..-4.2) ===
    currentWallZone = "foundry"
    wall(-11.35f, 0f, -3.7f, -11.15f, 3.8f, 3.7f, concreteMid)
    wall(-11.2f, 0f, -3.75f, -4.2f, 3.8f, -3.55f, concreteMid)
    wall(-11.2f, 0f, 3.55f, -4.2f, 3.8f, 3.75f, concreteMid)
    wall(-4.35f, 0f, -3.6f, -4.15f, 3.8f, -1.5f, walnutMid, collider = false)
    wall(-4.35f, 0f, 1.5f, -4.15f, 3.8f, 3.6f, walnutMid, collider = false)
    boxes.add(BoxSpec(-10.8f, 0.002f, -0.06f, -4.2f, 0.014f, 0.06f, shipBrass, emissive = 0.5f, isConduit = true, zoneId = "foundry"))
    // Overhead copper conduit pipes in Workshop
    boxes.add(BoxSpec(-10.9f, 2.75f, -3.48f, -4.6f, 2.86f, -3.38f, copperTrim, emissive = 0.25f, zoneId = "foundry"))

    // === 4. ACOUSTICS & ART STUDIO (East Wing, X = 4.2..11.2) ===
    currentWallZone = "studio"
    wall(11.15f, 0f, -3.7f, 11.35f, 3.8f, 3.7f, studioWall)
    wall(4.2f, 0f, -3.75f, 11.2f, 3.8f, -3.55f, studioWall)
    wall(4.2f, 0f, 3.55f, 11.2f, 3.8f, 3.75f, studioWall)
    // Acoustic oak wall baffles + subtle audio-reactive acoustic accent strips
    for (i in 0 until 5) {
      val bz = -2.6f + i * 1.25f
      wall(11.02f, 0.9f, bz, 11.14f, 3.1f, bz + 0.45f, oakTimber, TextureKind.OAK_TIMBER, collider = false)
      boxes.add(
        BoxSpec(
          minX = 11.00f, minY = 1.05f, minZ = bz + 0.16f,
          maxX = 11.03f, maxY = 2.95f, maxZ = bz + 0.29f,
          color = copperTrim,
          emissive = 0.28f,
          isAcousticAccent = true,
          zoneId = "studio",
        )
      )
    }
    boxes.add(BoxSpec(4.2f, 0.002f, -0.06f, 10.6f, 0.014f, 0.06f, copperTrim, emissive = 0.45f, isConduit = true, zoneId = "studio"))

    // === 5. TIMBER LIBRARY & SANCTUARY MEZZANINE (Y = +2.2) + OPEN ASCENDING RAMP ===
    currentWallZone = "sanctuary"
    for (step in 0 until 11) {
      val sz1 = -4.2f - step * 0.47f
      val sz0 = sz1 - 0.50f
      val sy = 0.20f * (step + 1)
      wall(-4.2f, -0.1f, sz0, -2.2f, sy, sz1, oakTimber, TextureKind.OAK_TIMBER, collider = false)
    }
    wall(-2.22f, 0f, -9.45f, -2.05f, 5.6f, -4.2f, walnutMid, TextureKind.OAK_TIMBER)
    wall(-4.35f, 0f, -9.45f, -4.18f, 2.2f, -4.2f, walnutMid, TextureKind.OAK_TIMBER)
    wall(-11.15f, 2.1f, -9.5f, -10.95f, 5.6f, -4.1f, sanctuaryWall)
    wall(-11.0f, 2.1f, -9.55f, -2.1f, 5.6f, -9.35f, sanctuaryWall)
    wall(-11.0f, 2.1f, -4.25f, -4.2f, 5.6f, -4.05f, sanctuaryWall)
    wall(-4.25f, 2.1f, -7.2f, -4.05f, 5.6f, -4.2f, sanctuaryWall)
    // Tall Architectural Library Bookcase Spine Walls (North-West & South-West Reading Bays)
    boxes.add(BoxSpec(-10.85f, 2.25f, -4.32f, -7.4f, 4.45f, -4.20f, 0xFFFFFFFF.toInt(), TextureKind.BOOK_SPINES, emissive = 0.18f, zoneId = "sanctuary"))
    boxes.add(BoxSpec(-8.2f, 2.25f, -9.36f, -6.9f, 4.45f, -9.24f, 0xFFFFFFFF.toInt(), TextureKind.BOOK_SPINES, emissive = 0.18f, zoneId = "sanctuary"))

    // === 6. CAPTAIN'S SAFE & REACTOR (Vault, X = -1.8..4.6, Z = -11.2..-4.2) ===
    currentWallZone = "vault"
    wall(-1.95f, 0f, -11.3f, -1.75f, 3.8f, -4.2f, vaultWall)
    wall(4.55f, 0f, -11.3f, 4.75f, 3.8f, -4.2f, vaultWall)
    wall(-1.8f, 0f, -11.35f, 4.6f, 3.8f, -11.15f, vaultWall)
    // Vault south bulkhead recessed behind Ship Deck's bow ocean window (solid dark steel inside Vault)
    wall(-1.8f, 0f, -4.42f, 1.4f, 3.8f, -4.30f, steelTrim, collider = true)
    boxes.add(BoxSpec(2.45f, 0.002f, -10.6f, 2.60f, 0.014f, -4.2f, shipBrass, emissive = 0.55f, isConduit = true, zoneId = "vault"))

    // === 7. PIT-LANE GARAGE & CINEMA (Downstairs, Y = -2.4) + CHAMFERED L-BAFFLE STAIRWELL ===
    currentWallZone = "arena"
    wall(2.1f, 0f, 4.15f, 2.3f, 4.0f, 6.20f, walnutDark)
    wall(2.2f, 0f, 6.15f, 4.12f, 4.0f, 6.35f, walnutDark)
    for (step in 0 until 8) {
      val sz0 = 4.2f + step * 0.50f
      val sz1 = sz0 + 0.52f
      val sy = -0.30f * (step + 1)
      wall(4.2f, -2.6f, sz0, 6.4f, sy, sz1, concreteMid, collider = false)
    }
    // Chamfered stair walls (recessed slightly at top/bottom turns so walking never snags)
    wall(4.08f, -2.5f, 6.32f, 4.28f, 2.4f, 8.20f, steelTrim)
    wall(6.42f, -2.5f, 4.2f, 6.62f, 2.4f, 7.98f, steelTrim)
    wall(4.05f, -2.5f, 8.2f, 4.25f, 2.4f, 14.3f, arenaWall)
    wall(11.35f, -2.5f, 8.1f, 11.55f, 2.4f, 14.3f, arenaWall)
    wall(4.2f, -2.5f, 14.15f, 11.4f, 2.4f, 14.35f, arenaWall)
    wall(6.58f, -2.5f, 8.05f, 11.4f, 2.4f, 8.25f, arenaWall)
    // Pit-Lane Garage red & brass racing stripes + stacked tire stacks + tool chest
    boxes.add(BoxSpec(4.26f, -1.65f, 8.3f, 4.32f, -1.48f, 14.1f, racingRed, emissive = 0.30f, zoneId = "arena"))
    boxes.add(BoxSpec(11.28f, -1.65f, 8.3f, 11.34f, -1.48f, 14.1f, shipBrass, emissive = 0.28f, zoneId = "arena"))
    // Tire Stack 1 (West pit corner)
    for (t in 0 until 3) {
      val ty = -2.4f + t * 0.28f
      boxes.add(BoxSpec(4.32f, ty, 8.45f, 4.92f, ty + 0.24f, 9.05f, rubberTire, zoneId = "arena"))
      boxes.add(BoxSpec(4.46f, ty + 0.04f, 8.59f, 4.78f, ty + 0.26f, 8.91f, steelTrim, zoneId = "arena"))
    }
    // Red Mechanic Tool Cabinet near Racing Cockpit
    boxes.add(BoxSpec(4.32f, -2.4f, 9.45f, 4.98f, -1.38f, 10.65f, racingRed, zoneId = "arena"))
    boxes.add(BoxSpec(4.36f, -1.38f, 9.48f, 4.96f, -1.32f, 10.62f, steelTrim, zoneId = "arena"))
    boxes.add(BoxSpec(7.4f, -2.398f, 8.5f, 7.56f, -2.385f, 13.6f, racingRed, emissive = 0.55f, isConduit = true, zoneId = "arena"))

    return boxes
  }

  private fun buildPrimaryStations(): List<StationProp> {
    val list = mutableListOf<StationProp>()
    val steel = 0xFF394350.toInt()
    val gunmetal = 0xFF1E232B.toInt()
    val copper = 0xFFD9794A.toInt()
    val brass = 0xFFE2A84B.toInt()
    val teal = 0xFF4BB6B8.toInt()
    val oak = 0xFF6B4C35.toInt()
    val walnut = 0xFF473121.toInt()
    val sage = 0xFF70967B.toInt()
    val racingRed = 0xFFDF6B52.toInt()
    val rubberTire = 0xFF181A1F.toInt()

    // =========================================================================
    // 1. THE SHIP DECK (Y = 0.0) — 4 Center Pedestals, Logbook, Weather Windows & 6 Bespoke Doors
    // =========================================================================

    // 4 Prominent Center Walnut & Brass Pedestals (defaulting to Top 4 Most-Used Apps)
    val pedestalSpecs = listOf(
      Triple(-1.75f, -1.35f, TextureKind.HALO_0),
      Triple(-0.63f, -1.55f, TextureKind.HALO_1),
      Triple(0.63f, -1.55f, TextureKind.HALO_2),
      Triple(1.75f, -1.35f, TextureKind.HALO_3),
    )
    pedestalSpecs.forEachIndexed { i, (px, pz, tex) ->
      list.add(
        StationProp(
          id = "bridge_halo_$i",
          zoneId = "bridge",
          title = "Deck Pedestal ${i + 1}",
          subtitle = "Tap to launch • Hold to swap app",
          categoryHint = "halo",
          action = PropAction.LAUNCH_HALO_SLOT,
          dockIndex = i,
          hitBox = Aabb3(px - 0.30f, 0.0f, pz - 0.28f, px + 0.30f, 1.46f, pz + 0.28f),
          colliderBox = Aabb2D(px - 0.22f, pz - 0.22f, px + 0.22f, pz + 0.22f),
          parts = listOf(
            BoxSpec(px - 0.20f, 0.0f, pz - 0.20f, px + 0.20f, 0.14f, pz + 0.20f, brass),
            BoxSpec(px - 0.15f, 0.14f, pz - 0.15f, px + 0.15f, 0.86f, pz + 0.15f, walnut, TextureKind.OAK_TIMBER),
            BoxSpec(px - 0.24f, 0.86f, pz - 0.22f, px + 0.24f, 0.94f, pz + 0.22f, brass),
            BoxSpec(px - 0.24f, 0.94f, pz - 0.05f, px + 0.24f, 1.42f, pz + 0.03f, walnut),
            BoxSpec(px - 0.22f, 0.97f, pz + 0.03f, px + 0.22f, 1.39f, pz + 0.08f, 0xFFFFFFFF.toInt(), tex, emissive = 0.62f),
          ),
        )
      )
    }

    // 3D Brass-Bound Deck Logbook (Opens All Apps Drawer)
    list.add(
      StationProp(
        id = "bridge_portal_door",
        zoneId = "bridge",
        title = "Deck Logbook",
        subtitle = "Open All Installed Apps",
        categoryHint = "drawer",
        action = PropAction.OPEN_DRAWER,
        hitBox = Aabb3(1.28f, 0.0f, 0.42f, 1.84f, 1.32f, 0.96f),
        colliderBox = Aabb2D(1.32f, 0.48f, 1.78f, 0.88f),
        parts = listOf(
          BoxSpec(1.38f, 0.0f, 0.52f, 1.72f, 0.86f, 0.84f, walnut, TextureKind.OAK_TIMBER),
          BoxSpec(1.32f, 0.86f, 0.48f, 1.78f, 0.94f, 0.88f, brass),
          BoxSpec(1.34f, 0.94f, 0.50f, 1.76f, 1.24f, 0.84f, 0xFFFFFFFF.toInt(), TextureKind.DECK_LOGBOOK, emissive = 0.48f),
        ),
      )
    )

    // Brass Camera Spyglass Stand on left of center deck (direct unobstructed spawn raycast)
    list.add(
      StationProp(
        id = "bridge_camera",
        zoneId = "bridge",
        title = "Camera",
        subtitle = "Instant System Camera",
        categoryHint = "camera",
        action = PropAction.LAUNCH_CAMERA,
        hitBox = Aabb3(-1.82f, 0.0f, 0.42f, -1.28f, 1.36f, 0.94f),
        colliderBox = Aabb2D(-1.75f, 0.48f, -1.35f, 0.88f),
        parts = listOf(
          BoxSpec(-1.70f, 0.0f, 0.52f, -1.40f, 0.84f, 0.82f, walnut, TextureKind.OAK_TIMBER),
          BoxSpec(-1.74f, 0.84f, 0.50f, -1.36f, 1.12f, 0.84f, gunmetal),
          BoxSpec(-1.67f, 1.12f, 0.56f, -1.43f, 1.24f, 0.78f, brass),
          BoxSpec(-1.66f, 0.90f, 0.84f, -1.44f, 1.08f, 0.90f, brass, TextureKind.CAMERA_BADGE, emissive = 0.58f),
        ),
      )
    )

    // Panoramic Bow Ocean Weather Window (Tap glass to cycle offline weather mood)
    list.add(
      StationProp(
        id = "bridge_ocean_window",
        zoneId = "bridge",
        title = "Ocean Horizon Window",
        subtitle = "Tap window to cycle weather mood",
        categoryHint = "weather",
        action = PropAction.CYCLE_WEATHER,
        hitBox = Aabb3(-1.95f, 1.15f, -4.24f, 1.35f, 3.55f, -4.00f),
        parts = listOf(
          BoxSpec(-1.95f, 1.15f, -4.12f, -1.85f, 3.50f, -4.06f, brass),
          BoxSpec(1.25f, 1.15f, -4.12f, 1.35f, 3.50f, -4.06f, brass),
        ),
      )
    )

    // Ship Chrono & Tide Compass tucked neatly below bow window
    list.add(
      StationProp(
        id = "bridge_clock",
        zoneId = "bridge",
        title = "Helm Chrono",
        subtitle = "Clock & Calendar",
        categoryHint = "clock",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("clock", "deskclock", "calendar", "alarm"),
        hitBox = Aabb3(-0.48f, 0.45f, -4.08f, 0.48f, 1.15f, -3.62f),
        parts = listOf(
          BoxSpec(-0.44f, 0.52f, -4.02f, 0.44f, 1.06f, -3.90f, brass),
          BoxSpec(-0.40f, 0.56f, -3.89f, 0.40f, 1.02f, -3.83f, 0xFFFFFFFF.toInt(), TextureKind.CLOCK_SCREEN, emissive = 0.72f),
        ),
      )
    )

    // === 6 BESPOKE ARCHITECTURAL DOORWAYS VISIBLE AROUND THE SHIP DECK ===
    // 1. Timber Library Door (North-West opening)
    list.add(
      StationProp(
        id = "door_to_sanctuary",
        zoneId = "bridge",
        title = "Timber Library Door",
        subtitle = "Tap to step into Library & Notes",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "sanctuary",
        accentColor = brass,
        hitBox = Aabb3(-4.10f, 0.0f, -4.35f, -2.25f, 3.05f, -3.85f),
        parts = listOf(
          BoxSpec(-4.10f, 0.0f, -4.22f, -3.92f, 2.75f, -3.98f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-2.45f, 0.0f, -4.22f, -2.28f, 2.75f, -3.98f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-4.12f, 2.68f, -4.26f, -2.26f, 2.98f, -3.92f, brass),
          // Flanking warm reading sconce lanterns
          BoxSpec(-2.42f, 1.80f, -3.96f, -2.28f, 2.15f, -3.84f, brass, emissive = 0.72f),
          // Ajar double-library walnut door leaf on left jamb with brass plaque
          BoxSpec(-3.92f, 0.02f, -4.12f, -3.76f, 2.66f, -3.48f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-3.75f, 1.15f, -4.08f, -3.68f, 2.40f, -3.52f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_LIBRARY, emissive = 0.52f),
        ),
      )
    )

    // 2. Captain's Safe Door (North-East opening)
    list.add(
      StationProp(
        id = "door_to_vault",
        zoneId = "bridge",
        title = "Captain's Safe Door",
        subtitle = "Tap to enter Vault & Reactor",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "vault",
        accentColor = brass,
        hitBox = Aabb3(1.45f, 0.0f, -4.35f, 3.65f, 2.95f, -3.85f),
        parts = listOf(
          BoxSpec(1.45f, 0.0f, -4.24f, 1.68f, 2.80f, -3.96f, steel),
          BoxSpec(3.45f, 0.0f, -4.24f, 3.68f, 2.80f, -3.96f, steel),
          BoxSpec(1.42f, 2.65f, -4.26f, 3.70f, 2.92f, -3.92f, brass),
          // Heavy bolted vault door leaf swung slightly inward
          BoxSpec(3.32f, 0.02f, -4.15f, 3.45f, 2.62f, -3.45f, gunmetal),
          BoxSpec(3.24f, 1.00f, -4.05f, 3.31f, 2.25f, -3.50f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_VAULT, emissive = 0.55f),
        ),
      )
    )

    // 3. Craft & Code Workshop Door (West archway)
    list.add(
      StationProp(
        id = "door_to_foundry",
        zoneId = "bridge",
        title = "Craft Workshop Door",
        subtitle = "Tap to enter Workshop & Code",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "foundry",
        accentColor = copper,
        hitBox = Aabb3(-4.35f, 0.0f, -1.55f, -3.90f, 2.95f, 1.55f),
        parts = listOf(
          BoxSpec(-4.24f, 0.0f, -1.52f, -4.02f, 2.75f, -1.32f, gunmetal),
          BoxSpec(-4.24f, 0.0f, 1.32f, -4.02f, 2.75f, 1.52f, gunmetal),
          BoxSpec(-4.26f, 2.62f, -1.55f, -3.96f, 2.88f, 1.55f, copper, emissive = 0.28f),
          BoxSpec(-4.14f, 0.02f, -1.32f, -3.55f, 2.60f, -1.18f, steel),
          BoxSpec(-4.10f, 1.05f, -1.18f, -3.60f, 2.30f, -1.12f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_WORKSHOP, emissive = 0.52f),
        ),
      )
    )

    // 4. Acoustics & Art Studio Door (East archway)
    list.add(
      StationProp(
        id = "door_to_studio",
        zoneId = "bridge",
        title = "Acoustics Studio Door",
        subtitle = "Tap to enter Art & Audio Studio",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "studio",
        accentColor = copper,
        hitBox = Aabb3(3.90f, 0.0f, -1.55f, 4.35f, 2.95f, 1.55f),
        parts = listOf(
          BoxSpec(4.02f, 0.0f, -1.52f, 4.24f, 2.75f, -1.32f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(4.02f, 0.0f, 1.32f, 4.24f, 2.75f, 1.52f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(3.96f, 2.62f, -1.55f, 4.26f, 2.88f, 1.55f, copper, emissive = 0.48f),
          BoxSpec(3.55f, 0.02f, -1.32f, 4.14f, 2.60f, -1.18f, oak),
          BoxSpec(3.60f, 1.05f, -1.18f, 4.10f, 2.30f, -1.12f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_STUDIO, emissive = 0.52f),
        ),
      )
    )

    // 5. Smart AI Observatory Portal Door (South-Center frosted smart-glass arch)
    list.add(
      StationProp(
        id = "door_to_aicore",
        zoneId = "bridge",
        title = "AI Observatory Door",
        subtitle = "Tap to visit 12 AI Crystals",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "aicore",
        accentColor = teal,
        hitBox = Aabb3(-1.55f, 0.0f, 3.92f, 1.55f, 2.95f, 4.35f),
        parts = listOf(
          BoxSpec(-1.54f, 0.0f, 4.00f, -1.32f, 2.78f, 4.24f, teal, emissive = 0.52f),
          BoxSpec(1.32f, 0.0f, 4.00f, 1.54f, 2.78f, 4.24f, teal, emissive = 0.52f),
          BoxSpec(-1.56f, 2.62f, 3.96f, 1.56f, 2.90f, 4.26f, gunmetal),
          BoxSpec(-1.32f, 2.15f, 3.96f, 1.32f, 2.62f, 4.02f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_AI, emissive = 0.65f),
        ),
      )
    )

    // 6. Pit-Lane Garage Door (South-East racing portal with tire bollards & pit beacon)
    list.add(
      StationProp(
        id = "door_to_arena",
        zoneId = "bridge",
        title = "Pit-Lane Garage Door",
        subtitle = "Tap to enter Garage & Cinema",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "arena",
        accentColor = racingRed,
        hitBox = Aabb3(2.20f, 0.0f, 3.90f, 4.15f, 2.95f, 4.35f),
        parts = listOf(
          BoxSpec(2.22f, 0.0f, 3.98f, 2.48f, 0.48f, 4.24f, rubberTire),
          BoxSpec(2.22f, 0.48f, 3.98f, 2.48f, 0.90f, 4.24f, rubberTire),
          BoxSpec(2.24f, 0.90f, 4.02f, 2.44f, 2.72f, 4.24f, racingRed, emissive = 0.35f),
          BoxSpec(3.92f, 0.0f, 4.02f, 4.12f, 2.72f, 4.24f, racingRed, emissive = 0.35f),
          BoxSpec(2.20f, 2.62f, 3.95f, 4.15f, 2.90f, 4.26f, brass, emissive = 0.45f),
          BoxSpec(2.50f, 2.02f, 3.94f, 3.88f, 2.62f, 4.00f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_GARAGE, emissive = 0.60f),
        ),
      )
    )

    // Side-Rail Ship Deck Instruments (kept clean along outer bulkheads so center stays airy)
    list.add(
      StationProp(
        id = "bridge_map_table",
        zoneId = "bridge",
        title = "Navigator Map Table",
        subtitle = "Maps & Navigation",
        categoryHint = "maps",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("maps", "waze", "osmand", "earth"),
        hitBox = Aabb3(-3.90f, 0.0f, 1.55f, -2.85f, 1.15f, 2.50f),
        colliderBox = Aabb2D(-3.85f, 1.65f, -2.95f, 2.45f),
        parts = listOf(
          BoxSpec(-3.80f, 0.0f, 1.70f, -3.00f, 0.68f, 2.40f, walnut, TextureKind.OAK_TIMBER),
          BoxSpec(-3.74f, 0.68f, 1.76f, -3.06f, 0.74f, 2.34f, 0xFFFFFFFF.toInt(), TextureKind.MAP_TOPO, emissive = 0.48f, isTerrainMesh = true),
        ),
      )
    )

    list.add(
      StationProp(
        id = "bridge_comms_slate",
        zoneId = "bridge",
        title = "Ship Comm-Slate",
        subtitle = "Phone, Messages, WhatsApp, Discord, Mail",
        categoryHint = "comms",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("whatsapp", "messages", "messaging", "dialer", "phone", "contacts", "telegram", "discord", "gmail"),
        hitBox = Aabb3(2.90f, 0.0f, 1.50f, 3.92f, 1.55f, 2.42f),
        colliderBox = Aabb2D(2.95f, 1.55f, 3.85f, 2.35f),
        parts = listOf(
          BoxSpec(3.02f, 0.0f, 1.62f, 3.78f, 0.80f, 2.28f, walnut, TextureKind.OAK_TIMBER),
          BoxSpec(3.10f, 0.82f, 1.72f, 3.70f, 1.38f, 1.92f, 0xFFFFFFFF.toInt(), TextureKind.COMMS_PANEL, emissive = 0.56f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "bridge_social_visor",
        zoneId = "bridge",
        title = "Broadcast Slate",
        subtitle = "LinkedIn, X, Facebook, Instagram",
        categoryHint = "social",
        action = PropAction.LAUNCH_STATION_APP,
        isSocialAccent = true,
        keywords = listOf("linkedin", "twitter", "x.com", "facebook", "instagram", "snapchat", "pinterest"),
        hitBox = Aabb3(2.90f, 0.0f, -2.92f, 3.92f, 1.55f, -1.88f),
        colliderBox = Aabb2D(2.95f, -2.85f, 3.85f, -1.95f),
        parts = listOf(
          BoxSpec(3.02f, 0.0f, -2.78f, 3.78f, 0.80f, -2.02f, walnut, TextureKind.OAK_TIMBER),
          BoxSpec(3.10f, 0.82f, -2.68f, 3.70f, 1.38f, -2.48f, 0xFFFFFFFF.toInt(), TextureKind.SOCIAL_PANEL, emissive = 0.50f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "bridge_browser_visor",
        zoneId = "bridge",
        title = "Helm Browser Visor",
        subtitle = "Chrome, Brave, Google, Search",
        categoryHint = "browser",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("chrome", "brave", "google", "phoenix", "firefox", "browser"),
        hitBox = Aabb3(-1.70f, 0.0f, 2.40f, -0.90f, 1.48f, 3.20f),
        colliderBox = Aabb2D(-1.65f, 2.45f, -0.95f, 3.15f),
        parts = listOf(
          BoxSpec(-1.60f, 0.0f, 2.52f, -1.00f, 0.78f, 3.08f, walnut, TextureKind.OAK_TIMBER),
          BoxSpec(-1.54f, 0.80f, 2.58f, -1.06f, 1.34f, 2.74f, 0xFFFFFFFF.toInt(), TextureKind.BROWSER_VISOR, emissive = 0.56f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "bridge_arrival_tray",
        zoneId = "bridge",
        title = "Arrival Tray",
        subtitle = "Newly Installed Apps",
        categoryHint = "arrival",
        action = PropAction.LAUNCH_ARRIVAL,
        hitBox = Aabb3(-2.55f, 0.0f, 2.40f, -1.72f, 1.25f, 3.25f),
        colliderBox = Aabb2D(-2.50f, 2.45f, -1.78f, 3.18f),
        parts = listOf(
          BoxSpec(-2.45f, 0.0f, 2.50f, -1.82f, 0.72f, 3.12f, walnut, TextureKind.OAK_TIMBER),
          BoxSpec(-2.38f, 0.74f, 2.56f, -1.88f, 0.92f, 3.06f, 0xFFFFFFFF.toInt(), TextureKind.ARRIVAL_TRAY, emissive = 0.62f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "bridge_widget_board",
        zoneId = "bridge",
        title = "Ship Deck Widget Board",
        subtitle = "Live Android & Smart Widgets",
        categoryHint = "widgets",
        action = PropAction.OPEN_WIDGETS,
        hitBox = Aabb3(-4.15f, 1.0f, -3.55f, -3.85f, 2.40f, -1.75f),
        parts = listOf(
          BoxSpec(-4.10f, 1.05f, -3.45f, -4.00f, 2.35f, -1.85f, brass),
          BoxSpec(-4.00f, 1.11f, -3.37f, -3.96f, 2.29f, -1.93f, 0xFFFFFFFF.toInt(), TextureKind.BRIDGE_WIDGET, emissive = 0.48f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "bridge_poster_0",
        zoneId = "bridge",
        title = "Ship Deck Wall Art",
        subtitle = "Write-up, Art Print, or Photo",
        categoryHint = "poster",
        action = PropAction.EDIT_POSTER,
        hitBox = Aabb3(-4.15f, 1.0f, 1.75f, -3.85f, 2.45f, 3.15f),
        parts = listOf(
          BoxSpec(-4.10f, 1.05f, 1.80f, -4.00f, 2.40f, 3.10f, brass),
          BoxSpec(-4.00f, 1.12f, 1.87f, -3.96f, 2.33f, 3.03f, 0xFFFFFFFF.toInt(), TextureKind.POSTER_0, emissive = 0.28f),
        ),
      )
    )

    // =========================================================================
    // 2. SMART AI OBSERVATORY (Y = -0.8, 12 Distinct Crystalline Pillars + Return Door)
    // =========================================================================
    list.add(
      StationProp(
        id = "door_to_bridge_aicore",
        zoneId = "aicore",
        title = "Return to Ship Deck",
        subtitle = "Tap to return to the Ship Deck",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "bridge",
        accentColor = brass,
        hitBox = Aabb3(-3.35f, -0.8f, 6.10f, -1.85f, 1.75f, 6.55f),
        parts = listOf(
          BoxSpec(-3.28f, -0.8f, 6.18f, -1.92f, 1.60f, 6.32f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-3.20f, 0.25f, 6.32f, -2.00f, 1.48f, 6.38f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_BRIDGE, emissive = 0.56f),
        ),
      )
    )

    data class AiSeat(
      val id: String,
      val title: String,
      val kws: List<String>,
      val color: Int,
      val work: Boolean? = null,
    )
    val aiSeats = listOf(
      AiSeat("ai_gemini", "Gemini", listOf("gemini", "bard"), 0xFF4285F4.toInt()),
      AiSeat("ai_chatgpt", "ChatGPT", listOf("chatgpt", "openai"), 0xFF10A37F.toInt()),
      AiSeat("ai_claude_personal", "Claude (Personal)", listOf("claude", "anthropic"), 0xFFD97745.toInt(), work = false),
      AiSeat("ai_claude_work", "Claude (Work)", listOf("claude", "anthropic"), 0xFFE8A849.toInt(), work = true),
      AiSeat("ai_deepseek", "DeepSeek", listOf("deepseek"), 0xFF5B6CFF.toInt()),
      AiSeat("ai_grok", "Grok", listOf("grok", "xai"), 0xFFE2E8F0.toInt()),
      AiSeat("ai_kimi", "Kimi", listOf("kimi", "moonshot"), 0xFF8B5CF6.toInt()),
      AiSeat("ai_perplexity", "Perplexity", listOf("perplexity"), 0xFF38C6D9.toInt()),
      AiSeat("ai_manus", "Manus", listOf("manus"), 0xFFF43F5E.toInt()),
      AiSeat("ai_deepai", "DeepAI", listOf("deepai"), 0xFFA855F7.toInt()),
      AiSeat("ai_studio", "AI Studio", listOf("ai studio", "aistudio"), 0xFF38BDF8.toInt()),
      AiSeat("ai_assistant", "Assistant", listOf("assistant"), 0xFF34D399.toInt()),
    )
    val cx = 0f
    val cz = 9.4f
    val radius = 2.15f
    aiSeats.forEachIndexed { idx, seat ->
      val angle = ((idx + 0.5f) / aiSeats.size.toFloat()) * (Math.PI * 2.0)
      val px = cx + (cos(angle) * radius).toFloat()
      val pz = cz + (sin(angle) * radius).toFloat()
      list.add(
        StationProp(
          id = seat.id,
          zoneId = "aicore",
          title = seat.title,
          subtitle = if (seat.work == true) "Neural Council • Work" else "Neural Council Crystal",
          categoryHint = "ai",
          action = PropAction.LAUNCH_STATION_APP,
          keywords = seat.kws,
          preferWorkProfile = seat.work,
          isAiCrystal = true,
          accentColor = seat.color,
          hitBox = Aabb3(px - 0.34f, -0.8f, pz - 0.34f, px + 0.34f, 1.48f, pz + 0.34f),
          colliderBox = Aabb2D(px - 0.24f, pz - 0.24f, px + 0.24f, pz + 0.24f),
          parts = listOf(
            BoxSpec(px - 0.22f, -0.8f, pz - 0.22f, px + 0.22f, 0.05f, pz + 0.22f, gunmetal),
            BoxSpec(px - 0.13f, 0.05f, pz - 0.13f, px + 0.13f, 1.30f, pz + 0.13f, seat.color, TextureKind.SOLID, emissive = 0.62f),
            BoxSpec(px - 0.08f, 1.30f, pz - 0.08f, px + 0.08f, 1.44f, pz + 0.08f, seat.color, TextureKind.SOLID, emissive = 0.78f),
            BoxSpec(px - 0.16f, 0.56f, pz - 0.16f, px + 0.16f, 0.92f, pz + 0.16f, 0xFFFFFFFF.toInt(), TextureKind.AI_CRYSTAL_CORE, emissive = 0.74f),
          ),
        )
      )
    }

    // =========================================================================
    // 3. CRAFT & CODE WORKSHOP (West Wing, X = -11.2..-4.2, Y = 0.0)
    // =========================================================================
    list.add(
      StationProp(
        id = "door_to_bridge_foundry",
        zoneId = "foundry",
        title = "Return to Ship Deck",
        subtitle = "Tap to return to the Ship Deck",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "bridge",
        accentColor = brass,
        hitBox = Aabb3(-4.50f, 0.0f, 1.75f, -4.10f, 2.55f, 3.25f),
        parts = listOf(
          BoxSpec(-4.38f, 0.0f, 1.85f, -4.22f, 2.40f, 3.15f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-4.44f, 0.85f, 1.95f, -4.38f, 2.25f, 3.05f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_BRIDGE, emissive = 0.54f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "foundry_termux",
        zoneId = "foundry",
        title = "Phosphor Terminal",
        subtitle = "Termux Shell",
        categoryHint = "code",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("termux", "terminal", "ssh"),
        hitBox = Aabb3(-10.7f, 0.0f, -0.85f, -9.2f, 1.95f, 0.85f),
        colliderBox = Aabb2D(-10.7f, -0.85f, -9.2f, 0.85f),
        parts = listOf(
          BoxSpec(-10.6f, 0.0f, -0.80f, -9.4f, 0.78f, 0.80f, gunmetal),
          BoxSpec(-10.5f, 0.80f, -0.58f, -10.3f, 1.72f, 0.58f, 0xFFFFFFFF.toInt(), TextureKind.DEV_TERMINAL, emissive = 0.65f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "foundry_ide_left",
        zoneId = "foundry",
        title = "Compiled IDE Rig",
        subtitle = "Pydroid 3 & Cxxdroid",
        categoryHint = "code",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("pydroid", "cxxdroid", "python"),
        hitBox = Aabb3(-10.6f, 0.0f, -2.55f, -9.2f, 1.85f, -1.15f),
        colliderBox = Aabb2D(-10.6f, -2.55f, -9.2f, -1.15f),
        parts = listOf(
          BoxSpec(-10.5f, 0.0f, -2.45f, -9.3f, 0.78f, -1.25f, steel),
          BoxSpec(-10.4f, 0.82f, -2.25f, -10.2f, 1.62f, -1.45f, 0xFFFFFFFF.toInt(), TextureKind.DEV_TERMINAL, emissive = 0.55f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "foundry_ide_right",
        zoneId = "foundry",
        title = "Editor Display",
        subtitle = "Acode & Code Editor",
        categoryHint = "code",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("acode", "code editor", "spck", "editor"),
        hitBox = Aabb3(-10.6f, 0.0f, 1.15f, -9.2f, 1.85f, 2.55f),
        colliderBox = Aabb2D(-10.6f, 1.15f, -9.2f, 2.55f),
        parts = listOf(
          BoxSpec(-10.5f, 0.0f, 1.25f, -9.3f, 0.78f, 2.45f, steel),
          BoxSpec(-10.4f, 0.82f, 1.45f, -10.2f, 1.62f, 2.25f, 0xFFFFFFFF.toInt(), TextureKind.DEV_TERMINAL, emissive = 0.55f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "foundry_github",
        zoneId = "foundry",
        title = "Commit-Matrix Wall",
        subtitle = "GitHub Repositories",
        categoryHint = "code",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("github", "gitlab"),
        hitBox = Aabb3(-8.55f, 0.9f, -3.55f, -6.15f, 2.45f, -3.20f),
        parts = listOf(
          BoxSpec(-8.45f, 0.98f, -3.52f, -6.25f, 2.38f, -3.40f, gunmetal),
          BoxSpec(-8.37f, 1.06f, -3.40f, -6.33f, 2.30f, -3.35f, 0xFFFFFFFF.toInt(), TextureKind.GITHUB_MATRIX, emissive = 0.58f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "foundry_keyboard",
        zoneId = "foundry",
        title = "Mechanical Cyberdeck",
        subtitle = "Unexpected Keyboard",
        categoryHint = "tools",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("unexpected keyboard", "keyboard"),
        hitBox = Aabb3(-9.15f, 0.65f, -0.45f, -8.55f, 1.15f, 0.45f),
        parts = listOf(
          BoxSpec(-9.10f, 0.78f, -0.40f, -8.65f, 0.88f, 0.40f, copper, emissive = 0.25f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "foundry_kinematics",
        zoneId = "foundry",
        title = "Kinematics & Rigging Bench",
        subtitle = "RigScript, FrameFlow, Animation",
        categoryHint = "code",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("rigscript", "frameflow", "animation", "spine"),
        hitBox = Aabb3(-8.2f, 0.0f, 2.15f, -5.8f, 1.65f, 3.45f),
        colliderBox = Aabb2D(-8.2f, 2.15f, -5.8f, 3.45f),
        parts = listOf(
          BoxSpec(-8.1f, 0.0f, 2.25f, -5.9f, 0.78f, 3.35f, gunmetal),
          BoxSpec(-7.7f, 0.80f, 2.65f, -6.3f, 1.48f, 2.85f, 0xFFFFFFFF.toInt(), TextureKind.KINEMATICS_DECK, emissive = 0.55f),
        ),
      )
    )

    // =========================================================================
    // 4. ACOUSTICS & ART STUDIO (East Wing, X = 4.2..11.2, Y = 0.0)
    // =========================================================================
    list.add(
      StationProp(
        id = "door_to_bridge_studio",
        zoneId = "studio",
        title = "Return to Ship Deck",
        subtitle = "Tap to return to the Ship Deck",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "bridge",
        accentColor = brass,
        hitBox = Aabb3(4.10f, 0.0f, 1.75f, 4.50f, 2.55f, 3.25f),
        parts = listOf(
          BoxSpec(4.22f, 0.0f, 1.85f, 4.38f, 2.40f, 3.15f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(4.38f, 0.85f, 1.95f, 4.44f, 2.25f, 3.05f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_BRIDGE, emissive = 0.54f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "studio_drafting",
        zoneId = "studio",
        title = "Illuminated Drafting Table",
        subtitle = "ibisPaint X, FlipaClip, PixelLab, Canva, BG Remover",
        categoryHint = "creative",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("ibispaint", "flipaclip", "pixellab", "canva", "background remover"),
        hitBox = Aabb3(6.4f, 0.0f, -2.95f, 8.6f, 1.65f, -1.65f),
        colliderBox = Aabb2D(6.4f, -2.95f, 8.6f, -1.65f),
        parts = listOf(
          BoxSpec(6.5f, 0.0f, -2.85f, 8.5f, 0.78f, -1.75f, oak),
          BoxSpec(6.7f, 0.80f, -2.70f, 8.3f, 1.38f, -2.50f, 0xFFFFFFFF.toInt(), TextureKind.DRAFTING_CANVAS, emissive = 0.22f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "studio_gallery",
        zoneId = "studio",
        title = "Backlit Photo Viewer",
        subtitle = "AI Gallery & Photos",
        categoryHint = "media",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("ai gallery", "photos", "gallery"),
        hitBox = Aabb3(9.4f, 0.85f, -3.55f, 10.9f, 2.35f, -3.15f),
        parts = listOf(
          BoxSpec(9.45f, 0.95f, -3.52f, 10.85f, 2.25f, -3.40f, steel),
          BoxSpec(9.53f, 1.03f, -3.40f, 10.77f, 2.17f, -3.35f, 0xFFFFFFFF.toInt(), TextureKind.DRAFTING_CANVAS, emissive = 0.26f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "studio_audio_rack",
        zoneId = "studio",
        title = "Mastering & Mic Rack",
        subtitle = "Dolby On, Recorder, Shazam",
        categoryHint = "audio",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("dolby", "recorder", "shazam", "voice"),
        hitBox = Aabb3(9.5f, 0.0f, -1.15f, 10.95f, 2.05f, 0.45f),
        colliderBox = Aabb2D(9.5f, -1.15f, 10.95f, 0.45f),
        parts = listOf(
          BoxSpec(9.65f, 0.0f, -1.05f, 10.85f, 1.85f, 0.35f, gunmetal),
          BoxSpec(9.58f, 0.88f, -0.95f, 9.65f, 1.68f, 0.25f, 0xFFFFFFFF.toInt(), TextureKind.AUDIO_VU, emissive = 0.60f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "studio_video_deck",
        zoneId = "studio",
        title = "Dual-Timeline Video Deck",
        subtitle = "YouCut & YT Studio",
        categoryHint = "video",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("youcut", "yt studio", "creator studio", "capcut"),
        hitBox = Aabb3(6.4f, 0.0f, 1.75f, 8.6f, 1.75f, 3.25f),
        colliderBox = Aabb2D(6.4f, 1.75f, 8.6f, 3.25f),
        parts = listOf(
          BoxSpec(6.5f, 0.0f, 1.85f, 8.5f, 0.78f, 3.15f, gunmetal),
          BoxSpec(6.7f, 0.82f, 2.65f, 8.3f, 1.56f, 2.85f, 0xFFFFFFFF.toInt(), TextureKind.KINEMATICS_DECK, emissive = 0.55f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "studio_media_player",
        zoneId = "studio",
        title = "Playback Console",
        subtitle = "FM, VLC, Visha Player",
        categoryHint = "audio",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("vlc", "visha", "fm radio", "fm", "player"),
        hitBox = Aabb3(9.35f, 0.0f, 1.45f, 10.85f, 1.65f, 2.95f),
        colliderBox = Aabb2D(9.35f, 1.45f, 10.85f, 2.95f),
        parts = listOf(
          BoxSpec(9.45f, 0.0f, 1.55f, 10.75f, 0.85f, 2.85f, copper),
          BoxSpec(9.55f, 0.88f, 1.75f, 10.65f, 1.48f, 2.65f, 0xFFFFFFFF.toInt(), TextureKind.AUDIO_VU, emissive = 0.50f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "studio_poster_0",
        zoneId = "studio",
        title = "Studio Art Frame",
        subtitle = "Write-up, Art Print, or Photo",
        categoryHint = "poster",
        action = PropAction.EDIT_POSTER,
        hitBox = Aabb3(4.30f, 0.95f, -3.55f, 5.95f, 2.45f, -3.15f),
        parts = listOf(
          BoxSpec(4.45f, 1.05f, -3.52f, 5.85f, 2.38f, -3.40f, copper),
          BoxSpec(4.53f, 1.13f, -3.40f, 5.77f, 2.30f, -3.35f, 0xFFFFFFFF.toInt(), TextureKind.POSTER_1, emissive = 0.25f),
        ),
      )
    )

    // =========================================================================
    // 5. TIMBER LIBRARY & SANCTUARY MEZZANINE (Y = +2.2)
    // =========================================================================
    list.add(
      StationProp(
        id = "door_to_bridge_sanctuary",
        zoneId = "sanctuary",
        title = "Return to Ship Deck",
        subtitle = "Tap to return to the Ship Deck",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "bridge",
        accentColor = brass,
        hitBox = Aabb3(-4.35f, 2.2f, -6.95f, -3.95f, 4.75f, -5.25f),
        parts = listOf(
          BoxSpec(-4.24f, 2.2f, -6.85f, -4.08f, 4.60f, -5.35f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-4.30f, 2.95f, -6.72f, -4.24f, 4.42f, -5.48f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_BRIDGE, emissive = 0.54f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_skylight_window",
        zoneId = "sanctuary",
        title = "Library Sky Dome",
        subtitle = "Tap skylight to cycle weather mood",
        categoryHint = "weather",
        action = PropAction.CYCLE_WEATHER,
        hitBox = Aabb3(-9.2f, 5.42f, -8.2f, -5.8f, 5.65f, -5.4f),
        parts = listOf(
          BoxSpec(-9.2f, 5.52f, -8.2f, -5.8f, 5.62f, -5.4f, 0xFFD9E6DC.toInt(), TextureKind.GLASS_SKY, emissive = 0.72f, isSkyGlass = true),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_lectern",
        zoneId = "sanctuary",
        title = "Devotional Lectern",
        subtitle = "Bible, BibleProject, The Chosen",
        categoryHint = "books",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("bible", "bibleproject", "the chosen", "youversion"),
        hitBox = Aabb3(-10.5f, 2.2f, -8.8f, -9.1f, 3.9f, -7.4f),
        colliderBox = Aabb2D(-10.5f, -8.8f, -9.1f, -7.4f),
        parts = listOf(
          BoxSpec(-10.2f, 2.2f, -8.4f, -9.4f, 3.25f, -7.7f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-10.3f, 3.25f, -8.5f, -9.3f, 3.45f, -7.6f, 0xFFFFFFFF.toInt(), TextureKind.SANCTUARY_LECTERN, emissive = 0.35f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_radio",
        zoneId = "sanctuary",
        title = "Devotional Receiver",
        subtitle = "DCLM Radio & DCLM GHS",
        categoryHint = "audio",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("dclm", "ghs", "radio"),
        hitBox = Aabb3(-8.5f, 2.2f, -9.1f, -7.3f, 3.65f, -8.2f),
        colliderBox = Aabb2D(-8.5f, -9.1f, -7.3f, -8.2f),
        parts = listOf(
          BoxSpec(-8.4f, 2.2f, -9.0f, -7.4f, 2.95f, -8.3f, oak),
          BoxSpec(-8.2f, 2.96f, -8.85f, -7.6f, 3.40f, -8.45f, 0xFFFFFFFF.toInt(), TextureKind.SANCTUARY_LECTERN, emissive = 0.40f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_bookshelf",
        zoneId = "sanctuary",
        title = "Library Bookshelf",
        subtitle = "Lernin, ReadEra, ElevenReader, Preply, Medium, Translate",
        categoryHint = "books",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("lernin", "readera", "elevenreader", "preply", "medium", "translate"),
        hitBox = Aabb3(-10.9f, 2.2f, -6.9f, -9.8f, 4.7f, -4.6f),
        colliderBox = Aabb2D(-10.9f, -6.9f, -9.8f, -4.6f),
        parts = listOf(
          BoxSpec(-10.85f, 2.2f, -6.8f, -10.05f, 4.55f, -4.7f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-10.05f, 2.35f, -6.72f, -9.95f, 4.42f, -4.78f, 0xFFFFFFFF.toInt(), TextureKind.BOOK_SPINES, emissive = 0.28f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_doc_press",
        zoneId = "sanctuary",
        title = "Document Press",
        subtitle = "PDF Reader, iLovePDF, Docs, Sheets, Slides",
        categoryHint = "productivity",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("pdf", "ilovepdf", "compress pdf", "docs", "sheets", "slides"),
        hitBox = Aabb3(-6.75f, 2.2f, -5.75f, -5.00f, 3.7f, -4.55f),
        colliderBox = Aabb2D(-6.75f, -5.75f, -5.00f, -4.55f),
        parts = listOf(
          BoxSpec(-6.65f, 2.2f, -5.65f, -5.10f, 2.98f, -4.65f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-6.38f, 3.00f, -5.45f, -5.38f, 3.55f, -5.25f, 0xFFFFFFFF.toInt(), TextureKind.SANCTUARY_SHELF, emissive = 0.42f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_notes_desk",
        zoneId = "sanctuary",
        title = "Quiet Writing Desk",
        subtitle = "Notion, Keep, Notebook, Notepad, Inkwell, Unwind",
        categoryHint = "productivity",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("notion", "keep", "notebook", "notepad", "inkwell", "unwind"),
        hitBox = Aabb3(-9.05f, 2.2f, -7.25f, -7.55f, 3.55f, -6.00f),
        colliderBox = Aabb2D(-9.05f, -7.25f, -7.55f, -6.00f),
        parts = listOf(
          BoxSpec(-8.95f, 2.2f, -7.15f, -7.65f, 2.96f, -6.10f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-8.65f, 2.98f, -6.88f, -7.95f, 3.32f, -6.30f, 0xFFFFFFFF.toInt(), TextureKind.SANCTUARY_LECTERN, emissive = 0.35f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_lamp",
        zoneId = "sanctuary",
        title = "Library Reading Lamp",
        subtitle = "Cycle Warm Lamp & Focus Glow",
        categoryHint = "lamp",
        action = PropAction.TOGGLE_LAMP,
        hitBox = Aabb3(-6.9f, 2.2f, -9.0f, -5.8f, 3.85f, -8.1f),
        parts = listOf(
          BoxSpec(-6.5f, 2.2f, -8.7f, -6.2f, 3.35f, -8.4f, brass),
          BoxSpec(-6.65f, 3.35f, -8.85f, -6.05f, 3.68f, -8.25f, brass, emissive = 0.82f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_widget_board",
        zoneId = "sanctuary",
        title = "Library Widget Board",
        subtitle = "Quiet Loft Widgets",
        categoryHint = "widgets",
        action = PropAction.OPEN_WIDGETS,
        hitBox = Aabb3(-5.6f, 3.1f, -9.35f, -4.15f, 4.5f, -8.95f),
        parts = listOf(
          BoxSpec(-5.55f, 3.18f, -9.32f, -4.25f, 4.45f, -9.20f, oak),
          BoxSpec(-5.47f, 3.26f, -9.20f, -4.33f, 4.37f, -9.15f, 0xFFFFFFFF.toInt(), TextureKind.SANCTUARY_WIDGET, emissive = 0.40f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "sanctuary_poster_0",
        zoneId = "sanctuary",
        title = "Library Wall Frame",
        subtitle = "Write-up, Art Print, or Photo",
        categoryHint = "poster",
        action = PropAction.EDIT_POSTER,
        hitBox = Aabb3(-9.75f, 3.1f, -9.35f, -8.45f, 4.55f, -8.95f),
        parts = listOf(
          BoxSpec(-9.70f, 3.18f, -9.32f, -8.50f, 4.48f, -9.20f, sage),
          BoxSpec(-9.62f, 3.26f, -9.20f, -8.58f, 4.40f, -9.15f, 0xFFFFFFFF.toInt(), TextureKind.POSTER_2, emissive = 0.25f),
        ),
      )
    )

    // =========================================================================
    // 6. CAPTAIN'S SAFE & REACTOR (Vault, X = -1.8..4.6, Z = -11.2..-4.2)
    // =========================================================================
    list.add(
      StationProp(
        id = "door_to_bridge_vault",
        zoneId = "vault",
        title = "Return to Ship Deck",
        subtitle = "Tap to return to the Ship Deck",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "bridge",
        accentColor = brass,
        hitBox = Aabb3(-1.65f, 0.0f, -4.60f, -0.15f, 2.55f, -4.35f),
        parts = listOf(
          BoxSpec(-1.58f, 0.0f, -4.48f, -0.22f, 2.40f, -4.40f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(-1.46f, 0.85f, -4.54f, -0.34f, 2.25f, -4.48f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_BRIDGE, emissive = 0.54f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "vault_finance_safe",
        zoneId = "vault",
        title = "Confirm Finance App Launch",
        subtitle = "Biometric confirmation for this shortcut only, not an app lock",
        categoryHint = "finance",
        action = PropAction.LAUNCH_BIOMETRIC_CONFIRMATION,
        keywords = listOf("alat", "opay", "palmpay", "bank"),
        hitBox = Aabb3(-1.55f, 0.0f, -10.8f, -0.05f, 2.25f, -9.3f),
        colliderBox = Aabb2D(-1.55f, -10.8f, -0.05f, -9.3f),
        parts = listOf(
          BoxSpec(-1.45f, 0.0f, -10.7f, -0.15f, 2.10f, -9.4f, steel),
          BoxSpec(-1.35f, 0.20f, -9.40f, -0.25f, 1.95f, -9.34f, 0xFFFFFFFF.toInt(), TextureKind.SAFE_VAULT, emissive = 0.45f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "vault_auth_pod",
        zoneId = "vault",
        title = "Confirm Authenticator Launch",
        subtitle = "Biometric confirmation for this shortcut only, not an app lock",
        categoryHint = "security",
        action = PropAction.LAUNCH_BIOMETRIC_CONFIRMATION,
        keywords = listOf("authenticator", "authy", "safety"),
        hitBox = Aabb3(-1.60f, 0.0f, -8.2f, -0.35f, 1.95f, -6.9f),
        colliderBox = Aabb2D(-1.60f, -8.2f, -0.35f, -6.9f),
        parts = listOf(
          BoxSpec(-1.50f, 0.0f, -8.1f, -0.45f, 1.85f, -7.0f, gunmetal),
          BoxSpec(-0.45f, 0.45f, -7.95f, -0.38f, 1.65f, -7.15f, 0xFFFFFFFF.toInt(), TextureKind.SAFE_VAULT, emissive = 0.55f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "vault_isolation_pod",
        zoneId = "vault",
        title = "Isolation Pod",
        subtitle = "Shelter & Work Profile",
        categoryHint = "work",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("shelter", "work", "island"),
        preferWorkProfile = true,
        hitBox = Aabb3(-1.60f, 0.0f, -6.3f, -0.35f, 2.15f, -4.9f),
        colliderBox = Aabb2D(-1.60f, -6.3f, -0.35f, -4.9f),
        parts = listOf(
          BoxSpec(-1.50f, 0.0f, -6.2f, -0.45f, 2.05f, -5.0f, 0xFF3E5566.toInt()),
          BoxSpec(-0.45f, 0.55f, -6.05f, -0.38f, 1.80f, -5.15f, teal, emissive = 0.52f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "vault_telecom_panel",
        zoneId = "vault",
        title = "Telecom & Tunnel Patch",
        subtitle = "Airtel, MTN, kvdata, SIM, Turbo VPN, X-VPN",
        categoryHint = "network",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("airtel", "mtn", "kvdata", "sim toolkit", "turbo vpn", "x-vpn", "vpn"),
        hitBox = Aabb3(0.45f, 0.0f, -11.05f, 2.35f, 2.25f, -10.35f),
        colliderBox = Aabb2D(0.45f, -11.05f, 2.35f, -10.35f),
        parts = listOf(
          BoxSpec(0.55f, 0.0f, -11.0f, 2.25f, 2.15f, -10.50f, gunmetal),
          BoxSpec(0.65f, 0.45f, -10.50f, 2.15f, 1.95f, -10.44f, 0xFFFFFFFF.toInt(), TextureKind.TELECOM_PATCH, emissive = 0.52f),
        ),
      )
    )

    // Telemetry monitor only (Settings stay hidden until bottom-center swipe-up dock)
    list.add(
      StationProp(
        id = "vault_reactor_wall",
        zoneId = "vault",
        title = "Reactor Telemetry Wall",
        subtitle = "Live Battery, Thermal & Device Care",
        categoryHint = "files",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("phone master", "carlcare", "tecno", "device care", "welife"),
        hitBox = Aabb3(2.85f, 0.0f, -11.05f, 4.40f, 2.35f, -10.25f),
        colliderBox = Aabb2D(2.85f, -11.05f, 4.40f, -10.25f),
        parts = listOf(
          BoxSpec(2.95f, 0.0f, -11.0f, 4.35f, 2.25f, -10.45f, steel),
          BoxSpec(3.05f, 0.55f, -10.45f, 4.25f, 2.05f, -10.39f, 0xFFFFFFFF.toInt(), TextureKind.REACTOR_SCREEN, emissive = 0.65f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "vault_data_rack",
        zoneId = "vault",
        title = "Modular Data Racks",
        subtitle = "Files, Drive, Google One, Xender, Mobile Cloner",
        categoryHint = "files",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("file manager", "files", "drive", "google one", "xender", "cloner"),
        hitBox = Aabb3(3.45f, 0.0f, -8.8f, 4.45f, 2.20f, -6.4f),
        colliderBox = Aabb2D(3.45f, -8.8f, 4.45f, -6.4f),
        parts = listOf(
          BoxSpec(3.55f, 0.0f, -8.7f, 4.40f, 2.10f, -6.5f, gunmetal),
          BoxSpec(3.49f, 0.70f, -8.5f, 3.55f, 1.85f, -6.7f, brass, emissive = 0.40f),
        ),
      )
    )

    // =========================================================================
    // 7. PIT-LANE GARAGE & CINEMA (Y = -2.4, X = 4.2..11.4, Z = 8.2..14.2)
    // =========================================================================
    list.add(
      StationProp(
        id = "door_to_bridge_arena",
        zoneId = "arena",
        title = "Return to Ship Deck",
        subtitle = "Tap to return to the Ship Deck",
        categoryHint = "door",
        action = PropAction.OPEN_DOOR,
        targetZoneId = "bridge",
        accentColor = brass,
        hitBox = Aabb3(6.45f, -2.4f, 8.10f, 7.65f, 0.25f, 8.55f),
        parts = listOf(
          BoxSpec(6.55f, -2.4f, 8.18f, 7.55f, 0.12f, 8.30f, oak, TextureKind.OAK_TIMBER),
          BoxSpec(6.62f, -1.65f, 8.30f, 7.48f, 0.02f, 8.36f, 0xFFFFFFFF.toInt(), TextureKind.DOOR_BRIDGE, emissive = 0.56f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "arena_racing_rig",
        zoneId = "arena",
        title = "Racing Simulator Cockpit",
        subtitle = "Asphalt, Asphalt 8, BB Racing, Tiny Ride",
        categoryHint = "games",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("asphalt", "bb racing", "tiny ride", "racing"),
        hitBox = Aabb3(4.5f, -2.4f, 11.4f, 6.4f, -0.5f, 13.7f),
        colliderBox = Aabb2D(4.5f, 11.4f, 6.4f, 13.7f),
        parts = listOf(
          BoxSpec(4.65f, -2.4f, 11.55f, 6.25f, -1.65f, 13.55f, gunmetal),
          BoxSpec(4.70f, -2.4f, 11.50f, 4.95f, -1.85f, 12.10f, rubberTire),
          BoxSpec(5.95f, -2.4f, 11.50f, 6.20f, -1.85f, 12.10f, rubberTire),
          BoxSpec(4.80f, -1.65f, 12.95f, 6.10f, -0.75f, 13.45f, 0xFFFFFFFF.toInt(), TextureKind.RACING_COCKPIT, emissive = 0.65f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "arena_war_table",
        zoneId = "arena",
        title = "Tactical War-Table",
        subtitle = "Iron Marines, Kingdom Rush, MW2, BombSquad",
        categoryHint = "games",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("iron marines", "kingdom rush", "kr battles", "mw2", "bombsquad"),
        hitBox = Aabb3(7.05f, -2.4f, 9.65f, 8.75f, -0.8f, 11.30f),
        colliderBox = Aabb2D(7.05f, 9.65f, 8.75f, 11.30f),
        parts = listOf(
          BoxSpec(7.18f, -2.4f, 9.78f, 8.62f, -1.55f, 11.18f, steel),
          BoxSpec(7.28f, -1.55f, 9.88f, 8.52f, -1.42f, 11.08f, 0xFFFFFFFF.toInt(), TextureKind.WAR_TABLE, emissive = 0.65f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "arena_board_lounge",
        zoneId = "arena",
        title = "Board Lounge Table",
        subtitle = "Chess, lichess, Vita Mahjong, Tile Explorer, MouseBot, AHA",
        categoryHint = "games",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("chess", "lichess", "mahjong", "tile explorer", "mousebot", "aha"),
        hitBox = Aabb3(9.2f, -2.4f, 11.6f, 11.0f, -0.8f, 13.6f),
        colliderBox = Aabb2D(9.2f, 11.6f, 11.0f, 13.6f),
        parts = listOf(
          BoxSpec(9.35f, -2.4f, 11.75f, 10.85f, -1.55f, 13.45f, oak),
          BoxSpec(9.45f, -1.55f, 11.85f, 10.75f, -1.46f, 13.35f, 0xFFFFFFFF.toInt(), TextureKind.WAR_TABLE, emissive = 0.45f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "arena_cinema_wall",
        zoneId = "arena",
        title = "Cinema Screening Wall",
        subtitle = "YouTube, BiliBili, Tubi TV",
        categoryHint = "video",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("youtube", "bilibili", "tubi"),
        hitBox = Aabb3(7.65f, -2.1f, 8.25f, 10.55f, 0.25f, 8.75f),
        parts = listOf(
          BoxSpec(7.75f, -1.85f, 8.28f, 10.45f, 0.15f, 8.42f, gunmetal),
          BoxSpec(7.85f, -1.75f, 8.42f, 10.35f, 0.05f, 8.48f, 0xFFFFFFFF.toInt(), TextureKind.CINEMA_WALL, emissive = 0.72f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "arena_short_kiosk",
        zoneId = "arena",
        title = "Vertical Stream Kiosk",
        subtitle = "TikTok Lite",
        categoryHint = "video",
        action = PropAction.LAUNCH_STATION_APP,
        isSocialAccent = true,
        keywords = listOf("tiktok"),
        hitBox = Aabb3(9.9f, -2.4f, 9.2f, 11.1f, -0.2f, 10.2f),
        colliderBox = Aabb2D(9.9f, 9.2f, 11.1f, 10.2f),
        parts = listOf(
          BoxSpec(10.05f, -2.4f, 9.35f, 10.95f, -0.45f, 10.05f, gunmetal),
          BoxSpec(9.99f, -1.85f, 9.45f, 10.05f, -0.55f, 9.95f, 0xFFFFFFFF.toInt(), TextureKind.CINEMA_WALL, emissive = 0.58f),
        ),
      )
    )

    list.add(
      StationProp(
        id = "arena_jukebox",
        zoneId = "arena",
        title = "Sound Tower Jukebox",
        subtitle = "YT Music, Boomplay, AntennaPod",
        categoryHint = "audio",
        action = PropAction.LAUNCH_STATION_APP,
        keywords = listOf("yt music", "boomplay", "antennapod", "spotify"),
        hitBox = Aabb3(6.8f, -2.4f, 12.6f, 8.3f, -0.3f, 13.9f),
        colliderBox = Aabb2D(6.8f, 12.6f, 8.3f, 13.9f),
        parts = listOf(
          BoxSpec(6.95f, -2.4f, 12.75f, 8.15f, -0.45f, 13.75f, gunmetal),
          BoxSpec(7.05f, -1.95f, 12.69f, 8.05f, -0.60f, 12.75f, 0xFFFFFFFF.toInt(), TextureKind.JUKEBOX_TOWER, emissive = 0.65f),
        ),
      )
    )

    return list
  }

  private fun buildSocketRails(): List<SocketRailSpec> {
    return listOf(
      SocketRailSpec(
        id = "rail_bridge",
        zoneId = "bridge",
        originX = -3.72f, originY = 1.75f, originZ = 4.00f,
        stepX = 0.56f, stepZ = 0f,
        normalX = 0f, normalZ = -1f,
        maxSlots = 4,
        categoryBuckets = listOf("social", "news", "maps", "comms", "browser"),
      ),
      SocketRailSpec(
        id = "rail_aicore",
        zoneId = "aicore",
        originX = -1.80f, originY = 0.70f, originZ = 12.40f,
        stepX = 0.72f, stepZ = 0f,
        normalX = 0f, normalZ = -1f,
        maxSlots = 6,
        categoryBuckets = listOf("ai"),
      ),
      SocketRailSpec(
        id = "rail_foundry",
        zoneId = "foundry",
        originX = -9.60f, originY = 2.05f, originZ = 3.40f,
        stepX = 0.72f, stepZ = 0f,
        normalX = 0f, normalZ = -1f,
        maxSlots = 6,
        categoryBuckets = listOf("code", "tools"),
      ),
      SocketRailSpec(
        id = "rail_studio",
        zoneId = "studio",
        originX = 6.36f, originY = 1.68f, originZ = -3.40f,
        stepX = 0.54f, stepZ = 0f,
        normalX = 0f, normalZ = 1f,
        maxSlots = 6,
        categoryBuckets = listOf("image", "audio", "creative", "media"),
      ),
      SocketRailSpec(
        id = "rail_sanctuary",
        zoneId = "sanctuary",
        originX = -7.05f, originY = 4.10f, originZ = -4.36f,
        stepX = 0.50f, stepZ = 0f,
        normalX = 0f, normalZ = -1f,
        maxSlots = 6,
        categoryBuckets = listOf("productivity", "books"),
      ),
      SocketRailSpec(
        id = "rail_vault",
        zoneId = "vault",
        originX = 4.44f, originY = 1.55f, originZ = -6.08f,
        stepX = 0f, stepZ = 0.48f,
        normalX = -1f, normalZ = 0f,
        maxSlots = 4,
        categoryBuckets = listOf("files", "settings", "finance", "security", "network"),
      ),
      SocketRailSpec(
        id = "rail_arena",
        zoneId = "arena",
        originX = 4.35f, originY = -0.65f, originZ = 8.65f,
        stepX = 0f, stepZ = 0.56f,
        normalX = 1f, normalZ = 0f,
        maxSlots = 5,
        categoryBuckets = listOf("game", "video"),
      ),
    )
  }

  private fun parseColor(hex: String): Int {
    val clean = hex.removePrefix("#")
    return if (clean.length == 6) {
      (0xFF000000L or clean.toLong(16)).toInt()
    } else {
      clean.toLong(16).toInt()
    }
  }
}
