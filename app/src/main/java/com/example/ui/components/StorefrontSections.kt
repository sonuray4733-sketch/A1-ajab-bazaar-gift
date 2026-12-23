package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.CatalogFilterTab
import com.example.viewmodel.CatalogSortOption
import kotlinx.coroutines.delay

@Composable
fun CircularCategoryBar(
  categories: List<CategoryItem>,
  selectedCategoryId: String,
  onSelectCategory: (String) -> Unit,
  onOpenAllCategories: () -> Unit,
  seasonalEffect: SeasonalEffectConfig = SeasonalEffectConfig(),
) {
  val brand = LocalStoreBrandColors.current
  val enabledCategories = remember(categories) { categories.filter { it.isEnabled }.sortedBy { it.sortOrder } }
  Surface(color = Color.White, tonalElevation = 0.dp, modifier = Modifier.fillMaxWidth()) {
    Box(modifier = Modifier.fillMaxWidth()) {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
      items(enabledCategories, key = { it.id }) { cat ->
        val selected = cat.id == selectedCategoryId
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier.width(74.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { onSelectCategory(cat.id) }
              .padding(vertical = 2.dp)
              .testTag("cat_circle_${cat.id}"),
        ) {
          Box(
            modifier =
              Modifier.size(58.dp)
                .clip(CircleShape)
                .background(if (selected) brand.lightTint else Color(0xFFF5F5F4))
                .border(
                  width = if (selected) 2.5.dp else 1.dp,
                  color = if (selected) brand.primary else Color(0xFFE7E5E4),
                  shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
          ) {
            if (cat.imageUri.isNotBlank() || cat.imageResName.isNotBlank()) {
              GiftMediaImage(
                imageUri = cat.imageUri,
                imageResName = cat.imageResName,
                contentDescription = cat.name,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                targetWidthDp = 64.dp,
                targetHeightDp = 64.dp,
              )
            } else {
              Icon(
                imageVector = categoryIconFor(cat.iconName),
                contentDescription = cat.name,
                tint = if (selected) brand.primary else Color(0xFF57534E),
                modifier = Modifier.size(26.dp),
              )
            }
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = cat.name,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) brand.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp,
          )
        }
      }
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier.width(74.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { onOpenAllCategories() }
              .padding(vertical = 2.dp)
              .testTag("view_all_categories_button"),
        ) {
          Box(
            modifier =
              Modifier.size(58.dp)
                .clip(CircleShape)
                .background(brand.lightTint)
                .border(1.5.dp, brand.primary, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Apps, contentDescription = "View All Categories", tint = brand.primary, modifier = Modifier.size(26.dp))
          }
          Spacer(Modifier.height(6.dp))
          Text(
            "View All",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = brand.primary,
            textAlign = TextAlign.Center,
          )
        }
      }
    }
    }
  }
}

@Composable
fun CategoryOrSearchBanner(
  searchQuery: String,
  selectedCategory: CategoryItem?,
  categories: List<CategoryItem>,
  resultCount: Int,
  onSelectCategory: (String) -> Unit,
  onClearAll: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  if (searchQuery.isNotBlank() || (selectedCategory != null && selectedCategory.id != "all")) {
    Surface(
      color = brand.primary.copy(alpha = 0.08f),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.22f)),
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (searchQuery.isNotBlank()) "Search Results for \"$searchQuery\""
                else selectedCategory?.bannerTitle?.ifBlank { selectedCategory.name } ?: "Selected Category",
              style = MaterialTheme.typography.titleMedium,
              color = brand.primary,
            )
            Text(
              text = "$resultCount gift items found" +
                if (selectedCategory != null && selectedCategory.bannerSubtitle.isNotBlank() && searchQuery.isBlank()) {
                  " • ${selectedCategory.bannerSubtitle}"
                } else "",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          TextButton(onClick = onClearAll, modifier = Modifier.testTag("reset_filter_button")) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Clear")
          }
        }
        if (searchQuery.isNotBlank()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories.take(8), key = { it.id }) { cat ->
              FilterChip(
                selected = selectedCategory?.id == cat.id,
                onClick = { onSelectCategory(cat.id) },
                label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun HeroBannerCardView(
  banner: HeroBanner,
  pureDesignMode: Boolean,
  bannerHeight: androidx.compose.ui.unit.Dp = 176.dp,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val resolvedUri = remember(banner.mediaUri, banner.productImage) {
    banner.mediaUri.trim().ifBlank {
      banner.productImage.trim().takeIf {
        it.startsWith("http") || it.startsWith("data:") || it.startsWith("file:") || it.startsWith("content:")
      }.orEmpty()
    }
  }
  val resolvedResName = remember(banner.imageResName, banner.productImage) {
    banner.imageResName.trim().ifBlank {
      banner.productImage.trim().takeIf { it.startsWith("img_") || it.startsWith("ic_") } ?: "img_hero_gifts"
    }
  }
  val boxMod =
    if (onClick != null) modifier.height(bannerHeight).clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick)
    else modifier.height(bannerHeight).clip(RoundedCornerShape(22.dp))

  Box(modifier = boxMod) {
    GiftMediaImage(
      imageUri = resolvedUri.ifBlank { null },
      imageResName = resolvedResName,
      contentDescription = banner.title,
      modifier = Modifier.fillMaxSize(),
      contentScale = ContentScale.Crop,
      targetWidthDp = 420.dp,
      targetHeightDp = bannerHeight,
    )

    if (banner.mediaType == BannerMediaType.VIDEO) {
      Surface(
        color = Color.Black.copy(alpha = 0.65f),
        shape = CircleShape,
        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(Icons.Rounded.PlayCircle, contentDescription = "Video Banner", tint = Color.White, modifier = Modifier.size(16.dp))
          Text("VIDEO", color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
      }
    }

    val brand = LocalStoreBrandColors.current
    val resolvedDiscountBadge = remember(banner.badgeText, banner.subtitle, banner.title) {
      resolveHeroDiscountBadge(banner.badgeText, banner.subtitle, banner.title)
    }
    if (resolvedDiscountBadge.isNotBlank()) {
      HeroOfferBadgePill(
        text = resolvedDiscountBadge,
        modifier =
          Modifier.align(
            if (banner.mediaType == BannerMediaType.VIDEO) Alignment.TopStart else Alignment.TopEnd
          )
            .padding(12.dp)
            .testTag("hero_banner_discount_badge"),
      )
    }

    Surface(
      color = brand.shopNowButton,
      shape = RoundedCornerShape(999.dp),
      shadowElevation = 6.dp,
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
      modifier = Modifier.align(Alignment.BottomStart).padding(14.dp).testTag("hero_banner_shop_now"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Shop Now",
          color = Color.White,
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold),
        )
        Icon(
          Icons.AutoMirrored.Rounded.ArrowForward,
          contentDescription = "Shop Now",
          tint = Color.White,
          modifier = Modifier.size(15.dp),
        )
      }
    }
  }
}

