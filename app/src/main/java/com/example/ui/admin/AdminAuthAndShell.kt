package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.repository.StoreRepository
import com.example.ui.theme.StoreThemePresets
import com.example.ui.theme.parseHexColor

enum class AdminPanelTab(val label: String) {
  DASHBOARD("Dashboard"),
  PRODUCTS("Products"),
  ORDERS("Orders"),
  CUSTOMERS("Customers"),
  REVIEWS("Reviews"),
  CATEGORIES("Categories"),
  OFFERS("Offers & Banners"),
  SELLERS("Sellers"),
  THEMES("Themes"),
  HOMEPAGE("Homepage"),
  BRANDING("Branding"),
  SETTINGS("Settings"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAuthOrPanelModal(
  database: StoreDatabase,
  activeAdmin: AdminStaff?,
  hasOwnerPin: Boolean,
  repository: StoreRepository,
  onSetupOwnerPin: (String) -> Boolean,
  onLoginAdmin: (String, String) -> Pair<AdminStaff?, String>,
  onLogoutAdmin: () -> Unit,
  onPersistMedia: (Uri) -> String,
  onSendTestSms: (String, String, (Boolean, String) -> Unit) -> Unit,
  onShowMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)

  if (!hasOwnerPin) {
    OwnerPinSetupView(
      shopConfig = database.shopConfig,
      onSetupPin = onSetupOwnerPin,
      onDismiss = onDismiss,
    )
    return
  }

  if (activeAdmin == null) {
    AdminLoginView(
      onLogin = onLoginAdmin,
      onDismiss = onDismiss,
    )
    return
  }

  var selectedTab by remember { mutableStateOf(AdminPanelTab.DASHBOARD) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Admin Panel • ${activeAdmin.displayName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Role: ${activeAdmin.role.name}", style = MaterialTheme.typography.labelSmall)
          }
        },
        navigationIcon = {
          IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
        },
        actions = {
          TextButton(onClick = onLogoutAdmin) { Text("Lock") }
        },
      )
    },
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      ScrollableTabRow(selectedTabIndex = selectedTab.ordinal, edgePadding = 12.dp) {
        AdminPanelTab.entries.forEach { tab ->
          Tab(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
            modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}"),
          )
        }
      }

      when (selectedTab) {
        AdminPanelTab.DASHBOARD -> AdminDashboardTab(database, onNavigate = { selectedTab = it })
        AdminPanelTab.PRODUCTS ->
          AdminProductsTab(
            database = database,
            activeAdmin = activeAdmin,
            onSaveProduct = repository::saveProduct,
            onDeleteProduct = repository::deleteProduct,
            onPersistMedia = onPersistMedia,
            onShowMessage = onShowMessage,
          )
        AdminPanelTab.ORDERS ->
          AdminOrdersTab(
            database = database,
            activeAdmin = activeAdmin,
            onUpdateStatus = repository::updateOrderStatus,
            onBookCourier = repository::bookCourier,
            onAddCustomCourier = repository::addCustomCourierCompany,
            onDeleteOrder = repository::deleteOrder,
            onClearAllOrders = repository::clearAllOrders,
            onShowMessage = onShowMessage,
          )
        AdminPanelTab.CUSTOMERS -> AdminCustomersTab(database)
        AdminPanelTab.REVIEWS -> AdminReviewsTab(database, onDeleteReview = repository::deleteReview)
        AdminPanelTab.CATEGORIES ->
          AdminCategoriesTab(
            database = database,
            onSaveCategory = repository::saveCategory,
            onDeleteCategory = repository::deleteCategory,
            onMoveCategory = repository::moveCategoryOrder,
            onPersistMedia = onPersistMedia,
          )
        AdminPanelTab.OFFERS ->
          AdminOffersTab(
            database = database,
            onSaveBanner = repository::saveBanner,
            onDeleteBanner = repository::deleteBanner,
            onMoveBanner = repository::moveBannerOrder,
            onSaveWelcomeSlide = repository::saveWelcomeSlide,
            onDeleteWelcomeSlide = repository::deleteWelcomeSlide,
            onUpdateFeaturedDiscount = { fd -> repository.updateShopConfig { it.copy(featuredDiscount = fd) } },
            onPersistMedia = onPersistMedia,
          )
        AdminPanelTab.SELLERS ->
          AdminSellersTab(
            database = database,
            repository = repository,
          )
        AdminPanelTab.THEMES -> AdminThemesTab(database.themeConfig, onUpdateTheme = repository::updateTheme)
        AdminPanelTab.HOMEPAGE ->
          AdminHomepageTab(
            sections = database.shopConfig.homepageSections,
            onSaveSections = { hs -> repository.updateShopConfig { it.copy(homepageSections = hs) } },
          )
        AdminPanelTab.BRANDING ->
          AdminBrandingTab(
            shopConfig = database.shopConfig,
            onSaveConfig = { updated -> repository.updateShopConfig { updated } },
            onPersistMedia = onPersistMedia,
            onShowMessage = onShowMessage,
          )
        AdminPanelTab.SETTINGS ->
          AdminSettingsTab(
            database = database,
            activeAdmin = activeAdmin,
            repository = repository,
            onSendTestSms = onSendTestSms,
            onShowMessage = onShowMessage,
          )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerPinSetupView(
  shopConfig: ShopConfig,
  onSetupPin: (String) -> Boolean,
  onDismiss: () -> Unit,
) {
  var pin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf("") }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("First-Time Owner PIN Setup") },
        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
      )
    },
  ) { padding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
      Text("Secure Your Store (${shopConfig.ownerName})", style = MaterialTheme.typography.headlineSmall)
      Text("Set up a salted PBKDF2 security PIN (4+ digits) to protect your Admin Panel, Orders, and Settlement controls.", style = MaterialTheme.typography.bodyMedium)
      OutlinedTextField(
        value = pin,
        onValueChange = { pin = it },
        label = { Text("Create Owner PIN *") },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("owner_pin_setup_input"),
      )
      OutlinedTextField(
        value = confirmPin,
        onValueChange = { confirmPin = it },
        label = { Text("Confirm Owner PIN *") },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("owner_pin_confirm_input"),
      )
      if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
      Button(
        onClick = {
          when {
            pin.length < 4 -> error = "PIN must be at least 4 characters."
            pin != confirmPin -> error = "PINs do not match."
            else -> onSetupPin(pin)
          }
        },
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("owner_pin_save_button"),
      ) {
        Text("Activate Owner Security PIN")
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminLoginView(
  onLogin: (String, String) -> Pair<AdminStaff?, String>,
  onDismiss: () -> Unit,
) {
  var username by remember { mutableStateOf("owner") }
  var pin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf("") }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Owner & Staff Admin Login") },
        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
      )
    },
  ) { padding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
      Text("Sign in to Admin Panel", style = MaterialTheme.typography.headlineSmall)
      OutlinedTextField(
        value = username,
        onValueChange = { username = it },
        label = { Text("Username (use \"owner\" for Store Owner)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = pin,
        onValueChange = { pin = it },
        label = { Text("Security PIN") },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_login_pin"),
      )
      if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
      Button(
        onClick = {
          val (staff, msg) = onLogin(username, pin)
          if (staff == null) error = msg
        },
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_login_submit"),
      ) {
        Text("Unlock Admin Panel")
      }
    }
  }
}

@Composable
fun FloatingThemeCustomizerModal(
  themeConfig: ThemeConfig,
  onUpdateTheme: (ThemeConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Live Store Theme Customizer") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tap any curated palette to preview live across the entire app:", style = MaterialTheme.typography.bodySmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(StoreThemePresets) { preset ->
            val selected = preset.name == themeConfig.presetName
            Surface(
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) parseHexColor(preset.primaryHex) else Color(0xFFD6D3D1)),
              modifier = Modifier.clickable {
                onUpdateTheme(
                  ThemeConfig(
                    presetName = preset.name,
                    primaryHex = preset.primaryHex,
                    secondaryHex = preset.secondaryHex,
                    buttonHex = preset.buttonHex,
                    backgroundHex = preset.backgroundHex,
                    textHex = preset.textHex,
                  )
                )
              },
            ) {
              Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(parseHexColor(preset.primaryHex)))
                  Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(parseHexColor(preset.secondaryHex)))
                  Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(parseHexColor(preset.buttonHex)))
                }
                Text(preset.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }
    },
    confirmButton = { Button(onClick = onDismiss) { Text("Done") } },
  )
}
