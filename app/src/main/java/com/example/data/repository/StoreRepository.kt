package com.example.data.repository

import android.content.Context
import com.example.data.model.*
import com.example.data.security.OtpChallengeResult
import com.example.data.security.SecurityUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

class StoreRepository(private val context: Context) {

  private val dataDir: File by lazy { File(context.filesDir, "data").apply { mkdirs() } }
  private val dbFile: File get() = File(dataDir, "db.json")
  private val ordersBackupFile: File get() = File(dataDir, "orders_backup.json")
  private val productsBackupFile: File get() = File(dataDir, "products_backup.json")
  private val bannersBackupFile: File get() = File(dataDir, "banners_backup.json")
  private val sellersBackupFile: File get() = File(dataDir, "sellers_backup.json")
  private val logoBackupFile: File get() = File(dataDir, "logo_backup.txt")
  private val sessionsFile: File get() = File(dataDir, "sessions.json")

  private val lock = Any()

  private val _database = MutableStateFlow(loadOrInitDatabase())
  val database: StateFlow<StoreDatabase> = _database.asStateFlow()

  private val _session = MutableStateFlow(loadSession())
  val session: StateFlow<SessionData> = _session.asStateFlow()

  private fun loadOrInitDatabase(): StoreDatabase {
    if (dbFile.exists()) {
      runCatching {
        val raw = dbFile.readText()
        if (raw.isNotBlank()) return StoreJsonCodec.decodeDatabase(raw)
      }
    }
    val initial = StoreSeedData.createInitialDatabase()
    persistDatabaseLocked(initial)
    return initial
  }

  private fun loadSession(): SessionData {
    if (sessionsFile.exists()) {
      runCatching {
        val raw = sessionsFile.readText()
        if (raw.isNotBlank()) return StoreJsonCodec.decodeSession(raw)
      }
    }
    return SessionData()
  }

  private fun updateDatabase(transform: (StoreDatabase) -> StoreDatabase) {
    synchronized(lock) {
      val updated = transform(_database.value)
      _database.value = updated
      persistDatabaseLocked(updated)
    }
  }

  private fun updateSession(transform: (SessionData) -> SessionData) {
    synchronized(lock) {
      val updated = transform(_session.value)
      _session.value = updated
      runCatching { sessionsFile.writeText(StoreJsonCodec.encodeSession(updated)) }
    }
  }

  private fun persistDatabaseLocked(db: StoreDatabase) {
    runCatching {
      dbFile.writeText(StoreJsonCodec.encodeDatabase(db))
      ordersBackupFile.writeText(StoreJsonCodec.encodeOrdersArray(db.orders))
      productsBackupFile.writeText(StoreJsonCodec.encodeProductsArray(db.products))
      bannersBackupFile.writeText(StoreJsonCodec.encodeBannersArray(db.banners))
      sellersBackupFile.writeText(StoreJsonCodec.encodeSellersArray(db.sellers))
      logoBackupFile.writeText(db.shopConfig.logoUri)
    }
  }

  fun getBackupFilePaths(): List<String> =
    listOf(dbFile, ordersBackupFile, productsBackupFile, bannersBackupFile, sellersBackupFile, sessionsFile)
      .filter { it.exists() }
      .map { "${it.name} (${it.length()} B)" }

  // ---------------- CART & PRICING ----------------

  fun addToCart(product: Product, quantity: Int = 1, customMessage: String = "", customPhotoUris: List<String> = emptyList()) {
    updateSession { current ->
      val existing = current.cartItems.firstOrNull {
        it.productId == product.id &&
          it.customMessage.trim() == customMessage.trim() &&
          it.customPhotoUris == customPhotoUris
      }
      val newCart =
        if (existing != null) {
          current.cartItems.map {
            if (it.id == existing.id) it.copy(quantity = (it.quantity + quantity).coerceAtMost(product.stock.coerceAtLeast(1)))
            else it
          }
        } else {
          current.cartItems +
            CartItem(
              id = "cart_${UUID.randomUUID().toString().take(8)}",
              productId = product.id,
              quantity = quantity.coerceAtLeast(1),
              customMessage = customMessage.trim(),
              customPhotoUris = customPhotoUris,
            )
        }
      current.copy(cartItems = newCart)
    }
  }

