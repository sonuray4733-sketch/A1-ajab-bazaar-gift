package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ThemeConfig

data class StoreBrandColors(
  val theme: AppColorTheme,
  val primary: Color,
  val gradientStart: Color,
  val gradientEnd: Color,
  val accent: Color,
  val lightTint: Color,
  val badgeCta: Color,
  val badgeCtaText: Color,
  val shopNowButton: Color,
  val secondary: Color,
  val button: Color,
  val background: Color,
  val text: Color,
  val headerTop: Color,
  val headerMid: Color,
  val headerFade: Color,
  val headerIconColor: Color,
  val headerTitleColor: Color,
  val headerSubtitleColor: Color,
  val heroBannerResId: Int,
  val darkText: Color = Color(0xFF17152B),
  val lightGrey: Color = Color(0xFFF8FAFC),
  val pinkAccent: Color = Color(0xFFEC4899),
  val searchBarBg: Color = lightTint,
  val priceColor: Color = gradientEnd,
) {
  val headerGradientBrush: Brush
    get() = Brush.verticalGradient(listOf(headerTop, headerMid))

  val softHeaderGlowBrush: Brush
    get() =
      Brush.verticalGradient(
        colorStops =
          arrayOf(
            0.0f to headerTop,
            0.28f to headerMid,
            0.72f to headerFade,
            1.0f to Color.White,
          )
      )

  val unifiedHeaderHeroBrush: Brush
    get() =
      Brush.verticalGradient(
        colorStops =
          arrayOf(
            0.0f to headerTop,
            0.18f to headerMid,
            0.62f to headerFade,
            1.0f to Color.White,
          )
      )

  val bannerGradientBrush: Brush
    get() =
      if (theme == AppColorTheme.PURPLE) {
        Brush.linearGradient(listOf(Color(0xFF4C1D95), Color(0xFF6D28D9), Color(0xFFEC4899)))
      } else {
        Brush.linearGradient(listOf(gradientEnd, gradientStart, accent))
      }
}

private fun brandColorsFor(appTheme: AppColorTheme): StoreBrandColors {
  val primary =
    if (appTheme == AppColorTheme.PURPLE) Color(0xFF6D28D9)
    else parseHexColor(appTheme.primaryHex, Color(0xFF6D28D9))
  val gradStart = parseHexColor(appTheme.gradientStartHex, Color(0xFF6D28D9))
  val gradEnd =
    if (appTheme == AppColorTheme.PURPLE) Color(0xFF4C1D95)
    else parseHexColor(appTheme.gradientEndHex, Color(0xFF4C1D95))
  val accent = parseHexColor(appTheme.accentHex, Color(0xFF9333EA))
  val lightTint = parseHexColor(appTheme.lightTintHex, Color(0xFFF3E8FF))
  val badgeCta = parseHexColor(appTheme.badgeCtaHex, Color(0xFFFACC15))
  val badgeCtaText = parseHexColor(appTheme.badgeCtaTextHex, Color(0xFF17152B))
  val shopNow =
    if (appTheme == AppColorTheme.PURPLE) Color(0xFF4C1D95)
    else parseHexColor(appTheme.shopNowHex, Color(0xFF4C1D95))

  val (headerTop, headerMid, headerFade, headerIcon, headerTitle, headerSub, bannerRes) =
    when (appTheme) {
      AppColorTheme.PURPLE ->
        HeaderThemeVisuals(
          top = Color(0xFF4C1D95),
          mid = Color(0xFF6D28D9),
          fade = Color(0xFFF3E8FF),
          icon = Color.White,
          title = Color.White,
          sub = Color.White.copy(alpha = 0.92f),
          bannerRes = R.drawable.img_hero_theme_purple_1797613798604,
        )
      AppColorTheme.PINK ->
        HeaderThemeVisuals(
          top = Color(0xFFFF5FA2),
          mid = Color(0xFFFFB2D4),
          fade = Color(0xFFFDF2F8),
          icon = Color(0xFF3B0764),
          title = Color(0xFF3B0764),
          sub = Color(0xFF831843),
          bannerRes = R.drawable.img_hero_theme_pink_1797613798886,
        )
      AppColorTheme.BLUE ->
        HeaderThemeVisuals(
          top = Color(0xFF5DA9FF),
          mid = Color(0xFFC2E0FF),
          fade = Color(0xFFEFF6FF),
          icon = Color(0xFF0F172A),
          title = Color(0xFF1E3A8A),
          sub = Color(0xFF1D4ED8),
          bannerRes = R.drawable.img_hero_theme_blue_1797613798402,
        )
      AppColorTheme.ORANGE ->
        HeaderThemeVisuals(
          top = Color(0xFFFF981A),
          mid = Color(0xFFFFD699),
          fade = Color(0xFFFFF7ED),
          icon = Color(0xFF1F2937),
          title = Color(0xFF3B0764),
          sub = Color(0xFF9A3412),
          bannerRes = R.drawable.img_hero_theme_orange_1797613800423,
        )
      AppColorTheme.GREEN ->
        HeaderThemeVisuals(
          top = Color(0xFF2EC44D),
          mid = Color(0xFF9EF0AE),
          fade = Color(0xFFECFDF5),
          icon = Color(0xFF0F172A),
          title = Color(0xFF14532D),
          sub = Color(0xFF15803D),
          bannerRes = R.drawable.img_hero_theme_green_1797613800021,
        )
    }

  return StoreBrandColors(
    theme = appTheme,
    primary = primary,
    gradientStart = gradStart,
    gradientEnd = gradEnd,
    accent = accent,
    lightTint = lightTint,
    badgeCta = badgeCta,
    badgeCtaText = badgeCtaText,
    shopNowButton = shopNow,
    secondary = badgeCta,
    button = accent,
    background = Color.White,
    text = Color(0xFF1C1917),
    headerTop = headerTop,
    headerMid = headerMid,
    headerFade = headerFade,
    headerIconColor = headerIcon,
    headerTitleColor = headerTitle,
    headerSubtitleColor = headerSub,
    heroBannerResId = bannerRes,
  )
}

