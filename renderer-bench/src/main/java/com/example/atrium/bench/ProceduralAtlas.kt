package com.example.atrium.bench

/**
 * Deterministic, CPU-generated atlas shared by renderer workloads.
 *
 * Pixels are tightly packed RGBA8, row-major, with a 4x4 tile layout.
 * Generation happens once when a renderer is initialized, never per frame.
 */
object ProceduralAtlas {
  const val WIDTH = 256
  const val HEIGHT = 256
  const val CHANNELS = 4
  const val TILE_COLUMNS = 4
  const val TILE_ROWS = 4
  const val TILE_SIZE = WIDTH / TILE_COLUMNS
  const val BYTE_COUNT = WIDTH * HEIGHT * CHANNELS

  data class UvRect(
    val minU: Float,
    val minV: Float,
    val maxU: Float,
    val maxV: Float,
  )

  private val palette = intArrayOf(
    0x24313A, 0xB87543, 0x397E83, 0x667D8A,
    0x6B8069, 0xD0B58B, 0x52616B, 0xA65F45,
    0x35434B, 0xC28C5B, 0x477F78, 0x8C9A91,
    0x59656B, 0xD5C6A8, 0x3E666D, 0x916F58,
  )

  /** Returns a fresh, deterministic RGBA8 atlas. */
  fun generateRgba(): ByteArray {
    val pixels = ByteArray(BYTE_COUNT)
    for (y in 0 until HEIGHT) {
      val tileY = y / TILE_SIZE
      val localY = y % TILE_SIZE
      for (x in 0 until WIDTH) {
        val tileX = x / TILE_SIZE
        val localX = x % TILE_SIZE
        val tile = tileY * TILE_COLUMNS + tileX
        val base = palette[tile]
        val pattern = patternValue(tile, localX, localY)
        val shade = when (pattern) {
          0 -> 0.72f
          1 -> 0.88f
          2 -> 1.0f
          else -> 1.12f
        }
        val offset = (y * WIDTH + x) * CHANNELS
        pixels[offset] = channel(base ushr 16, shade)
        pixels[offset + 1] = channel(base ushr 8, shade)
        pixels[offset + 2] = channel(base, shade)
        pixels[offset + 3] = 0xFF.toByte()
      }
    }
    return pixels
  }

  /**
   * Maps a stable object ID to one atlas tile. Half-texel inset avoids sampling
   * neighboring tiles at tile boundaries when linear filtering is enabled.
   */
  fun uvRectForObject(objectId: Int): UvRect {
    val tile = Math.floorMod(objectId, TILE_COLUMNS * TILE_ROWS)
    val column = tile % TILE_COLUMNS
    val row = tile / TILE_COLUMNS
    val inset = 0.5f / WIDTH
    val minU = column.toFloat() / TILE_COLUMNS + inset
    val maxU = (column + 1).toFloat() / TILE_COLUMNS - inset
    // glTexImage2D maps the first supplied row to the lower texture row.
    // The generator's row 0 therefore belongs at the low-V end of the atlas.
    val minV = row.toFloat() / TILE_ROWS + inset
    val maxV = (row + 1).toFloat() / TILE_ROWS - inset
    return UvRect(minU, minV, maxU, maxV)
  }

  private fun patternValue(tile: Int, x: Int, y: Int): Int {
    return when (tile % 4) {
      0 -> if ((x / 4 + y / 4) % 2 == 0) 0 else 2 // fine grid
      1 -> if ((x + y) % 12 < 3) 0 else 2 // diagonal hatch
      2 -> if ((x % 16 - 8) * (x % 16 - 8) + (y % 16 - 8) * (y % 16 - 8) < 12) 1 else 3 // dots
      else -> when ((x / 8) % 4) { 0 -> 0; 1 -> 1; 2 -> 2; else -> 3 } // bands
    }
  }

  private fun channel(value: Int, shade: Float): Byte =
    ( ((value and 0xFF) * shade).toInt().coerceIn(0, 255) ).toByte()
}
