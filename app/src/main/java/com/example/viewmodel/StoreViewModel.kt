package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.*
import com.example.data.model.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.repository.AdPromotionEngine
import com.example.data.repository.AuthActionOutcome
import com.example.data.repository.CartPricing
import com.example.data.repository.FirestoreSyncStatus
import com.example.data.repository.SplashPromoCache
import com.example.data.repository.StoreRepository
import com.example.data.security.GoogleAuthHelper
import com.example.data.security.OtpChallengeResult
import com.example.data.security.SecurityUtils
import com.example.data.security.VerifiedGoogleProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class CatalogFilterTab(val label: String) {
  ALL("All Items"),
  CUSTOM("Customized Gifts"),
  BEST_SELLERS("Best Sellers"),
  MEGA_DEALS("Mega Deals"),
}

enum class CatalogSortOption(val label: String) {
  FEATURED("Featured / Popular"),
  PRICE_LOW_HIGH("Price: Low to High"),
  PRICE_HIGH_LOW("Price: High to Low"),
  HIGHEST_DISCOUNT("Highest Discount"),
}

enum class BottomNavTab { HOME, CATEGORIES, CART, WISHLIST, ACCOUNT }

enum class StartupPhase { SPLASH, OPENING_PROMO, HOME }

sealed interface ActiveModal {
  data object None : ActiveModal
  data object AllCategories : ActiveModal
  data class ProductDetail(val productId: String, val initialBuyNow: Boolean = false) : ActiveModal
  data object CartDrawer : ActiveModal
  data object TrackOrder : ActiveModal
  data object CustomerAuth : ActiveModal
  data object Notifications : ActiveModal
  data object Wishlist : ActiveModal
  data object WebsiteQr : ActiveModal
  data object AndroidAppInfo : ActiveModal
  data object SellerPortal : ActiveModal
  data object AdminAuthOrPanel : ActiveModal
  data object ThemeCustomizer : ActiveModal
  data class AiAssistant(val initialRole: AssistantRole = AssistantRole.CUSTOMER_SUPPORT) : ActiveModal
}

sealed interface AiUiState {
  data object Idle : AiUiState
  data object Loading : AiUiState
  data class Streaming(val text: String) : AiUiState
  data class Success(val text: String) : AiUiState
  data class Error(val message: String) : AiUiState
}

class StoreViewModel(application: Application) : AndroidViewModel(application) {
  val repository = StoreRepository(application.applicationContext)
  val aiSupportRepository: AiSupportRepository = FirebaseGeminiAiRepository()

  val database: StateFlow<StoreDatabase> = repository.database
  val session: StateFlow<SessionData> = repository.session
  val authSession: StateFlow<FirebaseUserSession> = repository.authSession
  val syncStatus: StateFlow<FirestoreSyncStatus> = repository.syncStatus

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedCategoryId = MutableStateFlow("all")
  val selectedCategoryId: StateFlow<String> = _selectedCategoryId.asStateFlow()

  private val _filterTab = MutableStateFlow(CatalogFilterTab.ALL)
  val filterTab: StateFlow<CatalogFilterTab> = _filterTab.asStateFlow()

  private val _sortOption = MutableStateFlow(CatalogSortOption.FEATURED)
  val sortOption: StateFlow<CatalogSortOption> = _sortOption.asStateFlow()

  private val _activeModal = MutableStateFlow<ActiveModal>(ActiveModal.None)
  val activeModal: StateFlow<ActiveModal> = _activeModal.asStateFlow()

  private val _bottomNavTab = MutableStateFlow(BottomNavTab.HOME)
  val bottomNavTab: StateFlow<BottomNavTab> = _bottomNavTab.asStateFlow()

  private val _welcomeDismissed = MutableStateFlow(false)
  val welcomeDismissed: StateFlow<Boolean> = _welcomeDismissed.asStateFlow()

  private val _startupPhase =
    MutableStateFlow(
      computeInitialStartupPhase(
        SplashPromoCache.load(application.applicationContext)?.config ?: database.value.shopConfig.splashPromo
      )
    )
  val startupPhase: StateFlow<StartupPhase> = _startupPhase.asStateFlow()

  private val _dismissedUpdateVersionCode = MutableStateFlow<Int?>(null)

