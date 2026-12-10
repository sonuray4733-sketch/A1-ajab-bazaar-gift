package com.example.ui.modals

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
import com.example.data.repository.CartPricing
import com.example.data.security.OtpChallengeResult
import com.example.data.security.SecurityUtils
import com.example.ui.components.*
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WhatsAppGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartAndCheckoutModal(
  cartItems: List<CartItem>,
  products: List<Product>,
  pricing: CartPricing,
  allowedPaymentMethods: List<PaymentMethod>,
  shopConfig: ShopConfig,
  loggedInCustomer: CustomerAccount?,
  onUpdateQuantity: (String, Int) -> Unit,
  onRemoveItem: (String) -> Unit,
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
  ) -> Order?,
  onOpenTrackOrder: () -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val brand = LocalStoreBrandColors.current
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
  var formError by remember { mutableStateOf("") }

  // Optional Checkout OTP verification
  var otpChallenge by remember { mutableStateOf<OtpChallengeResult?>(null) }
  var otpInput by remember { mutableStateOf("") }
  var otpVerifiedNotice by remember { mutableStateOf(loggedInCustomer != null) }

  // Online Payment Gateway Modal
  var showOnlineGatewayModal by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text(
            when {
              placedOrder != null -> "Order Confirmed!"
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
          Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(64.dp))
          Spacer(Modifier.height(6.dp))
          Text("Thank You, ${order.customerName}!", style = MaterialTheme.typography.headlineSmall)
          Text("Order ID: ${order.id}", style = MaterialTheme.typography.titleMedium, color = brand.primary, fontWeight = FontWeight.Bold)
          Text("Total: ₹${order.totalAmount.toInt()} • ${order.paymentMethod.label}", style = MaterialTheme.typography.bodyMedium)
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
                    Text("₹${p.price.toInt()} each", style = MaterialTheme.typography.bodyMedium, color = brand.primary, fontWeight = FontWeight.Bold)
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
          PricingSummaryCard(pricing, shopConfig)
        }

        item {
          Button(
            onClick = { isCheckoutStep = true },
            colors = ButtonDefaults.buttonColors(containerColor = brand.button),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("proceed_to_checkout_button"),
          ) {
            Text("Proceed to Checkout • ₹${pricing.total.toInt()}", fontWeight = FontWeight.Bold)
          }
        }
      } else {
        // Checkout Form
        item {
          Text("Delivery Details", style = MaterialTheme.typography.titleLarge)
        }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = customerName, onValueChange = { customerName = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth().testTag("checkout_name_input"), singleLine = true)
            CountryPhoneInput(
              countryCode = countryCode,
              phone = customerPhone,
              onCountryCodeChange = { countryCode = it },
              onPhoneChange = { customerPhone = it.filter { ch -> ch.isDigit() }.take(10) },
            )
            // Optional Checkout Mobile OTP Verification (Never displays OTP on screen!)
            if (!otpVerifiedNotice && customerPhone.length == 10) {
              Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Verify Mobile via OTP (Recommended)", style = MaterialTheme.typography.labelLarge, color = SuccessGreen)
                    TextButton(
                      onClick = {
                        scope.launch {
                          otpChallenge = onRequestOtp(customerPhone)
                        }
                      }
                    ) {
                      Text("Send OTP")
                    }
                  }
                  if (otpChallenge != null) {
                    Text(otpChallenge!!.smsStatusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFF166534))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      OutlinedTextField(
                        value = otpInput,
                        onValueChange = { otpInput = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("4-Digit OTP") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                      )
                      Button(
                        onClick = {
                          val (ok, _) = onVerifyOtp(customerPhone, otpInput, customerName)
                          if (ok) otpVerifiedNotice = true
                        }
                      ) {
                        Text("Verify")
                      }
                    }
                    Button(
                      onClick = { openExternalUrl(context, otpChallenge!!.whatsappFallbackUrl) },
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
            }
            OutlinedTextField(value = altPhone, onValueChange = { altPhone = it.filter { ch -> ch.isDigit() }.take(10) }, label = { Text("Alternate Phone (Optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("House / Street / Landmark *") }, modifier = Modifier.fillMaxWidth().testTag("checkout_address_input"), minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City *") }, modifier = Modifier.weight(1f).testTag("checkout_city_input"), singleLine = true)
              OutlinedTextField(value = pincode, onValueChange = { pincode = it.filter { ch -> ch.isDigit() }.take(6) }, label = { Text("Pincode *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f).testTag("checkout_pincode_input"), singleLine = true)
            }
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Delivery / Gift Wrap Notes") }, modifier = Modifier.fillMaxWidth())
          }
        }

        // Payment Methods
        item {
          Text("Choose Payment Method", style = MaterialTheme.typography.titleLarge)
          Spacer(Modifier.height(6.dp))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            allowedPaymentMethods.forEach { method ->
              val selected = method == selectedPayment
              Surface(
                color = if (selected) brand.primary.copy(alpha = 0.08f) else Color.White,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, if (selected) brand.primary else Color(0xFFE7E5E4)),
                modifier = Modifier.fillMaxWidth().clickable { selectedPayment = method }.testTag("pay_method_${method.name.lowercase()}"),
              ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  RadioButton(selected = selected, onClick = { selectedPayment = method })
                  Text(method.label, style = MaterialTheme.typography.titleSmall)
                }
              }
            }
          }
        }

        // Direct UPI Deep Link + QR + UTR section
        if (selectedPayment == PaymentMethod.UPI) {
          item {
            val previewRef = remember { "ABG${(1000..9999).random()}" }
            val upiUrl = remember(shopConfig.upiId, pricing.total) {
              buildUpiDeepLink(shopConfig.upiId, shopConfig.shopName, pricing.total, previewRef)
            }
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.35f))) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Pay ₹${pricing.total.toInt()} via UPI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("UPI ID: ${shopConfig.upiId}", style = MaterialTheme.typography.bodyMedium, color = brand.primary, fontWeight = FontWeight.SemiBold)
                DeterministicQrMatrix(payload = upiUrl, modifier = Modifier.size(148.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  listOf("GPay", "PhonePe", "Paytm").forEach { appName ->
                    OutlinedButton(onClick = { openExternalUrl(context, upiUrl) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) {
                      Text(appName, style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
                OutlinedTextField(
                  value = utrNumber,
                  onValueChange = { utrNumber = it },
                  label = { Text("Enter 12-Digit UTR (Optional now — can confirm after paying)") },
                  modifier = Modifier.fillMaxWidth(),
                  singleLine = true,
                )
              }
            }
          }
        }

        item {
          PricingSummaryCard(pricing, shopConfig)
          if (formError.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(formError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
          }
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = {
              val cleanPhone = SecurityUtils.normalizeIndianPhone(customerPhone)
              if (customerName.isBlank() || cleanPhone.length != 10 || address.isBlank() || city.isBlank() || pincode.length != 6) {
                formError = "Please fill Name, 10-digit Mobile, Address, City, and 6-digit Pincode."
                return@Button
              }
              formError = ""
              when (selectedPayment) {
                PaymentMethod.RAZORPAY, PaymentMethod.PHONEPE, PaymentMethod.CASHFREE -> {
                  showOnlineGatewayModal = true
                }
                PaymentMethod.WHATSAPP -> {
                  val o = onPlaceOrder(customerName, cleanPhone, altPhone, address, city, pincode, notes, PaymentMethod.WHATSAPP, "", false)
                  if (o != null) {
                    placedOrder = o
                    val summary = "New Order ${o.id} at ${shopConfig.shopName}\nName: ${o.customerName}\nPhone: ${o.customerPhone}\nTotal: ₹${o.totalAmount.toInt()}\nItems: " +
                      o.items.joinToString { "${it.productName} x${it.quantity}" }
                    openWhatsAppMessage(context, shopConfig.whatsapp, summary)
                  }
                }
                else -> {
                  val o = onPlaceOrder(customerName, cleanPhone, altPhone, address, city, pincode, notes, selectedPayment, utrNumber, false)
                  if (o != null) placedOrder = o
                }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = brand.button),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("place_order_button"),
          ) {
            Text(
              if (selectedPayment == PaymentMethod.WHATSAPP) "Place & Send on WhatsApp • ₹${pricing.total.toInt()}"
              else "Place Order • ₹${pricing.total.toInt()}",
              fontWeight = FontWeight.Bold,
            )
          }
          Spacer(Modifier.height(24.dp))
        }
      }
    }
  }

  if (showOnlineGatewayModal) {
    OnlinePaymentModal(
      gateway = selectedPayment,
      amount = pricing.total,
      shopName = shopConfig.shopName,
      onSuccess = { ref ->
        showOnlineGatewayModal = false
        val o = onPlaceOrder(customerName, customerPhone, altPhone, address, city, pincode, notes, selectedPayment, ref, true)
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
) {
  var expanded by remember { mutableStateOf(false) }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
      singleLine = true,
      modifier = Modifier.weight(1f).testTag("checkout_phone_input"),
    )
  }
}

@Composable
private fun PricingSummaryCard(pricing: CartPricing, shopConfig: ShopConfig) {
  Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Price Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
      HorizontalDivider()
      PriceRow("Total Payable", "₹${pricing.total.toInt()}", LocalStoreBrandColors.current.primary, bold = true)
    }
  }
}

@Composable
private fun PriceRow(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
    Text(value, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, color = color, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold)
  }
}

@Composable
fun OnlinePaymentModal(
  gateway: PaymentMethod,
  amount: Double,
  shopName: String,
  onSuccess: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val txnRef = remember { "TXN_${(100000..999999).random()}" }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${gateway.label}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Paying ₹${amount.toInt()} to $shopName")
        Text("Gateway Reference: $txnRef", style = MaterialTheme.typography.labelLarge)
        Text("Select an outcome to complete your online payment checkout:", style = MaterialTheme.typography.bodySmall)
      }
    },
    confirmButton = {
      Button(
        onClick = { onSuccess(txnRef) },
        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
      ) {
        Text("Complete Payment ₹${amount.toInt()}")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
