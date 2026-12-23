package com.example.ui.admin

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.SaveFeedbackState
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class ReviewLiveFilter(val label: String) {
  PENDING("Pending Review"),
  SELLER_ALL("All Seller Uploads"),
  LIVE_NOW("Live on Store"),
  OUT_OF_STOCK("Out of Stock"),
  REJECTED("Rejected"),
}

@Composable
fun AdminReviewLivePreviewTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onSaveProduct: (Product) -> Unit,
  onSaveProductConfirmed: suspend (Product) -> Pair<Boolean, String> = { p ->
    onSaveProduct(p)
    true to "Product \"${p.name}\" saved & synced!"
  },
  onModerateProduct: (String, Boolean, String) -> Boolean,
  onModerateProductConfirmed: suspend (String, Boolean, String) -> Pair<Boolean, String> = { id, approve, reason ->
    val ok = onModerateProduct(id, approve, reason)
    ok to if (ok) "Updated!" else "Failed to update moderation status."
  },
  onDeleteProduct: (String) -> Unit,
  onDeleteProductConfirmed: suspend (String) -> Pair<Boolean, String> = { id ->
    onDeleteProduct(id)
    true to "Product deleted from store."
  },
  onPersistMedia: (Uri) -> String,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.PRODUCTS_MANAGE)) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("You do not have permission (products:manage) to review or publish products.")
    }
    return
  }

  val scope = rememberCoroutineScope()

  val pendingCount = remember(database.products) {
    database.products.count { it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW }
  }
  val sellerUploadsCount = remember(database.products) {
    database.products.count { it.sellerId != "owner" && it.sellerId.isNotBlank() }
  }
  val liveCount = remember(database.products) {
    database.products.count { it.isLivePublicly() }
  }
  val oosCount = remember(database.products) {
    database.products.count { it.stock <= 0 }
  }
  val rejectedCount = remember(database.products) {
    database.products.count { it.approvalStatus == ProductApprovalStatus.REJECTED }
  }

  var filter by remember {
    mutableStateOf(
      if (database.products.any { it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW }) {
        ReviewLiveFilter.PENDING
      } else {
        ReviewLiveFilter.SELLER_ALL
      }
    )
  }
  var selectedSellerId by remember { mutableStateOf("all") }
  var searchQuery by remember { mutableStateOf("") }
  var previewProductId by remember { mutableStateOf<String?>(null) }
  var fullZoomPhoto by remember { mutableStateOf<Pair<String?, String?>?>(null) }
  var editingProduct by remember { mutableStateOf<Product?>(null) }
  var showEditor by remember { mutableStateOf(false) }
  var rejectingProduct by remember { mutableStateOf<Product?>(null) }
  var rejectReasonInput by remember { mutableStateOf("") }
  var feedbackState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  val sellerMap = remember(database.sellers) { database.sellers.associateBy { it.id } }
  val categoryMap = remember(database.categories) { database.categories.associateBy { it.id } }
  val sellerOptions = remember(database.products, database.sellers) {
    val idsWithProds = database.products.mapNotNull { it.sellerId.takeIf { sid -> sid.isNotBlank() && sid != "owner" } }.distinct()
    idsWithProds.map { sid ->
      sid to (sellerMap[sid]?.shopName ?: database.products.firstOrNull { it.sellerId == sid }?.sellerName.orEmpty().ifBlank { sid })
    }
  }

  val filteredProducts = remember(database.products, filter, selectedSellerId, searchQuery) {
    val q = searchQuery.trim().lowercase()
    database.products
      .filter { p ->
        val statusOk =
          when (filter) {
            ReviewLiveFilter.PENDING -> p.approvalStatus == ProductApprovalStatus.PENDING_REVIEW
            ReviewLiveFilter.SELLER_ALL -> p.sellerId != "owner" && p.sellerId.isNotBlank()
            ReviewLiveFilter.LIVE_NOW -> p.isLivePublicly()
            ReviewLiveFilter.OUT_OF_STOCK -> p.stock <= 0
            ReviewLiveFilter.REJECTED -> p.approvalStatus == ProductApprovalStatus.REJECTED
          }
        val sellerOk = selectedSellerId == "all" || p.sellerId == selectedSellerId
        val qOk =
          q.isBlank() ||
            p.name.lowercase().contains(q) ||
            p.sellerName.lowercase().contains(q) ||
            p.subtitle.lowercase().contains(q) ||
            p.description.lowercase().contains(q) ||
            p.id.lowercase().contains(q)
        statusOk && sellerOk && qOk
      }
      .sortedWith(
        compareBy<Product> { if (it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW) 0 else 1 }
          .thenByDescending { it.submittedAt.coerceAtLeast(it.createdAt) }
      )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("admin_review_live_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InlineSaveFeedbackBanner(
          state = feedbackState,
          onDismiss = { feedbackState = SaveFeedbackState.Idle },
        )
        Surface(
          color = Color(0xFF0F172A),
          contentColor = Color.White,
          shape = RoundedCornerShape(14.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.Rounded.FactCheck, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Review & Live Preview Portal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
              Text(
                "Inspect seller product uploads, photos, stock status, & storefront card preview before publishing live.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
              )
            }
            if (pendingCount > 0) {
              Surface(color = Color(0xFFF59E0B), shape = RoundedCornerShape(8.dp)) {
                Text(
                  "$pendingCount Pending",
                  color = Color(0xFF1C1917),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Search product, seller shop, or description") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(ReviewLiveFilter.entries) { f ->
            val count =
              when (f) {
                ReviewLiveFilter.PENDING -> pendingCount
                ReviewLiveFilter.SELLER_ALL -> sellerUploadsCount
                ReviewLiveFilter.LIVE_NOW -> liveCount
                ReviewLiveFilter.OUT_OF_STOCK -> oosCount
                ReviewLiveFilter.REJECTED -> rejectedCount
              }
            FilterChip(
              selected = filter == f,
              onClick = { filter = f },
              label = { Text("${f.label} ($count)", style = MaterialTheme.typography.labelSmall) },
              modifier = Modifier.testTag("review_filter_${f.name.lowercase()}"),
            )
          }
        }

        if (sellerOptions.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = selectedSellerId == "all",
                onClick = { selectedSellerId = "all" },
                label = { Text("All Sellers", style = MaterialTheme.typography.labelSmall) },
              )
            }
            items(sellerOptions, key = { it.first }) { (sid, sName) ->
              FilterChip(
                selected = selectedSellerId == sid,
                onClick = { selectedSellerId = sid },
                label = { Text(sName, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
      }
    }

    if (filteredProducts.isEmpty()) {
      item {
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(34.dp))
            Text(
              if (filter == ReviewLiveFilter.PENDING) "No seller products waiting in the Pending Review queue."
              else "No products found for this filter.",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              "Switch tabs above to inspect All Seller Uploads, Live on Store, or Out of Stock products.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      items(filteredProducts, key = { it.id }) { p ->
        val seller = sellerMap[p.sellerId]
        val catName = categoryMap[p.categoryId]?.name ?: p.categoryId
        val isPending = p.approvalStatus == ProductApprovalStatus.PENDING_REVIEW
        val isRejected = p.approvalStatus == ProductApprovalStatus.REJECTED
        val isOos = p.stock <= 0
        val showStorePreview = previewProductId == p.id
        val timestamp = p.submittedAt.takeIf { it > 0L } ?: p.createdAt
        val formattedTime = remember(timestamp) {
          SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(timestamp))
        }

        val mediaItems = remember(p.imageUris, p.imageResNames) {
          buildList {
            p.imageUris.forEach { add(it to p.imageResNames.firstOrNull()) }
            if (p.imageUris.isEmpty()) {
              p.imageResNames.forEach { add(null to it) }
            }
            if (isEmpty()) add(null to "img_hero_gifts")
          }
        }

        Surface(
          color = Color.White,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(
            if (isPending) 1.5.dp else 1.dp,
            when {
              isPending -> Color(0xFFF59E0B)
              isRejected || isOos -> Color(0xFFFCA5A5)
              else -> Color(0xFFE2E8F0)
            },
          ),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                  Text(
                    if (p.sellerId == "owner") "Store Owner" else "Seller: ${seller?.shopName ?: p.sellerName}",
                    color = Color(0xFF1D4ED8),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                  )
                }
                Text(formattedTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              val (badgeBg, badgeFg, badgeLbl) =
                when {
                  isPending -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "Pending Review")
                  isRejected -> Triple(Color(0xFFFEE2E2), Color(0xFFDC2626), "Rejected")
                  !p.isEnabled -> Triple(Color(0xFFF1F5F9), Color(0xFF475569), "Hidden")
                  else -> Triple(Color(0xFFDCFCE7), SuccessGreen, "Live")
                }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isOos) {
                  Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(6.dp)) {
                    Text("Out of Stock", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                  }
                }
                Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                  Text(badgeLbl, color = badgeFg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                }
              }
            }

            // Uploaded Photos Carousel
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(mediaItems) { (uri, resName) ->
                GiftMediaImage(
                  imageUri = uri,
                  imageResName = resName,
                  contentDescription = p.name,
                  modifier =
                    Modifier
                      .size(92.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { fullZoomPhoto = uri to resName },
                )
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              if (p.subtitle.isNotBlank()) {
                Text(p.subtitle, style = MaterialTheme.typography.bodySmall, color = LocalStoreBrandColors.current.primary)
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("₹${p.price.toInt()}", style = PriceTypography.cardPrice, color = LocalStoreBrandColors.current.primary)
                if (p.mrp > p.price) {
                  Text("₹${p.mrp.toInt()}", style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough), color = Color(0xFF94A3B8))
                  Text("${p.discountPercent}% OFF", style = MaterialTheme.typography.labelSmall, color = SuccessGreen, fontWeight = FontWeight.Bold)
                }
                Text("• $catName", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              if (p.description.isNotBlank()) {
                Text(p.description, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569), maxLines = 3, overflow = TextOverflow.Ellipsis)
              }
              Text(
                buildString {
                  append("${p.weightGrams}${p.weightUnit} (${p.lengthCm}x${p.widthCm}x${p.heightCm}cm ${p.packageType.label})")
                  append(" • ${p.deliveryRule.label}")
                  if (p.deliveryRule == DeliveryRule.CUSTOM) append(" (₹${p.customDeliveryCharge.toInt()})")
                  append(" • ${p.paymentMode.label}")
                  if (p.isCustomizable) append(" • Custom Gift")
                  if (p.allowPhotoUpload) append(" + Photo")
                  if (p.videoUrl.isNotBlank()) append(" • Video attached")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (seller != null && seller.phone.isNotBlank()) {
                Text("Seller Contact: ${seller.ownerName} • +91 ${seller.phone}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF334155))
              }
              if (isRejected && p.rejectionReason.isNotBlank()) {
                Text("Rejection Note: ${p.rejectionReason}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFDC2626))
              }
            }

            // Quick Stock Out & Visibility Toggles
            Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Column {
                    Text(if (isOos) "Stock Out (0)" else "In Stock (${p.stock})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (isOos) Color(0xFFDC2626) else SuccessGreen)
                    Text(if (p.isEnabled) "Storefront Visible" else "Storefront Hidden", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Stock", style = MaterialTheme.typography.labelSmall)
                    Switch(
                      checked = p.stock > 0,
                      enabled = feedbackState !is SaveFeedbackState.Saving,
                      onCheckedChange = { inStock ->
                        scope.launch {
                          feedbackState = SaveFeedbackState.Saving("Updating stock for \"${p.name}\"...")
                          val next = p.copy(stock = if (inStock) 20 else 0)
                          val (ok, errMsg) = onSaveProductConfirmed(next)
                          val msg = if (ok) {
                            if (inStock) "\"${p.name}\" marked In Stock (20) & synced!" else "\"${p.name}\" marked Out of Stock (0) & synced!"
                          } else errMsg
                          feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                          onShowMessage(msg)
                        }
                      },
                      modifier = Modifier.testTag("review_stock_switch_${p.id}"),
                    )
                  }
                  if (p.approvalStatus == ProductApprovalStatus.APPROVED) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      Text("Live", style = MaterialTheme.typography.labelSmall)
                      Switch(
                        checked = p.isEnabled,
                        enabled = feedbackState !is SaveFeedbackState.Saving,
                        onCheckedChange = { enabled ->
                          scope.launch {
                            feedbackState = SaveFeedbackState.Saving("Updating visibility for \"${p.name}\"...")
                            val next = p.copy(isEnabled = enabled)
                            val (ok, errMsg) = onSaveProductConfirmed(next)
                            val msg = if (ok) {
                              if (enabled) "\"${p.name}\" is now Live on store!" else "\"${p.name}\" hidden from storefront."
                            } else errMsg
                            feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                            onShowMessage(msg)
                          }
                        },
                        modifier = Modifier.testTag("review_live_switch_${p.id}"),
                      )
                    }
                  }
                }
              }
            }

            // Action Buttons + Live Storefront Card Preview Toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { previewProductId = if (showStorePreview) null else p.id },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              ) {
                Icon(if (showStorePreview) Icons.Rounded.VisibilityOff else Icons.Rounded.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showStorePreview) "Hide Preview" else "Live Preview", style = MaterialTheme.typography.labelSmall)
              }
              OutlinedButton(
                onClick = { editingProduct = p; showEditor = true },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit", style = MaterialTheme.typography.labelSmall)
              }
              IconButton(
                enabled = feedbackState !is SaveFeedbackState.Saving,
                onClick = {
                  scope.launch {
                    feedbackState = SaveFeedbackState.Saving("Deleting \"${p.name}\" from Firestore...")
                    val (ok, msg) = onDeleteProductConfirmed(p.id)
                    feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                    onShowMessage(msg)
                  }
                },
              ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Product", tint = Color(0xFFDC2626))
              }
            }

            if (isPending || isRejected || !p.isEnabled) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                  enabled = feedbackState !is SaveFeedbackState.Saving,
                  onClick = {
                    scope.launch {
                      feedbackState = SaveFeedbackState.Saving("Approving \"${p.name}\"...")
                      val (ok, msg) = onModerateProductConfirmed(p.id, true, "")
                      feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                      onShowMessage(msg)
                    }
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                  modifier = Modifier.weight(1f).testTag("review_approve_${p.id}"),
                ) {
                  Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Approve & Go Live", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                if (!isRejected) {
                  OutlinedButton(
                    onClick = {
                      rejectingProduct = p
                      rejectReasonInput = ""
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.weight(1f).testTag("review_reject_${p.id}"),
                  ) {
                    Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reject", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }

            if (showStorePreview) {
              Surface(
                color = Color(0xFFFDFBF7),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFD6D3D1)),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("CUSTOMER STOREFRONT PREVIEW", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(96.dp).clip(RoundedCornerShape(10.dp))) {
                      GiftMediaImage(p.imageUris.firstOrNull(), p.imageResNames.firstOrNull(), p.name, Modifier.fillMaxSize())
                      if (isOos) {
                        Box(
                          modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                          contentAlignment = Alignment.Center,
                        ) {
                          Text("OUT OF STOCK", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                        }
                      }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                      if (p.customBadge.isNotBlank()) {
                        Surface(color = LocalStoreBrandColors.current.primary.copy(alpha = 0.12f), shape = RoundedCornerShape(4.dp)) {
                          Text(p.customBadge, color = LocalStoreBrandColors.current.primary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                        }
                      }
                      Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                      Text("₹${p.price.toInt()}  ${if (p.mrp > p.price) "(${p.discountPercent}% OFF)" else ""}", style = PriceTypography.cardPrice, color = LocalStoreBrandColors.current.primary)
                      Text(
                        if (isOos) "Out of Stock • Add to Cart disabled" else "In Stock (${p.stock}) • Ready to Buy",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOos) Color(0xFFDC2626) else SuccessGreen,
                        fontWeight = FontWeight.SemiBold,
                      )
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

  rejectingProduct?.let { targetProd ->
    AlertDialog(
      onDismissRequest = { rejectingProduct = null },
      title = { Text("Reject Seller Product") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Provide a clear reason for ${targetProd.sellerName} regarding \"${targetProd.name}\":", style = MaterialTheme.typography.bodySmall)
          OutlinedTextField(
            value = rejectReasonInput,
            onValueChange = { rejectReasonInput = it },
            label = { Text("Rejection Reason *") },
            placeholder = { Text("e.g., Blurry photo or incomplete gift details") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val target = targetProd
            val reason = rejectReasonInput
            rejectingProduct = null
            scope.launch {
              feedbackState = SaveFeedbackState.Saving("Rejecting \"${target.name}\"...")
              val (ok, msg) = onModerateProductConfirmed(target.id, false, reason)
              feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
              onShowMessage(msg)
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
        ) { Text("Confirm Reject") }
      },
      dismissButton = {
        TextButton(onClick = { rejectingProduct = null }) { Text("Cancel") }
      },
    )
  }

  fullZoomPhoto?.let { (uri, resName) ->
    AlertDialog(
      onDismissRequest = { fullZoomPhoto = null },
      title = { Text("Product Photo Preview") },
      text = {
        GiftMediaImage(
          imageUri = uri,
          imageResName = resName,
          contentDescription = "Zoomed photo",
          modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)),
          contentScale = ContentScale.Fit,
        )
      },
      confirmButton = { Button(onClick = { fullZoomPhoto = null }) { Text("Close") } },
    )
  }

  if (showEditor) {
    AdminProductEditorDialog(
      initial = editingProduct,
      categories = database.categories.filter { it.id != "all" },
      allowImages = activeAdmin.hasPerm(AdminPermissions.PRODUCTS_IMAGES),
      allowVideos = activeAdmin.hasPerm(AdminPermissions.PRODUCTS_VIDEO),
      onPersistMedia = onPersistMedia,
      onSave = { savedProd ->
        showEditor = false
        scope.launch {
          feedbackState = SaveFeedbackState.Saving("Saving \"${savedProd.name}\"...")
          val (ok, msg) = onSaveProductConfirmed(savedProd)
          feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
          onShowMessage(msg)
        }
      },
      onDismiss = { showEditor = false },
    )
  }
}