  val activeAppUpdate: StateFlow<AppUpdateInfo?> =
    combine(
      database.map { it.appUpdateInfo }.distinctUntilChanged(),
      _dismissedUpdateVersionCode,
      startupPhase,
    ) { info, dismissedCode, phase ->
      if (phase != StartupPhase.HOME) return@combine null
      if (!info.hasAvailableUpdate(com.example.AppVersionConfig.CURRENT_VERSION_CODE)) return@combine null
      if (!info.forceUpdate && dismissedCode == info.latestVersionCode) return@combine null
      info
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  private val _toastMessage = MutableStateFlow<String?>(null)
  val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

  private val _isOffline = MutableStateFlow(false)
  val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

  private val _lastPlacedOrder = MutableStateFlow<Order?>(null)
  val lastPlacedOrder: StateFlow<Order?> = _lastPlacedOrder.asStateFlow()

  private val _aiRole = MutableStateFlow(AssistantRole.SELLER_SUPPORT)
  val aiRole: StateFlow<AssistantRole> = _aiRole.asStateFlow()

  private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
  val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

  private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
  val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

  @OptIn(com.google.firebase.ai.type.PublicPreviewAPI::class)
  private val voiceCallManager =
    AiVoiceCallManager(
      appContext = application.applicationContext,
      scope = viewModelScope,
      onProcessSpokenText = { spoken -> processVoiceCallTurn(spoken) },
      onProcessSpokenAudio = { wavBytes -> processVoiceCallAudioTurn(wavBytes) },
      onStreamCloudSpeech = { text, lang, onChunk -> aiSupportRepository.streamSpeechPcm(text, lang, onChunk) },
      onConnectLiveSession = { lang -> connectLiveSessionForCall(lang) },
      onRecordVoiceTurn = { userText, assistantText -> recordLiveVoiceTurn(userText, assistantText) },
      onGetLastSpeechError = { aiSupportRepository.lastSpeechErrorMessage },
    )
  val voiceCallState: StateFlow<VoiceCallUiState> = voiceCallManager.state

  private val recordedImpressionKeys = ConcurrentHashMap.newKeySet<String>()

  private val catalogSlice: Flow<Pair<List<Product>, List<CategoryItem>>> =
    database.map { it.products to it.categories }.distinctUntilChanged()

  val filteredProducts: StateFlow<List<Product>> =
    combine(catalogSlice, searchQuery, selectedCategoryId, filterTab, sortOption) { (products, categories), query, catId, tab, sort ->
      val q = query.trim().lowercase()
      val enabledCats = categories.filter { it.isEnabled }.map { it.id }.toSet()
      val base =
        products.filter { p ->
          val enabledOk = p.isLivePublicly() && (enabledCats.isEmpty() || enabledCats.contains(p.categoryId) || p.categoryId == "all")
          val matchesCat = catId == "all" || p.categoryId == catId
          val matchesQuery =
            q.isBlank() ||
              p.name.lowercase().contains(q) ||
              p.subtitle.lowercase().contains(q) ||
              p.id.lowercase().contains(q) ||
              p.tags.any { it.lowercase().contains(q) } ||
              p.description.lowercase().contains(q) ||
              p.sellerName.lowercase().contains(q)
          val matchesTab =
            when (tab) {
              CatalogFilterTab.ALL -> true
              CatalogFilterTab.CUSTOM -> p.isCustomizable
              CatalogFilterTab.BEST_SELLERS -> p.isBestSeller
              CatalogFilterTab.MEGA_DEALS -> p.isMegaDeal || p.isOnSale || p.discountPercent >= 35
            }
          enabledOk && matchesCat && matchesQuery && matchesTab
        }
      when (sort) {
        CatalogSortOption.FEATURED ->
          base.sortedWith(compareByDescending<Product> { it.isBestSeller || it.isFeatured }.thenByDescending { it.ratingCount })
        CatalogSortOption.PRICE_LOW_HIGH -> base.sortedBy { it.price }
        CatalogSortOption.PRICE_HIGH_LOW -> base.sortedByDescending { it.price }
        CatalogSortOption.HIGHEST_DISCOUNT -> base.sortedByDescending { it.discountPercent }
      }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val cartPricing: StateFlow<CartPricing> =
    combine(
      database.map { it.products to it.shopConfig }.distinctUntilChanged(),
      session.map { it.cartItems }.distinctUntilChanged(),
    ) { _, cartItems ->
      repository.calculateCartPricing(cartItems)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CartPricing(0.0, 0.0, 0.0, 0.0, 0.0))

  init {
    observeConnectivity()
    repository.refreshAppUpdateCheck()
    viewModelScope.launch {
      repository.permissionAlerts.collect { alert ->
        if (alert.isNotBlank()) showMessage(alert)
      }
    }
  }

  fun checkForAppUpdate() {
    repository.refreshAppUpdateCheck()
  }

  fun dismissOptionalAppUpdate(versionCode: Int) {
    _dismissedUpdateVersionCode.value = versionCode
  }

  private fun observeConnectivity() {
    val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      ?: return
    fun checkNow(): Boolean {
      val network = cm.activeNetwork ?: return true
      val caps = cm.getNetworkCapabilities(network) ?: return true
      return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
    _isOffline.value = checkNow()
    runCatching {
      cm.registerDefaultNetworkCallback(
        object : ConnectivityManager.NetworkCallback() {
          override fun onAvailable(network: Network) {
            _isOffline.value = false
          }

          override fun onLost(network: Network) {
            _isOffline.value = true
          }
        }
      )
    }
  }

  fun showMessage(msg: String) {
    _toastMessage.value = msg
  }

  fun clearMessage() {
    _toastMessage.value = null
  }

  private fun computeInitialStartupPhase(cfg: SplashPromoConfig): StartupPhase =
    when {
      cfg.splashEnabled -> StartupPhase.SPLASH
      cfg.openingPromoEnabled -> StartupPhase.OPENING_PROMO
      else -> StartupPhase.HOME
    }

  fun finishSplashStage() {
    if (_startupPhase.value != StartupPhase.SPLASH) return
    val promoCfg = database.value.shopConfig.splashPromo
    _startupPhase.value = if (promoCfg.openingPromoEnabled) StartupPhase.OPENING_PROMO else StartupPhase.HOME
  }

  fun dismissOpeningPromo() {
    _startupPhase.value = StartupPhase.HOME
    _welcomeDismissed.value = true
  }

  fun replayStartupPreview() {
    val cfg = database.value.shopConfig.splashPromo
    _startupPhase.value =
      when {
        cfg.splashEnabled -> StartupPhase.SPLASH
        cfg.openingPromoEnabled -> StartupPhase.OPENING_PROMO
        else -> StartupPhase.SPLASH
      }
  }

  fun handleOpeningPromoClick(
    promo: SplashPromoConfig,
    onOpenUrl: (String) -> Unit,
    onOpenWhatsapp: (String) -> Unit,
  ) {
    when (promo.openingPromoLinkType) {
      BannerLinkType.CATEGORY -> {
        _searchQuery.value = ""
        _filterTab.value = CatalogFilterTab.ALL
        selectCategory(promo.openingPromoLinkTarget.ifBlank { "all" })
      }
      BannerLinkType.PRODUCT -> {
        val target = promo.openingPromoLinkTarget
        if (database.value.products.any { it.id == target }) {
          openModal(ActiveModal.ProductDetail(target))
        }
      }
      BannerLinkType.WHATSAPP -> onOpenWhatsapp("Hi ${database.value.shopConfig.shopName}, I want to know more about ${promo.openingPromoTitle}!")
      BannerLinkType.URL -> if (promo.openingPromoLinkTarget.startsWith("http")) onOpenUrl(promo.openingPromoLinkTarget)
    }
    dismissOpeningPromo()
  }

  fun dismissWelcomeIntro() {
    dismissOpeningPromo()
  }

  fun setSearchQuery(q: String) {
    _searchQuery.value = q
  }

  fun selectCategory(catId: String) {
    _selectedCategoryId.value = catId
  }

  fun setFilterTab(tab: CatalogFilterTab) {
    _filterTab.value = tab
  }

  fun setSortOption(sort: CatalogSortOption) {
    _sortOption.value = sort
  }

  fun openModal(modal: ActiveModal) {
    if (modal is ActiveModal.ThemeCustomizer && !repository.isAdminOrOwnerSignedIn) {
      showMessage(
        if (session.value.appLanguage == AppLanguage.BN) {
          "থিম কাস্টমাইজ করতে ওনার বা অ্যাডমিন ফায়ারবেস অ্যাকাউন্ট দিয়ে সাইন ইন করুন।"
        } else {
          "Owner or Admin Firebase sign-in is required to customize store themes."
        }
      )
      return
    }
    if (modal is ActiveModal.SellerPortal || modal is ActiveModal.AdminAuthOrPanel) {
      repository.syncAdCampaignLifecycles()
    }
    if (modal is ActiveModal.AiAssistant) {
      _aiRole.value = modal.initialRole
    }
    _activeModal.value = modal
  }

  fun setAppLanguage(language: AppLanguage) {
    repository.setAppLanguage(language)
    voiceCallManager.updateLanguage(language)
  }

  fun startAiVoiceCall(role: AssistantRole = _aiRole.value) {
    _aiRole.value = role
    val dbSnapshot = database.value
    val lang = session.value.appLanguage
    val assistantName = dbSnapshot.shopConfig.aiAssistantName.ifBlank { "Riya" }
    val roleTitle = dbSnapshot.shopConfig.aiAssistantRoleTitle.ifBlank { "Support Desk" }
    voiceCallManager.startCall(
      assistantName = assistantName,
      roleTitle = roleTitle,
      shopName = dbSnapshot.shopConfig.shopName,
      language = lang,
    )
  }

  fun endAiVoiceCall() {
    voiceCallManager.endCall()
  }

  fun toggleVoiceCallMute() {
    voiceCallManager.toggleMute()
  }

  fun toggleVoiceCallSpeaker() {
    voiceCallManager.toggleSpeaker()
  }

  fun tapVoiceCallMic() {
    voiceCallManager.tapMicToTalk()
  }

  fun sendVoiceCallPromptText(text: String) {
    voiceCallManager.sendManualSpokenFallback(text)
  }

  fun notifyVoiceCallMicPermission(granted: Boolean) {
    voiceCallManager.onMicPermissionResult(granted)
  }

  @OptIn(com.google.firebase.ai.type.PublicPreviewAPI::class)
  private suspend fun connectLiveSessionForCall(language: AppLanguage): com.google.firebase.ai.type.LiveSession? {
    val dbSnapshot = database.value
    val activeSeller = session.value.activeSellerId?.let { id -> dbSnapshot.sellers.firstOrNull { it.id == id } }
    return aiSupportRepository.connectLiveVoiceSession(
      db = dbSnapshot,
      activeSeller = activeSeller,
      role = _aiRole.value,
      language = language,
    )
  }

  private fun persistChatTurn(
    role: AssistantRole,
    language: AppLanguage,
    isUserMessage: Boolean,
    isVoiceTurn: Boolean,
    text: String,
    imageUri: String = "",
  ) {
    val clean = text.trim()
    val cleanImg = imageUri.trim()
    if (clean.isBlank() && cleanImg.isBlank()) return
    val dbSnapshot = database.value
    val s = session.value
    val cust = repository.getLoggedInCustomer(dbSnapshot, s)
    val seller = s.activeSellerId?.let { id -> dbSnapshot.sellers.firstOrNull { it.id == id } }
    val guestId = repository.getOrCreateDeviceChatId()

    val participantRole: String
    val sessionKey: String
    val participantName: String
    val participantPhone: String
    val sellerId: String

    if (role == AssistantRole.SELLER_SUPPORT && seller != null) {
      participantRole = "SELLER"
      participantPhone = seller.phone
      participantName = "${seller.shopName} (${seller.ownerName})"
      sellerId = seller.id
      sessionKey = "seller_${seller.phone.ifBlank { seller.id }}"
    } else if (cust != null) {
      participantRole = if (role == AssistantRole.SELLER_SUPPORT) "SELLER" else "CUSTOMER"
      participantPhone = cust.phone
      participantName = cust.name.ifBlank { "Customer" }
      sellerId = seller?.id.orEmpty()
      sessionKey =
        when {
          cust.phone.length == 10 -> "cust_${cust.phone}"
          cust.email.isNotBlank() -> "cust_${cust.email.lowercase()}"
          else -> guestId
        }
    } else if (seller != null) {
      participantRole = "SELLER"
      participantPhone = seller.phone
      participantName = "${seller.shopName} (${seller.ownerName})"
      sellerId = seller.id
      sessionKey = "seller_${seller.phone.ifBlank { seller.id }}"
    } else {
      participantRole = if (role == AssistantRole.SELLER_SUPPORT) "SELLER" else "CUSTOMER"
      participantPhone = ""
      participantName = "Guest Visitor"
      sellerId = ""
      sessionKey = guestId
    }

    repository.recordSupportChatMessage(
      sessionKey = sessionKey,
      participantName = participantName,
      participantPhone = participantPhone,
      participantRole = participantRole,
      sellerId = sellerId,
      isUserMessage = isUserMessage,
      isVoiceTurn = isVoiceTurn,
      messageText = clean,
      languageCode = language.code,
      imageUri = cleanImg,
    )
  }

  private fun recordLiveVoiceTurn(userText: String, assistantText: String) {
    val role = _aiRole.value
    val lang = session.value.appLanguage
    val updated = _aiMessages.value.toMutableList()
    if (userText.isNotBlank()) {
      val cleanUser = userText.trim()
      updated += AiChatMessage(isUser = true, text = cleanUser, role = role, isVoiceTurn = true)
      persistChatTurn(role, lang, isUserMessage = true, isVoiceTurn = true, text = cleanUser)
    }
    if (assistantText.isNotBlank()) {
      val cleanBot = assistantText.trim()
      updated += AiChatMessage(isUser = false, text = cleanBot, role = role, isVoiceTurn = true)
      persistChatTurn(role, lang, isUserMessage = false, isVoiceTurn = true, text = cleanBot)
    }
    _aiMessages.value = updated
  }

  private suspend fun processVoiceCallAudioTurn(wavBytes: ByteArray): VoiceAudioTurnResult {
    val role = _aiRole.value
    val lang = session.value.appLanguage
    val dbSnapshot = database.value
    val activeSeller = session.value.activeSellerId?.let { id -> dbSnapshot.sellers.firstOrNull { it.id == id } }
    val historyBefore = _aiMessages.value

    val result =
      aiSupportRepository.generateVoiceCallReplyFromAudio(
        db = dbSnapshot,
        activeSeller = activeSeller,
        role = role,
        language = lang,
        history = historyBefore,
        wavAudioBytes = wavBytes,
      )

    if (!result.wasUnclear && result.heardTranscript.isNotBlank()) {
      val updated = mutableListOf<AiChatMessage>()
      updated += historyBefore
      updated += AiChatMessage(isUser = true, text = result.heardTranscript, role = role, isVoiceTurn = true)
      persistChatTurn(role, lang, isUserMessage = true, isVoiceTurn = true, text = result.heardTranscript)
      if (result.spokenReply.isNotBlank()) {
        updated += AiChatMessage(isUser = false, text = result.spokenReply, role = role, isVoiceTurn = true)
        persistChatTurn(role, lang, isUserMessage = false, isVoiceTurn = true, text = result.spokenReply)
      }
      _aiMessages.value = updated
    }
    return result
  }

  private suspend fun processVoiceCallTurn(spokenText: String): String {
    val clean = spokenText.trim()
    val role = _aiRole.value
    val lang = session.value.appLanguage
    val dbSnapshot = database.value
    val activeSeller = session.value.activeSellerId?.let { id -> dbSnapshot.sellers.firstOrNull { it.id == id } }
    val historyBefore = _aiMessages.value
    val userTurn = AiChatMessage(isUser = true, text = clean, role = role, isVoiceTurn = true)
    _aiMessages.value = historyBefore + userTurn
    persistChatTurn(role, lang, isUserMessage = true, isVoiceTurn = true, text = clean)

    val reply =
      aiSupportRepository.generateVoiceCallReply(
        db = dbSnapshot,
        activeSeller = activeSeller,
        role = role,
        language = lang,
        history = historyBefore,
        spokenMessage = clean,
      )
    if (reply.isNotBlank()) {
      _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = false, text = reply, role = role, isVoiceTurn = true)
      persistChatTurn(role, lang, isUserMessage = false, isVoiceTurn = true, text = reply)
    }
    return reply
  }

  fun setAiRole(role: AssistantRole) {
    _aiRole.value = role
  }

  fun clearAiChat() {
    _aiMessages.value = emptyList()
    _aiUiState.value = AiUiState.Idle
  }

  fun dismissAiError() {
    if (_aiUiState.value is AiUiState.Error) {
      _aiUiState.value = AiUiState.Idle
    }
  }

  private fun decodeChatImagePayload(rawUri: String): Pair<ByteArray, String>? {
    val trimmed = rawUri.trim()
    if (trimmed.isBlank()) return null
    if (trimmed.startsWith("data:image/", ignoreCase = true) && trimmed.contains(",")) {
      val header = trimmed.substringBefore(",")
      val mime = header.substringAfter("data:").substringBefore(";").ifBlank { "image/jpeg" }
      val b64 = trimmed.substringAfter(",")
      val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
      if (bytes != null && bytes.isNotEmpty()) return bytes to mime
    }
    return runCatching {
      val ctx = getApplication<Application>().applicationContext
      val parsed = Uri.parse(trimmed)
      val bytes =
        if (parsed.scheme == "file" && parsed.path != null) File(parsed.path!!).readBytes()
        else ctx.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
      if (bytes != null && bytes.isNotEmpty()) bytes to "image/jpeg" else null
    }.getOrNull()
  }

  fun sendAiMessage(text: String, imageUri: String = "") {
    val clean = text.trim()
    val cleanImg = imageUri.trim()
    val state = _aiUiState.value
    if ((clean.isBlank() && cleanImg.isBlank()) || state is AiUiState.Loading || state is AiUiState.Streaming) return
    val role = _aiRole.value
    val lang = session.value.appLanguage
    val displayText = clean.ifBlank { if (lang == AppLanguage.BN) "ছবি পাঠানো হয়েছে" else "Photo attached" }
    val userMsg = AiChatMessage(isUser = true, text = displayText, role = role, imageUri = cleanImg)
    val historyBefore = _aiMessages.value
    _aiMessages.value = historyBefore + userMsg
    _aiUiState.value = AiUiState.Loading
    persistChatTurn(role, lang, isUserMessage = true, isVoiceTurn = false, text = displayText, imageUri = cleanImg)
    viewModelScope.launch {
      try {
        val dbSnapshot = database.value
        val activeSeller = session.value.activeSellerId?.let { id -> dbSnapshot.sellers.firstOrNull { it.id == id } }
        val imgPayload = withContext(Dispatchers.IO) { decodeChatImagePayload(cleanImg) }
        val reply =
          aiSupportRepository.streamReply(
            db = dbSnapshot,
            activeSeller = activeSeller,
            role = role,
            language = lang,
            history = historyBefore,
            userMessage = clean,
            userImageBytes = imgPayload?.first,
            userImageMime = imgPayload?.second ?: "image/jpeg",
            onStreamingChunk = { partial ->
              _aiUiState.value = AiUiState.Streaming(partial)
            },
          )
        if (reply.isNotBlank()) {
          val botMsg = AiChatMessage(isUser = false, text = reply, role = role)
          _aiMessages.value = _aiMessages.value + botMsg
          _aiUiState.value = AiUiState.Success(reply)
          persistChatTurn(role, lang, isUserMessage = false, isVoiceTurn = false, text = reply)
        } else {
          _aiUiState.value = AiUiState.Error("Empty response received. Please try again.")
        }
      } catch (e: TimeoutCancellationException) {
        Log.e("StoreViewModel", "Gemini request timed out after failover", e)
        _aiUiState.value = AiUiState.Error("Request timed out while connecting. Please check internet and try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e("StoreViewModel", "Gemini streaming failed", e)
        _aiUiState.value = AiUiState.Error(e.localizedMessage ?: "Unable to connect right now. Please try again.")
      }
    }
  }

  override fun onCleared() {
    voiceCallManager.shutdown()
    super.onCleared()
  }

  fun closeModal() {
    _activeModal.value = ActiveModal.None
    _bottomNavTab.value = BottomNavTab.HOME
  }

  fun selectBottomTab(tab: BottomNavTab) {
    _bottomNavTab.value = tab
    when (tab) {
      BottomNavTab.HOME -> closeModal()
      BottomNavTab.CATEGORIES -> openModal(ActiveModal.AllCategories)
      BottomNavTab.CART -> openModal(ActiveModal.CartDrawer)
      BottomNavTab.WISHLIST -> openModal(ActiveModal.Wishlist)
      BottomNavTab.ACCOUNT -> openModal(ActiveModal.CustomerAuth)
    }
  }

  fun handleBannerClick(banner: HeroBanner, onOpenUrl: (String) -> Unit, onOpenWhatsapp: (String) -> Unit) {
    when (banner.linkType) {
      BannerLinkType.CATEGORY -> {
        _searchQuery.value = ""
        _filterTab.value = CatalogFilterTab.ALL
        selectCategory(banner.linkTarget.ifBlank { "all" })
        val catName = database.value.categories.firstOrNull { it.id == banner.linkTarget }?.name
        showMessage(if (catName != null) "Showing $catName" else "Showing ${banner.title}")
      }
      BannerLinkType.PRODUCT -> {
        val targetProdId = banner.productId.ifBlank { banner.linkTarget }
        val matched =
          database.value.products.firstOrNull {
            it.id == targetProdId && (banner.sellerId.isBlank() || it.sellerId == banner.sellerId)
          } ?: database.value.products.firstOrNull { it.id == targetProdId }
        if (matched != null) {
          openModal(ActiveModal.ProductDetail(matched.id))
        } else {
          showMessage("Product not found for this banner.")
        }
      }
      BannerLinkType.WHATSAPP -> onOpenWhatsapp("Hi ${database.value.shopConfig.shopName}, I want to know more about ${banner.title}!")
      BannerLinkType.URL -> if (banner.linkTarget.startsWith("http")) onOpenUrl(banner.linkTarget)
    }
  }

  fun addToCart(product: Product, qty: Int = 1, customMessage: String = "", customPhotos: List<String> = emptyList()) {
    if (product.stock <= 0) {
      showMessage("Sorry, ${product.name} is currently out of stock.")
      return
    }
    repository.addToCart(product, qty, customMessage, customPhotos)
    showMessage("${product.name} added to cart!")
  }

  fun buyNow(product: Product, customMessage: String = "", customPhotos: List<String> = emptyList()) {
    if (product.stock <= 0) {
      showMessage("Sorry, ${product.name} is currently out of stock.")
      return
    }
    repository.addToCart(product, 1, customMessage, customPhotos)
    openModal(ActiveModal.CartDrawer)
  }

  fun toggleWishlist(productId: String) {
    val added = repository.toggleWishlist(productId)
    showMessage(if (added) "Saved to Wishlist!" else "Removed from Wishlist.")
  }

  suspend fun uploadOrCompactBannerMedia(uri: Uri): Pair<String, String> {
    val ctx = getApplication<Application>().applicationContext
    val jpegBytes =
      runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxOrig > 0 && maxOrig / sample > 960) {
          sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded =
          ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return@runCatching null
        val maxDim = maxOf(decoded.width, decoded.height).coerceAtLeast(1)
        val scaled =
          if (maxDim > 640) {
            val scale = 640f / maxDim.toFloat()
            Bitmap.createScaledBitmap(
              decoded,
              (decoded.width * scale).toInt().coerceAtLeast(1),
              (decoded.height * scale).toInt().coerceAtLeast(1),
              true,
            ).also { if (it != decoded) decoded.recycle() }
          } else decoded
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
        var bytes = out.toByteArray()
        if (bytes.size > 90_000) {
          out.reset()
          scaled.compress(Bitmap.CompressFormat.JPEG, 52, out)
          bytes = out.toByteArray()
        }
        scaled.recycle()
        bytes
      }.getOrNull()

    if (jpegBytes != null && jpegBytes.isNotEmpty()) {
      val (uploadedOk, uploadedUrl) =
        repository.firestoreBridge.uploadMediaBytes(
          storagePath = "hero_banners/ban_${System.currentTimeMillis()}.jpg",
          bytes = jpegBytes,
          mimeType = "image/jpeg",
        )
      if (uploadedOk && uploadedUrl.startsWith("http")) {
        return uploadedUrl to "Uploaded to Cloud Storage ✓"
      }
      val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
      return dataUrl to "Uploaded Photo Ready (${(jpegBytes.size / 1024).coerceAtLeast(1)} KB)"
    }

    val fallback = persistPickedMediaUri(uri)
    val label = if (fallback.startsWith("http")) "Cloud URL Ready ✓" else "Media Ready ✓"
    return fallback to label
  }

  fun persistPickedMediaUri(uri: Uri): String {
    val ctx = getApplication<Application>().applicationContext
    val dataUrl =
      runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxOrig > 0 && maxOrig / sample > 960) {
          sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded =
          ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return@runCatching null
        val maxDim = maxOf(decoded.width, decoded.height).coerceAtLeast(1)
        val scaled =
          if (maxDim > 480) {
            val scale = 480f / maxDim.toFloat()
            Bitmap.createScaledBitmap(
              decoded,
              (decoded.width * scale).toInt().coerceAtLeast(1),
              (decoded.height * scale).toInt().coerceAtLeast(1),
              true,
            ).also {
              if (it != decoded) decoded.recycle()
            }
          } else {
            decoded
          }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
        scaled.recycle()
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
      }.getOrNull()
    if (!dataUrl.isNullOrBlank()) return dataUrl

    return runCatching {
      val uploadsDir = File(ctx.filesDir, "uploads").apply { mkdirs() }
      val dest = File(uploadsDir, "media_${UUID.randomUUID().toString().take(8)}.jpg")
      ctx.contentResolver.openInputStream(uri)?.use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
      }
      Uri.fromFile(dest).toString()
    }.getOrElse { uri.toString() }
  }

