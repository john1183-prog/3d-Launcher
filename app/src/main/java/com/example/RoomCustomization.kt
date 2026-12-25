package com.example

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

enum class RoomPalettePreset(
  val label: String,
  val floorColor: Int,
  val wallColor: Int,
  val ceilingColor: Int,
  val accentColor: Int,
) {
  DEFAULT("Ship Deck Default", 0xFF5E4330.toInt(), 0xFF28201A.toInt(), 0xFF1A1410.toInt(), 0xFFE2A84B.toInt()),
  OBSIDIAN("Deep Slate", 0xFF151921.toInt(), 0xFF1E2633.toInt(), 0xFF0E1218.toInt(), 0xFF4BB6B8.toInt()),
  WARM_OAK("Walnut & Brass", 0xFF5D432F.toInt(), 0xFF3B2C24.toInt(), 0xFF241A15.toInt(), 0xFFE2A84B.toInt()),
  SAGE_LOFT("Library Sage", 0xFF424B45.toInt(), 0xFF2D3E36.toInt(), 0xFF1F2B25.toInt(), 0xFF70967B.toInt()),
  MIDNIGHT_NEON("AI Observatory", 0xFF121626.toInt(), 0xFF182036.toInt(), 0xFF0A0D18.toInt(), 0xFF4BB6B8.toInt()),
  SANDSTONE("Terracotta Hull", 0xFF5A4E43.toInt(), 0xFF463C34.toInt(), 0xFF2B241F.toInt(), 0xFFD9794A.toInt()),
}

enum class RoomFloorFinish(
  val label: String,
  val textureKind: TextureKind?,
) {
  DEFAULT("Room Default", null),
  CONCRETE("Stone & Slate", TextureKind.CONCRETE_FLOOR),
  OAK("Walnut Planks", TextureKind.OAK_TIMBER),
  STEEL_GRID("Tech Grid", TextureKind.GRID_STEEL),
  GARAGE_CHECK("Pit-Lane Check", TextureKind.GARAGE_FLOOR),
}

enum class RoomAccentColor(
  val label: String,
  val colorInt: Int?,
) {
  DEFAULT("Default", null),
  CYAN("Sea Teal", 0xFF4BB6B8.toInt()),
  AMBER("Ship Brass", 0xFFE2A84B.toInt()),
  COPPER("Terracotta", 0xFFD9794A.toInt()),
  SAGE("Library Sage", 0xFF70967B.toInt()),
  VIOLET("Violet", 0xFF8B5CF6.toInt()),
  ROSE("Racing Red", 0xFFF43F5E.toInt()),
}

enum class WeatherFxMode(val shaderId: Int, val badgeLabel: String) {
  CLEAR(0, "Clear Horizon"),
  MIST(1, "Golden Mist"),
  RAIN(2, "Rain Squall"),
  STARLIGHT(3, "Starlight Sea"),
}

enum class SkyMoodPreset(
  val label: String,
  val forcedHour: Float?,
  val ambientMultiplier: Float,
  val weatherFx: WeatherFxMode,
) {
  AUTO("Live Ocean Clock", null, 1.0f, WeatherFxMode.CLEAR),
  DAYLIGHT("Clear Breeze", 11.5f, 1.16f, WeatherFxMode.CLEAR),
  DUSK("Golden Dusk", 18.2f, 0.98f, WeatherFxMode.MIST),
  RAIN("Rain Squall", 15.2f, 0.88f, WeatherFxMode.RAIN),
  NOCTURNE("Starlight Night", 23.0f, 0.80f, WeatherFxMode.STARLIGHT),
}

enum class RoomThemeArchetype(val doorSubtitle: String) {
  SHIP_DECK("Bridge & Top 4"),
  GARAGE("Pit-Lane Garage"),
  AI_LAB("AI Observatory"),
  LIBRARY("Timber Library"),
  WORKSHOP("Craft Workshop"),
  STUDIO("Acoustics Studio"),
  VAULT("Captain's Safe");

  companion object {
    fun forZone(zoneId: String): RoomThemeArchetype = when (zoneId) {
      "bridge" -> SHIP_DECK
      "arena" -> GARAGE
      "aicore" -> AI_LAB
      "sanctuary" -> LIBRARY
      "foundry" -> WORKSHOP
      "studio" -> STUDIO
      "vault" -> VAULT
      else -> SHIP_DECK
    }
  }
}

