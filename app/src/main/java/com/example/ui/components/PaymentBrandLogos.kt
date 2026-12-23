package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PaymentMethod

/**
 * Recognizable, razor-sharp brand badges drawn via Compose Canvas & styled typography
 * for PhonePe, Google Pay (GPay), NPCI UPI, Paytm, Navi UPI, BHIM, Razorpay, Cashfree, COD & WhatsApp.
 */
@Composable
fun UpiAppBrandLogo(app: UpiAppBrand, modifier: Modifier = Modifier.size(34.dp)) {
  when (app) {
    UpiAppBrand.PHONEPE -> PhonePeBrandBadge(modifier)
    UpiAppBrand.GPAY -> GooglePayBrandBadge(modifier)
    UpiAppBrand.PAYTM -> PaytmBrandBadge(modifier)
    UpiAppBrand.NAVI -> NaviUpiBrandBadge(modifier)
    UpiAppBrand.BHIM -> BhimUpiBrandBadge(modifier)
  }
}

@Composable
fun PaymentMethodBrandLogo(method: PaymentMethod, modifier: Modifier = Modifier.size(38.dp)) {
  when (method) {
    PaymentMethod.PHONEPE -> PhonePeBrandBadge(modifier)
    PaymentMethod.NAVI_UPI -> NaviUpiBrandBadge(modifier)
    PaymentMethod.UPI -> NpciUpiBrandBadge(modifier)
    PaymentMethod.RAZORPAY -> RazorpayBrandBadge(modifier)
    PaymentMethod.CASHFREE -> CashfreeBrandBadge(modifier)
    PaymentMethod.COD -> CodBrandBadge(modifier)
    PaymentMethod.WHATSAPP -> WhatsAppBrandBadge(modifier)
  }
}

@Composable
private fun PhonePeBrandBadge(modifier: Modifier) {
  BoxWithConstraints(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(
        Brush.linearGradient(listOf(Color(0xFF6739B7), Color(0xFF5F259F), Color(0xFF4A1880))),
      ),
    contentAlignment = Alignment.Center,
  ) {
    val boxW = maxWidth
    val glyphSizeSp = (boxW.value * 0.56f).coerceIn(11f, 26f).sp
    Box(
      modifier = Modifier
        .fillMaxSize(0.76f)
        .clip(CircleShape)
        .background(Color.White.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "पे",
        color = Color.White,
        fontWeight = FontWeight.Black,
        fontSize = glyphSizeSp,
        lineHeight = glyphSizeSp,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun GooglePayBrandBadge(modifier: Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = Color.White,
    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(2.dp),
      contentAlignment = Alignment.Center,
    ) {
      val boxW = maxWidth
      val compact = boxW < 30.dp
      val gSize = if (compact) boxW * 0.72f else boxW * 0.48f
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        GoogleGVectorMark(modifier = Modifier.size(gSize))
        if (!compact) {
          Text(
            text = "Pay",
            color = Color(0xFF5F6368),
            fontWeight = FontWeight.SemiBold,
            fontSize = (boxW.value * 0.22f).coerceIn(7f, 11f).sp,
            lineHeight = (boxW.value * 0.24f).coerceIn(8f, 12f).sp,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun GoogleGVectorMark(modifier: Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val strokeW = w * 0.21f
    val pad = strokeW / 2f
    val arcSize = Size(w - strokeW, h - strokeW)
    val topLeft = Offset(pad, pad)

    // Red top arc
    drawArc(
      color = Color(0xFFEA4335),
      startAngle = 205f,
      sweepAngle = 112f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeW, cap = StrokeCap.Butt),
    )
    // Yellow left arc
    drawArc(
      color = Color(0xFFFBBC05),
      startAngle = 132f,
      sweepAngle = 78f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeW, cap = StrokeCap.Butt),
    )
    // Green bottom arc
    drawArc(
      color = Color(0xFF34A853),
      startAngle = 38f,
      sweepAngle = 98f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeW, cap = StrokeCap.Butt),
    )
    // Blue right arc
    drawArc(
      color = Color(0xFF4285F4),
      startAngle = 352f,
      sweepAngle = 52f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeW, cap = StrokeCap.Butt),
    )
    // Blue horizontal bar
    drawRect(
      color = Color(0xFF4285F4),
      topLeft = Offset(w * 0.50f, h * 0.50f - strokeW * 0.48f),
      size = Size(w * 0.48f, strokeW * 0.96f),
    )
  }
}

@Composable
private fun PaytmBrandBadge(modifier: Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = Color.White,
    border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
      contentAlignment = Alignment.Center,
    ) {
      val boxW = maxWidth
      val textSp = (boxW.value * 0.25f).coerceIn(7.5f, 12f).sp
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color(0xFF002970), fontWeight = FontWeight.Black)) { append("Pay") }
            withStyle(SpanStyle(color = Color(0xFF00BAF2), fontWeight = FontWeight.Black)) { append("tm") }
          },
          fontSize = textSp,
          lineHeight = textSp,
          maxLines = 1,
        )
        Canvas(modifier = Modifier.padding(top = 2.dp).size(width = boxW * 0.68f, height = 2.5.dp)) {
          drawRect(color = Color(0xFF002970), size = Size(size.width * 0.55f, size.height))
          drawRect(color = Color(0xFF00BAF2), topLeft = Offset(size.width * 0.55f, 0f), size = Size(size.width * 0.45f, size.height))
        }
      }
    }
  }
}

