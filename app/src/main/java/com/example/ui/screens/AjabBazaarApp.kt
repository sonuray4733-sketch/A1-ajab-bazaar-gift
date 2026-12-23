package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.imageLoader
import com.example.data.ai.AssistantRole
import com.example.data.ai.SellerAuditEngine
import com.example.data.model.AppLanguage
import com.example.data.model.CustomerAccount
import com.example.data.model.FirebaseUserSession
import com.example.data.model.Product
import com.example.data.model.SellerAccount
import com.example.data.model.SessionData
import com.example.data.model.StoreDatabase
import com.example.data.model.StoreNotification
import com.example.data.model.StoreOccasion
import com.example.ui.admin.AdminAuthOrPanelModal
import com.example.ui.admin.FloatingThemeCustomizerModal
import com.example.ui.components.*
import com.example.ui.modals.*
import com.example.ui.theme.AjabBazaarTheme
import com.example.ui.theme.LocalStoreBrandColors
import com.example.viewmodel.ActiveModal
import com.example.viewmodel.StartupPhase
import com.example.viewmodel.StoreViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
private data class ProductGridRow(
  val key: String,
  val items: List<Product>,
)

@Composable
fun AjabBazaarApp(viewModel: StoreViewModel) {
  val db by viewModel.database.collectAsStateWithLifecycle()
  val session by viewModel.session.collectAsStateWithLifecycle()
  val authSession by viewModel.authSession.collectAsStateWithLifecycle()
  val filteredProducts by viewModel.filteredProducts.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val selectedCategoryId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
  val filterTab by viewModel.filterTab.collectAsStateWithLifecycle()
  val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
  val bottomNavTab by viewModel.bottomNavTab.collectAsStateWithLifecycle()
  val startupPhase by viewModel.startupPhase.collectAsStateWithLifecycle()
  val isOffline by viewModel.isOffline.collectAsStateWithLifecycle()
  val isModalOpen by
    remember(viewModel) {
      viewModel.activeModal.map { it != ActiveModal.None }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

  val context = LocalContext.current
  val density = LocalDensity.current
  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val snackbarHostState = remember { SnackbarHostState() }

  // Defer WebView + Home tree mount by 140ms so Frame 1 renders the full-screen splash immediately
  // without stalling behind Chromium initialization or LazyColumn initial layout.
  var warmMainContent by remember { mutableStateOf(startupPhase != StartupPhase.SPLASH) }
  LaunchedEffect(startupPhase) {
    if (startupPhase != StartupPhase.SPLASH) {
      warmMainContent = true
    } else if (!warmMainContent) {
      delay(140L)
      warmMainContent = true
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
      if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.checkForAppUpdate()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val loggedInCustomer = remember(db.customers, session.customerPhone, session.customerGoogleUid, authSession.uid) {
    viewModel.repository.getLoggedInCustomer(db, session)
  }
  val activeSeller = remember(db.sellers, session.activeSellerId) {
    session.activeSellerId?.let { id -> db.sellers.firstOrNull { it.id == id } }
  }
  val wishlistIds = remember(db.customers, session.customerPhone, session.customerGoogleUid, authSession.uid) {
    viewModel.repository.getWishlistIds()
  }
  val listState = rememberLazyListState()
  val customerNotifications = remember(db.notifications, loggedInCustomer?.phone) {
    db.notifications
      .filter { it.isVisibleToCustomer(loggedInCustomer?.phone) }
      .sortedByDescending { it.createdAt }
  }
  val unreadNotifs = remember(customerNotifications) { customerNotifications.count { !it.isRead } }
  val cartCount = remember(session.cartItems) { session.cartItems.sumOf { it.quantity } }
  val selectedCategory = remember(db.categories, selectedCategoryId) {
    db.categories.firstOrNull { it.id == selectedCategoryId }
  }
  val deliverableCampaigns = remember(db.promotionCampaigns, db.products) {
    val liveIds = db.products.filter { it.isLivePublicly() }.map { it.id }.toSet()
    db.promotionCampaigns.filter { it.isDeliverableNow() && liveIds.contains(it.productId) }
  }
  val activeCampaignByProduct = remember(deliverableCampaigns) {
    deliverableCampaigns.associateBy { it.productId }
  }
  val homepageSponsored =
    remember(deliverableCampaigns, db.products, db.advertisementSettings.homepageSponsoredLimit) {
      deliverableCampaigns
        .mapNotNull { camp -> db.products.firstOrNull { it.id == camp.productId && it.isLivePublicly() }?.let { camp to it } }
        .take(db.advertisementSettings.homepageSponsoredLimit.coerceAtLeast(0))
    }

  // Pre-warm initial hero banners, category thumbnails & top products on IO while splash displays
  LaunchedEffect(db.banners, db.categories, db.products) {
    if (db.products.isEmpty() && db.banners.isEmpty()) return@LaunchedEffect
    withContext(Dispatchers.IO) {
      val loader = context.imageLoader
      db.banners.take(3).forEach { b ->
        buildGiftMediaImageRequest(context, density, b.mediaUri, b.imageResName, 420.dp, 210.dp)?.let(loader::enqueue)
      }
      db.categories.filter { it.isEnabled }.take(8).forEach { c ->
        buildGiftMediaImageRequest(context, density, c.imageUri, c.imageResName, 64.dp, 64.dp)?.let(loader::enqueue)
      }
      db.products.filter { it.isLivePublicly() }.take(12).forEach { p ->
        buildGiftMediaImageRequest(
          context,
          density,
          p.imageUris.firstOrNull(),
          p.imageResNames.firstOrNull(),
          190.dp,
          150.dp,
        )?.let(loader::enqueue)
      }
    }
  }

  AjabBazaarTheme(themeConfig = db.themeConfig) {
    val brand = LocalStoreBrandColors.current
    Box(modifier = Modifier.fillMaxSize()) {
      if (warmMainContent) {
        // Invisible headless WebView running Firebase Web JS SDK for real-time Cloud Firestore sync
        AndroidView(
          factory = { ctx -> viewModel.repository.firestoreBridge.getOrCreateWebView(ctx) },
          modifier = Modifier.size(1.dp).alpha(0f),
        )

        ModalNavigationDrawer(
          drawerState = drawerState,
          drawerContent = {
            StoreNavigationDrawerContent(
              shopConfig = db.shopConfig,
              wishlistCount = wishlistIds.size,
              isAdminOrOwner = authSession.isAdminOrOwner,
              appLanguage = session.appLanguage,
              onSelectLanguage = viewModel::setAppLanguage,
              onWhatsAppClick = {
                openWhatsAppMessage(context, db.shopConfig.whatsapp, "Hello ${db.shopConfig.shopName}! I want to order a personalized gift.")
              },
              onCallClick = { dialStorePhone(context, db.shopConfig.phone) },
              onOpenWishlist = { viewModel.openModal(ActiveModal.Wishlist) },
              onOpenTrackOrder = { viewModel.openModal(ActiveModal.TrackOrder) },
              onOpenSellerHub = { viewModel.openModal(ActiveModal.SellerPortal) },
              onOpenAiAssistant = {
                val defaultRole = if (activeSeller != null) AssistantRole.SELLER_SUPPORT else AssistantRole.CUSTOMER_SUPPORT
                viewModel.openModal(ActiveModal.AiAssistant(defaultRole))
              },
              onOpenWebsiteQr = { viewModel.openModal(ActiveModal.WebsiteQr) },
              onOpenAdminPanel = { viewModel.openModal(ActiveModal.AdminAuthOrPanel) },
              onOpenAndroidApp = { viewModel.openModal(ActiveModal.AndroidAppInfo) },
              onOpenThemeCustomizer = { viewModel.openModal(ActiveModal.ThemeCustomizer) },
              onCloseDrawer = { scope.launch { drawerState.close() } },
            )
          },
        ) {
          val isSearchingOrFiltered = searchQuery.isNotBlank() || selectedCategoryId != "all"
          val showSeamlessHomeHero = !isSearchingOrFiltered && db.shopConfig.homepageSections.showHeroBanner
          val showBottomBar = !isModalOpen && searchQuery.isBlank()
          Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.navigationBars,
            snackbarHost = {
              StoreSnackbarHost(
                toastMessageFlow = viewModel.toastMessage,
                snackbarHostState = snackbarHostState,
                onClear = viewModel::clearMessage,
              )
            },
            topBar = {},
            bottomBar = {
              Column {
                PendingUpiFloatingBanner(
                  pendingUpiOrder = session.pendingUpiOrder,
                  shopName = db.shopConfig.shopName,
                  onConfirmNow = { orderId, utr ->
                    val res = viewModel.repository.confirmPendingUpiPayment(orderId, utr)
                    viewModel.showMessage(res.second)
                    res
                  },
                  onCancelUnpaidOrder = { orderId ->
                    viewModel.repository.cancelUnpaidPendingOrder(orderId)
                    viewModel.showMessage("Unpaid order $orderId cancelled.")
                  },
                )
                StoreBottomNav(
                  visible = showBottomBar,
                  selectedTab = bottomNavTab,
                  cartItemCount = cartCount,
                  onSelectTab = viewModel::selectBottomTab,
                )
              }
            },
            floatingActionButton = {
              if (!isModalOpen) {
                FloatingStoreAssistFabs(
                  onOpenAiAssistant = {
                    val defaultRole = if (activeSeller != null) AssistantRole.SELLER_SUPPORT else AssistantRole.CUSTOMER_SUPPORT
                    viewModel.openModal(ActiveModal.AiAssistant(defaultRole))
                  },
                  onOpenWhatsApp = {
                    openWhatsAppMessage(context, db.shopConfig.whatsapp, "Hi ${db.shopConfig.shopName}! I need help choosing a personalized gift.")
                  },
                  extraBottomPadding = 12.dp,
                )
              }
            },
          ) { innerPadding ->
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .padding(bottom = innerPadding.calculateBottomPadding())
                  .background(brand.headerTop)
            ) {
              if (!showSeamlessHomeHero) {
                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .background(brand.headerTop)
                      .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                  OfflineIndicator(isOffline)
                }
                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .background(brand.softHeaderGlowBrush)
                ) {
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
                    onOpenFilter = { viewModel.openModal(ActiveModal.AllCategories) },
                    renderSeasonalOverlay = true,
                    seamlessMode = true,
                  )
                }
              }

              BoxWithConstraints(
                modifier =
                  Modifier.fillMaxWidth()
                    .weight(1f)
                    .background(Color.White)
              ) {
              val columns =
                when {
                  maxWidth >= 900.dp -> 4
                  maxWidth >= 600.dp -> 3
                  else -> 2
                }
              val orderedCatalogProducts =
                remember(filteredProducts, activeCampaignByProduct, isSearchingOrFiltered) {
                  if (isSearchingOrFiltered && activeCampaignByProduct.isNotEmpty()) {
                    filteredProducts.sortedByDescending { activeCampaignByProduct.containsKey(it.id) }
                  } else {
                    filteredProducts
                  }
                }
              val productRows =
                remember(orderedCatalogProducts, columns) {
                  orderedCatalogProducts.chunked(columns).map { chunk ->
                    ProductGridRow(
                      key = chunk.joinToString("_") { it.id },
                      items = chunk,
                    )
                  }
                }

              val headerItemCount =
                remember(
                  db.shopConfig.homepageSections,
                  isSearchingOrFiltered,
                  homepageSponsored.isNotEmpty(),
                ) {
                  var count = 1 // catalog_header
                  if (isSearchingOrFiltered) count++ // search_banner
                  if (db.shopConfig.homepageSections.showCategoriesSection) count++
                  if (!isSearchingOrFiltered) {
                    if (db.shopConfig.homepageSections.showHeroBanner) count++
                    if (db.shopConfig.homepageSections.showTrustBadges) count++
                    if (homepageSponsored.isNotEmpty()) count++
                    if (db.shopConfig.homepageSections.showBestDeals) count++
                    if (db.shopConfig.homepageSections.showDualPromo) count++
                    if (db.shopConfig.homepageSections.showTopCategories) count++
                    if (db.shopConfig.homepageSections.showOwnerBadge) count++
                    if (db.shopConfig.homepageSections.showFeaturedDiscount && db.shopConfig.featuredDiscount.enabled) count++
                  }
                  count
                }

              // Scroll-ahead image prefetcher for upcoming rows so rapid flings never stall
              LaunchedEffect(listState.firstVisibleItemIndex, productRows, headerItemCount) {
                if (productRows.isEmpty()) return@LaunchedEffect
                val rowIdx = (listState.firstVisibleItemIndex - headerItemCount).coerceAtLeast(0)
                val endIdx = (rowIdx + 5).coerceAtMost(productRows.size)
                if (rowIdx >= endIdx) return@LaunchedEffect
                withContext(Dispatchers.IO) {
                  val loader = context.imageLoader
                  for (i in rowIdx until endIdx) {
                    productRows[i].items.forEach { prod ->
                      buildGiftMediaImageRequest(
                        context = context,
                        density = density,
                        imageUri = prod.imageUris.firstOrNull(),
                        imageResName = prod.imageResNames.firstOrNull(),
                        targetWidthDp = 190.dp,
                        targetHeightDp = 150.dp,
                      )?.let(loader::enqueue)
                    }
                  }
                }
              }

              Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                LazyColumn(
                  state = listState,
                  modifier = Modifier.fillMaxSize().clipToBounds(),
                  contentPadding = PaddingValues(bottom = 136.dp),
                ) {
                if (isSearchingOrFiltered) {
                  item(key = "search_banner", contentType = "search_banner") {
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
                }

                if (showSeamlessHomeHero) {
                  item(key = "hero_banner", contentType = "hero_banner") {
                    Box(
                      modifier =
                        Modifier.fillMaxWidth()
                          .background(brand.unifiedHeaderHeroBrush)
                          .clipToBounds()
                    ) {
                      if (db.shopConfig.seasonalEffect.applyToHeader &&
                        db.shopConfig.seasonalEffect.resolvedOccasion() != StoreOccasion.NONE
                      ) {
                        SeasonalHeaderOverlay(
                          effect = db.shopConfig.seasonalEffect,
                          modifier = Modifier.matchParentSize(),
                          isLightSurface = false,
                          allowVideoPlayback = true,
                          blendToWhiteAtBottom = true,
                          edgeFeatherTop = false,
                          edgeFeatherBottom = true,
                        )
                      }
                      Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(
                          modifier =
                            Modifier.fillMaxWidth()
                              .windowInsetsPadding(WindowInsets.statusBars)
                        )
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
                          onOpenFilter = { viewModel.openModal(ActiveModal.AllCategories) },
                          renderSeasonalOverlay = false,
                          seamlessMode = true,
                        )
                        if (db.banners.any { it.isActive }) {
                          HeroBannerCarousel(
                            banners = db.banners,
                            intervalMs = db.shopConfig.homepageSections.heroIntervalMs,
                            pureDesignMode = db.shopConfig.homepageSections.pureDesignBannerMode,
                            showShadow = false,
                            onBannerClick = { banner ->
                              viewModel.handleBannerClick(
                                banner = banner,
                                onOpenUrl = { url -> openExternalUrl(context, url) },
                                onOpenWhatsapp = { msg -> openWhatsAppMessage(context, db.shopConfig.whatsapp, msg) },
                              )
                            },
                          )
                        } else {
                          val fallbackBadge = remember(db.shopConfig.featuredDiscount) {
                            val cfg = db.shopConfig.featuredDiscount
                            if (cfg.enabled && cfg.discountPercent > 0) "UP TO ${cfg.discountPercent}% OFF" else null
                          }
                          MockupHeroBannerSection(
                            onShopNowClick = { viewModel.selectCategory("cat_couple") },
                            showShadow = false,
                            discountBadgeText = fallbackBadge,
                          )
                        }
                      }
                    }
                  }
                }

                if (db.shopConfig.homepageSections.showCategoriesSection) {
                  item(key = "shop_by_category_grid", contentType = "categories_grid") {
                    ShopByCategoryGridSection(
                      categories = db.categories,
                      selectedCategoryId = selectedCategoryId,
                      onSelectCategory = viewModel::selectCategory,
                      onOpenAllCategories = { viewModel.openModal(ActiveModal.AllCategories) },
                      seasonalEffect = db.shopConfig.seasonalEffect,
                    )
                  }
                }

                if (!isSearchingOrFiltered) {
                  if (db.shopConfig.homepageSections.showFeaturedDiscount && db.shopConfig.featuredDiscount.enabled) {
                    item(key = "featured_discount", contentType = "featured_discount") {
                      FeaturedDiscountBanner(
                        config = db.shopConfig.featuredDiscount,
                        onClick = { viewModel.selectCategory(db.shopConfig.featuredDiscount.targetCategoryId) },
                      )
                    }
                  }

                  if (db.shopConfig.homepageSections.showTrustBadges) {
                    item(key = "trust_badges", contentType = "trust_badges") { TrustBadgesStrip(db.shopConfig.freeDeliveryAbove) }
                  }

                  if (homepageSponsored.isNotEmpty()) {
                    item(key = "sponsored_section", contentType = "sponsored_section") {
                      SponsoredProductsSection(
                        sponsoredItems = homepageSponsored,
                        wishlistIds = wishlistIds,
                        onProductClick = { camp, prod ->
                          viewModel.recordAdClick(camp.id, "HOMEPAGE_SPONSORED")
                          viewModel.openModal(ActiveModal.ProductDetail(prod.id))
                        },
                        onToggleWishlist = viewModel::toggleWishlist,
                        onAddToCart = { viewModel.addToCart(it) },
                        onBuyNow = { viewModel.buyNow(it) },
                        onImpression = { camp -> viewModel.recordAdImpression(camp.id, "HOMEPAGE_SPONSORED") },
                      )
                    }
                  }

                  if (db.shopConfig.homepageSections.showBestDeals) {
                    item(key = "best_deals", contentType = "best_deals") {
                      BestDealsSection(
                        products = db.products,
                        activeCampaignsByProduct = activeCampaignByProduct,
                        onProductClick = { viewModel.openModal(ActiveModal.ProductDetail(it.id)) },
                        onAddToCart = { viewModel.addToCart(it) },
                        onSponsoredImpression = { camp, placement -> viewModel.recordAdImpression(camp.id, placement) },
                        onSponsoredClick = { camp, placement -> viewModel.recordAdClick(camp.id, placement) },
                      )
                    }
                  }

                  if (db.shopConfig.homepageSections.showDualPromo) {
                    item(key = "dual_promo", contentType = "dual_promo") { DualPromoBanners(onSelectCategory = viewModel::selectCategory) }
                  }

                  if (db.shopConfig.homepageSections.showTopCategories) {
                    item(key = "top_categories", contentType = "top_categories") {
                      TopCategoriesSection(categories = db.categories, onSelectCategory = viewModel::selectCategory)
                    }
                  }

                  if (db.shopConfig.homepageSections.showOwnerBadge) {
                    item(key = "owner_badge", contentType = "owner_badge") {
                      OwnerBadgeSection(
                        shopConfig = db.shopConfig,
                        onWhatsApp = { openWhatsAppMessage(context, db.shopConfig.whatsapp, "Hello ${db.shopConfig.ownerName}!") },
                        onCall = { dialStorePhone(context, db.shopConfig.phone) },
                      )
                    }
                  }
                }

                item(key = "catalog_header", contentType = "catalog_header") {
                  CatalogSectionHeader(
                    selectedTab = filterTab,
                    sortOption = sortOption,
                    productCount = filteredProducts.size,
                    onSelectTab = viewModel::setFilterTab,
                    onSelectSort = viewModel::setSortOption,
                  )
                }

                if (productRows.isEmpty()) {
                  item(key = "empty_catalog", contentType = "empty_catalog") {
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
                  items(
                    items = productRows,
                    key = { row -> row.key },
                    contentType = { "product_row" },
                  ) { row ->
                    val rowProducts = row.items
                    val gridPlacement =
                      when {
                        searchQuery.isNotBlank() -> "SEARCH"
                        selectedCategoryId != "all" -> "CATEGORY"
                        else -> "CATALOG"
                      }
                    val isFilteredPlacement = searchQuery.isNotBlank() || selectedCategoryId != "all"
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      rowProducts.forEach { prod ->
                        key(prod.id) {
                          val activeCamp = activeCampaignByProduct[prod.id]
                          if (activeCamp != null && isFilteredPlacement) {
                            LaunchedEffect(activeCamp.id, gridPlacement) {
                              viewModel.recordAdImpression(activeCamp.id, gridPlacement)
                            }
                          }
                          val onCardClick = remember(prod.id, activeCamp?.id, gridPlacement) {
                            {
                              if (activeCamp != null) viewModel.recordAdClick(activeCamp.id, gridPlacement)
                              viewModel.openModal(ActiveModal.ProductDetail(prod.id))
                            }
                          }
                          val onToggleFav = remember(prod.id) { { viewModel.toggleWishlist(prod.id) } }
                          val onAddCart = remember(prod) { { viewModel.addToCart(prod) } }
                          val onBuy = remember(prod) { { viewModel.buyNow(prod) } }
                          ProductCard(
                            product = prod,
                            isWishlisted = wishlistIds.contains(prod.id),
                            isSponsored = activeCamp != null,
                            onClick = onCardClick,
                            onToggleWishlist = onToggleFav,
                            onAddToCart = onAddCart,
                            onBuyNow = onBuy,
                            modifier = Modifier.weight(1f),
                          )
                        }
                      }
                      repeat(columns - rowProducts.size) {
                        Spacer(modifier = Modifier.weight(1f))
                      }
                    }
                  }
                }

                if (db.shopConfig.homepageSections.showReviewsSection && db.reviews.isNotEmpty()) {
                  item(key = "reviews_section", contentType = "reviews_section") {
                    HomepageReviewsSection(
                      reviews = db.reviews,
                      products = db.products,
                      onProductClick = { viewModel.openModal(ActiveModal.ProductDetail(it.id)) },
                    )
                  }
                }

                if (db.shopConfig.homepageSections.showWhyLoveUs) {
                  item(key = "why_love_us", contentType = "why_love_us") { WhyLoveUsSection() }
                }

                item(key = "store_footer", contentType = "store_footer") {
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
                val showScrolledStatusScrim by remember(showSeamlessHomeHero) {
                  derivedStateOf {
                    showSeamlessHomeHero &&
                      (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60)
                  }
                }
                if (showScrolledStatusScrim) {
                  Box(
                    modifier =
                      Modifier.align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(brand.headerTop.copy(alpha = 0.96f))
                        .windowInsetsPadding(WindowInsets.statusBars)
                  )
                }
              }
            }
          }
        }
      }

        // Active Modals & Full-Screen Flows (isolated scope so modal/AI/voice state doesn't recompose Home)
        StoreActiveModalHost(
          viewModel = viewModel,
          db = db,
          session = session,
          authSession = authSession,
          selectedCategoryId = selectedCategoryId,
          loggedInCustomer = loggedInCustomer,
          activeSeller = activeSeller,
          wishlistIds = wishlistIds,
          customerNotifications = customerNotifications,
        )
      }

      // Phase 1: Instant Full-Screen Edge-to-Edge Splash Banner (2-4s)
      StartupSplashOverlay(
        visible = startupPhase == StartupPhase.SPLASH,
        config = db.shopConfig.splashPromo,
        shopConfig = db.shopConfig,
        onFinished = viewModel::finishSplashStage,
      )

      // Phase 2: Opening Promo / Ad with "Skip / বাদ দিন"
      StartupOpeningPromoOverlay(
        visible = startupPhase == StartupPhase.OPENING_PROMO,
        config = db.shopConfig.splashPromo,
        shopConfig = db.shopConfig,
        selectedLanguage = session.appLanguage,
        onSelectLanguage = viewModel::setAppLanguage,
        onExplorePromo = { promo ->
          viewModel.handleOpeningPromoClick(
            promo = promo,
            onOpenUrl = { url -> openExternalUrl(context, url) },
            onOpenWhatsapp = { msg -> openWhatsAppMessage(context, db.shopConfig.whatsapp, msg) },
          )
        },
        onSkip = viewModel::dismissOpeningPromo,
      )

      StoreAppUpdateHost(
        viewModel = viewModel,
        appLanguage = session.appLanguage,
      )
    }
  }
}

