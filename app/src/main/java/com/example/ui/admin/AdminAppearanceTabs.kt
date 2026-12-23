package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.HeroBannerCardView
import com.example.ui.components.HeroBannerCarousel
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.SaveFeedbackState
import com.example.ui.components.SeasonalHeaderOverlay
import com.example.ui.components.WelcomeFullScreenIntro
import com.example.ui.theme.AppColorTheme
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.parseHexColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AdminThemesTab(
  themeConfig: ThemeConfig,
  onSaveAppThemeConfirmed: suspend (AppColorTheme) -> Pair<Boolean, String>,
  onShowMessage: (String) -> Unit,
) {
  val liveTheme = themeConfig.resolvedAppTheme()
  var selectedTheme by remember(liveTheme) { mutableStateOf(liveTheme) }
  var isSaving by remember { mutableStateOf(false) }
  var feedbackState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
  val scope = rememberCoroutineScope()

  LazyColumn(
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
          Box(
            modifier =
              Modifier.size(44.dp)
                .clip(CircleShape)
                .background(
                  Brush.linearGradient(
                    listOf(
                      parseHexColor(selectedTheme.gradientStartHex),
                      parseHexColor(selectedTheme.gradientEndHex),
                    )
                  )
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Palette, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                "App Theme Switcher",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
              )
              Surface(color = VerifiedGold, shape = RoundedCornerShape(6.dp)) {
                Text(
                  "OWNER ONLY",
                  color = Color(0xFF1C1917),
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
            Text(
              "Live for all users: ${liveTheme.displayName} (${liveTheme.tagline}) • Syncs via Cloud Firestore settings/app_theme",
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.78f),
            )
          }
        }
      }
    }

    if (feedbackState !is SaveFeedbackState.Idle) {
      item {
        InlineSaveFeedbackBanner(state = feedbackState)
      }
    }

    items(AppColorTheme.entries.size) { idx ->
      val themeOption = AppColorTheme.entries[idx]
      AppThemeOptionCard(
        themeOption = themeOption,
        isSelected = selectedTheme == themeOption,
        isLiveActive = liveTheme == themeOption,
        onSelect = {
          selectedTheme = themeOption
          feedbackState = SaveFeedbackState.Idle
        },
      )
    }

    item {
      Button(
        onClick = {
          if (isSaving) return@Button
          scope.launch {
            isSaving = true
            feedbackState = SaveFeedbackState.Saving("Saving ${selectedTheme.displayName} to Firestore...")
            val (ok, msg) = onSaveAppThemeConfirmed(selectedTheme)
            isSaving = false
            feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
            onShowMessage(msg)
          }
        },
        enabled = !isSaving,
        colors = ButtonDefaults.buttonColors(
          containerColor = parseHexColor(selectedTheme.primaryHex),
          contentColor = Color.White,
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_apply_theme_button"),
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
          Spacer(Modifier.width(8.dp))
          Text("Applying Theme...")
        } else {
          Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Save & Apply Theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
        }
      }
    }
  }
}

@Composable
fun AppThemeOptionCard(
  themeOption: AppColorTheme,
  isSelected: Boolean,
  isLiveActive: Boolean,
  onSelect: () -> Unit,
) {
  val primary = parseHexColor(themeOption.primaryHex)
  val gradStart = parseHexColor(themeOption.gradientStartHex)
  val gradEnd = parseHexColor(themeOption.gradientEndHex)
  val accent = parseHexColor(themeOption.accentHex)
  val lightTint = parseHexColor(themeOption.lightTintHex)
  val badgeCta = parseHexColor(themeOption.badgeCtaHex)
  val shopNow = parseHexColor(themeOption.shopNowHex)

  Surface(
    color = if (isSelected) lightTint.copy(alpha = 0.55f) else Color.White,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(
      width = if (isSelected) 2.5.dp else 1.dp,
      color = if (isSelected) primary else Color(0xFFE2E8F0),
    ),
    shadowElevation = if (isSelected) 3.dp else 1.dp,
    modifier =
      Modifier.fillMaxWidth()
        .defaultMinSize(minHeight = 48.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onSelect)
        .testTag("theme_card_${themeOption.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Mini Live UI Preview Swatch
      Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, primary.copy(alpha = 0.25f)),
        modifier = Modifier.width(96.dp).height(74.dp),
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(30.dp)
                .background(Brush.horizontalGradient(listOf(gradStart, gradEnd)))
                .padding(horizontal = 6.dp, vertical = 5.dp),
          ) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(10.dp)
                  .align(Alignment.BottomCenter)
                  .clip(RoundedCornerShape(4.dp))
                  .background(Color.White.copy(alpha = 0.92f)),
            )
          }
          Box(
            modifier = Modifier.fillMaxSize().background(lightTint.copy(alpha = 0.45f)).padding(6.dp),
          ) {
            Row(
              modifier = Modifier.align(Alignment.TopStart),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Box(Modifier.size(10.dp).clip(CircleShape).background(primary))
              Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
              Box(Modifier.size(10.dp).clip(CircleShape).background(badgeCta))
            }
            Row(
              modifier = Modifier.align(Alignment.BottomEnd),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Box(
                modifier = Modifier.width(26.dp).height(11.dp).clip(RoundedCornerShape(999.dp)).background(shopNow),
              )
              Box(
                modifier = Modifier.width(22.dp).height(11.dp).clip(RoundedCornerShape(999.dp)).background(badgeCta),
              )
            }
          }
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            themeOption.displayName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF0F172A),
          )
          if (themeOption.isRecommended) {
            Surface(color = VerifiedGold.copy(alpha = 0.25f), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, VerifiedGold)) {
              Text(
                "★ Best Choice",
                color = Color(0xFF78350F),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Text(
          themeOption.tagline,
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF475569),
          fontWeight = FontWeight.Medium,
        )
        Text(
          "Primary ${themeOption.primaryHex} • Accent ${themeOption.accentHex}",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = primary,
          fontWeight = FontWeight.SemiBold,
        )
      }

      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (isLiveActive) {
          Surface(color = primary, shape = RoundedCornerShape(999.dp)) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = "Active theme", tint = Color.White, modifier = Modifier.size(13.dp))
              Text("Active", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
          }
        } else if (isSelected) {
          Surface(color = lightTint, shape = RoundedCornerShape(999.dp), border = BorderStroke(1.dp, primary)) {
            Text(
              "Selected",
              color = primary,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        } else {
          Icon(
            Icons.Rounded.RadioButtonUnchecked,
            contentDescription = "Select ${themeOption.displayName}",
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(22.dp),
          )
        }
      }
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

  val shapeObj =
    when (cfg.logoShape) {
      LogoShape.ORIGINAL -> RoundedCornerShape(6.dp)
      LogoShape.ROUNDED -> RoundedCornerShape(10.dp)
      LogoShape.CIRCLE -> CircleShape
      LogoShape.SQUARE -> RectangleShape
    }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Logo & Navbar Branding", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
              modifier = Modifier
                .size(cfg.logoHeightDp.coerceIn(32, 72).dp)
                .clip(shapeObj)
                .then(if (cfg.logoBorder) Modifier.border(2.dp, VerifiedGold, shapeObj) else Modifier),
            ) {
              GiftMediaImage(
                cfg.logoUri,
                "ic_gift_logo",
                "Logo Preview",
                Modifier.fillMaxSize(),
                contentScale = if (cfg.logoShape == LogoShape.ORIGINAL) ContentScale.Fit else ContentScale.Crop,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              if (cfg.showLogoTitle) {
                Text(cfg.shopName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(cfg.tagline, style = MaterialTheme.typography.labelSmall)
              } else {
                Text("Logo-only header mode active", style = MaterialTheme.typography.labelSmall)
              }
            }
            OutlinedButton(onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
              Text("Upload Logo")
            }
          }

          Text("Logo Height Presets", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(32 to "Small 32", 44 to "Medium 44", 56 to "Large 56", 72 to "Hero 72").forEach { (px, lbl) ->
              FilterChip(
                selected = cfg.logoHeightDp == px,
                onClick = { cfg = cfg.copy(logoHeightDp = px) },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }

          Text("Logo Shape", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LogoShape.entries) { shape ->
              FilterChip(selected = cfg.logoShape == shape, onClick = { cfg = cfg.copy(logoShape = shape) }, label = { Text(shape.label) })
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Gold Logo Border", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = cfg.logoBorder, onCheckedChange = { cfg = cfg.copy(logoBorder = it) })
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Show Store Title Text beside Logo", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = cfg.showLogoTitle, onCheckedChange = { cfg = cfg.copy(showLogoTitle = it) })
          }
          val brandingScope = rememberCoroutineScope()
          var brandingSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
          InlineSaveFeedbackBanner(state = brandingSaveState, onDismiss = { brandingSaveState = SaveFeedbackState.Idle })
          Button(
            enabled = brandingSaveState !is SaveFeedbackState.Saving,
            onClick = {
              if (brandingSaveState is SaveFeedbackState.Saving) return@Button
              brandingScope.launch {
                brandingSaveState = SaveFeedbackState.Saving("Saving branding & syncing...")
                delay(180)
                onSaveConfig(cfg)
                brandingSaveState = SaveFeedbackState.Success("Store branding saved & synced live!")
                onShowMessage("Store branding saved!")
              }
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (brandingSaveState is SaveFeedbackState.Saving) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
              Spacer(Modifier.width(8.dp))
              Text("Saving...")
            } else {
              Text("Save Store Branding")
            }
          }
        }
      }
    }
  }
}

