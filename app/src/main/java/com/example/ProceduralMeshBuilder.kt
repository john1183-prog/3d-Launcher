package com.example

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class PreparedMeshBatch(
  val vertexBuffer: FloatBuffer,
  val indexBuffer: ShortBuffer,
  val indexCount: Int,
  val color: Int,
  val textureKind: TextureKind,
  val baseEmissive: Float,
  val propId: String?,
  val isConduit: Boolean,
  val isSkyGlass: Boolean,
  val isAiCrystal: Boolean,
  val isSocialAccent: Boolean,
  val isDynamicSocket: Boolean,
  val isAcousticAccent: Boolean,
  val isShadowQuad: Boolean,
  val zoneId: String?,
)

data class MeshBatch(
  val vaoId: Int,
  val vboId: Int,
  val iboId: Int,
  val indexCount: Int,
  val color: Int,
  val textureKind: TextureKind,
  val baseEmissive: Float,
  val propId: String?,
  val isConduit: Boolean = false,
  val isSkyGlass: Boolean = false,
  val isAiCrystal: Boolean = false,
  val isSocialAccent: Boolean = false,
  val isDynamicSocket: Boolean = false,
  val isAcousticAccent: Boolean = false,
  val isShadowQuad: Boolean = false,
  val zoneId: String? = null,
)

object ProceduralMeshBuilder {

  private const val FLOATS_PER_VERTEX = 8 // pos(3) + normal(3) + uv(2)

  /** Primitive storage avoids boxing geometry components and indices. */
  private class FloatBuilder(initialCapacity: Int) {
    var size: Int = 0
      private set
    var values: FloatArray = FloatArray(initialCapacity)
      private set

    fun addVertex(
      px: Float, py: Float, pz: Float,
      nx: Float, ny: Float, nz: Float,
      u: Float, v: Float,
    ) {
      ensureCapacity(size + FLOATS_PER_VERTEX)
      values[size++] = px
      values[size++] = py
      values[size++] = pz
      values[size++] = nx
      values[size++] = ny
      values[size++] = nz
      values[size++] = u
      values[size++] = v
    }

    private fun ensureCapacity(required: Int) {
      if (required <= values.size) return
      var next = values.size.coerceAtLeast(1)
      while (next < required) {
        next = if (next > Int.MAX_VALUE / 2) required else next * 2
      }
      values = values.copyOf(next)
    }
  }

  private class ShortBuilder(initialCapacity: Int) {
    var size: Int = 0
      private set
    var values: ShortArray = ShortArray(initialCapacity)
      private set

    fun add(value: Short) {
      ensureCapacity(size + 1)
      values[size++] = value
    }

    fun addTriangle(a: Short, b: Short, c: Short) {
      ensureCapacity(size + 3)
      values[size++] = a
      values[size++] = b
      values[size++] = c
    }

    /** Preserves the existing two-triangle quad winding: (a,b,c), (a,c,d). */
    fun addQuad(a: Short, b: Short, c: Short, d: Short) {
      ensureCapacity(size + 6)
      values[size++] = a
      values[size++] = b
      values[size++] = c
      values[size++] = a
      values[size++] = c
      values[size++] = d
    }

    private fun ensureCapacity(required: Int) {
      if (required <= values.size) return
      var next = values.size.coerceAtLeast(1)
      while (next < required) {
        next = if (next > Int.MAX_VALUE / 2) required else next * 2
      }
      values = values.copyOf(next)
    }
  }

  private class GeometryAccumulator {
    val vertices = FloatBuilder(512)
    val indices = ShortBuilder(256)

    private fun ensureUnsignedShortVertexCapacity(additionalVertices: Int) {
      val currentVertices = vertices.size / FLOATS_PER_VERTEX
      require(additionalVertices >= 0 && currentVertices + additionalVertices <= 65_536) {
        "Mesh batch exceeds the 16-bit index limit: $currentVertices + $additionalVertices vertices"
      }
    }

