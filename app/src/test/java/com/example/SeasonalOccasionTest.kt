package com.example

import com.example.data.model.SeasonalEffectConfig
import com.example.data.model.SeasonalMediaType
import com.example.data.model.ShopConfig
import com.example.data.model.StoreOccasion
import com.example.data.repository.StoreJsonCodec
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SeasonalOccasionTest {

  @Test
  fun allTenOccasionIdsResolveCanonically() {
    val expectedIds = listOf(
      "none",
      "rose_day",
      "chocolate_day",
      "valentines_day",
      "new_year",
      "independence_day",
      "diwali",
      "christmas_winter",
      "fair_festive",
      "custom",
    )
    assertEquals(expectedIds.size, StoreOccasion.entries.size)
    expectedIds.forEach { wire ->
      assertEquals(wire, StoreOccasion.fromWireId(wire).id)
    }

    // Friendly aliases & safe fallbacks
    assertEquals(StoreOccasion.ROSE_DAY, StoreOccasion.fromWireId("Rose Day"))
    assertEquals(StoreOccasion.CHOCOLATE_DAY, StoreOccasion.fromWireId("chocolate-day"))
    assertEquals(StoreOccasion.VALENTINES_DAY, StoreOccasion.fromWireId("valentine"))
    assertEquals(StoreOccasion.NEW_YEAR, StoreOccasion.fromWireId("newyear"))
    assertEquals(StoreOccasion.INDEPENDENCE_DAY, StoreOccasion.fromWireId("august_15"))
    assertEquals(StoreOccasion.DIWALI, StoreOccasion.fromWireId("Deepavali"))
    assertEquals(StoreOccasion.CHRISTMAS_WINTER, StoreOccasion.fromWireId("winter"))
    assertEquals(StoreOccasion.FAIR_FESTIVE, StoreOccasion.fromWireId("mela_festive"))
    assertEquals(StoreOccasion.NONE, StoreOccasion.fromWireId("unknown_invalid_id"))
    assertEquals(StoreOccasion.NONE, StoreOccasion.fromWireId(""))
  }

  @Test
  fun shopConfigSupportsNestedAndFlatRemoteOccasionFields() {
    val cfg = ShopConfig(
      seasonalEffect = SeasonalEffectConfig(
        occasionId = StoreOccasion.DIWALI.id,
        customMediaUrl = "https://example.com/diya.json",
        customMediaType = SeasonalMediaType.LOTTIE,
        overlayOpacity = 0.42f,
        applyToHeader = true,
        applyToCategoryStrip = false,
        updatedAt = 123456L,
      )
    )
    val encoded = StoreJsonCodec.encodeShopConfig(cfg)
    assertEquals("diwali", encoded.optString("occasionId"))
    val decoded = StoreJsonCodec.decodeShopConfig(encoded)
    assertEquals("diwali", decoded.seasonalEffect.occasionId)
    assertEquals(SeasonalMediaType.LOTTIE, decoded.seasonalEffect.customMediaType)
    assertEquals("https://example.com/diya.json", decoded.seasonalEffect.customMediaUrl)
    assertTrue(decoded.seasonalEffect.applyToHeader)
    assertEquals(false, decoded.seasonalEffect.applyToCategoryStrip)

    // Flat web admin payload without nested seasonalEffect object
    val flatWebJson = JSONObject().apply {
      put("occasionId", "christmas_winter")
      put("customAnimationUrl", "https://example.com/snow.mp4")
      put("overlayOpacity", 0.30)
    }
    val decodedFlat = StoreJsonCodec.decodeShopConfig(flatWebJson)
    assertEquals(StoreOccasion.CHRISTMAS_WINTER, decodedFlat.seasonalEffect.resolvedOccasion())
    assertEquals("https://example.com/snow.mp4", decodedFlat.seasonalEffect.customMediaUrl)
  }
}
