package com.example

import kotlin.math.hypot

internal data class GlyphPoint(val x: Float, val y: Float)
internal data class GlyphRecognition(val letter: Char, val score: Float, val runnerUpScore: Float)

internal object GlyphGestureRecognizer {
  private const val SAMPLE_COUNT = 48
  private const val SIZE = 100f
  private const val ACCEPTANCE = 0.76f
  private const val MIN_MARGIN = 0.012f

  private fun path(vararg xy: Int) = xy.asList().chunked(2).map { GlyphPoint(it[0].toFloat(), it[1].toFloat()) }

  private val templates = linkedMapOf(
    'A' to path(8,94,50,6,92,94,22,64,78,64),
    'B' to path(14,94,14,6,58,6,82,20,78,38,56,50,14,50,62,50,86,66,82,84,60,94,14,94),
    'C' to path(88,16,68,6,34,8,12,30,8,68,30,92,66,94,90,82),
    'D' to path(14,94,14,6,48,6,78,22,90,50,78,78,48,94,14,94),
    'E' to path(86,8,14,8,14,94,88,94,14,94,14,50,72,50),
    'F' to path(84,8,14,8,14,94,14,50,72,50),
    'G' to path(88,18,68,7,34,8,12,30,8,68,30,92,66,94,90,80,90,54,58,54),
    'H' to path(12,6,12,94,12,50,88,50,88,6,88,94),
    'I' to path(18,8,82,8,50,8,50,94,18,94,82,94),
    'J' to path(20,8,84,8,84,68,72,90,48,96,24,88,14,72),
    'K' to path(14,6,14,94,14,54,86,8,14,54,90,94),
    'L' to path(16,6,16,94,86,94),
    'M' to path(8,94,8,6,50,58,92,6,92,94),
    'N' to path(12,94,12,6,88,94,88,6),
    'O' to path(50,4,78,12,94,38,94,66,78,90,50,98,22,90,6,66,6,38,22,12,50,4),
    'P' to path(14,94,14,6,60,6,86,22,86,40,64,54,14,54),
    'Q' to path(50,4,78,12,94,38,94,66,78,90,50,98,22,90,6,66,6,38,22,12,50,4,68,72,94,98),
    'R' to path(14,94,14,6,60,6,86,22,86,40,64,54,14,54,52,54,90,94),
    'S' to path(86,14,64,6,30,10,12,28,18,44,48,50,78,60,90,76,78,92,48,98,18,88),
    'T' to path(8,8,92,8,50,8,50,94),
    'U' to path(12,6,12,66,24,90,50,96,76,90,88,66,88,6),
    'V' to path(8,6,50,94,92,6),
    'W' to path(6,8,26,94,50,30,74,94,94,8),
    'X' to path(12,8,88,94,50,51,88,8,12,94),
    'Y' to path(8,8,50,50,92,8,50,50,50,94),
    'Z' to path(12,8,88,8,12,94,88,94),
  ).mapValues { (_, points) -> normalize(resample(points, SAMPLE_COUNT)) }

  fun recognize(input: List<GlyphPoint>): GlyphRecognition? {
    if (input.size < 3 || length(input) < 24f) return null
    val candidate = normalize(resample(input, SAMPLE_COUNT))
    var bestLetter: Char? = null
    var bestScore = 0f
    var runnerUp = 0f
    for ((letter, template) in templates) {
      val score = (1f - minOf(distance(candidate, template), distance(candidate, template.asReversed())) / SIZE)
        .coerceIn(0f, 1f)
      if (score > bestScore) {
        runnerUp = bestScore
        bestScore = score
        bestLetter = letter
      } else if (score > runnerUp) {
        runnerUp = score
      }
    }
    val letter = bestLetter ?: return null
    if (bestScore < ACCEPTANCE || (bestScore < 0.96f && bestScore - runnerUp < MIN_MARGIN)) return null
    return GlyphRecognition(letter, bestScore, runnerUp)
  }

  private fun length(points: List<GlyphPoint>) =
    points.zipWithNext().sumOf { (a,b) -> gap(a,b).toDouble() }.toFloat()

  private fun resample(points: List<GlyphPoint>, count: Int): List<GlyphPoint> {
    if (points.size < 2) return points
    val total = length(points)
    if (total <= 0f) return List(count) { points.first() }
    val interval = total / (count - 1)
    val out = ArrayList<GlyphPoint>(count).apply { add(points.first()) }
    var walked = 0f
    var start = points.first()
    var i = 1
    while (i < points.size && out.size < count) {
      val end = points[i]
      val segment = gap(start, end)
      if (segment <= 0f) { start = end; i++; continue }
      if (walked + segment >= interval) {
        val t = ((interval - walked) / segment).coerceIn(0f, 1f)
        val sample = GlyphPoint(start.x + (end.x-start.x)*t, start.y + (end.y-start.y)*t)
        out += sample
        start = sample
        walked = 0f
      } else { walked += segment; start = end; i++ }
    }
    while (out.size < count) out += points.last()
    return out
  }

  private fun normalize(points: List<GlyphPoint>): List<GlyphPoint> {
    if (points.isEmpty()) return emptyList()
    val minX = points.minOf { it.x }; val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }; val maxY = points.maxOf { it.y }
    val width = (maxX-minX).coerceAtLeast(0.001f)
    val height = (maxY-minY).coerceAtLeast(0.001f)
    val cx = (minX+maxX)/2f; val cy = (minY+maxY)/2f
    val scaled = points.map { GlyphPoint((it.x-cx)/width*SIZE, (it.y-cy)/height*SIZE) }
    val mx = scaled.sumOf { it.x.toDouble() }.toFloat()/scaled.size
    val my = scaled.sumOf { it.y.toDouble() }.toFloat()/scaled.size
    return scaled.map { GlyphPoint(it.x-mx, it.y-my) }
  }

  private fun distance(a: List<GlyphPoint>, b: List<GlyphPoint>): Float {
    if (a.size != b.size || a.isEmpty()) return Float.MAX_VALUE
    return a.indices.sumOf { gap(a[it], b[it]).toDouble() }.toFloat()/a.size
  }

  private fun gap(a: GlyphPoint, b: GlyphPoint) = hypot(a.x-b.x, a.y-b.y)
}
