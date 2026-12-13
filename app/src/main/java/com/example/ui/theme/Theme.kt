package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AtriumColorScheme = darkColorScheme(
  primary = ShipBrass,
  onPrimary = NautilusEspresso,
  primaryContainer = BronzeDark,
  onPrimaryContainer = SailclothInk,
  secondary = CompassTeal,
  onSecondary = NautilusEspresso,
  tertiary = LibrarySage,
  onTertiary = NautilusEspresso,
  background = NautilusEspresso,
  onBackground = SailclothInk,
  surface = MaritimeWalnut,
  onSurface = SailclothInk,
  surfaceVariant = BurnishedDeck,
  onSurfaceVariant = AgedParchment,
  outline = BrassBronzeOutline,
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
