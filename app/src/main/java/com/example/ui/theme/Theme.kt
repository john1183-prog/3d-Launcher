package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object CyberMotion {
  val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
  const val TapAckMs = 100
  const val SheetEnterMs = 240
  const val SheetExitMs = 190
  const val TapPressScale = 0.97f

  fun <T> easeOutTween(durationMs: Int = SheetEnterMs) =
    tween<T>(durationMillis = durationMs, easing = EaseOut)
}

/**
 * Concentric radius tokens enforcing Outer = Inner + Padding across nested HUD containers.
 */
object ConcentricRadii {
  val DockOuterTop: Dp = 28.dp
  val DockPadding: Dp = 12.dp
  val DockInnerSection: Dp = 16.dp // 28 - 12

  val CrystalOuter: Dp = 20.dp
  val CrystalPadding: Dp = 8.dp
  val CrystalInnerPreview: Dp = 12.dp // 20 - 8

  val SheetOuter: Dp = 24.dp
  val SheetPadding: Dp = 10.dp
  val SheetInnerRow: Dp = 14.dp // 24 - 10

  val TelemetryBarOuter: Dp = 18.dp
  val TelemetryBarPadding: Dp = 6.dp
  val TelemetryBadgeInner: Dp = 12.dp // 18 - 6
}

/**
 * 100ms tactile press acknowledgment scaling to 0.97f on touch.
 */
@Composable
fun Modifier.cyberTapScale(interactionSource: MutableInteractionSource): Modifier {
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) CyberMotion.TapPressScale else 1f,
    animationSpec = tween(durationMillis = CyberMotion.TapAckMs, easing = CyberMotion.EaseOut),
    label = "cyber_tap_scale",
  )
  return this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}

/**
 * Draws the crisp 1px luminous top-edge rim and subtle top-lit bevel across dark HUD cards.
 */
fun Modifier.luminousTopRim(
  cornerRadius: Dp,
  accentColor: Color = PhosphorCyan,
  rimAlpha: Float = 0.34f,
): Modifier = this.drawWithContent {
  drawContent()
  val rPx = cornerRadius.toPx().coerceAtMost(size.minDimension * 0.5f)
  val inset = (rPx * 0.35f).coerceAtLeast(4f)
  if (size.width > inset * 2f) {
    drawLine(
      brush = Brush.horizontalGradient(
        colors = listOf(
          Color.Transparent,
          TopRimLumen.copy(alpha = rimAlpha),
          accentColor.copy(alpha = rimAlpha * 0.85f),
          TopRimLumen.copy(alpha = rimAlpha * 0.65f),
          Color.Transparent,
        ),
        startX = inset,
        endX = size.width - inset,
      ),
      start = Offset(inset, 1f),
      end = Offset(size.width - inset, 1f),
      strokeWidth = 1.dp.toPx(),
    )
    // Subtle top-to-bottom internal sheen from the (-0.4, 0.85, 0.35) key light
    drawRoundRect(
      brush = Brush.verticalGradient(
        colors = listOf(
          TopRimLumen.copy(alpha = 0.045f),
          Color.Transparent,
        ),
        startY = 0f,
        endY = size.height * 0.42f,
      ),
      cornerRadius = CornerRadius(rPx, rPx),
    )
  }
}

/**
 * Crisp futuristic L-bracket corner accents (Phosphor Cyan top corners, Brushed Copper bottom corners)
 * that frame translucent smoked-glass HUD panels without obscuring the 3D scene behind them.
 */
fun Modifier.cyberCornerBrackets(
  bracketLength: Dp = 14.dp,
  strokeWidth: Dp = 1.6.dp,
  inset: Dp = 4.dp,
  topColor: Color = PhosphorCyan,
  bottomColor: Color = BrushedCopper,
  alpha: Float = 0.88f,
): Modifier = this.drawWithContent {
  drawContent()
  val w = size.width
  val h = size.height
  val len = bracketLength.toPx().coerceAtMost(size.minDimension * 0.35f)
  val pad = inset.toPx()
  val sw = strokeWidth.toPx()
  if (w <= pad * 2f + len || h <= pad * 2f + len) return@drawWithContent

  val tc = topColor.copy(alpha = alpha)
  val bc = bottomColor.copy(alpha = alpha)

  // Top-Left cyan L
  drawLine(tc, Offset(pad, pad + len), Offset(pad, pad), strokeWidth = sw)
  drawLine(tc, Offset(pad, pad), Offset(pad + len, pad), strokeWidth = sw)
  // Top-Right cyan L
  drawLine(tc, Offset(w - pad - len, pad), Offset(w - pad, pad), strokeWidth = sw)
  drawLine(tc, Offset(w - pad, pad), Offset(w - pad, pad + len), strokeWidth = sw)
  // Bottom-Left copper L
  drawLine(bc, Offset(pad, h - pad - len), Offset(pad, h - pad), strokeWidth = sw)
  drawLine(bc, Offset(pad, h - pad), Offset(pad + len, h - pad), strokeWidth = sw)
  // Bottom-Right copper L
  drawLine(bc, Offset(w - pad - len, h - pad), Offset(w - pad, h - pad), strokeWidth = sw)
  drawLine(bc, Offset(w - pad, h - pad - len), Offset(w - pad, h - pad), strokeWidth = sw)
}

private val AtriumColorScheme = darkColorScheme(
  primary = BrushedCopper,
  onPrimary = ArchitecturalCharcoal,
  primaryContainer = BronzeDark,
  onPrimaryContainer = MachinedInk,
  secondary = PhosphorCyan,
  onSecondary = ArchitecturalCharcoal,
  tertiary = SanctuarySage,
  onTertiary = ArchitecturalCharcoal,
  background = ArchitecturalCharcoal,
  onBackground = MachinedInk,
  surface = MachinedChassis,
  onSurface = MachinedInk,
  surfaceVariant = AnodizedSlate,
  onSurfaceVariant = SteelEtch,
  outline = HairlineBevel,
  error = SignalTerracotta,
)

@Composable
fun AtriumTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = AtriumColorScheme,
    typography = AtriumTypography,
    content = content,
  )
}
