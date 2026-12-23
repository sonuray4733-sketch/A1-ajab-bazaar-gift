package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.repository.StoreRepository
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.SaveFeedbackState
import com.example.ui.components.SellerPayoutBreakdownCard
import com.example.ui.components.copyToClipboard
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WhatsAppGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AdminCategoriesTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onSaveCategory: (CategoryItem) -> Unit,
  onDeleteCategory: (String) -> Unit,
  onMoveCategory: (String, Int) -> Unit,
  onPersistMedia: (Uri) -> String,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.CATEGORIES_MANAGE)) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("You do not have permission (categories:manage) to manage categories.")
    }
    return
  }

  var editingCat by remember { mutableStateOf<CategoryItem?>(null) }
  var name by remember { mutableStateOf("") }
  var iconName by remember { mutableStateOf("gift") }
  var thumbUri by remember { mutableStateOf("") }
  var bannerImgUri by remember { mutableStateOf("") }
  var bannerTitle by remember { mutableStateOf("") }
  var bannerSubtitle by remember { mutableStateOf("") }
  var badge by remember { mutableStateOf("") }
  var tagline by remember { mutableStateOf("") }

  fun loadIntoForm(c: CategoryItem?) {
    editingCat = c
    name = c?.name.orEmpty()
    iconName = c?.iconName ?: "gift"
    thumbUri = c?.imageUri.orEmpty()
    bannerImgUri = c?.bannerImageUri.orEmpty()
    bannerTitle = c?.bannerTitle.orEmpty()
    bannerSubtitle = c?.bannerSubtitle.orEmpty()
    badge = c?.badge.orEmpty()
    tagline = c?.tagline.orEmpty()
  }

  val thumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) thumbUri = onPersistMedia(uri)
  }
  val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) bannerImgUri = onPersistMedia(uri)
  }

  val scope = rememberCoroutineScope()
  var catSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
  val isSavingCat = catSaveState is SaveFeedbackState.Saving

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (editingCat == null) "Add New Category" else "Edit Category: ${editingCat!!.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (editingCat != null) {
              TextButton(onClick = { loadIntoForm(null) }) { Text("Reset") }
            }
          }
          InlineSaveFeedbackBanner(state = catSaveState, onDismiss = { catSaveState = SaveFeedbackState.Idle })
          Text("Basic Information", style = MaterialTheme.typography.labelLarge, color = LocalStoreBrandColors.current.primary)
          OutlinedTextField(value = name, onValueChange = { name = it; catSaveState = SaveFeedbackState.Idle }, label = { Text("Category Name *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = iconName, onValueChange = { iconName = it }, label = { Text("Icon Key (gift, mug, lamp, heart, cake, shirt, frame...)") }, modifier = Modifier.fillMaxWidth())
          OutlinedButton(onClick = { thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (thumbUri.isBlank()) "Pick Thumbnail Image" else "Thumbnail Selected ✓")
          }

          HorizontalDivider()
          Text("Category Banner Section", style = MaterialTheme.typography.labelLarge, color = LocalStoreBrandColors.current.primary)
          OutlinedButton(onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (bannerImgUri.isBlank()) "Pick Category Banner Image" else "Banner Image Selected ✓")
          }
          OutlinedTextField(value = bannerTitle, onValueChange = { bannerTitle = it }, label = { Text("Banner Title") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = bannerSubtitle, onValueChange = { bannerSubtitle = it }, label = { Text("Banner Subtitle") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("Badge") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, modifier = Modifier.weight(1f))
          }

          Button(
            enabled = !isSavingCat,
            onClick = {
              if (isSavingCat) return@Button
              if (name.isBlank()) {
                catSaveState = SaveFeedbackState.Error("Please enter a Category Name before saving.")
                return@Button
              }
              scope.launch {
                val cleanName = name.trim()
                catSaveState = SaveFeedbackState.Saving("Saving category & syncing...")
                delay(180)
                val base = editingCat
                onSaveCategory(
                  CategoryItem(
                    id = base?.id ?: "cat_${System.currentTimeMillis()}",
                    name = cleanName,
                    iconName = iconName.trim().ifBlank { "gift" },
                    imageResName = base?.imageResName.orEmpty(),
                    imageUri = thumbUri,
                    bannerImageUri = bannerImgUri,
                    bannerTitle = bannerTitle.trim(),
                    bannerSubtitle = bannerSubtitle.trim(),
                    badge = badge.trim(),
                    tagline = tagline.trim(),
                    isEnabled = base?.isEnabled ?: true,
                    sortOrder = base?.sortOrder ?: database.categories.size,
                  )
                )
                loadIntoForm(null)
                catSaveState = SaveFeedbackState.Success("Category \"$cleanName\" saved & synced live!")
                onShowMessage("Category saved!")
              }
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (isSavingCat) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
              Spacer(Modifier.width(6.dp))
              Text("Saving...")
            } else {
              Text(if (editingCat == null) "Add Category" else "Update Category")
            }
          }
        }
      }
    }

    items(database.categories.sortedBy { it.sortOrder }, key = { it.id }) { cat ->
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GiftMediaImage(cat.imageUri, cat.imageResName, cat.name, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
          Column(modifier = Modifier.weight(1f)) {
            Text(cat.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
              "Icon: ${cat.iconName}" + if (cat.bannerTitle.isNotBlank()) " • ${cat.bannerTitle}" else "",
              style = MaterialTheme.typography.labelSmall,
            )
          }
          Switch(
            checked = cat.isEnabled,
            onCheckedChange = { onSaveCategory(cat.copy(isEnabled = it)) },
          )
          if (cat.id != "all") {
            IconButton(onClick = { loadIntoForm(cat) }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
            IconButton(onClick = { onMoveCategory(cat.id, -1) }) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up") }
            IconButton(onClick = { onMoveCategory(cat.id, 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down") }
            IconButton(onClick = { onDeleteCategory(cat.id); onShowMessage("Category deleted") }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
            }
          }
        }
      }
    }
  }
}

@Composable
fun AdminOffersTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onUpdateFeaturedDiscount: (FeaturedDiscountConfig) -> Unit,
  onPersistMedia: (Uri) -> String,
  onShowMessage: (String) -> Unit,
) {
  if (!activeAdmin.hasPerm(AdminPermissions.DISCOUNTS_MANAGE)) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("You do not have permission (discounts:manage) to manage offers.")
    }
    return
  }

  val fd = database.shopConfig.featuredDiscount
  var enabled by remember(fd) { mutableStateOf(fd.enabled) }
  var pct by remember(fd) { mutableStateOf(fd.discountPercent.toString()) }
  var badge by remember(fd) { mutableStateOf(fd.badge) }
  var title by remember(fd) { mutableStateOf(fd.title) }
  var subtitle by remember(fd) { mutableStateOf(fd.subtitle) }
  var bannerUrl by remember(fd) { mutableStateOf(fd.bannerUrl) }
  var targetCat by remember(fd) { mutableStateOf(fd.targetCategoryId) }
  var annActive by remember(fd) { mutableStateOf(fd.isAnnouncementActive) }
  var annText by remember(fd) { mutableStateOf(fd.announcementText) }

  val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) bannerUrl = onPersistMedia(uri)
  }

  val scope = rememberCoroutineScope()
  var offersSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }
  val isSavingOffers = offersSaveState is SaveFeedbackState.Saving

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Featured Mega Discount Offer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Switch(checked = enabled, onCheckedChange = { enabled = it })
          }
          OutlinedTextField(value = pct, onValueChange = { pct = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("Featured Discount %") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("Badge Text (e.g. MEGA FESTIVAL OFFER)") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Featured Discount Title") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Featured Discount Subtitle") }, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = bannerUrl, onValueChange = { bannerUrl = it }, label = { Text("Offer Banner URL / Photo") }, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Pick") }
          }
          OutlinedTextField(value = targetCat, onValueChange = { targetCat = it }, label = { Text("Target Category ID") }, modifier = Modifier.fillMaxWidth())
        }
      }
    }

    item {
      Surface(color = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Storefront Announcement Bar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Switch(checked = annActive, onCheckedChange = { annActive = it })
          }
          OutlinedTextField(value = annText, onValueChange = { annText = it }, label = { Text("Announcement Bar Text") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
          InlineSaveFeedbackBanner(state = offersSaveState, onDismiss = { offersSaveState = SaveFeedbackState.Idle })
          Button(
            enabled = !isSavingOffers,
            onClick = {
              if (isSavingOffers) return@Button
              scope.launch {
                offersSaveState = SaveFeedbackState.Saving("Saving offers & syncing...")
                delay(180)
                onUpdateFeaturedDiscount(
                  fd.copy(
                    enabled = enabled,
                    discountPercent = pct.toIntOrNull() ?: 45,
                    badge = badge.trim(),
                    title = title.trim(),
                    subtitle = subtitle.trim(),
                    bannerUrl = bannerUrl.trim(),
                    targetCategoryId = targetCat.trim().ifBlank { "all" },
                    isAnnouncementActive = annActive,
                    announcementText = annText.trim(),
                  )
                )
                offersSaveState = SaveFeedbackState.Success("Offers & announcement bar saved & synced live!")
                onShowMessage("Offers & announcement bar saved!")
              }
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (isSavingOffers) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
              Spacer(Modifier.width(6.dp))
              Text("Saving...")
            } else {
              Text("Save Offers & Announcement")
            }
          }
        }
      }
    }
  }
}

