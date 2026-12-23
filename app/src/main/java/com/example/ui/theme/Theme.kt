package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
  primary = ShowroomBlue,
  onPrimary = Color.White,
  primaryContainer = ShowroomBlueContainer,
  onPrimaryContainer = ShowroomOnBlueContainer,
  secondary = ShowroomCyanAccent,
  onSecondary = Color.White,
  secondaryContainer = ShowroomCyanContainer,
  onSecondaryContainer = Color(0xFF00263B),
  background = ShowroomSurface,
  onBackground = TextPrimary,
  surface = ShowroomSurfaceCard,
  onSurface = TextPrimary,
  surfaceVariant = Color(0xFFEBF1F9),
  onSurfaceVariant = TextSecondary,
  outline = ShowroomOutline,
  outlineVariant = Color(0xFFE2E8F0),
  error = AbsentRed,
  onError = Color.White,
  errorContainer = AbsentRedBg,
  onErrorContainer = AbsentRed
)

private val DarkColors = darkColorScheme(
  primary = DarkPrimary,
  onPrimary = DarkOnPrimary,
  primaryContainer = DarkPrimaryContainer,
  onPrimaryContainer = Color(0xFFE8F1FF),
  secondary = Color(0xFF7CD0F7),
  onSecondary = Color(0xFF00344D),
  secondaryContainer = Color(0xFF004B6E),
  onSecondaryContainer = Color(0xFFD8F0FA),
  background = DarkSurface,
  onBackground = Color(0xFFF1F5F9),
  surface = DarkSurfaceCard,
  onSurface = Color(0xFFF1F5F9),
  surfaceVariant = Color(0xFF1F2A3E),
  onSurfaceVariant = Color(0xFFCBD5E1),
  outline = DarkOutline,
  outlineVariant = Color(0xFF263246),
  error = Color(0xFFF2B8B5),
  onError = Color(0xFF601410),
  errorContainer = Color(0xFF8C1D18),
  onErrorContainer = Color(0xFFFCE8E6)
)

private val ShowroomShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  isBengali: Boolean = false,
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = if (darkTheme) DarkColors else LightColors,
    typography = showroomTypography(isBengali),
    shapes = ShowroomShapes,
    content = content
  )
}
