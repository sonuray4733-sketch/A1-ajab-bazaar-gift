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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OrderStatus
import com.example.data.model.StoreDatabase
import com.example.data.model.SupportChatEntry
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.dialStorePhone
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WhatsAppGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ChatFilterType(val label: String) {
  ALL("All Chats"),
  CUSTOMERS("Customers"),
  SELLERS("Sellers"),
  VOICE("Voice Calls"),
}

private data class SupportConversationThread(
  val sessionKey: String,
  val participantName: String,
  val participantPhone: String,
  val participantRole: String,
  val messages: List<SupportChatEntry>,
  val lastUpdatedAt: Long,
  val hasVoiceTurns: Boolean,
)

@Composable
fun AdminChatsTab(
  database: StoreDatabase,
  initialQuery: String = "",
  onSaveQuickPrompts: (List<com.example.data.model.SupportQuickPrompt>, Boolean) -> Unit = { _, _ -> },
  onDeleteConversation: (String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val brand = LocalStoreBrandColors.current
  val assistantName = database.shopConfig.aiAssistantName.ifBlank { "Riya" }

  var search by remember(initialQuery) { mutableStateOf(initialQuery) }
  var selectedFilter by remember { mutableStateOf(ChatFilterType.ALL) }
  var expandedSessionKey by remember(initialQuery) { mutableStateOf<String?>(null) }
  var showQuickPromptsDialog by remember { mutableStateOf(false) }
  var zoomImageUri by remember { mutableStateOf<String?>(null) }

  val threads = remember(database.supportChats, database.customers, database.sellers) {
    val custByPhone = database.customers.associateBy { it.phone }
    val sellerById = database.sellers.associateBy { it.id }

    database.supportChats
      .groupBy { ch ->
        if (ch.participantPhone.length == 10 && ch.participantRole != "SELLER") "cust_${ch.participantPhone}"
        else ch.sessionKey.ifBlank { "guest" }
      }
      .map { (key, entries) ->
        val sorted = entries.sortedBy { it.createdAt }
        val latest = sorted.last()
        val phone = sorted.lastOrNull { it.participantPhone.isNotBlank() }?.participantPhone.orEmpty()
        val seller = sorted.firstNotNullOfOrNull { it.sellerId.takeIf(String::isNotBlank)?.let(sellerById::get) }
        val cust = phone.takeIf(String::isNotBlank)?.let(custByPhone::get)
        val bestName =
          when {
            seller != null -> "${seller.shopName} (${seller.ownerName})"
            cust != null && cust.name.isNotBlank() -> cust.name
            else -> sorted.lastOrNull { it.participantName.isNotBlank() && it.participantName != "Guest Visitor" }?.participantName
              ?: latest.participantName
          }
        SupportConversationThread(
          sessionKey = key,
          participantName = bestName.ifBlank { "Customer" },
          participantPhone = phone,
          participantRole = latest.participantRole,
          messages = sorted,
          lastUpdatedAt = latest.createdAt,
          hasVoiceTurns = sorted.any { it.isVoiceTurn },
        )
      }
      .sortedByDescending { it.lastUpdatedAt }
  }

  val filteredThreads = remember(threads, search, selectedFilter) {
    val q = search.trim().lowercase()
    threads.filter { t ->
      val roleOk =
        when (selectedFilter) {
          ChatFilterType.ALL -> true
          ChatFilterType.CUSTOMERS -> t.participantRole != "SELLER"
          ChatFilterType.SELLERS -> t.participantRole == "SELLER"
          ChatFilterType.VOICE -> t.hasVoiceTurns
        }
      val queryOk =
        q.isBlank() ||
          t.participantName.lowercase().contains(q) ||
          t.participantPhone.contains(q) ||
          t.sessionKey.lowercase().contains(q) ||
          t.messages.any { it.messageText.lowercase().contains(q) }
      roleOk && queryOk
    }
  }

  LaunchedEffect(initialQuery, filteredThreads.size) {
    if (initialQuery.isNotBlank() && filteredThreads.size == 1) {
      expandedSessionKey = filteredThreads.first().sessionKey
    }
  }

  val dateTimeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
  val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

  LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
          color = Color(0xFF0F172A),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.Forum, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(26.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "Customer & Seller Support Logs",
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                "${threads.size} conversations • ${database.supportChats.size} messages synced live",
                color = Color(0xFFCBD5E1),
                style = MaterialTheme.typography.labelSmall,
              )
            }
            FilledTonalButton(
              onClick = { showQuickPromptsDialog = true },
              colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = Color(0xFFFBBF24),
                contentColor = Color(0xFF0F172A),
              ),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.testTag("admin_chats_edit_suggestions_button"),
            ) {
              Icon(Icons.Rounded.TipsAndUpdates, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Suggestions", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
          }
        }

        OutlinedTextField(
          value = search,
          onValueChange = { search = it },
          label = { Text("Search name, mobile number, or chat text") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          trailingIcon = {
            if (search.isNotBlank()) {
              IconButton(onClick = { search = "" }) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear")
              }
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_chats_search"),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(ChatFilterType.entries) { f ->
            FilterChip(
              selected = selectedFilter == f,
              onClick = { selectedFilter = f },
              label = { Text(f.label, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
      }
    }

    if (filteredThreads.isEmpty()) {
      item {
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color(0xFFE7E5E4)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(40.dp))
            Text("No support conversations yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
              "Whenever a customer or seller chats or calls $assistantName, their full conversation and phone number appear here in real time.",
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFF64748B),
            )
          }
        }
      }
    } else {
      items(filteredThreads, key = { it.sessionKey }) { thread ->
        val expanded = expandedSessionKey == thread.sessionKey
        val custOrders = remember(database.orders, thread.participantPhone) {
          if (thread.participantPhone.length == 10) {
            database.orders.filter { it.customerPhone == thread.participantPhone && it.status != OrderStatus.CANCELLED }
          } else emptyList()
        }
        val lastMsg = thread.messages.lastOrNull()
        val isSeller = thread.participantRole == "SELLER"

        Surface(
          color = Color.White,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(if (expanded) 1.5.dp else 1.dp, if (expanded) brand.primary else Color(0xFFE7E5E4)),
          modifier = Modifier.fillMaxWidth().testTag("chat_thread_${thread.sessionKey}"),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth().clickable {
                expandedSessionKey = if (expanded) null else thread.sessionKey
              },
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(if (isSeller) Color(0xFF312E81) else brand.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  if (isSeller) Icons.Rounded.Storefront else Icons.Rounded.Person,
                  contentDescription = null,
                  tint = if (isSeller) Color.White else brand.primary,
                  modifier = Modifier.size(20.dp),
                )
              }

              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    thread.participantName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  Surface(
                    color = if (isSeller) Color(0xFFE0E7FF) else Color(0xFFFEE2E2),
                    shape = RoundedCornerShape(4.dp),
                  ) {
                    Text(
                      if (isSeller) "Seller" else "Customer",
                      color = if (isSeller) Color(0xFF3730A3) else brand.primary,
                      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                  }
                }
                Text(
                  buildString {
                    if (thread.participantPhone.isNotBlank()) append("+91 ${thread.participantPhone}")
                    else append("Guest (${thread.sessionKey.takeLast(6)})")
                    if (custOrders.isNotEmpty()) append(" • ${custOrders.size} Orders")
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = SuccessGreen,
                  fontWeight = FontWeight.SemiBold,
                )
                if (lastMsg != null) {
                  val previewBody =
                    buildString {
                      if (lastMsg.imageUri.isNotBlank()) append("📷 ")
                      append(lastMsg.messageText.ifBlank { "Photo attachment" })
                    }
                  Text(
                    text = (if (lastMsg.isUserMessage) "User: " else "$assistantName: ") + previewBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF475569),
                    maxLines = if (expanded) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  dateTimeFmt.format(Date(thread.lastUpdatedAt)),
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  color = Color(0xFF64748B),
                )
                Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(999.dp)) {
                  Text(
                    "${thread.messages.size} msgs",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                  )
                }
                Icon(
                  if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                  contentDescription = if (expanded) "Collapse" else "Expand",
                  tint = Color(0xFF64748B),
                )
              }
            }

            AnimatedVisibility(visible = expanded) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider()

                // Chronological chat messages
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  thread.messages.forEach { msg ->
                    val isUser = msg.isUserMessage
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                    ) {
                      Surface(
                        color = if (isUser) brand.primary.copy(alpha = 0.12f) else Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isUser) brand.primary.copy(alpha = 0.25f) else Color(0xFFE2E8F0)),
                        modifier = Modifier.widthIn(max = 310.dp),
                      ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                          ) {
                            Text(
                              if (isUser) thread.participantName else assistantName,
                              style = MaterialTheme.typography.labelSmall,
                              fontWeight = FontWeight.Bold,
                              color = if (isUser) brand.primary else Color(0xFF0F172A),
                            )
                            if (msg.isVoiceTurn) {
                              Icon(Icons.Rounded.Mic, contentDescription = "Voice Call", modifier = Modifier.size(12.dp), tint = SuccessGreen)
                            }
                            Text(
                              "• ${timeFmt.format(Date(msg.createdAt))}",
                              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                              color = Color(0xFF64748B),
                            )
                          }
                          if (msg.imageUri.isNotBlank()) {
                            GiftMediaImage(
                              imageUri = msg.imageUri,
                              imageResName = null,
                              contentDescription = "Chat photo attachment",
                              modifier = Modifier
                                .padding(top = 4.dp)
                                .widthIn(max = 200.dp)
                                .height(130.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { zoomImageUri = msg.imageUri },
                            )
                          }
                          if (msg.messageText.isNotBlank()) {
                            Text(
                              msg.messageText,
                              style = MaterialTheme.typography.bodySmall,
                              color = Color(0xFF1E293B),
                            )
                          }
                        }
                      }
                    }
                  }
                }

                HorizontalDivider()
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (thread.participantPhone.length == 10) {
                    Button(
                      onClick = {
                        val preview = lastMsg?.messageText?.take(80).orEmpty()
                        openWhatsAppMessage(
                          context,
                          thread.participantPhone,
                          "Hello ${thread.participantName}! Following up from ${database.shopConfig.shopName} regarding your recent inquiry: \"$preview\"",
                        )
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                      modifier = Modifier.weight(1f),
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("WhatsApp", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                      onClick = { dialStorePhone(context, thread.participantPhone) },
                      modifier = Modifier.weight(1f),
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                      Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Call", style = MaterialTheme.typography.labelSmall)
                    }
                  }
                  IconButton(
                    onClick = {
                      onDeleteConversation(thread.sessionKey)
                      onShowMessage("Conversation removed")
                    },
                  ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Thread", tint = Color(0xFFDC2626))
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showQuickPromptsDialog) {
    AdminQuickPromptsManagerDialog(
      shopConfig = database.shopConfig,
      onSavePrompts = onSaveQuickPrompts,
      onShowMessage = onShowMessage,
      onDismiss = { showQuickPromptsDialog = false },
    )
  }

  zoomImageUri?.let { img ->
    AlertDialog(
      onDismissRequest = { zoomImageUri = null },
      title = { Text("Customer / Seller Chat Photo") },
      text = {
        GiftMediaImage(
          imageUri = img,
          imageResName = null,
          contentDescription = "Full chat photo attachment",
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).clip(RoundedCornerShape(12.dp)),
        )
      },
      confirmButton = {
        Button(onClick = { zoomImageUri = null }) { Text("Close") }
      },
    )
  }
}
