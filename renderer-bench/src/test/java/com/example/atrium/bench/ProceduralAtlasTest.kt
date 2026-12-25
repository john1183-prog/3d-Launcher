package com.example.atrium.bench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProceduralAtlasTest {
  @Test
  fun generatesExpectedRgbaByteCount() {
    val pixels = ProceduralAtlas.generateRgba()
    assertEquals(ProceduralAtlas.BYTE_COUNT, pixels.size)
    assertEquals(256 * 256 * 4, pixels.size)
  }

  @Test
  fun generationIsDeterministic() {
    val first = ProceduralAtlas.generateRgba()
    val second = ProceduralAtlas.generateRgba()
    assertTrue(first.contentEquals(second))
  }

  @Test
  fun atlasContainsOpaquePixelsAndPatternVariation() {
    val pixels = ProceduralAtlas.generateRgba()
    val firstPixel = pixels.copyOfRange(0, 4)
    val otherPixel = pixels.copyOfRange((0 * ProceduralAtlas.WIDTH + 4) * 4, (0 * ProceduralAtlas.WIDTH + 4) * 4 + 4)
    assertEquals(0xFF.toByte(), pixels[3])
    assertNotEquals(firstPixel.toList(), otherPixel.toList())
  }

  @Test
  fun objectIdsMapToValidInsetUvRectangles() {
    for (id in -32..64) {
      val uv = ProceduralAtlas.uvRectForObject(id)
      assertTrue(uv.minU > 0f && uv.minV > 0f)
      assertTrue(uv.maxU < 1f && uv.maxV < 1f)
      assertTrue(uv.minU < uv.maxU)
      assertTrue(uv.minV < uv.maxV)
      assertTrue(uv.maxU - uv.minU < 0.25f)
      assertTrue(uv.maxV - uv.minV < 0.25f)
    }
  }

  @Test
  fun generatedFirstRowMapsToLowVOpenGlTextureRow() {
    val firstGeneratedRow = ProceduralAtlas.uvRectForObject(0)
    val lastGeneratedRow = ProceduralAtlas.uvRectForObject(12)
    assertTrue(firstGeneratedRow.minV > 0f)
    assertTrue(firstGeneratedRow.maxV < 0.25f)
    assertTrue(lastGeneratedRow.minV > 0.75f)
    assertTrue(lastGeneratedRow.maxV < 1f)
  }

  @Test
  fun idsRepeatAcrossSixteenAtlasTiles() {
    assertEquals(ProceduralAtlas.uvRectForObject(3), ProceduralAtlas.uvRectForObject(19))
    assertEquals(ProceduralAtlas.uvRectForObject(0), ProceduralAtlas.uvRectForObject(-16))
  }
}
