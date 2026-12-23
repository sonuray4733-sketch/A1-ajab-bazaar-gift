package com.example.data.repository

import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.PayoutHistoryRecord
import com.example.data.model.PayoutRulesConfig
import com.example.data.model.PayoutStatus
import com.example.data.model.RtoSplitMode
import com.example.data.model.SellerAccount
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.round

enum class PayoutWeekFilter(val label: String) {
  THIS_WEEK("This Week"),
  LAST_WEEK("Last Week"),
  CUSTOM_RANGE("Custom Range"),
}

data class PayoutDateRange(
  val startMs: Long,
  val endMs: Long,
  val label: String,
)

data class SellerOrderLedgerLine(
  val orderId: String,
  val customerName: String,
  val status: OrderStatus,
  val paymentMode: String,
  val payoutStatus: PayoutStatus,
  val effectiveTimestampMs: Long,
  val deliveredAtMs: Long,
  val isEligibleByHoldPeriod: Boolean,
  val holdReleaseTimestampMs: Long,
  val sellerOrderAmount: Double,
  val platformFeePercent: Double,
  val commissionAmount: Double,
  val rawRtoCharge: Double,
  val appliedRtoDeduction: Double,
  val rtoWaivedByGrace: Boolean = false,
  val netImpact: Double,
)

data class SellerWeeklyPayoutSummary(
  val sellerId: String,
  val sellerName: String,
  val shopName: String,
  val upiId: String,
  val commissionPercent: Double,
  val deliveredOrderCount: Int,
  val rtoOrderCount: Int,
  val grossDeliveredSales: Double,
  val totalCommission: Double,
  val totalRtoDeduction: Double,
  val netPayable: Double,
  val isNegativeCarryForward: Boolean,
  val eligibleOrderCount: Int,
  val holdOrderCount: Int,
  val orderLines: List<SellerOrderLedgerLine>,
  val unpaidOrderIds: List<String>,
)

data class WeeklyPayoutReport(
  val dateRange: PayoutDateRange,
  val rules: PayoutRulesConfig,
  val totalGrossDeliveredSales: Double,
  val totalPlatformCommission: Double,
  val totalRtoChargesRecovered: Double,
  val totalNetPayableToSellers: Double,
  val sellerSummaries: List<SellerWeeklyPayoutSummary>,
)

data class SellerEarningsSnapshot(
  val currentWeekRange: PayoutDateRange,
  val currentWeekSummary: SellerWeeklyPayoutSummary,
  val allTimeUnpaidSummary: SellerWeeklyPayoutSummary,
  val lastPaidRecord: PayoutHistoryRecord?,
  val recentPaidRecords: List<PayoutHistoryRecord>,
  val rules: PayoutRulesConfig,
)

object WeeklyPayoutCalculator {
  private const val DAY_MS = 86_400_000L

