package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlyphGestureRecognizerTest {
  @Test fun recognisesWFromUnevenHandDrawnPoints() {
    val stroke = listOf(
      GlyphPoint(8f,12f), GlyphPoint(22f,74f), GlyphPoint(35f,92f),
      GlyphPoint(50f,38f), GlyphPoint(66f,93f), GlyphPoint(78f,72f), GlyphPoint(94f,11f),
    )
    assertEquals('W', GlyphGestureRecognizer.recognize(stroke)?.letter)
  }

  @Test fun recognisesWWhenDrawnInReverse() {
    val stroke = listOf(
      GlyphPoint(94f,8f), GlyphPoint(74f,94f), GlyphPoint(50f,30f),
      GlyphPoint(26f,94f), GlyphPoint(6f,8f),
    )
    assertEquals('W', GlyphGestureRecognizer.recognize(stroke)?.letter)
  }

  @Test fun normalizesScaleAndTranslation() {
    val stroke = listOf(
      GlyphPoint(108f,208f), GlyphPoint(148f,380f), GlyphPoint(200f,260f),
      GlyphPoint(252f,380f), GlyphPoint(292f,208f),
    )
    assertEquals('W', GlyphGestureRecognizer.recognize(stroke)?.letter)
  }

  @Test fun recognisesOtherDistinctCapitalGlyphs() {
    val a = listOf(GlyphPoint(8f,94f), GlyphPoint(50f,6f), GlyphPoint(92f,94f), GlyphPoint(22f,64f), GlyphPoint(78f,64f))
    val c = listOf(GlyphPoint(88f,16f), GlyphPoint(68f,6f), GlyphPoint(34f,8f), GlyphPoint(12f,30f), GlyphPoint(8f,68f), GlyphPoint(30f,92f), GlyphPoint(66f,94f), GlyphPoint(90f,82f))
    val v = listOf(GlyphPoint(8f,6f), GlyphPoint(50f,94f), GlyphPoint(92f,6f))
    assertEquals('A', GlyphGestureRecognizer.recognize(a)?.letter)
    assertEquals('C', GlyphGestureRecognizer.recognize(c)?.letter)
    assertEquals('V', GlyphGestureRecognizer.recognize(v)?.letter)
  }

  @Test fun rejectsTapAndShortStroke() {
    assertNull(GlyphGestureRecognizer.recognize(listOf(GlyphPoint(1f,1f))))
    assertNull(GlyphGestureRecognizer.recognize(listOf(
      GlyphPoint(1f,1f), GlyphPoint(1.2f,1.1f), GlyphPoint(1.3f,1.2f),
    )))
  }
}