@Composable
fun AdminSellersTab(
  database: StoreDatabase,
  repository: StoreRepository,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  var editingSeller by remember { mutableStateOf<SellerAccount?>(null) }
  var showSellerDialog by remember { mutableStateOf(false) }
  var sellerSaveState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InlineSaveFeedbackBanner(state = sellerSaveState, onDismiss = { sellerSaveState = SaveFeedbackState.Idle })
        Button(
          onClick = { editingSeller = null; showSellerDialog = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.PersonAdd, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text("Add Partner Seller")
        }
      }
    }

    if (database.sellers.isEmpty()) {
      item { Text("No partner sellers registered yet.") }
    } else {
      items(database.sellers, key = { it.id }) { s ->
        val (currCycle, prevCycle) = remember(database.orders, s) { repository.computeSellerSettlementCycles(s) }
        var commInput by remember(s.id, s.commissionPercent) { mutableStateOf(s.commissionPercent.toInt().toString()) }
        val loginInstructions =
          "Hi ${s.ownerName}! Your Seller Portal for ${s.shopName} on ${database.shopConfig.shopName} is ready.\n" +
            "Username: ${s.username} | Mobile: ${s.phone} | Status: ${s.status.label}\n" +
            "Open the Seller Hub in the ${database.shopConfig.shopName} app to list products and manage orders."

        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f)) {
                Text(s.shopName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Owner: ${s.ownerName} • @${s.username} • ${s.phone}", style = MaterialTheme.typography.bodySmall)
                if (s.upiId.isNotBlank() || s.bankAccount.isNotBlank() || s.panNumber.isNotBlank()) {
                  Text(
                    "UPI: ${s.upiId.ifBlank { "-" }} | Bank: ${s.bankAccount.ifBlank { "-" }} (${s.ifscCode.ifBlank { "-" }}) | PAN: ${s.panNumber.ifBlank { "-" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Row {
                IconButton(onClick = { editingSeller = s; showSellerDialog = true }) {
                  Icon(Icons.Rounded.Edit, contentDescription = "Edit Seller")
                }
                IconButton(onClick = { repository.deleteSeller(s.id); onShowMessage("Seller removed") }) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Seller", tint = Color(0xFFDC2626))
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              SellerStatus.entries.forEach { st ->
                FilterChip(
                  selected = s.status == st,
                  onClick = { repository.updateSellerAdminSettings(s.id, st, commInput.toDoubleOrNull() ?: s.commissionPercent, s.canAddProductVideos) },
                  label = { Text(st.name, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = commInput,
                onValueChange = { commInput = it.filter { c -> c.isDigit() }.take(2) },
                label = { Text("Comm %") },
                modifier = Modifier.width(96.dp),
                singleLine = true,
              )
              Button(onClick = {
                val pctVal = commInput.toDoubleOrNull() ?: s.commissionPercent
                repository.updateSellerAdminSettings(s.id, s.status, pctVal, s.canAddProductVideos)
                sellerSaveState = SaveFeedbackState.Success("${s.shopName} commission updated to ${pctVal.toInt()}%!")
                onShowMessage("Commission updated")
              }) { Text("Save %") }
              Spacer(Modifier.weight(1f))
              Text("Videos", style = MaterialTheme.typography.labelMedium)
              Switch(
                checked = s.canAddProductVideos,
                onCheckedChange = {
                  repository.updateSellerAdminSettings(s.id, s.status, s.commissionPercent, it)
                  sellerSaveState = SaveFeedbackState.Success("${s.shopName} video setting synced.")
                },
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = { openWhatsAppMessage(context, s.phone, loginInstructions) },
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              ) {
                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("WhatsApp Login", style = MaterialTheme.typography.labelSmall)
              }
              OutlinedButton(
                onClick = {
                  copyToClipboard(context, "Seller Login", loginInstructions)
                  onShowMessage("Seller login instructions copied!")
                },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copy Login Info", style = MaterialTheme.typography.labelSmall)
              }
            }

            HorizontalDivider()
            Text(
              "Payout & Commission Ledger",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = LocalStoreBrandColors.current.primary,
            )
            listOf(currCycle, prevCycle).forEach { cy ->
              SellerPayoutBreakdownCard(
                cycle = cy,
                isBn = false,
                showMarkPaidButton = true,
                onMarkPaid = {
                  repository.markSellerCyclePaid(s.id, cy.cycleId)
                  sellerSaveState = SaveFeedbackState.Success("Marked ${s.shopName} cycle PAID (₹${cy.roundedNetPayable.toInt()}).")
                  onShowMessage("Marked cycle paid!")
                },
              )
            }
          }
        }
      }
    }
  }

  if (showSellerDialog) {
    SellerAdminEditorDialog(
      initial = editingSeller,
      onSave = { user, phone, pin, shop, owner, addr, upi, comm, video, st ->
        val res = repository.saveSellerByAdmin(editingSeller?.id, user, phone, pin, shop, owner, addr, upi, comm, video, st)
        onShowMessage(res.second)
        if (res.first) {
          showSellerDialog = false
          sellerSaveState = SaveFeedbackState.Success("Seller \"$shop\" saved & synced live!")
        }
        res
      },
      onDismiss = { showSellerDialog = false },
    )
  }
}

