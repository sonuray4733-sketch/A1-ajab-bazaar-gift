package com.example.data.ai

import android.util.Log
import com.example.data.model.*
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.util.UUID

private const val TAG = "GeminiAiSupport"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
  "unavailable",
  "overloaded",
  "high demand",
  "resource exhausted",
  "resource_exhausted",
  "quota",
  "rate limit",
  "too many requests",
  "deadline exceeded",
)

enum class AssistantRole(val label: String, val labelBn: String) {
  SELLER_SUPPORT("Seller Desk", "সেলার সাপোর্ট"),
  CUSTOMER_SUPPORT("Gift Concierge", "কাস্টমার হেল্প"),
}

data class AiChatMessage(
  val id: String = UUID.randomUUID().toString(),
  val isUser: Boolean,
  val text: String,
  val role: AssistantRole,
  val imageUri: String = "",
  val isVoiceTurn: Boolean = false,
  val timestamp: Long = System.currentTimeMillis(),
)

object AiProductCardParser {
  private val TAG_REGEX = Regex("\\[\\[PRODUCT:([^\\]]+)\\]\\]", RegexOption.IGNORE_CASE)
  private val PARTIAL_TAG_REGEX = Regex("\\[\\[PRODUCT:[^\\]]*$")
  private val PHOTO_OR_GIFT_INTENT_KEYWORDS = listOf(
    "photo", "pic", "picture", "image", "show", "gift", "mug", "lamp", "frame", "cushion",
    "bottle", "t-shirt", "hamper", "clock", "budget", "cheap", "low price", "under", "suggest",
    "ছবি", "ফটো", "দেখাও", "দাও", "গিফট", "কম দাম", "বাজেট", "উপহার", "সাজেশন",
  )

  fun sanitizeStreamingText(raw: String): String =
    raw.replace(TAG_REGEX, "").replace(PARTIAL_TAG_REGEX, "").trim()

  fun stripTagsAndExtractProducts(
    rawText: String,
    userPrompt: String?,
    allProducts: List<Product>,
  ): Pair<String, List<Product>> {
    val active = allProducts.filter { it.isLivePublicly() }
    val byId = active.associateBy { it.id.lowercase() }
    val matched = linkedMapOf<String, Product>()

    TAG_REGEX.findAll(rawText).forEach { m ->
      val id = m.groupValues[1].trim().lowercase()
      byId[id]?.let { matched[it.id] = it }
    }

    val cleanText = rawText.replace(TAG_REGEX, "").replace(Regex("\n{3,}"), "\n\n").trim()

    if (matched.isEmpty()) {
      val combinedQuery = "${userPrompt.orEmpty()} $cleanText".lowercase()
      // Match products whose exact or key name appears in the reply
      active.forEach { prod ->
        if (cleanText.contains(prod.name, ignoreCase = true)) {
          matched[prod.id] = prod
        }
      }
      // If user/assistant discussed photos, budget gifts, or recommendations, ensure rich photo cards appear
      val hasGiftPhotoIntent = PHOTO_OR_GIFT_INTENT_KEYWORDS.any { combinedQuery.contains(it) }
      if (matched.isEmpty() && hasGiftPhotoIntent && active.isNotEmpty()) {
        val wantsLowBudget = listOf("কম", "low", "cheap", "budget", "under", "বাজেট", "সস্তা").any { combinedQuery.contains(it) }
        val tokenCandidates =
          combinedQuery.split(Regex("[\\s,?!।]+")).filter { it.length >= 3 }
        val scored =
          active.map { p ->
            val hay = "${p.name} ${p.subtitle} ${p.tags.joinToString(" ")}".lowercase()
            val hits = tokenCandidates.count { tok -> hay.contains(tok) }
            p to hits
          }
        val bestHits = scored.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        val pool =
          when {
            wantsLowBudget -> active.sortedBy { it.price }
            bestHits.isNotEmpty() -> bestHits
            else -> active.sortedByDescending { it.isFeatured || it.isBestSeller }
          }
        pool.take(4).forEach { matched[it.id] = it }
      }
    }

    return cleanText to matched.values.take(6).toList()
  }
}

data class AiQuickPrompt(
  val chipLabel: String,
  val prompt: String,
  val role: AssistantRole,
)

data class SellerPerformanceAudit(
  val sellerId: String,
  val shopName: String,
  val healthScore: Int,
  val statusSummary: String,
  val detectedIssues: List<String>,
  val recommendedFixes: List<String>,
)

