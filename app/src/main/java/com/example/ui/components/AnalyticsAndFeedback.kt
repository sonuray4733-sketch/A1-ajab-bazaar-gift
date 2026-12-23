package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.SettlementCycleStats
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VerifiedGold
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

fun formatInrWhole(amount: Double): String = "₹${round(amount).toLong()}"

fun formatInrExact(amount: Double): String {
  val rounded2 = round(amount * 100.0) / 100.0
  return if (abs(rounded2 - round(rounded2)) < 0.005) {
    "₹${round(rounded2).toLong()}.00"
  } else {
    String.format(Locale.US, "₹%.2f", rounded2)
  }
}

sealed interface SaveFeedbackState {
  data object Idle : SaveFeedbackState
  data class Saving(val message: String) : SaveFeedbackState
  data class Success(val message: String) : SaveFeedbackState
  data class Error(val message: String) : SaveFeedbackState
}

@Composable
fun InlineSaveFeedbackBanner(
  state: SaveFeedbackState,
  onDismiss: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = state != SaveFeedbackState.Idle,
    enter = fadeIn() + expandVertically(),
    exit = fadeOut() + shrinkVertically(),
    modifier = modifier.fillMaxWidth(),
  ) {
    when (state) {
      SaveFeedbackState.Idle -> Unit
      is SaveFeedbackState.Saving -> {
        Surface(
          color = Color(0xFFEFF6FF),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, Color(0xFF93C5FD)),
          modifier = Modifier.fillMaxWidth().testTag("inline_saving_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = Color(0xFF1D4ED8),
            )
            Text(
              state.message,
              style = MaterialTheme.typography.labelLarge,
              color = Color(0xFF1E3A8A),
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
      is SaveFeedbackState.Success -> {
        Surface(
          color = Color(0xFFECFDF5),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
          modifier = Modifier.fillMaxWidth().testTag("inline_save_success_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Rounded.CheckCircle,
              contentDescription = "Saved",
              tint = Color(0xFF15803D),
              modifier = Modifier.size(18.dp),
            )
            Text(
              state.message,
              style = MaterialTheme.typography.labelLarge,
              color = Color(0xFF14532D),
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.size(24.dp),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
            }
          }
        }
      }
      is SaveFeedbackState.Error -> {
        Surface(
          color = Color(0xFFFEF2F2),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
          modifier = Modifier.fillMaxWidth().testTag("inline_save_error_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Rounded.ErrorOutline,
              contentDescription = "Error",
              tint = Color(0xFFDC2626),
              modifier = Modifier.size(18.dp),
            )
            Text(
              state.message,
              style = MaterialTheme.typography.labelLarge,
              color = Color(0xFF991B1B),
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.size(24.dp),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
            }
          }
        }
      }
    }
  }
}

data class MonthlyGrowthStats(
  val currentRevenue: Double,
  val previousRevenue: Double,
  val currentOrders: Int,
  val previousOrders: Int,
  val hasPreviousData: Boolean,
  val growthPercent: Double,
  val isPositive: Boolean,
)

fun computeMonthlyGrowth(
  orders: List<Order>,
  sellerId: String? = null,
  nowMs: Long = System.currentTimeMillis(),
): MonthlyGrowthStats {
  val dayMs = 86_400_000L
  val currentStart = nowMs - (30L * dayMs)
  val previousStart = nowMs - (60L * dayMs)

  var currentRev = 0.0
  var previousRev = 0.0
  var currentCnt = 0
  var previousCnt = 0

  orders.forEach { o ->
    if (o.status == OrderStatus.CANCELLED) return@forEach
    val rev =
      if (sellerId.isNullOrBlank()) o.totalAmount
      else o.items.filter { it.sellerId == sellerId }.sumOf { it.unitPrice * it.quantity }
    if (rev <= 0.0) return@forEach

    if (o.createdAt >= currentStart && o.createdAt <= nowMs) {
      currentRev += rev
      currentCnt++
    } else if (o.createdAt >= previousStart && o.createdAt < currentStart) {
      previousRev += rev
      previousCnt++
    }
  }

  val hasPrev = previousRev > 0.0
  val pct = if (hasPrev) ((currentRev - previousRev) / previousRev) * 100.0 else 0.0
  val positive = if (hasPrev) currentRev >= previousRev else currentRev > 0.0

  return MonthlyGrowthStats(
    currentRevenue = currentRev,
    previousRevenue = previousRev,
    currentOrders = currentCnt,
    previousOrders = previousCnt,
    hasPreviousData = hasPrev,
    growthPercent = pct,
    isPositive = positive,
  )
}

