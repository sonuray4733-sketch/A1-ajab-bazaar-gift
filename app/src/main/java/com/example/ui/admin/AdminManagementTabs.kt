package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.repository.StoreRepository
import com.example.ui.theme.StoreThemePresets
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.parseHexColor

@Composable
fun AdminCategoriesTab(
  database: StoreDatabase,
  onSaveCategory: (CategoryItem) -> Unit,
  onDeleteCategory: (String) -> Unit,
  onMoveCategory: (String, Int) -> Unit,
  onPersistMedia: (Uri) -> String,
) {
  var name by remember { mutableStateOf("") }
  var iconName by remember { mutableStateOf("gift") }
  var bannerTitle by remember { mutableStateOf("") }
  var pickedUri by remember { mutableStateOf("") }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) pickedUri = onPersistMedia(uri)
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Add New Category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Category Name") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = bannerTitle, onValueChange = { bannerTitle = it }, label = { Text("Banner Title") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = iconName, onValueChange = { iconName = it }, label = { Text("Icon Key (gift, mug, lamp, heart, cake...)") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
              Text(if (pickedUri.isBlank()) "Category Image" else "Image Selected")
            }
            Button(
              onClick = {
                if (name.isNotBlank()) {
                  onSaveCategory(
                    CategoryItem(
                      id = "cat_${System.currentTimeMillis()}",
                      name = name.trim(),
                      iconName = iconName.trim().ifBlank { "gift" },
                      imageUri = pickedUri,
                      bannerTitle = bannerTitle.trim(),
                      sortOrder = database.categories.size,
                    )
                  )
                  name = ""; bannerTitle = ""; pickedUri = ""
                }
              }
            ) { Text("Add Category") }
          }
        }
      }
    }
    items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(cat.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("ID: ${cat.id} • Icon: ${cat.iconName}", style = MaterialTheme.typography.labelSmall)
          }
          if (cat.id != "all") {
            IconButton(onClick = { onMoveCategory(cat.id, -1) }) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up") }
            IconButton(onClick = { onMoveCategory(cat.id, 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down") }
            IconButton(onClick = { onDeleteCategory(cat.id) }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626)) }
          }
        }
      }
    }
  }
}

@Composable
fun AdminOffersTab(
  database: StoreDatabase,
  onSaveBanner: (HeroBanner) -> Unit,
  onDeleteBanner: (String) -> Unit,
  onMoveBanner: (String, Int) -> Unit,
  onSaveWelcomeSlide: (WelcomeSlide) -> Unit,
  onDeleteWelcomeSlide: (String) -> Unit,
  onUpdateFeaturedDiscount: (FeaturedDiscountConfig) -> Unit,
  onPersistMedia: (Uri) -> String,
) {
  var bTitle by remember { mutableStateOf("") }
  var bSub by remember { mutableStateOf("") }
  var bBadge by remember { mutableStateOf("NEW OFFER") }
  var bUri by remember { mutableStateOf("") }
  var bIsVideo by remember { mutableStateOf(false) }

  var fdTitle by remember(database.shopConfig.featuredDiscount) { mutableStateOf(database.shopConfig.featuredDiscount.title) }
  var fdSub by remember(database.shopConfig.featuredDiscount) { mutableStateOf(database.shopConfig.featuredDiscount.subtitle) }
  var fdBadge by remember(database.shopConfig.featuredDiscount) { mutableStateOf(database.shopConfig.featuredDiscount.badge) }

  var wsTitle by remember { mutableStateOf("") }
  var wsSub by remember { mutableStateOf("") }

  val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) bUri = onPersistMedia(uri)
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Hero Banners (${database.banners.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = bTitle, onValueChange = { bTitle = it }, label = { Text("Banner Title") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = bSub, onValueChange = { bSub = it }, label = { Text("Subtitle") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = bBadge, onValueChange = { bBadge = it }, label = { Text("Badge Text") }, modifier = Modifier.fillMaxWidth())
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = bIsVideo, onClick = { bIsVideo = !bIsVideo }, label = { Text("Video Banner") })
            OutlinedButton(onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }) {
              Text(if (bUri.isBlank()) "Pick Image/Video" else "Media Ready")
            }
            Button(
              onClick = {
                if (bTitle.isNotBlank()) {
                  onSaveBanner(
                    HeroBanner(
                      id = "ban_${System.currentTimeMillis()}",
                      title = bTitle.trim(),
                      subtitle = bSub.trim(),
                      badgeText = bBadge.trim(),
                      mediaType = if (bIsVideo) BannerMediaType.VIDEO else BannerMediaType.IMAGE,
                      imageResName = "img_hero_gifts",
                      mediaUri = bUri,
                      sortOrder = database.banners.size,
                    )
                  )
                  bTitle = ""; bSub = ""; bUri = ""
                }
              }
            ) { Text("Add") }
          }
        }
      }
    }
    items(database.banners.sortedBy { it.sortOrder }, key = { it.id }) { ban ->
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(ban.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${ban.mediaType.name} • ${ban.badgeText}", style = MaterialTheme.typography.labelSmall)
          }
          IconButton(onClick = { onMoveBanner(ban.id, -1) }) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up") }
          IconButton(onClick = { onMoveBanner(ban.id, 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down") }
          IconButton(onClick = { onDeleteBanner(ban.id) }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626)) }
        }
      }
    }
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Featured Mega Discount Banner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = fdBadge, onValueChange = { fdBadge = it }, label = { Text("Badge") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = fdTitle, onValueChange = { fdTitle = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = fdSub, onValueChange = { fdSub = it }, label = { Text("Subtitle") }, modifier = Modifier.fillMaxWidth())
          Button(
            onClick = {
              onUpdateFeaturedDiscount(database.shopConfig.featuredDiscount.copy(badge = fdBadge, title = fdTitle, subtitle = fdSub))
            }
          ) { Text("Save Featured Banner") }
        }
      }
    }
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Welcome Intro Slides (${database.welcomeSlides.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = wsTitle, onValueChange = { wsTitle = it }, label = { Text("Slide Title") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = wsSub, onValueChange = { wsSub = it }, label = { Text("Slide Subtitle") }, modifier = Modifier.fillMaxWidth())
          Button(
            onClick = {
              if (wsTitle.isNotBlank()) {
                onSaveWelcomeSlide(WelcomeSlide("ws_${System.currentTimeMillis()}", wsTitle, wsSub, "FEATURED", "img_hero_gifts"))
                wsTitle = ""; wsSub = ""
              }
            }
          ) { Text("Add Welcome Slide") }
          database.welcomeSlides.forEach { ws ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Text(ws.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
              IconButton(onClick = { onDeleteWelcomeSlide(ws.id) }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626)) }
            }
          }
        }
      }
    }
  }
}

