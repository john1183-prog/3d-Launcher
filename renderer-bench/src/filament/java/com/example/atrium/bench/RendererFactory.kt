package com.example.atrium.bench

import android.content.Context

object RendererFactory {
  fun create(context: Context, onStats: (BenchStats) -> Unit): BenchRenderer =
    FilamentBenchRenderer(context, onStats)
}
