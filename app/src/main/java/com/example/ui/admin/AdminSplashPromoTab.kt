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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.GiftMediaImage
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.parseHexColor

private val SPLASH_BG_PRESETS = listOf(
  "#050817" to "A1 Navy",
  "#991B1B" to "Crimson",
  "#0F172A" to "Midnight",
  "#7C2D12" to "Terracotta",
  "#1E3A8A" to "Royal Blue",
  "#065F46" to "Emerald",
  "#18181B" to "Obsidian",
)

@Composable
fun AdminSplashPromoTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onSaveSplashPromo: (SplashPromoConfig) -> Unit,
  onPreviewStartupFlow: () -> Unit,
  onPersistMedia: (Uri) -> String,
  onShowMessage: (String) -> Unit,
) {
  val current = database.shopConfig.splashPromo
  var cfg by remember(current) { mutableStateOf(current) }
  var splashSecText by remember(current) { mutableStateOf(String.format("%.1f", current.splashDurationMs / 1000.0)) }
  var promoSecText by remember(current) { mutableStateOf(String.format("%.1f", current.openingPromoDurationMs / 1000.0)) }
  var promoPickerCatId by remember(current.openingPromoLinkTarget) {
    mutableStateOf(
      if (database.categories.any { it.id == current.openingPromoLinkTarget }) current.openingPromoLinkTarget else "all"
    )
  }

  val splashLogoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      cfg = cfg.copy(splashLogoUri = onPersistMedia(uri), useCustomSplashLogo = true)
      onShowMessage("Custom splash logo loaded! Tap Save to sync with Cloud Firestore.")
    }
  }
  val promoImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      cfg = cfg.copy(openingPromoImageUri = onPersistMedia(uri))
      onShowMessage("Opening promo banner loaded! Tap Save to sync with Cloud Firestore.")
    }
  }

  val canEdit = activeAdmin.hasPerm(AdminPermissions.BANNERS_MANAGE) || activeAdmin.hasPerm(AdminPermissions.HOMEPAGE_MANAGE)

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Header & Fast Cache Status Card
    item {
      Surface(
        color = Color(0xFF0F172A),
        contentColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF334155)),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "Splash Screen & Opening Promo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Text(
                "Stage 1: Logo Splash • Stage 2: Opening Ad (Skip / বাদ দিন) • Cached locally + Cloud Firestore",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
              )
            }
            Surface(color = Color(0xFF052E16), shape = RoundedCornerShape(999.dp)) {
              Text(
                "LIVE SYNC",
                color = Color(0xFF4ADE80),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Splash Duration", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                Text(
                  if (cfg.splashEnabled) "${(cfg.splashDurationMs / 1000.0)}s" else "Disabled",
                  style = MaterialTheme.typography.titleMedium,
                  color = VerifiedGold,
                  fontWeight = FontWeight.ExtraBold,
                )
              }
            }
            Surface(color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Opening Promo", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                Text(
                  if (cfg.openingPromoEnabled) "${(cfg.openingPromoDurationMs / 1000.0)}s" else "Disabled",
                  style = MaterialTheme.typography.titleMedium,
                  color = Color(0xFF4ADE80),
                  fontWeight = FontWeight.ExtraBold,
                )
              }
            }
          }

          OutlinedButton(
            onClick = {
              if (canEdit) onSaveSplashPromo(cfg)
              onPreviewStartupFlow()
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = BorderStroke(1.dp, VerifiedGold.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().testTag("preview_splash_promo_button"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save & Preview Startup Flow", fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Card 1: Splash Screen Settings (1.2s Default)
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("1. Custom Splash Screen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("Shown immediately when app opens (default 1.2s, falls back to store/default logo)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
            }
            Switch(
              checked = cfg.splashEnabled,
              onCheckedChange = { cfg = cfg.copy(splashEnabled = it) },
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Box(
              modifier =
                Modifier.size(72.dp)
                  .clip(CircleShape)
                  .background(parseHexColor(cfg.splashBgHex, Color(0xFF050817)))
                  .border(2.dp, VerifiedGold, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              val customActive = cfg.useCustomSplashLogo && cfg.splashLogoUri.isNotBlank()
              GiftMediaImage(
                imageUri = if (customActive) cfg.splashLogoUri else null,
                imageResName = "img_a1_splash",
                contentDescription = "Splash Logo Preview",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop,
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              val customActive = cfg.useCustomSplashLogo && cfg.splashLogoUri.isNotBlank()
              Text(
                if (customActive) "Custom Splash Logo Active" else "Using Default 9:16 Splash",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (customActive) Color(0xFF15803D) else Color(0xFF57534E),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                  onClick = { splashLogoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                  Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Pick Logo", style = MaterialTheme.typography.labelSmall)
                }
                if (customActive) {
                  TextButton(
                    onClick = { cfg = cfg.copy(splashLogoUri = "", useCustomSplashLogo = false) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  ) {
                    Text("Use Default", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }

          OutlinedTextField(
            value = cfg.splashLogoUri,
            onValueChange = { cfg = cfg.copy(splashLogoUri = it, useCustomSplashLogo = it.isNotBlank()) },
            label = { Text("Splash Logo URL (optional — leave blank for default logo)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
          )
          OutlinedTextField(
            value = cfg.splashTitle,
            onValueChange = { cfg = cfg.copy(splashTitle = it) },
            label = { Text("Splash Title") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
          )
          OutlinedTextField(
            value = cfg.splashSubtitle,
            onValueChange = { cfg = cfg.copy(splashSubtitle = it) },
            label = { Text("Splash Subtitle / Tagline") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
          )

          Text("Splash Background Color:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SPLASH_BG_PRESETS) { (hex, name) ->
              FilterChip(
                selected = cfg.splashBgHex.equals(hex, ignoreCase = true),
                onClick = { cfg = cfg.copy(splashBgHex = hex) },
                leadingIcon = {
                  Box(Modifier.size(14.dp).clip(CircleShape).background(parseHexColor(hex)).border(1.dp, Color.White, CircleShape))
                },
                label = { Text(name, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }

          Text("Splash Duration:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(1000L to "1.0s", 1200L to "1.2s ★", 1500L to "1.5s", 2000L to "2.0s").forEach { (ms, lbl) ->
              FilterChip(
                selected = cfg.splashDurationMs == ms,
                onClick = {
                  cfg = cfg.copy(splashDurationMs = ms)
                  splashSecText = String.format("%.1f", ms / 1000.0)
                },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
          OutlinedTextField(
            value = splashSecText,
            onValueChange = { raw ->
              splashSecText = raw
              val sec = raw.toDoubleOrNull()
              if (sec != null) {
                cfg = cfg.copy(splashDurationMs = (sec * 1000.0).toLong().coerceIn(400L, 5000L))
              }
            },
            label = { Text("Custom Splash Duration (seconds, default 1.2)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
          )
        }
      }
    }

    // Card 2: Opening Promo / Ad Settings (2.0s Default with Skip / বাদ দিন)
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("2. Opening Promo / Ad", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("Shown right after Splash (default 2s) with Skip / বাদ দিন button before Home opens", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
            }
            Switch(
              checked = cfg.openingPromoEnabled,
              onCheckedChange = { cfg = cfg.copy(openingPromoEnabled = it) },
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GiftMediaImage(
              imageUri = cfg.openingPromoImageUri.ifBlank { null },
              imageResName = "img_hero_gifts",
              contentDescription = "Opening Promo Preview",
              modifier =
                Modifier.size(width = 76.dp, height = 104.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .border(1.dp, Color(0xFFE7E5E4), RoundedCornerShape(10.dp)),
              contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                if (cfg.openingPromoImageUri.isNotBlank()) "Custom Promo Poster Ready" else "Using Default Gift Offer Banner",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (cfg.openingPromoImageUri.isNotBlank()) Color(0xFF15803D) else Color(0xFF57534E),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                  onClick = { promoImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                  Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Pick Poster", style = MaterialTheme.typography.labelSmall)
                }
                if (cfg.openingPromoImageUri.isNotBlank()) {
                  TextButton(
                    onClick = { cfg = cfg.copy(openingPromoImageUri = "") },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  ) {
                    Text("Use Default", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }

          OutlinedTextField(
            value = cfg.openingPromoImageUri,
            onValueChange = { cfg = cfg.copy(openingPromoImageUri = it) },
            label = { Text("Promo Poster Image URL (optional)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Poster-Only Mode (Hide Text Overlay)", style = MaterialTheme.typography.bodyMedium)
              Text("Turn ON if your uploaded poster already contains offer text", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
            }
            Switch(
              checked = cfg.openingPromoPureImage,
              onCheckedChange = { cfg = cfg.copy(openingPromoPureImage = it) },
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = cfg.openingPromoBadge,
              onValueChange = { cfg = cfg.copy(openingPromoBadge = it) },
              label = { Text("Promo Badge") },
              modifier = Modifier.weight(1f),
              singleLine = true,
            )
            OutlinedTextField(
              value = cfg.openingPromoCtaText,
              onValueChange = { cfg = cfg.copy(openingPromoCtaText = it) },
              label = { Text("CTA Button Text") },
              modifier = Modifier.weight(1f),
              singleLine = true,
            )
          }

          OutlinedTextField(
            value = cfg.openingPromoTitle,
            onValueChange = { cfg = cfg.copy(openingPromoTitle = it) },
            label = { Text("Promo Headline Title") },
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = cfg.openingPromoSubtitle,
            onValueChange = { cfg = cfg.copy(openingPromoSubtitle = it) },
            label = { Text("Promo Offer Subtitle") },
            modifier = Modifier.fillMaxWidth(),
          )

          Text("Opening Promo Duration:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1500L to "1.5s", 2000L to "2.0s ★", 3000L to "3.0s", 4000L to "4.0s").forEach { (ms, lbl) ->
              FilterChip(
                selected = cfg.openingPromoDurationMs == ms,
                onClick = {
                  cfg = cfg.copy(openingPromoDurationMs = ms)
                  promoSecText = String.format("%.1f", ms / 1000.0)
                },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
          OutlinedTextField(
            value = promoSecText,
            onValueChange = { raw ->
              promoSecText = raw
              val sec = raw.toDoubleOrNull()
              if (sec != null) {
                cfg = cfg.copy(openingPromoDurationMs = (sec * 1000.0).toLong().coerceIn(800L, 10000L))
              }
            },
            label = { Text("Custom Promo Duration (seconds, default 2.0)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
          )

          HorizontalDivider()
          Text("Promo Tap Action Target:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BannerLinkType.entries) { lt ->
              FilterChip(
                selected = cfg.openingPromoLinkType == lt,
                onClick = {
                  val nextTarget =
                    when (lt) {
                      BannerLinkType.CATEGORY ->
                        if (database.categories.any { it.id == cfg.openingPromoLinkTarget }) cfg.openingPromoLinkTarget else "all"
                      BannerLinkType.PRODUCT ->
                        if (database.products.any { it.id == cfg.openingPromoLinkTarget }) cfg.openingPromoLinkTarget
                        else database.products.firstOrNull { promoPickerCatId == "all" || it.categoryId == promoPickerCatId }?.id.orEmpty()
                      BannerLinkType.WHATSAPP -> database.shopConfig.whatsapp
                      BannerLinkType.URL -> if (cfg.openingPromoLinkTarget.startsWith("http")) cfg.openingPromoLinkTarget else "https://"
                    }
                  cfg = cfg.copy(openingPromoLinkType = lt, openingPromoLinkTarget = nextTarget)
                },
                label = { Text(lt.label, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }

          when (cfg.openingPromoLinkType) {
            BannerLinkType.CATEGORY -> {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
                  val isSel = cfg.openingPromoLinkTarget == cat.id
                  Surface(
                    color = if (isSel) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) Color(0xFF991B1B) else Color(0xFFE2E8F0)),
                    modifier = Modifier.clickable {
                      promoPickerCatId = cat.id
                      cfg = cfg.copy(openingPromoLinkTarget = cat.id)
                    },
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      GiftMediaImage(cat.imageUri, cat.imageResName, cat.name, Modifier.size(22.dp).clip(CircleShape))
                      Text(cat.name, style = MaterialTheme.typography.labelSmall, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                    }
                  }
                }
              }
            }
            BannerLinkType.PRODUCT -> {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
                  FilterChip(
                    selected = promoPickerCatId == cat.id,
                    onClick = { promoPickerCatId = cat.id },
                    label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }
              val filteredProducts = remember(database.products, promoPickerCatId) {
                database.products.filter { it.isLivePublicly() && (promoPickerCatId == "all" || it.categoryId == promoPickerCatId) }
              }
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredProducts, key = { it.id }) { prod ->
                  val isSel = cfg.openingPromoLinkTarget == prod.id
                  Surface(
                    color = if (isSel) Color(0xFFFEF2F2) else Color(0xFFFAFAF9),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) Color(0xFF991B1B) else Color(0xFFE7E5E4)),
                    modifier = Modifier.width(122.dp).clickable {
                      cfg = cfg.copy(openingPromoLinkTarget = prod.id)
                    },
                  ) {
                    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      GiftMediaImage(prod.imageUris.firstOrNull(), prod.imageResNames.firstOrNull(), prod.name, Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(8.dp)))
                      Text(prod.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("₹${prod.price.toInt()}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF991B1B), fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
            BannerLinkType.URL, BannerLinkType.WHATSAPP -> {
              OutlinedTextField(
                value = cfg.openingPromoLinkTarget,
                onValueChange = { cfg = cfg.copy(openingPromoLinkTarget = it) },
                label = { Text(if (cfg.openingPromoLinkType == BannerLinkType.URL) "Destination URL (https://...)" else "WhatsApp Number") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
              )
            }
          }
        }
      }
    }

    // Save Action
    item {
      Button(
        onClick = {
          if (!canEdit) {
            onShowMessage("Admin permission required to edit Splash & Opening Promo.")
          } else {
            onSaveSplashPromo(cfg)
            onShowMessage("Splash Screen & Opening Promo saved to Cloud Firestore & cached locally!")
          }
        },
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_splash_promo_button"),
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(Icons.Rounded.CloudDone, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Save Splash & Promo to Cloud Firestore", fontWeight = FontWeight.Bold)
      }
    }
  }
}