data class RoomCustomization(
  val zoneId: String,
  val customName: String? = null,
  val palette: RoomPalettePreset = RoomPalettePreset.DEFAULT,
  val floorFinish: RoomFloorFinish = RoomFloorFinish.DEFAULT,
  val accentOverride: RoomAccentColor = RoomAccentColor.DEFAULT,
  val quietMute: Boolean? = null,
)

data class CameraVista(
  val id: String,
  val name: String,
  val zoneId: String,
  val x: Float,
  val z: Float,
  val yawDeg: Float,
  val pitchDeg: Float,
)

fun AtelierWorld.applyCustomizations(customizations: Map<String, RoomCustomization>): AtelierWorld {
  if (customizations.isEmpty()) return this

  val updatedZones = zones.map { zone ->
    val c = customizations[zone.id] ?: return@map zone
    val usePalette = c.palette != RoomPalettePreset.DEFAULT
    val nextFloorColor = if (usePalette) c.palette.floorColor else zone.floorColor
    val nextWallColor = if (usePalette) c.palette.wallColor else zone.wallColor
    val nextCeilingColor = if (usePalette) c.palette.ceilingColor else zone.ceilingColor
    val nextAccent = c.accentOverride.colorInt
      ?: if (usePalette) c.palette.accentColor else zone.accentColor
    val nextFloorTex = c.floorFinish.textureKind ?: zone.floorTexture
    val nextName = c.customName?.trim()?.takeIf { it.isNotEmpty() } ?: zone.name
    val nextCompact = c.customName?.trim()?.takeIf { it.isNotEmpty() }?.take(14) ?: zone.compactLabel
    val nextSanctuary = c.quietMute ?: zone.isSanctuary
    zone.copy(
      name = nextName,
      compactLabel = nextCompact,
      floorColor = nextFloorColor,
      wallColor = nextWallColor,
      ceilingColor = nextCeilingColor,
      accentColor = nextAccent,
      floorTexture = nextFloorTex,
      isSanctuary = nextSanctuary,
    )
  }

  val zoneById = updatedZones.associateBy { it.id }
  val updatedArch = architectureBoxes.map { box ->
    val zid = box.zoneId ?: return@map box
    val c = customizations[zid] ?: return@map box
    val z = zoneById[zid] ?: return@map box
    when {
      box.isSkyGlass -> box
      box.isConduit -> box.copy(color = z.accentColor)
      else -> {
        val usePalette = c.palette != RoomPalettePreset.DEFAULT
        val wallTex = if (c.floorFinish == RoomFloorFinish.OAK && box.texture == TextureKind.OAK_TIMBER) {
          TextureKind.OAK_TIMBER
        } else {
          box.texture
        }
        if (usePalette) {
          box.copy(color = z.wallColor, texture = wallTex)
        } else {
          box
        }
      }
    }
  }

  return copy(
    zones = updatedZones,
    architectureBoxes = updatedArch,
  )
}

