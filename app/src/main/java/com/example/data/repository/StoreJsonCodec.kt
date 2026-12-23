package com.example.data.repository

import com.example.data.model.*
import org.json.JSONArray
import org.json.JSONObject

object StoreJsonCodec {

  fun encodeDatabase(db: StoreDatabase, compact: Boolean = false): String {
    val json =
      JSONObject()
        .apply {
          put("shopConfig", encodeShopConfig(db.shopConfig))
          put("themeConfig", encodeThemeConfig(db.themeConfig))
          put("welcomeSlides", JSONArray(db.welcomeSlides.map(::encodeWelcomeSlide)))
          put("categories", JSONArray(db.categories.map(::encodeCategory)))
          put("banners", JSONArray(db.banners.map(::encodeBanner)))
          put("products", JSONArray(db.products.map(::encodeProduct)))
          put("reviews", JSONArray(db.reviews.map(::encodeReview)))
          put("orders", JSONArray(db.orders.map(::encodeOrder)))
          put("customers", JSONArray(db.customers.map(::encodeCustomer)))
          put("sellers", JSONArray(db.sellers.map(::encodeSeller)))
          put("adminStaff", JSONArray(db.adminStaff.map(::encodeAdminStaff)))
          put("notifications", JSONArray(db.notifications.map(::encodeNotification)))
          put("auditLogs", JSONArray(db.auditLogs.map(::encodeAuditLog)))
          put("courierCompanies", JSONArray(db.courierCompanies.map(::encodeCourier)))
          put("advertisementSettings", AdJsonCodec.encodeAdSettings(db.advertisementSettings))
          put("promotionCampaigns", AdJsonCodec.encodeCampaignsArray(db.promotionCampaigns))
          put("promotionPayments", AdJsonCodec.encodePaymentsArray(db.promotionPayments))
          put("promotionAnalytics", AdJsonCodec.encodeAnalyticsArray(db.promotionAnalytics))
          put("supportChats", JSONArray(db.supportChats.map(::encodeSupportChat)))
          put("appUpdateInfo", encodeAppUpdateInfo(db.appUpdateInfo))
          put("payoutRules", encodePayoutRules(db.payoutRules))
          put("payoutHistory", JSONArray(db.payoutHistory.map(::encodePayoutHistory)))
        }
    return if (compact) json.toString() else json.toString(2)
  }

  fun decodeDatabase(raw: String): StoreDatabase {
    val root = JSONObject(raw)
    val adSettings =
      if (root.has("advertisementSettings")) AdJsonCodec.decodeAdSettings(root.optJSONObject("advertisementSettings"))
      else StoreSeedData.createDefaultAdSettings()
    return StoreDatabase(
      shopConfig = root.optJSONObject("shopConfig")?.let(::decodeShopConfig) ?: ShopConfig(),
      themeConfig = root.optJSONObject("themeConfig")?.let(::decodeThemeConfig) ?: ThemeConfig(),
      welcomeSlides = root.optJSONArray("welcomeSlides").toList(::decodeWelcomeSlide),
      categories = root.optJSONArray("categories").toList(::decodeCategory),
      banners = root.optJSONArray("banners").toList(::decodeBanner),
      products = root.optJSONArray("products").toList(::decodeProduct),
      reviews = root.optJSONArray("reviews").toList(::decodeReview),
      orders = root.optJSONArray("orders").toList(::decodeOrder),
      customers = root.optJSONArray("customers").toList(::decodeCustomer),
      sellers = root.optJSONArray("sellers").toList(::decodeSeller),
      adminStaff = root.optJSONArray("adminStaff").toList(::decodeAdminStaff),
      notifications = root.optJSONArray("notifications").toList(::decodeNotification),
      auditLogs = root.optJSONArray("auditLogs").toList(::decodeAuditLog),
      courierCompanies = root.optJSONArray("courierCompanies").toList(::decodeCourier),
      advertisementSettings = adSettings,
      promotionCampaigns = AdJsonCodec.decodeCampaignsArray(root.optJSONArray("promotionCampaigns")),
      promotionPayments = AdJsonCodec.decodePaymentsArray(root.optJSONArray("promotionPayments")),
      promotionAnalytics = AdJsonCodec.decodeAnalyticsArray(root.optJSONArray("promotionAnalytics")),
      supportChats = root.optJSONArray("supportChats").toList(::decodeSupportChat),
      appUpdateInfo = root.optJSONObject("appUpdateInfo")?.let(::decodeAppUpdateInfo) ?: AppUpdateInfo(),
      payoutRules = root.optJSONObject("payoutRules")?.let(::decodePayoutRules) ?: PayoutRulesConfig(),
      payoutHistory = root.optJSONArray("payoutHistory").toList(::decodePayoutHistory),
    )
  }

  fun encodeOrdersArray(orders: List<Order>): String = JSONArray(orders.map(::encodeOrder)).toString(2)
  fun encodeProductsArray(products: List<Product>): String = JSONArray(products.map(::encodeProduct)).toString(2)
  fun encodeBannersArray(banners: List<HeroBanner>): String = JSONArray(banners.map(::encodeBanner)).toString(2)
  fun encodeSellersArray(sellers: List<SellerAccount>): String = JSONArray(sellers.map(::encodeSeller)).toString(2)

  fun encodeSession(session: SessionData): String =
    JSONObject()
      .apply {
        put("customerPhone", session.customerPhone ?: JSONObject.NULL)
        put("customerGoogleUid", session.customerGoogleUid ?: JSONObject.NULL)
        put("customerToken", session.customerToken ?: JSONObject.NULL)
        put("activeSellerId", session.activeSellerId ?: JSONObject.NULL)
        put("activeAdminId", session.activeAdminId ?: JSONObject.NULL)
        put("appLanguage", session.appLanguage.code)
        put("cartItems", JSONArray(session.cartItems.map(::encodeCartItem)))
        put("guestClientId", session.guestClientId)
        if (session.pendingUpiOrder != null) {
          put(
            "pendingUpiOrder",
            JSONObject().apply {
              put("orderId", session.pendingUpiOrder.orderId)
              put("amount", session.pendingUpiOrder.amount)
              put("upiId", session.pendingUpiOrder.upiId)
              put("createdAt", session.pendingUpiOrder.createdAt)
            },
          )
        }
      }
      .toString(2)

  fun decodeSession(raw: String): SessionData {
    val root = JSONObject(raw)
    val upiObj = root.optJSONObject("pendingUpiOrder")
    val langCode = root.optString("appLanguage", AppLanguage.EN.code)
    val lang = AppLanguage.entries.firstOrNull { it.code.equals(langCode, ignoreCase = true) } ?: AppLanguage.EN
    return SessionData(
      customerPhone = root.optNullableString("customerPhone"),
      customerGoogleUid = root.optNullableString("customerGoogleUid"),
      customerToken = root.optNullableString("customerToken"),
      activeSellerId = root.optNullableString("activeSellerId"),
      activeAdminId = root.optNullableString("activeAdminId"),
      appLanguage = lang,
      cartItems = root.optJSONArray("cartItems").toList(::decodeCartItem),
      pendingUpiOrder =
        upiObj?.let {
          PendingUpiOrder(
            orderId = it.optString("orderId"),
            amount = it.optDouble("amount", 0.0),
            upiId = it.optString("upiId"),
            createdAt = it.optLong("createdAt", System.currentTimeMillis()),
          )
        },
      guestClientId = root.optString("guestClientId", ""),
    )
  }

