package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.Order
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

fun resolveDrawableRes(name: String): Int? =
  when (name) {
    "img_hero_gifts" -> R.drawable.img_hero_gifts_1796894037724
    "img_hero_sublimation" -> R.drawable.img_hero_sublimation_1796894052830
    "img_couple_promo" -> R.drawable.img_couple_promo_1796894052670
    "img_hamper_promo" -> R.drawable.img_hamper_promo_1796894055334
    "ic_gift_logo" -> R.drawable.ic_gift_logo_1796894038590
    else -> null
  }

fun categoryIconFor(iconName: String): ImageVector =
  when (iconName.lowercase()) {
    "gift" -> Icons.Rounded.CardGiftcard
    "photo" -> Icons.Rounded.PhotoCamera
    "layers" -> Icons.Rounded.Layers
    "tile" -> Icons.Rounded.GridView
    "mug" -> Icons.Rounded.Coffee
    "shirt" -> Icons.Rounded.Checkroom
    "frame" -> Icons.Rounded.CropOriginal
    "lamp" -> Icons.Rounded.Lightbulb
    "hamper" -> Icons.Rounded.Redeem
    "heart" -> Icons.Rounded.Favorite
    "cake" -> Icons.Rounded.Cake
    "rings" -> Icons.Rounded.VolunteerActivism
    "celebration" -> Icons.Rounded.Celebration
    "sparkle" -> Icons.Rounded.AutoAwesome
    "briefcase" -> Icons.Rounded.WorkOutline
    "toys" -> Icons.Rounded.Toys
    "home" -> Icons.Rounded.Home
    else -> Icons.Rounded.CardGiftcard
  }

@Composable
fun GiftMediaImage(
  imageUri: String?,
  imageResName: String?,
  contentDescription: String,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
) {
  val resId = remember(imageResName) { imageResName?.let(::resolveDrawableRes) }
  when {
    !imageUri.isNullOrBlank() -> {
      AsyncImage(
        model = imageUri,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
      )
    }
    resId != null -> {
      Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
      )
    }
    else -> {
      Box(
        modifier = modifier.background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.CardGiftcard,
          contentDescription = contentDescription,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(36.dp),
        )
      }
    }
  }
}

/**
 * Deterministic crisp QR-style matrix graphic for UPI / Store Website QR / Labels.
 */
@Composable
fun DeterministicQrMatrix(
  payload: String,
  modifier: Modifier = Modifier,
  darkColor: Color = Color(0xFF111827),
  lightColor: Color = Color.White,
) {
  val gridSize = 21
  val matrix =
    remember(payload) {
      val grid = Array(gridSize) { BooleanArray(gridSize) }
      fun drawFinder(top: Int, left: Int) {
        for (r in 0..6) {
          for (c in 0..6) {
            val border = r == 0 || r == 6 || c == 0 || c == 6
            val center = r in 2..4 && c in 2..4
            grid[top + r][left + c] = border || center
          }
        }
      }
      drawFinder(0, 0)
      drawFinder(0, gridSize - 7)
      drawFinder(gridSize - 7, 0)

      var seed = payload.hashCode().toLong() and 0xFFFFFFFFL
      if (seed == 0L) seed = 987654321L
      for (r in 0 until gridSize) {
        for (c in 0 until gridSize) {
          val inTopLeft = r < 8 && c < 8
          val inTopRight = r < 8 && c >= gridSize - 8
          val inBottomLeft = r >= gridSize - 8 && c < 8
          if (!inTopLeft && !inTopRight && !inBottomLeft) {
            seed = (seed * 1664525L + 1013904223L) and 0xFFFFFFFFL
            grid[r][c] = ((seed shr 16) and 1L) == 1L
          }
        }
      }
      grid
    }

  Canvas(modifier = modifier.background(lightColor)) {
    val cell = size.width / gridSize
    for (r in 0 until gridSize) {
      for (c in 0 until gridSize) {
        if (matrix[r][c]) {
          drawRect(
            color = darkColor,
            topLeft = Offset(c * cell, r * cell),
            size = Size(cell + 0.4f, cell + 0.4f),
          )
        }
      }
    }
  }
}

