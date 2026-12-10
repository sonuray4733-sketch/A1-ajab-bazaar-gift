package com.example.ui.modals

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.GiftMediaImage
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen

private enum class SellerPortalTab(val label: String) {
  DASHBOARD("Dashboard"),
  PRODUCTS("Products"),
  ORDERS("Orders"),
  PROFILE("Profile & KYC"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerPortalModal(
  activeSeller: SellerAccount?,
  shopConfig: ShopConfig,
  categories: List<CategoryItem>,
  allProducts: List<Product>,
  allOrders: List<Order>,
  settlementCycles: Pair<SettlementCycleStats, SettlementCycleStats>?,
  onLogin: (String, String) -> Pair<SellerAccount?, String>,
  onRegister: (String, String, String, String, String, String) -> Pair<SellerAccount?, String>,
  onLogout: () -> Unit,
  onSaveProduct: (Product) -> Unit,
  onDeleteProduct: (String) -> Unit,
  onUpdateOrderStatus: (String, OrderStatus) -> Unit,
  onUpdateProfile: (String, String, String, String, String, String, String, String) -> Unit,
  onPersistMedia: (Uri) -> String,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val brand = LocalStoreBrandColors.current
  var isRegisterMode by remember { mutableStateOf(false) }
  var identifier by remember { mutableStateOf("") }
  var pin by remember { mutableStateOf("") }
  var regPhone by remember { mutableStateOf("") }
  var regShop by remember { mutableStateOf("") }
  var regOwner by remember { mutableStateOf("") }
  var regAddress by remember { mutableStateOf("") }
  var authFeedback by remember { mutableStateOf("") }

  var selectedTab by remember { mutableStateOf(SellerPortalTab.DASHBOARD) }
  var editingProduct by remember { mutableStateOf<Product?>(null) }
  var showProductForm by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(if (activeSeller != null) activeSeller.shopName else "Seller Hub")
            if (activeSeller != null) {
              Text("Status: ${activeSeller.status.label}", style = MaterialTheme.typography.labelSmall, color = brand.primary)
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
        },
        actions = {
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
                FilterChip(selected = isRegisterMode, onClick = { isRegisterMode = true; authFeedback = "" }, label = { Text("New Seller Register") })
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
                ) {
                  Text("Sign In to Seller Hub")
                }
              } else {
                Text("Register Your Gift Studio", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = identifier, onValueChange = { identifier = it }, label = { Text("Username *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regPhone, onValueChange = { regPhone = it.filter { c -> c.isDigit() }.take(10) }, label = { Text("10-Digit Mobile *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { Text("Create 4+ Digit PIN *") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regShop, onValueChange = { regShop = it }, label = { Text("Shop / Studio Name *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regOwner, onValueChange = { regOwner = it }, label = { Text("Owner Full Name *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = regAddress, onValueChange = { regAddress = it }, label = { Text("Pickup Address") }, modifier = Modifier.fillMaxWidth())
                Button(
                  onClick = {
                    val (_, msg) = onRegister(identifier, regPhone, pin, regShop, regOwner, regAddress)
                    authFeedback = msg
                  },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Register Seller Account")
                }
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

    val sellerProducts = remember(allProducts, activeSeller.id) { allProducts.filter { it.sellerId == activeSeller.id } }
    val sellerOrders = remember(allOrders, activeSeller.id) {
      allOrders.filter { o -> o.items.any { it.sellerId == activeSeller.id } }
    }

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      ScrollableTabRow(selectedTabIndex = selectedTab.ordinal, edgePadding = 12.dp) {
        SellerPortalTab.entries.forEach { tab ->
          Tab(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            text = { Text(tab.label) },
          )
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
              val totalSales = sellerOrders.filter { it.status != OrderStatus.CANCELLED }.sumOf { o ->
                o.items.filter { it.sellerId == activeSeller.id }.sumOf { it.unitPrice * it.quantity }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SellerStatCard("Total Orders", "${sellerOrders.size}", Modifier.weight(1f))
                SellerStatCard("Gross Sales", "₹${totalSales.toInt()}", Modifier.weight(1f))
              }
              Spacer(Modifier.height(10.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SellerStatCard("Commission", "${activeSeller.commissionPercent.toInt()}%", Modifier.weight(1f))
                SellerStatCard("Wallet", "₹${activeSeller.walletBalance.toInt()}", Modifier.weight(1f))
              }
            }
            if (settlementCycles != null) {
              item {
                Text("7-Day Rolling Settlement Cycles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                SettlementCycleCard(settlementCycles.first)
                Spacer(Modifier.height(8.dp))
                SettlementCycleCard(settlementCycles.second)
              }
            }
          }

          SellerPortalTab.PRODUCTS -> {
            item {
              Button(
                onClick = {
                  editingProduct = null
                  showProductForm = true
                },
                modifier = Modifier.fillMaxWidth().testTag("seller_add_product_button"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add New Gift Product")
              }
            }
            items(sellerProducts, key = { it.id }) { prod ->
              Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  GiftMediaImage(prod.imageUris.firstOrNull(), prod.imageResNames.firstOrNull(), prod.name, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text("₹${prod.price.toInt()} • Stock: ${prod.stock} • ${prod.weightGrams}g ${prod.packageType.label}", style = MaterialTheme.typography.bodySmall)
                  }
                  Switch(
                    checked = prod.stock > 0,
                    onCheckedChange = { inStock ->
                      onSaveProduct(prod.copy(stock = if (inStock) 20 else 0))
                    },
                  )
                  IconButton(onClick = { editingProduct = prod; showProductForm = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                  }
                  IconButton(onClick = { onDeleteProduct(prod.id) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
                  }
                }
              }
            }
          }

          SellerPortalTab.ORDERS -> {
            if (sellerOrders.isEmpty()) {
              item { Text("No orders containing your products yet.") }
            } else {
              items(sellerOrders, key = { it.id }) { o ->
                Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text("${o.id} • ${o.customerName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text(o.status.label, style = MaterialTheme.typography.labelMedium, color = brand.primary)
                    }
                    o.items.filter { it.sellerId == activeSeller.id }.forEach { item ->
                      Text("• ${item.productName} ×${item.quantity}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      listOf(OrderStatus.CONFIRMED, OrderStatus.PROCESSING, OrderStatus.SHIPPED).forEach { st ->
                        FilterChip(
                          selected = o.status == st,
                          onClick = { onUpdateOrderStatus(o.id, st) },
                          label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          SellerPortalTab.PROFILE -> {
            item {
              var sName by remember(activeSeller) { mutableStateOf(activeSeller.shopName) }
              var sAddr by remember(activeSeller) { mutableStateOf(activeSeller.pickupAddress) }
              var sBank by remember(activeSeller) { mutableStateOf(activeSeller.bankAccount) }
              var sIfsc by remember(activeSeller) { mutableStateOf(activeSeller.ifscCode) }
              var sUpi by remember(activeSeller) { mutableStateOf(activeSeller.upiId) }
              var sPan by remember(activeSeller) { mutableStateOf(activeSeller.panNumber) }
              var sAadhaar by remember(activeSeller) { mutableStateOf(activeSeller.aadhaarLast4) }
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = sName, onValueChange = { sName = it }, label = { Text("Shop Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sAddr, onValueChange = { sAddr = it }, label = { Text("Pickup Address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sBank, onValueChange = { sBank = it }, label = { Text("Bank Account Number") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sIfsc, onValueChange = { sIfsc = it }, label = { Text("IFSC Code") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sUpi, onValueChange = { sUpi = it }, label = { Text("Settlement UPI ID") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = sPan, onValueChange = { sPan = it }, label = { Text("PAN Number") }, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = sAadhaar, onValueChange = { sAadhaar = it.take(4) }, label = { Text("Aadhaar Last 4") }, modifier = Modifier.weight(1f))
                }
                Button(
                  onClick = { onUpdateProfile(activeSeller.id, sName, sAddr, sBank, sIfsc, sUpi, sPan, sAadhaar) },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Save Seller Profile & KYC")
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
      onSave = {
        onSaveProduct(it)
        showProductForm = false
      },
      onDismiss = { showProductForm = false },
    )
  }
}

@Composable
private fun SellerStatCard(title: String, value: String, modifier: Modifier = Modifier) {
  Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4)), modifier = modifier) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
    }
  }
}

@Composable
private fun SettlementCycleCard(cycle: SettlementCycleStats) {
  Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(cycle.cycleLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Surface(color = if (cycle.isPaid) Color(0xFFDCFCE7) else Color(0xFFFEF3C7), shape = RoundedCornerShape(6.dp)) {
          Text(
            if (cycle.isPaid) "PAID" else "PENDING",
            color = if (cycle.isPaid) SuccessGreen else Color(0xFFB45309),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Text("Orders: ${cycle.orderCount} • Gross: ₹${cycle.grossSales.toInt()} • Commission: -₹${cycle.commissionAmount.toInt()}", style = MaterialTheme.typography.bodySmall)
      Text("Net Payout: ₹${cycle.netPayout.toInt()}", style = MaterialTheme.typography.titleMedium, color = SuccessGreen, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun SellerProductEditorDialog(
  initial: Product?,
  seller: SellerAccount,
  canAddVideo: Boolean,
  categories: List<CategoryItem>,
  onPersistMedia: (Uri) -> String,
  onSave: (Product) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
  var price by remember { mutableStateOf(initial?.price?.toInt()?.toString().orEmpty()) }
  var mrp by remember { mutableStateOf(initial?.mrp?.toInt()?.toString().orEmpty()) }
  var stock by remember { mutableStateOf((initial?.stock ?: 20).toString()) }
  var catId by remember { mutableStateOf(initial?.categoryId ?: (categories.firstOrNull()?.id ?: "cat_photo")) }
  var imageUris by remember { mutableStateOf(initial?.imageUris.orEmpty()) }
  var videoUrl by remember { mutableStateOf(initial?.videoUrl.orEmpty()) }
  var weight by remember { mutableStateOf((initial?.weightGrams ?: 350).toString()) }
  var length by remember { mutableStateOf((initial?.lengthCm ?: 20).toString()) }
  var width by remember { mutableStateOf((initial?.widthCm ?: 15).toString()) }
  var height by remember { mutableStateOf((initial?.heightCm ?: 10).toString()) }
  var pkgType by remember { mutableStateOf(initial?.packageType ?: PackageType.BOX) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
    if (uris.isNotEmpty()) imageUris = (imageUris + uris.map(onPersistMedia)).distinct()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Seller Product" else "Edit Product") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Title *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() } }, label = { Text("Price ₹ *") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = mrp, onValueChange = { mrp = it.filter { c -> c.isDigit() } }, label = { Text("MRP ₹") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = stock, onValueChange = { stock = it.filter { c -> c.isDigit() } }, label = { Text("Stock") }, modifier = Modifier.weight(1f))
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { c ->
              FilterChip(selected = catId == c.id, onClick = { catId = c.id }, label = { Text(c.name, style = MaterialTheme.typography.labelSmall) })
            }
          }
          OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("Upload Photos (${imageUris.size})")
          }
          if (canAddVideo) {
            OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text("Product Video URL (MP4 / YouTube)") }, modifier = Modifier.fillMaxWidth())
          } else {
            Text("Video uploads disabled by Store Owner for your account.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF78716C))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() } }, label = { Text("Weight(g)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = length, onValueChange = { length = it.filter { c -> c.isDigit() } }, label = { Text("L(cm)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = width, onValueChange = { width = it.filter { c -> c.isDigit() } }, label = { Text("W(cm)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = height, onValueChange = { height = it.filter { c -> c.isDigit() } }, label = { Text("H(cm)") }, modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PackageType.entries.forEach { pt ->
              FilterChip(selected = pkgType == pt, onClick = { pkgType = pt }, label = { Text(pt.label) })
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val pVal = price.toDoubleOrNull() ?: 0.0
          if (name.isNotBlank() && pVal > 0) {
            onSave(
              Product(
                id = initial?.id ?: "prod_${System.currentTimeMillis()}",
                name = name.trim(),
                description = desc.trim(),
                categoryId = catId,
                sellerId = seller.id,
                sellerName = seller.shopName,
                price = pVal,
                mrp = (mrp.toDoubleOrNull() ?: pVal).coerceAtLeast(pVal),
                stock = stock.toIntOrNull() ?: 10,
                isCustomizable = true,
                allowPhotoUpload = true,
                imageResNames = initial?.imageResNames ?: listOf("img_hero_sublimation"),
                imageUris = imageUris,
                videoUrl = if (canAddVideo) videoUrl.trim() else "",
                weightGrams = weight.toIntOrNull() ?: 350,
                lengthCm = length.toIntOrNull() ?: 20,
                widthCm = width.toIntOrNull() ?: 15,
                heightCm = height.toIntOrNull() ?: 10,
                packageType = pkgType,
              )
            )
          }
        }
      ) {
        Text("Save Product")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