@Composable
private fun StoreSnackbarHost(
  toastMessageFlow: StateFlow<String?>,
  snackbarHostState: SnackbarHostState,
  onClear: () -> Unit,
) {
  val toastMessage by toastMessageFlow.collectAsStateWithLifecycle()
  LaunchedEffect(toastMessage) {
    val msg = toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      onClear()
    }
  }
  SnackbarHost(snackbarHostState)
}

@Composable
private fun StoreAppUpdateHost(
  viewModel: StoreViewModel,
  appLanguage: AppLanguage,
) {
  val context = LocalContext.current
  val activeAppUpdate by viewModel.activeAppUpdate.collectAsStateWithLifecycle()
  activeAppUpdate?.let { update ->
    AppUpdateModal(
      updateInfo = update,
      currentVersionName = com.example.AppVersionConfig.CURRENT_VERSION_NAME,
      appLanguage = appLanguage,
      onUpdateNow = {
        val rawUrl = update.apkDownloadUrl.trim()
        val normalizedUrl =
          if (rawUrl.startsWith("http://", ignoreCase = true) || rawUrl.startsWith("https://", ignoreCase = true)) {
            rawUrl
          } else {
            "https://$rawUrl"
          }
        openExternalUrl(context, normalizedUrl)
      },
      onDismissLater = {
        viewModel.dismissOptionalAppUpdate(update.latestVersionCode)
      },
    )
  }
}