private val HERO_OFFER_REGEX = Regex(
  """\b((?:UP\s+TO|FLAT)\s+\d{1,2}\s*%\s*OFF|\d{1,2}\s*%\s*OFF|BUY\s*1\s*GET\s*1|BOGO)\b""",
  RegexOption.IGNORE_CASE,
)

private fun resolveHeroDiscountBadge(badgeText: String, subtitle: String, title: String): String {
  val explicit = badgeText.trim()
  if (explicit.isNotBlank()) return explicit.uppercase().take(20)
  val fromSub = HERO_OFFER_REGEX.find(subtitle)?.value?.trim()
  if (!fromSub.isNullOrBlank()) return fromSub.uppercase().replace(Regex("\\s+"), " ")
  val fromTitle = HERO_OFFER_REGEX.find(title)?.value?.trim()
  if (!fromTitle.isNullOrBlank()) return fromTitle.uppercase().replace(Regex("\\s+"), " ")
  return ""
}

@Composable
private fun HeroOfferBadgePill(
  text: String,
  modifier: Modifier = Modifier,
) {
  val brand = LocalStoreBrandColors.current
  Surface(
    color = brand.badgeCta,
    shape = RoundedCornerShape(999.dp),
    shadowElevation = 4.dp,
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.72f)),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.LocalOffer,
        contentDescription = text,
        tint = brand.badgeCtaText,
        modifier = Modifier.size(12.dp),
      )
      Text(
        text = text,
        color = brand.badgeCtaText,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.2.sp,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun HeroBannerCarousel(
  banners: List<HeroBanner>,
  intervalMs: Long,
  pureDesignMode: Boolean,
  onBannerClick: (HeroBanner) -> Unit,
  horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
  bannerHeight: androidx.compose.ui.unit.Dp = 176.dp,
  showInactive: Boolean = false,
  showShadow: Boolean = true,
) {
  val sorted = remember(banners, showInactive) {
    banners.filter { showInactive || it.isActive }.sortedBy { it.sortOrder }
  }
  if (sorted.isEmpty()) return
  var currentIdx by remember { mutableIntStateOf(0) }
  val safeIdx = currentIdx.coerceIn(0, sorted.lastIndex)

  LaunchedEffect(sorted, intervalMs, safeIdx) {
    if (sorted.size > 1) {
      delay(intervalMs.coerceIn(2000L, 12000L))
      currentIdx = (safeIdx + 1) % sorted.size
    }
  }

  val banner = sorted[safeIdx]
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = horizontalPadding, vertical = 6.dp)
        .height(bannerHeight)
        .then(
          if (showShadow) Modifier.shadow(elevation = 6.dp, shape = RoundedCornerShape(22.dp), clip = false)
          else Modifier
        )
        .clip(RoundedCornerShape(22.dp))
        .clickable { onBannerClick(sorted[safeIdx]) }
        .testTag("hero_banner_card"),
  ) {
    Crossfade(
      targetState = banner,
      animationSpec = tween(durationMillis = 450),
      label = "hero_banner_crossfade",
    ) { activeBanner ->
      HeroBannerCardView(
        banner = activeBanner,
        pureDesignMode = pureDesignMode,
        bannerHeight = bannerHeight,
        modifier = Modifier.fillMaxSize(),
      )
    }

    if (sorted.size > 1) {
      Row(
        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Surface(
          color = Color.Black.copy(alpha = 0.45f),
          shape = CircleShape,
          modifier = Modifier.size(26.dp).clickable {
            currentIdx = if (safeIdx - 1 < 0) sorted.lastIndex else safeIdx - 1
          },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous slide", tint = Color.White, modifier = Modifier.size(16.dp))
          }
        }
        sorted.forEachIndexed { idx, _ ->
          val dotActive = LocalStoreBrandColors.current.badgeCta
          Box(
            modifier =
              Modifier.size(width = if (idx == safeIdx) 18.dp else 7.dp, height = 7.dp)
                .clip(CircleShape)
                .background(if (idx == safeIdx) dotActive else Color.White.copy(alpha = 0.55f))
                .clickable { currentIdx = idx }
          )
        }
        Surface(
          color = Color.Black.copy(alpha = 0.45f),
          shape = CircleShape,
          modifier = Modifier.size(26.dp).clickable {
            currentIdx = (safeIdx + 1) % sorted.size
          },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next slide", tint = Color.White, modifier = Modifier.size(16.dp))
          }
        }
      }
    }
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDecorativeHeart(
  center: Offset,
  sizePx: Float,
  color: Color,
) {
  val path = Path().apply {
    moveTo(center.x, center.y + sizePx * 0.45f)
    cubicTo(
      center.x - sizePx * 0.9f, center.y - sizePx * 0.05f,
      center.x - sizePx * 0.5f, center.y - sizePx * 0.75f,
      center.x, center.y - sizePx * 0.25f,
    )
    cubicTo(
      center.x + sizePx * 0.5f, center.y - sizePx * 0.75f,
      center.x + sizePx * 0.9f, center.y - sizePx * 0.05f,
      center.x, center.y + sizePx * 0.45f,
    )
    close()
  }
  drawPath(path = path, color = color)
}

