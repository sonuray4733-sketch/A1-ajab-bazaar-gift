package com.example.ui.modals

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ai.AiAssistantPresets
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiProductCardParser
import com.example.data.ai.AssistantRole
import com.example.data.ai.VoiceCallPhase
import com.example.data.ai.VoiceCallUiState
import com.example.data.model.AppLanguage
import com.example.data.model.Product
import com.example.data.model.SellerAccount
import com.example.data.model.StoreDatabase
import com.example.ui.components.AppLanguageSelectorRow
import com.example.ui.components.GiftMediaImage
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VerifiedGold
import com.example.viewmodel.AiUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantModal(
  database: StoreDatabase,
  activeSeller: SellerAccount?,
  selectedRole: AssistantRole,
  appLanguage: AppLanguage = AppLanguage.EN,
  messages: List<AiChatMessage>,
  uiState: AiUiState,
  voiceCallState: VoiceCallUiState = VoiceCallUiState(),
  onSelectLanguage: (AppLanguage) -> Unit = {},
  onSelectRole: (AssistantRole) -> Unit,
  onSendMessage: (String, String) -> Unit,
  onPersistMedia: (Uri) -> String = { it.toString() },
  onOpenProduct: (Product) -> Unit = {},
  onAddProductToCart: (Product) -> Unit = {},
  onStartVoiceCall: () -> Unit = {},
  onEndVoiceCall: () -> Unit = {},
  onToggleMute: () -> Unit = {},
  onToggleSpeaker: () -> Unit = {},
  onTapMic: () -> Unit = {},
  onMicPermissionChanged: (Boolean) -> Unit = {},
  onSendVoicePrompt: (String) -> Unit = {},
  onClearChat: () -> Unit,
  onDismissError: () -> Unit,
  onShowMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(
    onBack = {
      if (voiceCallState.isActive) onEndVoiceCall() else onDismiss()
    }
  )
  val brand = LocalStoreBrandColors.current
  val context = LocalContext.current
  val isBn = appLanguage == AppLanguage.BN
  val assistantName = database.shopConfig.aiAssistantName.ifBlank { "Riya" }
  val roleTitle = database.shopConfig.aiAssistantRoleTitle.ifBlank { "Support Desk" }
  val initialLetter = assistantName.firstOrNull()?.uppercaseChar()?.toString() ?: "R"

  var inputText by remember { mutableStateOf("") }
  var pendingImageUri by remember { mutableStateOf("") }
  var zoomImageUri by remember { mutableStateOf<String?>(null) }
  val listState = rememberLazyListState()

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pendingImageUri = onPersistMedia(uri)
      }
    }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (!granted) {
        onShowMessage(
          if (isBn) "মাইক্রোফোন পারমিশন ছাড়া কল করা যাচ্ছে — নিচে টাইপ করেও কথা শুনতে পারবেন।"
          else "Microphone permission denied — call started with type-to-speak mode."
        )
      }
      onStartVoiceCall()
    }

  fun launchDirectVoiceCall() {
    val hasMic =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (hasMic) {
      onStartVoiceCall()
    } else {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  if (voiceCallState.isActive) {
    val inCallMicPermissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onMicPermissionChanged(granted)
        if (!granted) {
          onShowMessage(
            if (isBn) "মাইক্রোফোন পারমিশন না থাকায় টাইপ করে কথা বলতে পারেন।"
            else "Microphone permission denied — use the box below to speak."
          )
        }
      }
    ActiveVoiceCallOverlay(
      voiceCallState = voiceCallState,
      shopName = database.shopConfig.shopName,
      appLanguage = appLanguage,
      onSelectLanguage = onSelectLanguage,
      onToggleMute = onToggleMute,
      onToggleSpeaker = onToggleSpeaker,
      onTapMic = {
        val hasMic =
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
          onTapMic()
        } else {
          inCallMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
      },
      onSendVoicePrompt = onSendVoicePrompt,
      onEndCall = onEndVoiceCall,
    )
    return
  }

  val isBusy = uiState is AiUiState.Loading || uiState is AiUiState.Streaming
  val streamingText = (uiState as? AiUiState.Streaming)?.text.orEmpty()
  val errorText = (uiState as? AiUiState.Error)?.message

  val roleMessages = remember(messages, selectedRole) {
    messages.filter { it.role == selectedRole }
  }
  val quickPrompts =
    remember(database.shopConfig.hasCustomQuickPrompts, database.shopConfig.customQuickPrompts, selectedRole, appLanguage) {
      AiAssistantPresets.resolveQuickPrompts(database.shopConfig, selectedRole, appLanguage)
    }

  LaunchedEffect(roleMessages.size, streamingText, isBusy, errorText) {
    val totalCount = roleMessages.size + (if (streamingText.isNotEmpty() || isBusy || errorText != null) 1 else 0)
    if (totalCount > 0) {
      listState.animateScrollToItem((totalCount - 1).coerceAtLeast(0))
    }
  }

  Scaffold(
    containerColor = Color(0xFFF8FAFC),
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = Color(0xFF0F172A),
          titleContentColor = Color.White,
          navigationIconContentColor = Color.White,
          actionIconContentColor = Color.White,
        ),
        navigationIcon = {
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("ai_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        title = {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
              modifier = Modifier.size(38.dp).clip(CircleShape).background(brand.primary),
              contentAlignment = Alignment.Center,
            ) {
              Text(initialLetter, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            Column {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  "$assistantName • $roleTitle",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF22C55E)))
              }
              Text(
                if (isBn) "${database.shopConfig.shopName} • এখন অনলাইনে"
                else "${database.shopConfig.shopName} • Online Now",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFCBD5E1),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        },
        actions = {
          FilledTonalButton(
            onClick = { launchDirectVoiceCall() },
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = SuccessGreen,
              contentColor = Color.White,
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.testTag("ai_direct_call_button"),
          ) {
            Icon(Icons.Rounded.Call, contentDescription = "Direct Voice Call", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (isBn) "কল" else "Call", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
          }
          if (roleMessages.isNotEmpty()) {
            IconButton(onClick = onClearChat) {
              Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Chat")
            }
          }
        },
      )
    },
    bottomBar = {
      Surface(
        color = Color.White,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth().imePadding().navigationBarsPadding(),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          if (pendingImageUri.isNotBlank()) {
            Surface(
              color = Color(0xFFF8FAFC),
              border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                GiftMediaImage(
                  imageUri = pendingImageUri,
                  imageResName = null,
                  contentDescription = "Attached chat photo",
                  modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).clickable { zoomImageUri = pendingImageUri },
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    if (isBn) "ছবি সংযুক্ত করা হয়েছে" else "Photo attached & ready",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                  )
                  Text(
                    if (isBn) "বার্তা লিখে বা সরাসরি সেন্ড চাপুন" else "Add a message or tap Send",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B),
                  )
                }
                IconButton(onClick = { pendingImageUri = "" }, modifier = Modifier.size(36.dp)) {
                  Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = Color(0xFFDC2626))
                }
              }
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            IconButton(
              onClick = {
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              enabled = !isBusy,
              modifier = Modifier.size(48.dp).testTag("ai_attach_photo_button"),
            ) {
              Icon(
                Icons.Rounded.AddPhotoAlternate,
                contentDescription = if (isBn) "ছবি যোগ করুন" else "Attach photo",
                tint = if (pendingImageUri.isNotBlank()) brand.primary else Color(0xFF475569),
              )
            }
            OutlinedTextField(
              value = inputText,
              onValueChange = { inputText = it },
              placeholder = {
                Text(
                  when {
                    pendingImageUri.isNotBlank() && isBn -> "ছবি নিয়ে কী জানতে চান লিখুন (ঐচ্ছিক)..."
                    pendingImageUri.isNotBlank() -> "Add a note about this photo (optional)..."
                    selectedRole == AssistantRole.SELLER_SUPPORT && isBn ->
                      "যেকোনো সেলার সমস্যা লিখুন বা উপরের কল বাটনে কথা বলুন..."
                    selectedRole == AssistantRole.SELLER_SUPPORT ->
                      "Ask $assistantName about payouts, AWB dispatch, or audits..."
                    isBn ->
                      "আপনার অর্ডার, গিফট বা ডেলিভারি নিয়ে লিখুন বা ছবি দিন..."
                    else ->
                      "Ask $assistantName about gifts, orders, or send a photo..."
                  },
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              modifier = Modifier.weight(1f).testTag("ai_chat_input"),
              maxLines = 3,
              shape = RoundedCornerShape(14.dp),
            )
            FilledIconButton(
              onClick = {
                val msg = inputText.trim()
                val img = pendingImageUri.trim()
                if (msg.isNotBlank() || img.isNotBlank()) {
                  inputText = ""
                  pendingImageUri = ""
                  onSendMessage(msg, img)
                }
              },
              enabled = (inputText.isNotBlank() || pendingImageUri.isNotBlank()) && !isBusy,
              colors = IconButtonDefaults.filledIconButtonColors(containerColor = brand.primary, contentColor = Color.White),
              modifier = Modifier.size(48.dp).testTag("ai_send_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
            }
          }
        }
      }
    },
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      // Role Switcher + Language Switcher
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AssistantRole.entries.forEach { role ->
          val active = selectedRole == role
          FilterChip(
            selected = active,
            onClick = { onSelectRole(role) },
            leadingIcon = {
              Icon(
                if (role == AssistantRole.SELLER_SUPPORT) Icons.Rounded.Storefront else Icons.Rounded.SupportAgent,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = {
              Text(
                if (isBn) role.labelBn else role.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.weight(1f).testTag("ai_role_${role.name.lowercase()}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AppLanguageSelectorRow(
          selectedLanguage = appLanguage,
          onSelectLanguage = onSelectLanguage,
        )
        TextButton(
          onClick = { launchDirectVoiceCall() },
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.testTag("ai_voice_call_chip"),
        ) {
          Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(
            if (isBn) "ডাইরেক্ট ভয়েস কল ($assistantName)" else "Direct Voice Call ($assistantName)",
            color = SuccessGreen,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Quick 1-Tap Guidance Chips
      LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(quickPrompts) { preset ->
          AssistChip(
            onClick = { onSendMessage(preset.prompt, "") },
            leadingIcon = {
              Icon(Icons.Rounded.TipsAndUpdates, contentDescription = null, tint = brand.primary, modifier = Modifier.size(15.dp))
            },
            label = { Text(preset.chipLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
          )
        }
      }

      // Active Seller Status Strip when inside Seller Support
      if (selectedRole == AssistantRole.SELLER_SUPPORT) {
        Surface(
          color = if (activeSeller != null) Color(0xFFECFDF5) else Color(0xFFF1F5F9),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              if (activeSeller != null) Icons.Rounded.Verified else Icons.Rounded.Storefront,
              contentDescription = null,
              tint = if (activeSeller != null) SuccessGreen else Color(0xFF475569),
              modifier = Modifier.size(15.dp),
            )
            Text(
              if (activeSeller != null) {
                "Seller Account: ${activeSeller.shopName} (${activeSeller.status.label}) • Wallet ₹${activeSeller.walletBalance.toInt()}"
              } else {
                if (isBn) "পার্টনার সাপোর্ট ডেস্ক • ওনারকে কল ছাড়াই সরাসরি সমাধান"
                else "Partner Support Desk • Instant help without calling Owner"
              },
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF1E293B),
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      // Conversation Thread
      LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (roleMessages.isEmpty() && !isBusy && errorText == null) {
          item {
            Surface(
              color = Color.White,
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Box(
                  modifier = Modifier.size(56.dp).clip(CircleShape).background(brand.primary.copy(alpha = 0.1f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = brand.primary, modifier = Modifier.size(30.dp))
                }
                Text(
                  when {
                    selectedRole == AssistantRole.SELLER_SUPPORT && isBn ->
                      "নমস্কার! আমি $assistantName, আপনার সেলার সাপোর্ট ম্যানেজার"
                    selectedRole == AssistantRole.SELLER_SUPPORT ->
                      "Hi! I'm $assistantName, your Seller Support Manager"
                    isBn ->
                      "নমস্কার! ${database.shopConfig.shopName} গিফট ডেস্কে স্বাগতম"
                    else ->
                      "Welcome to ${database.shopConfig.shopName} Gift Desk!"
                  },
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center,
                )
                Text(
                  when {
                    selectedRole == AssistantRole.SELLER_SUPPORT && isBn ->
                      "লিখতে সমস্যা হলে উপরের বা নিচের 'সরাসরি কল করুন' বাটনে চাপ দিন — আমি কল রিসিভ করে ফোনেই কথা বলে সব বুঝিয়ে দেব।"
                    selectedRole == AssistantRole.SELLER_SUPPORT ->
                      "Ask me about seller performance audits, 7-day payouts, AWB dispatch, or promotions — or tap Direct Voice Call below to talk out loud!"
                    isBn ->
                      "কোনো গিফট পছন্দ করা, কাস্টম ফটো/উইশ বা অর্ডার ট্র্যাকিং নিয়ে লিখুন অথবা সরাসরি ভয়েস কলে কথা বলুন।"
                    else ->
                      "I can help pick personalized gifts, upload photos/wishes, check delivery fees, or track orders — chat here or call me directly!"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = Color(0xFF475569),
                  textAlign = TextAlign.Center,
                )
                Button(
                  onClick = { launchDirectVoiceCall() },
                  colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_empty_direct_call_button"),
                ) {
                  Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(
                    if (isBn) "$assistantName-কে সরাসরি ভয়েস কল করুন" else "Direct Voice Call with $assistantName",
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        } else {
          itemsIndexed(roleMessages, key = { _, m -> m.id }) { idx, msg ->
            if (msg.isUser) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                  color = brand.primary,
                  contentColor = Color.White,
                  shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                  modifier = Modifier.widthIn(max = 310.dp),
                ) {
                  Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (msg.isVoiceTurn) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text(if (isBn) "ভয়েস কল" else "Voice Call", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                      }
                    }
                    if (msg.imageUri.isNotBlank()) {
                      GiftMediaImage(
                        imageUri = msg.imageUri,
                        imageResName = null,
                        contentDescription = "Customer photo attachment",
                        modifier = Modifier.widthIn(max = 220.dp).height(150.dp).clip(RoundedCornerShape(10.dp)).clickable { zoomImageUri = msg.imageUri },
                      )
                    }
                    if (msg.text.isNotBlank()) {
                      Text(text = msg.text, style = MaterialTheme.typography.bodyMedium)
                    }
                  }
                }
              }
            } else {
              val prevUserText = roleMessages.take(idx).lastOrNull { it.isUser }?.text
              AssistantBubble(
                assistantName = assistantName,
                roleTitle = roleTitle,
                text = msg.text,
                isBn = isBn,
                isStreaming = false,
                isVoiceTurn = msg.isVoiceTurn,
                products = database.products,
                userPromptHint = prevUserText,
                onOpenProduct = onOpenProduct,
                onAddProductToCart = onAddProductToCart,
                onCopy = {
                  val (cleanCopy, _) = AiProductCardParser.stripTagsAndExtractProducts(msg.text, prevUserText, database.products)
                  copyToClipboard(context, "Support Reply", cleanCopy)
                  onShowMessage(if (isBn) "কপি করা হয়েছে!" else "Copied to clipboard!")
                },
              )
            }
          }
        }

        if (uiState is AiUiState.Streaming && streamingText.isNotBlank()) {
          item {
            AssistantBubble(
              assistantName = assistantName,
              roleTitle = roleTitle,
              text = streamingText,
              isBn = isBn,
              isStreaming = true,
              isVoiceTurn = false,
              products = database.products,
              onCopy = {},
            )
          }
        } else if (uiState is AiUiState.Loading) {
          item {
            Row(
              modifier = Modifier.padding(6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              Text(
                if (isBn) "$assistantName টাইপ করছেন..." else "$assistantName is typing...",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF64748B),
              )
            }
          }
        }

        if (errorText != null) {
          item {
            val isPermissionIssue = remember(errorText) {
              val lower = errorText.lowercase()
              "permission denied" in lower || "403" in lower || "app check" in lower || "attestation" in lower
            }
            Surface(
              color = Color(0xFFFEF2F2),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFDC2626))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    if (isPermissionIssue) {
                      if (isBn) "AI সার্ভিস অনুমোদন বাকি" else "AI Service Setup Required"
                    } else {
                      "Connection Issue"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFF991B1B),
                    fontWeight = FontWeight.Bold,
                  )
                  Text(errorText, style = MaterialTheme.typography.bodySmall, color = Color(0xFF7F1D1D))
                  if (isPermissionIssue) {
                    Text(
                      if (isBn) {
                        "Firebase AI Logic (ai_logic) ও App Check এই প্রজেক্টে চালু হলেই এই সমস্যা চিরতরে বন্ধ হবে।"
                      } else {
                        "Provision Firebase AI Logic (ai_logic) & App Check on this project to resolve permanently."
                      },
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF991B1B),
                    )
                  }
                }
                val lastUserMsg = roleMessages.lastOrNull { it.isUser }
                if (lastUserMsg != null) {
                  TextButton(onClick = { onDismissError(); onSendMessage(lastUserMsg.text, lastUserMsg.imageUri) }) {
                    Text("Retry")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  zoomImageUri?.let { img ->
    AlertDialog(
      onDismissRequest = { zoomImageUri = null },
      title = { Text(if (isBn) "সংযুক্ত ছবি" else "Attached Photo") },
      text = {
        GiftMediaImage(
          imageUri = img,
          imageResName = null,
          contentDescription = "Full attached photo",
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).clip(RoundedCornerShape(12.dp)),
        )
      },
      confirmButton = {
        Button(onClick = { zoomImageUri = null }) {
          Text(if (isBn) "বন্ধ করুন" else "Close")
        }
      },
    )
  }
}

@Composable
private fun ActiveVoiceCallOverlay(
  voiceCallState: VoiceCallUiState,
  shopName: String,
  appLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  onToggleMute: () -> Unit,
  onToggleSpeaker: () -> Unit,
  onTapMic: () -> Unit,
  onSendVoicePrompt: (String) -> Unit,
  onEndCall: () -> Unit,
) {
  val isBn = appLanguage == AppLanguage.BN
  var typedVoiceFallback by remember { mutableStateOf("") }
  val infiniteTransition = rememberInfiniteTransition(label = "voice_pulse")
  val pulseScale by infiniteTransition.animateFloat(
    initialValue = 1.0f,
    targetValue = if (voiceCallState.phase == VoiceCallPhase.SPEAKING || voiceCallState.phase == VoiceCallPhase.LISTENING) 1.15f else 1.04f,
    animationSpec = infiniteRepeatable(animation = tween(800), repeatMode = RepeatMode.Reverse),
    label = "avatar_pulse",
  )

  val mins = voiceCallState.elapsedSeconds / 60
  val secs = voiceCallState.elapsedSeconds % 60
  val timerLabel = String.format("%02d:%02d", mins, secs)
  val phaseLabel =
    when (voiceCallState.phase) {
      VoiceCallPhase.RINGING -> if (isBn) "রিং হচ্ছে..." else "Ringing..."
      VoiceCallPhase.SPEAKING -> if (isBn) "কথা বলছেন • $timerLabel" else "Speaking • $timerLabel"
      VoiceCallPhase.LISTENING -> if (isBn) "শুনছেন... • $timerLabel" else "Listening... • $timerLabel"
      VoiceCallPhase.THINKING -> if (isBn) "উত্তর ভাবছেন... • $timerLabel" else "Thinking... • $timerLabel"
      VoiceCallPhase.PAUSED, VoiceCallPhase.IDLE -> if (isBn) "কল চালু • $timerLabel" else "Connected • $timerLabel"
    }

  val liveScale =
    if (voiceCallState.phase == VoiceCallPhase.LISTENING) {
      1.0f + (voiceCallState.micLevel.coerceIn(0f, 1f) * 0.36f)
    } else {
      pulseScale
    }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF090D16))
          )
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(20.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      // Top Call Bar + Language Switch
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(color = Color.White.copy(alpha = 0.1f), shape = RoundedCornerShape(999.dp)) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier = Modifier.size(8.dp).clip(CircleShape).background(
                if (voiceCallState.phase == VoiceCallPhase.RINGING) VerifiedGold else Color(0xFF22C55E)
              )
            )
            Text(
              shopName,
              color = Color.White,
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        AppLanguageSelectorRow(
          selectedLanguage = appLanguage,
          onSelectLanguage = onSelectLanguage,
          darkBackground = true,
        )
      }

      if (voiceCallState.isDeviceMediaMuted) {
        Spacer(Modifier.height(8.dp))
        Surface(
          color = Color(0xFFF59E0B).copy(alpha = 0.22f),
          border = BorderStroke(1.dp, Color(0xFFFBBF24)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = Color(0xFFFDE68A), modifier = Modifier.size(18.dp))
            Text(
              if (isBn) "ফোনের মিডিয়া ভলিউম বন্ধ আছে — আওয়াজ শুনতে ভলিউম বাড়ান!"
              else "Phone media volume is muted — turn Volume Up to hear ${voiceCallState.assistantName}.",
              color = Color(0xFFFEF3C7),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      // Center Avatar, Status & Spoken Subtitles
      Column(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Box(contentAlignment = Alignment.Center) {
          Box(
            modifier =
              Modifier.size(136.dp)
                .scale(liveScale)
                .clip(CircleShape)
                .background(
                  when (voiceCallState.phase) {
                    VoiceCallPhase.LISTENING -> Color(0xFF22C55E).copy(alpha = 0.28f)
                    VoiceCallPhase.SPEAKING -> VerifiedGold.copy(alpha = 0.28f)
                    else -> Color.White.copy(alpha = 0.10f)
                  }
                )
          )
          Box(
            modifier = Modifier.size(96.dp).clip(CircleShape).background(Color(0xFF991B1B)),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = voiceCallState.assistantName.firstOrNull()?.uppercaseChar()?.toString() ?: "R",
              color = Color.White,
              fontSize = 38.sp,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }

        Spacer(Modifier.height(14.dp))
        Text(
          text = "${voiceCallState.assistantName} • ${voiceCallState.roleTitle}",
          color = Color.White,
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = phaseLabel,
          color = if (voiceCallState.phase == VoiceCallPhase.LISTENING) Color(0xFF4ADE80) else VerifiedGold,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        if (voiceCallState.phase == VoiceCallPhase.LISTENING) {
          Spacer(Modifier.height(8.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val lvl = voiceCallState.micLevel.coerceIn(0.05f, 1f)
            listOf(0.55f, 0.9f, 1.0f, 0.8f, 0.5f).forEach { factor ->
              Box(
                modifier =
                  Modifier.width(5.dp)
                    .height((8f + (22f * lvl * factor)).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF4ADE80))
              )
            }
          }
        }
        if (voiceCallState.statusMessage.isNotBlank()) {
          Spacer(Modifier.height(6.dp))
          Text(
            text = voiceCallState.statusMessage,
            color = Color(0xFFCBD5E1),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
          )
        }

        Spacer(Modifier.height(18.dp))

        if (voiceCallState.partialTranscript.isNotBlank()) {
          Surface(
            color = Color.White.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
          ) {
            Text(
              text = "\"${voiceCallState.partialTranscript}\"",
              color = Color.White,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        if (voiceCallState.lastSpokenReply.isNotBlank()) {
          Surface(
            color = Color(0xFF0F172A).copy(alpha = 0.85f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = voiceCallState.assistantName,
                color = VerifiedGold,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = voiceCallState.lastSpokenReply,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Bottom Call Controls + Type-to-Speak Fallback
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Inline fallback input so users without mic / on emulator can also speak through AI voice
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = typedVoiceFallback,
            onValueChange = { typedVoiceFallback = it },
            placeholder = {
              Text(
                if (isBn) "টাইপ করে বলুন (মাইক ছাড়াও)..." else "Or type what to say on call...",
                color = Color(0xFF94A3B8),
                style = MaterialTheme.typography.bodySmall,
              )
            },
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = Color.White.copy(alpha = 0.5f),
              unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
            ),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("voice_call_fallback_input"),
            shape = RoundedCornerShape(12.dp),
          )
          FilledIconButton(
            onClick = {
              val msg = typedVoiceFallback.trim()
              if (msg.isNotBlank()) {
                typedVoiceFallback = ""
                onSendVoicePrompt(msg)
              }
            },
            enabled = typedVoiceFallback.isNotBlank() && voiceCallState.phase != VoiceCallPhase.THINKING,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = VerifiedGold, contentColor = Color(0xFF0F172A)),
            modifier = Modifier.size(48.dp),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Speak prompt")
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Mute / Unmute
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledTonalIconButton(
              onClick = onToggleMute,
              colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (voiceCallState.isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                contentColor = if (voiceCallState.isMuted) Color(0xFF0F172A) else Color.White,
              ),
              modifier = Modifier.size(56.dp).testTag("voice_call_mute_button"),
            ) {
              Icon(
                if (voiceCallState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                contentDescription = if (voiceCallState.isMuted) "Unmute" else "Mute",
              )
            }
            Text(
              if (voiceCallState.isMuted) (if (isBn) "আনমিউট" else "Unmute") else (if (isBn) "মিউট" else "Mute"),
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
            )
          }

          // Tap to Speak Mic
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledIconButton(
              onClick = onTapMic,
              colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (voiceCallState.phase == VoiceCallPhase.LISTENING) SuccessGreen else VerifiedGold,
                contentColor = if (voiceCallState.phase == VoiceCallPhase.LISTENING) Color.White else Color(0xFF0F172A),
              ),
              modifier = Modifier.size(64.dp).testTag("voice_call_mic_button"),
            ) {
              Icon(Icons.Rounded.GraphicEq, contentDescription = "Tap to Speak", modifier = Modifier.size(30.dp))
            }
            Text(
              if (isBn) "কথা বলুন" else "Tap to Speak",
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
            )
          }

          // Speaker
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledTonalIconButton(
              onClick = onToggleSpeaker,
              colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (voiceCallState.isSpeakerOn) Color.White else Color.White.copy(alpha = 0.16f),
                contentColor = if (voiceCallState.isSpeakerOn) Color(0xFF0F172A) else Color.White,
              ),
              modifier = Modifier.size(56.dp).testTag("voice_call_speaker_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Speaker")
            }
            Text(
              if (isBn) "স্পিকার" else "Speaker",
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
            )
          }

          // End Call
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledIconButton(
              onClick = onEndCall,
              colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Color(0xFFDC2626),
                contentColor = Color.White,
              ),
              modifier = Modifier.size(60.dp).testTag("voice_call_end_button"),
            ) {
              Icon(Icons.Rounded.CallEnd, contentDescription = "End Call", modifier = Modifier.size(28.dp))
            }
            Text(
              if (isBn) "কল কাটুন" else "End Call",
              color = Color(0xFFFCA5A5),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AssistantBubble(
  assistantName: String,
  roleTitle: String,
  text: String,
  isBn: Boolean,
  isStreaming: Boolean,
  isVoiceTurn: Boolean,
  products: List<Product> = emptyList(),
  userPromptHint: String? = null,
  onOpenProduct: (Product) -> Unit = {},
  onAddProductToCart: (Product) -> Unit = {},
  onCopy: () -> Unit,
) {
  val parsed =
    remember(text, isStreaming, products, userPromptHint) {
      if (isStreaming) {
        AiProductCardParser.sanitizeStreamingText(text) to emptyList()
      } else {
        AiProductCardParser.stripTagsAndExtractProducts(text, userPromptHint, products)
      }
    }
  val displayText = parsed.first
  val recommendedProducts = parsed.second
  val brand = LocalStoreBrandColors.current

  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
    Surface(
      color = Color.White,
      shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
      border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
      modifier = Modifier.widthIn(max = 345.dp),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(SuccessGreen))
            Text(
              when {
                isStreaming && isBn -> "$assistantName • লিখছেন..."
                isStreaming -> "$assistantName • Typing..."
                isVoiceTurn -> "$assistantName • Voice Call"
                else -> "$assistantName • $roleTitle"
              },
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF334155),
              fontWeight = FontWeight.Bold,
            )
          }
          if (!isStreaming) {
            TextButton(
              onClick = onCopy,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
              Spacer(Modifier.width(4.dp))
              Text("Copy", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
        Text(
          text = displayText,
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF1E293B),
        )

        if (!isStreaming && recommendedProducts.isNotEmpty()) {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            items(recommendedProducts, key = { it.id }) { prod ->
              Surface(
                color = Color(0xFFF8FAFC),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.width(156.dp).clickable { onOpenProduct(prod) },
              ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                  Box {
                    GiftMediaImage(
                      imageUri = prod.imageUris.firstOrNull(),
                      imageResName = prod.imageResNames.firstOrNull(),
                      contentDescription = prod.name,
                      modifier = Modifier.fillMaxWidth().height(98.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    if (prod.discountPercent > 0) {
                      Surface(
                        color = brand.primary,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                      ) {
                        Text(
                          "${prod.discountPercent}% OFF",
                          color = Color.White,
                          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  Text(
                    prod.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    "₹${prod.price.toInt()}",
                    style = PriceTypography.cardPrice.copy(fontSize = 14.sp),
                    color = brand.primary,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                      onClick = { onOpenProduct(prod) },
                      modifier = Modifier.weight(1f),
                      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    ) {
                      Text(if (isBn) "দেখুন" else "View", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                      onClick = { onAddProductToCart(prod) },
                      colors = ButtonDefaults.buttonColors(containerColor = brand.button),
                      modifier = Modifier.weight(1f),
                      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    ) {
                      Text(if (isBn) "অ্যাড" else "Add", style = MaterialTheme.typography.labelSmall)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
