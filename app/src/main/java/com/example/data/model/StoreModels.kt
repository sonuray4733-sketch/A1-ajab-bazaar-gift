package com.example.data.model

import kotlin.math.roundToInt

enum class AppLanguage(val code: String, val displayLabel: String) {
  EN("en", "English"),
  BN("bn", "বাংলা"),
}

enum class LogoShape(val label: String) {
  ORIGINAL("Natural / Fit"),
  ROUNDED("Rounded Rect"),
  CIRCLE("Circular"),
  SQUARE("Square"),
}

enum class BannerMediaType { IMAGE, VIDEO }

enum class BannerLinkType(val label: String) {
  CATEGORY("Category"),
  PRODUCT("Product"),
  WHATSAPP("WhatsApp"),
  URL("Custom URL"),
}

enum class DeliveryRule(val label: String) {
  DEFAULT("Store Default"),
  FREE("Free Delivery"),
  CUSTOM("Custom Charge"),
}

enum class ProductPaymentMode(val label: String) {
  ALL("Both (Online & COD)"),
  COD_ONLY("Cash on Delivery Only"),
  PREPAID_ONLY("Online / Prepaid Only"),
}

enum class PackageType(val label: String) {
  PACKET("Packet"),
  BOX("Box"),
}

enum class PaymentMethod(val label: String) {
  COD("Cash on Delivery (COD)"),
  UPI("Direct UPI (GPay / PhonePe / Paytm / BHIM)"),
  NAVI_UPI("Navi UPI App"),
  RAZORPAY("Online Gateway (Razorpay)"),
  PHONEPE("Online Gateway (PhonePe)"),
  CASHFREE("Online Gateway (Cashfree)"),
  WHATSAPP("Order via WhatsApp"),
}

fun PaymentMethod.isOnlinePrepaidMethod(): Boolean =
  this in setOf(
    PaymentMethod.UPI,
    PaymentMethod.NAVI_UPI,
    PaymentMethod.RAZORPAY,
    PaymentMethod.PHONEPE,
    PaymentMethod.CASHFREE,
  )

enum class PaymentStatus(val label: String) {
  PENDING("Pending"),
  PAID("Paid"),
  COD_PENDING("COD - Payment on Delivery"),
  FAILED("Failed"),
  REFUNDED("Refunded"),
}

enum class OrderStatus(val label: String) {
  PENDING("Pending"),
  CONFIRMED("Confirmed"),
  PROCESSING("Processing"),
  SHIPPED("Shipped"),
  DELIVERED("Delivered"),
  RTO_RECEIVED("RTO Received"),
  CANCELLED("Cancelled"),
}

enum class PayoutStatus(val label: String) {
  UNPAID("Unpaid"),
  PAID("Paid");

  companion object {
    fun fromWire(raw: String?): PayoutStatus =
      if (raw?.trim()?.equals("PAID", ignoreCase = true) == true) PAID else UNPAID
  }
}

enum class RtoSplitMode(
  val wireValue: String,
  val label: String,
  val description: String,
) {
  FULL_SELLER(
    wireValue = "FULL_SELLER",
    label = "Full Seller",
    description = "100% of RTO charge deducted from seller",
  ),
  SPLIT_50_50(
    wireValue = "SPLIT_50_50",
    label = "50/50 Split",
    description = "50% borne by seller, 50% by platform",
  ),
  FREE_GRACE_1(
    wireValue = "FREE_GRACE_1",
    label = "1 Free RTO Grace",
    description = "First RTO per week is free; rest 100% deducted",
  );

  companion object {
    fun fromWire(raw: String?): RtoSplitMode {
      val clean = raw?.trim()?.uppercase().orEmpty()
      return entries.firstOrNull { it.wireValue == clean || it.name == clean } ?: FULL_SELLER
    }
  }
}

data class PayoutRulesConfig(
  val defaultCommissionPercent: Double = 10.0,
  val defaultRtoCharge: Double = 70.0,
  val rtoSplitMode: RtoSplitMode = RtoSplitMode.FULL_SELLER,
  val holdDaysAfterDelivery: Int = 7,
  val updatedAt: Long = 0L,
)

enum class CustomerCancelPolicy(val shortLabel: String, val label: String) {
  PENDING_ONLY("Lock After Accept", "Pending Only (Lock once Accepted / Confirmed)"),
  BEFORE_SHIPPING("Lock on Dispatch", "Pending & Confirmed (Lock on Processing / Shipped)"),
  DISABLED("Disabled (All Locked)", "Disabled (Hide Cancel for All Customers)"),
}

