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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.CartPricing
import com.example.data.security.GoogleAuthHelper
import com.example.data.security.OtpChallengeResult
import com.example.data.security.SecurityUtils
import com.example.data.security.VerifiedGoogleProfile
import com.example.ui.components.*
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartAndCheckoutModal(
  cartItems: List<CartItem>,
  products: List<Product>,
  existingOrders: List<Order> = emptyList(),
  pricing: CartPricing,
  allowedPaymentMethods: List<PaymentMethod>,
  shopConfig: ShopConfig,
  loggedInCustomer: CustomerAccount?,
  appLanguage: AppLanguage = AppLanguage.EN,
  onPersistMedia: (Uri) -> String = { it.toString() },
  onUpdateQuantity: (String, Int) -> Unit,
  onRemoveItem: (String) -> Unit,
  onGoogleVerified: (VerifiedGoogleProfile) -> Unit,
  onRequestOtp: suspend (String) -> OtpChallengeResult,
  onVerifyOtp: (String, String, String) -> Pair<Boolean, String>,
  onPlaceOrder: (
    customerName: String,
    customerPhone: String,
    altPhone: String,
    address: String,
    city: String,
    pincode: String,
    notes: String,
    paymentMethod: PaymentMethod,
    utrNumber: String,
    markPaid: Boolean,
    paymentProofUri: String,
  ) -> Order?,
  onOpenTrackOrder: () -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val brand = LocalStoreBrandColors.current
  val isBn = appLanguage == AppLanguage.BN
  val productsById = remember(products) { products.associateBy { it.id } }

  var isCheckoutStep by remember { mutableStateOf(false) }
  var placedOrder by remember { mutableStateOf<Order?>(null) }

  var countryCode by remember { mutableStateOf("+91") }
  var customerName by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer?.name.orEmpty()) }
  var customerPhone by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer?.phone.orEmpty()) }
  var altPhone by remember { mutableStateOf("") }
  var address by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer?.address.orEmpty()) }
  var city by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer?.city.orEmpty()) }
  var pincode by remember(loggedInCustomer) { mutableStateOf(loggedInCustomer?.pincode.orEmpty()) }
  var notes by remember { mutableStateOf("") }
  var selectedPayment by remember(allowedPaymentMethods) {
    mutableStateOf(allowedPaymentMethods.firstOrNull() ?: PaymentMethod.COD)
  }
  var utrNumber by remember { mutableStateOf("") }
  var paymentProofUri by remember { mutableStateOf("") }
  var upiLaunchStatus by remember { mutableStateOf("") }
  var formError by remember { mutableStateOf("") }
  var showValidationErrors by remember { mutableStateOf(false) }
  var isPlacingOrder by remember { mutableStateOf(false) }
  val checkoutListState = rememberLazyListState()
  val proofPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) paymentProofUri = onPersistMedia(uri)
    }

  val deliveryValidation =
    remember(customerName, customerPhone, address, city, pincode, appLanguage) {
      SecurityUtils.validateDeliveryDetails(
        customerName = customerName,
        customerPhone = customerPhone,
        address = address,
        city = city,
        pincode = pincode,
        language = appLanguage,
      )
    }
  val cleanNormalizedPhone = remember(customerPhone) { SecurityUtils.normalizeIndianPhone(customerPhone) }
  val cleanPincode = remember(pincode) { pincode.trim() }

  LaunchedEffect(deliveryValidation.isValid) {
    if (deliveryValidation.isValid) {
      formError = ""
    }
  }

  fun requireValidDeliveryBeforeAction(): Boolean {
    if (deliveryValidation.isValid) {
      formError = ""
      return true
    }
    showValidationErrors = true
    formError = deliveryValidation.summaryMessage
    scope.launch { checkoutListState.animateScrollToItem(1) }
    return false
  }

  // Google + Anti-Hijack 6-Digit OTP verification
  var isGoogleBusy by remember { mutableStateOf(false) }
  var googleError by remember { mutableStateOf("") }
  var otpChallenge by remember { mutableStateOf<OtpChallengeResult?>(null) }
  var otpInput by remember { mutableStateOf("") }
  var otpErrorMsg by remember { mutableStateOf("") }
  var otpVerifiedNotice by remember(loggedInCustomer) {
    mutableStateOf(loggedInCustomer?.phoneVerified == true && loggedInCustomer.phone.length == 10)
  }
  var cooldownSec by remember { mutableIntStateOf(0) }

  LaunchedEffect(cooldownSec) {
    if (cooldownSec > 0) {
      delay(1000L)
      cooldownSec -= 1
    }
  }

  val notifLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted && customerPhone.length == 10) {
        scope.launch {
          val res = onRequestOtp(customerPhone)
          otpChallenge = res
          if (res.accepted) cooldownSec = res.cooldownSeconds else otpErrorMsg = res.smsStatusMessage
        }
      }
    }

  // Online Payment Gateway Modal
  var showOnlineGatewayModal by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text(
            when {
              placedOrder != null && placedOrder!!.paymentStatus == PaymentStatus.PAID -> "Order Confirmed!"
              placedOrder != null -> "Order Submitted!"
              isCheckoutStep -> "Secure Checkout"
              else -> "Your Gift Cart (${cartItems.sumOf { it.quantity }})"
            }
          )
        },
        navigationIcon = {
          IconButton(
            onClick = {
              if (placedOrder != null) onDismiss()
              else if (isCheckoutStep) isCheckoutStep = false
              else onDismiss()
            }
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { padding ->
    if (placedOrder != null) {
      val order = placedOrder!!
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        item {
          Icon(
            if (order.paymentStatus == PaymentStatus.PAID || order.paymentMethod == PaymentMethod.COD || order.paymentMethod == PaymentMethod.WHATSAPP) {
              Icons.Rounded.CheckCircle
            } else {
              Icons.Rounded.VerifiedUser
            },
            contentDescription = null,
            tint = if (order.paymentStatus == PaymentStatus.PAID) SuccessGreen else brand.primary,
            modifier = Modifier.size(64.dp),
          )
          Spacer(Modifier.height(6.dp))
          Text("Thank You, ${order.customerName}!", style = MaterialTheme.typography.headlineSmall)
          Text("Order ID: ${order.id}", style = MaterialTheme.typography.titleMedium, color = brand.primary, fontWeight = FontWeight.Bold)
          Text("Total: ₹${order.totalAmount.toInt()} • ${order.paymentMethod.label}", style = PriceTypography.ledgerAmount)
          if (order.onlineDiscount > 0.0) {
            Spacer(Modifier.height(4.dp))
            Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(8.dp)) {
              Text(
                if (isBn) "${order.onlineDiscountLabel.ifBlank { "অনলাইন পেমেন্ট ছাড়" }}: -₹${order.onlineDiscount.toInt()} সেভ হয়েছে!"
                else "${order.onlineDiscountLabel.ifBlank { "Online Pay Discount" }}: Saved ₹${order.onlineDiscount.toInt()}!",
                style = PriceTypography.savingsTag,
                color = SuccessGreen,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
          if (order.paymentStatus == PaymentStatus.PENDING && order.paymentMethod !in setOf(PaymentMethod.COD, PaymentMethod.WHATSAPP)) {
            Spacer(Modifier.height(4.dp))
            Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
              Text(
                if (isBn) "পেমেন্ট স্ট্যাটাস: পেন্ডিং (UTR: ${order.utrNumber}) — স্টোর ওনার ভেরিফাই করার পর কনফার্ম হবে।"
                else "Payment Verification Pending (UTR: ${order.utrNumber}) — Owner will confirm once received.",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF92400E),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
        item {
          Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                if (isBn) "অর্ডারকৃত গিফটসমূহ (${order.items.sumOf { it.quantity }})" else "Ordered Gifts (${order.items.sumOf { it.quantity }})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              order.items.forEach { item ->
                OrderItemThumbnailRow(
                  item = item,
                  fallbackProduct = productsById[item.productId],
                )
              }
              HorizontalDivider()
              Text(
                "Delivery: ${order.address}, ${order.city} - ${order.pincode} (${order.customerPhone})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        item {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { shareOrderReceiptText(context, order, shopConfig.shopName) }, modifier = Modifier.weight(1f)) {
              Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Receipt")
            }
            Button(
              onClick = {
                onDismiss()
                onOpenTrackOrder()
              },
              modifier = Modifier.weight(1f),
            ) {
              Text("Track Order")
            }
          }
        }
      }
      return@Scaffold
    }

    if (cartItems.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, tint = brand.primary, modifier = Modifier.size(64.dp))
          Text("Your gift cart is empty", style = MaterialTheme.typography.titleLarge)
          Text("Add personalized mugs, LED lamps, or hampers to get started.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Button(onClick = onDismiss) { Text("Browse Gifts") }
        }
      }
      return@Scaffold
    }

    LazyColumn(
      state = checkoutListState,
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!isCheckoutStep) {
        items(cartItems, key = { it.id }) { ci ->
          val p = productsById[ci.productId]
          if (p != null) {
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                  GiftMediaImage(
                    p.imageUris.firstOrNull(),
                    p.imageResNames.firstOrNull(),
                    p.name,
                    Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)),
                  )
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text("₹${p.price.toInt()} each", style = PriceTypography.ledgerAmount, color = brand.primary)
                    if (ci.customMessage.isNotBlank()) {
                      Text("Custom Msg: \"${ci.customMessage}\"", style = MaterialTheme.typography.labelSmall, color = Color(0xFF57534E))
                    }
                  }
                  IconButton(onClick = { onRemoveItem(ci.id) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color(0xFFDC2626))
                  }
                }
                if (ci.customPhotoUris.isNotEmpty()) {
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ci.customPhotoUris) { uri ->
                      GiftMediaImage(uri, null, "Custom photo", Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)))
                    }
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                  FilledTonalIconButton(onClick = { onUpdateQuantity(ci.id, -1) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                  }
                  Text("  ${ci.quantity}  ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  FilledTonalIconButton(onClick = { onUpdateQuantity(ci.id, 1) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase")
                  }
                }
              }
            }
          }
        }

        item {
          PricingSummaryCard(pricing = pricing, shopConfig = shopConfig, selectedPayment = null, isBn = isBn)
        }

        item {
          Button(
            onClick = { isCheckoutStep = true },
            colors = ButtonDefaults.buttonColors(containerColor = brand.button),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("proceed_to_checkout_button"),
          ) {
            Text(
              if (pricing.onlineDiscountEnabled) "Proceed to Checkout • From ₹${pricing.onlineTotal.toInt()}"
              else "Proceed to Checkout • ₹${pricing.total.toInt()}",
              style = PriceTypography.ledgerTotal,
              color = Color.White,
            )
          }
        }
      } else {
        // Ordered Items Preview (with product thumbnails visible during checkout)
        item {
          Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  if (isBn) "আপনার অর্ডার (${cartItems.sumOf { it.quantity }}টি আইটেম)" else "Order Items (${cartItems.sumOf { it.quantity }})",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = { isCheckoutStep = false }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                  Text(if (isBn) "কার্ট দেখুন" else "Edit Cart")
                }
              }
              cartItems.forEach { ci ->
                val p = productsById[ci.productId]
                if (p != null) {
                  val previewItem =
                    OrderItem(
                      productId = p.id,
                      productName = p.name,
                      sellerId = p.sellerId,
                      sellerName = p.sellerName,
                      quantity = ci.quantity,
                      unitPrice = p.price,
                      unitMrp = p.mrp,
                      customMessage = ci.customMessage,
                      customPhotoUris = ci.customPhotoUris,
                      imageResName = p.imageResNames.firstOrNull().orEmpty(),
                      imageUri = p.imageUris.firstOrNull().orEmpty(),
                    )
                  OrderItemThumbnailRow(
                    item = previewItem,
                    fallbackProduct = p,
                    thumbnailSize = 54.dp,
                  )
                }
              }
            }
          }
        }

        // Checkout Form
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (loggedInCustomer == null) {
              Surface(
                color = Color(0xFFEFF6FF),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                  Text(
                    if (isBn) "গেস্ট চেকআউট চালু আছে — কোনো লগইন ছাড়াই অর্ডার করুন"
                    else "Guest Checkout Ready • No login required to place your order",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF1E3A8A),
                  )
                }
              }
            }
            Text(if (isBn) "ডেলিভারি ঠিকানা ও তথ্য *" else "Delivery Details *", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
              value = customerName,
              onValueChange = { customerName = it },
              label = { Text("Full Name *") },
              isError = showValidationErrors && deliveryValidation.nameError != null,
              supportingText =
                if (showValidationErrors && deliveryValidation.nameError != null) {
                  { Text(deliveryValidation.nameError) }
                } else null,
              modifier = Modifier.fillMaxWidth().testTag("checkout_name_input"),
              singleLine = true,
            )
            CountryPhoneInput(
              countryCode = countryCode,
              phone = customerPhone,
              onCountryCodeChange = { countryCode = it },
              onPhoneChange = { customerPhone = it.filter { ch -> ch.isDigit() }.take(10) },
              isError = showValidationErrors && deliveryValidation.phoneError != null,
              errorText = if (showValidationErrors) deliveryValidation.phoneError else null,
            )
            // Optional Anti-Hijack 6-Digit Mobile OTP Verification (no Google Sign-In required)
            if (!(otpVerifiedNotice && customerPhone == loggedInCustomer?.phone) && customerPhone.length == 10) {
              Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(
                      if (isBn) "ঐচ্ছিক: ৬-সংখ্যার মোবাইল OTP ভেরিফাই করুন" else "Optional: Verify Mobile via 6-Digit OTP",
                      style = MaterialTheme.typography.labelLarge,
                      color = SuccessGreen,
                    )
                    TextButton(
                      enabled = cooldownSec == 0,
                      onClick = {
                        otpErrorMsg = ""
                        scope.launch {
                          val res = onRequestOtp(customerPhone)
                          otpChallenge = res
                          if (res.accepted) cooldownSec = res.cooldownSeconds else otpErrorMsg = res.smsStatusMessage
                        }
                      },
                    ) {
                      Text(if (cooldownSec > 0) "${cooldownSec}s" else "Send OTP")
                    }
                  }
                  if (otpChallenge?.requiresNotificationPermission == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    OutlinedButton(
                      onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Text("Allow Notification for Secure OTP")
                    }
                  }
                  if (otpChallenge != null && otpChallenge!!.accepted) {
                    Text(otpChallenge!!.smsStatusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFF166534))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      OutlinedTextField(
                        value = otpInput,
                        onValueChange = { otpInput = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("6-Digit OTP") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                      )
                      Button(
                        onClick = {
                          val (ok, msg) = onVerifyOtp(customerPhone, otpInput, customerName)
                          if (ok) {
                            otpVerifiedNotice = true
                            otpErrorMsg = ""
                          } else {
                            otpErrorMsg = msg
                          }
                        }
                      ) {
                        Text("Verify")
                      }
                    }
                  }
                  if (otpErrorMsg.isNotBlank()) {
                    Text(otpErrorMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                  }
                }
              }
            }
            OutlinedTextField(value = altPhone, onValueChange = { altPhone = it.filter { ch -> ch.isDigit() }.take(10) }, label = { Text("Alternate Phone (Optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(
              value = address,
              onValueChange = { address = it },
              label = { Text("House / Street / Landmark *") },
              isError = showValidationErrors && deliveryValidation.addressError != null,
              supportingText =
                if (showValidationErrors && deliveryValidation.addressError != null) {
                  { Text(deliveryValidation.addressError) }
                } else null,
              modifier = Modifier.fillMaxWidth().testTag("checkout_address_input"),
              minLines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text("City *") },
                isError = showValidationErrors && deliveryValidation.cityError != null,
                supportingText =
                  if (showValidationErrors && deliveryValidation.cityError != null) {
                    { Text(deliveryValidation.cityError) }
                  } else null,
                modifier = Modifier.weight(1f).testTag("checkout_city_input"),
                singleLine = true,
              )
              OutlinedTextField(
                value = pincode,
                onValueChange = { pincode = it.filter { ch -> ch.isDigit() }.take(6) },
                label = { Text("Pincode *") },
                isError = showValidationErrors && deliveryValidation.pincodeError != null,
                supportingText =
                  if (showValidationErrors && deliveryValidation.pincodeError != null) {
                    { Text(deliveryValidation.pincodeError) }
                  } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("checkout_pincode_input"),
                singleLine = true,
              )
            }
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Delivery / Gift Wrap Notes") }, modifier = Modifier.fillMaxWidth())
          }
        }

        // Payment Methods
        item {
          val activePayable = pricing.payableTotalFor(selectedPayment)
          Text(if (isBn) "পেমেন্ট পদ্ধতি বেছে নিন" else "Choose Payment Method", style = MaterialTheme.typography.titleLarge)
          if (pricing.onlineDiscountEnabled) {
            Spacer(Modifier.height(6.dp))
            Surface(
              color = Color(0xFFECFDF5),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
              modifier = Modifier.fillMaxWidth().testTag("checkout_online_discount_banner"),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(color = SuccessGreen, shape = RoundedCornerShape(6.dp)) {
                  Text(
                    pricing.onlineBadgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    if (isBn) "অনলাইনে পেমেন্ট করলে ₹${pricing.onlineDiscountAmount.toInt()} ছাড় (দাম ₹${pricing.onlineTotal.toInt()})"
                    else "Pay online for ₹${pricing.onlineTotal.toInt()} & Save ₹${pricing.onlineDiscountAmount.toInt()}",
                    style = PriceTypography.savingsTag,
                    color = Color(0xFF065F46),
                  )
                  if (pricing.onlinePromoSubtext.isNotBlank()) {
                    Text(
                      pricing.onlinePromoSubtext,
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF047857),
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
          if (!deliveryValidation.isValid && selectedPayment.isOnlinePrepaidMethod()) {
            Spacer(Modifier.height(6.dp))
            Surface(
              color = Color(0xFFFEF2F2),
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
              modifier = Modifier.fillMaxWidth().clickable { requireValidDeliveryBeforeAction() },
            ) {
              Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                Text(
                  if (isBn) "অনলাইন পেমেন্টের আগে উপরের নাম, মোবাইল, ঠিকানা, শহর এবং ৬-সংখ্যার পিনকোড পূরণ করুন।"
                  else "Please complete Full Name, 10-digit Mobile, Address, City & 6-digit Pincode above before online payment.",
                  style = MaterialTheme.typography.bodySmall,
                  color = Color(0xFFB91C1C),
                )
              }
            }
          }
          Spacer(Modifier.height(8.dp))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            allowedPaymentMethods.forEach { method ->
              val selected = method == selectedPayment
              val isPrepaid = method.isOnlinePrepaidMethod()
              val hasDiscount = isPrepaid && pricing.onlineDiscountEnabled
              val methodPayable = pricing.payableTotalFor(method)
              val subtitle =
                when (method) {
                  PaymentMethod.UPI -> "GPay, PhonePe, Paytm, BHIM • 12-Digit UTR Required"
                  PaymentMethod.NAVI_UPI -> "Pay directly in Navi UPI App • 12-Digit UTR Required"
                  PaymentMethod.PHONEPE -> "PhonePe / UPI Gateway • Verified UTR Required"
                  PaymentMethod.RAZORPAY -> "Cards / UPI / QR • Verified UTR Required"
                  PaymentMethod.CASHFREE -> "Instant UPI / QR • Verified UTR Required"
                  PaymentMethod.COD -> "Pay cash when your gift is delivered (Standard price)"
                  PaymentMethod.WHATSAPP -> "Send order details directly to store WhatsApp"
                }
              Surface(
                color = if (selected) brand.primary.copy(alpha = 0.08f) else Color.White,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, if (selected) brand.primary else Color(0xFFE7E5E4)),
                modifier = Modifier.fillMaxWidth().clickable {
                  selectedPayment = method
                  formError = ""
                }.testTag("pay_method_${method.name.lowercase()}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  RadioButton(selected = selected, onClick = { selectedPayment = method; formError = "" })
                  PaymentMethodBrandLogo(method = method, modifier = Modifier.size(40.dp))
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(method.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (method == PaymentMethod.UPI) {
                      Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                      ) {
                        UpiAppBrandLogo(UpiAppBrand.GPAY, Modifier.size(22.dp))
                        UpiAppBrandLogo(UpiAppBrand.PHONEPE, Modifier.size(22.dp))
                        UpiAppBrandLogo(UpiAppBrand.PAYTM, Modifier.size(22.dp))
                        UpiAppBrandLogo(UpiAppBrand.NAVI, Modifier.size(22.dp))
                        UpiAppBrandLogo(UpiAppBrand.BHIM, Modifier.size(22.dp))
                      }
                    }
                    if (hasDiscount) {
                      Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(5.dp)) {
                        Text(
                          "${pricing.onlineBadgeLabel} • Save ₹${pricing.onlineDiscountAmount.toInt()}",
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.Bold,
                          color = Color(0xFF047857),
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      "₹${methodPayable.toInt()}",
                      style = PriceTypography.cardPrice.copy(fontSize = 15.sp),
                      color = if (hasDiscount) SuccessGreen else MaterialTheme.colorScheme.onSurface,
                    )
                    if (hasDiscount && pricing.total > methodPayable) {
                      Text(
                        "₹${pricing.total.toInt()}",
                        style = PriceTypography.mrpStrikethrough,
                        textDecoration = TextDecoration.LineThrough,
                        color = Color(0xFF94A3B8),
                      )
                    } else if (method == PaymentMethod.COD && pricing.onlineDiscountEnabled) {
                      Text(
                        "Standard",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                      )
                    }
                  }
                }
              }
            }
          }
          Spacer(Modifier.height(2.dp))
          if (false) Text("$activePayable")
        }

        // Direct UPI / Navi UPI Deep Link + QR + Mandatory Validated UTR section
        if (selectedPayment == PaymentMethod.UPI || selectedPayment == PaymentMethod.NAVI_UPI) {
          item {
            val activePayable = pricing.payableTotalFor(selectedPayment)
            val previewRef = remember { "ABG${(1000..9999).random()}" }
            val upiUrl = remember(shopConfig.upiId, activePayable) {
              buildUpiDeepLink(shopConfig.upiId, shopConfig.shopName, activePayable, previewRef)
            }
            val utrCheck = remember(utrNumber, existingOrders, appLanguage) {
              SecurityUtils.validateUtrNumber(utrNumber, existingOrders, appLanguage)
            }
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.35f))) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  PaymentMethodBrandLogo(method = selectedPayment, modifier = Modifier.size(40.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Pay ₹${activePayable.toInt()} via ${selectedPayment.label}", style = PriceTypography.cardPrice.copy(fontSize = 15.sp))
                    if (pricing.onlineDiscountEnabled) {
                      Text(
                        "Includes ${pricing.onlineBadgeLabel} (-₹${pricing.onlineDiscountAmount.toInt()})",
                        style = PriceTypography.savingsTag,
                        color = SuccessGreen,
                      )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Text("UPI: ${shopConfig.upiId}", style = MaterialTheme.typography.bodySmall, color = brand.primary, fontWeight = FontWeight.SemiBold)
                      TextButton(
                        onClick = {
                          copyToClipboard(context, "UPI ID", shopConfig.upiId)
                          upiLaunchStatus = if (isBn) "UPI ID কপি হয়েছে!" else "UPI ID copied!"
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                      ) {
                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                      }
                    }
                  }
                }

                DeterministicQrMatrix(payload = upiUrl, modifier = Modifier.size(144.dp))

                Text(
                  if (isBn) "নিচের যেকোনো UPI অ্যাপে ট্যাপ করে পেমেন্ট করুন:" else "Tap any UPI app below to open & pay directly:",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.fillMaxWidth(),
                )
                UpiAppLaunchGrid(
                  upiUrl = upiUrl,
                  preferredBrand = if (selectedPayment == PaymentMethod.NAVI_UPI) UpiAppBrand.NAVI else null,
                  onBeforeLaunch = { requireValidDeliveryBeforeAction() },
                  onLaunchStatus = { upiLaunchStatus = it },
                )
                if (upiLaunchStatus.isNotBlank()) {
                  Text(upiLaunchStatus, style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F766E), modifier = Modifier.fillMaxWidth())
                }

                Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A)), modifier = Modifier.fillMaxWidth()) {
                  Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                    Text(
                      if (isBn) "সিকিউরিটি: টাকা পাঠানোর পর ১২-সংখ্যার আসল UTR নম্বর না দিলে অর্ডার হবে না। ওনার যাচাই করার পর পেমেন্ট কনফার্ম হবে।"
                      else "Security Check: A real 12-digit UTR is required before placing order. Owner verifies every online payment.",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF92400E),
                    )
                  }
                }

                OutlinedTextField(
                  value = utrNumber,
                  onValueChange = { utrNumber = it; formError = "" },
                  label = { Text(if (isBn) "১২-সংখ্যার UTR / Transaction Ref *" else "Enter 12-Digit UTR / Transaction Ref *") },
                  placeholder = { Text("e.g. 432198765432") },
                  isError = utrNumber.isNotBlank() && !utrCheck.first,
                  supportingText = {
                    if (utrNumber.isNotBlank() && !utrCheck.first) {
                      Text(utrCheck.second)
                    } else if (utrCheck.first) {
                      Text(if (isBn) "UTR ফরম্যাট সঠিক ✓" else "UTR format verified ✓", color = SuccessGreen)
                    }
                  },
                  modifier = Modifier.fillMaxWidth().testTag("checkout_utr_input"),
                  singleLine = true,
                )

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(
                    onClick = { proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f),
                  ) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (paymentProofUri.isBlank()) "Attach Payment Screenshot (Optional)" else "Screenshot Attached ✓", style = MaterialTheme.typography.labelSmall)
                  }
                  if (paymentProofUri.isNotBlank()) {
                    GiftMediaImage(paymentProofUri, null, "Payment Proof", Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                  }
                }
              }
            }
          }
        }

        item {
          val activePayable = pricing.payableTotalFor(selectedPayment)
          PricingSummaryCard(pricing = pricing, shopConfig = shopConfig, selectedPayment = selectedPayment, isBn = isBn)
          if (formError.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
              color = Color(0xFFFEF2F2),
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
              modifier = Modifier.fillMaxWidth().testTag("checkout_form_error"),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                Text(formError, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
              }
            }
          }
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = {
              if (isPlacingOrder) return@Button
              if (!requireValidDeliveryBeforeAction()) return@Button
              val safeName = customerName.trim()
              val safePhone = cleanNormalizedPhone
              val safeAlt = altPhone.trim()
              val safeAddress = address.trim()
              val safeCity = city.trim()
              val safePin = cleanPincode
              val safeNotes = notes.trim()
              when (selectedPayment) {
                PaymentMethod.RAZORPAY, PaymentMethod.PHONEPE, PaymentMethod.CASHFREE -> {
                  showOnlineGatewayModal = true
                }
                PaymentMethod.UPI, PaymentMethod.NAVI_UPI -> {
                  val (utrOk, utrOrErr) = SecurityUtils.validateUtrNumber(utrNumber, existingOrders, appLanguage)
                  if (!utrOk) {
                    formError = utrOrErr
                    return@Button
                  }
                  scope.launch {
                    isPlacingOrder = true
                    delay(180)
                    val o = onPlaceOrder(safeName, safePhone, safeAlt, safeAddress, safeCity, safePin, safeNotes, selectedPayment, utrOrErr, false, paymentProofUri)
                    isPlacingOrder = false
                    if (o != null) placedOrder = o
                  }
                }
                PaymentMethod.WHATSAPP -> {
                  scope.launch {
                    isPlacingOrder = true
                    delay(180)
                    val o = onPlaceOrder(safeName, safePhone, safeAlt, safeAddress, safeCity, safePin, safeNotes, PaymentMethod.WHATSAPP, "", false, "")
                    isPlacingOrder = false
                    if (o != null) {
                      placedOrder = o
                      val summary = "New Order ${o.id} at ${shopConfig.shopName}\nName: ${o.customerName}\nPhone: ${o.customerPhone}\nAddress: ${o.address}, ${o.city} - ${o.pincode}\nTotal: ₹${o.totalAmount.toInt()}\nItems: " +
                        o.items.joinToString { "${it.productName} x${it.quantity}" }
                      openWhatsAppMessage(context, shopConfig.whatsapp, summary)
                    }
                  }
                }
                else -> {
                  scope.launch {
                    isPlacingOrder = true
                    delay(180)
                    val o = onPlaceOrder(safeName, safePhone, safeAlt, safeAddress, safeCity, safePin, safeNotes, selectedPayment, utrNumber.trim(), false, paymentProofUri)
                    isPlacingOrder = false
                    if (o != null) placedOrder = o
                  }
                }
              }
            },
            enabled = !isPlacingOrder,
            colors = ButtonDefaults.buttonColors(containerColor = brand.button),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("place_order_button"),
          ) {
            if (isPlacingOrder) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
              Spacer(Modifier.width(8.dp))
              Text(if (isBn) "অর্ডার সেভ হচ্ছে..." else "Saving Order...", fontWeight = FontWeight.Bold)
            } else {
              Text(
                when (selectedPayment) {
                  PaymentMethod.WHATSAPP -> "Place & Send on WhatsApp • ₹${activePayable.toInt()}"
                  PaymentMethod.UPI, PaymentMethod.NAVI_UPI -> "Submit UTR & Place Order • ₹${activePayable.toInt()}"
                  PaymentMethod.RAZORPAY, PaymentMethod.PHONEPE, PaymentMethod.CASHFREE -> "Proceed to Pay ₹${activePayable.toInt()}"
                  else -> "Place Order • ₹${activePayable.toInt()}"
                },
                style = PriceTypography.ledgerTotal,
                color = Color.White,
              )
            }
          }
          Spacer(Modifier.height(24.dp))
        }
      }
    }
  }

  if (showOnlineGatewayModal) {
    VerifiedOnlinePaymentModal(
      gateway = selectedPayment,
      amount = pricing.payableTotalFor(selectedPayment),
      originalAmount = pricing.total,
      onlineDiscountSaved = pricing.discountFor(selectedPayment),
      onlineBadgeLabel = pricing.onlineBadgeLabel,
      shopConfig = shopConfig,
      existingOrders = existingOrders,
      appLanguage = appLanguage,
      deliverySummary = "${customerName.trim()} (${cleanNormalizedPhone}) • ${city.trim()} - $cleanPincode",
      onPersistMedia = onPersistMedia,
      onSubmitVerifiedUtr = { verifiedUtr, proofUri ->
        showOnlineGatewayModal = false
        if (!requireValidDeliveryBeforeAction()) return@VerifiedOnlinePaymentModal
        val o = onPlaceOrder(
          customerName.trim(),
          cleanNormalizedPhone,
          altPhone.trim(),
          address.trim(),
          city.trim(),
          cleanPincode,
          notes.trim(),
          selectedPayment,
          verifiedUtr,
          false,
          proofUri,
        )
        if (o != null) placedOrder = o
      },
      onDismiss = { showOnlineGatewayModal = false },
    )
  }
}