  fun updateCartQuantity(cartItemId: String, delta: Int) {
    updateSession { current ->
      val next =
        current.cartItems.mapNotNull { item ->
          if (item.id != cartItemId) item
          else {
            val newQty = item.quantity + delta
            if (newQty <= 0) null else item.copy(quantity = newQty)
          }
        }
      current.copy(cartItems = next)
    }
  }

  fun removeCartItem(cartItemId: String) {
    updateSession { it.copy(cartItems = it.cartItems.filterNot { item -> item.id == cartItemId }) }
  }

  fun clearCart() {
    updateSession { it.copy(cartItems = emptyList()) }
  }

  fun calculateCartPricing(cartItems: List<CartItem>): CartPricing {
    val db = _database.value
    val productsById = db.products.associateBy { it.id }
    var subtotal = 0.0
    var mrpTotal = 0.0
    var hasCustomCharge = false
    var customChargeMax = 0.0
    var anyDefaultDelivery = false
    var allFree = true

    cartItems.forEach { ci ->
      val p = productsById[ci.productId] ?: return@forEach
      subtotal += p.price * ci.quantity
      mrpTotal += (if (p.mrp > p.price) p.mrp else p.price) * ci.quantity
      when (p.deliveryRule) {
        DeliveryRule.FREE -> Unit
        DeliveryRule.CUSTOM -> {
          allFree = false
          hasCustomCharge = true
          if (p.customDeliveryCharge > customChargeMax) customChargeMax = p.customDeliveryCharge
        }
        DeliveryRule.DEFAULT -> {
          allFree = false
          anyDefaultDelivery = true
        }
      }
    }

    val deliveryFee =
      when {
        cartItems.isEmpty() -> 0.0
        allFree -> 0.0
        hasCustomCharge -> customChargeMax
        anyDefaultDelivery && subtotal >= db.shopConfig.freeDeliveryAbove -> 0.0
        else -> db.shopConfig.defaultDeliveryCharge
      }

    return CartPricing(
      subtotal = subtotal,
      mrpTotal = mrpTotal,
      savings = (mrpTotal - subtotal).coerceAtLeast(0.0),
      deliveryFee = deliveryFee,
      total = subtotal + deliveryFee,
    )
  }

  fun allowedPaymentMethodsForCart(cartItems: List<CartItem>): List<PaymentMethod> {
    val db = _database.value
    val pg = db.shopConfig.paymentGateways
    val productsById = db.products.associateBy { it.id }
    val modes = cartItems.mapNotNull { productsById[it.productId]?.paymentMode }.toSet()

    val allowCod = pg.codEnabled && !modes.contains(ProductPaymentMode.PREPAID_ONLY)
    val allowPrepaid = !modes.contains(ProductPaymentMode.COD_ONLY)

    return buildList {
      if (allowPrepaid && pg.upiEnabled) add(PaymentMethod.UPI)
      if (allowPrepaid && pg.razorpayEnabled) add(PaymentMethod.RAZORPAY)
      if (allowPrepaid && pg.phonePeEnabled) add(PaymentMethod.PHONEPE)
      if (allowPrepaid && pg.cashfreeEnabled) add(PaymentMethod.CASHFREE)
      if (allowCod) add(PaymentMethod.COD)
      if (pg.whatsappOrderEnabled) add(PaymentMethod.WHATSAPP)
    }
  }

  // ---------------- ORDERS & TRACKING ----------------