enum class SellerStatus(val label: String) {
  PENDING("Pending Approval"),
  ACTIVE("Active"),
  SUSPENDED("Suspended"),
}

enum class ProductApprovalStatus(val label: String, val labelBn: String) {
  APPROVED("Approved • Live", "অনুমোদিত • লাইভ"),
  PENDING_REVIEW("Pending Review (7–24h)", "রিভিউ বাকি (৭–২৪ ঘণ্টা)"),
  REJECTED("Rejected", "বাতিল"),
}

enum class NotificationAudience(val label: String) {
  ALL_CUSTOMERS("All Customers"),
  CUSTOMER("Specific Customer"),
  ALL_SELLERS("All Sellers"),
  SELLER("Specific Seller"),
  ADMIN_ALERT("Owner / Admin Alert"),
}

enum class AdminRole { OWNER, STAFF }

enum class FirebaseAuthRole(val wireValue: String, val displayLabel: String) {
  GUEST("guest", "Guest"),
  CUSTOMER("customer", "Customer"),
  ADMIN("admin", "Admin"),
  OWNER("owner", "Owner");

  val isAdminOrOwner: Boolean get() = this == OWNER || this == ADMIN

  companion object {
    fun fromFirestoreValue(raw: String?): FirebaseAuthRole =
      when (raw?.trim()?.lowercase()) {
        "owner" -> OWNER
        "admin" -> ADMIN
        "customer" -> CUSTOMER
        else -> GUEST
      }
  }
}

data class FirebaseUserSession(
  val uid: String? = null,
  val email: String = "",
  val displayName: String = "",
  val role: FirebaseAuthRole = FirebaseAuthRole.GUEST,
  val isRoleResolved: Boolean = true,
  val lastAuthError: String = "",
) {
  val isSignedIn: Boolean get() = !uid.isNullOrBlank()
  val isAdminOrOwner: Boolean get() = isSignedIn && role.isAdminOrOwner
}

object AdminPermissions {
  const val PRODUCTS_MANAGE = "products:manage"
  const val PRODUCTS_IMAGES = "products:images"
  const val PRODUCTS_VIDEO = "products:video"
  const val CATEGORIES_MANAGE = "categories:manage"
  const val DISCOUNTS_MANAGE = "discounts:manage"
  const val BANNERS_MANAGE = "banners:manage"
  const val HOMEPAGE_MANAGE = "homepage:manage"
  const val ORDERS_MANAGE = "orders:manage"
  const val PAYMENTS_MANAGE = "payments:manage"
  const val ORDERS_VIEW = "orders:view"

  val ALL = listOf(
    PRODUCTS_MANAGE to "Manage Products",
    PRODUCTS_IMAGES to "Manage Product Images",
    PRODUCTS_VIDEO to "Manage Product Videos",
    CATEGORIES_MANAGE to "Manage Categories",
    DISCOUNTS_MANAGE to "Manage Discounts & Offers",
    BANNERS_MANAGE to "Manage Hero & Intro Banners",
    HOMEPAGE_MANAGE to "Configure Homepage Sections",
    ORDERS_MANAGE to "Manage & Fulfill Orders",
    PAYMENTS_MANAGE to "Manage Payments & Settlements",
    ORDERS_VIEW to "View Orders",
  )
}

data class ThemeConfig(
  val activeThemeId: String = "purple",
  val presetName: String = "Purple Theme",
  val primaryHex: String = "#5B14B8",
  val gradientStartHex: String = "#6B21D9",
  val gradientEndHex: String = "#3E0C85",
  val accentHex: String = "#9333EA",
  val lightTintHex: String = "#F3E8FF",
  val secondaryHex: String = "#FACC15",
  val buttonHex: String = "#3B0764",
  val backgroundHex: String = "#F8FAFC",
  val textHex: String = "#1C1917",
  val updatedAt: Long = 0L,
  val updatedBy: String = "",
) {
  fun resolvedAppTheme(): com.example.ui.theme.AppColorTheme =
    com.example.ui.theme.AppColorTheme.fromId(activeThemeId.ifBlank { presetName })

  companion object {
    fun fromAppTheme(
      theme: com.example.ui.theme.AppColorTheme,
      updatedAt: Long = 0L,
      updatedBy: String = "",
    ): ThemeConfig =
      ThemeConfig(
        activeThemeId = theme.id,
        presetName = theme.displayName,
        primaryHex = theme.primaryHex,
        gradientStartHex = theme.gradientStartHex,
        gradientEndHex = theme.gradientEndHex,
        accentHex = theme.accentHex,
        lightTintHex = theme.lightTintHex,
        secondaryHex = theme.badgeCtaHex,
        buttonHex = theme.shopNowHex,
        backgroundHex = "#F8FAFC",
        textHex = "#1C1917",
        updatedAt = updatedAt,
        updatedBy = updatedBy,
      )
  }
}

