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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.MonthlyGrowthCircleGauge
import com.example.ui.components.SaveFeedbackState
import com.example.ui.components.computeMonthlyGrowth
import com.example.ui.components.dialStorePhone
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WhatsAppGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun AdminStaff.hasPerm(perm: String): Boolean = role == AdminRole.OWNER || permissions.contains(perm)

@Composable
fun AdminDashboardTab(
  database: StoreDatabase,
  canManageAppTheme: Boolean = true,
  onNavigate: (AdminPanelTab) -> Unit,
  onAskAiRevenueAudit: () -> Unit = {},
) {
  val nonCancelled = remember(database.orders) { database.orders.filter { it.status != OrderStatus.CANCELLED } }
  val totalRevenue = nonCancelled.sumOf { it.totalAmount }
  val pendingOrders = database.orders.count { it.status == OrderStatus.PENDING || it.status == OrderStatus.CONFIRMED || it.status == OrderStatus.PROCESSING }
  val activeSellers = database.sellers.count { it.status == SellerStatus.ACTIVE }

  val onlineMethods = remember {
    setOf(PaymentMethod.UPI, PaymentMethod.NAVI_UPI, PaymentMethod.PHONEPE, PaymentMethod.RAZORPAY, PaymentMethod.CASHFREE)
  }
  val verifiedPaidOrders = remember(nonCancelled) { nonCancelled.filter { it.paymentStatus == PaymentStatus.PAID } }
  val verifiedPaidTotal = verifiedPaidOrders.sumOf { it.totalAmount }
  val pendingUtrOrders = remember(nonCancelled) {
    nonCancelled.filter { it.paymentMethod in onlineMethods && it.paymentStatus == PaymentStatus.PENDING }
  }
  val pendingUtrTotal = pendingUtrOrders.sumOf { it.totalAmount }
  val codPendingOrders = remember(nonCancelled) {
    nonCancelled.filter { it.paymentMethod == PaymentMethod.COD && it.paymentStatus != PaymentStatus.PAID }
  }
  val codPendingTotal = codPendingOrders.sumOf { it.totalAmount }
  val missingUtrCount = remember(pendingUtrOrders) { pendingUtrOrders.count { it.utrNumber.isBlank() } }
  val duplicateUtrCount = remember(nonCancelled) {
    nonCancelled
      .mapNotNull { it.utrNumber.trim().uppercase().takeIf(String::isNotBlank) }
      .groupingBy { it }
      .eachCount()
      .count { it.value > 1 }
  }

  val ownerMonthlyGrowth = remember(database.orders) { computeMonthlyGrowth(database.orders, sellerId = null) }
  val pendingProductCount = remember(database.products) {
    database.products.count { it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW }
  }
  val unreadAdminNotifs = remember(database.notifications) {
    database.notifications.count { !it.isRead && it.resolvedAudience() == NotificationAudience.ADMIN_ALERT }
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (pendingProductCount > 0) {
      item {
        Surface(
          color = Color(0xFFFEF3C7),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFFF59E0B)),
          modifier = Modifier.fillMaxWidth().clickable { onNavigate(AdminPanelTab.REVIEW_LIVE) },
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.PendingActions, contentDescription = null, tint = Color(0xFFB45309))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "$pendingProductCount Seller Product(s) Waiting Approval",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF78350F),
              )
              Text(
                "Review & verify photos, prices, and seller details before going live.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF92400E),
              )
            }
            FilledTonalButton(onClick = { onNavigate(AdminPanelTab.REVIEW_LIVE) }) {
              Text("Review")
            }
          }
        }
      }
    }

    if (unreadAdminNotifs > 0) {
      item {
        Surface(
          color = Color(0xFFEFF6FF),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFF93C5FD)),
          modifier = Modifier.fillMaxWidth().clickable { onNavigate(AdminPanelTab.NOTIFICATIONS) },
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color(0xFF1D4ED8))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "$unreadAdminNotifs Unread Owner/Seller Notification(s)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E3A8A),
              )
              Text(
                "Tap to audit sent notifications or broadcast to Customers & Sellers.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF1E40AF),
              )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color(0xFF1D4ED8))
          }
        }
      }
    }

    item {
      MonthlyGrowthCircleGauge(
        stats = ownerMonthlyGrowth,
        title = "Monthly Store Growth",
        titleBn = "মাসিক স্টোর গ্রোথ",
      )
    }

    item {
      Surface(
        color = Color(0xFF0F172A),
        contentColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF334155)),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(20.dp))
              Text("Payment & AI Revenue Audit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Surface(color = Color(0xFF1E293B), shape = RoundedCornerShape(8.dp)) {
              Text(
                "${verifiedPaidOrders.size} Paid",
                color = Color(0xFF4ADE80),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(color = Color(0xFF052E16), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Verified Money In", style = MaterialTheme.typography.labelSmall, color = Color(0xFF86EFAC))
                Text("₹${verifiedPaidTotal.toInt()}", style = PriceTypography.kpiFigure, color = Color(0xFF4ADE80))
                Text("${verifiedPaidOrders.size} orders", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
              }
            }
            Surface(color = Color(0xFF451A03), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Pending UTR Check", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
                Text("₹${pendingUtrTotal.toInt()}", style = PriceTypography.kpiFigure, color = Color(0xFFFBBF24))
                Text("${pendingUtrOrders.size} orders", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
              }
            }
            Surface(color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("COD Due", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                Text("₹${codPendingTotal.toInt()}", style = PriceTypography.kpiFigure, color = Color.White)
                Text("${codPendingOrders.size} orders", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
              }
            }
          }

          if (missingUtrCount > 0 || duplicateUtrCount > 0) {
            Surface(color = Color(0xFF7F1D1D), shape = RoundedCornerShape(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                Text(
                  buildString {
                    if (missingUtrCount > 0) append("$missingUtrCount online order(s) missing UTR. ")
                    if (duplicateUtrCount > 0) append("$duplicateUtrCount duplicate UTR detected!")
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFFFEE2E2),
                )
              }
            }
          }

          if (verifiedPaidOrders.isNotEmpty()) {
            Text(
              "Recent Paid Orders: " + verifiedPaidOrders.take(3).joinToString(" • ") { "${it.id} ₹${it.totalAmount.toInt()}" },
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFFCBD5E1),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = { onNavigate(AdminPanelTab.ORDERS) },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
              modifier = Modifier.weight(1f),
            ) {
              Text("Verify UTRs (${pendingUtrOrders.size})", style = MaterialTheme.typography.labelSmall)
            }
            Button(
              onClick = onAskAiRevenueAudit,
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color(0xFF052E16)),
              modifier = Modifier.weight(1f).testTag("admin_ai_revenue_audit_button"),
            ) {
              Icon(Icons.Rounded.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("AI Audit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
            }
          }
        }
      }
    }

    item {
      Text("Store Overview", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DashboardKpiCard("Total Order Value", "₹${totalRevenue.toInt()}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.ORDERS) }
        DashboardKpiCard("Total Orders", "${database.orders.size}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.ORDERS) }
      }
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DashboardKpiCard("Pending Orders", "$pendingOrders", Modifier.weight(1f)) { onNavigate(AdminPanelTab.ORDERS) }
        DashboardKpiCard("Total Products", "${database.products.size}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.PRODUCTS) }
      }
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DashboardKpiCard("Total Customers", "${database.customers.size}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.CUSTOMERS) }
        DashboardKpiCard("Active Sellers", "$activeSellers", Modifier.weight(1f)) { onNavigate(AdminPanelTab.SELLERS) }
      }
      Spacer(Modifier.height(10.dp))
      val chatThreadCount = remember(database.supportChats) {
        database.supportChats.map {
          if (it.participantPhone.length == 10 && it.participantRole != "SELLER") "cust_${it.participantPhone}"
          else it.sessionKey.ifBlank { "guest" }
        }.distinct().size
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DashboardKpiCard("Customer Chats", "$chatThreadCount (${database.supportChats.size} msgs)", Modifier.weight(1f)) {
          onNavigate(AdminPanelTab.CHATS)
        }
        DashboardKpiCard("Total Reviews", "${database.reviews.size}", Modifier.weight(1f)) {
          onNavigate(AdminPanelTab.REVIEWS)
        }
      }
    }

    item {
      Text("Quick Navigation Shortcuts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(8.dp))
      val shortcuts = AdminPanelTab.entries.filter {
        it != AdminPanelTab.DASHBOARD && (it != AdminPanelTab.THEMES || canManageAppTheme)
      }
      shortcuts.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
          row.forEach { tab ->
            val shortcutBadge =
              when (tab) {
                AdminPanelTab.REVIEW_LIVE -> pendingProductCount
                AdminPanelTab.NOTIFICATIONS -> unreadAdminNotifs
                else -> 0
              }
            Surface(
              color = Color.White,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(
                if (shortcutBadge > 0) 1.5.dp else 1.dp,
                if (shortcutBadge > 0) Color(0xFFF59E0B) else Color(0xFFE7E5E4),
              ),
              modifier = Modifier.weight(1f).clickable { onNavigate(tab) }.testTag("shortcut_${tab.name.lowercase()}"),
            ) {
              Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(10.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(tab.icon, contentDescription = null, tint = LocalStoreBrandColors.current.primary, modifier = Modifier.size(20.dp))
                  Text(tab.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (shortcutBadge > 0) {
                  Surface(
                    color = Color(0xFFDC2626),
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                  ) {
                    Text(
                      "$shortcutBadge",
                      color = Color.White,
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                  }
                }
              }
            }
          }
          repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
  }
}

@Composable
private fun DashboardKpiCard(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
  Surface(
    color = Color.White,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
    modifier = modifier.clickable(onClick = onClick),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = PriceTypography.kpiFigure, color = LocalStoreBrandColors.current.primary)
    }
  }
}

private enum class AdminProductModerationFilter(val label: String) {
  ALL("All"),
  PENDING("Pending Review"),
  LIVE("Approved Live"),
  OUT_OF_STOCK("Out of Stock"),
  REJECTED("Rejected"),
}

@Composable
fun AdminProductsTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onSaveProduct: (Product) -> Unit,
  onSaveProductConfirmed: suspend (Product) -> Pair<Boolean, String> = { p ->
    onSaveProduct(p)
    true to "Product \"${p.name}\" saved & synced live!"
  },
  onModerateProduct: (String, Boolean, String) -> Boolean = { _, _, _ -> false },
  onModerateProductConfirmed: suspend (String, Boolean, String) -> Pair<Boolean, String> = { id, approve, reason ->
    val ok = onModerateProduct(id, approve, reason)
    ok to if (ok) "Updated!" else "Failed to update moderation status."
  },
  onDeleteProduct: (String) -> Unit,
  onDeleteProductConfirmed: suspend (String) -> Pair<Boolean, String> = { id ->
    onDeleteProduct(id)
    true to "Product deleted & synced."
  },
  onPersistMedia: (Uri) -> String,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.PRODUCTS_MANAGE)) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("You do not have permission (products:manage) to manage products.")
    }
    return
  }

  val scope = rememberCoroutineScope()
  var search by remember { mutableStateOf("") }
  var selectedCatId by remember { mutableStateOf("all") }
  var modFilter by remember { mutableStateOf(AdminProductModerationFilter.ALL) }
  var editing by remember { mutableStateOf<Product?>(null) }
  var showEditor by remember { mutableStateOf(false) }
  var rejectingProduct by remember { mutableStateOf<Product?>(null) }
  var rejectReasonInput by remember { mutableStateOf("") }
  var productSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  val pendingCount = remember(database.products) {
    database.products.count { it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW }
  }
  val oosCount = remember(database.products) {
    database.products.count { it.stock <= 0 }
  }
  val rejectedCount = remember(database.products) {
    database.products.count { it.approvalStatus == ProductApprovalStatus.REJECTED }
  }

  val filtered = remember(database.products, search, selectedCatId, modFilter) {
    val q = search.trim().lowercase()
    database.products.filter { p ->
      val catOk = selectedCatId == "all" || p.categoryId == selectedCatId
      val modOk =
        when (modFilter) {
          AdminProductModerationFilter.ALL -> true
          AdminProductModerationFilter.PENDING -> p.approvalStatus == ProductApprovalStatus.PENDING_REVIEW
          AdminProductModerationFilter.LIVE -> p.approvalStatus == ProductApprovalStatus.APPROVED
          AdminProductModerationFilter.OUT_OF_STOCK -> p.stock <= 0
          AdminProductModerationFilter.REJECTED -> p.approvalStatus == ProductApprovalStatus.REJECTED
        }
      val qOk =
        q.isBlank() ||
          p.name.lowercase().contains(q) ||
          p.subtitle.lowercase().contains(q) ||
          p.id.lowercase().contains(q) ||
          p.sellerName.lowercase().contains(q) ||
          p.tags.any { it.lowercase().contains(q) }
      catOk && modOk && qOk
    }.sortedWith(
      compareBy<Product> { if (it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW) 0 else 1 }
        .thenByDescending { it.submittedAt.coerceAtLeast(it.createdAt) }
    )
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InlineSaveFeedbackBanner(
          state = productSaveState,
          onDismiss = { productSaveState = SaveFeedbackState.Idle },
        )
        if (pendingCount > 0) {
          Surface(
            color = Color(0xFFFEF3C7),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth().clickable { modFilter = AdminProductModerationFilter.PENDING },
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFFB45309))
              Text(
                "$pendingCount seller product(s) waiting for Owner review (7–24h queue). Tap to inspect & approve.",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF92400E),
              )
            }
          }
        }
        Button(
          onClick = { editing = null; showEditor = true },
          modifier = Modifier.fillMaxWidth().testTag("admin_add_product_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text("Add New Product")
        }
        OutlinedTextField(
          value = search,
          onValueChange = { search = it },
          label = { Text("Search by title, seller, ID, or tags") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(AdminProductModerationFilter.entries) { mf ->
            val lbl =
              when (mf) {
                AdminProductModerationFilter.PENDING -> if (pendingCount > 0) "Pending ($pendingCount)" else mf.label
                AdminProductModerationFilter.OUT_OF_STOCK -> if (oosCount > 0) "Out of Stock ($oosCount)" else mf.label
                AdminProductModerationFilter.REJECTED -> if (rejectedCount > 0) "Rejected ($rejectedCount)" else mf.label
                else -> mf.label
              }
            FilterChip(
              selected = modFilter == mf,
              onClick = { modFilter = mf },
              label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { c ->
            FilterChip(
              selected = selectedCatId == c.id,
              onClick = { selectedCatId = c.id },
              label = { Text(c.name, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
      }
    }

    items(filtered, key = { it.id }) { p ->
      val isPending = p.approvalStatus == ProductApprovalStatus.PENDING_REVIEW
      val isRejected = p.approvalStatus == ProductApprovalStatus.REJECTED
      val isOos = p.stock <= 0
      Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
          if (isPending) 1.5.dp else 1.dp,
          when {
            isPending -> Color(0xFFF59E0B)
            isRejected || isOos -> Color(0xFFFCA5A5)
            else -> Color(0xFFE7E5E4)
          },
        ),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GiftMediaImage(p.imageUris.firstOrNull(), p.imageResNames.firstOrNull(), p.name, Modifier.size(60.dp).clip(RoundedCornerShape(8.dp)))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                val (badgeBg, badgeFg, badgeText) =
                  when {
                    isPending -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "Pending 7–24h")
                    isRejected -> Triple(Color(0xFFFEE2E2), Color(0xFFDC2626), "Rejected")
                    !p.isEnabled -> Triple(Color(0xFFF1F5F9), Color(0xFF64748B), "Hidden")
                    else -> Triple(Color(0xFFDCFCE7), SuccessGreen, "Live")
                  }
                Surface(color = badgeBg, shape = RoundedCornerShape(4.dp)) {
                  Text(badgeText, color = badgeFg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                }
                if (isOos) {
                  Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(4.dp)) {
                    Text("Stock Out", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                  }
                }
              }
              Text(
                "₹${p.price.toInt()} (MRP ₹${p.mrp.toInt()} • ${p.discountPercent}% off) • ${if (isOos) "Out of Stock (0)" else "Stock: ${p.stock}"}",
                style = PriceTypography.ledgerAmount,
                color = if (isOos) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurface,
              )
              Text(
                buildString {
                  if (p.sellerId != "owner") append("Seller: ${p.sellerName} • ")
                  append("${p.weightGrams}${p.weightUnit} ${p.packageType.label}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (isRejected && p.rejectionReason.isNotBlank()) {
                Text("Reason: ${p.rejectionReason}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFDC2626))
              }
            }
            IconButton(onClick = { editing = p; showEditor = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
            IconButton(
              enabled = productSaveState !is SaveFeedbackState.Saving,
              onClick = {
                scope.launch {
                  productSaveState = SaveFeedbackState.Saving("Deleting \"${p.name}\" from Firestore...")
                  val (ok, msg) = onDeleteProductConfirmed(p.id)
                  productSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                  onShowMessage(msg)
                }
              },
            ) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
            }
          }

          Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  if (isOos) "Out of Stock" else "In Stock (${p.stock})",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = if (isOos) Color(0xFFDC2626) else SuccessGreen,
                )
                Switch(
                  checked = p.stock > 0,
                  enabled = productSaveState !is SaveFeedbackState.Saving,
                  onCheckedChange = { inStock ->
                    scope.launch {
                      productSaveState = SaveFeedbackState.Saving("Updating stock for \"${p.name}\"...")
                      val next = p.copy(stock = if (inStock) 20 else 0)
                      val (ok, errMsg) = onSaveProductConfirmed(next)
                      val msg = if (ok) {
                        if (inStock) "\"${p.name}\" set to In Stock (20) & synced!" else "\"${p.name}\" marked Stock Out (0) & synced!"
                      } else errMsg
                      productSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                      onShowMessage(msg)
                    }
                  },
                  modifier = Modifier.testTag("admin_stock_switch_${p.id}"),
                )
              }
              if (p.approvalStatus == ProductApprovalStatus.APPROVED) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(if (p.isEnabled) "Live" else "Hidden", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                  Switch(
                    checked = p.isEnabled,
                    enabled = productSaveState !is SaveFeedbackState.Saving,
                    onCheckedChange = { enabled ->
                      scope.launch {
                        productSaveState = SaveFeedbackState.Saving("Updating visibility for \"${p.name}\"...")
                        val next = p.copy(isEnabled = enabled)
                        val (ok, errMsg) = onSaveProductConfirmed(next)
                        val msg = if (ok) {
                          if (enabled) "\"${p.name}\" is Live!" else "\"${p.name}\" hidden from storefront."
                        } else errMsg
                        productSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                        onShowMessage(msg)
                      }
                    },
                    modifier = Modifier.testTag("admin_live_switch_${p.id}"),
                  )
                }
              }
            }
          }

          if (isPending || isRejected) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                enabled = productSaveState !is SaveFeedbackState.Saving,
                onClick = {
                  scope.launch {
                    productSaveState = SaveFeedbackState.Saving("Approving \"${p.name}\"...")
                    val (ok, msg) = onModerateProductConfirmed(p.id, true, "")
                    productSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                    onShowMessage(msg)
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                modifier = Modifier.weight(1f).testTag("approve_product_${p.id}"),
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
                  modifier = Modifier.weight(1f).testTag("reject_product_${p.id}"),
                ) {
                  Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Reject", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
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
          Text("Provide a short reason for ${targetProd.sellerName} so they can fix \"${targetProd.name}\":", style = MaterialTheme.typography.bodySmall)
          OutlinedTextField(
            value = rejectReasonInput,
            onValueChange = { rejectReasonInput = it },
            label = { Text("Rejection Reason *") },
            placeholder = { Text("e.g., Blurry photo or missing gift description") },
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
              productSaveState = SaveFeedbackState.Saving("Updating \"${target.name}\"...")
              val (ok, msg) = onModerateProductConfirmed(target.id, false, reason)
              productSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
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

  if (showEditor) {
    AdminProductEditorDialog(
      initial = editing,
      categories = database.categories.filter { it.id != "all" },
      allowImages = activeAdmin.hasPerm(AdminPermissions.PRODUCTS_IMAGES),
      allowVideos = activeAdmin.hasPerm(AdminPermissions.PRODUCTS_VIDEO),
      onPersistMedia = onPersistMedia,
      onSave = { savedProd ->
        showEditor = false
        scope.launch {
          productSaveState = SaveFeedbackState.Saving("Saving \"${savedProd.name}\" to Firestore...")
          val (ok, msg) = onSaveProductConfirmed(savedProd.copy(approvalStatus = ProductApprovalStatus.APPROVED, rejectionReason = ""))
          productSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
          onShowMessage(msg)
        }
      },
      onDismiss = { showEditor = false },
    )
  }
}

@Composable
internal fun AdminProductEditorDialog(
  initial: Product?,
  categories: List<CategoryItem>,
  allowImages: Boolean,
  allowVideos: Boolean,
  onPersistMedia: (Uri) -> String,
  onSave: (Product) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var subtitle by remember { mutableStateOf(initial?.subtitle.orEmpty()) }
  var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
  var tagsText by remember { mutableStateOf(initial?.tags?.joinToString(", ").orEmpty()) }
  var catId by remember { mutableStateOf(initial?.categoryId ?: (categories.firstOrNull()?.id ?: "cat_photo")) }
  var mrp by remember { mutableStateOf(initial?.mrp?.toInt()?.toString().orEmpty()) }
  var price by remember { mutableStateOf(initial?.price?.toInt()?.toString().orEmpty()) }
  var stock by remember { mutableStateOf((initial?.stock ?: 25).toString()) }
  var isFeatured by remember { mutableStateOf(initial?.isFeatured ?: true) }
  var isNewArrival by remember { mutableStateOf(initial?.isNewArrival ?: false) }
  var isBestSeller by remember { mutableStateOf(initial?.isBestSeller ?: false) }
  var isMegaDeal by remember { mutableStateOf(initial?.isMegaDeal ?: false) }
  var isOnSale by remember { mutableStateOf(initial?.isOnSale ?: false) }
  var isEnabled by remember { mutableStateOf(initial?.isEnabled ?: true) }
  var isCustom by remember { mutableStateOf(initial?.isCustomizable ?: true) }
  var allowPhoto by remember { mutableStateOf(initial?.allowPhotoUpload ?: true) }
  var customBadge by remember { mutableStateOf(initial?.customBadge.orEmpty()) }
  var customPlaceholder by remember { mutableStateOf(initial?.customMessagePlaceholder ?: "e.g., Happy Anniversary • Custom Photo & Name") }
  var deliveryRule by remember { mutableStateOf(initial?.deliveryRule ?: DeliveryRule.DEFAULT) }
  var customCharge by remember { mutableStateOf((initial?.customDeliveryCharge ?: 0.0).toInt().toString()) }
  var paymentMode by remember { mutableStateOf(initial?.paymentMode ?: ProductPaymentMode.ALL) }
  var allowedPay by remember { mutableStateOf(initial?.allowedPaymentMethods ?: setOf("cod", "upi", "whatsapp")) }
  var imageUris by remember { mutableStateOf(initial?.imageUris.orEmpty()) }
  var imageUrlInput by remember { mutableStateOf("") }
  var videoUrl by remember { mutableStateOf(initial?.videoUrl.orEmpty()) }
  var videoThumbUri by remember { mutableStateOf(initial?.videoThumbnailUri.orEmpty()) }
  var weight by remember { mutableStateOf((initial?.weightGrams ?: 350).toString()) }
  var weightUnit by remember { mutableStateOf(initial?.weightUnit ?: "gm") }
  var length by remember { mutableStateOf((initial?.lengthCm ?: 20).toString()) }
  var width by remember { mutableStateOf((initial?.widthCm ?: 15).toString()) }
  var height by remember { mutableStateOf((initial?.heightCm ?: 10).toString()) }
  var pkgType by remember { mutableStateOf(initial?.packageType ?: PackageType.BOX) }

  val priceNum = price.toDoubleOrNull() ?: 0.0
  val mrpNum = (mrp.toDoubleOrNull() ?: priceNum).coerceAtLeast(priceNum)
  val autoDisc = if (mrpNum > priceNum && mrpNum > 0) (((mrpNum - priceNum) / mrpNum) * 100).toInt() else 0

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
    if (uris.isNotEmpty()) imageUris = (imageUris + uris.map(onPersistMedia)).distinct()
  }
  val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) videoUrl = onPersistMedia(uri)
  }
  val thumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) videoThumbUri = onPersistMedia(uri)
  }

  val scope = rememberCoroutineScope()
  var isSaving by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (initial == null) "Add Product" else "Edit Product") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (validationError.isNotBlank()) {
          item {
            InlineSaveFeedbackBanner(
              state = SaveFeedbackState.Error(validationError),
              onDismiss = { validationError = "" },
            )
          }
        }
        item {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
          OutlinedTextField(value = tagsText, onValueChange = { tagsText = it }, label = { Text("Search Tags (comma separated)") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = mrp, onValueChange = { mrp = it.filter { c -> c.isDigit() } }, label = { Text("Price (MRP) ₹") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() } }, label = { Text("Discount Price ₹ *") }, modifier = Modifier.weight(1f))
          }
          Text("Auto Discount: $autoDisc% OFF • Inventory:", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = stock,
              onValueChange = { stock = it.filter { c -> c.isDigit() } },
              label = { Text("Stock Count (0 = Stock Out)") },
              modifier = Modifier.weight(1f),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              val isOut = (stock.toIntOrNull() ?: 0) <= 0
              Text(if (isOut) "Stock Out" else "In Stock", style = MaterialTheme.typography.labelSmall, color = if (isOut) Color(0xFFDC2626) else SuccessGreen, fontWeight = FontWeight.Bold)
              Switch(
                checked = !isOut,
                onCheckedChange = { inStock -> stock = if (inStock) "20" else "0" },
              )
            }
          }

          Text("Category", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { c -> FilterChip(selected = catId == c.id, onClick = { catId = c.id }, label = { Text(c.name, style = MaterialTheme.typography.labelSmall) }) }
          }

          Text("Visibility & Badges", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(selected = isEnabled, onClick = { isEnabled = !isEnabled }, label = { Text("Enabled") }) }
            item { FilterChip(selected = isFeatured, onClick = { isFeatured = !isFeatured }, label = { Text("Featured") }) }
            item { FilterChip(selected = isNewArrival, onClick = { isNewArrival = !isNewArrival }, label = { Text("New Arrival") }) }
            item { FilterChip(selected = isBestSeller, onClick = { isBestSeller = !isBestSeller }, label = { Text("Best Seller") }) }
            item { FilterChip(selected = isOnSale, onClick = { isOnSale = !isOnSale }, label = { Text("On Sale") }) }
            item { FilterChip(selected = isMegaDeal, onClick = { isMegaDeal = !isMegaDeal }, label = { Text("Mega Deal") }) }
          }

          Text("Gift Customization", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = isCustom, onClick = { isCustom = !isCustom }, label = { Text("isCustomizable") })
            FilterChip(selected = allowPhoto, onClick = { allowPhoto = !allowPhoto }, label = { Text("allowPhotoUpload") })
          }
          OutlinedTextField(value = customBadge, onValueChange = { customBadge = it }, label = { Text("Custom Badge Text") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = customPlaceholder, onValueChange = { customPlaceholder = it }, label = { Text("Custom Message Placeholder") }, modifier = Modifier.fillMaxWidth())

          Text("Per-Product Delivery Rule", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DeliveryRule.entries) { dr -> FilterChip(selected = deliveryRule == dr, onClick = { deliveryRule = dr }, label = { Text(dr.label) }) }
          }
          if (deliveryRule == DeliveryRule.CUSTOM) {
            OutlinedTextField(value = customCharge, onValueChange = { customCharge = it.filter { c -> c.isDigit() } }, label = { Text("Custom Delivery ₹") }, modifier = Modifier.fillMaxWidth())
          }

          Text("Payment Mode & Allowed Methods", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ProductPaymentMode.entries) { pm -> FilterChip(selected = paymentMode == pm, onClick = { paymentMode = pm }, label = { Text(pm.label, style = MaterialTheme.typography.labelSmall) }) }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("cod" to "COD", "upi" to "UPI", "whatsapp" to "WhatsApp").forEach { (k, lbl) ->
              FilterChip(
                selected = allowedPay.contains(k),
                onClick = { allowedPay = if (allowedPay.contains(k)) allowedPay - k else allowedPay + k },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }

          if (allowImages) {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
              Text("Upload Multi-Images (${imageUris.size})")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(value = imageUrlInput, onValueChange = { imageUrlInput = it }, label = { Text("Or Paste Image URL") }, modifier = Modifier.weight(1f), singleLine = true)
              TextButton(onClick = { if (imageUrlInput.isNotBlank()) { imageUris = imageUris + imageUrlInput.trim(); imageUrlInput = "" } }) { Text("Add") }
            }
          }
          if (allowVideos) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedButton(onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }, modifier = Modifier.weight(1f)) {
                Text("Upload Video")
              }
              OutlinedButton(onClick = { thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                Text(if (videoThumbUri.isBlank()) "Video Thumb" else "Thumb Set")
              }
            }
            OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text("Video URL (MP4 / YouTube / Shorts / Vimeo)") }, modifier = Modifier.fillMaxWidth())
          }

          Text("Courier Parcel Logistics", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() } }, label = { Text("Weight") }, modifier = Modifier.weight(1f))
            FilterChip(selected = weightUnit == "gm", onClick = { weightUnit = "gm" }, label = { Text("gm") })
            FilterChip(selected = weightUnit == "kg", onClick = { weightUnit = "kg" }, label = { Text("kg") })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = length, onValueChange = { length = it.filter { c -> c.isDigit() } }, label = { Text("L (cm)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = width, onValueChange = { width = it.filter { c -> c.isDigit() } }, label = { Text("W (cm)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = height, onValueChange = { height = it.filter { c -> c.isDigit() } }, label = { Text("H (cm)") }, modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PackageType.entries.forEach { pt -> FilterChip(selected = pkgType == pt, onClick = { pkgType = pt }, label = { Text(pt.label) }) }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isSaving,
        onClick = {
          if (isSaving) return@Button
          if (name.isBlank()) {
            validationError = "Please enter a Product Name."
            return@Button
          }
          if (priceNum <= 0.0) {
            validationError = "Please enter a valid Discount Price greater than ₹0."
            return@Button
          }
          validationError = ""
          scope.launch {
            isSaving = true
            delay(200)
            onSave(
              (initial ?: Product(id = "prod_${System.currentTimeMillis()}", name = "", description = "", categoryId = catId, price = priceNum, mrp = mrpNum))
                .copy(
                  name = name.trim(),
                  subtitle = subtitle.trim(),
                  description = desc.trim(),
                  tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                  categoryId = catId,
                  price = priceNum,
                  mrp = mrpNum,
                  stock = stock.toIntOrNull() ?: 20,
                  isFeatured = isFeatured,
                  isNewArrival = isNewArrival,
                  isBestSeller = isBestSeller,
                  isMegaDeal = isMegaDeal,
                  isOnSale = isOnSale,
                  isEnabled = isEnabled,
                  isCustomizable = isCustom,
                  allowPhotoUpload = allowPhoto,
                  customBadge = customBadge.trim(),
                  customMessagePlaceholder = customPlaceholder.trim(),
                  deliveryRule = deliveryRule,
                  customDeliveryCharge = customCharge.toDoubleOrNull() ?: 0.0,
                  paymentMode = paymentMode,
                  allowedPaymentMethods = allowedPay,
                  imageResNames = initial?.imageResNames ?: listOf("img_hero_gifts"),
                  imageUris = imageUris,
                  videoUrl = videoUrl.trim(),
                  videoThumbnailUri = videoThumbUri,
                  weightGrams = weight.toIntOrNull() ?: 350,
                  weightUnit = weightUnit,
                  lengthCm = length.toIntOrNull() ?: 20,
                  widthCm = width.toIntOrNull() ?: 15,
                  heightCm = height.toIntOrNull() ?: 10,
                  packageType = pkgType,
                )
            )
            isSaving = false
          }
        }
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
          Spacer(Modifier.width(6.dp))
          Text("Saving...")
        } else {
          Text("Save Product")
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } },
  )
}

