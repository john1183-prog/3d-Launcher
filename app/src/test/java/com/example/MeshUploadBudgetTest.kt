package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshUploadBudgetTest {
  @Test
  fun firstBatchAlwaysMakesProgressEvenWhenFrameBudgetHasElapsed() {
    assertTrue(shouldUploadMeshBatch(0, MESH_UPLOAD_BUDGET_NS + 1))
  }

  @Test
  fun subsequentBatchesStopAtSharedTimeBudget() {
    assertTrue(shouldUploadMeshBatch(1, MESH_UPLOAD_BUDGET_NS - 1))
    assertFalse(shouldUploadMeshBatch(1, MESH_UPLOAD_BUDGET_NS))
    assertFalse(shouldUploadMeshBatch(3, MESH_UPLOAD_BUDGET_NS + 1))
  }

  @Test
  fun staticAndDynamicQueuesCannotExceedCombinedBatchCap() {
    var uploaded = 0
    while (shouldUploadMeshBatch(uploaded, 0L)) uploaded++

    assertTrue(uploaded == MAX_MESH_UPLOAD_BATCHES_PER_FRAME)
    assertFalse(shouldUploadMeshBatch(uploaded, 0L))
  }

  @Test
  fun invalidBatchCountIsRejected() {
    assertFalse(shouldUploadMeshBatch(-1, 0L))
    assertFalse(shouldUploadMeshBatch(MAX_MESH_UPLOAD_BATCHES_PER_FRAME, 0L))
  }
}