  fun placeOrder(
    customerName: String,
    customerPhone: String,
    altPhone: String,
    address: String,
    city: String,
    pincode: String,
    notes: String,
    paymentMethod: PaymentMethod,
    utrNumber: String = "",
    markPaidImmediately: Boolean = false,
  ): Order? {
    val cart = _session.value.cartItems
    if (cart.isEmpty()) return null
    val db = _database.value
    val productsById = db.products.associateBy { it.id }
    val pricing = calculateCartPricing(cart)

    val orderItems =
      cart.mapNotNull { ci ->
        val p = productsById[ci.productId] ?: return@mapNotNull null
        OrderItem(
          productId = p.id,
          productName = p.name,
          sellerId = p.sellerId,
          sellerName = p.sellerName,
          quantity = ci.quantity,
          unitPrice = p.price,
          unitMrp = p.mrp,
          customMessage = ci.customMessage,
          customPhotoUris = ci.customPhotoUris,
          imageResName = p.imageResNames.firstOrNull().orEmpty(),
          imageUri = p.imageUris.firstOrNull().orEmpty(),
        )
      }

    val orderId = "ABG-${(100000..999999).random()}"
    val paymentStatus =
      when {
        markPaidImmediately -> PaymentStatus.PAID
        paymentMethod == PaymentMethod.UPI && utrNumber.isNotBlank() -> PaymentStatus.PAID
        else -> PaymentStatus.PENDING
      }

    val order =
      Order(
        id = orderId,
        customerName = customerName.trim(),
        customerPhone = SecurityUtils.normalizeIndianPhone(customerPhone),
        altPhone = SecurityUtils.normalizeIndianPhone(altPhone),
        address = address.trim(),
        city = city.trim(),
        pincode = pincode.trim(),
        notes = notes.trim(),
        items = orderItems,
        subtotal = pricing.subtotal,
        mrpTotal = pricing.mrpTotal,
        deliveryFee = pricing.deliveryFee,
        totalAmount = pricing.total,
        paymentMethod = paymentMethod,
        paymentStatus = paymentStatus,
        utrNumber = utrNumber.trim(),
        status = if (paymentStatus == PaymentStatus.PAID) OrderStatus.CONFIRMED else OrderStatus.PENDING,
      )

    updateDatabase { current ->
      val updatedProducts =
        current.products.map { p ->
          val orderedQty = orderItems.filter { it.productId == p.id }.sumOf { it.quantity }
          if (orderedQty > 0) p.copy(stock = (p.stock - orderedQty).coerceAtLeast(0)) else p
        }
      val normalizedPhone = order.customerPhone
      val existingCustomer = current.customers.firstOrNull { it.phone == normalizedPhone }
      val updatedCustomers =
        if (existingCustomer != null) {
          current.customers.map {
            if (it.phone == normalizedPhone) {
              it.copy(
                name = it.name.ifBlank { order.customerName },
                address = order.address,
                city = order.city,
                pincode = order.pincode,
              )
            } else it
          }
        } else {
          current.customers +
            CustomerAccount(
              phone = normalizedPhone,
              name = order.customerName,
              address = order.address,
              city = order.city,
              pincode = order.pincode,
            )
        }
      val notif =
        StoreNotification(
          id = "notif_${System.currentTimeMillis()}",
          title = "Order ${order.id} Placed!",
          message = "Thank you ${order.customerName}! Total ₹${order.totalAmount.toInt()} via ${order.paymentMethod.label}.",
          timeLabel = "Just now",
          isRead = false,
          type = "order",
        )
      current.copy(
        orders = listOf(order) + current.orders,
        products = updatedProducts,
        customers = updatedCustomers,
        notifications = listOf(notif) + current.notifications,
      )
    }

    updateSession { current ->
      val pendingUpi =
        if (paymentMethod == PaymentMethod.UPI && paymentStatus == PaymentStatus.PENDING) {
          PendingUpiOrder(orderId = order.id, amount = order.totalAmount, upiId = db.shopConfig.upiId)
        } else current.pendingUpiOrder
      current.copy(cartItems = emptyList(), pendingUpiOrder = pendingUpi)
    }

    return order
  }