  fun syncStoreToFirestoreNow() {
    if (!repository.isAdminOrOwnerSignedIn) {
      showMessage("Owner or Admin Firebase sign-in is required to sync store catalog.")
      return
    }
    repository.seedCatalogToFirestoreNow()
    showMessage("Syncing store catalog & settings to Cloud Firestore...")
  }

  suspend fun signInWithFirebaseEmail(email: String, password: String): AuthActionOutcome {
    val res = repository.signInWithFirebaseEmail(email, password)
    if (res.success) {
      showMessage("Signed in as ${res.email.ifBlank { res.displayName }} (${res.role.name.lowercase()})")
    } else if (res.errorMessage.isNotBlank()) {
      showMessage(res.errorMessage)
    }
    return res
  }

  suspend fun signUpCustomerWithFirebaseEmail(
    email: String,
    password: String,
    name: String,
    phone: String,
  ): AuthActionOutcome {
    val res = repository.signUpCustomerWithFirebaseEmail(email, password, name, phone)
    if (res.success) {
      showMessage("Customer account created & signed in: ${res.displayName.ifBlank { res.email }}")
    } else if (res.errorMessage.isNotBlank()) {
      showMessage(res.errorMessage)
    }
    return res
  }

  fun completeGoogleCustomerSignIn(profile: VerifiedGoogleProfile): CustomerAccount {
    val account = repository.signInWithVerifiedGoogleAccount(profile)
    viewModelScope.launch {
      repository.syncGoogleSignInToWebBridge(profile, ensureCustomerDoc = true)
    }
    showMessage("Verified Login successful: ${account.name.ifBlank { account.email }}")
    return account
  }

