package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.CartPricing
import com.example.data.repository.StoreRepository
import com.example.data.security.OtpChallengeResult
import com.example.data.security.SecurityUtils
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class CatalogFilterTab(val label: String) {
  ALL("All Items"),
  CUSTOM("Customized Gifts"),
  BEST_SELLERS("Best Sellers"),
  MEGA_DEALS("Mega Deals"),
}

enum class CatalogSortOption(val label: String) {
  FEATURED("Featured / Popular"),
  PRICE_LOW_HIGH("Price: Low to High"),
  PRICE_HIGH_LOW("Price: High to Low"),
  HIGHEST_DISCOUNT("Highest Discount"),
}

enum class BottomNavTab { HOME, CATEGORIES, ORDERS, ACCOUNT }

sealed interface ActiveModal {
  data object None : ActiveModal
  data object AllCategories : ActiveModal
  data class ProductDetail(val productId: String, val initialBuyNow: Boolean = false) : ActiveModal
  data object CartDrawer : ActiveModal
  data object TrackOrder : ActiveModal
  data object CustomerAuth : ActiveModal
  data object Notifications : ActiveModal
  data object Wishlist : ActiveModal
  data object WebsiteQr : ActiveModal
  data object AndroidAppInfo : ActiveModal
  data object SellerPortal : ActiveModal
  data object AdminAuthOrPanel : ActiveModal
  data object ThemeCustomizer : ActiveModal
}

class StoreViewModel(application: Application) : AndroidViewModel(application) {
  val repository = StoreRepository(application.applicationContext)

  val database: StateFlow<StoreDatabase> = repository.database
  val session: StateFlow<SessionData> = repository.session

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedCategoryId = MutableStateFlow("all")
  val selectedCategoryId: StateFlow<String> = _selectedCategoryId.asStateFlow()

  private val _filterTab = MutableStateFlow(CatalogFilterTab.ALL)
  val filterTab: StateFlow<CatalogFilterTab> = _filterTab.asStateFlow()

  private val _sortOption = MutableStateFlow(CatalogSortOption.FEATURED)
  val sortOption: StateFlow<CatalogSortOption> = _sortOption.asStateFlow()

  private val _activeModal = MutableStateFlow<ActiveModal>(ActiveModal.None)
  val activeModal: StateFlow<ActiveModal> = _activeModal.asStateFlow()

  private val _bottomNavTab = MutableStateFlow(BottomNavTab.HOME)
  val bottomNavTab: StateFlow<BottomNavTab> = _bottomNavTab.asStateFlow()

  private val _welcomeDismissed = MutableStateFlow(false)
  val welcomeDismissed: StateFlow<Boolean> = _welcomeDismissed.asStateFlow()

  private val _toastMessage = MutableStateFlow<String?>(null)
  val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

  private val _isOffline = MutableStateFlow(false)
  val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

  private val _lastPlacedOrder = MutableStateFlow<Order?>(null)
  val lastPlacedOrder: StateFlow<Order?> = _lastPlacedOrder.asStateFlow()

