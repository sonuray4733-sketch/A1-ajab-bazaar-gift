package com.example.data.repository

import com.example.data.model.*
import org.json.JSONArray
import org.json.JSONObject

object AdJsonCodec {

  fun encodeAdSettings(s: AdvertisementSettings): JSONObject =
    JSONObject().apply {
      put("minTotalBudget", s.minTotalBudget)
      put("maxTotalBudget", s.maxTotalBudget)
      put("minDailyBudget", s.minDailyBudget)
      put("maxDailyBudget", s.maxDailyBudget)
      put("minDurationDays", s.minDurationDays)
      put("maxDurationDays", s.maxDurationDays)
      put("costPerDay", s.costPerDay)
      put("cpmEnabled", s.cpmEnabled)
      put("costPerThousandImpressions", s.costPerThousandImpressions)
      put("cpcEnabled", s.cpcEnabled)
      put("costPerClick", s.costPerClick)
      put("homepageSponsoredLimit", s.homepageSponsoredLimit)
      put("globalStartDateMs", s.globalStartDateMs)
      put("globalEndDateMs", s.globalEndDateMs)
      put("razorpayEnabled", s.razorpayEnabled)
      put("packages", JSONArray(s.packages.map(::encodePackage)))
    }

  fun decodeAdSettings(o: JSONObject?): AdvertisementSettings {
    if (o == null) return AdvertisementSettings()
    val pkgs = o.optJSONArray("packages").toObjectList(::decodePackage)
    return AdvertisementSettings(
      minTotalBudget = o.optDouble("minTotalBudget", 20.0),
      maxTotalBudget = o.optDouble("maxTotalBudget", 10000.0),
      minDailyBudget = o.optDouble("minDailyBudget", 20.0),
      maxDailyBudget = o.optDouble("maxDailyBudget", 1000.0),
      minDurationDays = o.optInt("minDurationDays", 1),
      maxDurationDays = o.optInt("maxDurationDays", 30),
      costPerDay = o.optDouble("costPerDay", 0.0),
      cpmEnabled = o.optBoolean("cpmEnabled", true),
      costPerThousandImpressions = o.optDouble("costPerThousandImpressions", 15.0),
      cpcEnabled = o.optBoolean("cpcEnabled", true),
      costPerClick = o.optDouble("costPerClick", 2.0),
      homepageSponsoredLimit = o.optInt("homepageSponsoredLimit", 6),
      globalStartDateMs = o.optLong("globalStartDateMs", 0L),
      globalEndDateMs = o.optLong("globalEndDateMs", 0L),
      razorpayEnabled = o.optBoolean("razorpayEnabled", false),
      packages = pkgs,
    )
  }

  private fun encodePackage(p: CustomPromotionPackage): JSONObject =
    JSONObject().apply {
      put("id", p.id)
      put("name", p.name)
      put("description", p.description)
      put("durationDays", p.durationDays)
      put("price", p.price)
      put("dailyBudgetCap", p.dailyBudgetCap)
      put("isActive", p.isActive)
    }

  private fun decodePackage(o: JSONObject): CustomPromotionPackage =
    CustomPromotionPackage(
      id = o.optString("id"),
      name = o.optString("name"),
      description = o.optString("description"),
      durationDays = o.optInt("durationDays", 3),
      price = o.optDouble("price", 99.0),
      dailyBudgetCap = o.optDouble("dailyBudgetCap", 50.0),
      isActive = o.optBoolean("isActive", true),
    )

  fun encodeCampaign(c: PromotionCampaign): JSONObject =
    JSONObject().apply {
      put("id", c.id)
      put("sellerId", c.sellerId)
      put("sellerName", c.sellerName)
      put("productId", c.productId)
      put("productName", c.productName)
      put("categoryId", c.categoryId)
      put("packageId", c.packageId)
      put("packageName", c.packageName)
      put("budgetType", c.budgetType.name)
      put("dailyBudget", c.dailyBudget)
      put("totalBudget", c.totalBudget)
      put("estimatedCost", c.estimatedCost)
      put("amountSpent", c.amountSpent)
      put("todaySpent", c.todaySpent)
      put("lastSpendDayKey", c.lastSpendDayKey)
      put("durationDays", c.durationDays)
      put("startDateMs", c.startDateMs)
      put("endDateMs", c.endDateMs)
      put("status", c.status.name)
      put("adminNote", c.adminNote)
      put("paymentId", c.paymentId)
      put("impressions", c.impressions)
      put("clicks", c.clicks)
      put("attributedOrders", c.attributedOrders)
      put("attributedRevenue", c.attributedRevenue)
      put("createdAt", c.createdAt)
      put("updatedAt", c.updatedAt)
    }

