package com.example.data.model

enum class AdBudgetType(val label: String) {
  DAILY("Daily Budget"),
  TOTAL("Total Campaign Budget"),
}

enum class AdCampaignStatus(val label: String) {
  PENDING_APPROVAL("Pending Approval"),
  SCHEDULED("Scheduled"),
  ACTIVE("Active"),
  PAUSED("Paused"),
  COMPLETED("Completed"),
  BUDGET_EXHAUSTED("Budget Exhausted"),
  REJECTED("Rejected"),
  SUSPENDED("Suspended"),
  CANCELLED("Cancelled"),
}

enum class AdPaymentStatus(val label: String) {
  PENDING_VERIFICATION("Pending Verification"),
  VERIFIED("Verified"),
  REJECTED("Rejected"),
}

enum class AdPaymentMethod(val label: String) {
  UPI_MANUAL("Direct UPI (Admin Verification)"),
  RAZORPAY("Razorpay Gateway"),
}

data class CustomPromotionPackage(
  val id: String,
  val name: String,
  val description: String,
  val durationDays: Int,
  val price: Double,
  val dailyBudgetCap: Double,
  val isActive: Boolean = true,
)

data class AdvertisementSettings(
  val minTotalBudget: Double = 20.0,
  val maxTotalBudget: Double = 10000.0,
  val minDailyBudget: Double = 20.0,
  val maxDailyBudget: Double = 1000.0,
  val minDurationDays: Int = 1,
  val maxDurationDays: Int = 30,
  val costPerDay: Double = 0.0,
  val cpmEnabled: Boolean = true,
  val costPerThousandImpressions: Double = 15.0,
  val cpcEnabled: Boolean = true,
  val costPerClick: Double = 2.0,
  val homepageSponsoredLimit: Int = 6,
  val globalStartDateMs: Long = 0L,
  val globalEndDateMs: Long = 0L,
  val razorpayEnabled: Boolean = false,
  val packages: List<CustomPromotionPackage> = emptyList(),
)

data class PromotionCampaign(
  val id: String,
  val sellerId: String,
  val sellerName: String,
  val productId: String,
  val productName: String,
  val categoryId: String,
  val packageId: String = "",
  val packageName: String = "",
  val budgetType: AdBudgetType = AdBudgetType.TOTAL,
  val dailyBudget: Double = 50.0,
  val totalBudget: Double = 200.0,
  val estimatedCost: Double = 200.0,
  val amountSpent: Double = 0.0,
  val todaySpent: Double = 0.0,
  val lastSpendDayKey: String = "",
  val durationDays: Int = 7,
  val startDateMs: Long = 0L,
  val endDateMs: Long = 0L,
  val status: AdCampaignStatus = AdCampaignStatus.PENDING_APPROVAL,
  val adminNote: String = "",
  val paymentId: String = "",
  val impressions: Int = 0,
  val clicks: Int = 0,
  val attributedOrders: Int = 0,
  val attributedRevenue: Double = 0.0,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
) {
  val remainingBudget: Double
    get() = (totalBudget - amountSpent).coerceAtLeast(0.0)

  val ctrPercent: Double
    get() = if (impressions > 0) (clicks.toDouble() / impressions.toDouble()) * 100.0 else 0.0

  fun isDeliverableNow(nowMs: Long = System.currentTimeMillis()): Boolean =
    status == AdCampaignStatus.ACTIVE &&
      remainingBudget > 0.0 &&
      (startDateMs == 0L || nowMs >= startDateMs) &&
      (endDateMs == 0L || nowMs <= endDateMs)
}

data class PromotionPayment(
  val id: String,
  val campaignId: String,
  val sellerId: String,
  val sellerName: String,
  val productName: String,
  val amount: Double,
  val paymentMethod: AdPaymentMethod = AdPaymentMethod.UPI_MANUAL,
  val transactionRef: String = "",
  val serverValidationToken: String = "",
  val status: AdPaymentStatus = AdPaymentStatus.PENDING_VERIFICATION,
  val verifiedByAdmin: String = "",
  val verifiedAtMs: Long = 0L,
  val rejectionReason: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

data class PromotionAnalyticsEvent(
  val id: String,
  val campaignId: String,
  val productId: String,
  val eventType: String,
  val placement: String,
  val dedupeKey: String,
  val revenueAmount: Double = 0.0,
  val timestamp: Long = System.currentTimeMillis(),
)