@Composable
fun CountryPhoneInput(
  countryCode: String,
  phone: String,
  onCountryCodeChange: (String) -> Unit,
  onPhoneChange: (String) -> Unit,
  isError: Boolean = false,
  errorText: String? = null,
) {
  var expanded by remember { mutableStateOf(false) }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
    Box {
      OutlinedButton(onClick = { expanded = true }, modifier = Modifier.height(56.dp)) {
        Text(countryCode)
        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
      }
      DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        listOf("+91", "+977", "+880", "+971", "+1", "+44").forEach { code ->
          DropdownMenuItem(text = { Text(code) }, onClick = { onCountryCodeChange(code); expanded = false })
        }
      }
    }
    OutlinedTextField(
      value = phone,
      onValueChange = onPhoneChange,
      label = { Text("10-Digit Mobile Number *") },
      isError = isError,
      supportingText = if (isError && !errorText.isNullOrBlank()) { { Text(errorText) } } else null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
      singleLine = true,
      modifier = Modifier.weight(1f).testTag("checkout_phone_input"),
    )
  }
}

@Composable
private fun PricingSummaryCard(
  pricing: CartPricing,
  shopConfig: ShopConfig,
  selectedPayment: PaymentMethod? = null,
  isBn: Boolean = false,
) {
  val applyOnlineDiscount = selectedPayment?.isOnlinePrepaidMethod() == true && pricing.onlineDiscountEnabled
  val displayTotal = if (selectedPayment != null) pricing.payableTotalFor(selectedPayment) else pricing.total

  Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(if (isBn) "মূল্য বিবরণ" else "Price Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      PriceRow("MRP Total", "₹${pricing.mrpTotal.toInt()}")
      PriceRow("Gift Savings", "-₹${pricing.savings.toInt()}", SuccessGreen)
      PriceRow("Subtotal", "₹${pricing.subtotal.toInt()}")
      PriceRow(
        "Delivery Charge",
        if (pricing.deliveryFee == 0.0) "FREE" else "₹${pricing.deliveryFee.toInt()}",
        if (pricing.deliveryFee == 0.0) SuccessGreen else MaterialTheme.colorScheme.onSurface,
      )
      if (pricing.deliveryFee > 0 && pricing.subtotal < shopConfig.freeDeliveryAbove) {
        Text(
          "Add ₹${(shopConfig.freeDeliveryAbove - pricing.subtotal).toInt()} more for FREE delivery!",
          style = MaterialTheme.typography.labelSmall,
          color = LocalStoreBrandColors.current.primary,
        )
      }
      if (applyOnlineDiscount) {
        PriceRow(
          label = pricing.onlineBadgeLabel.ifBlank { "Online Pay Discount" },
          value = "-₹${pricing.onlineDiscountAmount.toInt()}",
          color = SuccessGreen,
        )
      } else if (pricing.onlineDiscountEnabled) {
        Surface(color = Color(0xFFECFDF5), shape = RoundedCornerShape(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              if (isBn) "${pricing.onlineBadgeLabel} • অনলাইন পেমেন্টে:"
              else "${pricing.onlineBadgeLabel}:",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = Color(0xFF065F46),
            )
            Text(
              "Pay ₹${pricing.onlineTotal.toInt()} (Save ₹${pricing.onlineDiscountAmount.toInt()})",
              style = PriceTypography.savingsTag,
              color = SuccessGreen,
            )
          }
        }
      }
      HorizontalDivider()
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("Total Payable", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          if (applyOnlineDiscount) {
            Text(
              "You save extra ₹${pricing.onlineDiscountAmount.toInt()} with online pay!",
              style = PriceTypography.savingsTag,
              color = SuccessGreen,
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          if (applyOnlineDiscount && pricing.total > displayTotal) {
            Text(
              "₹${pricing.total.toInt()}",
              style = PriceTypography.mrpStrikethrough,
              textDecoration = TextDecoration.LineThrough,
              color = Color(0xFF94A3B8),
            )
          }
          Text(
            "₹${displayTotal.toInt()}",
            style = PriceTypography.ledgerTotal,
            color = if (applyOnlineDiscount) SuccessGreen else LocalStoreBrandColors.current.primary,
          )
        }
      }
    }
  }
}