@Composable
fun MonthlyGrowthCircleGauge(
  stats: MonthlyGrowthStats,
  title: String = "Monthly Revenue Growth",
  titleBn: String = "মাসিক আয় ও গ্রোথ",
  isBn: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val growthGreen = Color(0xFF16A34A)
  val dropRed = Color(0xFFDC2626)
  val neutralSlate = Color(0xFF64748B)

  val accentColor =
    when {
      !stats.hasPreviousData && stats.currentRevenue <= 0.0 -> neutralSlate
      !stats.hasPreviousData && stats.currentRevenue > 0.0 -> growthGreen
      stats.isPositive -> growthGreen
      else -> dropRed
    }

  val targetSweep =
    when {
      !stats.hasPreviousData && stats.currentRevenue <= 0.0 -> 0.08f
      !stats.hasPreviousData -> 0.72f
      else -> {
        val ratio = (stats.currentRevenue / max(stats.previousRevenue, stats.currentRevenue)).toFloat()
        val deltaMag = (abs(stats.growthPercent) / 100.0).toFloat()
        max(ratio, deltaMag).coerceIn(0.14f, 1f)
      }
    }

  val animatedFraction by animateFloatAsState(
    targetValue = targetSweep,
    animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
    label = "MonthlyGaugeSweep",
  )

  val formattedPct =
    if (!stats.hasPreviousData) {
      if (stats.currentRevenue > 0.0) "NEW" else "0%"
    } else {
      val rounded = round(abs(stats.growthPercent) * 10.0) / 10.0
      val valStr = if (rounded % 1.0 == 0.0) "${rounded.toInt()}%" else String.format(Locale.US, "%.1f%%", rounded)
      if (stats.isPositive) "+$valStr" else "-$valStr"
    }

  Surface(
    color = Color.White,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
    modifier = modifier.fillMaxWidth().testTag("monthly_growth_circle_gauge"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            if (isBn) titleBn else title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            if (isBn) "গত ৩০ দিন বনাম পূর্ববর্তী ৩০ দিন" else "This 30 days vs previous 30 days",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF64748B),
          )
        }
        Surface(
          color = accentColor.copy(alpha = 0.12f),
          shape = RoundedCornerShape(999.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              if (stats.isPositive || !stats.hasPreviousData) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(14.dp),
            )
            Text(
              when {
                !stats.hasPreviousData -> if (isBn) "পূর্ববর্তী ডেটা নেই" else "No prior baseline"
                stats.isPositive -> if (isBn) "গ্রোথ" else "Up"
                else -> if (isBn) "ডাউন" else "Down"
              },
              color = accentColor,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Circular Ring / Donut Gauge
        Box(
          modifier = Modifier.size(112.dp),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
              color = Color(0xFFE2E8F0),
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            drawArc(
              color = accentColor,
              startAngle = -90f,
              sweepAngle = 360f * animatedFraction,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text =
                when {
                  !stats.hasPreviousData && stats.currentRevenue <= 0.0 -> "—"
                  stats.isPositive || !stats.hasPreviousData -> "▲ $formattedPct"
                  else -> "▼ $formattedPct"
                },
              style = PriceTypography.cardPrice.copy(fontSize = 15.sp),
              color = accentColor,
              fontWeight = FontWeight.ExtraBold,
            )
            Text(
              text =
                when {
                  !stats.hasPreviousData -> if (isBn) "নতুন মাস" else "This 30d"
                  stats.isPositive -> if (isBn) "বেড়েছে" else "Growth"
                  else -> if (isBn) "কমেছে" else "Drop"
                },
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF475569),
            )
          }
        }

        // Breakdown Figures
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            color = Color(0xFFF8FAFC),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
              Text(
                if (isBn) "চলতি ৩০ দিনের আয়" else "This Month (30d)",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
              ) {
                Text(
                  formatInrWhole(stats.currentRevenue),
                  style = PriceTypography.ledgerTotal,
                  color = Color(0xFF0F172A),
                )
                Text(
                  if (isBn) "${stats.currentOrders}টি অর্ডার" else "${stats.currentOrders} orders",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF475569),
                )
              }
            }
          }

          Surface(
            color = Color(0xFFF8FAFC),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
              Text(
                if (isBn) "পূর্ববর্তী ৩০ দিনের আয়" else "Previous Month (30d)",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
              ) {
                Text(
                  if (stats.hasPreviousData) formatInrWhole(stats.previousRevenue) else "₹0",
                  style = PriceTypography.ledgerAmount,
                  color = Color(0xFF334155),
                )
                Text(
                  if (isBn) "${stats.previousOrders}টি অর্ডার" else "${stats.previousOrders} orders",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF64748B),
                )
              }
            }
          }

          val diff = stats.currentRevenue - stats.previousRevenue
          Text(
            text =
              when {
                !stats.hasPreviousData ->
                  if (isBn) "তুলনা করার মতো পূর্ববর্তী মাসের ডেটা নেই"
                  else "No prior month data yet for comparison"
                diff >= 0 ->
                  if (isBn) "▲ গত মাসের চেয়ে +${formatInrWhole(diff)} বেশি"
                  else "▲ +${formatInrWhole(diff)} vs previous 30d"
                else ->
                  if (isBn) "▼ গত মাসের চেয়ে -${formatInrWhole(abs(diff))} কম"
                  else "▼ -${formatInrWhole(abs(diff))} vs previous 30d"
              },
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun SellerPayoutBreakdownCard(
  cycle: SettlementCycleStats,
  isBn: Boolean = false,
  showMarkPaidButton: Boolean = false,
  onMarkPaid: (() -> Unit)? = null,
) {
  Surface(
    color = Color(0xFFFAFAF9),
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            if (isBn && cycle.cycleLabelBn.isNotBlank()) cycle.cycleLabelBn else cycle.cycleLabel,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          val dateStr = if (isBn && cycle.payoutDateLabelBn.isNotBlank()) cycle.payoutDateLabelBn else cycle.payoutDateLabel
          if (dateStr.isNotBlank()) {
            Text(dateStr, style = MaterialTheme.typography.labelSmall, color = Color(0xFFB45309))
          }
        }
        Surface(
          color = if (cycle.isPaid) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            if (cycle.isPaid) "PAID ✓" else "PENDING",
            color = if (cycle.isPaid) SuccessGreen else Color(0xFFB45309),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      HorizontalDivider(color = Color(0xFFE7E5E4))

      val commPctLabel =
        if (cycle.commissionPercent % 1.0 == 0.0) "${cycle.commissionPercent.toInt()}%"
        else String.format(Locale.US, "%.1f%%", cycle.commissionPercent)

      PayoutLedgerRow(
        label = if (isBn) "মোট বিক্রি / Gross Sales (${cycle.orderCount}টি অর্ডার)" else "Gross Sales (${cycle.orderCount} orders)",
        value = formatInrExact(cycle.grossSales),
        valueColor = Color(0xFF0F172A),
      )
      PayoutLedgerRow(
        label = if (isBn) "কমিশন ($commPctLabel)" else "Commission ($commPctLabel)",
        value = "-${formatInrExact(cycle.commissionAmount)}",
        valueColor = Color(0xFFDC2626),
      )

      val adjSign = if (cycle.roundingAdjustment > 0.004) "+" else if (cycle.roundingAdjustment < -0.004) "-" else ""
      val adjVal = "$adjSign${formatInrExact(abs(cycle.roundingAdjustment))}"
      PayoutLedgerRow(
        label = if (isBn) "রাউন্ডিং / অ্যাডজাস্টমেন্ট" else "Rounding / Adjustment",
        value = adjVal,
        valueColor = Color(0xFF475569),
      )

      HorizontalDivider(color = Color(0xFFD6D3D1))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          if (isBn) "নিট প্রদেয় / Net Payable" else "Net Payable",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.ExtraBold,
        )
        Text(
          formatInrWhole(cycle.roundedNetPayable),
          style = PriceTypography.ledgerTotal,
          color = SuccessGreen,
        )
      }

      if (showMarkPaidButton && !cycle.isPaid && onMarkPaid != null) {
        OutlinedButton(
          onClick = onMarkPaid,
          modifier = Modifier.fillMaxWidth().height(40.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Text(
            "Mark Cycle Paid (${formatInrWhole(cycle.roundedNetPayable)})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun PayoutLedgerRow(
  label: String,
  value: String,
  valueColor: Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      style = MaterialTheme.typography.bodySmall,
      color = Color(0xFF475569),
      modifier = Modifier.weight(1f),
    )
    Text(
      value,
      style = PriceTypography.ledgerAmount,
      color = valueColor,
    )
  }
}
