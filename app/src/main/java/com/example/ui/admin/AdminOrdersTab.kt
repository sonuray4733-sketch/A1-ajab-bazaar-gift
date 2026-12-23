package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WhatsAppGreen

private enum class AdminOrderFilter(val label: String) {
  ALL("All"),
  UTR_VERIFY("UTR Verify"),
  TODAY("Today"),
  PENDING("Pending / In Progress"),
  SHIPPED("Shipped"),
  DELIVERED("Delivered"),
  RTO_RECEIVED("RTO Received"),
  COD("COD Orders"),
  PAID("Paid Orders"),
  CANCELLED("Cancelled"),
}

@Composable
fun AdminOrdersTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  customerCancelPolicy: CustomerCancelPolicy,
  onUpdateCancelPolicy: (CustomerCancelPolicy) -> Unit,
  onToggleCancelLock: (String, Boolean) -> Unit,
  onVerifyPayment: (String, Boolean) -> Unit = { _, _ -> },
  onUpdateStatus: (String, OrderStatus, PaymentStatus?) -> Unit,
  onBookCourier: (String, String, String, String, String, Int, Int, String) -> Unit,
  onAddCustomCourier: (String, String, String, String, String, String) -> Unit,
  onDeleteOrder: (String) -> Unit,
  onClearAllOrders: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.ORDERS_VIEW) && !activeAdmin.hasPerm(AdminPermissions.ORDERS_MANAGE)) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No order permissions.") }
    return
  }

  val context = LocalContext.current
  var search by remember { mutableStateOf("") }
  var selectedFilter by remember { mutableStateOf(AdminOrderFilter.ALL) }
  var bookingOrder by remember { mutableStateOf<Order?>(null) }
  var labelOrder by remember { mutableStateOf<Order?>(null) }
  var fullPhotoUri by remember { mutableStateOf<String?>(null) }
  var confirmClearAll by remember { mutableStateOf(false) }
  val productsById = remember(database.products) { database.products.associateBy { it.id } }
  val onlineMethods = remember {
    setOf(PaymentMethod.UPI, PaymentMethod.NAVI_UPI, PaymentMethod.PHONEPE, PaymentMethod.RAZORPAY, PaymentMethod.CASHFREE)
  }

  val filtered = remember(database.orders, search, selectedFilter) {
    val q = search.trim().lowercase()
    val dayAgo = System.currentTimeMillis() - 86_400_000L
    database.orders.filter { o ->
      val filterOk =
        when (selectedFilter) {
          AdminOrderFilter.ALL -> true
          AdminOrderFilter.UTR_VERIFY -> o.status != OrderStatus.CANCELLED && o.paymentMethod in onlineMethods && o.paymentStatus != PaymentStatus.PAID
          AdminOrderFilter.TODAY -> o.createdAt >= dayAgo
          AdminOrderFilter.PENDING -> o.status in setOf(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING)
          AdminOrderFilter.SHIPPED -> o.status == OrderStatus.SHIPPED
          AdminOrderFilter.DELIVERED -> o.status == OrderStatus.DELIVERED
          AdminOrderFilter.RTO_RECEIVED -> o.status == OrderStatus.RTO_RECEIVED
          AdminOrderFilter.COD -> o.paymentMethod == PaymentMethod.COD
          AdminOrderFilter.PAID -> o.paymentStatus == PaymentStatus.PAID
          AdminOrderFilter.CANCELLED -> o.status == OrderStatus.CANCELLED
        }
      val qOk = q.isBlank() || o.id.lowercase().contains(q) || o.customerName.lowercase().contains(q) || o.customerPhone.contains(q) || o.utrNumber.lowercase().contains(q)
      filterOk && qOk
    }
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search Order ID / Name / Phone") }, modifier = Modifier.weight(1f), singleLine = true)
          if (activeAdmin.role == AdminRole.OWNER && database.orders.isNotEmpty()) {
            TextButton(onClick = { confirmClearAll = true }) {
              Text("Clear All", color = Color(0xFFDC2626))
            }
          }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(AdminOrderFilter.entries) { f ->
            FilterChip(
              selected = selectedFilter == f,
              onClick = { selectedFilter = f },
              label = { Text(f.label, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        if (activeAdmin.hasPerm(AdminPermissions.ORDERS_MANAGE)) {
          Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                Text("Customer Cancel Button Control", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
              }
              Text(
                "Control when customers see 'Cancel Order' in Track Orders (updates live on all phones):",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF78350F),
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CustomerCancelPolicy.entries) { policy ->
                  FilterChip(
                    selected = customerCancelPolicy == policy,
                    onClick = {
                      onUpdateCancelPolicy(policy)
                      onShowMessage("Cancel policy: ${policy.shortLabel}")
                    },
                    label = { Text(policy.shortLabel, style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }
            }
          }
        }
      }
    }

    if (filtered.isEmpty()) {
      item { Text("No orders match this filter.") }
    } else {
      items(filtered, key = { it.id }) { o ->
        var statusMenu by remember { mutableStateOf(false) }
        var paymentMenu by remember { mutableStateOf(false) }
        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column {
                Text("${o.id} • ${o.customerName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("${o.customerPhone} • ${o.city} - ${o.pincode}", style = MaterialTheme.typography.bodySmall)
                if (o.status == OrderStatus.DELIVERED || o.status == OrderStatus.RTO_RECEIVED) {
                  val payoutColor = if (o.payoutStatus == PayoutStatus.PAID) SuccessGreen else Color(0xFFB45309)
                  val rtoNote = if (o.status == OrderStatus.RTO_RECEIVED) " • RTO ₹${o.rtoCharge.toInt()}" else ""
                  Text(
                    "Seller Payout: ${o.payoutStatus.label}$rtoNote",
                    style = MaterialTheme.typography.labelSmall,
                    color = payoutColor,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
              Text("₹${o.totalAmount.toInt()}", style = MaterialTheme.typography.titleMedium, color = LocalStoreBrandColors.current.primary, fontWeight = FontWeight.ExtraBold)
            }
            Text("Address: ${o.address}", style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PaymentMethodBrandLogo(method = o.paymentMethod, modifier = Modifier.size(34.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  "Payment: ${o.paymentMethod.label} (${o.paymentStatus.label})",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = if (o.paymentStatus == PaymentStatus.PAID) SuccessGreen else MaterialTheme.colorScheme.onSurface,
                )
                if (o.onlineDiscount > 0.0) {
                  Text(
                    "${o.onlineDiscountLabel.ifBlank { "Online Pay" }}: -₹${o.onlineDiscount.toInt()} applied",
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessGreen,
                    fontWeight = FontWeight.Bold,
                  )
                }
                if (o.utrNumber.isNotBlank()) {
                  Text("UTR: ${o.utrNumber}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F766E), fontWeight = FontWeight.Bold)
                }
              }
              if (o.paymentProofUri.isNotBlank()) {
                OutlinedButton(
                  onClick = { fullPhotoUri = o.paymentProofUri },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  Text("View Proof", style = MaterialTheme.typography.labelSmall)
                }
              }
            }

            if (activeAdmin.hasPerm(AdminPermissions.ORDERS_MANAGE) &&
              o.status != OrderStatus.CANCELLED &&
              o.paymentMethod in onlineMethods &&
              o.paymentStatus != PaymentStatus.PAID
            ) {
              Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    if (o.utrNumber.isBlank()) "⚠ Unpaid / No UTR Submitted Yet — Check Bank Before Confirming!"
                    else "Verify UTR ${o.utrNumber} in your Bank / UPI app for ₹${o.totalAmount.toInt()}:",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF92400E),
                    fontWeight = FontWeight.Bold,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                      onClick = {
                        onVerifyPayment(o.id, true)
                        onShowMessage("Payment confirmed & order ${o.id} marked Paid!")
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                      modifier = Modifier.weight(1f),
                      contentPadding = PaddingValues(vertical = 6.dp),
                    ) {
                      Text("✓ Money Received", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                      onClick = {
                        onVerifyPayment(o.id, false)
                        onShowMessage("Marked Not Received (Failed) for ${o.id}")
                      },
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                      modifier = Modifier.weight(1f),
                      contentPadding = PaddingValues(vertical = 6.dp),
                    ) {
                      Text("✗ Not Received", style = MaterialTheme.typography.labelSmall)
                    }
                  }
                }
              }
            }

            // Order Items & Customer Custom Photos
            o.items.forEach { item ->
              OrderItemThumbnailRow(
                item = item,
                fallbackProduct = productsById[item.productId],
                thumbnailSize = 52.dp,
                onCustomPhotoClick = { photoUri -> fullPhotoUri = photoUri },
                customPhotoTrailing = { photoUri ->
                  IconButton(onClick = { shareImageUriFile(context, photoUri, "Custom Gift Photo - ${o.id}") }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download Photo", modifier = Modifier.size(16.dp))
                  }
                },
              )
            }

            if (activeAdmin.hasPerm(AdminPermissions.ORDERS_MANAGE)) {
              if (o.status == OrderStatus.PENDING) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  Button(
                    onClick = { onUpdateStatus(o.id, OrderStatus.CONFIRMED, null); onShowMessage("Order ${o.id} confirmed!") },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    modifier = Modifier.weight(1f),
                  ) { Text("Accept & Confirm", style = MaterialTheme.typography.labelSmall) }
                  OutlinedButton(
                    onClick = { onDeleteOrder(o.id); onShowMessage("Order ${o.id} rejected & deleted") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                    modifier = Modifier.weight(1f),
                  ) { Text("Reject & Delete", style = MaterialTheme.typography.labelSmall) }
                }
              }

              // Status & Payment Dropdowns + Call Customer
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                  OutlinedButton(onClick = { statusMenu = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                    Text("Status: ${o.status.label}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                  }
                  DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                    OrderStatus.entries.forEach { st ->
                      DropdownMenuItem(text = { Text(st.label) }, onClick = { onUpdateStatus(o.id, st, null); statusMenu = false })
                    }
                  }
                }
                Box(modifier = Modifier.weight(1f)) {
                  OutlinedButton(onClick = { paymentMenu = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                    Text("Pay: ${o.paymentStatus.label}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                  }
                  DropdownMenu(expanded = paymentMenu, onDismissRequest = { paymentMenu = false }) {
                    PaymentStatus.entries.forEach { ps ->
                      DropdownMenuItem(text = { Text(ps.label) }, onClick = { onUpdateStatus(o.id, o.status, ps); paymentMenu = false })
                    }
                  }
                }
              }

              if (o.status in setOf(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING)) {
                val canCancelNow = canCustomerCancelOrder(o, customerCancelPolicy)
                Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(
                        if (canCancelNow) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (canCancelNow) Color(0xFFB45309) else SuccessGreen,
                        modifier = Modifier.size(14.dp),
                      )
                      Text(
                        when {
                          o.cancelLocked -> "Customer Cancel: Locked by Admin"
                          !canCancelNow -> "Customer Cancel: Hidden (${o.status.label})"
                          else -> "Customer Cancel: Visible"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canCancelNow) Color(0xFFB45309) else SuccessGreen,
                        fontWeight = FontWeight.SemiBold,
                      )
                    }
                    FilterChip(
                      selected = o.cancelLocked,
                      onClick = {
                        val nextLock = !o.cancelLocked
                        onToggleCancelLock(o.id, nextLock)
                        onShowMessage(
                          if (nextLock) "Cancel button hidden for ${o.id}"
                          else "Manual lock removed for ${o.id}"
                        )
                      },
                      label = {
                        Text(
                          if (o.cancelLocked) "Unlock Cancel" else "Hide Cancel",
                          style = MaterialTheme.typography.labelSmall,
                        )
                      },
                    )
                  }
                }
              }

              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { bookingOrder = o }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                  Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(15.dp))
                  Spacer(Modifier.width(3.dp))
                  Text("Book Courier", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = { labelOrder = o }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                  Icon(Icons.Rounded.QrCode, contentDescription = null, modifier = Modifier.size(15.dp))
                  Spacer(Modifier.width(3.dp))
                  Text("Label", style = MaterialTheme.typography.labelSmall)
                }
                FilledTonalIconButton(onClick = { dialStorePhone(context, o.customerPhone) }, modifier = Modifier.size(36.dp)) {
                  Icon(Icons.Rounded.Call, contentDescription = "Call Customer", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onDeleteOrder(o.id) }, modifier = Modifier.size(36.dp)) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Order", tint = Color(0xFFDC2626))
                }
              }

              if (o.awbNumber.isNotBlank()) {
                Button(
                  onClick = {
                    val trackMsg = "Hi ${o.customerName}! Your order ${o.id} from ${database.shopConfig.shopName} has been shipped via ${o.courierPartner} (AWB: ${o.awbNumber}). Track here: ${o.trackingUrl}"
                    openWhatsAppMessage(context, o.customerPhone, trackMsg)
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Send Tracking via WhatsApp (${o.awbNumber})", style = MaterialTheme.typography.labelSmall)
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
      defaultCourierId = database.shopConfig.defaultCourierId,
      onBook = { courier, awb, url, dType, days, wt, dims ->
        onBookCourier(bookingOrder!!.id, courier, awb, url, dType, days, wt, dims)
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

  if (fullPhotoUri != null) {
    AlertDialog(
      onDismissRequest = { fullPhotoUri = null },
      title = { Text("Customer Custom Gift Photo") },
      text = {
        GiftMediaImage(fullPhotoUri, null, "Full Custom Photo", Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
      },
      confirmButton = {
        Button(onClick = { shareImageUriFile(context, fullPhotoUri!!, "Customer Gift Photo") }) { Text("Download / Share Photo") }
      },
      dismissButton = { TextButton(onClick = { fullPhotoUri = null }) { Text("Close") } },
    )
  }

  if (confirmClearAll) {
    AlertDialog(
      onDismissRequest = { confirmClearAll = false },
      title = { Text("Clear All Test Orders?") },
      text = { Text("This will permanently remove all ${database.orders.size} orders from local storage. Only the Store Owner can perform this action.") },
      confirmButton = {
        Button(
          onClick = {
            onClearAllOrders()
            confirmClearAll = false
            onShowMessage("All orders cleared.")
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
        ) { Text("Clear All Orders") }
      },
      dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") } },
    )
  }
}

@Composable
fun CourierBookingModal(
  order: Order,
  couriers: List<CourierCompany>,
  defaultCourierId: String,
  onBook: (String, String, String, String, Int, Int, String) -> Unit,
  onAddCustomCourier: (String, String, String, String, String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedCourier by remember(couriers) { mutableStateOf(couriers.firstOrNull { it.id == defaultCourierId } ?: couriers.firstOrNull()) }
  var otherSelected by remember { mutableStateOf(false) }
  var customName by remember { mutableStateOf("") }
  var customTpl by remember { mutableStateOf("https://track.example.com/{awb}") }
  var deliveryType by remember { mutableStateOf(order.deliveryType.ifBlank { "Standard" }) }
  var estDays by remember { mutableStateOf(order.estimatedDays.toString()) }
  var weight by remember { mutableStateOf(order.packageWeightGrams.toString()) }
  var dims by remember { mutableStateOf(order.packageDimensions) }
  var awb by remember { mutableStateOf(order.awbNumber) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Book Courier • ${order.id}") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          Text("Select Courier Partner (${couriers.size} + Custom):", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(couriers, key = { it.id }) { c ->
              FilterChip(
                selected = !otherSelected && selectedCourier?.id == c.id,
                onClick = { selectedCourier = c; otherSelected = false },
                label = { Text(c.name, style = MaterialTheme.typography.labelSmall) },
              )
            }
            item {
              FilterChip(
                selected = otherSelected,
                onClick = { otherSelected = true },
                label = { Text("Other / Custom", style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
          if (otherSelected) {
            OutlinedTextField(value = customName, onValueChange = { customName = it }, label = { Text("Custom Courier Name *") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = customTpl, onValueChange = { customTpl = it }, label = { Text("Tracking URL Template ({awb})") }, modifier = Modifier.fillMaxWidth())
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = deliveryType == "Standard", onClick = { deliveryType = "Standard" }, label = { Text("Standard") })
            FilterChip(selected = deliveryType == "Express", onClick = { deliveryType = "Express" }, label = { Text("Express") })
            OutlinedTextField(value = estDays, onValueChange = { estDays = it.filter { c -> c.isDigit() } }, label = { Text("Days") }, modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() } }, label = { Text("Weight (g)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = dims, onValueChange = { dims = it }, label = { Text("Box Dims (cm)") }, modifier = Modifier.weight(1f))
          }
          OutlinedTextField(value = awb, onValueChange = { awb = it }, label = { Text("Manual AWB (blank = auto-generate)") }, modifier = Modifier.fillMaxWidth())
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val carrierName = if (otherSelected) customName.trim().ifBlank { "Custom Courier" } else selectedCourier?.name ?: "Shadowfax"
          val tpl = if (otherSelected) customTpl else selectedCourier?.trackingUrlTemplate ?: "https://track.example.com/{awb}"
          if (otherSelected && customName.isNotBlank()) {
            onAddCustomCourier(carrierName, tpl, "", "", "", "")
          }
          val prefix = carrierName.take(3).uppercase().filter { it.isLetter() }.ifBlank { "ABG" }
          val finalAwb = awb.trim().ifBlank { "$prefix${(10000000..99999999).random()}" }
          val url = tpl.replace("{awb}", finalAwb)
          onBook(carrierName, finalAwb, url, deliveryType, estDays.toIntOrNull() ?: 4, weight.toIntOrNull() ?: 350, dims)
        }
      ) { Text("Confirm Booking") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun ShippingLabelModal(order: Order, shopConfig: ShopConfig, onDismiss: () -> Unit) {
  val context = LocalContext.current
  var labelSizeKey by remember { mutableStateOf("7.5x12.5") }
  val awbCode = order.awbNumber.ifBlank { order.id }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Printable Shipping Label") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = labelSizeKey == "7.5x12.5", onClick = { labelSizeKey = "7.5x12.5" }, label = { Text("7.5x12.5 cm") })
          FilterChip(selected = labelSizeKey == "4x6", onClick = { labelSizeKey = "4x6" }, label = { Text("4x6 inch") })
        }
        Surface(color = Color.White, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.5.dp, Color.Black)) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              GiftMediaImage(shopConfig.logoUri, "ic_gift_logo", shopConfig.shopName, Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)))
              Column {
                Text(shopConfig.shopName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                Text("Sender: ${shopConfig.address} (${shopConfig.senderPincode})", style = MaterialTheme.typography.labelSmall)
              }
            }
            HorizontalDivider(color = Color.Black)
            Text("TO: ${order.customerName} (${order.customerPhone})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${order.address}, ${order.city} - PIN: ${order.pincode}", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(color = Color.Black)
            Text("Courier: ${order.courierPartner.ifBlank { "Standard Express" }} • ${order.packageWeightGrams}g • ${order.packageDimensions}", style = MaterialTheme.typography.labelMedium)
            Text("AWB: $awbCode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            DeterministicBarcode(code = awbCode, modifier = Modifier.fillMaxWidth().height(40.dp))
            Text(
              if (order.paymentMethod == PaymentMethod.COD && order.paymentStatus != PaymentStatus.PAID) "COD COLLECT: ₹${order.totalAmount.toInt()}"
              else "PREPAID • DO NOT COLLECT CASH",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.ExtraBold,
              color = if (order.paymentMethod == PaymentMethod.COD && order.paymentStatus != PaymentStatus.PAID) Color(0xFFDC2626) else SuccessGreen,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { shareShippingLabelPng(context, order, shopConfig, labelSizeKey) }) {
        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Print / Download PNG")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}
