package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Strict 5-Theme Storefront Palette controlled by the Store Owner via Firestore `settings/app_theme`.
 */
enum class AppColorTheme(
  val id: String,
  val displayName: String,
  val tagline: String,
  val primaryHex: String,
  val gradientStartHex: String,
  val gradientEndHex: String,
  val accentHex: String,
  val lightTintHex: String,
  val badgeCtaHex: String,
  val shopNowHex: String,
  val badgeCtaTextHex: String = "#1C1917",
  val isRecommended: Boolean = false,
) {
  PURPLE(
    id = "purple",
    displayName = "Purple Theme",
    tagline = "Best Choice",
    primaryHex = "#5B14B8",
    gradientStartHex = "#6B21D9",
    gradientEndHex = "#3E0C85",
    accentHex = "#9333EA",
    lightTintHex = "#F3E8FF",
    badgeCtaHex = "#FACC15",
    shopNowHex = "#3B0764",
    isRecommended = true,
  ),
  PINK(
    id = "pink",
    displayName = "Pink Theme",
    tagline = "Trendy & Lovely",
    primaryHex = "#E11D74",
    gradientStartHex = "#F472B6",
    gradientEndHex = "#DB2777",
    accentHex = "#EC4899",
    lightTintHex = "#FCE7F3",
    badgeCtaHex = "#FACC15",
    shopNowHex = "#9D174D",
  ),
  BLUE(
    id = "blue",
    displayName = "Blue Theme",
    tagline = "Fresh & Clean",
    primaryHex = "#1D4ED8",
    gradientStartHex = "#60A5FA",
    gradientEndHex = "#1E40AF",
    accentHex = "#2563EB",
    lightTintHex = "#DBEAFE",
    badgeCtaHex = "#FACC15",
    shopNowHex = "#1E3A8A",
  ),
  ORANGE(
    id = "orange",
    displayName = "Orange Theme",
    tagline = "Energetic & Bold",
    primaryHex = "#EA580C",
    gradientStartHex = "#FB923C",
    gradientEndHex = "#C2410C",
    accentHex = "#F97316",
    lightTintHex = "#FFEDD5",
    badgeCtaHex = "#FACC15",
    shopNowHex = "#9A3412",
  ),
  GREEN(
    id = "green",
    displayName = "Green Theme",
    tagline = "Fresh & Natural",
    primaryHex = "#15803D",
    gradientStartHex = "#4ADE80",
    gradientEndHex = "#166534",
    accentHex = "#22C55E",
    lightTintHex = "#DCFCE7",
    badgeCtaHex = "#FACC15",
    shopNowHex = "#14532D",
  );

  companion object {
    fun fromId(raw: String?): AppColorTheme {
      val clean = raw?.trim()?.lowercase().orEmpty()
      if (clean.isBlank()) return PURPLE
      return entries.firstOrNull {
        it.id == clean || it.displayName.lowercase() == clean
      } ?: PURPLE
    }
  }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF5B14B8)): Color {
  return try {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLong(16)
    when (clean.length) {
      6 -> Color(0xFF000000L or parsed)
      8 -> Color(parsed)
      else -> fallback
    }
  } catch (_: Exception) {
    fallback
  }
}

val WhatsAppGreen = Color(0xFF16A34A)
val VerifiedGold = Color(0xFFFACC15)
val SuccessGreen = Color(0xFF15803D)
val InfoBlue = Color(0xFF1D4ED8)
