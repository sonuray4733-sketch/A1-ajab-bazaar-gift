package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.ui.admin.AdminAuthOrPanelModal
import com.example.ui.admin.FloatingThemeCustomizerModal
import com.example.ui.components.*
import com.example.ui.modals.*
import com.example.ui.theme.AjabBazaarTheme
import com.example.viewmodel.ActiveModal
import com.example.viewmodel.StoreViewModel
import kotlinx.coroutines.launch

@Composable
fun AjabBazaarApp(viewModel: StoreViewModel) {
  val db by viewModel.database.collectAsStateWithLifecycle()
  val session by viewModel.session.collectAsStateWithLifecycle()
  val filteredProducts by viewModel.filteredProducts.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val selectedCategoryId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
  val filterTab by viewModel.filterTab.collectAsStateWithLifecycle()
  val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
  val activeModal by viewModel.activeModal.collectAsStateWithLifecycle()
  val bottomNavTab by viewModel.bottomNavTab.collectAsStateWithLifecycle()
  val welcomeDismissed by viewModel.welcomeDismissed.collectAsStateWithLifecycle()
  val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
  val isOffline by viewModel.isOffline.collectAsStateWithLifecycle()
  val cartPricing by viewModel.cartPricing.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(toastMessage) {
    val msg = toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearMessage()
    }
  }

  val loggedInCustomer = remember(db.customers, session.customerPhone) {
    session.customerPhone?.let { p -> db.customers.firstOrNull { it.phone == p } }
  }
  val activeSeller = remember(db.sellers, session.activeSellerId) {
    session.activeSellerId?.let { id -> db.sellers.firstOrNull { it.id == id } }
  }
  val activeAdmin = remember(db.adminStaff, session.activeAdminId) {
    session.activeAdminId?.let { id -> db.adminStaff.firstOrNull { it.id == id } }
  }
  val wishlistIds = remember(db.customers, session.customerPhone) { viewModel.repository.getWishlistIds() }
  val unreadNotifs = remember(db.notifications) { db.notifications.count { !it.isRead } }
  val cartCount = remember(session.cartItems) { session.cartItems.sumOf { it.quantity } }
  val selectedCategory = remember(db.categories, selectedCategoryId) {
    db.categories.firstOrNull { it.id == selectedCategoryId }
  }

  AjabBazaarTheme(themeConfig = db.themeConfig) {
    Box(modifier = Modifier.fillMaxSize()) {
      ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
          StoreNavigationDrawerContent(
            shopConfig = db.shopConfig,
            wishlistCount = wishlistIds.size,
            onWhatsAppClick = {
              openWhatsAppMessage(context, db.shopConfig.whatsapp, "Hello ${db.shopConfig.shopName}! I want to order a personalized gift.")
            },
            onCallClick = { dialStorePhone(context, db.shopConfig.phone) },
            onOpenWishlist = { viewModel.openModal(ActiveModal.Wishlist) },
            onOpenTrackOrder = { viewModel.openModal(ActiveModal.TrackOrder) },
            onOpenSellerHub = { viewModel.openModal(ActiveModal.SellerPortal) },
            onOpenWebsiteQr = { viewModel.openModal(ActiveModal.WebsiteQr) },
            onOpenAdminPanel = { viewModel.openModal(ActiveModal.AdminAuthOrPanel) },
            onOpenAndroidApp = { viewModel.openModal(ActiveModal.AndroidAppInfo) },
            onOpenThemeCustomizer = { viewModel.openModal(ActiveModal.ThemeCustomizer) },
            onCloseDrawer = { scope.launch { drawerState.close() } },
          )
        },
      ) {
        val showBottomBar = activeModal == ActiveModal.None && searchQuery.isBlank()
        Scaffold(
          containerColor = MaterialTheme.colorScheme.background,
          snackbarHost = { SnackbarHost(snackbarHostState) },
          topBar = {
            Column {
              OfflineIndicator(isOffline)
              StoreTopNavbar(
                shopConfig = db.shopConfig,
                searchQuery = searchQuery,
                unreadNotifications = unreadNotifs,
                cartItemCount = cartCount,
                onSearchChange = viewModel::setSearchQuery,
                onClearSearch = { viewModel.setSearchQuery("") },
                onOpenDrawer = { scope.launch { drawerState.open() } },
                onOpenSellerHub = { viewModel.openModal(ActiveModal.SellerPortal) },
                onOpenNotifications = { viewModel.openModal(ActiveModal.Notifications) },
                onOpenCart = { viewModel.openModal(ActiveModal.CartDrawer) },
              )
            }
          },
          bottomBar = {
            Column {
              PendingUpiFloatingBanner(
                pendingUpiOrder = session.pendingUpiOrder,
                onConfirmNow = { orderId, utr ->
                  if (viewModel.repository.confirmPendingUpiPayment(orderId, utr)) {
                    viewModel.showMessage("UTR confirmed for $orderId! Order is now Confirmed.")
                  }
                },
                onDismiss = viewModel.repository::dismissPendingUpiBanner,
              )
              StoreBottomNav(
                visible = showBottomBar,
                selectedTab = bottomNavTab,
                onSelectTab = viewModel::selectBottomTab,
              )
            }
          },
          floatingActionButton = {
            if (activeModal == ActiveModal.None) {
              FloatingWhatsAppFab(
                onClick = {
                  openWhatsAppMessage(context, db.shopConfig.whatsapp, "Hi ${db.shopConfig.shopName}! I need help choosing a personalized gift.")
                }
              )
            }
          },
        ) { innerPadding ->
          BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val columns =
              when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
              }
            val productRows = remember(filteredProducts, columns) { filteredProducts.chunked(columns) }
            val isSearchingOrFiltered = searchQuery.isNotBlank() || selectedCategoryId != "all"

            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(bottom = 24.dp),
            ) {
              item {
                CircularCategoryBar(
                  categories = db.categories,
                  selectedCategoryId = selectedCategoryId,
                  onSelectCategory = viewModel::selectCategory,
                  onOpenAllCategories = { viewModel.openModal(ActiveModal.AllCategories) },
                )
              }

              item {
                CategoryOrSearchBanner(
                  searchQuery = searchQuery,
                  selectedCategory = selectedCategory,
                  categories = db.categories,
                  resultCount = filteredProducts.size,
                  onSelectCategory = viewModel::selectCategory,
                  onClearAll = {
                    viewModel.setSearchQuery("")
                    viewModel.selectCategory("all")
                  },
                )
              }

              if (!isSearchingOrFiltered) {
                item {
                  HeroBannerCarousel(
                    banners = db.banners,
                    intervalMs = db.shopConfig.homepageSections.heroIntervalMs,
                    pureDesignMode = db.shopConfig.homepageSections.pureDesignBannerMode,
                    onBannerClick = { banner ->
                      viewModel.handleBannerClick(
                        banner = banner,
                        onOpenUrl = { url -> openExternalUrl(context, url) },
                        onOpenWhatsapp = { msg -> openWhatsAppMessage(context, db.shopConfig.whatsapp, msg) },
                      )
                    },
                  )
                }

                if (db.shopConfig.homepageSections.showTrustBadges) {
                  item { TrustBadgesStrip(db.shopConfig.freeDeliveryAbove) }
                }

                if (db.shopConfig.homepageSections.showBestDeals) {
                  item {
                    BestDealsSection(
                      products = db.products,
                      onProductClick = { viewModel.openModal(ActiveModal.ProductDetail(it.id)) },
                      onAddToCart = { viewModel.addToCart(it) },
                    )
                  }
                }

                if (db.shopConfig.homepageSections.showDualPromo) {
                  item { DualPromoBanners(onSelectCategory = viewModel::selectCategory) }
                }

                if (db.shopConfig.homepageSections.showTopCategories) {
                  item { TopCategoriesSection(categories = db.categories, onSelectCategory = viewModel::selectCategory) }
                }

                if (db.shopConfig.homepageSections.showOwnerBadge) {
                  item {
                    OwnerBadgeSection(
                      shopConfig = db.shopConfig,
                      onWhatsApp = { openWhatsAppMessage(context, db.shopConfig.whatsapp, "Hello ${db.shopConfig.ownerName}!") },
                      onCall = { dialStorePhone(context, db.shopConfig.phone) },
                    )
                  }
                }

                if (db.shopConfig.homepageSections.showFeaturedDiscount) {
                  item {
                    FeaturedDiscountBanner(
                      config = db.shopConfig.featuredDiscount,
                      onClick = { viewModel.selectCategory(db.shopConfig.featuredDiscount.targetCategoryId) },
                    )
                  }
                }
              }

              item {
                CatalogSectionHeader(
                  selectedTab = filterTab,
                  sortOption = sortOption,
                  productCount = filteredProducts.size,
                  onSelectTab = viewModel::setFilterTab,
                  onSelectSort = viewModel::setSortOption,
                )
              }

              if (productRows.isEmpty()) {
                item {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text("No gifts match your search/filter.", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { viewModel.setSearchQuery(""); viewModel.selectCategory("all") }) {
                      Text("Reset Filters")
                    }
                  }
                }
              } else {
                items(productRows) { rowProducts ->
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    rowProducts.forEach { prod ->
                      ProductCard(
                        product = prod,
                        isWishlisted = wishlistIds.contains(prod.id),
                        onClick = { viewModel.openModal(ActiveModal.ProductDetail(prod.id)) },
                        onToggleWishlist = { viewModel.toggleWishlist(prod.id) },
                        onAddToCart = { viewModel.addToCart(prod) },
                        onBuyNow = { viewModel.buyNow(prod) },
                        modifier = Modifier.weight(1f),
                      )
                    }
                    repeat(columns - rowProducts.size) {
                      Spacer(modifier = Modifier.weight(1f))
                    }
                  }
                }
              }

              if (db.shopConfig.homepageSections.showWhyLoveUs) {
                item { WhyLoveUsSection() }
              }

              item {
                StoreFooter(
                  shopConfig = db.shopConfig,
                  onOpenTrackOrder = { viewModel.openModal(ActiveModal.TrackOrder) },
                  onOpenSellerHub = { viewModel.openModal(ActiveModal.SellerPortal) },
                  onOpenWebsiteQr = { viewModel.openModal(ActiveModal.WebsiteQr) },
                  onOpenAndroidApp = { viewModel.openModal(ActiveModal.AndroidAppInfo) },
                  onOpenAdminPanel = { viewModel.openModal(ActiveModal.AdminAuthOrPanel) },
                  onWhatsApp = { openWhatsAppMessage(context, db.shopConfig.whatsapp, "Hi ${db.shopConfig.shopName}!") },
                )
              }
            }
          }
        }
      }

      // Active Modals & Full-Screen Flows
      when (val modal = activeModal) {
        ActiveModal.None -> Unit
        ActiveModal.AllCategories ->
          AllCategoriesModal(
            categories = db.categories,
            selectedCategoryId = selectedCategoryId,
            onSelectCategory = viewModel::selectCategory,
            onDismiss = viewModel::closeModal,
          )
        is ActiveModal.ProductDetail -> {
          val prod = db.products.firstOrNull { it.id == modal.productId }
          if (prod != null) {
            ProductDetailModal(
              product = prod,
              shopConfig = db.shopConfig,
              reviews = db.reviews.filter { it.productId == prod.id },
              isWishlisted = wishlistIds.contains(prod.id),
              loggedInCustomer = loggedInCustomer,
              onPersistMedia = viewModel::persistPickedMediaUri,
              onToggleWishlist = { viewModel.toggleWishlist(prod.id) },
              onAddToCart = { qty, msg, photos -> viewModel.addToCart(prod, qty, msg, photos) },
              onBuyNow = { msg, photos -> viewModel.buyNow(prod, msg, photos) },
              onSubmitReview = { rName, rPhone, rStars, rComment, rPhotos ->
                viewModel.repository.submitReview(prod.id, rName, rPhone, rStars, rComment, rPhotos)
                viewModel.showMessage("Thank you! Your review has been published.")
              },
              onToggleReviewLike = viewModel.repository::toggleReviewLike,
              onDismiss = viewModel::closeModal,
            )
          }
        }
        ActiveModal.CartDrawer -> {
          val allowedMethods = remember(session.cartItems, db.shopConfig.paymentGateways) {
            viewModel.repository.allowedPaymentMethodsForCart(session.cartItems)
          }
          CartAndCheckoutModal(
            cartItems = session.cartItems,
            products = db.products,
            pricing = cartPricing,
            allowedPaymentMethods = allowedMethods,
            shopConfig = db.shopConfig,
            loggedInCustomer = loggedInCustomer,
            onUpdateQuantity = viewModel.repository::updateCartQuantity,
            onRemoveItem = viewModel.repository::removeCartItem,
            onRequestOtp = viewModel::requestOtp,
            onVerifyOtp = viewModel::verifyOtp,
            onPlaceOrder = { cName, cPhone, altPhone, addr, city, pin, notes, method, utr, markPaid ->
              viewModel.placeOrder(cName, cPhone, altPhone, addr, city, pin, notes, method, utr, markPaid)
            },
            onOpenTrackOrder = { viewModel.openModal(ActiveModal.TrackOrder) },
            onDismiss = viewModel::closeModal,
          )
        }
        ActiveModal.TrackOrder ->
          TrackOrderModal(
            orders = db.orders,
            loggedInCustomerPhone = loggedInCustomer?.phone,
            shopConfig = db.shopConfig,
            onCancelOrder = { orderId, reason ->
              viewModel.repository.cancelOrder(orderId, reason)
              viewModel.showMessage("Order $orderId cancelled.")
            },
            onDismiss = viewModel::closeModal,
          )
        ActiveModal.CustomerAuth -> {
          val custOrdersCount = remember(db.orders, loggedInCustomer) {
            if (loggedInCustomer == null) 0 else db.orders.count { it.customerPhone == loggedInCustomer.phone }
          }
          CustomerAuthModal(
            loggedInCustomer = loggedInCustomer,
            ordersCount = custOrdersCount,
            wishlistCount = wishlistIds.size,
            onRequestOtp = viewModel::requestOtp,
            onVerifyOtp = viewModel::verifyOtp,
            onUpdateProfile = { name, email, addr, city, pin ->
              viewModel.repository.updateCustomerProfile(name, email, addr, city, pin)
              viewModel.showMessage("Profile updated!")
            },
            onLogout = viewModel.repository::logoutCustomer,
            onOpenMyOrders = { viewModel.openModal(ActiveModal.TrackOrder) },
            onOpenWishlist = { viewModel.openModal(ActiveModal.Wishlist) },
            onOpenSellerHub = { viewModel.openModal(ActiveModal.SellerPortal) },
            onDismiss = viewModel::closeModal,
          )
        }
        ActiveModal.Notifications ->
          NotificationModal(
            notifications = db.notifications,
            onMarkAllRead = viewModel.repository::markAllNotificationsRead,
            onDismiss = viewModel::closeModal,
          )
        ActiveModal.Wishlist ->
          WishlistModal(
            wishlistProducts = db.products.filter { wishlistIds.contains(it.id) },
            onProductClick = { viewModel.openModal(ActiveModal.ProductDetail(it.id)) },
            onRemoveWishlist = { viewModel.toggleWishlist(it) },
            onDismiss = viewModel::closeModal,
          )
        ActiveModal.WebsiteQr -> WebsiteQrModal(db.shopConfig, onDismiss = viewModel::closeModal)
        ActiveModal.AndroidAppInfo -> AndroidAppModal(db.shopConfig, onDismiss = viewModel::closeModal)
        ActiveModal.SellerPortal -> {
          val cycles = remember(activeSeller, db.orders) {
            activeSeller?.let { viewModel.repository.computeSellerSettlementCycles(it) }
          }
          SellerPortalModal(
            activeSeller = activeSeller,
            shopConfig = db.shopConfig,
            categories = db.categories,
            allProducts = db.products,
            allOrders = db.orders,
            settlementCycles = cycles,
            onLogin = viewModel.repository::loginSeller,
            onRegister = viewModel.repository::registerSeller,
            onLogout = viewModel.repository::logoutSeller,
            onSaveProduct = { prod ->
              viewModel.repository.saveProduct(prod)
              viewModel.showMessage("Seller product saved!")
            },
            onDeleteProduct = viewModel.repository::deleteProduct,
            onUpdateOrderStatus = { id, st -> viewModel.repository.updateOrderStatus(id, st, null) },
            onUpdateProfile = { id, shop, addr, bank, ifsc, upi, pan, aadhaar ->
              viewModel.repository.updateSellerProfile(id, shop, addr, bank, ifsc, upi, pan, aadhaar)
              viewModel.showMessage("Seller profile saved!")
            },
            onPersistMedia = viewModel::persistPickedMediaUri,
            onDismiss = viewModel::closeModal,
          )
        }
        ActiveModal.AdminAuthOrPanel ->
          AdminAuthOrPanelModal(
            database = db,
            activeAdmin = activeAdmin,
            hasOwnerPin = viewModel.repository.hasOwnerPinSetup(),
            repository = viewModel.repository,
            onSetupOwnerPin = { pin -> viewModel.repository.setupOwnerPin(pin, db.shopConfig.ownerName) },
            onLoginAdmin = viewModel.repository::loginAdmin,
            onLogoutAdmin = viewModel.repository::logoutAdmin,
            onPersistMedia = viewModel::persistPickedMediaUri,
            onSendTestSms = viewModel::sendTestSms,
            onShowMessage = viewModel::showMessage,
            onDismiss = viewModel::closeModal,
          )
        ActiveModal.ThemeCustomizer ->
          FloatingThemeCustomizerModal(
            themeConfig = db.themeConfig,
            onUpdateTheme = viewModel.repository::updateTheme,
            onDismiss = viewModel::closeModal,
          )
      }

      // Full-Screen Welcome Intro Overlay on Launch
      WelcomeFullScreenIntro(
        visible = db.shopConfig.homepageSections.showWelcomeIntro && !welcomeDismissed,
        slides = db.welcomeSlides,
        slideDurationMs = db.shopConfig.homepageSections.welcomeSlideDurationMs,
        shopConfig = db.shopConfig,
        onDismiss = viewModel::dismissWelcomeIntro,
      )
    }
  }
}
