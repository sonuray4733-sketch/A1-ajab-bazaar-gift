package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.repository.StoreRepository
import com.example.ui.modals.CampaignStatusPill
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.*

private enum class AdminAdsSubTab(val label: String) {
  APPROVALS("Approvals & Payments"),
  SETTINGS("Settings & Packages"),
  ANALYTICS("Analytics & Reports"),
}

@Composable
fun AdminAdsTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  repository: StoreRepository,
  onDownloadCsvReport: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  if (
    activeAdmin.role != AdminRole.OWNER &&
      !activeAdmin.hasPerm(AdminPermissions.DISCOUNTS_MANAGE) &&
      !activeAdmin.hasPerm(AdminPermissions.PAYMENTS_MANAGE)
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("You do not have permission to manage Advertisements & Promotions.")
    }
    return
  }

  var subTab by remember { mutableStateOf(AdminAdsSubTab.APPROVALS) }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AdminAdsSubTab.entries.forEach { t ->
        FilterChip(
          selected = subTab == t,
          onClick = { subTab = t },
          label = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
          modifier = Modifier.testTag("admin_ads_subtab_${t.name.lowercase()}"),
        )
      }
    }

    when (subTab) {
      AdminAdsSubTab.APPROVALS -> AdminAdsApprovalsSection(database, activeAdmin, repository, onShowMessage)
      AdminAdsSubTab.SETTINGS -> AdminAdsSettingsSection(database.advertisementSettings, activeAdmin, repository, onShowMessage)
      AdminAdsSubTab.ANALYTICS -> AdminAdsAnalyticsSection(database, onDownloadCsvReport)
    }
  }
}

