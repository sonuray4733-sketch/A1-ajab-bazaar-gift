package com.example.data.repository

import com.example.data.model.*
import com.example.data.security.SecurityUtils
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class AdCostQuote(
  val dailyBudget: Double,
  val totalBudget: Double,
  val dayFee: Double,
  val estimatedTotalCost: Double,
  val durationDays: Int,
  val isValid: Boolean,
  val validationError: String = "",
)

object AdPromotionEngine {

  private val recentDedupeTimestamps = mutableMapOf<String, Long>()

  fun dayKeyFor(timeMs: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMs))

  fun encodeAdsBackup(db: StoreDatabase): String =
    JSONObject()
      .apply {
        put("advertisementSettings", AdJsonCodec.encodeAdSettings(db.advertisementSettings))
        put("promotionCampaigns", AdJsonCodec.encodeCampaignsArray(db.promotionCampaigns))
        put("promotionPayments", AdJsonCodec.encodePaymentsArray(db.promotionPayments))
        put("promotionAnalytics", AdJsonCodec.encodeAnalyticsArray(db.promotionAnalytics))
      }
      .toString(2)

  fun calculateQuote(
    settings: AdvertisementSettings,
    budgetType: AdBudgetType,
    enteredAmount: Double,
    durationDays: Int,
    selectedPackage: CustomPromotionPackage?,
  ): AdCostQuote {
    if (selectedPackage != null) {
      if (!selectedPackage.isActive) {
        return AdCostQuote(0.0, 0.0, 0.0, 0.0, 0, false, "Selected package is inactive.")
      }
      val days = selectedPackage.durationDays.coerceAtLeast(1)
      return AdCostQuote(
        dailyBudget = selectedPackage.dailyBudgetCap,
        totalBudget = selectedPackage.price,
        dayFee = 0.0,
        estimatedTotalCost = selectedPackage.price,
        durationDays = days,
        isValid = true,
      )
    }

    if (durationDays < settings.minDurationDays || durationDays > settings.maxDurationDays) {
      return AdCostQuote(
        dailyBudget = 0.0,
        totalBudget = 0.0,
        dayFee = 0.0,
        estimatedTotalCost = 0.0,
        durationDays = durationDays,
        isValid = false,
        validationError = "Duration must be between ${settings.minDurationDays} and ${settings.maxDurationDays} days.",
      )
    }

    val dayFee = (settings.costPerDay * durationDays).coerceAtLeast(0.0)
    return if (budgetType == AdBudgetType.DAILY) {
      if (enteredAmount < settings.minDailyBudget || enteredAmount > settings.maxDailyBudget) {
        return AdCostQuote(
          dailyBudget = enteredAmount,
          totalBudget = 0.0,
          dayFee = dayFee,
          estimatedTotalCost = 0.0,
          durationDays = durationDays,
          isValid = false,
          validationError = "Daily budget must be ₹${settings.minDailyBudget.toInt()} – ₹${settings.maxDailyBudget.toInt()}.",
        )
      }
      val totalAdBudget = enteredAmount * durationDays
      if (totalAdBudget < settings.minTotalBudget || totalAdBudget > settings.maxTotalBudget) {
        return AdCostQuote(
          dailyBudget = enteredAmount,
          totalBudget = totalAdBudget,
          dayFee = dayFee,
          estimatedTotalCost = totalAdBudget + dayFee,
          durationDays = durationDays,
          isValid = false,
          validationError = "Total campaign spend (₹${totalAdBudget.toInt()}) must be ₹${settings.minTotalBudget.toInt()} – ₹${settings.maxTotalBudget.toInt()}.",
        )
      }
      AdCostQuote(
        dailyBudget = enteredAmount,
        totalBudget = totalAdBudget,
        dayFee = dayFee,
        estimatedTotalCost = totalAdBudget + dayFee,
        durationDays = durationDays,
        isValid = true,
      )
    } else {
      if (enteredAmount < settings.minTotalBudget || enteredAmount > settings.maxTotalBudget) {
        return AdCostQuote(
          dailyBudget = 0.0,
          totalBudget = enteredAmount,
          dayFee = dayFee,
          estimatedTotalCost = 0.0,
          durationDays = durationDays,
          isValid = false,
          validationError = "Total budget must be ₹${settings.minTotalBudget.toInt()} – ₹${settings.maxTotalBudget.toInt()}.",
        )
      }
      val dailyAvg = (enteredAmount / durationDays).coerceAtLeast(1.0)
      AdCostQuote(
        dailyBudget = dailyAvg,
        totalBudget = enteredAmount,
        dayFee = dayFee,
        estimatedTotalCost = enteredAmount + dayFee,
        durationDays = durationDays,
        isValid = true,
      )
    }
  }

  fun syncCampaignLifecycles(db: StoreDatabase, nowMs: Long = System.currentTimeMillis()): StoreDatabase {
    val todayKey = dayKeyFor(nowMs)
    val paymentsById = db.promotionPayments.associateBy { it.id }
    var changed = false
    val updated =
      db.promotionCampaigns.map { c ->
        val pay = paymentsById[c.paymentId]
        val isVerified = pay?.status == AdPaymentStatus.VERIFIED
        val resetDaily = if (c.lastSpendDayKey != todayKey) 0.0 else c.todaySpent

        val nextStatus =
          when {
            c.status == AdCampaignStatus.ACTIVE && c.amountSpent >= c.totalBudget -> AdCampaignStatus.BUDGET_EXHAUSTED
            c.status == AdCampaignStatus.ACTIVE && c.endDateMs > 0L && nowMs > c.endDateMs -> AdCampaignStatus.COMPLETED
            c.status == AdCampaignStatus.SCHEDULED && isVerified && c.amountSpent < c.totalBudget &&
              (c.startDateMs == 0L || nowMs >= c.startDateMs) &&
              (c.endDateMs == 0L || nowMs <= c.endDateMs) -> AdCampaignStatus.ACTIVE
            c.status == AdCampaignStatus.SCHEDULED && c.endDateMs > 0L && nowMs > c.endDateMs -> AdCampaignStatus.COMPLETED
            else -> c.status
          }

        if (nextStatus != c.status || resetDaily != c.todaySpent || c.lastSpendDayKey != todayKey) {
          changed = true
          c.copy(status = nextStatus, todaySpent = resetDaily, lastSpendDayKey = todayKey, updatedAt = nowMs)
        } else c
      }

    return if (changed) db.copy(promotionCampaigns = updated) else db
  }

  fun submitPromotion(
    db: StoreDatabase,
    seller: SellerAccount,
    product: Product,
    budgetType: AdBudgetType,
    enteredAmount: Double,
    durationDays: Int,
    selectedPackage: CustomPromotionPackage?,
    paymentMethod: AdPaymentMethod,
    transactionRef: String,
    preferredStartMs: Long,
  ): Pair<StoreDatabase?, String> {
    if (seller.status != SellerStatus.ACTIVE) {
      return null to "Your seller account must be Active to submit promotions."
    }
    if (product.sellerId != seller.id && seller.id != "owner") {
      return null to "Security error: You can only promote your own products."
    }
    if (paymentMethod == AdPaymentMethod.RAZORPAY && !db.advertisementSettings.razorpayEnabled) {
      return null to "Razorpay is currently disabled by Admin. Please use UPI."
    }
    val quote = calculateQuote(db.advertisementSettings, budgetType, enteredAmount, durationDays, selectedPackage)
    if (!quote.isValid) return null to quote.validationError

    val cleanRef = transactionRef.trim()
    if (cleanRef.length < 6) {
      return null to "Enter a valid UPI UTR / transaction reference (min 6 characters)."
    }

    val now = System.currentTimeMillis()
    val settings = db.advertisementSettings
    val startMs =
      preferredStartMs.coerceAtLeast(
        if (settings.globalStartDateMs > now) settings.globalStartDateMs else now
      )
    val rawEndMs = startMs + quote.durationDays * 24L * 60L * 60L * 1000L
    val endMs =
      if (settings.globalEndDateMs > 0L && rawEndMs > settings.globalEndDateMs) settings.globalEndDateMs
      else rawEndMs

    val campId = "camp_${System.currentTimeMillis()}"
    val payId = "adpay_${System.currentTimeMillis()}"

    // Security rule: NEVER activate paid campaigns on client submission alone — require server/admin verification!
    val payment =
      PromotionPayment(
        id = payId,
        campaignId = campId,
        sellerId = seller.id,
        sellerName = seller.shopName,
        productName = product.name,
        amount = quote.estimatedTotalCost,
        paymentMethod = paymentMethod,
        transactionRef = cleanRef,
        serverValidationToken = "",
        status = AdPaymentStatus.PENDING_VERIFICATION,
        createdAt = now,
      )

    val campaign =
      PromotionCampaign(
        id = campId,
        sellerId = seller.id,
        sellerName = seller.shopName,
        productId = product.id,
        productName = product.name,
        categoryId = product.categoryId,
        packageId = selectedPackage?.id.orEmpty(),
        packageName = selectedPackage?.name.orEmpty(),
        budgetType = budgetType,
        dailyBudget = quote.dailyBudget,
        totalBudget = quote.totalBudget,
        estimatedCost = quote.estimatedTotalCost,
        amountSpent = 0.0,
        todaySpent = 0.0,
        lastSpendDayKey = dayKeyFor(now),
        durationDays = quote.durationDays,
        startDateMs = startMs,
        endDateMs = endMs,
        status = AdCampaignStatus.PENDING_APPROVAL,
        paymentId = payId,
        createdAt = now,
        updatedAt = now,
      )

    val log =
      SecurityAuditLog(
        id = "log_${now}",
        actor = seller.username,
        action = "PROMO_REQUEST_SUBMITTED",
        details = "Campaign $campId for ${product.name} (₹${quote.estimatedTotalCost.toInt()}, Ref: $cleanRef)",
      )

    val nextDb =
      db.copy(
        promotionCampaigns = listOf(campaign) + db.promotionCampaigns,
        promotionPayments = listOf(payment) + db.promotionPayments,
        auditLogs = listOf(log) + db.auditLogs,
      )
    return nextDb to "Promotion request submitted! Admin will verify payment ($cleanRef) before going live."
  }

  fun verifyPaymentAndApprove(
    db: StoreDatabase,
    campaignId: String,
    adminActor: AdminStaff,
    startDateMs: Long,
    endDateMs: Long,
    adminNote: String,
  ): Pair<StoreDatabase?, String> {
    val camp = db.promotionCampaigns.firstOrNull { it.id == campaignId }
      ?: return null to "Campaign not found."
    val pay = db.promotionPayments.firstOrNull { it.id == camp.paymentId }
      ?: return null to "Payment record not found."
    if (pay.transactionRef.trim().length < 6) {
      return null to "Cannot verify payment without a valid transaction reference."
    }

    val now = System.currentTimeMillis()
    val safeStart = if (startDateMs > 0L) startDateMs else now
    val safeEnd = if (endDateMs > safeStart) endDateMs else safeStart + camp.durationDays * 24L * 60L * 60L * 1000L
    val nextStatus = if (now >= safeStart && now <= safeEnd) AdCampaignStatus.ACTIVE else AdCampaignStatus.SCHEDULED
    val serverToken = "SRV_${SecurityUtils.generateSessionToken().take(12).uppercase()}"

    val nextPayments =
      db.promotionPayments.map {
        if (it.id == pay.id) {
          it.copy(
            status = AdPaymentStatus.VERIFIED,
            serverValidationToken = serverToken,
            verifiedByAdmin = adminActor.displayName,
            verifiedAtMs = now,
            rejectionReason = "",
          )
        } else it
      }
    val nextCampaigns =
      db.promotionCampaigns.map {
        if (it.id == camp.id) {
          it.copy(
            status = nextStatus,
            startDateMs = safeStart,
            endDateMs = safeEnd,
            adminNote = adminNote.trim(),
            updatedAt = now,
          )
        } else it
      }
    val log =
      SecurityAuditLog(
        id = "log_${now}",
        actor = adminActor.displayName,
        action = "PROMO_PAYMENT_VERIFIED_AND_APPROVED",
        details = "Verified ${pay.transactionRef} (₹${pay.amount.toInt()}), Campaign ${camp.id} -> ${nextStatus.label}",
      )
    return db.copy(
      promotionCampaigns = nextCampaigns,
      promotionPayments = nextPayments,
      auditLogs = listOf(log) + db.auditLogs,
    ) to "Payment verified & campaign ${nextStatus.label}!"
  }

  fun rejectCampaign(
    db: StoreDatabase,
    campaignId: String,
    adminActor: AdminStaff,
    reason: String,
  ): StoreDatabase {
    val camp = db.promotionCampaigns.firstOrNull { it.id == campaignId } ?: return db
    val now = System.currentTimeMillis()
    return db.copy(
      promotionCampaigns =
        db.promotionCampaigns.map {
          if (it.id == campaignId) it.copy(status = AdCampaignStatus.REJECTED, adminNote = reason.trim(), updatedAt = now)
          else it
        },
      promotionPayments =
        db.promotionPayments.map {
          if (it.id == camp.paymentId) it.copy(status = AdPaymentStatus.REJECTED, rejectionReason = reason.trim())
          else it
        },
      auditLogs =
        listOf(
          SecurityAuditLog("log_${now}", adminActor.displayName, "PROMO_REJECTED", "Campaign $campaignId: $reason")
        ) + db.auditLogs,
    )
  }

  fun recordEvent(
    db: StoreDatabase,
    campaignId: String,
    eventType: String, // "IMPRESSION" or "CLICK"
    placement: String,
  ): StoreDatabase {
    val now = System.currentTimeMillis()
    val todayKey = dayKeyFor(now)
    val windowMs = if (eventType == "IMPRESSION") 15 * 60 * 1000L else 60 * 1000L
    val dedupeKey = "${campaignId}_${eventType}_${placement}_${now / windowMs}"

    val lastSeen = recentDedupeTimestamps[dedupeKey]
    if (lastSeen != null && (now - lastSeen) < windowMs) return db
    recentDedupeTimestamps[dedupeKey] = now

    val camp = db.promotionCampaigns.firstOrNull { it.id == campaignId } ?: return db
    if (!camp.isDeliverableNow(now)) return db

    val settings = db.advertisementSettings
    val todaySpent = if (camp.lastSpendDayKey == todayKey) camp.todaySpent else 0.0
    val remainingTotal = (camp.totalBudget - camp.amountSpent).coerceAtLeast(0.0)
    val remainingToday =
      if (camp.budgetType == AdBudgetType.DAILY) (camp.dailyBudget - todaySpent).coerceAtLeast(0.0)
      else remainingTotal
    val available = minOf(remainingTotal, remainingToday)

    val rawCost =
      when {
        eventType == "IMPRESSION" && settings.cpmEnabled -> settings.costPerThousandImpressions / 1000.0
        eventType == "CLICK" && settings.cpcEnabled -> settings.costPerClick
        else -> 0.0
      }

    // Never exceed approved total or daily budget!
    val billed = rawCost.coerceAtMost(available)
    val newSpent = camp.amountSpent + billed
    val newToday = todaySpent + billed
    val exhausted = newSpent >= camp.totalBudget

    val nextCamp =
      camp.copy(
        amountSpent = newSpent,
        todaySpent = newToday,
        lastSpendDayKey = todayKey,
        impressions = if (eventType == "IMPRESSION") camp.impressions + 1 else camp.impressions,
        clicks = if (eventType == "CLICK") camp.clicks + 1 else camp.clicks,
        status = if (exhausted) AdCampaignStatus.BUDGET_EXHAUSTED else camp.status,
        updatedAt = now,
      )

    val event =
      PromotionAnalyticsEvent(
        id = "evt_${now}_${(100..999).random()}",
        campaignId = campaignId,
        productId = camp.productId,
        eventType = eventType,
        placement = placement,
        dedupeKey = dedupeKey,
        timestamp = now,
      )

    return db.copy(
      promotionCampaigns = db.promotionCampaigns.map { if (it.id == campaignId) nextCamp else it },
      promotionAnalytics = (listOf(event) + db.promotionAnalytics).take(500),
    )
  }

  fun attributeOrder(db: StoreDatabase, orderItems: List<OrderItem>, now: Long = System.currentTimeMillis()): StoreDatabase {
    val activeByProduct =
      db.promotionCampaigns
        .filter { it.isDeliverableNow(now) }
        .associateBy { it.productId }
    if (activeByProduct.isEmpty()) return db

    val newEvents = mutableListOf<PromotionAnalyticsEvent>()
    val updatedCampaigns =
      db.promotionCampaigns.map { c ->
        val matchingItems = orderItems.filter { it.productId == c.productId }
        if (matchingItems.isNotEmpty() && c.isDeliverableNow(now)) {
          val rev = matchingItems.sumOf { it.unitPrice * it.quantity }
          newEvents.add(
            PromotionAnalyticsEvent(
              id = "evt_ord_${now}_${c.id}",
              campaignId = c.id,
              productId = c.productId,
              eventType = "ORDER",
              placement = "CHECKOUT",
              dedupeKey = "ord_${now}_${c.id}",
              revenueAmount = rev,
              timestamp = now,
            )
          )
          c.copy(
            attributedOrders = c.attributedOrders + 1,
            attributedRevenue = c.attributedRevenue + rev,
            updatedAt = now,
          )
        } else c
      }

    return if (newEvents.isEmpty()) db
    else db.copy(promotionCampaigns = updatedCampaigns, promotionAnalytics = (newEvents + db.promotionAnalytics).take(500))
  }

  fun buildCampaignReportCsv(db: StoreDatabase): String {
    val sb = StringBuilder()
    sb.appendLine("CampaignID,Seller,Product,Status,BudgetType,TotalBudget,Spent,Remaining,Impressions,Clicks,CTR%,AttributedOrders,AttributedRevenue")
    db.promotionCampaigns.forEach { c ->
      val safeProd = c.productName.replace(",", " ")
      val safeSeller = c.sellerName.replace(",", " ")
      sb.appendLine(
        "${c.id},$safeSeller,$safeProd,${c.status.label},${c.budgetType.label},${c.totalBudget.toInt()},${String.format(Locale.US, "%.2f", c.amountSpent)},${String.format(Locale.US, "%.2f", c.remainingBudget)},${c.impressions},${c.clicks},${String.format(Locale.US, "%.2f", c.ctrPercent)},${c.attributedOrders},${c.attributedRevenue.toInt()}"
      )
    }
    return sb.toString()
  }
}