@Composable
private fun NaviUpiBrandBadge(modifier: Modifier) {
  BoxWithConstraints(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Brush.linearGradient(listOf(Color(0xFF0B132B), Color(0xFF132245)))),
    contentAlignment = Alignment.Center,
  ) {
    val boxW = maxWidth
    val compact = boxW < 30.dp
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      // Iconic Navi stylized geometric arch 'n' with mint accent dot
      Canvas(modifier = Modifier.size(if (compact) boxW * 0.62f else boxW * 0.46f)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.22f
        val path = Path().apply {
          moveTo(w * 0.18f, h * 0.90f)
          lineTo(w * 0.18f, h * 0.46f)
          cubicTo(w * 0.18f, h * 0.14f, w * 0.82f, h * 0.14f, w * 0.82f, h * 0.46f)
          lineTo(w * 0.82f, h * 0.90f)
        }
        drawPath(
          path = path,
          brush = Brush.linearGradient(listOf(Color(0xFF00E5A3), Color(0xFF00B4D8))),
          style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(
          color = Color.White,
          radius = stroke * 0.42f,
          center = Offset(w * 0.82f, h * 0.18f),
        )
      }
      if (!compact) {
        Text(
          text = "navi",
          color = Color(0xFF00E5A3),
          fontWeight = FontWeight.ExtraBold,
          fontSize = (boxW.value * 0.21f).coerceIn(7f, 10f).sp,
          lineHeight = (boxW.value * 0.22f).coerceIn(7f, 10f).sp,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun BhimUpiBrandBadge(modifier: Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = Color.White,
    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(2.dp),
      contentAlignment = Alignment.Center,
    ) {
      val boxW = maxWidth
      val boxH = maxHeight
      val compact = boxW < 30.dp
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        TwinUpiChevrons(modifier = Modifier.size(width = boxW * 0.62f, height = boxH * 0.42f))
        if (!compact) {
          Text(
            text = "BHIM",
            color = Color(0xFF0F172A),
            fontWeight = FontWeight.Black,
            fontSize = (boxW.value * 0.21f).coerceIn(6.5f, 10f).sp,
            lineHeight = (boxW.value * 0.22f).coerceIn(7f, 10f).sp,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun NpciUpiBrandBadge(modifier: Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = Color.White,
    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 2.dp),
      contentAlignment = Alignment.Center,
    ) {
      val boxW = maxWidth
      val boxH = maxHeight
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        TwinUpiChevrons(modifier = Modifier.size(width = boxW * 0.68f, height = boxH * 0.36f))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "UPI",
            color = Color(0xFF1E293B),
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            fontSize = (boxW.value * 0.31f).coerceIn(8.5f, 14f).sp,
            lineHeight = (boxW.value * 0.32f).coerceIn(9f, 14f).sp,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun TwinUpiChevrons(modifier: Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    // Left Saffron NPCI triangle chevron
    val saffron = Path().apply {
      moveTo(w * 0.08f, h * 0.08f)
      lineTo(w * 0.56f, h * 0.50f)
      lineTo(w * 0.08f, h * 0.92f)
      lineTo(w * 0.27f, h * 0.50f)
      close()
    }
    drawPath(saffron, color = Color(0xFFF47216))

    // Overlapping Emerald NPCI triangle chevron
    val emerald = Path().apply {
      moveTo(w * 0.42f, h * 0.08f)
      lineTo(w * 0.92f, h * 0.50f)
      lineTo(w * 0.42f, h * 0.92f)
      lineTo(w * 0.61f, h * 0.50f)
      close()
    }
    drawPath(emerald, color = Color(0xFF138808))
  }
}

@Composable
private fun RazorpayBrandBadge(modifier: Modifier) {
  BoxWithConstraints(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Brush.linearGradient(listOf(Color(0xFF072654), Color(0xFF0D3B7E)))),
    contentAlignment = Alignment.Center,
  ) {
    // Official Razorpay tilted electric blue polygon slash emblem
    Canvas(modifier = Modifier.fillMaxSize(0.70f)) {
      val w = size.width
      val h = size.height
      val whiteArm = Path().apply {
        moveTo(w * 0.24f, h * 0.92f)
        lineTo(w * 0.42f, h * 0.34f)
        lineTo(w * 0.58f, h * 0.34f)
        lineTo(w * 0.39f, h * 0.92f)
        close()
      }
      val razorSlice = Path().apply {
        moveTo(w * 0.42f, h * 0.66f)
        lineTo(w * 0.86f, h * 0.08f)
        lineTo(w * 0.72f, h * 0.92f)
        lineTo(w * 0.49f, h * 0.92f)
        lineTo(w * 0.61f, h * 0.44f)
        close()
      }
      drawPath(whiteArm, color = Color.White)
      drawPath(razorSlice, color = Color(0xFF3395FF))
    }
  }
}

@Composable
private fun CashfreeBrandBadge(modifier: Modifier) {
  BoxWithConstraints(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Brush.linearGradient(listOf(Color(0xFF2B1055), Color(0xFF4C1D95)))),
    contentAlignment = Alignment.Center,
  ) {
    // Stylized geometric interlocking C chevron emblem in Cashfree cyan + white
    Canvas(modifier = Modifier.fillMaxSize(0.68f)) {
      val w = size.width
      val h = size.height
      val outerC = Path().apply {
        moveTo(w * 0.86f, h * 0.26f)
        lineTo(w * 0.44f, h * 0.12f)
        lineTo(w * 0.12f, h * 0.50f)
        lineTo(w * 0.44f, h * 0.88f)
        lineTo(w * 0.86f, h * 0.74f)
      }
      drawPath(
        outerC,
        color = Color(0xFF00D1B2),
        style = Stroke(width = w * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
      drawCircle(color = Color.White, radius = w * 0.12f, center = Offset(w * 0.54f, h * 0.50f))
    }
  }
}

@Composable
private fun CodBrandBadge(modifier: Modifier) {
  BoxWithConstraints(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Brush.linearGradient(listOf(Color(0xFF15803D), Color(0xFF16A34A)))),
    contentAlignment = Alignment.Center,
  ) {
    val boxW = maxWidth
    val boxH = maxHeight
    val compact = boxW < 30.dp
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Canvas(modifier = Modifier.size(width = boxW * 0.66f, height = boxH * 0.44f)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
          color = Color.White,
          topLeft = Offset(w * 0.04f, h * 0.10f),
          size = Size(w * 0.92f, h * 0.80f),
          cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
          style = Stroke(width = h * 0.14f),
        )
        drawCircle(
          color = Color(0xFFDCFCE7),
          radius = h * 0.20f,
          center = Offset(w * 0.50f, h * 0.50f),
        )
      }
      if (!compact) {
        Text(
          text = "CASH",
          color = Color.White,
          fontWeight = FontWeight.ExtraBold,
          fontSize = (boxW.value * 0.20f).coerceIn(6.5f, 9f).sp,
          lineHeight = (boxW.value * 0.22f).coerceIn(7f, 9.5f).sp,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun WhatsAppBrandBadge(modifier: Modifier) {
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Brush.linearGradient(listOf(Color(0xFF25D366), Color(0xFF128C7E)))),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize(0.68f)) {
      val w = size.width
      val h = size.height
      // Speech bubble ring
      drawArc(
        color = Color.White,
        startAngle = 148f,
        sweepAngle = 320f,
        useCenter = false,
        topLeft = Offset(w * 0.08f, h * 0.08f),
        size = Size(w * 0.84f, h * 0.84f),
        style = Stroke(width = w * 0.14f, cap = StrokeCap.Round),
      )
      // Tail
      val tail = Path().apply {
        moveTo(w * 0.20f, h * 0.72f)
        lineTo(w * 0.06f, h * 0.94f)
        lineTo(w * 0.34f, h * 0.84f)
        close()
      }
      drawPath(tail, color = Color.White)
      // Inner handset arc
      drawArc(
        color = Color.White,
        startAngle = 25f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(w * 0.28f, h * 0.28f),
        size = Size(w * 0.44f, h * 0.44f),
        style = Stroke(width = w * 0.13f, cap = StrokeCap.Round),
      )
    }
  }
}