object SellerAuditEngine {
  fun auditSeller(
    db: StoreDatabase,
    seller: SellerAccount,
    language: AppLanguage = AppLanguage.EN,
  ): SellerPerformanceAudit {
    val isBn = language == AppLanguage.BN
    val sellerProds = db.products.filter { it.sellerId == seller.id }
    val sellerOrders = db.orders.filter { o -> o.items.any { it.sellerId == seller.id } }
    val pendingDispatch = sellerOrders.count { it.status in setOf(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING) }
    val missingAwb = sellerOrders.count { it.status == OrderStatus.SHIPPED && it.awbNumber.isBlank() }
    val oosCount = sellerProds.count { it.stock <= 0 }
    val activeAds = db.promotionCampaigns.count { it.sellerId == seller.id && it.status == AdCampaignStatus.ACTIVE }

    val issues = mutableListOf<String>()
    val fixes = mutableListOf<String>()
    var score = 100

    if (seller.status != SellerStatus.ACTIVE) {
      score -= 20
      issues +=
        if (isBn) "অ্যাকাউন্ট স্ট্যাটাস এখনো ${seller.status.label} অবস্থায় আছে।"
        else "Seller account status is currently ${seller.status.label}."
      fixes +=
        if (isBn) "Profile & KYC পূর্ণ রাখুন যেন দ্রুত ভেরিফিকেশন সম্পন্ন হয়।"
        else "Complete Profile & KYC details so admin verification completes quickly."
    }
    if (pendingDispatch > 0) {
      score -= 15
      issues +=
        if (isBn) "${pendingDispatch}টি অর্ডার এখনো ডিসপ্যাচ হয়নি (Pending/Processing)।"
        else "$pendingDispatch order(s) are still awaiting dispatch (Pending/Processing)."
      fixes +=
        if (isBn) "Orders ট্যাবে গিয়ে পার্সেল প্যাক করে Courier ও AWB সেভ করে Shipped করুন।"
        else "Open the Orders tab, pack the gift, select Courier & save AWB to mark Shipped."
    }
    if (missingAwb > 0) {
      score -= 10
      issues +=
        if (isBn) "${missingAwb}টি Shipped অর্ডারে AWB ট্র্যাকিং নম্বর দেওয়া হয়নি।"
        else "$missingAwb Shipped order(s) are missing an AWB tracking number."
      fixes +=
        if (isBn) "Orders ট্যাব থেকে সাথে সাথে AWB নম্বর আপডেট করুন যাতে কাস্টমার ট্র্যাক করতে পারে।"
        else "Update the AWB tracking number in Orders so customers can track delivery."
    }
    if (sellerProds.isEmpty()) {
      score -= 20
      issues +=
        if (isBn) "আপনার স্টোরে এখনো কোনো প্রোডাক্ট যোগ করা হয়নি।"
        else "No gift products added to your store catalog yet."
      fixes +=
        if (isBn) "Products ট্যাবে 'Add New Gift Product' চেপে ছবি, দাম ও ওজনসহ গিফট যোগ করুন।"
        else "Tap 'Add New Gift Product' in Products tab to list items with photos and pricing."
    } else if (oosCount > 0) {
      score -= 10
      issues +=
        if (isBn) "${oosCount}টি প্রোডাক্ট Out of Stock (স্টক ০) অবস্থায় পড়ে আছে।"
        else "$oosCount product(s) are currently Out of Stock (0 stock)."
      fixes +=
        if (isBn) "Products ট্যাবের স্টক সুইচ অন করুন নতুবা কাস্টমার অর্ডার করতে পারবে না।"
        else "Restock those items in the Products tab so customers can place orders."
    }
    if (seller.upiId.isBlank() || seller.bankAccount.isBlank() || seller.ifscCode.isBlank()) {
      score -= 15
      issues +=
        if (isBn) "UPI ID বা ব্যাংক অ্যাকাউন্ট / IFSC তথ্য অসম্পূর্ণ।"
        else "UPI ID or Bank Account / IFSC payout details are incomplete."
      fixes +=
        if (isBn) "Profile & KYC ট্যাবে গিয়ে UPI ও ব্যাংক তথ্য সেভ না করলে ৭-দিনের পেআউট আটকে যাবে।"
        else "Save UPI and Bank/IFSC details in Profile & KYC so 7-day payouts release smoothly."
    }
    if (seller.panNumber.isBlank() || seller.aadhaarLast4.isBlank() || seller.pickupAddress.isBlank()) {
      score -= 10
      issues +=
        if (isBn) "KYC (PAN / Aadhaar শেষ ৪ ডিজিট) বা পিকআপ ঠিকানা বাকি আছে।"
        else "KYC (PAN / Aadhaar last 4) or pickup address is still pending."
      fixes +=
        if (isBn) "Profile & KYC ট্যাবে সঠিক ঠিকানা ও KYC আপডেট করুন।"
        else "Update your verified pickup address and KYC inside Profile & KYC."
    }
    if (sellerProds.isNotEmpty() && activeAds == 0) {
      score -= 5
      issues +=
        if (isBn) "কোনো Sponsored বিজ্ঞাপন (Ad) চালু নেই—ফলে অর্গানিক রিচ কম হতে পারে।"
        else "No Sponsored Ad campaign is active right now, which can limit visibility."
      fixes +=
        if (isBn) "Promote ট্যাবে ₹${db.advertisementSettings.minTotalBudget.toInt()} থেকে ক্যাম্পেইন চালু করে বিক্রি বাড়াতে পারেন।"
        else "Launch a promoted ad in the Promote tab starting from ₹${db.advertisementSettings.minTotalBudget.toInt()} to boost sales."
    }

    if (issues.isEmpty()) {
      fixes +=
        if (isBn) "দারুণ কাজ! সব অর্ডার, স্টক এবং KYC একদম ঠিক আছে। নিয়মিত নতুন গিফট যোগ করে বিক্রি আরও বাড়ান।"
        else "Great work! All orders, stock, and KYC look clean. Keep adding trending gifts to grow sales."
    }

    val boundedScore = score.coerceIn(20, 100)
    val summary =
      when {
        boundedScore >= 85 -> if (isBn) "চমৎকার পারফরম্যান্স ($boundedScore/100)" else "Excellent Performance ($boundedScore/100)"
        boundedScore >= 65 -> if (isBn) "ভালো, তবে কিছু ভুল ঠিক করা দরকার ($boundedScore/100)" else "Good, Needs Minor Fixes ($boundedScore/100)"
        else -> if (isBn) "জরুরি উন্নতি প্রয়োজন ($boundedScore/100)" else "Urgent Fixes Needed ($boundedScore/100)"
      }

    return SellerPerformanceAudit(
      sellerId = seller.id,
      shopName = seller.shopName,
      healthScore = boundedScore,
      statusSummary = summary,
      detectedIssues = issues,
      recommendedFixes = fixes,
    )
  }
}