data class HomepageSectionsConfig(
  val showWelcomeIntro: Boolean = true,
  val welcomeSlideDurationMs: Long = 2500L,
  val heroIntervalMs: Long = 4000L,
  val pureDesignBannerMode: Boolean = false,
  val showHeroBanner: Boolean = true,
  val showCategoriesSection: Boolean = true,
  val showFeaturedProducts: Boolean = true,
  val showNewArrivals: Boolean = true,
  val showBestSellers: Boolean = true,
  val showTrustBadges: Boolean = true,
  val showBestDeals: Boolean = true,
  val showDualPromo: Boolean = true,
  val showTopCategories: Boolean = true,
  val showOwnerBadge: Boolean = true,
  val showFeaturedDiscount: Boolean = true,
  val showReviewsSection: Boolean = true,
  val showWhyLoveUs: Boolean = true,
)

data class PaymentGatewayConfig(
  val codEnabled: Boolean = true,
  val upiEnabled: Boolean = true,
  val naviUpiEnabled: Boolean = true,
  val razorpayEnabled: Boolean = true,
  val razorpayKeyId: String = "",
  val razorpayKeySecret: String = "",
  val razorpayTestMode: Boolean = true,
  val phonePeEnabled: Boolean = true,
  val cashfreeEnabled: Boolean = true,
  val whatsappOrderEnabled: Boolean = true,
)

enum class OnlineDiscountType(val label: String) {
  PERCENTAGE("Percentage (% OFF)"),
  FIXED_AMOUNT("Flat Amount (₹ OFF)"),
}

data class OnlinePaymentDiscountConfig(
  val enabled: Boolean = true,
  val discountType: OnlineDiscountType = OnlineDiscountType.PERCENTAGE,
  val discountValue: Double = 20.0,
  val badgeLabel: String = "20% OFF ON ONLINE PAY",
  val promoSubtext: String = "Extra instant savings on UPI, GPay, PhonePe, Navi & Online Cards",
) {
  fun effectiveBadgeLabel(): String =
    badgeLabel.trim().ifBlank {
      if (discountType == OnlineDiscountType.PERCENTAGE) "${discountValue.toInt()}% OFF ONLINE"
      else "₹${discountValue.toInt()} OFF ONLINE"
    }

  fun calculateDiscount(subtotal: Double): Double {
    if (!enabled || subtotal <= 0.0 || discountValue <= 0.0) return 0.0
    return when (discountType) {
      OnlineDiscountType.PERCENTAGE -> {
        val pct = discountValue.coerceIn(0.0, 90.0)
        kotlin.math.round(subtotal * (pct / 100.0)).coerceIn(0.0, subtotal)
      }
      OnlineDiscountType.FIXED_AMOUNT -> {
        kotlin.math.round(discountValue).coerceIn(0.0, subtotal)
      }
    }
  }
}

data class FeaturedDiscountConfig(
  val enabled: Boolean = true,
  val badge: String = "MEGA FESTIVAL OFFER",
  val title: String = "Up to 45% OFF on Custom Photo & Sublimation Gifts",
  val subtitle: String = "Free shipping above ₹499 • Same-day dispatch on select keepsakes",
  val discountPercent: Int = 45,
  val bannerUrl: String = "",
  val targetCategoryId: String = "cat_sublimation",
  val isAnnouncementActive: Boolean = true,
  val announcementText: String = "Festive Offer: Free Delivery above ₹499 • Custom Photo Mockup on WhatsApp!",
)

data class SupportQuickPrompt(
  val id: String,
  val role: String = "CUSTOMER_SUPPORT",
  val chipLabelEn: String,
  val chipLabelBn: String = "",
  val promptEn: String,
  val promptBn: String = "",
  val isEnabled: Boolean = true,
)

