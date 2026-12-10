package com.example.ui.modals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.security.OtpChallengeResult
import com.example.ui.components.*
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WhatsAppGreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOrderModal(
  orders: List<Order>,
  loggedInCustomerPhone: String?,
  shopConfig: ShopConfig,
  onCancelOrder: (String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val brand = LocalStoreBrandColors.current
  var query by remember(loggedInCustomerPhone) { mutableStateOf(loggedInCustomerPhone.orEmpty()) }
  var cancelDialogOrderId by remember { mutableStateOf<String?>(null) }

  val matchedOrders =
    remember(orders, query) {
      val q = query.trim().lowercase()
      if (q.isBlank()) orders.take(6)
      else orders.filter { it.id.lowercase().contains(q) || it.customerPhone.contains(q) }
    }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Track Orders & Receipts") },
        navigationIcon = {
          IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
        },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("Enter Order ID (ABG-...) or Mobile Number") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("track_order_search"),
        )
      }

      if (matchedOrders.isEmpty()) {
        item {
          Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.LocalShipping, contentDescription = null, tint = brand.primary, modifier = Modifier.size(44.dp))
              Text("No matching orders found", style = MaterialTheme.typography.titleMedium)
              Text("Enter your Order ID or 10-digit mobile number used at checkout.", style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      } else {
        items(matchedOrders, key = { it.id }) { order ->
          val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(order.createdAt))
          Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                  Text(order.id, style = MaterialTheme.typography.titleMedium, color = brand.primary, fontWeight = FontWeight.Bold)
                  Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(
                  color = if (order.status == OrderStatus.CANCELLED) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    order.status.label,
                    color = if (order.status == OrderStatus.CANCELLED) Color(0xFFDC2626) else SuccessGreen,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }

              OrderTimelineStrip(order.status)

              order.items.forEach { item ->
                Text("• ${item.productName} ×${item.quantity} (₹${(item.unitPrice * item.quantity).toInt()})", style = MaterialTheme.typography.bodySmall)
              }

              Text("Total: ₹${order.totalAmount.toInt()} • ${order.paymentMethod.label} (${order.paymentStatus.label})", style = MaterialTheme.typography.labelLarge)

              if (order.awbNumber.isNotBlank()) {
                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(10.dp)) {
                  Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                      Text("Courier: ${order.courierPartner}", style = MaterialTheme.typography.labelLarge)
                      Text("AWB: ${order.awbNumber}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (order.trackingUrl.isNotBlank()) {
                      TextButton(onClick = { openExternalUrl(context, order.trackingUrl) }) {
                        Text("Live Track")
                      }
                    }
                  }
                }
              }

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                  onClick = { shareOrderReceiptText(context, order, shopConfig.shopName) },
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Receipt")
                }
                if (order.status == OrderStatus.PENDING || order.status == OrderStatus.CONFIRMED) {
                  OutlinedButton(
                    onClick = { cancelDialogOrderId = order.id },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                    modifier = Modifier.weight(1f),
                  ) {
                    Text("Cancel Order")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (cancelDialogOrderId != null) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { cancelDialogOrderId = null },
      title = { Text("Cancel Order $cancelDialogOrderId") },
      text = {
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Reason for cancellation") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onCancelOrder(cancelDialogOrderId!!, reason.ifBlank { "Cancelled by customer" })
            cancelDialogOrderId = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
        ) {
          Text("Confirm Cancel")
        }
      },
      dismissButton = { TextButton(onClick = { cancelDialogOrderId = null }) { Text("Keep Order") } },
    )
  }
}