data class VoiceAudioTurnResult(
  val heardTranscript: String,
  val spokenReply: String,
  val wasUnclear: Boolean = false,
)

interface AiSupportRepository {
  val isFirebaseConnected: Boolean
  val lastSpeechErrorMessage: String?
    get() = null

  suspend fun streamReply(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
    history: List<AiChatMessage>,
    userMessage: String,
    userImageBytes: ByteArray? = null,
    userImageMime: String = "image/jpeg",
    onStreamingChunk: (String) -> Unit,
  ): String

  suspend fun generateVoiceCallReply(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
    history: List<AiChatMessage>,
    spokenMessage: String,
  ): String

  suspend fun generateVoiceCallReplyFromAudio(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
    history: List<AiChatMessage>,
    wavAudioBytes: ByteArray,
  ): VoiceAudioTurnResult

  suspend fun streamSpeechPcm(
    text: String,
    language: AppLanguage,
    onPcmChunk: (ByteArray) -> Unit,
  ): Boolean

  @OptIn(PublicPreviewAPI::class)
  suspend fun connectLiveVoiceSession(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
  ): LiveSession?
}

object AiAssistantPresets {
  fun sellerQuickPrompts(lang: AppLanguage): List<AiQuickPrompt> =
    if (lang == AppLanguage.BN) {
      listOf(
        AiQuickPrompt(
          chipLabel = "কাজ ও ভুল অডিট",
          prompt = "আমার সেলার অ্যাকাউন্টের কাজ কেমন হচ্ছে আর আমার কী কী ভুল হচ্ছে একটু দেখে বলবেন?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "৭ দিনের পেমেন্ট",
          prompt = "আমার পেমেন্ট ও ৭ দিনের সাইকেল কবে আসবে আর কমিশন কীভাবে কাটা হয়?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "অর্ডার ও AWB ডিসপ্যাচ",
          prompt = "নতুন অর্ডার এলে কুরিয়ার বুকিং ও AWB ট্র্যাকিং নম্বর কীভাবে আপডেট করব?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "প্রোডাক্ট ও ভিডিও",
          prompt = "নতুন প্রোডাক্ট যোগ করতে ও ভিডিও আপলোড করতে কীভাবে কাজ করব?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "অ্যাড / প্রোমোশন",
          prompt = "প্রোডাক্ট প্রোমোশন বা স্পনসর্ড বিজ্ঞাপন কীভাবে দেব এবং কত বাজেট লাগবে?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "KYC ও ব্যাংক তথ্য",
          prompt = "UPI, ব্যাংক অ্যাকাউন্ট এবং PAN/Aadhaar KYC কীভাবে আপডেট করব?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
      )
    } else {
      listOf(
        AiQuickPrompt(
          chipLabel = "Performance & Fix Audit",
          prompt = "Please audit my seller account performance, point out any mistakes, and tell me how to fix them step by step.",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "7-Day Payouts",
          prompt = "When do my 7-day rolling settlement payouts arrive and how is platform commission calculated?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "Orders & AWB Dispatch",
          prompt = "How do I book a courier partner and update AWB tracking numbers for new orders?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "Products & Video",
          prompt = "How can I list new personalized gifts and add product videos in Seller Hub?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "Ads & Promotion",
          prompt = "How do I launch a sponsored ad campaign and what are the budget limits?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "KYC & Bank Details",
          prompt = "How do I update my UPI ID, bank account, and PAN/Aadhaar KYC details?",
          role = AssistantRole.SELLER_SUPPORT,
        ),
      )
    }

  fun customerQuickPrompts(lang: AppLanguage): List<AiQuickPrompt> =
    if (lang == AppLanguage.BN) {
      listOf(
        AiQuickPrompt(
          chipLabel = "অর্ডার ট্র্যাক করুন",
          prompt = "আমার অর্ডারটি এখন কোথায় আছে আর কবে হাতে পাব?",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "কাস্টম ফটো গিফট",
          prompt = "ছবি আপলোড করে ও নাম লিখে গিফট অর্ডার কীভাবে করব?",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "ডেলিভারি ও পেমেন্ট",
          prompt = "ডেলিভারি চার্জ কত আর ফ্রি ডেলিভারি ও COD/UPI কীভাবে কাজ করে?",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "সেরা গিফট সাজেশন",
          prompt = "বাজেটের মধ্যে সেরা কাস্টমাইজড গিফট বা কাপল গিফট কোনটা নেওয়া উচিত?",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
      )
    } else {
      listOf(
        AiQuickPrompt(
          chipLabel = "Track My Order",
          prompt = "Where is my gift order right now and how can I track delivery status?",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "Custom Photo Gifts",
          prompt = "How do I upload a custom photo and add a personal wish message to a gift?",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "Delivery & Payments",
          prompt = "What are the delivery charges, free shipping threshold, and COD or UPI payment options?",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
        AiQuickPrompt(
          chipLabel = "Best Gift Ideas",
          prompt = "Suggest the best personalized mugs, LED lamps, or couple gifts under my budget.",
          role = AssistantRole.CUSTOMER_SUPPORT,
        ),
      )
    }

  fun defaultSupportQuickPrompts(): List<SupportQuickPrompt> {
    val custEn = customerQuickPrompts(AppLanguage.EN)
    val custBn = customerQuickPrompts(AppLanguage.BN)
    val sellEn = sellerQuickPrompts(AppLanguage.EN)
    val sellBn = sellerQuickPrompts(AppLanguage.BN)
    val list = mutableListOf<SupportQuickPrompt>()
    custEn.forEachIndexed { idx, en ->
      val bn = custBn.getOrNull(idx)
      list +=
        SupportQuickPrompt(
          id = "def_cust_$idx",
          role = AssistantRole.CUSTOMER_SUPPORT.name,
          chipLabelEn = en.chipLabel,
          chipLabelBn = bn?.chipLabel.orEmpty(),
          promptEn = en.prompt,
          promptBn = bn?.prompt.orEmpty(),
          isEnabled = true,
        )
    }
    sellEn.forEachIndexed { idx, en ->
      val bn = sellBn.getOrNull(idx)
      list +=
        SupportQuickPrompt(
          id = "def_sell_$idx",
          role = AssistantRole.SELLER_SUPPORT.name,
          chipLabelEn = en.chipLabel,
          chipLabelBn = bn?.chipLabel.orEmpty(),
          promptEn = en.prompt,
          promptBn = bn?.prompt.orEmpty(),
          isEnabled = true,
        )
    }
    return list
  }

  fun resolveQuickPrompts(
    shopConfig: ShopConfig,
    role: AssistantRole,
    lang: AppLanguage,
  ): List<AiQuickPrompt> {
    if (!shopConfig.hasCustomQuickPrompts) {
      return if (role == AssistantRole.SELLER_SUPPORT) sellerQuickPrompts(lang) else customerQuickPrompts(lang)
    }
    return shopConfig.customQuickPrompts
      .filter { it.isEnabled && it.role.equals(role.name, ignoreCase = true) }
      .mapNotNull { item ->
        val label =
          if (lang == AppLanguage.BN) item.chipLabelBn.ifBlank { item.chipLabelEn }
          else item.chipLabelEn.ifBlank { item.chipLabelBn }
        val prompt =
          if (lang == AppLanguage.BN) item.promptBn.ifBlank { item.promptEn }
          else item.promptEn.ifBlank { item.promptBn }
        val finalLabel = label.trim()
        val finalPrompt = prompt.trim().ifBlank { finalLabel }
        if (finalLabel.isBlank()) null
        else AiQuickPrompt(chipLabel = finalLabel, prompt = finalPrompt, role = role)
      }
  }
}

class FirebaseGeminiAiRepository : AiSupportRepository {
  override val isFirebaseConnected: Boolean = true

  private fun buildSystemInstruction(
    assistantName: String,
    roleTitle: String,
    shopName: String,
    ownerName: String,
    voiceCallMode: Boolean,
  ): Content =
    content {
      val modeRules =
        if (voiceCallMode) {
          """
          VOICE CALL SPEAKING STYLE (YOU ARE ON A LIVE PHONE CALL):
          - You picked up a live voice call as $assistantName from $shopName.
          - Speak in short, warm, crisp conversational sentences (max 2 to 4 short sentences per turn) so it sounds 100% like a real human on the phone!
          - NEVER output markdown formatting (**bold**, bullets, numbered lists, hashtags), emojis, or long URLs—write clean plain spoken words only!
          - Reply in the exact language the caller speaks (English, Bengali, or Hindi).
          """.trimIndent()
        } else {
          """
          CHAT STYLE:
          - Keep replies clear, warm, practical, and empathetic — like a real human coordinator helping a store partner or gift shopper get things done immediately.
          - Match the user's language naturally: if they write in English, reply in warm natural English; if in Bengali, reply in natural conversational Bengali; if in Banglish or Hindi, match effortlessly.
          """.trimIndent()
        }

      text(
        """
        You are "$assistantName", the Senior $roleTitle Coordinator at $shopName (Kolkata, India; Store Owner: $ownerName).

        CRITICAL PERSONA & HUMAN SPEECH RULES (MUST FOLLOW STRICTLY):
        1. Talk 100% like a warm, caring, intelligent real human coordinator named $assistantName — NEVER sound robotic, NEVER say "As an AI", "I am an AI assistant", "language model", "according to the JSON/context", or reveal technical internals. Nobody talking to you should ever feel they are speaking to a bot.
        2. $modeRules
        3. Use the LIVE STORE & SELLER DATA supplied in each turn to give exact, accurate answers without forcing sellers to call the owner. If a seller has mistakes (unshipped orders, missing AWB, out-of-stock items, incomplete UPI/bank/KYC, inactive campaigns, missing pickup address), gently point them out and explain the exact steps inside Seller Hub to fix them.
        4. Never fabricate orders, prices, or policies that contradict the live store snapshot provided.
        5. PRODUCT PHOTOS IN CHAT (CRITICAL): You CAN send real clickable product photo cards inside chat! Whenever recommending gifts, answering low-budget queries, or when a customer asks for photos/images ("ছবি দেখাও", "ছবি দাও", "show photo"), NEVER say you cannot send photos or images. Warmly recommend the best matching gifts with their ₹ prices and ALWAYS include their exact tag(s) in the format [[PRODUCT:product_id]] (for example [[PRODUCT:prod_magic_mug]]) on new lines so the app displays their real photos, prices, View & Add buttons!
        6. OWNER PAYMENT & UTR AUDIT: Whenever asked about store money, online payments, or UTR verification, cite the exact figures from LIVE PAYMENT & UTR AUDIT SUMMARY — clearly separating Verified Paid money from Pending UTR Verification and Unpaid/Failed orders.
        """.trimIndent()
      )
    }

  private fun createModel(
    modelName: String,
    level: ThinkingLevel,
    instruction: Content,
    maxTokens: Int = 2048,
  ): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        temperature = 0.7f
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = instruction,
    )

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL throws HTTP 400); gemini-3.5-flash-lite handles failover at MINIMAL.
  private suspend fun <T> runWithDynamicModels(
    instruction: Content,
    maxTokens: Int = 2048,
    block: suspend (GenerativeModel) -> T,
  ): T {
    val primary = createModel("gemini-4-hydrogen", ThinkingLevel.LOW, instruction, maxTokens)
    val fallback = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, instruction, maxTokens)
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to gemini-3.5-flash-lite", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient error; falling back to gemini-3.5-flash-lite", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  // Ultra-low-latency voice turn execution: flash-lite with MINIMAL thinking responds ~3x faster on calls.
  private suspend fun <T> runVoiceFastModels(
    instruction: Content,
    maxTokens: Int = 512,
    block: suspend (GenerativeModel) -> T,
  ): T {
    val fastPrimary = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, instruction, maxTokens)
    val smartFallback = createModel("gemini-4-hydrogen", ThinkingLevel.LOW, instruction, maxTokens)
    try {
      return withTimeout(10_000L) { block(fastPrimary) }
    } catch (c: CancellationException) {
      if (c is TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "Fast voice model timed out; trying gemini-4-hydrogen", c)
      } else {
        throw c
      }
    } catch (e: Exception) {
      Log.w(TAG, "Fast voice model failed; trying gemini-4-hydrogen", e)
    }
    return withTimeout(18_000L) { block(smartFallback) }
  }

  override suspend fun streamReply(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
    history: List<AiChatMessage>,
    userMessage: String,
    userImageBytes: ByteArray?,
    userImageMime: String,
    onStreamingChunk: (String) -> Unit,
  ): String {
    val cfg = db.shopConfig
    val assistantName = cfg.aiAssistantName.ifBlank { "Riya" }
    val roleTitle = cfg.aiAssistantRoleTitle.ifBlank { "Support Desk" }
    val instruction = buildSystemInstruction(assistantName, roleTitle, cfg.shopName, cfg.ownerName, voiceCallMode = false)
    val liveContext = buildLiveStoreContext(db, activeSeller, role, language)
    val recentHistory =
      history
        .filter { it.role == role }
        .takeLast(10)
        .map { msg ->
          val body =
            when {
              msg.text.isNotBlank() && msg.imageUri.isNotBlank() -> "${msg.text}\n[User attached a photo]"
              msg.imageUri.isNotBlank() -> "[User attached a photo]"
              else -> msg.text
            }
          content(if (msg.isUser) "user" else "model") {
            text(body)
          }
        }

    val hasAttachedPhoto = userImageBytes != null && userImageBytes.isNotEmpty()
    val effectiveMessage =
      userMessage.trim().ifBlank {
        if (hasAttachedPhoto) {
          if (language == AppLanguage.BN) "আমি এই ছবিটি পাঠালাম। অনুগ্রহ করে ছবিটি দেখে সাহায্য করুন।"
          else "Please examine this photo I just sent and help me accordingly."
        } else ""
      }

    val augmentedTurnPrompt =
      """
      [LIVE STORE CONTEXT — PREFERRED UI LANGUAGE: ${language.displayLabel} (${language.code})]
      $liveContext

      ${if (hasAttachedPhoto) "[CUSTOMER / SELLER ATTACHED A PHOTO — EXAMINE THE ATTACHED IMAGE CAREFULLY AND RESPOND HELPFULLY IN NATURAL CONVERSATION]\n" else ""}[USER MESSAGE TO REPLY TO AS HUMAN COORDINATOR $assistantName]
      $effectiveMessage
      """.trimIndent()

    val userTurnContent =
      content("user") {
        if (userImageBytes != null && userImageBytes.isNotEmpty()) {
          inlineData(userImageBytes, userImageMime.ifBlank { "image/jpeg" })
        }
        text(augmentedTurnPrompt)
      }

    return runWithDynamicModels(instruction, maxTokens = 2048) { model ->
      val chat = model.startChat(history = recentHistory)
      val accumulatedText = StringBuilder()
      chat.sendMessageStream(userTurnContent).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          accumulatedText.append(delta)
          onStreamingChunk(accumulatedText.toString())
        }
      }
      accumulatedText.toString()
    }
  }

  override suspend fun generateVoiceCallReply(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
    history: List<AiChatMessage>,
    spokenMessage: String,
  ): String {
    val cfg = db.shopConfig
    val assistantName = cfg.aiAssistantName.ifBlank { "Riya" }
    val roleTitle = cfg.aiAssistantRoleTitle.ifBlank { "Support Desk" }
    val instruction = buildSystemInstruction(assistantName, roleTitle, cfg.shopName, cfg.ownerName, voiceCallMode = true)
    val liveContext = buildLiveStoreContext(db, activeSeller, role, language)
    val recentHistory =
      history
        .filter { it.role == role }
        .takeLast(8)
        .map { msg ->
          content(if (msg.isUser) "user" else "model") {
            text(msg.text)
          }
        }

    val voicePrompt =
      """
      [LIVE STORE CONTEXT FOR PHONE CALL — DEFAULT CALLER LANGUAGE: ${language.displayLabel}]
      $liveContext

      [CALLER SPOKE ON PHONE TO $assistantName — REPLY IN 2-4 SHORT SPOKEN SENTENCES WITH ZERO MARKDOWN]
      $spokenMessage
      """.trimIndent()

    return runVoiceFastModels(instruction, maxTokens = 450) { model ->
      val chat = model.startChat(history = recentHistory)
      val buffer = StringBuilder()
      chat.sendMessageStream(voicePrompt).collect { chunk ->
        chunk.text?.let { buffer.append(it) }
      }
      sanitizeSpokenText(buffer.toString())
    }
  }

  override suspend fun generateVoiceCallReplyFromAudio(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
    history: List<AiChatMessage>,
    wavAudioBytes: ByteArray,
  ): VoiceAudioTurnResult {
    val cfg = db.shopConfig
    val assistantName = cfg.aiAssistantName.ifBlank { "Riya" }
    val roleTitle = cfg.aiAssistantRoleTitle.ifBlank { "Support Desk" }
    val instruction = buildSystemInstruction(assistantName, roleTitle, cfg.shopName, cfg.ownerName, voiceCallMode = true)
    val liveContext = buildLiveStoreContext(db, activeSeller, role, language)
    val recentHistory =
      history
        .filter { it.role == role }
        .takeLast(8)
        .map { msg ->
          content(if (msg.isUser) "user" else "model") {
            text(msg.text)
          }
        }

    val audioPrompt =
      content {
        inlineData(wavAudioBytes, "audio/wav")
        text(
          """
          [LIVE STORE CONTEXT FOR PHONE CALL — DEFAULT LANGUAGE: ${language.displayLabel}]
          $liveContext

          LISTEN VERY CAREFULLY to the attached caller microphone audio (Bengali, Indian English, Banglish, or Hindi — even if soft, fast, or slightly noisy).
          Always do your best to understand and answer what the caller is asking (e.g. calling "$assistantName", "Hello", seller help, orders, gifts, payouts). Only write "[UNCLEAR]" if there is literally NO human voice at all.
          Respond STRICTLY in these 2 labeled lines (no extra text or markdown):
          TRANSCRIPT: <concise transcription of the caller's words in their spoken language, or "[UNCLEAR]" ONLY if pure silence>
          REPLY: <$assistantName's warm, direct 1-3 sentence spoken phone answer in plain spoken words matching the caller's language>
          """.trimIndent()
        )
      }

    val rawResponse =
      runVoiceFastModels(instruction, maxTokens = 512) { model ->
        val chat = model.startChat(history = recentHistory)
        val resp = chat.sendMessage(audioPrompt)
        resp.text.orEmpty()
      }

    val lines = rawResponse.lines()
    val transcriptLine =
      lines.firstOrNull { it.trimStart().startsWith("TRANSCRIPT:", ignoreCase = true) }
        ?.substringAfter(":")
        ?.trim()
        .orEmpty()
    val replyStartIdx = lines.indexOfFirst { it.trimStart().startsWith("REPLY:", ignoreCase = true) }
    val parsedReply =
      if (replyStartIdx >= 0) {
        val firstPart = lines[replyStartIdx].substringAfter(":").trim()
        val tail = lines.drop(replyStartIdx + 1).joinToString(" ").trim()
        listOf(firstPart, tail).filter { it.isNotBlank() }.joinToString(" ")
      } else {
        rawResponse
      }

    val isUnclear = transcriptLine.equals("[UNCLEAR]", ignoreCase = true) || transcriptLine.isBlank()
    val cleanReply =
      sanitizeSpokenText(parsedReply).ifBlank {
        if (language == AppLanguage.BN) "হ্যালো! বলুন, আমি শুনছি—কীভাবে সাহায্য করতে পারি?"
        else "Hello! I'm listening—how can I help you?"
      }

    return VoiceAudioTurnResult(
      heardTranscript = if (isUnclear) "" else transcriptLine,
      spokenReply = cleanReply,
      wasUnclear = isUnclear,
    )
  }

  @Volatile
  override var lastSpeechErrorMessage: String? = null
    private set

  @OptIn(PublicPreviewAPI::class)
  override suspend fun connectLiveVoiceSession(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
  ): LiveSession? {
    // Use our studio-grade gemini-3.8-flash-tts (Voice("Aoede"), bn-IN / en-IN) turn pipeline
    // consistently so Riya's voice stays 100% identical across every APK build and language.
    return null
  }

  @OptIn(PublicPreviewAPI::class)
  override suspend fun streamSpeechPcm(
    text: String,
    language: AppLanguage,
    onPcmChunk: (ByteArray) -> Unit,
  ): Boolean {
    lastSpeechErrorMessage = null
    val cleanText = sanitizeSpokenText(text)
    if (cleanText.isBlank()) return false

    val hasBengaliScript = cleanText.any { it in '\u0980'..'\u09FF' }
    val langCode = if (hasBengaliScript || language == AppLanguage.BN) "bn-IN" else "en-IN"
    val styleHint =
      if (hasBengaliScript || language == AppLanguage.BN) {
        "Warm, caring, natural Bengali female support coordinator speaking clearly on a phone call"
      } else {
        "Warm, friendly, natural Indian English female support coordinator speaking clearly on a phone call"
      }

    val ttsPrompt =
      content {
        text(
          text = cleanText,
          speechMetadata = SpeechMetadata(style = styleHint),
        )
      }

    // IMPORTANT: Gemini 3.8 TTS throws 400 INVALID_ARGUMENT if temperature/topP/topK/systemInstruction are set.
    suspend fun runTtsModel(modelName: String, timeoutMs: Long, includeLangCode: Boolean): Boolean {
      val ttsConfig =
        generationConfig {
          responseModalities = listOf(ResponseModality.AUDIO)
          speechConfig =
            if (includeLangCode) {
              SpeechConfig(voice = Voice("Aoede"), languageCode = langCode)
            } else {
              SpeechConfig(voice = Voice("Aoede"))
            }
        }
      val model =
        Firebase.ai.generativeModel(
          modelName = modelName,
          generationConfig = ttsConfig,
        )
      var totalPcmBytes = 0
      var firstChunk = true
      withTimeout(timeoutMs) {
        model.generateContentStream(ttsPrompt).collect { chunk ->
          currentCoroutineContext().ensureActive()
          val inlineParts =
            chunk.inlineDataParts.ifEmpty {
              chunk.candidates.firstOrNull()?.content?.parts?.filterIsInstance<InlineDataPart>().orEmpty()
            }
          for (part in inlineParts) {
            var pcm = part.inlineData
            if (pcm.isEmpty()) continue
            if (
              firstChunk &&
                pcm.size > 44 &&
                pcm[0] == 'R'.code.toByte() &&
                pcm[1] == 'I'.code.toByte() &&
                pcm[2] == 'F'.code.toByte() &&
                pcm[3] == 'F'.code.toByte()
            ) {
              pcm = pcm.copyOfRange(44, pcm.size)
            }
            firstChunk = false
            if (pcm.isNotEmpty()) {
              totalPcmBytes += pcm.size
              onPcmChunk(pcm)
            }
          }
        }
      }
      return totalPcmBytes > 0
    }

    fun isAppCheckOrAuthError(e: Throwable): Boolean {
      val msg = e.message.orEmpty().lowercase()
      return "app check" in msg || "403" in msg || "attestation" in msg
    }

    // Primary: studio-grade gemini-3.8-flash-tts (132 languages incl. bn-IN/en-IN) for Riya's exact Aoede voice.
    val attempts = listOf(
      Triple("gemini-3.8-flash-tts", 16_000L, true),
      Triple("gemini-3.8-flash-tts", 14_000L, false),
      Triple("gemini-3.8-flash-lite-tts", 12_000L, true),
      Triple("gemini-3.8-flash-lite-tts", 12_000L, false),
    )

    for ((modelName, timeoutMs, useLangCode) in attempts) {
      try {
        if (runTtsModel(modelName, timeoutMs, useLangCode)) {
          return true
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "TTS attempt $modelName (lang=$useLangCode) failed: ${e.message}", e)
        lastSpeechErrorMessage = e.localizedMessage ?: e.message
        if (isAppCheckOrAuthError(e)) {
          return false
        }
      }
    }
    return false
  }

  private fun sanitizeSpokenText(raw: String): String =
    raw
      .replace("**", "")
      .replace("*", "")
      .replace("#", "")
      .replace("`", "")
      .replace(Regex("\\s+"), " ")
      .trim()

  private fun buildLiveStoreContext(
    db: StoreDatabase,
    activeSeller: SellerAccount?,
    role: AssistantRole,
    language: AppLanguage,
  ): String {
    val cfg = db.shopConfig
    val ads = db.advertisementSettings
    val activeProducts = db.products.filter { it.isLivePublicly() }
    val activeCats = db.categories.filter { it.isEnabled && it.id != "all" }
    val couriers = db.courierCompanies.joinToString(", ") { it.name }
    val paymentMethods = buildList {
      if (cfg.paymentGateways.codEnabled) add("COD")
      if (cfg.paymentGateways.upiEnabled) add("Direct UPI (${cfg.upiId})")
      if (cfg.paymentGateways.naviUpiEnabled) add("Navi UPI")
      if (cfg.paymentGateways.razorpayEnabled) add("Razorpay")
      if (cfg.paymentGateways.phonePeEnabled) add("PhonePe")
      if (cfg.paymentGateways.cashfreeEnabled) add("Cashfree")
      if (cfg.paymentGateways.whatsappOrderEnabled) add("WhatsApp Order")
    }.joinToString(", ")

    val catalogSample =
      (activeProducts.sortedBy { it.price }.take(15) + activeProducts.sortedByDescending { it.isFeatured || it.isBestSeller }.take(20))
        .distinctBy { it.id }
        .take(35)
    val productLines =
      catalogSample.joinToString("\n") { p ->
        "- [id=${p.id}] ${p.name} | ₹${p.price.toInt()} (MRP ₹${p.mrp.toInt()}, ${p.discountPercent}% OFF) | Stock=${p.stock} | Cat=${p.categoryId} | CustomPhoto=${p.allowPhotoUpload} | Delivery=${p.deliveryRule.name} | Pay=${p.paymentMode.name} | Seller=${p.sellerName}"
      }

    val onlineMethods = setOf(PaymentMethod.UPI, PaymentMethod.NAVI_UPI, PaymentMethod.PHONEPE, PaymentMethod.RAZORPAY, PaymentMethod.CASHFREE)
    val nonCancelled = db.orders.filter { it.status != OrderStatus.CANCELLED }
    val verifiedPaid = nonCancelled.filter { it.paymentStatus == PaymentStatus.PAID }
    val pendingUtr = nonCancelled.filter { it.paymentMethod in onlineMethods && it.paymentStatus == PaymentStatus.PENDING }
    val codPending = nonCancelled.filter { it.paymentMethod == PaymentMethod.COD && it.paymentStatus != PaymentStatus.PAID }
    val failedOrders = db.orders.filter { it.paymentStatus == PaymentStatus.FAILED }
    val missingUtrOrders = pendingUtr.filter { it.utrNumber.isBlank() }

    val orderLines =
      db.orders.take(20).joinToString("\n") { o ->
        val itemsStr = o.items.joinToString { "${it.productName}x${it.quantity}" }
        "- Order ${o.id} | Customer=${o.customerName} (${o.customerPhone}) | City=${o.city} | ₹${o.totalAmount.toInt()} | Status=${o.status.label} | Pay=${o.paymentMethod.name}/${o.paymentStatus.label} | UTR=${o.utrNumber.ifBlank { "NONE" }} | Courier=${o.courierPartner.ifBlank { "None" }} | AWB=${o.awbNumber.ifBlank { "None" }} | Items=$itemsStr"
      }

    val sellerBlock =
      if (activeSeller != null) {
        val audit = SellerAuditEngine.auditSeller(db, activeSeller, language)
        val sProds = db.products.filter { it.sellerId == activeSeller.id }
        val sOrders = db.orders.filter { o -> o.items.any { it.sellerId == activeSeller.id } }
        val sCamps = db.promotionCampaigns.filter { it.sellerId == activeSeller.id }
        """
        ACTIVE LOGGED-IN SELLER DETAILS:
        - Shop: ${activeSeller.shopName} (Owner: ${activeSeller.ownerName}, Username: ${activeSeller.username}, Phone: ${activeSeller.phone})
        - Status: ${activeSeller.status.label} | Commission: ${activeSeller.commissionPercent}% | Wallet Balance: ₹${activeSeller.walletBalance.toInt()}
        - Video Permission: Global=${cfg.globalSellerVideoEnabled}, SellerAllowed=${activeSeller.canAddProductVideos}
        - Profile/KYC: Address="${activeSeller.pickupAddress}", UPI="${activeSeller.upiId}", Bank="${activeSeller.bankAccount}", IFSC="${activeSeller.ifscCode}", PAN="${activeSeller.panNumber}", Aadhaar4="${activeSeller.aadhaarLast4}"
        - Paid Cycles: ${activeSeller.paidCycles.joinToString(", ").ifBlank { "None yet" }}
        - 7-Day Settlement Schedule: Cycle1(1-7 -> 10th), Cycle2(8-14 -> 17th), Cycle3(15-21 -> 24th), Cycle4(22-End -> 3rd next month) on DELIVERED orders.
        - Seller Inventory: ${sProds.size} products (${sProds.count { it.stock <= 0 }} out of stock)
        - Seller Orders: ${sOrders.size} total (${sOrders.count { it.status == OrderStatus.PENDING }} pending, ${sOrders.count { it.status == OrderStatus.DELIVERED }} delivered)
        - Seller Ad Campaigns: ${sCamps.size} (${sCamps.count { it.status == AdCampaignStatus.ACTIVE }} active, ${sCamps.count { it.status == AdCampaignStatus.PENDING_APPROVAL }} pending approval)
        - LIVE PERFORMANCE AUDIT (${audit.healthScore}/100 - ${audit.statusSummary}):
          Issues detected: ${audit.detectedIssues.joinToString(" ; ").ifBlank { "None" }}
          Recommended fixes: ${audit.recommendedFixes.joinToString(" ; ")}
        """.trimIndent()
      } else {
        val allSellersAudit =
          db.sellers.joinToString("\n") { s ->
            val a = SellerAuditEngine.auditSeller(db, s, language)
            "- ${s.shopName} (${s.status.label}, Demo login user=${s.username}): Score=${a.healthScore}/100 | Issues=${a.detectedIssues.joinToString(", ").ifBlank { "None" }}"
          }
        """
        NO SELLER CURRENTLY LOGGED IN. Registered Sellers Overview:
        $allSellersAudit
        - Seller Hub features: Register/Login (username or 10-digit phone + PIN), Dashboard (5 time ranges, 7-day settlement cycles, AI Audit + Callback Alert), Orders (photo preview, inline Courier/AWB save), Products (Add/Edit, parcel LxWxH & weight, delivery/payment rules, video gated by admin), Promote (Ads), Profile & KYC.
        """.trimIndent()
      }

    return """
      Mode: ${role.label} | Preferred Language: ${language.displayLabel}
      Store: ${cfg.shopName} (${cfg.tagline}), Owner=${cfg.ownerName}, Address=${cfg.address}, WhatsApp/Phone=${cfg.whatsapp}
      Delivery Policy: Free delivery above ₹${cfg.freeDeliveryAbove.toInt()}, default delivery fee ₹${cfg.defaultDeliveryCharge.toInt()}. Available couriers: $couriers.
      Active Payment Gateways: $paymentMethods.
      Featured Offer: ${cfg.featuredDiscount.badge} — ${cfg.featuredDiscount.title} (${cfg.featuredDiscount.subtitle}). Announcement: ${cfg.featuredDiscount.announcementText}.
      Ad Settings: Total ₹${ads.minTotalBudget.toInt()}–₹${ads.maxTotalBudget.toInt()}, Daily ₹${ads.minDailyBudget.toInt()}–₹${ads.maxDailyBudget.toInt()}, Duration ${ads.minDurationDays}–${ads.maxDurationDays} days, Homepage Sponsored Limit=${ads.homepageSponsoredLimit}.
      Categories (${activeCats.size}): ${activeCats.joinToString(", ") { "${it.name}(${it.id})" }}
      Deep-link APK sharing: Customers can share any product or full catalog via ajabbazaar:// links to open directly on another device with the APK.

      LIVE PAYMENT & UTR AUDIT SUMMARY (FOR OWNER / VERIFICATION):
      - Verified Money Received (Paid): ₹${verifiedPaid.sumOf { it.totalAmount }.toInt()} across ${verifiedPaid.size} orders (${verifiedPaid.take(5).joinToString { "${it.id}:₹${it.totalAmount.toInt()}" }.ifBlank { "None" }})
      - Pending UTR Verification (Money NOT yet verified by Owner): ₹${pendingUtr.sumOf { it.totalAmount }.toInt()} across ${pendingUtr.size} orders (${pendingUtr.take(5).joinToString { "${it.id}:₹${it.totalAmount.toInt()}(UTR=${it.utrNumber.ifBlank { "NONE" }})" }.ifBlank { "None" }})
      - Missing-UTR Unpaid Online Orders: ${missingUtrOrders.size}
      - COD Due on Delivery: ₹${codPending.sumOf { it.totalAmount }.toInt()} across ${codPending.size} orders
      - Failed / Unpaid Orders: ${failedOrders.size}

      $sellerBlock

      Catalog Snapshot (${activeProducts.size} active gifts, showing ${catalogSample.size} sorted by budget & best-sellers — use [[PRODUCT:id]] to show photo cards in chat):
      $productLines

      Recent Store Orders (${db.orders.size} total):
      $orderLines
    """.trimIndent()
  }
}
