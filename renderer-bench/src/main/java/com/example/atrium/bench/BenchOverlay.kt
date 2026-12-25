package com.example.atrium.bench

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Panel = Color(0xE8172028)
private val Accent = Color(0xFFE5A65B)
private val Cyan = Color(0xFF69C5C7)
private val TextMain = Color(0xFFF3F0E9)
private val TextMuted = Color(0xFFB4BEC4)

@Composable
fun BenchOverlay(
  backend: String,
  surface: String,
  scheduler: String,
  stats: BenchStats,
  selected: String,
  animating: Boolean,
  workload: BenchWorkload,
  onToggleWorkload: () -> Unit,
  onToggleAnimation: () -> Unit,
  onAddCard: () -> Unit,
  onReset: () -> Unit,
) {
  MaterialTheme {
    Box(Modifier.fillMaxSize().padding(12.dp)) {
      Surface(
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        color = Panel,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0x557BC4C4)),
        shadowElevation = 8.dp,
      ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text("ATRIUM", color = Accent, fontSize = 11.sp, letterSpacing = 2.sp)
              Text("RENDER LAB", color = TextMain, fontSize = 18.sp)
            }
            Text("${backend.uppercase()}  /  ${surface.uppercase()}", color = Cyan, fontSize = 10.sp)
          }
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Metric("FPS", if (stats.fps > 0) stats.fps.toString() else "—")
            Metric("AVG", if (stats.frameMs > 0f) String.format("%.1f ms", stats.frameMs) else "—")
            Metric("P95", if (stats.p95FrameMs > 0f) String.format("%.1f ms", stats.p95FrameMs) else "—")
            Metric("OBJECTS", stats.objects.toString())
            Metric("CARDS", stats.cards.toString())
            Metric("BATCHES", stats.batches.toString())
          }
          Text(
            "FRAME INTERVAL  P50 ${if (stats.p50FrameMs > 0f) String.format("%.1f", stats.p50FrameMs) else "—"} ms   ·   P99 ${if (stats.p99FrameMs > 0f) String.format("%.1f", stats.p99FrameMs) else "—"} ms   ·   MAX ${if (stats.maxFrameMs > 0f) String.format("%.1f", stats.maxFrameMs) else "—"} ms",
            color = TextMuted,
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 5.dp),
          )
          Text(
            "CPU SUBMIT  AVG ${if (stats.cpuSubmitMs > 0f) String.format("%.2f", stats.cpuSubmitMs) else "—"} ms   ·   P95 ${if (stats.p95CpuSubmitMs > 0f) String.format("%.2f", stats.p95CpuSubmitMs) else "—"} ms  (not GPU time)",
            color = TextMuted,
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            if (backend.equals("GLES", ignoreCase = true)) {
              "CPU SCOPE  GLES calls + camera matrix; framework buffer swap excluded"
            } else {
              "CPU SCOPE  Filament beginFrame through endFrame; includes frame submission"
            },
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            "GPU / BACKEND FRAME  AVG ${if (stats.gpuFrameMs > 0f) String.format("%.2f", stats.gpuFrameMs) else "—"} ms   ·   P95 ${if (stats.p95GpuFrameMs > 0f) String.format("%.2f", stats.p95GpuFrameMs) else "—"} ms   ·   MAX ${if (stats.maxGpuFrameMs > 0f) String.format("%.2f", stats.maxGpuFrameMs) else "—"} ms",
            color = TextMuted,
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            "GPU SOURCE  ${stats.gpuTimingSource}",
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            "PROCESS  PSS ${String.format("%.1f", stats.totalPssMb)} MB · Native PSS ${String.format("%.1f", stats.nativePssMb)} MB · Java heap ${String.format("%.1f", stats.javaHeapMb)} MB · THERMAL ${stats.thermalStatus.uppercase()}",
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            "FIRST FRAME SUBMIT  ${if (stats.firstFrameSubmitMs > 0f) String.format("%.1f ms", stats.firstFrameSubmitMs) else "—"}",
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            if (workload == BenchWorkload.A) "WORKLOAD A  untextured · unlit · vertex-colour geometry" else "WORKLOAD B  shared 256² RGBA atlas · linear filtering · no mipmaps",
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            "SCHEDULER  $scheduler",
            color = TextMuted,
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
          Text(
            "STATISTICS  rolling 240-frame window · nearest-rank percentiles · 3 s warm-up",
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 3.dp),
          )
        }
      }

      Surface(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        color = Panel,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0x557BC4C4)),
        shadowElevation = 8.dp,
      ) {
        Column(Modifier.padding(12.dp)) {
          Text(selected, color = TextMuted, fontSize = 12.sp, maxLines = 1)
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedButton(onClick = onToggleWorkload, modifier = Modifier.weight(0.9f)) {
              Text(if (workload == BenchWorkload.A) "Workload B" else "Workload A", color = TextMain)
            }
            Button(
              onClick = onToggleAnimation,
              colors = ButtonDefaults.buttonColors(containerColor = if (animating) Cyan else Color(0xFF39464E)),
              modifier = Modifier.weight(1f),
            ) { Text(if (animating) "Pause motion" else "Animate", color = Color(0xFF10191E)) }
            Button(
              onClick = onAddCard,
              colors = ButtonDefaults.buttonColors(containerColor = Accent),
              modifier = Modifier.weight(1f),
            ) { Text("Add wall card", color = Color(0xFF21180F)) }
            OutlinedButton(onClick = onReset, modifier = Modifier.weight(0.72f)) {
              Text("Reset", color = TextMain)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun Metric(label: String, value: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, color = TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
    Text(value, color = TextMain, fontSize = 13.sp)
  }
}