    fun addBox(box: BoxSpec, isTiledSurface: Boolean) {
      val x0 = box.minX
      val y0 = box.minY
      val z0 = box.minZ
      val x1 = box.maxX
      val y1 = box.maxY
      val z1 = box.maxZ

      val dx = (x1 - x0).coerceAtLeast(0.01f)
      val dy = (y1 - y0).coerceAtLeast(0.01f)
      val dz = (z1 - z0).coerceAtLeast(0.01f)

      fun pushFace(
        ax: Float, ay: Float, az: Float, au: Float, av: Float,
        bx: Float, by: Float, bz: Float, bu: Float, bv: Float,
        cx: Float, cy: Float, cz: Float, cu: Float, cv: Float,
        dxp: Float, dyp: Float, dzp: Float, du: Float, dv: Float,
        nx: Float, ny: Float, nz: Float,
      ) {
        ensureUnsignedShortVertexCapacity(4)
        val base = (vertices.size / FLOATS_PER_VERTEX).toShort()
        fun addV(px: Float, py: Float, pz: Float, u: Float, v: Float) {
          vertices.addVertex(px, py, pz, nx, ny, nz, u, v)
        }
        addV(ax, ay, az, au, av)
        addV(bx, by, bz, bu, bv)
        addV(cx, cy, cz, cu, cv)
        addV(dxp, dyp, dzp, du, dv)

        indices.addQuad(
          base,
          (base + 1).toShort(),
          (base + 2).toShort(),
          (base + 3).toShort(),
        )
      }

      val tileScale = 0.65f
      val uXY = if (isTiledSurface) dx * tileScale else 1f
      val vXY = if (isTiledSurface) dy * tileScale else 1f
      val uZY = if (isTiledSurface) dz * tileScale else 1f
      val vZY = if (isTiledSurface) dy * tileScale else 1f
      val uXZ = if (isTiledSurface) dx * tileScale else 1f
      val vXZ = if (isTiledSurface) dz * tileScale else 1f

      // Front (+Z)
      pushFace(
        x0, y0, z1, 0f, vXY,
        x1, y0, z1, uXY, vXY,
        x1, y1, z1, uXY, 0f,
        x0, y1, z1, 0f, 0f,
        0f, 0f, 1f,
      )
      // Back (-Z)
      pushFace(
        x1, y0, z0, 0f, vXY,
        x0, y0, z0, uXY, vXY,
        x0, y1, z0, uXY, 0f,
        x1, y1, z0, 0f, 0f,
        0f, 0f, -1f,
      )
      // Right (+X)
      pushFace(
        x1, y0, z1, 0f, vZY,
        x1, y0, z0, uZY, vZY,
        x1, y1, z0, uZY, 0f,
        x1, y1, z1, 0f, 0f,
        1f, 0f, 0f,
      )
      // Left (-X)
      pushFace(
        x0, y0, z0, 0f, vZY,
        x0, y0, z1, uZY, vZY,
        x0, y1, z1, uZY, 0f,
        x0, y1, z0, 0f, 0f,
        -1f, 0f, 0f,
      )
      // Top (+Y)
      pushFace(
        x0, y1, z1, 0f, vXZ,
        x1, y1, z1, uXZ, vXZ,
        x1, y1, z0, uXZ, 0f,
        x0, y1, z0, 0f, 0f,
        0f, 1f, 0f,
      )
      // Bottom (-Y)
      pushFace(
        x0, y0, z0, 0f, vXZ,
        x1, y0, z0, uXZ, vXZ,
        x1, y0, z1, uXZ, 0f,
        x0, y0, z1, 0f, 0f,
        0f, -1f, 0f,
      )
    }

    /**
     * Emits a soft dark floor-contact ambient occlusion quad beneath grounded furniture.
     */
    fun addContactShadowQuad(minX: Float, floorY: Float, minZ: Float, maxX: Float, maxZ: Float) {
      ensureUnsignedShortVertexCapacity(4)
      val y = floorY + 0.004f
      val base = (vertices.size / FLOATS_PER_VERTEX).toShort()
      fun addV(px: Float, pz: Float, u: Float, v: Float) {
        vertices.addVertex(px, y, pz, 0f, 1f, 0f, u, v)
      }
      addV(minX, maxZ, 0f, 1f)
      addV(maxX, maxZ, 1f, 1f)
      addV(maxX, minZ, 1f, 0f)
      addV(minX, minZ, 0f, 0f)

      indices.addQuad(
        base,
        (base + 1).toShort(),
        (base + 2).toShort(),
        (base + 3).toShort(),
      )
    }

