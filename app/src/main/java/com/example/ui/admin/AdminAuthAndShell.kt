package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.AuthActionOutcome
import com.example.data.repository.StoreRepository
import com.example.data.security.GoogleAuthHelper
import com.example.data.security.VerifiedGoogleProfile
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.AppColorTheme
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.launch

enum class AdminPanelTab(val label: String, val icon: ImageVector) {
  DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
  REVIEW_LIVE("Review & Live", Icons.Rounded.FactCheck),
  PRODUCTS("Products", Icons.Rounded.Inventory2),
  ORDERS("Orders", Icons.Rounded.LocalShipping),
  CUSTOMERS("Customers", Icons.Rounded.People),
  CHATS("Chats", Icons.Rounded.Forum),
  NOTIFICATIONS("Alerts", Icons.Rounded.Notifications),
  REVIEWS("Reviews", Icons.Rounded.Reviews),
  CATEGORIES("Categories", Icons.Rounded.Category),
  OFFERS("Offers", Icons.Rounded.LocalOffer),
  SELLERS("Sellers", Icons.Rounded.Storefront),
  WEEKLY_PAYOUTS("Weekly Payouts", Icons.Rounded.AccountBalanceWallet),
  ADS("Ads", Icons.Rounded.Campaign),
  THEMES("App Theme", Icons.Rounded.Palette),
  BRANDING("Branding", Icons.Rounded.Brush),
  SPLASH_PROMO("Splash & Ad", Icons.Rounded.AutoAwesome),
  HOMEPAGE("Homepage", Icons.Rounded.ViewCarousel),
  SETTINGS("Settings", Icons.Rounded.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAuthOrPanelModal(
  database: StoreDatabase,
  activeAdmin: AdminStaff?,
  authSession: FirebaseUserSession,
  hasOwnerPin: Boolean,
  repository: StoreRepository,
  onFirebaseEmailSignIn: suspend (String, String) -> AuthActionOutcome,
  onFirebaseGoogleAdminSignIn: suspend (VerifiedGoogleProfile) -> AuthActionOutcome,
  onFirebaseSignOut: () -> Unit,
  onSetupOwnerPin: (String, String, String, String, String) -> Boolean,
  onLoginAdmin: (String, String) -> Pair<AdminStaff?, String>,
  onLogoutAdmin: () -> Unit,
  onPersistMedia: (Uri) -> String,
  onUploadBannerMedia: suspend (Uri) -> Pair<String, String> = { uri -> onPersistMedia(uri) to "Media Ready ✓" },
  onSendTestSms: (String, String, (Boolean, String) -> Unit) -> Unit,
  onDownloadAdReport: () -> Unit,
  onOpenAiRevenueAudit: () -> Unit = {},
  onPreviewSplashPromo: () -> Unit = {},
  onShowMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)

  // Strict RBAC gate against Firebase Auth + Firestore users/{uid} role
  if (!authSession.isSignedIn) {
    AdminFirebaseSignInView(
      shopName = database.shopConfig.shopName,
      hasOwnerPin = hasOwnerPin,
      onEmailSignIn = onFirebaseEmailSignIn,
      onGoogleSignIn = onFirebaseGoogleAdminSignIn,
      onVerifyStaffPin = onLoginAdmin,
      onShowMessage = onShowMessage,
      onDismiss = onDismiss,
    )
    return
  }

  if (!authSession.isRoleResolved) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("Verifying Admin Access") },
          navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
        )
      },
    ) { padding ->
      Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator()
          Text("Verifying Owner / Admin access...", style = MaterialTheme.typography.bodyMedium)
          OutlinedButton(
            onClick = {
              onLogoutAdmin()
              onFirebaseSignOut()
            },
          ) {
            Text("Switch Email / Cancel")
          }
        }
      }
    }
    return
  }

  if (!authSession.isAdminOrOwner) {
    AdminAccessDeniedView(
      shopName = database.shopConfig.shopName,
      authSession = authSession,
      onEmailSignIn = onFirebaseEmailSignIn,
      onGoogleSignIn = onFirebaseGoogleAdminSignIn,
      onRefreshRole = {
        repository.refreshAuthTokenAndRoleAsync()
      },
      onShowMessage = onShowMessage,
      onSignOutAndSwitch = {
        onLogoutAdmin()
        onFirebaseSignOut()
      },
      onDismiss = onDismiss,
    )
    return
  }

  val effectiveAdmin = remember(activeAdmin, authSession) {
    activeAdmin ?: AdminStaff(
      id = authSession.uid ?: "firebase_admin",
      username = authSession.email.substringBefore('@').ifBlank { authSession.role.name.lowercase() },
      displayName = authSession.displayName.ifBlank {
        if (authSession.role == FirebaseAuthRole.OWNER) "Store Owner" else "Store Admin"
      },
      role = if (authSession.role == FirebaseAuthRole.OWNER) AdminRole.OWNER else AdminRole.STAFF,
      pinHash = "",
      pinSalt = "",
      permissions = AdminPermissions.ALL.map { it.first }.toSet(),
    )
  }

  var selectedTab by remember { mutableStateOf(AdminPanelTab.DASHBOARD) }
  var chatSearchQuery by remember { mutableStateOf("") }
  val isOwner = effectiveAdmin.role == AdminRole.OWNER

  val visibleTabs = remember(isOwner, authSession.isAdminOrOwner) {
    AdminPanelTab.entries.filter { tab -> tab != AdminPanelTab.THEMES || isOwner || authSession.isAdminOrOwner }
  }
  val pendingProdReviews = remember(database.products) {
    database.products.count { it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW }
  }
  val unreadAlertsCount = remember(database.notifications) {
    database.notifications.count { !it.isRead }
  }
  val tabBadge: (AdminPanelTab) -> Int = { tab ->
    when (tab) {
      AdminPanelTab.REVIEW_LIVE -> pendingProdReviews
      AdminPanelTab.PRODUCTS -> pendingProdReviews
      AdminPanelTab.NOTIFICATIONS -> unreadAlertsCount
      else -> 0
    }
  }

  val adminTabContent: @Composable () -> Unit = {
    when (selectedTab) {
      AdminPanelTab.DASHBOARD ->
        AdminDashboardTab(
          database = database,
          canManageAppTheme = isOwner || authSession.isAdminOrOwner,
          onNavigate = { selectedTab = it },
          onAskAiRevenueAudit = onOpenAiRevenueAudit,
        )
      AdminPanelTab.REVIEW_LIVE ->
        AdminReviewLivePreviewTab(
          database = database,
          activeAdmin = effectiveAdmin,
          onSaveProduct = repository::saveProduct,
          onSaveProductConfirmed = repository::saveProductWithConfirmation,
          onModerateProduct = { prodId, approve, reason ->
            repository.moderateSellerProduct(prodId, approve, effectiveAdmin, reason)
          },
          onModerateProductConfirmed = { prodId, approve, reason ->
            repository.moderateSellerProductWithConfirmation(prodId, approve, effectiveAdmin, reason)
          },
          onDeleteProduct = repository::deleteProduct,
          onDeleteProductConfirmed = repository::deleteProductWithConfirmation,
          onPersistMedia = onPersistMedia,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.PRODUCTS ->
        AdminProductsTab(
          database = database,
          activeAdmin = effectiveAdmin,
          onSaveProduct = repository::saveProduct,
          onSaveProductConfirmed = repository::saveProductWithConfirmation,
          onModerateProduct = { prodId, approve, reason ->
            repository.moderateSellerProduct(prodId, approve, effectiveAdmin, reason)
          },
          onModerateProductConfirmed = { prodId, approve, reason ->
            repository.moderateSellerProductWithConfirmation(prodId, approve, effectiveAdmin, reason)
          },
          onDeleteProduct = repository::deleteProduct,
          onDeleteProductConfirmed = repository::deleteProductWithConfirmation,
          onPersistMedia = onPersistMedia,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.ORDERS ->
        AdminOrdersTab(
          database = database,
          activeAdmin = effectiveAdmin,
          customerCancelPolicy = database.shopConfig.customerCancelPolicy,
          onUpdateCancelPolicy = { policy ->
            repository.updateShopConfig { it.copy(customerCancelPolicy = policy) }
          },
          onToggleCancelLock = repository::toggleOrderCancelLock,
          onVerifyPayment = repository::verifyOrderPayment,
          onUpdateStatus = repository::updateOrderStatus,
          onBookCourier = repository::bookCourier,
          onAddCustomCourier = { name, tpl, _, _, _, _ -> repository.addCustomCourierCompany(name, tpl) },
          onDeleteOrder = repository::deleteOrder,
          onClearAllOrders = repository::clearAllOrders,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.CUSTOMERS ->
        AdminCustomersTab(
          database = database,
          onOpenCustomerChat = { phone ->
            chatSearchQuery = phone
            selectedTab = AdminPanelTab.CHATS
          },
        )
      AdminPanelTab.CHATS ->
        AdminChatsTab(
          database = database,
          initialQuery = chatSearchQuery,
          onSaveQuickPrompts = { prompts, hasCustom ->
            repository.updateShopConfig { it.copy(hasCustomQuickPrompts = hasCustom, customQuickPrompts = prompts) }
          },
          onDeleteConversation = repository::deleteSupportConversation,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.NOTIFICATIONS ->
        AdminNotificationsTab(
          database = database,
          activeAdmin = effectiveAdmin,
          onSendNotification = { audience, targetId, targetLabel, title, message, type ->
            repository.sendCustomNotification(audience, targetId, targetLabel, title, message, type, effectiveAdmin)
          },
          onMarkNotificationRead = { nid -> repository.markAllNotificationsRead(setOf(nid)) },
          onMarkAllRead = { repository.markAllNotificationsRead(null) },
          onDeleteNotification = repository::deleteNotification,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.REVIEWS -> AdminReviewsTab(database, onDeleteReview = repository::deleteReview)
      AdminPanelTab.CATEGORIES ->
        AdminCategoriesTab(
          database = database,
          activeAdmin = effectiveAdmin,
          onSaveCategory = repository::saveCategory,
          onDeleteCategory = repository::deleteCategory,
          onMoveCategory = repository::moveCategoryOrder,
          onPersistMedia = onPersistMedia,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.OFFERS ->
        AdminOffersTab(
          database = database,
          activeAdmin = effectiveAdmin,
          onUpdateFeaturedDiscount = { fd -> repository.updateShopConfig { it.copy(featuredDiscount = fd) } },
          onPersistMedia = onPersistMedia,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.SELLERS ->
        AdminSellersTab(
          database = database,
          repository = repository,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.WEEKLY_PAYOUTS ->
        AdminWeeklyPayoutsTab(
          database = database,
          activeAdmin = effectiveAdmin,
          repository = repository,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.ADS ->
        AdminAdsTab(
          database = database,
          activeAdmin = effectiveAdmin,
          repository = repository,
          onDownloadCsvReport = onDownloadAdReport,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.THEMES ->
        AdminThemesTab(
          themeConfig = database.themeConfig,
          onSaveAppThemeConfirmed = repository::saveAppThemeWithConfirmation,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.BRANDING ->
        AdminBrandingTab(
          shopConfig = database.shopConfig,
          onSaveConfig = { updated -> repository.updateShopConfig { updated } },
          onPersistMedia = onPersistMedia,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.SPLASH_PROMO ->
        AdminSplashPromoTab(
          database = database,
          activeAdmin = effectiveAdmin,
          onSaveSplashPromo = repository::updateSplashPromo,
          onPreviewStartupFlow = onPreviewSplashPromo,
          onPersistMedia = onPersistMedia,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.HOMEPAGE ->
        AdminHomepageTab(
          database = database,
          activeAdmin = effectiveAdmin,
          onSaveSections = { hs -> repository.updateShopConfig { it.copy(homepageSections = hs) } },
          onSaveSeasonalEffectConfirmed = repository::saveSeasonalEffectWithConfirmation,
          onSaveBanner = repository::saveBanner,
          onSaveBannerConfirmed = repository::saveBannerWithConfirmation,
          onDeleteBanner = repository::deleteBanner,
          onDeleteBannerConfirmed = repository::deleteBannerWithConfirmation,
          onMoveBanner = repository::moveBannerOrder,
          onSaveWelcomeSlide = repository::saveWelcomeSlide,
          onDeleteWelcomeSlide = repository::deleteWelcomeSlide,
          onMoveWelcomeSlide = repository::moveWelcomeSlideOrder,
          onOpenSplashPromoSettings = { selectedTab = AdminPanelTab.SPLASH_PROMO },
          onPersistMedia = onPersistMedia,
          onUploadBannerMedia = onUploadBannerMedia,
          onShowMessage = onShowMessage,
        )
      AdminPanelTab.SETTINGS ->
        AdminSettingsTab(
          database = database,
          activeAdmin = effectiveAdmin,
          repository = repository,
          onSendTestSms = onSendTestSms,
          onShowMessage = onShowMessage,
        )
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isDesktopLayout = maxWidth >= 840.dp

    if (isDesktopLayout) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFFF1F5F9)),
      ) {
        // Persistent Desktop / Tablet Sidebar Navigation
        Surface(
          color = Color(0xFF0F172A),
          contentColor = Color.White,
          shadowElevation = 8.dp,
          modifier = Modifier.width(236.dp).fillMaxHeight(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .windowInsetsPadding(WindowInsets.statusBars)
              .windowInsetsPadding(WindowInsets.navigationBars)
              .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
              Surface(
                color = if (isOwner) Color(0xFF78350F) else Color(0xFF312E81),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isOwner) VerifiedGold else Color(0xFF818CF8)),
              ) {
                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                  Text(if (isOwner) "👑" else "🛡️", fontSize = 15.sp)
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  database.shopConfig.shopName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.ExtraBold,
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  if (isOwner) "Owner Desktop Console" else "Admin Desktop Console",
                  style = MaterialTheme.typography.labelSmall,
                  color = VerifiedGold,
                  maxLines = 1,
                )
              }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            LazyColumn(
              modifier = Modifier.weight(1f).fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              items(visibleTabs) { tab ->
                val selected = selectedTab == tab
                val badgeCount = tabBadge(tab)
                Surface(
                  color = if (selected) VerifiedGold else Color.Transparent,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { selectedTab = tab }
                    .testTag("admin_sidebar_tab_${tab.name.lowercase()}"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(
                      tab.icon,
                      contentDescription = tab.label,
                      tint = if (selected) Color(0xFF1C1917) else Color.White.copy(alpha = 0.85f),
                      modifier = Modifier.size(19.dp),
                    )
                    Text(
                      tab.label,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                      color = if (selected) Color(0xFF1C1917) else Color.White.copy(alpha = 0.92f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    if (badgeCount > 0) {
                      Surface(
                        color = if (selected) Color(0xFF1C1917) else Color(0xFFEF4444),
                        shape = RoundedCornerShape(999.dp),
                      ) {
                        Text(
                          "$badgeCount",
                          color = Color.White,
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                }
              }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            TextButton(
              onClick = onDismiss,
              colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF93C5FD)),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("View Live Store")
            }
            TextButton(
              onClick = {
                onLogoutAdmin()
                onFirebaseSignOut()
              },
              colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFCA5A5)),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_logout_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Sign Out")
            }
          }
        }

        // Right Desktop Workspace
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
          Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(selectedTab.icon, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(22.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  selectedTab.label,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.ExtraBold,
                  color = Color(0xFF0F172A),
                )
                Text(
                  "${effectiveAdmin.displayName} • ${authSession.email.ifBlank { "@${effectiveAdmin.username}" }}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF64748B),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Close")
              }
            }
          }
          Box(
            modifier = Modifier.weight(1f).fillMaxWidth().background(Color(0xFFF8FAFC)),
            contentAlignment = Alignment.TopCenter,
          ) {
            Box(modifier = Modifier.fillMaxSize().widthIn(max = 1280.dp)) {
              adminTabContent()
            }
          }
        }
      }
    } else {
      Scaffold(
        topBar = {
          Surface(color = Color(0xFF0F172A), contentColor = Color.White, shadowElevation = 6.dp) {
            Column(modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 10.dp, vertical = 6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                  color = if (isOwner) Color(0xFF78350F) else Color(0xFF312E81),
                  shape = RoundedCornerShape(8.dp),
                  border = BorderStroke(1.dp, if (isOwner) VerifiedGold else Color(0xFF818CF8)),
                ) {
                  Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (isOwner) "👑" else "🛡️", fontSize = 13.sp)
                    Text(
                      if (isOwner) "Owner" else "Admin",
                      color = if (isOwner) Color(0xFFFDE68A) else Color(0xFFC7D2FE),
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.ExtraBold,
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(effectiveAdmin.displayName, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("${authSession.email.ifBlank { "@${effectiveAdmin.username}" }} • ${database.shopConfig.shopName}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(
                  onClick = onDismiss,
                  colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF93C5FD)),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(15.dp))
                  Spacer(Modifier.width(3.dp))
                  Text("View Store", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(
                  onClick = {
                    onLogoutAdmin()
                    onFirebaseSignOut()
                  },
                  modifier = Modifier.testTag("admin_logout_button"),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Logout", tint = Color(0xFFFCA5A5), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDismiss) {
                  Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                }
              }
            }
          }
        },
        bottomBar = {
          // Sticky Bottom Tab Bar for all 12+ tabs on phones
          Surface(color = Color(0xFF0F172A), contentColor = Color.White, shadowElevation = 10.dp) {
            Row(
              modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              visibleTabs.forEach { tab ->
                val selected = selectedTab == tab
                val badgeCount = tabBadge(tab)
                Surface(
                  color = if (selected) VerifiedGold else Color.White.copy(alpha = 0.08f),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.heightIn(min = 48.dp).clickable { selectedTab = tab }.testTag("admin_tab_${tab.name.lowercase()}"),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Box {
                      Icon(tab.icon, contentDescription = tab.label, tint = if (selected) Color(0xFF1C1917) else Color.White, modifier = Modifier.size(18.dp))
                      if (badgeCount > 0) {
                        Box(
                          modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 5.dp, y = (-3).dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444)),
                        )
                      }
                    }
                    Text(
                      if (badgeCount > 0) "${tab.label} ($badgeCount)" else tab.label,
                      color = if (selected) Color(0xFF1C1917) else Color.White.copy(alpha = 0.9f),
                      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                      fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        },
      ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(Color(0xFFF8FAFC))) {
          adminTabContent()
        }
      }
    }
  }
}

@Composable
private fun OwnerFirebaseSignInCard(
  heading: String,
  subheading: String,
  submitLabel: String,
  onEmailSignIn: suspend (String, String) -> AuthActionOutcome,
  onGoogleSignIn: suspend (VerifiedGoogleProfile) -> AuthActionOutcome,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  var isBusy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf("") }

  Surface(
    color = Color.White,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
    shadowElevation = 2.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(heading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
        Text(subheading, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
      }

      OutlinedTextField(
        value = email,
        onValueChange = { email = it; error = "" },
        label = { Text("Authorized Email *") },
        placeholder = { Text("Enter authorized email") },
        leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_firebase_email_input"),
      )

      OutlinedTextField(
        value = password,
        onValueChange = { password = it; error = "" },
        label = { Text("Password *") },
        placeholder = { Text("Enter Firebase password") },
        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
        trailingIcon = {
          IconButton(onClick = { showPassword = !showPassword }) {
            Icon(
              if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
              contentDescription = if (showPassword) "Hide password" else "Show password",
            )
          }
        },
        visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_firebase_password_input"),
      )

      if (error.isNotBlank()) {
        Surface(color = Color(0xFFFEF2F2), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFFCA5A5))) {
          Text(error, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
        }
      }

      Button(
        onClick = {
          if (isBusy) return@Button
          scope.launch {
            isBusy = true
            error = ""
            val outcome = onEmailSignIn(email, password)
            isBusy = false
            if (!outcome.success) {
              error = outcome.errorMessage.ifBlank { "Sign-in failed. Check email and password." }
            }
          }
        },
        enabled = !isBusy,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_firebase_signin_submit"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
          Spacer(Modifier.width(8.dp))
          Text("Verifying...")
        } else {
          Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(submitLabel, fontWeight = FontWeight.Bold)
        }
      }

      OutlinedButton(
        onClick = {
          if (isBusy) return@OutlinedButton
          isBusy = true
          error = ""
          GoogleAuthHelper.launchInteractiveGoogleSignIn(
            context = context,
            scope = scope,
            onSuccess = { profile ->
              scope.launch {
                val outcome = onGoogleSignIn(profile)
                isBusy = false
                if (!outcome.success) {
                  error = outcome.errorMessage.ifBlank { "Google Sign-In failed." }
                }
              }
            },
            onCancelled = { isBusy = false },
            onError = { msg ->
              isBusy = false
              error = msg
            },
          )
        },
        enabled = !isBusy,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_google_signin_button"),
      ) {
        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Continue with Google Account")
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminFirebaseSignInView(
  shopName: String,
  hasOwnerPin: Boolean,
  onEmailSignIn: suspend (String, String) -> AuthActionOutcome,
  onGoogleSignIn: suspend (VerifiedGoogleProfile) -> AuthActionOutcome,
  onVerifyStaffPin: (String, String) -> Pair<AdminStaff?, String>,
  onShowMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var showPinSection by remember { mutableStateOf(false) }
  var pinIdentifier by remember { mutableStateOf("owner") }
  var pinInput by remember { mutableStateOf("") }
  var pinStatus by remember { mutableStateOf("") }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Owner & Admin Sign In") },
        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().background(Color(0xFFF8FAFC)).padding(padding).imePadding(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Surface(
          color = Color(0xFF0F172A),
          shape = RoundedCornerShape(16.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(34.dp))
            Column {
              Text("$shopName Control Panel", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
              Text(
                "Restricted access. Sign in with your authorized email & password or Google account.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
              )
            }
          }
        }
      }
      item {
        OwnerFirebaseSignInCard(
          heading = "Firebase Owner / Admin Login",
          subheading = "Enter your Firebase Authentication email & password to open the Owner Panel.",
          submitLabel = "Sign In to Owner / Admin Panel",
          onEmailSignIn = onEmailSignIn,
          onGoogleSignIn = onGoogleSignIn,
        )
      }
      if (hasOwnerPin) {
        item {
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth().clickable { showPinSection = !showPinSection },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(Icons.Rounded.Pin, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(20.dp))
                  Text("Staff / Owner Security PIN Check", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                Icon(
                  if (showPinSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                  contentDescription = if (showPinSection) "Collapse PIN check" else "Expand PIN check",
                )
              }
              if (showPinSection) {
                Text(
                  "Local PIN identifies your Owner/Staff profile. Cloud Firestore access still requires Firebase Email or Google sign-in above.",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF64748B),
                )
                OutlinedTextField(
                  value = pinIdentifier,
                  onValueChange = { pinIdentifier = it; pinStatus = "" },
                  label = { Text("Username or Phone") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                  value = pinInput,
                  onValueChange = { pinInput = it; pinStatus = "" },
                  label = { Text("Security PIN") },
                  visualTransformation = PasswordVisualTransformation(),
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                if (pinStatus.isNotBlank()) {
                  Text(pinStatus, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                }
                OutlinedButton(
                  onClick = {
                    val (staff, msg) = onVerifyStaffPin(pinIdentifier, pinInput)
                    if (staff != null) {
                      pinStatus = "$msg — Now sign in with your Firebase Owner Email & Password above to open cloud controls."
                      onShowMessage("PIN matched (${staff.displayName}). Sign in with Firebase Email above.")
                    } else {
                      pinStatus = msg
                    }
                  },
                  modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                  Text("Verify Staff / Owner PIN")
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun maskEmailForPrivacy(raw: String): String {
  val clean = raw.trim()
  val atIdx = clean.indexOf('@')
  if (atIdx <= 0 || atIdx >= clean.lastIndex) return ""
  val firstChar = clean.first()
  val domain = clean.substring(atIdx)
  return "$firstChar***$domain"
}

private fun sanitizeErrorLinePreservingPath(raw: String): String {
  val trimmed = raw.trim()
  if (trimmed.isBlank()) return ""
  return trimmed
    .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[email]")
    .take(320)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminAccessDeniedView(
  shopName: String,
  authSession: FirebaseUserSession,
  onEmailSignIn: suspend (String, String) -> AuthActionOutcome,
  onGoogleSignIn: suspend (VerifiedGoogleProfile) -> AuthActionOutcome,
  onRefreshRole: suspend () -> AuthActionOutcome,
  onShowMessage: (String) -> Unit,
  onSignOutAndSwitch: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val maskedEmail =
    remember(authSession.email) {
      maskEmailForPrivacy(authSession.email)
    }
  val cleanUid =
    remember(authSession.uid) {
      authSession.uid.orEmpty().trim()
    }
  val queriedPath =
    remember(cleanUid) {
      if (cleanUid.isNotBlank()) "users/$cleanUid" else "users/(empty)"
    }
  var latestRefreshError by remember(authSession.lastAuthError) {
    mutableStateOf(authSession.lastAuthError)
  }
  val diagnosticText =
    remember(latestRefreshError, authSession.lastAuthError) {
      sanitizeErrorLinePreservingPath(
        latestRefreshError.ifBlank { authSession.lastAuthError }
      )
    }
  var isRefreshing by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Owner / Admin Sign In") },
        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().background(Color(0xFFF8FAFC)).padding(padding).imePadding(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        OwnerFirebaseSignInCard(
          heading = "Sign In as Store Owner / Admin",
          subheading = "Sign in with your authorized $shopName account (Email & Password or Google).",
          submitLabel = "Sign In to Owner Panel",
          onEmailSignIn = onEmailSignIn,
          onGoogleSignIn = onGoogleSignIn,
        )
      }
      item {
        Surface(color = Color(0xFFFEF2F2), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFFCA5A5))) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.GppBad, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(22.dp))
              Text("Owner Access Required", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
            }
            if (maskedEmail.isNotBlank()) {
              Text(
                "Signed in account: $maskedEmail",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF7F1D1D),
              )
            }
            Surface(
              color = Color.White.copy(alpha = 0.85f),
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    "Queried path: $queriedPath",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF7F1D1D),
                    modifier = Modifier.weight(1f),
                  )
                  if (cleanUid.isNotBlank()) {
                    TextButton(
                      onClick = {
                        copyToClipboard(context, "Firestore UID", cleanUid)
                        onShowMessage("UID copied")
                      },
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("admin_copy_uid_button"),
                    ) {
                      Text("Copy UID", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                  }
                }
                if (cleanUid.isNotBlank()) {
                  Text(
                    "Full UID: $cleanUid",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7F1D1D),
                  )
                }
                Text(
                  "Database: (default) • Role: ${authSession.role.wireValue}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF991B1B),
                )
                if (diagnosticText.isNotBlank()) {
                  Text(
                    diagnosticText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB91C1C),
                  )
                }
              }
            }
            Text(
              "Ensure this exact Firestore path exists in the (default) database with string field role = \"owner\" (or \"admin\"), then tap Refresh Access.",
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFF7F1D1D),
            )
            Spacer(Modifier.height(2.dp))
            OutlinedButton(
              onClick = {
                if (isRefreshing) return@OutlinedButton
                scope.launch {
                  isRefreshing = true
                  val outcome = onRefreshRole()
                  latestRefreshError = outcome.errorMessage
                  isRefreshing = false
                  if (outcome.success) {
                    onShowMessage("Owner / Admin access verified.")
                  } else {
                    onShowMessage(
                      sanitizeErrorLinePreservingPath(outcome.errorMessage)
                        .ifBlank { "Access check finished — role is still '${outcome.role.wireValue}'." }
                    )
                  }
                }
              },
              enabled = !isRefreshing,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_refresh_role_button"),
            ) {
              if (isRefreshing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Checking Server...")
              } else {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Refresh Access")
              }
            }
            Button(
              onClick = onSignOutAndSwitch,
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_switch_account_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Sign Out Current Account")
            }
          }
        }
      }
      item {
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text("Back to Store")
        }
      }
    }
  }
}

@Composable
fun FloatingThemeCustomizerModal(
  themeConfig: ThemeConfig,
  onSaveAppThemeConfirmed: suspend (AppColorTheme) -> Pair<Boolean, String>,
  onShowMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val liveTheme = themeConfig.resolvedAppTheme()
  var selectedTheme by remember(liveTheme) { mutableStateOf(liveTheme) }
  var isSaving by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf("") }
  val scope = rememberCoroutineScope()

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("App Theme Switcher (Owner Only)", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "Choose one of the 5 store color themes below. Saves to Firestore settings/app_theme for all users:",
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF475569),
        )
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(AppColorTheme.entries.size) { idx ->
            val themeOption = AppColorTheme.entries[idx]
            AppThemeOptionCard(
              themeOption = themeOption,
              isSelected = selectedTheme == themeOption,
              isLiveActive = liveTheme == themeOption,
              onSelect = {
                selectedTheme = themeOption
                errorText = ""
              },
            )
          }
        }
        if (errorText.isNotBlank()) {
          Text(errorText, color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (isSaving) return@Button
          scope.launch {
            isSaving = true
            val (ok, msg) = onSaveAppThemeConfirmed(selectedTheme)
            isSaving = false
            if (ok) {
              onShowMessage(msg)
              onDismiss()
            } else {
              errorText = msg
              onShowMessage(msg)
            }
          }
        },
        enabled = !isSaving,
        colors = ButtonDefaults.buttonColors(
          containerColor = parseHexColor(selectedTheme.primaryHex),
          contentColor = Color.White,
        ),
        modifier = Modifier.height(48.dp).testTag("modal_save_apply_theme_button"),
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
          Spacer(Modifier.width(6.dp))
          Text("Saving...")
        } else {
          Text("Save & Apply Theme")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = { if (!isSaving) onDismiss() }, modifier = Modifier.height(48.dp)) {
        Text("Close")
      }
    },
  )
}