private val HERO_GIFT_PRESETS = listOf(
  Triple("Personalized Magic Photo Mugs", "Heat-reveal & ceramic mugs with your photo", "BEST SELLER"),
  Triple("3D Engraved Crystal & LED Lamps", "Romantic glowing lamps for couples", "COUPLE GIFT"),
  Triple("Royal Golden Luxury Hampers", "Curated chocolate, frame & keepsake hampers", "FESTIVE"),
  Triple("Vibrant Sublimation Tees & Cushions", "Full-HD fade-proof fabric printing", "NEW"),
  Triple("Same-Day Express Print Dispatch", "Fast courier across India with tracking", "EXPRESS"),
  Triple("Wedding & Anniversary Frames", "Handcrafted laser plaques & collages", "WEDDING"),
  Triple("Corporate Event Gift Combos", "Bulk custom pens, diaries & steel flasks", "BULK DEAL"),
  Triple("Kids Cartoon Water Bottles & Lamps", "Personalized school & birthday gifts", "KIDS"),
)

private val WELCOME_FESTIVAL_BADGE_PRESETS = listOf(
  "FESTIVE OFFER",
  "DIWALI SALE",
  "EID SPECIAL",
  "MEGA DEAL",
  "PUJA SPECIAL",
  "NEW ARRIVAL",
)