@Composable
private fun OrderTimelineStrip(status: OrderStatus) {
  if (status == OrderStatus.CANCELLED) {
    Text("Order was cancelled.", style = MaterialTheme.typography.labelMedium, color = Color(0xFFDC2626))
    return
  }
  val steps = listOf(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING, OrderStatus.SHIPPED, OrderStatus.DELIVERED)
  val activeIdx = steps.indexOf(status).coerceAtLeast(0)
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    steps.forEachIndexed { idx, step ->
      val reached = idx <= activeIdx
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
        Box(
          modifier = Modifier.size(20.dp).clip(CircleShape).background(if (reached) SuccessGreen else Color(0xFFE7E5E4)),
          contentAlignment = Alignment.Center,
        ) {
          if (reached) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(step.label, style = MaterialTheme.typography.labelSmall, color = if (reached) SuccessGreen else Color(0xFF78716C))
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerAuthModal(
  loggedInCustomer: CustomerAccount?,
  ordersCount: Int,
  wishlistCount: Int,
  onRequestOtp: suspend (String) -> OtpChallengeResult,
  onVerifyOtp: (String, String, String) -> Pair<Boolean, String>,
  onUpdateProfile: (String, String, String, String, String) -> Unit,
  onLogout: () -> Unit,
  onOpenMyOrders: () -> Unit,
  onOpenWishlist: () -> Unit,
  onOpenSellerHub: () -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var phone by remember { mutableStateOf("") }
  var name by remember { mutableStateOf("") }
  var otpCode by remember { mutableStateOf("") }
  var challenge by remember { mutableStateOf<OtpChallengeResult?>(null) }
  var errorMsg by remember { mutableStateOf("") }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(if (loggedInCustomer != null) "My Customer Account" else "Mobile OTP Login") },
        navigationIcon = {
          IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
        },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (loggedInCustomer == null) {
        item {
          Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("স্বাগতম! লগইন বা রেজিস্টার করুন", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("Enter your 10-digit mobile number to view orders, save wishlist, and checkout faster.", style = MaterialTheme.typography.bodySmall)
              OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
                label = { Text("10-Digit Mobile Number *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("customer_auth_phone"),
              )
              OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Your Name (Optional for new users)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              Button(
                onClick = {
                  if (phone.length != 10) {
                    errorMsg = "অনুগ্রহ করে সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।"
                  } else {
                    errorMsg = ""
                    scope.launch { challenge = onRequestOtp(phone) }
                  }
                },
                modifier = Modifier.fillMaxWidth().testTag("send_otp_button"),
              ) {
                Text("Send 4-Digit OTP")
              }

              if (challenge != null) {
                Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(challenge!!.smsStatusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFF166534))
                    OutlinedTextField(
                      value = otpCode,
                      onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(4) },
                      label = { Text("Enter 4-Digit OTP") },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth().testTag("customer_otp_input"),
                    )
                    Button(
                      onClick = {
                        val (ok, msg) = onVerifyOtp(phone, otpCode, name)
                        if (!ok) errorMsg = msg else errorMsg = ""
                      },
                      modifier = Modifier.fillMaxWidth().testTag("verify_otp_button"),
                    ) {
                      Text("Verify & Continue")
                    }
                    Button(
                      onClick = { openExternalUrl(context, challenge!!.whatsappFallbackUrl) },
                      colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("হোয়াটসঅ্যাপে ওটিপি কোড পান (Get OTP on WhatsApp)", style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
              }
              if (errorMsg.isNotBlank()) {
                Text(errorMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      } else {
        item {
          var editName by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer.name) }
          var editEmail by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer.email) }
          var editAddress by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer.address) }
          var editCity by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer.city) }
          var editPin by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer.pincode) }

          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
              Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                  Text(loggedInCustomer.name.ifBlank { "Valued Customer" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                  Text("+91 ${loggedInCustomer.phone} • $ordersCount Orders", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onLogout) { Text("Logout") }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(onClick = { onDismiss(); onOpenMyOrders() }, modifier = Modifier.weight(1f)) { Text("My Orders ($ordersCount)") }
              OutlinedButton(onClick = { onDismiss(); onOpenWishlist() }, modifier = Modifier.weight(1f)) { Text("Wishlist ($wishlistCount)") }
            }
            OutlinedButton(onClick = { onDismiss(); onOpenSellerHub() }, modifier = Modifier.fillMaxWidth()) {
              Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Open Multi-Vendor Seller Hub")
            }

            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Saved Delivery Profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = editEmail, onValueChange = { editEmail = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = editAddress, onValueChange = { editAddress = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = editCity, onValueChange = { editCity = it }, label = { Text("City") }, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = editPin, onValueChange = { editPin = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("Pincode") }, modifier = Modifier.weight(1f))
                }
                Button(
                  onClick = { onUpdateProfile(editName, editEmail, editAddress, editCity, editPin) },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Save Profile")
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
fun NotificationModal(
  notifications: List<StoreNotification>,
  onMarkAllRead: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Notifications")
        TextButton(onClick = onMarkAllRead) { Text("Mark All Read") }
      }
    },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (notifications.isEmpty()) {
          item { Text("No notifications yet.") }
        } else {
          items(notifications, key = { it.id }) { n ->
            Surface(
              color = if (n.isRead) Color(0xFFF5F5F4) else LocalStoreBrandColors.current.primary.copy(alpha = 0.08f),
              shape = RoundedCornerShape(10.dp),
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  Text(n.timeLabel, style = MaterialTheme.typography.labelSmall)
                }
                Text(n.message, style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      }
    },
    confirmButton = { Button(onClick = onDismiss) { Text("Close") } },
  )
}

@Composable
fun WebsiteQrModal(shopConfig: ShopConfig, onDismiss: () -> Unit) {
  val context = LocalContext.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${shopConfig.shopName} QR") },
    text = {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DeterministicQrMatrix(payload = shopConfig.websiteUrl, modifier = Modifier.size(180.dp))
        Text(shopConfig.websiteUrl, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Text("Scan to open ${shopConfig.shopName} store or share with friends.", style = MaterialTheme.typography.bodySmall)
      }
    },
    confirmButton = {
      Button(onClick = { openExternalUrl(context, shopConfig.websiteUrl) }) { Text("Open Store URL") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}

@Composable
fun AndroidAppModal(shopConfig: ShopConfig, onDismiss: () -> Unit) {
  val context = LocalContext.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${shopConfig.shopName} Android App") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("You are running the official native Android app for ${shopConfig.shopName}!")
        Text("• Instant custom photo uploads\n• Direct UPI (GPay, PhonePe, Paytm)\n• Live order tracking & Seller Hub", style = MaterialTheme.typography.bodySmall)
      }
    },
    confirmButton = {
      Button(
        onClick = {
          openWhatsAppMessage(context, shopConfig.whatsapp, "Hi! Send me the ${shopConfig.shopName} Android APK download link.")
        }
      ) {
        Text("Share APK via WhatsApp")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WishlistModal(
  wishlistProducts: List<Product>,
  onProductClick: (Product) -> Unit,
  onRemoveWishlist: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Saved Wishlist (${wishlistProducts.size})") },
        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
      )
    },
  ) { padding ->
    if (wishlistProducts.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Text("No gifts saved in your wishlist yet.")
      }
    } else {
      LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(wishlistProducts, key = { it.id }) { p ->
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
            modifier = Modifier.fillMaxWidth().clickable { onProductClick(p) },
          ) {
            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              GiftMediaImage(p.imageUris.firstOrNull(), p.imageResNames.firstOrNull(), p.name, Modifier.size(60.dp).clip(RoundedCornerShape(8.dp)))
              Column(modifier = Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text("₹${p.price.toInt()}", style = MaterialTheme.typography.titleMedium, color = LocalStoreBrandColors.current.primary)
              }
              IconButton(onClick = { onRemoveWishlist(p.id) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color(0xFFDC2626))
              }
            }
          }
        }
      }
    }
  }
}
