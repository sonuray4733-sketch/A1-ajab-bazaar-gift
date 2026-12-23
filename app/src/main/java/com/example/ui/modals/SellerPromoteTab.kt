package com.example.ui.modals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.repository.AdPromotionEngine
import com.example.ui.components.DeterministicQrMatrix
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.buildUpiDeepLink
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

@Composable
fun SellerPromoteTabSection(
  activeSeller: SellerAccount,
  sellerProducts: List<Product>,
  shopConfig: ShopConfig,
  adSettings: AdvertisementSettings,
  campaigns: List<PromotionCampaign>,
  payments: List<PromotionPayment>,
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
) {
  val brand = LocalStoreBrandColors.current
  val context = LocalContext.current
  val sellerCampaigns = remember(campaigns, activeSeller.id) {
    campaigns.filter { it.sellerId == activeSeller.id }
  }
  val paymentsById = remember(payments) { payments.associateBy { it.id } }
  val activePackages = remember(adSettings.packages) { adSettings.packages.filter { it.isActive } }

  var selectedProductId by remember(sellerProducts) { mutableStateOf(sellerProducts.firstOrNull()?.id.orEmpty()) }
  val selectedProduct = remember(sellerProducts, selectedProductId) {
    sellerProducts.firstOrNull { it.id == selectedProductId } ?: sellerProducts.firstOrNull()
  }

  var usePackage by remember { mutableStateOf(false) }
  var selectedPackageId by remember(activePackages) { mutableStateOf(activePackages.firstOrNull()?.id.orEmpty()) }
  var budgetType by remember { mutableStateOf(AdBudgetType.TOTAL) }
  var amountText by remember(adSettings, budgetType) {
    val initial =
      if (budgetType == AdBudgetType.DAILY) adSettings.minDailyBudget.coerceAtLeast(1.0)
      else adSettings.minTotalBudget.coerceAtLeast(1.0)
    mutableStateOf(initial.roundToInt().toString())
  }
  var durationText by remember(adSettings) {
    mutableStateOf(7.coerceIn(adSettings.minDurationDays, adSettings.maxDurationDays.coerceAtLeast(adSettings.minDurationDays)).toString())
  }
  var paymentMethod by remember(adSettings.razorpayEnabled) { mutableStateOf(AdPaymentMethod.UPI_MANUAL) }
  var transactionRef by remember { mutableStateOf("") }
  var submitFeedback by remember { mutableStateOf("") }

  val minBudgetLimit =
    (if (budgetType == AdBudgetType.DAILY) adSettings.minDailyBudget else adSettings.minTotalBudget).toFloat().coerceAtLeast(1f)
  val maxBudgetLimit =
    (if (budgetType == AdBudgetType.DAILY) adSettings.maxDailyBudget else adSettings.maxTotalBudget).toFloat().coerceAtLeast(minBudgetLimit + 1f)
  val enteredAmount = amountText.toDoubleOrNull() ?: 0.0
  val sliderBudgetVal = enteredAmount.toFloat().coerceIn(minBudgetLimit, maxBudgetLimit)

  val minDays = adSettings.minDurationDays.coerceAtLeast(1)
  val maxDays = adSettings.maxDurationDays.coerceAtLeast(minDays)
  val enteredDays = durationText.toIntOrNull() ?: minDays
  val sliderDaysVal = enteredDays.toFloat().coerceIn(minDays.toFloat(), maxDays.toFloat())

  val selectedPkg = if (usePackage) activePackages.firstOrNull { it.id == selectedPackageId } else null
  val quote =
    remember(adSettings, budgetType, enteredAmount, enteredDays, selectedPkg) {
      AdPromotionEngine.calculateQuote(adSettings, budgetType, enteredAmount, enteredDays, selectedPkg)
    }

  val totalBudget = sellerCampaigns.sumOf { it.totalBudget }
  val totalSpent = sellerCampaigns.sumOf { it.amountSpent }
  val totalRemaining = sellerCampaigns.sumOf { it.remainingBudget }
  val totalImpressions = sellerCampaigns.sumOf { it.impressions }
  val totalClicks = sellerCampaigns.sumOf { it.clicks }
  val totalOrders = sellerCampaigns.sumOf { it.attributedOrders }
  val ctrPercent = if (totalImpressions > 0) (totalClicks.toDouble() / totalImpressions) * 100.0 else 0.0

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // 1. Seller Ad Performance Summary
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Rounded.Campaign, contentDescription = null, tint = brand.primary)
          Text("Seller Promotion Analytics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          PromoMetricBox("Budget", "₹${totalBudget.toInt()}", Modifier.weight(1f))
          PromoMetricBox("Spent", "₹${totalSpent.toInt()}", Modifier.weight(1f))
          PromoMetricBox("Remaining", "₹${totalRemaining.toInt()}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          PromoMetricBox("Impressions", "$totalImpressions", Modifier.weight(1f))
          PromoMetricBox("Clicks", "$totalClicks", Modifier.weight(1f))
          PromoMetricBox("CTR", String.format(Locale.US, "%.1f%%", ctrPercent), Modifier.weight(1f))
          PromoMetricBox("Orders", "$totalOrders", Modifier.weight(1f))
        }
      }
    }

    // 2. Promote Product Builder
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Promote a Product", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (activeSeller.status != SellerStatus.ACTIVE) {
          Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(10.dp)) {
            Text(
              "Your seller account is ${activeSeller.status.label}. Once approved as Active by Admin, you can submit promotion requests.",
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFF92400E),
              modifier = Modifier.padding(10.dp),
            )
          }
        }

        if (sellerProducts.isEmpty()) {
          Text(
            "Add at least one product in the Products tab before launching a sponsored ad.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text("1. Select Your Product", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sellerProducts, key = { it.id }) { prod ->
              val isSelected = selectedProduct?.id == prod.id
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) brand.primary.copy(alpha = 0.08f) else Color(0xFFFAFAF9),
                border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) brand.primary else Color(0xFFE7E5E4)),
                modifier =
                  Modifier.width(156.dp)
                    .clickable { selectedProductId = prod.id }
                    .testTag("promo_select_product_${prod.id}"),
              ) {
                Row(
                  modifier = Modifier.padding(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  GiftMediaImage(
                    imageUri = prod.imageUris.firstOrNull(),
                    imageResName = prod.imageResNames.firstOrNull(),
                    contentDescription = prod.name,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(prod.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("₹${prod.price.toInt()}", style = MaterialTheme.typography.labelSmall, color = brand.primary)
                  }
                }
              }
            }
          }

          Text("2. Choose Budget or Package", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = !usePackage,
              onClick = { usePackage = false },
              label = { Text("Custom Budget") },
              modifier = Modifier.testTag("promo_mode_custom"),
            )
            if (activePackages.isNotEmpty()) {
              FilterChip(
                selected = usePackage,
                onClick = { usePackage = true },
                label = { Text("Packages (${activePackages.size})") },
                modifier = Modifier.testTag("promo_mode_package"),
              )
            }
          }

          if (usePackage && activePackages.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              activePackages.forEach { pkg ->
                val picked = selectedPkg?.id == pkg.id
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (picked) brand.primary.copy(alpha = 0.08f) else Color(0xFFFAFAF9),
                  border = BorderStroke(if (picked) 2.dp else 1.dp, if (picked) brand.primary else Color(0xFFE7E5E4)),
                  modifier = Modifier.fillMaxWidth().clickable { selectedPackageId = pkg.id },
                ) {
                  Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(pkg.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text(pkg.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      Text("${pkg.durationDays} days • Up to ₹${pkg.dailyBudgetCap.toInt()}/day", style = MaterialTheme.typography.labelSmall, color = brand.primary)
                    }
                    Text("₹${pkg.price.toInt()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = brand.primary)
                  }
                }
              }
            }
          } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              AdBudgetType.entries.forEach { type ->
                FilterChip(
                  selected = budgetType == type,
                  onClick = {
                    budgetType = type
                    val def = if (type == AdBudgetType.DAILY) adSettings.minDailyBudget else adSettings.minTotalBudget
                    amountText = def.roundToInt().toString()
                  },
                  label = { Text(type.label, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            OutlinedTextField(
              value = amountText,
              onValueChange = { raw -> amountText = raw.filter { it.isDigit() } },
              label = {
                Text(
                  if (budgetType == AdBudgetType.DAILY) {
                    "Daily Budget ₹ (${minBudgetLimit.toInt()} – ${maxBudgetLimit.toInt()})"
                  } else {
                    "Total Campaign Budget ₹ (${minBudgetLimit.toInt()} – ${maxBudgetLimit.toInt()})"
                  }
                )
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("seller_promo_budget_input"),
            )
            Slider(
              value = sliderBudgetVal,
              onValueChange = { amountText = it.roundToInt().toString() },
              valueRange = minBudgetLimit..maxBudgetLimit,
              modifier = Modifier.testTag("seller_promo_budget_slider"),
            )

            OutlinedTextField(
              value = durationText,
              onValueChange = { raw -> durationText = raw.filter { it.isDigit() } },
              label = { Text("Campaign Duration Days ($minDays – $maxDays days)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("seller_promo_duration_input"),
            )
            if (maxDays > minDays) {
              Slider(
                value = sliderDaysVal,
                onValueChange = { durationText = it.roundToInt().toString() },
                valueRange = minDays.toFloat()..maxDays.toFloat(),
                steps = (maxDays - minDays - 1).coerceAtLeast(0),
              )
            }
          }

          // 3. Cost Estimation Box
          Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Estimated Campaign Summary", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              Text("Duration: ${quote.durationDays} days • Daily Cap: ₹${quote.dailyBudget.toInt()}", style = MaterialTheme.typography.bodySmall)
              Text("Ad Spend Pool: ₹${quote.totalBudget.toInt()}" + if (quote.dayFee > 0) " + Platform Day Fee ₹${quote.dayFee.toInt()}" else "", style = MaterialTheme.typography.bodySmall)
              val ratesText =
                buildList {
                  if (adSettings.cpmEnabled) add("CPM ₹${adSettings.costPerThousandImpressions.toInt()}/1k")
                  if (adSettings.cpcEnabled) add("CPC ₹${adSettings.costPerClick.toInt()}/click")
                }.joinToString(" • ")
              if (ratesText.isNotBlank()) {
                Text("Live Rates: $ratesText", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
              Text(
                "Total Estimated Cost: ₹${quote.estimatedTotalCost.toInt()}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = brand.primary,
              )
              if (!quote.isValid && quote.validationError.isNotBlank()) {
                Text(quote.validationError, style = MaterialTheme.typography.bodySmall, color = Color(0xFFDC2626))
              }
            }
          }

          // 4. Payment & Submission
          Text("3. Payment & Admin Verification", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = paymentMethod == AdPaymentMethod.UPI_MANUAL,
              onClick = { paymentMethod = AdPaymentMethod.UPI_MANUAL },
              label = { Text("UPI Payment") },
            )
            if (adSettings.razorpayEnabled) {
              FilterChip(
                selected = paymentMethod == AdPaymentMethod.RAZORPAY,
                onClick = { paymentMethod = AdPaymentMethod.RAZORPAY },
                label = { Text("Razorpay") },
              )
            }
          }

          if (paymentMethod == AdPaymentMethod.UPI_MANUAL && quote.isValid && quote.estimatedTotalCost > 0) {
            val refOrder = "AD_${activeSeller.id.takeLast(4)}_${System.currentTimeMillis() % 10000}"
            val upiUri = buildUpiDeepLink(shopConfig.upiId, shopConfig.shopName, quote.estimatedTotalCost, refOrder)
            Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
              Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DeterministicQrMatrix(payload = upiUri, modifier = Modifier.size(72.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text("Pay ₹${quote.estimatedTotalCost.toInt()} to Store UPI", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                  Text(shopConfig.upiId, style = MaterialTheme.typography.bodySmall, color = brand.primary, fontWeight = FontWeight.Bold)
                  OutlinedButton(
                    onClick = { openExternalUrl(context, upiUri) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                  ) {
                    Text("Open UPI App", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }

          OutlinedTextField(
            value = transactionRef,
            onValueChange = { transactionRef = it },
            label = { Text(if (paymentMethod == AdPaymentMethod.RAZORPAY) "Razorpay Payment ID *" else "UPI UTR / Transaction Reference *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("seller_promo_utr_input"),
          )
          Text(
            "Security rule: Ads remain Pending Approval until Admin verifies the payment reference.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Button(
            onClick = {
              val prod = selectedProduct ?: return@Button
              val (ok, msg) =
                onSubmitPromotion(
                  prod,
                  budgetType,
                  enteredAmount,
                  enteredDays,
                  selectedPkg,
                  paymentMethod,
                  transactionRef,
                )
              submitFeedback = msg
              if (ok) {
                transactionRef = ""
                onShowMessage(msg)
              }
            },
            enabled = activeSeller.status == SellerStatus.ACTIVE && selectedProduct != null && quote.isValid && transactionRef.trim().length >= 6,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("seller_submit_promo_button"),
          ) {
            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Submit Promotion Request")
          }
          if (submitFeedback.isNotBlank()) {
            Text(submitFeedback, style = MaterialTheme.typography.bodySmall, color = brand.primary)
          }
        }
      }
    }

    // 5. Seller Campaigns History & Controls
    Text("My Promotion Campaigns (${sellerCampaigns.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (sellerCampaigns.isEmpty()) {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Text(
          "No promotions submitted yet. Select a product above to boost your visibility across Homepage, Categories & Search.",
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(14.dp),
        )
      }
    } else {
      val df = remember { SimpleDateFormat("dd MMM yy", Locale.getDefault()) }
      sellerCampaigns.forEach { camp ->
        val pay = paymentsById[camp.paymentId]
        val progress = if (camp.totalBudget > 0) (camp.amountSpent / camp.totalBudget).toFloat().coerceIn(0f, 1f) else 0f
        Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f)) {
                Text(camp.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (camp.packageName.isNotBlank()) {
                  Text("Package: ${camp.packageName}", style = MaterialTheme.typography.labelSmall, color = brand.primary)
                }
              }
              CampaignStatusPill(camp.status)
            }

            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
            Text(
              "Budget: ₹${camp.totalBudget.toInt()} • Spent: ₹${camp.amountSpent.toInt()} • Left: ₹${camp.remainingBudget.toInt()}",
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              "Impressions: ${camp.impressions} • Clicks: ${camp.clicks} • CTR: ${String.format(Locale.US, "%.1f%%", camp.ctrPercent)} • Orders: ${camp.attributedOrders}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (pay != null) {
              Text(
                "Payment: ${pay.status.label} • Ref: ${pay.transactionRef} • ${df.format(Date(camp.startDateMs))} – ${df.format(Date(camp.endDateMs))}",
                style = MaterialTheme.typography.labelSmall,
                color = if (pay.status == AdPaymentStatus.VERIFIED) SuccessGreen else Color(0xFFB45309),
              )
            }
            if (camp.adminNote.isNotBlank()) {
              Text("Admin Note: ${camp.adminNote}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (camp.status == AdCampaignStatus.ACTIVE || camp.status == AdCampaignStatus.SCHEDULED) {
                OutlinedButton(
                  onClick = {
                    if (onUpdateCampaignStatus(camp.id, AdCampaignStatus.PAUSED)) {
                      onShowMessage("Campaign paused.")
                    }
                  },
                  modifier = Modifier.height(36.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                  Text("Pause", style = MaterialTheme.typography.labelSmall)
                }
              }
              if (camp.status == AdCampaignStatus.PAUSED && camp.remainingBudget > 0) {
                Button(
                  onClick = {
                    if (onUpdateCampaignStatus(camp.id, AdCampaignStatus.ACTIVE)) {
                      onShowMessage("Campaign resumed!")
                    }
                  },
                  modifier = Modifier.height(36.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                  Text("Resume", style = MaterialTheme.typography.labelSmall)
                }
              }
              if (camp.status in setOf(AdCampaignStatus.PENDING_APPROVAL, AdCampaignStatus.SCHEDULED, AdCampaignStatus.ACTIVE, AdCampaignStatus.PAUSED)) {
                TextButton(
                  onClick = {
                    if (onUpdateCampaignStatus(camp.id, AdCampaignStatus.CANCELLED)) {
                      onShowMessage("Campaign cancelled.")
                    }
                  },
                  modifier = Modifier.height(36.dp),
                ) {
                  Text("Cancel", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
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
private fun PromoMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(color = Color(0xFFFAFAF9), shape = RoundedCornerShape(8.dp), modifier = modifier) {
    Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
  }
}

@Composable
fun CampaignStatusPill(status: AdCampaignStatus) {
  val (bg, fg) =
    when (status) {
      AdCampaignStatus.ACTIVE -> Color(0xFFDCFCE7) to Color(0xFF15803D)
      AdCampaignStatus.SCHEDULED -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8)
      AdCampaignStatus.PENDING_APPROVAL -> Color(0xFFFEF3C7) to Color(0xFFB45309)
      AdCampaignStatus.PAUSED -> Color(0xFFF1F5F9) to Color(0xFF475569)
      AdCampaignStatus.REJECTED, AdCampaignStatus.SUSPENDED, AdCampaignStatus.CANCELLED -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
      AdCampaignStatus.BUDGET_EXHAUSTED, AdCampaignStatus.COMPLETED -> Color(0xFFEDE9FE) to Color(0xFF6D28D9)
    }
  Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
    Text(
      status.label,
      color = fg,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}
