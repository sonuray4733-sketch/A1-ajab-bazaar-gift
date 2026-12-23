package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.FeaturedDiscountConfig
import com.example.data.model.LogoShape
import com.example.data.model.PendingUpiOrder
import com.example.data.model.ShopConfig
import com.example.data.model.StoreOccasion
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.BottomNavTab

@Composable
fun OfflineIndicator(isOffline: Boolean) {
  AnimatedVisibility(visible = isOffline) {
    Surface(
      color = Color(0xFFDC2626),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Rounded.WifiOff, contentDescription = "Offline", tint = Color.White, modifier = Modifier.size(16.dp))
        Text(
          "You are offline — Browsing cached gift catalog. Connect to internet for OTP SMS & external links.",
          color = Color.White,
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }
  }
}

@Composable
fun StoreAnnouncementBar(featuredDiscount: FeaturedDiscountConfig) {
  val brand = LocalStoreBrandColors.current
  AnimatedVisibility(visible = featuredDiscount.isAnnouncementActive && featuredDiscount.announcementText.isNotBlank()) {
    Surface(
      color = brand.shopNowButton,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Icon(Icons.Rounded.Campaign, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          text = featuredDiscount.announcementText,
          color = Color.White,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun StoreTopNavbar(
  shopConfig: ShopConfig,
  searchQuery: String,
  unreadNotifications: Int,
  cartItemCount: Int,
  onSearchChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onOpenDrawer: () -> Unit,
  onOpenSellerHub: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenCart: () -> Unit,
  onOpenFilter: () -> Unit = {},
  renderSeasonalOverlay: Boolean = true,
  seamlessMode: Boolean = false,
) {
  val brand = LocalStoreBrandColors.current
  val logoShape =
    when (shopConfig.logoShape) {
      LogoShape.ORIGINAL -> RoundedCornerShape(10.dp)
      LogoShape.ROUNDED -> RoundedCornerShape(12.dp)
      LogoShape.CIRCLE -> CircleShape
      LogoShape.SQUARE -> RectangleShape
    }

  Box(modifier = Modifier.fillMaxWidth()) {
    if (renderSeasonalOverlay &&
      shopConfig.seasonalEffect.applyToHeader &&
      shopConfig.seasonalEffect.resolvedOccasion() != StoreOccasion.NONE
    ) {
      SeasonalHeaderOverlay(
        effect = shopConfig.seasonalEffect,
        modifier = Modifier.matchParentSize(),
        isLightSurface = false,
        allowVideoPlayback = true,
        blendToWhiteAtBottom = false,
        edgeFeatherTop = true,
        edgeFeatherBottom = true,
      )
    }

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp)
          .padding(top = 8.dp, bottom = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Row 1: Menu | Centered Brand Logo + Name + Tagline | Notification Bell (with red badge)
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onOpenDrawer,
          modifier = Modifier.testTag("drawer_menu_button"),
        ) {
          Icon(
            Icons.Rounded.Menu,
            contentDescription = "Open Store Menu",
            tint = brand.headerIconColor,
            modifier = Modifier.size(26.dp),
          )
        }

        // Centered brand cluster
        Row(
          modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Surface(
            color = Color.White,
            shape = logoShape,
            shadowElevation = if (seamlessMode) 0.dp else 4.dp,
            border =
              when {
                shopConfig.logoBorder -> BorderStroke(1.5.dp, VerifiedGold)
                seamlessMode -> null
                else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.65f))
              },
            modifier = Modifier.size(shopConfig.logoHeightDp.coerceIn(36, 44).dp),
          ) {
            GiftMediaImage(
              imageUri = shopConfig.logoUri,
              imageResName = "ic_gift_logo",
              contentDescription = "${shopConfig.shopName} Logo",
              modifier = Modifier.fillMaxSize(),
              contentScale = if (shopConfig.logoShape == LogoShape.ORIGINAL) ContentScale.Fit else ContentScale.Crop,
              targetWidthDp = 48.dp,
              targetHeightDp = 48.dp,
            )
          }
          if (shopConfig.showLogoTitle) {
            Spacer(Modifier.width(9.dp))
            Column(
              horizontalAlignment = Alignment.Start,
              verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
              Text(
                text = shopConfig.shopName,
                color = brand.headerTitleColor,
                style = MaterialTheme.typography.titleMedium.copy(
                  fontSize = 15.sp,
                  lineHeight = 17.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = (-0.25).sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = shopConfig.tagline.ifBlank { "Make Every Gift Special." },
                color = brand.headerSubtitleColor,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  lineHeight = 12.sp,
                  fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        Box {
          IconButton(
            onClick = onOpenNotifications,
            modifier = Modifier.testTag("notifications_button"),
          ) {
            Icon(
              Icons.Outlined.Notifications,
              contentDescription = "Notifications",
              tint = brand.headerIconColor,
              modifier = Modifier.size(25.dp),
            )
          }
          if (unreadNotifications > 0) {
            Box(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .padding(top = 6.dp, end = 6.dp)
                  .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFEF4444))
                  .border(1.5.dp, Color.White, CircleShape)
                  .padding(horizontal = 4.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = if (unreadNotifications > 9) "9+" else "$unreadNotifications",
                color = Color.White,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.ExtraBold,
              )
            }
          }
        }
      }

      // Row 2: Pill White Search Bar + Separate Soft-Tinted Filter Button
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          color = Color.White.copy(alpha = 0.96f),
          shape = RoundedCornerShape(999.dp),
          shadowElevation = if (seamlessMode) 0.dp else 3.dp,
          border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.14f)),
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxSize().padding(start = 15.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              Icons.Outlined.Search,
              contentDescription = null,
              tint = brand.primary.copy(alpha = 0.85f),
              modifier = Modifier.size(20.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
              if (searchQuery.isEmpty()) {
                Text(
                  "Search for products...",
                  color = Color(0xFF64748B),
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              BasicTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = brand.darkText),
                cursorBrush = SolidColor(brand.primary),
                modifier = Modifier.fillMaxWidth().testTag("search_input"),
              )
            }
            if (searchQuery.isNotBlank()) {
              IconButton(
                onClick = onClearSearch,
                modifier = Modifier.testTag("clear_search_button"),
              ) {
                Icon(
                  Icons.Rounded.Close,
                  contentDescription = "Clear search",
                  tint = brand.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        Surface(
          onClick = onOpenFilter,
          color = Color.White.copy(alpha = 0.94f),
          shape = RoundedCornerShape(14.dp),
          shadowElevation = if (seamlessMode) 0.dp else 2.dp,
          border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.18f)),
          modifier = Modifier.size(48.dp).testTag("search_filter_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Outlined.Tune,
              contentDescription = "Filter categories",
              tint = brand.primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
fun StoreNavigationDrawerContent(
  shopConfig: ShopConfig,
  wishlistCount: Int,
  isAdminOrOwner: Boolean = false,
  appLanguage: AppLanguage = AppLanguage.EN,
  onSelectLanguage: (AppLanguage) -> Unit = {},
  onWhatsAppClick: () -> Unit,
  onCallClick: () -> Unit,
  onOpenWishlist: () -> Unit,
  onOpenTrackOrder: () -> Unit,
  onOpenSellerHub: () -> Unit,
  onOpenAiAssistant: () -> Unit,
  onOpenWebsiteQr: () -> Unit,
  onOpenAdminPanel: () -> Unit,
  onOpenAndroidApp: () -> Unit,
  onOpenThemeCustomizer: () -> Unit,
  onCloseDrawer: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val isBn = appLanguage == AppLanguage.BN
  val assistantName = shopConfig.aiAssistantName.ifBlank { "Riya" }
  ModalDrawerSheet(
    modifier = Modifier.widthIn(max = 310.dp),
    drawerContainerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
      // Owner & Store Header
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .background(brand.headerGradientBrush)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(18.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GiftMediaImage(
              imageUri = shopConfig.logoUri,
              imageResName = "ic_gift_logo",
              contentDescription = shopConfig.shopName,
              modifier = Modifier.size(48.dp).clip(CircleShape).border(2.dp, VerifiedGold, CircleShape),
              targetWidthDp = 56.dp,
              targetHeightDp = 56.dp,
            )
            Column {
              Text(shopConfig.shopName, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(14.dp))
                Text("Owner: ${shopConfig.ownerName}", color = Color(0xFFFEF08A), style = MaterialTheme.typography.labelMedium)
              }
            }
          }
          Text(
            shopConfig.address,
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodySmall,
          )
          Spacer(Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                onCloseDrawer()
                onWhatsAppClick()
              },
              colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("WhatsApp Us", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
              onClick = {
                onCloseDrawer()
                onCallClick()
              },
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Call Store", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }

      // Language Switcher inside Navigation Drawer
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (isBn) "ভাষা / Language" else "Language",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        AppLanguageSelectorRow(
          selectedLanguage = appLanguage,
          onSelectLanguage = onSelectLanguage,
        )
      }

      DrawerNavItem(
        Icons.Rounded.FavoriteBorder,
        if (isBn) "উইশলিস্ট ($wishlistCount)" else "My Wishlist ($wishlistCount)",
        onClick = { onCloseDrawer(); onOpenWishlist() },
      )
      DrawerNavItem(
        Icons.Rounded.LocalShipping,
        if (isBn) "অর্ডার ট্র্যাক ও রিসিট" else "Track Order & Receipts",
        onClick = { onCloseDrawer(); onOpenTrackOrder() },
      )
      DrawerNavItem(
        Icons.Rounded.Storefront,
        if (isBn) "সেলার হাব (মাল্টি-ভেন্ডর)" else "Seller Hub (Multi-Vendor)",
        onClick = { onCloseDrawer(); onOpenSellerHub() },
      )
      DrawerNavItem(
        Icons.Rounded.SupportAgent,
        if (isBn) "২৪×৭ লাইভ সাপোর্ট ও কল ($assistantName)" else "24×7 Support & Voice Call ($assistantName)",
        testTag = "drawer_ai_assistant_button",
        onClick = { onCloseDrawer(); onOpenAiAssistant() },
      )
      DrawerNavItem(
        Icons.Rounded.QrCode2,
        if (isBn) "স্টোর ওয়েবসাইট QR কোড" else "Store Website QR Code",
        onClick = { onCloseDrawer(); onOpenWebsiteQr() },
      )
      if (isAdminOrOwner) {
        DrawerNavItem(
          Icons.Rounded.Palette,
          if (isBn) "অ্যাপ থিম সুইচার" else "App Theme Switcher",
          testTag = "drawer_app_theme_button",
          onClick = { onCloseDrawer(); onOpenThemeCustomizer() },
        )
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))

      DrawerNavItem(
        Icons.Rounded.AdminPanelSettings,
        if (isBn) "ওনার ও অ্যাডমিন প্যানেল" else "Owner & Admin Panel",
        testTag = "drawer_admin_button",
        onClick = { onCloseDrawer(); onOpenAdminPanel() },
      )
      DrawerNavItem(
        Icons.Rounded.Android,
        if (isBn) "অ্যান্ড্রয়েড অ্যাপ ও শেয়ার" else "Android App Download & Share",
        onClick = { onCloseDrawer(); onOpenAndroidApp() },
      )
      Spacer(Modifier.height(24.dp))
    }
  }
}

@Composable
private fun DrawerNavItem(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  testTag: String = "",
  onClick: () -> Unit,
) {
  NavigationDrawerItem(
    icon = { Icon(icon, contentDescription = null) },
    label = { Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium) },
    selected = false,
    onClick = onClick,
    modifier =
      Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
        .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
  )
}

@Composable
fun StoreBottomNav(
  visible: Boolean,
  selectedTab: BottomNavTab,
  cartItemCount: Int = 0,
  onSelectTab: (BottomNavTab) -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  AnimatedVisibility(visible = visible) {
    Column {
      HorizontalDivider(thickness = 1.dp, color = Color(0xFFE2E8F0))
      NavigationBar(
        containerColor = Color.White,
        tonalElevation = 0.dp,
        windowInsets = WindowInsets.navigationBars,
      ) {
        val items =
          remember {
            listOf(
              Triple(BottomNavTab.HOME, "Home", Icons.Rounded.Home to Icons.Outlined.Home),
              Triple(BottomNavTab.CATEGORIES, "Categories", Icons.Rounded.GridView to Icons.Outlined.GridView),
              Triple(BottomNavTab.CART, "Cart", Icons.Rounded.ShoppingCart to Icons.Outlined.ShoppingCart),
              Triple(BottomNavTab.WISHLIST, "Wishlist", Icons.Rounded.Favorite to Icons.Outlined.FavoriteBorder),
              Triple(BottomNavTab.ACCOUNT, "Account", Icons.Rounded.Person to Icons.Outlined.Person),
            )
          }
        items.forEach { (tab, label, icons) ->
          val selected = selectedTab == tab
          NavigationBarItem(
            selected = selected,
            onClick = { onSelectTab(tab) },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = brand.primary,
              selectedTextColor = brand.primary,
              indicatorColor = brand.lightTint,
              unselectedIconColor = Color(0xFF64748B),
              unselectedTextColor = Color(0xFF64748B),
            ),
            icon = {
              if (tab == BottomNavTab.CART && cartItemCount > 0) {
                BadgedBox(
                  badge = {
                    Badge(
                      containerColor = Color(0xFFEF4444),
                      contentColor = Color.White,
                    ) {
                      Text(
                        text = if (cartItemCount > 9) "9+" else "$cartItemCount",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                      )
                    }
                  },
                ) {
                  Icon(
                    imageVector = if (selected) icons.first else icons.second,
                    contentDescription = label,
                  )
                }
              } else {
                Icon(
                  imageVector = if (selected) icons.first else icons.second,
                  contentDescription = label,
                )
              }
            },
            label = {
              Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
              )
            },
            modifier = Modifier.testTag("bottom_nav_${tab.name.lowercase()}"),
          )
        }
      }
    }
  }
}

@Composable
fun PendingUpiFloatingBanner(
  pendingUpiOrder: PendingUpiOrder?,
  shopName: String = "A1 AJAB BAZAAR GIFT",
  onConfirmNow: (String, String) -> Pair<Boolean, String>,
  onCancelUnpaidOrder: (String) -> Unit,
) {
  AnimatedVisibility(visible = pendingUpiOrder != null) {
    if (pendingUpiOrder != null) {
      val context = LocalContext.current
      var showUtrDialog by remember { mutableStateOf(false) }
      var confirmCancelUnpaid by remember { mutableStateOf(false) }
      Surface(
        color = Color(0xFF1E293B),
        contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = VerifiedGold)
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Unpaid Order: ${pendingUpiOrder.orderId}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              "Pay ₹${pendingUpiOrder.amount.toInt()} & enter 12-digit UTR to confirm",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.82f),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Button(
            onClick = { showUtrDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text("Pay / UTR", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
          }
          TextButton(
            onClick = { confirmCancelUnpaid = true },
            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFCA5A5)),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
          ) {
            Text("Cancel", style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      if (showUtrDialog) {
        val upiUrl = remember(pendingUpiOrder) {
          buildUpiDeepLink(pendingUpiOrder.upiId, shopName, pendingUpiOrder.amount, pendingUpiOrder.orderId)
        }
        var utr by remember { mutableStateOf("") }
        var error by remember { mutableStateOf("") }
        var appLaunchNotice by remember { mutableStateOf("") }
        AlertDialog(
          onDismissRequest = { showUtrDialog = false },
          title = { Text("Complete Payment • ${pendingUpiOrder.orderId}") },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                "Tap your UPI app below to pay ₹${pendingUpiOrder.amount.toInt()} to ${pendingUpiOrder.upiId}, then enter the 12-digit UTR number:",
                style = MaterialTheme.typography.bodySmall,
              )
              UpiAppLaunchGrid(
                upiUrl = upiUrl,
                onLaunchStatus = { appLaunchNotice = it },
              )
              if (appLaunchNotice.isNotBlank()) {
                Text(appLaunchNotice, style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F766E))
              }
              OutlinedTextField(
                value = utr,
                onValueChange = { utr = it; error = "" },
                label = { Text("12-Digit UTR / Transaction Ref ID *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              if (error.isNotBlank()) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
              }
            }
          },
          confirmButton = {
            Button(
              onClick = {
                val (ok, msg) = onConfirmNow(pendingUpiOrder.orderId, utr)
                if (ok) {
                  showUtrDialog = false
                } else {
                  error = msg
                }
              }
            ) {
              Text("Verify & Submit UTR")
            }
          },
          dismissButton = {
            TextButton(onClick = { showUtrDialog = false }) { Text("Back") }
          },
        )
      }

      if (confirmCancelUnpaid) {
        AlertDialog(
          onDismissRequest = { confirmCancelUnpaid = false },
          title = { Text("Cancel Unpaid Order ${pendingUpiOrder.orderId}?") },
          text = { Text("If you don't want to complete payment right now, this unpaid order will be cancelled.") },
          confirmButton = {
            Button(
              onClick = {
                onCancelUnpaidOrder(pendingUpiOrder.orderId)
                confirmCancelUnpaid = false
              },
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            ) {
              Text("Cancel Order")
            }
          },
          dismissButton = {
            TextButton(onClick = { confirmCancelUnpaid = false }) { Text("Pay Now") }
          },
        )
      }
    }
  }
}

