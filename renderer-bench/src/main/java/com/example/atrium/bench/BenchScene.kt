package com.example.atrium.bench

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class BenchObject(
  val id: Int,
  val label: String,
  val minX: Float,
  val minY: Float,
  val minZ: Float,
  val maxX: Float,
  val maxY: Float,
  val maxZ: Float,
  val color: Int,
  val selectable: Boolean = false,
  val isCard: Boolean = false,
)

data class BenchMeshData(
  val vertices: FloatArray,
  val indices: ShortArray,
  val objects: List<BenchObject>,
  val cardCount: Int,
) {
  val vertexCount: Int get() = vertices.size / 9
}

class BenchScene {
  private val items = initialObjects().toMutableList()
  private var nextId = (items.maxOfOrNull { it.id } ?: 0) + 1
  private var cards = items.count { it.isCard }
  @Volatile var version: Int = 0
    private set

  @Synchronized
  fun snapshot(): List<BenchObject> = items.toList()

  @Synchronized
  fun cardCount(): Int = cards

  @Synchronized
  fun objectCount(): Int = items.size

  @Synchronized
  fun addCard(): Int {
    if (cards >= 20) return cards
    val index = cards
    val column = index % 4
    val row = index / 4
    val x = -3.42f + column * 2.28f
    val y = 3.35f - row * 0.92f
    items.add(
      BenchObject(
        id = nextId++,
        label = "Wall card ${index + 1}",
        minX = x - 0.53f,
        minY = y - 0.34f,
        minZ = -4.72f,
        maxX = x + 0.53f,
        maxY = y + 0.34f,
        maxZ = -4.60f,
        color = if (index % 2 == 0) 0xFFB87543.toInt() else 0xFF397E83.toInt(),
        selectable = true,
        isCard = true,
      ),
    )
    cards++
    version++
    return cards
  }

  @Synchronized
  fun buildMesh(selectedId: Int): BenchMeshData {
    val copy = items.toList()
    val vertices = FloatArray(copy.size * 24 * 9)
    val indices = ShortArray(copy.size * 36)
    var vertexCursor = 0
    var indexCursor = 0

    for (item in copy) {
      var color = item.color
      if (item.id == selectedId) {
        val r = min(255, (((color shr 16) and 0xFF) * 0.55f + 115f).toInt())
        val g = min(255, (((color shr 8) and 0xFF) * 0.55f + 115f).toInt())
        val b = min(255, ((color and 0xFF) * 0.55f + 115f).toInt())
        color = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
      }
      val r = ((color shr 16) and 0xFF) / 255f
      val g = ((color shr 8) and 0xFF) / 255f
      val b = (color and 0xFF) / 255f
      val a = ((color ushr 24) and 0xFF) / 255f
      val x0 = item.minX; val x1 = item.maxX
      val y0 = item.minY; val y1 = item.maxY
      val z0 = item.minZ; val z1 = item.maxZ

      // Position + color + UV0. Workload A ignores UV0; Workload B samples the shared atlas.
      val uv = ProceduralAtlas.uvRectForObject(item.id)
      fun vertex(x: Float, y: Float, z: Float, u: Float, v: Float) {
        vertices[vertexCursor++] = x
        vertices[vertexCursor++] = y
        vertices[vertexCursor++] = z
        vertices[vertexCursor++] = r
        vertices[vertexCursor++] = g
        vertices[vertexCursor++] = b
        vertices[vertexCursor++] = a
        vertices[vertexCursor++] = u
        vertices[vertexCursor++] = v
      }

      fun face(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        dx: Float, dy: Float, dz: Float,
      ) {
        val base = (vertexCursor / 9).toShort()
        vertex(ax, ay, az, uv.minU, uv.minV)
        vertex(bx, by, bz, uv.maxU, uv.minV)
        vertex(cx, cy, cz, uv.maxU, uv.maxV)
        vertex(dx, dy, dz, uv.minU, uv.maxV)
        indices[indexCursor++] = base
        indices[indexCursor++] = (base + 1).toShort()
        indices[indexCursor++] = (base + 2).toShort()
        indices[indexCursor++] = base
        indices[indexCursor++] = (base + 2).toShort()
        indices[indexCursor++] = (base + 3).toShort()
      }

      face(x1,y0,z0, x1,y1,z0, x1,y1,z1, x1,y0,z1)
      face(x0,y0,z1, x0,y1,z1, x0,y1,z0, x0,y0,z0)
      face(x0,y1,z0, x0,y1,z1, x1,y1,z1, x1,y1,z0)
      face(x0,y0,z1, x0,y0,z0, x1,y0,z0, x1,y0,z1)
      face(x0,y0,z1, x1,y0,z1, x1,y1,z1, x0,y1,z1)
      face(x1,y0,z0, x0,y0,z0, x0,y1,z0, x1,y1,z0)
    }
    return BenchMeshData(vertices, indices, copy, cards)
  }

