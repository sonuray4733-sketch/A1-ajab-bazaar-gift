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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.DeterministicBarcode
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.shareOrderReceiptText
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen

fun AdminStaff.hasPerm(perm: String): Boolean = role == AdminRole.OWNER || permissions.contains(perm)

@Composable
fun AdminDashboardTab(database: StoreDatabase, onNavigate: (AdminPanelTab) -> Unit) {
  val totalRevenue = database.orders.filter { it.status != OrderStatus.CANCELLED }.sumOf { it.totalAmount }
  val pendingOrders = database.orders.count { it.status == OrderStatus.PENDING }
  val activeSellers = database.sellers.count { it.status == SellerStatus.ACTIVE }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      Text("Store Overview", style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DashboardKpiCard("Revenue", "₹${totalRevenue.toInt()}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.ORDERS) }
        DashboardKpiCard("Orders", "${database.orders.size}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.ORDERS) }
      }
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DashboardKpiCard("Pending Orders", "$pendingOrders", Modifier.weight(1f)) { onNavigate(AdminPanelTab.ORDERS) }
        DashboardKpiCard("Products", "${database.products.size}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.PRODUCTS) }
      }
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DashboardKpiCard("Customers", "${database.customers.size}", Modifier.weight(1f)) { onNavigate(AdminPanelTab.CUSTOMERS) }
        DashboardKpiCard("Active Sellers", "$activeSellers", Modifier.weight(1f)) { onNavigate(AdminPanelTab.SELLERS) }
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
      Text(value, style = MaterialTheme.typography.headlineSmall, color = LocalStoreBrandColors.current.primary, fontWeight = FontWeight.ExtraBold)
    }
  }
}

@Composable
fun AdminProductsTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onSaveProduct: (Product) -> Unit,
  onDeleteProduct: (String) -> Unit,
  onPersistMedia: (Uri) -> String,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.PRODUCTS_MANAGE)) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("You do not have permission to manage products.")
    }
    return
  }

  var editing by remember { mutableStateOf<Product?>(null) }
  var showEditor by remember { mutableStateOf(false) }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Button(
        onClick = { editing = null; showEditor = true },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("Add Store Product")
      }
    }
    items(database.products, key = { it.id }) { p ->
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          GiftMediaImage(p.imageUris.firstOrNull(), p.imageResNames.firstOrNull(), p.name, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
          Column(modifier = Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text("₹${p.price.toInt()} (MRP ₹${p.mrp.toInt()}) • Stock: ${p.stock} • ${p.sellerName}", style = MaterialTheme.typography.bodySmall)
          }
          IconButton(onClick = { editing = p; showEditor = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
          IconButton(onClick = { onDeleteProduct(p.id); onShowMessage("Product deleted") }) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
          }
        }
      }
    }
  }

  if (showEditor) {
    AdminProductEditorDialog(
      initial = editing,
      categories = database.categories.filter { it.id != "all" },
      allowImages = activeAdmin.hasPerm(AdminPermissions.PRODUCTS_IMAGES),
      allowVideos = activeAdmin.hasPerm(AdminPermissions.PRODUCTS_VIDEO),
      onPersistMedia = onPersistMedia,
      onSave = {
        onSaveProduct(it)
        showEditor = false
        onShowMessage("Product saved!")
      },
      onDismiss = { showEditor = false },
    )
  }
}

