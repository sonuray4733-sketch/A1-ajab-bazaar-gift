package com.example.data.model

enum class LogoShape(val label: String) {
  ORIGINAL("Original"),
  ROUNDED("Rounded"),
  CIRCLE("Circle"),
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
  ALL("All Store Methods"),
  COD_ONLY("Cash on Delivery Only"),
  PREPAID_ONLY("Prepaid / UPI / Online Only"),
}

enum class PackageType(val label: String) {
  PACKET("Packet"),
  BOX("Box"),
}

enum class PaymentMethod(val label: String) {
  COD("Cash on Delivery (COD)"),
  UPI("Direct UPI (GPay / PhonePe / Paytm)"),
  RAZORPAY("Online Gateway (Razorpay)"),
  PHONEPE("Online Gateway (PhonePe)"),
  CASHFREE("Online Gateway (Cashfree)"),
  WHATSAPP("Order via WhatsApp"),
}

enum class PaymentStatus(val label: String) {
  PENDING("Pending"),
  PAID("Paid"),
  FAILED("Failed"),
  REFUNDED("Refunded"),
}

enum class OrderStatus(val label: String) {
  PENDING("Pending"),
  CONFIRMED("Confirmed"),
  PROCESSING("Processing"),
  SHIPPED("Shipped"),
  DELIVERED("Delivered"),
  CANCELLED("Cancelled"),
}

enum class SellerStatus(val label: String) {
  PENDING("Pending Approval"),
  ACTIVE("Active"),
  SUSPENDED("Suspended"),
}

enum class AdminRole { OWNER, STAFF }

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
  val presetName: String = "Crimson Festive",
  val primaryHex: String = "#B91C1C",
  val secondaryHex: String = "#F59E0B",
  val buttonHex: String = "#E11D48",
  val backgroundHex: String = "#FFFBF7",
  val textHex: String = "#1C1917",
)

data class HomepageSectionsConfig(
  val showWelcomeIntro: Boolean = true,
  val welcomeSlideDurationMs: Long = 2500L,
  val heroIntervalMs: Long = 4000L,
  val pureDesignBannerMode: Boolean = false,
  val showTrustBadges: Boolean = true,
  val showBestDeals: Boolean = true,
  val showDualPromo: Boolean = true,
  val showTopCategories: Boolean = true,
  val showOwnerBadge: Boolean = true,
  val showFeaturedDiscount: Boolean = true,
  val showWhyLoveUs: Boolean = true,
)

data class PaymentGatewayConfig(
  val codEnabled: Boolean = true,
  val upiEnabled: Boolean = true,
  val razorpayEnabled: Boolean = true,
  val phonePeEnabled: Boolean = true,
  val cashfreeEnabled: Boolean = true,
  val whatsappOrderEnabled: Boolean = true,
)

data class FeaturedDiscountConfig(
  val badge: String = "MEGA FESTIVAL OFFER",
  val title: String = "Up to 45% OFF on Custom Photo & Sublimation Gifts",
  val subtitle: String = "Free shipping above ₹499 • Same-day dispatch on select keepsakes",
  val discountPercent: Int = 45,
  val targetCategoryId: String = "cat_sublimation",
)

data class ShopConfig(
  val shopName: String = "A1 AJAB BAZAAR GIFT",
  val tagline: String = "Gifts & Decors",
  val ownerName: String = "A1 SUVANKAR S",
  val phone: String = "7319406135",
  val whatsapp: String = "7319406135",
  val email: String = "ajabbazaargift@gmail.com",
  val address: String = "Station Road Gift Arcade, Kolkata, West Bengal 700001",
  val logoUri: String = "",
  val logoHeightDp: Int = 38,
  val logoShape: LogoShape = LogoShape.CIRCLE,
  val logoBorder: Boolean = true,
  val freeDeliveryAbove: Double = 499.0,
  val defaultDeliveryCharge: Double = 49.0,
  val upiId: String = "7319406135@nyes",
  val websiteUrl: String = "https://ajabbazaargift.in",
  val fast2SmsApiKey: String = "",
  val senderPincode: String = "700001",
  val courierApiKey: String = "",
  val globalSellerVideoEnabled: Boolean = true,
  val paymentGateways: PaymentGatewayConfig = PaymentGatewayConfig(),
  val homepageSections: HomepageSectionsConfig = HomepageSectionsConfig(),
  val featuredDiscount: FeaturedDiscountConfig = FeaturedDiscountConfig(),
)