@Composable
fun MockupHeroBannerSection(
  onShopNowClick: () -> Unit,
  modifier: Modifier = Modifier,
  showShadow: Boolean = true,
  discountBadgeText: String? = null,
) {
  val brand = LocalStoreBrandColors.current
  val bannerShape = RoundedCornerShape(22.dp)
  Box(
    modifier =
      modifier.fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .height(178.dp)
        .then(
          if (showShadow) Modifier.shadow(elevation = 10.dp, shape = bannerShape, clip = false)
          else Modifier
        )
        .clip(bannerShape)
        .background(brand.bannerGradientBrush)
        .clickable(onClick = onShopNowClick)
        .testTag("mockup_hero_banner"),
  ) {
    // Full-bleed seamless 3D glossy gift-box artwork matched to the active theme (no text overlay)
    Image(
      painter = painterResource(id = brand.heroBannerResId),
      contentDescription = "Featured Gift Banner",
      contentScale = ContentScale.Crop,
      modifier = Modifier.matchParentSize(),
    )

    if (!discountBadgeText.isNullOrBlank()) {
      HeroOfferBadgePill(
        text = discountBadgeText.trim().uppercase().take(20),
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(12.dp)
            .testTag("mockup_hero_discount_badge"),
      )
    }

    Surface(
      color = brand.shopNowButton,
      shape = RoundedCornerShape(999.dp),
      shadowElevation = 6.dp,
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
      modifier = Modifier.align(Alignment.BottomStart).padding(14.dp).testTag("mockup_hero_shop_now"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Shop Now",
          color = Color.White,
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold),
        )
        Icon(
          Icons.AutoMirrored.Rounded.ArrowForward,
          contentDescription = "Shop Now",
          tint = Color.White,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

private fun shortCategoryLabel(cat: CategoryItem): String =
  when (cat.id) {
    "cat_photo" -> "Gifts"
    "cat_sublimation" -> "Sublimation"
    "cat_tiles" -> "Photo Tiles"
    "cat_mugs" -> "Mugs"
    "cat_tshirts" -> "T-Shirt"
    "cat_frames" -> "Photo Frame"
    "cat_lamps" -> "LED Lamps"
    "cat_hampers" -> "Hampers"
    "cat_couple" -> "Couple"
    "cat_birthday" -> "Birthday"
    "cat_anniversary" -> "Anniversary"
    "cat_wedding" -> "Wedding"
    "cat_love" -> "Keychain"
    "cat_corporate" -> "Tote Bag"
    "cat_kids" -> "Cushion"
    "cat_decor" -> "Wall Decor"
    else -> cat.name.removePrefix("Custom ").removePrefix("Personalized ").split(" ").take(2).joinToString(" ")
  }

@Composable
fun ShopByCategoryGridSection(
  categories: List<CategoryItem>,
  selectedCategoryId: String,
  onSelectCategory: (String) -> Unit,
  onOpenAllCategories: () -> Unit,
  seasonalEffect: SeasonalEffectConfig = SeasonalEffectConfig(),
) {
  val brand = LocalStoreBrandColors.current
  val gridCategories = remember(categories) {
    val enabled = categories.filter { it.isEnabled && it.id != "all" }.sortedBy { it.sortOrder }
    val preferredOrder = listOf(
      "cat_hampers",
      "cat_mugs",
      "cat_frames",
      "cat_lamps",
      "cat_couple",
      "cat_tshirts",
      "cat_sublimation",
      "cat_decor",
    )
    val prioritized = preferredOrder.mapNotNull { id -> enabled.firstOrNull { it.id == id } }
    val remaining = enabled.filterNot { item -> prioritized.any { it.id == item.id } }
    (prioritized + remaining).take(8)
  }

  Box(modifier = Modifier.fillMaxWidth().background(Color.White)) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Shop by Category",
          style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp,
          ),
          color = Color(0xFF111827),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onOpenAllCategories)
              .padding(horizontal = 6.dp, vertical = 6.dp)
              .testTag("view_all_categories_button"),
        ) {
          Text(
            text = "See All",
            style = MaterialTheme.typography.labelLarge.copy(
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = Color(0xFF111827),
          )
          Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = "See all categories",
            tint = Color(0xFF111827),
            modifier = Modifier.size(18.dp),
          )
        }
      }

      val rows = remember(gridCategories) { gridCategories.chunked(4) }
      rows.forEach { rowItems ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          rowItems.forEach { cat ->
            val selected = cat.id == selectedCategoryId
            val tileShape = RoundedCornerShape(16.dp)
            val iconAccent =
              when (cat.id) {
                "cat_hampers", "cat_photo" -> Color(0xFFEF4444) to Color(0xFFFFF1F2)
                "cat_mugs" -> Color(0xFF7C3AED) to Color(0xFFF5F3FF)
                "cat_frames" -> Color(0xFF2563EB) to Color(0xFFEFF6FF)
                "cat_lamps", "cat_love" -> Color(0xFFEC4899) to Color(0xFFFDF2F8)
                "cat_couple", "cat_kids" -> Color(0xFFF43F5E) to Color(0xFFFFF1F2)
                "cat_tshirts" -> Color(0xFF6366F1) to Color(0xFFEEF2FF)
                "cat_sublimation", "cat_corporate" -> Color(0xFFF59E0B) to Color(0xFFFFFBEB)
                "cat_decor" -> Color(0xFF16A34A) to Color(0xFFF0FDF4)
                else -> brand.primary to brand.lightTint
              }
            Surface(
              color = if (selected) brand.lightTint else Color.White,
              shape = tileShape,
              shadowElevation = if (selected) 4.dp else 2.dp,
              border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) brand.primary else brand.lightTint,
              ),
              modifier =
                Modifier.weight(1f)
                  .clip(tileShape)
                  .clickable { onSelectCategory(cat.id) }
                  .testTag("cat_tile_${cat.id}"),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
              ) {
                if (cat.imageUri.isNotBlank()) {
                  Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp),
                  ) {
                    GiftMediaImage(
                      imageUri = cat.imageUri,
                      imageResName = cat.imageResName,
                      contentDescription = cat.name,
                      modifier = Modifier.fillMaxSize(),
                      contentScale = ContentScale.Crop,
                      targetWidthDp = 64.dp,
                      targetHeightDp = 64.dp,
                    )
                  }
                } else {
                  Surface(
                    color = iconAccent.second,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, iconAccent.first.copy(alpha = 0.14f)),
                    modifier = Modifier.size(48.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = categoryIconFor(cat.iconName),
                        contentDescription = cat.name,
                        tint = iconAccent.first,
                        modifier = Modifier.size(24.dp),
                      )
                    }
                  }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                  text = shortCategoryLabel(cat),
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                  ),
                  color = if (selected) brand.primary else Color(0xFF1F2937),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
          repeat(4 - rowItems.size) {
            Spacer(modifier = Modifier.weight(1f))
          }
        }
        Spacer(Modifier.height(4.dp))
      }
    }
  }
}