  internal fun encodeShopConfig(c: ShopConfig) =
    JSONObject().apply {
      put("shopName", c.shopName)
      put("tagline", c.tagline)
      put("ownerName", c.ownerName)
      put("phone", c.phone)
      put("whatsapp", c.whatsapp)
      put("email", c.email)
      put("address", c.address)
      put("logoUri", c.logoUri)
      put("logoHeightDp", c.logoHeightDp)
      put("logoShape", c.logoShape.name)
      put("logoBorder", c.logoBorder)
      put("showLogoTitle", c.showLogoTitle)
      put("freeDeliveryAbove", c.freeDeliveryAbove)
      put("defaultDeliveryCharge", c.defaultDeliveryCharge)
      put("upiId", c.upiId)
      put("websiteUrl", c.websiteUrl)
      put("shortUrl", c.shortUrl)
      put("fast2SmsApiKey", c.fast2SmsApiKey)
      put("senderPincode", c.senderPincode)
      put("courierApiKey", c.courierApiKey)
      put("defaultCourierId", c.defaultCourierId)
      put("shadowfaxClientId", c.shadowfaxClientId)
      put("shadowfaxApiKey", c.shadowfaxApiKey)
      put("globalSellerVideoEnabled", c.globalSellerVideoEnabled)
      put("aiAssistantName", c.aiAssistantName)
      put("aiAssistantRoleTitle", c.aiAssistantRoleTitle)
      put("hasCustomQuickPrompts", c.hasCustomQuickPrompts)
      put("customQuickPrompts", JSONArray(c.customQuickPrompts.map(::encodeSupportQuickPrompt)))
      put("customerCancelPolicy", c.customerCancelPolicy.name)
      put(
        "paymentGateways",
        JSONObject().apply {
          put("codEnabled", c.paymentGateways.codEnabled)
          put("upiEnabled", c.paymentGateways.upiEnabled)
          put("naviUpiEnabled", c.paymentGateways.naviUpiEnabled)
          put("razorpayEnabled", c.paymentGateways.razorpayEnabled)
          put("razorpayKeyId", c.paymentGateways.razorpayKeyId)
          put("razorpayKeySecret", c.paymentGateways.razorpayKeySecret)
          put("razorpayTestMode", c.paymentGateways.razorpayTestMode)
          put("phonePeEnabled", c.paymentGateways.phonePeEnabled)
          put("cashfreeEnabled", c.paymentGateways.cashfreeEnabled)
          put("whatsappOrderEnabled", c.paymentGateways.whatsappOrderEnabled)
        },
      )
      put(
        "homepageSections",
        JSONObject().apply {
          put("showWelcomeIntro", c.homepageSections.showWelcomeIntro)
          put("welcomeSlideDurationMs", c.homepageSections.welcomeSlideDurationMs)
          put("heroIntervalMs", c.homepageSections.heroIntervalMs)
          put("pureDesignBannerMode", c.homepageSections.pureDesignBannerMode)
          put("showHeroBanner", c.homepageSections.showHeroBanner)
          put("showCategoriesSection", c.homepageSections.showCategoriesSection)
          put("showFeaturedProducts", c.homepageSections.showFeaturedProducts)
          put("showNewArrivals", c.homepageSections.showNewArrivals)
          put("showBestSellers", c.homepageSections.showBestSellers)
          put("showTrustBadges", c.homepageSections.showTrustBadges)
          put("showBestDeals", c.homepageSections.showBestDeals)
          put("showDualPromo", c.homepageSections.showDualPromo)
          put("showTopCategories", c.homepageSections.showTopCategories)
          put("showOwnerBadge", c.homepageSections.showOwnerBadge)
          put("showFeaturedDiscount", c.homepageSections.showFeaturedDiscount)
          put("showReviewsSection", c.homepageSections.showReviewsSection)
          put("showWhyLoveUs", c.homepageSections.showWhyLoveUs)
        },
      )
      put(
        "featuredDiscount",
        JSONObject().apply {
          put("enabled", c.featuredDiscount.enabled)
          put("badge", c.featuredDiscount.badge)
          put("title", c.featuredDiscount.title)
          put("subtitle", c.featuredDiscount.subtitle)
          put("discountPercent", c.featuredDiscount.discountPercent)
          put("bannerUrl", c.featuredDiscount.bannerUrl)
          put("targetCategoryId", c.featuredDiscount.targetCategoryId)
          put("isAnnouncementActive", c.featuredDiscount.isAnnouncementActive)
          put("announcementText", c.featuredDiscount.announcementText)
        },
      )
      put("splashPromo", encodeSplashPromo(c.splashPromo))
      put(
        "onlinePaymentDiscount",
        JSONObject().apply {
          put("enabled", c.onlinePaymentDiscount.enabled)
          put("discountType", c.onlinePaymentDiscount.discountType.name)
          put("discountValue", c.onlinePaymentDiscount.discountValue)
          put("badgeLabel", c.onlinePaymentDiscount.badgeLabel)
          put("promoSubtext", c.onlinePaymentDiscount.promoSubtext)
        },
      )
      put("seasonalEffect", encodeSeasonalEffect(c.seasonalEffect))
      put("occasionId", StoreOccasion.fromWireId(c.seasonalEffect.occasionId).id)
      put("updatedAt", c.updatedAt)
    }

  internal fun encodeSeasonalEffect(s: SeasonalEffectConfig): JSONObject {
    val canonicalOccasion = StoreOccasion.fromWireId(s.occasionId).id
    val clampedFraction = s.overlayOpacity.toDouble().coerceIn(0.0, 1.0)
    return JSONObject().apply {
      put("occasionId", canonicalOccasion)
      put("seasonId", canonicalOccasion)
      put("customMediaUrl", s.customMediaUrl.trim())
      put("customMediaType", s.customMediaType.wireId)
      put("overlayOpacity", clampedFraction)
      put("overlayOpacityScale", s.opacityScale)
      put("applyToHeader", s.applyToHeader)
      put("applyToCategoryStrip", s.applyToCategoryStrip)
      put("updatedAt", s.updatedAt)
    }
  }

  internal fun decodeSeasonalEffect(o: JSONObject, fallbackContainer: JSONObject? = null): SeasonalEffectConfig {
    val containerUpdatedAt = fallbackContainer?.optLong("updatedAt", 0L) ?: 0L
    val rawOccasion =
      o.optString("occasionId")
        .ifBlank { o.optString("seasonId") }
        .ifBlank { o.optString("seasonalOccasionId") }
        .ifBlank { o.optString("id") }
        .ifBlank {
          fallbackContainer?.optString("occasionId")
            ?.ifBlank { fallbackContainer.optString("seasonId") }
            ?.ifBlank { fallbackContainer.optString("seasonalOccasionId") }
            .orEmpty()
        }
    val rawUrl =
      o.optString("customMediaUrl")
        .ifBlank { o.optString("customAnimationUrl") }
        .ifBlank { o.optString("customOccasionUrl") }
        .ifBlank { o.optString("lottieUrl") }
        .ifBlank { o.optString("videoUrl") }
        .ifBlank {
          fallbackContainer?.optString("customMediaUrl")
            ?.ifBlank { fallbackContainer.optString("customAnimationUrl") }
            ?.ifBlank { fallbackContainer.optString("customOccasionUrl") }
            .orEmpty()
        }
        .trim()
    val rawMediaType =
      o.optString("customMediaType")
        .ifBlank { o.optString("mediaType") }
        .ifBlank { fallbackContainer?.optString("customMediaType").orEmpty() }
    val defaultOpacity = SeasonalEffectConfig.DEFAULT_OPACITY.toDouble()
    val rawOpacityDouble =
      when {
        o.has("overlayOpacityScale") -> o.optDouble("overlayOpacityScale", SeasonalEffectConfig.DEFAULT_OPACITY_SCALE.toDouble())
        o.has("overlayOpacity") -> o.optDouble("overlayOpacity", defaultOpacity)
        o.has("opacity") -> o.optDouble("opacity", defaultOpacity)
        o.has("bannerOpacity") -> o.optDouble("bannerOpacity", defaultOpacity)
        fallbackContainer?.has("overlayOpacityScale") == true ->
          fallbackContainer.optDouble("overlayOpacityScale", SeasonalEffectConfig.DEFAULT_OPACITY_SCALE.toDouble())
        fallbackContainer?.has("overlayOpacity") == true ->
          fallbackContainer.optDouble("overlayOpacity", defaultOpacity)
        else -> defaultOpacity
      }
    val normalizedOpacity =
      if (!rawOpacityDouble.isFinite()) defaultOpacity
      else if (rawOpacityDouble > 1.0) rawOpacityDouble / 1000.0
      else rawOpacityDouble
    val rawOpacity = normalizedOpacity.toFloat().coerceIn(0f, 1f)
    val applyHeader =
      when {
        o.has("applyToHeader") -> o.optBoolean("applyToHeader", true)
        fallbackContainer?.has("applyToHeader") == true -> fallbackContainer.optBoolean("applyToHeader", true)
        else -> true
      }
    val applyCategories =
      when {
        o.has("applyToCategoryStrip") -> o.optBoolean("applyToCategoryStrip", true)
        fallbackContainer?.has("applyToCategoryStrip") == true -> fallbackContainer.optBoolean("applyToCategoryStrip", true)
        else -> true
      }
    return SeasonalEffectConfig(
      occasionId = StoreOccasion.fromWireId(rawOccasion).id,
      customMediaUrl = rawUrl,
      customMediaType = SeasonalMediaType.fromWireId(rawMediaType),
      overlayOpacity = rawOpacity,
      applyToHeader = applyHeader,
      applyToCategoryStrip = applyCategories,
      updatedAt = o.optLong("updatedAt", containerUpdatedAt),
    )
  }

