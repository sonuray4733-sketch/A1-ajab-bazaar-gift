package com.example.ui.modals

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.SaveFeedbackState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SellerProductEditorDialog(
  initial: Product?,
  seller: SellerAccount,
  canAddVideo: Boolean,
  categories: List<CategoryItem>,
  onPersistMedia: (Uri) -> String,
  onSave: (Product) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var subtitle by remember { mutableStateOf(initial?.subtitle.orEmpty()) }
  var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
  var price by remember { mutableStateOf(initial?.price?.toInt()?.toString().orEmpty()) }
  var mrp by remember { mutableStateOf(initial?.mrp?.toInt()?.toString().orEmpty()) }
  var stock by remember { mutableStateOf((initial?.stock ?: 20).toString()) }
  var catId by remember { mutableStateOf(initial?.categoryId ?: (categories.firstOrNull()?.id ?: "cat_photo")) }
  var isCustom by remember { mutableStateOf(initial?.isCustomizable ?: true) }
  var allowPhoto by remember { mutableStateOf(initial?.allowPhotoUpload ?: true) }
  var deliveryRule by remember { mutableStateOf(initial?.deliveryRule ?: DeliveryRule.DEFAULT) }
  var customCharge by remember { mutableStateOf((initial?.customDeliveryCharge ?: 0.0).toInt().toString()) }
  var paymentMode by remember { mutableStateOf(initial?.paymentMode ?: ProductPaymentMode.ALL) }
  var imageUris by remember { mutableStateOf(initial?.imageUris.orEmpty()) }
  var videoUrl by remember { mutableStateOf(initial?.videoUrl.orEmpty()) }
  var weight by remember { mutableStateOf((initial?.weightGrams ?: 350).toString()) }
  var weightUnit by remember { mutableStateOf(initial?.weightUnit ?: "gm") }
  var length by remember { mutableStateOf((initial?.lengthCm ?: 20).toString()) }
  var width by remember { mutableStateOf((initial?.widthCm ?: 15).toString()) }
  var height by remember { mutableStateOf((initial?.heightCm ?: 10).toString()) }
  var pkgType by remember { mutableStateOf(initial?.packageType ?: PackageType.BOX) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
    if (uris.isNotEmpty()) imageUris = (imageUris + uris.map(onPersistMedia)).distinct()
  }
  val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) videoUrl = onPersistMedia(uri)
  }

  val scope = rememberCoroutineScope()
  var isSaving by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (initial == null) "Add Seller Gift Product" else "Edit Gift Product") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 450.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          Surface(
            color = Color(0xFFFEF3C7),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = Color(0xFFB45309))
              Text(
                "Review Policy: Seller-added or edited products are checked by the Store Owner and go live within 7–24 hours after approval.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF92400E),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
        if (validationError.isNotBlank()) {
          item {
            InlineSaveFeedbackBanner(state = SaveFeedbackState.Error(validationError), onDismiss = { validationError = "" })
          }
        }
        item {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Title *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = mrp, onValueChange = { mrp = it.filter { c -> c.isDigit() } }, label = { Text("MRP ₹") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() } }, label = { Text("Sale Price ₹ *") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = stock, onValueChange = { stock = it.filter { c -> c.isDigit() } }, label = { Text("Stock") }, modifier = Modifier.weight(1f))
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { c ->
              FilterChip(selected = catId == c.id, onClick = { catId = c.id }, label = { Text(c.name, style = MaterialTheme.typography.labelSmall) })
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = isCustom, onClick = { isCustom = !isCustom }, label = { Text("Custom Msg") })
            FilterChip(selected = allowPhoto, onClick = { allowPhoto = !allowPhoto }, label = { Text("Photo Upload") })
          }
          OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Upload Multi-Images (${imageUris.size})")
          }
          if (canAddVideo) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text("Video URL (MP4/YouTube)") }, modifier = Modifier.weight(1f))
              OutlinedButton(onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }) { Text("Pick") }
            }
          } else {
            Text("Video uploads are locked by Owner permissions.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF78716C))
          }
          Text("Delivery & Payment Rules", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DeliveryRule.entries) { dr -> FilterChip(selected = deliveryRule == dr, onClick = { deliveryRule = dr }, label = { Text(dr.label) }) }
          }
          if (deliveryRule == DeliveryRule.CUSTOM) {
            OutlinedTextField(value = customCharge, onValueChange = { customCharge = it.filter { c -> c.isDigit() } }, label = { Text("Custom Delivery ₹") }, modifier = Modifier.fillMaxWidth())
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ProductPaymentMode.entries) { pm -> FilterChip(selected = paymentMode == pm, onClick = { paymentMode = pm }, label = { Text(pm.label, style = MaterialTheme.typography.labelSmall) }) }
          }
          Text("Parcel Logistics", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() } }, label = { Text("Weight") }, modifier = Modifier.weight(1f))
            FilterChip(selected = weightUnit == "gm", onClick = { weightUnit = "gm" }, label = { Text("gm") })
            FilterChip(selected = weightUnit == "kg", onClick = { weightUnit = "kg" }, label = { Text("kg") })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = length, onValueChange = { length = it.filter { c -> c.isDigit() } }, label = { Text("L(cm)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = width, onValueChange = { width = it.filter { c -> c.isDigit() } }, label = { Text("W(cm)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = height, onValueChange = { height = it.filter { c -> c.isDigit() } }, label = { Text("H(cm)") }, modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PackageType.entries.forEach { pt ->
              FilterChip(selected = pkgType == pt, onClick = { pkgType = pt }, label = { Text(pt.label) })
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isSaving,
        onClick = {
          if (isSaving) return@Button
          val pVal = price.toDoubleOrNull() ?: 0.0
          if (name.isBlank()) {
            validationError = "Please enter a Product Title."
            return@Button
          }
          if (pVal <= 0.0) {
            validationError = "Please enter a valid Sale Price greater than ₹0."
            return@Button
          }
          validationError = ""
          scope.launch {
            isSaving = true
            delay(180)
            onSave(
              (initial ?: Product(id = "prod_${System.currentTimeMillis()}", name = "", description = "", categoryId = catId, sellerId = seller.id, sellerName = seller.shopName, price = pVal, mrp = pVal))
                .copy(
                  name = name.trim(),
                  subtitle = subtitle.trim(),
                  description = desc.trim(),
                  categoryId = catId,
                  sellerId = seller.id,
                  sellerName = seller.shopName,
                  price = pVal,
                  mrp = (mrp.toDoubleOrNull() ?: pVal).coerceAtLeast(pVal),
                  stock = stock.toIntOrNull() ?: 10,
                  isCustomizable = isCustom,
                  allowPhotoUpload = allowPhoto,
                  deliveryRule = deliveryRule,
                  customDeliveryCharge = customCharge.toDoubleOrNull() ?: 0.0,
                  paymentMode = paymentMode,
                  imageResNames = initial?.imageResNames ?: listOf("img_hero_sublimation"),
                  imageUris = imageUris,
                  videoUrl = if (canAddVideo) videoUrl.trim() else "",
                  weightGrams = weight.toIntOrNull() ?: 350,
                  weightUnit = weightUnit,
                  lengthCm = length.toIntOrNull() ?: 20,
                  widthCm = width.toIntOrNull() ?: 15,
                  heightCm = height.toIntOrNull() ?: 10,
                  packageType = pkgType,
                )
            )
            isSaving = false
          }
        }
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
          Spacer(Modifier.width(6.dp))
          Text("Submitting...")
        } else {
          Text("Submit for 7–24h Review")
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } },
  )
}
