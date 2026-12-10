package com.example.data.repository

import com.example.data.model.*
import org.json.JSONArray
import org.json.JSONObject

object StoreJsonCodec {

  fun encodeDatabase(db: StoreDatabase): String =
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
      }
      .toString(2)

  fun decodeDatabase(raw: String): StoreDatabase {
    val root = JSONObject(raw)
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
        put("customerToken", session.customerToken ?: JSONObject.NULL)
        put("activeSellerId", session.activeSellerId ?: JSONObject.NULL)
        put("activeAdminId", session.activeAdminId ?: JSONObject.NULL)
        put("cartItems", JSONArray(session.cartItems.map(::encodeCartItem)))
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
    return SessionData(
      customerPhone = root.optNullableString("customerPhone"),
      customerToken = root.optNullableString("customerToken"),
      activeSellerId = root.optNullableString("activeSellerId"),
      activeAdminId = root.optNullableString("activeAdminId"),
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
    )
  }

  private fun encodeShopConfig(c: ShopConfig) =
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
      put("freeDeliveryAbove", c.freeDeliveryAbove)
      put("defaultDeliveryCharge", c.defaultDeliveryCharge)
      put("upiId", c.upiId)
      put("websiteUrl", c.websiteUrl)
      put("fast2SmsApiKey", c.fast2SmsApiKey)
      put("senderPincode", c.senderPincode)
      put("courierApiKey", c.courierApiKey)
      put("globalSellerVideoEnabled", c.globalSellerVideoEnabled)
      put(
        "paymentGateways",
        JSONObject().apply {
          put("codEnabled", c.paymentGateways.codEnabled)
          put("upiEnabled", c.paymentGateways.upiEnabled)
          put("razorpayEnabled", c.paymentGateways.razorpayEnabled)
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
          put("showTrustBadges", c.homepageSections.showTrustBadges)
          put("showBestDeals", c.homepageSections.showBestDeals)
          put("showDualPromo", c.homepageSections.showDualPromo)
          put("showTopCategories", c.homepageSections.showTopCategories)
          put("showOwnerBadge", c.homepageSections.showOwnerBadge)
          put("showFeaturedDiscount", c.homepageSections.showFeaturedDiscount)
          put("showWhyLoveUs", c.homepageSections.showWhyLoveUs)
        },
      )
      put(
        "featuredDiscount",
        JSONObject().apply {
          put("badge", c.featuredDiscount.badge)
          put("title", c.featuredDiscount.title)
          put("subtitle", c.featuredDiscount.subtitle)
          put("discountPercent", c.featuredDiscount.discountPercent)
          put("targetCategoryId", c.featuredDiscount.targetCategoryId)
        },
      )
    }

  private fun decodeShopConfig(o: JSONObject): ShopConfig {
    val pg = o.optJSONObject("paymentGateways")
    val hs = o.optJSONObject("homepageSections")
    val fd = o.optJSONObject("featuredDiscount")
    return ShopConfig(
      shopName = o.optString("shopName", "A1 AJAB BAZAAR GIFT"),
      tagline = o.optString("tagline", "Gifts & Decors"),
      ownerName = o.optString("ownerName", "A1 SUVANKAR S"),
      phone = o.optString("phone", "7319406135"),
      whatsapp = o.optString("whatsapp", "7319406135"),
      email = o.optString("email", "ajabbazaargift@gmail.com"),
      address = o.optString("address", "Station Road Gift Arcade, Kolkata, West Bengal 700001"),
      logoUri = o.optString("logoUri", ""),
      logoHeightDp = o.optInt("logoHeightDp", 38),
      logoShape = runCatching { LogoShape.valueOf(o.optString("logoShape")) }.getOrDefault(LogoShape.CIRCLE),
      logoBorder = o.optBoolean("logoBorder", true),
      freeDeliveryAbove = o.optDouble("freeDeliveryAbove", 499.0),
      defaultDeliveryCharge = o.optDouble("defaultDeliveryCharge", 49.0),
      upiId = o.optString("upiId", "7319406135@nyes"),
      websiteUrl = o.optString("websiteUrl", "https://ajabbazaargift.in"),
      fast2SmsApiKey = o.optString("fast2SmsApiKey", ""),
      senderPincode = o.optString("senderPincode", "700001"),
      courierApiKey = o.optString("courierApiKey", ""),
      globalSellerVideoEnabled = o.optBoolean("globalSellerVideoEnabled", true),
      paymentGateways =
        PaymentGatewayConfig(
          codEnabled = pg?.optBoolean("codEnabled", true) ?: true,
          upiEnabled = pg?.optBoolean("upiEnabled", true) ?: true,
          razorpayEnabled = pg?.optBoolean("razorpayEnabled", true) ?: true,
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
          showTrustBadges = hs?.optBoolean("showTrustBadges", true) ?: true,
          showBestDeals = hs?.optBoolean("showBestDeals", true) ?: true,
          showDualPromo = hs?.optBoolean("showDualPromo", true) ?: true,
          showTopCategories = hs?.optBoolean("showTopCategories", true) ?: true,
          showOwnerBadge = hs?.optBoolean("showOwnerBadge", true) ?: true,
          showFeaturedDiscount = hs?.optBoolean("showFeaturedDiscount", true) ?: true,
          showWhyLoveUs = hs?.optBoolean("showWhyLoveUs", true) ?: true,
        ),
      featuredDiscount =
        FeaturedDiscountConfig(
          badge = fd?.optString("badge", "MEGA FESTIVAL OFFER") ?: "MEGA FESTIVAL OFFER",
          title = fd?.optString("title", "Up to 45% OFF on Custom Photo & Sublimation Gifts") ?: "Up to 45% OFF on Custom Photo & Sublimation Gifts",
          subtitle = fd?.optString("subtitle", "Free shipping above ₹499 • Same-day dispatch") ?: "Free shipping above ₹499 • Same-day dispatch",
          discountPercent = fd?.optInt("discountPercent", 45) ?: 45,
          targetCategoryId = fd?.optString("targetCategoryId", "cat_sublimation") ?: "cat_sublimation",
        ),
    )
  }

  private fun encodeThemeConfig(t: ThemeConfig) =
    JSONObject().apply {
      put("presetName", t.presetName)
      put("primaryHex", t.primaryHex)
      put("secondaryHex", t.secondaryHex)
      put("buttonHex", t.buttonHex)
      put("backgroundHex", t.backgroundHex)
      put("textHex", t.textHex)
    }

  private fun decodeThemeConfig(o: JSONObject) =
    ThemeConfig(
      presetName = o.optString("presetName", "Crimson Festive"),
      primaryHex = o.optString("primaryHex", "#B91C1C"),
      secondaryHex = o.optString("secondaryHex", "#F59E0B"),
      buttonHex = o.optString("buttonHex", "#E11D48"),
      backgroundHex = o.optString("backgroundHex", "#FFFBF7"),
      textHex = o.optString("textHex", "#1C1917"),
    )

  private fun encodeWelcomeSlide(s: WelcomeSlide) =
    JSONObject().apply {
      put("id", s.id)
      put("title", s.title)
      put("subtitle", s.subtitle)
      put("badge", s.badge)
      put("imageResName", s.imageResName)
      put("imageUri", s.imageUri)
      put("bgHex", s.bgHex)
    }

  private fun decodeWelcomeSlide(o: JSONObject) =
    WelcomeSlide(
      id = o.optString("id"),
      title = o.optString("title"),
      subtitle = o.optString("subtitle"),
      badge = o.optString("badge"),
      imageResName = o.optString("imageResName"),
      imageUri = o.optString("imageUri"),
      bgHex = o.optString("bgHex", "#991B1B"),
    )

  private fun encodeCategory(c: CategoryItem) =
    JSONObject().apply {
      put("id", c.id)
      put("name", c.name)
      put("iconName", c.iconName)
      put("imageResName", c.imageResName)
      put("imageUri", c.imageUri)
      put("bannerTitle", c.bannerTitle)
      put("bannerSubtitle", c.bannerSubtitle)
      put("sortOrder", c.sortOrder)
    }

  private fun decodeCategory(o: JSONObject) =
    CategoryItem(
      id = o.optString("id"),
      name = o.optString("name"),
      iconName = o.optString("iconName"),
      imageResName = o.optString("imageResName"),
      imageUri = o.optString("imageUri"),
      bannerTitle = o.optString("bannerTitle"),
      bannerSubtitle = o.optString("bannerSubtitle"),
      sortOrder = o.optInt("sortOrder", 0),
    )

  private fun encodeBanner(b: HeroBanner) =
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
    }

  private fun decodeBanner(o: JSONObject) =
    HeroBanner(
      id = o.optString("id"),
      title = o.optString("title"),
      subtitle = o.optString("subtitle"),
      badgeText = o.optString("badgeText"),
      mediaType = runCatching { BannerMediaType.valueOf(o.optString("mediaType")) }.getOrDefault(BannerMediaType.IMAGE),
      imageResName = o.optString("imageResName"),
      mediaUri = o.optString("mediaUri"),
      linkType = runCatching { BannerLinkType.valueOf(o.optString("linkType")) }.getOrDefault(BannerLinkType.CATEGORY),
      linkTarget = o.optString("linkTarget", "all"),
      sortOrder = o.optInt("sortOrder", 0),
    )

  private fun encodeProduct(p: Product) =
    JSONObject().apply {
      put("id", p.id)
      put("name", p.name)
      put("description", p.description)
      put("categoryId", p.categoryId)
      put("sellerId", p.sellerId)
      put("sellerName", p.sellerName)
      put("price", p.price)
      put("mrp", p.mrp)
      put("stock", p.stock)
      put("isBestSeller", p.isBestSeller)
      put("isMegaDeal", p.isMegaDeal)
      put("isCustomizable", p.isCustomizable)
      put("allowPhotoUpload", p.allowPhotoUpload)
      put("deliveryRule", p.deliveryRule.name)
      put("customDeliveryCharge", p.customDeliveryCharge)
      put("paymentMode", p.paymentMode.name)
      put("imageResNames", JSONArray(p.imageResNames))
      put("imageUris", JSONArray(p.imageUris))
      put("videoUrl", p.videoUrl)
      put("weightGrams", p.weightGrams)
      put("lengthCm", p.lengthCm)
      put("widthCm", p.widthCm)
      put("heightCm", p.heightCm)
      put("packageType", p.packageType.name)
      put("ratingAvg", p.ratingAvg)
      put("ratingCount", p.ratingCount)
      put("createdAt", p.createdAt)
    }

  private fun decodeProduct(o: JSONObject) =
    Product(
      id = o.optString("id"),
      name = o.optString("name"),
      description = o.optString("description"),
      categoryId = o.optString("categoryId"),
      sellerId = o.optString("sellerId", "owner"),
      sellerName = o.optString("sellerName", "A1 AJAB BAZAAR GIFT"),
      price = o.optDouble("price", 0.0),
      mrp = o.optDouble("mrp", 0.0),
      stock = o.optInt("stock", 10),
      isBestSeller = o.optBoolean("isBestSeller", false),
      isMegaDeal = o.optBoolean("isMegaDeal", false),
      isCustomizable = o.optBoolean("isCustomizable", false),
      allowPhotoUpload = o.optBoolean("allowPhotoUpload", false),
      deliveryRule = runCatching { DeliveryRule.valueOf(o.optString("deliveryRule")) }.getOrDefault(DeliveryRule.DEFAULT),
      customDeliveryCharge = o.optDouble("customDeliveryCharge", 0.0),
      paymentMode = runCatching { ProductPaymentMode.valueOf(o.optString("paymentMode")) }.getOrDefault(ProductPaymentMode.ALL),
      imageResNames = o.optJSONArray("imageResNames").toStringList(),
      imageUris = o.optJSONArray("imageUris").toStringList(),
      videoUrl = o.optString("videoUrl"),
      weightGrams = o.optInt("weightGrams", 350),
      lengthCm = o.optInt("lengthCm", 20),
      widthCm = o.optInt("widthCm", 15),
      heightCm = o.optInt("heightCm", 10),
      packageType = runCatching { PackageType.valueOf(o.optString("packageType")) }.getOrDefault(PackageType.BOX),
      ratingAvg = o.optDouble("ratingAvg", 4.7),
      ratingCount = o.optInt("ratingCount", 12),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  private fun encodeReview(r: ProductReview) =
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

  private fun decodeReview(o: JSONObject) =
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

  private fun encodeCartItem(c: CartItem) =
    JSONObject().apply {
      put("id", c.id)
      put("productId", c.productId)
      put("quantity", c.quantity)
      put("customMessage", c.customMessage)
      put("customPhotoUris", JSONArray(c.customPhotoUris))
    }

  private fun decodeCartItem(o: JSONObject) =
    CartItem(
      id = o.optString("id"),
      productId = o.optString("productId"),
      quantity = o.optInt("quantity", 1),
      customMessage = o.optString("customMessage"),
      customPhotoUris = o.optJSONArray("customPhotoUris").toStringList(),
    )

  private fun encodeOrderItem(i: OrderItem) =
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

  private fun decodeOrderItem(o: JSONObject) =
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

  private fun encodeOrder(o: Order) =
    JSONObject().apply {
      put("id", o.id)
      put("customerName", o.customerName)
      put("customerPhone", o.customerPhone)
      put("altPhone", o.altPhone)
      put("address", o.address)
      put("city", o.city)
      put("pincode", o.pincode)
      put("notes", o.notes)
      put("items", JSONArray(o.items.map(::encodeOrderItem)))
      put("subtotal", o.subtotal)
      put("mrpTotal", o.mrpTotal)
      put("deliveryFee", o.deliveryFee)
      put("totalAmount", o.totalAmount)
      put("paymentMethod", o.paymentMethod.name)
      put("paymentStatus", o.paymentStatus.name)
      put("utrNumber", o.utrNumber)
      put("status", o.status.name)
      put("cancelReason", o.cancelReason)
      put("courierPartner", o.courierPartner)
      put("awbNumber", o.awbNumber)
      put("trackingUrl", o.trackingUrl)
      put("createdAt", o.createdAt)
    }

  private fun decodeOrder(o: JSONObject) =
    Order(
      id = o.optString("id"),
      customerName = o.optString("customerName"),
      customerPhone = o.optString("customerPhone"),
      altPhone = o.optString("altPhone"),
      address = o.optString("address"),
      city = o.optString("city"),
      pincode = o.optString("pincode"),
      notes = o.optString("notes"),
      items = o.optJSONArray("items").toList(::decodeOrderItem),
      subtotal = o.optDouble("subtotal", 0.0),
      mrpTotal = o.optDouble("mrpTotal", 0.0),
      deliveryFee = o.optDouble("deliveryFee", 0.0),
      totalAmount = o.optDouble("totalAmount", 0.0),
      paymentMethod = runCatching { PaymentMethod.valueOf(o.optString("paymentMethod")) }.getOrDefault(PaymentMethod.COD),
      paymentStatus = runCatching { PaymentStatus.valueOf(o.optString("paymentStatus")) }.getOrDefault(PaymentStatus.PENDING),
      utrNumber = o.optString("utrNumber"),
      status = runCatching { OrderStatus.valueOf(o.optString("status")) }.getOrDefault(OrderStatus.PENDING),
      cancelReason = o.optString("cancelReason"),
      courierPartner = o.optString("courierPartner"),
      awbNumber = o.optString("awbNumber"),
      trackingUrl = o.optString("trackingUrl"),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  private fun encodeCustomer(c: CustomerAccount) =
    JSONObject().apply {
      put("phone", c.phone)
      put("name", c.name)
      put("email", c.email)
      put("address", c.address)
      put("city", c.city)
      put("pincode", c.pincode)
      put("wishlistIds", JSONArray(c.wishlistIds))
      put("createdAt", c.createdAt)
    }

  private fun decodeCustomer(o: JSONObject) =
    CustomerAccount(
      phone = o.optString("phone"),
      name = o.optString("name"),
      email = o.optString("email"),
      address = o.optString("address"),
      city = o.optString("city"),
      pincode = o.optString("pincode"),
      wishlistIds = o.optJSONArray("wishlistIds").toStringList(),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  private fun encodeSeller(s: SellerAccount) =
    JSONObject().apply {
      put("id", s.id)
      put("username", s.username)
      put("phone", s.phone)
      put("pinHash", s.pinHash)
      put("pinSalt", s.pinSalt)
      put("shopName", s.shopName)
      put("ownerName", s.ownerName)
      put("pickupAddress", s.pickupAddress)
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
    }

  private fun decodeSeller(o: JSONObject) =
    SellerAccount(
      id = o.optString("id"),
      username = o.optString("username"),
      phone = o.optString("phone"),
      pinHash = o.optString("pinHash"),
      pinSalt = o.optString("pinSalt"),
      shopName = o.optString("shopName"),
      ownerName = o.optString("ownerName"),
      pickupAddress = o.optString("pickupAddress"),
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
    )

  private fun encodeAdminStaff(a: AdminStaff) =
    JSONObject().apply {
      put("id", a.id)
      put("username", a.username)
      put("displayName", a.displayName)
      put("role", a.role.name)
      put("pinHash", a.pinHash)
      put("pinSalt", a.pinSalt)
      put("permissions", JSONArray(a.permissions.toList()))
      put("createdAt", a.createdAt)
    }

  private fun decodeAdminStaff(o: JSONObject) =
    AdminStaff(
      id = o.optString("id"),
      username = o.optString("username"),
      displayName = o.optString("displayName"),
      role = runCatching { AdminRole.valueOf(o.optString("role")) }.getOrDefault(AdminRole.STAFF),
      pinHash = o.optString("pinHash"),
      pinSalt = o.optString("pinSalt"),
      permissions = o.optJSONArray("permissions").toStringList().toSet(),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  private fun encodeNotification(n: StoreNotification) =
    JSONObject().apply {
      put("id", n.id)
      put("title", n.title)
      put("message", n.message)
      put("timeLabel", n.timeLabel)
      put("isRead", n.isRead)
      put("type", n.type)
    }

  private fun decodeNotification(o: JSONObject) =
    StoreNotification(
      id = o.optString("id"),
      title = o.optString("title"),
      message = o.optString("message"),
      timeLabel = o.optString("timeLabel"),
      isRead = o.optBoolean("isRead", false),
      type = o.optString("type", "offer"),
    )

  private fun encodeAuditLog(l: SecurityAuditLog) =
    JSONObject().apply {
      put("id", l.id)
      put("actor", l.actor)
      put("action", l.action)
      put("details", l.details)
      put("timestamp", l.timestamp)
    }

  private fun decodeAuditLog(o: JSONObject) =
    SecurityAuditLog(
      id = o.optString("id"),
      actor = o.optString("actor"),
      action = o.optString("action"),
      details = o.optString("details"),
      timestamp = o.optLong("timestamp", System.currentTimeMillis()),
    )

  private fun encodeCourier(c: CourierCompany) =
    JSONObject().apply {
      put("id", c.id)
      put("name", c.name)
      put("trackingUrlTemplate", c.trackingUrlTemplate)
      put("isCustom", c.isCustom)
    }

  private fun decodeCourier(o: JSONObject) =
    CourierCompany(
      id = o.optString("id"),
      name = o.optString("name"),
      trackingUrlTemplate = o.optString("trackingUrlTemplate"),
      isCustom = o.optBoolean("isCustom", false),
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
