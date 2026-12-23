package com.example.ui.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.InlineSaveFeedbackBanner
import com.example.ui.components.SaveFeedbackState
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AdminNotifFilter(val label: String) {
  ALL("All"),
  UNREAD("Unread"),
  CUSTOMERS("Customers"),
  SELLERS("Sellers"),
  ADMIN_ALERTS("Admin Alerts"),
}

@Composable
fun AdminNotificationsTab(
  database: StoreDatabase,
  activeAdmin: AdminStaff,
  onSendNotification: (NotificationAudience, String, String, String, String, String) -> Pair<Boolean, String>,
  onMarkNotificationRead: (String) -> Unit,
  onMarkAllRead: () -> Unit,
  onDeleteNotification: (String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val scope = rememberCoroutineScope()

  var showComposer by remember { mutableStateOf(true) }
  var selectedAudience by remember { mutableStateOf(NotificationAudience.ALL_CUSTOMERS) }
  var selectedCustomerPhone by remember { mutableStateOf("") }
  var selectedCustomerName by remember { mutableStateOf("") }
  var manualCustomerPhone by remember { mutableStateOf("") }
  var selectedSellerId by remember { mutableStateOf("") }
  var selectedSellerName by remember { mutableStateOf("") }
  var notifType by remember { mutableStateOf("offer") }
  var titleInput by remember { mutableStateOf("") }
  var messageInput by remember { mutableStateOf("") }
  var sendState by remember { mutableStateOf<SaveFeedbackState>(SaveFeedbackState.Idle) }

  var searchQuery by remember { mutableStateOf("") }
  var activeFilter by remember { mutableStateOf(AdminNotifFilter.ALL) }

  val sortedNotifs = remember(database.notifications) {
    database.notifications.sortedByDescending { it.createdAt }
  }
  val unreadCount = remember(sortedNotifs) { sortedNotifs.count { !it.isRead } }
  val customerTargetedCount = remember(sortedNotifs) {
    sortedNotifs.count {
      it.resolvedAudience() == NotificationAudience.ALL_CUSTOMERS ||
        it.resolvedAudience() == NotificationAudience.CUSTOMER
    }
  }
  val sellerTargetedCount = remember(sortedNotifs) {
    sortedNotifs.count {
      it.resolvedAudience() == NotificationAudience.ALL_SELLERS ||
        it.resolvedAudience() == NotificationAudience.SELLER
    }
  }
  val adminAlertCount = remember(sortedNotifs) {
    sortedNotifs.count { it.resolvedAudience() == NotificationAudience.ADMIN_ALERT && !it.isRead }
  }

  val filteredNotifs = remember(sortedNotifs, searchQuery, activeFilter) {
    val q = searchQuery.trim().lowercase()
    sortedNotifs.filter { n ->
      val aud = n.resolvedAudience()
      val filterOk =
        when (activeFilter) {
          AdminNotifFilter.ALL -> true
          AdminNotifFilter.UNREAD -> !n.isRead
          AdminNotifFilter.CUSTOMERS -> aud == NotificationAudience.ALL_CUSTOMERS || aud == NotificationAudience.CUSTOMER
          AdminNotifFilter.SELLERS -> aud == NotificationAudience.ALL_SELLERS || aud == NotificationAudience.SELLER
          AdminNotifFilter.ADMIN_ALERTS -> aud == NotificationAudience.ADMIN_ALERT
        }
      val queryOk =
        q.isBlank() ||
          n.title.lowercase().contains(q) ||
          n.message.lowercase().contains(q) ||
          n.senderName.lowercase().contains(q) ||
          n.targetLabel.lowercase().contains(q) ||
          n.targetId.lowercase().contains(q)
      filterOk && queryOk
    }
  }

  val selectableCustomers = remember(database.customers, database.orders) {
    val fromAccounts = database.customers.filter { it.phone.length == 10 }.map { it.phone to it.name.ifBlank { "Customer" } }
    val fromOrders = database.orders.filter { it.customerPhone.length == 10 }.map { it.customerPhone to it.customerName.ifBlank { "Customer" } }
    (fromAccounts + fromOrders).distinctBy { it.first }
  }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Summary Header Card
    item {
      Surface(
        color = Color(0xFF0F172A),
        contentColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(26.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "Notifications Audit & Broadcast",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Text(
                "${sortedNotifs.size} total • $unreadCount unread • $adminAlertCount admin alert(s)",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFCBD5E1),
              )
            }
            FilledTonalButton(
              onClick = { showComposer = !showComposer },
              colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = Color(0xFFFBBF24),
                contentColor = Color(0xFF0F172A),
              ),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.testTag("admin_notif_toggle_composer"),
            ) {
              Icon(if (showComposer) Icons.Rounded.ExpandLess else Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (showComposer) "Hide" else "Send New", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            NotifMiniStat("Customers", "$customerTargetedCount", Color(0xFF93C5FD), Modifier.weight(1f))
            NotifMiniStat("Sellers", "$sellerTargetedCount", Color(0xFFFDE68A), Modifier.weight(1f))
            NotifMiniStat("Unread", "$unreadCount", Color(0xFF86EFAC), Modifier.weight(1f))
          }

          if (unreadCount > 0) {
            OutlinedButton(
              onClick = {
                onMarkAllRead()
                onShowMessage("All notifications marked read.")
              },
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Mark All ($unreadCount) as Read", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
    }

    // Targeted Broadcast Composer Card
    item {
      AnimatedVisibility(visible = showComposer) {
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.Campaign, contentDescription = null, tint = brand.primary, modifier = Modifier.size(20.dp))
              Text("Send Notification to Customer / Seller", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }

            InlineSaveFeedbackBanner(state = sendState, onDismiss = { sendState = SaveFeedbackState.Idle })

            Text("1. Choose Recipient", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              val audiences = listOf(
                NotificationAudience.ALL_CUSTOMERS,
                NotificationAudience.CUSTOMER,
                NotificationAudience.ALL_SELLERS,
                NotificationAudience.SELLER,
              )
              items(audiences) { aud ->
                FilterChip(
                  selected = selectedAudience == aud,
                  onClick = { selectedAudience = aud; sendState = SaveFeedbackState.Idle },
                  label = { Text(aud.label, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            if (selectedAudience == NotificationAudience.CUSTOMER) {
              if (selectableCustomers.isNotEmpty()) {
                Text("Select Customer:", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(selectableCustomers, key = { it.first }) { (phone, name) ->
                    val chosen = selectedCustomerPhone == phone
                    FilterChip(
                      selected = chosen,
                      onClick = {
                        selectedCustomerPhone = phone
                        selectedCustomerName = name
                        manualCustomerPhone = phone
                      },
                      label = { Text("$name ($phone)", style = MaterialTheme.typography.labelSmall) },
                    )
                  }
                }
              }
              OutlinedTextField(
                value = manualCustomerPhone,
                onValueChange = { raw ->
                  manualCustomerPhone = raw.filter(Char::isDigit).take(10)
                  selectedCustomerPhone = manualCustomerPhone
                  val matchedName = selectableCustomers.firstOrNull { it.first == manualCustomerPhone }?.second
                  selectedCustomerName = matchedName.orEmpty()
                },
                label = { Text("Customer 10-Digit Mobile Number *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            } else if (selectedAudience == NotificationAudience.SELLER) {
              Text("Select Seller Partner:", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
              if (database.sellers.isEmpty()) {
                Text("No registered sellers yet.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFDC2626))
              } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(database.sellers, key = { it.id }) { seller ->
                    FilterChip(
                      selected = selectedSellerId == seller.id,
                      onClick = {
                        selectedSellerId = seller.id
                        selectedSellerName = "${seller.shopName} (${seller.ownerName})"
                      },
                      label = { Text("${seller.shopName} (${seller.status.label})", style = MaterialTheme.typography.labelSmall) },
                    )
                  }
                }
              }
            }

            Text("2. Category & Message", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              val types = listOf(
                "offer" to "Offer / Promo",
                "order" to "Order Update",
                "seller_audit" to "Seller Notice",
                "product_review" to "Product Review",
                "announcement" to "Announcement",
              )
              items(types) { (key, label) ->
                FilterChip(
                  selected = notifType == key,
                  onClick = { notifType = key },
                  label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            OutlinedTextField(
              value = titleInput,
              onValueChange = { titleInput = it; sendState = SaveFeedbackState.Idle },
              label = { Text("Notification Title *") },
              placeholder = { Text("e.g., Special Festive Gift Discount / Order Dispatch Notice") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_notif_title_input"),
            )
            OutlinedTextField(
              value = messageInput,
              onValueChange = { messageInput = it; sendState = SaveFeedbackState.Idle },
              label = { Text("Notification Message *") },
              placeholder = { Text("Write clear details for the customer or seller...") },
              minLines = 2,
              maxLines = 4,
              modifier = Modifier.fillMaxWidth().testTag("admin_notif_message_input"),
            )

            val isSending = sendState is SaveFeedbackState.Saving
            Button(
              enabled = !isSending,
              onClick = {
                if (isSending) return@Button
                if (selectedAudience == NotificationAudience.CUSTOMER && selectedCustomerPhone.length != 10) {
                  sendState = SaveFeedbackState.Error("Please select or enter a valid 10-digit Customer phone number.")
                  return@Button
                }
                if (selectedAudience == NotificationAudience.SELLER && selectedSellerId.isBlank()) {
                  sendState = SaveFeedbackState.Error("Please select a target Seller.")
                  return@Button
                }
                val (targetId, targetLabel) =
                  when (selectedAudience) {
                    NotificationAudience.ALL_CUSTOMERS -> "" to "All Customers"
                    NotificationAudience.CUSTOMER -> {
                      val nm = selectedCustomerName.ifBlank { "Customer" }
                      selectedCustomerPhone to "$nm (+91 $selectedCustomerPhone)"
                    }
                    NotificationAudience.ALL_SELLERS -> "" to "All Sellers"
                    NotificationAudience.SELLER -> selectedSellerId to selectedSellerName
                    NotificationAudience.ADMIN_ALERT -> "owner" to "Store Owner"
                  }
                scope.launch {
                  sendState = SaveFeedbackState.Saving("Sending notification & syncing to Firestore...")
                  delay(180)
                  val (ok, msg) = onSendNotification(selectedAudience, targetId, targetLabel, titleInput, messageInput, notifType)
                  if (ok) {
                    titleInput = ""
                    messageInput = ""
                    sendState = SaveFeedbackState.Success(msg)
                    onShowMessage(msg)
                  } else {
                    sendState = SaveFeedbackState.Error(msg)
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("admin_notif_send_button"),
            ) {
              if (isSending) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Sending...")
              } else {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send Notification (${selectedAudience.label})")
              }
            }
          }
        }
      }
    }

    // Filter & Search Bar for Audit Trail
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("All Store Notifications (${filteredNotifs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Search sender, customer, seller, or message") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotBlank()) {
              IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(AdminNotifFilter.entries) { f ->
            FilterChip(
              selected = activeFilter == f,
              onClick = { activeFilter = f },
              label = { Text(f.label, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
      }
    }

    if (filteredNotifs.isEmpty()) {
      item {
        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE7E5E4))) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Rounded.NotificationsNone, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(36.dp))
            Text("No notifications match this filter.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF64748B))
          }
        }
      }
    } else {
      items(filteredNotifs, key = { it.id }) { n ->
        val aud = n.resolvedAudience()
        val audColor =
          when (aud) {
            NotificationAudience.ALL_CUSTOMERS, NotificationAudience.CUSTOMER -> Color(0xFF1D4ED8)
            NotificationAudience.ALL_SELLERS, NotificationAudience.SELLER -> Color(0xFFB45309)
            NotificationAudience.ADMIN_ALERT -> Color(0xFFB91C1C)
          }
        Surface(
          color = if (n.isRead) Color.White else Color(0xFFFFFBEB),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, if (n.isRead) Color(0xFFE7E5E4) else Color(0xFFFCD34D)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (!n.isRead) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(brand.primary))
              }
              Text(
                n.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Text(n.timeLabel, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
              Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(6.dp)) {
                Text(
                  "From: ${n.senderName}",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  color = Color(0xFF334155),
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
              Surface(color = audColor.copy(alpha = 0.1f), shape = RoundedCornerShape(6.dp)) {
                Text(
                  "To: ${n.targetLabel}",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  color = audColor,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }

            Text(n.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFF1E293B))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                Text(
                  "${n.senderRole} • ${n.type}",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  color = Color(0xFF64748B),
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!n.isRead) {
                  TextButton(
                    onClick = { onMarkNotificationRead(n.id) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  ) {
                    Icon(Icons.Rounded.Done, contentDescription = null, modifier = Modifier.size(14.dp), tint = SuccessGreen)
                    Spacer(Modifier.width(4.dp))
                    Text("Mark Read", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                  }
                }
                IconButton(
                  onClick = {
                    onDeleteNotification(n.id)
                    onShowMessage("Notification deleted")
                  },
                  modifier = Modifier.size(34.dp),
                ) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete notification", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NotifMiniStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Surface(color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp), modifier = modifier) {
    Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = color)
      Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
    }
  }
}