private data class HeaderThemeVisuals(
  val top: Color,
  val mid: Color,
  val fade: Color,
  val icon: Color,
  val title: Color,
  val sub: Color,
  val bannerRes: Int,
)

val LocalStoreBrandColors =
  staticCompositionLocalOf {
    brandColorsFor(AppColorTheme.PURPLE)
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
  val resolvedTheme = themeConfig.resolvedAppTheme()
  val (colorScheme, brandColors) =
    androidx.compose.runtime.remember(resolvedTheme) {
      val brand = brandColorsFor(resolvedTheme)
      val onPrimary = if (brand.primary.luminance() > 0.45f) Color(0xFF111111) else Color.White
      val onSecondary = if (brand.accent.luminance() > 0.45f) Color(0xFF1C1917) else Color.White
      val onTertiary = if (brand.shopNowButton.luminance() > 0.45f) Color(0xFF111111) else Color.White

      val scheme =
        lightColorScheme(
          primary = brand.primary,
          onPrimary = onPrimary,
          primaryContainer = brand.lightTint,
          onPrimaryContainer = brand.primary,
          secondary = brand.accent,
          onSecondary = onSecondary,
          secondaryContainer = brand.lightTint,
          onSecondaryContainer = brand.primary,
          tertiary = brand.shopNowButton,
          onTertiary = onTertiary,
          tertiaryContainer = brand.badgeCta.copy(alpha = 0.22f),
          onTertiaryContainer = brand.badgeCtaText,
          background = brand.background,
          onBackground = brand.text,
          surface = Color.White,
          onSurface = brand.text,
          surfaceVariant = brand.lightTint.copy(alpha = 0.45f),
          onSurfaceVariant = Color(0xFF475569),
          outline = brand.primary.copy(alpha = 0.18f),
          error = Color(0xFFDC2626),
          onError = Color.White,
        )

      scheme to brand
    }

  CompositionLocalProvider(LocalStoreBrandColors provides brandColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = StoreShapes,
      content = content,
    )
  }
}