data class SplashPromoConfig(
  val splashEnabled: Boolean = true,
  val useCustomSplashLogo: Boolean = false,
  val splashLogoUri: String = "",
  val splashTitle: String = "A1 AJAB BAZAAR GIFT",
  val splashSubtitle: String = "Handcrafted Custom Gifts & Keepsakes",
  val splashBgHex: String = "#991B1B",
  val splashDurationMs: Long = 2800L,
  val openingPromoEnabled: Boolean = true,
  val openingPromoDurationMs: Long = 2000L,
  val openingPromoTitle: String = "Mega Festive Gift Offer",
  val openingPromoSubtitle: String = "Up to 45% OFF on Custom Photo Lamps, Mugs & Hampers • Free Delivery above ₹499",
  val openingPromoBadge: String = "OPENING PROMO",
  val openingPromoImageUri: String = "",
  val openingPromoPureImage: Boolean = false,
  val openingPromoCtaText: String = "",
  val openingPromoLinkType: BannerLinkType = BannerLinkType.CATEGORY,
  val openingPromoLinkTarget: String = "all",
  val updatedAt: Long = 0L,
)

data class AppUpdateInfo(
  val latestVersionCode: Int = 1,
  val latestVersionName: String = "1.0.0",
  val apkDownloadUrl: String = "",
  val updateTitle: String = "New App Update Available",
  val updateMessage: String = "",
  val forceUpdate: Boolean = false,
  val updatedAt: Long = 0L,
) {
  fun hasAvailableUpdate(currentVersionCode: Int): Boolean =
    latestVersionCode > currentVersionCode && apkDownloadUrl.trim().isNotBlank()
}

enum class SeasonalMediaType(val wireId: String, val label: String) {
  AUTO("auto", "Auto Detect"),
  LOTTIE("lottie", "Lottie JSON"),
  VIDEO("video", "Video (MP4/WebM)"),
  IMAGE("image", "GIF / Image");

  companion object {
    fun fromWireId(raw: String?): SeasonalMediaType {
      val clean = raw?.trim()?.lowercase().orEmpty()
      return entries.firstOrNull { it.wireId == clean || it.name.lowercase() == clean } ?: AUTO
    }
  }
}

enum class StoreOccasion(
  val id: String,
  val displayName: String,
  val subtitle: String,
) {
  NONE("none", "None (Off)", "Clean header without seasonal animation"),
  ROSE_DAY("rose_day", "Rose Day", "Soft falling rose petals & pink sparkles"),
  CHOCOLATE_DAY("chocolate_day", "Chocolate Day", "Warm cocoa bokeh & golden particles"),
  VALENTINES_DAY("valentines_day", "Valentine's Day", "Floating hearts & ruby shimmer accents"),
  NEW_YEAR("new_year", "New Year", "Festive golden sparkles & celebration confetti"),
  INDEPENDENCE_DAY("independence_day", "Independence Day", "15 August saffron, white & green ribbons"),
  DIWALI("diwali", "Diwali", "Warm diya glow & rising golden sparks"),
  CHRISTMAS_WINTER("christmas_winter", "Christmas & Winter", "Gentle snowfall & frosted holiday glints"),
  FAIR_FESTIVE("fair_festive", "Fair & Festive", "Carnival mela fairy lights & colorful lanterns"),
  CUSTOM("custom", "Custom Effect", "Remote Lottie JSON, MP4 video, or GIF/Image URL");

  companion object {
    fun fromWireId(raw: String?): StoreOccasion {
      val normalized =
        raw
          ?.trim()
          ?.lowercase()
          ?.replace('-', '_')
          ?.replace(' ', '_')
          ?.replace("'", "")
          .orEmpty()
      if (normalized.isBlank() || normalized == "off" || normalized == "default") return NONE
      entries.firstOrNull { it.id == normalized }?.let { return it }
      return when {
        normalized.contains("rose") -> ROSE_DAY
        normalized.contains("choco") -> CHOCOLATE_DAY
        normalized.contains("valentine") -> VALENTINES_DAY
        normalized.contains("new_year") || normalized == "newyear" -> NEW_YEAR
        normalized.contains("independence") || normalized.contains("aug") || normalized.contains("15_aug") || normalized.contains("tricolor") -> INDEPENDENCE_DAY
        normalized.contains("diwali") || normalized.contains("deepavali") || normalized.contains("diya") -> DIWALI
        normalized.contains("christmas") || normalized.contains("winter") || normalized.contains("snow") || normalized.contains("xmas") -> CHRISTMAS_WINTER
        normalized.contains("fair") || normalized.contains("festive") || normalized.contains("mela") || normalized.contains("carnival") -> FAIR_FESTIVE
        normalized == "custom" || normalized.contains("custom") -> CUSTOM
        else -> NONE
      }
    }
  }
}

