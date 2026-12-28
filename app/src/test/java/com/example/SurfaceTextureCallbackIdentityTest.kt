package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceTextureCallbackIdentityTest {
  private data class SurfaceToken(val generation: Int)

  @Test
  fun acceptsOnlyTheExactCurrentSurfaceInstance() {
    val current = SurfaceToken(generation = 2)
    val staleButEqual = SurfaceToken(generation = 2)

    assertTrue(isCurrentSurfaceCallback(current, current))
    assertFalse(isCurrentSurfaceCallback(current, staleButEqual))
  }

  @Test
  fun rejectsCallbackWhenNoSurfaceIsCurrent() {
    val callback = SurfaceToken(generation = 1)

    assertFalse(isCurrentSurfaceCallback<SurfaceToken>(null, callback))
  }
}
