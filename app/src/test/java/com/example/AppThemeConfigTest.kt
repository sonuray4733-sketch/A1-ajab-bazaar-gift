package com.example

import com.example.data.model.ThemeConfig
import com.example.data.repository.StoreJsonCodec
import com.example.ui.theme.AppColorTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppThemeConfigTest {

  @Test
  fun `exactly five predefined themes exist and purple is default`() {
    assertEquals(5, AppColorTheme.entries.size)
    assertEquals(listOf("purple", "pink", "blue", "orange", "green"), AppColorTheme.entries.map { it.id })
    assertEquals(AppColorTheme.PURPLE, ThemeConfig().resolvedAppTheme())
    assertTrue(AppColorTheme.PURPLE.isRecommended)
  }

  @Test
  fun `exact hex palettes match specification for all five themes`() {
    assertEquals("#5B14B8", AppColorTheme.PURPLE.primaryHex)
    assertEquals("#6B21D9", AppColorTheme.PURPLE.gradientStartHex)
    assertEquals("#3E0C85", AppColorTheme.PURPLE.gradientEndHex)
    assertEquals("#9333EA", AppColorTheme.PURPLE.accentHex)
    assertEquals("#F3E8FF", AppColorTheme.PURPLE.lightTintHex)
    assertEquals("#FACC15", AppColorTheme.PURPLE.badgeCtaHex)
    assertEquals("#3B0764", AppColorTheme.PURPLE.shopNowHex)

    assertEquals("#E11D74", AppColorTheme.PINK.primaryHex)
    assertEquals("#F472B6", AppColorTheme.PINK.gradientStartHex)
    assertEquals("#DB2777", AppColorTheme.PINK.gradientEndHex)
    assertEquals("#EC4899", AppColorTheme.PINK.accentHex)
    assertEquals("#FCE7F3", AppColorTheme.PINK.lightTintHex)
    assertEquals("#9D174D", AppColorTheme.PINK.shopNowHex)

    assertEquals("#1D4ED8", AppColorTheme.BLUE.primaryHex)
    assertEquals("#60A5FA", AppColorTheme.BLUE.gradientStartHex)
    assertEquals("#1E40AF", AppColorTheme.BLUE.gradientEndHex)
    assertEquals("#2563EB", AppColorTheme.BLUE.accentHex)
    assertEquals("#DBEAFE", AppColorTheme.BLUE.lightTintHex)
    assertEquals("#1E3A8A", AppColorTheme.BLUE.shopNowHex)

    assertEquals("#EA580C", AppColorTheme.ORANGE.primaryHex)
    assertEquals("#FB923C", AppColorTheme.ORANGE.gradientStartHex)
    assertEquals("#C2410C", AppColorTheme.ORANGE.gradientEndHex)
    assertEquals("#F97316", AppColorTheme.ORANGE.accentHex)
    assertEquals("#FFEDD5", AppColorTheme.ORANGE.lightTintHex)
    assertEquals("#9A3412", AppColorTheme.ORANGE.shopNowHex)

    assertEquals("#15803D", AppColorTheme.GREEN.primaryHex)
    assertEquals("#4ADE80", AppColorTheme.GREEN.gradientStartHex)
    assertEquals("#166534", AppColorTheme.GREEN.gradientEndHex)
    assertEquals("#22C55E", AppColorTheme.GREEN.accentHex)
    assertEquals("#DCFCE7", AppColorTheme.GREEN.lightTintHex)
    assertEquals("#14532D", AppColorTheme.GREEN.shopNowHex)
  }

  @Test
  fun `unknown or missing theme falls back safely to purple`() {
    assertEquals(AppColorTheme.PURPLE, AppColorTheme.fromId(null))
    assertEquals(AppColorTheme.PURPLE, AppColorTheme.fromId(""))
    assertEquals(AppColorTheme.PURPLE, AppColorTheme.fromId("crimson_festive"))
    assertEquals(AppColorTheme.PINK, AppColorTheme.fromId("pink"))
    assertEquals(AppColorTheme.BLUE, AppColorTheme.fromId("BLUE"))
    assertEquals(AppColorTheme.ORANGE, AppColorTheme.fromId("Orange Theme"))
    assertEquals(AppColorTheme.GREEN, AppColorTheme.fromId("green"))
  }

  @Test
  fun `codec round trip handles activeTheme and firestore timestamp objects`() {
    val pinkCfg = ThemeConfig.fromAppTheme(AppColorTheme.PINK, updatedAt = 12345L, updatedBy = "owner_uid_1")
    val encoded = StoreJsonCodec.encodeThemeConfig(pinkCfg)
    assertEquals("pink", encoded.getString("activeTheme"))

    val firestoreStyleObj = JSONObject(encoded.toString()).apply {
      put("updatedAt", JSONObject().apply {
        put("seconds", 1700000000L)
        put("nanoseconds", 0)
      })
    }
    val decoded = StoreJsonCodec.decodeThemeConfig(firestoreStyleObj)
    assertEquals(AppColorTheme.PINK, decoded.resolvedAppTheme())
    assertEquals("owner_uid_1", decoded.updatedBy)
    assertEquals(1700000000000L, decoded.updatedAt)
  }
}
