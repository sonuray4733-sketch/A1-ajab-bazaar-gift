package com.example.ui.theme

import androidx.compose.ui.graphics.Color

data class ThemePreset(
  val id: String,
  val name: String,
  val primaryHex: String,
  val secondaryHex: String,
  val buttonHex: String,
  val backgroundHex: String,
  val textHex: String,
)

val StoreThemePresets =
  listOf(
    ThemePreset(
      id = "crimson_festive",
      name = "Crimson Festive",
      primaryHex = "#B91C1C",
      secondaryHex = "#F59E0B",
      buttonHex = "#E11D48",
      backgroundHex = "#FFFBF7",
      textHex = "#1C1917",
    ),
    ThemePreset(
      id = "royal_indigo",
      name = "Royal Indigo",
      primaryHex = "#3730A3",
      secondaryHex = "#EC4899",
      buttonHex = "#4F46E5",
      backgroundHex = "#F8FAFC",
      textHex = "#0F172A",
    ),
    ThemePreset(
      id = "rich_mocha",
      name = "Rich Mocha",
      primaryHex = "#5C3A21",
      secondaryHex = "#D97706",
      buttonHex = "#78350F",
      backgroundHex = "#FDF8F3",
      textHex = "#292018",
    ),
    ThemePreset(
      id = "rose_velvet",
      name = "Rose Velvet",
      primaryHex = "#BE185D",
      secondaryHex = "#FB7185",
      buttonHex = "#E11D48",
      backgroundHex = "#FFF5F7",
      textHex = "#27141C",
    ),
    ThemePreset(
      id = "emerald_bazaar",
      name = "Emerald Bazaar",
      primaryHex = "#047857",
      secondaryHex = "#F59E0B",
      buttonHex = "#059669",
      backgroundHex = "#F3FBF7",
      textHex = "#06281E",
    ),
    ThemePreset(
      id = "saffron_flip",
      name = "Saffron Kart",
      primaryHex = "#1D4ED8",
      secondaryHex = "#F97316",
      buttonHex = "#EA580C",
      backgroundHex = "#F8FAFC",
      textHex = "#111827",
    ),
  )

fun parseHexColor(hex: String, fallback: Color = Color(0xFFB91C1C)): Color {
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
val VerifiedGold = Color(0xFFF59E0B)
val SuccessGreen = Color(0xFF15803D)
val InfoBlue = Color(0xFF1D4ED8)