  suspend fun completeGoogleAdminSignIn(profile: VerifiedGoogleProfile): AuthActionOutcome {
    val res = repository.syncGoogleSignInToWebBridge(profile, ensureCustomerDoc = false)
    if (!res.success && res.errorMessage.isNotBlank()) {
      showMessage(res.errorMessage)
    }
    return res
  }

  fun signOutFirebaseSession(context: Context) {
    repository.signOutFirebase()
    GoogleAuthHelper.signOutGoogle(context, viewModelScope) {
      showMessage("Signed out of Firebase session.")
    }
  }

  fun signOutCustomer(context: Context) {
    repository.logoutCustomer()
    repository.signOutFirebase()
    GoogleAuthHelper.signOutGoogle(context, viewModelScope) {
      showMessage("Signed out securely.")
    }
  }

  suspend fun requestOtp(phone: String): OtpChallengeResult = repository.sendCustomerOtp(phone)

  fun verifyOtp(phone: String, code: String, name: String): Pair<Boolean, String> {
    val res = repository.verifyCustomerOtp(phone, code, name)
    showMessage(res.second)
    return res
  }

  fun placeOrder(
    customerName: String,
    customerPhone: String,
    altPhone: String,
    address: String,
    city: String,
    pincode: String,
    notes: String,
    paymentMethod: PaymentMethod,
    utrNumber: String = "",
    markPaidImmediately: Boolean = false,
    paymentProofUri: String = "",
  ): Order? {
    val order =
      repository.placeOrder(
        customerName = customerName,
        customerPhone = customerPhone,
        altPhone = altPhone,
        address = address,
        city = city,
        pincode = pincode,
        notes = notes,
        paymentMethod = paymentMethod,
        utrNumber = utrNumber,
        markPaidImmediately = markPaidImmediately,
        paymentProofUri = paymentProofUri,
      )
    if (order != null) {
      _lastPlacedOrder.value = order
      val isOnline =
        paymentMethod in setOf(
          PaymentMethod.UPI,
          PaymentMethod.NAVI_UPI,
          PaymentMethod.RAZORPAY,
          PaymentMethod.PHONEPE,
          PaymentMethod.CASHFREE,
        )
      showMessage(
        if (isOnline) "Order ${order.id} submitted! Payment verification by store owner is pending."
        else "Order ${order.id} placed! Thank you for shopping with ${database.value.shopConfig.shopName}."
      )
    } else {
      val check =
        SecurityUtils.validateDeliveryDetails(
          customerName = customerName,
          customerPhone = customerPhone,
          address = address,
          city = city,
          pincode = pincode,
          language = session.value.appLanguage,
        )
      if (!check.isValid) {
        showMessage(check.summaryMessage)
      } else if (
        paymentMethod in setOf(
          PaymentMethod.UPI,
          PaymentMethod.NAVI_UPI,
          PaymentMethod.RAZORPAY,
          PaymentMethod.PHONEPE,
          PaymentMethod.CASHFREE,
        )
      ) {
        val (_, utrErr) =
          SecurityUtils.validateUtrNumber(utrNumber, database.value.orders, session.value.appLanguage)
        showMessage(utrErr)
      }
    }
    return order
  }