@Composable
private fun SellerAdminEditorDialog(
  initial: SellerAccount?,
  onSave: (String, String, String, String, String, String, String, Double, Boolean, SellerStatus) -> Pair<Boolean, String>,
  onDismiss: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var username by remember { mutableStateOf(initial?.username.orEmpty()) }
  var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
  var pin by remember { mutableStateOf("") }
  var shopName by remember { mutableStateOf(initial?.shopName.orEmpty()) }
  var ownerName by remember { mutableStateOf(initial?.ownerName.orEmpty()) }
  var address by remember { mutableStateOf(initial?.pickupAddress.orEmpty()) }
  var upiId by remember { mutableStateOf(initial?.upiId.orEmpty()) }
  var comm by remember { mutableStateOf((initial?.commissionPercent ?: 10.0).toInt().toString()) }
  var canVideo by remember { mutableStateOf(initial?.canAddProductVideos ?: true) }
  var status by remember { mutableStateOf(initial?.status ?: SellerStatus.ACTIVE) }
  var isSaving by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (initial == null) "Add Partner Seller" else "Edit Seller") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (errorMsg.isNotBlank()) {
          item {
            InlineSaveFeedbackBanner(state = SaveFeedbackState.Error(errorMsg), onDismiss = { errorMsg = "" })
          }
        }
        item {
          OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Store Name *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username *") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() }.take(10) }, label = { Text("10-Digit Phone *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { Text(if (initial == null) "PIN (4+ digits) *" else "New PIN (optional)") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Pickup Address") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = comm, onValueChange = { comm = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("Commission %") }, modifier = Modifier.fillMaxWidth())
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Allow Product Videos")
            Switch(checked = canVideo, onCheckedChange = { canVideo = it })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SellerStatus.entries.forEach { st ->
              FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.name, style = MaterialTheme.typography.labelSmall) })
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
          scope.launch {
            isSaving = true
            delay(160)
            val (ok, msg) = onSave(username, phone, pin, shopName, ownerName, address, upiId, comm.toDoubleOrNull() ?: 10.0, canVideo, status)
            isSaving = false
            if (!ok) errorMsg = msg
          }
        },
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
          Spacer(Modifier.width(6.dp))
          Text("Saving...")
        } else {
          Text("Save Seller")
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } },
  )
}