private val WELCOME_BG_COLOR_PRESETS = listOf(
  "#991B1B" to "Crimson",
  "#0F172A" to "Midnight",
  "#7C2D12" to "Terracotta",
  "#1E3A8A" to "Royal Blue",
  "#065F46" to "Emerald",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHomepageTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onSaveSections: (HomepageSectionsConfig) -> Unit,
  onSaveSeasonalEffectConfirmed: suspend (SeasonalEffectConfig) -> Pair<Boolean, String> = {
    true to "Season effect saved!"
  },
  onSaveBanner: (HeroBanner) -> Unit,
  onSaveBannerConfirmed: suspend (HeroBanner) -> Pair<Boolean, String> = { b ->
    onSaveBanner(b)
    true to "Hero banner \"${b.title}\" saved & synced!"
  },
  onDeleteBanner: (String) -> Unit,
  onDeleteBannerConfirmed: suspend (String) -> Pair<Boolean, String> = { id ->
    onDeleteBanner(id)
    true to "Hero banner deleted!"
  },
  onMoveBanner: (String, Int) -> Unit,
  onSaveWelcomeSlide: (WelcomeSlide) -> Unit,
  onDeleteWelcomeSlide: (String) -> Unit,
  onMoveWelcomeSlide: (String, Int) -> Unit,
  onOpenSplashPromoSettings: () -> Unit = {},
  onPersistMedia: (Uri) -> String,
  onUploadBannerMedia: suspend (Uri) -> Pair<String, String> = { uri -> onPersistMedia(uri) to "Uploaded Photo Ready ✓" },
  onShowMessage: (String) -> Unit,
) {
  val sections = database.shopConfig.homepageSections
  var state by remember(sections) { mutableStateOf(sections) }
  var heroSec by remember(sections) { mutableStateOf((sections.heroIntervalMs / 1000L).toString()) }
  var welcomeSec by remember(sections) { mutableStateOf((sections.welcomeSlideDurationMs / 1000.0).toString()) }

  val hpScope = rememberCoroutineScope()

  var editingBannerId by remember { mutableStateOf<String?>(null) }
  var editingBannerOrder by remember { mutableIntStateOf(0) }
  var bTitle by remember { mutableStateOf("") }
  var bSub by remember { mutableStateOf("") }
  var bBadge by remember { mutableStateOf("SPECIAL OFFER") }
  var bUrlInput by remember { mutableStateOf("") }
  var bUploadedMediaUri by remember { mutableStateOf("") }
  var bUploadedMediaLabel by remember { mutableStateOf("") }
  var bIsUploadingMedia by remember { mutableStateOf(false) }
  var bIsVideo by remember { mutableStateOf(false) }
  var bIsActive by remember { mutableStateOf(true) }
  var bLinkType by remember { mutableStateOf(BannerLinkType.CATEGORY) }
  var bLinkTarget by remember { mutableStateOf("all") }
  var bSelectedSellerId by remember { mutableStateOf("all") }
  var bannerPickerCatId by remember { mutableStateOf("all") }
  var sellerMenuExpanded by remember { mutableStateOf(false) }
  var bTitleError by remember { mutableStateOf("") }
  var bannerSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  var editingWsId by remember { mutableStateOf<String?>(null) }
  var editingWsOrder by remember { mutableIntStateOf(0) }
  var wsTitle by remember { mutableStateOf("") }
  var wsSub by remember { mutableStateOf("") }
  var wsBadge by remember { mutableStateOf("FESTIVE OFFER") }
  var wsCta by remember { mutableStateOf("Explore Offer") }
  var wsCategory by remember { mutableStateOf("") }
  var wsBgHex by remember { mutableStateOf("#991B1B") }
  var wsUri by remember { mutableStateOf("") }
  var wsPureImage by remember { mutableStateOf(false) }
  var wsEnabled by remember { mutableStateOf(true) }
  var showWelcomePreview by remember { mutableStateOf(false) }
  var homepageSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  val sellerOptions = remember(database.sellers, database.products) {
    val fromRegistry = database.sellers.map { s ->
      s.id to s.shopName.ifBlank { s.ownerName }.ifBlank { s.id }
    }
    val fromProducts = database.products
      .filter { it.sellerId.isNotBlank() }
      .map { p ->
        p.sellerId to p.sellerName.ifBlank { if (p.sellerId == "owner") database.shopConfig.shopName else p.sellerId }
      }
    (fromRegistry + fromProducts).distinctBy { it.first }
  }

  val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      hpScope.launch {
        bIsUploadingMedia = true
        bannerSaveState = SaveFeedbackState.Idle
        val (resolvedUri, statusLabel) = runCatching { onUploadBannerMedia(uri) }.getOrElse { "" to "" }
        bIsUploadingMedia = false
        if (resolvedUri.isNotBlank()) {
          if (resolvedUri.startsWith("data:")) {
            bUploadedMediaUri = resolvedUri
            bUploadedMediaLabel = statusLabel.ifBlank { "Uploaded Photo Ready ✓" }
            bUrlInput = ""
          } else {
            bUrlInput = resolvedUri
            bUploadedMediaUri = ""
            bUploadedMediaLabel = statusLabel.ifBlank { "Cloud Image URL Ready ✓" }
          }
        } else {
          bannerSaveState = SaveFeedbackState.Error("Could not process selected media. Try another photo or paste an HTTPS URL.")
        }
      }
    }
  }
  val wsPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) wsUri = onPersistMedia(uri)
  }

  val resetBannerForm = {
    editingBannerId = null
    editingBannerOrder = 0
    bTitle = ""
    bSub = ""
    bBadge = "SPECIAL OFFER"
    bUrlInput = ""
    bUploadedMediaUri = ""
    bUploadedMediaLabel = ""
    bIsUploadingMedia = false
    bIsVideo = false
    bIsActive = true
    bLinkType = BannerLinkType.CATEGORY
    bLinkTarget = "all"
    bSelectedSellerId = "all"
    bannerPickerCatId = "all"
    sellerMenuExpanded = false
    bTitleError = ""
  }

  val resetWsForm = {
    editingWsId = null
    editingWsOrder = 0
    wsTitle = ""
    wsSub = ""
    wsBadge = "FESTIVE OFFER"
    wsCta = "Explore Offer"
    wsCategory = ""
    wsBgHex = "#991B1B"
    wsUri = ""
    wsPureImage = false
    wsEnabled = true
  }

  Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      item {
        val sp = database.shopConfig.splashPromo
        Surface(
          color = Color(0xFFFEF2F2),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFF991B1B))
            Column(modifier = Modifier.weight(1f)) {
              Text("Splash Screen & Opening Promo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text(
                "Splash: ${if (sp.splashEnabled) "${sp.splashDurationMs / 1000.0}s" else "Off"} • Opening Ad: ${if (sp.openingPromoEnabled) "${sp.openingPromoDurationMs / 1000.0}s" else "Off"}",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF57534E),
              )
            }
            Button(
              onClick = onOpenSplashPromoSettings,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Text("Configure", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
      item {
        SeasonalEffectControlCard(
          shopConfig = database.shopConfig,
          onUploadCustomMedia = onUploadBannerMedia,
          onSaveSeasonalEffectConfirmed = onSaveSeasonalEffectConfirmed,
          onShowMessage = onShowMessage,
        )
      }
      item {
        val previewIntervalSec = (heroSec.toLongOrNull() ?: 4L).coerceIn(2L, 12L)
        val activeBannersCount = database.banners.count { it.isActive }
        val selectedProduct = remember(database.products, bLinkType, bLinkTarget) {
          if (bLinkType == BannerLinkType.PRODUCT) database.products.firstOrNull { it.id == bLinkTarget } else null
        }
        val selectedSellerDisplayName = remember(sellerOptions, bSelectedSellerId, selectedProduct) {
          when {
            selectedProduct != null && selectedProduct.sellerName.isNotBlank() -> selectedProduct.sellerName
            bSelectedSellerId != "all" -> sellerOptions.firstOrNull { it.first == bSelectedSellerId }?.second ?: bSelectedSellerId
            else -> ""
          }
        }
        val effectiveMediaUri = remember(bUrlInput, bUploadedMediaUri, selectedProduct) {
          bUrlInput.trim().ifBlank {
            bUploadedMediaUri.trim().ifBlank {
              selectedProduct?.imageUris?.firstOrNull().orEmpty()
            }
          }
        }
        val effectiveProductImg = selectedProduct?.imageUris?.firstOrNull()
          ?: selectedProduct?.imageResNames?.firstOrNull()
          ?: ""
        val draftBanner = remember(
          editingBannerId, bTitle, bSub, bBadge, bIsVideo, effectiveMediaUri,
          bLinkType, bLinkTarget, bIsActive, selectedProduct, selectedSellerDisplayName, editingBannerOrder,
        ) {
          HeroBanner(
            id = editingBannerId ?: "draft_preview",
            title = bTitle.trim().ifBlank { selectedProduct?.name ?: "Your Banner Title Preview" },
            subtitle = bSub.trim().ifBlank {
              selectedProduct?.let { "₹${it.price.toInt()} • ${it.discountPercent}% OFF" } ?: "Tap to explore offers"
            },
            badgeText = bBadge.trim(),
            mediaType = if (bIsVideo) BannerMediaType.VIDEO else BannerMediaType.IMAGE,
            imageResName = selectedProduct?.imageResNames?.firstOrNull().orEmpty().ifBlank { "img_hero_gifts" },
            mediaUri = effectiveMediaUri,
            linkType = bLinkType,
            linkTarget = bLinkTarget.trim(),
            sortOrder = editingBannerOrder,
            isActive = bIsActive,
            sellerId = selectedProduct?.sellerId ?: bSelectedSellerId.takeIf { it != "all" }.orEmpty(),
            sellerName = selectedSellerDisplayName,
            productId = selectedProduct?.id.orEmpty(),
            productTitle = selectedProduct?.name.orEmpty(),
            productPrice = selectedProduct?.price ?: 0.0,
            productImage = effectiveProductImg,
          )
        }

        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Hero Banners (${database.banners.size} total • $activeBannersCount live)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Saved active banners auto-sync to the Storefront Home Page", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(999.dp)) {
                  Text(
                    "● LIVE (${previewIntervalSec}s)",
                    color = Color(0xFF15803D),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
                if (editingBannerId != null) {
                  TextButton(onClick = resetBannerForm) { Text("Cancel Edit") }
                }
              }
            }

            if (activeBannersCount > 0) {
              Text("Live Storefront Slider Preview:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF475569))
              HeroBannerCarousel(
                banners = database.banners,
                intervalMs = previewIntervalSec * 1000L,
                pureDesignMode = state.pureDesignBannerMode,
                onBannerClick = { ban ->
                  val targetLabel =
                    when (ban.linkType) {
                      BannerLinkType.CATEGORY ->
                        database.categories.firstOrNull { it.id == ban.linkTarget }?.name ?: ban.linkTarget
                      BannerLinkType.PRODUCT ->
                        ban.productTitle.ifBlank {
                          database.products.firstOrNull { it.id == ban.productId.ifBlank { ban.linkTarget } }?.name ?: ban.linkTarget
                        }
                      else -> ban.linkTarget
                    }
                  onShowMessage("Live slider tap: ${ban.title} → ${ban.linkType.label} ($targetLabel)")
                },
                horizontalPadding = 0.dp,
                bannerHeight = 152.dp,
              )
            }

            Surface(
              color = Color(0xFFF8FAFC),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Draft Live Preview (Updates Instantly)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                  Surface(
                    color = if (bIsActive) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                    shape = RoundedCornerShape(999.dp),
                  ) {
                    Text(
                      if (bIsActive) "ACTIVE • WILL SHOW LIVE" else "HIDDEN DRAFT",
                      color = if (bIsActive) Color(0xFF15803D) else Color(0xFF64748B),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                  }
                }
                HeroBannerCardView(
                  banner = draftBanner,
                  pureDesignMode = state.pureDesignBannerMode,
                  bannerHeight = 165.dp,
                  modifier = Modifier.fillMaxWidth(),
                )
                val previewTargetSummary = when (bLinkType) {
                  BannerLinkType.PRODUCT ->
                    if (selectedProduct != null) {
                      val sName = selectedSellerDisplayName.ifBlank { "Store" }
                      "Target: ${selectedProduct.name} • Seller: $sName • ₹${selectedProduct.price.toInt()}"
                    } else "Target: Select a Seller & Product below"
                  BannerLinkType.CATEGORY ->
                    "Target Category: ${database.categories.firstOrNull { it.id == bLinkTarget }?.name ?: "All Gifts"}"
                  BannerLinkType.WHATSAPP -> "Target: WhatsApp (${bLinkTarget.ifBlank { database.shopConfig.whatsapp }})"
                  BannerLinkType.URL -> "Target URL: ${bLinkTarget.ifBlank { "Not set" }}"
                }
                Text(previewTargetSummary, style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }

            Text("8 Quick Gift Banner Presets:", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(HERO_GIFT_PRESETS) { (t, s, b) ->
                AssistChip(
                  onClick = { bTitle = t; bSub = s; bBadge = b; bTitleError = "" },
                  label = { Text(t.take(22), style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            OutlinedTextField(
              value = bTitle,
              onValueChange = { bTitle = it; bTitleError = "" },
              label = { Text("Banner Title *") },
              isError = bTitleError.isNotBlank(),
              supportingText = if (bTitleError.isNotBlank()) ({ Text(bTitleError, color = Color(0xFFDC2626)) }) else null,
              modifier = Modifier.fillMaxWidth(),
              singleLine = true,
            )
            OutlinedTextField(
              value = bSub,
              onValueChange = { bSub = it },
              label = { Text("Banner Subtitle (e.g., ₹549 • 45% OFF)") },
              modifier = Modifier.fillMaxWidth(),
              singleLine = true,
            )
            OutlinedTextField(
              value = bBadge,
              onValueChange = { bBadge = it },
              label = { Text("Badge Text (e.g., SPECIAL OFFER)") },
              modifier = Modifier.fillMaxWidth(),
              singleLine = true,
            )

            Text("Tap Action Target Type:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(BannerLinkType.entries) { lt ->
                FilterChip(
                  selected = bLinkType == lt,
                  onClick = {
                    bLinkType = lt
                    when (lt) {
                      BannerLinkType.CATEGORY -> {
                        if (database.categories.none { it.id == bLinkTarget }) {
                          bLinkTarget = "all"
                        }
                        bannerPickerCatId = bLinkTarget.ifBlank { "all" }
                      }
                      BannerLinkType.PRODUCT -> {
                        val matchingProds = database.products.filter { prod ->
                          (bSelectedSellerId == "all" || prod.sellerId == bSelectedSellerId) &&
                            (bannerPickerCatId == "all" || prod.categoryId == bannerPickerCatId)
                        }
                        if (matchingProds.none { it.id == bLinkTarget }) {
                          bLinkTarget = matchingProds.firstOrNull()?.id.orEmpty()
                        }
                      }
                      BannerLinkType.WHATSAPP -> {
                        bLinkTarget = database.shopConfig.whatsapp
                      }
                      BannerLinkType.URL -> {
                        if (!bLinkTarget.startsWith("http")) bLinkTarget = "https://"
                      }
                    }
                  },
                  label = { Text(lt.label, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            when (bLinkType) {
              BannerLinkType.CATEGORY -> {
                Text("Select Category (tap any product below to link directly):", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
                    val isSel = bLinkTarget == cat.id
                    Surface(
                      color = if (isSel) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                      shape = RoundedCornerShape(10.dp),
                      border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) Color(0xFF991B1B) else Color(0xFFE2E8F0)),
                      modifier = Modifier.clickable {
                        bLinkTarget = cat.id
                        bannerPickerCatId = cat.id
                      },
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        GiftMediaImage(cat.imageUri, cat.imageResName, cat.name, Modifier.size(22.dp).clip(CircleShape))
                        Text(
                          cat.name,
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        )
                      }
                    }
                  }
                }
                val catProducts = remember(database.products, bLinkTarget) {
                  val active = database.products.filter { it.isLivePublicly() }
                  if (bLinkTarget == "all" || bLinkTarget.isBlank()) active.take(10)
                  else active.filter { it.categoryId == bLinkTarget }
                }
                if (catProducts.isNotEmpty()) {
                  Text(
                    "Products in selected category (${catProducts.size}) — tap one to link Product directly:",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF475569),
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(catProducts, key = { it.id }) { prod ->
                      Surface(
                        color = Color(0xFFFAFAF9),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
                        modifier = Modifier.width(126.dp).clickable {
                          bLinkType = BannerLinkType.PRODUCT
                          bSelectedSellerId = prod.sellerId.ifBlank { "all" }
                          bannerPickerCatId = prod.categoryId
                          bLinkTarget = prod.id
                          if (bTitle.isBlank()) bTitle = prod.name
                          if (bSub.isBlank()) bSub = "₹${prod.price.toInt()} • ${prod.discountPercent}% OFF"
                        },
                      ) {
                        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                          GiftMediaImage(prod.imageUris.firstOrNull(), prod.imageResNames.firstOrNull(), prod.name, Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(8.dp)))
                          Text(prod.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                          Text("${prod.sellerName.ifBlank { prod.sellerId }} • ₹${prod.price.toInt()}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF991B1B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                      }
                    }
                  }
                }
              }
              BannerLinkType.PRODUCT -> {
                Text("1. Select Seller:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                val selectedSellerNameLabel = remember(sellerOptions, bSelectedSellerId, database.products) {
                  if (bSelectedSellerId == "all") "All Sellers (${database.products.size} products)"
                  else {
                    val label = sellerOptions.firstOrNull { it.first == bSelectedSellerId }?.second ?: bSelectedSellerId
                    val count = database.products.count { it.sellerId == bSelectedSellerId }
                    "$label ($count products)"
                  }
                }
                ExposedDropdownMenuBox(
                  expanded = sellerMenuExpanded,
                  onExpandedChange = { sellerMenuExpanded = !sellerMenuExpanded },
                ) {
                  OutlinedTextField(
                    value = selectedSellerNameLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Seller Account") },
                    leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sellerMenuExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    singleLine = true,
                  )
                  ExposedDropdownMenu(
                    expanded = sellerMenuExpanded,
                    onDismissRequest = { sellerMenuExpanded = false },
                  ) {
                    DropdownMenuItem(
                      text = { Text("All Sellers (${database.products.size})") },
                      onClick = {
                        bSelectedSellerId = "all"
                        sellerMenuExpanded = false
                      },
                    )
                    sellerOptions.forEach { (sid, sLabel) ->
                      val count = database.products.count { it.sellerId == sid }
                      DropdownMenuItem(
                        text = { Text("$sLabel ($count)") },
                        onClick = {
                          bSelectedSellerId = sid
                          sellerMenuExpanded = false
                          val sellerProds = database.products.filter {
                            it.sellerId == sid && (bannerPickerCatId == "all" || it.categoryId == bannerPickerCatId)
                          }
                          if (sellerProds.none { it.id == bLinkTarget }) {
                            val first = sellerProds.firstOrNull() ?: database.products.firstOrNull { it.sellerId == sid }
                            if (first != null) {
                              bannerPickerCatId = "all"
                              bLinkTarget = first.id
                            } else {
                              bLinkTarget = ""
                            }
                          }
                        },
                      )
                    }
                  }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  item {
                    FilterChip(
                      selected = bSelectedSellerId == "all",
                      onClick = { bSelectedSellerId = "all" },
                      label = { Text("All Sellers", style = MaterialTheme.typography.labelSmall) },
                    )
                  }
                  items(sellerOptions, key = { it.first }) { (sid, sLabel) ->
                    val count = database.products.count { it.sellerId == sid }
                    FilterChip(
                      selected = bSelectedSellerId == sid,
                      onClick = {
                        bSelectedSellerId = sid
                        val sellerProds = database.products.filter { it.sellerId == sid }
                        if (sellerProds.none { it.id == bLinkTarget }) {
                          bLinkTarget = sellerProds.firstOrNull()?.id.orEmpty()
                        }
                      },
                      label = { Text("$sLabel ($count)", style = MaterialTheme.typography.labelSmall) },
                    )
                  }
                }

                Text("2. Filter by Category (Optional):", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
                    FilterChip(
                      selected = bannerPickerCatId == cat.id,
                      onClick = { bannerPickerCatId = cat.id },
                      label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                    )
                  }
                }

                val filteredProducts = remember(database.products, bSelectedSellerId, bannerPickerCatId) {
                  database.products
                    .filter { prod ->
                      val matchesSeller = bSelectedSellerId == "all" || prod.sellerId == bSelectedSellerId
                      val matchesCat = bannerPickerCatId == "all" || prod.categoryId == bannerPickerCatId
                      matchesSeller && matchesCat
                    }
                    .sortedWith(compareByDescending<Product> { it.isLivePublicly() }.thenByDescending { it.createdAt })
                }

                Text("3. Select Seller's Product (${filteredProducts.size}):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                if (filteredProducts.isEmpty()) {
                  Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFFCD34D))) {
                    Text(
                      "No products found for this Seller / Category filter. Switch Category to \"All\" or pick another Seller.",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF92400E),
                      modifier = Modifier.fillMaxWidth().padding(10.dp),
                    )
                  }
                } else {
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filteredProducts, key = { it.id }) { prod ->
                      val isSel = bLinkTarget == prod.id
                      val statusLabel = when {
                        prod.approvalStatus == ProductApprovalStatus.PENDING_REVIEW -> "Pending"
                        prod.approvalStatus == ProductApprovalStatus.REJECTED -> "Rejected"
                        !prod.isEnabled || prod.stock <= 0 -> "Stock Out"
                        else -> "Live"
                      }
                      val statusBg = when (statusLabel) {
                        "Live" -> Color(0xFFDCFCE7)
                        "Pending" -> Color(0xFFFEF3C7)
                        else -> Color(0xFFFEE2E2)
                      }
                      val statusFg = when (statusLabel) {
                        "Live" -> Color(0xFF15803D)
                        "Pending" -> Color(0xFFB45309)
                        else -> Color(0xFFB91C1C)
                      }
                      Surface(
                        color = if (isSel) Color(0xFFFEF2F2) else Color(0xFFFAFAF9),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) Color(0xFF991B1B) else Color(0xFFE7E5E4)),
                        modifier = Modifier.width(142.dp).clickable {
                          bLinkTarget = prod.id
                          if (prod.sellerId.isNotBlank()) bSelectedSellerId = prod.sellerId
                          if (bTitle.isBlank()) {
                            bTitle = prod.name
                            bTitleError = ""
                          }
                          if (bSub.isBlank()) {
                            bSub = if (prod.discountPercent > 0) "Only ₹${prod.price.toInt()} • ${prod.discountPercent}% OFF" else "Only ₹${prod.price.toInt()}"
                          }
                        },
                      ) {
                        Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                          Box {
                            GiftMediaImage(
                              prod.imageUris.firstOrNull(),
                              prod.imageResNames.firstOrNull(),
                              prod.name,
                              Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(8.dp)),
                            )
                            Surface(
                              color = statusBg,
                              shape = RoundedCornerShape(6.dp),
                              modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                            ) {
                              Text(
                                statusLabel,
                                color = statusFg,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                              )
                            }
                          }
                          Text(prod.name, style = MaterialTheme.typography.labelSmall, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                          Text(prod.sellerName.ifBlank { prod.sellerId }, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                          Text("₹${prod.price.toInt()}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF991B1B), fontWeight = FontWeight.Bold)
                        }
                      }
                    }
                  }
                }
                if (selectedProduct != null) {
                  Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFF86EFAC))) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          "Linked: ${selectedProduct.name} (₹${selectedProduct.price.toInt()})",
                          style = MaterialTheme.typography.labelSmall,
                          color = Color(0xFF15803D),
                          fontWeight = FontWeight.Bold,
                        )
                        Text(
                          "Seller: ${selectedProduct.sellerName.ifBlank { selectedProduct.sellerId }} • Uses product photo automatically if no custom banner photo is set",
                          style = MaterialTheme.typography.labelSmall,
                          color = Color(0xFF166534),
                        )
                      }
                      AssistChip(
                        onClick = {
                          bTitle = selectedProduct.name
                          bSub = if (selectedProduct.discountPercent > 0) "Only ₹${selectedProduct.price.toInt()} • ${selectedProduct.discountPercent}% OFF" else "Only ₹${selectedProduct.price.toInt()}"
                          bTitleError = ""
                        },
                        label = { Text("Fill Title", style = MaterialTheme.typography.labelSmall) },
                      )
                    }
                  }
                }
              }
              BannerLinkType.URL, BannerLinkType.WHATSAPP -> {
                OutlinedTextField(
                  value = bLinkTarget,
                  onValueChange = { bLinkTarget = it },
                  label = { Text(if (bLinkType == BannerLinkType.URL) "Destination URL (https://...)" else "WhatsApp Number or Inquiry Tag") },
                  modifier = Modifier.fillMaxWidth(),
                  singleLine = true,
                )
              }
            }

            OutlinedTextField(
              value = bUrlInput,
              onValueChange = {
                bUrlInput = it
                if (it.isNotBlank() && bUploadedMediaUri.isNotBlank()) {
                  bUploadedMediaUri = ""
                  bUploadedMediaLabel = ""
                }
              },
              label = { Text("Clean Banner Image/Video URL (https://..., optional)") },
              placeholder = { Text("https://example.com/banner.jpg (or upload below)") },
              modifier = Modifier.fillMaxWidth(),
              singleLine = true,
            )

            if (bUploadedMediaUri.isNotBlank() || bUrlInput.startsWith("http")) {
              val previewMedia = bUploadedMediaUri.ifBlank { bUrlInput }
              Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  GiftMediaImage(
                    imageUri = previewMedia,
                    imageResName = "img_hero_gifts",
                    contentDescription = "Selected Banner Media",
                    modifier = Modifier.size(width = 64.dp, height = 42.dp).clip(RoundedCornerShape(8.dp)),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      bUploadedMediaLabel.ifBlank { if (bUrlInput.startsWith("http")) "HTTPS Media URL Ready ✓" else "Banner Media Ready ✓" },
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = Color(0xFF15803D),
                    )
                    Text(
                      if (bUploadedMediaUri.isNotBlank()) "Optimized photo ready (hidden base64, won't clutter URL box)" else bUrlInput,
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF64748B),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  TextButton(onClick = {
                    bUploadedMediaUri = ""
                    bUploadedMediaLabel = ""
                    bUrlInput = ""
                  }) {
                    Text("Clear", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Active / Show Live on Home Page", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("Turn off to keep banner saved as hidden draft", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
              }
              Switch(checked = bIsActive, onCheckedChange = { bIsActive = it })
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(selected = bIsVideo, onClick = { bIsVideo = !bIsVideo }, label = { Text("Video") })
              OutlinedButton(
                enabled = !bIsUploadingMedia,
                onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
              ) {
                if (bIsUploadingMedia) {
                  CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                  Spacer(Modifier.width(6.dp))
                  Text("Processing...")
                } else {
                  Text(if (bUploadedMediaUri.isBlank() && bUrlInput.isBlank()) "Pick Image/Video" else "Change Media")
                }
              }
              Button(
                enabled = bannerSaveState !is SaveFeedbackState.Saving && !bIsUploadingMedia,
                onClick = {
                  if (!activeAdmin.hasPerm(AdminPermissions.BANNERS_MANAGE)) {
                    bannerSaveState = SaveFeedbackState.Error("You do not have permission (banners:manage) to save banners.")
                    return@Button
                  }
                  if (bLinkType == BannerLinkType.PRODUCT && selectedProduct == null) {
                    bannerSaveState = SaveFeedbackState.Error("Please select a Seller and Product for this Product banner.")
                    return@Button
                  }
                  val isEdit = editingBannerId != null
                  val titleCopy = bTitle.trim().ifBlank { selectedProduct?.name ?: "Hero Banner" }
                  val chosenMedia = bUrlInput.trim().ifBlank { bUploadedMediaUri.trim() }.ifBlank {
                    selectedProduct?.imageUris?.firstOrNull().orEmpty()
                  }
                  val bannerToSave = HeroBanner(
                    id = editingBannerId ?: "ban_${System.currentTimeMillis()}",
                    title = titleCopy,
                    subtitle = bSub.trim(),
                    badgeText = bBadge.trim(),
                    mediaType = if (bIsVideo) BannerMediaType.VIDEO else BannerMediaType.IMAGE,
                    imageResName = selectedProduct?.imageResNames?.firstOrNull().orEmpty().ifBlank { "img_hero_gifts" },
                    mediaUri = chosenMedia,
                    linkType = bLinkType,
                    linkTarget = if (bLinkType == BannerLinkType.PRODUCT && selectedProduct != null) selectedProduct.id else bLinkTarget.trim(),
                    sortOrder = if (isEdit) editingBannerOrder else database.banners.size,
                    isActive = bIsActive,
                    sellerId = selectedProduct?.sellerId ?: bSelectedSellerId.takeIf { it != "all" }.orEmpty(),
                    sellerName = selectedProduct?.sellerName ?: selectedSellerDisplayName,
                    productId = selectedProduct?.id.orEmpty(),
                    productTitle = selectedProduct?.name.orEmpty(),
                    productPrice = selectedProduct?.price ?: 0.0,
                    productImage = selectedProduct?.imageUris?.firstOrNull().orEmpty()
                      .ifBlank { selectedProduct?.imageResNames?.firstOrNull().orEmpty() },
                    updatedAt = System.currentTimeMillis(),
                  )
                  hpScope.launch {
                    bannerSaveState = SaveFeedbackState.Saving("Saving \"$titleCopy\" & syncing to Home Page...")
                    val (ok, msg) = onSaveBannerConfirmed(bannerToSave)
                    if (ok) {
                      resetBannerForm()
                      bannerSaveState = SaveFeedbackState.Success(msg)
                      onShowMessage(msg)
                    } else {
                      bannerSaveState = SaveFeedbackState.Error(msg)
                      onShowMessage(msg)
                    }
                  }
                },
                modifier = Modifier.weight(1f),
              ) {
                if (bannerSaveState is SaveFeedbackState.Saving) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                  Spacer(Modifier.width(6.dp))
                  Text("Saving...")
                } else {
                  Text(if (editingBannerId == null) "Add Banner" else "Update Banner")
                }
              }
            }
            InlineSaveFeedbackBanner(state = bannerSaveState, onDismiss = { bannerSaveState = SaveFeedbackState.Idle })

            HorizontalDivider()
            database.banners.sortedBy { it.sortOrder }.forEach { ban ->
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                GiftMediaImage(
                  imageUri = ban.mediaUri.ifBlank { ban.productImage.takeIf { it.startsWith("http") || it.startsWith("data:") || it.startsWith("file:") || it.startsWith("content:") }.orEmpty() },
                  imageResName = ban.imageResName.ifBlank { "img_hero_gifts" },
                  contentDescription = ban.title,
                  modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(ban.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  val targetText = when {
                    ban.linkType == BannerLinkType.PRODUCT && ban.productTitle.isNotBlank() ->
                      if (ban.sellerName.isNotBlank()) "${ban.productTitle} (${ban.sellerName})" else ban.productTitle
                    else -> "${ban.linkType.label}: ${ban.linkTarget}"
                  }
                  Text(
                    "${if (ban.isActive) "● Live" else "○ Hidden"} • $targetText",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ban.isActive) Color(0xFF15803D) else Color(0xFF78716C),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Switch(
                  checked = ban.isActive,
                  enabled = bannerSaveState !is SaveFeedbackState.Saving,
                  onCheckedChange = { nextActive ->
                    hpScope.launch {
                      bannerSaveState = SaveFeedbackState.Saving(
                        if (nextActive) "Enabling \"${ban.title}\"..." else "Disabling \"${ban.title}\"..."
                      )
                      val (ok, msg) = onSaveBannerConfirmed(ban.copy(isActive = nextActive, updatedAt = System.currentTimeMillis()))
                      bannerSaveState = if (ok) {
                        SaveFeedbackState.Success(
                          if (nextActive) "\"${ban.title}\" enabled & live!" else "\"${ban.title}\" disabled & synced!"
                        )
                      } else {
                        SaveFeedbackState.Error(msg)
                      }
                      if (!ok) onShowMessage(msg)
                    }
                  },
                )
                IconButton(onClick = {
                  editingBannerId = ban.id
                  editingBannerOrder = ban.sortOrder
                  bTitle = ban.title
                  bSub = ban.subtitle
                  bBadge = ban.badgeText
                  if (ban.mediaUri.startsWith("data:")) {
                    bUploadedMediaUri = ban.mediaUri
                    bUploadedMediaLabel = "Saved Photo Ready ✓"
                    bUrlInput = ""
                  } else {
                    bUrlInput = ban.mediaUri
                    bUploadedMediaUri = ""
                    bUploadedMediaLabel = if (ban.mediaUri.startsWith("http")) "Saved Cloud URL ✓" else ""
                  }
                  bIsVideo = ban.mediaType == BannerMediaType.VIDEO
                  bIsActive = ban.isActive
                  bLinkType = ban.linkType
                  bLinkTarget = ban.productId.ifBlank { ban.linkTarget }
                  val matchedProd = database.products.firstOrNull { it.id == bLinkTarget }
                  bSelectedSellerId = ban.sellerId.ifBlank { matchedProd?.sellerId ?: "all" }
                  bannerPickerCatId = matchedProd?.categoryId ?: "all"
                  bTitleError = ""
                  bannerSaveState = SaveFeedbackState.Idle
                }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit Banner") }
                IconButton(onClick = { onMoveBanner(ban.id, -1) }) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move Banner Up") }
                IconButton(onClick = { onMoveBanner(ban.id, 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move Banner Down") }
                IconButton(
                  enabled = bannerSaveState !is SaveFeedbackState.Saving,
                  onClick = {
                    hpScope.launch {
                      bannerSaveState = SaveFeedbackState.Saving("Deleting \"${ban.title}\" from Firestore...")
                      val (ok, msg) = onDeleteBannerConfirmed(ban.id)
                      if (ok) {
                        if (editingBannerId == ban.id) resetBannerForm()
                        bannerSaveState = SaveFeedbackState.Success(msg)
                        onShowMessage(msg)
                      } else {
                        bannerSaveState = SaveFeedbackState.Error(msg)
                        onShowMessage(msg)
                      }
                    }
                  },
                ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Banner", tint = Color(0xFFDC2626)) }
              }
            }
          }
        }
      }

      item {
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Welcome & Festival Full-Screen Banners (${database.welcomeSlides.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Shown right when customers open the app. Syncs live to all devices.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
              }
              Row {
                if (editingWsId != null) {
                  TextButton(onClick = resetWsForm) { Text("Cancel") }
                }
                TextButton(onClick = { showWelcomePreview = true }) { Text("Live Preview") }
              }
            }

            Text("Festival Badge Presets:", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(WELCOME_FESTIVAL_BADGE_PRESETS) { preset ->
                FilterChip(
                  selected = wsBadge.equals(preset, ignoreCase = true),
                  onClick = { wsBadge = preset },
                  label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            OutlinedTextField(value = wsTitle, onValueChange = { wsTitle = it }, label = { Text("Festival / Welcome Banner Title") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = wsSub, onValueChange = { wsSub = it }, label = { Text("Offer / Subtitle Text") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = wsBadge, onValueChange = { wsBadge = it }, label = { Text("Top Badge") }, modifier = Modifier.weight(1f), singleLine = true)
              OutlinedTextField(value = wsCta, onValueChange = { wsCta = it }, label = { Text("Button Label") }, modifier = Modifier.weight(1f), singleLine = true)
            }

            Text("Target Category on Banner Tap (Optional):", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                FilterChip(selected = wsCategory.isBlank(), onClick = { wsCategory = "" }, label = { Text("Home / None", style = MaterialTheme.typography.labelSmall) })
              }
              items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
                FilterChip(
                  selected = wsCategory == cat.id,
                  onClick = { wsCategory = cat.id },
                  label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            Text("Background Color Theme:", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(WELCOME_BG_COLOR_PRESETS) { (hex, name) ->
                FilterChip(
                  selected = wsBgHex.equals(hex, ignoreCase = true),
                  onClick = { wsBgHex = hex },
                  leadingIcon = {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(parseHexColor(hex)).border(1.dp, Color.White, CircleShape))
                  },
                  label = { Text(name, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(value = wsUri, onValueChange = { wsUri = it }, label = { Text("Poster / Photo URL (or Pick Gallery)") }, modifier = Modifier.weight(1f), singleLine = true)
              OutlinedButton(onClick = { wsPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(if (wsUri.isBlank()) "Pick Photo" else "Photo ✓")
              }
            }

            if (wsUri.isNotBlank()) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GiftMediaImage(
                  imageUri = wsUri,
                  imageResName = "img_hero_gifts",
                  contentDescription = "Welcome Banner Preview",
                  modifier = Modifier.size(width = 72.dp, height = 96.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Color(0xFFE7E5E4), RoundedCornerShape(10.dp)),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text("Full-screen welcome photo ready", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                  TextButton(onClick = { wsUri = "" }, contentPadding = PaddingValues(0.dp)) {
                    Text("Remove Custom Photo", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Full-Screen Poster Mode (Hide Text Overlay)", style = MaterialTheme.typography.bodyMedium)
                Text("Enable if your uploaded banner image already has text/offer artwork", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
              }
              Switch(checked = wsPureImage, onCheckedChange = { wsPureImage = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Show This Welcome Banner", style = MaterialTheme.typography.bodyMedium)
              Switch(checked = wsEnabled, onCheckedChange = { wsEnabled = it })
            }

            Button(
              onClick = {
                if (wsTitle.isBlank() && wsUri.isBlank()) {
                  homepageSaveState = SaveFeedbackState.Error("Enter a banner title or pick a full-screen poster image.")
                  onShowMessage("Enter a banner title or pick a full-screen poster image.")
                } else {
                  val isEdit = editingWsId != null
                  onSaveWelcomeSlide(
                    WelcomeSlide(
                      id = editingWsId ?: "ws_${System.currentTimeMillis()}",
                      title = wsTitle.trim().ifBlank { "Festival Offer" },
                      subtitle = wsSub.trim(),
                      badge = wsBadge.trim().ifBlank { "FEATURED" },
                      imageResName = "img_hero_gifts",
                      imageUri = wsUri.trim(),
                      bgHex = wsBgHex,
                      isEnabled = wsEnabled,
                      pureImageMode = wsPureImage,
                      ctaText = wsCta.trim(),
                      targetCategoryId = wsCategory.trim(),
                      sortOrder = if (isEdit) editingWsOrder else database.welcomeSlides.size,
                    )
                  )
                  resetWsForm()
                  homepageSaveState = SaveFeedbackState.Success(
                    if (isEdit) "Welcome banner updated & synced!" else "Welcome banner added & synced!",
                  )
                  onShowMessage(if (isEdit) "Welcome banner updated & synced!" else "Welcome banner added & synced!")
                }
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(if (editingWsId == null) "Add Welcome / Festival Banner" else "Update Welcome / Festival Banner")
            }
            InlineSaveFeedbackBanner(state = homepageSaveState, onDismiss = { homepageSaveState = SaveFeedbackState.Idle })

            HorizontalDivider()
            database.welcomeSlides.sortedBy { it.sortOrder }.forEach { ws ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                GiftMediaImage(
                  imageUri = ws.imageUri,
                  imageResName = ws.imageResName.ifBlank { "img_hero_gifts" },
                  contentDescription = ws.title,
                  modifier = Modifier.size(width = 44.dp, height = 58.dp).clip(RoundedCornerShape(8.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(ws.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(
                    buildString {
                      append(ws.badge.ifBlank { "WELCOME" })
                      if (ws.pureImageMode) append(" • Poster")
                      append(if (ws.isEnabled) " • Active" else " • Hidden")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ws.isEnabled) Color(0xFF15803D) else Color(0xFF78716C),
                  )
                }
                Switch(
                  checked = ws.isEnabled,
                  onCheckedChange = { enabled -> onSaveWelcomeSlide(ws.copy(isEnabled = enabled)) },
                )
                IconButton(onClick = {
                  editingWsId = ws.id
                  editingWsOrder = ws.sortOrder
                  wsTitle = ws.title
                  wsSub = ws.subtitle
                  wsBadge = ws.badge
                  wsCta = ws.ctaText
                  wsCategory = ws.targetCategoryId
                  wsBgHex = ws.bgHex
                  wsUri = ws.imageUri
                  wsPureImage = ws.pureImageMode
                  wsEnabled = ws.isEnabled
                }, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.Edit, contentDescription = "Edit Welcome Banner", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = { onMoveWelcomeSlide(ws.id, -1) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move Up", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = { onMoveWelcomeSlide(ws.id, 1) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move Down", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = { onDeleteWelcomeSlide(ws.id) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp)) }
              }
            }
          }
        }
      }

      item {
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Homepage Section Visibility Toggles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val toggles = listOf(
              Triple("Hero Banner Carousel", state.showHeroBanner) { v: Boolean -> state = state.copy(showHeroBanner = v) },
              Triple("Categories Section", state.showCategoriesSection) { v: Boolean -> state = state.copy(showCategoriesSection = v) },
              Triple("Featured Products", state.showFeaturedProducts) { v: Boolean -> state = state.copy(showFeaturedProducts = v) },
              Triple("New Arrivals", state.showNewArrivals) { v: Boolean -> state = state.copy(showNewArrivals = v) },
              Triple("Best Sellers", state.showBestSellers) { v: Boolean -> state = state.copy(showBestSellers = v) },
              Triple("Trust Badges Strip", state.showTrustBadges) { v: Boolean -> state = state.copy(showTrustBadges = v) },
              Triple("Best Deals Section", state.showBestDeals) { v: Boolean -> state = state.copy(showBestDeals = v) },
              Triple("Dual Promo Cards", state.showDualPromo) { v: Boolean -> state = state.copy(showDualPromo = v) },
              Triple("Top Categories Grid", state.showTopCategories) { v: Boolean -> state = state.copy(showTopCategories = v) },
              Triple("Featured Discount Banner", state.showFeaturedDiscount) { v: Boolean -> state = state.copy(showFeaturedDiscount = v) },
              Triple("Owner Badge on Home", state.showOwnerBadge) { v: Boolean -> state = state.copy(showOwnerBadge = v) },
              Triple("Customer Reviews", state.showReviewsSection) { v: Boolean -> state = state.copy(showReviewsSection = v) },
              Triple("Welcome Full-Screen Intro", state.showWelcomeIntro) { v: Boolean -> state = state.copy(showWelcomeIntro = v) },
              Triple("Pure Design Banner Mode (No Overlay)", state.pureDesignBannerMode) { v: Boolean -> state = state.copy(pureDesignBannerMode = v) },
            )
            toggles.forEach { (label, checked, onChange) ->
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = checked, onCheckedChange = onChange)
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = heroSec, onValueChange = { heroSec = it }, label = { Text("Hero Interval (sec)") }, modifier = Modifier.weight(1f))
              OutlinedTextField(value = welcomeSec, onValueChange = { welcomeSec = it }, label = { Text("Welcome Slide (sec)") }, modifier = Modifier.weight(1f))
            }
            InlineSaveFeedbackBanner(state = homepageSaveState, onDismiss = { homepageSaveState = SaveFeedbackState.Idle })
            Button(
              enabled = homepageSaveState !is SaveFeedbackState.Saving,
              onClick = {
                if (homepageSaveState is SaveFeedbackState.Saving) return@Button
                hpScope.launch {
                  homepageSaveState = SaveFeedbackState.Saving("Saving homepage configuration...")
                  delay(180)
                  onSaveSections(
                    state.copy(
                      heroIntervalMs = ((heroSec.toLongOrNull() ?: 4L) * 1000L).coerceIn(2000L, 12000L),
                      welcomeSlideDurationMs = (((welcomeSec.toDoubleOrNull() ?: 2.5) * 1000.0).toLong()).coerceIn(1200L, 8000L),
                    )
                  )
                  homepageSaveState = SaveFeedbackState.Success("Homepage configuration saved & synced live!")
                  onShowMessage("Homepage configuration saved!")
                }
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              if (homepageSaveState is SaveFeedbackState.Saving) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Saving...")
              } else {
                Text("Save Homepage Configuration")
              }
            }
          }
        }
      }
    }

    WelcomeFullScreenIntro(
      visible = showWelcomePreview,
      slides = database.welcomeSlides,
      slideDurationMs = state.welcomeSlideDurationMs,
      shopConfig = database.shopConfig,
      onDismiss = { showWelcomePreview = false },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeasonalEffectControlCard(
  shopConfig: ShopConfig,
  onUploadCustomMedia: suspend (Uri) -> Pair<String, String>,
  onSaveSeasonalEffectConfirmed: suspend (SeasonalEffectConfig) -> Pair<Boolean, String>,
  onShowMessage: (String) -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val scope = rememberCoroutineScope()
  val remote = shopConfig.seasonalEffect
  var draftOccasionId by remember(remote) { mutableStateOf(remote.resolvedOccasion().id) }
  var draftCustomUrl by remember(remote) { mutableStateOf(remote.customMediaUrl) }
  var draftCustomType by remember(remote) { mutableStateOf(remote.customMediaType) }
  var draftOpacityScale by remember(remote) { mutableIntStateOf(remote.opacityScale.coerceIn(0, 1000)) }
  var draftHeader by remember(remote) { mutableStateOf(remote.applyToHeader) }
  var draftCategoryStrip by remember(remote) { mutableStateOf(remote.applyToCategoryStrip) }
  var isUploadingCustom by remember { mutableStateOf(false) }
  var saveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  val customMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        isUploadingCustom = true
        saveState = SaveFeedbackState.Idle
        val (resolved, _) = runCatching { onUploadCustomMedia(uri) }.getOrElse { "" to "" }
        isUploadingCustom = false
        if (resolved.isNotBlank()) {
          draftCustomUrl = resolved
          draftOccasionId = StoreOccasion.CUSTOM.id
        } else {
          saveState = SaveFeedbackState.Error("Could not process custom media. Paste an HTTPS Lottie/MP4/GIF URL instead.")
        }
      }
    }
  }

  val draftConfig = remember(draftOccasionId, draftCustomUrl, draftCustomType, draftOpacityScale, draftHeader, draftCategoryStrip) {
    SeasonalEffectConfig(
      occasionId = draftOccasionId,
      customMediaUrl = draftCustomUrl.trim(),
      customMediaType = draftCustomType,
      overlayOpacity = draftOpacityScale / 1000f,
      applyToHeader = draftHeader,
      applyToCategoryStrip = draftCategoryStrip,
    )
  }
  val selectedOccasion = draftConfig.resolvedOccasion()

  Surface(
    color = Color.White,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Season & Occasion Header Effects", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text(
            "Instant live background effect behind Store Header, Search Bar & Categories",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF57534E),
          )
        }
        Surface(
          color = if (selectedOccasion == StoreOccasion.NONE) Color(0xFFF1F5F9) else Color(0xFFDCFCE7),
          shape = RoundedCornerShape(999.dp),
        ) {
          Text(
            text = selectedOccasion.id,
            color = if (selectedOccasion == StoreOccasion.NONE) Color(0xFF475569) else Color(0xFF15803D),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      // Live Non-Blocking Header Preview
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(brand.unifiedHeaderHeroBrush),
      ) {
        if (draftHeader && selectedOccasion != StoreOccasion.NONE) {
          SeasonalHeaderOverlay(
            effect = draftConfig,
            modifier = Modifier.matchParentSize(),
            isLightSurface = false,
            allowVideoPlayback = true,
            blendToWhiteAtBottom = true,
            edgeFeatherTop = true,
            edgeFeatherBottom = true,
          )
        }
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              shopConfig.shopName,
              color = brand.headerTitleColor,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              "PREVIEW • ${selectedOccasion.displayName}",
              color = brand.headerSubtitleColor,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
            )
          }
          Surface(color = brand.searchBarBg, shape = RoundedCornerShape(999.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.Search, contentDescription = null, tint = brand.primary, modifier = Modifier.size(16.dp))
              Text(
                "Search bar stays crisp & interactive...",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF78716C),
              )
            }
          }
        }
      }

      Text("Select Occasion / Season ID:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StoreOccasion.entries.forEach { occ ->
          val isSelected = occ.id == draftOccasionId
          FilterChip(
            selected = isSelected,
            onClick = {
              draftOccasionId = occ.id
              saveState = SaveFeedbackState.Idle
            },
            label = {
              Text(
                occ.displayName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              )
            },
          )
        }
      }

      Text(
        "Active ID: \"${selectedOccasion.id}\" — ${selectedOccasion.subtitle}",
        style = MaterialTheme.typography.labelSmall,
        color = Color(0xFF475569),
      )

      if (selectedOccasion == StoreOccasion.CUSTOM) {
        OutlinedTextField(
          value = draftCustomUrl,
          onValueChange = { draftCustomUrl = it; saveState = SaveFeedbackState.Idle },
          label = { Text("Custom Lottie (.json), MP4 Video, or GIF/Image URL") },
          placeholder = { Text("https://.../festive.json or .mp4 or .gif") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(SeasonalMediaType.entries) { mt ->
            FilterChip(
              selected = draftCustomType == mt,
              onClick = { draftCustomType = mt },
              label = { Text(mt.label, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        OutlinedButton(
          enabled = !isUploadingCustom,
          onClick = { customMediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          if (isUploadingCustom) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Uploading Custom Media...")
          } else {
            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Upload GIF / Video / Image for Custom Effect")
          }
        }
        Text(
          "Safe fallback: if custom media URL is blank or fails to load, header automatically falls back to subtle golden sparkles without blocking touches.",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFF64748B),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          "Banner Opacity: $draftOpacityScale / 1000 (${draftOpacityScale / 10}%)",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = draftOpacityScale.toFloat(),
          onValueChange = { draftOpacityScale = it.roundToInt().coerceIn(0, 1000) },
          valueRange = 0f..1000f,
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Animate Behind Top Header & Search Bar", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = draftHeader, onCheckedChange = { draftHeader = it })
      }
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Animate Behind Category Strip", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = draftCategoryStrip, onCheckedChange = { draftCategoryStrip = it })
      }

      Text(
        "Web/Remote Firestore Paths: store_settings/shop_config (occasionId / seasonalEffect) or store_settings/seasonal_theme",
        style = MaterialTheme.typography.labelSmall,
        color = Color(0xFF64748B),
      )

      InlineSaveFeedbackBanner(state = saveState, onDismiss = { saveState = SaveFeedbackState.Idle })

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          enabled = saveState !is SaveFeedbackState.Saving,
          onClick = {
            draftOccasionId = StoreOccasion.NONE.id
            scope.launch {
              saveState = SaveFeedbackState.Saving("Turning off seasonal effect...")
              val offConfig = draftConfig.copy(occasionId = StoreOccasion.NONE.id)
              val (ok, msg) = onSaveSeasonalEffectConfirmed(offConfig)
              saveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
              onShowMessage(msg)
            }
          },
          modifier = Modifier.height(48.dp),
        ) {
          Text("Turn Off")
        }
        Button(
          enabled = saveState !is SaveFeedbackState.Saving && !isUploadingCustom,
          onClick = {
            scope.launch {
              saveState = SaveFeedbackState.Saving("Applying ${selectedOccasion.displayName} live...")
              val (ok, msg) = onSaveSeasonalEffectConfirmed(draftConfig)
              saveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
              onShowMessage(msg)
            }
          },
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          if (saveState is SaveFeedbackState.Saving) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Saving...")
          } else {
            Text("Save & Apply Live", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