  val filteredProducts: StateFlow<List<Product>> =
    combine(database, searchQuery, selectedCategoryId, filterTab, sortOption) { db, query, catId, tab, sort ->
      val q = query.trim().lowercase()
      val base =
        db.products.filter { p ->
          val matchesCat = catId == "all" || p.categoryId == catId
          val matchesQuery =
            q.isBlank() ||
              p.name.lowercase().contains(q) ||
              p.description.lowercase().contains(q) ||
              p.sellerName.lowercase().contains(q)
          val matchesTab =
            when (tab) {
              CatalogFilterTab.ALL -> true
              CatalogFilterTab.CUSTOM -> p.isCustomizable
              CatalogFilterTab.BEST_SELLERS -> p.isBestSeller
              CatalogFilterTab.MEGA_DEALS -> p.isMegaDeal || p.discountPercent >= 35
            }
          matchesCat && matchesQuery && matchesTab
        }
      when (sort) {
        CatalogSortOption.FEATURED ->
          base.sortedWith(compareByDescending<Product> { it.isBestSeller }.thenByDescending { it.ratingCount })
        CatalogSortOption.PRICE_LOW_HIGH -> base.sortedBy { it.price }
        CatalogSortOption.PRICE_HIGH_LOW -> base.sortedByDescending { it.price }
        CatalogSortOption.HIGHEST_DISCOUNT -> base.sortedByDescending { it.discountPercent }
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val cartPricing: StateFlow<CartPricing> =
    combine(database, session) { _, s ->
      repository.calculateCartPricing(s.cartItems)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CartPricing(0.0, 0.0, 0.0, 0.0, 0.0))

  init {
    observeConnectivity()
  }

  private fun observeConnectivity() {
    val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      ?: return
    fun checkNow(): Boolean {
      val network = cm.activeNetwork ?: return true
      val caps = cm.getNetworkCapabilities(network) ?: return true
      return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
    _isOffline.value = checkNow()
    runCatching {
      cm.registerDefaultNetworkCallback(
        object : ConnectivityManager.NetworkCallback() {
          override fun onAvailable(network: Network) {
            _isOffline.value = false
          }

          override fun onLost(network: Network) {
            _isOffline.value = true
          }
        }
      )
    }
  }

  fun showMessage(msg: String) {
    _toastMessage.value = msg
  }

  fun clearMessage() {
    _toastMessage.value = null
  }

  fun dismissWelcomeIntro() {
    _welcomeDismissed.value = true
  }

  fun setSearchQuery(q: String) {
    _searchQuery.value = q
  }

  fun selectCategory(catId: String) {
    _selectedCategoryId.value = catId
  }

  fun setFilterTab(tab: CatalogFilterTab) {
    _filterTab.value = tab
  }

  fun setSortOption(sort: CatalogSortOption) {
    _sortOption.value = sort
  }

  fun openModal(modal: ActiveModal) {
    _activeModal.value = modal
  }

  fun closeModal() {
    _activeModal.value = ActiveModal.None
  }

  fun selectBottomTab(tab: BottomNavTab) {
    _bottomNavTab.value = tab
    when (tab) {
      BottomNavTab.HOME -> closeModal()
      BottomNavTab.CATEGORIES -> openModal(ActiveModal.AllCategories)
      BottomNavTab.ORDERS -> openModal(ActiveModal.TrackOrder)
      BottomNavTab.ACCOUNT -> openModal(ActiveModal.CustomerAuth)
    }
  }

  fun handleBannerClick(banner: HeroBanner, onOpenUrl: (String) -> Unit, onOpenWhatsapp: (String) -> Unit) {
    when (banner.linkType) {
      BannerLinkType.CATEGORY -> {
        selectCategory(banner.linkTarget.ifBlank { "all" })
        showMessage("Showing ${banner.title}")
      }
      BannerLinkType.PRODUCT -> {
        if (database.value.products.any { it.id == banner.linkTarget }) {
          openModal(ActiveModal.ProductDetail(banner.linkTarget))
        }
      }
      BannerLinkType.WHATSAPP -> onOpenWhatsapp("Hi ${database.value.shopConfig.shopName}, I want to know more about ${banner.title}!")
      BannerLinkType.URL -> if (banner.linkTarget.startsWith("http")) onOpenUrl(banner.linkTarget)
    }
  }

  fun addToCart(product: Product, qty: Int = 1, customMessage: String = "", customPhotos: List<String> = emptyList()) {
    if (product.stock <= 0) {
      showMessage("Sorry, ${product.name} is currently out of stock.")
      return
    }
    repository.addToCart(product, qty, customMessage, customPhotos)
    showMessage("${product.name} added to cart!")
  }

  fun buyNow(product: Product, customMessage: String = "", customPhotos: List<String> = emptyList()) {
    if (product.stock <= 0) {
      showMessage("Sorry, ${product.name} is currently out of stock.")
      return
    }
    repository.addToCart(product, 1, customMessage, customPhotos)
    openModal(ActiveModal.CartDrawer)
  }

  fun toggleWishlist(productId: String) {
    val added = repository.toggleWishlist(productId)
    showMessage(if (added) "Saved to Wishlist!" else "Removed from Wishlist.")
  }

  fun persistPickedMediaUri(uri: Uri): String {
    return runCatching {
      val ctx = getApplication<Application>().applicationContext
      val uploadsDir = File(ctx.filesDir, "uploads").apply { mkdirs() }
      val dest = File(uploadsDir, "media_${UUID.randomUUID().toString().take(8)}.jpg")
      ctx.contentResolver.openInputStream(uri)?.use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
      }
      Uri.fromFile(dest).toString()
    }.getOrElse { uri.toString() }
  }

  suspend fun requestOtp(phone: String): OtpChallengeResult = repository.sendCustomerOtp(phone)

  fun verifyOtp(phone: String, code: String, name: String): Pair<Boolean, String> {
    val res = repository.verifyCustomerOtp(phone, code, name)
    showMessage(res.second)
    return res
  }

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
    val order =
      repository.placeOrder(
        customerName,
        customerPhone,
        altPhone,
        address,
        city,
        pincode,
        notes,
        paymentMethod,
        utrNumber,
        markPaidImmediately,
      )
    if (order != null) {
      _lastPlacedOrder.value = order
      showMessage("Order ${order.id} confirmed! Thank you for shopping with A1 AJAB BAZAAR GIFT.")
    }
    return order
  }

  fun sendTestSms(apiKey: String, testPhone: String, onResult: (Boolean, String) -> Unit) {
    viewModelScope.launch {
      val res = SecurityUtils.sendFast2SmsTest(apiKey, testPhone, database.value.shopConfig.shopName)
      onResult(res.first, res.second)
    }
  }
}