@Composable
private fun AdminProductEditorDialog(
  initial: Product?,
  categories: List<CategoryItem>,
  allowImages: Boolean,
  allowVideos: Boolean,
  onPersistMedia: (Uri) -> String,
  onSave: (Product) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
  var catId by remember { mutableStateOf(initial?.categoryId ?: (categories.firstOrNull()?.id ?: "cat_photo")) }
  var price by remember { mutableStateOf(initial?.price?.toInt()?.toString().orEmpty()) }
  var mrp by remember { mutableStateOf(initial?.mrp?.toInt()?.toString().orEmpty()) }
  var stock by remember { mutableStateOf((initial?.stock ?: 25).toString()) }
  var isBestSeller by remember { mutableStateOf(initial?.isBestSeller ?: false) }
  var isMegaDeal by remember { mutableStateOf(initial?.isMegaDeal ?: false) }
  var isCustom by remember { mutableStateOf(initial?.isCustomizable ?: true) }
  var allowPhoto by remember { mutableStateOf(initial?.allowPhotoUpload ?: true) }
  var deliveryRule by remember { mutableStateOf(initial?.deliveryRule ?: DeliveryRule.DEFAULT) }
  var customCharge by remember { mutableStateOf((initial?.customDeliveryCharge ?: 0.0).toInt().toString()) }
  var paymentMode by remember { mutableStateOf(initial?.paymentMode ?: ProductPaymentMode.ALL) }
  var imageUris by remember { mutableStateOf(initial?.imageUris.orEmpty()) }
  var videoUrl by remember { mutableStateOf(initial?.videoUrl.orEmpty()) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
    if (uris.isNotEmpty()) imageUris = (imageUris + uris.map(onPersistMedia)).distinct()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "New Product" else "Edit Product") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Title *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() } }, label = { Text("Price ₹ *") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = mrp, onValueChange = { mrp = it.filter { c -> c.isDigit() } }, label = { Text("MRP ₹") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = stock, onValueChange = { stock = it.filter { c -> c.isDigit() } }, label = { Text("Stock") }, modifier = Modifier.weight(1f))
          }
          Text("Category", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { c -> FilterChip(selected = catId == c.id, onClick = { catId = c.id }, label = { Text(c.name, style = MaterialTheme.typography.labelSmall) }) }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = isBestSeller, onClick = { isBestSeller = !isBestSeller }, label = { Text("Best Seller") })
            FilterChip(selected = isMegaDeal, onClick = { isMegaDeal = !isMegaDeal }, label = { Text("Mega Deal") })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = isCustom, onClick = { isCustom = !isCustom }, label = { Text("Custom Msg") })
            FilterChip(selected = allowPhoto, onClick = { allowPhoto = !allowPhoto }, label = { Text("Photo Upload") })
          }
          Text("Delivery Rule", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DeliveryRule.entries) { dr -> FilterChip(selected = deliveryRule == dr, onClick = { deliveryRule = dr }, label = { Text(dr.label) }) }
          }
          if (deliveryRule == DeliveryRule.CUSTOM) {
            OutlinedTextField(value = customCharge, onValueChange = { customCharge = it.filter { c -> c.isDigit() } }, label = { Text("Custom Delivery ₹") }, modifier = Modifier.fillMaxWidth())
          }
          Text("Payment Mode", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ProductPaymentMode.entries) { pm -> FilterChip(selected = paymentMode == pm, onClick = { paymentMode = pm }, label = { Text(pm.label, style = MaterialTheme.typography.labelSmall) }) }
          }
          if (allowImages) {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
              Text("Upload Product Photos (${imageUris.size})")
            }
          }
          if (allowVideos) {
            OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text("Video URL (MP4/YouTube/Vimeo)") }, modifier = Modifier.fillMaxWidth())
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
              (initial ?: Product(id = "prod_${System.currentTimeMillis()}", name = "", description = "", categoryId = catId, price = pVal, mrp = pVal))
                .copy(
                  name = name.trim(),
                  description = desc.trim(),
                  categoryId = catId,
                  price = pVal,
                  mrp = (mrp.toDoubleOrNull() ?: pVal).coerceAtLeast(pVal),
                  stock = stock.toIntOrNull() ?: 20,
                  isBestSeller = isBestSeller,
                  isMegaDeal = isMegaDeal,
                  isCustomizable = isCustom,
                  allowPhotoUpload = allowPhoto,
                  deliveryRule = deliveryRule,
                  customDeliveryCharge = customCharge.toDoubleOrNull() ?: 0.0,
                  paymentMode = paymentMode,
                  imageResNames = initial?.imageResNames ?: listOf("img_hero_gifts"),
                  imageUris = imageUris,
                  videoUrl = videoUrl.trim(),
                )
            )
          }
        }
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun AdminOrdersTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onUpdateStatus: (String, OrderStatus, PaymentStatus?) -> Unit,
  onBookCourier: (String, String, String, String) -> Unit,
  onAddCustomCourier: (String, String) -> Unit,
  onDeleteOrder: (String) -> Unit,
  onClearAllOrders: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.ORDERS_VIEW) && !activeAdmin.hasPerm(AdminPermissions.ORDERS_MANAGE)) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No order permissions.") }
    return
  }

  var search by remember { mutableStateOf("") }
  var bookingOrder by remember { mutableStateOf<Order?>(null) }
  var labelOrder by remember { mutableStateOf<Order?>(null) }

  val filtered = remember(database.orders, search) {
    val q = search.trim().lowercase()
    if (q.isBlank()) database.orders
    else database.orders.filter { it.id.lowercase().contains(q) || it.customerName.lowercase().contains(q) || it.customerPhone.contains(q) }
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search Order ID / Name / Phone") }, modifier = Modifier.weight(1f), singleLine = true)
        if (activeAdmin.role == AdminRole.OWNER && database.orders.isNotEmpty()) {
          TextButton(onClick = { onClearAllOrders(); onShowMessage("All orders cleared") }) {
            Text("Clear All", color = Color(0xFFDC2626))
          }
        }
      }
    }
    if (filtered.isEmpty()) {
      item { Text("No orders found.") }
    } else {
      items(filtered, key = { it.id }) { o ->
        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("${o.id} • ${o.customerName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text("₹${o.totalAmount.toInt()}", style = MaterialTheme.typography.titleSmall, color = LocalStoreBrandColors.current.primary, fontWeight = FontWeight.Bold)
            }
            Text("Phone: ${o.customerPhone} • ${o.address}, ${o.city} - ${o.pincode}", style = MaterialTheme.typography.bodySmall)
            Text("Payment: ${o.paymentMethod.label} (${o.paymentStatus.label})" + if (o.utrNumber.isNotBlank()) " • UTR: ${o.utrNumber}" else "", style = MaterialTheme.typography.labelMedium)

            if (activeAdmin.hasPerm(AdminPermissions.ORDERS_MANAGE)) {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OrderStatus.entries) { st ->
                  FilterChip(
                    selected = o.status == st,
                    onClick = { onUpdateStatus(o.id, st, null) },
                    label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { bookingOrder = o }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                  Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Book Courier", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = { labelOrder = o }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                  Icon(Icons.Rounded.QrCode, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Label", style = MaterialTheme.typography.labelSmall)
                }
                if (o.paymentStatus != PaymentStatus.PAID && activeAdmin.hasPerm(AdminPermissions.PAYMENTS_MANAGE)) {
                  Button(onClick = { onUpdateStatus(o.id, o.status, PaymentStatus.PAID) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("Mark Paid", style = MaterialTheme.typography.labelSmall)
                  }
                }
                IconButton(onClick = { onDeleteOrder(o.id) }) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
                }
              }
            }
          }
        }
      }
    }
  }

  if (bookingOrder != null) {
    CourierBookingModal(
      order = bookingOrder!!,
      couriers = database.courierCompanies,
      onBook = { courier, awb, url ->
        onBookCourier(bookingOrder!!.id, courier, awb, url)
        bookingOrder = null
        onShowMessage("Courier booked & order marked Shipped!")
      },
      onAddCustomCourier = onAddCustomCourier,
      onDismiss = { bookingOrder = null },
    )
  }

  if (labelOrder != null) {
    ShippingLabelModal(
      order = labelOrder!!,
      shopConfig = database.shopConfig,
      onDismiss = { labelOrder = null },
    )
  }
}