    /**
     * Generates a 3D heightfield terrain mesh for the Topographic Map Table.
     */
    fun addTerrainGrid(box: BoxSpec, steps: Int = 10) {
      require(steps in 1..255) { "Terrain grid steps must be between 1 and 255 for 16-bit indices" }
      val gridSide = steps + 1
      ensureUnsignedShortVertexCapacity(gridSide * gridSide)
      val x0 = box.minX
      val x1 = box.maxX
      val z0 = box.minZ
      val z1 = box.maxZ
      val baseY = box.minY

      fun heightAt(u: Float, v: Float): Float {
        val ridge1 = sin(u * 9.0f) * cos(v * 7.5f) * 0.09f
        val peak = kotlin.math.exp(-((u - 0.55f) * (u - 0.55f) + (v - 0.45f) * (v - 0.45f)) * 18f) * 0.22f
        val ridge2 = sin((u + v) * 14f) * 0.03f
        return baseY + 0.04f + (ridge1 + peak + ridge2).coerceAtLeast(0f)
      }

      val baseVertex = (vertices.size / FLOATS_PER_VERTEX)
      for (iz in 0..steps) {
        val v = iz.toFloat() / steps
        val pz = z0 + (z1 - z0) * v
        for (ix in 0..steps) {
          val u = ix.toFloat() / steps
          val px = x0 + (x1 - x0) * u
          val py = heightAt(u, v)

          val eps = 0.03f
          val hx = (heightAt(u + eps, v) - heightAt(u - eps, v)) / (2f * eps)
          val hz = (heightAt(u, v + eps) - heightAt(u, v - eps)) / (2f * eps)
          val nx = -hx
          val ny = 1.0f
          val nz = -hz
          val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)

          vertices.addVertex(px, py, pz, nx / len, ny / len, nz / len, u, v)
        }
      }