data class SeasonalEffectConfig(
  val occasionId: String = StoreOccasion.NONE.id,
  val customMediaUrl: String = "",
  val customMediaType: SeasonalMediaType = SeasonalMediaType.AUTO,
  val overlayOpacity: Float = DEFAULT_OPACITY,
  val applyToHeader: Boolean = true,
  val applyToCategoryStrip: Boolean = true,
  val updatedAt: Long = 0L,
) {
  val opacityScale: Int
    get() = (overlayOpacity.coerceIn(0f, 1f) * 1000f).roundToInt().coerceIn(0, 1000)

  fun resolvedOccasion(): StoreOccasion = StoreOccasion.fromWireId(occasionId)

  companion object {
    const val DEFAULT_OPACITY_SCALE: Int = 850
    const val DEFAULT_OPACITY: Float = DEFAULT_OPACITY_SCALE / 1000f
  }
}

data class ShopConfig(
  val shopName: String = "A1 AJAB BAZAAR GIFT",
  val tagline: String = "Gifts & Decors",
  val ownerName: String = "A1 SUVANKAR S",
  val phone: String = "7319406135",
  val whatsapp: String = "7319406135",
  val email: String = "ajabbazaargift@gmail.com",
  val address: String = "Station Road Gift Arcade, Kolkata, West Bengal 700001",
  val logoUri: String = "",
  val logoHeightDp: Int = 44,
  val logoShape: LogoShape = LogoShape.CIRCLE,
  val logoBorder: Boolean = true,
  val showLogoTitle: Boolean = true,
  val freeDeliveryAbove: Double = 499.0,
  val defaultDeliveryCharge: Double = 49.0,
  val upiId: String = "7319406135@nyes",
  val websiteUrl: String = "https://ajabbazaargift.in",
  val shortUrl: String = "https://ajab.gift/store",
  val fast2SmsApiKey: String = "",
  val senderPincode: String = "700001",
  val courierApiKey: String = "",
  val defaultCourierId: String = "c_shadowfax",
  val shadowfaxClientId: String = "",
  val shadowfaxApiKey: String = "",
  val globalSellerVideoEnabled: Boolean = true,
  val aiAssistantName: String = "Riya",
  val aiAssistantRoleTitle: String = "Support Desk",
  val hasCustomQuickPrompts: Boolean = false,
  val customQuickPrompts: List<SupportQuickPrompt> = emptyList(),
  val customerCancelPolicy: CustomerCancelPolicy = CustomerCancelPolicy.PENDING_ONLY,
  val paymentGateways: PaymentGatewayConfig = PaymentGatewayConfig(),
  val homepageSections: HomepageSectionsConfig = HomepageSectionsConfig(),
  val featuredDiscount: FeaturedDiscountConfig = FeaturedDiscountConfig(),
  val splashPromo: SplashPromoConfig = SplashPromoConfig(),
  val onlinePaymentDiscount: OnlinePaymentDiscountConfig = OnlinePaymentDiscountConfig(),
  val seasonalEffect: SeasonalEffectConfig = SeasonalEffectConfig(),
  val updatedAt: Long = 0L,
)

data class WelcomeSlide(
  val id: String,
  val title: String,
  val subtitle: String,
  val badge: String,
  val imageResName: String = "",
  val imageUri: String = "",
  val bgHex: String = "#991B1B",
  val isEnabled: Boolean = true,
  val pureImageMode: Boolean = false,
  val ctaText: String = "",
  val targetCategoryId: String = "",
  val sortOrder: Int = 0,
)

data class CategoryItem(
  val id: String,
  val name: String,
  val iconName: String,
  val imageResName: String = "",
  val imageUri: String = "",
  val bannerImageUri: String = "",
  val bannerTitle: String = "",
  val bannerSubtitle: String = "",
  val badge: String = "",
  val tagline: String = "",
  val isEnabled: Boolean = true,
  val sortOrder: Int = 0,
)

