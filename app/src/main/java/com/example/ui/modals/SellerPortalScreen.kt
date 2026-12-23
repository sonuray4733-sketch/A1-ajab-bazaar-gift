package com.example.ui.modals

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.SellerPerformanceAudit
import com.example.data.model.*
import com.example.data.repository.SellerEarningsSnapshot
import com.example.data.repository.WeeklyPayoutCalculator
import com.example.ui.admin.formatSignedPayoutInr
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.MonthlyGrowthCircleGauge
import com.example.ui.components.OrderItemThumbnailRow
import com.example.ui.components.SaveFeedbackState
import com.example.ui.components.SellerPayoutBreakdownCard
import com.example.ui.components.computeMonthlyGrowth
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VerifiedGold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SellerPortalTab(val label: String) {
  DASHBOARD("Dashboard"),
  ORDERS("Orders"),
  PRODUCTS("Products"),
  PROMOTE("Promote"),
  PROFILE("Profile & KYC"),
}

private enum class SellerTimeFilter(val labelEn: String, val labelBn: String, val days: Int?) {
  TODAY("Today", "আজকের", 1),
  DAYS_7("Last 7 Days", "৭ দিন", 7),
  DAYS_30("Last 30 Days", "৩০ দিন", 30),
  DAYS_365("Last 365 Days", "১ বছর", 365),
  ALL("All Time", "সর্বমোট", null);

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

private enum class SellerOrderFilter(val label: String) {
  ALL("All Orders"),
  PENDING("Pending Processing"),
  SHIPPED("Shipped"),
  DELIVERED("Delivered"),
}

private enum class SellerProductFilter(val label: String) {
  ALL("All"),
  PENDING("Pending Review"),
  LIVE("Live"),
  OUT_OF_STOCK("Out of Stock"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerPortalModal(
  activeSeller: SellerAccount?,
  shopConfig: ShopConfig,
  categories: List<CategoryItem>,
  allProducts: List<Product>,
  allOrders: List<Order>,
  adSettings: AdvertisementSettings,
  promotionCampaigns: List<PromotionCampaign>,
  promotionPayments: List<PromotionPayment>,
  settlementCycles: Pair<SettlementCycleStats, SettlementCycleStats>?,
  payoutRules: PayoutRulesConfig = PayoutRulesConfig(),
  payoutHistory: List<PayoutHistoryRecord> = emptyList(),
  notifications: List<StoreNotification> = emptyList(),
  appLanguage: AppLanguage = AppLanguage.EN,
  onLogin: (String, String) -> Pair<SellerAccount?, String>,
  onRegister: (String, String, String, String, String, String, String) -> Pair<SellerAccount?, String>,
  onLogout: () -> Unit,
  onSaveProduct: suspend (Product) -> Pair<Boolean, String>,
  onToggleStock: suspend (Product) -> Pair<Boolean, String> = { true to "Stock updated!" },
  onDeleteProduct: suspend (String) -> Pair<Boolean, String>,
  onUpdateOrderLogistics: (String, OrderStatus, String, String) -> Unit,
  onUpdateProfile: (String, String, String, String, String, String, String, String, String, String, String, String) -> Unit,
  onSubmitPromotion: (
    product: Product,
    budgetType: AdBudgetType,
    enteredAmount: Double,
    durationDays: Int,
    selectedPackage: CustomPromotionPackage?,
    paymentMethod: AdPaymentMethod,
    transactionRef: String,
  ) -> Pair<Boolean, String>,
  onUpdateCampaignStatus: (String, AdCampaignStatus) -> Boolean,
  onShowMessage: (String) -> Unit,
  onPersistMedia: (Uri) -> String,
  onOpenSellerAiHelp: () -> Unit,
  onStartAiVoiceCall: () -> Unit = {},
  sellerAudit: SellerPerformanceAudit? = null,
  onAskAiAudit: () -> Unit = onOpenSellerAiHelp,
  onRequestCallback: () -> Unit = {},
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val brand = LocalStoreBrandColors.current
  val isBn = appLanguage == AppLanguage.BN
  val assistantName = shopConfig.aiAssistantName.ifBlank { "Riya" }
  var isRegisterMode by remember { mutableStateOf(false) }
  var identifier by remember { mutableStateOf("") }
  var pin by remember { mutableStateOf("") }
  var regPhone by remember { mutableStateOf("") }
  var regShop by remember { mutableStateOf("") }
  var regOwner by remember { mutableStateOf("") }
  var regUpi by remember { mutableStateOf("") }
  var regAddress by remember { mutableStateOf("") }
  var authFeedback by remember { mutableStateOf("") }

  var selectedTab by remember { mutableStateOf(SellerPortalTab.DASHBOARD) }
  var timeFilter by remember { mutableStateOf(SellerTimeFilter.ALL) }
  var orderFilter by remember { mutableStateOf(SellerOrderFilter.ALL) }
  var productFilter by remember { mutableStateOf(SellerProductFilter.ALL) }
  var productSearch by remember { mutableStateOf("") }
  val scope = rememberCoroutineScope()
  var editingProduct by remember { mutableStateOf<Product?>(null) }
  var showProductForm by remember { mutableStateOf(false) }
  var fullPhotoUri by remember { mutableStateOf<String?>(null) }
  var sellerTabSaveState by remember(selectedTab) { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(activeSeller?.shopName ?: "Partner Seller Hub", maxLines = 1)
              if (activeSeller != null && activeSeller.status == SellerStatus.ACTIVE) {
                Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(6.dp)) {
                  Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(12.dp))
                    Text("Verified", color = SuccessGreen, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
            if (activeSeller != null) {
              Text("${activeSeller.ownerName} • Status: ${activeSeller.status.label}", style = MaterialTheme.typography.labelSmall, color = brand.primary)
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
        },
        actions = {
          FilledTonalButton(
            onClick = onOpenSellerAiHelp,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.testTag("seller_ai_help_button"),
          ) {
            Icon(Icons.Rounded.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Live Help", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
          }
          if (activeSeller != null) {
            TextButton(onClick = onLogout) { Text("Logout") }
          }
        },
      )
    },
  ) { padding ->
    if (activeSeller == null) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !isRegisterMode, onClick = { isRegisterMode = false; authFeedback = "" }, label = { Text("Seller Login") })
                FilterChip(selected = isRegisterMode, onClick = { isRegisterMode = true; authFeedback = "" }, label = { Text("Register Seller") })
              }
              if (!isRegisterMode) {
                Text("Partner Seller Sign In", style = MaterialTheme.typography.titleLarge)
                Text("Demo seller: username \"sublimationhub\" • PIN \"1234\"", style = MaterialTheme.typography.bodySmall, color = brand.primary)
                OutlinedTextField(value = identifier, onValueChange = { identifier = it }, label = { Text("Username or 10-Digit Phone") }, modifier = Modifier.fillMaxWidth().testTag("seller_login_user"), singleLine = true)
                OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { Text("PIN") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth().testTag("seller_login_pin"), singleLine = true)
                Button(
                  onClick = {
                    val (_, msg) = onLogin(identifier, pin)
                    authFeedback = msg
                  },
                  modifier = Modifier.fillMaxWidth().testTag("seller_login_submit"),
                ) { Text("Sign In to Seller Hub") }
              } else {
                Text("Register Your Gift Studio", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = regShop, onValueChange = { regShop = it }, label = { Text("Store Name *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regOwner, onValueChange = { regOwner = it }, label = { Text("Owner Name *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = identifier, onValueChange = { identifier = it }, label = { Text("Username *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regPhone, onValueChange = { regPhone = it.filter { c -> c.isDigit() }.take(10) }, label = { Text("10-Digit Phone *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { Text("Create 4+ Digit PIN *") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regUpi, onValueChange = { regUpi = it }, label = { Text("UPI ID (for settlements)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regAddress, onValueChange = { regAddress = it }, label = { Text("Pickup Address") }, modifier = Modifier.fillMaxWidth())
                Button(
                  onClick = {
                    val (_, msg) = onRegister(identifier, regPhone, pin, regShop, regOwner, regAddress, regUpi)
                    authFeedback = msg
                  },
                  modifier = Modifier.fillMaxWidth(),
                ) { Text("Register Seller Account") }
              }
              if (authFeedback.isNotBlank()) {
                Text(authFeedback, style = MaterialTheme.typography.bodySmall, color = brand.primary)
              }
            }
          }
        }
      }
      return@Scaffold
    }

    val productsById = remember(allProducts) { allProducts.associateBy { it.id } }
    val sellerProducts = remember(allProducts, activeSeller.id) { allProducts.filter { it.sellerId == activeSeller.id } }
    val sellerOrders = remember(allOrders, activeSeller.id) { allOrders.filter { o -> o.items.any { it.sellerId == activeSeller.id } } }
    val newPendingCount = remember(sellerOrders) { sellerOrders.count { it.status == OrderStatus.PENDING } }
    val sellerNotifs = remember(notifications, activeSeller.id) {
      notifications.filter { it.isVisibleToSeller(activeSeller.id) }.sortedByDescending { it.createdAt }.take(5)
    }

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      if (newPendingCount > 0) {
        Surface(
          color = Color(0xFFFEF3C7),
          modifier = Modifier.fillMaxWidth().clickable { selectedTab = SellerPortalTab.ORDERS },
        ) {
          Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
            Text("New Order Alert: $newPendingCount pending order(s) waiting for dispatch! Tap to view.", style = MaterialTheme.typography.labelMedium, color = Color(0xFF92400E), fontWeight = FontWeight.Bold)
          }
        }
      }

      ScrollableTabRow(selectedTabIndex = selectedTab.ordinal, edgePadding = 12.dp) {
        SellerPortalTab.entries.forEach { tab ->
          Tab(selected = selectedTab == tab, onClick = { selectedTab = tab }, text = { Text(tab.label) })
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when (selectedTab) {
          SellerPortalTab.DASHBOARD -> {
            item {
              Surface(
                color = Color(0xFF0F172A),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().clickable { onOpenSellerAiHelp() },
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        if (isBn) "সেলার সাপোর্ট ডেস্ক • $assistantName"
                        else "Seller Support Desk • $assistantName",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                      )
                      Text(
                        if (isBn) "৭-দিনের পেমেন্ট, কুরিয়ার AWB, ভিডিও আপলোড বা কাজের ভুল সংশোধনে চ্যাট বা সরাসরি কল করুন"
                        else "Chat or place a direct voice call for 7-day payouts, AWB dispatch, uploads, or account audits",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCBD5E1),
                      )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White)
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                      onClick = onStartAiVoiceCall,
                      colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      modifier = Modifier.weight(1f).testTag("seller_direct_call_button"),
                    ) {
                      Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(if (isBn) "সরাসরি কল করুন" else "Direct AI Call", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                      onClick = onOpenSellerAiHelp,
                      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(if (isBn) "লাইভ চ্যাট" else "Live Chat", style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
              }
            }
            item {
              val sellerMonthlyGrowth = remember(allOrders, activeSeller.id) {
                computeMonthlyGrowth(allOrders, sellerId = activeSeller.id)
              }
              MonthlyGrowthCircleGauge(
                stats = sellerMonthlyGrowth,
                title = "Your Monthly Sales Growth",
                titleBn = "আপনার মাসিক বিক্রি ও গ্রোথ",
                isBn = isBn,
              )
            }
            if (sellerNotifs.isNotEmpty()) {
              item {
                Surface(
                  color = Color.White,
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                      Text(
                        if (isBn) "স্টোর ওনার নোটিফিকেশন (${sellerNotifs.size})" else "Store Owner Notifications (${sellerNotifs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E3A8A),
                      )
                    }
                    sellerNotifs.forEach { n ->
                      Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(8.dp)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(n.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(n.timeLabel, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                          }
                          Text(n.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                        }
                      }
                    }
                  }
                }
              }
            }
            if (sellerAudit != null) {
              item {
                SellerHealthAuditCard(
                  audit = sellerAudit,
                  isBn = isBn,
                  onAskAiFix = onAskAiAudit,
                  onRequestCallback = onRequestCallback,
                )
              }
            }
            item {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SellerTimeFilter.entries) { tf ->
                  FilterChip(
                    selected = timeFilter == tf,
                    onClick = { timeFilter = tf },
                    label = { Text(tf.label(isBn), style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }
            }
            item {
              val cutoff = timeFilter.days?.let { System.currentTimeMillis() - (it.toLong() * 86_400_000L) } ?: 0L
              val rangedOrders = sellerOrders.filter { it.createdAt >= cutoff }
              val earnings = rangedOrders.filter { it.status != OrderStatus.CANCELLED }.sumOf { o ->
                o.items.filter { it.sellerId == activeSeller.id }.sumOf { it.unitPrice * it.quantity }
              }
              val pendCount = rangedOrders.count { it.status in setOf(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING) }
              val shipCount = rangedOrders.count { it.status == OrderStatus.SHIPPED }
              val delivCount = rangedOrders.count { it.status == OrderStatus.DELIVERED }
              val activeProdCount = sellerProducts.count { it.stock > 0 }
              val oosProdCount = sellerProducts.count { it.stock <= 0 }

              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  SellerStatCard("Orders", "${rangedOrders.size}", Modifier.weight(1f))
                  SellerStatCard("Earnings", "₹${earnings.toInt()}", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  SellerStatCard("Pending / Shipped / Deliv", "$pendCount / $shipCount / $delivCount", Modifier.weight(1f))
                  SellerStatCard("Products (Act / OOS)", "${sellerProducts.size} ($activeProdCount/$oosProdCount)", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  SellerStatCard("Wallet Balance", "₹${activeSeller.walletBalance.toInt()}", Modifier.weight(1f))
                  SellerStatCard("Platform Commission", "${activeSeller.commissionPercent.toInt()}%", Modifier.weight(1f))
                }
              }
            }
            item {
              val earningsSnapshot = remember(activeSeller, allOrders, payoutRules, payoutHistory) {
                WeeklyPayoutCalculator.computeSellerEarningsSnapshot(
                  seller = activeSeller,
                  orders = allOrders,
                  rules = payoutRules,
                  payoutHistory = payoutHistory,
                )
              }
              SellerMyEarningsPayoutsCard(snapshot = earningsSnapshot, isBn = isBn)
            }
            if (settlementCycles != null) {
              item {
                Text(
                  if (isBn) "৭-দিনের পেমেন্ট ও কমিশন হিসাব" else "7-Day Settlement & Commission Breakdown",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                SettlementCycleCard(settlementCycles.first, isBn)
                Spacer(Modifier.height(8.dp))
                SettlementCycleCard(settlementCycles.second, isBn)
              }
            }
          }

          SellerPortalTab.ORDERS -> {
            item {
              InlineSaveFeedbackBanner(state = sellerTabSaveState, onDismiss = { sellerTabSaveState = SaveFeedbackState.Idle })
              Spacer(Modifier.height(4.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SellerOrderFilter.entries) { f ->
                  FilterChip(selected = orderFilter == f, onClick = { orderFilter = f }, label = { Text(f.label, style = MaterialTheme.typography.labelSmall) })
                }
              }
            }
            val visibleOrders = sellerOrders.filter { o ->
              when (orderFilter) {
                SellerOrderFilter.ALL -> true
                SellerOrderFilter.PENDING -> o.status in setOf(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING)
                SellerOrderFilter.SHIPPED -> o.status == OrderStatus.SHIPPED
                SellerOrderFilter.DELIVERED -> o.status == OrderStatus.DELIVERED
              }
            }
            if (visibleOrders.isEmpty()) {
              item { Text("No orders match this filter.") }
            } else {
              items(visibleOrders, key = { it.id }) { o ->
                var inlineCourier by remember(o.id, o.courierPartner) { mutableStateOf(o.courierPartner) }
                var inlineAwb by remember(o.id, o.awbNumber) { mutableStateOf(o.awbNumber) }
                var savingOrderLogistics by remember { mutableStateOf(false) }
                Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text("${o.id} • ${o.customerName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text(o.status.label, style = MaterialTheme.typography.labelMedium, color = brand.primary)
                    }
                    Text("Phone: ${o.customerPhone} • ${o.address}, ${o.city} - ${o.pincode}", style = MaterialTheme.typography.bodySmall)
                    o.items.filter { it.sellerId == activeSeller.id }.forEach { item ->
                      OrderItemThumbnailRow(
                        item = item,
                        fallbackProduct = productsById[item.productId],
                        thumbnailSize = 50.dp,
                        onCustomPhotoClick = { uri -> fullPhotoUri = uri },
                      )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      listOf(OrderStatus.CONFIRMED, OrderStatus.PROCESSING, OrderStatus.SHIPPED).forEach { st ->
                        FilterChip(
                          selected = o.status == st,
                          onClick = {
                            onUpdateOrderLogistics(o.id, st, inlineCourier, inlineAwb)
                            sellerTabSaveState = SaveFeedbackState.Success("Order ${o.id} status updated to ${st.label} & synced!")
                          },
                          label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                        )
                      }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                      OutlinedTextField(value = inlineCourier, onValueChange = { inlineCourier = it }, label = { Text("Courier") }, modifier = Modifier.weight(1f), singleLine = true)
                      OutlinedTextField(value = inlineAwb, onValueChange = { inlineAwb = it }, label = { Text("AWB No.") }, modifier = Modifier.weight(1f), singleLine = true)
                      Button(
                        enabled = !savingOrderLogistics,
                        onClick = {
                          if (savingOrderLogistics) return@Button
                          scope.launch {
                            savingOrderLogistics = true
                            delay(160)
                            onUpdateOrderLogistics(o.id, o.status, inlineCourier, inlineAwb)
                            savingOrderLogistics = false
                            sellerTabSaveState = SaveFeedbackState.Success("Order ${o.id} courier/AWB saved & synced!")
                          }
                        },
                      ) {
                        Text(if (savingOrderLogistics) "..." else "Save")
                      }
                    }
                  }
                }
              }
            }
          }

          SellerPortalTab.PRODUCTS -> {
            val pendingProdCount = sellerProducts.count { it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW }
            val liveProdCount = sellerProducts.count { it.isLivePublicly() && it.stock > 0 }
            val oosCount = sellerProducts.count { it.stock <= 0 }
            item {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InlineSaveFeedbackBanner(state = sellerTabSaveState, onDismiss = { sellerTabSaveState = SaveFeedbackState.Idle })
                Surface(
                  color = Color(0xFFFEF3C7),
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                    Text(
                      if (isBn) "নতুন বা এডিট করা প্রোডাক্ট ওনার রিভিউর পর (৭–২৪ ঘণ্টার মধ্যে) স্টোরে লাইভ হবে।"
                      else "New or edited products go through Owner review (7–24 hours) before going live.",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF92400E),
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                }
                Button(
                  onClick = { editingProduct = null; showProductForm = true },
                  modifier = Modifier.fillMaxWidth().testTag("seller_add_product_button"),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text("Add New Gift Product")
                }
                OutlinedTextField(
                  value = productSearch,
                  onValueChange = { productSearch = it },
                  label = { Text("Search your listed products") },
                  leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(SellerProductFilter.entries) { pf ->
                    val labelText =
                      when (pf) {
                        SellerProductFilter.ALL -> "All (${sellerProducts.size})"
                        SellerProductFilter.PENDING -> "Pending ($pendingProdCount)"
                        SellerProductFilter.LIVE -> "Live ($liveProdCount)"
                        SellerProductFilter.OUT_OF_STOCK -> "Out of Stock ($oosCount)"
                      }
                    FilterChip(
                      selected = productFilter == pf,
                      onClick = { productFilter = pf },
                      label = { Text(labelText, style = MaterialTheme.typography.labelSmall) },
                      modifier = Modifier.testTag("seller_prod_filter_${pf.name.lowercase()}"),
                    )
                  }
                }
              }
            }
            val matchedProds =
              sellerProducts
                .filter { prod ->
                  val searchOk = productSearch.isBlank() || prod.name.contains(productSearch, true) || prod.subtitle.contains(productSearch, true)
                  val filterOk =
                    when (productFilter) {
                      SellerProductFilter.ALL -> true
                      SellerProductFilter.PENDING -> prod.approvalStatus == ProductApprovalStatus.PENDING_REVIEW
                      SellerProductFilter.LIVE -> prod.isLivePublicly()
                      SellerProductFilter.OUT_OF_STOCK -> prod.stock <= 0
                    }
                  searchOk && filterOk
                }
                .sortedWith(
                  compareBy<Product> { if (it.approvalStatus == ProductApprovalStatus.PENDING_REVIEW) 0 else 1 }
                    .thenByDescending { it.submittedAt.coerceAtLeast(it.createdAt) }
                )
            if (matchedProds.isEmpty()) {
              item {
                Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
                  Text(
                    if (isBn) "এই ফিল্টারে কোনো প্রোডাক্ট পাওয়া যায়নি। নতুন প্রোডাক্ট যোগ করুন।"
                    else "No products match this filter yet. Tap \"Add New Gift Product\" to list one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                  )
                }
              }
            }
            items(matchedProds, key = { it.id }) { prod ->
              val isPending = prod.approvalStatus == ProductApprovalStatus.PENDING_REVIEW
              val isRejected = prod.approvalStatus == ProductApprovalStatus.REJECTED
              val isOos = prod.stock <= 0
              val (statusBg, statusFg, statusLbl) =
                when (prod.approvalStatus) {
                  ProductApprovalStatus.PENDING_REVIEW -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "Pending Review (7–24h)")
                  ProductApprovalStatus.REJECTED -> Triple(Color(0xFFFEE2E2), Color(0xFFDC2626), "Rejected")
                  ProductApprovalStatus.APPROVED ->
                    if (prod.isEnabled) Triple(Color(0xFFDCFCE7), SuccessGreen, "Approved • Live")
                    else Triple(Color(0xFFF1F5F9), Color(0xFF64748B), "Hidden")
                }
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
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GiftMediaImage(prod.imageUris.firstOrNull(), prod.imageResNames.firstOrNull(), prod.name, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                      Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = statusBg, shape = RoundedCornerShape(4.dp)) {
                          Text(statusLbl, color = statusFg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        if (isOos) {
                          Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(4.dp)) {
                            Text("Out of Stock", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                          }
                        }
                      }
                      Text(
                        "₹${prod.price.toInt()} • ${if (prod.stock > 0) "In Stock (${prod.stock})" else "Out of Stock (0)"} • ${prod.weightGrams}${prod.weightUnit}",
                        style = PriceTypography.ledgerAmount,
                        color = if (isOos) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurface,
                      )
                    }
                    Switch(
                      checked = prod.stock > 0,
                      enabled = sellerTabSaveState !is SaveFeedbackState.Saving,
                      onCheckedChange = { inStock ->
                        scope.launch {
                          sellerTabSaveState = SaveFeedbackState.Saving("Updating stock...")
                          val (ok, msg) = onToggleStock(prod.copy(stock = if (inStock) 20 else 0))
                          sellerTabSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                        }
                      },
                      modifier = Modifier.testTag("seller_stock_switch_${prod.id}"),
                    )
                    IconButton(onClick = { editingProduct = prod; showProductForm = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                    IconButton(
                      enabled = sellerTabSaveState !is SaveFeedbackState.Saving,
                      onClick = {
                        scope.launch {
                          sellerTabSaveState = SaveFeedbackState.Saving("Deleting \"${prod.name}\"...")
                          val (ok, msg) = onDeleteProduct(prod.id)
                          sellerTabSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
                        }
                      },
                    ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626)) }
                  }
                  if (isRejected && prod.rejectionReason.isNotBlank()) {
                    Text(
                      "Owner Note: ${prod.rejectionReason} — Edit & resubmit for approval.",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFFDC2626),
                    )
                  }
                }
              }
            }
          }

          SellerPortalTab.PROMOTE -> {
            item {
              SellerPromoteTabSection(
                activeSeller = activeSeller,
                sellerProducts = sellerProducts,
                shopConfig = shopConfig,
                adSettings = adSettings,
                campaigns = promotionCampaigns,
                payments = promotionPayments,
                onSubmitPromotion = onSubmitPromotion,
                onUpdateCampaignStatus = onUpdateCampaignStatus,
                onShowMessage = onShowMessage,
              )
            }
          }

          SellerPortalTab.PROFILE -> {
            item {
              var sName by remember(activeSeller) { mutableStateOf(activeSeller.shopName) }
              var sOwner by remember(activeSeller) { mutableStateOf(activeSeller.ownerName) }
              var sPhone by remember(activeSeller) { mutableStateOf(activeSeller.phone) }
              var sEmail by remember(activeSeller) { mutableStateOf(activeSeller.email) }
              var sAddr by remember(activeSeller) { mutableStateOf(activeSeller.pickupAddress) }
              var sUpi by remember(activeSeller) { mutableStateOf(activeSeller.upiId) }
              var sHolder by remember(activeSeller) { mutableStateOf(activeSeller.bankAccountHolder) }
              var sBank by remember(activeSeller) { mutableStateOf(activeSeller.bankAccount) }
              var sIfsc by remember(activeSeller) { mutableStateOf(activeSeller.ifscCode) }
              var sPan by remember(activeSeller) { mutableStateOf(activeSeller.panNumber) }
              var sAadhaar by remember(activeSeller) { mutableStateOf(activeSeller.aadhaarLast4) }
              val isSavingProfile = sellerTabSaveState is SaveFeedbackState.Saving

              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InlineSaveFeedbackBanner(state = sellerTabSaveState, onDismiss = { sellerTabSaveState = SaveFeedbackState.Idle })
                OutlinedTextField(value = sName, onValueChange = { sName = it; sellerTabSaveState = SaveFeedbackState.Idle }, label = { Text("Store Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sOwner, onValueChange = { sOwner = it; sellerTabSaveState = SaveFeedbackState.Idle }, label = { Text("Owner Name") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = sPhone, onValueChange = { sPhone = it.filter { c -> c.isDigit() }.take(10); sellerTabSaveState = SaveFeedbackState.Idle }, label = { Text("Phone *") }, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = sEmail, onValueChange = { sEmail = it }, label = { Text("Email") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = sAddr, onValueChange = { sAddr = it }, label = { Text("Pickup Address (for courier pickup)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sUpi, onValueChange = { sUpi = it }, label = { Text("UPI ID") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sHolder, onValueChange = { sHolder = it }, label = { Text("Bank Account Holder Name") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = sBank, onValueChange = { sBank = it }, label = { Text("Bank Account Number") }, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = sIfsc, onValueChange = { sIfsc = it }, label = { Text("IFSC Code") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = sPan, onValueChange = { sPan = it }, label = { Text("PAN Number (KYC)") }, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = sAadhaar, onValueChange = { sAadhaar = it.take(4) }, label = { Text("Aadhaar Last 4") }, modifier = Modifier.weight(1f))
                }
                Button(
                  enabled = !isSavingProfile,
                  onClick = {
                    if (isSavingProfile) return@Button
                    if (sName.isBlank()) {
                      sellerTabSaveState = SaveFeedbackState.Error(if (isBn) "দোকানের নাম লিখুন।" else "Please enter your Store Name.")
                      return@Button
                    }
                    if (sPhone.length != 10) {
                      sellerTabSaveState = SaveFeedbackState.Error(if (isBn) "সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।" else "Please enter a valid 10-digit phone number.")
                      return@Button
                    }
                    scope.launch {
                      sellerTabSaveState = SaveFeedbackState.Saving(if (isBn) "প্রোফাইল সেভ হচ্ছে..." else "Saving seller profile & KYC...")
                      delay(220)
                      onUpdateProfile(activeSeller.id, sName, sOwner, sPhone, sEmail, sAddr, sHolder, sBank, sIfsc, sUpi, sPan, sAadhaar)
                      sellerTabSaveState = SaveFeedbackState.Success(
                        if (isBn) "দোকানের প্রোফাইল ও KYC সেভ ও সিঙ্ক হয়েছে!"
                        else "Store profile, Bank & KYC saved & synced live!",
                      )
                    }
                  },
                  modifier = Modifier.fillMaxWidth().testTag("save_seller_profile_button"),
                ) {
                  if (isSavingProfile) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isBn) "সেভ হচ্ছে..." else "Saving...")
                  } else {
                    Text(if (isBn) "প্রোফাইল, ব্যাংক ও KYC সেভ করুন" else "Save Store Profile, Bank & KYC")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showProductForm && activeSeller != null) {
    SellerProductEditorDialog(
      initial = editingProduct,
      seller = activeSeller,
      canAddVideo = shopConfig.globalSellerVideoEnabled && activeSeller.canAddProductVideos,
      categories = categories.filter { it.id != "all" },
      onPersistMedia = onPersistMedia,
      onSave = { savedProd ->
        showProductForm = false
        productSearch = ""
        productFilter = SellerProductFilter.ALL
        selectedTab = SellerPortalTab.PRODUCTS
        scope.launch {
          sellerTabSaveState = SaveFeedbackState.Saving("Submitting \"${savedProd.name}\" to Owner Review...")
          val (ok, msg) = onSaveProduct(savedProd)
          sellerTabSaveState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
        }
      },
      onDismiss = { showProductForm = false },
    )
  }

  if (fullPhotoUri != null) {
    AlertDialog(
      onDismissRequest = { fullPhotoUri = null },
      title = { Text("Customer Custom Gift Photo") },
      text = {
        GiftMediaImage(fullPhotoUri, null, "Custom photo", Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
      },
      confirmButton = { Button(onClick = { fullPhotoUri = null }) { Text("Close") } },
    )
  }
}

@Composable
private fun SellerStatCard(title: String, value: String, modifier: Modifier = Modifier) {
  Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4)), modifier = modifier) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = PriceTypography.kpiFigure.copy(fontSize = 17.sp), color = LocalStoreBrandColors.current.primary)
    }
  }
}