  fun sendTestSms(apiKey: String, testPhone: String, onResult: (Boolean, String) -> Unit) {
    viewModelScope.launch {
      val res = SecurityUtils.sendFast2SmsTest(apiKey, testPhone, database.value.shopConfig.shopName)
      onResult(res.first, res.second)
    }
  }

  fun recordAdImpression(campaignId: String, placement: String) {
    val key = "$campaignId|$placement"
    if (!recordedImpressionKeys.add(key)) return
    viewModelScope.launch(Dispatchers.Default) {
      repository.recordAdImpression(campaignId, placement)
    }
  }

  fun recordAdClick(campaignId: String, placement: String) {
    viewModelScope.launch(Dispatchers.Default) {
      repository.recordAdClick(campaignId, placement)
    }
  }

  fun exportAndShareCampaignReport(context: Context) {
    val csvText = AdPromotionEngine.buildCampaignReportCsv(database.value)
    runCatching {
      val file = File(context.cacheDir, "campaign_report_${System.currentTimeMillis()}.csv")
      file.writeText(csvText)
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_SUBJECT, "${database.value.shopConfig.shopName} - Ad Campaign Report CSV")
          putExtra(Intent.EXTRA_TEXT, csvText)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(
        Intent.createChooser(intent, "Share / Download Campaign Report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
      showMessage("Campaign report ready (${database.value.promotionCampaigns.size} campaigns exported)!")
    }.onFailure {
      showMessage("Unable to open share sheet for CSV report.")
    }
  }

  fun handleIncomingDeepLink(rawLink: String?): Boolean {
    val clean = rawLink?.trim().orEmpty()
    if (clean.isBlank()) return false
    val uri = runCatching { Uri.parse(clean) }.getOrNull() ?: return false
    val host = uri.host.orEmpty().lowercase()
    val path = uri.path.orEmpty().lowercase()

    return when {
      host == "product" || path.startsWith("/product") -> {
        val prod = repository.resolveOrImportSharedProduct(uri)
        if (prod != null) {
          dismissOpeningPromo()
          openModal(ActiveModal.ProductDetail(prod.id))
          showMessage("Opened shared gift: ${prod.name}")
          true
        } else {
          val idMatch = database.value.products.firstOrNull { it.id.equals(clean, ignoreCase = true) }
          if (idMatch != null) {
            dismissOpeningPromo()
            openModal(ActiveModal.ProductDetail(idMatch.id))
            true
          } else {
            showMessage("Could not find shared product in link.")
            false
          }
        }
      }
      host == "catalog" || path.startsWith("/catalog") -> {
        val catParam = uri.getQueryParameter("cat")
        dismissOpeningPromo()
        if (!catParam.isNullOrBlank()) selectCategory(catParam) else selectCategory("all")
        closeModal()
        showMessage("Opened shared catalog: ${database.value.shopConfig.shopName}")
        true
      }
      else -> {
        val byId = database.value.products.firstOrNull { it.id.equals(clean, ignoreCase = true) }
        if (byId != null) {
          dismissOpeningPromo()
          openModal(ActiveModal.ProductDetail(byId.id))
          true
        } else {
          false
        }
      }
    }
  }
}