@Composable
fun TrustBadgesStrip(freeDeliveryAbove: Double) {
  val itemsList =
    remember(freeDeliveryAbove) {
      listOf(
        Icons.Rounded.LocalShipping to "Free Delivery ₹${freeDeliveryAbove.toInt()}+",
        Icons.Rounded.PhotoCamera to "Custom Photo Print",
        Icons.Rounded.Payments to "COD & UPI Ready",
        Icons.Rounded.VerifiedUser to "100% Quality Check",
      )
    }
  LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(itemsList, key = { it.second }) { (icon, text) ->
      Surface(
        color = Color.White,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(icon, contentDescription = null, tint = LocalStoreBrandColors.current.primary, modifier = Modifier.size(16.dp))
          Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

@Composable
fun SponsoredProductsSection(
  sponsoredItems: List<Pair<PromotionCampaign, Product>>,
  wishlistIds: Set<String>,
  onProductClick: (PromotionCampaign, Product) -> Unit,
  onToggleWishlist: (String) -> Unit,
  onAddToCart: (Product) -> Unit,
  onBuyNow: (Product) -> Unit,
  onImpression: (PromotionCampaign) -> Unit,
) {
  if (sponsoredItems.isEmpty()) return
  val brand = LocalStoreBrandColors.current
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(Icons.Rounded.Campaign, contentDescription = null, tint = brand.primary, modifier = Modifier.size(22.dp))
        Text(
          "Sponsored Products",
          style = MaterialTheme.typography.titleLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Surface(color = Color(0xFF0F172A), shape = RoundedCornerShape(6.dp)) {
        Text(
          "Sponsored",
          color = VerifiedGold,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      items(sponsoredItems, key = { it.first.id }) { (camp, prod) ->
        LaunchedEffect(camp.id) { onImpression(camp) }
        ProductCard(
          product = prod,
          isWishlisted = wishlistIds.contains(prod.id),
          isSponsored = true,
          onClick = { onProductClick(camp, prod) },
          onToggleWishlist = { onToggleWishlist(prod.id) },
          onAddToCart = { onAddToCart(prod) },
          onBuyNow = { onBuyNow(prod) },
          modifier = Modifier.width(184.dp),
        )
      }
    }
  }
}

@Composable
fun BestDealsSection(
  products: List<Product>,
  activeCampaignsByProduct: Map<String, PromotionCampaign> = emptyMap(),
  onProductClick: (Product) -> Unit,
  onAddToCart: (Product) -> Unit,
  onSponsoredImpression: (PromotionCampaign, String) -> Unit = { _, _ -> },
  onSponsoredClick: (PromotionCampaign, String) -> Unit = { _, _ -> },
) {
  val deals =
    remember(products, activeCampaignsByProduct) {
      val featuredBase = products.filter {
        it.isLivePublicly() && (it.isMegaDeal || it.discountPercent >= 35 || activeCampaignsByProduct.containsKey(it.id))
      }
      featuredBase
        .sortedByDescending { activeCampaignsByProduct.containsKey(it.id) }
        .take(8)
    }
  if (deals.isEmpty()) return
  val brand = LocalStoreBrandColors.current
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = brand.secondary, modifier = Modifier.size(22.dp))
        Text(
          "Best Deals & Featured",
          style = MaterialTheme.typography.titleLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        "Limited Time",
        style = MaterialTheme.typography.labelMedium,
        color = brand.button,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      items(deals, key = { it.id }) { p ->
        val sponsoredCamp = activeCampaignsByProduct[p.id]
        if (sponsoredCamp != null) {
          LaunchedEffect(sponsoredCamp.id) { onSponsoredImpression(sponsoredCamp, "FEATURED") }
        }
        val cardShape = RoundedCornerShape(14.dp)
        Column(
          modifier =
            Modifier.width(172.dp)
              .clip(cardShape)
              .background(Color.White)
              .border(1.dp, if (sponsoredCamp != null) brand.secondary else Color(0xFFE7E5E4), cardShape)
              .clickable {
                if (sponsoredCamp != null) onSponsoredClick(sponsoredCamp, "FEATURED")
                onProductClick(p)
              },
        ) {
          Box(modifier = Modifier.fillMaxWidth().height(126.dp)) {
            GiftMediaImage(
              imageUri = p.imageUris.firstOrNull(),
              imageResName = p.imageResNames.firstOrNull(),
              contentDescription = p.name,
              modifier = Modifier.fillMaxSize(),
              targetWidthDp = 180.dp,
              targetHeightDp = 132.dp,
            )
            if (p.discountPercent > 0) {
              Text(
                "${p.discountPercent}% OFF",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier =
                  Modifier.align(Alignment.TopStart)
                    .clip(RoundedCornerShape(bottomEnd = 10.dp))
                    .background(Color(0xFFDC2626))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }
            if (sponsoredCamp != null) {
              Text(
                "Sponsored",
                color = VerifiedGold,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                fontWeight = FontWeight.Bold,
                modifier =
                  Modifier.align(Alignment.BottomEnd)
                    .clip(RoundedCornerShape(topStart = 8.dp))
                    .background(Color(0xFF0F172A).copy(alpha = 0.88f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(p.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("₹${p.price.toInt()}", style = PriceTypography.cardPrice, color = brand.primary)
              if (p.mrp > p.price) {
                Text(
                  "₹${p.mrp.toInt()}",
                  style = PriceTypography.mrpStrikethrough,
                  color = Color(0xFF78716C),
                )
              }
            }
            Button(
              onClick = { onAddToCart(p) },
              modifier = Modifier.fillMaxWidth().height(34.dp),
              contentPadding = PaddingValues(0.dp),
              colors = ButtonDefaults.buttonColors(containerColor = brand.primary),
              shape = RoundedCornerShape(8.dp),
            ) {
              Text("Add to Cart", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
    }
  }
}

@Composable
fun DualPromoBanners(onSelectCategory: (String) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    PromoMiniCard(
      title = "Couple Gifts",
      subtitle = "LED Lamps & Mugs",
      resName = "img_couple_promo",
      modifier = Modifier.weight(1f),
      onClick = { onSelectCategory("cat_couple") },
    )
    PromoMiniCard(
      title = "Sublimation Gifts",
      subtitle = "Tiles, Tees & Cushions",
      resName = "img_hero_sublimation",
      modifier = Modifier.weight(1f),
      onClick = { onSelectCategory("cat_sublimation") },
    )
  }
}

@Composable
private fun PromoMiniCard(
  title: String,
  subtitle: String,
  resName: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Box(
    modifier =
      modifier.height(124.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick),
  ) {
    GiftMediaImage(
      imageUri = null,
      imageResName = resName,
      contentDescription = title,
      modifier = Modifier.fillMaxSize(),
      targetWidthDp = 210.dp,
      targetHeightDp = 130.dp,
    )
    Box(
      modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
    )
    Column(modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)) {
      Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      Text(subtitle, color = Color(0xFFFEF08A), style = MaterialTheme.typography.labelSmall)
    }
  }
}

@Composable
fun TopCategoriesSection(
  categories: List<CategoryItem>,
  onSelectCategory: (String) -> Unit,
) {
  val topCats = remember(categories) { categories.filter { it.isEnabled && it.id != "all" }.take(6) }
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text("Shop by Occasion & Craft", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(8.dp))
    val rows = remember(topCats) { topCats.chunked(3) }
    rows.forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        rowItems.forEach { cat ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
            modifier = Modifier.weight(1f).clickable { onSelectCategory(cat.id) },
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
              GiftMediaImage(
                imageUri = cat.imageUri,
                imageResName = cat.imageResName.ifBlank { "img_hamper_promo" },
                contentDescription = cat.name,
                modifier = Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(8.dp)),
                targetWidthDp = 130.dp,
                targetHeightDp = 72.dp,
              )
              Spacer(Modifier.height(6.dp))
              Text(cat.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }
}

@Composable
fun OwnerBadgeSection(
  shopConfig: ShopConfig,
  onWhatsApp: () -> Unit,
  onCall: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  Surface(
    color = Color.White,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.5.dp, VerifiedGold.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier.size(52.dp).clip(CircleShape).background(brand.primary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.WorkspacePremium, contentDescription = "Verified Owner", tint = VerifiedGold, modifier = Modifier.size(30.dp))
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(shopConfig.ownerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
          Icon(Icons.Rounded.Verified, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
        }
        Text(
          "Verified Store Owner • Direct Custom Order Support & Design Preview",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledIconButton(
          onClick = onWhatsApp,
          colors = IconButtonDefaults.filledIconButtonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "WhatsApp Owner")
        }
        FilledTonalIconButton(onClick = onCall) {
          Icon(Icons.Rounded.Call, contentDescription = "Call Owner")
        }
      }
    }
  }
}

@Composable
fun FeaturedDiscountBanner(
  config: FeaturedDiscountConfig,
  onClick: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val headlineText =
    remember(config.title, config.discountPercent) {
      val trimmed = config.title.trim()
      if (config.discountPercent > 0 && (trimmed.isBlank() || trimmed.startsWith("Up to ", ignoreCase = true))) {
        "Flat ${config.discountPercent}% OFF"
      } else {
        trimmed.ifBlank { "Special Offer" }
      }
    }
  val sublineText =
    remember(config.subtitle) {
      val trimmed = config.subtitle.trim()
      if (trimmed.isBlank() || trimmed.startsWith("Free shipping above", ignoreCase = true)) {
        "On Selected Items"
      } else {
        trimmed
      }
    }
  val stripShape = RoundedCornerShape(22.dp)
  Surface(
    shape = stripShape,
    shadowElevation = 6.dp,
    modifier =
      Modifier.fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 18.dp)
        .clickable(onClick = onClick)
        .testTag("featured_discount_banner"),
  ) {
    Box(
      modifier = Modifier.fillMaxWidth().height(120.dp),
    ) {
      if (config.bannerUrl.isNotBlank()) {
        GiftMediaImage(
          imageUri = config.bannerUrl,
          imageResName = "img_hamper_promo",
          contentDescription = headlineText,
          modifier = Modifier.matchParentSize(),
          contentScale = ContentScale.Crop,
          targetWidthDp = 420.dp,
          targetHeightDp = 130.dp,
        )
        Box(
          modifier =
            Modifier.matchParentSize().background(
              Brush.horizontalGradient(
                listOf(brand.gradientEnd.copy(alpha = 0.85f), brand.gradientStart.copy(alpha = 0.58f))
              )
            )
        )
      } else {
        // Mirror the theme's seamless 3D gift-box artwork so the gift boxes sit cleanly on the LEFT
        Image(
          painter = painterResource(id = brand.heroBannerResId),
          contentDescription = headlineText,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize().graphicsLayer { scaleX = -1f },
        )
        Box(
          modifier =
            Modifier.matchParentSize().background(
              Brush.horizontalGradient(
                colorStops =
                  arrayOf(
                    0.0f to Color.Transparent,
                    0.36f to Color.Transparent,
                    0.56f to brand.gradientEnd.copy(alpha = 0.22f),
                    1.0f to brand.gradientEnd.copy(alpha = 0.36f),
                  )
              )
            )
        )
      }

      Column(
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxWidth(0.58f)
            .padding(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = headlineText,
          color = Color.White,
          style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 23.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.4).sp,
            shadow = Shadow(
              color = Color.Black.copy(alpha = 0.28f),
              offset = Offset(0f, 2f),
              blurRadius = 5f,
            ),
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = sublineText,
          color = Color.White,
          style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            shadow = Shadow(
              color = Color.Black.copy(alpha = 0.22f),
              offset = Offset(0f, 1.5f),
              blurRadius = 4f,
            ),
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          Surface(
            color = brand.badgeCta,
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 4.dp,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "Shop Now",
                color = brand.badgeCtaText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.ExtraBold),
              )
              Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Explore Offer",
                tint = brand.badgeCtaText,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun CatalogSectionHeader(
  selectedTab: CatalogFilterTab,
  sortOption: CatalogSortOption,
  productCount: Int,
  onSelectTab: (CatalogFilterTab) -> Unit,
  onSelectSort: (CatalogSortOption) -> Unit,
) {
  var sortExpanded by remember { mutableStateOf(false) }
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column {
        Text("Personalized Gift Catalog", style = MaterialTheme.typography.titleLarge)
        Text("$productCount gifts ready to customize", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Box {
        OutlinedButton(onClick = { sortExpanded = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
          Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(sortOption.label.substringBefore(":"), style = MaterialTheme.typography.labelMedium)
        }
        DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
          CatalogSortOption.entries.forEach { opt ->
            DropdownMenuItem(
              text = { Text(opt.label) },
              onClick = {
                onSelectSort(opt)
                sortExpanded = false
              },
            )
          }
        }
      }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(CatalogFilterTab.entries, key = { it.name }) { tab ->
        FilterChip(
          selected = tab == selectedTab,
          onClick = { onSelectTab(tab) },
          label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
          modifier = Modifier.testTag("filter_tab_${tab.name.lowercase()}"),
        )
      }
    }
  }
}

@Composable
fun ProductCard(
  product: Product,
  isWishlisted: Boolean,
  onClick: () -> Unit,
  onToggleWishlist: () -> Unit,
  onAddToCart: () -> Unit,
  onBuyNow: () -> Unit,
  modifier: Modifier = Modifier,
  isSponsored: Boolean = false,
) {
  val brand = LocalStoreBrandColors.current
  val priceLabel = remember(product.price) { "₹${product.price.toInt()}" }
  val mrpLabel = remember(product.mrp) { "₹${product.mrp.toInt()}" }
  val ratingLabel = remember(product.ratingAvg) { "${product.ratingAvg}" }
  val ratingCountLabel = remember(product.ratingCount) { "(${product.ratingCount})" }
  val discountPct = remember(product.price, product.mrp) { product.discountPercent }

  val cardShape = RoundedCornerShape(14.dp)

  Column(
    modifier =
      modifier.fillMaxWidth()
        .clip(cardShape)
        .background(Color.White)
        .border(if (isSponsored) 1.5.dp else 1.dp, if (isSponsored) brand.secondary else Color(0xFFE7E5E4), cardShape)
        .clickable(onClick = onClick)
        .testTag("product_card_${product.id}"),
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(145.dp)) {
      GiftMediaImage(
        imageUri = product.imageUris.firstOrNull(),
        imageResName = product.imageResNames.firstOrNull(),
        contentDescription = product.name,
        modifier = Modifier.fillMaxSize(),
        targetWidthDp = 190.dp,
        targetHeightDp = 150.dp,
      )
      if (discountPct > 0) {
        Text(
          "$discountPct% OFF",
          color = Color.White,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.ExtraBold,
          modifier =
            Modifier.align(Alignment.TopStart)
              .clip(RoundedCornerShape(bottomEnd = 10.dp))
              .background(brand.pinkAccent)
              .padding(horizontal = 7.dp, vertical = 3.dp),
        )
      }
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.align(Alignment.TopEnd)
            .size(48.dp)
            .clickable(onClick = onToggleWishlist)
            .testTag("wishlist_toggle_${product.id}"),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.size(28.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.94f))
              .border(0.75.dp, brand.lightTint, CircleShape),
        ) {
          Icon(
            imageVector = if (isWishlisted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Toggle Wishlist",
            tint = if (isWishlisted) brand.pinkAccent else Color(0xFF64748B),
            modifier = Modifier.size(16.dp),
          )
        }
      }
      if (product.customBadge.isNotBlank() || product.isCustomizable) {
        Row(
          modifier =
            Modifier.align(Alignment.BottomStart)
              .clip(RoundedCornerShape(topEnd = 8.dp))
              .background(Color(0xFF1E293B).copy(alpha = 0.85f))
              .padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(11.dp))
          Text(
            product.customBadge.ifBlank { "Custom" },
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
          )
        }
      }
      if (isSponsored) {
        Row(
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .clip(RoundedCornerShape(topStart = 8.dp))
              .background(Color(0xFF0F172A).copy(alpha = 0.90f))
              .padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Icon(Icons.Rounded.Campaign, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(11.dp))
          Text("Sponsored", color = VerifiedGold, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), fontWeight = FontWeight.Bold)
        }
      }
    }

    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(
        product.name,
        style = MaterialTheme.typography.titleSmall,
        color = brand.darkText,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        minLines = 2,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier =
            Modifier.clip(RoundedCornerShape(5.dp))
              .background(SuccessGreen)
              .padding(horizontal = 5.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(ratingLabel, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
          Icon(Icons.Rounded.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
        }
        Text(ratingCountLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(
          if (product.stock > 0) "In Stock" else "Out of Stock",
          style = MaterialTheme.typography.labelSmall,
          color = if (product.stock > 0) SuccessGreen else Color(0xFFDC2626),
          fontWeight = FontWeight.SemiBold,
        )
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(priceLabel, style = PriceTypography.cardPrice, color = brand.priceColor)
        if (product.mrp > product.price) {
          Text(
            mrpLabel,
            style = PriceTypography.mrpStrikethrough,
            color = Color(0xFF78716C),
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = onAddToCart,
          enabled = product.stock > 0,
          colors = ButtonDefaults.buttonColors(containerColor = brand.primary, contentColor = Color.White),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.weight(1f).height(36.dp).testTag("add_cart_${product.id}"),
        ) {
          Text("Add", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        Button(
          onClick = onBuyNow,
          enabled = product.stock > 0,
          colors = ButtonDefaults.buttonColors(containerColor = brand.shopNowButton, contentColor = Color.White),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.weight(1f).height(36.dp).testTag("buy_now_${product.id}"),
        ) {
          Text("Buy", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
      }
    }
  }
}

@Composable
fun WhyLoveUsSection() {
  val cards =
    remember {
      listOf(
        Triple(Icons.Rounded.PhotoLibrary, "HD Photo Precision", "Vibrant sublimation & laser engraving checked manually before dispatch."),
        Triple(Icons.Rounded.RocketLaunch, "Express Dispatch", "Fast pan-India courier via Shadowfax, Delhivery, Blue Dart & India Post."),
        Triple(Icons.Rounded.Security, "Safe UPI & COD", "Pay securely via GPay, PhonePe, Paytm, Online Gateway or Cash on Delivery."),
        Triple(Icons.Rounded.SupportAgent, "Direct Owner Care", "Instant WhatsApp mockup & support directly from A1 SUVANKAR S."),
      )
    }
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Why Customers Love Us", style = MaterialTheme.typography.titleLarge)
    cards.chunked(2).forEach { row ->
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { (icon, title, desc) ->
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
            modifier = Modifier.weight(1f),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Icon(icon, contentDescription = null, tint = LocalStoreBrandColors.current.primary, modifier = Modifier.size(22.dp))
              Text(title, style = MaterialTheme.typography.titleSmall)
              Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    }
  }
}

@Composable
fun StoreFooter(
  shopConfig: ShopConfig,
  onOpenTrackOrder: () -> Unit,
  onOpenSellerHub: () -> Unit,
  onOpenWebsiteQr: () -> Unit,
  onOpenAndroidApp: () -> Unit,
  onOpenAdminPanel: () -> Unit,
  onWhatsApp: () -> Unit,
) {
  Surface(
    color = Color(0xFF1C1917),
    contentColor = Color.White,
    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(shopConfig.shopName, style = MaterialTheme.typography.titleLarge, color = VerifiedGold)
      Text("${shopConfig.tagline} • Owner: ${shopConfig.ownerName}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
      Text("Phone & WhatsApp: +91 ${shopConfig.phone} • UPI: ${shopConfig.upiId}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
      Text(shopConfig.address, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onOpenTrackOrder, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
          Text("Track Order", style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(onClick = onOpenWebsiteQr, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
          Text("Website QR", style = MaterialTheme.typography.labelMedium)
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onOpenSellerHub, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
          Text("Seller Portal", style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(onClick = onOpenAndroidApp, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
          Text("Android App", style = MaterialTheme.typography.labelMedium)
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onWhatsApp, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)) {
          Text("WhatsApp Support", style = MaterialTheme.typography.labelMedium)
        }
        TextButton(onClick = onOpenAdminPanel, modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColors(contentColor = VerifiedGold)) {
          Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Admin Panel", style = MaterialTheme.typography.labelMedium)
        }
      }
      Spacer(Modifier.height(64.dp))
    }
  }
}

@Composable
fun HomepageReviewsSection(
  reviews: List<ProductReview>,
  products: List<Product>,
  onProductClick: (Product) -> Unit,
) {
  if (reviews.isEmpty()) return
  val prodMap = remember(products) { products.associateBy { it.id } }
  val visibleReviews = remember(reviews) { reviews.take(8) }
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Reviews, contentDescription = null, tint = VerifiedGold)
        Text("Customer Stories & Reviews", style = MaterialTheme.typography.titleLarge)
      }
      Text("${reviews.size} Verified", style = MaterialTheme.typography.labelMedium, color = SuccessGreen, fontWeight = FontWeight.Bold)
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      items(visibleReviews, key = { it.id }) { rev ->
        val prod = prodMap[rev.productId]
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
          modifier = Modifier.width(240.dp).clickable { if (prod != null) onProductClick(prod) },
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Surface(color = SuccessGreen, shape = RoundedCornerShape(4.dp)) {
                Text("${rev.rating}★", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
              }
              Text(rev.customerName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(rev.comment, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (prod != null) {
              Text("Gift: ${prod.name}", style = MaterialTheme.typography.labelSmall, color = LocalStoreBrandColors.current.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }
}
