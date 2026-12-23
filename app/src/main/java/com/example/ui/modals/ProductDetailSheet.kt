package com.example.ui.modals

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.WhatsAppGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllCategoriesModal(
  categories: List<CategoryItem>,
  selectedCategoryId: String,
  onSelectCategory: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
      Text("All Gift Categories", style = MaterialTheme.typography.headlineSmall)
      Text("Choose an occasion or custom craft", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.height(12.dp))
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 520.dp)) {
        items(categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
          val selected = cat.id == selectedCategoryId
          Surface(
            color = if (selected) LocalStoreBrandColors.current.primary.copy(alpha = 0.1f) else Color.White,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, if (selected) LocalStoreBrandColors.current.primary else Color(0xFFE7E5E4)),
            modifier = Modifier.fillMaxWidth().clickable {
              onSelectCategory(cat.id)
              onDismiss()
            },
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(LocalStoreBrandColors.current.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(categoryIconFor(cat.iconName), contentDescription = null, tint = LocalStoreBrandColors.current.primary)
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(cat.name, style = MaterialTheme.typography.titleMedium)
                if (cat.bannerSubtitle.isNotBlank()) {
                  Text(cat.bannerSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
              Icon(Icons.Rounded.ChevronRight, contentDescription = null)
            }
          }
        }
      }
      Spacer(Modifier.height(20.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailModal(
  product: Product,
  suggestedProducts: List<Product>,
  wishlistIds: Set<String>,
  shopConfig: ShopConfig,
  reviews: List<ProductReview>,
  isWishlisted: Boolean,
  loggedInCustomer: CustomerAccount?,
  onPersistMedia: (Uri) -> String,
  onToggleWishlist: () -> Unit,
  onToggleWishlistFor: (String) -> Unit,
  onAddToCart: (Int, String, List<String>) -> Unit,
  onAddSuggestedToCart: (Product) -> Unit,
  onBuyNow: (String, List<String>) -> Unit,
  onBuySuggestedNow: (Product) -> Unit,
  onSelectProduct: (Product) -> Unit,
  onSubmitReview: (String, String, Int, String, List<String>) -> Unit,
  onToggleReviewLike: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val brand = LocalStoreBrandColors.current

  val scope = rememberCoroutineScope()
  var quantity by remember(product.id) { mutableIntStateOf(1) }
  var customMessage by remember(product.id) { mutableStateOf("") }
  var customPhotos by remember(product.id) { mutableStateOf<List<String>>(emptyList()) }

  val customPhotoLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
      if (uris.isNotEmpty()) {
        customPhotos = (customPhotos + uris.map(onPersistMedia)).distinct().take(5)
      }
    }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Gift Details", maxLines = 1) },
        navigationIcon = {
          IconButton(onClick = onDismiss) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(
            onClick = { shareProductCatalogLink(context, product, shopConfig) },
            modifier = Modifier.testTag("detail_share_product_button"),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = "Share Gift Product Link")
          }
          IconButton(onClick = onToggleWishlist) {
            Icon(
              if (isWishlisted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = "Wishlist",
              tint = if (isWishlisted) brand.pinkAccent else Color(0xFF64748B),
            )
          }
        },
      )
    },
    bottomBar = {
      Surface(color = Color.White, shadowElevation = 10.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onAddToCart(quantity, customMessage, customPhotos) },
            enabled = product.stock > 0,
            colors = ButtonDefaults.buttonColors(containerColor = brand.primary, contentColor = Color.White),
            modifier = Modifier.weight(1f).height(48.dp).testTag("detail_add_to_cart"),
          ) {
            Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add to Cart")
          }
          Button(
            onClick = { onBuyNow(customMessage, customPhotos) },
            enabled = product.stock > 0,
            colors = ButtonDefaults.buttonColors(containerColor = brand.shopNowButton, contentColor = Color.White),
            modifier = Modifier.weight(1f).height(48.dp).testTag("detail_buy_now"),
          ) {
            Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Buy Now")
          }
        }
      }
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Meesho-Style Swipeable Gallery
      item {
        val allGallery: List<Pair<String?, String?>> =
          remember(product.id, product.imageUris, product.imageResNames) {
            buildList {
              product.imageUris.forEach { add(it to null) }
              product.imageResNames.forEach { add(null to it) }
              if (isEmpty()) add(null to "img_hero_gifts")
            }
          }
        val pagerState = rememberPagerState(initialPage = 0, pageCount = { allGallery.size })
        val thumbRowState = rememberLazyListState()

        LaunchedEffect(product.id) {
          pagerState.scrollToPage(0)
        }
        LaunchedEffect(pagerState.currentPage) {
          if (allGallery.size > 1) {
            thumbRowState.animateScrollToItem(pagerState.currentPage.coerceIn(0, allGallery.lastIndex))
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(276.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFFF5F5F4)),
          ) {
            HorizontalPager(
              state = pagerState,
              beyondViewportPageCount = 1,
              modifier = Modifier.fillMaxSize().testTag("product_image_pager"),
            ) { pageIdx ->
              val pair = allGallery[pageIdx]
              GiftMediaImage(
                imageUri = pair.first,
                imageResName = pair.second,
                contentDescription = "${product.name} photo ${pageIdx + 1}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthDp = 420.dp,
                targetHeightDp = 290.dp,
              )
            }

            if (product.discountPercent > 0) {
              Surface(
                color = brand.pinkAccent,
                shape = RoundedCornerShape(bottomEnd = 12.dp),
                modifier = Modifier.align(Alignment.TopStart),
              ) {
                Text(
                  "${product.discountPercent}% OFF",
                  color = Color.White,
                  style = MaterialTheme.typography.labelLarge,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
              }
            }

            if (allGallery.size > 1) {
              Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).testTag("product_gallery_counter"),
              ) {
                Text(
                  "${pagerState.currentPage + 1}/${allGallery.size}",
                  color = Color.White,
                  style = PriceTypography.ledgerAmount.copy(fontWeight = FontWeight.Bold),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }

              Row(
                modifier =
                  Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                repeat(allGallery.size) { dotIdx ->
                  val active = dotIdx == pagerState.currentPage
                  Box(
                    modifier =
                      Modifier.height(7.dp)
                        .width(if (active) 18.dp else 7.dp)
                        .clip(CircleShape)
                        .background(if (active) Color.White else Color.White.copy(alpha = 0.45f)),
                  )
                }
              }
            }
          }

          if (allGallery.size > 1) {
            LazyRow(
              state = thumbRowState,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              itemsIndexed(allGallery) { idx, pair ->
                val isSelected = idx == pagerState.currentPage
                Box(
                  modifier =
                    Modifier.size(62.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) brand.primary else Color(0xFFD6D3D1),
                        shape = RoundedCornerShape(10.dp),
                      )
                      .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                      .testTag("product_thumb_$idx"),
                ) {
                  GiftMediaImage(
                    pair.first,
                    pair.second,
                    "Thumbnail ${idx + 1}",
                    Modifier.fillMaxSize(),
                    targetWidthDp = 64.dp,
                    targetHeightDp = 64.dp,
                  )
                }
              }
            }
          }
        }
      }

      // Product Video Player Card
      if (product.videoUrl.isNotBlank()) {
        item {
          Surface(
            color = Color(0xFF0F172A),
            contentColor = Color.White,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().clickable { openExternalUrl(context, product.videoUrl) },
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Icon(Icons.Rounded.PlayCircleFilled, contentDescription = "Watch Product Video", tint = VerifiedGold, modifier = Modifier.size(38.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text("Watch Product Demo Video", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                  if (product.videoUrl.contains("youtube") || product.videoUrl.contains("youtu.be")) "YouTube / Shorts Preview"
                  else if (product.videoUrl.contains("vimeo")) "Vimeo Showcase"
                  else "Direct Video Stream",
                  style = MaterialTheme.typography.bodySmall,
                  color = Color.White.copy(alpha = 0.75f),
                )
              }
              Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = Color.White)
            }
          }
        }
      }

      // Title, Price, Seller & Delivery
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(product.name, style = MaterialTheme.typography.headlineSmall)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(color = SuccessGreen, shape = RoundedCornerShape(6.dp)) {
              Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${product.ratingAvg}", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Icon(Icons.Rounded.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
              }
            }
            Text("${product.ratingCount} ratings", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("• Sold by ${product.sellerName}", style = MaterialTheme.typography.labelMedium, color = brand.primary)
          }

          Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(formatInrWhole(product.price), style = PriceTypography.hero, color = brand.primary)
            if (product.mrp > product.price) {
              Text(formatInrWhole(product.mrp), style = PriceTypography.mrpHeroStrikethrough, color = Color(0xFF78716C))
              Text("Save ${formatInrWhole(product.mrp - product.price)}", style = PriceTypography.savingsTag, color = SuccessGreen)
            }
          }

          val deliveryText =
            when (product.deliveryRule) {
              DeliveryRule.FREE -> "FREE Delivery on this gift!"
              DeliveryRule.CUSTOM -> "Delivery Charge: ₹${product.customDeliveryCharge.toInt()}"
              DeliveryRule.DEFAULT -> "Free Delivery above ₹${shopConfig.freeDeliveryAbove.toInt()} (otherwise ₹${shopConfig.defaultDeliveryCharge.toInt()})"
            }
          Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.LocalShipping, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
              Text(deliveryText, style = MaterialTheme.typography.bodySmall, color = Color(0xFF166534), fontWeight = FontWeight.Medium)
            }
          }

          Text(product.description, style = MaterialTheme.typography.bodyLarge)

          // Quantity & Direct WhatsApp Order
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Qty:", style = MaterialTheme.typography.titleMedium)
            FilledTonalIconButton(onClick = { if (quantity > 1) quantity-- }, modifier = Modifier.size(36.dp)) {
              Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
            }
            Text("$quantity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FilledTonalIconButton(onClick = { if (quantity < product.stock) quantity++ }, modifier = Modifier.size(36.dp)) {
              Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
            }
            Spacer(Modifier.weight(1f))
            Button(
              onClick = {
                val msg = "Hi ${shopConfig.shopName}! I want to order: ${product.name} (Qty: $quantity, Price: ₹${(product.price * quantity).toInt()})." +
                  if (customMessage.isNotBlank()) " Custom text: $customMessage" else ""
                openWhatsAppMessage(context, shopConfig.whatsapp, msg)
              },
              colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("WhatsApp Order", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }

      // Gift Customization Card
      if (product.isCustomizable) {
        item {
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, brand.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = brand.primary)
                Text("Personalize Your Gift", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              }
              OutlinedTextField(
                value = customMessage,
                onValueChange = { customMessage = it },
                label = { Text("Custom Name / Date / Wish Message") },
                placeholder = { Text(product.customMessagePlaceholder.ifBlank { "e.g., Happy Anniversary Rohan & Priya • 14 Feb" }) },
                modifier = Modifier.fillMaxWidth().testTag("custom_message_input"),
                maxLines = 3,
              )
              if (product.allowPhotoUpload) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Text("Custom Photos (${customPhotos.size}/5)", style = MaterialTheme.typography.labelLarge)
                  OutlinedButton(
                    onClick = {
                      customPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("upload_custom_photo_button"),
                  ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Upload Photo(s)")
                  }
                }
                if (customPhotos.isNotEmpty()) {
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(customPhotos) { uriStr ->
                      Box(modifier = Modifier.size(68.dp)) {
                        GiftMediaImage(
                          uriStr,
                          null,
                          "Custom upload",
                          Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                          targetWidthDp = 72.dp,
                          targetHeightDp = 72.dp,
                        )
                        IconButton(
                          onClick = { customPhotos = customPhotos - uriStr },
                          modifier = Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)),
                        ) {
                          Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Share Across APKs Card
      item {
        Surface(
          color = Color(0xFFF8FAFC),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, tint = brand.primary)
            Column(modifier = Modifier.weight(1f)) {
              Text("Share Gift with Friends", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text(
                "Anyone with the ${shopConfig.shopName} APK can tap the shared link to open this exact gift!",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            FilledTonalButton(onClick = { shareProductCatalogLink(context, product, shopConfig) }) {
              Text("Share")
            }
          }
        }
      }

      // Reviews Section
      item {
        ProductReviewsSection(
          reviews = reviews,
          loggedInCustomer = loggedInCustomer,
          onPersistMedia = onPersistMedia,
          onSubmitReview = onSubmitReview,
          onToggleReviewLike = onToggleReviewLike,
        )
      }

      // Similar & Suggested Gifts
      if (suggestedProducts.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = brand.primary)
                Text("Similar & Suggested Gifts", style = MaterialTheme.typography.titleLarge)
              }
              Text("${suggestedProducts.size} picks", style = MaterialTheme.typography.labelMedium, color = brand.primary)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(suggestedProducts, key = { it.id }) { sug ->
                val onSugClick = remember(sug.id) { { onSelectProduct(sug) } }
                val onSugWishlist = remember(sug.id) { { onToggleWishlistFor(sug.id) } }
                val onSugAdd = remember(sug.id) { { onAddSuggestedToCart(sug) } }
                val onSugBuy = remember(sug.id) { { onBuySuggestedNow(sug) } }
                ProductCard(
                  product = sug,
                  isWishlisted = wishlistIds.contains(sug.id),
                  onClick = onSugClick,
                  onToggleWishlist = onSugWishlist,
                  onAddToCart = onSugAdd,
                  onBuyNow = onSugBuy,
                  modifier = Modifier.width(176.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProductReviewsSection(
  reviews: List<ProductReview>,
  loggedInCustomer: CustomerAccount?,
  onPersistMedia: (Uri) -> String,
  onSubmitReview: (String, String, Int, String, List<String>) -> Unit,
  onToggleReviewLike: (String) -> Unit,
) {
  var showForm by remember { mutableStateOf(false) }
  var reviewerName by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer?.name.orEmpty()) }
  var reviewerPhone by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer?.phone.orEmpty()) }
  var rating by remember { mutableIntStateOf(5) }
  var comment by remember { mutableStateOf("") }
  var reviewPhotos by remember { mutableStateOf<List<String>>(emptyList()) }

  val photoLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris ->
      if (uris.isNotEmpty()) reviewPhotos = (reviewPhotos + uris.map(onPersistMedia)).distinct().take(3)
    }

  Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Customer Reviews (${reviews.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        TextButton(onClick = { showForm = !showForm }) {
          Text(if (showForm) "Close Form" else "Write a Review")
        }
      }

      if (showForm) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Rating: ", style = MaterialTheme.typography.labelLarge)
            (1..5).forEach { star ->
              IconButton(onClick = { rating = star }, modifier = Modifier.size(34.dp)) {
                Icon(
                  Icons.Rounded.Star,
                  contentDescription = "$star stars",
                  tint = if (star <= rating) VerifiedGold else Color(0xFFD6D3D1),
                )
              }
            }
          }
          OutlinedTextField(value = reviewerName, onValueChange = { reviewerName = it }, label = { Text("Your Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
          OutlinedTextField(value = reviewerPhone, onValueChange = { reviewerPhone = it }, label = { Text("Mobile (for Verified Purchase badge)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
          OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Share your gift & print quality feedback") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
              Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Unboxing Photo (${reviewPhotos.size})")
            }
            Spacer(Modifier.weight(1f))
            Button(
              onClick = {
                if (comment.isNotBlank()) {
                  onSubmitReview(reviewerName, reviewerPhone, rating, comment, reviewPhotos)
                  comment = ""
                  reviewPhotos = emptyList()
                  showForm = false
                }
              }
            ) {
              Text("Submit")
            }
          }
        }
      }

      if (reviews.isEmpty()) {
        Text("Be the first to review this personalized gift!", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      } else {
        reviews.forEach { rev ->
          HorizontalDivider()
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Surface(color = SuccessGreen, shape = RoundedCornerShape(4.dp)) {
                Text("${rev.rating}★", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
              }
              Text(rev.customerName, style = MaterialTheme.typography.titleSmall)
              if (rev.verifiedPurchase) {
                Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(4.dp)) {
                  Text("Verified Purchase", color = SuccessGreen, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                }
              }
            }
            Text(rev.comment, style = MaterialTheme.typography.bodyMedium)
            if (rev.photoUris.isNotEmpty()) {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(rev.photoUris) { u ->
                  GiftMediaImage(
                    u,
                    null,
                    "Unboxing photo",
                    Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)),
                    targetWidthDp = 64.dp,
                    targetHeightDp = 64.dp,
                  )
                }
              }
            }
            TextButton(onClick = { onToggleReviewLike(rev.id) }, contentPadding = PaddingValues(0.dp)) {
              Icon(Icons.Rounded.ThumbUpOffAlt, contentDescription = "Helpful", modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Helpful (${rev.likesCount})", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    }
  }
}