@Composable
fun AdminCustomersTab(
  database: StoreDatabase,
  onOpenCustomerChat: (String) -> Unit = {},
) {
  val context = LocalContext.current
  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (database.customers.isEmpty()) {
      item { Text("No registered or checkout customers yet.") }
    } else {
      items(database.customers, key = { it.phone }) { c ->
        val custOrders = database.orders.filter { it.customerPhone == c.phone && it.status != OrderStatus.CANCELLED }
        val spend = custOrders.sumOf { it.totalAmount }
        val custChats = remember(database.supportChats, c.phone) {
          if (c.phone.length == 10) {
            database.supportChats.filter {
              it.participantPhone == c.phone || it.sessionKey == "cust_${c.phone}"
            }
          } else emptyList()
        }
        val lastChat = custChats.lastOrNull()
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(c.name.ifBlank { "Customer" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("+91 ${c.phone}" + if (c.email.isNotBlank()) " • ${c.email}" else "", style = MaterialTheme.typography.bodySmall)
                val fullAddr = listOf(c.address, c.city, c.pincode).filter { it.isNotBlank() }.joinToString(", ")
                if (fullAddr.isNotBlank()) Text(fullAddr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Column(horizontalAlignment = Alignment.End) {
                Text("${custOrders.size} Orders", style = MaterialTheme.typography.labelMedium)
                Text("₹${spend.toInt()}", style = MaterialTheme.typography.titleSmall, color = LocalStoreBrandColors.current.primary, fontWeight = FontWeight.Bold)
              }
            }
            if (custChats.isNotEmpty() && lastChat != null) {
              Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      "${custChats.size} Support Messages",
                      style = MaterialTheme.typography.labelSmall,
                      color = LocalStoreBrandColors.current.primary,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      lastChat.messageText,
                      style = MaterialTheme.typography.bodySmall,
                      color = Color(0xFF475569),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  TextButton(onClick = { onOpenCustomerChat(c.phone) }) {
                    Text("View Chat")
                  }
                }
              }
            }
            if (c.phone.length == 10) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                  onClick = { openWhatsAppMessage(context, c.phone, "Hello ${c.name.ifBlank { "Customer" }}! Greetings from ${database.shopConfig.shopName}.") },
                  modifier = Modifier.weight(1f),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(15.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("WhatsApp", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                  onClick = { dialStorePhone(context, c.phone) },
                  modifier = Modifier.weight(1f),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(15.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Call", style = MaterialTheme.typography.labelSmall)
                }
                if (custChats.isNotEmpty()) {
                  OutlinedButton(
                    onClick = { onOpenCustomerChat(c.phone) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  ) {
                    Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Chats", style = MaterialTheme.typography.labelSmall)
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

@Composable
fun AdminReviewsTab(database: StoreDatabase, onDeleteReview: (String) -> Unit) {
  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (database.reviews.isEmpty()) {
      item { Text("No product reviews yet.") }
    } else {
      items(database.reviews, key = { it.id }) { rev ->
        val prodName = database.products.firstOrNull { it.id == rev.productId }?.name ?: rev.productId
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("${rev.customerName} (${rev.rating}★)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  if (rev.verifiedPurchase) {
                    Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(4.dp)) {
                      Text("Verified Purchase", color = SuccessGreen, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                  }
                }
                Text("Product: $prodName", style = MaterialTheme.typography.labelSmall, color = LocalStoreBrandColors.current.primary)
              }
              IconButton(onClick = { onDeleteReview(rev.id) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Review", tint = Color(0xFFDC2626))
              }
            }
            Text(rev.comment, style = MaterialTheme.typography.bodySmall)
            if (rev.photoUris.isNotEmpty()) {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(rev.photoUris) { uri ->
                  GiftMediaImage(uri, null, "Customer unboxing photo", Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
                }
              }
            }
          }
        }
      }
    }
  }
}