  internal fun encodeSplashPromo(s: SplashPromoConfig) =
    JSONObject().apply {
      put("splashEnabled", s.splashEnabled)
      put("useCustomSplashLogo", s.useCustomSplashLogo)
      put("splashLogoUri", s.splashLogoUri)
      put("splashTitle", s.splashTitle)
      put("splashSubtitle", s.splashSubtitle)
      put("splashBgHex", s.splashBgHex)
      put("splashDurationMs", s.splashDurationMs)
      put("openingPromoEnabled", s.openingPromoEnabled)
      put("openingPromoDurationMs", s.openingPromoDurationMs)
      put("openingPromoTitle", s.openingPromoTitle)
      put("openingPromoSubtitle", s.openingPromoSubtitle)
      put("openingPromoBadge", s.openingPromoBadge)
      put("openingPromoImageUri", s.openingPromoImageUri)
      put("openingPromoPureImage", s.openingPromoPureImage)
      put("openingPromoCtaText", s.openingPromoCtaText)
      put("openingPromoLinkType", s.openingPromoLinkType.name)
      put("openingPromoLinkTarget", s.openingPromoLinkTarget)
      put("updatedAt", s.updatedAt)
    }

  internal fun decodeSplashPromo(o: JSONObject): SplashPromoConfig =
    SplashPromoConfig(
      splashEnabled = o.optBoolean("splashEnabled", true),
      useCustomSplashLogo = o.optBoolean("useCustomSplashLogo", false),
      splashLogoUri = o.optString("splashLogoUri", ""),
      splashTitle = o.optString("splashTitle", "A1 AJAB BAZAAR GIFT"),
      splashSubtitle = o.optString("splashSubtitle", "Handcrafted Custom Gifts & Keepsakes"),
      splashBgHex = o.optString("splashBgHex", "#991B1B").ifBlank { "#991B1B" },
      splashDurationMs = o.optLong("splashDurationMs", 2800L).coerceIn(400L, 5000L),
      openingPromoEnabled = o.optBoolean("openingPromoEnabled", true),
      openingPromoDurationMs = o.optLong("openingPromoDurationMs", 2000L).coerceIn(800L, 10000L),
      openingPromoTitle = o.optString("openingPromoTitle", "Mega Festive Gift Offer"),
      openingPromoSubtitle =
        o.optString(
          "openingPromoSubtitle",
          "Up to 45% OFF on Custom Photo Lamps, Mugs & Hampers • Free Delivery above ₹499",
        ),
      openingPromoBadge = o.optString("openingPromoBadge", "OPENING PROMO"),
      openingPromoImageUri = o.optString("openingPromoImageUri", ""),
      openingPromoPureImage = o.optBoolean("openingPromoPureImage", false),
      openingPromoCtaText = o.optString("openingPromoCtaText", ""),
      openingPromoLinkType =
        runCatching { BannerLinkType.valueOf(o.optString("openingPromoLinkType", BannerLinkType.CATEGORY.name)) }
          .getOrDefault(BannerLinkType.CATEGORY),
      openingPromoLinkTarget = o.optString("openingPromoLinkTarget", "all"),
      updatedAt = o.optLong("updatedAt", 0L),
    )

  internal fun encodeAppUpdateInfo(u: AppUpdateInfo) =
    JSONObject().apply {
      put("latestVersionCode", u.latestVersionCode)
      put("latestVersionName", u.latestVersionName)
      put("apkDownloadUrl", u.apkDownloadUrl)
      put("updateTitle", u.updateTitle)
      put("updateMessage", u.updateMessage)
      put("forceUpdate", u.forceUpdate)
      put("updatedAt", u.updatedAt)
    }

  internal fun decodeAppUpdateInfo(o: JSONObject): AppUpdateInfo {
    val rawCode = o.opt("latestVersionCode")
    val parsedCode =
      when (rawCode) {
        is Number -> rawCode.toInt()
        is String -> rawCode.trim().toIntOrNull() ?: 1
        else -> o.optInt("latestVersionCode", 1)
      }
    val rawForce = o.opt("forceUpdate")
    val parsedForce =
      when (rawForce) {
        is Boolean -> rawForce
        is String -> rawForce.equals("true", ignoreCase = true)
        else -> o.optBoolean("forceUpdate", false)
      }
    return AppUpdateInfo(
      latestVersionCode = parsedCode.coerceAtLeast(1),
      latestVersionName = o.optString("latestVersionName", "1.0.0").ifBlank { "1.0.0" },
      apkDownloadUrl = o.optString("apkDownloadUrl", "").trim(),
      updateTitle = o.optString("updateTitle", "New App Update Available").ifBlank { "New App Update Available" },
      updateMessage = o.optString("updateMessage", "").trim(),
      forceUpdate = parsedForce,
      updatedAt = o.optLong("updatedAt", 0L),
    )
  }