  fun decodeCampaign(o: JSONObject): PromotionCampaign =
    PromotionCampaign(
      id = o.optString("id"),
      sellerId = o.optString("sellerId"),
      sellerName = o.optString("sellerName"),
      productId = o.optString("productId"),
      productName = o.optString("productName"),
      categoryId = o.optString("categoryId"),
      packageId = o.optString("packageId"),
      packageName = o.optString("packageName"),
      budgetType = runCatching { AdBudgetType.valueOf(o.optString("budgetType")) }.getOrDefault(AdBudgetType.TOTAL),
      dailyBudget = o.optDouble("dailyBudget", 50.0),
      totalBudget = o.optDouble("totalBudget", 200.0),
      estimatedCost = o.optDouble("estimatedCost", 200.0),
      amountSpent = o.optDouble("amountSpent", 0.0),
      todaySpent = o.optDouble("todaySpent", 0.0),
      lastSpendDayKey = o.optString("lastSpendDayKey"),
      durationDays = o.optInt("durationDays", 7),
      startDateMs = o.optLong("startDateMs", 0L),
      endDateMs = o.optLong("endDateMs", 0L),
      status = runCatching { AdCampaignStatus.valueOf(o.optString("status")) }.getOrDefault(AdCampaignStatus.PENDING_APPROVAL),
      adminNote = o.optString("adminNote"),
      paymentId = o.optString("paymentId"),
      impressions = o.optInt("impressions", 0),
      clicks = o.optInt("clicks", 0),
      attributedOrders = o.optInt("attributedOrders", 0),
      attributedRevenue = o.optDouble("attributedRevenue", 0.0),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
      updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
    )

  fun encodePayment(p: PromotionPayment): JSONObject =
    JSONObject().apply {
      put("id", p.id)
      put("campaignId", p.campaignId)
      put("sellerId", p.sellerId)
      put("sellerName", p.sellerName)
      put("productName", p.productName)
      put("amount", p.amount)
      put("paymentMethod", p.paymentMethod.name)
      put("transactionRef", p.transactionRef)
      put("serverValidationToken", p.serverValidationToken)
      put("status", p.status.name)
      put("verifiedByAdmin", p.verifiedByAdmin)
      put("verifiedAtMs", p.verifiedAtMs)
      put("rejectionReason", p.rejectionReason)
      put("createdAt", p.createdAt)
    }

  fun decodePayment(o: JSONObject): PromotionPayment =
    PromotionPayment(
      id = o.optString("id"),
      campaignId = o.optString("campaignId"),
      sellerId = o.optString("sellerId"),
      sellerName = o.optString("sellerName"),
      productName = o.optString("productName"),
      amount = o.optDouble("amount", 0.0),
      paymentMethod = runCatching { AdPaymentMethod.valueOf(o.optString("paymentMethod")) }.getOrDefault(AdPaymentMethod.UPI_MANUAL),
      transactionRef = o.optString("transactionRef"),
      serverValidationToken = o.optString("serverValidationToken"),
      status = runCatching { AdPaymentStatus.valueOf(o.optString("status")) }.getOrDefault(AdPaymentStatus.PENDING_VERIFICATION),
      verifiedByAdmin = o.optString("verifiedByAdmin"),
      verifiedAtMs = o.optLong("verifiedAtMs", 0L),
      rejectionReason = o.optString("rejectionReason"),
      createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

  fun encodeAnalyticsEvent(e: PromotionAnalyticsEvent): JSONObject =
    JSONObject().apply {
      put("id", e.id)
      put("campaignId", e.campaignId)
      put("productId", e.productId)
      put("eventType", e.eventType)
      put("placement", e.placement)
      put("dedupeKey", e.dedupeKey)
      put("revenueAmount", e.revenueAmount)
      put("timestamp", e.timestamp)
    }

  fun decodeAnalyticsEvent(o: JSONObject): PromotionAnalyticsEvent =
    PromotionAnalyticsEvent(
      id = o.optString("id"),
      campaignId = o.optString("campaignId"),
      productId = o.optString("productId"),
      eventType = o.optString("eventType"),
      placement = o.optString("placement"),
      dedupeKey = o.optString("dedupeKey"),
      revenueAmount = o.optDouble("revenueAmount", 0.0),
      timestamp = o.optLong("timestamp", System.currentTimeMillis()),
    )

  fun encodeCampaignsArray(list: List<PromotionCampaign>): JSONArray = JSONArray(list.map(::encodeCampaign))
  fun encodePaymentsArray(list: List<PromotionPayment>): JSONArray = JSONArray(list.map(::encodePayment))
  fun encodeAnalyticsArray(list: List<PromotionAnalyticsEvent>): JSONArray = JSONArray(list.map(::encodeAnalyticsEvent))

  fun decodeCampaignsArray(arr: JSONArray?): List<PromotionCampaign> = arr.toObjectList(::decodeCampaign)
  fun decodePaymentsArray(arr: JSONArray?): List<PromotionPayment> = arr.toObjectList(::decodePayment)
  fun decodeAnalyticsArray(arr: JSONArray?): List<PromotionAnalyticsEvent> = arr.toObjectList(::decodeAnalyticsEvent)

  private fun <T> JSONArray?.toObjectList(mapper: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    val res = ArrayList<T>(length())
    for (i in 0 until length()) {
      optJSONObject(i)?.let { res.add(mapper(it)) }
    }
    return res
  }
}