data class HeroBanner(
  val id: String,
  val title: String,
  val subtitle: String,
  val badgeText: String,
  val mediaType: BannerMediaType = BannerMediaType.IMAGE,
  val imageResName: String = "",
  val mediaUri: String = "",
  val linkType: BannerLinkType = BannerLinkType.CATEGORY,
  val linkTarget: String = "all",
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  val sellerId: String = "",
  val sellerName: String = "",
  val productId: String = "",
  val productTitle: String = "",
  val productPrice: Double = 0.0,
  val productImage: String = "",
  val updatedAt: Long = 0L,
)

data class Product(
  val id: String,
  val name: String,
  val subtitle: String = "",
  val description: String,
  val categoryId: String,
  val sellerId: String = "owner",
  val sellerName: String = "A1 AJAB BAZAAR GIFT",
  val price: Double,
  val mrp: Double,
  val stock: Int = 25,
  val tags: List<String> = emptyList(),
  val isFeatured: Boolean = true,
  val isNewArrival: Boolean = false,
  val isBestSeller: Boolean = false,
  val isMegaDeal: Boolean = false,
  val isOnSale: Boolean = false,
  val isEnabled: Boolean = true,
  val isCustomizable: Boolean = false,
  val allowPhotoUpload: Boolean = false,
  val customBadge: String = "",
  val customMessagePlaceholder: String = "e.g., Happy Anniversary Rohan & Priya • 14 Feb",
  val deliveryRule: DeliveryRule = DeliveryRule.DEFAULT,
  val customDeliveryCharge: Double = 0.0,
  val paymentMode: ProductPaymentMode = ProductPaymentMode.ALL,
  val allowedPaymentMethods: Set<String> = setOf("cod", "upi", "whatsapp"),
  val imageResNames: List<String> = emptyList(),
  val imageUris: List<String> = emptyList(),
  val videoUrl: String = "",
  val videoThumbnailUri: String = "",
  val weightGrams: Int = 350,
  val weightUnit: String = "gm",
  val lengthCm: Int = 20,
  val widthCm: Int = 15,
  val heightCm: Int = 10,
  val packageType: PackageType = PackageType.BOX,
  val ratingAvg: Double = 4.7,
  val ratingCount: Int = 18,
  val createdAt: Long = System.currentTimeMillis(),
  val approvalStatus: ProductApprovalStatus = ProductApprovalStatus.APPROVED,
  val rejectionReason: String = "",
  val submittedAt: Long = 0L,
  val reviewedAt: Long = 0L,
  val updatedAt: Long = 0L,
) {
  val discountPercent: Int
    get() = if (mrp > price && mrp > 0) (((mrp - price) / mrp) * 100.0).toInt() else 0

  fun isLivePublicly(): Boolean = isEnabled && approvalStatus == ProductApprovalStatus.APPROVED
}

data class ProductReview(
  val id: String,
  val productId: String,
  val customerName: String,
  val customerPhone: String,
  val rating: Int,
  val comment: String,
  val photoUris: List<String> = emptyList(),
  val verifiedPurchase: Boolean = false,
  val likesCount: Int = 0,
  val likedByPhones: List<String> = emptyList(),
  val createdAt: Long = System.currentTimeMillis(),
)

data class CartItem(
  val id: String,
  val productId: String,
  val quantity: Int = 1,
  val customMessage: String = "",
  val customPhotoUris: List<String> = emptyList(),
)

data class OrderItem(
  val productId: String,
  val productName: String,
  val sellerId: String,
  val sellerName: String,
  val quantity: Int,
  val unitPrice: Double,
  val unitMrp: Double,
  val customMessage: String = "",
  val customPhotoUris: List<String> = emptyList(),
  val imageResName: String = "",
  val imageUri: String = "",
)

