package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.Base64ImagePayload
import com.example.R
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.Product
import com.example.data.model.ShopConfig
import com.example.ui.theme.PriceTypography
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

private val MediaImagePlaceholder = ColorPainter(Color(0xFFF3EFEA))

fun resolveDrawableRes(name: String): Int? =
  when (name) {
    "img_hero_gifts" -> R.drawable.img_hero_gifts_1796894037724
    "img_hero_sublimation" -> R.drawable.img_hero_sublimation_1796894052830
    "img_couple_promo" -> R.drawable.img_couple_promo_1796894052670
    "img_hamper_promo" -> R.drawable.img_hamper_promo_1796894055334
    "ic_gift_logo" -> R.drawable.ic_gift_logo_1796894038590
    "ic_a1_logo" -> R.drawable.ic_a1_launcher_art_1797255021771
    "img_a1_splash" -> R.drawable.img_ajab_bazaar_splash
    else -> null
  }

fun categoryIconFor(iconName: String): ImageVector =
  when (iconName.lowercase()) {
    "gift" -> Icons.Outlined.CardGiftcard
    "photo" -> Icons.Outlined.PhotoCamera
    "layers" -> Icons.Outlined.Layers
    "tile" -> Icons.Outlined.GridView
    "mug" -> Icons.Outlined.LocalCafe
    "shirt" -> Icons.Outlined.Checkroom
    "frame" -> Icons.Outlined.FilterFrames
    "lamp" -> Icons.Outlined.Lightbulb
    "hamper" -> Icons.Outlined.Redeem
    "heart" -> Icons.Outlined.FavoriteBorder
    "cake" -> Icons.Outlined.Cake
    "rings" -> Icons.Outlined.VolunteerActivism
    "celebration" -> Icons.Outlined.Celebration
    "sparkle" -> Icons.Outlined.AutoAwesome
    "briefcase" -> Icons.Outlined.WorkOutline
    "toys" -> Icons.Outlined.Toys
    "home" -> Icons.Outlined.Wallpaper
    else -> Icons.Outlined.CardGiftcard
  }

fun buildGiftMediaImageRequest(
  context: Context,
  density: androidx.compose.ui.unit.Density,
  imageUri: String?,
  imageResName: String?,
  targetWidthDp: Dp = 200.dp,
  targetHeightDp: Dp = 200.dp,
): ImageRequest? {
  val resId = imageResName?.let(::resolveDrawableRes)
  val cleanUri = imageUri?.trim()?.takeIf { it.isNotEmpty() }
  val targetWPx = with(density) { targetWidthDp.roundToPx().coerceIn(48, 1200) }
  val targetHPx = with(density) { targetHeightDp.roundToPx().coerceIn(48, 1200) }
  return when {
    cleanUri != null && cleanUri.startsWith("data:image", ignoreCase = true) -> {
      val cacheKey = "b64_${cleanUri.length}_${cleanUri.hashCode()}"
      ImageRequest.Builder(context)
        .data(Base64ImagePayload(cacheKey = cacheKey, dataUri = cleanUri))
        .memoryCacheKey("${cacheKey}_${targetWPx}x${targetHPx}")
        .size(targetWPx, targetHPx)
        .precision(Precision.INEXACT)
        .scale(Scale.FILL)
        .apply { if (resId != null) error(resId) }
        .crossfade(false)
        .build()
    }
    cleanUri != null -> {
      val cacheKey = "uri_${cleanUri.hashCode()}_${cleanUri.length}"
      ImageRequest.Builder(context)
        .data(cleanUri)
        .memoryCacheKey("${cacheKey}_${targetWPx}x${targetHPx}")
        .size(targetWPx, targetHPx)
        .precision(Precision.INEXACT)
        .scale(Scale.FILL)
        .apply { if (resId != null) error(resId) }
        .crossfade(false)
        .build()
    }
    resId != null -> {
      ImageRequest.Builder(context)
        .data(resId)
        .memoryCacheKey("res_${resId}_${targetWPx}x${targetHPx}")
        .size(targetWPx, targetHPx)
        .precision(Precision.INEXACT)
        .scale(Scale.FILL)
        .crossfade(false)
        .build()
    }
    else -> null
  }
}

