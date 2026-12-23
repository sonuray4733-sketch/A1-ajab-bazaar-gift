package com.example.ui.modals

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.repository.AuthActionOutcome
import com.example.data.security.GoogleAuthHelper
import com.example.data.security.OtpChallengeResult
import com.example.data.security.VerifiedGoogleProfile
import com.example.ui.components.*
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOrderModal(
  orders: List<Order>,
  products: List<Product> = emptyList(),
  loggedInCustomerPhone: String?,
  shopConfig: ShopConfig,
  appLanguage: AppLanguage = AppLanguage.EN,
  onPersistMedia: (Uri) -> String = { it.toString() },
  onSubmitOrderUtr: (String, String, String) -> Pair<Boolean, String> = { _, _, _ -> false to "" },
  onCancelOrder: (String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val brand = LocalStoreBrandColors.current
  val isBn = appLanguage == AppLanguage.BN
  val productsById = remember(products) { products.associateBy { it.id } }
  var query by remember(loggedInCustomerPhone) { mutableStateOf(loggedInCustomerPhone.orEmpty()) }
  var cancelDialogOrderId by remember { mutableStateOf<String?>(null) }
  var utrDialogOrder by remember { mutableStateOf<Order?>(null) }

  val matchedOrders =
    remember(orders, query) {
      val q = query.trim().lowercase()
      if (q.isBlank()) orders.take(15)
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
                val isAlertStatus = order.status == OrderStatus.CANCELLED || order.status == OrderStatus.RTO_RECEIVED
                Surface(
                  color = if (isAlertStatus) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    order.status.label,
                    color = if (isAlertStatus) Color(0xFFDC2626) else SuccessGreen,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }

              OrderTimelineStrip(order.status)

              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                order.items.forEach { item ->
                  OrderItemThumbnailRow(
                    item = item,
                    fallbackProduct = productsById[item.productId],
                  )
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethodBrandLogo(method = order.paymentMethod, modifier = Modifier.size(32.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text("Total: ₹${order.totalAmount.toInt()} • ${order.paymentMethod.label}", style = PriceTypography.ledgerAmount)
                  if (order.onlineDiscount > 0.0) {
                    Text(
                      "${order.onlineDiscountLabel.ifBlank { "Online Pay Discount" }}: Saved ₹${order.onlineDiscount.toInt()}",
                      style = PriceTypography.savingsTag,
                      color = SuccessGreen,
                    )
                  }
                  Text(
                    when {
                      order.paymentStatus == PaymentStatus.PAID -> "Payment Verified ✓"
                      order.paymentMethod in setOf(PaymentMethod.COD, PaymentMethod.WHATSAPP) -> "Payment: ${order.paymentStatus.label}"
                      order.utrNumber.isNotBlank() -> "UTR: ${order.utrNumber} • Pending Owner Verification"
                      else -> "Unpaid • 12-Digit UTR Needed"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (order.paymentStatus == PaymentStatus.PAID) SuccessGreen else Color(0xFFB45309),
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }

              if (order.status != OrderStatus.CANCELLED && order.paymentStatus != PaymentStatus.PAID && order.paymentMethod !in setOf(PaymentMethod.COD, PaymentMethod.WHATSAPP)) {
                OutlinedButton(
                  onClick = { utrDialogOrder = order },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(
                    if (order.utrNumber.isBlank()) (if (isBn) "পেমেন্ট করে UTR জমা দিন" else "Pay Now / Submit 12-Digit UTR")
                    else (if (isBn) "UTR / স্ক্রিনশট আপডেট করুন" else "Update UTR / Payment Proof"),
                    style = MaterialTheme.typography.labelMedium,
                  )
                }
              }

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

              val allowCancel = canCustomerCancelOrder(order, shopConfig.customerCancelPolicy)
              if (!allowCancel && order.status in setOf(OrderStatus.CONFIRMED, OrderStatus.PROCESSING)) {
                Surface(color = Color(0xFFF5F5F4), shape = RoundedCornerShape(8.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFF57534E), modifier = Modifier.size(14.dp))
                    Text(
                      "Order confirmed & locked for dispatch — self-cancellation disabled.",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF57534E),
                    )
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
                if (allowCancel) {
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

  if (utrDialogOrder != null) {
    val targetOrder = utrDialogOrder!!
    val upiUrl = remember(targetOrder.id, shopConfig.upiId) {
      buildUpiDeepLink(shopConfig.upiId, shopConfig.shopName, targetOrder.totalAmount, targetOrder.id)
    }
    var utrText by remember(targetOrder.id) { mutableStateOf(targetOrder.utrNumber) }
    var proofUri by remember(targetOrder.id) { mutableStateOf(targetOrder.paymentProofUri) }
    var utrError by remember { mutableStateOf("") }
    var appLaunchStatus by remember { mutableStateOf("") }
    val proofPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) proofUri = onPersistMedia(uri)
      }
    AlertDialog(
      onDismissRequest = { utrDialogOrder = null },
      title = { Text("Payment & UTR • ${targetOrder.id}") },
      text = {
        LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            Text("Pay ₹${targetOrder.totalAmount.toInt()} to ${shopConfig.upiId}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DeterministicQrMatrix(payload = upiUrl, modifier = Modifier.size(130.dp))
            }
            Spacer(Modifier.height(6.dp))
            UpiAppLaunchGrid(
              upiUrl = upiUrl,
              preferredBrand = if (targetOrder.paymentMethod == PaymentMethod.NAVI_UPI) UpiAppBrand.NAVI else null,
              onLaunchStatus = { appLaunchStatus = it },
            )
            if (appLaunchStatus.isNotBlank()) {
              Text(appLaunchStatus, style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F766E))
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
              value = utrText,
              onValueChange = { utrText = it; utrError = "" },
              label = { Text("12-Digit UTR / Transaction ID *") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
              onClick = { proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(if (proofUri.isBlank()) "Attach Payment Screenshot (Optional)" else "Screenshot Attached ✓", style = MaterialTheme.typography.labelSmall)
            }
            if (utrError.isNotBlank()) {
              Text(utrError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          val (ok, msg) = onSubmitOrderUtr(targetOrder.id, utrText, proofUri)
          if (ok) utrDialogOrder = null else utrError = msg
        }) {
          Text("Submit UTR")
        }
      },
      dismissButton = {
        TextButton(onClick = { utrDialogOrder = null }) { Text("Close") }
      },
    )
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
  if (status == OrderStatus.RTO_RECEIVED) {
    Text("Order returned to origin (RTO).", style = MaterialTheme.typography.labelMedium, color = Color(0xFFB45309))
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
  authSession: FirebaseUserSession = FirebaseUserSession(),
  ordersCount: Int,
  wishlistCount: Int,
  appLanguage: AppLanguage = AppLanguage.EN,
  onSelectLanguage: (AppLanguage) -> Unit = {},
  onFirebaseEmailSignIn: suspend (String, String) -> AuthActionOutcome = { _, _ -> AuthActionOutcome(false, FirebaseAuthRole.GUEST, errorMessage = "Not configured") },
  onFirebaseCustomerSignUp: suspend (String, String, String, String) -> AuthActionOutcome = { _, _, _, _ -> AuthActionOutcome(false, FirebaseAuthRole.GUEST, errorMessage = "Not configured") },
  onGoogleSignIn: (VerifiedGoogleProfile) -> Unit = {},
  onDirectSignIn: (String, String) -> Pair<Boolean, String>,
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
  val brand = LocalStoreBrandColors.current
  val isBn = appLanguage == AppLanguage.BN

  var authError by remember { mutableStateOf("") }
  var emailInput by remember(authSession.email) { mutableStateOf(authSession.email) }
  var passwordInput by remember { mutableStateOf("") }
  var isRegisterMode by remember { mutableStateOf(false) }
  var isFirebaseBusy by remember { mutableStateOf(false) }
  var firebaseError by remember { mutableStateOf("") }
  var fullName by remember(loggedInCustomer?.name, authSession.displayName) { mutableStateOf(loggedInCustomer?.name?.ifBlank { authSession.displayName } ?: authSession.displayName) }
  var phone by remember(loggedInCustomer?.phone) { mutableStateOf(loggedInCustomer?.phone.orEmpty()) }
  var otpCode by remember { mutableStateOf("") }
  var challenge by remember { mutableStateOf<OtpChallengeResult?>(null) }
  var otpErrorMsg by remember { mutableStateOf("") }
  var showChangePhoneForm by remember { mutableStateOf(false) }
  var cooldownSec by remember { mutableIntStateOf(0) }

  LaunchedEffect(cooldownSec) {
    if (cooldownSec > 0) {
      delay(1000L)
      cooldownSec -= 1
    }
  }

  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted && phone.length == 10) {
        scope.launch {
          val res = onRequestOtp(phone)
          challenge = res
          if (res.accepted) cooldownSec = res.cooldownSeconds else otpErrorMsg = res.smsStatusMessage
        }
      } else if (!granted) {
        otpErrorMsg =
          if (isBn) "নোটিফিকেশন পারমিশন ছাড়া ডিভাইস ওটিপি পাঠানো যায়নি। চাইলে সরাসরি Continue করুন।"
          else "Notification permission denied. You can still continue directly with your name & mobile number."
      }
    }

  val isSignedIn =
    authSession.isSignedIn ||
      (loggedInCustomer != null && (loggedInCustomer.phone.length == 10 || loggedInCustomer.name.isNotBlank() || loggedInCustomer.email.isNotBlank()))

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text(
            when {
              isSignedIn && isBn -> "কাস্টমার অ্যাকাউন্ট"
              isSignedIn -> "Customer Account"
              isBn -> "কাস্টমার লগইন ও ভাষা"
              else -> "Customer Sign In"
            }
          )
        },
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
      // Language Selector visible immediately on Sign-In & Account screen
      item {
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                if (isBn) "অ্যাপের ভাষা নির্বাচন করুন" else "Select App Language",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              Text(
                if (isBn) "ইংরেজি বা বাংলা যেকোনো সময় বদলাতে পারবেন" else "Switch between English & বাংলা anytime",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
              )
            }
            AppLanguageSelectorRow(
              selectedLanguage = appLanguage,
              onSelectLanguage = onSelectLanguage,
            )
          }
        }
      }

      if (!isSignedIn) {
        item {
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
          ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                if (isBn) "ফায়ারবেস ইমেইল ও গুগল অ্যাকাউন্ট (ঐচ্ছিক)"
                else "Account Sign In & Registration (Optional)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                if (isBn) "লগইন ছাড়াই গেস্ট হিসেবে শপিং ও অর্ডার করতে পারবেন। সব ডিভাইসে অর্ডার সিঙ্ক করতে চাইলে অ্যাকাউন্টে সাইন ইন করুন।"
                else "You can browse and checkout freely as a guest without logging in. Sign in or register to sync orders across devices.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF57534E),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                  selected = !isRegisterMode,
                  onClick = { isRegisterMode = false; firebaseError = "" },
                  label = { Text(if (isBn) "সাইন ইন" else "Sign In") },
                )
                FilterChip(
                  selected = isRegisterMode,
                  onClick = { isRegisterMode = true; firebaseError = "" },
                  label = { Text(if (isBn) "নতুন অ্যাকাউন্ট" else "Create Account") },
                )
              }
              if (isRegisterMode) {
                OutlinedTextField(
                  value = fullName,
                  onValueChange = { fullName = it; firebaseError = "" },
                  label = { Text(if (isBn) "আপনার পুরো নাম *" else "Full Name *") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("customer_firebase_name"),
                )
                OutlinedTextField(
                  value = phone,
                  onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10); firebaseError = "" },
                  label = { Text(if (isBn) "১০-সংখ্যার মোবাইল (ঐচ্ছিক)" else "10-Digit Mobile (Optional)") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
              OutlinedTextField(
                value = emailInput,
                onValueChange = { emailInput = it; firebaseError = "" },
                label = { Text(if (isBn) "ইমেইল অ্যাড্রেস *" else "Email Address *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("customer_firebase_email"),
              )
              OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it; firebaseError = "" },
                label = { Text(if (isBn) "পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর) *" else "Password (min 6 chars) *") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("customer_firebase_password"),
              )
              if (firebaseError.isNotBlank()) {
                Text(firebaseError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
              }
              Button(
                onClick = {
                  if (isFirebaseBusy) return@Button
                  scope.launch {
                    isFirebaseBusy = true
                    firebaseError = ""
                    val outcome =
                      if (isRegisterMode) onFirebaseCustomerSignUp(emailInput, passwordInput, fullName, phone)
                      else onFirebaseEmailSignIn(emailInput, passwordInput)
                    isFirebaseBusy = false
                    if (!outcome.success) {
                      firebaseError = outcome.errorMessage.ifBlank { "Authentication failed." }
                    }
                  }
                },
                enabled = !isFirebaseBusy,
                colors = ButtonDefaults.buttonColors(containerColor = brand.primary),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("customer_firebase_submit_button"),
              ) {
                if (isFirebaseBusy) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                  Spacer(Modifier.width(8.dp))
                  Text(if (isBn) "অপেক্ষা করুন..." else "Please wait...")
                } else {
                  Text(
                    when {
                      isRegisterMode && isBn -> "কাস্টমার অ্যাকাউন্ট তৈরি করুন"
                      isRegisterMode -> "Create Customer Account"
                      isBn -> "ইমেইল দিয়ে সাইন ইন করুন"
                      else -> "Sign In with Email"
                    },
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
              OutlinedButton(
                onClick = {
                  if (isFirebaseBusy) return@OutlinedButton
                  isFirebaseBusy = true
                  firebaseError = ""
                  GoogleAuthHelper.launchInteractiveGoogleSignIn(
                    context = context,
                    scope = scope,
                    onSuccess = { profile ->
                      isFirebaseBusy = false
                      onGoogleSignIn(profile)
                    },
                    onCancelled = { isFirebaseBusy = false },
                    onError = { err ->
                      isFirebaseBusy = false
                      firebaseError = err
                    },
                  )
                },
                enabled = !isFirebaseBusy,
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("customer_google_signin_button"),
              ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isBn) "Google দিয়ে চালিয়ে যান" else "Continue with Google")
              }
            }
          }
        }
        item {
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
          ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text(
                if (isBn) "স্বাগতম! আপনার নাম ও মোবাইল নম্বর দিন"
                else "Welcome! Sign in with Name & Mobile",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                if (isBn) {
                  "কোনো ঝামেলা ছাড়াই অর্ডার, উইশলিস্ট ও প্রোফাইল সব ডিভাইসে রিয়েল-টাইম সিঙ্ক করতে আপনার নাম ও ১০-সংখ্যার মোবাইল নম্বর দিন।"
                } else {
                  "Enter your name and 10-digit mobile number to track orders, save your wishlist, and sync across devices in real time."
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF57534E),
              )

              OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text(if (isBn) "আপনার পুরো নাম *" else "Full Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("customer_auth_name"),
              )
              OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
                label = { Text(if (isBn) "১০-সংখ্যার মোবাইল নম্বর *" else "10-Digit Mobile Number *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("customer_auth_phone"),
              )

              var isSigningIn by remember { mutableStateOf(false) }
              Button(
                onClick = {
                  if (isSigningIn) return@Button
                  scope.launch {
                    isSigningIn = true
                    delay(180)
                    val (ok, msg) = onDirectSignIn(phone, fullName)
                    isSigningIn = false
                    authError = if (!ok) msg else ""
                  }
                },
                enabled = !isSigningIn,
                colors = ButtonDefaults.buttonColors(containerColor = brand.primary),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("customer_direct_signin_button"),
              ) {
                if (isSigningIn) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                  Spacer(Modifier.width(8.dp))
                  Text(if (isBn) "সাইন ইন হচ্ছে..." else "Signing In...", fontWeight = FontWeight.Bold)
                } else {
                  Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(
                    if (isBn) "এগিয়ে যান ও অ্যাকাউন্ট সেভ করুন" else "Sign In & Continue",
                    fontWeight = FontWeight.Bold,
                  )
                }
              }

              OutlinedButton(
                onClick = {
                  if (phone.length != 10) {
                    otpErrorMsg =
                      if (isBn) "অনুগ্রহ করে সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।"
                      else "Please enter a valid 10-digit mobile number."
                  } else {
                    otpErrorMsg = ""
                    scope.launch {
                      val res = onRequestOtp(phone)
                      challenge = res
                      if (res.accepted) cooldownSec = res.cooldownSeconds else otpErrorMsg = res.smsStatusMessage
                    }
                  }
                },
                enabled = cooldownSec == 0,
                modifier = Modifier.fillMaxWidth().testTag("send_otp_button"),
              ) {
                Text(
                  when {
                    cooldownSec > 0 && isBn -> "আবার OTP পাঠান ${cooldownSec}s পর"
                    cooldownSec > 0 -> "Resend OTP in ${cooldownSec}s"
                    isBn -> "অথবা ৬-সংখ্যার OTP দিয়ে ভেরিফাই করুন"
                    else -> "Or Verify via 6-Digit OTP"
                  }
                )
              }

              if (challenge?.requiresNotificationPermission == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                OutlinedButton(
                  onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(if (isBn) "OTP পেতে নোটিফিকেশন চালু করুন" else "Allow Notification to Receive OTP")
                }
              }

              if (challenge != null && challenge!!.accepted) {
                Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(challenge!!.smsStatusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFF166534))
                    OutlinedTextField(
                      value = otpCode,
                      onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                      label = { Text(if (isBn) "৬-সংখ্যার OTP লিখুন" else "Enter 6-Digit OTP") },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth().testTag("customer_otp_input"),
                    )
                    Button(
                      onClick = {
                        val (ok, msg) = onVerifyOtp(phone, otpCode, fullName)
                        if (!ok) otpErrorMsg = msg
                        else {
                          otpErrorMsg = ""
                          challenge = null
                          otpCode = ""
                        }
                      },
                      modifier = Modifier.fillMaxWidth().testTag("verify_otp_button"),
                    ) {
                      Text(if (isBn) "OTP ভেরিফাই করুন" else "Verify 6-Digit OTP")
                    }
                  }
                }
              }

              val combinedErr = authError.ifBlank { otpErrorMsg }
              if (combinedErr.isNotBlank()) {
                Text(combinedErr, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      } else {
        item {
          val customer =
            loggedInCustomer ?: CustomerAccount(
              phone = "",
              name = authSession.displayName,
              email = authSession.email,
              googleUid = authSession.uid.orEmpty(),
              googleVerified = authSession.email.isNotBlank(),
            )
          var editName by remember(customer) { mutableStateOf(customer.name) }
          var editEmail by remember(customer) { mutableStateOf(customer.email) }
          var editAddress by remember(customer) { mutableStateOf(customer.address) }
          var editCity by remember(customer) { mutableStateOf(customer.city) }
          var editPin by remember(customer) { mutableStateOf(customer.pincode) }

          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
              Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                    Text(customer.name.ifBlank { "A1 Gift Customer" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (authSession.isSignedIn) {
                      Surface(
                        color = if (authSession.isAdminOrOwner) Color(0xFFFEF3C7) else Color(0xFFDBEAFE),
                        shape = RoundedCornerShape(6.dp),
                      ) {
                        Text(
                          authSession.role.name.lowercase().replaceFirstChar { it.uppercase() },
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.Bold,
                          color = if (authSession.isAdminOrOwner) Color(0xFF92400E) else Color(0xFF1E40AF),
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  if (customer.email.isNotBlank()) {
                    Text(customer.email, style = MaterialTheme.typography.bodySmall, color = Color(0xFF57534E))
                  }
                  Text(
                    if (customer.phone.length == 10) "+91 ${customer.phone} • $ordersCount Orders"
                    else "$ordersCount Orders",
                    style = MaterialTheme.typography.labelMedium,
                    color = SuccessGreen,
                  )
                }
                TextButton(onClick = onLogout, modifier = Modifier.testTag("customer_logout_button")) {
                  Text(if (isBn) "লগআউট" else "Logout")
                }
              }
            }

            // Optional 6-Digit Mobile OTP Verification Card
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (customer.phoneVerified && customer.phone.length == 10 && !showChangePhoneForm) {
                  Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(12.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          if (isBn) "মোবাইল নম্বর যুক্ত ও ভেরিফায়েড" else "Mobile Number Linked & Synced",
                          style = MaterialTheme.typography.labelLarge,
                          color = SuccessGreen,
                          fontWeight = FontWeight.Bold,
                        )
                        Text(
                          if (isBn) "+91 ${customer.phone} ক্লাউড ফায়ারস্টোরে সেভ করা হয়েছে।"
                          else "+91 ${customer.phone} is saved to your Cloud Firestore account.",
                          style = MaterialTheme.typography.bodySmall,
                          color = Color(0xFF166534),
                        )
                      }
                      TextButton(onClick = { showChangePhoneForm = true; challenge = null; otpCode = ""; otpErrorMsg = "" }) {
                        Text(if (isBn) "বদলান" else "Update")
                      }
                    }
                  }
                } else {
                  Text(
                    if (isBn) "সিকিউর ৬-সংখ্যার মোবাইল OTP ভেরিফিকেশন" else "Secure 6-Digit Mobile OTP Verification",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    if (isBn) {
                      "আপনার নিজের ১০-সংখ্যার মোবাইল নম্বর ভেরিফাই করুন। অন্যের নম্বর বা স্টোর অ্যাডমিনের নম্বর ব্যবহার করলে সিস্টেম স্বয়ংক্রিয়ভাবে ব্লক করবে।"
                    } else {
                      "Verify your personal 10-digit mobile number. Numbers registered to store staff, sellers, or other verified accounts are automatically blocked."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF57534E),
                  )
                  OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
                    label = { Text(if (isBn) "আপনার নিজের ১০-সংখ্যার মোবাইল *" else "Your Personal 10-Digit Mobile *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_auth_phone"),
                  )
                  Button(
                    onClick = {
                      if (phone.length != 10) {
                        otpErrorMsg =
                          if (isBn) "অনুগ্রহ করে সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।"
                          else "Please enter a valid 10-digit mobile number."
                      } else {
                        otpErrorMsg = ""
                        scope.launch {
                          val res = onRequestOtp(phone)
                          challenge = res
                          if (res.accepted) {
                            cooldownSec = res.cooldownSeconds
                          } else {
                            otpErrorMsg = res.smsStatusMessage
                          }
                        }
                      }
                    },
                    enabled = cooldownSec == 0,
                    modifier = Modifier.fillMaxWidth().testTag("send_otp_button"),
                  ) {
                    Text(
                      when {
                        cooldownSec > 0 && isBn -> "আবার OTP পাঠান ${cooldownSec}s পর"
                        cooldownSec > 0 -> "Resend OTP in ${cooldownSec}s"
                        isBn -> "৬-সংখ্যার সিকিউর OTP পাঠান"
                        else -> "Send 6-Digit Secure OTP"
                      }
                    )
                  }

                  if (challenge?.requiresNotificationPermission == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    OutlinedButton(
                      onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(if (isBn) "সিকিউর OTP পেতে নোটিফিকেশন চালু করুন" else "Allow Notification to Receive Secure OTP")
                    }
                  }

                  if (challenge != null && challenge!!.accepted) {
                    Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
                      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(challenge!!.smsStatusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFF166534))
                        OutlinedTextField(
                          value = otpCode,
                          onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                          label = { Text(if (isBn) "৬-সংখ্যার OTP লিখুন" else "Enter 6-Digit OTP") },
                          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                          singleLine = true,
                          modifier = Modifier.fillMaxWidth().testTag("customer_otp_input"),
                        )
                        Button(
                          onClick = {
                            val (ok, msg) = onVerifyOtp(phone, otpCode, customer.name)
                            if (!ok) {
                              otpErrorMsg = msg
                            } else {
                              otpErrorMsg = ""
                              challenge = null
                              otpCode = ""
                              showChangePhoneForm = false
                            }
                          },
                          modifier = Modifier.fillMaxWidth().testTag("verify_otp_button"),
                        ) {
                          Text(if (isBn) "৬-সংখ্যার OTP ভেরিফাই করুন" else "Verify 6-Digit OTP")
                        }
                      }
                    }
                  }

                  if (otpErrorMsg.isNotBlank()) {
                    Surface(color = Color(0xFFFEF2F2), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, Color(0xFFFECACA))) {
                      Text(
                        otpErrorMsg,
                        color = Color(0xFF991B1B),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                      )
                    }
                  }
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(onClick = { onDismiss(); onOpenMyOrders() }, modifier = Modifier.weight(1f)) {
                Text(if (isBn) "আমার অর্ডার ($ordersCount)" else "My Orders ($ordersCount)")
              }
              OutlinedButton(onClick = { onDismiss(); onOpenWishlist() }, modifier = Modifier.weight(1f)) {
                Text(if (isBn) "উইশলিস্ট ($wishlistCount)" else "Wishlist ($wishlistCount)")
              }
            }
            OutlinedButton(onClick = { onDismiss(); onOpenSellerHub() }, modifier = Modifier.fillMaxWidth()) {
              Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (isBn) "সেলার হাব খুলুন" else "Open Multi-Vendor Seller Hub")
            }

            var profileSaveState by remember(customer.phone) { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
            val isSavingProfile = profileSaveState is SaveFeedbackState.Saving

            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isBn) "সেভ করা ডেলিভারি প্রোফাইল" else "Saved Delivery Profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                InlineSaveFeedbackBanner(
                  state = profileSaveState,
                  onDismiss = { profileSaveState = SaveFeedbackState.Idle },
                )
                OutlinedTextField(value = editName, onValueChange = { editName = it; profileSaveState = SaveFeedbackState.Idle }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = editEmail, onValueChange = { editEmail = it; profileSaveState = SaveFeedbackState.Idle }, label = { Text("Verified Email") }, readOnly = customer.googleVerified, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = editAddress, onValueChange = { editAddress = it; profileSaveState = SaveFeedbackState.Idle }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = editCity, onValueChange = { editCity = it; profileSaveState = SaveFeedbackState.Idle }, label = { Text("City") }, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = editPin, onValueChange = { editPin = it.filter { c -> c.isDigit() }.take(6); profileSaveState = SaveFeedbackState.Idle }, label = { Text("Pincode") }, modifier = Modifier.weight(1f))
                }
                Button(
                  onClick = {
                    if (isSavingProfile) return@Button
                    val cleanName = editName.trim()
                    val cleanPin = editPin.trim()
                    if (cleanName.isBlank()) {
                      profileSaveState = SaveFeedbackState.Error(if (isBn) "অনুগ্রহ করে আপনার পুরো নাম লিখুন।" else "Please enter your full name before saving.")
                      return@Button
                    }
                    if (cleanPin.isNotBlank() && cleanPin.length != 6) {
                      profileSaveState = SaveFeedbackState.Error(if (isBn) "সঠিক ৬-সংখ্যার পিনকোড দিন।" else "Please enter a valid 6-digit pincode.")
                      return@Button
                    }
                    scope.launch {
                      profileSaveState = SaveFeedbackState.Saving(if (isBn) "প্রোফাইল সেভ হচ্ছে..." else "Saving profile & syncing...")
                      delay(220)
                      onUpdateProfile(cleanName, editEmail.trim(), editAddress.trim(), editCity.trim(), cleanPin)
                      profileSaveState = SaveFeedbackState.Success(
                        if (isBn) "প্রোফাইল সফলভাবে সেভ ও সিঙ্ক হয়েছে!"
                        else "Delivery profile saved & synced live!",
                      )
                    }
                  },
                  enabled = !isSavingProfile,
                  modifier = Modifier.fillMaxWidth().testTag("save_customer_profile_button"),
                ) {
                  if (isSavingProfile) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isBn) "সেভ হচ্ছে..." else "Saving...")
                  } else {
                    Text(if (isBn) "প্রোফাইল সেভ করুন" else "Save Profile")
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
fun WebsiteQrModal(
  shopConfig: ShopConfig,
  productCount: Int = 14,
  onOpenSharedLink: (String) -> Unit = {},
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var sharedInput by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${shopConfig.shopName} QR & Share") },
    text = {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DeterministicQrMatrix(payload = shopConfig.websiteUrl, modifier = Modifier.size(160.dp))
        Text(shopConfig.websiteUrl, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Text("Share catalog link so anyone with this APK installed opens the full gift catalog directly.", style = MaterialTheme.typography.bodySmall)
        Button(
          onClick = { shareFullStoreCatalogLink(context, shopConfig, productCount) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Share Catalog Link Across APKs")
        }
        HorizontalDivider()
        OutlinedTextField(
          value = sharedInput,
          onValueChange = { sharedInput = it },
          label = { Text("Paste Shared Link or Product ID") },
          placeholder = { Text("ajabbazaar://product/...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (sharedInput.isNotBlank()) {
          OutlinedButton(
            onClick = {
              onOpenSharedLink(sharedInput)
              onDismiss()
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Open Shared Gift / Catalog")
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { openExternalUrl(context, shopConfig.websiteUrl) }) { Text("Open Store URL") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}

@Composable
fun AndroidAppModal(
  shopConfig: ShopConfig,
  productCount: Int = 14,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${shopConfig.shopName} Android App") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("You are running the official native Android app for ${shopConfig.shopName}!")
        Text("• Instant custom photo uploads\n• Direct UPI (GPay, PhonePe, Paytm)\n• Live order tracking & Seller Hub\n• Direct deep-link gift & catalog sharing", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(
          onClick = { shareFullStoreCatalogLink(context, shopConfig, productCount) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Share Catalog with Friends")
        }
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
              GiftMediaImage(
                p.imageUris.firstOrNull(),
                p.imageResNames.firstOrNull(),
                p.name,
                Modifier.size(60.dp).clip(RoundedCornerShape(8.dp)),
                targetWidthDp = 64.dp,
                targetHeightDp = 64.dp,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text("₹${p.price.toInt()}", style = PriceTypography.cardPrice, color = LocalStoreBrandColors.current.primary)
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