data class WelcomeSlide(
  val id: String,
  val title: String,
  val subtitle: String,
  val badge: String,
  val imageResName: String = "",
  val imageUri: String = "",
  val bgHex: String = "#991B1B",
)

data class CategoryItem(
  val id: String,
  val name: String,
  val iconName: String,
  val imageResName: String = "",
  val imageUri: String = "",
  val bannerTitle: String = "",
  val bannerSubtitle: String = "",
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
)

data class Product(
  val id: String,
  val name: String,
  val description: String,
  val categoryId: String,
  val sellerId: String = "owner",
  val sellerName: String = "A1 AJAB BAZAAR GIFT",
  val price: Double,
  val mrp: Double,
  val stock: Int = 25,
  val isBestSeller: Boolean = false,
  val isMegaDeal: Boolean = false,
  val isCustomizable: Boolean = false,
  val allowPhotoUpload: Boolean = false,
  val deliveryRule: DeliveryRule = DeliveryRule.DEFAULT,
  val customDeliveryCharge: Double = 0.0,
  val paymentMode: ProductPaymentMode = ProductPaymentMode.ALL,
  val imageResNames: List<String> = emptyList(),
  val imageUris: List<String> = emptyList(),
  val videoUrl: String = "",
  val weightGrams: Int = 350,
  val lengthCm: Int = 20,
  val widthCm: Int = 15,
  val heightCm: Int = 10,
  val packageType: PackageType = PackageType.BOX,
  val ratingAvg: Double = 4.7,
  val ratingCount: Int = 18,
  val createdAt: Long = System.currentTimeMillis(),
) {
  val discountPercent: Int
    get() = if (mrp > price && mrp > 0) (((mrp - price) / mrp) * 100.0).toInt() else 0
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
  val totalAmount: Double,
  val paymentMethod: PaymentMethod,
  val paymentStatus: PaymentStatus = PaymentStatus.PENDING,
  val utrNumber: String = "",
  val status: OrderStatus = OrderStatus.PENDING,
  val cancelReason: String = "",
  val courierPartner: String = "",
  val awbNumber: String = "",
  val trackingUrl: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

data class CustomerAccount(
  val phone: String,
  val name: String = "",
  val email: String = "",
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
  val pinHash: String,
  val pinSalt: String,
  val shopName: String,
  val ownerName: String,
  val pickupAddress: String = "",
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
)

data class AdminStaff(
  val id: String,
  val username: String,
  val displayName: String,
  val role: AdminRole = AdminRole.STAFF,
  val pinHash: String,
  val pinSalt: String,
  val permissions: Set<String> = emptySet(),
  val createdAt: Long = System.currentTimeMillis(),
)

data class StoreNotification(
  val id: String,
  val title: String,
  val message: String,
  val timeLabel: String,
  val isRead: Boolean = false,
  val type: String = "offer",
)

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
  val grossSales: Double,
  val commissionAmount: Double,
  val netPayout: Double,
  val orderCount: Int,
  val isPaid: Boolean,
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
)

data class SessionData(
  val customerPhone: String? = null,
  val customerToken: String? = null,
  val activeSellerId: String? = null,
  val activeAdminId: String? = null,
  val cartItems: List<CartItem> = emptyList(),
  val pendingUpiOrder: PendingUpiOrder? = null,
)