  companion object {
    private fun initialObjects(): List<BenchObject> {
      val out = mutableListOf<BenchObject>()
      var id = 1
      fun add(
        label: String, cx: Float, cy: Float, cz: Float,
        hx: Float, hy: Float, hz: Float, color: Int,
        selectable: Boolean = false, card: Boolean = false,
      ) {
        out.add(BenchObject(id++, label, cx-hx, cy-hy, cz-hz, cx+hx, cy+hy, cz+hz, color, selectable, card))
      }
      add("Floor", 0f, -0.12f, -0.4f, 5f, 0.12f, 4.6f, 0xFF30383D.toInt())
      add("Back wall", 0f, 2.0f, -5.0f, 5f, 2.0f, 0.10f, 0xFF41494D.toInt())
      add("Left wall", -5.0f, 2.0f, -0.4f, 0.10f, 2.0f, 4.6f, 0xFF333B40.toInt())
      add("Right wall", 5.0f, 2.0f, -0.4f, 0.10f, 2.0f, 4.6f, 0xFF333B40.toInt())
      add("Desk top", 0f, 0.88f, -1.35f, 1.65f, 0.10f, 0.72f, 0xFF77553D.toInt())
      add("Desk leg", -1.42f, 0.42f, -1.35f, 0.08f, 0.40f, 0.08f, 0xFF49372B.toInt())
      add("Desk leg", 1.42f, 0.42f, -1.35f, 0.08f, 0.40f, 0.08f, 0xFF49372B.toInt())
      add("Desk leg", -1.42f, 0.42f, -0.83f, 0.08f, 0.40f, 0.08f, 0xFF49372B.toInt())
      add("Desk leg", 1.42f, 0.42f, -0.83f, 0.08f, 0.40f, 0.08f, 0xFF49372B.toInt())
      add("Portal lintel", 3.55f, 2.75f, -4.76f, 1.12f, 0.12f, 0.10f, 0xFFB47B45.toInt())
      add("Portal jamb", 2.55f, 1.55f, -4.76f, 0.12f, 1.10f, 0.10f, 0xFFB47B45.toInt())
      add("Portal jamb", 4.55f, 1.55f, -4.76f, 0.12f, 1.10f, 0.10f, 0xFFB47B45.toInt())

      for (row in 0 until 3) {
        for (col in 0 until 10) {
          val x = -3.9f + col * 0.86f
          val y = 0.68f + row * 0.56f
          val color = when ((row + col) % 4) {
            0 -> 0xFF397E83.toInt()
            1 -> 0xFFB87543.toInt()
            2 -> 0xFF667D8A.toInt()
            else -> 0xFF6B8069.toInt()
          }
          add("App station ${row * 10 + col + 1}", x, y, -3.88f, 0.25f, 0.19f, 0.07f, color, selectable = true)
        }
      }

      for (row in 0 until 3) {
        for (col in 0 until 4) {
          val index = row * 4 + col
          val x = -3.42f + col * 2.28f
          val y = 3.35f - row * 0.92f
          val color = if (index % 2 == 0) 0xFFB87543.toInt() else 0xFF397E83.toInt()
          add("Wall card ${index + 1}", x, y, -4.72f, 0.53f, 0.34f, 0.06f, color, selectable = true, card = true)
        }
      }
      return out
    }
  }
}