@Composable
private fun SettlementCycleCard(cycle: SettlementCycleStats, isBn: Boolean) {
  SellerPayoutBreakdownCard(
    cycle = cycle,
    isBn = isBn,
    showMarkPaidButton = false,
  )
}

@Composable
private fun SellerHealthAuditCard(
  audit: SellerPerformanceAudit,
  isBn: Boolean,
  onAskAiFix: () -> Unit,
  onRequestCallback: () -> Unit,
) {
  val scoreColor =
    when {
      audit.healthScore >= 85 -> SuccessGreen
      audit.healthScore >= 65 -> Color(0xFFD97706)
      else -> Color(0xFFDC2626)
    }
  Surface(
    color = Color.White,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.4f)),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            if (isBn) "সেলার পারফরম্যান্স ও কাজের রিপোর্ট" else "Seller Performance & Work Audit",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(audit.statusSummary, style = MaterialTheme.typography.labelSmall, color = scoreColor, fontWeight = FontWeight.SemiBold)
        }
        Surface(color = scoreColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
          Text(
            "${audit.healthScore}%",
            color = scoreColor,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
      if (audit.detectedIssues.isEmpty()) {
        Text(
          if (isBn) "✓ কোনো ভুল নেই—সব অর্ডার, স্টক ও KYC ঠিক আছে!"
          else "✓ No issues detected — orders, stock, and KYC look complete!",
          style = MaterialTheme.typography.bodySmall,
          color = SuccessGreen,
        )
      } else {
        audit.detectedIssues.take(3).forEach { issue ->
          Text("• $issue", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onAskAiFix,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (isBn) "সমাধান দেখুন" else "View Fixes", style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
          onClick = onRequestCallback,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Rounded.PhoneCallback, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("Callback Alert", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
private fun SellerMyEarningsPayoutsCard(
  snapshot: SellerEarningsSnapshot,
  isBn: Boolean,
) {
  var showOrderBreakdown by remember { mutableStateOf(false) }
  val week = snapshot.currentWeekSummary
  val totalDeductions = week.totalCommission + week.totalRtoDeduction
  val lastPaid = snapshot.lastPaidRecord
  val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

  Surface(
    color = Color.White,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
    modifier = Modifier.fillMaxWidth().testTag("seller_my_earnings_payouts_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            if (isBn) "আমার আয় ও পেআউট (শুধুমাত্র দেখার জন্য)" else "My Earnings & Payouts",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF0F172A),
          )
          Text(
            "${snapshot.currentWeekRange.label} • Read-only",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF64748B),
          )
        }
        Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(6.dp)) {
          Text(
            snapshot.rules.rtoSplitMode.label,
            color = SuccessGreen,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      // 3-tile overview: Current Week Est., Total Deductions, Last Paid
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(
          color = if (week.netPayable >= 0.0) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, if (week.netPayable >= 0.0) Color(0xFFBBF7D0) else Color(0xFFFECACA)),
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              if (isBn) "চলতি সপ্তাহের আনুমানিক" else "Current Week Est.",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF475569),
            )
            Text(
              formatSignedPayoutInr(week.netPayable),
              style = PriceTypography.ledgerTotal,
              color = if (week.netPayable >= 0.0) SuccessGreen else Color(0xFFDC2626),
            )
            Text(
              if (week.isNegativeCarryForward) "Carry-forward adj."
              else "${week.deliveredOrderCount} delivered",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = if (week.isNegativeCarryForward) Color(0xFFB45309) else Color(0xFF64748B),
            )
          }
        }

        Surface(
          color = Color(0xFFFEF2F2),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, Color(0xFFFECACA)),
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              if (isBn) "মোট কর্তন" else "Total Deductions",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF475569),
            )
            Text(
              if (totalDeductions > 0.0) "-${formatSignedPayoutInr(totalDeductions)}" else "₹0",
              style = PriceTypography.ledgerTotal,
              color = Color(0xFFDC2626),
            )
            Text(
              "Comm ${formatSignedPayoutInr(week.totalCommission)} • RTO ${formatSignedPayoutInr(week.totalRtoDeduction)}",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = Color(0xFF991B1B),
              maxLines = 1,
            )
          }
        }
      }

      Surface(
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              if (isBn) "শেষ পেমেন্ট প্রাপ্ত" else "Last Paid Amount",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF64748B),
            )
            Text(
              if (lastPaid != null) {
                "${df.format(Date(lastPaid.paidAt))} • UTR: ${lastPaid.transactionId}"
              } else {
                if (isBn) "এখনো কোনো পেআউট সেটেল হয়নি" else "No completed payouts settled yet"
              },
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF334155),
            )
          }
          Text(
            if (lastPaid != null) formatSignedPayoutInr(lastPaid.netPaidAmount) else "₹0",
            style = PriceTypography.ledgerTotal,
            color = if (lastPaid != null && lastPaid.netPaidAmount >= 0.0) SuccessGreen else Color(0xFF475569),
          )
        }
      }

      if (snapshot.allTimeUnpaidSummary.orderLines.isNotEmpty()) {
        OutlinedButton(
          onClick = { showOrderBreakdown = !showOrderBreakdown },
          modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("seller_payout_breakdown_toggle"),
        ) {
          Icon(
            if (showOrderBreakdown) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            if (showOrderBreakdown) "Hide Order-wise Deductions (${snapshot.allTimeUnpaidSummary.orderLines.size})"
            else "View Order-wise Deductions (${snapshot.allTimeUnpaidSummary.orderLines.size})",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }

        if (showOrderBreakdown) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            snapshot.allTimeUnpaidSummary.orderLines.forEach { line ->
              val isRto = line.status == OrderStatus.RTO_RECEIVED
              Surface(
                color = if (isRto) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (isRto) Color(0xFFFECACA) else Color(0xFFE2E8F0)),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      "${line.orderId} • ${line.status.label} (${line.paymentMode})",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = if (isRto) Color(0xFFDC2626) else Color(0xFF0F172A),
                    )
                    Text(
                      if (isRto) {
                        if (line.rtoWaivedByGrace) "1st Weekly RTO Free Grace applied (₹0 deducted)"
                        else "RTO return penalty deducted (${snapshot.rules.rtoSplitMode.label})"
                      } else {
                        "Sale ${formatSignedPayoutInr(line.sellerOrderAmount)} − ${line.platformFeePercent.toInt()}% Comm (${formatSignedPayoutInr(line.commissionAmount)})"
                      },
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF475569),
                    )
                  }
                  Text(
                    if (line.netImpact >= 0.0) "+${formatSignedPayoutInr(line.netImpact)}"
                    else formatSignedPayoutInr(line.netImpact),
                    style = PriceTypography.ledgerAmount,
                    color = if (line.netImpact >= 0.0) SuccessGreen else Color(0xFFDC2626),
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