  internal fun decodeShopConfig(o: JSONObject): ShopConfig {
    val pg = o.optJSONObject("paymentGateways")
    val hs = o.optJSONObject("homepageSections")
    val fd = o.optJSONObject("featuredDiscount")
    val sp = o.optJSONObject("splashPromo")
    val opd = o.optJSONObject("onlinePaymentDiscount")
    return ShopConfig(
      shopName = o.optString("shopName", "A1 AJAB BAZAAR GIFT"),
      tagline = o.optString("tagline", "Gifts & Decors"),
      ownerName = o.optString("ownerName", "A1 SUVANKAR S"),
      phone = o.optString("phone", "7319406135"),
      whatsapp = o.optString("whatsapp", "7319406135"),
      email = o.optString("email", "ajabbazaargift@gmail.com"),
      address = o.optString("address", "Station Road Gift Arcade, Kolkata, West Bengal 700001"),
      logoUri = o.optString("logoUri", ""),
      logoHeightDp = o.optInt("logoHeightDp", 44),
      logoShape = runCatching { LogoShape.valueOf(o.optString("logoShape")) }.getOrDefault(LogoShape.CIRCLE),
      logoBorder = o.optBoolean("logoBorder", true),
      showLogoTitle = o.optBoolean("showLogoTitle", true),
      freeDeliveryAbove = o.optDouble("freeDeliveryAbove", 499.0),
      defaultDeliveryCharge = o.optDouble("defaultDeliveryCharge", 49.0),
      upiId = o.optString("upiId", "7319406135@nyes"),
      websiteUrl = o.optString("websiteUrl", "https://ajabbazaargift.in"),
      shortUrl = o.optString("shortUrl", "https://ajab.gift/store"),
      fast2SmsApiKey = o.optString("fast2SmsApiKey", ""),
      senderPincode = o.optString("senderPincode", "700001"),
      courierApiKey = o.optString("courierApiKey", ""),
      defaultCourierId = o.optString("defaultCourierId", "c_shadowfax"),
      shadowfaxClientId = o.optString("shadowfaxClientId", ""),
      shadowfaxApiKey = o.optString("shadowfaxApiKey", ""),
      globalSellerVideoEnabled = o.optBoolean("globalSellerVideoEnabled", true),
      aiAssistantName = o.optString("aiAssistantName", "Riya").ifBlank { "Riya" },
      aiAssistantRoleTitle = o.optString("aiAssistantRoleTitle", "Support Desk").ifBlank { "Support Desk" },
      hasCustomQuickPrompts = o.optBoolean("hasCustomQuickPrompts", false),
      customQuickPrompts = o.optJSONArray("customQuickPrompts").toList(::decodeSupportQuickPrompt),
      customerCancelPolicy = runCatching {
        CustomerCancelPolicy.valueOf(o.optString("customerCancelPolicy", CustomerCancelPolicy.PENDING_ONLY.name))
      }.getOrDefault(CustomerCancelPolicy.PENDING_ONLY),
      paymentGateways =
        PaymentGatewayConfig(
          codEnabled = pg?.optBoolean("codEnabled", true) ?: true,
          upiEnabled = pg?.optBoolean("upiEnabled", true) ?: true,
          naviUpiEnabled = pg?.optBoolean("naviUpiEnabled", true) ?: true,
          razorpayEnabled = pg?.optBoolean("razorpayEnabled", true) ?: true,
          razorpayKeyId = pg?.optString("razorpayKeyId", "") ?: "",
          razorpayKeySecret = pg?.optString("razorpayKeySecret", "") ?: "",
          razorpayTestMode = pg?.optBoolean("razorpayTestMode", true) ?: true,
          phonePeEnabled = pg?.optBoolean("phonePeEnabled", true) ?: true,
          cashfreeEnabled = pg?.optBoolean("cashfreeEnabled", true) ?: true,
          whatsappOrderEnabled = pg?.optBoolean("whatsappOrderEnabled", true) ?: true,
        ),
      homepageSections =
        HomepageSectionsConfig(
          showWelcomeIntro = hs?.optBoolean("showWelcomeIntro", true) ?: true,
          welcomeSlideDurationMs = hs?.optLong("welcomeSlideDurationMs", 2500L) ?: 2500L,
          heroIntervalMs = hs?.optLong("heroIntervalMs", 4000L) ?: 4000L,
          pureDesignBannerMode = hs?.optBoolean("pureDesignBannerMode", false) ?: false,
          showHeroBanner = hs?.optBoolean("showHeroBanner", true) ?: true,
          showCategoriesSection = hs?.optBoolean("showCategoriesSection", true) ?: true,
          showFeaturedProducts = hs?.optBoolean("showFeaturedProducts", true) ?: true,
          showNewArrivals = hs?.optBoolean("showNewArrivals", true) ?: true,
          showBestSellers = hs?.optBoolean("showBestSellers", true) ?: true,
          showTrustBadges = hs?.optBoolean("showTrustBadges", true) ?: true,
          showBestDeals = hs?.optBoolean("showBestDeals", true) ?: true,
          showDualPromo = hs?.optBoolean("showDualPromo", true) ?: true,
          showTopCategories = hs?.optBoolean("showTopCategories", true) ?: true,
          showOwnerBadge = hs?.optBoolean("showOwnerBadge", true) ?: true,
          showFeaturedDiscount = hs?.optBoolean("showFeaturedDiscount", true) ?: true,
          showReviewsSection = hs?.optBoolean("showReviewsSection", true) ?: true,
          showWhyLoveUs = hs?.optBoolean("showWhyLoveUs", true) ?: true,
        ),
      featuredDiscount =
        FeaturedDiscountConfig(
          enabled = fd?.optBoolean("enabled", true) ?: true,
          badge = fd?.optString("badge", "MEGA FESTIVAL OFFER") ?: "MEGA FESTIVAL OFFER",
          title = fd?.optString("title", "Up to 45% OFF on Custom Photo & Sublimation Gifts") ?: "Up to 45% OFF on Custom Photo & Sublimation Gifts",
          subtitle = fd?.optString("subtitle", "Free shipping above ₹499 • Same-day dispatch") ?: "Free shipping above ₹499 • Same-day dispatch",
          discountPercent = fd?.optInt("discountPercent", 45) ?: 45,
          bannerUrl = fd?.optString("bannerUrl", "") ?: "",
          targetCategoryId = fd?.optString("targetCategoryId", "cat_sublimation") ?: "cat_sublimation",
          isAnnouncementActive = fd?.optBoolean("isAnnouncementActive", true) ?: true,
          announcementText = fd?.optString("announcementText", "Festive Offer: Free Delivery above ₹499 • Custom Photo Mockup on WhatsApp!") ?: "Festive Offer: Free Delivery above ₹499 • Custom Photo Mockup on WhatsApp!",
        ),
      splashPromo = sp?.let(::decodeSplashPromo) ?: SplashPromoConfig(),
      onlinePaymentDiscount =
        OnlinePaymentDiscountConfig(
          enabled = opd?.optBoolean("enabled", true) ?: true,
          discountType = runCatching {
            OnlineDiscountType.valueOf(opd?.optString("discountType", OnlineDiscountType.PERCENTAGE.name) ?: OnlineDiscountType.PERCENTAGE.name)
          }.getOrDefault(OnlineDiscountType.PERCENTAGE),
          discountValue = (opd?.optDouble("discountValue", 20.0) ?: 20.0).coerceAtLeast(0.0),
          badgeLabel = opd?.optString("badgeLabel", "20% OFF ON ONLINE PAY") ?: "20% OFF ON ONLINE PAY",
          promoSubtext = opd?.optString("promoSubtext", "Extra instant savings on UPI, GPay, PhonePe, Navi & Online Cards")
            ?: "Extra instant savings on UPI, GPay, PhonePe, Navi & Online Cards",
        ),
      seasonalEffect = run {
        val seObj = o.optJSONObject("seasonalEffect")
        val flatOccasion =
          o.optString("occasionId")
            .ifBlank { o.optString("seasonId") }
            .ifBlank { o.optString("seasonalOccasionId") }
        when {
          seObj != null -> decodeSeasonalEffect(seObj, fallbackContainer = o)
          flatOccasion.isNotBlank() || o.has("customMediaUrl") || o.has("customAnimationUrl") ->
            decodeSeasonalEffect(o, fallbackContainer = o)
          else -> SeasonalEffectConfig()
        }
      },
      updatedAt = o.optLong("updatedAt", 0L),
    )
  }

  internal fun encodeSupportQuickPrompt(q: SupportQuickPrompt) =
    JSONObject().apply {
      put("id", q.id)
      put("role", q.role)
      put("chipLabelEn", q.chipLabelEn)
      put("chipLabelBn", q.chipLabelBn)
      put("promptEn", q.promptEn)
      put("promptBn", q.promptBn)
      put("isEnabled", q.isEnabled)
    }

  internal fun decodeSupportQuickPrompt(o: JSONObject) =
    SupportQuickPrompt(
      id = o.optString("id").ifBlank { "qp_${System.currentTimeMillis()}" },
      role = o.optString("role", "CUSTOMER_SUPPORT").ifBlank { "CUSTOMER_SUPPORT" },
      chipLabelEn = o.optString("chipLabelEn"),
      chipLabelBn = o.optString("chipLabelBn"),
      promptEn = o.optString("promptEn"),
      promptBn = o.optString("promptBn"),
      isEnabled = o.optBoolean("isEnabled", true),
    )

  internal fun encodeThemeConfig(t: ThemeConfig) =
    JSONObject().apply {
      val resolved = t.resolvedAppTheme()
      put("activeTheme", resolved.id)
      put("presetName", resolved.displayName)
      put("primaryHex", resolved.primaryHex)
      put("gradientStartHex", resolved.gradientStartHex)
      put("gradientEndHex", resolved.gradientEndHex)
      put("accentHex", resolved.accentHex)
      put("lightTintHex", resolved.lightTintHex)
      put("secondaryHex", resolved.badgeCtaHex)
      put("buttonHex", resolved.shopNowHex)
      put("backgroundHex", "#F8FAFC")
      put("textHex", "#1C1917")
      put("updatedAt", t.updatedAt)
      put("updatedBy", t.updatedBy)
    }