data class Order(
  val id: String,
  val userId: String? = null,
  val customerName: String,
  val customerPhone: String,
  val altPhone: String = "",
  val address: String,
  val city: String,
  val pincode: String,
  val notes: String = "",
  val items: List<OrderItem>,
  val subtotal: Double,
  val mrpTotal: Double,
  val deliveryFee: Double,
  val onlineDiscount: Double = 0.0,
  val onlineDiscountLabel: String = "",
  val totalAmount: Double,
  val paymentMethod: PaymentMethod,
  val paymentStatus: PaymentStatus = PaymentStatus.PENDING,
  val utrNumber: String = "",
  val paymentProofUri: String = "",
  val status: OrderStatus = OrderStatus.PENDING,
  val cancelReason: String = "",
  val cancelLocked: Boolean = false,
  val courierPartner: String = "",
  val awbNumber: String = "",
  val trackingUrl: String = "",
  val deliveryType: String = "Standard",
  val estimatedDays: Int = 4,
  val packageWeightGrams: Int = 350,
  val packageDimensions: String = "20x15x10 cm",
  val createdAt: Long = System.currentTimeMillis(),
  val deliveredAt: Long = 0L,
  val rtoCharge: Double = 0.0,
  val platformFeePercent: Double? = null,
  val payoutStatus: PayoutStatus = PayoutStatus.UNPAID,
) {
  fun paymentModeLabel(): String = if (paymentMethod == PaymentMethod.COD) "COD" else "PREPAID"
}

fun canCustomerCancelOrder(order: Order, policy: CustomerCancelPolicy): Boolean {
  if (order.cancelLocked) return false
  if (order.status in setOf(OrderStatus.PROCESSING, OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.RTO_RECEIVED, OrderStatus.CANCELLED)) {
    return false
  }
  return when (policy) {
    CustomerCancelPolicy.DISABLED -> false
    CustomerCancelPolicy.PENDING_ONLY -> order.status == OrderStatus.PENDING
    CustomerCancelPolicy.BEFORE_SHIPPING -> order.status == OrderStatus.PENDING || order.status == OrderStatus.CONFIRMED
  }
}

data class CustomerAccount(
  val phone: String = "",
  val name: String = "",
  val email: String = "",
  val googleUid: String = "",
  val googleVerified: Boolean = false,
  val phoneVerified: Boolean = false,
  val photoUrl: String = "",
  val address: String = "",
  val city: String = "",
  val pincode: String = "",
  val wishlistIds: List<String> = emptyList(),
  val createdAt: Long = System.currentTimeMillis(),
)

data class SellerAccount(
  val id: String,
  val username: String,
  val phone: String,
  val email: String = "",
  val pinHash: String,
  val pinSalt: String,
  val shopName: String,
  val ownerName: String,
  val pickupAddress: String = "",
  val bankAccountHolder: String = "",
  val bankAccount: String = "",
  val ifscCode: String = "",
  val upiId: String = "",
  val panNumber: String = "",
  val aadhaarLast4: String = "",
  val status: SellerStatus = SellerStatus.PENDING,
  val commissionPercent: Double = 10.0,
  val canAddProductVideos: Boolean = false,
  val walletBalance: Double = 0.0,
  val paidCycles: List<String> = emptyList(),
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = 0L,
)

data class AdminStaff(
  val id: String,
  val username: String,
  val phone: String = "",
  val displayName: String,
  val role: AdminRole = AdminRole.STAFF,
  val pinHash: String,
  val pinSalt: String,
  val permissions: Set<String> = emptySet(),
  val isActive: Boolean = true,
  val createdAt: Long = System.currentTimeMillis(),
)

data class StoreNotification(
  val id: String,
  val title: String,
  val message: String,
  val timeLabel: String,
  val isRead: Boolean = false,
  val type: String = "offer",
  val audienceType: String = NotificationAudience.ALL_CUSTOMERS.name,
  val targetId: String = "",
  val targetLabel: String = "All Customers",
  val senderRole: String = "SYSTEM",
  val senderName: String = "Store System",
  val createdAt: Long = System.currentTimeMillis(),
) {
  fun resolvedAudience(): NotificationAudience =
    runCatching { NotificationAudience.valueOf(audienceType) }.getOrDefault(NotificationAudience.ALL_CUSTOMERS)

  fun isVisibleToCustomer(customerPhone: String?): Boolean {
    val cleanPhone = customerPhone?.filter(Char::isDigit)?.takeLast(10).orEmpty()
    return when (resolvedAudience()) {
      NotificationAudience.ALL_CUSTOMERS -> true
      NotificationAudience.CUSTOMER -> {
        val cleanTarget = targetId.filter(Char::isDigit).takeLast(10)
        cleanTarget.isBlank() || (cleanPhone.isNotBlank() && cleanTarget == cleanPhone)
      }
      NotificationAudience.ALL_SELLERS, NotificationAudience.SELLER, NotificationAudience.ADMIN_ALERT -> false
    }
  }

  fun isVisibleToSeller(sellerId: String?): Boolean {
    if (sellerId.isNullOrBlank()) return false
    return when (resolvedAudience()) {
      NotificationAudience.ALL_SELLERS -> true
      NotificationAudience.SELLER -> targetId == sellerId
      else -> false
    }
  }
}

