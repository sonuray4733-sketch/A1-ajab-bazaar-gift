package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.LocalStoreBrandColors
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
) {
  val brand = LocalStoreBrandColors.current
  Surface(color = Color.White, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
    LazyRow(
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      items(categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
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
                .background(if (selected) brand.primary.copy(alpha = 0.14f) else Color(0xFFF5F5F4))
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
                .background(brand.secondary.copy(alpha = 0.18f))
                .border(1.5.dp, brand.secondary, CircleShape),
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
fun HeroBannerCarousel(
  banners: List<HeroBanner>,
  intervalMs: Long,
  pureDesignMode: Boolean,
  onBannerClick: (HeroBanner) -> Unit,
) {
  if (banners.isEmpty()) return
  val sorted = remember(banners) { banners.sortedBy { it.sortOrder } }
  var currentIdx by remember { mutableIntStateOf(0) }
  val safeIdx = currentIdx.coerceIn(0, sorted.lastIndex)

  LaunchedEffect(sorted.size, intervalMs, safeIdx) {
    if (sorted.size > 1) {
      delay(intervalMs.coerceIn(2000L, 12000L))
      currentIdx = (safeIdx + 1) % sorted.size
    }
  }

  val banner = sorted[safeIdx]
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .height(195.dp)
        .clip(RoundedCornerShape(18.dp))
        .clickable { onBannerClick(banner) }
        .testTag("hero_banner_card"),
  ) {
    GiftMediaImage(
      imageUri = banner.mediaUri,
      imageResName = banner.imageResName.ifBlank { "img_hero_gifts" },
      contentDescription = banner.title,
      modifier = Modifier.fillMaxSize(),
      contentScale = ContentScale.Crop,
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

    if (!pureDesignMode) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.25f), Color.Transparent)
              )
            )
      )
      Column(
        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).fillMaxWidth(0.78f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        if (banner.badgeText.isNotBlank()) {
          Surface(color = VerifiedGold, shape = RoundedCornerShape(6.dp)) {
            Text(
              banner.badgeText,
              color = Color(0xFF1C1917),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Text(
          banner.title,
          style = MaterialTheme.typography.titleLarge,
          color = Color.White,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          banner.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = Color.White.copy(alpha = 0.9f),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (sorted.size > 1) {
      Row(
        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        sorted.forEachIndexed { idx, _ ->
          Box(
            modifier =
              Modifier.size(width = if (idx == safeIdx) 18.dp else 7.dp, height = 7.dp)
                .clip(CircleShape)
                .background(if (idx == safeIdx) VerifiedGold else Color.White.copy(alpha = 0.55f))
                .clickable { currentIdx = idx }
          )
        }
      }
    }
  }
}

@Composable
fun TrustBadgesStrip(freeDeliveryAbove: Double) {
  val items =
    listOf(
      Icons.Rounded.LocalShipping to "Free Delivery ₹${freeDeliveryAbove.toInt()}+",
      Icons.Rounded.PhotoCamera to "Custom Photo Print",
      Icons.Rounded.Payments to "COD & UPI Ready",
      Icons.Rounded.VerifiedUser to "100% Quality Check",
    )
  LazyRow(
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(items) { (icon, text) ->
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
fun BestDealsSection(
  products: List<Product>,
  onProductClick: (Product) -> Unit,
  onAddToCart: (Product) -> Unit,
) {
  val deals = remember(products) { products.filter { it.isMegaDeal || it.discountPercent >= 35 }.take(8) }
  if (deals.isEmpty()) return
  val brand = LocalStoreBrandColors.current
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = brand.secondary)
        Text("Best Deals & Flash Offers", style = MaterialTheme.typography.titleLarge)
      }
      Text("Limited Time", style = MaterialTheme.typography.labelMedium, color = brand.button, fontWeight = FontWeight.Bold)
    }
    LazyRow(
      contentPadding = PaddingValues(horizontal = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      items(deals, key = { it.id }) { p ->
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(14.dp),
          shadowElevation = 2.dp,
          border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
          modifier = Modifier.width(172.dp).clickable { onProductClick(p) },
        ) {
          Column {
            Box(modifier = Modifier.fillMaxWidth().height(126.dp)) {
              GiftMediaImage(
                imageUri = p.imageUris.firstOrNull(),
                imageResName = p.imageResNames.firstOrNull(),
                contentDescription = p.name,
                modifier = Modifier.fillMaxSize(),
              )
              if (p.discountPercent > 0) {
                Surface(
                  color = Color(0xFFDC2626),
                  shape = RoundedCornerShape(bottomEnd = 10.dp),
                  modifier = Modifier.align(Alignment.TopStart),
                ) {
                  Text(
                    "${p.discountPercent}% OFF",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                  )
                }
              }
            }
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(p.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("₹${p.price.toInt()}", style = MaterialTheme.typography.titleMedium, color = brand.primary, fontWeight = FontWeight.ExtraBold)
                if (p.mrp > p.price) {
                  Text(
                    "₹${p.mrp.toInt()}",
                    style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                    color = Color(0xFF78716C),
                  )
                }
              }
              Button(
                onClick = { onAddToCart(p) },
                modifier = Modifier.fillMaxWidth().height(34.dp),
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = brand.button),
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
}

@Composable
fun DualPromoBanners(onSelectCategory: (String) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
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
    GiftMediaImage(imageUri = null, imageResName = resName, contentDescription = title, modifier = Modifier.fillMaxSize())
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
  val topCats = remember(categories) { categories.filter { it.id != "all" }.take(6) }
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
    Text("Shop by Occasion & Craft", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(8.dp))
    val rows = topCats.chunked(3)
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
    shadowElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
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
  Surface(
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clickable(onClick = onClick),
  ) {
    Box(
      modifier =
        Modifier.background(
          Brush.linearGradient(listOf(brand.primary, brand.button))
        ).padding(16.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Surface(color = VerifiedGold, shape = RoundedCornerShape(6.dp)) {
            Text(
              config.badge,
              color = Color(0xFF1C1917),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          Text(config.title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text(config.subtitle, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(10.dp))
        Surface(color = Color.White, shape = CircleShape) {
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Explore Offer", tint = brand.primary, modifier = Modifier.padding(10.dp))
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
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
      items(CatalogFilterTab.entries) { tab ->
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
) {
  val brand = LocalStoreBrandColors.current
  Surface(
    color = Color.White,
    shape = RoundedCornerShape(14.dp),
    shadowElevation = 2.dp,
    border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
    modifier = modifier.fillMaxWidth().clickable(onClick = onClick).testTag("product_card_${product.id}"),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().height(145.dp)) {
        GiftMediaImage(
          imageUri = product.imageUris.firstOrNull(),
          imageResName = product.imageResNames.firstOrNull(),
          contentDescription = product.name,
          modifier = Modifier.fillMaxSize(),
        )
        if (product.discountPercent > 0) {
          Surface(
            color = Color(0xFFDC2626),
            shape = RoundedCornerShape(bottomEnd = 10.dp),
            modifier = Modifier.align(Alignment.TopStart),
          ) {
            Text(
              "${product.discountPercent}% OFF",
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
        }
        IconButton(
          onClick = onToggleWishlist,
          modifier =
            Modifier.align(Alignment.TopEnd)
              .padding(6.dp)
              .size(34.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.88f)),
        ) {
          Icon(
            imageVector = if (isWishlisted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Toggle Wishlist",
            tint = if (isWishlisted) Color(0xFFE11D48) else Color(0xFF57534E),
            modifier = Modifier.size(18.dp),
          )
        }
        if (product.isCustomizable) {
          Surface(
            color = Color(0xFF1E293B).copy(alpha = 0.85f),
            shape = RoundedCornerShape(topEnd = 8.dp),
            modifier = Modifier.align(Alignment.BottomStart),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(11.dp))
              Text("Custom", color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp))
            }
          }
        }
      }

      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
          product.name,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          minLines = 2,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(color = SuccessGreen, shape = RoundedCornerShape(5.dp)) {
            Row(
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text("${product.ratingAvg}", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
              Icon(Icons.Rounded.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
            }
          }
          Text("(${product.ratingCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.weight(1f))
          Text(
            if (product.stock > 0) "In Stock" else "Out of Stock",
            style = MaterialTheme.typography.labelSmall,
            color = if (product.stock > 0) SuccessGreen else Color(0xFFDC2626),
            fontWeight = FontWeight.SemiBold,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("₹${product.price.toInt()}", style = MaterialTheme.typography.titleMedium, color = brand.primary, fontWeight = FontWeight.ExtraBold)
          if (product.mrp > product.price) {
            Text(
              "₹${product.mrp.toInt()}",
              style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
              color = Color(0xFF78716C),
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = onAddToCart,
            enabled = product.stock > 0,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f).height(36.dp).testTag("add_cart_${product.id}"),
          ) {
            Text("Add", style = MaterialTheme.typography.labelMedium, maxLines = 1)
          }
          Button(
            onClick = onBuyNow,
            enabled = product.stock > 0,
            colors = ButtonDefaults.buttonColors(containerColor = brand.button),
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
}

@Composable
fun WhyLoveUsSection() {
  val cards =
    listOf(
      Triple(Icons.Rounded.PhotoLibrary, "HD Photo Precision", "Vibrant sublimation & laser engraving checked manually before dispatch."),
      Triple(Icons.Rounded.RocketLaunch, "Express Dispatch", "Fast pan-India courier via Shadowfax, Delhivery, Blue Dart & India Post."),
      Triple(Icons.Rounded.Security, "Safe UPI & COD", "Pay securely via GPay, PhonePe, Paytm, Online Gateway or Cash on Delivery."),
      Triple(Icons.Rounded.SupportAgent, "Direct Owner Care", "Instant WhatsApp mockup & support directly from A1 SUVANKAR S."),
    )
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
