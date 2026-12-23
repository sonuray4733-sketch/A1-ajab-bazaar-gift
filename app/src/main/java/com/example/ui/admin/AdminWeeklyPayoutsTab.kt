package com.example.ui.admin

import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.*
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.SaveFeedbackState
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class PayoutSubView(val label: String) {
  WEEKLY_LEDGER("Weekly Ledger"),
  PAID_HISTORY("Payout History"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminWeeklyPayoutsTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  repository: StoreRepository,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.PAYMENTS_MANAGE) && activeAdmin.role != AdminRole.OWNER) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("Owner / Payments permission required to manage Weekly Payouts.")
    }
    return
  }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val brand = LocalStoreBrandColors.current

  var subView by remember { mutableStateOf(PayoutSubView.WEEKLY_LEDGER) }
  var weekFilter by remember { mutableStateOf(PayoutWeekFilter.THIS_WEEK) }
  val initialThisWeek = remember { WeeklyPayoutCalculator.mondayToSundayRange(0) }
  var customStartMs by remember { mutableStateOf(initialThisWeek.startMs) }
  var customEndMs by remember { mutableStateOf(initialThisWeek.endMs) }
  var showStartPicker by remember { mutableStateOf(false) }
  var showEndPicker by remember { mutableStateOf(false) }

  var showRulesDialog by remember { mutableStateOf(false) }
  var ledgerModalSeller by remember { mutableStateOf<SellerWeeklyPayoutSummary?>(null) }
  var markPaidTarget by remember { mutableStateOf<SellerWeeklyPayoutSummary?>(null) }
  var receiptRecord by remember { mutableStateOf<PayoutHistoryRecord?>(null) }
  var feedbackState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  val activeRange = remember(weekFilter, customStartMs, customEndMs) {
    WeeklyPayoutCalculator.resolveDateRange(
      filter = weekFilter,
      customStartMs = customStartMs,
      customEndMs = customEndMs,
    )
  }

  val report = remember(database.orders, database.sellers, database.payoutRules, activeRange) {
    WeeklyPayoutCalculator.computeWeeklyReport(
      orders = database.orders,
      sellers = database.sellers,
      rules = database.payoutRules,
      range = activeRange,
    )
  }

  val canWrite = repository.isAdminOrOwnerSignedIn

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize().testTag("admin_weekly_payouts_screen"),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InlineSaveFeedbackBanner(state = feedbackState, onDismiss = { feedbackState = SaveFeedbackState.Idle })

        // Header + Rules Button
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Weekly Seller Payouts",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.ExtraBold,
            )
            Text(
              "Automated Mon–Sun ledger • Zero manual math",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = { showRulesDialog = true },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("payout_rules_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Rounded.Tune, contentDescription = "Payout Rules", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Rules", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
          }
        }

        // Sub-view Switcher (Weekly Ledger vs Payout History)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          PayoutSubView.entries.forEach { view ->
            val labelText =
              if (view == PayoutSubView.PAID_HISTORY) "${view.label} (${database.payoutHistory.size})"
              else view.label
            FilterChip(
              selected = subView == view,
              onClick = { subView = view },
              label = { Text(labelText, style = MaterialTheme.typography.labelMedium) },
              modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
            )
          }
        }
      }
    }

    if (subView == PayoutSubView.WEEKLY_LEDGER) {
      // Week Selector & Custom Range
      item {
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              PayoutWeekFilter.entries.forEach { wf ->
                FilterChip(
                  selected = weekFilter == wf,
                  onClick = { weekFilter = wf },
                  label = { Text(wf.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                  modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("payout_week_${wf.name.lowercase()}"),
                )
              }
            }

            if (weekFilter == PayoutWeekFilter.CUSTOM_RANGE) {
              val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                  onClick = { showStartPicker = true },
                  modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                ) {
                  Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("From: ${df.format(Date(customStartMs))}", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                  onClick = { showEndPicker = true },
                  modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                ) {
                  Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("To: ${df.format(Date(customEndMs))}", style = MaterialTheme.typography.labelSmall)
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                "Window: ${activeRange.label}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = brand.primary,
              )
              Text(
                "Comm ${formatPct(report.rules.defaultCommissionPercent)} • RTO ₹${report.rules.defaultRtoCharge.toInt()} (${report.rules.rtoSplitMode.label}) • ${report.rules.holdDaysAfterDelivery}d Hold",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF475569),
              )
            }
          }
        }
      }

      // Top 4 KPI Summary Cards
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PayoutKpiCard(
              title = "Gross Delivered Sales",
              amountText = formatPayoutInr(report.totalGrossDeliveredSales),
              subtitle = "${report.sellerSummaries.sumOf { it.deliveredOrderCount }} unpaid delivered",
              accentColor = Color(0xFF0F172A),
              containerColor = Color.White,
              modifier = Modifier.weight(1f),
            )
            PayoutKpiCard(
              title = "Platform Commission",
              amountText = formatPayoutInr(report.totalPlatformCommission),
              subtitle = "Earned platform fee",
              accentColor = Color(0xFF1D4ED8),
              containerColor = Color(0xFFEFF6FF),
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PayoutKpiCard(
              title = "RTO Charges Recovered",
              amountText = formatPayoutInr(report.totalRtoChargesRecovered),
              subtitle = "${report.sellerSummaries.sumOf { it.rtoOrderCount }} RTO returns (${report.rules.rtoSplitMode.label})",
              accentColor = Color(0xFFDC2626),
              containerColor = Color(0xFFFEF2F2),
              modifier = Modifier.weight(1f),
            )
            PayoutKpiCard(
              title = "Net Payable to Sellers",
              amountText = formatSignedPayoutInr(report.totalNetPayableToSellers),
              subtitle = "${report.sellerSummaries.size} seller(s) in queue",
              accentColor = if (report.totalNetPayableToSellers >= 0.0) SuccessGreen else Color(0xFFD97706),
              containerColor = if (report.totalNetPayableToSellers >= 0.0) Color(0xFFF0FDF4) else Color(0xFFFFFBEB),
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Seller Payout Table (Scrollable Responsive Ledger)
      if (report.sellerSummaries.isEmpty()) {
        item {
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(34.dp))
              Text("No Unpaid Seller Orders in This Week", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text(
                "Orders marked Delivered or RTO Received with Unpaid payout status during ${activeRange.label} appear here automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      } else {
        item {
          val hScroll = rememberScrollState()
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Seller Payout Table (${report.sellerSummaries.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Swipe table →", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
              }
              HorizontalDivider(color = Color(0xFFE2E8F0))
              Column(modifier = Modifier.horizontalScroll(hScroll)) {
                // Header Row
                Row(
                  modifier = Modifier.background(Color(0xFFF1F5F9)).padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text("Seller", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(150.dp))
                  Text("Delivered & Gross", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(110.dp))
                  Text("Commission", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                  Text("RTO Ded.", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                  Text("Net Payable", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(120.dp))
                  Text("Actions", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(240.dp))
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                report.sellerSummaries.forEachIndexed { idx, row ->
                  Row(
                    modifier = Modifier
                      .background(if (idx % 2 == 0) Color.White else Color(0xFFFAFAFA))
                      .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.width(150.dp)) {
                      Text(row.shopName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("ID: ${row.sellerId}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                      if (row.holdOrderCount > 0) {
                        Text(
                          "${row.holdOrderCount} in ${report.rules.holdDaysAfterDelivery}d hold",
                          style = MaterialTheme.typography.labelSmall,
                          color = Color(0xFFB45309),
                        )
                      }
                    }

                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(110.dp)) {
                      Text(
                        formatPayoutInr(row.grossDeliveredSales),
                        style = PriceTypography.ledgerAmount,
                        color = Color(0xFF0F172A),
                      )
                      Text("${row.deliveredOrderCount} orders", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                    }

                    Text(
                      if (row.totalCommission > 0.0) "-${formatPayoutInr(row.totalCommission)}" else "₹0",
                      style = PriceTypography.ledgerAmount,
                      color = Color(0xFFDC2626),
                      textAlign = TextAlign.End,
                      modifier = Modifier.width(96.dp),
                    )

                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(96.dp)) {
                      Text(
                        if (row.totalRtoDeduction > 0.0) "-${formatPayoutInr(row.totalRtoDeduction)}" else "₹0",
                        style = PriceTypography.ledgerAmount,
                        color = if (row.totalRtoDeduction > 0.0) Color(0xFFDC2626) else Color(0xFF64748B),
                      )
                      if (row.rtoOrderCount > 0) {
                        Text("${row.rtoOrderCount} RTO", style = MaterialTheme.typography.labelSmall, color = Color(0xFFDC2626))
                      }
                    }

                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(120.dp)) {
                      Text(
                        formatSignedPayoutInr(row.netPayable),
                        style = PriceTypography.ledgerTotal,
                        color = if (row.netPayable >= 0.0) SuccessGreen else Color(0xFFDC2626),
                      )
                      if (row.isNegativeCarryForward) {
                        Text("Carry Forward", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB45309), fontWeight = FontWeight.Bold)
                      }
                    }

                    Row(
                      modifier = Modifier.width(240.dp).padding(start = 10.dp),
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      OutlinedButton(
                        onClick = { ledgerModalSeller = row },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("view_ledger_${row.sellerId}"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      ) {
                        Text("View Ledger", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                      }
                      Button(
                        onClick = { markPaidTarget = row },
                        enabled = canWrite && row.unpaidOrderIds.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("mark_paid_${row.sellerId}"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      ) {
                        Text("Mark Paid", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                  if (idx < report.sellerSummaries.lastIndex) {
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                  }
                }
              }
            }
          }
        }
      }
    } else {
      // Paid History Log
      if (database.payoutHistory.isEmpty()) {
        item {
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              "No completed payout settlements recorded yet. Once you mark a seller's weekly payout as Paid, the immutable audit record and printable receipt appear here.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      } else {
        items(database.payoutHistory, key = { it.id }) { hist ->
          val paidDate = remember(hist.paidAt) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(hist.paidAt))
          }
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(hist.sellerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  Text("${hist.weekLabel} • $paidDate", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                }
                Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(6.dp)) {
                  Text(
                    "PAID ✓",
                    color = SuccessGreen,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                  "Gross: ${formatPayoutInr(hist.grossSales)} • Comm: -${formatPayoutInr(hist.commissionDeducted)} • RTO: -${formatPayoutInr(hist.rtoDeducted)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF475569),
                  modifier = Modifier.weight(1f),
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    "Net Settled: ${formatSignedPayoutInr(hist.netPaidAmount)}",
                    style = PriceTypography.ledgerTotal,
                    color = if (hist.netPaidAmount >= 0.0) SuccessGreen else Color(0xFFDC2626),
                  )
                  Text(
                    "UTR/Txn: ${hist.transactionId} • UPI: ${hist.upiId.ifBlank { "-" }} • ${hist.orderIds.size} order(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF0F766E),
                  )
                }
                OutlinedButton(
                  onClick = { receiptRecord = hist },
                  modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                  Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Receipt", style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showStartPicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = customStartMs)
    DatePickerDialog(
      onDismissRequest = { showStartPicker = false },
      confirmButton = {
        Button(
          onClick = {
            pickerState.selectedDateMillis?.let { customStartMs = it }
            showStartPicker = false
          },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) { Text("Set Start Date") }
      },
      dismissButton = {
        TextButton(onClick = { showStartPicker = false }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Text("Cancel")
        }
      },
    ) { DatePicker(state = pickerState) }
  }

  if (showEndPicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = customEndMs)
    DatePickerDialog(
      onDismissRequest = { showEndPicker = false },
      confirmButton = {
        Button(
          onClick = {
            pickerState.selectedDateMillis?.let { customEndMs = it }
            showEndPicker = false
          },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) { Text("Set End Date") }
      },
      dismissButton = {
        TextButton(onClick = { showEndPicker = false }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Text("Cancel")
        }
      },
    ) { DatePicker(state = pickerState) }
  }

  if (showRulesDialog) {
    PayoutRulesEditorDialog(
      initial = database.payoutRules,
      onSave = { nextRules ->
        scope.launch {
          val (ok, msg) = repository.savePayoutRulesWithConfirmation(nextRules)
          feedbackState = if (ok) SaveFeedbackState.Success(msg) else SaveFeedbackState.Error(msg)
          onShowMessage(msg)
          if (ok) showRulesDialog = false
        }
      },
      onDismiss = { showRulesDialog = false },
    )
  }

  if (ledgerModalSeller != null) {
    SellerLedgerDetailsDialog(
      summary = ledgerModalSeller!!,
      dateRange = activeRange,
      rules = report.rules,
      onDismiss = { ledgerModalSeller = null },
    )
  }

  if (markPaidTarget != null) {
    MarkSellerPaidConfirmationDialog(
      summary = markPaidTarget!!,
      dateRange = activeRange,
      onConfirm = { upiInput, txnInput ->
        val target = markPaidTarget!!
        scope.launch {
          val (res, msg) = repository.markSellerOrdersPaidWithConfirmation(
            summary = target,
            dateRange = activeRange,
            rules = report.rules,
            upiId = upiInput,
            transactionId = txnInput,
            paidBy = activeAdmin.displayName,
          )
          if (res.isSuccess) {
            markPaidTarget = null
            feedbackState = SaveFeedbackState.Success(msg)
            onShowMessage(msg)
            receiptRecord = res.getOrNull()
          } else {
            feedbackState = SaveFeedbackState.Error(msg)
            onShowMessage(msg)
          }
        }
      },
      onDismiss = { markPaidTarget = null },
    )
  }

  if (receiptRecord != null) {
    PayoutReceiptViewerDialog(
      record = receiptRecord!!,
      shopConfig = database.shopConfig,
      onPrintPdf = { printPayoutReceiptPdf(context, receiptRecord!!, database.shopConfig) },
      onShareText = { sharePayoutReceiptText(context, receiptRecord!!, database.shopConfig) },
      onDismiss = { receiptRecord = null },
    )
  }
}

@Composable
private fun PayoutKpiCard(
  title: String,
  amountText: String,
  subtitle: String,
  accentColor: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.22f)),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(title, style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(amountText, style = PriceTypography.kpiFigure, color = accentColor, maxLines = 1)
      Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun PayoutRulesEditorDialog(
  initial: PayoutRulesConfig,
  onSave: (PayoutRulesConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  var commInput by remember(initial) { mutableStateOf(formatDecimalInput(initial.defaultCommissionPercent)) }
  var rtoInput by remember(initial) { mutableStateOf(formatDecimalInput(initial.defaultRtoCharge)) }
  var holdDaysInput by remember(initial) { mutableStateOf(initial.holdDaysAfterDelivery.toString()) }
  var splitMode by remember(initial) { mutableStateOf(initial.rtoSplitMode) }
  var saving by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Payout & RTO Rules (settings/payout_rules)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
          OutlinedTextField(
            value = commInput,
            onValueChange = { commInput = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
            label = { Text("Default Platform Commission (%)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        item {
          OutlinedTextField(
            value = rtoInput,
            onValueChange = { rtoInput = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
            label = { Text("Default RTO Charge (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        item {
          OutlinedTextField(
            value = holdDaysInput,
            onValueChange = { holdDaysInput = it.filter(Char::isDigit).take(2) },
            label = { Text("Hold Days After Delivery (Eligibility)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        item {
          Text("RTO Split Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
          Spacer(Modifier.height(4.dp))
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RtoSplitMode.entries.forEach { mode ->
              Surface(
                color = if (splitMode == mode) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (splitMode == mode) Color(0xFF2563EB) else Color(0xFFE2E8F0)),
                onClick = { splitMode = mode },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  RadioButton(selected = splitMode == mode, onClick = null)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(mode.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(mode.description, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !saving,
        onClick = {
          saving = true
          onSave(
            PayoutRulesConfig(
              defaultCommissionPercent = (commInput.toDoubleOrNull() ?: initial.defaultCommissionPercent).coerceIn(0.0, 50.0),
              defaultRtoCharge = (rtoInput.toDoubleOrNull() ?: initial.defaultRtoCharge).coerceAtLeast(0.0),
              rtoSplitMode = splitMode,
              holdDaysAfterDelivery = (holdDaysInput.toIntOrNull() ?: initial.holdDaysAfterDelivery).coerceIn(0, 30),
              updatedAt = System.currentTimeMillis(),
            )
          )
        },
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
      ) { Text("Save Rules Live") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Cancel") }
    },
  )
}

@Composable
private fun SellerLedgerDetailsDialog(
  summary: SellerWeeklyPayoutSummary,
  dateRange: PayoutDateRange,
  rules: PayoutRulesConfig,
  onDismiss: () -> Unit,
) {
  val df = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text("${summary.shopName} • Order Ledger", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("${dateRange.label} • ${summary.orderLines.size} order(s)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
      }
    },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(summary.orderLines, key = { it.orderId }) { line ->
          val isRto = line.status == OrderStatus.RTO_RECEIVED
          Surface(
            color = if (isRto) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (isRto) Color(0xFFFECACA) else Color(0xFFE2E8F0)),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${line.orderId} • ${line.paymentMode}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Surface(
                  color = if (isRto) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                  shape = RoundedCornerShape(4.dp),
                ) {
                  Text(
                    line.status.label,
                    color = if (isRto) Color(0xFFDC2626) else SuccessGreen,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
              Text("${line.customerName} • ${df.format(Date(line.effectiveTimestampMs))}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
              if (isRto) {
                val rtoMsg =
                  if (line.rtoWaivedByGrace) "RTO Charge: ₹0 (Waived by 1-Free Grace Rule)"
                  else "RTO Charge: -${formatPayoutInr(line.appliedRtoDeduction)} (Base ₹${line.rawRtoCharge.toInt()} • ${rules.rtoSplitMode.label})"
                Text(rtoMsg, style = PriceTypography.ledgerAmount, color = Color(0xFFDC2626))
              } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Sale: ${formatPayoutInr(line.sellerOrderAmount)}", style = PriceTypography.ledgerAmount)
                  Text("Fee (${formatPct(line.platformFeePercent)}): -${formatPayoutInr(line.commissionAmount)}", style = PriceTypography.ledgerAmount, color = Color(0xFFDC2626))
                }
                Text(
                  if (line.isEligibleByHoldPeriod) "Eligible for payout (${rules.holdDaysAfterDelivery}d hold cleared)"
                  else "In ${rules.holdDaysAfterDelivery}d post-delivery hold (releases ${SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(line.holdReleaseTimestampMs))})",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (line.isEligibleByHoldPeriod) SuccessGreen else Color(0xFFB45309),
                )
              }
            }
          }
        }
        item {
          Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFBBF7D0))) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text("Gross Delivered: ${formatPayoutInr(summary.grossDeliveredSales)}", style = PriceTypography.ledgerAmount)
              Text("Total Commission: -${formatPayoutInr(summary.totalCommission)}", style = PriceTypography.ledgerAmount, color = Color(0xFFDC2626))
              Text("Total RTO Deduction: -${formatPayoutInr(summary.totalRtoDeduction)}", style = PriceTypography.ledgerAmount, color = Color(0xFFDC2626))
              HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
              Text(
                "Net Payable: ${formatSignedPayoutInr(summary.netPayable)}",
                style = PriceTypography.ledgerTotal,
                color = if (summary.netPayable >= 0.0) SuccessGreen else Color(0xFFDC2626),
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Close") }
    },
  )
}

@Composable
private fun MarkSellerPaidConfirmationDialog(
  summary: SellerWeeklyPayoutSummary,
  dateRange: PayoutDateRange,
  onConfirm: (upiId: String, transactionId: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var upiId by remember(summary) { mutableStateOf(summary.upiId) }
  var txnId by remember(summary) { mutableStateOf("") }
  var errorMsg by remember { mutableStateOf("") }
  var submitting by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Confirm Weekly Payout", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${summary.shopName} • ${dateRange.label}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
          Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Delivered (${summary.deliveredOrderCount}): ${formatPayoutInr(summary.grossDeliveredSales)}", style = PriceTypography.ledgerAmount)
            Text("Commission: -${formatPayoutInr(summary.totalCommission)}", style = PriceTypography.ledgerAmount, color = Color(0xFFDC2626))
            Text("RTO Deduction (${summary.rtoOrderCount}): -${formatPayoutInr(summary.totalRtoDeduction)}", style = PriceTypography.ledgerAmount, color = Color(0xFFDC2626))
            Text(
              "Net Payable: ${formatSignedPayoutInr(summary.netPayable)}",
              style = PriceTypography.ledgerTotal,
              color = if (summary.netPayable >= 0.0) SuccessGreen else Color(0xFFDC2626),
            )
            if (summary.isNegativeCarryForward) {
              Text(
                "Note: Net payable is negative (RTO exceeded sales). Settling records the carry-forward adjustment and marks these ${summary.unpaidOrderIds.size} order(s) settled.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB45309),
              )
            }
          }
        }
        OutlinedTextField(
          value = upiId,
          onValueChange = { upiId = it },
          label = { Text("Seller UPI ID") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = txnId,
          onValueChange = { txnId = it; errorMsg = "" },
          label = { Text("Bank Transaction ID / UTR *") },
          placeholder = { Text("e.g., UTR435289104521") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("payout_utr_input"),
        )
        if (errorMsg.isNotBlank()) {
          Text(errorMsg, style = MaterialTheme.typography.labelSmall, color = Color(0xFFDC2626))
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !submitting,
        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
        onClick = {
          if (txnId.trim().isBlank()) {
            errorMsg = "Transaction ID / UTR is required."
            return@Button
          }
          submitting = true
          onConfirm(upiId.trim(), txnId.trim())
        },
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("confirm_mark_paid_button"),
      ) { Text(if (submitting) "Syncing..." else "Confirm & Mark Paid") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Cancel") }
    },
  )
}

@Composable
private fun PayoutReceiptViewerDialog(
  record: PayoutHistoryRecord,
  shopConfig: ShopConfig,
  onPrintPdf: () -> Unit,
  onShareText: () -> Unit,
  onDismiss: () -> Unit,
) {
  val df = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Verified, contentDescription = null, tint = SuccessGreen)
        Text("Payout Receipt", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
      }
    },
    text = {
      Surface(color = Color(0xFFFAFAF9), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFD6D3D1))) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(shopConfig.shopName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
          Text("Receipt ID: ${record.id}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
          Text("Paid On: ${df.format(Date(record.paidAt))}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
          HorizontalDivider()
          Text("Seller: ${record.sellerName} (${record.sellerId})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
          Text("Cycle: ${record.weekLabel}", style = MaterialTheme.typography.labelSmall)
          Text("UPI ID: ${record.upiId.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall)
          Text("UTR / Txn Ref: ${record.transactionId}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
          HorizontalDivider()
          ReceiptRow("Delivered (${record.deliveredCount} orders)", formatPayoutInr(record.grossSales), Color(0xFF0F172A))
          ReceiptRow("Platform Commission", "-${formatPayoutInr(record.commissionDeducted)}", Color(0xFFDC2626))
          ReceiptRow("RTO Charges (${record.rtoCount})", "-${formatPayoutInr(record.rtoDeducted)}", Color(0xFFDC2626))
          HorizontalDivider()
          ReceiptRow(
            "NET PAID AMOUNT",
            formatSignedPayoutInr(record.netPaidAmount),
            if (record.netPaidAmount >= 0.0) SuccessGreen else Color(0xFFDC2626),
            bold = true,
          )
          if (record.orderIds.isNotEmpty()) {
            Text(
              "Settled Orders (${record.orderIds.size}): ${record.orderIds.joinToString(", ")}",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF64748B),
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onShareText, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Share")
        }
        Button(onClick = onPrintPdf, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Print / PDF")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Close") }
    },
  )
}

@Composable
private fun ReceiptRow(label: String, value: String, color: Color, bold: Boolean = false) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = if (bold) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal)
    Text(value, style = if (bold) PriceTypography.ledgerTotal else PriceTypography.ledgerAmount, color = color)
  }
}

private fun formatPayoutInr(amount: Double): String {
  val fmt = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
    minimumFractionDigits = if (abs(amount - amount.toLong()) < 0.005) 0 else 2
    maximumFractionDigits = 2
  }
  return "₹${fmt.format(abs(amount))}"
}

internal fun formatSignedPayoutInr(amount: Double): String {
  val prefix = if (amount < -0.004) "-" else ""
  return "$prefix${formatPayoutInr(abs(amount))}"
}

private fun formatPct(pct: Double): String =
  if (abs(pct - pct.toInt()) < 0.01) "${pct.toInt()}%" else String.format(Locale.US, "%.1f%%", pct)

private fun formatDecimalInput(value: Double): String =
  if (abs(value - value.toInt()) < 0.01) value.toInt().toString() else String.format(Locale.US, "%.2f", value)

private fun sharePayoutReceiptText(context: Context, record: PayoutHistoryRecord, shopConfig: ShopConfig) {
  val df = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
  val text = buildString {
    appendLine("${shopConfig.shopName} — SELLER PAYOUT RECEIPT")
    appendLine("Receipt ID: ${record.id}")
    appendLine("Paid On: ${df.format(Date(record.paidAt))}")
    appendLine("Seller: ${record.sellerName} (${record.sellerId})")
    appendLine("Week Window: ${record.weekLabel}")
    appendLine("UPI ID: ${record.upiId.ifBlank { "-" }}")
    appendLine("UTR / Txn ID: ${record.transactionId}")
    appendLine("-----------------------------------")
    appendLine("Delivered Orders (${record.deliveredCount}): ${formatPayoutInr(record.grossSales)}")
    appendLine("Platform Commission: -${formatPayoutInr(record.commissionDeducted)}")
    appendLine("RTO Deductions (${record.rtoCount}): -${formatPayoutInr(record.rtoDeducted)}")
    appendLine("NET PAID AMOUNT: ${formatSignedPayoutInr(record.netPaidAmount)}")
    appendLine("-----------------------------------")
    appendLine("Order IDs: ${record.orderIds.joinToString(", ")}")
  }
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, "Payout Receipt ${record.sellerName} (${record.weekLabel})")
    putExtra(Intent.EXTRA_TEXT, text)
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  runCatching { context.startActivity(Intent.createChooser(intent, "Share Payout Receipt")) }
}

private fun printPayoutReceiptPdf(context: Context, record: PayoutHistoryRecord, shopConfig: ShopConfig) {
  val df = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
  val esc = { s: String -> TextUtils.htmlEncode(s) }
  val html = """
    <!doctype html>
    <html>
    <head>
      <meta charset="utf-8" />
      <style>
        body { font-family: sans-serif; color: #0f172a; padding: 24px; }
        .card { border: 1px solid #cbd5e1; border-radius: 12px; padding: 20px; max-width: 640px; margin: auto; }
        .hdr { display: flex; justify-content: space-between; border-bottom: 2px solid #0f172a; padding-bottom: 12px; margin-bottom: 16px; }
        .badge { background: #dcfce7; color: #15803d; padding: 4px 10px; border-radius: 6px; font-weight: bold; font-size: 12px; }
        table { width: 100%; border-collapse: collapse; margin-top: 14px; }
        td { padding: 8px 4px; border-bottom: 1px solid #e2e8f0; font-size: 14px; }
        .num { text-align: right; font-variant-numeric: tabular-nums; }
        .neg { color: #dc2626; }
        .total { font-weight: bold; font-size: 16px; color: #15803d; border-top: 2px solid #0f172a; }
      </style>
    </head>
    <body>
      <div class="card">
        <div class="hdr">
          <div>
            <h2 style="margin:0;">${esc(shopConfig.shopName)}</h2>
            <div style="font-size:12px;color:#475569;">Seller Weekly Payout Receipt • ${esc(record.id)}</div>
          </div>
          <div class="badge">PAID</div>
        </div>
        <div style="font-size:13px;line-height:1.6;">
          <strong>Seller:</strong> ${esc(record.sellerName)} (${esc(record.sellerId)})<br/>
          <strong>Week Window:</strong> ${esc(record.weekLabel)}<br/>
          <strong>Paid At:</strong> ${esc(df.format(Date(record.paidAt)))}<br/>
          <strong>UPI ID:</strong> ${esc(record.upiId.ifBlank { "-" })}<br/>
          <strong>Transaction / UTR ID:</strong> ${esc(record.transactionId)}
        </div>
        <table>
          <tr><td>Delivered Sales (${record.deliveredCount} orders)</td><td class="num">${esc(formatPayoutInr(record.grossSales))}</td></tr>
          <tr><td>Platform Commission Deducted</td><td class="num neg">-${esc(formatPayoutInr(record.commissionDeducted))}</td></tr>
          <tr><td>RTO Return Charges (${record.rtoCount} orders)</td><td class="num neg">-${esc(formatPayoutInr(record.rtoDeducted))}</td></tr>
          <tr class="total"><td>NET PAID TO SELLER</td><td class="num">${esc(formatSignedPayoutInr(record.netPaidAmount))}</td></tr>
        </table>
        <p style="font-size:11px;color:#64748b;margin-top:14px;">
          Settled Orders (${record.orderIds.size}): ${esc(record.orderIds.joinToString(", "))}
        </p>
      </div>
    </body>
    </html>
  """.trimIndent()

  val webView = WebView(context)
  webView.webViewClient = object : WebViewClient() {
    override fun onPageFinished(view: WebView?, url: String?) {
      val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
      val adapter = webView.createPrintDocumentAdapter("PayoutReceipt_${record.sellerId}_${record.id}")
      printManager.print("PayoutReceipt_${record.id}", adapter, PrintAttributes.Builder().build())
    }
  }
  webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
}
