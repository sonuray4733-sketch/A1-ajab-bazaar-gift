package com.example.data.repository

import android.content.Context
import com.example.data.model.*
import com.example.data.security.GoogleAuthHelper
import com.example.data.security.OtpChallengeResult
import com.example.data.security.OtpDeliveryChannel
import com.example.data.security.SecurityUtils
import com.example.data.security.VerifiedGoogleProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference

class StoreRepository(private val context: Context) {

  private val dataDir: File by lazy { File(context.filesDir, "data").apply { mkdirs() } }
  private val dbFile: File get() = File(dataDir, "db.json")
  private val ordersBackupFile: File get() = File(dataDir, "orders_backup.json")
  private val productsBackupFile: File get() = File(dataDir, "products_backup.json")
  private val pendingProductsFile: File get() = File(dataDir, "pending_local_products.json")
  private val bannersBackupFile: File get() = File(dataDir, "banners_backup.json")
  private val sellersBackupFile: File get() = File(dataDir, "sellers_backup.json")
  private val logoBackupFile: File get() = File(dataDir, "logo_backup.txt")
  private val adsBackupFile: File get() = File(dataDir, "ads_backup.json")
  private val sessionsFile: File get() = File(dataDir, "sessions.json")

  private val lock = Any()
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val pendingDbSnapshot = AtomicReference<StoreDatabase?>(null)
  private val pendingSessionSnapshot = AtomicReference<SessionData?>(null)
  private val pendingAdImpressions = ConcurrentLinkedQueue<Pair<String, String>>()
  private val pendingLocalProducts = ConcurrentHashMap<String, Product>()
  private val pendingDeletedProductIds = ConcurrentHashMap.newKeySet<String>()
  private val pendingLocalNotifications = ConcurrentHashMap<String, StoreNotification>()
  private val pendingLocalBanners = ConcurrentHashMap<String, HeroBanner>()
  private val pendingDeletedBannerIds = ConcurrentHashMap.newKeySet<String>()
  private val pendingLocalSellers = ConcurrentHashMap<String, SellerAccount>()
  private val pendingDeletedSellerIds = ConcurrentHashMap.newKeySet<String>()

  @Volatile
  private var pendingLocalShopConfig: ShopConfig? = null

  @Volatile
  private var pendingLocalThemeConfig: ThemeConfig? = null

  @Volatile
  private var hasRemoteAppTheme: Boolean = false

  @Volatile
  private var dbWriteJob: Job? = null

  @Volatile
  private var sessionWriteJob: Job? = null

  @Volatile
  private var impressionFlushJob: Job? = null

  @Volatile
  private var cloudBootstrapped = false

  @Volatile
  private var initialSeedTriggered = false

  @Volatile
  private var isLoadedFromDisk = false

  @Volatile
  private var hasLocalDbMutation = false

  @Volatile
  private var hasLocalSessionMutation = false

  private val _permissionAlerts = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val permissionAlerts: SharedFlow<String> = _permissionAlerts.asSharedFlow()

  val firestoreBridge: FirestoreWebBridge by lazy {
    FirestoreWebBridge(
      context = context.applicationContext,
      onCollectionUpdate = ::handleRemoteCollectionUpdate,
      onScopedOrdersUpdate = ::handleScopedCustomerOrdersUpdate,
      onSettingsUpdate = ::handleRemoteSettingsUpdate,
      onNeedsInitialSeed = ::seedInitialCatalogToCloud,
      onPermissionDeniedEvent = { _, _, msg ->
        _permissionAlerts.tryEmit(msg.ifBlank { "Permission denied: Owner or Admin role required." })
      },
    )
  }

  val syncStatus: StateFlow<FirestoreSyncStatus> get() = firestoreBridge.status
  val authSession: StateFlow<FirebaseUserSession> get() = firestoreBridge.authSession
  val isAdminOrOwnerSignedIn: Boolean get() = authSession.value.isAdminOrOwner

  private val _database =
    MutableStateFlow(
      StoreDatabase(
        shopConfig =
          ShopConfig(
            splashPromo = SplashPromoCache.load(context)?.config ?: SplashPromoConfig()
          )
      )
    )
  val database: StateFlow<StoreDatabase> = _database.asStateFlow()

  private val _session = MutableStateFlow(SessionData())
  val session: StateFlow<SessionData> = _session.asStateFlow()

  init {
    ioScope.launch {
      ensureDiskLoadedLocked()
      syncAdCampaignLifecycles()
    }
    ioScope.launch {
      var prevPrivileged = false
      authSession.collect { session ->
        if (session.isAdminOrOwner && !prevPrivileged) {
          flushPendingSellerMutationsToCloud()
        }
        prevPrivileged = session.isAdminOrOwner
      }
    }
  }

  fun refreshAuthTokenAndRole() {
    firestoreBridge.refreshAuthTokenAndRole()
  }

  suspend fun refreshAuthTokenAndRoleAsync(): AuthActionOutcome =
    firestoreBridge.refreshAuthTokenAndRoleAsync()

  fun authDiagnosticsText(): String {
    val s = authSession.value
    val emailPart = s.email.ifBlank { "(none)" }
    val uidPart = s.uid?.ifBlank { "(none)" } ?: "(none)"
    return "Email: $emailPart | UID: $uidPart | Role: ${s.role.wireValue} | Check users/$uidPart on (default) DB"
  }

  private fun adminDeniedError(actionName: String = "perform this action"): String =
    localized(
      "Permission denied: Owner or Admin role required to $actionName. (${authDiagnosticsText()})",
      "অনুমতি নেই: শুধুমাত্র ওনার বা অ্যাডমিন অ্যাকাউন্ট এটি করতে পারবেন। (${authDiagnosticsText()})",
    )

  private fun requireAdminOrOwner(actionName: String = "perform this action"): Boolean {
    if (isAdminOrOwnerSignedIn) return true
    _permissionAlerts.tryEmit(adminDeniedError(actionName))
    return false
  }

  private fun ensureDiskLoadedLocked() {
    if (isLoadedFromDisk) return
    synchronized(lock) {
      if (isLoadedFromDisk) return
      val loadedDb = loadOrInitDatabase()
      val loadedSession = loadSession()
      if (!hasLocalDbMutation) {
        _database.value = loadedDb
      }
      if (!hasLocalSessionMutation) {
        _session.value = loadedSession
      }
      isLoadedFromDisk = true
    }
  }

  private fun nextUpdatedAt(prev: Long = 0L): Long =
    System.currentTimeMillis().coerceAtLeast(prev + 1L)