class BenchCamera {
  private var yaw = 0f
  private var pitch = -0.04f

  @Synchronized
  fun look(dx: Float, dy: Float) {
    yaw += dx * 0.0055f
    pitch = (pitch + dy * 0.0035f).coerceIn(-0.55f, 0.30f)
  }

  @Synchronized
  fun reset() {
    yaw = 0f
    pitch = -0.04f
  }

  @Synchronized
  fun lookAtParams(): FloatArray {
    val cp = cos(pitch)
    val dx = sin(yaw) * cp
    val dy = sin(pitch)
    val dz = -cos(yaw) * cp
    val eyeX = 0f; val eyeY = 1.78f; val eyeZ = 7.65f
    return floatArrayOf(
      eyeX, eyeY, eyeZ,
      eyeX + dx, eyeY + dy, eyeZ + dz,
      0f, 1f, 0f,
    )
  }

  @Synchronized
  fun viewProjection(width: Int, height: Int): FloatArray {
    val aspect = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1).toFloat()
    val projection = FloatArray(16)
    val view = FloatArray(16)
    val result = FloatArray(16)
    Matrix.perspectiveM(projection, 0, 58f, aspect, 0.10f, 60f)
    val cp = cos(pitch)
    val dx = sin(yaw) * cp
    val dy = sin(pitch)
    val dz = -cos(yaw) * cp
    val eyeX = 0f; val eyeY = 1.78f; val eyeZ = 7.65f
    Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, eyeX + dx, eyeY + dy, eyeZ + dz, 0f, 1f, 0f)
    Matrix.multiplyMM(result, 0, projection, 0, view, 0)
    return result
  }

  fun pick(scene: List<BenchObject>, x: Float, y: Float, width: Int, height: Int): BenchObject? {
    val vp = viewProjection(width, height)
    val inverse = FloatArray(16)
    if (!Matrix.invertM(inverse, 0, vp, 0)) return null
    val ndcX = (2f * x / width.coerceAtLeast(1)) - 1f
    val ndcY = 1f - (2f * y / height.coerceAtLeast(1))
    val near = FloatArray(4)
    val far = FloatArray(4)
    Matrix.multiplyMV(near, 0, inverse, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
    Matrix.multiplyMV(far, 0, inverse, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)
    if (abs(near[3]) < 1e-6f || abs(far[3]) < 1e-6f) return null
    val ox = near[0] / near[3]
    val oy = near[1] / near[3]
    val oz = near[2] / near[3]
    val fx = far[0] / far[3]
    val fy = far[1] / far[3]
    val fz = far[2] / far[3]
    var dx = fx - ox; var dy = fy - oy; var dz = fz - oz
    val length = sqrt(dx*dx + dy*dy + dz*dz).coerceAtLeast(1e-6f)
    dx /= length; dy /= length; dz /= length

    var best: BenchObject? = null
    var bestDistance = Float.POSITIVE_INFINITY
    for (item in scene) {
      if (!item.selectable) continue
      val distance = rayBox(ox, oy, oz, dx, dy, dz, item) ?: continue
      if (distance < bestDistance) {
        bestDistance = distance
        best = item
      }
    }
    return best
  }

  private fun rayBox(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    b: BenchObject,
  ): Float? {
    var tMin = 0f
    var tMax = Float.POSITIVE_INFINITY
    val origins = floatArrayOf(ox, oy, oz)
    val directions = floatArrayOf(dx, dy, dz)
    val mins = floatArrayOf(b.minX, b.minY, b.minZ)
    val maxs = floatArrayOf(b.maxX, b.maxY, b.maxZ)
    for (axis in 0..2) {
      val d = directions[axis]
      val o = origins[axis]
      if (abs(d) < 1e-6f) {
        if (o < mins[axis] || o > maxs[axis]) return null
      } else {
        var a = (mins[axis] - o) / d
        var c = (maxs[axis] - o) / d
        if (a > c) { val tmp = a; a = c; c = tmp }
        tMin = max(tMin, a)
        tMax = min(tMax, c)
        if (tMin > tMax) return null
      }
    }
    return if (tMax >= 0f) tMin else null
  }
}