@Composable
private fun AdminAdsApprovalsSection(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  repository: StoreRepository,
  onShowMessage: (String) -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val paymentsById = remember(database.promotionPayments) { database.promotionPayments.associateBy { it.id } }
  val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

  var statusFilter by remember { mutableStateOf("PENDING") }
  var approveTarget by remember { mutableStateOf<PromotionCampaign?>(null) }
  var rejectTarget by remember { mutableStateOf<PromotionCampaign?>(null) }

  val filteredCampaigns =
    remember(database.promotionCampaigns, statusFilter) {
      when (statusFilter) {
        "PENDING" -> database.promotionCampaigns.filter { it.status == AdCampaignStatus.PENDING_APPROVAL }
        "ACTIVE" -> database.promotionCampaigns.filter { it.status == AdCampaignStatus.ACTIVE || it.status == AdCampaignStatus.SCHEDULED }
        else -> database.promotionCampaigns
      }
    }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = statusFilter == "PENDING",
          onClick = { statusFilter = "PENDING" },
          label = { Text("Pending (${database.promotionCampaigns.count { it.status == AdCampaignStatus.PENDING_APPROVAL }})") },
        )
        FilterChip(
          selected = statusFilter == "ACTIVE",
          onClick = { statusFilter = "ACTIVE" },
          label = { Text("Active / Sched") },
        )
        FilterChip(
          selected = statusFilter == "ALL",
          onClick = { statusFilter = "ALL" },
          label = { Text("All (${database.promotionCampaigns.size})") },
        )
      }
    }

    if (filteredCampaigns.isEmpty()) {
      item {
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Text(
            "No campaigns match this filter.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(filteredCampaigns, key = { it.id }) { camp ->
        val pay = paymentsById[camp.paymentId]
        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f)) {
                Text(camp.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Seller: ${camp.sellerName} • ${camp.durationDays} days (${camp.budgetType.label})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              CampaignStatusPill(camp.status)
            }

            Text(
              "Budget: ₹${camp.totalBudget.toInt()} (₹${camp.dailyBudget.toInt()}/day) • Payable: ₹${camp.estimatedCost.toInt()}",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              "Schedule: ${df.format(Date(camp.startDateMs))} – ${df.format(Date(camp.endDateMs))}",
              style = MaterialTheme.typography.labelSmall,
            )

            if (pay != null) {
              Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(8.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    "Payment: ${pay.paymentMethod.label} • ₹${pay.amount.toInt()} • ${pay.status.label}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (pay.status == AdPaymentStatus.VERIFIED) SuccessGreen else brand.primary,
                  )
                  Text("Transaction Ref / UTR: ${pay.transactionRef}", style = MaterialTheme.typography.bodySmall)
                  if (pay.serverValidationToken.isNotBlank()) {
                    Text("Verified Token: ${pay.serverValidationToken} by ${pay.verifiedByAdmin}", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                  }
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              if (camp.status == AdCampaignStatus.PENDING_APPROVAL) {
                Button(
                  onClick = { approveTarget = camp },
                  modifier = Modifier.weight(1f).testTag("admin_approve_ad_${camp.id}"),
                ) {
                  Text("Verify & Approve", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                  onClick = { rejectTarget = camp },
                  modifier = Modifier.weight(1f),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                ) {
                  Text("Reject", style = MaterialTheme.typography.labelMedium)
                }
              } else if (camp.status == AdCampaignStatus.ACTIVE || camp.status == AdCampaignStatus.SCHEDULED) {
                OutlinedButton(
                  onClick = {
                    repository.updateCampaignStatusByAdmin(camp.id, AdCampaignStatus.SUSPENDED, activeAdmin, "Suspended by admin")
                    onShowMessage("Campaign suspended.")
                  },
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                ) {
                  Text("Suspend Ad")
                }
              } else if (camp.status == AdCampaignStatus.SUSPENDED && pay?.status == AdPaymentStatus.VERIFIED) {
                Button(
                  onClick = {
                    repository.updateCampaignStatusByAdmin(camp.id, AdCampaignStatus.ACTIVE, activeAdmin, "Reactivated by admin")
                    onShowMessage("Campaign reactivated.")
                  }
                ) {
                  Text("Reactivate Ad")
                }
              }
            }
          }
        }
      }
    }
  }

  approveTarget?.let { camp ->
    val defaultDays = camp.durationDays.coerceAtLeast(1)
    var startOffsetDays by remember { mutableStateOf("0") }
    var durationOverrideDays by remember { mutableStateOf(defaultDays.toString()) }
    var adminNote by remember { mutableStateOf("Payment verified by ${activeAdmin.displayName}") }
    AlertDialog(
      onDismissRequest = { approveTarget = null },
      title = { Text("Verify Payment & Approve Ad") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Product: ${camp.productName} • ₹${camp.estimatedCost.toInt()}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
          OutlinedTextField(
            value = startOffsetDays,
            onValueChange = { startOffsetDays = it.filter { c -> c.isDigit() } },
            label = { Text("Start Delay (0 = Immediate, >0 = Scheduled days)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
          )
          OutlinedTextField(
            value = durationOverrideDays,
            onValueChange = { durationOverrideDays = it.filter { c -> c.isDigit() } },
            label = { Text("Campaign Duration (Days)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
          )
          OutlinedTextField(
            value = adminNote,
            onValueChange = { adminNote = it },
            label = { Text("Admin Verification Note") },
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val now = System.currentTimeMillis()
            val delayDays = (startOffsetDays.toIntOrNull() ?: 0).coerceAtLeast(0)
            val durDays = (durationOverrideDays.toIntOrNull() ?: defaultDays).coerceAtLeast(1)
            val startMs = now + delayDays * 24L * 60L * 60L * 1000L
            val endMs = startMs + durDays * 24L * 60L * 60L * 1000L
            val (_, msg) = repository.verifyAndApproveAdCampaign(camp.id, activeAdmin, startMs, endMs, adminNote)
            onShowMessage(msg)
            approveTarget = null
          }
        ) { Text("Verify & Activate") }
      },
      dismissButton = { TextButton(onClick = { approveTarget = null }) { Text("Cancel") } },
    )
  }

  rejectTarget?.let { camp ->
    var reason by remember { mutableStateOf("Payment reference could not be verified.") }
    AlertDialog(
      onDismissRequest = { rejectTarget = null },
      title = { Text("Reject Promotion Request") },
      text = {
        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Rejection Reason *") })
      },
      confirmButton = {
        Button(
          onClick = {
            repository.rejectAdCampaign(camp.id, activeAdmin, reason)
            onShowMessage("Campaign rejected.")
            rejectTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
        ) { Text("Reject") }
      },
      dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun AdminAdsSettingsSection(
  settings: AdvertisementSettings,
  activeAdmin: AdminStaff,
  repository: StoreRepository,
  onShowMessage: (String) -> Unit,
) {
  var minTotal by remember(settings) { mutableStateOf(settings.minTotalBudget.toInt().toString()) }
  var maxTotal by remember(settings) { mutableStateOf(settings.maxTotalBudget.toInt().toString()) }
  var minDaily by remember(settings) { mutableStateOf(settings.minDailyBudget.toInt().toString()) }
  var maxDaily by remember(settings) { mutableStateOf(settings.maxDailyBudget.toInt().toString()) }
  var minDays by remember(settings) { mutableStateOf(settings.minDurationDays.toString()) }
  var maxDays by remember(settings) { mutableStateOf(settings.maxDurationDays.toString()) }
  var costPerDay by remember(settings) { mutableStateOf(settings.costPerDay.toInt().toString()) }
  var cpmEnabled by remember(settings) { mutableStateOf(settings.cpmEnabled) }
  var cpmRate by remember(settings) { mutableStateOf(settings.costPerThousandImpressions.toInt().toString()) }
  var cpcEnabled by remember(settings) { mutableStateOf(settings.cpcEnabled) }
  var cpcRate by remember(settings) { mutableStateOf(settings.costPerClick.toInt().toString()) }
  var homepageLimit by remember(settings) { mutableStateOf(settings.homepageSponsoredLimit.toString()) }
  var razorpayEnabled by remember(settings) { mutableStateOf(settings.razorpayEnabled) }
  var globalStartDays by remember(settings) {
    mutableStateOf(
      if (settings.globalStartDateMs > System.currentTimeMillis()) {
        ((settings.globalStartDateMs - System.currentTimeMillis()) / (24L * 60L * 60L * 1000L)).toInt().coerceAtLeast(0).toString()
      } else "0"
    )
  }
  var globalEndDays by remember(settings) {
    mutableStateOf(
      if (settings.globalEndDateMs > System.currentTimeMillis()) {
        ((settings.globalEndDateMs - System.currentTimeMillis()) / (24L * 60L * 60L * 1000L)).toInt().coerceAtLeast(1).toString()
      } else "0"
    )
  }

  var showAddPkg by remember { mutableStateOf(false) }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Dynamic Ad Budgets, Pricing & Limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = minTotal, onValueChange = { minTotal = it.filter { c -> c.isDigit() } }, label = { Text("Min Total ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(value = maxTotal, onValueChange = { maxTotal = it.filter { c -> c.isDigit() } }, label = { Text("Max Total ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = minDaily, onValueChange = { minDaily = it.filter { c -> c.isDigit() } }, label = { Text("Min Daily ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(value = maxDaily, onValueChange = { maxDaily = it.filter { c -> c.isDigit() } }, label = { Text("Max Daily ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = minDays, onValueChange = { minDays = it.filter { c -> c.isDigit() } }, label = { Text("Min Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(value = maxDays, onValueChange = { maxDays = it.filter { c -> c.isDigit() } }, label = { Text("Max Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = costPerDay, onValueChange = { costPerDay = it.filter { c -> c.isDigit() } }, label = { Text("Cost/Day Fee ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(value = homepageLimit, onValueChange = { homepageLimit = it.filter { c -> c.isDigit() } }, label = { Text("Homepage Ad Slots") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = globalStartDays, onValueChange = { globalStartDays = it.filter { c -> c.isDigit() } }, label = { Text("Start Delay (days, 0=now)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(value = globalEndDays, onValueChange = { globalEndDays = it.filter { c -> c.isDigit() } }, label = { Text("Max Expiry (days, 0=none)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Enable CPM Billing (per 1k impressions)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = cpmEnabled, onCheckedChange = { cpmEnabled = it })
          }
          if (cpmEnabled) {
            OutlinedTextField(value = cpmRate, onValueChange = { cpmRate = it.filter { c -> c.isDigit() } }, label = { Text("Cost per 1,000 Impressions (CPM ₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
          }
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Enable CPC Billing (per click)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = cpcEnabled, onCheckedChange = { cpcEnabled = it })
          }
          if (cpcEnabled) {
            OutlinedTextField(value = cpcRate, onValueChange = { cpcRate = it.filter { c -> c.isDigit() } }, label = { Text("Cost per Click (CPC ₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
          }
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Allow Razorpay for Seller Ads", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = razorpayEnabled, onCheckedChange = { razorpayEnabled = it })
          }

          Button(
            onClick = {
              val now = System.currentTimeMillis()
              val sDays = (globalStartDays.toIntOrNull() ?: 0).coerceAtLeast(0)
              val eDays = (globalEndDays.toIntOrNull() ?: 0).coerceAtLeast(0)
              val minT = (minTotal.toDoubleOrNull() ?: 20.0).coerceAtLeast(1.0)
              val maxT = (maxTotal.toDoubleOrNull() ?: 10000.0).coerceAtLeast(minT)
              val minD = (minDaily.toDoubleOrNull() ?: 20.0).coerceAtLeast(1.0)
              val maxD = (maxDaily.toDoubleOrNull() ?: 1000.0).coerceAtLeast(minD)
              val mnDays = (minDays.toIntOrNull() ?: 1).coerceAtLeast(1)
              val mxDays = (maxDays.toIntOrNull() ?: 30).coerceAtLeast(mnDays)
              val next =
                settings.copy(
                  minTotalBudget = minT,
                  maxTotalBudget = maxT,
                  minDailyBudget = minD,
                  maxDailyBudget = maxD,
                  minDurationDays = mnDays,
                  maxDurationDays = mxDays,
                  costPerDay = (costPerDay.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                  cpmEnabled = cpmEnabled,
                  costPerThousandImpressions = (cpmRate.toDoubleOrNull() ?: 15.0).coerceAtLeast(0.0),
                  cpcEnabled = cpcEnabled,
                  costPerClick = (cpcRate.toDoubleOrNull() ?: 2.0).coerceAtLeast(0.0),
                  homepageSponsoredLimit = (homepageLimit.toIntOrNull() ?: 6).coerceAtLeast(1),
                  globalStartDateMs = if (sDays > 0) now + sDays * 24L * 60L * 60L * 1000L else 0L,
                  globalEndDateMs = if (eDays > 0) now + eDays * 24L * 60L * 60L * 1000L else 0L,
                  razorpayEnabled = razorpayEnabled,
                )
              repository.updateAdvertisementSettings(next, activeAdmin)
              onShowMessage("Advertisement pricing & limits saved live!")
            },
            modifier = Modifier.fillMaxWidth().testTag("admin_save_ad_settings_button"),
          ) {
            Text("Save Ad Settings & Pricing")
          }
        }
      }
    }

    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Custom Promotion Packages (${settings.packages.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Button(onClick = { showAddPkg = true }) { Text("Add Package") }
      }
    }

    items(settings.packages, key = { it.id }) { pkg ->
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(pkg.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("₹${pkg.price.toInt()} • ${pkg.durationDays} days • ₹${pkg.dailyBudgetCap.toInt()}/day cap", style = MaterialTheme.typography.bodySmall)
          }
          Switch(
            checked = pkg.isActive,
            onCheckedChange = { active ->
              val updated = settings.copy(packages = settings.packages.map { if (it.id == pkg.id) it.copy(isActive = active) else it })
              repository.updateAdvertisementSettings(updated, activeAdmin)
            },
          )
          IconButton(
            onClick = {
              val updated = settings.copy(packages = settings.packages.filterNot { it.id == pkg.id })
              repository.updateAdvertisementSettings(updated, activeAdmin)
            }
          ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Package", tint = Color(0xFFDC2626))
          }
        }
      }
    }
  }

  if (showAddPkg) {
    var pName by remember { mutableStateOf("") }
    var pDesc by remember { mutableStateOf("") }
    var pDays by remember { mutableStateOf("7") }
    var pPrice by remember { mutableStateOf("299") }
    var pDaily by remember { mutableStateOf("50") }
    AlertDialog(
      onDismissRequest = { showAddPkg = false },
      title = { Text("Create Promotion Package") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = pName, onValueChange = { pName = it }, label = { Text("Package Name *") })
          OutlinedTextField(value = pDesc, onValueChange = { pDesc = it }, label = { Text("Description") })
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = pDays, onValueChange = { pDays = it.filter { c -> c.isDigit() } }, label = { Text("Days *") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = pPrice, onValueChange = { pPrice = it.filter { c -> c.isDigit() } }, label = { Text("Price ₹ *") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = pDaily, onValueChange = { pDaily = it.filter { c -> c.isDigit() } }, label = { Text("Daily Cap ₹") }, modifier = Modifier.weight(1f))
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val priceVal = pPrice.toDoubleOrNull() ?: 0.0
            val daysVal = (pDays.toIntOrNull() ?: 7).coerceAtLeast(1)
            if (pName.isNotBlank() && priceVal > 0) {
              val pkg =
                CustomPromotionPackage(
                  id = "pkg_${System.currentTimeMillis()}",
                  name = pName.trim(),
                  description = pDesc.trim(),
                  durationDays = daysVal,
                  price = priceVal,
                  dailyBudgetCap = (pDaily.toDoubleOrNull() ?: (priceVal / daysVal)).coerceAtLeast(1.0),
                  isActive = true,
                )
              repository.updateAdvertisementSettings(settings.copy(packages = settings.packages + pkg), activeAdmin)
              onShowMessage("Package \"${pkg.name}\" added!")
              showAddPkg = false
            }
          }
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAddPkg = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun AdminAdsAnalyticsSection(
  database: StoreDatabase,
  onDownloadCsvReport: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val totalAdRevenue = database.promotionPayments.filter { it.status == AdPaymentStatus.VERIFIED }.sumOf { it.amount }
  val totalBudget = database.promotionCampaigns.sumOf { it.totalBudget }
  val totalSpent = database.promotionCampaigns.sumOf { it.amountSpent }
  val totalRemaining = database.promotionCampaigns.sumOf { it.remainingBudget }
  val totalImpressions = database.promotionCampaigns.sumOf { it.impressions }
  val totalClicks = database.promotionCampaigns.sumOf { it.clicks }
  val totalOrders = database.promotionCampaigns.sumOf { it.attributedOrders }
  val totalAttributedRev = database.promotionCampaigns.sumOf { it.attributedRevenue }
  val ctrPercent = if (totalImpressions > 0) (totalClicks.toDouble() / totalImpressions) * 100.0 else 0.0

  val sellerSpend =
    remember(database.promotionCampaigns, database.promotionPayments) {
      val verifiedBySeller =
        database.promotionPayments
          .filter { it.status == AdPaymentStatus.VERIFIED }
          .groupBy { it.sellerName }
          .mapValues { (_, list) -> list.sumOf { it.amount } }
      database.promotionCampaigns
        .groupBy { it.sellerName }
        .map { (sellerName, camps) ->
          SellerAdSpendSummary(
            sellerName = sellerName,
            verifiedPaid = verifiedBySeller[sellerName] ?: 0.0,
            totalBudget = camps.sumOf { it.totalBudget },
            totalSpent = camps.sumOf { it.amountSpent },
            impressions = camps.sumOf { it.impressions },
            clicks = camps.sumOf { it.clicks },
            orders = camps.sumOf { it.attributedOrders },
          )
        }
    }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Button(
        onClick = onDownloadCsvReport,
        modifier = Modifier.fillMaxWidth().testTag("admin_download_ad_report"),
      ) {
        Icon(Icons.Rounded.Download, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("Download / Share Campaign Report (CSV)")
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        AdAnalyticsKpi("Verified Ad Revenue", "₹${totalAdRevenue.toInt()}", brand.primary, Modifier.weight(1f))
        AdAnalyticsKpi("Active + Total Budget", "₹${totalBudget.toInt()}", Color(0xFF0F172A), Modifier.weight(1f))
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        AdAnalyticsKpi("Ad Spend Consumed", "₹${totalSpent.toInt()}", Color(0xFF0369A1), Modifier.weight(1f))
        AdAnalyticsKpi("Remaining Budget", "₹${totalRemaining.toInt()}", SuccessGreen, Modifier.weight(1f))
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        AdAnalyticsKpi("Impressions", "$totalImpressions", Color(0xFF1E293B), Modifier.weight(1f))
        AdAnalyticsKpi("Clicks (CTR ${String.format(Locale.US, "%.1f%%", ctrPercent)})", "$totalClicks", Color(0xFF7C3AED), Modifier.weight(1f))
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        AdAnalyticsKpi("Attributed Orders", "$totalOrders", SuccessGreen, Modifier.weight(1f))
        AdAnalyticsKpi("Attributed Sales", "₹${totalAttributedRev.toInt()}", brand.primary, Modifier.weight(1f))
      }
    }

    item {
      Text("Seller-Wise Advertising Expenditure", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    items(sellerSpend, key = { it.sellerName }) { row ->
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(row.sellerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text(
            "Verified Ad Revenue: ₹${row.verifiedPaid.toInt()} • Campaign Budget: ₹${row.totalBudget.toInt()} • Spent: ₹${row.totalSpent.toInt()}",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            "Impressions: ${row.impressions} • Clicks: ${row.clicks} • Attributed Orders: ${row.orders}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    item {
      Text("Campaign Performance Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    items(database.promotionCampaigns, key = { it.id }) { c ->
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(c.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            CampaignStatusPill(c.status)
          }
          Text(
            "${c.sellerName} • Budget ₹${c.totalBudget.toInt()} • Spent ₹${c.amountSpent.toInt()} • Left ₹${c.remainingBudget.toInt()}",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            "Impr ${c.impressions} • Clicks ${c.clicks} • CTR ${String.format(Locale.US, "%.1f%%", c.ctrPercent)} • Orders ${c.attributedOrders} (₹${c.attributedRevenue.toInt()})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun AdAnalyticsKpi(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4)), modifier = modifier) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = color)
    }
  }
}

private data class SellerAdSpendSummary(
  val sellerName: String,
  val verifiedPaid: Double,
  val totalBudget: Double,
  val totalSpent: Double,
  val impressions: Int,
  val clicks: Int,
  val orders: Int,
)