class RoomCustomizationStore(
  context: Context,
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
) {

  fun getRoomCustomizations(): Map<String, RoomCustomization> {
    val raw = prefs.getString(KEY_ROOM_CUSTOMIZATIONS, null) ?: return emptyMap()
    val map = LinkedHashMap<String, RoomCustomization>()
    runCatching {
      val obj = JSONObject(raw)
      val keys = obj.keys()
      while (keys.hasNext()) {
        val zid = keys.next()
        val item = obj.getJSONObject(zid)
        val palette = runCatching {
          RoomPalettePreset.valueOf(item.optString("palette", RoomPalettePreset.DEFAULT.name))
        }.getOrDefault(RoomPalettePreset.DEFAULT)
        val finish = runCatching {
          RoomFloorFinish.valueOf(item.optString("floorFinish", RoomFloorFinish.DEFAULT.name))
        }.getOrDefault(RoomFloorFinish.DEFAULT)
        val accent = runCatching {
          RoomAccentColor.valueOf(item.optString("accent", RoomAccentColor.DEFAULT.name))
        }.getOrDefault(RoomAccentColor.DEFAULT)
        val customName = item.optString("customName", "").trim().takeIf { it.isNotEmpty() }
        val quietMute = if (item.has("quietMute")) item.getBoolean("quietMute") else null
        map[zid] = RoomCustomization(
          zoneId = zid,
          customName = customName,
          palette = palette,
          floorFinish = finish,
          accentOverride = accent,
          quietMute = quietMute,
        )
      }
    }
    return map
  }

  fun saveRoomCustomization(customization: RoomCustomization) {
    val current = getRoomCustomizations().toMutableMap()
    val isDefault = customization.customName.isNullOrBlank() &&
      customization.palette == RoomPalettePreset.DEFAULT &&
      customization.floorFinish == RoomFloorFinish.DEFAULT &&
      customization.accentOverride == RoomAccentColor.DEFAULT &&
      customization.quietMute == null
    if (isDefault) {
      current.remove(customization.zoneId)
    } else {
      current[customization.zoneId] = customization
    }
    writeRoomCustomizations(current)
  }

  fun resetRoomCustomization(zoneId: String) {
    val current = getRoomCustomizations().toMutableMap()
    if (current.remove(zoneId) != null) {
      writeRoomCustomizations(current)
    }
  }

  private fun writeRoomCustomizations(map: Map<String, RoomCustomization>) {
    val root = JSONObject()
    for ((zid, c) in map) {
      val item = JSONObject().apply {
        if (!c.customName.isNullOrBlank()) put("customName", c.customName.trim())
        put("palette", c.palette.name)
        put("floorFinish", c.floorFinish.name)
        put("accent", c.accentOverride.name)
        c.quietMute?.let { put("quietMute", it) }
      }
      root.put(zid, item)
    }
    prefs.edit().putString(KEY_ROOM_CUSTOMIZATIONS, root.toString()).apply()
  }

  fun getSkyMoodPreset(): SkyMoodPreset {
    val name = prefs.getString(KEY_SKY_MOOD, SkyMoodPreset.AUTO.name)
    return runCatching { SkyMoodPreset.valueOf(name ?: SkyMoodPreset.AUTO.name) }
      .getOrDefault(SkyMoodPreset.AUTO)
  }

  fun setSkyMoodPreset(preset: SkyMoodPreset) {
    prefs.edit().putString(KEY_SKY_MOOD, preset.name).apply()
  }

  fun getSavedVistas(): List<CameraVista> {
    val raw = prefs.getString(KEY_SAVED_VISTAS, null) ?: return emptyList()
    val result = mutableListOf<CameraVista>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        result.add(
          CameraVista(
            id = obj.getString("id"),
            name = obj.getString("name"),
            zoneId = obj.optString("zoneId", "bridge"),
            x = obj.getDouble("x").toFloat(),
            z = obj.getDouble("z").toFloat(),
            yawDeg = obj.getDouble("yawDeg").toFloat(),
            pitchDeg = obj.optDouble("pitchDeg", -6.0).toFloat(),
          )
        )
      }
    }
    return result
  }

  fun addVista(vista: CameraVista): List<CameraVista> {
    val current = getSavedVistas().toMutableList()
    current.removeAll { it.id == vista.id }
    current.add(0, vista)
    val capped = current.take(8)
    writeVistas(capped)
    return capped
  }

  fun deleteVista(vistaId: String): List<CameraVista> {
    val current = getSavedVistas().filterNot { it.id == vistaId }
    writeVistas(current)
    return current
  }

  private fun writeVistas(list: List<CameraVista>) {
    val arr = JSONArray()
    for (v in list) {
      arr.put(
        JSONObject().apply {
          put("id", v.id)
          put("name", v.name)
          put("zoneId", v.zoneId)
          put("x", v.x.toDouble())
          put("z", v.z.toDouble())
          put("yawDeg", v.yawDeg.toDouble())
          put("pitchDeg", v.pitchDeg.toDouble())
        }
      )
    }
    prefs.edit().putString(KEY_SAVED_VISTAS, arr.toString()).apply()
  }

  companion object {
    private const val PREFS_NAME = "atrium_room_customization_prefs"
    private const val KEY_ROOM_CUSTOMIZATIONS = "room_customizations_json"
    private const val KEY_SKY_MOOD = "sky_mood_preset"
    private const val KEY_SAVED_VISTAS = "saved_camera_vistas_json"
  }
}