  internal fun decodeThemeConfig(o: JSONObject): ThemeConfig {
    val rawTheme =
      o.optString("activeTheme")
        .ifBlank { o.optString("activeThemeId") }
        .ifBlank { o.optString("themeId") }
        .ifBlank { o.optString("presetName") }
    val resolved = com.example.ui.theme.AppColorTheme.fromId(rawTheme)
    val rawUpdatedAt =
      when (val ts = o.opt("updatedAt")) {
        is Number -> ts.toLong()
        is JSONObject -> ts.optLong("seconds", 0L) * 1000L
        else -> 0L
      }
    return ThemeConfig.fromAppTheme(
      theme = resolved,
      updatedAt = rawUpdatedAt,
      updatedBy = o.optString("updatedBy", ""),
    )
  }

  internal fun encodeWelcomeSlide(s: WelcomeSlide) =
    JSONObject().apply {
      put("id", s.id)
      put("title", s.title)
      put("subtitle", s.subtitle)
      put("badge", s.badge)
      put("imageResName", s.imageResName)
      put("imageUri", s.imageUri)
      put("bgHex", s.bgHex)
      put("isEnabled", s.isEnabled)
      put("pureImageMode", s.pureImageMode)
      put("ctaText", s.ctaText)
      put("targetCategoryId", s.targetCategoryId)
      put("sortOrder", s.sortOrder)
    }

  internal fun decodeWelcomeSlide(o: JSONObject) =
    WelcomeSlide(
      id = o.optString("id"),
      title = o.optString("title"),
      subtitle = o.optString("subtitle"),
      badge = o.optString("badge"),
      imageResName = o.optString("imageResName"),
      imageUri = o.optString("imageUri"),
      bgHex = o.optString("bgHex", "#991B1B"),
      isEnabled = o.optBoolean("isEnabled", true),
      pureImageMode = o.optBoolean("pureImageMode", false),
      ctaText = o.optString("ctaText"),
      targetCategoryId = o.optString("targetCategoryId"),
      sortOrder = o.optInt("sortOrder", 0),
    )

  internal fun encodeCategory(c: CategoryItem) =
    JSONObject().apply {
      put("id", c.id)
      put("name", c.name)
      put("iconName", c.iconName)
      put("imageResName", c.imageResName)
      put("imageUri", c.imageUri)
      put("bannerImageUri", c.bannerImageUri)
      put("bannerTitle", c.bannerTitle)
      put("bannerSubtitle", c.bannerSubtitle)
      put("badge", c.badge)
      put("tagline", c.tagline)
      put("isEnabled", c.isEnabled)
      put("sortOrder", c.sortOrder)
    }

  internal fun decodeCategory(o: JSONObject) =
    CategoryItem(
      id = o.optString("id"),
      name = o.optString("name"),
      iconName = o.optString("iconName"),
      imageResName = o.optString("imageResName"),
      imageUri = o.optString("imageUri"),
      bannerImageUri = o.optString("bannerImageUri"),
      bannerTitle = o.optString("bannerTitle"),
      bannerSubtitle = o.optString("bannerSubtitle"),
      badge = o.optString("badge"),
      tagline = o.optString("tagline"),
      isEnabled = o.optBoolean("isEnabled", true),
      sortOrder = o.optInt("sortOrder", 0),
    )

  internal fun encodeBanner(b: HeroBanner) =
    JSONObject().apply {
      put("id", b.id)
      put("title", b.title)
      put("subtitle", b.subtitle)
      put("badgeText", b.badgeText)
      put("mediaType", b.mediaType.name)
      put("imageResName", b.imageResName)
      put("mediaUri", b.mediaUri)
      put("linkType", b.linkType.name)
      put("linkTarget", b.linkTarget)
      put("sortOrder", b.sortOrder)
      put("isActive", b.isActive)
      put("sellerId", b.sellerId)
      put("sellerName", b.sellerName)
      put("productId", b.productId)
      put("productTitle", b.productTitle)
      put("productPrice", b.productPrice)
      put("productImage", b.productImage)
      put("updatedAt", b.updatedAt)
    }

  internal fun decodeBanner(o: JSONObject): HeroBanner {
    val linkType = runCatching { BannerLinkType.valueOf(o.optString("linkType")) }.getOrDefault(BannerLinkType.CATEGORY)
    val linkTarget = o.optString("linkTarget", "all")
    return HeroBanner(
      id = o.optString("id"),
      title = o.optString("title"),
      subtitle = o.optString("subtitle"),
      badgeText = o.optString("badgeText"),
      mediaType = runCatching { BannerMediaType.valueOf(o.optString("mediaType")) }.getOrDefault(BannerMediaType.IMAGE),
      imageResName = o.optString("imageResName"),
      mediaUri = o.optString("mediaUri"),
      linkType = linkType,
      linkTarget = linkTarget,
      sortOrder = o.optInt("sortOrder", 0),
      isActive = o.optBoolean("isActive", true),
      sellerId = o.optString("sellerId"),
      sellerName = o.optString("sellerName"),
      productId = o.optString("productId").ifBlank { if (linkType == BannerLinkType.PRODUCT) linkTarget else "" },
      productTitle = o.optString("productTitle"),
      productPrice = o.optDouble("productPrice", 0.0),
      productImage = o.optString("productImage"),
      updatedAt = o.optLong("updatedAt", 0L),
    )
  }

  internal fun encodeProduct(p: Product) =
    JSONObject().apply {
      put("id", p.id)
      put("name", p.name)
      put("subtitle", p.subtitle)
      put("description", p.description)
      put("categoryId", p.categoryId)
      put("sellerId", p.sellerId)
      put("sellerName", p.sellerName)
      put("price", p.price)
      put("mrp", p.mrp)
      put("stock", p.stock)
      put("tags", JSONArray(p.tags))
      put("isFeatured", p.isFeatured)
      put("isNewArrival", p.isNewArrival)
      put("isBestSeller", p.isBestSeller)
      put("isMegaDeal", p.isMegaDeal)
      put("isOnSale", p.isOnSale)
      put("isEnabled", p.isEnabled)
      put("isCustomizable", p.isCustomizable)
      put("allowPhotoUpload", p.allowPhotoUpload)
      put("customBadge", p.customBadge)
      put("customMessagePlaceholder", p.customMessagePlaceholder)
      put("deliveryRule", p.deliveryRule.name)
      put("customDeliveryCharge", p.customDeliveryCharge)
      put("paymentMode", p.paymentMode.name)
      put("allowedPaymentMethods", JSONArray(p.allowedPaymentMethods.toList()))
      put("imageResNames", JSONArray(p.imageResNames))
      put("imageUris", JSONArray(p.imageUris))
      put("videoUrl", p.videoUrl)
      put("videoThumbnailUri", p.videoThumbnailUri)
      put("weightGrams", p.weightGrams)
      put("weightUnit", p.weightUnit)
      put("lengthCm", p.lengthCm)
      put("widthCm", p.widthCm)
      put("heightCm", p.heightCm)
      put("packageType", p.packageType.name)
      put("ratingAvg", p.ratingAvg)
      put("ratingCount", p.ratingCount)
      put("createdAt", p.createdAt)
      put("approvalStatus", p.approvalStatus.name)
      put(
        "status",
        when (p.approvalStatus) {
          ProductApprovalStatus.PENDING_REVIEW -> "pending_review"
          ProductApprovalStatus.APPROVED -> "approved"
          ProductApprovalStatus.REJECTED -> "rejected"
        },
      )
      put("rejectionReason", p.rejectionReason)
      put("submittedAt", p.submittedAt)
      put("reviewedAt", p.reviewedAt)
      put("updatedAt", p.updatedAt)
    }

