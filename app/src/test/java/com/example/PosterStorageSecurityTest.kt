package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterStorageSecurityTest {
  @Test
  fun acceptsOnlyKnownPosterIdsAndGeneratedJpegNames() {
    assertTrue(isSafePosterPhotoFileName("bridge_poster_0", "bridge_poster_0_1797870000000.jpg"))
    assertTrue(isSafePosterPhotoFileName("sanctuary_poster_0", "sanctuary_poster_0_1797870000000.jpg"))
    assertTrue(isSafePosterPhotoFileName("studio_poster_0", "studio_poster_0_1797870000000.jpg"))
  }

  @Test
  fun rejectsTraversalAbsoluteAndMismatchedPosterFiles() {
    assertFalse(isSafePosterPhotoFileName("bridge_poster_0", "../bridge_poster_0_1797870000000.jpg"))
    assertFalse(isSafePosterPhotoFileName("bridge_poster_0", "/data/data/app/secret.jpg"))
    assertFalse(isSafePosterPhotoFileName("bridge_poster_0", "studio_poster_0_1797870000000.jpg"))
    assertFalse(isSafePosterPhotoFileName("../bridge_poster_0", "bridge_poster_0_1797870000000.jpg"))
    assertFalse(isSafePosterPhotoFileName("bridge_poster_0", "bridge_poster_0_latest.jpg"))
    assertFalse(isSafePosterPhotoFileName("bridge_poster_0", null))
  }
}
