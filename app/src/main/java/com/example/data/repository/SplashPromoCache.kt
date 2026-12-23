package com.example.data.repository

import android.content.Context
import com.example.data.model.ShopConfig
import com.example.data.model.SplashPromoConfig
import org.json.JSONObject

data class CachedStartupSplash(
  val config: SplashPromoConfig,
  val fallbackShopName: String,
  val fallbackTagline: String,
  val fallbackLogoUri: String,
  val cachedAt: Long,
)

/**
 * Lightweight SharedPreferences cache for Splash Screen & Opening Promo settings so cold start
 * renders the configured splash logo & promo instantaneously without blocking on full catalog JSON
 * or Firestore network round-trips.
 */
object SplashPromoCache {
  private const val PREF_NAME = "ajab_splash_promo_cache"
  private const val KEY_JSON = "splash_promo_json"
  private const val KEY_SHOP_NAME = "fallback_shop_name"
  private const val KEY_SHOP_TAGLINE = "fallback_shop_tagline"
  private const val KEY_SHOP_LOGO = "fallback_shop_logo"
  private const val KEY_CACHED_AT = "cached_at_ms"

  fun load(context: Context): CachedStartupSplash? {
    return runCatching {
      val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      val raw = prefs.getString(KEY_JSON, null)?.takeIf { it.isNotBlank() } ?: return null
      val cfg = StoreJsonCodec.decodeSplashPromo(JSONObject(raw))
      CachedStartupSplash(
        config = cfg,
        fallbackShopName = prefs.getString(KEY_SHOP_NAME, "A1 AJAB BAZAAR GIFT").orEmpty().ifBlank { "A1 AJAB BAZAAR GIFT" },
        fallbackTagline = prefs.getString(KEY_SHOP_TAGLINE, "Gifts & Decors").orEmpty().ifBlank { "Gifts & Decors" },
        fallbackLogoUri = prefs.getString(KEY_SHOP_LOGO, "").orEmpty(),
        cachedAt = prefs.getLong(KEY_CACHED_AT, 0L),
      )
    }.getOrNull()
  }

  fun save(context: Context, config: SplashPromoConfig, shopConfig: ShopConfig) {
    runCatching {
      val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      prefs.edit()
        .putString(KEY_JSON, StoreJsonCodec.encodeSplashPromo(config).toString())
        .putString(KEY_SHOP_NAME, shopConfig.shopName)
        .putString(KEY_SHOP_TAGLINE, shopConfig.tagline)
        .putString(KEY_SHOP_LOGO, shopConfig.logoUri)
        .putLong(KEY_CACHED_AT, System.currentTimeMillis())
        .apply()
    }
  }
}
