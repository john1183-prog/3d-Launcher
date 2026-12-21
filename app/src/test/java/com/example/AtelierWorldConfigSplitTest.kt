package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AtelierWorldConfigSplitTest {

  @Test
  fun metadataParsingDefersSceneGeometry() {
    val metadata = AtelierWorldConfig.parseMetadata()

    assertTrue(metadata.architectureBoxes.isEmpty())
    assertTrue(metadata.stations.isEmpty())
    assertTrue(metadata.socketRails.isEmpty())
    assertTrue(metadata.wallColliders.isEmpty())
    assertTrue(metadata.stationBuffers.isEmpty())
    assertFalse(metadata.zones.isEmpty())
    assertFalse(metadata.floorZones.isEmpty())
    assertFalse(metadata.portalSteps.isEmpty())
  }

  @Test
  fun completingScenePreservesMetadataAndBuildsGeometry() {
    val metadata = AtelierWorldConfig.parseMetadata()
    val completed = AtelierWorldConfig.completeScene(metadata)
    val synchronous = AtelierWorldConfig.parse()

    assertEquals(metadata.spawnX, completed.spawnX, 0f)
    assertEquals(metadata.spawnY, completed.spawnY, 0f)
    assertEquals(metadata.spawnZ, completed.spawnZ, 0f)
    assertEquals(metadata.spawnYawDeg, completed.spawnYawDeg, 0f)
    assertEquals(metadata.spawnPitchDeg, completed.spawnPitchDeg, 0f)
    assertEquals(metadata.zones, completed.zones)
    assertEquals(metadata.floorZones, completed.floorZones)
    assertEquals(metadata.portalSteps, completed.portalSteps)

    assertFalse(completed.architectureBoxes.isEmpty())
    assertFalse(completed.stations.isEmpty())
    assertFalse(completed.socketRails.isEmpty())
    assertFalse(completed.wallColliders.isEmpty())
    assertFalse(completed.stationBuffers.isEmpty())

    assertEquals(synchronous, completed)
  }

  @Test
  fun cpuMeshPreparationProducesDirectBuffersWithoutGlesContext() {
    val world = AtelierWorldConfig.completeScene(AtelierWorldConfig.parseMetadata())
    val first = ProceduralMeshBuilder.buildStaticWorldCpuBatches(world)
    val second = ProceduralMeshBuilder.buildStaticWorldCpuBatches(world)

    assertFalse(first.isEmpty())
    assertEquals(first.size, second.size)
    first.forEachIndexed { index, batch ->
      assertTrue(batch.vertexBuffer.isDirect)
      assertTrue(batch.indexBuffer.isDirect)
      assertTrue(batch.indexCount > 0)
      assertEquals(batch.vertexBuffer.limit() * Float.SIZE_BYTES, second[index].vertexBuffer.limit() * Float.SIZE_BYTES)
      assertEquals(batch.indexCount, second[index].indexCount)
      assertEquals(batch.textureKind, second[index].textureKind)
      assertEquals(batch.color, second[index].color)
    }
  }
}