@Composable
fun CourierBookingModal(
  order: Order,
  couriers: List<CourierCompany>,
  onBook: (String, String, String) -> Unit,
  onAddCustomCourier: (String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedCourier by remember(couriers) { mutableStateOf(couriers.firstOrNull()) }
  var awb by remember { mutableStateOf(order.awbNumber.ifBlank { "AWB${(10000000..99999999).random()}" }) }
  var showAddCustom by remember { mutableStateOf(false) }
  var customName by remember { mutableStateOf("") }
  var customTpl by remember { mutableStateOf("https://track.example.com/{awb}") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Book Courier • ${order.id}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Select Courier Partner:", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(couriers, key = { it.id }) { c ->
            FilterChip(
              selected = selectedCourier?.id == c.id,
              onClick = { selectedCourier = c },
              label = { Text(c.name, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        TextButton(onClick = { showAddCustom = !showAddCustom }, contentPadding = PaddingValues(0.dp)) {
          Text(if (showAddCustom) "Hide Custom Courier" else "+ Add Custom Courier Company")
        }
        if (showAddCustom) {
          OutlinedTextField(value = customName, onValueChange = { customName = it }, label = { Text("Courier Name") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = customTpl, onValueChange = { customTpl = it }, label = { Text("Tracking URL Template ({awb})") }, modifier = Modifier.fillMaxWidth())
          Button(
            onClick = {
              if (customName.isNotBlank()) {
                onAddCustomCourier(customName, customTpl)
                customName = ""
                showAddCustom = false
              }
            }
          ) { Text("Save Courier") }
        }
        OutlinedTextField(value = awb, onValueChange = { awb = it }, label = { Text("AWB / Tracking Number") }, modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val courier = selectedCourier
          if (courier != null && awb.isNotBlank()) {
            val url = courier.trackingUrlTemplate.replace("{awb}", awb.trim())
            onBook(courier.name, awb, url)
          }
        }
      ) { Text("Confirm Booking") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun ShippingLabelModal(order: Order, shopConfig: ShopConfig, onDismiss: () -> Unit) {
  val context = LocalContext.current
  val awbCode = order.awbNumber.ifBlank { order.id }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Printable Shipping Label") },
    text = {
      Surface(color = Color.White, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.5.dp, Color.Black)) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(shopConfig.shopName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
          Text("From: ${shopConfig.address} (${shopConfig.senderPincode})", style = MaterialTheme.typography.labelSmall)
          HorizontalDivider(color = Color.Black)
          Text("TO: ${order.customerName} (${order.customerPhone})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text("${order.address}, ${order.city} - PIN: ${order.pincode}", style = MaterialTheme.typography.bodySmall)
          HorizontalDivider(color = Color.Black)
          Text("Courier: ${order.courierPartner.ifBlank { "Standard Express" }} • AWB: $awbCode", style = MaterialTheme.typography.labelMedium)
          DeterministicBarcode(code = awbCode, modifier = Modifier.fillMaxWidth().height(42.dp))
          Text(
            if (order.paymentMethod == PaymentMethod.COD && order.paymentStatus != PaymentStatus.PAID) "COD COLLECT: ₹${order.totalAmount.toInt()}"
            else "PREPAID • DO NOT COLLECT CASH",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = if (order.paymentMethod == PaymentMethod.COD) Color(0xFFDC2626) else SuccessGreen,
          )
        }
      }
    },
    confirmButton = {
      Button(onClick = { shareOrderReceiptText(context, order, shopConfig.shopName) }) { Text("Print / Share Label") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}

@Composable
fun AdminCustomersTab(database: StoreDatabase) {
  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (database.customers.isEmpty()) {
      item { Text("No registered or checkout customers yet.") }
    } else {
      items(database.customers, key = { it.phone }) { c ->
        val custOrders = database.orders.filter { it.customerPhone == c.phone && it.status != OrderStatus.CANCELLED }
        val spend = custOrders.sumOf { it.totalAmount }
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(c.name.ifBlank { "Customer" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text("+91 ${c.phone} • ${c.city.ifBlank { "India" }}", style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("${custOrders.size} Orders", style = MaterialTheme.typography.labelMedium)
              Text("₹${spend.toInt()}", style = MaterialTheme.typography.titleSmall, color = LocalStoreBrandColors.current.primary, fontWeight = FontWeight.Bold)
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
          Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text("${rev.customerName} (${rev.rating}★) • $prodName", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text(rev.comment, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { onDeleteReview(rev.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Review", tint = Color(0xFFDC2626))
            }
          }
        }
      }
    }
  }
}