data class SecurityAuditLog(
  val id: String,
  val actor: String,
  val action: String,
  val details: String,
  val timestamp: Long = System.currentTimeMillis(),
)

data class CourierCompany(
  val id: String,
  val name: String,
  val trackingUrlTemplate: String,
  val badge: String = "",
  val phone: String = "",
  val websiteUrl: String = "",
  val description: String = "",
  val isCustom: Boolean = false,
)

data class PendingUpiOrder(
  val orderId: String,
  val amount: Double,
  val upiId: String,
  val createdAt: Long = System.currentTimeMillis(),
)

data class SettlementCycleStats(
  val cycleId: String,
  val cycleLabel: String,
  val cycleLabelBn: String = "",
  val payoutDateLabel: String = "",
  val payoutDateLabelBn: String = "",
  val grossSales: Double,
  val commissionPercent: Double = 10.0,
  val commissionAmount: Double,
  val roundingAdjustment: Double = 0.0,
  val netPayout: Double,
  val roundedNetPayable: Double = kotlin.math.round(netPayout),
  val orderCount: Int,
  val isPaid: Boolean,
)

data class PayoutHistoryRecord(
  val id: String,
  val sellerId: String,
  val sellerName: String,
  val weekLabel: String,
  val weekStartMs: Long,
  val weekEndMs: Long,
  val deliveredCount: Int,
  val rtoCount: Int,
  val grossSales: Double,
  val commissionDeducted: Double,
  val rtoDeducted: Double,
  val netPaidAmount: Double,
  val upiId: String,
  val transactionId: String,
  val rtoSplitMode: RtoSplitMode = RtoSplitMode.FULL_SELLER,
  val orderIds: List<String> = emptyList(),
  val paidBy: String = "",
  val paidAt: Long = System.currentTimeMillis(),
)

data class SupportChatEntry(
  val id: String,
  val sessionKey: String,
  val participantName: String,
  val participantPhone: String = "",
  val participantRole: String = "CUSTOMER",
  val sellerId: String = "",
  val isUserMessage: Boolean = true,
  val isVoiceTurn: Boolean = false,
  val messageText: String = "",
  val imageUri: String = "",
  val languageCode: String = "en",
  val createdAt: Long = System.currentTimeMillis(),
)

data class StoreDatabase(
  val shopConfig: ShopConfig = ShopConfig(),
  val themeConfig: ThemeConfig = ThemeConfig(),
  val welcomeSlides: List<WelcomeSlide> = emptyList(),
  val categories: List<CategoryItem> = emptyList(),
  val banners: List<HeroBanner> = emptyList(),
  val products: List<Product> = emptyList(),
  val reviews: List<ProductReview> = emptyList(),
  val orders: List<Order> = emptyList(),
  val customers: List<CustomerAccount> = emptyList(),
  val sellers: List<SellerAccount> = emptyList(),
  val adminStaff: List<AdminStaff> = emptyList(),
  val notifications: List<StoreNotification> = emptyList(),
  val auditLogs: List<SecurityAuditLog> = emptyList(),
  val courierCompanies: List<CourierCompany> = emptyList(),
  val advertisementSettings: AdvertisementSettings = AdvertisementSettings(),
  val promotionCampaigns: List<PromotionCampaign> = emptyList(),
  val promotionPayments: List<PromotionPayment> = emptyList(),
  val promotionAnalytics: List<PromotionAnalyticsEvent> = emptyList(),
  val supportChats: List<SupportChatEntry> = emptyList(),
  val appUpdateInfo: AppUpdateInfo = AppUpdateInfo(),
  val payoutRules: PayoutRulesConfig = PayoutRulesConfig(),
  val payoutHistory: List<PayoutHistoryRecord> = emptyList(),
)

data class SessionData(
  val customerPhone: String? = null,
  val customerGoogleUid: String? = null,
  val customerToken: String? = null,
  val activeSellerId: String? = null,
  val activeAdminId: String? = null,
  val appLanguage: AppLanguage = AppLanguage.EN,
  val cartItems: List<CartItem> = emptyList(),
  val pendingUpiOrder: PendingUpiOrder? = null,
  val guestClientId: String = "",
)