@Composable
private fun PriceRow(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
    Text(
      value,
      style = if (bold) PriceTypography.ledgerTotal else PriceTypography.ledgerAmount,
      color = color,
    )
  }
}

@Composable
fun VerifiedOnlinePaymentModal(
  gateway: PaymentMethod,
  amount: Double,
  originalAmount: Double = amount,
  onlineDiscountSaved: Double = 0.0,
  onlineBadgeLabel: String = "",
  shopConfig: ShopConfig,
  existingOrders: List<Order>,
  appLanguage: AppLanguage = AppLanguage.EN,
  deliverySummary: String = "",
  onPersistMedia: (Uri) -> String,
  onSubmitVerifiedUtr: (String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val isBn = appLanguage == AppLanguage.BN
  val txnRef = remember { "ABG${(100000..999999).random()}" }
  val upiUrl = remember(shopConfig.upiId, amount, txnRef) {
    buildUpiDeepLink(shopConfig.upiId, shopConfig.shopName, amount, txnRef)
  }
  var utrInput by remember { mutableStateOf("") }
  var proofUri by remember { mutableStateOf("") }
  var errorMsg by remember { mutableStateOf("") }
  var launchNotice by remember { mutableStateOf("") }
  val proofPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) proofUri = onPersistMedia(uri)
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PaymentMethodBrandLogo(method = gateway, modifier = Modifier.size(36.dp))
        Column {
          Text(gateway.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text("Pay ₹${amount.toInt()} to ${shopConfig.shopName}", style = PriceTypography.ledgerAmount, color = LocalStoreBrandColors.current.primary)
          if (onlineDiscountSaved > 0.0) {
            Text(
              "${onlineBadgeLabel.ifBlank { "Online Pay" }} • Save ₹${onlineDiscountSaved.toInt()} (was ₹${originalAmount.toInt()})",
              style = PriceTypography.savingsTag,
              color = SuccessGreen,
            )
          }
        }
      }
    },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
          Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
              Text(
                if (isBn) "আগে PhonePe / Navi / GPay দিয়ে টাকা পাঠান, তারপর ১২-সংখ্যার আসল UTR দিন। টাকা না পাঠালে অর্ডার কনফার্ম হবে না।"
                else "Complete payment first via your UPI app, then enter the 12-digit UTR. Fake or unpaid clicks cannot mark orders paid.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF92400E),
              )
            }
          }
          if (deliverySummary.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Deliver to: $deliverySummary", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Spacer(Modifier.height(6.dp))
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Merchant UPI: ${shopConfig.upiId}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = {
              copyToClipboard(context, "UPI ID", shopConfig.upiId)
              launchNotice = if (isBn) "UPI ID কপি হয়েছে!" else "UPI ID copied!"
            }) { Text("Copy") }
          }
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DeterministicQrMatrix(payload = upiUrl, modifier = Modifier.size(136.dp))
          }
          Spacer(Modifier.height(8.dp))
          UpiAppLaunchGrid(
            upiUrl = upiUrl,
            preferredBrand = when (gateway) {
              PaymentMethod.PHONEPE -> UpiAppBrand.PHONEPE
              PaymentMethod.NAVI_UPI -> UpiAppBrand.NAVI
              else -> null
            },
            onLaunchStatus = { launchNotice = it },
          )
          if (launchNotice.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(launchNotice, style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F766E))
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = utrInput,
            onValueChange = { utrInput = it; errorMsg = "" },
            label = { Text(if (isBn) "১২-সংখ্যার UTR / Txn ID দিন *" else "Enter 12-Digit UTR / Transaction ID *") },
            placeholder = { Text("e.g. 432198765432") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("gateway_utr_input"),
          )
          Spacer(Modifier.height(6.dp))
          OutlinedButton(
            onClick = { proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (proofUri.isBlank()) "Attach Payment Screenshot (Optional)" else "Screenshot Attached ✓", style = MaterialTheme.typography.labelSmall)
          }
          if (errorMsg.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(errorMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val (ok, utrOrErr) = SecurityUtils.validateUtrNumber(utrInput, existingOrders, appLanguage)
          if (!ok) {
            errorMsg = utrOrErr
          } else {
            onSubmitVerifiedUtr(utrOrErr, proofUri)
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
      ) {
        Text("Submit UTR & Place Order")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
