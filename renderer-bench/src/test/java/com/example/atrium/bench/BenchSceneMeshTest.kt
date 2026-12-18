package com.example.atrium.bench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchSceneMeshTest {
  @Test
  fun meshUsesNineFloatPositionColorUvLayout() {
    val mesh = BenchScene().buildMesh(selectedId = -1)
    assertEquals(mesh.objects.size * 24 * 9, mesh.vertices.size)
    assertEquals(mesh.objects.size * 36, mesh.indices.size)
    assertEquals(mesh.vertices.size / 9, mesh.vertexCount)
  }

  @Test
  fun everyVertexHasFiniteUvCoordinatesInsideAtlas() {
    val mesh = BenchScene().buildMesh(selectedId = -1)
    for (vertex in 0 until mesh.vertexCount) {
      val u = mesh.vertices[vertex * 9 + 7]
      val v = mesh.vertices[vertex * 9 + 8]
      assertTrue(u.isFinite() && u > 0f && u < 1f)
      assertTrue(v.isFinite() && v > 0f && v < 1f)
    }
  }

  @Test
  fun allIndicesReferenceExistingVertices() {
    val mesh = BenchScene().buildMesh(selectedId = -1)
    for (index in mesh.indices) {
      assertTrue((index.toInt() and 0xFFFF) < mesh.vertexCount)
    }
  }

  @Test
  fun baselineSceneRetainsTwelveBuiltInCards() {
    val mesh = BenchScene().buildMesh(selectedId = -1)
    assertEquals(12, mesh.cardCount)
  }
}