@Composable
fun GiftMediaImage(
  imageUri: String?,
  imageResName: String?,
  contentDescription: String,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  targetWidthDp: Dp = 200.dp,
  targetHeightDp: Dp = 200.dp,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val resId = remember(imageResName) { imageResName?.let(::resolveDrawableRes) }
  val cleanUri = remember(imageUri) { imageUri?.trim()?.takeIf { it.isNotEmpty() } }

  val imageRequest =
    remember(cleanUri, resId, targetWidthDp, targetHeightDp, density, context) {
      buildGiftMediaImageRequest(
        context = context,
        density = density,
        imageUri = cleanUri,
        imageResName = imageResName,
        targetWidthDp = targetWidthDp,
        targetHeightDp = targetHeightDp,
      )
    }

  if (imageRequest != null) {
    AsyncImage(
      model = imageRequest,
      contentDescription = contentDescription,
      placeholder = MediaImagePlaceholder,
      modifier = modifier,
      contentScale = contentScale,
    )
  } else {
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

@Composable
fun OrderItemThumbnailRow(
  item: OrderItem,
  fallbackProduct: Product?,
  modifier: Modifier = Modifier,
  thumbnailSize: Dp = 56.dp,
  onCustomPhotoClick: ((String) -> Unit)? = null,
  customPhotoTrailing: (@Composable (String) -> Unit)? = null,
) {
  val thumbUri = remember(item.imageUri, fallbackProduct?.imageUris) {
    item.imageUri.ifBlank { fallbackProduct?.imageUris?.firstOrNull().orEmpty() }.ifBlank { null }
  }
  val thumbRes = remember(item.imageResName, fallbackProduct?.imageResNames) {
    item.imageResName.ifBlank { fallbackProduct?.imageResNames?.firstOrNull().orEmpty() }.ifBlank { null }
  }

  Surface(
    color = Color(0xFFFAFAF9),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GiftMediaImage(
          imageUri = thumbUri,
          imageResName = thumbRes,
          contentDescription = item.productName,
          modifier = Modifier.size(thumbnailSize).clip(RoundedCornerShape(8.dp)),
          targetWidthDp = thumbnailSize,
          targetHeightDp = thumbnailSize,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = item.productName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "Qty: ${item.quantity} × ₹${item.unitPrice.toInt()} = ₹${(item.unitPrice * item.quantity).toInt()}",
            style = PriceTypography.ledgerAmount,
            color = MaterialTheme.colorScheme.primary,
          )
          if (item.customMessage.isNotBlank()) {
            Text(
              text = "Custom: \"${item.customMessage}\"",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF57534E),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      if (item.customPhotoUris.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(item.customPhotoUris) { photoUri ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              val imgMod =
                if (onCustomPhotoClick != null) {
                  Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).clickable { onCustomPhotoClick(photoUri) }
                } else {
                  Modifier.size(44.dp).clip(RoundedCornerShape(6.dp))
                }
              GiftMediaImage(
                imageUri = photoUri,
                imageResName = null,
                contentDescription = "Customer Custom Photo",
                modifier = imgMod,
                targetWidthDp = 56.dp,
                targetHeightDp = 56.dp,
              )
              if (customPhotoTrailing != null) {
                customPhotoTrailing(photoUri)
              }
            }
          }
        }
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

fun copyToClipboard(context: Context, label: String, text: String) {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  cm.setPrimaryClip(ClipData.newPlainText(label, text))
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

enum class UpiAppBrand(
  val label: String,
  val packageName: String,
  val mark: String,
  val primaryColor: Color,
  val secondaryColor: Color,
) {
  NAVI("Navi UPI", "com.naviapp", "N", Color(0xFF00C2A8), Color(0xFF0F172A)),
  PHONEPE("PhonePe", "com.phonepe.app", "Pe", Color(0xFF5F259F), Color(0xFF3B136B)),
  GPAY("GPay", "com.google.android.apps.nbu.paisa.user", "G", Color(0xFF1A73E8), Color(0xFF34A853)),
  PAYTM("Paytm", "net.one97.paytm", "Pay", Color(0xFF002970), Color(0xFF00BAF2)),
  BHIM("BHIM", "in.org.npci.upiapp", "₹>", Color(0xFF00796B), Color(0xFFFF8F00)),
}

fun buildUpiDeepLink(upiId: String, payeeName: String, amount: Double, orderId: String): String {
  val encodedName = Uri.encode(payeeName)
  val encodedNote = Uri.encode("Order $orderId - A1 AJAB BAZAAR GIFT")
  return "upi://pay?pa=${Uri.encode(upiId)}&pn=$encodedName&am=${String.format(Locale.US, "%.2f", amount)}&cu=INR&tn=$encodedNote"
}

fun launchUpiAppIntent(
  context: Context,
  upiUrl: String,
  brand: UpiAppBrand? = null,
  onStatus: (String) -> Unit = {},
) {
  val uri = Uri.parse(upiUrl)
  if (brand != null) {
    val targeted = Intent(Intent.ACTION_VIEW, uri).apply {
      setPackage(brand.packageName)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching { context.startActivity(targeted) }.isSuccess
    if (launched) {
      onStatus("Opening ${brand.label} for payment...")
      return
    }
  }
  val generic = Intent(Intent.ACTION_VIEW, uri).apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  val chooserOpened =
    runCatching {
      context.startActivity(Intent.createChooser(generic, "Pay securely with UPI App").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
  if (chooserOpened) {
    if (brand != null) {
      onStatus("${brand.label} app not found on device — choose another UPI app.")
    }
  } else {
    onStatus("No UPI app detected on this phone. Scan the QR code or pay via ${uri.getQueryParameter("pa")}.")
  }
}

// Authentic brand logos for UpiAppBrand & PaymentMethod are defined in PaymentBrandLogos.kt.

@Composable
fun UpiAppLaunchGrid(
  upiUrl: String,
  preferredBrand: UpiAppBrand? = null,
  onBeforeLaunch: () -> Boolean = { true },
  onLaunchStatus: (String) -> Unit = {},
) {
  val context = LocalContext.current
  val ordered = remember(preferredBrand) {
    if (preferredBrand == null) UpiAppBrand.entries
    else listOf(preferredBrand) + UpiAppBrand.entries.filter { it != preferredBrand }
  }
  LazyRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    items(ordered, key = { it.name }) { app ->
      val highlighted = app == preferredBrand
      Surface(
        color = if (highlighted) app.primaryColor.copy(alpha = 0.12f) else Color(0xFFF8FAFC),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, if (highlighted) app.primaryColor else Color(0xFFE2E8F0)),
        modifier = Modifier.clickable {
          if (onBeforeLaunch()) {
            launchUpiAppIntent(context, upiUrl, app, onLaunchStatus)
          }
        },
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          UpiAppBrandLogo(app = app, modifier = Modifier.size(34.dp))
          Text(
            app.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlighted) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

/**
 * Generates an app deep link that opens directly in any device with this APK installed,
 * embedding key metadata so even seller-added products reconstruct cleanly if absent locally.
 */
fun buildProductShareDeepLink(product: Product): String =
  Uri.Builder()
    .scheme("ajabbazaar")
    .authority("product")
    .appendPath(product.id)
    .appendQueryParameter("name", product.name.take(90))
    .appendQueryParameter("price", product.price.toInt().toString())
    .appendQueryParameter("mrp", product.mrp.toInt().toString())
    .appendQueryParameter("cat", product.categoryId)
    .appendQueryParameter("seller", product.sellerName.take(40))
    .appendQueryParameter("custom", if (product.isCustomizable) "1" else "0")
    .appendQueryParameter("photo", if (product.allowPhotoUpload) "1" else "0")
    .appendQueryParameter("res", product.imageResNames.firstOrNull().orEmpty())
    .appendQueryParameter("desc", product.description.take(180))
    .build()
    .toString()

fun shareProductCatalogLink(context: Context, product: Product, shopConfig: ShopConfig) {
  val deepLink = buildProductShareDeepLink(product)
  val webUrl = "${shopConfig.websiteUrl.trimEnd('/')}/product/${product.id}"
  val text =
    """
    |🎁 *${product.name}*
    |Price: ₹${product.price.toInt()} ${if (product.mrp > product.price) "(MRP ₹${product.mrp.toInt()} • ${product.discountPercent}% OFF)" else ""}
    |Sold by: ${product.sellerName}
    |
    |📲 Open directly in *${shopConfig.shopName}* App:
    |$deepLink
    |
    |🌐 Store Link: $webUrl
    """.trimMargin()
  runCatching {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "${product.name} - ${shopConfig.shopName}")
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(Intent.createChooser(intent, "Share Gift Product").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}

fun shareFullStoreCatalogLink(context: Context, shopConfig: ShopConfig, productCount: Int) {
  val catalogDeepLink = "ajabbazaar://catalog?shop=${Uri.encode(shopConfig.shopName)}"
  val text =
    """
    |🛍️ *${shopConfig.shopName} Gift Catalog ($productCount Gifts)*
    |${shopConfig.tagline} • Verified Owner: ${shopConfig.ownerName}
    |
    |📲 Open Catalog directly in the Android App:
    |$catalogDeepLink
    |
    |🌐 Store Website: ${shopConfig.websiteUrl}
    |🔗 Short Link: ${shopConfig.shortUrl}
    """.trimMargin()
  runCatching {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "${shopConfig.shopName} - Full Gift Catalog")
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(Intent.createChooser(intent, "Share Full Store Catalog").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}

fun shareImageUriFile(context: Context, uriString: String, title: String) {
  runCatching {
    val uri = Uri.parse(uriString)
    val shareUri =
      if (uri.scheme == "file" && uri.path != null) {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(uri.path!!))
      } else {
        uri
      }
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_STREAM, shareUri)
        putExtra(Intent.EXTRA_TEXT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(Intent.createChooser(intent, "Save / Share Photo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}

fun shareShippingLabelPng(context: Context, order: Order, shopConfig: ShopConfig, labelSizeKey: String) {
  runCatching {
    val isCompact = labelSizeKey == "7.5x12.5"
    val w = if (isCompact) 750 else 800
    val h = if (isCompact) 1250 else 1200
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.drawColor(AndroidColor.WHITE)

    val borderPaint = Paint().apply {
      color = AndroidColor.BLACK
      style = Paint.Style.STROKE
      strokeWidth = 6f
    }
    c.drawRect(18f, 18f, w - 18f, h - 18f, borderPaint)

    val titlePaint = Paint().apply {
      color = AndroidColor.BLACK
      textSize = 40f
      typeface = Typeface.DEFAULT_BOLD
      isAntiAlias = true
    }
    val bodyPaint = Paint().apply {
      color = AndroidColor.DKGRAY
      textSize = 26f
      isAntiAlias = true
    }
    val boldPaint = Paint().apply {
      color = AndroidColor.BLACK
      textSize = 28f
      typeface = Typeface.DEFAULT_BOLD
      isAntiAlias = true
    }

    var y = 78f
    c.drawText(shopConfig.shopName, 40f, y, titlePaint)
    y += 42f
    c.drawText("FROM: ${shopConfig.address.take(48)} (${shopConfig.senderPincode})", 40f, y, bodyPaint)
    y += 30f
    c.drawLine(30f, y, w - 30f, y, borderPaint)

    y += 50f
    c.drawText("SHIP TO: ${order.customerName}", 40f, y, boldPaint)
    y += 38f
    c.drawText("Phone: ${order.customerPhone}", 40f, y, bodyPaint)
    y += 38f
    c.drawText("${order.address.take(44)}, ${order.city} - ${order.pincode}", 40f, y, bodyPaint)
    y += 34f
    c.drawLine(30f, y, w - 30f, y, borderPaint)

    y += 52f
    val awbCode = order.awbNumber.ifBlank { order.id }
    c.drawText("Courier: ${order.courierPartner.ifBlank { "Standard Express" }} (${order.deliveryType})", 40f, y, boldPaint)
    y += 38f
    c.drawText("AWB: $awbCode | Wt: ${order.packageWeightGrams}g | ${order.packageDimensions}", 40f, y, bodyPaint)
    y += 34f

    // Barcode strip
    val barPaint = Paint().apply { color = AndroidColor.BLACK; style = Paint.Style.FILL }
    var bx = 46f
    val barBottom = y + 110f
    awbCode.forEachIndexed { idx, ch ->
      val code = abs(ch.code * 31 + idx * 17)
      val barW = ((code % 4) + 2) * 5f
      if (bx + barW < w - 46f) {
        c.drawRect(bx, y + 10f, bx + barW, barBottom, barPaint)
      }
      bx += barW + ((code % 3) + 1) * 4f
    }

    y = barBottom + 60f
    c.drawLine(30f, y - 24f, w - 30f, y - 24f, borderPaint)
    val codBanner =
      if (order.paymentMethod == PaymentMethod.COD && order.paymentStatus != PaymentStatus.PAID) {
        "COD COLLECT: INR ${order.totalAmount.toInt()}"
      } else {
        "PREPAID ORDER - DO NOT COLLECT CASH"
      }
    c.drawText(codBanner, 40f, y + 20f, titlePaint)
    y += 70f
    c.drawText("Items (${order.items.sumOf { it.quantity }}):", 40f, y, boldPaint)
    order.items.take(6).forEach { item ->
      y += 36f
      c.drawText("- ${item.productName.take(40)} x${item.quantity}", 48f, y, bodyPaint)
    }

    val file = File(context.cacheDir, "shipping_label_${order.id}.png")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Shipping Label ${order.id} ($labelSizeKey)")
        putExtra(Intent.EXTRA_TEXT, "Shipping Label for ${order.id} (${order.customerName}) • $labelSizeKey")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(Intent.createChooser(intent, "Print / Download Label PNG").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}

fun shareOrderReceiptText(context: Context, order: Order, shopName: String) {
  val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(order.createdAt))
  val itemsText = order.items.joinToString("\n") {
    "• ${it.productName} x${it.quantity} = ₹${(it.unitPrice * it.quantity).toInt()}" +
      if (it.customMessage.isNotBlank()) " [Msg: ${it.customMessage}]" else ""
  }
  val discountLine =
    if (order.onlineDiscount > 0.0) {
      "\n    |${order.onlineDiscountLabel.ifBlank { "Online Pay Discount" }}: -₹${order.onlineDiscount.toInt()}"
    } else ""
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
    |Delivery: ${if (order.deliveryFee == 0.0) "FREE" else "₹${order.deliveryFee.toInt()}"}$discountLine
    |Total Payable: ₹${order.totalAmount.toInt()}
    |Payment: ${order.paymentMethod.label} (${order.paymentStatus.label})
    |Status: ${order.status.label}
    """.trimMargin()

  runCatching {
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