@Composable
fun FloatingWhatsAppFab(onClick: () -> Unit) {
  FloatingActionButton(
    onClick = onClick,
    containerColor = WhatsAppGreen,
    contentColor = Color.White,
    shape = CircleShape,
    modifier = Modifier.testTag("floating_whatsapp_button"),
  ) {
    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Chat on WhatsApp", modifier = Modifier.size(26.dp))
  }
}

@Composable
fun FloatingStoreAssistFabs(
  onOpenAiAssistant: () -> Unit,
  onOpenWhatsApp: () -> Unit,
  extraBottomPadding: androidx.compose.ui.unit.Dp = 12.dp,
) {
  Column(
    horizontalAlignment = Alignment.End,
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.padding(end = 2.dp, bottom = extraBottomPadding),
  ) {
    SmallFloatingActionButton(
      onClick = onOpenAiAssistant,
      containerColor = Color(0xFF0F172A),
      contentColor = VerifiedGold,
      shape = CircleShape,
      elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
      modifier = Modifier.size(48.dp).testTag("floating_ai_assistant_button"),
    ) {
      Icon(Icons.Rounded.SupportAgent, contentDescription = "Live Support Desk", modifier = Modifier.size(22.dp))
    }
    FloatingActionButton(
      onClick = onOpenWhatsApp,
      containerColor = WhatsAppGreen,
      contentColor = Color.White,
      shape = CircleShape,
      elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
      modifier = Modifier.size(52.dp).testTag("floating_whatsapp_button"),
    ) {
      Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Chat on WhatsApp", modifier = Modifier.size(24.dp))
    }
  }
}
