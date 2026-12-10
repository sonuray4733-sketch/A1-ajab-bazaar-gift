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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LogoShape
import com.example.data.model.PendingUpiOrder
import com.example.data.model.ShopConfig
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
) {
  val brand = LocalStoreBrandColors.current
  val logoShape =
    when (shopConfig.logoShape) {
      LogoShape.ORIGINAL -> RoundedCornerShape(6.dp)
      LogoShape.ROUNDED -> RoundedCornerShape(10.dp)
      LogoShape.CIRCLE -> CircleShape
      LogoShape.SQUARE -> RectangleShape
    }

  Surface(
    color = brand.primary,
    shadowElevation = 6.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onOpenDrawer,
          modifier = Modifier.size(44.dp).testTag("drawer_menu_button"),
        ) {
          Icon(Icons.Rounded.Menu, contentDescription = "Open Store Menu", tint = Color.White)
        }

        // Brand Logo + Store Info
        Box(
          modifier =
            Modifier.size(shopConfig.logoHeightDp.coerceIn(30, 54).dp)
              .clip(logoShape)
              .then(
                if (shopConfig.logoBorder) Modifier.border(1.5.dp, VerifiedGold, logoShape)
                else Modifier
              )
              .background(Color.White),
          contentAlignment = Alignment.Center,
        ) {
          GiftMediaImage(
            imageUri = shopConfig.logoUri,
            imageResName = "ic_gift_logo",
            contentDescription = "${shopConfig.shopName} Logo",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
        }

        Spacer(Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = shopConfig.shopName,
              color = Color.White,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
              Icons.Rounded.Verified,
              contentDescription = "Verified Store",
              tint = VerifiedGold,
              modifier = Modifier.size(14.dp),
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = shopConfig.tagline,
              color = Color.White.copy(alpha = 0.85f),
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
            )
            Surface(
              color = Color.Black.copy(alpha = 0.25f),
              shape = RoundedCornerShape(4.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(10.dp))
                Text(
                  text = shopConfig.ownerName,
                  color = Color(0xFFFEF08A),
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                  maxLines = 1,
                )
              }
            }
          }
        }

        // Right Actions: Seller Hub + Notification Bell + Rose-Red Cart Button (No Android button here!)
        Surface(
          onClick = onOpenSellerHub,
          color = Color.White.copy(alpha = 0.16f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("seller_hub_nav_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(Icons.Rounded.Storefront, contentDescription = "Seller Hub", tint = Color.White, modifier = Modifier.size(15.dp))
            Text("Seller", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
          }
        }

        Box(modifier = Modifier.padding(start = 2.dp)) {
          IconButton(
            onClick = onOpenNotifications,
            modifier = Modifier.size(42.dp).testTag("notifications_button"),
          ) {
            Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = Color.White)
          }
          if (unreadNotifications > 0) {
            Badge(
              containerColor = VerifiedGold,
              contentColor = Color(0xFF1C1917),
              modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp),
            ) {
              Text("$unreadNotifications", fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
          }
        }

        Surface(
          onClick = onOpenCart,
          color = Color(0xFFE11D48),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
          modifier = Modifier.testTag("cart_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(Icons.Rounded.ShoppingCart, contentDescription = "Shopping Cart", tint = Color.White, modifier = Modifier.size(18.dp))
            if (cartItemCount > 0) {
              Surface(color = Color.White, shape = CircleShape) {
                Text(
                  text = "$cartItemCount",
                  color = Color(0xFFE11D48),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
              }
            }
          }
        }
      }

      // Live Search Bar
      Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().height(42.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Rounded.Search, contentDescription = null, tint = brand.primary, modifier = Modifier.size(20.dp))
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (searchQuery.isEmpty()) {
              Text(
                "Search custom mugs, 3D LED lamps, frames, hampers...",
                color = Color(0xFF78716C),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            BasicTextField(
              value = searchQuery,
              onValueChange = onSearchChange,
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF1C1917)),
              cursorBrush = SolidColor(brand.primary),
              modifier = Modifier.fillMaxWidth().testTag("search_input"),
            )
          }
          if (searchQuery.isNotBlank()) {
            IconButton(
              onClick = onClearSearch,
              modifier = Modifier.size(32.dp).testTag("clear_search_button"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = Color(0xFF57534E), modifier = Modifier.size(18.dp))
            }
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
  onWhatsAppClick: () -> Unit,
  onCallClick: () -> Unit,
  onOpenWishlist: () -> Unit,
  onOpenTrackOrder: () -> Unit,
  onOpenSellerHub: () -> Unit,
  onOpenWebsiteQr: () -> Unit,
  onOpenAdminPanel: () -> Unit,
  onOpenAndroidApp: () -> Unit,
  onOpenThemeCustomizer: () -> Unit,
  onCloseDrawer: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  ModalDrawerSheet(
    modifier = Modifier.widthIn(max = 310.dp),
    drawerContainerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
      // Owner & Store Header
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .background(brand.primary)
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

      Spacer(Modifier.height(8.dp))

      DrawerNavItem(Icons.Rounded.FavoriteBorder, "My Wishlist ($wishlistCount)", onClick = { onCloseDrawer(); onOpenWishlist() })
      DrawerNavItem(Icons.Rounded.LocalShipping, "Track Order & Receipts", onClick = { onCloseDrawer(); onOpenTrackOrder() })
      DrawerNavItem(Icons.Rounded.Storefront, "Seller Hub (Multi-Vendor)", onClick = { onCloseDrawer(); onOpenSellerHub() })
      DrawerNavItem(Icons.Rounded.QrCode2, "Store Website QR Code", onClick = { onCloseDrawer(); onOpenWebsiteQr() })
      DrawerNavItem(Icons.Rounded.Palette, "Live Theme Customizer", onClick = { onCloseDrawer(); onOpenThemeCustomizer() })

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))

      DrawerNavItem(
        Icons.Rounded.AdminPanelSettings,
        "Owner & Admin Panel",
        testTag = "drawer_admin_button",
        onClick = { onCloseDrawer(); onOpenAdminPanel() },
      )
      DrawerNavItem(
        Icons.Rounded.Android,
        "Android App Download & Share",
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
  onSelectTab: (BottomNavTab) -> Unit,
) {
  AnimatedVisibility(visible = visible) {
    NavigationBar(
      containerColor = Color.White,
      tonalElevation = 8.dp,
      windowInsets = WindowInsets.navigationBars,
    ) {
      val items =
        listOf(
          Triple(BottomNavTab.HOME, "Home", Icons.Rounded.Home to Icons.Outlined.Home),
          Triple(BottomNavTab.CATEGORIES, "Categories", Icons.Rounded.GridView to Icons.Outlined.GridView),
          Triple(BottomNavTab.ORDERS, "Orders", Icons.Rounded.LocalShipping to Icons.Outlined.LocalShipping),
          Triple(BottomNavTab.ACCOUNT, "Account", Icons.Rounded.Person to Icons.Outlined.Person),
        )
      items.forEach { (tab, label, icons) ->
        val selected = selectedTab == tab
        NavigationBarItem(
          selected = selected,
          onClick = { onSelectTab(tab) },
          icon = {
            Icon(
              imageVector = if (selected) icons.first else icons.second,
              contentDescription = label,
            )
          },
          label = { Text(label, style = MaterialTheme.typography.labelMedium) },
          modifier = Modifier.testTag("bottom_nav_${tab.name.lowercase()}"),
        )
      }
    }
  }
}

@Composable
fun PendingUpiFloatingBanner(
  pendingUpiOrder: PendingUpiOrder?,
  onConfirmNow: (String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  AnimatedVisibility(visible = pendingUpiOrder != null) {
    if (pendingUpiOrder != null) {
      var showUtrDialog by remember { mutableStateOf(false) }
      Surface(
        color = Color(0xFF1E293B),
        contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = VerifiedGold)
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Payment sent for ${pendingUpiOrder.orderId}?",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              "₹${pendingUpiOrder.amount.toInt()} to ${pendingUpiOrder.upiId}",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.8f),
            )
          }
          Button(
            onClick = { showUtrDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text("Confirm Now", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
          }
        }
      }

      if (showUtrDialog) {
        var utr by remember { mutableStateOf("") }
        var error by remember { mutableStateOf("") }
        AlertDialog(
          onDismissRequest = { showUtrDialog = false },
          title = { Text("Confirm UPI Payment") },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Enter your 12-digit UPI / UTR transaction reference number for Order ${pendingUpiOrder.orderId}:")
              OutlinedTextField(
                value = utr,
                onValueChange = { utr = it; error = "" },
                label = { Text("UTR / Transaction Ref ID") },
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
                if (utr.trim().length < 6) {
                  error = "Please enter a valid UTR reference (min 6 characters)."
                } else {
                  onConfirmNow(pendingUpiOrder.orderId, utr)
                  showUtrDialog = false
                }
              }
            ) {
              Text("Submit UTR")
            }
          },
          dismissButton = {
            TextButton(onClick = { showUtrDialog = false }) { Text("Cancel") }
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
