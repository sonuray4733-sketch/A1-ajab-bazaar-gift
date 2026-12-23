package com.example

import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.PayoutHistoryRecord
import com.example.data.model.PayoutRulesConfig
import com.example.data.model.PayoutStatus
import com.example.data.model.RtoSplitMode
import com.example.data.model.SellerAccount
import com.example.data.model.SellerStatus
import com.example.data.repository.StoreJsonCodec
import com.example.data.repository.WeeklyPayoutCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeeklyPayoutCalculatorTest {

  private fun testSeller(id: String = "seller_1", comm: Double = 10.0) =
    SellerAccount(
      id = id,
      username = "craftstudio",
      phone = "9876543210",
      pinHash = "h",
      pinSalt = "s",
      shopName = "Craft Studio",
      ownerName = "Rohan",
      upiId = "rohan@upi",
      status = SellerStatus.ACTIVE,
      commissionPercent = comm,
    )

  private fun testOrder(
    id: String,
    sellerId: String = "seller_1",
    amount: Double,
    status: OrderStatus,
    payoutStatus: PayoutStatus = PayoutStatus.UNPAID,
    rtoCharge: Double = 70.0,
    feePct: Double? = null,
    timestampMs: Long,
  ) = Order(
    id = id,
    customerName = "Customer $id",
    customerPhone = "9000000001",
    address = "12 Park St",
    city = "Kolkata",
    pincode = "700001",
    items = listOf(
      OrderItem(
        productId = "p1",
        productName = "Gift Lamp",
        sellerId = sellerId,
        sellerName = "Craft Studio",
        quantity = 1,
        unitPrice = amount,
        unitMrp = amount,
      )
    ),
    subtotal = amount,
    mrpTotal = amount,
    deliveryFee = 0.0,
    totalAmount = amount,
    paymentMethod = PaymentMethod.COD,
    status = status,
    createdAt = timestampMs,
    deliveredAt = if (status == OrderStatus.DELIVERED) timestampMs else 0L,
    rtoCharge = if (status == OrderStatus.RTO_RECEIVED) rtoCharge else 0.0,
    platformFeePercent = feePct,
    payoutStatus = payoutStatus,
  )

  @Test
  fun calculatesGrossCommissionAndRtoSplitModesAccurately() {
    val week = WeeklyPayoutCalculator.mondayToSundayRange(0)
    val midWeek = week.startMs + 86_400_000L
    val seller = testSeller("seller_1", comm = 10.0)
    val orders = listOf(
      testOrder("O1", amount = 1000.0, status = OrderStatus.DELIVERED, timestampMs = midWeek),
      testOrder("O2", amount = 500.0, status = OrderStatus.DELIVERED, timestampMs = midWeek + 1000L),
      testOrder("O3", amount = 400.0, status = OrderStatus.RTO_RECEIVED, rtoCharge = 70.0, timestampMs = midWeek + 2000L),
      testOrder("O4", amount = 400.0, status = OrderStatus.RTO_RECEIVED, rtoCharge = 70.0, timestampMs = midWeek + 3000L),
      // Ignored orders: PAID, SHIPPED, CANCELLED
      testOrder("O5", amount = 999.0, status = OrderStatus.DELIVERED, payoutStatus = PayoutStatus.PAID, timestampMs = midWeek + 4000L),
      testOrder("O6", amount = 888.0, status = OrderStatus.SHIPPED, timestampMs = midWeek + 5000L),
      testOrder("O7", amount = 777.0, status = OrderStatus.CANCELLED, timestampMs = midWeek + 6000L),
    )

    // 1. FULL_SELLER: Gross = 1500, Comm = 150, RTO = 140, Net = 1210
    val fullReport = WeeklyPayoutCalculator.computeWeeklyReport(
      orders = orders,
      sellers = listOf(seller),
      rules = PayoutRulesConfig(defaultCommissionPercent = 10.0, defaultRtoCharge = 70.0, rtoSplitMode = RtoSplitMode.FULL_SELLER),
      range = week,
      nowMs = midWeek + 10 * 86_400_000L,
    )
    val fullRow = fullReport.sellerSummaries.single()
    assertEquals(1500.0, fullRow.grossDeliveredSales, 0.01)
    assertEquals(150.0, fullRow.totalCommission, 0.01)
    assertEquals(140.0, fullRow.totalRtoDeduction, 0.01)
    assertEquals(1210.0, fullRow.netPayable, 0.01)
    assertEquals(4, fullRow.unpaidOrderIds.size)
    assertFalse(fullRow.isNegativeCarryForward)

    // 2. SPLIT_50_50: RTO = 70 (2 * 35), Net = 1280
    val splitReport = WeeklyPayoutCalculator.computeWeeklyReport(
      orders = orders,
      sellers = listOf(seller),
      rules = PayoutRulesConfig(defaultCommissionPercent = 10.0, defaultRtoCharge = 70.0, rtoSplitMode = RtoSplitMode.SPLIT_50_50),
      range = week,
    )
    val splitRow = splitReport.sellerSummaries.single()
    assertEquals(70.0, splitRow.totalRtoDeduction, 0.01)
    assertEquals(1280.0, splitRow.netPayable, 0.01)

    // 3. FREE_GRACE_1: First RTO waived (0), second RTO deducted (70), Net = 1280
    val graceReport = WeeklyPayoutCalculator.computeWeeklyReport(
      orders = orders,
      sellers = listOf(seller),
      rules = PayoutRulesConfig(defaultCommissionPercent = 10.0, defaultRtoCharge = 70.0, rtoSplitMode = RtoSplitMode.FREE_GRACE_1),
      range = week,
    )
    val graceRow = graceReport.sellerSummaries.single()
    assertEquals(70.0, graceRow.totalRtoDeduction, 0.01)
    assertEquals(1280.0, graceRow.netPayable, 0.01)
    assertEquals(1, graceRow.orderLines.count { it.rtoWaivedByGrace })
  }

  @Test
  fun negativeCarryForwardBalanceIsRetainedWhenRtoExceedsSales() {
    val week = WeeklyPayoutCalculator.mondayToSundayRange(0)
    val midWeek = week.startMs + 3_600_000L
    val seller = testSeller("seller_neg", comm = 10.0)
    val orders = listOf(
      testOrder("ON1", sellerId = "seller_neg", amount = 100.0, status = OrderStatus.DELIVERED, timestampMs = midWeek),
      testOrder("ON2", sellerId = "seller_neg", amount = 300.0, status = OrderStatus.RTO_RECEIVED, rtoCharge = 70.0, timestampMs = midWeek + 1000L),
      testOrder("ON3", sellerId = "seller_neg", amount = 300.0, status = OrderStatus.RTO_RECEIVED, rtoCharge = 70.0, timestampMs = midWeek + 2000L),
    )

    val report = WeeklyPayoutCalculator.computeWeeklyReport(
      orders = orders,
      sellers = listOf(seller),
      rules = PayoutRulesConfig(),
      range = week,
    )
    val row = report.sellerSummaries.single()
    // 100 - 10 - 140 = -50.0
    assertEquals(-50.0, row.netPayable, 0.01)
    assertTrue(row.isNegativeCarryForward)
  }

  @Test
  fun payoutRulesOrderFieldsAndHistoryRoundTripJson() {
    val week = WeeklyPayoutCalculator.mondayToSundayRange(0)
    val order = testOrder("ORD-99", amount = 549.0, status = OrderStatus.RTO_RECEIVED, rtoCharge = 70.0, feePct = 12.5, timestampMs = week.startMs)
    val decodedOrder = StoreJsonCodec.decodeOrder(StoreJsonCodec.encodeOrder(order))
    assertEquals(OrderStatus.RTO_RECEIVED, decodedOrder.status)
    assertEquals(70.0, decodedOrder.rtoCharge, 0.01)
    assertEquals(12.5, decodedOrder.platformFeePercent!!, 0.01)
    assertEquals(PayoutStatus.UNPAID, decodedOrder.payoutStatus)

    val rules = PayoutRulesConfig(12.0, 85.0, RtoSplitMode.FREE_GRACE_1, 5, 99999L)
    val decodedRules = StoreJsonCodec.decodePayoutRules(StoreJsonCodec.encodePayoutRules(rules))
    assertEquals(rules, decodedRules)

    val hist = PayoutHistoryRecord(
      id = "payout_s1_1",
      sellerId = "s1",
      sellerName = "Craft Studio",
      weekLabel = week.label,
      weekStartMs = week.startMs,
      weekEndMs = week.endMs,
      deliveredCount = 3,
      rtoCount = 1,
      grossSales = 1500.0,
      commissionDeducted = 150.0,
      rtoDeducted = 70.0,
      netPaidAmount = 1280.0,
      upiId = "rohan@upi",
      transactionId = "UTR12345",
      rtoSplitMode = RtoSplitMode.FULL_SELLER,
      orderIds = listOf("O1", "O2", "O3", "O4"),
      paidBy = "Store Owner",
      paidAt = 123456789L,
    )
    val decodedHist = StoreJsonCodec.decodePayoutHistory(StoreJsonCodec.encodePayoutHistory(hist))
    assertEquals(hist, decodedHist)
  }
}