  fun mondayToSundayRange(
    weekOffsetFromCurrent: Int = 0,
    referenceNowMs: Long = System.currentTimeMillis(),
  ): PayoutDateRange {
    val cal = Calendar.getInstance().apply {
      timeInMillis = referenceNowMs
      firstDayOfWeek = Calendar.MONDAY
      set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      if (weekOffsetFromCurrent != 0) {
        add(Calendar.WEEK_OF_YEAR, weekOffsetFromCurrent)
      }
    }
    val startMs = cal.timeInMillis
    val endCal = (cal.clone() as Calendar).apply {
      add(Calendar.DAY_OF_YEAR, 6)
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    val endMs = endCal.timeInMillis
    return PayoutDateRange(
      startMs = startMs,
      endMs = endMs,
      label = formatRangeLabel(startMs, endMs),
    )
  }

  fun customRange(startMs: Long, endMs: Long): PayoutDateRange {
    val minStart = minOf(startMs, endMs)
    val maxEnd = maxOf(startMs, endMs)
    val startCal = Calendar.getInstance().apply {
      timeInMillis = minStart
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val endCal = Calendar.getInstance().apply {
      timeInMillis = maxEnd
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    return PayoutDateRange(
      startMs = startCal.timeInMillis,
      endMs = endCal.timeInMillis,
      label = formatRangeLabel(startCal.timeInMillis, endCal.timeInMillis),
    )
  }

  fun resolveDateRange(
    filter: PayoutWeekFilter,
    customStartMs: Long? = null,
    customEndMs: Long? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): PayoutDateRange =
    when (filter) {
      PayoutWeekFilter.THIS_WEEK -> mondayToSundayRange(0, nowMs)
      PayoutWeekFilter.LAST_WEEK -> mondayToSundayRange(-1, nowMs)
      PayoutWeekFilter.CUSTOM_RANGE -> {
        val fallback = mondayToSundayRange(0, nowMs)
        customRange(customStartMs ?: fallback.startMs, customEndMs ?: fallback.endMs)
      }
    }

  fun formatRangeLabel(startMs: Long, endMs: Long): String {
    val df = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    val shortDf = SimpleDateFormat("dd MMM", Locale.getDefault())
    val sameYear =
      Calendar.getInstance().apply { timeInMillis = startMs }.get(Calendar.YEAR) ==
        Calendar.getInstance().apply { timeInMillis = endMs }.get(Calendar.YEAR)
    val startStr = if (sameYear) shortDf.format(Date(startMs)) else df.format(Date(startMs))
    return "$startStr – ${df.format(Date(endMs))}"
  }

  fun computeWeeklyReport(
    orders: List<Order>,
    sellers: List<SellerAccount>,
    rules: PayoutRulesConfig,
    range: PayoutDateRange,
    nowMs: Long = System.currentTimeMillis(),
    includeZeroActivitySellers: Boolean = false,
  ): WeeklyPayoutReport {
    val sellerById = LinkedHashMap<String, SellerAccount>()
    sellers.forEach { sellerById[it.id] = it }

    // Also include sellers referenced on orders even if missing from sellers list
    val referencedSellerNames = LinkedHashMap<String, String>()
    orders.forEach { o ->
      o.items.forEach { item ->
        val sid = item.sellerId.trim()
        if (sid.isNotBlank() && sid != "owner") {
          referencedSellerNames.putIfAbsent(sid, item.sellerName.ifBlank { sid })
        }
      }
    }

    val allSellerIds = (sellerById.keys + referencedSellerNames.keys).distinct()
    val summaries = allSellerIds.mapNotNull { sid ->
      val seller = sellerById[sid]
      val summary = computeSellerSummaryForRange(
        sellerId = sid,
        sellerName = seller?.ownerName?.ifBlank { seller.shopName } ?: referencedSellerNames[sid].orEmpty(),
        shopName = seller?.shopName?.ifBlank { seller.ownerName } ?: referencedSellerNames[sid].orEmpty(),
        upiId = seller?.upiId.orEmpty(),
        sellerCommissionPercent = seller?.commissionPercent,
        orders = orders,
        rules = rules,
        range = range,
        nowMs = nowMs,
      )
      val hasActivity = summary.deliveredOrderCount > 0 || summary.rtoOrderCount > 0 || summary.orderLines.isNotEmpty()
      if (hasActivity || includeZeroActivitySellers) summary else null
    }.sortedWith(
      compareByDescending<SellerWeeklyPayoutSummary> { it.netPayable }
        .thenByDescending { it.grossDeliveredSales }
        .thenBy { it.shopName.lowercase() }
    )

    val totalGross = round2(summaries.sumOf { it.grossDeliveredSales })
    val totalComm = round2(summaries.sumOf { it.totalCommission })
    val totalRto = round2(summaries.sumOf { it.totalRtoDeduction })
    val totalNet = round2(summaries.sumOf { it.netPayable })

    return WeeklyPayoutReport(
      dateRange = range,
      rules = rules,
      totalGrossDeliveredSales = totalGross,
      totalPlatformCommission = totalComm,
      totalRtoChargesRecovered = totalRto,
      totalNetPayableToSellers = totalNet,
      sellerSummaries = summaries,
    )
  }

  fun computeSellerSummaryForRange(
    sellerId: String,
    sellerName: String,
    shopName: String,
    upiId: String,
    sellerCommissionPercent: Double?,
    orders: List<Order>,
    rules: PayoutRulesConfig,
    range: PayoutDateRange?,
    nowMs: Long = System.currentTimeMillis(),
  ): SellerWeeklyPayoutSummary {
    val defaultComm = (sellerCommissionPercent ?: rules.defaultCommissionPercent).coerceIn(0.0, 50.0)
    val holdMs = rules.holdDaysAfterDelivery.coerceAtLeast(0).toLong() * DAY_MS

    val candidateOrders = orders.filter { o ->
      if (o.payoutStatus != PayoutStatus.UNPAID) return@filter false
      if (o.status != OrderStatus.DELIVERED && o.status != OrderStatus.RTO_RECEIVED) return@filter false
      val sellerSubtotal = sellerAmountInOrder(o, sellerId)
      if (sellerSubtotal <= 0.0 && o.status == OrderStatus.DELIVERED) return@filter false
      val hasSellerItem = o.items.any { it.sellerId == sellerId }
      if (!hasSellerItem) return@filter false
      if (range != null) {
        val ts = effectiveOrderTimestamp(o)
        ts in range.startMs..range.endMs
      } else true
    }.sortedBy { effectiveOrderTimestamp(it) }

    var rtoIndex = 0
    val lines = ArrayList<SellerOrderLedgerLine>(candidateOrders.size)
    var grossSales = 0.0
    var totalCommission = 0.0
    var totalRto = 0.0
    var deliveredCount = 0
    var rtoCount = 0
    var eligibleCount = 0
    var holdCount = 0
    val unpaidIds = ArrayList<String>(candidateOrders.size)

    candidateOrders.forEach { o ->
      val sellerAmount = round2(sellerAmountInOrder(o, sellerId))
      val effTs = effectiveOrderTimestamp(o)
      val delivTs = if (o.deliveredAt > 0L) o.deliveredAt else o.createdAt
      val holdReleaseMs = delivTs + holdMs
      val eligible = holdMs == 0L || nowMs >= holdReleaseMs

      if (o.status == OrderStatus.DELIVERED) {
        val feePct = (o.platformFeePercent ?: defaultComm).coerceIn(0.0, 50.0)
        val commAmt = round2(sellerAmount * (feePct / 100.0))
        grossSales += sellerAmount
        totalCommission += commAmt
        deliveredCount++
        if (eligible) eligibleCount++ else holdCount++
        unpaidIds.add(o.id)
        lines.add(
          SellerOrderLedgerLine(
            orderId = o.id,
            customerName = o.customerName,
            status = o.status,
            paymentMode = o.paymentModeLabel(),
            payoutStatus = o.payoutStatus,
            effectiveTimestampMs = effTs,
            deliveredAtMs = delivTs,
            isEligibleByHoldPeriod = eligible,
            holdReleaseTimestampMs = holdReleaseMs,
            sellerOrderAmount = sellerAmount,
            platformFeePercent = feePct,
            commissionAmount = commAmt,
            rawRtoCharge = 0.0,
            appliedRtoDeduction = 0.0,
            rtoWaivedByGrace = false,
            netImpact = round2(sellerAmount - commAmt),
          )
        )
      } else if (o.status == OrderStatus.RTO_RECEIVED) {
        // Proportion RTO deduction if an order spans multiple sellers; usually 1 seller per order
        val distinctSellers = o.items.map { it.sellerId.trim() }.filter { it.isNotBlank() }.distinct().size.coerceAtLeast(1)
        val baseRto = (if (o.rtoCharge > 0.0) o.rtoCharge else rules.defaultRtoCharge).coerceAtLeast(0.0)
        val sellerShareRto = round2(baseRto / distinctSellers)
        val (appliedRto, isWaived) =
          when (rules.rtoSplitMode) {
            RtoSplitMode.FULL_SELLER -> sellerShareRto to false
            RtoSplitMode.SPLIT_50_50 -> round2(sellerShareRto * 0.5) to false
            RtoSplitMode.FREE_GRACE_1 -> {
              if (rtoIndex == 0) 0.0 to true
              else sellerShareRto to false
            }
          }
        rtoIndex++
        rtoCount++
        totalRto += appliedRto
        unpaidIds.add(o.id)
        lines.add(
          SellerOrderLedgerLine(
            orderId = o.id,
            customerName = o.customerName,
            status = o.status,
            paymentMode = o.paymentModeLabel(),
            payoutStatus = o.payoutStatus,
            effectiveTimestampMs = effTs,
            deliveredAtMs = delivTs,
            isEligibleByHoldPeriod = true,
            holdReleaseTimestampMs = holdReleaseMs,
            sellerOrderAmount = sellerAmount,
            platformFeePercent = 0.0,
            commissionAmount = 0.0,
            rawRtoCharge = sellerShareRto,
            appliedRtoDeduction = appliedRto,
            rtoWaivedByGrace = isWaived,
            netImpact = round2(-appliedRto),
          )
        )
      }
    }

    val roundedGross = round2(grossSales)
    val roundedComm = round2(totalCommission)
    val roundedRto = round2(totalRto)
    val netPayable = round2(roundedGross - roundedComm - roundedRto)

    return SellerWeeklyPayoutSummary(
      sellerId = sellerId,
      sellerName = sellerName.ifBlank { shopName },
      shopName = shopName.ifBlank { sellerName },
      upiId = upiId,
      commissionPercent = defaultComm,
      deliveredOrderCount = deliveredCount,
      rtoOrderCount = rtoCount,
      grossDeliveredSales = roundedGross,
      totalCommission = roundedComm,
      totalRtoDeduction = roundedRto,
      netPayable = netPayable,
      isNegativeCarryForward = netPayable < 0.0,
      eligibleOrderCount = eligibleCount,
      holdOrderCount = holdCount,
      orderLines = lines.sortedByDescending { it.effectiveTimestampMs },
      unpaidOrderIds = unpaidIds.distinct(),
    )
  }

  fun computeSellerEarningsSnapshot(
    seller: SellerAccount,
    orders: List<Order>,
    rules: PayoutRulesConfig,
    payoutHistory: List<PayoutHistoryRecord>,
    nowMs: Long = System.currentTimeMillis(),
  ): SellerEarningsSnapshot {
    val weekRange = mondayToSundayRange(0, nowMs)
    val currentWeek = computeSellerSummaryForRange(
      sellerId = seller.id,
      sellerName = seller.ownerName,
      shopName = seller.shopName,
      upiId = seller.upiId,
      sellerCommissionPercent = seller.commissionPercent,
      orders = orders,
      rules = rules,
      range = weekRange,
      nowMs = nowMs,
    )
    val allTimeUnpaid = computeSellerSummaryForRange(
      sellerId = seller.id,
      sellerName = seller.ownerName,
      shopName = seller.shopName,
      upiId = seller.upiId,
      sellerCommissionPercent = seller.commissionPercent,
      orders = orders,
      rules = rules,
      range = null,
      nowMs = nowMs,
    )
    val sellerHistory = payoutHistory
      .filter { it.sellerId == seller.id }
      .sortedByDescending { it.paidAt }

    return SellerEarningsSnapshot(
      currentWeekRange = weekRange,
      currentWeekSummary = currentWeek,
      allTimeUnpaidSummary = allTimeUnpaid,
      lastPaidRecord = sellerHistory.firstOrNull(),
      recentPaidRecords = sellerHistory,
      rules = rules,
    )
  }

  fun sellerAmountInOrder(order: Order, sellerId: String): Double {
    val itemsSum = order.items.filter { it.sellerId == sellerId }.sumOf { it.unitPrice * it.quantity }
    if (itemsSum > 0.0) return itemsSum
    // Fallback if order items were all for a single seller and totalAmount was overridden
    val distinctSellers = order.items.map { it.sellerId.trim() }.filter { it.isNotBlank() }.distinct()
    return if (distinctSellers.size == 1 && distinctSellers.first() == sellerId) order.totalAmount else 0.0
  }

  fun effectiveOrderTimestamp(order: Order): Long =
    if (order.deliveredAt > 0L) order.deliveredAt else order.createdAt

  private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