@Composable
fun DeterministicBarcode(
  code: String,
  modifier: Modifier = Modifier,
) {
  val bars =
    remember(code) {
      val list = mutableListOf<Int>()
      val safe = code.ifBlank { "ABG000000" }
      safe.forEachIndexed { idx, ch ->
        val v = abs(ch.code * 31 + idx * 17)
        list.add((v % 3) + 1)
        list.add(((v / 3) % 2) + 1)
        list.add(((v / 7) % 3) + 1)
      }
      list
    }

  Canvas(modifier = modifier.background(Color.White)) {
    val totalUnits = bars.sum().coerceAtLeast(1)
    val unitWidth = size.width / totalUnits
    var x = 0f
    bars.forEachIndexed { idx, units ->
      val w = units * unitWidth
      if (idx % 2 == 0) {
        drawRect(color = Color.Black, topLeft = Offset(x, 0f), size = Size(w, size.height))
      }
      x += w
    }
  }
}

fun openExternalUrl(context: Context, url: String) {
  runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
  }
}

fun openWhatsAppMessage(context: Context, phone: String, message: String) {
  val digits = phone.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
  val encoded = Uri.encode(message)
  openExternalUrl(context, "https://wa.me/$digits?text=$encoded")
}

fun dialStorePhone(context: Context, phone: String) {
  runCatching {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
  }
}

fun buildUpiDeepLink(upiId: String, payeeName: String, amount: Double, orderId: String): String {
  val encodedName = Uri.encode(payeeName)
  val encodedNote = Uri.encode("Order $orderId - A1 AJAB BAZAAR GIFT")
  return "upi://pay?pa=${Uri.encode(upiId)}&pn=$encodedName&am=${String.format(Locale.US, "%.2f", amount)}&cu=INR&tn=$encodedNote"
}

fun shareOrderReceiptText(context: Context, order: Order, shopName: String) {
  val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(order.createdAt))
  val itemsText = order.items.joinToString("\n") {
    "• ${it.productName} x${it.quantity} = ₹${(it.unitPrice * it.quantity).toInt()}" +
      if (it.customMessage.isNotBlank()) " [Msg: ${it.customMessage}]" else ""
  }
  val text =
    """
    |$shopName - ORDER RECEIPT
    |Order ID: ${order.id}
    |Date: $dateStr
    |Customer: ${order.customerName} (${order.customerPhone})
    |Address: ${order.address}, ${order.city} - ${order.pincode}
    |
    |Items:
    |$itemsText
    |
    |Subtotal: ₹${order.subtotal.toInt()}
    |Delivery: ${if (order.deliveryFee == 0.0) "FREE" else "₹${order.deliveryFee.toInt()}"}
    |Total Payable: ₹${order.totalAmount.toInt()}
    |Payment: ${order.paymentMethod.label} (${order.paymentStatus.label})
    |Status: ${order.status.label}
    """.trimMargin()

  runCatching {
    // Also render crisp receipt PNG to cache for reference
    val bmp = Bitmap.createBitmap(720, 420, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.drawColor(AndroidColor.WHITE)
    val paint = Paint().apply {
      color = AndroidColor.BLACK
      textSize = 26f
      isAntiAlias = true
    }
    c.drawText("$shopName - RECEIPT", 32f, 52f, paint)
    paint.textSize = 20f
    c.drawText("Order: ${order.id} | Total: INR ${order.totalAmount.toInt()}", 32f, 100f, paint)
    c.drawText("Customer: ${order.customerName} (${order.customerPhone})", 32f, 140f, paint)
    val file = File(context.cacheDir, "receipt_${order.id}.png")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Order Receipt ${order.id}")
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(Intent.createChooser(intent, "Share / Save Order Receipt").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}