@Composable
private fun StoreActiveModalHost(
  viewModel: StoreViewModel,
  db: StoreDatabase,
  session: SessionData,
  authSession: FirebaseUserSession,
  selectedCategoryId: String,
  loggedInCustomer: CustomerAccount?,
  activeSeller: SellerAccount?,
  wishlistIds: Set<String>,
  customerNotifications: List<StoreNotification>,
) {
  val context = LocalContext.current
  val activeModal by viewModel.activeModal.collectAsStateWithLifecycle()
  val cartPricing by viewModel.cartPricing.collectAsStateWithLifecycle()
  val aiRole by viewModel.aiRole.collectAsStateWithLifecycle()
  val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
  val aiUiState by viewModel.aiUiState.collectAsStateWithLifecycle()
  val voiceCallState by viewModel.voiceCallState.collectAsStateWithLifecycle()
  val activeAdmin = remember(db.adminStaff, session.activeAdminId) {
    session.activeAdminId?.let { id -> db.adminStaff.firstOrNull { it.id == id } }
  }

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
      val prod = remember(modal.productId, db.products) { db.products.firstOrNull { it.id == modal.productId } }
      if (prod != null) {
        val suggested =
          remember(prod.id, db.products) {
            db.products
              .filter { it.id != prod.id && it.isLivePublicly() }
              .sortedWith(
                compareByDescending<Product> { it.categoryId == prod.categoryId }
                  .thenByDescending { it.isBestSeller || it.isFeatured }
                  .thenByDescending { it.ratingAvg }
              )
              .take(8)
          }
        val productReviews = remember(prod.id, db.reviews) { db.reviews.filter { it.productId == prod.id } }
        ProductDetailModal(
          product = prod,
          suggestedProducts = suggested,
          wishlistIds = wishlistIds,
          shopConfig = db.shopConfig,
          reviews = productReviews,
          isWishlisted = wishlistIds.contains(prod.id),
          loggedInCustomer = loggedInCustomer,
          onPersistMedia = viewModel::persistPickedMediaUri,
          onToggleWishlist = { viewModel.toggleWishlist(prod.id) },
          onToggleWishlistFor = { targetId -> viewModel.toggleWishlist(targetId) },
          onAddToCart = { qty, msg, photos -> viewModel.addToCart(prod, qty, msg, photos) },
          onAddSuggestedToCart = { sug -> viewModel.addToCart(sug) },
          onBuyNow = { msg, photos -> viewModel.buyNow(prod, msg, photos) },
          onBuySuggestedNow = { sug -> viewModel.buyNow(sug) },
          onSelectProduct = { sug -> viewModel.openModal(ActiveModal.ProductDetail(sug.id)) },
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
        existingOrders = db.orders,
        pricing = cartPricing,
        allowedPaymentMethods = allowedMethods,
        shopConfig = db.shopConfig,
        loggedInCustomer = loggedInCustomer,
        appLanguage = session.appLanguage,
        onPersistMedia = viewModel::persistPickedMediaUri,
        onUpdateQuantity = viewModel.repository::updateCartQuantity,
        onRemoveItem = viewModel.repository::removeCartItem,
        onGoogleVerified = { profile -> viewModel.completeGoogleCustomerSignIn(profile) },
        onRequestOtp = viewModel::requestOtp,
        onVerifyOtp = viewModel::verifyOtp,
        onPlaceOrder = { cName, cPhone, altPhone, addr, city, pin, notes, method, utr, markPaid, proofUri ->
          viewModel.placeOrder(cName, cPhone, altPhone, addr, city, pin, notes, method, utr, markPaid, proofUri)
        },
        onOpenTrackOrder = { viewModel.openModal(ActiveModal.TrackOrder) },
        onDismiss = viewModel::closeModal,
      )
    }
    ActiveModal.TrackOrder ->
      TrackOrderModal(
        orders = db.orders,
        products = db.products,
        loggedInCustomerPhone = loggedInCustomer?.phone,
        shopConfig = db.shopConfig,
        appLanguage = session.appLanguage,
        onPersistMedia = viewModel::persistPickedMediaUri,
        onSubmitOrderUtr = { orderId, utr, proofUri ->
          val res = viewModel.repository.confirmPendingUpiPayment(orderId, utr, proofUri)
          viewModel.showMessage(res.second)
          res
        },
        onCancelOrder = { orderId, reason ->
          val ok = viewModel.repository.cancelOrder(orderId, reason)
          if (ok) {
            viewModel.showMessage("Order $orderId cancelled.")
          } else {
            viewModel.showMessage("Order $orderId is confirmed/locked by store owner and cannot be cancelled.")
          }
        },
        onDismiss = viewModel::closeModal,
      )
    ActiveModal.CustomerAuth -> {
      val custOrdersCount = remember(db.orders, loggedInCustomer) {
        val custPhone = loggedInCustomer?.phone.orEmpty()
        if (custPhone.isBlank()) 0 else db.orders.count { it.customerPhone == custPhone }
      }
      CustomerAuthModal(
        loggedInCustomer = loggedInCustomer,
        authSession = authSession,
        ordersCount = custOrdersCount,
        wishlistCount = wishlistIds.size,
        appLanguage = session.appLanguage,
        onSelectLanguage = viewModel::setAppLanguage,
        onFirebaseEmailSignIn = viewModel::signInWithFirebaseEmail,
        onFirebaseCustomerSignUp = viewModel::signUpCustomerWithFirebaseEmail,
        onGoogleSignIn = { profile -> viewModel.completeGoogleCustomerSignIn(profile) },
        onDirectSignIn = { phone, name ->
          val res = viewModel.repository.signInCustomerDirectly(phone, name)
          viewModel.showMessage(res.second)
          res
        },
        onRequestOtp = viewModel::requestOtp,
        onVerifyOtp = viewModel::verifyOtp,
        onUpdateProfile = { name, email, addr, city, pin ->
          viewModel.repository.updateCustomerProfile(name, email, addr, city, pin)
          viewModel.showMessage("Profile updated!")
        },
        onLogout = { viewModel.signOutCustomer(context) },
        onOpenMyOrders = { viewModel.openModal(ActiveModal.TrackOrder) },
        onOpenWishlist = { viewModel.openModal(ActiveModal.Wishlist) },
        onOpenSellerHub = { viewModel.openModal(ActiveModal.SellerPortal) },
        onDismiss = viewModel::closeModal,
      )
    }
    ActiveModal.Notifications ->
      NotificationModal(
        notifications = customerNotifications,
        onMarkAllRead = {
          viewModel.repository.markAllNotificationsRead(customerNotifications.map { it.id }.toSet())
        },
        onDismiss = viewModel::closeModal,
      )
    ActiveModal.Wishlist -> {
      val wishlistProducts = remember(db.products, wishlistIds) { db.products.filter { wishlistIds.contains(it.id) } }
      WishlistModal(
        wishlistProducts = wishlistProducts,
        onProductClick = { viewModel.openModal(ActiveModal.ProductDetail(it.id)) },
        onRemoveWishlist = { viewModel.toggleWishlist(it) },
        onDismiss = viewModel::closeModal,
      )
    }
    ActiveModal.WebsiteQr -> {
      val liveCount = remember(db.products) { db.products.count { it.isLivePublicly() } }
      WebsiteQrModal(
        shopConfig = db.shopConfig,
        productCount = liveCount,
        onOpenSharedLink = { raw -> viewModel.handleIncomingDeepLink(raw) },
        onDismiss = viewModel::closeModal,
      )
    }
    ActiveModal.AndroidAppInfo -> {
      val liveCount = remember(db.products) { db.products.count { it.isLivePublicly() } }
      AndroidAppModal(
        shopConfig = db.shopConfig,
        productCount = liveCount,
        onDismiss = viewModel::closeModal,
      )
    }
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
        adSettings = db.advertisementSettings,
        promotionCampaigns = db.promotionCampaigns,
        promotionPayments = db.promotionPayments,
        settlementCycles = cycles,
        payoutRules = db.payoutRules,
        payoutHistory = db.payoutHistory,
        notifications = db.notifications,
        appLanguage = session.appLanguage,
        onLogin = viewModel.repository::loginSeller,
        onRegister = { user, phone, pin, shop, owner, addr, upi ->
          viewModel.repository.registerSeller(user, phone, pin, shop, owner, addr, upi)
        },
        onLogout = viewModel.repository::logoutSeller,
        onSaveProduct = { prod ->
          val seller = activeSeller
          if (seller == null) {
            false to "Please login as seller."
          } else {
            val res = viewModel.repository.saveSellerProductForReviewConfirmed(prod, seller)
            viewModel.showMessage(res.second)
            res
          }
        },
        onToggleStock = { prod ->
          val seller = activeSeller
          if (seller == null) false to "Please login as seller."
          else viewModel.repository.toggleSellerProductStockConfirmed(prod, seller)
        },
        onDeleteProduct = { prodId ->
          val seller = activeSeller
          if (seller == null) {
            false to "Please login as seller."
          } else {
            val res = viewModel.repository.deleteSellerProductConfirmed(prodId, seller)
            viewModel.showMessage(res.second)
            res
          }
        },
        onUpdateOrderLogistics = { id, st, courier, awb ->
          viewModel.repository.updateSellerOrderLogistics(id, st, courier, awb)
          viewModel.showMessage("Order $id updated!")
        },
        onUpdateProfile = { id, shop, owner, phone, email, addr, holder, bank, ifsc, upi, pan, aadhaar ->
          viewModel.repository.updateSellerProfile(
            sellerId = id,
            shopName = shop,
            pickupAddress = addr,
            bankAccount = bank,
            ifscCode = ifsc,
            upiId = upi,
            pan = pan,
            aadhaarLast4 = aadhaar,
            ownerName = owner,
            phone = phone,
            email = email,
            bankAccountHolder = holder,
          )
          viewModel.showMessage("Seller profile & KYC saved!")
        },
        onSubmitPromotion = { prod, bType, amt, days, pkg, method, ref ->
          val seller = activeSeller
          if (seller == null) false to "Please login as seller."
          else viewModel.repository.submitSellerPromotion(seller, prod, bType, amt, days, pkg, method, ref)
        },
        onUpdateCampaignStatus = { campId, nextStatus ->
          val seller = activeSeller
          if (seller == null) false
          else viewModel.repository.updateSellerCampaignStatus(seller.id, campId, nextStatus)
        },
        onShowMessage = viewModel::showMessage,
        onPersistMedia = viewModel::persistPickedMediaUri,
        onOpenSellerAiHelp = { viewModel.openModal(ActiveModal.AiAssistant(AssistantRole.SELLER_SUPPORT)) },
        onStartAiVoiceCall = {
          viewModel.openModal(ActiveModal.AiAssistant(AssistantRole.SELLER_SUPPORT))
          viewModel.startAiVoiceCall(AssistantRole.SELLER_SUPPORT)
        },
        sellerAudit = activeSeller?.let { SellerAuditEngine.auditSeller(db, it, session.appLanguage) },
        onAskAiAudit = {
          viewModel.openModal(ActiveModal.AiAssistant(AssistantRole.SELLER_SUPPORT))
          val prompt =
            if (session.appLanguage == AppLanguage.BN) {
              "আমি সেলার হিসেবে কেমন কাজ করছি, আমার কী কী ভুল হচ্ছে এবং কীভাবে ঠিক করব?"
            } else {
              "Please audit my seller account performance, point out any mistakes, and tell me how to fix them step by step."
            }
          viewModel.sendAiMessage(prompt)
        },
        onRequestCallback = {
          activeSeller?.let { sel ->
            val audit = SellerAuditEngine.auditSeller(db, sel, session.appLanguage)
            viewModel.repository.requestSellerCallback(sel, audit.statusSummary)
            viewModel.showMessage("Follow-up callback logged for ${sel.shopName} (${audit.statusSummary})!")
          }
        },
        onDismiss = viewModel::closeModal,
      )
    }
    ActiveModal.AdminAuthOrPanel ->
      AdminAuthOrPanelModal(
        database = db,
        activeAdmin = activeAdmin,
        authSession = authSession,
        hasOwnerPin = viewModel.repository.hasOwnerPinSetup(),
        repository = viewModel.repository,
        onFirebaseEmailSignIn = viewModel::signInWithFirebaseEmail,
        onFirebaseGoogleAdminSignIn = viewModel::completeGoogleAdminSignIn,
        onFirebaseSignOut = { viewModel.signOutFirebaseSession(context) },
        onSetupOwnerPin = { shop, owner, phone, username, pin ->
          viewModel.repository.setupOwnerPin(pin, owner, shop, phone, username)
        },
        onLoginAdmin = viewModel.repository::loginAdmin,
        onLogoutAdmin = viewModel.repository::logoutAdmin,
        onPersistMedia = viewModel::persistPickedMediaUri,
        onUploadBannerMedia = viewModel::uploadOrCompactBannerMedia,
        onSendTestSms = viewModel::sendTestSms,
        onDownloadAdReport = { viewModel.exportAndShareCampaignReport(context) },
        onOpenAiRevenueAudit = {
          viewModel.openModal(ActiveModal.AiAssistant(AssistantRole.SELLER_SUPPORT))
          val auditPrompt =
            if (session.appLanguage == AppLanguage.BN) {
              "আমাদের স্টোরে মোট কত টাকা ভেরিফায়েড পেমেন্ট এসেছে, কোন কোন অর্ডারের UTR পেন্ডিং আছে এবং কোন অর্ডারে টাকা আসেনি তা অডিট করে বলো।"
            } else {
              "Audit all store orders and payments right now: show verified money received, orders with pending UTR verification, and flag any unpaid or suspicious orders."
            }
          viewModel.sendAiMessage(auditPrompt)
        },
        onPreviewSplashPromo = viewModel::replayStartupPreview,
        onShowMessage = viewModel::showMessage,
        onDismiss = viewModel::closeModal,
      )
    ActiveModal.ThemeCustomizer ->
      if (authSession.isAdminOrOwner) {
        FloatingThemeCustomizerModal(
          themeConfig = db.themeConfig,
          onSaveAppThemeConfirmed = viewModel.repository::saveAppThemeWithConfirmation,
          onShowMessage = viewModel::showMessage,
          onDismiss = viewModel::closeModal,
        )
      } else {
        LaunchedEffect(Unit) {
          viewModel.showMessage("Owner or Admin Firebase sign-in is required to change App Theme.")
          viewModel.closeModal()
        }
      }
    is ActiveModal.AiAssistant ->
      AiAssistantModal(
        database = db,
        activeSeller = activeSeller,
        selectedRole = aiRole,
        appLanguage = session.appLanguage,
        messages = aiMessages,
        uiState = aiUiState,
        voiceCallState = voiceCallState,
        onSelectLanguage = viewModel::setAppLanguage,
        onSelectRole = viewModel::setAiRole,
        onSendMessage = viewModel::sendAiMessage,
        onPersistMedia = viewModel::persistPickedMediaUri,
        onOpenProduct = { prod -> viewModel.openModal(ActiveModal.ProductDetail(prod.id)) },
        onAddProductToCart = { prod -> viewModel.addToCart(prod) },
        onStartVoiceCall = { viewModel.startAiVoiceCall(aiRole) },
        onEndVoiceCall = viewModel::endAiVoiceCall,
        onToggleMute = viewModel::toggleVoiceCallMute,
        onToggleSpeaker = viewModel::toggleVoiceCallSpeaker,
        onTapMic = viewModel::tapVoiceCallMic,
        onMicPermissionChanged = viewModel::notifyVoiceCallMicPermission,
        onSendVoicePrompt = viewModel::sendVoiceCallPromptText,
        onClearChat = viewModel::clearAiChat,
        onDismissError = viewModel::dismissAiError,
        onShowMessage = viewModel::showMessage,
        onDismiss = viewModel::closeModal,
      )
  }
}