  fun confirmPendingUpiPayment(orderId: String, utrNumber: String): Boolean {
    if (utrNumber.trim().length < 6) return false
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map { o ->
            if (o.id == orderId) {
              o.copy(
                utrNumber = utrNumber.trim(),
                paymentStatus = PaymentStatus.PAID,
                status = if (o.status == OrderStatus.PENDING) OrderStatus.CONFIRMED else o.status,
              )
            } else o
          }
      )
    }
    updateSession { s ->
      if (s.pendingUpiOrder?.orderId == orderId) s.copy(pendingUpiOrder = null) else s
    }
    return true
  }

  fun dismissPendingUpiBanner() {
    updateSession { it.copy(pendingUpiOrder = null) }
  }

  fun cancelOrder(orderId: String, reason: String) {
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map {
            if (it.id == orderId) it.copy(status = OrderStatus.CANCELLED, cancelReason = reason.trim())
            else it
          }
      )
    }
  }

  fun findOrdersByQuery(query: String): List<Order> {
    val clean = query.trim().lowercase()
    if (clean.isBlank()) return emptyList()
    val cleanPhone = SecurityUtils.normalizeIndianPhone(clean)
    return _database.value.orders.filter {
      it.id.lowercase().contains(clean) ||
        (cleanPhone.length >= 6 && it.customerPhone.contains(cleanPhone))
    }
  }

  // ---------------- CUSTOMER AUTH & WISHLIST ----------------

  suspend fun sendCustomerOtp(rawPhone: String): OtpChallengeResult {
    val cfg = _database.value.shopConfig
    return SecurityUtils.createAndSendOtp(
      rawPhone = rawPhone,
      fast2SmsApiKey = cfg.fast2SmsApiKey,
      storeWhatsapp = cfg.whatsapp,
      shopName = cfg.shopName,
    )
  }

  fun verifyCustomerOtp(rawPhone: String, code: String, optionalName: String): Pair<Boolean, String> {
    val (ok, msg) = SecurityUtils.verifyOtpServerSide(rawPhone, code)
    if (!ok) return false to msg
    val phone = SecurityUtils.normalizeIndianPhone(rawPhone)
    updateDatabase { db ->
      val exists = db.customers.any { it.phone == phone }
      val nextCustomers =
        if (exists) {
          db.customers.map {
            if (it.phone == phone && optionalName.isNotBlank() && it.name.isBlank()) {
              it.copy(name = optionalName.trim())
            } else it
          }
        } else {
          db.customers + CustomerAccount(phone = phone, name = optionalName.trim())
        }
      db.copy(customers = nextCustomers)
    }
    updateSession {
      it.copy(customerPhone = phone, customerToken = SecurityUtils.generateSessionToken())
    }
    return true to msg
  }

  fun logoutCustomer() {
    updateSession { it.copy(customerPhone = null, customerToken = null) }
  }

  fun updateCustomerProfile(name: String, email: String, address: String, city: String, pincode: String) {
    val phone = _session.value.customerPhone ?: return
    updateDatabase { db ->
      db.copy(
        customers =
          db.customers.map {
            if (it.phone == phone) {
              it.copy(
                name = name.trim(),
                email = email.trim(),
                address = address.trim(),
                city = city.trim(),
                pincode = pincode.trim(),
              )
            } else it
          }
      )
    }
  }

  fun toggleWishlist(productId: String): Boolean {
    val phone = _session.value.customerPhone ?: "guest"
    var added = false
    updateDatabase { db ->
      val existing = db.customers.firstOrNull { it.phone == phone }
      val updatedCustomers =
        if (existing != null) {
          db.customers.map { c ->
            if (c.phone == phone) {
              val next =
                if (c.wishlistIds.contains(productId)) {
                  added = false
                  c.wishlistIds - productId
                } else {
                  added = true
                  c.wishlistIds + productId
                }
              c.copy(wishlistIds = next)
            } else c
          }
        } else {
          added = true
          db.customers + CustomerAccount(phone = phone, name = "Guest Shopper", wishlistIds = listOf(productId))
        }
      db.copy(customers = updatedCustomers)
    }
    return added
  }

  fun getWishlistIds(): Set<String> {
    val phone = _session.value.customerPhone ?: "guest"
    return _database.value.customers.firstOrNull { it.phone == phone }?.wishlistIds?.toSet() ?: emptySet()
  }

  // ---------------- REVIEWS & NOTIFICATIONS ----------------

  fun submitReview(productId: String, customerName: String, customerPhone: String, rating: Int, comment: String, photoUris: List<String>) {
    val normalizedPhone = SecurityUtils.normalizeIndianPhone(customerPhone)
    val db = _database.value
    val verified =
      normalizedPhone.isNotBlank() &&
        db.orders.any { o ->
          o.customerPhone == normalizedPhone &&
            o.status != OrderStatus.CANCELLED &&
            o.items.any { it.productId == productId }
        }
    val review =
      ProductReview(
        id = "rev_${System.currentTimeMillis()}",
        productId = productId,
        customerName = customerName.trim().ifBlank { "Verified Gift Lover" },
        customerPhone = normalizedPhone,
        rating = rating.coerceIn(1, 5),
        comment = comment.trim(),
        photoUris = photoUris,
        verifiedPurchase = verified,
      )
    updateDatabase { cur ->
      val allReviews = listOf(review) + cur.reviews
      val prodReviews = allReviews.filter { it.productId == productId }
      val avg = if (prodReviews.isEmpty()) 4.7 else prodReviews.map { it.rating }.average()
      cur.copy(
        reviews = allReviews,
        products =
          cur.products.map { p ->
            if (p.id == productId) p.copy(ratingAvg = (avg * 10).toInt() / 10.0, ratingCount = prodReviews.size)
            else p
          },
      )
    }
  }

  fun toggleReviewLike(reviewId: String) {
    val actor = _session.value.customerPhone ?: "guest"
    updateDatabase { db ->
      db.copy(
        reviews =
          db.reviews.map { r ->
            if (r.id == reviewId) {
              val already = r.likedByPhones.contains(actor)
              r.copy(
                likesCount = if (already) (r.likesCount - 1).coerceAtLeast(0) else r.likesCount + 1,
                likedByPhones = if (already) r.likedByPhones - actor else r.likedByPhones + actor,
              )
            } else r
          }
      )
    }
  }

  fun markAllNotificationsRead() {
    updateDatabase { db ->
      db.copy(notifications = db.notifications.map { it.copy(isRead = true) })
    }
  }

  // ---------------- SELLER PORTAL ----------------

  fun registerSeller(
    username: String,
    phone: String,
    pin: String,
    shopName: String,
    ownerName: String,
    pickupAddress: String,
  ): Pair<SellerAccount?, String> {
    val cleanUser = username.trim().lowercase()
    val cleanPhone = SecurityUtils.normalizeIndianPhone(phone)
    if (cleanUser.length < 3) return null to "Username must be at least 3 characters."
    if (cleanPhone.length != 10) return null to "Enter a valid 10-digit mobile number."
    if (pin.length < 4) return null to "PIN must be at least 4 digits."

    val exists = _database.value.sellers.any { it.username.equals(cleanUser, true) || it.phone == cleanPhone }
    if (exists) return null to "Seller username or phone is already registered."

    val salt = SecurityUtils.generateSaltBase64()
    val hash = SecurityUtils.hashPinPbkdf2(pin, salt)
    val seller =
      SellerAccount(
        id = "sel_${System.currentTimeMillis()}",
        username = cleanUser,
        phone = cleanPhone,
        pinHash = hash,
        pinSalt = salt,
        shopName = shopName.trim(),
        ownerName = ownerName.trim(),
        pickupAddress = pickupAddress.trim(),
        status = SellerStatus.PENDING,
      )
    updateDatabase { db ->
      db.copy(
        sellers = listOf(seller) + db.sellers,
        auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", seller.username, "SELLER_REGISTER", "New seller ${seller.shopName}")) + db.auditLogs,
      )
    }
    updateSession { it.copy(activeSellerId = seller.id) }
    return seller to "Seller account created! Pending owner approval."
  }

  fun loginSeller(identifier: String, pin: String): Pair<SellerAccount?, String> {
    val clean = identifier.trim().lowercase()
    val phone = SecurityUtils.normalizeIndianPhone(clean)
    val seller =
      _database.value.sellers.firstOrNull {
        it.username.lowercase() == clean || (phone.length == 10 && it.phone == phone)
      } ?: return null to "Seller account not found."
    if (!SecurityUtils.verifyPinPbkdf2(pin, seller.pinSalt, seller.pinHash)) {
      return null to "Invalid Seller PIN."
    }
    if (seller.status == SellerStatus.SUSPENDED) {
      return null to "This seller account is currently suspended."
    }
    updateSession { it.copy(activeSellerId = seller.id) }
    return seller to "Welcome back, ${seller.shopName}!"
  }

  fun logoutSeller() {
    updateSession { it.copy(activeSellerId = null) }
  }

  fun updateSellerProfile(sellerId: String, shopName: String, pickupAddress: String, bankAccount: String, ifscCode: String, upiId: String, pan: String, aadhaarLast4: String) {
    updateDatabase { db ->
      db.copy(
        sellers =
          db.sellers.map {
            if (it.id == sellerId) {
              it.copy(
                shopName = shopName.trim(),
                pickupAddress = pickupAddress.trim(),
                bankAccount = bankAccount.trim(),
                ifscCode = ifscCode.trim().uppercase(),
                upiId = upiId.trim(),
                panNumber = pan.trim().uppercase(),
                aadhaarLast4 = aadhaarLast4.filter { ch -> ch.isDigit() }.take(4),
              )
            } else it
          }
      )
    }
  }

  fun computeSellerSettlementCycles(seller: SellerAccount): Pair<SettlementCycleStats, SettlementCycleStats> {
    val now = System.currentTimeMillis()
    val weekMs = 7L * 24L * 60L * 60L * 1000L
    val currentStart = now - weekMs
    val previousStart = now - (2 * weekMs)

    val orders = _database.value.orders.filter { it.status != OrderStatus.CANCELLED }

    fun statsForWindow(cycleId: String, label: String, startMs: Long, endMs: Long): SettlementCycleStats {
      var gross = 0.0
      var count = 0
      orders.forEach { o ->
        if (o.createdAt in startMs..endMs) {
          val sellerSum = o.items.filter { it.sellerId == seller.id }.sumOf { it.unitPrice * it.quantity }
          if (sellerSum > 0) {
            gross += sellerSum
            count++
          }
        }
      }
      val commission = gross * (seller.commissionPercent / 100.0)
      val net = (gross - commission).coerceAtLeast(0.0)
      return SettlementCycleStats(
        cycleId = cycleId,
        cycleLabel = label,
        grossSales = gross,
        commissionAmount = commission,
        netPayout = net,
        orderCount = count,
        isPaid = seller.paidCycles.contains(cycleId),
      )
    }

    val currentCycleId = "cycle_current_${now / weekMs}"
    val prevCycleId = "cycle_prev_${(now / weekMs) - 1}"
    return statsForWindow(currentCycleId, "Current 7-Day Cycle", currentStart, now) to
      statsForWindow(prevCycleId, "Previous 7-Day Cycle", previousStart, currentStart - 1)
  }

  // ---------------- OWNER & ADMIN PANEL ----------------

  fun hasOwnerPinSetup(): Boolean =
    _database.value.adminStaff.any { it.role == AdminRole.OWNER }

  fun setupOwnerPin(pin: String, ownerDisplayName: String = "A1 SUVANKAR S"): Boolean {
    if (pin.length < 4) return false
    val salt = SecurityUtils.generateSaltBase64()
    val hash = SecurityUtils.hashPinPbkdf2(pin, salt)
    val owner =
      AdminStaff(
        id = "admin_owner",
        username = "owner",
        displayName = ownerDisplayName,
        role = AdminRole.OWNER,
        pinHash = hash,
        pinSalt = salt,
        permissions = AdminPermissions.ALL.map { it.first }.toSet(),
      )
    updateDatabase { db ->
      val filtered = db.adminStaff.filterNot { it.role == AdminRole.OWNER }
      db.copy(
        adminStaff = listOf(owner) + filtered,
        auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", ownerDisplayName, "OWNER_PIN_SETUP", "Owner PBKDF2 PIN configured")) + db.auditLogs,
      )
    }
    updateSession { it.copy(activeAdminId = owner.id) }
    return true
  }

  fun loginAdmin(usernameOrOwner: String, pin: String): Pair<AdminStaff?, String> {
    val clean = usernameOrOwner.trim().lowercase().ifBlank { "owner" }
    val staff =
      _database.value.adminStaff.firstOrNull {
        it.username.lowercase() == clean || (clean == "owner" && it.role == AdminRole.OWNER)
      } ?: return null to "Admin account not found."
    if (!SecurityUtils.verifyPinPbkdf2(pin, staff.pinSalt, staff.pinHash)) {
      updateDatabase { db ->
        db.copy(auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", clean, "ADMIN_LOGIN_FAILED", "Invalid PIN attempt")) + db.auditLogs)
      }
      return null to "Incorrect PIN."
    }
    updateSession { it.copy(activeAdminId = staff.id) }
    updateDatabase { db ->
      db.copy(auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", staff.username, "ADMIN_LOGIN", "Logged in as ${staff.role.name}")) + db.auditLogs)
    }
    return staff to "Authenticated as ${staff.displayName}"
  }

  fun logoutAdmin() {
    updateSession { it.copy(activeAdminId = null) }
  }

  fun createOrUpdateStaffAdmin(username: String, displayName: String, pin: String, permissions: Set<String>) {
    val salt = SecurityUtils.generateSaltBase64()
    val hash = SecurityUtils.hashPinPbkdf2(pin, salt)
    val staff =
      AdminStaff(
        id = "staff_${System.currentTimeMillis()}",
        username = username.trim().lowercase(),
        displayName = displayName.trim(),
        role = AdminRole.STAFF,
        pinHash = hash,
        pinSalt = salt,
        permissions = permissions,
      )
    updateDatabase { db ->
      db.copy(
        adminStaff = db.adminStaff + staff,
        auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", "OWNER", "STAFF_CREATED", "Created staff ${staff.username}")) + db.auditLogs,
      )
    }
  }

  fun deleteStaffAdmin(staffId: String) {
    updateDatabase { db ->
      db.copy(adminStaff = db.adminStaff.filterNot { it.id == staffId && it.role != AdminRole.OWNER })
    }
  }

  // CRUD helpers for Products, Orders, Categories, Banners, Welcome Slides, Sellers, Themes, Branding, Settings
  fun saveProduct(product: Product) {
    updateDatabase { db ->
      val exists = db.products.any { it.id == product.id }
      val next = if (exists) db.products.map { if (it.id == product.id) product else it } else listOf(product) + db.products
      db.copy(products = next)
    }
  }

  fun deleteProduct(productId: String) {
    updateDatabase { db -> db.copy(products = db.products.filterNot { it.id == productId }) }
  }

  fun updateOrderStatus(orderId: String, status: OrderStatus, paymentStatus: PaymentStatus? = null) {
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map {
            if (it.id == orderId) it.copy(status = status, paymentStatus = paymentStatus ?: it.paymentStatus)
            else it
          }
      )
    }
  }

  fun bookCourier(orderId: String, courierName: String, awbNumber: String, trackingUrl: String) {
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map {
            if (it.id == orderId) {
              it.copy(
                courierPartner = courierName,
                awbNumber = awbNumber.trim(),
                trackingUrl = trackingUrl.trim(),
                status = OrderStatus.SHIPPED,
              )
            } else it
          }
      )
    }
  }

  fun addCustomCourierCompany(name: String, urlTemplate: String) {
    val company = CourierCompany(
      id = "c_${System.currentTimeMillis()}",
      name = name.trim(),
      trackingUrlTemplate = urlTemplate.trim(),
      isCustom = true,
    )
    updateDatabase { db -> db.copy(courierCompanies = db.courierCompanies + company) }
  }

  fun deleteOrder(orderId: String) {
    updateDatabase { db -> db.copy(orders = db.orders.filterNot { it.id == orderId }) }
  }

  fun clearAllOrders() {
    updateDatabase { db -> db.copy(orders = emptyList()) }
  }

  fun deleteReview(reviewId: String) {
    updateDatabase { db -> db.copy(reviews = db.reviews.filterNot { it.id == reviewId }) }
  }

  fun saveCategory(category: CategoryItem) {
    updateDatabase { db ->
      val exists = db.categories.any { it.id == category.id }
      val next = if (exists) db.categories.map { if (it.id == category.id) category else it } else db.categories + category
      db.copy(categories = next.sortedBy { it.sortOrder })
    }
  }

  fun deleteCategory(categoryId: String) {
    if (categoryId == "all") return
    updateDatabase { db -> db.copy(categories = db.categories.filterNot { it.id == categoryId }) }
  }

  fun moveCategoryOrder(categoryId: String, direction: Int) {
    updateDatabase { db ->
      val list = db.categories.sortedBy { it.sortOrder }.toMutableList()
      val idx = list.indexOfFirst { it.id == categoryId }
      val targetIdx = idx + direction
      if (idx in list.indices && targetIdx in list.indices && list[idx].id != "all" && list[targetIdx].id != "all") {
        val item = list.removeAt(idx)
        list.add(targetIdx, item)
        db.copy(categories = list.mapIndexed { i, c -> c.copy(sortOrder = i) })
      } else db
    }
  }

  fun saveBanner(banner: HeroBanner) {
    updateDatabase { db ->
      val exists = db.banners.any { it.id == banner.id }
      val next = if (exists) db.banners.map { if (it.id == banner.id) banner else it } else db.banners + banner
      db.copy(banners = next.sortedBy { it.sortOrder })
    }
  }

  fun deleteBanner(bannerId: String) {
    updateDatabase { db -> db.copy(banners = db.banners.filterNot { it.id == bannerId }) }
  }

  fun moveBannerOrder(bannerId: String, direction: Int) {
    updateDatabase { db ->
      val list = db.banners.sortedBy { it.sortOrder }.toMutableList()
      val idx = list.indexOfFirst { it.id == bannerId }
      val target = idx + direction
      if (idx in list.indices && target in list.indices) {
        val item = list.removeAt(idx)
        list.add(target, item)
        db.copy(banners = list.mapIndexed { i, b -> b.copy(sortOrder = i) })
      } else db
    }
  }

  fun saveWelcomeSlide(slide: WelcomeSlide) {
    updateDatabase { db ->
      val exists = db.welcomeSlides.any { it.id == slide.id }
      val next = if (exists) db.welcomeSlides.map { if (it.id == slide.id) slide else it } else db.welcomeSlides + slide
      db.copy(welcomeSlides = next)
    }
  }

  fun deleteWelcomeSlide(slideId: String) {
    updateDatabase { db -> db.copy(welcomeSlides = db.welcomeSlides.filterNot { it.id == slideId }) }
  }

  fun updateSellerAdminSettings(sellerId: String, status: SellerStatus, commissionPercent: Double, canAddVideo: Boolean) {
    updateDatabase { db ->
      db.copy(
        sellers =
          db.sellers.map {
            if (it.id == sellerId) {
              it.copy(
                status = status,
                commissionPercent = commissionPercent.coerceIn(0.0, 50.0),
                canAddProductVideos = canAddVideo,
              )
            } else it
          }
      )
    }
  }

  fun markSellerCyclePaid(sellerId: String, cycleId: String) {
    updateDatabase { db ->
      db.copy(
        sellers =
          db.sellers.map {
            if (it.id == sellerId && !it.paidCycles.contains(cycleId)) {
              it.copy(paidCycles = it.paidCycles + cycleId)
            } else it
          }
      )
    }
  }

  fun updateTheme(themeConfig: ThemeConfig) {
    updateDatabase { it.copy(themeConfig = themeConfig) }
  }

  fun updateShopConfig(transform: (ShopConfig) -> ShopConfig) {
    updateDatabase { it.copy(shopConfig = transform(it.shopConfig)) }
  }
}

data class CartPricing(
  val subtotal: Double,
  val mrpTotal: Double,
  val savings: Double,
  val deliveryFee: Double,
  val total: Double,
)