  internal fun decodeProduct(o: JSONObject): Product {
    val sellerId = o.optString("sellerId", "owner")
    val isEnabled = o.optBoolean("isEnabled", true)
    val rawStatus = o.optString("approvalStatus").ifBlank { o.optString("status") }.trim().uppercase()
    val resolvedApproval =
      when (rawStatus) {
        "PENDING_REVIEW", "PENDING", "PENDINGREVIEW", "IN_REVIEW", "REVIEW" -> ProductApprovalStatus.PENDING_REVIEW
        "REJECTED", "DECLINED" -> ProductApprovalStatus.REJECTED
        "APPROVED", "LIVE", "ACTIVE" -> ProductApprovalStatus.APPROVED
        else -> {
          if (!isEnabled && sellerId.isNotBlank() && sellerId != "owner") {
            ProductApprovalStatus.PENDING_REVIEW
          } else {
            ProductApprovalStatus.APPROVED
          }
        }
      }
    return Product(
      id = o.optString("id"),
      name = o.optString("name"),
      subtitle = o.optString("subtitle"),
      description = o.optString("description"),
      categoryId = o.optString("categoryId"),
      sellerId = sellerId,
      sellerName = o.optString("sellerName", "A1 AJAB BAZAAR GIFT"),
      price = o.optDouble("price", 0.0),
      mrp = o.optDouble("mrp", 0.0),
      stock = o.optInt("stock", 10),
      tags = o.optJSONArray("tags").toStringList(),
      isFeatured = o.optBoolean("isFeatured", true),
      isNewArrival = o.optBoolean("isNewArrival", false),
      isBestSeller = o.optBoolean("isBestSeller", false),
      isMegaDeal = o.optBoolean("isMegaDeal", false),
      isOnSale = o.optBoolean("isOnSale", false),
      isEnabled = isEnabled,
      isCustomizable = o.optBoolean("isCustomizable", false),
      allowPhotoUpload = o.optBoolean("allowPhotoUpload", false),
      customBadge = o.optString("customBadge"),
      customMessagePlaceholder = o.optString("customMessagePlaceholder", "e.g., Happy Anniversary Rohan & Priya • 14 Feb"),
      deliveryRule = runCatching { DeliveryRule.valueOf(o.optString("deliveryRule")) }.getOrDefault(DeliveryRule.DEFAULT),
      customDeliveryCharge = o.optDouble("customDeliveryCharge", 0.0),
      paymentMode = runCatching { ProductPaymentMode.valueOf(o.optString("paymentMode")) }.getOrDefault(ProductPaymentMode.ALL),
      allowedPaymentMethods = o.optJSONArray("allowedPaymentMethods").toStringList().ifEmpty { listOf("cod", "upi", "whatsapp") }.toSet(),
      imageResNames = o.optJSONArray("imageResNames").toStringList(),
      imageUris = o.optJSONArray("imageUris").toStringList(),
      videoUrl = o.optString("videoUrl"),
      videoThumbnailUri = o.optString("videoThumbnailUri"),
      weightGrams = o.optInt("weightGrams", 350),
      weightUnit = o.optString("weightUnit", "gm").ifBlank { "gm" },
      lengthCm = o.optInt("lengthCm", 20),
      widthCm = o.optInt("widthCm", 15),
      heightCm = o.optInt("heightCm", 10),
      packageType = runCatching { PackageType.valueOf(o.optString("packageType")) }.getOrDefault(PackageType.BOX),
      ratingAvg = o.optDouble("ratingAvg", 4.7),
      ratingCount = o.optInt("ratingCount", 12),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
      approvalStatus = resolvedApproval,
      rejectionReason = o.optString("rejectionReason"),
      submittedAt = o.optLong("submittedAt", 0L),
      reviewedAt = o.optLong("reviewedAt", 0L),
      updatedAt = o.optLong("updatedAt", 0L),
    )
  }

  internal fun encodeReview(r: ProductReview) =
    JSONObject().apply {
      put("id", r.id)
      put("productId", r.productId)
      put("customerName", r.customerName)
      put("customerPhone", r.customerPhone)
      put("rating", r.rating)
      put("comment", r.comment)
      put("photoUris", JSONArray(r.photoUris))
      put("verifiedPurchase", r.verifiedPurchase)
      put("likesCount", r.likesCount)
      put("likedByPhones", JSONArray(r.likedByPhones))
      put("createdAt", r.createdAt)
    }