@Composable
fun AdminSellersTab(database: StoreDatabase, repository: StoreRepository) {
  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (database.sellers.isEmpty()) {
      item { Text("No partner sellers registered yet.") }
    } else {
      items(database.sellers, key = { it.id }) { s ->
        val (currCycle, prevCycle) = remember(database.orders, s) { repository.computeSellerSettlementCycles(s) }
        var commInput by remember(s.id) { mutableStateOf(s.commissionPercent.toInt().toString()) }
        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Column {
                Text(s.shopName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Owner: ${s.ownerName} • ${s.phone}", style = MaterialTheme.typography.bodySmall)
              }
              Text(s.status.label, style = MaterialTheme.typography.labelLarge, color = if (s.status == SellerStatus.ACTIVE) SuccessGreen else Color(0xFFB45309))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              SellerStatus.entries.forEach { st ->
                FilterChip(
                  selected = s.status == st,
                  onClick = { repository.updateSellerAdminSettings(s.id, st, commInput.toDoubleOrNull() ?: s.commissionPercent, s.canAddProductVideos) },
                  label = { Text(st.name, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = commInput,
                onValueChange = { commInput = it.filter { c -> c.isDigit() }.take(2) },
                label = { Text("Comm %") },
                modifier = Modifier.width(100.dp),
                singleLine = true,
              )
              Button(onClick = { repository.updateSellerAdminSettings(s.id, s.status, commInput.toDoubleOrNull() ?: s.commissionPercent, s.canAddProductVideos) }) {
                Text("Save %")
              }
              Spacer(Modifier.weight(1f))
              Text("Videos", style = MaterialTheme.typography.labelMedium)
              Switch(
                checked = s.canAddProductVideos,
                onCheckedChange = { repository.updateSellerAdminSettings(s.id, s.status, s.commissionPercent, it) },
              )
            }
            HorizontalDivider()
            listOf(currCycle, prevCycle).forEach { cy ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${cy.cycleLabel}: Net ₹${cy.netPayout.toInt()} (${cy.orderCount} orders)", style = MaterialTheme.typography.bodySmall)
                if (cy.isPaid) {
                  Text("PAID", color = SuccessGreen, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                } else {
                  TextButton(onClick = { repository.markSellerCyclePaid(s.id, cy.cycleId) }) { Text("Mark Paid") }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun AdminThemesTab(themeConfig: ThemeConfig, onUpdateTheme: (ThemeConfig) -> Unit) {
  var primaryHex by remember(themeConfig) { mutableStateOf(themeConfig.primaryHex) }
  var secondaryHex by remember(themeConfig) { mutableStateOf(themeConfig.secondaryHex) }
  var buttonHex by remember(themeConfig) { mutableStateOf(themeConfig.buttonHex) }
  var bgHex by remember(themeConfig) { mutableStateOf(themeConfig.backgroundHex) }
  var textHex by remember(themeConfig) { mutableStateOf(themeConfig.textHex) }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      Text("One-Click Storefront Palettes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(StoreThemePresets) { preset ->
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(if (preset.name == themeConfig.presetName) 2.dp else 1.dp, parseHexColor(preset.primaryHex)),
            modifier = Modifier.clickable {
              onUpdateTheme(
                ThemeConfig(preset.name, preset.primaryHex, preset.secondaryHex, preset.buttonHex, preset.backgroundHex, preset.textHex)
              )
            },
          ) {
            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(parseHexColor(preset.primaryHex)))
                Box(Modifier.size(20.dp).clip(CircleShape).background(parseHexColor(preset.secondaryHex)))
                Box(Modifier.size(20.dp).clip(CircleShape).background(parseHexColor(preset.buttonHex)))
              }
              Text(preset.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
    }
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Custom Hex Colors", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = primaryHex, onValueChange = { primaryHex = it }, label = { Text("Primary Color Hex") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = secondaryHex, onValueChange = { secondaryHex = it }, label = { Text("Secondary Color Hex") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = buttonHex, onValueChange = { buttonHex = it }, label = { Text("Button Color Hex") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = bgHex, onValueChange = { bgHex = it }, label = { Text("Background Color Hex") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = textHex, onValueChange = { textHex = it }, label = { Text("Text Color Hex") }, modifier = Modifier.fillMaxWidth())
          Button(onClick = { onUpdateTheme(ThemeConfig("Custom", primaryHex, secondaryHex, buttonHex, bgHex, textHex)) }) {
            Text("Apply Custom Theme")
          }
        }
      }
    }
  }
}

@Composable
fun AdminHomepageTab(sections: HomepageSectionsConfig, onSaveSections: (HomepageSectionsConfig) -> Unit) {
  var state by remember(sections) { mutableStateOf(sections) }
  var heroSec by remember(sections) { mutableStateOf((sections.heroIntervalMs / 1000L).toString()) }
  var welcomeSec by remember(sections) { mutableStateOf((sections.welcomeSlideDurationMs / 1000.0).toString()) }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    item {
      val toggles = listOf(
        Triple("Welcome Full-Screen Intro", state.showWelcomeIntro) { v: Boolean -> state = state.copy(showWelcomeIntro = v) },
        Triple("Pure Design Banner Mode (No Text Overlay)", state.pureDesignBannerMode) { v: Boolean -> state = state.copy(pureDesignBannerMode = v) },
        Triple("Trust Badges Strip", state.showTrustBadges) { v: Boolean -> state = state.copy(showTrustBadges = v) },
        Triple("Best Deals Section", state.showBestDeals) { v: Boolean -> state = state.copy(showBestDeals = v) },
        Triple("Dual Promo Banners", state.showDualPromo) { v: Boolean -> state = state.copy(showDualPromo = v) },
        Triple("Top Categories Grid", state.showTopCategories) { v: Boolean -> state = state.copy(showTopCategories = v) },
        Triple("Owner Trust Badge Section", state.showOwnerBadge) { v: Boolean -> state = state.copy(showOwnerBadge = v) },
        Triple("Featured Mega Discount Banner", state.showFeaturedDiscount) { v: Boolean -> state = state.copy(showFeaturedDiscount = v) },
        Triple("Why Customers Love Us Section", state.showWhyLoveUs) { v: Boolean -> state = state.copy(showWhyLoveUs = v) },
      )
      toggles.forEach { (label, checked, onChange) ->
        Surface(color = Color.White, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
          Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange)
          }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = heroSec, onValueChange = { heroSec = it }, label = { Text("Hero Slide (sec)") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = welcomeSec, onValueChange = { welcomeSec = it }, label = { Text("Welcome Slide (sec)") }, modifier = Modifier.weight(1f))
      }
      Spacer(Modifier.height(10.dp))
      Button(
        onClick = {
          onSaveSections(
            state.copy(
              heroIntervalMs = ((heroSec.toLongOrNull() ?: 4L) * 1000L).coerceIn(2000L, 12000L),
              welcomeSlideDurationMs = (((welcomeSec.toDoubleOrNull() ?: 2.5) * 1000.0).toLong()).coerceIn(1200L, 8000L),
            )
          )
        },
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Save Homepage Configuration") }
    }
  }
}

@Composable
fun AdminBrandingTab(
  shopConfig: ShopConfig,
  onSaveConfig: (ShopConfig) -> Unit,
  onPersistMedia: (Uri) -> String,
  onShowMessage: (String) -> Unit,
) {
  var cfg by remember(shopConfig) { mutableStateOf(shopConfig) }
  val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) cfg = cfg.copy(logoUri = onPersistMedia(uri))
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      OutlinedTextField(value = cfg.shopName, onValueChange = { cfg = cfg.copy(shopName = it) }, label = { Text("Shop Name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = cfg.tagline, onValueChange = { cfg = cfg.copy(tagline = it) }, label = { Text("Tagline") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = cfg.ownerName, onValueChange = { cfg = cfg.copy(ownerName = it) }, label = { Text("Owner Name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = cfg.phone, onValueChange = { cfg = cfg.copy(phone = it) }, label = { Text("Store Phone") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = cfg.whatsapp, onValueChange = { cfg = cfg.copy(whatsapp = it) }, label = { Text("WhatsApp Number") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = cfg.email, onValueChange = { cfg = cfg.copy(email = it) }, label = { Text("Support Email") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = cfg.address, onValueChange = { cfg = cfg.copy(address = it) }, label = { Text("Store Address") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = cfg.websiteUrl, onValueChange = { cfg = cfg.copy(websiteUrl = it) }, label = { Text("Custom Website URL (for QR)") }, modifier = Modifier.fillMaxWidth())

      Spacer(Modifier.height(8.dp))
      Text("Logo Shape & Size", style = MaterialTheme.typography.titleSmall)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(LogoShape.entries) { shape ->
          FilterChip(selected = cfg.logoShape == shape, onClick = { cfg = cfg.copy(logoShape = shape) }, label = { Text(shape.label) })
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
          Text("Upload Custom Logo")
        }
        Text("Border")
        Switch(checked = cfg.logoBorder, onCheckedChange = { cfg = cfg.copy(logoBorder = it) })
      }
      Slider(
        value = cfg.logoHeightDp.toFloat(),
        onValueChange = { cfg = cfg.copy(logoHeightDp = it.toInt()) },
        valueRange = 30f..54f,
      )
      Button(
        onClick = { onSaveConfig(cfg); onShowMessage("Branding updated!") },
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Save Store Branding") }
    }
  }
}

@Composable
fun AdminSettingsTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  repository: StoreRepository,
  onSendTestSms: (String, String, (Boolean, String) -> Unit) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  var cfg by remember(database.shopConfig) { mutableStateOf(database.shopConfig) }
  var freeAbove by remember(database.shopConfig) { mutableStateOf(database.shopConfig.freeDeliveryAbove.toInt().toString()) }
  var defCharge by remember(database.shopConfig) { mutableStateOf(database.shopConfig.defaultDeliveryCharge.toInt().toString()) }
  var testPhone by remember { mutableStateOf(database.shopConfig.phone) }
  var smsResult by remember { mutableStateOf("") }

  // Staff creation
  var staffUser by remember { mutableStateOf("") }
  var staffName by remember { mutableStateOf("") }
  var staffPin by remember { mutableStateOf("") }
  var staffPerms by remember { mutableStateOf(setOf(AdminPermissions.ORDERS_VIEW, AdminPermissions.PRODUCTS_MANAGE)) }
  var newOwnerPin by remember { mutableStateOf("") }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Delivery & Payment Gateways", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = cfg.upiId, onValueChange = { cfg = cfg.copy(upiId = it) }, label = { Text("Store UPI ID") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = freeAbove, onValueChange = { freeAbove = it.filter { c -> c.isDigit() } }, label = { Text("Free Above ₹") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = defCharge, onValueChange = { defCharge = it.filter { c -> c.isDigit() } }, label = { Text("Delivery ₹") }, modifier = Modifier.weight(1f))
          }
          val pg = cfg.paymentGateways
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = pg.codEnabled, onClick = { cfg = cfg.copy(paymentGateways = pg.copy(codEnabled = !pg.codEnabled)) }, label = { Text("COD") })
            FilterChip(selected = pg.upiEnabled, onClick = { cfg = cfg.copy(paymentGateways = pg.copy(upiEnabled = !pg.upiEnabled)) }, label = { Text("UPI") })
            FilterChip(selected = pg.razorpayEnabled, onClick = { cfg = cfg.copy(paymentGateways = pg.copy(razorpayEnabled = !pg.razorpayEnabled)) }, label = { Text("Razorpay") })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = pg.phonePeEnabled, onClick = { cfg = cfg.copy(paymentGateways = pg.copy(phonePeEnabled = !pg.phonePeEnabled)) }, label = { Text("PhonePe") })
            FilterChip(selected = pg.cashfreeEnabled, onClick = { cfg = cfg.copy(paymentGateways = pg.copy(cashfreeEnabled = !pg.cashfreeEnabled)) }, label = { Text("Cashfree") })
            FilterChip(selected = pg.whatsappOrderEnabled, onClick = { cfg = cfg.copy(paymentGateways = pg.copy(whatsappOrderEnabled = !pg.whatsappOrderEnabled)) }, label = { Text("WhatsApp") })
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Global Seller Video Uploads", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = cfg.globalSellerVideoEnabled, onCheckedChange = { cfg = cfg.copy(globalSellerVideoEnabled = it) })
          }
        }
      }
    }

    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Courier API & Fast2SMS OTP Gateway", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = cfg.senderPincode, onValueChange = { cfg = cfg.copy(senderPincode = it.take(6)) }, label = { Text("Sender Pincode") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = cfg.courierApiKey, onValueChange = { cfg = cfg.copy(courierApiKey = it) }, label = { Text("Courier API Key") }, modifier = Modifier.weight(1f))
          }
          OutlinedTextField(value = cfg.fast2SmsApiKey, onValueChange = { cfg = cfg.copy(fast2SmsApiKey = it) }, label = { Text("Fast2SMS API Key") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = testPhone, onValueChange = { testPhone = it.take(10) }, label = { Text("Test SMS Phone") }, modifier = Modifier.weight(1f))
            Button(
              onClick = {
                onSendTestSms(cfg.fast2SmsApiKey, testPhone) { _, msg -> smsResult = msg }
              }
            ) { Text("Test SMS") }
          }
          if (smsResult.isNotBlank()) Text(smsResult, style = MaterialTheme.typography.bodySmall)
          Button(
            onClick = {
              repository.updateShopConfig {
                cfg.copy(
                  freeDeliveryAbove = freeAbove.toDoubleOrNull() ?: 499.0,
                  defaultDeliveryCharge = defCharge.toDoubleOrNull() ?: 49.0,
                )
              }
              onShowMessage("Store settings saved!")
            },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("Save All Settings") }
        }
      }
    }

    if (activeAdmin.role == AdminRole.OWNER) {
      item {
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Owner Security & Staff Admins", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(value = newOwnerPin, onValueChange = { newOwnerPin = it }, label = { Text("New Owner PIN") }, modifier = Modifier.weight(1f))
              Button(
                onClick = {
                  if (repository.setupOwnerPin(newOwnerPin, cfg.ownerName)) {
                    newOwnerPin = ""
                    onShowMessage("Owner PIN updated!")
                  }
                }
              ) { Text("Update PIN") }
            }
            HorizontalDivider()
            Text("Create Staff Admin", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = staffUser, onValueChange = { staffUser = it }, label = { Text("Username") }, modifier = Modifier.weight(1f))
              OutlinedTextField(value = staffName, onValueChange = { staffName = it }, label = { Text("Name") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = staffPin, onValueChange = { staffPin = it }, label = { Text("Staff PIN (4+ digits)") }, modifier = Modifier.fillMaxWidth())
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(AdminPermissions.ALL) { (key, label) ->
                FilterChip(
                  selected = staffPerms.contains(key),
                  onClick = { staffPerms = if (staffPerms.contains(key)) staffPerms - key else staffPerms + key },
                  label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }
            Button(
              onClick = {
                if (staffUser.isNotBlank() && staffPin.length >= 4) {
                  repository.createOrUpdateStaffAdmin(staffUser, staffName.ifBlank { staffUser }, staffPin, staffPerms)
                  staffUser = ""; staffName = ""; staffPin = ""
                  onShowMessage("Staff admin created!")
                }
              }
            ) { Text("Add Staff Admin") }
            database.adminStaff.filter { it.role == AdminRole.STAFF }.forEach { st ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${st.displayName} (@${st.username}) • ${st.permissions.size} perms", style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = { repository.deleteStaffAdmin(st.id) }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color(0xFFDC2626)) }
              }
            }
          }
        }
      }
    }

    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("Persistent JSON Backups & Audit Logs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text(repository.getBackupFilePaths().joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
          Spacer(Modifier.height(4.dp))
          database.auditLogs.take(6).forEach { log ->
            Text("• [${log.actor}] ${log.action}: ${log.details}", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}
