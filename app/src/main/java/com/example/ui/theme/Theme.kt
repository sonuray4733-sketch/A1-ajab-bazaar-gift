package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeConfig

data class StoreBrandColors(
  val primary: Color,
  val secondary: Color,
  val button: Color,
  val background: Color,
  val text: Color,
)

val LocalStoreBrandColors =
  staticCompositionLocalOf {
    StoreBrandColors(
      primary = Color(0xFFB91C1C),
      secondary = Color(0xFFF59E0B),
      button = Color(0xFFE11D48),
      background = Color(0xFFFFFBF7),
      text = Color(0xFF1C1917),
    )
  }

private val StoreShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun AjabBazaarTheme(
  themeConfig: ThemeConfig = ThemeConfig(),
  content: @Composable () -> Unit,
) {
  val primary = parseHexColor(themeConfig.primaryHex, Color(0xFFB91C1C))
  val secondary = parseHexColor(themeConfig.secondaryHex, Color(0xFFF59E0B))
  val buttonColor = parseHexColor(themeConfig.buttonHex, Color(0xFFE11D48))
  val background = parseHexColor(themeConfig.backgroundHex, Color(0xFFFFFBF7))
  val textColor = parseHexColor(themeConfig.textHex, Color(0xFF1C1917))

  val onPrimary = if (primary.luminance() > 0.45f) Color(0xFF111111) else Color.White
  val onSecondary = if (secondary.luminance() > 0.45f) Color(0xFF1C1917) else Color.White
  val onTertiary = if (buttonColor.luminance() > 0.45f) Color(0xFF111111) else Color.White

  val colorScheme =
    lightColorScheme(
      primary = primary,
      onPrimary = onPrimary,
      primaryContainer = primary.copy(alpha = 0.12f),
      onPrimaryContainer = primary,
      secondary = secondary,
      onSecondary = onSecondary,
      secondaryContainer = secondary.copy(alpha = 0.16f),
      onSecondaryContainer = textColor,
      tertiary = buttonColor,
      onTertiary = onTertiary,
      tertiaryContainer = buttonColor.copy(alpha = 0.14f),
      onTertiaryContainer = buttonColor,
      background = background,
      onBackground = textColor,
      surface = Color.White,
      onSurface = textColor,
      surfaceVariant = Color(0xFFF3EFEA),
      onSurfaceVariant = textColor.copy(alpha = 0.72f),
      outline = textColor.copy(alpha = 0.16f),
      error = Color(0xFFDC2626),
      onError = Color.White,
    )

  val brandColors =
    StoreBrandColors(
      primary = primary,
      secondary = secondary,
      button = buttonColor,
      background = background,
      text = textColor,
    )

  CompositionLocalProvider(LocalStoreBrandColors provides brandColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = StoreShapes,
      content = content,
    )
  }
}