  internal fun decodeReview(o: JSONObject) =
    ProductReview(
      id = o.optString("id"),
      productId = o.optString("productId"),
      customerName = o.optString("customerName"),
      customerPhone = o.optString("customerPhone"),
      rating = o.optInt("rating", 5),
      comment = o.optString("comment"),
      photoUris = o.optJSONArray("photoUris").toStringList(),
      verifiedPurchase = o.optBoolean("verifiedPurchase", false),
      likesCount = o.optInt("likesCount", 0),
      likedByPhones = o.optJSONArray("likedByPhones").toStringList(),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  internal fun encodeCartItem(c: CartItem) =
    JSONObject().apply {
      put("id", c.id)
      put("productId", c.productId)
      put("quantity", c.quantity)
      put("customMessage", c.customMessage)
      put("customPhotoUris", JSONArray(c.customPhotoUris))
    }

  internal fun decodeCartItem(o: JSONObject) =
    CartItem(
      id = o.optString("id"),
      productId = o.optString("productId"),
      quantity = o.optInt("quantity", 1),
      customMessage = o.optString("customMessage"),
      customPhotoUris = o.optJSONArray("customPhotoUris").toStringList(),
    )

  internal fun encodeOrderItem(i: OrderItem) =
    JSONObject().apply {
      put("productId", i.productId)
      put("productName", i.productName)
      put("sellerId", i.sellerId)
      put("sellerName", i.sellerName)
      put("quantity", i.quantity)
      put("unitPrice", i.unitPrice)
      put("unitMrp", i.unitMrp)
      put("customMessage", i.customMessage)
      put("customPhotoUris", JSONArray(i.customPhotoUris))
      put("imageResName", i.imageResName)
      put("imageUri", i.imageUri)
    }

  internal fun decodeOrderItem(o: JSONObject) =
    OrderItem(
      productId = o.optString("productId"),
      productName = o.optString("productName"),
      sellerId = o.optString("sellerId", "owner"),
      sellerName = o.optString("sellerName", "A1 AJAB BAZAAR GIFT"),
      quantity = o.optInt("quantity", 1),
      unitPrice = o.optDouble("unitPrice", 0.0),
      unitMrp = o.optDouble("unitMrp", 0.0),
      customMessage = o.optString("customMessage"),
      customPhotoUris = o.optJSONArray("customPhotoUris").toStringList(),
      imageResName = o.optString("imageResName"),
      imageUri = o.optString("imageUri"),
    )

  internal fun encodeOrder(o: Order) =
    JSONObject().apply {
      put("id", o.id)
      put("orderId", o.id)
      put("userId", o.userId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
      put("customerName", o.customerName)
      put("customerPhone", o.customerPhone)
      put("altPhone", o.altPhone)
      put("address", o.address)
      put("city", o.city)
      put("pincode", o.pincode)
      put("notes", o.notes)
      put("items", JSONArray(o.items.map(::encodeOrderItem)))
      val distinctSellers = o.items.map { it.sellerId.trim() }.filter { it.isNotBlank() }.distinct()
      if (distinctSellers.size == 1) {
        val singleSellerItem = o.items.firstOrNull { it.sellerId == distinctSellers.first() }
        put("sellerId", distinctSellers.first())
        if (!singleSellerItem?.sellerName.isNullOrBlank()) {
          put("sellerName", singleSellerItem!!.sellerName)
        }
      }
      put("subtotal", o.subtotal)
      put("mrpTotal", o.mrpTotal)
      put("deliveryFee", o.deliveryFee)
      put("onlineDiscount", o.onlineDiscount)
      put("onlineDiscountLabel", o.onlineDiscountLabel)
      put("totalAmount", o.totalAmount)
      put("orderAmount", o.totalAmount)
      put("paymentMethod", o.paymentMethod.name)
      put("paymentMode", o.paymentModeLabel())
      put("paymentStatus", o.paymentStatus.name)
      put("utrNumber", o.utrNumber)
      put("paymentProofUri", o.paymentProofUri)
      put("status", o.status.name)
      put("cancelReason", o.cancelReason)
      put("cancelLocked", o.cancelLocked)
      put("courierPartner", o.courierPartner)
      put("awbNumber", o.awbNumber)
      put("trackingUrl", o.trackingUrl)
      put("deliveryType", o.deliveryType)
      put("estimatedDays", o.estimatedDays)
      put("packageWeightGrams", o.packageWeightGrams)
      put("packageDimensions", o.packageDimensions)
      put("createdAt", o.createdAt)
      put("deliveredAt", o.deliveredAt)
      put("rtoCharge", o.rtoCharge)
      if (o.platformFeePercent != null) {
        put("platformFeePercent", o.platformFeePercent)
      } else {
        put("platformFeePercent", JSONObject.NULL)
      }
      put("payoutStatus", o.payoutStatus.name)
    }

  internal fun decodeOrder(o: JSONObject): Order {
    val rawStatus = o.optString("status").trim().uppercase()
    val decodedStatus =
      when (rawStatus) {
        "ACCEPTED" -> OrderStatus.CONFIRMED
        "RTO", "RTO_RECEIVED" -> OrderStatus.RTO_RECEIVED
        else -> runCatching { OrderStatus.valueOf(rawStatus) }.getOrDefault(OrderStatus.PENDING)
      }
    val rawOrderId = o.optString("id").ifBlank { o.optString("orderId") }
    val rawTotal =
      if (o.has("totalAmount") && !o.isNull("totalAmount")) o.optDouble("totalAmount", 0.0)
      else o.optDouble("orderAmount", 0.0)
    val rawFeePct =
      if (o.has("platformFeePercent") && !o.isNull("platformFeePercent")) {
        o.optDouble("platformFeePercent", -1.0).takeIf { it >= 0.0 }
      } else null
    val rawPayMethod =
      if (o.has("paymentMethod") && o.optString("paymentMethod").isNotBlank()) {
        runCatching { PaymentMethod.valueOf(o.optString("paymentMethod")) }.getOrDefault(PaymentMethod.COD)
      } else {
        val mode = o.optString("paymentMode").trim().uppercase()
        if (mode == "PREPAID") PaymentMethod.UPI else PaymentMethod.COD
      }
    return Order(
      id = rawOrderId,
      userId = o.optNullableString("userId"),
      customerName = o.optString("customerName"),
      customerPhone = o.optString("customerPhone"),
      altPhone = o.optString("altPhone"),
      address = o.optString("address"),
      city = o.optString("city"),
      pincode = o.optString("pincode"),
      notes = o.optString("notes"),
      items = o.optJSONArray("items").toList(::decodeOrderItem),
      subtotal = o.optDouble("subtotal", rawTotal),
      mrpTotal = o.optDouble("mrpTotal", rawTotal),
      deliveryFee = o.optDouble("deliveryFee", 0.0),
      onlineDiscount = o.optDouble("onlineDiscount", 0.0).coerceAtLeast(0.0),
      onlineDiscountLabel = o.optString("onlineDiscountLabel", ""),
      totalAmount = rawTotal,
      paymentMethod = rawPayMethod,
      paymentStatus = runCatching { PaymentStatus.valueOf(o.optString("paymentStatus")) }.getOrDefault(PaymentStatus.PENDING),
      utrNumber = o.optString("utrNumber"),
      paymentProofUri = o.optString("paymentProofUri"),
      status = decodedStatus,
      cancelReason = o.optString("cancelReason"),
      cancelLocked = o.optBoolean("cancelLocked", false),
      courierPartner = o.optString("courierPartner"),
      awbNumber = o.optString("awbNumber"),
      trackingUrl = o.optString("trackingUrl"),
      deliveryType = o.optString("deliveryType", "Standard"),
      estimatedDays = o.optInt("estimatedDays", 4),
      packageWeightGrams = o.optInt("packageWeightGrams", 350),
      packageDimensions = o.optString("packageDimensions", "20x15x10 cm"),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
      deliveredAt = o.optLong("deliveredAt", 0L),
      rtoCharge = o.optDouble("rtoCharge", 0.0).coerceAtLeast(0.0),
      platformFeePercent = rawFeePct,
      payoutStatus = PayoutStatus.fromWire(o.optString("payoutStatus", "UNPAID")),
    )
  }

  internal fun encodeCustomer(c: CustomerAccount) =
    JSONObject().apply {
      put("phone", c.phone)
      put("name", c.name)
      put("email", c.email)
      put("googleUid", c.googleUid)
      put("googleVerified", c.googleVerified)
      put("phoneVerified", c.phoneVerified)
      put("photoUrl", c.photoUrl)
      put("address", c.address)
      put("city", c.city)
      put("pincode", c.pincode)
      put("wishlistIds", JSONArray(c.wishlistIds))
      put("createdAt", c.createdAt)
    }

  internal fun decodeCustomer(o: JSONObject) =
    CustomerAccount(
      phone = o.optString("phone"),
      name = o.optString("name"),
      email = o.optString("email"),
      googleUid = o.optString("googleUid"),
      googleVerified = o.optBoolean("googleVerified", false),
      phoneVerified = o.optBoolean("phoneVerified", false),
      photoUrl = o.optString("photoUrl"),
      address = o.optString("address"),
      city = o.optString("city"),
      pincode = o.optString("pincode"),
      wishlistIds = o.optJSONArray("wishlistIds").toStringList(),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  internal fun encodeSeller(s: SellerAccount) =
    JSONObject().apply {
      put("id", s.id)
      put("username", s.username)
      put("phone", s.phone)
      put("email", s.email)
      put("pinHash", s.pinHash)
      put("pinSalt", s.pinSalt)
      put("shopName", s.shopName)
      put("ownerName", s.ownerName)
      put("pickupAddress", s.pickupAddress)
      put("bankAccountHolder", s.bankAccountHolder)
      put("bankAccount", s.bankAccount)
      put("ifscCode", s.ifscCode)
      put("upiId", s.upiId)
      put("panNumber", s.panNumber)
      put("aadhaarLast4", s.aadhaarLast4)
      put("status", s.status.name)
      put("commissionPercent", s.commissionPercent)
      put("canAddProductVideos", s.canAddProductVideos)
      put("walletBalance", s.walletBalance)
      put("paidCycles", JSONArray(s.paidCycles))
      put("createdAt", s.createdAt)
      put("updatedAt", s.updatedAt)
    }

  internal fun decodeSeller(o: JSONObject) =
    SellerAccount(
      id = o.optString("id"),
      username = o.optString("username"),
      phone = o.optString("phone"),
      email = o.optString("email"),
      pinHash = o.optString("pinHash"),
      pinSalt = o.optString("pinSalt"),
      shopName = o.optString("shopName"),
      ownerName = o.optString("ownerName"),
      pickupAddress = o.optString("pickupAddress"),
      bankAccountHolder = o.optString("bankAccountHolder"),
      bankAccount = o.optString("bankAccount"),
      ifscCode = o.optString("ifscCode"),
      upiId = o.optString("upiId"),
      panNumber = o.optString("panNumber"),
      aadhaarLast4 = o.optString("aadhaarLast4"),
      status = runCatching { SellerStatus.valueOf(o.optString("status")) }.getOrDefault(SellerStatus.PENDING),
      commissionPercent = o.optDouble("commissionPercent", 10.0),
      canAddProductVideos = o.optBoolean("canAddProductVideos", false),
      walletBalance = o.optDouble("walletBalance", 0.0),
      paidCycles = o.optJSONArray("paidCycles").toStringList(),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
      updatedAt = o.optLong("updatedAt", 0L),
    )

  internal fun encodeAdminStaff(a: AdminStaff) =
    JSONObject().apply {
      put("id", a.id)
      put("username", a.username)
      put("phone", a.phone)
      put("displayName", a.displayName)
      put("role", a.role.name)
      put("pinHash", a.pinHash)
      put("pinSalt", a.pinSalt)
      put("permissions", JSONArray(a.permissions.toList()))
      put("isActive", a.isActive)
      put("createdAt", a.createdAt)
    }

  internal fun decodeAdminStaff(o: JSONObject) =
    AdminStaff(
      id = o.optString("id"),
      username = o.optString("username"),
      phone = o.optString("phone"),
      displayName = o.optString("displayName"),
      role = runCatching { AdminRole.valueOf(o.optString("role")) }.getOrDefault(AdminRole.STAFF),
      pinHash = o.optString("pinHash"),
      pinSalt = o.optString("pinSalt"),
      permissions = o.optJSONArray("permissions").toStringList().toSet(),
      isActive = o.optBoolean("isActive", true),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  internal fun encodeNotification(n: StoreNotification) =
    JSONObject().apply {
      put("id", n.id)
      put("title", n.title)
      put("message", n.message)
      put("timeLabel", n.timeLabel)
      put("isRead", n.isRead)
      put("type", n.type)
      put("audienceType", n.audienceType)
      put("targetId", n.targetId)
      put("targetLabel", n.targetLabel)
      put("senderRole", n.senderRole)
      put("senderName", n.senderName)
      put("createdAt", n.createdAt)
    }

  internal fun decodeNotification(o: JSONObject) =
    StoreNotification(
      id = o.optString("id"),
      title = o.optString("title"),
      message = o.optString("message"),
      timeLabel = o.optString("timeLabel"),
      isRead = o.optBoolean("isRead", false),
      type = o.optString("type", "offer"),
      audienceType = o.optString("audienceType", NotificationAudience.ALL_CUSTOMERS.name).ifBlank { NotificationAudience.ALL_CUSTOMERS.name },
      targetId = o.optString("targetId"),
      targetLabel = o.optString("targetLabel", "All Customers").ifBlank { "All Customers" },
      senderRole = o.optString("senderRole", "SYSTEM").ifBlank { "SYSTEM" },
      senderName = o.optString("senderName", "Store System").ifBlank { "Store System" },
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  internal fun encodeAuditLog(l: SecurityAuditLog) =
    JSONObject().apply {
      put("id", l.id)
      put("actor", l.actor)
      put("action", l.action)
      put("details", l.details)
      put("timestamp", l.timestamp)
    }

  internal fun decodeAuditLog(o: JSONObject) =
    SecurityAuditLog(
      id = o.optString("id"),
      actor = o.optString("actor"),
      action = o.optString("action"),
      details = o.optString("details"),
      timestamp = o.optLong("timestamp", System.currentTimeMillis()),
    )

  internal fun encodeCourier(c: CourierCompany) =
    JSONObject().apply {
      put("id", c.id)
      put("name", c.name)
      put("trackingUrlTemplate", c.trackingUrlTemplate)
      put("badge", c.badge)
      put("phone", c.phone)
      put("websiteUrl", c.websiteUrl)
      put("description", c.description)
      put("isCustom", c.isCustom)
    }

  internal fun decodeCourier(o: JSONObject) =
    CourierCompany(
      id = o.optString("id"),
      name = o.optString("name"),
      trackingUrlTemplate = o.optString("trackingUrlTemplate"),
      badge = o.optString("badge"),
      phone = o.optString("phone"),
      websiteUrl = o.optString("websiteUrl"),
      description = o.optString("description"),
      isCustom = o.optBoolean("isCustom", false),
    )

  internal fun encodeSupportChat(c: SupportChatEntry) =
    JSONObject().apply {
      put("id", c.id)
      put("sessionKey", c.sessionKey)
      put("participantName", c.participantName)
      put("participantPhone", c.participantPhone)
      put("participantRole", c.participantRole)
      put("sellerId", c.sellerId)
      put("isUserMessage", c.isUserMessage)
      put("isVoiceTurn", c.isVoiceTurn)
      put("messageText", c.messageText)
      put("imageUri", c.imageUri)
      put("languageCode", c.languageCode)
      put("createdAt", c.createdAt)
    }

  internal fun decodeSupportChat(o: JSONObject) =
    SupportChatEntry(
      id = o.optString("id"),
      sessionKey = o.optString("sessionKey", "guest"),
      participantName = o.optString("participantName", "Visitor"),
      participantPhone = o.optString("participantPhone"),
      participantRole = o.optString("participantRole", "CUSTOMER"),
      sellerId = o.optString("sellerId"),
      isUserMessage = o.optBoolean("isUserMessage", true),
      isVoiceTurn = o.optBoolean("isVoiceTurn", false),
      messageText = o.optString("messageText"),
      imageUri = o.optString("imageUri"),
      languageCode = o.optString("languageCode", "en"),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  internal fun encodePayoutRules(r: PayoutRulesConfig) =
    JSONObject().apply {
      put("defaultCommissionPercent", r.defaultCommissionPercent)
      put("defaultRtoCharge", r.defaultRtoCharge)
      put("rtoSplitMode", r.rtoSplitMode.wireValue)
      put("holdDaysAfterDelivery", r.holdDaysAfterDelivery)
      put("updatedAt", r.updatedAt)
    }

  internal fun decodePayoutRules(o: JSONObject) =
    PayoutRulesConfig(
      defaultCommissionPercent = o.optDouble("defaultCommissionPercent", 10.0).coerceIn(0.0, 50.0),
      defaultRtoCharge = o.optDouble("defaultRtoCharge", 70.0).coerceAtLeast(0.0),
      rtoSplitMode = RtoSplitMode.fromWire(o.optString("rtoSplitMode", "FULL_SELLER")),
      holdDaysAfterDelivery = o.optInt("holdDaysAfterDelivery", 7).coerceIn(0, 30),
      updatedAt = o.optLong("updatedAt", 0L),
    )

  internal fun encodePayoutHistory(h: PayoutHistoryRecord) =
    JSONObject().apply {
      put("id", h.id)
      put("sellerId", h.sellerId)
      put("sellerName", h.sellerName)
      put("weekLabel", h.weekLabel)
      put("weekStartMs", h.weekStartMs)
      put("weekEndMs", h.weekEndMs)
      put("deliveredCount", h.deliveredCount)
      put("rtoCount", h.rtoCount)
      put("grossSales", h.grossSales)
      put("commissionDeducted", h.commissionDeducted)
      put("rtoDeducted", h.rtoDeducted)
      put("netPaidAmount", h.netPaidAmount)
      put("upiId", h.upiId)
      put("transactionId", h.transactionId)
      put("rtoSplitMode", h.rtoSplitMode.wireValue)
      put("orderIds", JSONArray(h.orderIds))
      put("paidBy", h.paidBy)
      put("paidAt", h.paidAt)
    }

  internal fun decodePayoutHistory(o: JSONObject) =
    PayoutHistoryRecord(
      id = o.optString("id"),
      sellerId = o.optString("sellerId"),
      sellerName = o.optString("sellerName"),
      weekLabel = o.optString("weekLabel"),
      weekStartMs = o.optLong("weekStartMs", 0L),
      weekEndMs = o.optLong("weekEndMs", 0L),
      deliveredCount = o.optInt("deliveredCount", 0),
      rtoCount = o.optInt("rtoCount", 0),
      grossSales = o.optDouble("grossSales", 0.0),
      commissionDeducted = o.optDouble("commissionDeducted", 0.0),
      rtoDeducted = o.optDouble("rtoDeducted", 0.0),
      netPaidAmount = o.optDouble("netPaidAmount", 0.0),
      upiId = o.optString("upiId"),
      transactionId = o.optString("transactionId"),
      rtoSplitMode = RtoSplitMode.fromWire(o.optString("rtoSplitMode", "FULL_SELLER")),
      orderIds = o.optJSONArray("orderIds").toStringList(),
      paidBy = o.optString("paidBy"),
      paidAt = o.optLong("paidAt", System.currentTimeMillis()),
    )

  private fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    val result = ArrayList<T>(length())
    for (i in 0 until length()) {
      optJSONObject(i)?.let { result.add(mapper(it)) }
    }
    return result
  }

  private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    val result = ArrayList<String>(length())
    for (i in 0 until length()) {
      val s = optString(i)
      if (s.isNotBlank()) result.add(s)
    }
    return result
  }

  private fun JSONObject.optNullableString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key).takeIf { it.isNotBlank() }
  }
}