  private fun loadPendingProductQueueFromDisk() {
    if (!pendingProductsFile.exists()) return
    runCatching {
      val root = JSONObject(pendingProductsFile.readText())
      root.optJSONArray("upserts")?.let { arr ->
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { obj ->
            val prod = StoreJsonCodec.decodeProduct(obj)
            if (prod.id.isNotBlank()) pendingLocalProducts[prod.id] = prod
          }
        }
      }
      root.optJSONArray("deletes")?.let { arr ->
        for (i in 0 until arr.length()) {
          val id = arr.optString(i).trim()
          if (id.isNotBlank()) pendingDeletedProductIds.add(id)
        }
      }
      root.optJSONArray("notifications")?.let { arr ->
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { obj ->
            val notif = StoreJsonCodec.decodeNotification(obj)
            if (notif.id.isNotBlank()) pendingLocalNotifications[notif.id] = notif
          }
        }
      }
      root.optJSONArray("bannersUpserts")?.let { arr ->
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { obj ->
            val banner = StoreJsonCodec.decodeBanner(obj)
            if (banner.id.isNotBlank()) pendingLocalBanners[banner.id] = banner
          }
        }
      }
      root.optJSONArray("bannersDeletes")?.let { arr ->
        for (i in 0 until arr.length()) {
          val id = arr.optString(i).trim()
          if (id.isNotBlank()) pendingDeletedBannerIds.add(id)
        }
      }
      root.optJSONArray("sellersUpserts")?.let { arr ->
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { obj ->
            val seller = StoreJsonCodec.decodeSeller(obj)
            if (seller.id.isNotBlank()) pendingLocalSellers[seller.id] = seller
          }
        }
      }
      root.optJSONArray("sellersDeletes")?.let { arr ->
        for (i in 0 until arr.length()) {
          val id = arr.optString(i).trim()
          if (id.isNotBlank()) pendingDeletedSellerIds.add(id)
        }
      }
      root.optJSONObject("pendingShopConfig")?.let { cfgObj ->
        pendingLocalShopConfig = StoreJsonCodec.decodeShopConfig(cfgObj)
      }
    }
  }

  private fun persistPendingProductQueueToDisk() {
    runCatching {
      val root = JSONObject().apply {
        put("upserts", JSONArray(pendingLocalProducts.values.map { StoreJsonCodec.encodeProduct(it) }))
        put("deletes", JSONArray(pendingDeletedProductIds.toList()))
        put("notifications", JSONArray(pendingLocalNotifications.values.map { StoreJsonCodec.encodeNotification(it) }))
        put("bannersUpserts", JSONArray(pendingLocalBanners.values.map { StoreJsonCodec.encodeBanner(it) }))
        put("bannersDeletes", JSONArray(pendingDeletedBannerIds.toList()))
        put("sellersUpserts", JSONArray(pendingLocalSellers.values.map { StoreJsonCodec.encodeSeller(it) }))
        put("sellersDeletes", JSONArray(pendingDeletedSellerIds.toList()))
        pendingLocalShopConfig?.let { put("pendingShopConfig", StoreJsonCodec.encodeShopConfig(it)) }
      }
      pendingProductsFile.writeText(root.toString())
    }
  }

  private fun mergePendingProducts(products: List<Product>): List<Product> {
    val deleted = pendingDeletedProductIds
    val filteredRemote = products.filterNot { deleted.contains(it.id) }
    val byId = LinkedHashMap<String, Product>()
    filteredRemote.forEach { byId[it.id] = it }
    pendingLocalProducts.values.forEach { local ->
      if (!deleted.contains(local.id)) {
        val remote = byId[local.id]
        if (remote == null || local.updatedAt >= remote.updatedAt) {
          byId[local.id] = local
        }
      }
    }
    return byId.values.sortedByDescending { it.submittedAt.coerceAtLeast(it.createdAt) }
  }

  private fun mergePendingSellers(sellers: List<SellerAccount>): List<SellerAccount> {
    val deleted = pendingDeletedSellerIds
    val filteredRemote = sellers.filterNot { deleted.contains(it.id) }
    val byId = LinkedHashMap<String, SellerAccount>()
    filteredRemote.forEach { byId[it.id] = it }
    pendingLocalSellers.values.forEach { local ->
      if (!deleted.contains(local.id)) {
        val remote = byId[local.id]
        if (remote == null || local.updatedAt >= remote.updatedAt) {
          byId[local.id] = local
        }
      }
    }
    return byId.values.toList()
  }

  private fun mergePendingBanners(banners: List<HeroBanner>): List<HeroBanner> {
    val deleted = pendingDeletedBannerIds
    val filteredRemote = banners.filterNot { deleted.contains(it.id) }
    val byId = LinkedHashMap<String, HeroBanner>()
    filteredRemote.forEach { byId[it.id] = it }
    pendingLocalBanners.values.forEach { local ->
      if (!deleted.contains(local.id)) {
        val remote = byId[local.id]
        if (remote == null || local.updatedAt >= remote.updatedAt) {
          byId[local.id] = local
        }
      }
    }
    return byId.values.sortedBy { it.sortOrder }
  }

  private fun productsSyncEquivalent(local: Product, remote: Product): Boolean =
    local.stock == remote.stock &&
      local.isEnabled == remote.isEnabled &&
      local.approvalStatus == remote.approvalStatus &&
      local.rejectionReason == remote.rejectionReason &&
      local.price == remote.price &&
      local.mrp == remote.mrp &&
      local.name == remote.name &&
      local.submittedAt == remote.submittedAt &&
      local.reviewedAt == remote.reviewedAt &&
      local.updatedAt <= remote.updatedAt

  private fun sellersSyncEquivalent(local: SellerAccount, remote: SellerAccount): Boolean =
    local.status == remote.status &&
      local.commissionPercent == remote.commissionPercent &&
      local.canAddProductVideos == remote.canAddProductVideos &&
      local.shopName == remote.shopName &&
      local.ownerName == remote.ownerName &&
      local.phone == remote.phone &&
      local.email == remote.email &&
      local.pickupAddress == remote.pickupAddress &&
      local.upiId == remote.upiId &&
      local.bankAccount == remote.bankAccount &&
      local.ifscCode == remote.ifscCode &&
      local.paidCycles == remote.paidCycles &&
      local.updatedAt <= remote.updatedAt

  private fun shopConfigSyncEquivalent(local: ShopConfig, remote: ShopConfig): Boolean =
    local.shopName == remote.shopName &&
      local.globalSellerVideoEnabled == remote.globalSellerVideoEnabled &&
      local.customerCancelPolicy == remote.customerCancelPolicy &&
      local.homepageSections == remote.homepageSections &&
      local.onlinePaymentDiscount == remote.onlinePaymentDiscount &&
      local.featuredDiscount == remote.featuredDiscount &&
      local.seasonalEffect == remote.seasonalEffect &&
      local.freeDeliveryAbove == remote.freeDeliveryAbove &&
      local.defaultDeliveryCharge == remote.defaultDeliveryCharge &&
      local.upiId == remote.upiId &&
      local.updatedAt <= remote.updatedAt

  private fun flushPendingSellerMutationsToCloud() {
    if (!isAdminOrOwnerSignedIn) return
    val upserts = pendingLocalProducts.values.toList()
    val deletes = pendingDeletedProductIds.toList()
    val notifs = pendingLocalNotifications.values.toList()
    val bannerUpserts = pendingLocalBanners.values.toList()
    val bannerDeletes = pendingDeletedBannerIds.toList()
    val sellerUpserts = pendingLocalSellers.values.toList()
    val sellerDeletes = pendingDeletedSellerIds.toList()
    val pendingCfg = pendingLocalShopConfig
    if (upserts.isNotEmpty()) {
      syncCollectionDocs(
        "products",
        upserts.map { it.id to StoreJsonCodec.encodeProduct(it) },
        silentOnPermissionDenied = true,
      )
    }
    if (bannerUpserts.isNotEmpty()) {
      syncCollectionDocs(
        "banners",
        bannerUpserts.map { it.id to StoreJsonCodec.encodeBanner(it) },
        silentOnPermissionDenied = true,
      )
    }
    if (sellerUpserts.isNotEmpty()) {
      syncCollectionDocs(
        "sellers",
        sellerUpserts.map { it.id to StoreJsonCodec.encodeSeller(it) },
        silentOnPermissionDenied = true,
      )
    }
    if (notifs.isNotEmpty()) {
      syncCollectionDocs(
        "notifications",
        notifs.map { it.id to StoreJsonCodec.encodeNotification(it) },
        silentOnPermissionDenied = true,
      )
    }
    val allDeletes = buildList {
      deletes.forEach { add("products" to it) }
      bannerDeletes.forEach { add("banners" to it) }
      sellerDeletes.forEach { add("sellers" to it) }
    }
    if (allDeletes.isNotEmpty()) {
      val ops = JSONArray()
      allDeletes.forEach { (col, pid) ->
        ops.put(JSONObject().apply { put("op", "delete"); put("col", col); put("id", pid) })
      }
      firestoreBridge.batchWrite(ops, silentOnPermissionDenied = true)
    }
    if (pendingCfg != null) {
      firestoreBridge.setDoc("store_settings", "shop_config", StoreJsonCodec.encodeShopConfig(pendingCfg), silentOnPermissionDenied = true)
    }
  }

  private fun loadOrInitDatabase(): StoreDatabase {
    loadPendingProductQueueFromDisk()
    val cachedSplash = SplashPromoCache.load(context)
    if (dbFile.exists()) {
      runCatching {
        val raw = dbFile.readText()
        if (raw.isNotBlank()) {
          val decoded = StoreJsonCodec.decodeDatabase(raw)
          val pendingCfg = pendingLocalShopConfig
          val chosenShopConfig =
            if (pendingCfg != null && pendingCfg.updatedAt >= decoded.shopConfig.updatedAt) {
              pendingCfg
            } else {
              decoded.shopConfig
            }
          val withPending = decoded.copy(
            shopConfig = chosenShopConfig,
            products = mergePendingProducts(decoded.products),
            banners = mergePendingBanners(decoded.banners),
            sellers = mergePendingSellers(decoded.sellers),
            notifications = (pendingLocalNotifications.values + decoded.notifications).distinctBy { it.id }.sortedByDescending { it.createdAt },
          )
          return if (cachedSplash != null && cachedSplash.config.updatedAt > withPending.shopConfig.splashPromo.updatedAt) {
            withPending.copy(shopConfig = withPending.shopConfig.copy(splashPromo = cachedSplash.config))
          } else {
            SplashPromoCache.save(context, withPending.shopConfig.splashPromo, withPending.shopConfig)
            withPending
          }
        }
      }
    }
    val base = StoreSeedData.createInitialDatabase()
    val initial =
      if (cachedSplash != null && cachedSplash.config.updatedAt > 0L) {
        base.copy(shopConfig = base.shopConfig.copy(splashPromo = cachedSplash.config))
      } else {
        SplashPromoCache.save(context, base.shopConfig.splashPromo, base.shopConfig)
        base
      }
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
    val updated: StoreDatabase
    synchronized(lock) {
      ensureDiskLoadedLocked()
      val current = _database.value
      updated = transform(current)
      if (updated === current) return
      hasLocalDbMutation = true
      _database.value = updated
    }
    persistDatabaseLocked(updated)
  }

  private fun updateSession(transform: (SessionData) -> SessionData) {
    val updated: SessionData
    synchronized(lock) {
      ensureDiskLoadedLocked()
      val current = _session.value
      updated = transform(current)
      if (updated === current) return
      hasLocalSessionMutation = true
      _session.value = updated
    }
    pendingSessionSnapshot.set(updated)
    if (sessionWriteJob?.isActive != true) {
      sessionWriteJob = ioScope.launch {
        delay(120L)
        val snap = pendingSessionSnapshot.getAndSet(null) ?: return@launch
        runCatching { sessionsFile.writeText(StoreJsonCodec.encodeSession(snap)) }
      }
    }
  }

  private fun persistDatabaseLocked(db: StoreDatabase) {
    pendingDbSnapshot.set(db)
    if (dbWriteJob?.isActive != true) {
      dbWriteJob = ioScope.launch {
        delay(480L)
        val snap = pendingDbSnapshot.getAndSet(null) ?: return@launch
        writeDatabaseFilesToDisk(snap)
        // If another mutation landed while writing, flush once more cleanly
        pendingDbSnapshot.getAndSet(null)?.let { trailing ->
          writeDatabaseFilesToDisk(trailing)
        }
      }
    }
  }

  private fun writeDatabaseFilesToDisk(db: StoreDatabase) {
    runCatching {
      dbFile.writeText(StoreJsonCodec.encodeDatabase(db, compact = true))
      ordersBackupFile.writeText(StoreJsonCodec.encodeOrdersArray(db.orders))
      productsBackupFile.writeText(StoreJsonCodec.encodeProductsArray(db.products))
      bannersBackupFile.writeText(StoreJsonCodec.encodeBannersArray(db.banners))
      sellersBackupFile.writeText(StoreJsonCodec.encodeSellersArray(db.sellers))
      logoBackupFile.writeText(db.shopConfig.logoUri)
      adsBackupFile.writeText(AdPromotionEngine.encodeAdsBackup(db))
    }
  }

  fun getBackupFilePaths(): List<String> =
    listOf(dbFile, ordersBackupFile, productsBackupFile, bannersBackupFile, sellersBackupFile, adsBackupFile, sessionsFile)
      .filter { it.exists() }
      .map { "${it.name} (${it.length()} B)" }

  // ---------------- CLOUD FIRESTORE REAL-TIME SYNC ----------------

  fun seedCatalogToFirestoreNow() {
    if (!requireAdminOrOwner("sync catalog seed to Firestore")) return
    seedCatalogBatch(force = true)
  }

  private fun seedInitialCatalogToCloud() {
    if (!isAdminOrOwnerSignedIn) return
    seedCatalogBatch(force = false)
  }

  private fun seedCatalogBatch(force: Boolean) {
    if (!isAdminOrOwnerSignedIn) return
    if (!force && initialSeedTriggered) return
    initialSeedTriggered = true
    cloudBootstrapped = true

    val source = synchronized(lock) {
      ensureDiskLoadedLocked()
      val current = _database.value
      if (current.products.isEmpty()) StoreSeedData.createInitialDatabase().also {
        hasLocalDbMutation = true
        _database.value = it
        persistDatabaseLocked(it)
      } else current
    }

    val ops = JSONArray()
    fun addOp(col: String, id: String, data: JSONObject) {
      if (id.isBlank()) return
      ops.put(
        JSONObject().apply {
          put("op", "set")
          put("col", col)
          put("id", id)
          put("data", data)
        }
      )
    }

    addOp("store_settings", "shop_config", StoreJsonCodec.encodeShopConfig(source.shopConfig))
    addOp("store_settings", "splash_promo", StoreJsonCodec.encodeSplashPromo(source.shopConfig.splashPromo))
    addOp("store_settings", "seasonal_theme", StoreJsonCodec.encodeSeasonalEffect(source.shopConfig.seasonalEffect))
    addOp("settings", "app_theme", StoreJsonCodec.encodeThemeConfig(source.themeConfig))
    addOp("store_settings", "ad_settings", AdJsonCodec.encodeAdSettings(source.advertisementSettings))
    addOp("store_settings", "app_update", StoreJsonCodec.encodeAppUpdateInfo(source.appUpdateInfo))
    addOp("settings", "payout_rules", StoreJsonCodec.encodePayoutRules(source.payoutRules))
    addOp(
      "store_settings",
      "bootstrap_meta",
      JSONObject().apply {
        put("seededAt", System.currentTimeMillis())
        put("version", 1)
      },
    )

    source.categories.forEach { addOp("categories", it.id, StoreJsonCodec.encodeCategory(it)) }
    source.products.forEach { addOp("products", it.id, StoreJsonCodec.encodeProduct(it)) }
    source.banners.forEach { addOp("banners", it.id, StoreJsonCodec.encodeBanner(it)) }
    source.welcomeSlides.forEach { addOp("welcome_slides", it.id, StoreJsonCodec.encodeWelcomeSlide(it)) }
    source.courierCompanies.forEach { addOp("couriers", it.id, StoreJsonCodec.encodeCourier(it)) }
    source.reviews.forEach { addOp("reviews", it.id, StoreJsonCodec.encodeReview(it)) }
    source.sellers.forEach { addOp("sellers", it.id, StoreJsonCodec.encodeSeller(it)) }
    source.adminStaff.forEach { addOp("admin_staff", it.id, StoreJsonCodec.encodeAdminStaff(it)) }
    source.notifications.forEach { addOp("notifications", it.id, StoreJsonCodec.encodeNotification(it)) }
    source.orders.forEach { addOp("orders", it.id, StoreJsonCodec.encodeOrder(it)) }
    source.customers.filter { it.phone.isNotBlank() }.forEach { addOp("customers", it.phone, StoreJsonCodec.encodeCustomer(it)) }
    source.promotionCampaigns.forEach { addOp("promotion_campaigns", it.id, AdJsonCodec.encodeCampaign(it)) }
    source.promotionPayments.forEach { addOp("promotion_payments", it.id, AdJsonCodec.encodePayment(it)) }
    source.supportChats.forEach { addOp("support_chats", it.id, StoreJsonCodec.encodeSupportChat(it)) }
    if (!force) {
      // payout_history is immutable (update/delete denied in firestore.rules), so only seed on empty DB.
      source.payoutHistory.forEach { addOp("payout_history", it.id, StoreJsonCodec.encodePayoutHistory(it)) }
    }

    firestoreBridge.batchWrite(ops)
  }

  private fun handleRemoteCollectionUpdate(collection: String, itemsJson: String, hasPendingWrites: Boolean) {
    val arr = runCatching { JSONArray(itemsJson) }.getOrNull() ?: return
    val alwaysAcceptEmptyFromServer =
      !hasPendingWrites && (
        collection == "banners" ||
          collection == "welcome_slides" ||
          collection == "orders" ||
          collection == "reviews" ||
          collection == "promotion_campaigns" ||
          collection == "sellers" ||
          collection == "payout_history"
        )
    if (arr.length() > 0 || alwaysAcceptEmptyFromServer) {
      cloudBootstrapped = true
    } else if (!cloudBootstrapped) {
      return
    }

    val objects = ArrayList<JSONObject>(arr.length())
    for (i in 0 until arr.length()) {
      arr.optJSONObject(i)?.let { objects.add(it) }
    }

    var changedNext: StoreDatabase? = null
    synchronized(lock) {
      ensureDiskLoadedLocked()
      val current = _database.value
      val next =
        when (collection) {
          "products" -> {
            val remoteProducts = objects.map(StoreJsonCodec::decodeProduct)
            val remoteById = remoteProducts.associateBy { it.id }
            var queueDirty = false
            // Only clear local pending guards when snapshot is server-confirmed (!hasPendingWrites)
            if (!hasPendingWrites) {
              pendingLocalProducts.entries.toList().forEach { (id, localProd) ->
                val remote = remoteById[id]
                if (remote != null && (productsSyncEquivalent(localProd, remote) || remote.updatedAt > localProd.updatedAt)) {
                  pendingLocalProducts.remove(id)
                  queueDirty = true
                }
              }
              pendingDeletedProductIds.toList().forEach { delId ->
                if (!remoteById.containsKey(delId)) {
                  pendingDeletedProductIds.remove(delId)
                  queueDirty = true
                }
              }
            }
            if (queueDirty) persistPendingProductQueueToDisk()
            current.copy(products = mergePendingProducts(remoteProducts))
          }
          "categories" -> {
            val cats = objects.map(StoreJsonCodec::decodeCategory).sortedBy { it.sortOrder }
            if (cats.isEmpty() && current.categories.isNotEmpty() && !cloudBootstrapped) current
            else current.copy(categories = cats)
          }
          "banners" -> {
            val remoteBanners = objects.map(StoreJsonCodec::decodeBanner)
            val remoteById = remoteBanners.associateBy { it.id }
            var bannerQueueDirty = false
            if (!hasPendingWrites) {
              pendingLocalBanners.entries.toList().forEach { (id, localBan) ->
                val remote = remoteById[id]
                if (remote != null && (bannersSyncEquivalent(localBan, remote) || remote.updatedAt > localBan.updatedAt)) {
                  pendingLocalBanners.remove(id)
                  bannerQueueDirty = true
                }
              }
              pendingDeletedBannerIds.toList().forEach { delId ->
                if (!remoteById.containsKey(delId)) {
                  pendingDeletedBannerIds.remove(delId)
                  bannerQueueDirty = true
                }
              }
            }
            if (bannerQueueDirty) persistPendingProductQueueToDisk()
            current.copy(banners = mergePendingBanners(remoteBanners))
          }
          "welcome_slides" -> current.copy(welcomeSlides = objects.map(StoreJsonCodec::decodeWelcomeSlide))
          "orders" -> current.copy(orders = objects.map(StoreJsonCodec::decodeOrder).sortedByDescending { it.createdAt })
          "reviews" -> current.copy(reviews = objects.map(StoreJsonCodec::decodeReview).sortedByDescending { it.createdAt })
          "sellers" -> {
            val remoteSellers = objects.map(StoreJsonCodec::decodeSeller)
            val remoteById = remoteSellers.associateBy { it.id }
            var sellerQueueDirty = false
            if (!hasPendingWrites) {
              pendingLocalSellers.entries.toList().forEach { (id, localSeller) ->
                val remote = remoteById[id]
                if (remote != null && (sellersSyncEquivalent(localSeller, remote) || remote.updatedAt > localSeller.updatedAt)) {
                  pendingLocalSellers.remove(id)
                  sellerQueueDirty = true
                }
              }
              pendingDeletedSellerIds.toList().forEach { delId ->
                if (!remoteById.containsKey(delId)) {
                  pendingDeletedSellerIds.remove(delId)
                  sellerQueueDirty = true
                }
              }
            }
            if (sellerQueueDirty) persistPendingProductQueueToDisk()
            current.copy(sellers = mergePendingSellers(remoteSellers))
          }
          "couriers" -> {
            val couriers = objects.map(StoreJsonCodec::decodeCourier)
            if (couriers.isEmpty()) current else current.copy(courierCompanies = couriers)
          }
          "promotion_campaigns" -> current.copy(promotionCampaigns = objects.map(AdJsonCodec::decodeCampaign).sortedByDescending { it.createdAt })
          "promotion_payments" -> current.copy(promotionPayments = objects.map(AdJsonCodec::decodePayment).sortedByDescending { it.createdAt })
          "notifications" -> {
            val remoteNotifs = objects.map(StoreJsonCodec::decodeNotification)
            val remoteIds = remoteNotifs.map { it.id }.toSet()
            var notifDirty = false
            if (!hasPendingWrites) {
              pendingLocalNotifications.keys.toList().forEach { nid ->
                if (remoteIds.contains(nid)) {
                  pendingLocalNotifications.remove(nid)
                  notifDirty = true
                }
              }
            }
            if (notifDirty) persistPendingProductQueueToDisk()
            val merged = (remoteNotifs + pendingLocalNotifications.values).distinctBy { it.id }.sortedByDescending { it.createdAt }
            current.copy(notifications = merged)
          }
          "admin_staff" -> {
            val staff = objects.map(StoreJsonCodec::decodeAdminStaff)
            if (staff.isEmpty() && current.adminStaff.isNotEmpty()) current else current.copy(adminStaff = staff)
          }
          "customers" -> current.copy(customers = objects.map(StoreJsonCodec::decodeCustomer))
          "support_chats" -> current.copy(supportChats = objects.map(StoreJsonCodec::decodeSupportChat).sortedBy { it.createdAt })
          "payout_history" -> {
            val remoteHistory = objects.map(StoreJsonCodec::decodePayoutHistory).sortedByDescending { it.paidAt }
            current.copy(payoutHistory = remoteHistory)
          }
          else -> current
        }
      if (next != current) {
        hasLocalDbMutation = true
        _database.value = next
        changedNext = next
      }
    }
    changedNext?.let(::persistDatabaseLocked)
  }

  private fun handleScopedCustomerOrdersUpdate(itemsJson: String, @Suppress("UNUSED_PARAMETER") hasPendingWrites: Boolean) {
    val arr = runCatching { JSONArray(itemsJson) }.getOrNull() ?: return
    val objects = ArrayList<JSONObject>(arr.length())
    for (i in 0 until arr.length()) {
      arr.optJSONObject(i)?.let { objects.add(it) }
    }
    val remoteOrders = objects.map(StoreJsonCodec::decodeOrder)
    val remoteIds = remoteOrders.map { it.id }.toSet()
    var changedNext: StoreDatabase? = null
    synchronized(lock) {
      ensureDiskLoadedLocked()
      val current = _database.value
      val localOnlyGuestOrUnsynced =
        current.orders.filter { !remoteIds.contains(it.id) && (it.userId.isNullOrBlank() || it.userId == authSession.value.uid) }
      val merged = (remoteOrders + localOnlyGuestOrUnsynced).sortedByDescending { it.createdAt }
      if (merged != current.orders) {
        val next = current.copy(orders = merged)
        hasLocalDbMutation = true
        _database.value = next
        changedNext = next
      }
    }
    changedNext?.let(::persistDatabaseLocked)
  }

  private fun handleRemoteSettingsUpdate(docId: String, docJson: String, hasPendingWrites: Boolean) {
    cloudBootstrapped = true
    val obj = runCatching { JSONObject(docJson) }.getOrNull() ?: return
    var changedNext: StoreDatabase? = null
    synchronized(lock) {
      ensureDiskLoadedLocked()
      val current = _database.value
      val next =
        when (docId) {
          "shop_config" -> {
            val decoded = StoreJsonCodec.decodeShopConfig(obj)
            val pendingCfg = pendingLocalShopConfig
            val baseCfg =
              if (pendingCfg != null) {
                if (!hasPendingWrites && (shopConfigSyncEquivalent(pendingCfg, decoded) || decoded.updatedAt > pendingCfg.updatedAt)) {
                  pendingLocalShopConfig = null
                  persistPendingProductQueueToDisk()
                  decoded
                } else {
                  pendingCfg
                }
              } else {
                decoded
              }
            val chosenSplash =
              if (current.shopConfig.splashPromo.updatedAt > baseCfg.splashPromo.updatedAt) {
                current.shopConfig.splashPromo
              } else {
                baseCfg.splashPromo
              }
            val chosenSeasonal =
              if (pendingLocalShopConfig == null &&
                current.shopConfig.seasonalEffect.updatedAt > baseCfg.seasonalEffect.updatedAt &&
                baseCfg.updatedAt <= current.shopConfig.updatedAt
              ) {
                current.shopConfig.seasonalEffect
              } else {
                baseCfg.seasonalEffect
              }
            val mergedCfg = baseCfg.copy(splashPromo = chosenSplash, seasonalEffect = chosenSeasonal)
            SplashPromoCache.save(context, mergedCfg.splashPromo, mergedCfg)
            current.copy(shopConfig = mergedCfg)
          }
          "splash_promo" -> {
            val decodedSplash = StoreJsonCodec.decodeSplashPromo(obj)
            val mergedSplash =
              if (decodedSplash.updatedAt >= current.shopConfig.splashPromo.updatedAt || current.shopConfig.splashPromo.updatedAt == 0L) {
                decodedSplash
              } else {
                current.shopConfig.splashPromo
              }
            val updatedCfg = current.shopConfig.copy(splashPromo = mergedSplash)
            SplashPromoCache.save(context, mergedSplash, updatedCfg)
            current.copy(shopConfig = updatedCfg)
          }
          "seasonal_theme" -> {
            val decodedSeasonal = StoreJsonCodec.decodeSeasonalEffect(obj)
            val pendingSeasonalAt = pendingLocalShopConfig?.seasonalEffect?.updatedAt ?: 0L
            val acceptRemote =
              if (pendingLocalShopConfig != null) {
                !hasPendingWrites && (decodedSeasonal.updatedAt >= pendingSeasonalAt)
              } else {
                decodedSeasonal.updatedAt == 0L ||
                  decodedSeasonal.updatedAt >= current.shopConfig.seasonalEffect.updatedAt ||
                  current.shopConfig.seasonalEffect.updatedAt == 0L
              }
            if (acceptRemote) {
              if (pendingLocalShopConfig != null && !hasPendingWrites) {
                pendingLocalShopConfig = null
                persistPendingProductQueueToDisk()
              }
              current.copy(shopConfig = current.shopConfig.copy(seasonalEffect = decodedSeasonal))
            } else {
              current
            }
          }
          "app_theme" -> {
            hasRemoteAppTheme = true
            val decodedTheme = StoreJsonCodec.decodeThemeConfig(obj)
            val pendingTheme = pendingLocalThemeConfig
            val acceptRemote =
              if (pendingTheme != null) {
                !hasPendingWrites &&
                  (decodedTheme.resolvedAppTheme() == pendingTheme.resolvedAppTheme() ||
                    decodedTheme.updatedAt > pendingTheme.updatedAt)
              } else {
                true
              }
            if (acceptRemote) {
              if (!hasPendingWrites) {
                pendingLocalThemeConfig = null
              }
              current.copy(themeConfig = decodedTheme)
            } else {
              current
            }
          }
          "theme_config" -> {
            if (hasRemoteAppTheme || pendingLocalThemeConfig != null) {
              current
            } else {
              current.copy(themeConfig = StoreJsonCodec.decodeThemeConfig(obj))
            }
          }
          "ad_settings" -> current.copy(advertisementSettings = AdJsonCodec.decodeAdSettings(obj))
          "app_update" -> {
            val decodedUpdate = StoreJsonCodec.decodeAppUpdateInfo(obj)
            current.copy(appUpdateInfo = decodedUpdate)
          }
          "payout_rules" -> {
            val decodedRules = StoreJsonCodec.decodePayoutRules(obj)
            if (decodedRules.updatedAt == 0L ||
              decodedRules.updatedAt >= current.payoutRules.updatedAt ||
              current.payoutRules.updatedAt == 0L
            ) {
              current.copy(payoutRules = decodedRules)
            } else {
              current
            }
          }
          else -> current
        }
      if (next != current) {
        hasLocalDbMutation = true
        _database.value = next
        changedNext = next
      }
    }
    changedNext?.let(::persistDatabaseLocked)
  }

  private fun syncCollectionDocs(
    col: String,
    items: List<Pair<String, JSONObject>>,
    silentOnPermissionDenied: Boolean = false,
  ) {
    if (items.isEmpty()) return
    if (items.size == 1) {
      val (id, obj) = items.first()
      if (id.isNotBlank()) firestoreBridge.setDoc(col, id, obj, silentOnPermissionDenied)
      return
    }
    val ops = JSONArray()
    items.forEach { (id, obj) ->
      if (id.isNotBlank()) {
        ops.put(
          JSONObject().apply {
            put("op", "set")
            put("col", col)
            put("id", id)
            put("data", obj)
          }
        )
      }
    }
    firestoreBridge.batchWrite(ops, silentOnPermissionDenied)
  }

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

    val standardTotal = subtotal + deliveryFee
    val od = db.shopConfig.onlinePaymentDiscount
    val onlineDiscount = if (od.enabled) od.calculateDiscount(subtotal) else 0.0
    val onlineTotal = (standardTotal - onlineDiscount).coerceAtLeast(0.0)

    return CartPricing(
      subtotal = subtotal,
      mrpTotal = mrpTotal,
      savings = (mrpTotal - subtotal).coerceAtLeast(0.0),
      deliveryFee = deliveryFee,
      total = standardTotal,
      onlineDiscountAmount = onlineDiscount,
      onlineTotal = onlineTotal,
      onlineDiscountEnabled = od.enabled && onlineDiscount > 0.0,
      onlineBadgeLabel = od.effectiveBadgeLabel(),
      onlinePromoSubtext = od.promoSubtext.trim(),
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
      if (allowPrepaid && pg.naviUpiEnabled) add(PaymentMethod.NAVI_UPI)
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
    paymentProofUri: String = "",
  ): Order? {
    val cart = _session.value.cartItems
    if (cart.isEmpty()) return null
    val deliveryCheck =
      SecurityUtils.validateDeliveryDetails(
        customerName = customerName,
        customerPhone = customerPhone,
        address = address,
        city = city,
        pincode = pincode,
        language = _session.value.appLanguage,
      )
    if (!deliveryCheck.isValid) return null

    val db = _database.value
    val isOnlineOrUpi =
      paymentMethod in setOf(
        PaymentMethod.UPI,
        PaymentMethod.NAVI_UPI,
        PaymentMethod.RAZORPAY,
        PaymentMethod.PHONEPE,
        PaymentMethod.CASHFREE,
      )
    val cleanUtr =
      if (isOnlineOrUpi) {
        val (utrOk, utrOrErr) = SecurityUtils.validateUtrNumber(utrNumber, db.orders, _session.value.appLanguage)
        if (!utrOk) return null
        utrOrErr
      } else {
        utrNumber.trim()
      }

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
    // SECURITY: Online/UPI orders stay PENDING until Owner verifies real payment receipt in Owner Panel.
    val paymentStatus = PaymentStatus.PENDING
    val appliedOnlineDiscount = pricing.discountFor(paymentMethod)
    val finalTotal = pricing.payableTotalFor(paymentMethod)

    val activeFirebaseUid = authSession.value.uid?.takeIf { it.isNotBlank() }
    val distinctSellers = orderItems.map { it.sellerId.trim() }.filter { it.isNotBlank() }.distinct()
    val defaultOrderFee =
      if (distinctSellers.size == 1) {
        db.sellers.firstOrNull { it.id == distinctSellers.first() }?.commissionPercent
          ?: db.payoutRules.defaultCommissionPercent
      } else {
        db.payoutRules.defaultCommissionPercent
      }
    val order =
      Order(
        id = orderId,
        userId = activeFirebaseUid,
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
        onlineDiscount = appliedOnlineDiscount,
        onlineDiscountLabel = if (appliedOnlineDiscount > 0.0) pricing.onlineBadgeLabel else "",
        totalAmount = finalTotal,
        paymentMethod = paymentMethod,
        paymentStatus = paymentStatus,
        utrNumber = cleanUtr,
        paymentProofUri = paymentProofUri.trim(),
        status = OrderStatus.PENDING,
        platformFeePercent = defaultOrderFee,
        rtoCharge = 0.0,
        payoutStatus = PayoutStatus.UNPAID,
      )

    var syncedCustomer: CustomerAccount? = null
    var syncedNotif: StoreNotification? = null
    var syncedProducts: List<Product> = emptyList()
    var syncedCampaigns: List<PromotionCampaign> = emptyList()

    updateDatabase { current ->
      val updatedProducts =
        current.products.map { p ->
          val orderedQty = orderItems.filter { it.productId == p.id }.sumOf { it.quantity }
          if (orderedQty > 0) p.copy(stock = (p.stock - orderedQty).coerceAtLeast(0)) else p
        }
      syncedProducts =
        updatedProducts.filter { up -> orderItems.any { it.productId == up.id } }

      val normalizedPhone = order.customerPhone
      val existingCustomer = current.customers.firstOrNull { it.phone == normalizedPhone }
      val updatedCustObj =
        existingCustomer?.copy(
          name = existingCustomer.name.ifBlank { order.customerName },
          address = order.address,
          city = order.city,
          pincode = order.pincode,
        )
          ?: CustomerAccount(
            phone = normalizedPhone,
            name = order.customerName,
            address = order.address,
            city = order.city,
            pincode = order.pincode,
          )
      syncedCustomer = updatedCustObj
      val updatedCustomers =
        if (existingCustomer != null) {
          current.customers.map { if (it.phone == normalizedPhone) updatedCustObj else it }
        } else {
          current.customers + updatedCustObj
        }
      val notif =
        StoreNotification(
          id = "notif_${System.currentTimeMillis()}",
          title = "Order ${order.id} Placed!",
          message = "Thank you ${order.customerName}! Total ₹${order.totalAmount.toInt()} via ${order.paymentMethod.label}.",
          timeLabel = "Just now",
          isRead = false,
          type = "order",
          audienceType = NotificationAudience.CUSTOMER.name,
          targetId = order.customerPhone,
          targetLabel = "${order.customerName} (${order.customerPhone})",
          senderRole = "SYSTEM",
          senderName = "Order Engine",
          createdAt = System.currentTimeMillis(),
        )
      syncedNotif = notif
      val nextDb =
        current.copy(
          orders = listOf(order) + current.orders,
          products = updatedProducts,
          customers = updatedCustomers,
          notifications = listOf(notif) + current.notifications,
        )
      val attributed = AdPromotionEngine.attributeOrder(nextDb, orderItems)
      syncedCampaigns = attributed.promotionCampaigns.filter { ac ->
        current.promotionCampaigns.firstOrNull { it.id == ac.id } != ac
      }
      attributed
    }

    // Write guest/authenticated order directly to Cloud Firestore `orders` collection (userId = uid or null for guest)
    firestoreBridge.setDoc("orders", order.id, StoreJsonCodec.encodeOrder(order))

    // Admin-only collections are synced to Firestore only when signed in with owner/admin role;
    // guest/customer auxiliary writes fail silently if restricted so checkout never breaks.
    if (isAdminOrOwnerSignedIn) {
      syncedProducts.forEach { p ->
        firestoreBridge.updateDoc("products", p.id, JSONObject().put("stock", p.stock), silentOnPermissionDenied = true)
      }
      syncedCampaigns.forEach { camp ->
        firestoreBridge.setDoc("promotion_campaigns", camp.id, AdJsonCodec.encodeCampaign(camp), silentOnPermissionDenied = true)
      }
      syncedCustomer?.takeIf { it.phone.isNotBlank() }?.let { cust ->
        firestoreBridge.setDoc("customers", cust.phone, StoreJsonCodec.encodeCustomer(cust), silentOnPermissionDenied = true)
      }
      syncedNotif?.let { n ->
        firestoreBridge.setDoc("notifications", n.id, StoreJsonCodec.encodeNotification(n), silentOnPermissionDenied = true)
      }
    }
    if (order.customerPhone.length == 10) {
      linkGuestChatsToCustomer(order.customerPhone, order.customerName)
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

  fun confirmPendingUpiPayment(orderId: String, utrNumber: String, proofUri: String = ""): Pair<Boolean, String> {
    val dbNow = _database.value
    val lang = _session.value.appLanguage
    val (ok, utrOrErr) = SecurityUtils.validateUtrNumber(utrNumber, dbNow.orders.filter { it.id != orderId }, lang)
    if (!ok) return false to utrOrErr
    var updatedOrder: Order? = null
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map { o ->
            if (o.id == orderId) {
              o.copy(
                utrNumber = utrOrErr,
                paymentProofUri = proofUri.ifBlank { o.paymentProofUri },
                paymentStatus = PaymentStatus.PENDING,
              ).also { updatedOrder = it }
            } else o
          }
      )
    }
    updatedOrder?.let { firestoreBridge.updateDoc("orders", it.id, StoreJsonCodec.encodeOrder(it), silentOnPermissionDenied = !isAdminOrOwnerSignedIn) }
    updateSession { s ->
      if (s.pendingUpiOrder?.orderId == orderId) s.copy(pendingUpiOrder = null) else s
    }
    return true to "UTR $utrOrErr submitted! Payment verification by store owner is pending."
  }

  fun cancelUnpaidPendingOrder(orderId: String) {
    var updatedOrder: Order? = null
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map {
            if (it.id == orderId && it.paymentStatus != PaymentStatus.PAID) {
              it.copy(
                status = OrderStatus.CANCELLED,
                paymentStatus = PaymentStatus.FAILED,
                cancelReason = "Cancelled by customer before completing payment",
              ).also { u -> updatedOrder = u }
            } else it
          }
      )
    }
    updatedOrder?.let { firestoreBridge.updateDoc("orders", it.id, StoreJsonCodec.encodeOrder(it), silentOnPermissionDenied = !isAdminOrOwnerSignedIn) }
    updateSession { s -> if (s.pendingUpiOrder?.orderId == orderId) s.copy(pendingUpiOrder = null) else s }
  }

  fun dismissPendingUpiBanner() {
    // Only clear if the referenced order is already Paid or Cancelled
    val pending = _session.value.pendingUpiOrder ?: return
    val order = _database.value.orders.firstOrNull { it.id == pending.orderId }
    if (order == null || order.paymentStatus == PaymentStatus.PAID || order.status == OrderStatus.CANCELLED) {
      updateSession { it.copy(pendingUpiOrder = null) }
    }
  }

  fun cancelOrder(orderId: String, reason: String): Boolean {
    var updatedOrder: Order? = null
    var allowed = false
    updateDatabase { db ->
      val target = db.orders.firstOrNull { it.id == orderId }
      if (target != null && canCustomerCancelOrder(target, db.shopConfig.customerCancelPolicy)) {
        allowed = true
        db.copy(
          orders =
            db.orders.map {
              if (it.id == orderId) it.copy(status = OrderStatus.CANCELLED, cancelReason = reason.trim()).also { u -> updatedOrder = u }
              else it
            }
        )
      } else {
        db
      }
    }
    updatedOrder?.let { firestoreBridge.updateDoc("orders", it.id, StoreJsonCodec.encodeOrder(it), silentOnPermissionDenied = !isAdminOrOwnerSignedIn) }
    return allowed
  }

  fun toggleOrderCancelLock(orderId: String, locked: Boolean) {
    if (!requireAdminOrOwner("update order cancellation lock")) return
    var updatedOrder: Order? = null
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map {
            if (it.id == orderId) it.copy(cancelLocked = locked).also { u -> updatedOrder = u } else it
          }
      )
    }
    updatedOrder?.let {
      firestoreBridge.updateDoc("orders", it.id, JSONObject().put("cancelLocked", locked))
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

  // ---------------- LANGUAGE & CUSTOMER AUTH & WISHLIST ----------------

  fun setAppLanguage(language: AppLanguage) {
    updateSession { it.copy(appLanguage = language) }
  }

  private fun localized(en: String, bn: String): String =
    if (_session.value.appLanguage == AppLanguage.BN) bn else en

  fun getLoggedInCustomer(
    db: StoreDatabase = _database.value,
    session: SessionData = _session.value,
  ): CustomerAccount? {
    val uid = session.customerGoogleUid?.takeIf { it.isNotBlank() }
    if (uid != null) {
      db.customers.firstOrNull { it.googleUid == uid }?.let { return it }
    }
    val phone = session.customerPhone?.takeIf { it.isNotBlank() }
    if (phone != null) {
      db.customers.firstOrNull { it.phone == phone }?.let { return it }
    }
    return null
  }

  fun signInWithVerifiedGoogleAccount(profile: VerifiedGoogleProfile): CustomerAccount {
    var resolvedAccount: CustomerAccount? = null
    updateDatabase { db ->
      val existing =
        db.customers.firstOrNull { it.googleUid == profile.uid }
          ?: profile.email.takeIf { it.isNotBlank() }?.let { mail ->
            db.customers.firstOrNull { it.email.equals(mail, ignoreCase = true) && it.googleUid.isBlank() }
          }
      val guestWishlist = db.customers.firstOrNull { it.phone == "guest" }?.wishlistIds.orEmpty()
      val updatedAccount =
        if (existing != null) {
          existing.copy(
            googleUid = profile.uid,
            googleVerified = true,
            email = profile.email.ifBlank { existing.email },
            name = existing.name.ifBlank { profile.displayName },
            photoUrl = profile.photoUrl.ifBlank { existing.photoUrl },
            wishlistIds = (existing.wishlistIds + guestWishlist).distinct(),
          )
        } else {
          CustomerAccount(
            phone = "",
            name = profile.displayName.trim(),
            email = profile.email.trim(),
            googleUid = profile.uid,
            googleVerified = true,
            phoneVerified = false,
            photoUrl = profile.photoUrl,
            wishlistIds = guestWishlist.distinct(),
          )
        }
      resolvedAccount = updatedAccount
      val nextCustomers =
        if (existing != null) {
          db.customers.map { if (it === existing) updatedAccount else it }
        } else {
          db.customers + updatedAccount
        }
      db.copy(customers = nextCustomers)
    }
    val acct = resolvedAccount!!
    if (acct.phone.isNotBlank() && isAdminOrOwnerSignedIn) {
      firestoreBridge.setDoc("customers", acct.phone, StoreJsonCodec.encodeCustomer(acct), silentOnPermissionDenied = true)
    }
    updateSession {
      it.copy(
        customerGoogleUid = profile.uid,
        customerPhone = acct.phone.takeIf { p -> p.length == 10 },
        customerToken = SecurityUtils.generateSessionToken(),
      )
    }
    return acct
  }

  suspend fun signInWithFirebaseEmail(email: String, password: String): AuthActionOutcome {
    val cleanEmail = email.trim()
    if (cleanEmail.isBlank() || password.isBlank()) {
      return AuthActionOutcome(
        success = false,
        role = authSession.value.role,
        errorMessage = localized("Please enter both email and password.", "অনুগ্রহ করে ইমেইল এবং পাসওয়ার্ড দিন।"),
      )
    }
    val outcome = firestoreBridge.signInWithEmail(cleanEmail, password)
    if (outcome.success) {
      upsertLocalAccountFromFirebaseAuth(
        uid = outcome.uid,
        email = outcome.email,
        displayName = outcome.displayName,
        phone = "",
      )
    }
    return outcome
  }

  suspend fun signUpCustomerWithFirebaseEmail(
    email: String,
    password: String,
    name: String,
    phone: String,
  ): AuthActionOutcome {
    val cleanEmail = email.trim()
    val cleanName = name.trim()
    val cleanPhone = SecurityUtils.normalizeIndianPhone(phone)
    if (cleanName.isBlank()) {
      return AuthActionOutcome(false, authSession.value.role, errorMessage = localized("Please enter your full name.", "আপনার সম্পূর্ণ নাম লিখুন।"))
    }
    if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
      return AuthActionOutcome(false, authSession.value.role, errorMessage = localized("Please enter a valid email address.", "সঠিক ইমেইল দিন।"))
    }
    if (password.length < 6) {
      return AuthActionOutcome(false, authSession.value.role, errorMessage = localized("Password must be at least 6 characters.", "পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।"))
    }
    if (cleanPhone.isNotBlank() && cleanPhone.length != 10) {
      return AuthActionOutcome(false, authSession.value.role, errorMessage = localized("Enter a valid 10-digit mobile number or leave it blank.", "সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।"))
    }
    val outcome = firestoreBridge.signUpCustomerWithEmail(cleanEmail, password, cleanName, cleanPhone)
    if (outcome.success) {
      upsertLocalAccountFromFirebaseAuth(
        uid = outcome.uid,
        email = outcome.email,
        displayName = outcome.displayName.ifBlank { cleanName },
        phone = cleanPhone,
      )
    }
    return outcome
  }

  suspend fun syncGoogleSignInToWebBridge(
    profile: VerifiedGoogleProfile,
    ensureCustomerDoc: Boolean,
  ): AuthActionOutcome {
    if (profile.idToken.isBlank()) {
      val current = authSession.value
      if (current.isSignedIn && current.uid == profile.uid) {
        firestoreBridge.refreshAuthTokenAndRole()
        return AuthActionOutcome(
          success = true,
          role = current.role,
          uid = profile.uid,
          email = current.email.ifBlank { profile.email },
          displayName = current.displayName.ifBlank { profile.displayName },
        )
      }
      return AuthActionOutcome(
        success = false,
        role = current.role,
        uid = current.uid.orEmpty(),
        email = current.email,
        errorMessage = "Google session token is missing. Please tap Continue with Google Account to sign in cleanly.",
      )
    }
    val phone = getLoggedInCustomer()?.phone.orEmpty()
    val outcome = firestoreBridge.signInWithGoogleIdToken(
      idToken = profile.idToken,
      ensureCustomerDoc = ensureCustomerDoc,
      name = profile.displayName,
      phone = phone,
    )
    if (outcome.success && ensureCustomerDoc) {
      upsertLocalAccountFromFirebaseAuth(
        uid = outcome.uid,
        email = outcome.email.ifBlank { profile.email },
        displayName = outcome.displayName.ifBlank { profile.displayName },
        phone = phone,
      )
    }
    return outcome
  }

  fun signOutFirebase() {
    firestoreBridge.signOut()
    updateSession { it.copy(activeAdminId = null) }
  }

  private fun upsertLocalAccountFromFirebaseAuth(
    uid: String,
    email: String,
    displayName: String,
    phone: String,
  ) {
    if (uid.isBlank()) return
    val cleanPhone = SecurityUtils.normalizeIndianPhone(phone)
    var resolved: CustomerAccount? = null
    updateDatabase { db ->
      val existing =
        db.customers.firstOrNull { it.googleUid == uid }
          ?: email.takeIf { it.isNotBlank() }?.let { mail ->
            db.customers.firstOrNull { it.email.equals(mail, ignoreCase = true) }
          }
          ?: cleanPhone.takeIf { it.length == 10 }?.let { p ->
            db.customers.firstOrNull { it.phone == p }
          }
      val guestWishlist = db.customers.firstOrNull { it.phone == "guest" }?.wishlistIds.orEmpty()
      val updated =
        if (existing != null) {
          existing.copy(
            googleUid = uid,
            email = email.ifBlank { existing.email },
            name = displayName.ifBlank { existing.name },
            phone = cleanPhone.takeIf { it.length == 10 } ?: existing.phone,
            wishlistIds = (existing.wishlistIds + guestWishlist).distinct(),
          )
        } else {
          CustomerAccount(
            phone = cleanPhone,
            name = displayName.trim().ifBlank { email.substringBefore("@") },
            email = email.trim(),
            googleUid = uid,
            googleVerified = true,
            phoneVerified = cleanPhone.length == 10,
            wishlistIds = guestWishlist.distinct(),
          )
        }
      resolved = updated
      val nextCustomers =
        if (existing != null) db.customers.map { if (it === existing) updated else it }
        else db.customers + updated
      db.copy(customers = nextCustomers)
    }
    val acct = resolved ?: return
    updateSession {
      it.copy(
        customerGoogleUid = uid,
        customerPhone = acct.phone.takeIf { p -> p.length == 10 } ?: it.customerPhone,
        customerToken = SecurityUtils.generateSessionToken(),
      )
    }
  }

  private fun validatePhoneOwnershipForCustomer(
    cleanPhone: String,
    activeGoogleUid: String,
    activeEmail: String,
  ): String? {
    val db = _database.value
    val ownerPhone = SecurityUtils.normalizeIndianPhone(db.shopConfig.phone)
    val ownerWa = SecurityUtils.normalizeIndianPhone(db.shopConfig.whatsapp)
    val isOwnerEmail =
      db.shopConfig.email.isNotBlank() &&
        activeEmail.isNotBlank() &&
        activeEmail.equals(db.shopConfig.email, ignoreCase = true)

    if ((cleanPhone == ownerPhone || cleanPhone == ownerWa) && !isOwnerEmail) {
      return localized(
        "Security Alert: +91 $cleanPhone belongs to the Store Admin. Please enter your own personal mobile number.",
        "সতর্কতা: +91 $cleanPhone নম্বরটি স্টোর অ্যাডমিনের নামে সংরক্ষিত। অন্য কারোর নম্বর দিয়ে ওটিপি নেওয়া যাবে না!",
      )
    }

    val claimedByOtherSeller =
      db.sellers.any {
        SecurityUtils.normalizeIndianPhone(it.phone) == cleanPhone &&
          (it.email.isBlank() || !it.email.equals(activeEmail, ignoreCase = true)) &&
          !isOwnerEmail
      }
    if (claimedByOtherSeller) {
      return localized(
        "This number (+91 $cleanPhone) belongs to a registered seller account. Please enter your personal mobile number.",
        "এই +91 $cleanPhone নম্বরটি একটি রেজিস্টার্ড সেলার অ্যাকাউন্টের সাথে যুক্ত। অনুগ্রহ করে আপনার নিজের ব্যক্তিগত মোবাইল নম্বর দিন।",
      )
    }

    return null
  }

  fun signInCustomerDirectly(rawPhone: String, name: String): Pair<Boolean, String> {
    val cleanPhone = SecurityUtils.normalizeIndianPhone(rawPhone)
    if (cleanPhone.length != 10) {
      return false to localized("Please enter a valid 10-digit mobile number.", "সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।")
    }
    val cleanName = name.trim()
    if (cleanName.isBlank()) {
      return false to localized("Please enter your full name.", "আপনার সম্পূর্ণ নাম লিখুন।")
    }
    validatePhoneOwnershipForCustomer(cleanPhone, "", "")?.let { hijackError ->
      return false to hijackError
    }

    var savedAccount: CustomerAccount? = null
    updateDatabase { db ->
      val existing = db.customers.firstOrNull { it.phone == cleanPhone }
      val nextCust =
        existing?.copy(
          name = cleanName.ifBlank { existing.name },
          phoneVerified = true,
        )
          ?: CustomerAccount(
            phone = cleanPhone,
            name = cleanName,
            phoneVerified = true,
          )
      savedAccount = nextCust
      val nextCustomers =
        if (existing != null) db.customers.map { if (it.phone == cleanPhone) nextCust else it }
        else db.customers + nextCust
      db.copy(customers = nextCustomers)
    }
    if (isAdminOrOwnerSignedIn) {
      savedAccount?.let { firestoreBridge.setDoc("customers", it.phone, StoreJsonCodec.encodeCustomer(it), silentOnPermissionDenied = true) }
    }
    linkGuestChatsToCustomer(cleanPhone, cleanName)
    updateSession {
      it.copy(
        customerPhone = cleanPhone,
        customerToken = SecurityUtils.generateSessionToken(),
      )
    }
    return true to localized("Welcome, $cleanName! Signed in & synced.", "স্বাগতম, $cleanName! লগইন সম্পন্ন হয়েছে।")
  }

  suspend fun sendCustomerOtp(rawPhone: String): OtpChallengeResult {
    val lang = _session.value.appLanguage
    val cleanPhone = SecurityUtils.normalizeIndianPhone(rawPhone)
    if (cleanPhone.length != 10) {
      return OtpChallengeResult(
        accepted = false,
        channel = OtpDeliveryChannel.BLOCKED,
        sentViaSms = false,
        smsStatusMessage = localized(
          "Please enter a valid 10-digit mobile number.",
          "সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।",
        ),
      )
    }

    val googleUser = GoogleAuthHelper.currentGoogleProfile()
    val loggedCust = getLoggedInCustomer()
    val activeGoogleUid = googleUser?.uid ?: loggedCust?.googleUid?.takeIf { loggedCust.googleVerified } ?: ""
    val activeEmail = googleUser?.email ?: loggedCust?.email ?: ""
    val requesterKey = activeGoogleUid.ifBlank { "cust_$cleanPhone" }

    validatePhoneOwnershipForCustomer(cleanPhone, activeGoogleUid, activeEmail)?.let { hijackError ->
      return OtpChallengeResult(
        accepted = false,
        channel = OtpDeliveryChannel.BLOCKED,
        sentViaSms = false,
        smsStatusMessage = hijackError,
      )
    }

    val cfg = _database.value.shopConfig
    return SecurityUtils.createAndSendSecureOtp(
      context = context,
      requesterUid = requesterKey,
      rawPhone = cleanPhone,
      fast2SmsApiKey = cfg.fast2SmsApiKey,
      shopName = cfg.shopName,
      language = lang,
    )
  }

  fun verifyCustomerOtp(rawPhone: String, code: String, optionalName: String): Pair<Boolean, String> {
    val lang = _session.value.appLanguage
    val phone = SecurityUtils.normalizeIndianPhone(rawPhone)
    val googleUser = GoogleAuthHelper.currentGoogleProfile()
    val loggedCust = getLoggedInCustomer()
    val activeGoogleUid = googleUser?.uid ?: loggedCust?.googleUid?.takeIf { loggedCust.googleVerified } ?: ""
    val activeEmail = googleUser?.email ?: loggedCust?.email ?: ""
    val requesterKey = activeGoogleUid.ifBlank { "cust_$phone" }

    validatePhoneOwnershipForCustomer(phone, activeGoogleUid, activeEmail)?.let { hijackError ->
      return false to hijackError
    }

    val (ok, msg) = SecurityUtils.verifyOtpServerSide(requesterKey, phone, code, language = lang)
    if (!ok) return false to msg

    var savedAccount: CustomerAccount? = null
    updateDatabase { db ->
      val existing =
        (if (activeGoogleUid.isNotBlank()) db.customers.firstOrNull { it.googleUid == activeGoogleUid } else null)
          ?: db.customers.firstOrNull { it.phone == phone }
      val nextCust =
        if (existing != null) {
          existing.copy(
            phone = phone,
            phoneVerified = true,
            name = optionalName.trim().ifBlank { existing.name },
          )
        } else {
          CustomerAccount(
            phone = phone,
            name = optionalName.trim().ifBlank { googleUser?.displayName.orEmpty() },
            email = activeEmail,
            googleUid = activeGoogleUid,
            googleVerified = activeGoogleUid.isNotBlank(),
            phoneVerified = true,
            photoUrl = googleUser?.photoUrl.orEmpty(),
          )
        }
      savedAccount = nextCust
      val nextCustomers =
        if (existing != null) {
          db.customers.map { if (it === existing) nextCust else it }
        } else {
          db.customers + nextCust
        }
      db.copy(customers = nextCustomers)
    }
    if (isAdminOrOwnerSignedIn) {
      savedAccount?.let { firestoreBridge.setDoc("customers", it.phone, StoreJsonCodec.encodeCustomer(it), silentOnPermissionDenied = true) }
    }
    linkGuestChatsToCustomer(phone, savedAccount?.name ?: optionalName)
    updateSession {
      it.copy(
        customerPhone = phone,
        customerGoogleUid = activeGoogleUid.takeIf { uid -> uid.isNotBlank() },
        customerToken = SecurityUtils.generateSessionToken(),
      )
    }
    return true to msg
  }

  fun logoutCustomer() {
    val uid = _session.value.customerGoogleUid.orEmpty()
    val phone = _session.value.customerPhone.orEmpty()
    if (phone.isNotBlank()) {
      SecurityUtils.clearOtpForSession(uid.ifBlank { "cust_$phone" }, phone)
    }
    firestoreBridge.signOut()
    updateSession { it.copy(customerPhone = null, customerGoogleUid = null, customerToken = null, activeAdminId = null) }
  }

  fun updateCustomerProfile(name: String, email: String, address: String, city: String, pincode: String) {
    val active = getLoggedInCustomer() ?: return
    var updatedCust: CustomerAccount? = null
    updateDatabase { db ->
      db.copy(
        customers =
          db.customers.map {
            val matches =
              (active.googleUid.isNotBlank() && it.googleUid == active.googleUid) ||
                (active.phone.isNotBlank() && it.phone == active.phone)
            if (matches) {
              it.copy(
                name = name.trim(),
                email = email.trim().ifBlank { it.email },
                address = address.trim(),
                city = city.trim(),
                pincode = pincode.trim(),
              ).also { u -> updatedCust = u }
            } else it
          }
      )
    }
    if (isAdminOrOwnerSignedIn) {
      updatedCust?.takeIf { it.phone.isNotBlank() }?.let { cust ->
        firestoreBridge.setDoc("customers", cust.phone, StoreJsonCodec.encodeCustomer(cust), silentOnPermissionDenied = true)
      }
    }
  }

  fun toggleWishlist(productId: String): Boolean {
    val active = getLoggedInCustomer()
    val uid = active?.googleUid?.takeIf { it.isNotBlank() }
    val phone = active?.phone?.takeIf { it.isNotBlank() } ?: "guest"
    var added = false
    var updatedCust: CustomerAccount? = null
    updateDatabase { db ->
      val existing =
        if (uid != null) db.customers.firstOrNull { it.googleUid == uid }
        else db.customers.firstOrNull { it.phone == phone }
      val updatedCustomers =
        if (existing != null) {
          db.customers.map { c ->
            if (c === existing) {
              val next =
                if (c.wishlistIds.contains(productId)) {
                  added = false
                  c.wishlistIds - productId
                } else {
                  added = true
                  c.wishlistIds + productId
                }
              c.copy(wishlistIds = next).also { updatedCust = it }
            } else c
          }
        } else {
          added = true
          val created = CustomerAccount(phone = phone, name = "Guest Shopper", wishlistIds = listOf(productId))
          updatedCust = created
          db.customers + created
        }
      db.copy(customers = updatedCustomers)
    }
    if (phone != "guest" && isAdminOrOwnerSignedIn) {
      updatedCust?.let { firestoreBridge.setDoc("customers", phone, StoreJsonCodec.encodeCustomer(it), silentOnPermissionDenied = true) }
    }
    return added
  }

  fun getWishlistIds(): Set<String> {
    val active = getLoggedInCustomer()
    if (active != null) return active.wishlistIds.toSet()
    return _database.value.customers.firstOrNull { it.phone == "guest" }?.wishlistIds?.toSet() ?: emptySet()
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
    var updatedProduct: Product? = null
    updateDatabase { cur ->
      val allReviews = listOf(review) + cur.reviews
      val prodReviews = allReviews.filter { it.productId == productId }
      val avg = if (prodReviews.isEmpty()) 4.7 else prodReviews.map { it.rating }.average()
      cur.copy(
        reviews = allReviews,
        products =
          cur.products.map { p ->
            if (p.id == productId) {
              p.copy(ratingAvg = (avg * 10).toInt() / 10.0, ratingCount = prodReviews.size).also { updatedProduct = it }
            } else p
          },
      )
    }
    firestoreBridge.setDoc("reviews", review.id, StoreJsonCodec.encodeReview(review), silentOnPermissionDenied = !isAdminOrOwnerSignedIn)
    if (isAdminOrOwnerSignedIn) {
      updatedProduct?.let { p ->
        firestoreBridge.updateDoc("products", p.id, JSONObject().put("ratingAvg", p.ratingAvg).put("ratingCount", p.ratingCount), silentOnPermissionDenied = true)
      }
    }
  }

  fun toggleReviewLike(reviewId: String) {
    val actor = _session.value.customerPhone ?: "guest"
    var updatedReview: ProductReview? = null
    updateDatabase { db ->
      db.copy(
        reviews =
          db.reviews.map { r ->
            if (r.id == reviewId) {
              val already = r.likedByPhones.contains(actor)
              r.copy(
                likesCount = if (already) (r.likesCount - 1).coerceAtLeast(0) else r.likesCount + 1,
                likedByPhones = if (already) r.likedByPhones - actor else r.likedByPhones + actor,
              ).also { updatedReview = it }
            } else r
          }
      )
    }
    updatedReview?.let { firestoreBridge.updateDoc("reviews", it.id, StoreJsonCodec.encodeReview(it), silentOnPermissionDenied = !isAdminOrOwnerSignedIn) }
  }

  fun markAllNotificationsRead(targetIds: Set<String>? = null) {
    var updatedNotifs: List<StoreNotification> = emptyList()
    updateDatabase { db ->
      updatedNotifs =
        db.notifications.map { n ->
          val shouldMark = targetIds == null || targetIds.contains(n.id)
          if (shouldMark && !n.isRead) n.copy(isRead = true) else n
        }
      db.copy(notifications = updatedNotifs)
    }
    if (isAdminOrOwnerSignedIn) {
      syncCollectionDocs(
        "notifications",
        updatedNotifs.filter { targetIds == null || targetIds.contains(it.id) }.map { it.id to StoreJsonCodec.encodeNotification(it) },
      )
    }
  }

  fun sendCustomNotification(
    audience: NotificationAudience,
    targetId: String,
    targetLabel: String,
    title: String,
    message: String,
    type: String,
    sender: AdminStaff,
  ): Pair<Boolean, String> {
    if (!requireAdminOrOwner("send store notifications")) {
      return false to "Permission denied: Owner or Admin role required."
    }
    val cleanTitle = title.trim()
    val cleanMsg = message.trim()
    if (cleanTitle.isBlank()) return false to "Please enter a notification title."
    if (cleanMsg.isBlank()) return false to "Please enter a notification message."
    val now = System.currentTimeMillis()
    val notif =
      StoreNotification(
        id = "notif_${now}_${UUID.randomUUID().toString().take(4)}",
        title = cleanTitle,
        message = cleanMsg,
        timeLabel = java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.ENGLISH).format(java.util.Date(now)),
        isRead = false,
        type = type.ifBlank { "offer" },
        audienceType = audience.name,
        targetId = targetId.trim(),
        targetLabel = targetLabel.ifBlank { audience.label },
        senderRole = sender.role.name,
        senderName = "${sender.displayName} (${if (sender.role == AdminRole.OWNER) "Owner" else "Admin"})",
        createdAt = now,
      )
    val log =
      SecurityAuditLog(
        id = "log_$now",
        actor = sender.displayName,
        action = "NOTIFICATION_SENT",
        details = "To ${notif.targetLabel}: $cleanTitle",
      )
    updateDatabase { db ->
      db.copy(
        notifications = listOf(notif) + db.notifications,
        auditLogs = listOf(log) + db.auditLogs,
      )
    }
    firestoreBridge.setDoc("notifications", notif.id, StoreJsonCodec.encodeNotification(notif))
    return true to "Notification sent to ${notif.targetLabel} & synced!"
  }

  fun deleteNotification(notificationId: String) {
    if (!requireAdminOrOwner("delete notifications")) return
    updateDatabase { db -> db.copy(notifications = db.notifications.filterNot { it.id == notificationId }) }
    firestoreBridge.deleteDoc("notifications", notificationId)
  }

  // ---------------- SELLER PORTAL ----------------

  fun registerSeller(
    username: String,
    phone: String,
    pin: String,
    shopName: String,
    ownerName: String,
    pickupAddress: String,
    upiId: String = "",
  ): Pair<SellerAccount?, String> {
    val cleanUser = username.trim().lowercase().ifBlank { "seller_${phone.takeLast(4)}" }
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
        upiId = upiId.trim(),
        status = SellerStatus.PENDING,
        updatedAt = nextUpdatedAt(),
      )
    pendingDeletedSellerIds.remove(seller.id)
    pendingLocalSellers[seller.id] = seller
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      db.copy(
        sellers = listOf(seller) + db.sellers,
        auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", seller.username, "SELLER_REGISTER", "New seller ${seller.shopName}")) + db.auditLogs,
      )
    }
    firestoreBridge.setDoc("sellers", seller.id, StoreJsonCodec.encodeSeller(seller), silentOnPermissionDenied = true)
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

  fun updateSellerProfile(
    sellerId: String,
    shopName: String,
    pickupAddress: String,
    bankAccount: String,
    ifscCode: String,
    upiId: String,
    pan: String,
    aadhaarLast4: String,
    ownerName: String = "",
    phone: String = "",
    email: String = "",
    bankAccountHolder: String = "",
  ) {
    var updatedSeller: SellerAccount? = null
    updateDatabase { db ->
      db.copy(
        sellers =
          db.sellers.map {
            if (it.id == sellerId) {
              it.copy(
                shopName = shopName.trim(),
                ownerName = ownerName.trim().ifBlank { it.ownerName },
                phone = SecurityUtils.normalizeIndianPhone(phone).ifBlank { it.phone },
                email = email.trim(),
                pickupAddress = pickupAddress.trim(),
                bankAccountHolder = bankAccountHolder.trim(),
                bankAccount = bankAccount.trim(),
                ifscCode = ifscCode.trim().uppercase(),
                upiId = upiId.trim(),
                panNumber = pan.trim().uppercase(),
                aadhaarLast4 = aadhaarLast4.filter { ch -> ch.isDigit() }.take(4),
                updatedAt = nextUpdatedAt(it.updatedAt),
              ).also { updatedSeller = it }
            } else it
          }
      )
    }
    updatedSeller?.let {
      pendingDeletedSellerIds.remove(it.id)
      pendingLocalSellers[it.id] = it
      persistPendingProductQueueToDisk()
      if (isAdminOrOwnerSignedIn) {
        firestoreBridge.setDoc("sellers", it.id, StoreJsonCodec.encodeSeller(it), silentOnPermissionDenied = true)
      }
    }
  }

  fun saveSellerByAdmin(
    existingId: String?,
    username: String,
    phone: String,
    pin: String,
    shopName: String,
    ownerName: String,
    pickupAddress: String,
    upiId: String,
    commissionPercent: Double,
    canAddVideo: Boolean,
    status: SellerStatus,
  ): Pair<Boolean, String> {
    if (!requireAdminOrOwner("save seller accounts")) {
      return false to "Permission denied: Owner or Admin role required."
    }
    val cleanUser = username.trim().lowercase()
    val cleanPhone = SecurityUtils.normalizeIndianPhone(phone)
    if (cleanUser.length < 3 || cleanPhone.length != 10 || shopName.isBlank()) {
      return false to "Enter valid username, 10-digit phone, and shop name."
    }
    if (existingId == null && pin.length < 4) {
      return false to "PIN must be at least 4 digits."
    }
    var savedSeller: SellerAccount? = null
    updateDatabase { db ->
      val nextSellers =
        if (existingId != null) {
          db.sellers.map { s ->
            if (s.id == existingId) {
              val salt = if (pin.length >= 4) SecurityUtils.generateSaltBase64() else s.pinSalt
              val hash = if (pin.length >= 4) SecurityUtils.hashPinPbkdf2(pin, salt) else s.pinHash
              s.copy(
                username = cleanUser,
                phone = cleanPhone,
                pinHash = hash,
                pinSalt = salt,
                shopName = shopName.trim(),
                ownerName = ownerName.trim(),
                pickupAddress = pickupAddress.trim(),
                upiId = upiId.trim(),
                commissionPercent = commissionPercent.coerceIn(0.0, 50.0),
                canAddProductVideos = canAddVideo,
                status = status,
                updatedAt = nextUpdatedAt(s.updatedAt),
              ).also { savedSeller = it }
            } else s
          }
        } else {
          val salt = SecurityUtils.generateSaltBase64()
          val hash = SecurityUtils.hashPinPbkdf2(pin, salt)
          val created =
            SellerAccount(
              id = "sel_${System.currentTimeMillis()}",
              username = cleanUser,
              phone = cleanPhone,
              pinHash = hash,
              pinSalt = salt,
              shopName = shopName.trim(),
              ownerName = ownerName.trim(),
              pickupAddress = pickupAddress.trim(),
              upiId = upiId.trim(),
              commissionPercent = commissionPercent.coerceIn(0.0, 50.0),
              canAddProductVideos = canAddVideo,
              status = status,
              updatedAt = nextUpdatedAt(),
            )
          savedSeller = created
          listOf(created) + db.sellers
        }
      db.copy(sellers = nextSellers)
    }
    savedSeller?.let {
      pendingDeletedSellerIds.remove(it.id)
      pendingLocalSellers[it.id] = it
      persistPendingProductQueueToDisk()
      firestoreBridge.setDoc("sellers", it.id, StoreJsonCodec.encodeSeller(it))
    }
    return true to "Seller saved!"
  }

  fun deleteSeller(sellerId: String) {
    if (!requireAdminOrOwner("delete seller accounts")) return
    pendingLocalSellers.remove(sellerId)
    pendingDeletedSellerIds.add(sellerId)
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(sellers = db.sellers.filterNot { it.id == sellerId }) }
    firestoreBridge.deleteDoc("sellers", sellerId)
  }

  fun computeSellerSettlementCycles(seller: SellerAccount): Pair<SettlementCycleStats, SettlementCycleStats> {
    val now = System.currentTimeMillis()
    val weekMs = 7L * 24L * 60L * 60L * 1000L
    val currentStart = now - weekMs
    val previousStart = now - (2 * weekMs)
    val df = java.text.SimpleDateFormat("dd MMM", java.util.Locale.getDefault())

    val orders = _database.value.orders.filter { it.status != OrderStatus.CANCELLED }

    fun statsForWindow(cycleId: String, label: String, labelBn: String, startMs: Long, endMs: Long, payoutMs: Long): SettlementCycleStats {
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
      val grossRounded = kotlin.math.round(gross * 100.0) / 100.0
      val commRate = seller.commissionPercent.coerceIn(0.0, 50.0)
      val exactCommission = kotlin.math.round((grossRounded * (commRate / 100.0)) * 100.0) / 100.0
      val exactNet = (grossRounded - exactCommission).coerceAtLeast(0.0)
      val roundedNet = kotlin.math.round(exactNet)
      val roundingAdj = kotlin.math.round((roundedNet - exactNet) * 100.0) / 100.0
      val rangeStr = "${df.format(java.util.Date(startMs))} – ${df.format(java.util.Date(endMs))}"
      val payoutStr = df.format(java.util.Date(payoutMs))
      return SettlementCycleStats(
        cycleId = cycleId,
        cycleLabel = "$label ($rangeStr)",
        cycleLabelBn = "$labelBn ($rangeStr)",
        payoutDateLabel = "Payout: $payoutStr",
        payoutDateLabelBn = "পেমেন্ট তারিখ: $payoutStr",
        grossSales = grossRounded,
        commissionPercent = commRate,
        commissionAmount = exactCommission,
        roundingAdjustment = roundingAdj,
        netPayout = exactNet,
        roundedNetPayable = roundedNet,
        orderCount = count,
        isPaid = seller.paidCycles.contains(cycleId),
      )
    }

    val currentCycleId = "cycle_current_${now / weekMs}"
    val prevCycleId = "cycle_prev_${(now / weekMs) - 1}"
    return statsForWindow(currentCycleId, "Current 7-Day Cycle", "চলতি ৭ দিনের সাইকেল", currentStart, now, now + 2 * 86400000L) to
      statsForWindow(prevCycleId, "Previous 7-Day Cycle", "পূর্ববর্তী ৭ দিনের সাইকেল", previousStart, currentStart - 1, now + 86400000L)
  }

  // ---------------- OWNER & ADMIN PANEL ----------------

  fun hasOwnerPinSetup(): Boolean =
    _database.value.adminStaff.any { it.role == AdminRole.OWNER }

  fun setupOwnerPin(
    pin: String,
    ownerDisplayName: String = "A1 SUVANKAR S",
    shopName: String = "",
    phone: String = "",
    username: String = "owner",
  ): Boolean {
    if (!requireAdminOrOwner("configure Owner PIN")) return false
    if (pin.length < 4) return false
    val salt = SecurityUtils.generateSaltBase64()
    val hash = SecurityUtils.hashPinPbkdf2(pin, salt)
    val cleanUser = username.trim().lowercase().ifBlank { "owner" }
    val cleanPhone = SecurityUtils.normalizeIndianPhone(phone)
    val owner =
      AdminStaff(
        id = "admin_owner",
        username = cleanUser,
        phone = cleanPhone.ifBlank { _database.value.shopConfig.phone },
        displayName = ownerDisplayName.trim().ifBlank { "A1 SUVANKAR S" },
        role = AdminRole.OWNER,
        pinHash = hash,
        pinSalt = salt,
        permissions = AdminPermissions.ALL.map { it.first }.toSet(),
        isActive = true,
      )
    var syncedCfg: ShopConfig? = null
    updateDatabase { db ->
      val filtered = db.adminStaff.filterNot { it.role == AdminRole.OWNER }
      val nextCfg =
        db.shopConfig.copy(
          shopName = shopName.trim().ifBlank { db.shopConfig.shopName },
          ownerName = owner.displayName,
          phone = cleanPhone.ifBlank { db.shopConfig.phone },
        )
      syncedCfg = nextCfg
      db.copy(
        shopConfig = nextCfg,
        adminStaff = listOf(owner) + filtered,
        auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", owner.displayName, "OWNER_PIN_SETUP", "Owner PBKDF2 PIN configured")) + db.auditLogs,
      )
    }
    firestoreBridge.setDoc("admin_staff", owner.id, StoreJsonCodec.encodeAdminStaff(owner))
    syncedCfg?.let { firestoreBridge.setDoc("store_settings", "shop_config", StoreJsonCodec.encodeShopConfig(it)) }
    updateSession { it.copy(activeAdminId = owner.id) }
    return true
  }

  fun loginAdmin(identifier: String, pin: String): Pair<AdminStaff?, String> {
    val clean = identifier.trim().lowercase().ifBlank { "owner" }
    val cleanPhone = SecurityUtils.normalizeIndianPhone(clean)
    val staff =
      _database.value.adminStaff.firstOrNull {
        it.username.lowercase() == clean ||
          (clean == "owner" && it.role == AdminRole.OWNER) ||
          (cleanPhone.length == 10 && it.phone == cleanPhone)
      } ?: return null to "Admin account not found."
    if (!staff.isActive) {
      return null to "This staff admin account is deactivated."
    }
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

  fun changeAdminPin(adminId: String, currentPin: String, newPin: String): Pair<Boolean, String> {
    if (!requireAdminOrOwner("change admin PIN")) {
      return false to "Permission denied: Owner or Admin role required."
    }
    if (newPin.length < 4) return false to "New PIN must be at least 4 characters."
    val admin = _database.value.adminStaff.firstOrNull { it.id == adminId } ?: return false to "Admin not found."
    if (!SecurityUtils.verifyPinPbkdf2(currentPin, admin.pinSalt, admin.pinHash)) {
      return false to "Current PIN is incorrect."
    }
    val salt = SecurityUtils.generateSaltBase64()
    val hash = SecurityUtils.hashPinPbkdf2(newPin, salt)
    var updatedAdmin: AdminStaff? = null
    updateDatabase { db ->
      db.copy(
        adminStaff = db.adminStaff.map {
          if (it.id == adminId) it.copy(pinHash = hash, pinSalt = salt).also { u -> updatedAdmin = u } else it
        },
        auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", admin.username, "ADMIN_PIN_CHANGED", "Security PIN updated")) + db.auditLogs,
      )
    }
    updatedAdmin?.let { firestoreBridge.setDoc("admin_staff", it.id, StoreJsonCodec.encodeAdminStaff(it)) }
    return true to "Security PIN updated successfully!"
  }

  fun logoutAdmin() {
    updateSession { it.copy(activeAdminId = null) }
  }

  fun createOrUpdateStaffAdmin(
    username: String,
    displayName: String,
    pin: String,
    permissions: Set<String>,
    phone: String = "",
    existingId: String? = null,
    isActive: Boolean = true,
  ) {
    if (!requireAdminOrOwner("manage staff admins")) return
    var savedStaff: AdminStaff? = null
    updateDatabase { db ->
      val nextStaff =
        if (existingId != null) {
          db.adminStaff.map { st ->
            if (st.id == existingId && st.role != AdminRole.OWNER) {
              val salt = if (pin.length >= 4) SecurityUtils.generateSaltBase64() else st.pinSalt
              val hash = if (pin.length >= 4) SecurityUtils.hashPinPbkdf2(pin, salt) else st.pinHash
              st.copy(
                username = username.trim().lowercase(),
                phone = SecurityUtils.normalizeIndianPhone(phone),
                displayName = displayName.trim(),
                pinHash = hash,
                pinSalt = salt,
                permissions = permissions,
                isActive = isActive,
              ).also { savedStaff = it }
            } else st
          }
        } else {
          val salt = SecurityUtils.generateSaltBase64()
          val hash = SecurityUtils.hashPinPbkdf2(pin, salt)
          val created =
            AdminStaff(
              id = "staff_${System.currentTimeMillis()}",
              username = username.trim().lowercase(),
              phone = SecurityUtils.normalizeIndianPhone(phone),
              displayName = displayName.trim(),
              role = AdminRole.STAFF,
              pinHash = hash,
              pinSalt = salt,
              permissions = permissions,
              isActive = isActive,
            )
          savedStaff = created
          db.adminStaff + created
        }
      db.copy(
        adminStaff = nextStaff,
        auditLogs = listOf(SecurityAuditLog("log_${System.currentTimeMillis()}", "OWNER", "STAFF_SAVED", "Saved staff ${username.trim()}")) + db.auditLogs,
      )
    }
    savedStaff?.let { firestoreBridge.setDoc("admin_staff", it.id, StoreJsonCodec.encodeAdminStaff(it)) }
  }

  fun toggleStaffAdminActive(staffId: String, active: Boolean) {
    if (!requireAdminOrOwner("update staff status")) return
    var updatedStaff: AdminStaff? = null
    updateDatabase { db ->
      db.copy(
        adminStaff = db.adminStaff.map {
          if (it.id == staffId && it.role != AdminRole.OWNER) it.copy(isActive = active).also { u -> updatedStaff = u } else it
        }
      )
    }
    updatedStaff?.let { firestoreBridge.updateDoc("admin_staff", it.id, StoreJsonCodec.encodeAdminStaff(it)) }
  }

  fun deleteStaffAdmin(staffId: String) {
    if (!requireAdminOrOwner("delete staff accounts")) return
    updateDatabase { db ->
      db.copy(adminStaff = db.adminStaff.filterNot { it.id == staffId && it.role != AdminRole.OWNER })
    }
    firestoreBridge.deleteDoc("admin_staff", staffId)
  }

  // CRUD helpers for Products, Orders, Categories, Banners, Welcome Slides, Sellers, Themes, Branding, Settings
  fun saveProduct(product: Product) {
    if (!requireAdminOrOwner("save or update store products")) return
    val base =
      if (product.approvalStatus == ProductApprovalStatus.APPROVED && product.rejectionReason.isNotBlank()) {
        product.copy(rejectionReason = "")
      } else product
    val clean = base.copy(updatedAt = nextUpdatedAt(base.updatedAt))
    pendingDeletedProductIds.remove(clean.id)
    pendingLocalProducts[clean.id] = clean
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      val exists = db.products.any { it.id == clean.id }
      val next = if (exists) db.products.map { if (it.id == clean.id) clean else it } else listOf(clean) + db.products
      db.copy(products = next)
    }
    firestoreBridge.setDoc("products", clean.id, StoreJsonCodec.encodeProduct(clean))
  }

  suspend fun saveProductWithConfirmation(product: Product): Pair<Boolean, String> {
    if (!requireAdminOrOwner("save or update store products")) {
      return false to adminDeniedError("save or update store products")
    }
    val previousProduct = _database.value.products.firstOrNull { it.id == product.id }
    val base =
      if (product.approvalStatus == ProductApprovalStatus.APPROVED && product.rejectionReason.isNotBlank()) {
        product.copy(rejectionReason = "")
      } else product
    val clean = base.copy(updatedAt = nextUpdatedAt(base.updatedAt))
    pendingDeletedProductIds.remove(clean.id)
    pendingLocalProducts[clean.id] = clean
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      val exists = db.products.any { it.id == clean.id }
      val next = if (exists) db.products.map { if (it.id == clean.id) clean else it } else listOf(clean) + db.products
      db.copy(products = next)
    }
    val (ok, err) = firestoreBridge.setDocWithResult(
      collection = "products",
      docId = clean.id,
      data = StoreJsonCodec.encodeProduct(clean),
      silentOnPermissionDenied = false,
    )
    if (!ok) {
      if (previousProduct != null) {
        pendingLocalProducts.remove(clean.id)
        updateDatabase { db -> db.copy(products = db.products.map { if (it.id == clean.id) previousProduct else it }) }
      } else {
        pendingLocalProducts.remove(clean.id)
        updateDatabase { db -> db.copy(products = db.products.filterNot { it.id == clean.id }) }
      }
      persistPendingProductQueueToDisk()
      return false to (err.ifBlank { "Firestore save failed. ${authDiagnosticsText()}" })
    }
    return true to "Product \"${clean.name}\" saved & synced live!"
  }

  suspend fun toggleSellerProductStockConfirmed(product: Product, seller: SellerAccount): Pair<Boolean, String> {
    if (product.sellerId != seller.id) {
      return false to localized(
        "Permission denied: You can only update stock for your own products.",
        "অনুমতি নেই: শুধুমাত্র আপনার নিজের প্রোডাক্টের স্টক পরিবর্তন করতে পারবেন।",
      )
    }
    val previousProduct = _database.value.products.firstOrNull { it.id == product.id }
    val updated = product.copy(
      stock = product.stock.coerceAtLeast(0),
      updatedAt = nextUpdatedAt(product.updatedAt),
    )
    pendingDeletedProductIds.remove(updated.id)
    pendingLocalProducts[updated.id] = updated
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      val exists = db.products.any { it.id == updated.id }
      val nextProducts =
        if (exists) db.products.map { if (it.id == updated.id) updated else it }
        else listOf(updated) + db.products
      db.copy(products = nextProducts)
    }
    val (ok, err) = firestoreBridge.setDocWithResult(
      collection = "products",
      docId = updated.id,
      data = StoreJsonCodec.encodeProduct(updated),
      silentOnPermissionDenied = false,
    )
    if (!ok) {
      if (previousProduct != null) {
        pendingLocalProducts.remove(updated.id)
        updateDatabase { db -> db.copy(products = db.products.map { if (it.id == updated.id) previousProduct else it }) }
        persistPendingProductQueueToDisk()
      }
      return false to localized(
        "Cloud stock sync failed: $err",
        "ক্লাউড স্টক আপডেট ব্যর্থ হয়েছে: $err",
      )
    }
    return if (updated.stock <= 0) {
      true to localized(
        "\"${updated.name}\" marked Out of Stock & synced!",
        "\"${updated.name}\" স্টক আউট ও সিঙ্ক হয়েছে!",
      )
    } else {
      true to localized(
        "\"${updated.name}\" is now In Stock (${updated.stock}) & synced!",
        "\"${updated.name}\" ইন স্টক (${updated.stock}) ও সিঙ্ক হয়েছে!",
      )
    }
  }

  fun toggleSellerProductStock(product: Product, seller: SellerAccount): Pair<Boolean, String> {
    if (product.sellerId != seller.id) {
      return false to localized(
        "Permission denied: You can only update stock for your own products.",
        "অনুমতি নেই: শুধুমাত্র আপনার নিজের প্রোডাক্টের স্টক পরিবর্তন করতে পারবেন।",
      )
    }
    val updated = product.copy(
      stock = product.stock.coerceAtLeast(0),
      updatedAt = nextUpdatedAt(product.updatedAt),
    )
    pendingDeletedProductIds.remove(updated.id)
    pendingLocalProducts[updated.id] = updated
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      val exists = db.products.any { it.id == updated.id }
      val nextProducts =
        if (exists) db.products.map { if (it.id == updated.id) updated else it }
        else listOf(updated) + db.products
      db.copy(products = nextProducts)
    }
    firestoreBridge.setDoc("products", updated.id, StoreJsonCodec.encodeProduct(updated), silentOnPermissionDenied = true)
    return if (updated.stock <= 0) {
      true to localized(
        "\"${updated.name}\" marked Out of Stock!",
        "\"${updated.name}\" স্টক আউট করা হয়েছে!",
      )
    } else {
      true to localized(
        "\"${updated.name}\" is now In Stock (${updated.stock})!",
        "\"${updated.name}\" ইন স্টক (${updated.stock}) করা হয়েছে!",
      )
    }
  }

  suspend fun deleteSellerProductConfirmed(productId: String, seller: SellerAccount): Pair<Boolean, String> {
    val existing = _database.value.products.firstOrNull { it.id == productId }
      ?: return false to "Product not found."
    if (existing.sellerId != seller.id) {
      return false to "You can only delete your own products."
    }
    val (ok, err) = firestoreBridge.deleteDocWithResult("products", productId, silentOnPermissionDenied = false)
    if (!ok) {
      return false to "Firestore delete failed: ${err.ifBlank { "Permission denied or network error." }}"
    }
    cleanupProductStorageMedia(existing)
    pendingLocalProducts.remove(productId)
    pendingDeletedProductIds.add(productId)
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(products = db.products.filterNot { it.id == productId }) }
    return true to "\"${existing.name}\" permanently deleted from Firestore!"
  }

  fun deleteSellerProduct(productId: String, seller: SellerAccount): Pair<Boolean, String> {
    val existing = _database.value.products.firstOrNull { it.id == productId }
      ?: return false to "Product not found."
    if (existing.sellerId != seller.id) {
      return false to "You can only delete your own products."
    }
    pendingLocalProducts.remove(productId)
    pendingDeletedProductIds.add(productId)
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(products = db.products.filterNot { it.id == productId }) }
    firestoreBridge.deleteDoc("products", productId, silentOnPermissionDenied = true)
    return true to "\"${existing.name}\" removed."
  }

  suspend fun saveSellerProductForReviewConfirmed(product: Product, seller: SellerAccount): Pair<Boolean, String> {
    val now = nextUpdatedAt(product.updatedAt)
    val pendingProd =
      product.copy(
        sellerId = seller.id,
        sellerName = seller.shopName,
        isEnabled = false,
        approvalStatus = ProductApprovalStatus.PENDING_REVIEW,
        rejectionReason = "",
        submittedAt = now,
        updatedAt = now,
      )
    val timeStr = java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.ENGLISH).format(java.util.Date(now))
    val adminAlert =
      StoreNotification(
        id = "notif_admin_${now}_${UUID.randomUUID().toString().take(4)}",
        title = "Seller Product Review Needed (7–24h)",
        message = "${seller.shopName} submitted \"${pendingProd.name}\" (₹${pendingProd.price.toInt()}) for Owner approval before going live.",
        timeLabel = timeStr,
        isRead = false,
        type = "product_review",
        audienceType = NotificationAudience.ADMIN_ALERT.name,
        targetId = "owner",
        targetLabel = "Store Owner",
        senderRole = "SELLER",
        senderName = "${seller.shopName} (${seller.ownerName})",
        createdAt = now,
      )
    val sellerReceipt =
      StoreNotification(
        id = "notif_seller_${now}_${UUID.randomUUID().toString().take(4)}",
        title = "Product Submitted for 7–24h Review",
        message = "\"${pendingProd.name}\" is queued for Owner review and will go live within 7–24 hours after verification.",
        timeLabel = timeStr,
        isRead = false,
        type = "product_review",
        audienceType = NotificationAudience.SELLER.name,
        targetId = seller.id,
        targetLabel = seller.shopName,
        senderRole = "SYSTEM",
        senderName = "Moderation Desk",
        createdAt = now + 1,
      )
    val log =
      SecurityAuditLog(
        id = "log_$now",
        actor = seller.shopName,
        action = "SELLER_PRODUCT_SUBMITTED_FOR_REVIEW",
        details = "${pendingProd.name} (${pendingProd.id}) queued for 7-24h approval",
      )
    pendingDeletedProductIds.remove(pendingProd.id)
    pendingLocalProducts[pendingProd.id] = pendingProd
    pendingLocalNotifications[adminAlert.id] = adminAlert
    pendingLocalNotifications[sellerReceipt.id] = sellerReceipt
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      val exists = db.products.any { it.id == pendingProd.id }
      val nextProducts = if (exists) db.products.map { if (it.id == pendingProd.id) pendingProd else it } else listOf(pendingProd) + db.products
      db.copy(
        products = nextProducts,
        notifications = listOf(adminAlert, sellerReceipt) + db.notifications,
        auditLogs = listOf(log) + db.auditLogs,
      )
    }
    val (ok, err) = firestoreBridge.setDocWithResult(
      collection = "products",
      docId = pendingProd.id,
      data = StoreJsonCodec.encodeProduct(pendingProd),
      silentOnPermissionDenied = false,
    )
    syncCollectionDocs(
      "notifications",
      listOf(
        adminAlert.id to StoreJsonCodec.encodeNotification(adminAlert),
        sellerReceipt.id to StoreJsonCodec.encodeNotification(sellerReceipt),
      ),
      silentOnPermissionDenied = true,
    )
    return if (ok) {
      true to "\"${pendingProd.name}\" uploaded to Firestore & queued in Owner Pending Review (7–24h)!"
    } else {
      false to "Cloud upload blocked ($err). Saved locally on this device — paste updated Firestore Security Rules so Owner Pending Review receives it."
    }
  }

  fun saveSellerProductForReview(product: Product, seller: SellerAccount): Product {
    val now = nextUpdatedAt(product.updatedAt)
    val pendingProd =
      product.copy(
        sellerId = seller.id,
        sellerName = seller.shopName,
        isEnabled = false,
        approvalStatus = ProductApprovalStatus.PENDING_REVIEW,
        rejectionReason = "",
        submittedAt = now,
        updatedAt = now,
      )
    val timeStr = java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.ENGLISH).format(java.util.Date(now))
    val adminAlert =
      StoreNotification(
        id = "notif_admin_${now}_${UUID.randomUUID().toString().take(4)}",
        title = "Seller Product Review Needed (7–24h)",
        message = "${seller.shopName} submitted \"${pendingProd.name}\" (₹${pendingProd.price.toInt()}) for Owner approval before going live.",
        timeLabel = timeStr,
        isRead = false,
        type = "product_review",
        audienceType = NotificationAudience.ADMIN_ALERT.name,
        targetId = "owner",
        targetLabel = "Store Owner",
        senderRole = "SELLER",
        senderName = "${seller.shopName} (${seller.ownerName})",
        createdAt = now,
      )
    val sellerReceipt =
      StoreNotification(
        id = "notif_seller_${now}_${UUID.randomUUID().toString().take(4)}",
        title = "Product Submitted for 7–24h Review",
        message = "\"${pendingProd.name}\" is queued for Owner review and will go live within 7–24 hours after verification.",
        timeLabel = timeStr,
        isRead = false,
        type = "product_review",
        audienceType = NotificationAudience.SELLER.name,
        targetId = seller.id,
        targetLabel = seller.shopName,
        senderRole = "SYSTEM",
        senderName = "Moderation Desk",
        createdAt = now + 1,
      )
    val log =
      SecurityAuditLog(
        id = "log_$now",
        actor = seller.shopName,
        action = "SELLER_PRODUCT_SUBMITTED_FOR_REVIEW",
        details = "${pendingProd.name} (${pendingProd.id}) queued for 7-24h approval",
      )
    pendingDeletedProductIds.remove(pendingProd.id)
    pendingLocalProducts[pendingProd.id] = pendingProd
    pendingLocalNotifications[adminAlert.id] = adminAlert
    pendingLocalNotifications[sellerReceipt.id] = sellerReceipt
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      val exists = db.products.any { it.id == pendingProd.id }
      val nextProducts = if (exists) db.products.map { if (it.id == pendingProd.id) pendingProd else it } else listOf(pendingProd) + db.products
      db.copy(
        products = nextProducts,
        notifications = listOf(adminAlert, sellerReceipt) + db.notifications,
        auditLogs = listOf(log) + db.auditLogs,
      )
    }
    firestoreBridge.setDoc("products", pendingProd.id, StoreJsonCodec.encodeProduct(pendingProd), silentOnPermissionDenied = true)
    syncCollectionDocs(
      "notifications",
      listOf(
        adminAlert.id to StoreJsonCodec.encodeNotification(adminAlert),
        sellerReceipt.id to StoreJsonCodec.encodeNotification(sellerReceipt),
      ),
      silentOnPermissionDenied = true,
    )
    return pendingProd
  }

  suspend fun moderateSellerProductWithConfirmation(
    productId: String,
    approve: Boolean,
    adminActor: AdminStaff,
    rejectionReason: String = "",
  ): Pair<Boolean, String> {
    if (!requireAdminOrOwner("moderate seller products")) {
      return false to adminDeniedError("moderate seller products")
    }
    val now = System.currentTimeMillis()
    val existing = _database.value.products.firstOrNull { it.id == productId }
      ?: return false to "Product not found."
    val cleanReason = rejectionReason.trim().ifBlank { "Needs clearer photo, pricing, or catalog details." }
    val next =
      if (approve) {
        existing.copy(
          approvalStatus = ProductApprovalStatus.APPROVED,
          isEnabled = true,
          rejectionReason = "",
          reviewedAt = now,
          updatedAt = nextUpdatedAt(existing.updatedAt),
        )
      } else {
        existing.copy(
          approvalStatus = ProductApprovalStatus.REJECTED,
          isEnabled = false,
          rejectionReason = cleanReason,
          reviewedAt = now,
          updatedAt = nextUpdatedAt(existing.updatedAt),
        )
      }
    val (ok, err) = firestoreBridge.setDocWithResult(
      collection = "products",
      docId = next.id,
      data = StoreJsonCodec.encodeProduct(next),
      silentOnPermissionDenied = false,
    )
    if (!ok) {
      return false to "Firestore update failed: ${err.ifBlank { authDiagnosticsText() }}"
    }
    val timeStr = java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.ENGLISH).format(java.util.Date(now))
    val sellerNotif =
      if (next.sellerId != "owner" && next.sellerId.isNotBlank()) {
        StoreNotification(
          id = "notif_mod_${now}_${UUID.randomUUID().toString().take(4)}",
          title = if (approve) "Product Approved & Live!" else "Product Review Update",
          message =
            if (approve) "Great news! \"${next.name}\" has been approved by ${adminActor.displayName} and is now live in the store."
            else "\"${next.name}\" was not approved yet. Reason: $cleanReason",
          timeLabel = timeStr,
          isRead = false,
          type = "product_review",
          audienceType = NotificationAudience.SELLER.name,
          targetId = next.sellerId,
          targetLabel = next.sellerName,
          senderRole = adminActor.role.name,
          senderName = adminActor.displayName,
          createdAt = now,
        ).also { pendingLocalNotifications[it.id] = it }
      } else null
    val log =
      SecurityAuditLog(
        id = "log_$now",
        actor = adminActor.displayName,
        action = if (approve) "PRODUCT_APPROVED" else "PRODUCT_REJECTED",
        details = "${next.name} (${next.id})" + if (!approve) ": $cleanReason" else "",
      )
    pendingDeletedProductIds.remove(next.id)
    pendingLocalProducts[next.id] = next
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      db.copy(
        products = db.products.map { if (it.id == productId) next else it },
        notifications = if (sellerNotif != null) listOf(sellerNotif) + db.notifications else db.notifications,
        auditLogs = listOf(log) + db.auditLogs,
      )
    }
    sellerNotif?.let { firestoreBridge.setDoc("notifications", it.id, StoreJsonCodec.encodeNotification(it), silentOnPermissionDenied = true) }
    return if (approve) {
      true to "\"${next.name}\" approved & published live in Firestore!"
    } else {
      true to "\"${next.name}\" marked Rejected & seller notified."
    }
  }

  fun moderateSellerProduct(
    productId: String,
    approve: Boolean,
    adminActor: AdminStaff,
    rejectionReason: String = "",
  ): Boolean {
    if (!requireAdminOrOwner("moderate seller products")) return false
    val now = System.currentTimeMillis()
    var updatedProd: Product? = null
    var sellerNotif: StoreNotification? = null
    updateDatabase { db ->
      val existing = db.products.firstOrNull { it.id == productId } ?: return@updateDatabase db
      val cleanReason = rejectionReason.trim().ifBlank { "Needs clearer photo, pricing, or catalog details." }
      val next =
        if (approve) {
          existing.copy(
            approvalStatus = ProductApprovalStatus.APPROVED,
            isEnabled = true,
            rejectionReason = "",
            reviewedAt = now,
            updatedAt = nextUpdatedAt(existing.updatedAt),
          )
        } else {
          existing.copy(
            approvalStatus = ProductApprovalStatus.REJECTED,
            isEnabled = false,
            rejectionReason = cleanReason,
            reviewedAt = now,
            updatedAt = nextUpdatedAt(existing.updatedAt),
          )
        }
      updatedProd = next
      pendingDeletedProductIds.remove(next.id)
      pendingLocalProducts[next.id] = next
      val timeStr = java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.ENGLISH).format(java.util.Date(now))
      val notif =
        if (next.sellerId != "owner" && next.sellerId.isNotBlank()) {
          StoreNotification(
            id = "notif_mod_${now}_${UUID.randomUUID().toString().take(4)}",
            title = if (approve) "Product Approved & Live!" else "Product Review Update",
            message =
              if (approve) "Great news! \"${next.name}\" has been approved by ${adminActor.displayName} and is now live in the store."
              else "\"${next.name}\" was not approved yet. Reason: $cleanReason",
            timeLabel = timeStr,
            isRead = false,
            type = "product_review",
            audienceType = NotificationAudience.SELLER.name,
            targetId = next.sellerId,
            targetLabel = next.sellerName,
            senderRole = adminActor.role.name,
            senderName = adminActor.displayName,
            createdAt = now,
          ).also {
            sellerNotif = it
            pendingLocalNotifications[it.id] = it
          }
        } else null
      val log =
        SecurityAuditLog(
          id = "log_$now",
          actor = adminActor.displayName,
          action = if (approve) "PRODUCT_APPROVED" else "PRODUCT_REJECTED",
          details = "${next.name} (${next.id})" + if (!approve) ": $cleanReason" else "",
        )
      db.copy(
        products = db.products.map { if (it.id == productId) next else it },
        notifications = if (notif != null) listOf(notif) + db.notifications else db.notifications,
        auditLogs = listOf(log) + db.auditLogs,
      )
    }
    persistPendingProductQueueToDisk()
    updatedProd?.let { firestoreBridge.setDoc("products", it.id, StoreJsonCodec.encodeProduct(it)) }
    sellerNotif?.let { firestoreBridge.setDoc("notifications", it.id, StoreJsonCodec.encodeNotification(it)) }
    return updatedProd != null
  }

  private suspend fun cleanupProductStorageMedia(product: Product) {
    val urls = (product.imageUris + listOf(product.videoUrl, product.videoThumbnailUri))
      .map { it.trim() }
      .filter { it.contains("firebasestorage.googleapis.com") || it.startsWith("gs://") }
      .distinct()
    urls.forEach { url ->
      runCatching { firestoreBridge.deleteStorageFileByUrl(url) }
    }
  }

  suspend fun deleteProductWithConfirmation(productId: String): Pair<Boolean, String> {
    if (!requireAdminOrOwner("delete products")) {
      return false to adminDeniedError("delete products")
    }
    val existing = _database.value.products.firstOrNull { it.id == productId }
      ?: return false to "Product not found."
    val (ok, err) = firestoreBridge.deleteDocWithResult("products", productId, silentOnPermissionDenied = false)
    if (!ok) {
      return false to "Firestore delete failed: ${err.ifBlank { authDiagnosticsText() }}"
    }
    cleanupProductStorageMedia(existing)
    pendingLocalProducts.remove(productId)
    pendingDeletedProductIds.add(productId)
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(products = db.products.filterNot { it.id == productId }) }
    return true to "Product \"${existing.name}\" permanently deleted from Firestore!"
  }

  fun deleteProduct(productId: String) {
    if (!requireAdminOrOwner("delete products")) return
    pendingLocalProducts.remove(productId)
    pendingDeletedProductIds.add(productId)
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(products = db.products.filterNot { it.id == productId }) }
    firestoreBridge.deleteDoc("products", productId)
  }

  fun updateOrderStatus(orderId: String, status: OrderStatus, paymentStatus: PaymentStatus? = null) {
    if (!requireAdminOrOwner("update order status")) return
    var updatedOrder: Order? = null
    val nowMs = System.currentTimeMillis()
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map { o ->
            if (o.id == orderId) {
              val sellerPct =
                o.platformFeePercent
                  ?: o.items.firstOrNull()?.sellerId?.let { sid ->
                    db.sellers.firstOrNull { it.id == sid }?.commissionPercent
                  }
                  ?: db.payoutRules.defaultCommissionPercent
              val nextDeliveredAt =
                when (status) {
                  OrderStatus.DELIVERED -> if (o.deliveredAt > 0L) o.deliveredAt else nowMs
                  else -> o.deliveredAt
                }
              val nextRtoCharge =
                when (status) {
                  OrderStatus.RTO_RECEIVED -> if (o.rtoCharge > 0.0) o.rtoCharge else db.payoutRules.defaultRtoCharge
                  else -> 0.0
                }
              o.copy(
                status = status,
                paymentStatus = paymentStatus ?: o.paymentStatus,
                deliveredAt = nextDeliveredAt,
                rtoCharge = nextRtoCharge,
                platformFeePercent = sellerPct,
              ).also { u -> updatedOrder = u }
            } else o
          }
      )
    }
    updatedOrder?.let { firestoreBridge.updateDoc("orders", it.id, StoreJsonCodec.encodeOrder(it)) }
  }

  fun verifyOrderPayment(orderId: String, received: Boolean) {
    if (!requireAdminOrOwner("verify order payments")) return
    var updatedOrder: Order? = null
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map { o ->
            if (o.id == orderId) {
              o.copy(
                paymentStatus = if (received) PaymentStatus.PAID else PaymentStatus.FAILED,
                status = if (received && o.status == OrderStatus.PENDING) OrderStatus.CONFIRMED else o.status,
              ).also { updatedOrder = it }
            } else o
          }
      )
    }
    updatedOrder?.let { firestoreBridge.updateDoc("orders", it.id, StoreJsonCodec.encodeOrder(it)) }
    updateSession { s ->
      if (s.pendingUpiOrder?.orderId == orderId && received) s.copy(pendingUpiOrder = null) else s
    }
  }

  fun bookCourier(
    orderId: String,
    courierName: String,
    awbNumber: String,
    trackingUrl: String,
    deliveryType: String = "Standard",
    estimatedDays: Int = 4,
    weightGrams: Int = 350,
    dimensions: String = "20x15x10 cm",
  ) {
    if (!requireAdminOrOwner("book courier dispatch")) return
    var updatedOrder: Order? = null
    updateDatabase { db ->
      db.copy(
        orders =
          db.orders.map {
            if (it.id == orderId) {
              it.copy(
                courierPartner = courierName,
                awbNumber = awbNumber.trim(),
                trackingUrl = trackingUrl.trim(),
                deliveryType = deliveryType,
                estimatedDays = estimatedDays,
                packageWeightGrams = weightGrams,
                packageDimensions = dimensions,
                status = OrderStatus.SHIPPED,
              ).also { updatedOrder = it }
            } else it
          }
      )
    }
    updatedOrder?.let { firestoreBridge.updateDoc("orders", it.id, StoreJsonCodec.encodeOrder(it)) }
  }

  fun updateSellerOrderLogistics(
    orderId: String,
    status: OrderStatus,
    courierPartner: String,
    awbNumber: String,
  ) {
    var updatedOrder: Order? = null
    updateDatabase { db ->
      val matchedCourier = db.courierCompanies.firstOrNull { it.name.equals(courierPartner.trim(), ignoreCase = true) }
      val url =
        if (awbNumber.isNotBlank() && matchedCourier != null) {
          matchedCourier.trackingUrlTemplate.replace("{awb}", awbNumber.trim())
        } else ""
      db.copy(
        orders =
          db.orders.map { o ->
            if (o.id == orderId) {
              o.copy(
                status = status,
                courierPartner = courierPartner.trim().ifBlank { o.courierPartner },
                awbNumber = awbNumber.trim().ifBlank { o.awbNumber },
                trackingUrl = url.ifBlank { o.trackingUrl },
              ).also { updatedOrder = it }
            } else o
          }
      )
    }
    if (isAdminOrOwnerSignedIn) {
      updatedOrder?.let { firestoreBridge.updateDoc("orders", it.id, StoreJsonCodec.encodeOrder(it), silentOnPermissionDenied = true) }
    }
  }

  fun resolveOrImportSharedProduct(uri: android.net.Uri): Product? {
    val segments = uri.pathSegments
    val prodId = segments.lastOrNull()?.takeIf { it.isNotBlank() && it != "product" } ?: return null
    val existing = _database.value.products.firstOrNull { it.id == prodId }
    if (existing != null) return existing

    val name = uri.getQueryParameter("name")?.takeIf { it.isNotBlank() } ?: return null
    val price = uri.getQueryParameter("price")?.toDoubleOrNull()?.coerceAtLeast(1.0) ?: return null
    val mrp = uri.getQueryParameter("mrp")?.toDoubleOrNull()?.coerceAtLeast(price) ?: price
    val cat = uri.getQueryParameter("cat").orEmpty().ifBlank { "cat_photo" }
    val sellerName = uri.getQueryParameter("seller").orEmpty().ifBlank { "Shared Partner Store" }
    val isCustom = uri.getQueryParameter("custom") != "0"
    val allowPhoto = uri.getQueryParameter("photo") != "0"
    val resName = uri.getQueryParameter("res").orEmpty().ifBlank { "img_hero_gifts" }
    val desc = uri.getQueryParameter("desc").orEmpty().ifBlank { "Shared personalized gift from ${_database.value.shopConfig.shopName}." }

    val imported = Product(
      id = prodId,
      name = name,
      description = desc,
      categoryId = cat,
      sellerId = "shared",
      sellerName = sellerName,
      price = price,
      mrp = mrp,
      stock = 20,
      isCustomizable = isCustom,
      allowPhotoUpload = allowPhoto,
      imageResNames = listOf(resName),
    )
    updateDatabase { db ->
      val exists = db.products.any { it.id == imported.id }
      val next = if (exists) db.products.map { if (it.id == imported.id) imported else it } else listOf(imported) + db.products
      db.copy(products = next)
    }
    if (isAdminOrOwnerSignedIn) {
      firestoreBridge.setDoc("products", imported.id, StoreJsonCodec.encodeProduct(imported), silentOnPermissionDenied = true)
    }
    return imported
  }

  fun addCustomCourierCompany(
    name: String,
    urlTemplate: String,
    badge: String = "",
    phone: String = "",
    websiteUrl: String = "",
    description: String = "",
    existingId: String? = null,
    setAsDefault: Boolean = false,
  ) {
    if (!requireAdminOrOwner("manage courier companies")) return
    val cleanId = existingId ?: "c_${System.currentTimeMillis()}"
    val company = CourierCompany(
      id = cleanId,
      name = name.trim(),
      trackingUrlTemplate = urlTemplate.trim(),
      badge = badge.trim(),
      phone = phone.trim(),
      websiteUrl = websiteUrl.trim(),
      description = description.trim(),
      isCustom = true,
    )
    var syncedCfg: ShopConfig? = null
    updateDatabase { db ->
      val exists = db.courierCompanies.any { it.id == cleanId }
      val nextList =
        if (exists) db.courierCompanies.map { if (it.id == cleanId) company else it }
        else db.courierCompanies + company
      val nextCfg = if (setAsDefault) db.shopConfig.copy(defaultCourierId = cleanId) else db.shopConfig
      if (setAsDefault) syncedCfg = nextCfg
      db.copy(courierCompanies = nextList, shopConfig = nextCfg)
    }
    firestoreBridge.setDoc("couriers", company.id, StoreJsonCodec.encodeCourier(company))
    syncedCfg?.let { firestoreBridge.setDoc("store_settings", "shop_config", StoreJsonCodec.encodeShopConfig(it)) }
  }

  fun deleteOrder(orderId: String) {
    if (!requireAdminOrOwner("delete orders")) return
    updateDatabase { db -> db.copy(orders = db.orders.filterNot { it.id == orderId }) }
    firestoreBridge.deleteDoc("orders", orderId)
  }

  fun clearAllOrders() {
    if (!requireAdminOrOwner("clear orders")) return
    var existingIds: List<String> = emptyList()
    updateDatabase { db ->
      existingIds = db.orders.map { it.id }
      db.copy(orders = emptyList())
    }
    if (existingIds.isNotEmpty()) {
      val ops = JSONArray()
      existingIds.forEach { oid ->
        ops.put(JSONObject().apply { put("op", "delete"); put("col", "orders"); put("id", oid) })
      }
      firestoreBridge.batchWrite(ops)
    }
  }

  fun deleteReview(reviewId: String) {
    if (!requireAdminOrOwner("delete reviews")) return
    updateDatabase { db -> db.copy(reviews = db.reviews.filterNot { it.id == reviewId }) }
    firestoreBridge.deleteDoc("reviews", reviewId)
  }

  fun saveCategory(category: CategoryItem) {
    if (!requireAdminOrOwner("save categories")) return
    updateDatabase { db ->
      val exists = db.categories.any { it.id == category.id }
      val next = if (exists) db.categories.map { if (it.id == category.id) category else it } else db.categories + category
      db.copy(categories = next.sortedBy { it.sortOrder })
    }
    firestoreBridge.setDoc("categories", category.id, StoreJsonCodec.encodeCategory(category))
  }

  fun deleteCategory(categoryId: String) {
    if (!requireAdminOrOwner("delete categories")) return
    if (categoryId == "all") return
    updateDatabase { db -> db.copy(categories = db.categories.filterNot { it.id == categoryId }) }
    firestoreBridge.deleteDoc("categories", categoryId)
  }

  fun moveCategoryOrder(categoryId: String, direction: Int) {
    if (!requireAdminOrOwner("reorder categories")) return
    var reordered: List<CategoryItem> = emptyList()
    updateDatabase { db ->
      val list = db.categories.sortedBy { it.sortOrder }.toMutableList()
      val idx = list.indexOfFirst { it.id == categoryId }
      val targetIdx = idx + direction
      if (idx in list.indices && targetIdx in list.indices && list[idx].id != "all" && list[targetIdx].id != "all") {
        val item = list.removeAt(idx)
        list.add(targetIdx, item)
        reordered = list.mapIndexed { i, c -> c.copy(sortOrder = i) }
        db.copy(categories = reordered)
      } else db
    }
    syncCollectionDocs("categories", reordered.map { it.id to StoreJsonCodec.encodeCategory(it) })
  }

  private fun bannersSyncEquivalent(local: HeroBanner, remote: HeroBanner): Boolean =
    local.title == remote.title &&
      local.subtitle == remote.subtitle &&
      local.badgeText == remote.badgeText &&
      local.mediaUri == remote.mediaUri &&
      local.linkType == remote.linkType &&
      local.linkTarget == remote.linkTarget &&
      local.sortOrder == remote.sortOrder &&
      local.isActive == remote.isActive &&
      local.sellerId == remote.sellerId &&
      local.productId == remote.productId &&
      local.updatedAt <= remote.updatedAt

  private fun applyLocalBannerUpdate(banner: HeroBanner): HeroBanner {
    val stamped = banner.copy(updatedAt = nextUpdatedAt(banner.updatedAt))
    pendingDeletedBannerIds.remove(stamped.id)
    pendingLocalBanners[stamped.id] = stamped
    persistPendingProductQueueToDisk()
    updateDatabase { db ->
      val exists = db.banners.any { it.id == stamped.id }
      val next = if (exists) db.banners.map { if (it.id == stamped.id) stamped else it } else db.banners + stamped
      db.copy(banners = next.sortedBy { it.sortOrder })
    }
    return stamped
  }

  fun saveBanner(banner: HeroBanner) {
    if (!requireAdminOrOwner("save banners")) return
    val stamped = applyLocalBannerUpdate(banner)
    firestoreBridge.setDoc("banners", stamped.id, StoreJsonCodec.encodeBanner(stamped))
  }

  suspend fun saveBannerWithConfirmation(banner: HeroBanner): Pair<Boolean, String> {
    if (!requireAdminOrOwner("save banners")) {
      return false to adminDeniedError("save banners")
    }
    val previousBanner = _database.value.banners.firstOrNull { it.id == banner.id }
    val stamped = applyLocalBannerUpdate(banner)
    val (ok, err) = firestoreBridge.setDocWithResult(
      collection = "banners",
      docId = stamped.id,
      data = StoreJsonCodec.encodeBanner(stamped),
      silentOnPermissionDenied = false,
    )
    if (!ok) {
      if (previousBanner != null) {
        pendingLocalBanners.remove(stamped.id)
        updateDatabase { db -> db.copy(banners = db.banners.map { if (it.id == stamped.id) previousBanner else it }.sortedBy { it.sortOrder }) }
      } else {
        pendingLocalBanners.remove(stamped.id)
        updateDatabase { db -> db.copy(banners = db.banners.filterNot { it.id == stamped.id }) }
      }
      persistPendingProductQueueToDisk()
      return false to (err.ifBlank { "Failed to sync banner to Firestore. ${authDiagnosticsText()}" })
    }
    return true to "Hero banner \"${stamped.title}\" saved & synced live!"
  }

  suspend fun deleteBannerWithConfirmation(bannerId: String): Pair<Boolean, String> {
    if (!requireAdminOrOwner("delete banners")) {
      return false to adminDeniedError("delete banners")
    }
    val existing = _database.value.banners.firstOrNull { it.id == bannerId }
    val (ok, err) = firestoreBridge.deleteDocWithResult("banners", bannerId, silentOnPermissionDenied = false)
    if (!ok) {
      return false to "Firestore banner delete failed: ${err.ifBlank { authDiagnosticsText() }}"
    }
    val mediaUrl = existing?.mediaUri.orEmpty().trim()
    if (mediaUrl.contains("firebasestorage.googleapis.com") || mediaUrl.startsWith("gs://")) {
      runCatching { firestoreBridge.deleteStorageFileByUrl(mediaUrl) }
    }
    pendingLocalBanners.remove(bannerId)
    pendingDeletedBannerIds.add(bannerId)
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(banners = db.banners.filterNot { it.id == bannerId }) }
    return true to "Hero banner \"${existing?.title ?: bannerId}\" permanently deleted from Firestore!"
  }

  fun deleteBanner(bannerId: String) {
    if (!requireAdminOrOwner("delete banners")) return
    pendingLocalBanners.remove(bannerId)
    pendingDeletedBannerIds.add(bannerId)
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(banners = db.banners.filterNot { it.id == bannerId }) }
    firestoreBridge.deleteDoc("banners", bannerId)
  }

  fun moveBannerOrder(bannerId: String, direction: Int) {
    if (!requireAdminOrOwner("reorder banners")) return
    var reordered: List<HeroBanner> = emptyList()
    updateDatabase { db ->
      val list = db.banners.sortedBy { it.sortOrder }.toMutableList()
      val idx = list.indexOfFirst { it.id == bannerId }
      val target = idx + direction
      if (idx in list.indices && target in list.indices) {
        val item = list.removeAt(idx)
        list.add(target, item)
        val now = System.currentTimeMillis()
        reordered = list.mapIndexed { i, b ->
          b.copy(sortOrder = i, updatedAt = now.coerceAtLeast(b.updatedAt + 1L)).also { pendingLocalBanners[it.id] = it }
        }
        db.copy(banners = reordered)
      } else db
    }
    if (reordered.isNotEmpty()) {
      persistPendingProductQueueToDisk()
      syncCollectionDocs("banners", reordered.map { it.id to StoreJsonCodec.encodeBanner(it) })
    }
  }

  fun saveWelcomeSlide(slide: WelcomeSlide) {
    if (!requireAdminOrOwner("save welcome slides")) return
    updateDatabase { db ->
      val exists = db.welcomeSlides.any { it.id == slide.id }
      val next = if (exists) db.welcomeSlides.map { if (it.id == slide.id) slide else it } else db.welcomeSlides + slide
      db.copy(welcomeSlides = next.sortedBy { it.sortOrder })
    }
    firestoreBridge.setDoc("welcome_slides", slide.id, StoreJsonCodec.encodeWelcomeSlide(slide))
  }

  fun deleteWelcomeSlide(slideId: String) {
    if (!requireAdminOrOwner("delete welcome slides")) return
    updateDatabase { db -> db.copy(welcomeSlides = db.welcomeSlides.filterNot { it.id == slideId }) }
    firestoreBridge.deleteDoc("welcome_slides", slideId)
  }

  fun moveWelcomeSlideOrder(slideId: String, direction: Int) {
    if (!requireAdminOrOwner("reorder welcome slides")) return
    var reordered: List<WelcomeSlide> = emptyList()
    updateDatabase { db ->
      val list = db.welcomeSlides.sortedBy { it.sortOrder }.toMutableList()
      val idx = list.indexOfFirst { it.id == slideId }
      val target = idx + direction
      if (idx in list.indices && target in list.indices) {
        val item = list.removeAt(idx)
        list.add(target, item)
        reordered = list.mapIndexed { i, s -> s.copy(sortOrder = i) }
        db.copy(welcomeSlides = reordered)
      } else db
    }
    syncCollectionDocs("welcome_slides", reordered.map { it.id to StoreJsonCodec.encodeWelcomeSlide(it) })
  }

  fun updateSellerAdminSettings(sellerId: String, status: SellerStatus, commissionPercent: Double, canAddVideo: Boolean) {
    if (!requireAdminOrOwner("update seller settings")) return
    var updatedSeller: SellerAccount? = null
    updateDatabase { db ->
      db.copy(
        sellers =
          db.sellers.map {
            if (it.id == sellerId) {
              it.copy(
                status = status,
                commissionPercent = commissionPercent.coerceIn(0.0, 50.0),
                canAddProductVideos = canAddVideo,
                updatedAt = nextUpdatedAt(it.updatedAt),
              ).also { updatedSeller = it }
            } else it
          }
      )
    }
    updatedSeller?.let {
      pendingDeletedSellerIds.remove(it.id)
      pendingLocalSellers[it.id] = it
      persistPendingProductQueueToDisk()
      firestoreBridge.setDoc("sellers", it.id, StoreJsonCodec.encodeSeller(it))
    }
  }

  fun markSellerCyclePaid(sellerId: String, cycleId: String) {
    if (!requireAdminOrOwner("mark seller settlements paid")) return
    var updatedSeller: SellerAccount? = null
    updateDatabase { db ->
      db.copy(
        sellers =
          db.sellers.map {
            if (it.id == sellerId && !it.paidCycles.contains(cycleId)) {
              it.copy(
                paidCycles = it.paidCycles + cycleId,
                updatedAt = nextUpdatedAt(it.updatedAt),
              ).also { updatedSeller = it }
            } else it
          }
      )
    }
    updatedSeller?.let {
      pendingDeletedSellerIds.remove(it.id)
      pendingLocalSellers[it.id] = it
      persistPendingProductQueueToDisk()
      firestoreBridge.setDoc("sellers", it.id, StoreJsonCodec.encodeSeller(it))
    }
  }

  suspend fun savePayoutRulesWithConfirmation(rules: PayoutRulesConfig): Pair<Boolean, String> {
    if (!requireAdminOrOwner("update payout rules")) {
      return false to adminDeniedError("update payout rules")
    }
    val previous = _database.value.payoutRules
    val stamped = rules.copy(
      defaultCommissionPercent = rules.defaultCommissionPercent.coerceIn(0.0, 50.0),
      defaultRtoCharge = rules.defaultRtoCharge.coerceAtLeast(0.0),
      holdDaysAfterDelivery = rules.holdDaysAfterDelivery.coerceIn(0, 30),
      updatedAt = nextUpdatedAt(previous.updatedAt.coerceAtLeast(rules.updatedAt)),
    )
    updateDatabase { db -> db.copy(payoutRules = stamped) }
    val (ok, err) = firestoreBridge.setDocWithResult(
      collection = "settings",
      docId = "payout_rules",
      data = StoreJsonCodec.encodePayoutRules(stamped),
      silentOnPermissionDenied = false,
    )
    if (!ok) {
      updateDatabase { db -> db.copy(payoutRules = previous) }
      return false to (err.ifBlank { "Failed to save payout rules to Firestore." })
    }
    return true to "Payout rules saved & synced live!"
  }

  suspend fun markSellerOrdersPaidWithConfirmation(
    summary: SellerWeeklyPayoutSummary,
    dateRange: PayoutDateRange,
    rules: PayoutRulesConfig,
    upiId: String,
    transactionId: String,
    paidBy: String,
  ): Pair<Result<PayoutHistoryRecord>, String> {
    if (!requireAdminOrOwner("mark seller payouts paid")) {
      return Result.failure<PayoutHistoryRecord>(IllegalStateException("Permission denied")) to
        adminDeniedError("mark seller payouts paid")
    }
    val cleanTxn = transactionId.trim()
    val cleanUpi = upiId.trim()
    if (cleanTxn.isBlank()) {
      return Result.failure<PayoutHistoryRecord>(IllegalArgumentException("Missing Transaction / UTR ID")) to
        "Please enter Transaction ID / UTR reference."
    }
    if (summary.unpaidOrderIds.isEmpty()) {
      return Result.failure<PayoutHistoryRecord>(IllegalStateException("No unpaid orders")) to
        "No unpaid orders found in this week for ${summary.shopName}."
    }

    val paidAtMs = System.currentTimeMillis()
    val recordId = "payout_${summary.sellerId}_${paidAtMs}"
    val historyRecord = PayoutHistoryRecord(
      id = recordId,
      sellerId = summary.sellerId,
      sellerName = summary.shopName.ifBlank { summary.sellerName },
      weekLabel = dateRange.label,
      weekStartMs = dateRange.startMs,
      weekEndMs = dateRange.endMs,
      deliveredCount = summary.deliveredOrderCount,
      rtoCount = summary.rtoOrderCount,
      grossSales = summary.grossDeliveredSales,
      commissionDeducted = summary.totalCommission,
      rtoDeducted = summary.totalRtoDeduction,
      netPaidAmount = summary.netPayable,
      upiId = cleanUpi,
      transactionId = cleanTxn,
      rtoSplitMode = rules.rtoSplitMode,
      orderIds = summary.unpaidOrderIds,
      paidBy = paidBy.ifBlank { "Store Owner" },
      paidAt = paidAtMs,
    )

    val previousDb = _database.value
    val targetOrderIdSet = summary.unpaidOrderIds.toSet()
    val updatedOrdersToSync = ArrayList<Order>(targetOrderIdSet.size)

    updateDatabase { db ->
      val nextOrders = db.orders.map { o ->
        if (targetOrderIdSet.contains(o.id)) {
          o.copy(payoutStatus = PayoutStatus.PAID).also { updatedOrdersToSync.add(it) }
        } else o
      }
      db.copy(
        orders = nextOrders,
        payoutHistory = (listOf(historyRecord) + db.payoutHistory).distinctBy { it.id }.sortedByDescending { it.paidAt },
      )
    }

    val ops = JSONArray()
    updatedOrdersToSync.forEach { order ->
      ops.put(
        JSONObject().apply {
          put("op", "set")
          put("col", "orders")
          put("id", order.id)
          put("data", StoreJsonCodec.encodeOrder(order))
        }
      )
    }
    val historyJson = StoreJsonCodec.encodePayoutHistory(historyRecord)
    ops.put(
      JSONObject().apply {
        put("op", "set")
        put("col", "payout_history")
        put("id", historyRecord.id)
        put("data", historyJson)
      }
    )
    ops.put(
      JSONObject().apply {
        put("op", "set")
        put("col", "seller_payouts")
        put("id", historyRecord.id)
        put("data", historyJson)
      }
    )

    val (ok, err) = firestoreBridge.batchWriteWithResult(ops, silentOnPermissionDenied = false)
    if (!ok) {
      updateDatabase { previousDb }
      return Result.failure<PayoutHistoryRecord>(IllegalStateException(err)) to
        (err.ifBlank { "Failed to commit payout transaction to Firestore." })
    }

    return Result.success(historyRecord) to
      "Marked ${summary.shopName} PAID (₹${summary.netPayable.toInt()}) • Ref: $cleanTxn"
  }

  fun updateTheme(themeConfig: ThemeConfig) {
    if (!requireAdminOrOwner("change store theme")) return
    val resolved = themeConfig.resolvedAppTheme()
    val stamped =
      ThemeConfig.fromAppTheme(
        theme = resolved,
        updatedAt = nextUpdatedAt(themeConfig.updatedAt),
        updatedBy = authSession.value.uid.orEmpty(),
      )
    pendingLocalThemeConfig = stamped
    updateDatabase { it.copy(themeConfig = stamped) }
    firestoreBridge.setDoc("settings", "app_theme", StoreJsonCodec.encodeThemeConfig(stamped))
  }

  suspend fun saveAppThemeWithConfirmation(appTheme: com.example.ui.theme.AppColorTheme): Pair<Boolean, String> {
    if (!requireAdminOrOwner("change store app theme")) {
      return false to adminDeniedError("change store app theme")
    }
    val previousTheme = _database.value.themeConfig
    val uid = authSession.value.uid.orEmpty()
    val stamped =
      ThemeConfig.fromAppTheme(
        theme = appTheme,
        updatedAt = nextUpdatedAt(previousTheme.updatedAt),
        updatedBy = uid,
      )
    pendingLocalThemeConfig = stamped
    updateDatabase { it.copy(themeConfig = stamped) }

    val (ok, err) =
      firestoreBridge.setDocWithResult(
        collection = "settings",
        docId = "app_theme",
        data = StoreJsonCodec.encodeThemeConfig(stamped),
        silentOnPermissionDenied = false,
      )
    if (!ok) {
      pendingLocalThemeConfig = null
      updateDatabase { it.copy(themeConfig = previousTheme) }
      return false to (err.ifBlank { "Failed to update App Theme in Firestore." })
    }
    return true to "App theme updated to ${appTheme.displayName} for all users"
  }

  fun updateShopConfig(transform: (ShopConfig) -> ShopConfig) {
    if (!requireAdminOrOwner("update store settings")) return
    var nextCfg: ShopConfig? = null
    updateDatabase {
      val transformed = transform(it.shopConfig)
      val cfg = transformed.copy(updatedAt = nextUpdatedAt(transformed.updatedAt.coerceAtLeast(it.shopConfig.updatedAt)))
      nextCfg = cfg
      it.copy(shopConfig = cfg)
    }
    nextCfg?.let { cfg ->
      pendingLocalShopConfig = cfg
      persistPendingProductQueueToDisk()
      SplashPromoCache.save(context, cfg.splashPromo, cfg)
      firestoreBridge.setDoc("store_settings", "shop_config", StoreJsonCodec.encodeShopConfig(cfg))
      firestoreBridge.setDoc("store_settings", "splash_promo", StoreJsonCodec.encodeSplashPromo(cfg.splashPromo))
    }
  }

  fun updateSplashPromo(config: SplashPromoConfig) {
    if (!requireAdminOrOwner("update splash & promo settings")) return
    val stamped = config.copy(updatedAt = nextUpdatedAt(config.updatedAt))
    var nextCfg: ShopConfig? = null
    updateDatabase { db ->
      val cfg = db.shopConfig.copy(
        splashPromo = stamped,
        updatedAt = nextUpdatedAt(db.shopConfig.updatedAt),
      )
      nextCfg = cfg
      db.copy(shopConfig = cfg)
    }
    nextCfg?.let { cfg ->
      pendingLocalShopConfig = cfg
      persistPendingProductQueueToDisk()
      SplashPromoCache.save(context, stamped, cfg)
      firestoreBridge.setDoc("store_settings", "splash_promo", StoreJsonCodec.encodeSplashPromo(stamped))
      firestoreBridge.setDoc("store_settings", "shop_config", StoreJsonCodec.encodeShopConfig(cfg))
    }
  }

  suspend fun saveSeasonalEffectWithConfirmation(effect: SeasonalEffectConfig): Pair<Boolean, String> {
    if (!requireAdminOrOwner("update season & occasion effect")) {
      return false to adminDeniedError("update season & occasion effect")
    }
    val canonicalOccasion = StoreOccasion.fromWireId(effect.occasionId)
    val nowTs = nextUpdatedAt(effect.updatedAt)
    val stampedEffect = effect.copy(
      occasionId = canonicalOccasion.id,
      customMediaUrl = effect.customMediaUrl.trim(),
      overlayOpacity = effect.overlayOpacity.coerceIn(0.10f, 0.75f),
      updatedAt = nowTs,
    )
    val previousCfg = _database.value.shopConfig
    val nextCfg = previousCfg.copy(
      seasonalEffect = stampedEffect,
      updatedAt = nextUpdatedAt(previousCfg.updatedAt),
    )
    pendingLocalShopConfig = nextCfg
    persistPendingProductQueueToDisk()
    updateDatabase { db -> db.copy(shopConfig = nextCfg) }
    SplashPromoCache.save(context, nextCfg.splashPromo, nextCfg)

    val (shopOk, shopErr) = firestoreBridge.setDocWithResult(
      collection = "store_settings",
      docId = "shop_config",
      data = StoreJsonCodec.encodeShopConfig(nextCfg),
      silentOnPermissionDenied = false,
    )
    val (seasonOk, seasonErr) = firestoreBridge.setDocWithResult(
      collection = "store_settings",
      docId = "seasonal_theme",
      data = StoreJsonCodec.encodeSeasonalEffect(stampedEffect),
      silentOnPermissionDenied = false,
    )
    if (!shopOk && !seasonOk) {
      pendingLocalShopConfig = null
      persistPendingProductQueueToDisk()
      updateDatabase { db -> db.copy(shopConfig = previousCfg) }
      SplashPromoCache.save(context, previousCfg.splashPromo, previousCfg)
      return false to (shopErr.ifBlank { seasonErr }.ifBlank { "Failed to sync season effect to Firestore." })
    }
    val statusMsg =
      if (canonicalOccasion == StoreOccasion.NONE) {
        "Seasonal header effect turned OFF & synced live!"
      } else {
        "${canonicalOccasion.displayName} effect saved & synced live!"
      }
    return true to statusMsg
  }

  fun refreshAppUpdateCheck() {
    firestoreBridge.fetchAppUpdateNow()
  }

  fun updateAppUpdateInfo(info: AppUpdateInfo) {
    if (!requireAdminOrOwner("update app version settings")) return
    val stamped = info.copy(updatedAt = System.currentTimeMillis())
    updateDatabase { it.copy(appUpdateInfo = stamped) }
    firestoreBridge.setDoc("store_settings", "app_update", StoreJsonCodec.encodeAppUpdateInfo(stamped))
  }

  // ---------------- ADVERTISEMENT & PROMOTION SYSTEM ----------------

  fun syncAdCampaignLifecycles() {
    flushPendingAdImpressions()
    var changedCampaigns: List<PromotionCampaign> = emptyList()
    updateDatabase { db ->
      val synced = AdPromotionEngine.syncCampaignLifecycles(db)
      changedCampaigns = synced.promotionCampaigns.filter { nextC ->
        db.promotionCampaigns.firstOrNull { it.id == nextC.id } != nextC
      }
      synced
    }
    if (isAdminOrOwnerSignedIn && changedCampaigns.isNotEmpty() && cloudBootstrapped) {
      syncCollectionDocs("promotion_campaigns", changedCampaigns.map { it.id to AdJsonCodec.encodeCampaign(it) }, silentOnPermissionDenied = true)
    }
  }

  fun updateAdvertisementSettings(settings: AdvertisementSettings, adminActor: AdminStaff?) {
    if (!requireAdminOrOwner("update advertisement settings")) return
    if (adminActor == null) return
    updateDatabase { db ->
      val log =
        SecurityAuditLog(
          id = "log_${System.currentTimeMillis()}",
          actor = adminActor.displayName,
          action = "AD_SETTINGS_UPDATED",
          details = "Limits ₹${settings.minTotalBudget.toInt()}-₹${settings.maxTotalBudget.toInt()}, Daily ₹${settings.minDailyBudget.toInt()}-₹${settings.maxDailyBudget.toInt()}",
        )
      db.copy(advertisementSettings = settings, auditLogs = listOf(log) + db.auditLogs)
    }
    firestoreBridge.setDoc("store_settings", "ad_settings", AdJsonCodec.encodeAdSettings(settings))
  }

  fun submitSellerPromotion(
    seller: SellerAccount,
    product: Product,
    budgetType: AdBudgetType,
    enteredAmount: Double,
    durationDays: Int,
    selectedPackage: CustomPromotionPackage?,
    paymentMethod: AdPaymentMethod,
    transactionRef: String,
    preferredStartMs: Long = System.currentTimeMillis(),
  ): Pair<Boolean, String> {
    var resultMsg = ""
    var ok = false
    var newCampaign: PromotionCampaign? = null
    var newPayment: PromotionPayment? = null
    updateDatabase { db ->
      val synced = AdPromotionEngine.syncCampaignLifecycles(db)
      val (nextDb, msg) =
        AdPromotionEngine.submitPromotion(
          db = synced,
          seller = seller,
          product = product,
          budgetType = budgetType,
          enteredAmount = enteredAmount,
          durationDays = durationDays,
          selectedPackage = selectedPackage,
          paymentMethod = paymentMethod,
          transactionRef = transactionRef,
          preferredStartMs = preferredStartMs,
        )
      resultMsg = msg
      if (nextDb != null) {
        ok = true
        newCampaign = nextDb.promotionCampaigns.firstOrNull { nc -> synced.promotionCampaigns.none { it.id == nc.id } }
        newPayment = nextDb.promotionPayments.firstOrNull { np -> synced.promotionPayments.none { it.id == np.id } }
        nextDb
      } else synced
    }
    if (isAdminOrOwnerSignedIn) {
      newCampaign?.let { firestoreBridge.setDoc("promotion_campaigns", it.id, AdJsonCodec.encodeCampaign(it), silentOnPermissionDenied = true) }
      newPayment?.let { firestoreBridge.setDoc("promotion_payments", it.id, AdJsonCodec.encodePayment(it), silentOnPermissionDenied = true) }
    }
    return ok to resultMsg
  }

  fun verifyAndApproveAdCampaign(
    campaignId: String,
    adminActor: AdminStaff,
    startDateMs: Long,
    endDateMs: Long,
    adminNote: String,
  ): Pair<Boolean, String> {
    if (!requireAdminOrOwner("approve promotion campaigns")) {
      return false to "Permission denied: Owner or Admin role required."
    }
    var msg = ""
    var ok = false
    var updatedCamp: PromotionCampaign? = null
    var updatedPay: PromotionPayment? = null
    updateDatabase { db ->
      val (nextDb, resMsg) =
        AdPromotionEngine.verifyPaymentAndApprove(db, campaignId, adminActor, startDateMs, endDateMs, adminNote)
      msg = resMsg
      if (nextDb != null) {
        ok = true
        updatedCamp = nextDb.promotionCampaigns.firstOrNull { it.id == campaignId }
        updatedPay = updatedCamp?.let { camp -> nextDb.promotionPayments.firstOrNull { it.id == camp.paymentId } }
        nextDb
      } else db
    }
    updatedCamp?.let { firestoreBridge.setDoc("promotion_campaigns", it.id, AdJsonCodec.encodeCampaign(it)) }
    updatedPay?.let { firestoreBridge.setDoc("promotion_payments", it.id, AdJsonCodec.encodePayment(it)) }
    return ok to msg
  }

  fun rejectAdCampaign(campaignId: String, adminActor: AdminStaff, reason: String) {
    if (!requireAdminOrOwner("reject promotion campaigns")) return
    var updatedCamp: PromotionCampaign? = null
    var updatedPay: PromotionPayment? = null
    updateDatabase { db ->
      val next = AdPromotionEngine.rejectCampaign(db, campaignId, adminActor, reason)
      updatedCamp = next.promotionCampaigns.firstOrNull { it.id == campaignId }
      updatedPay = updatedCamp?.let { camp -> next.promotionPayments.firstOrNull { it.id == camp.paymentId } }
      next
    }
    updatedCamp?.let { firestoreBridge.setDoc("promotion_campaigns", it.id, AdJsonCodec.encodeCampaign(it)) }
    updatedPay?.let { firestoreBridge.setDoc("promotion_payments", it.id, AdJsonCodec.encodePayment(it)) }
  }

  fun updateCampaignStatusByAdmin(campaignId: String, status: AdCampaignStatus, adminActor: AdminStaff, note: String = "") {
    if (!requireAdminOrOwner("update campaign status")) return
    var updatedCamp: PromotionCampaign? = null
    updateDatabase { db ->
      val camp = db.promotionCampaigns.firstOrNull { it.id == campaignId } ?: return@updateDatabase db
      val pay = db.promotionPayments.firstOrNull { it.id == camp.paymentId }
      if (status == AdCampaignStatus.ACTIVE && pay?.status != AdPaymentStatus.VERIFIED) {
        return@updateDatabase db
      }
      val now = System.currentTimeMillis()
      db.copy(
        promotionCampaigns =
          db.promotionCampaigns.map {
            if (it.id == campaignId) it.copy(status = status, adminNote = note.ifBlank { it.adminNote }, updatedAt = now).also { u -> updatedCamp = u }
            else it
          },
        auditLogs =
          listOf(SecurityAuditLog("log_$now", adminActor.displayName, "PROMO_STATUS_CHANGED", "$campaignId -> ${status.label}")) + db.auditLogs,
      )
    }
    updatedCamp?.let { firestoreBridge.updateDoc("promotion_campaigns", it.id, AdJsonCodec.encodeCampaign(it)) }
  }

  fun updateSellerCampaignStatus(sellerId: String, campaignId: String, nextStatus: AdCampaignStatus): Boolean {
    var updated = false
    var updatedCamp: PromotionCampaign? = null
    updateDatabase { db ->
      val camp = db.promotionCampaigns.firstOrNull { it.id == campaignId && it.sellerId == sellerId } ?: return@updateDatabase db
      val allowed =
        when (nextStatus) {
          AdCampaignStatus.PAUSED -> camp.status == AdCampaignStatus.ACTIVE || camp.status == AdCampaignStatus.SCHEDULED
          AdCampaignStatus.ACTIVE -> camp.status == AdCampaignStatus.PAUSED && camp.remainingBudget > 0.0
          AdCampaignStatus.CANCELLED -> camp.status in setOf(AdCampaignStatus.PENDING_APPROVAL, AdCampaignStatus.SCHEDULED, AdCampaignStatus.ACTIVE, AdCampaignStatus.PAUSED)
          else -> false
        }
      if (!allowed) return@updateDatabase db
      updated = true
      db.copy(
        promotionCampaigns =
          db.promotionCampaigns.map {
            if (it.id == campaignId) it.copy(status = nextStatus, updatedAt = System.currentTimeMillis()).also { u -> updatedCamp = u }
            else it
          }
      )
    }
    if (isAdminOrOwnerSignedIn) {
      updatedCamp?.let { firestoreBridge.updateDoc("promotion_campaigns", it.id, AdJsonCodec.encodeCampaign(it), silentOnPermissionDenied = true) }
    }
    return updated
  }

  fun recordAdImpression(campaignId: String, placement: String) {
    pendingAdImpressions.offer(campaignId to placement)
    impressionFlushJob?.cancel()
    impressionFlushJob = ioScope.launch {
      delay(1800L)
      flushPendingAdImpressions()
    }
  }

  private fun flushPendingAdImpressions() {
    val batch = mutableListOf<Pair<String, String>>()
    while (true) {
      val item = pendingAdImpressions.poll() ?: break
      batch.add(item)
    }
    if (batch.isEmpty()) return

    val updatedCampaignIds = mutableSetOf<String>()
    var latestCampaigns = emptyList<PromotionCampaign>()
    updateDatabase { db ->
      var next = db
      batch.forEach { (campaignId, placement) ->
        val after = AdPromotionEngine.recordEvent(next, campaignId, "IMPRESSION", placement)
        if (after !== next) {
          updatedCampaignIds.add(campaignId)
          next = after
        }
      }
      latestCampaigns = next.promotionCampaigns
      next
    }
    if (isAdminOrOwnerSignedIn && cloudBootstrapped && updatedCampaignIds.isNotEmpty()) {
      latestCampaigns
        .filter { updatedCampaignIds.contains(it.id) }
        .forEach { camp ->
          firestoreBridge.updateDoc("promotion_campaigns", camp.id, AdJsonCodec.encodeCampaign(camp), silentOnPermissionDenied = true)
        }
    }
  }

  fun recordAdClick(campaignId: String, placement: String) {
    var updatedCamp: PromotionCampaign? = null
    updateDatabase { db ->
      val next = AdPromotionEngine.recordEvent(db, campaignId, "CLICK", placement)
      val prev = db.promotionCampaigns.firstOrNull { it.id == campaignId }
      val curr = next.promotionCampaigns.firstOrNull { it.id == campaignId }
      if (curr != null && curr != prev) updatedCamp = curr
      next
    }
    if (isAdminOrOwnerSignedIn && cloudBootstrapped) {
      updatedCamp?.let { firestoreBridge.updateDoc("promotion_campaigns", it.id, AdJsonCodec.encodeCampaign(it), silentOnPermissionDenied = true) }
    }
  }

  fun requestSellerCallback(seller: SellerAccount, issueSummary: String) {
    val now = System.currentTimeMillis()
    val notif =
      StoreNotification(
        id = "notif_$now",
        title = "Seller Follow-Up: ${seller.shopName}",
        message = "${seller.ownerName} (${seller.phone}) requested follow-up • $issueSummary",
        timeLabel = "Just now",
        isRead = false,
        type = "seller_audit",
        audienceType = NotificationAudience.ADMIN_ALERT.name,
        targetId = "owner",
        targetLabel = "Store Owner",
        senderRole = "SELLER",
        senderName = "${seller.shopName} (${seller.ownerName})",
        createdAt = now,
      )
    val log =
      SecurityAuditLog(
        id = "log_$now",
        actor = seller.shopName,
        action = "SELLER_CALLBACK_REQUESTED",
        details = "${seller.phone}: $issueSummary",
      )
    updateDatabase { db ->
      db.copy(
        notifications = listOf(notif) + db.notifications,
        auditLogs = listOf(log) + db.auditLogs,
      )
    }
    firestoreBridge.setDoc("notifications", notif.id, StoreJsonCodec.encodeNotification(notif), silentOnPermissionDenied = !isAdminOrOwnerSignedIn)
  }

  // ---------------- SUPPORT CHAT TRANSCRIPT LOGGING & CLOUD SYNC ----------------

  fun getOrCreateDeviceChatId(): String {
    val existing = _session.value.guestClientId
    if (existing.isNotBlank()) return existing
    val generated = "guest_${UUID.randomUUID().toString().take(8)}"
    updateSession { cur ->
      if (cur.guestClientId.isNotBlank()) cur else cur.copy(guestClientId = generated)
    }
    return _session.value.guestClientId.ifBlank { generated }
  }

  fun recordSupportChatMessage(
    sessionKey: String,
    participantName: String,
    participantPhone: String,
    participantRole: String,
    sellerId: String = "",
    isUserMessage: Boolean,
    isVoiceTurn: Boolean,
    messageText: String,
    languageCode: String,
    imageUri: String = "",
  ) {
    val cleanText = messageText.trim()
    val cleanImage = imageUri.trim()
    if (cleanText.isBlank() && cleanImage.isBlank()) return
    val normalizedPhone = SecurityUtils.normalizeIndianPhone(participantPhone).ifBlank { participantPhone.trim() }
    val entry =
      SupportChatEntry(
        id = "chat_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
        sessionKey = sessionKey.trim().ifBlank { getOrCreateDeviceChatId() },
        participantName = participantName.trim().ifBlank { "Visitor" },
        participantPhone = normalizedPhone,
        participantRole = participantRole,
        sellerId = sellerId,
        isUserMessage = isUserMessage,
        isVoiceTurn = isVoiceTurn,
        messageText = cleanText,
        imageUri = cleanImage,
        languageCode = languageCode,
        createdAt = System.currentTimeMillis(),
      )
    updateDatabase { db ->
      db.copy(supportChats = (db.supportChats + entry).takeLast(1200))
    }
    firestoreBridge.setDoc("support_chats", entry.id, StoreJsonCodec.encodeSupportChat(entry), silentOnPermissionDenied = !isAdminOrOwnerSignedIn)
  }

  fun linkGuestChatsToCustomer(rawPhone: String, customerName: String) {
    val cleanPhone = SecurityUtils.normalizeIndianPhone(rawPhone)
    if (cleanPhone.length != 10) return
    val guestId = _session.value.guestClientId
    if (guestId.isBlank()) return
    val targetKey = "cust_$cleanPhone"
    val cleanName = customerName.trim().ifBlank { "Customer" }
    var updatedEntries: List<SupportChatEntry> = emptyList()
    updateDatabase { db ->
      val next =
        db.supportChats.map { ch ->
          if (ch.sessionKey == guestId) {
            ch.copy(
              sessionKey = targetKey,
              participantName = cleanName,
              participantPhone = cleanPhone,
            ).also { updatedEntries = updatedEntries + it }
          } else ch
        }
      if (updatedEntries.isEmpty()) db else db.copy(supportChats = next)
    }
    if (isAdminOrOwnerSignedIn && updatedEntries.isNotEmpty()) {
      syncCollectionDocs("support_chats", updatedEntries.map { it.id to StoreJsonCodec.encodeSupportChat(it) }, silentOnPermissionDenied = true)
    }
  }

  fun deleteSupportConversation(sessionKey: String) {
    if (!requireAdminOrOwner("delete support conversations")) return
    var deletedIds: List<String> = emptyList()
    updateDatabase { db ->
      deletedIds = db.supportChats.filter { it.sessionKey == sessionKey }.map { it.id }
      db.copy(supportChats = db.supportChats.filterNot { it.sessionKey == sessionKey })
    }
    if (deletedIds.isNotEmpty()) {
      val ops = JSONArray()
      deletedIds.forEach { cid ->
        ops.put(JSONObject().apply { put("op", "delete"); put("col", "support_chats"); put("id", cid) })
      }
      firestoreBridge.batchWrite(ops)
    }
  }
}

data class CartPricing(
  val subtotal: Double,
  val mrpTotal: Double,
  val savings: Double,
  val deliveryFee: Double,
  val total: Double,
  val onlineDiscountAmount: Double = 0.0,
  val onlineTotal: Double = total,
  val onlineDiscountEnabled: Boolean = false,
  val onlineBadgeLabel: String = "",
  val onlinePromoSubtext: String = "",
) {
  fun payableTotalFor(paymentMethod: PaymentMethod): Double =
    if (paymentMethod.isOnlinePrepaidMethod() && onlineDiscountAmount > 0.0) onlineTotal else total

  fun discountFor(paymentMethod: PaymentMethod): Double =
    if (paymentMethod.isOnlinePrepaidMethod()) onlineDiscountAmount else 0.0
}
