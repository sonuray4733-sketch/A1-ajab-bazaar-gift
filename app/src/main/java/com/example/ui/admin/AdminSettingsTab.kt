package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.data.repository.StoreRepository
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.PaymentMethodBrandLogo
import com.example.ui.components.SaveFeedbackState
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val QUICK_ADD_COURIER_PRESETS = listOf(
  Triple("Ekart Logistics", "https://ekartlogistics.com/track/{awb}", "EKART"),
  Triple("Amazon Shipping", "https://track.amazon.in/tracking/{awb}", "AMZN"),
  Triple("Trackon Courier", "https://www.trackon.in/Track/TrackResult?awbno={awb}", "TRKN"),
  Triple("Professional Couriers (TPC)", "https://www.tpcindia.com/track.aspx?id={awb}", "TPC"),
  Triple("Shree Maruti", "https://www.shreemaruti.com/track-your-shipment/?id={awb}", "MARUTI"),
)

@Composable
fun AdminSettingsTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  repository: StoreRepository,
  onSendTestSms: (String, String, (Boolean, String) -> Unit) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  var cfg by remember(database.shopConfig) { mutableStateOf(database.shopConfig) }
  var freeAbove by remember(database.shopConfig) { mutableStateOf(database.shopConfig.freeDeliveryAbove.toInt().toString()) }
  var defCharge by remember(database.shopConfig) { mutableStateOf(database.shopConfig.defaultDeliveryCharge.toInt().toString()) }
  var testPhone by remember { mutableStateOf(database.shopConfig.phone) }
  var smsResult by remember { mutableStateOf("") }
  var defaultCourierMenu by remember { mutableStateOf(false) }

  var showCustomCourierModal by remember { mutableStateOf(false) }
  var editingCourier by remember { mutableStateOf<CourierCompany?>(null) }
  var showQuickPromptsDialog by remember { mutableStateOf(false) }

  var editingStaff by remember { mutableStateOf<AdminStaff?>(null) }
  var staffUser by remember { mutableStateOf("") }
  var staffName by remember { mutableStateOf("") }
  var staffPhone by remember { mutableStateOf("") }
  var staffPin by remember { mutableStateOf("") }
  var staffPerms by remember { mutableStateOf(setOf(AdminPermissions.ORDERS_VIEW, AdminPermissions.PRODUCTS_MANAGE)) }

  var currPin by remember { mutableStateOf("") }
  var newPin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  val cloudSync by repository.syncStatus.collectAsStateWithLifecycle()
  val authSession by repository.authSession.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()
  var settingsSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
  var staffSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
  var onlineDiscountSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
  var appUpdateSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
  var updCodeStr by remember(database.appUpdateInfo) { mutableStateOf(database.appUpdateInfo.latestVersionCode.toString()) }
  var updVersionName by remember(database.appUpdateInfo) { mutableStateOf(database.appUpdateInfo.latestVersionName) }
  var updApkUrl by remember(database.appUpdateInfo) { mutableStateOf(database.appUpdateInfo.apkDownloadUrl) }
  var updTitle by remember(database.appUpdateInfo) { mutableStateOf(database.appUpdateInfo.updateTitle) }
  var updMessage by remember(database.appUpdateInfo) { mutableStateOf(database.appUpdateInfo.updateMessage) }
  var updForce by remember(database.appUpdateInfo) { mutableStateOf(database.appUpdateInfo.forceUpdate) }
  var onlineDiscValueStr by remember(database.shopConfig.onlinePaymentDiscount) {
    mutableStateOf(
      if (database.shopConfig.onlinePaymentDiscount.discountValue % 1.0 == 0.0) {
        database.shopConfig.onlinePaymentDiscount.discountValue.toInt().toString()
      } else {
        database.shopConfig.onlinePaymentDiscount.discountValue.toString()
      }
    )
  }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // 0. Cloud Firestore Live Sync Status & Manual Seed Trigger
    item {
      Surface(
        color = if (cloudSync.isConnected) Color(0xFFF0FDF4) else Color(0xFFFFFBEB),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (cloudSync.isConnected) Color(0xFFBBF7D0) else Color(0xFFFDE68A)),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
              Icon(
                if (cloudSync.isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                contentDescription = null,
                tint = if (cloudSync.isConnected) SuccessGreen else Color(0xFFB45309),
              )
              Column {
                Text("Cloud Firestore Live Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                  if (cloudSync.isConnected) "Connected Live • DB: (default) • a1-ajab-bazaar-gift-fbfd1"
                  else if (cloudSync.isSyncing) "Connecting to Cloud Firestore..."
                  else "Sync Status: Waiting / Offline",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (cloudSync.isConnected) SuccessGreen else Color(0xFF92400E),
                )
              }
            }
            OutlinedButton(
              onClick = {
                repository.seedCatalogToFirestoreNow()
                onShowMessage("Syncing full catalog & settings to Cloud Firestore!")
              }
            ) {
              Text("Sync Now", style = MaterialTheme.typography.labelMedium)
            }
          }
          Surface(color = Color.White.copy(alpha = 0.78f), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
            Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(
                "Auth: ${authSession.email.ifBlank { "(none)" }} • Role: ${authSession.role.wireValue}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
              )
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                  "UID: ${authSession.uid ?: "(none)"}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF475569),
                  modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  if (!authSession.uid.isNullOrBlank()) {
                    TextButton(onClick = { copyToClipboard(context, "Firebase UID", authSession.uid.orEmpty()) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                      Text("Copy UID", style = MaterialTheme.typography.labelSmall)
                    }
                  }
                  TextButton(
                    onClick = {
                      repository.refreshAuthTokenAndRole()
                      onShowMessage("Refreshing Firebase ID token & users/{uid} role...")
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                  ) {
                    Text("Refresh Token", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }
          if (cloudSync.lastError.isNotBlank()) {
            Text(
              "Sync Notice: ${cloudSync.lastError}",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF991B1B),
            )
          }
        }
      }
    }

    // 0B. App Version & In-App APK Update Popup Manager
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = LocalStoreBrandColors.current.primary)
            Column(modifier = Modifier.weight(1f)) {
              Text("App Version & In-App Update Popup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text(
                "Installed Build: v${com.example.AppVersionConfig.CURRENT_VERSION_NAME} (Code ${com.example.AppVersionConfig.CURRENT_VERSION_CODE}) • Firestore: store_settings/app_update",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF57534E),
              )
            }
          }
          InlineSaveFeedbackBanner(state = appUpdateSaveState, onDismiss = { appUpdateSaveState = SaveFeedbackState.Idle })
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = updCodeStr,
              onValueChange = { updCodeStr = it.filter(Char::isDigit).take(6); appUpdateSaveState = SaveFeedbackState.Idle },
              label = { Text("latestVersionCode *") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = updVersionName,
              onValueChange = { updVersionName = it; appUpdateSaveState = SaveFeedbackState.Idle },
              label = { Text("latestVersionName *") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          OutlinedTextField(
            value = updApkUrl,
            onValueChange = { updApkUrl = it; appUpdateSaveState = SaveFeedbackState.Idle },
            label = { Text("apkDownloadUrl (Direct APK link)") },
            placeholder = { Text("https://.../app-release.apk") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = updTitle,
            onValueChange = { updTitle = it; appUpdateSaveState = SaveFeedbackState.Idle },
            label = { Text("updateTitle") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = updMessage,
            onValueChange = { updMessage = it; appUpdateSaveState = SaveFeedbackState.Idle },
            label = { Text("updateMessage (Release Notes)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Force Update (Hide 'Later' button)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
              Text("Users must update before continuing when ON.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
            }
            Switch(
              checked = updForce,
              onCheckedChange = { updForce = it; appUpdateSaveState = SaveFeedbackState.Idle },
            )
          }
          Button(
            enabled = appUpdateSaveState !is SaveFeedbackState.Saving,
            onClick = {
              val parsedCode = updCodeStr.toIntOrNull()
              if (parsedCode == null || parsedCode < 1) {
                appUpdateSaveState = SaveFeedbackState.Error("Enter a valid numeric latestVersionCode (1 or higher).")
                return@Button
              }
              if (updVersionName.isBlank()) {
                appUpdateSaveState = SaveFeedbackState.Error("Enter latestVersionName (e.g. 1.0.1).")
                return@Button
              }
              val cleanUrl = updApkUrl.trim()
              if (parsedCode > com.example.AppVersionConfig.CURRENT_VERSION_CODE && cleanUrl.isBlank()) {
                appUpdateSaveState = SaveFeedbackState.Error("Provide apkDownloadUrl so users can download v${updVersionName.trim()}.")
                return@Button
              }
              scope.launch {
                appUpdateSaveState = SaveFeedbackState.Saving("Publishing release info to Cloud Firestore...")
                delay(180)
                repository.updateAppUpdateInfo(
                  AppUpdateInfo(
                    latestVersionCode = parsedCode,
                    latestVersionName = updVersionName.trim(),
                    apkDownloadUrl = cleanUrl,
                    updateTitle = updTitle.trim().ifBlank { "New App Update Available" },
                    updateMessage = updMessage.trim(),
                    forceUpdate = updForce,
                  )
                )
                appUpdateSaveState = SaveFeedbackState.Success("App update config synced live to store_settings/app_update!")
                onShowMessage("App update settings saved & synced!")
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("save_app_update_settings_button"),
          ) {
            Text(if (appUpdateSaveState is SaveFeedbackState.Saving) "Saving..." else "Save & Publish Update Popup")
          }
        }
      }
    }

    // 1. Store Info & Website / Short URL
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Store Info, Address & Short URL", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = cfg.shopName, onValueChange = { cfg = cfg.copy(shopName = it) }, label = { Text("Store Name") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = cfg.tagline, onValueChange = { cfg = cfg.copy(tagline = it) }, label = { Text("Tagline") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = cfg.ownerName, onValueChange = { cfg = cfg.copy(ownerName = it) }, label = { Text("Owner Name") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = cfg.phone, onValueChange = { cfg = cfg.copy(phone = it) }, label = { Text("Phone") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = cfg.whatsapp, onValueChange = { cfg = cfg.copy(whatsapp = it) }, label = { Text("WhatsApp") }, modifier = Modifier.weight(1f))
          }
          OutlinedTextField(value = cfg.address, onValueChange = { cfg = cfg.copy(address = it) }, label = { Text("Full Store Address") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = cfg.websiteUrl, onValueChange = { cfg = cfg.copy(websiteUrl = it) }, label = { Text("Custom Website URL") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = cfg.shortUrl, onValueChange = { cfg = cfg.copy(shortUrl = it) }, label = { Text("Short Store URL") }, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { copyToClipboard(context, "Short URL", cfg.shortUrl); onShowMessage("Short URL copied!") }) {
              Text("Copy")
            }
          }
        }
      }
    }

    // 1B. AI Support & Direct Call Assistant Name Control
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = LocalStoreBrandColors.current.primary)
            Text("AI Support & Direct Call Assistant", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          Text(
            "Customize the name & role shown in Chat, Seller Desk, and Direct AI Voice Calls.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF57534E),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = cfg.aiAssistantName,
              onValueChange = { cfg = cfg.copy(aiAssistantName = it) },
              label = { Text("Assistant Name *") },
              placeholder = { Text("e.g. Riya, Priya, Ananya") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = cfg.aiAssistantRoleTitle,
              onValueChange = { cfg = cfg.copy(aiAssistantRoleTitle = it) },
              label = { Text("Desk Title") },
              placeholder = { Text("e.g. Support Desk") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          Button(
            enabled = settingsSaveState !is SaveFeedbackState.Saving,
            onClick = {
              if (settingsSaveState is SaveFeedbackState.Saving) return@Button
              scope.launch {
                val cleanName = cfg.aiAssistantName.trim().ifBlank { "Riya" }
                val cleanTitle = cfg.aiAssistantRoleTitle.trim().ifBlank { "Support Desk" }
                settingsSaveState = SaveFeedbackState.Saving("Saving assistant name...")
                delay(160)
                cfg = cfg.copy(aiAssistantName = cleanName, aiAssistantRoleTitle = cleanTitle)
                repository.updateShopConfig { it.copy(aiAssistantName = cleanName, aiAssistantRoleTitle = cleanTitle) }
                settingsSaveState = SaveFeedbackState.Success("AI Assistant updated to $cleanName ($cleanTitle) & synced!")
                onShowMessage("AI Assistant updated to $cleanName ($cleanTitle)!")
              }
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(if (settingsSaveState is SaveFeedbackState.Saving) "Saving..." else "Save Assistant Name")
          }
          HorizontalDivider()
          val activeCustChips =
            if (cfg.hasCustomQuickPrompts) cfg.customQuickPrompts.count { it.isEnabled && it.role == "CUSTOMER_SUPPORT" }
            else 4
          val activeSellChips =
            if (cfg.hasCustomQuickPrompts) cfg.customQuickPrompts.count { it.isEnabled && it.role == "SELLER_SUPPORT" }
            else 6
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Quick Chat Suggestion Chips", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text(
                "$activeCustChips Customer chips • $activeSellChips Seller chips active",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF57534E),
              )
            }
            OutlinedButton(onClick = { showQuickPromptsDialog = true }) {
              Icon(Icons.Rounded.TipsAndUpdates, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Edit Suggestions", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    }

    // 2. Delivery Charges & 3 Quick Presets
    item {
      val freeAmt = freeAbove.toIntOrNull() ?: 0
      val chargeAmt = defCharge.toIntOrNull() ?: 0
      val ruleText =
        when {
          chargeAmt <= 0 -> "Current Rule: Always 100% Free Delivery on all orders!"
          freeAmt <= 0 -> "Current Rule: Flat ₹$chargeAmt delivery fee on every order."
          else -> "Current Rule: Free delivery over ₹$freeAmt (otherwise ₹$chargeAmt)."
        }

      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Delivery Charges & Free Shipping Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              AssistChip(onClick = { freeAbove = "0"; defCharge = "0" }, label = { Text("Always 100% Free Delivery") })
            }
            item {
              AssistChip(onClick = { freeAbove = "499"; defCharge = "49" }, label = { Text("Free over ₹499 (else ₹49)") })
            }
            item {
              AssistChip(onClick = { freeAbove = "0"; defCharge = "40" }, label = { Text("Flat ₹40 Delivery Fee") })
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = defCharge, onValueChange = { defCharge = it.filter { c -> c.isDigit() } }, label = { Text("Delivery Charge ₹") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = freeAbove, onValueChange = { freeAbove = it.filter { c -> c.isDigit() } }, label = { Text("Free Above ₹") }, modifier = Modifier.weight(1f))
          }
          Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(8.dp)) {
            Text(ruleText, style = MaterialTheme.typography.labelMedium, color = SuccessGreen, modifier = Modifier.fillMaxWidth().padding(10.dp))
          }
        }
      }
    }

    // 3. Payment Methods & Razorpay Online Gateway
    item {
      val pg = cfg.paymentGateways
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Store Payment Methods Control", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = cfg.upiId, onValueChange = { cfg = cfg.copy(upiId = it) }, label = { Text("Store UPI ID") }, modifier = Modifier.fillMaxWidth())
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Checkbox(checked = pg.codEnabled, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(codEnabled = it)) })
            PaymentMethodBrandLogo(PaymentMethod.COD, Modifier.size(28.dp))
            Text("Cash on Delivery (COD)", style = MaterialTheme.typography.bodyMedium)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Checkbox(checked = pg.upiEnabled, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(upiEnabled = it)) })
            PaymentMethodBrandLogo(PaymentMethod.UPI, Modifier.size(28.dp))
            Text("Direct UPI / QR (GPay / PhonePe / Paytm / BHIM)", style = MaterialTheme.typography.bodyMedium)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Checkbox(checked = pg.phonePeEnabled, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(phonePeEnabled = it)) })
            PaymentMethodBrandLogo(PaymentMethod.PHONEPE, Modifier.size(28.dp))
            Text("PhonePe Gateway", style = MaterialTheme.typography.bodyMedium)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Checkbox(checked = pg.naviUpiEnabled, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(naviUpiEnabled = it)) })
            PaymentMethodBrandLogo(PaymentMethod.NAVI_UPI, Modifier.size(28.dp))
            Text("Navi UPI App Direct Pay", style = MaterialTheme.typography.bodyMedium)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Checkbox(checked = pg.cashfreeEnabled, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(cashfreeEnabled = it)) })
            PaymentMethodBrandLogo(PaymentMethod.CASHFREE, Modifier.size(28.dp))
            Text("Cashfree Gateway", style = MaterialTheme.typography.bodyMedium)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Checkbox(checked = pg.whatsappOrderEnabled, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(whatsappOrderEnabled = it)) })
            PaymentMethodBrandLogo(PaymentMethod.WHATSAPP, Modifier.size(28.dp))
            Text("Direct WhatsApp Checkout", style = MaterialTheme.typography.bodyMedium)
          }

          HorizontalDivider()
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMethodBrandLogo(PaymentMethod.RAZORPAY, Modifier.size(28.dp))
            Text("Online Payment Gateway (Razorpay)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
            Text(
              "Payment Deposit Policy: Online gateway settlements credit directly to your linked Razorpay / UPI merchant bank account on your configured T+2 schedule.",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF1E3A8A),
              modifier = Modifier.padding(10.dp),
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = pg.razorpayEnabled, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(razorpayEnabled = it)) })
            Text("Enable Razorpay Gateway")
          }
          OutlinedTextField(value = pg.razorpayKeyId, onValueChange = { cfg = cfg.copy(paymentGateways = pg.copy(razorpayKeyId = it)) }, label = { Text("Razorpay Key ID") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = pg.razorpayKeySecret, onValueChange = { cfg = cfg.copy(paymentGateways = pg.copy(razorpayKeySecret = it)) }, label = { Text("Razorpay Key Secret") }, modifier = Modifier.fillMaxWidth())
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = pg.razorpayTestMode, onCheckedChange = { cfg = cfg.copy(paymentGateways = pg.copy(razorpayTestMode = it)) })
            Text("Test / Demo Mode")
          }
        }
      }
    }

    // 3B. Online Payment Discount Control (Prepaid Discount vs Standard COD)
    item {
      val od = cfg.onlinePaymentDiscount
      val parsedDiscountVal = onlineDiscValueStr.toDoubleOrNull() ?: od.discountValue
      val previewDiscountConfig = od.copy(discountValue = parsedDiscountVal)
      val sampleCart = 1000.0
      val sampleSave = previewDiscountConfig.calculateDiscount(sampleCart)
      val sampleOnlinePay = (sampleCart - sampleSave).coerceAtLeast(0.0)

      Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (od.enabled) Color(0xFFA7F3D0) else Color(0xFFE7E5E4)),
        modifier = Modifier.testTag("admin_online_discount_card"),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
              Icon(Icons.Rounded.LocalOffer, contentDescription = null, tint = SuccessGreen)
              Column {
                Text("Online Payment Discount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                  "Extra discount on UPI, PhonePe, GPay, Navi & Online Cards (COD stays standard price)",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF57534E),
                )
              }
            }
            Switch(
              checked = od.enabled,
              onCheckedChange = {
                cfg = cfg.copy(onlinePaymentDiscount = od.copy(enabled = it))
                onlineDiscountSaveState = SaveFeedbackState.Idle
              },
              modifier = Modifier.testTag("admin_online_discount_switch"),
            )
          }

          Text("Quick Presets:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val presets = listOf(
              Triple("20% OFF (Default)", OnlineDiscountType.PERCENTAGE, 20.0),
              Triple("15% OFF", OnlineDiscountType.PERCENTAGE, 15.0),
              Triple("10% OFF", OnlineDiscountType.PERCENTAGE, 10.0),
              Triple("5% OFF", OnlineDiscountType.PERCENTAGE, 5.0),
              Triple("Flat ₹50 OFF", OnlineDiscountType.FIXED_AMOUNT, 50.0),
              Triple("Flat ₹100 OFF", OnlineDiscountType.FIXED_AMOUNT, 100.0),
            )
            items(presets) { (chipTitle, pType, pVal) ->
              val isMatch = od.discountType == pType && parsedDiscountVal.toInt() == pVal.toInt()
              FilterChip(
                selected = isMatch,
                onClick = {
                  val autoLabel =
                    if (pType == OnlineDiscountType.PERCENTAGE) "${pVal.toInt()}% OFF ON ONLINE PAY"
                    else "₹${pVal.toInt()} OFF ON ONLINE PAY"
                  onlineDiscValueStr = pVal.toInt().toString()
                  cfg = cfg.copy(
                    onlinePaymentDiscount = od.copy(
                      enabled = true,
                      discountType = pType,
                      discountValue = pVal,
                      badgeLabel = autoLabel,
                    ),
                  )
                  onlineDiscountSaveState = SaveFeedbackState.Idle
                },
                label = { Text(chipTitle, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = od.discountType == OnlineDiscountType.PERCENTAGE,
              onClick = {
                val capped = (onlineDiscValueStr.toDoubleOrNull() ?: 20.0).coerceIn(1.0, 90.0)
                onlineDiscValueStr = capped.toInt().toString()
                cfg = cfg.copy(
                  onlinePaymentDiscount = od.copy(
                    discountType = OnlineDiscountType.PERCENTAGE,
                    discountValue = capped,
                  ),
                )
              },
              label = { Text("Percentage (% OFF)") },
              modifier = Modifier.weight(1f).testTag("admin_discount_type_pct"),
            )
            FilterChip(
              selected = od.discountType == OnlineDiscountType.FIXED_AMOUNT,
              onClick = {
                cfg = cfg.copy(
                  onlinePaymentDiscount = od.copy(
                    discountType = OnlineDiscountType.FIXED_AMOUNT,
                  ),
                )
              },
              label = { Text("Flat Amount (₹ OFF)") },
              modifier = Modifier.weight(1f).testTag("admin_discount_type_flat"),
            )
          }

          OutlinedTextField(
            value = onlineDiscValueStr,
            onValueChange = { raw ->
              val digitsOnly = raw.filter { ch -> ch.isDigit() }.take(4)
              onlineDiscValueStr = digitsOnly
              val numeric = digitsOnly.toDoubleOrNull() ?: 0.0
              cfg = cfg.copy(
                onlinePaymentDiscount = od.copy(discountValue = numeric),
              )
              onlineDiscountSaveState = SaveFeedbackState.Idle
            },
            label = {
              Text(
                if (od.discountType == OnlineDiscountType.PERCENTAGE) "Discount Percentage (% OFF, max 90%) *"
                else "Flat Discount Amount (₹ OFF) *",
              )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_online_discount_value_input"),
          )

          OutlinedTextField(
            value = od.badgeLabel,
            onValueChange = {
              cfg = cfg.copy(onlinePaymentDiscount = od.copy(badgeLabel = it))
              onlineDiscountSaveState = SaveFeedbackState.Idle
            },
            label = { Text("Discount Badge / Label Text") },
            placeholder = { Text("e.g. 20% OFF ON ONLINE PAY") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_online_discount_label_input"),
          )

          OutlinedTextField(
            value = od.promoSubtext,
            onValueChange = {
              cfg = cfg.copy(onlinePaymentDiscount = od.copy(promoSubtext = it))
              onlineDiscountSaveState = SaveFeedbackState.Idle
            },
            label = { Text("Checkout Promo Description") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Surface(
            color = if (od.enabled) Color(0xFFECFDF5) else Color(0xFFF8FAFC),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (od.enabled) Color(0xFFA7F3D0) else Color(0xFFE2E8F0)),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  color = if (od.enabled) SuccessGreen else Color(0xFF64748B),
                  shape = RoundedCornerShape(5.dp),
                ) {
                  Text(
                    if (od.enabled) previewDiscountConfig.effectiveBadgeLabel() else "ONLINE DISCOUNT OFF",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                  )
                }
                Text("Preview on ₹1,000 Cart", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("COD Price: ₹1,000", style = PriceTypography.ledgerAmount, color = Color(0xFF475569))
                Text(
                  if (od.enabled && sampleSave > 0) "Online Pay: ₹${sampleOnlinePay.toInt()} (Save ₹${sampleSave.toInt()})"
                  else "Online Pay: ₹1,000",
                  style = PriceTypography.cardPrice.copy(fontSize = 14.sp),
                  color = if (od.enabled && sampleSave > 0) SuccessGreen else Color(0xFF475569),
                )
              }
            }
          }

          InlineSaveFeedbackBanner(
            state = onlineDiscountSaveState,
            onDismiss = { onlineDiscountSaveState = SaveFeedbackState.Idle },
          )

          Button(
            enabled = onlineDiscountSaveState !is SaveFeedbackState.Saving,
            onClick = {
              if (onlineDiscountSaveState is SaveFeedbackState.Saving) return@Button
              val numericVal = onlineDiscValueStr.toDoubleOrNull()
              if (od.enabled && (numericVal == null || numericVal <= 0.0)) {
                onlineDiscountSaveState = SaveFeedbackState.Error("Enter a valid discount amount greater than 0.")
                return@Button
              }
              if (od.enabled && od.discountType == OnlineDiscountType.PERCENTAGE && numericVal!! > 90.0) {
                onlineDiscountSaveState = SaveFeedbackState.Error("Percentage discount cannot exceed 90%.")
                return@Button
              }
              scope.launch {
                onlineDiscountSaveState = SaveFeedbackState.Saving("Saving online payment discount & syncing...")
                delay(180)
                val cleanValue = numericVal ?: od.discountValue
                val cleanDiscountConfig = od.copy(
                  discountValue = cleanValue,
                  badgeLabel = od.badgeLabel.trim(),
                  promoSubtext = od.promoSubtext.trim(),
                )
                cfg = cfg.copy(onlinePaymentDiscount = cleanDiscountConfig)
                repository.updateShopConfig { it.copy(onlinePaymentDiscount = cleanDiscountConfig) }
                val summaryMsg =
                  if (cleanDiscountConfig.enabled) "Online pay discount (${cleanDiscountConfig.effectiveBadgeLabel()}) saved & synced!"
                  else "Online payment discount turned OFF & synced!"
                onlineDiscountSaveState = SaveFeedbackState.Success(summaryMsg)
                onShowMessage(summaryMsg)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
            modifier = Modifier.fillMaxWidth().testTag("admin_save_online_discount_btn"),
          ) {
            if (onlineDiscountSaveState is SaveFeedbackState.Saving) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
              Spacer(Modifier.width(8.dp))
              Text("Saving...")
            } else {
              Text("Save Online Payment Discount", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // 4. Real Mobile SMS Gateway (Fast2SMS)
    item {
      val hasKey = cfg.fast2SmsApiKey.isNotBlank()
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Mobile SMS Gateway (Fast2SMS)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Surface(color = if (hasKey) Color(0xFFDCFCE7) else Color(0xFFFEF3C7), shape = RoundedCornerShape(6.dp)) {
              Text(
                if (hasKey) "Active SMS Gateway" else "Fast2SMS Key Required",
                color = if (hasKey) SuccessGreen else Color(0xFFB45309),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          OutlinedTextField(value = cfg.fast2SmsApiKey, onValueChange = { cfg = cfg.copy(fast2SmsApiKey = it) }, label = { Text("Fast2SMS API Key") }, modifier = Modifier.fillMaxWidth())
          Text("🧪 Test Live SMS Delivery", style = MaterialTheme.typography.labelLarge, color = LocalStoreBrandColors.current.primary)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = testPhone, onValueChange = { testPhone = it.filter { c -> c.isDigit() }.take(10) }, label = { Text("10-Digit Test Phone") }, modifier = Modifier.weight(1f))
            Button(onClick = { onSendTestSms(cfg.fast2SmsApiKey, testPhone) { _, msg -> smsResult = msg } }) {
              Text("Send Test SMS")
            }
          }
          if (smsResult.isNotBlank()) Text(smsResult, style = MaterialTheme.typography.bodySmall)
        }
      }
    }

    // 5. Courier, Shadowfax Box, Quick-Add Presets & Global Seller Video Control
    item {
      val defaultCourier = database.courierCompanies.firstOrNull { it.id == cfg.defaultCourierId } ?: database.courierCompanies.firstOrNull()
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Courier & Dispatch Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Box {
            OutlinedButton(onClick = { defaultCourierMenu = true }, modifier = Modifier.fillMaxWidth()) {
              Text("Default Courier: ${defaultCourier?.name ?: "Select Courier"}")
            }
            DropdownMenu(expanded = defaultCourierMenu, onDismissRequest = { defaultCourierMenu = false }) {
              database.courierCompanies.forEach { c ->
                DropdownMenuItem(text = { Text(c.name) }, onClick = { cfg = cfg.copy(defaultCourierId = c.id); defaultCourierMenu = false })
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = cfg.senderPincode, onValueChange = { cfg = cfg.copy(senderPincode = it.filter { c -> c.isDigit() }.take(6)) }, label = { Text("Sender Pincode") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = cfg.courierApiKey, onValueChange = { cfg = cfg.copy(courierApiKey = it) }, label = { Text("Courier API Key") }, modifier = Modifier.weight(1f))
          }

          Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Dedicated Shadowfax Box", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = { cfg = cfg.copy(defaultCourierId = "c_shadowfax"); onShowMessage("Shadowfax set as default courier!") }) {
                  Text("Set as Default")
                }
              }
              OutlinedTextField(value = cfg.shadowfaxClientId, onValueChange = { cfg = cfg.copy(shadowfaxClientId = it) }, label = { Text("Shadowfax Client ID") }, modifier = Modifier.fillMaxWidth())
              OutlinedTextField(value = cfg.shadowfaxApiKey, onValueChange = { cfg = cfg.copy(shadowfaxApiKey = it) }, label = { Text("Shadowfax API Key") }, modifier = Modifier.fillMaxWidth())
            }
          }

          Text("Quick-Add Popular Couriers", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(QUICK_ADD_COURIER_PRESETS) { (name, tpl, badge) ->
              val already = database.courierCompanies.any { it.name.equals(name, true) }
              AssistChip(
                onClick = {
                  if (!already) {
                    repository.addCustomCourierCompany(name, tpl, badge = badge)
                    onShowMessage("$name added to courier partners!")
                  }
                },
                label = { Text(if (already) "$name ✓" else "+ $name", style = MaterialTheme.typography.labelSmall) },
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { editingCourier = null; showCustomCourierModal = true }, modifier = Modifier.weight(1f)) {
              Text("+ Add Custom Courier")
            }
          }
          database.courierCompanies.filter { it.isCustom }.forEach { cc ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("${cc.name} (${cc.badge.ifBlank { "Custom" }})", style = MaterialTheme.typography.bodySmall)
              TextButton(onClick = { editingCourier = cc; showCustomCourierModal = true }) { Text("Edit") }
            }
          }

          HorizontalDivider()
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Customer Order Cancellation Rule", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
              "Choose when customers are allowed to tap 'Cancel Order' in Track Orders:",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF57534E),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(CustomerCancelPolicy.entries) { policy ->
                FilterChip(
                  selected = cfg.customerCancelPolicy == policy,
                  onClick = {
                    cfg = cfg.copy(customerCancelPolicy = policy)
                    repository.updateShopConfig { it.copy(customerCancelPolicy = policy) }
                    onShowMessage("Cancel policy updated: ${policy.shortLabel}")
                  },
                  label = { Text(policy.shortLabel, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }
            Text(
              cfg.customerCancelPolicy.label,
              style = MaterialTheme.typography.labelSmall,
              color = LocalStoreBrandColors.current.primary,
            )
          }

          HorizontalDivider()
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Global Seller Video Control", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text("Master switch allowing/blocking sellers from adding product videos", style = MaterialTheme.typography.labelSmall)
            }
            Switch(checked = cfg.globalSellerVideoEnabled, onCheckedChange = { cfg = cfg.copy(globalSellerVideoEnabled = it) })
          }

          InlineSaveFeedbackBanner(state = settingsSaveState, onDismiss = { settingsSaveState = SaveFeedbackState.Idle })
          Button(
            enabled = settingsSaveState !is SaveFeedbackState.Saving,
            onClick = {
              if (settingsSaveState is SaveFeedbackState.Saving) return@Button
              scope.launch {
                settingsSaveState = SaveFeedbackState.Saving("Saving store configuration & syncing...")
                delay(200)
                val cleanDiscountVal =
                  (onlineDiscValueStr.toDoubleOrNull() ?: cfg.onlinePaymentDiscount.discountValue).let {
                    if (cfg.onlinePaymentDiscount.discountType == OnlineDiscountType.PERCENTAGE) it.coerceIn(0.0, 90.0) else it.coerceAtLeast(0.0)
                  }
                repository.updateShopConfig {
                  cfg.copy(
                    freeDeliveryAbove = freeAbove.toDoubleOrNull() ?: 499.0,
                    defaultDeliveryCharge = defCharge.toDoubleOrNull() ?: 49.0,
                    onlinePaymentDiscount = cfg.onlinePaymentDiscount.copy(discountValue = cleanDiscountVal),
                  )
                }
                settingsSaveState = SaveFeedbackState.Success("All store settings saved & synced to Cloud Firestore!")
                onShowMessage("All store settings saved!")
              }
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (settingsSaveState is SaveFeedbackState.Saving) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
              Spacer(Modifier.width(8.dp))
              Text("Saving...")
            } else {
              Text("Save Store Configuration")
            }
          }
        }
      }
    }

    // 6. Owner Staff Admin Management (10 RBAC keys)
    if (activeAdmin.role == AdminRole.OWNER) {
      item {
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Staff Admin Management (10 RBAC)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              if (editingStaff != null) {
                TextButton(onClick = {
                  editingStaff = null; staffUser = ""; staffName = ""; staffPhone = ""; staffPin = ""
                }) { Text("New Staff") }
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = staffUser, onValueChange = { staffUser = it }, label = { Text("Username *") }, modifier = Modifier.weight(1f))
              OutlinedTextField(value = staffName, onValueChange = { staffName = it }, label = { Text("Display Name *") }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = staffPhone, onValueChange = { staffPhone = it.filter { c -> c.isDigit() }.take(10) }, label = { Text("10-Digit Phone") }, modifier = Modifier.weight(1f))
              OutlinedTextField(value = staffPin, onValueChange = { staffPin = it }, label = { Text(if (editingStaff == null) "PIN (4+) *" else "Reset PIN") }, modifier = Modifier.weight(1f))
            }
            Text("Assign RBAC Permissions:", style = MaterialTheme.typography.labelLarge)
            AdminPermissions.ALL.forEach { (key, label) ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                  checked = staffPerms.contains(key),
                  onCheckedChange = { staffPerms = if (it) staffPerms + key else staffPerms - key },
                )
                Text("$label ($key)", style = MaterialTheme.typography.bodySmall)
              }
            }
            InlineSaveFeedbackBanner(state = staffSaveState, onDismiss = { staffSaveState = SaveFeedbackState.Idle })
            Button(
              onClick = {
                if (staffUser.isBlank()) {
                  staffSaveState = SaveFeedbackState.Error("Please enter a Staff Username.")
                  return@Button
                }
                if (editingStaff == null && staffPin.length < 4) {
                  staffSaveState = SaveFeedbackState.Error("Staff PIN must be at least 4 digits.")
                  return@Button
                }
                repository.createOrUpdateStaffAdmin(
                  username = staffUser,
                  displayName = staffName.ifBlank { staffUser },
                  pin = staffPin,
                  permissions = staffPerms,
                  phone = staffPhone,
                  existingId = editingStaff?.id,
                )
                val savedUser = staffUser.trim()
                editingStaff = null; staffUser = ""; staffName = ""; staffPhone = ""; staffPin = ""
                staffSaveState = SaveFeedbackState.Success("Staff admin @$savedUser saved & synced!")
                onShowMessage("Staff admin saved!")
              },
              modifier = Modifier.fillMaxWidth(),
            ) { Text(if (editingStaff == null) "Create Staff Admin" else "Update Staff Admin") }

            database.adminStaff.filter { it.role == AdminRole.STAFF }.forEach { st ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${st.displayName} (@${st.username})", style = MaterialTheme.typography.titleSmall)
                  Text("${st.permissions.size} permissions • ${st.phone.ifBlank { "No phone" }}", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = st.isActive, onCheckedChange = { repository.toggleStaffAdminActive(st.id, it) })
                IconButton(onClick = {
                  editingStaff = st
                  staffUser = st.username; staffName = st.displayName; staffPhone = st.phone; staffPerms = st.permissions; staffPin = ""
                }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                IconButton(onClick = { repository.deleteStaffAdmin(st.id) }) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
                }
              }
            }
          }
        }
      }
    }

    // 7. Change Security PIN
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Change Security PIN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = currPin, onValueChange = { currPin = it }, label = { Text("Current PIN") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = newPin, onValueChange = { newPin = it }, label = { Text("New PIN (4+ digits)") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = confirmPin, onValueChange = { confirmPin = it }, label = { Text("Confirm New PIN") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
          Button(
            onClick = {
              if (newPin != confirmPin) {
                onShowMessage("New PIN and Confirm PIN do not match.")
              } else {
                val (ok, msg) = repository.changeAdminPin(activeAdmin.id, currPin, newPin)
                if (ok) { currPin = ""; newPin = ""; confirmPin = "" }
                onShowMessage(msg)
              }
            },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("Update Security PIN") }
        }
      }
    }
  }

  if (showCustomCourierModal) {
    CustomCourierEditorModal(
      initial = editingCourier,
      onSave = { name, badge, tpl, phone, web, desc, setDef ->
        repository.addCustomCourierCompany(name, tpl, badge, phone, web, desc, editingCourier?.id, setDef)
        showCustomCourierModal = false
        onShowMessage("Custom courier saved!")
      },
      onDismiss = { showCustomCourierModal = false },
    )
  }

  if (showQuickPromptsDialog) {
    AdminQuickPromptsManagerDialog(
      shopConfig = database.shopConfig,
      onSavePrompts = { updated, hasCustom ->
        repository.updateShopConfig { it.copy(hasCustomQuickPrompts = hasCustom, customQuickPrompts = updated) }
      },
      onShowMessage = onShowMessage,
      onDismiss = { showQuickPromptsDialog = false },
    )
  }
}

@Composable
private fun CustomCourierEditorModal(
  initial: CourierCompany?,
  onSave: (String, String, String, String, String, String, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var badge by remember { mutableStateOf(initial?.badge.orEmpty()) }
  var tpl by remember { mutableStateOf(initial?.trackingUrlTemplate ?: "https://track.example.com/{awb}") }
  var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
  var website by remember { mutableStateOf(initial?.websiteUrl.orEmpty()) }
  var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
  var setDefault by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Custom Courier" else "Edit Courier") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Courier Name *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("Short Badge") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = tpl, onValueChange = { tpl = it }, label = { Text("Tracking URL Pattern (use {awb})") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Support Phone") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = website, onValueChange = { website = it }, label = { Text("Website URL") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = setDefault, onCheckedChange = { setDefault = it })
            Text("Set as Default Store Courier")
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { if (name.isNotBlank()) onSave(name, badge, tpl, phone, website, desc, setDefault) }) { Text("Save Courier") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