      val row = steps + 1
      for (iz in 0 until steps) {
        for (ix in 0 until steps) {
          val i0 = (baseVertex + iz * row + ix).toShort()
          val i1 = (baseVertex + iz * row + ix + 1).toShort()
          val i2 = (baseVertex + (iz + 1) * row + ix).toShort()
          val i3 = (baseVertex + (iz + 1) * row + ix + 1).toShort()
          indices.addTriangle(i0, i2, i1)
          indices.addTriangle(i1, i2, i3)
        }
      }
    }
  }

  private data class BatchKey(
    val propId: String?,
    val textureKind: TextureKind,
    val color: Int,
    val baseEmissive: Float,
    val isConduit: Boolean,
    val isSkyGlass: Boolean,
    val isAiCrystal: Boolean,
    val isSocialAccent: Boolean,
    val isDynamicSocket: Boolean,
    val isAcousticAccent: Boolean,
    val isShadowQuad: Boolean,
    val zoneId: String?,
  )

  fun buildStaticWorldBatches(world: AtelierWorld): List<MeshBatch> =
    uploadPreparedBatches(buildStaticWorldCpuBatches(world))

  fun buildStaticWorldCpuBatches(world: AtelierWorld): List<PreparedMeshBatch> {
    val buckets = LinkedHashMap<BatchKey, GeometryAccumulator>()
    val shadowAcc = GeometryAccumulator()
    val zonesById = world.zones.associateBy { it.id }

    fun bucketFor(
      propId: String?,
      textureKind: TextureKind,
      color: Int,
      baseEmissive: Float,
      isConduit: Boolean = false,
      isSkyGlass: Boolean = false,
      isAiCrystal: Boolean = false,
      isSocialAccent: Boolean = false,
      isDynamicSocket: Boolean = false,
      isAcousticAccent: Boolean = false,
      isShadowQuad: Boolean = false,
      zoneId: String? = null,
    ): GeometryAccumulator {
      val scopedZone = if (isConduit || isAcousticAccent) zoneId else null
      val key = BatchKey(
        propId = propId,
        textureKind = textureKind,
        color = color,
        baseEmissive = baseEmissive,
        isConduit = isConduit,
        isSkyGlass = isSkyGlass,
        isAiCrystal = isAiCrystal,
        isSocialAccent = isSocialAccent,
        isDynamicSocket = isDynamicSocket,
        isAcousticAccent = isAcousticAccent,
        isShadowQuad = isShadowQuad,
        zoneId = scopedZone,
      )
      return buckets.getOrPut(key) { GeometryAccumulator() }
    }

    // Zone floors & ceilings
    for (zone in world.zones) {
      val floorBox = BoxSpec(
        minX = zone.minX,
        minY = zone.baseFloorY - 0.12f,
        minZ = zone.minZ,
        maxX = zone.maxX,
        maxY = zone.baseFloorY,
        maxZ = zone.maxZ,
        color = zone.floorColor,
        texture = zone.floorTexture,
      )
      bucketFor(null, zone.floorTexture, zone.floorColor, 0f)
        .addBox(floorBox, isTiledSurface = true)

      val ceilingBox = BoxSpec(
        minX = zone.minX,
        minY = zone.ceilingY,
        minZ = zone.minZ,
        maxX = zone.maxX,
        maxY = zone.ceilingY + 0.10f,
        maxZ = zone.maxZ,
        color = zone.ceilingColor,
        texture = TextureKind.SOLID,
      )
      bucketFor(null, TextureKind.SOLID, zone.ceilingColor, 0f)
        .addBox(ceilingBox, isTiledSurface = false)
    }

    // Concrete walls, smart glass, conduits, acoustic accents, ramps, and baffles
    for (box in world.architectureBoxes) {
      val tiled = box.texture == TextureKind.CONCRETE_WALL ||
        box.texture == TextureKind.OAK_TIMBER ||
        box.texture == TextureKind.GRID_STEEL ||
        box.texture == TextureKind.GARAGE_FLOOR ||
        box.texture == TextureKind.BOOK_SPINES
      bucketFor(
        propId = null,
        textureKind = box.texture,
        color = box.color,
        baseEmissive = box.emissive,
        isConduit = box.isConduit,
        isSkyGlass = box.isSkyGlass,
        isAcousticAccent = box.isAcousticAccent,
        isShadowQuad = box.isShadowQuad,
        zoneId = box.zoneId,
      ).addBox(box, isTiledSurface = tiled)
    }

    // Holo-table AO in AI Observatory
    shadowAcc.addContactShadowQuad(-1.22f, -0.8f, 8.18f, 1.22f, 10.62f)

    // Primary interactive stations + automatic floor-contact AO shadow quads
    for (station in world.stations) {
      val zoneFloorY = zonesById[station.zoneId]?.baseFloorY ?: 0f
      var footMinX = Float.POSITIVE_INFINITY
      var footMaxX = Float.NEGATIVE_INFINITY
      var footMinZ = Float.POSITIVE_INFINITY
      var footMaxZ = Float.NEGATIVE_INFINITY
      var hasFloorContact = false

      for (part in station.parts) {
        val acc = bucketFor(
          propId = station.id,
          textureKind = part.texture,
          color = part.color,
          baseEmissive = part.emissive,
          isAiCrystal = station.isAiCrystal,
          isSocialAccent = station.isSocialAccent,
          isAcousticAccent = part.isAcousticAccent,
          zoneId = station.zoneId,
        )
        if (part.isTerrainMesh) {
          acc.addTerrainGrid(part)
        } else {
          acc.addBox(part, isTiledSurface = false)
        }
        if (station.action != PropAction.OPEN_DOOR &&
          station.action != PropAction.CYCLE_WEATHER &&
          abs(part.minY - zoneFloorY) <= 0.10f
        ) {
          hasFloorContact = true
          footMinX = minOf(footMinX, part.minX)
          footMaxX = maxOf(footMaxX, part.maxX)
          footMinZ = minOf(footMinZ, part.minZ)
          footMaxZ = maxOf(footMaxZ, part.maxZ)
        }
      }

      if (hasFloorContact && footMaxX > footMinX && footMaxZ > footMinZ) {
        val padX = ((footMaxX - footMinX) * 0.28f).coerceIn(0.14f, 0.28f)
        val padZ = ((footMaxZ - footMinZ) * 0.28f).coerceIn(0.14f, 0.28f)
        shadowAcc.addContactShadowQuad(
          minX = footMinX - padX,
          floorY = zoneFloorY,
          minZ = footMinZ - padZ,
          maxX = footMaxX + padX,
          maxZ = footMaxZ + padZ,
        )
      }
    }

    val batches = ArrayList<PreparedMeshBatch>(buckets.size + 1)
    try {
      for ((key, acc) in buckets) {
        if (acc.indices.size == 0) continue
        batches.add(prepareBatch(key, acc))
      }
      if (shadowAcc.indices.size > 0) {
        batches.add(
          prepareBatch(
            BatchKey(
              propId = null,
              textureKind = TextureKind.SOLID,
              color = 0xFF000000.toInt(),
              baseEmissive = 0f,
              isConduit = false,
              isSkyGlass = false,
              isAiCrystal = false,
              isSocialAccent = false,
              isDynamicSocket = false,
              isAcousticAccent = false,
              isShadowQuad = true,
              zoneId = null,
            ),
            shadowAcc,
          )
        )
      }
      return batches
    } catch (failure: Throwable) {
      throw failure
    }
  }

  /**
   * Builds dynamic socket geometry and direct upload buffers without touching GLES.
   * The returned batches are safe to create on a worker and must be uploaded on the GL thread.
   */
  fun buildDynamicSocketCpuBatches(sockets: List<StationProp>): List<PreparedMeshBatch> {
    val batches = ArrayList<PreparedMeshBatch>(sockets.sumOf { it.parts.size })
    for (socket in sockets) {
      for (part in socket.parts) {
        val acc = GeometryAccumulator()
        acc.addBox(part, isTiledSurface = false)
        val key = BatchKey(
          propId = socket.id,
          textureKind = part.texture,
          color = part.color,
          baseEmissive = part.emissive,
          isConduit = false,
          isSkyGlass = false,
          isAiCrystal = false,
          isSocialAccent = false,
          isDynamicSocket = true,
          isAcousticAccent = false,
          isShadowQuad = false,
          zoneId = socket.zoneId,
        )
        batches.add(prepareBatch(key, acc))
      }
    }
    return batches
  }

  /** Compatibility wrapper for callers that already own a current GLES context. */
  fun buildDynamicSocketBatches(sockets: List<StationProp>): List<MeshBatch> =
    uploadPreparedBatches(buildDynamicSocketCpuBatches(sockets))

  fun deleteBatches(batches: List<MeshBatch>) {
    if (batches.isEmpty()) return
    val vaos = IntArray(batches.size)
    val buffers = IntArray(batches.size * 2)
    batches.forEachIndexed { i, b ->
      vaos[i] = b.vaoId
      buffers[i * 2] = b.vboId
      buffers[i * 2 + 1] = b.iboId
    }
    GLES30.glDeleteVertexArrays(vaos.size, vaos, 0)
    GLES30.glDeleteBuffers(buffers.size, buffers, 0)
  }

  private fun uploadBatch(key: BatchKey, acc: GeometryAccumulator): MeshBatch =
    uploadPreparedBatch(prepareBatch(key, acc))

  private fun prepareBatch(key: BatchKey, acc: GeometryAccumulator): PreparedMeshBatch {
    val vertexFloatCount = acc.vertices.size
    val indexCount = acc.indices.size
    val vertexBuffer = ByteBuffer
      .allocateDirect(vertexFloatCount * Float.SIZE_BYTES)
      .order(ByteOrder.nativeOrder())
      .asFloatBuffer()
      .apply {
        put(acc.vertices.values, 0, vertexFloatCount)
        position(0)
      }
    val indexBuffer = ByteBuffer
      .allocateDirect(indexCount * Short.SIZE_BYTES)
      .order(ByteOrder.nativeOrder())
      .asShortBuffer()
      .apply {
        put(acc.indices.values, 0, indexCount)
        position(0)
      }
    return PreparedMeshBatch(
      vertexBuffer = vertexBuffer,
      indexBuffer = indexBuffer,
      indexCount = indexCount,
      color = key.color,
      textureKind = key.textureKind,
      baseEmissive = key.baseEmissive,
      propId = key.propId,
      isConduit = key.isConduit,
      isSkyGlass = key.isSkyGlass,
      isAiCrystal = key.isAiCrystal,
      isSocialAccent = key.isSocialAccent,
      isDynamicSocket = key.isDynamicSocket,
      isAcousticAccent = key.isAcousticAccent,
      isShadowQuad = key.isShadowQuad,
      zoneId = key.zoneId,
    )
  }

  fun uploadPreparedBatches(prepared: List<PreparedMeshBatch>): List<MeshBatch> {
    val uploaded = ArrayList<MeshBatch>(prepared.size)
    try {
      for (batch in prepared) uploaded.add(uploadPreparedBatch(batch))
      return uploaded
    } catch (failure: Throwable) {
      deleteBatches(uploaded)
      throw failure
    }
  }

  fun uploadPreparedBatch(batch: PreparedMeshBatch): MeshBatch {
    val vertexBuffer = batch.vertexBuffer.apply { position(0) }
    val indexBuffer = batch.indexBuffer.apply { position(0) }
    val vertexByteCount = vertexBuffer.limit() * Float.SIZE_BYTES
    val indexByteCount = batch.indexCount * Short.SIZE_BYTES
    val vao = IntArray(1)
    val buffers = IntArray(2)
    GLES30.glGenVertexArrays(1, vao, 0)
    GLES30.glGenBuffers(2, buffers, 0)

    val vaoId = vao[0]
    val vboId = buffers[0]
    val iboId = buffers[1]

    try {
      check(vaoId != 0) { "Unable to allocate GLES vertex array" }
      check(vboId != 0) { "Unable to allocate GLES vertex buffer" }
      check(iboId != 0) { "Unable to allocate GLES index buffer" }

      GLES30.glBindVertexArray(vaoId)
      GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
      GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexByteCount, vertexBuffer, GLES30.GL_STATIC_DRAW)
      GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboId)
      GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indexByteCount, indexBuffer, GLES30.GL_STATIC_DRAW)

      val stride = FLOATS_PER_VERTEX * 4
      GLES30.glEnableVertexAttribArray(0)
      GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
      GLES30.glEnableVertexAttribArray(1)
      GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
      GLES30.glEnableVertexAttribArray(2)
      GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
    } catch (error: Throwable) {
      GLES30.glBindVertexArray(0)
      GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
      if (vaoId != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
      val allocatedBuffers = intArrayOf(vboId, iboId).filter { it != 0 }.toIntArray()
      if (allocatedBuffers.isNotEmpty()) GLES30.glDeleteBuffers(allocatedBuffers.size, allocatedBuffers, 0)
      throw error
    } finally {
      GLES30.glBindVertexArray(0)
      GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    return MeshBatch(
      vaoId = vaoId,
      vboId = vboId,
      iboId = iboId,
      indexCount = batch.indexCount,
      color = batch.color,
      textureKind = batch.textureKind,
      baseEmissive = batch.baseEmissive,
      propId = batch.propId,
      isConduit = batch.isConduit,
      isSkyGlass = batch.isSkyGlass,
      isAiCrystal = batch.isAiCrystal,
      isSocialAccent = batch.isSocialAccent,
      isDynamicSocket = batch.isDynamicSocket,
      isAcousticAccent = batch.isAcousticAccent,
      isShadowQuad = batch.isShadowQuad,
      zoneId = batch.zoneId,
    )
  }
}
