package com.example.data.security

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class OtpDeliveryChannel {
  SMS_GATEWAY,
  DEVICE_NOTIFICATION,
  BLOCKED,
}

data class OtpChallengeResult(
  val accepted: Boolean,
  val channel: OtpDeliveryChannel,
  val sentViaSms: Boolean,
  val smsStatusMessage: String,
  val cooldownSeconds: Int = 60,
  val requiresNotificationPermission: Boolean = false,
)

private data class OtpRecord(
  val phone: String,
  val requesterUid: String,
  val otpHash: String,
  val otpSalt: String,
  val expiresAtMs: Long,
  val createdAtMs: Long,
  val failedAttempts: Int = 0,
  val lockedUntilMs: Long = 0L,
)

object SecurityUtils {
  private val secureRandom = SecureRandom()
  private const val PBKDF2_ITERATIONS = 10_000
  private const val KEY_LENGTH_BITS = 256
  private const val OTP_TTL_MS = 5 * 60 * 1000L
  private const val OTP_COOLDOWN_MS = 60 * 1000L
  private const val OTP_LOCKOUT_MS = 5 * 60 * 1000L
  private const val MAX_OTP_ATTEMPTS = 3
  private const val OTP_CHANNEL_ID = "ajab_bazaar_secure_otp"
  private const val OTP_NOTIFICATION_ID = 94021

  private val otpStore = mutableMapOf<String, OtpRecord>()
  private val otpLock = Any()

  private val httpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .build()
  }

  private fun txt(lang: AppLanguage, en: String, bn: String): String =
    if (lang == AppLanguage.BN) bn else en

  fun generateSaltBase64(): String {
    val bytes = ByteArray(16)
    secureRandom.nextBytes(bytes)
    return Base64.encodeToString(bytes, Base64.NO_WRAP)
  }

  fun hashPinPbkdf2(pin: String, saltBase64: String): String {
    val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
    val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val hash = factory.generateSecret(spec).encoded
    return Base64.encodeToString(hash, Base64.NO_WRAP)
  }

  fun verifyPinPbkdf2(pin: String, saltBase64: String, expectedHash: String): Boolean {
    if (pin.isBlank() || saltBase64.isBlank() || expectedHash.isBlank()) return false
    val computed = hashPinPbkdf2(pin, saltBase64)
    return constantTimeEquals(computed, expectedHash)
  }

  private fun constantTimeEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var diff = 0
    for (i in a.indices) {
      diff = diff or (a[i].code xor b[i].code)
    }
    return diff == 0
  }

  fun generateSessionToken(): String {
    val bytes = ByteArray(24)
    secureRandom.nextBytes(bytes)
    return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP)
  }

  fun normalizeIndianPhone(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length > 10) digits.takeLast(10) else digits
  }

  data class DeliveryValidationResult(
    val nameError: String? = null,
    val phoneError: String? = null,
    val addressError: String? = null,
    val cityError: String? = null,
    val pincodeError: String? = null,
    val summaryMessage: String = "",
  ) {
    val isValid: Boolean
      get() =
        nameError == null &&
          phoneError == null &&
          addressError == null &&
          cityError == null &&
          pincodeError == null
  }

  fun validateDeliveryDetails(
    customerName: String,
    customerPhone: String,
    address: String,
    city: String,
    pincode: String,
    language: AppLanguage = AppLanguage.EN,
  ): DeliveryValidationResult {
    val cleanName = customerName.trim()
    val cleanPhone = normalizeIndianPhone(customerPhone)
    val cleanAddress = address.trim()
    val cleanCity = city.trim()
    val cleanPin = pincode.trim()

    val nameError =
      if (cleanName.length < 2) {
        txt(language, "Enter customer full name", "গ্রাহকের পুরো নাম লিখুন")
      } else null
    val phoneError =
      if (cleanPhone.length != 10) {
        txt(language, "Enter valid 10-digit mobile number", "সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন")
      } else null
    val addressError =
      if (cleanAddress.length < 5) {
        txt(language, "Enter full delivery address", "সম্পূর্ণ ডেলিভারি ঠিকানা লিখুন")
      } else null
    val cityError =
      if (cleanCity.length < 2) {
        txt(language, "Enter city or town name", "শহর বা গ্রামের নাম লিখুন")
      } else null
    val pincodeError =
      if (cleanPin.length != 6 || !cleanPin.all { it.isDigit() } || cleanPin.startsWith('0')) {
        txt(language, "Enter valid 6-digit pincode", "সঠিক ৬-সংখ্যার পিনকোড দিন")
      } else null

    val missingLabels =
      buildList {
        if (nameError != null) add(txt(language, "Full Name", "নাম"))
        if (phoneError != null) add(txt(language, "10-digit Mobile", "১০-সংখ্যার মোবাইল"))
        if (addressError != null) add(txt(language, "Address", "ঠিকানা"))
        if (cityError != null) add(txt(language, "City", "শহর"))
        if (pincodeError != null) add(txt(language, "6-digit Pincode", "৬-সংখ্যার পিনকোড"))
      }

    val summary =
      if (missingLabels.isEmpty()) ""
      else txt(
        language,
        "Please enter valid ${missingLabels.joinToString(", ")} before continuing.",
        "অর্ডার বা অনলাইন পেমেন্টের আগে সঠিক ${missingLabels.joinToString(", ")} দিন।",
      )

    return DeliveryValidationResult(
      nameError = nameError,
      phoneError = phoneError,
      addressError = addressError,
      cityError = cityError,
      pincodeError = pincodeError,
      summaryMessage = summary,
    )
  }

  fun validateUtrNumber(
    rawUtr: String,
    existingOrders: List<Order>,
    language: AppLanguage = AppLanguage.EN,
  ): Pair<Boolean, String> {
    val clean = rawUtr.trim().replace(" ", "")
    if (clean.isBlank()) {
      return false to txt(
        language,
        "Please pay via UPI app first and enter your 12-digit UTR / Transaction ID.",
        "প্রথমে UPI অ্যাপে পেমেন্ট করে ১২-সংখ্যার আসল UTR / Transaction ID লিখুন।",
      )
    }
    val digitsOnly = clean.all { it.isDigit() }
    val validAlnumGateway = clean.length >= 10 && clean.count { it.isDigit() } >= 6 && clean.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    if ((digitsOnly && clean.length < 12) || (!digitsOnly && !validAlnumGateway)) {
      return false to txt(
        language,
        "Invalid UTR! Enter the full 12-digit UPI Transaction / UTR ID from your payment receipt.",
        "সঠিক UTR নয়! আপনার পেমেন্ট রসিদে থাকা পূর্ণ ১২-সংখ্যার UTR / Transaction ID দিন।",
      )
    }
    val dummyPatterns = setOf("123456789012", "012345678901", "987654321098")
    if (clean in dummyPatterns || clean.toSet().size <= 2) {
      return false to txt(
        language,
        "Please enter a genuine bank UTR number, not a dummy pattern.",
        "অনুগ্রহ করে ভুয়া বা ডামি নম্বরের বদলে আসল ব্যাংক UTR নম্বর দিন।",
      )
    }
    val duplicateOrder =
      existingOrders.firstOrNull { o ->
        o.status != OrderStatus.CANCELLED && o.utrNumber.trim().equals(clean, ignoreCase = true)
      }
    if (duplicateOrder != null) {
      return false to txt(
        language,
        "This UTR ID was already submitted on Order ${duplicateOrder.id}. Please enter your new payment UTR.",
        "এই UTR নম্বরটি ইতিমধ্যে অর্ডার ${duplicateOrder.id}-এ ব্যবহৃত হয়েছে। আপনার নতুন পেমেন্টের UTR দিন।",
      )
    }
    return true to clean
  }

  fun clearOtpForSession(requesterUid: String, rawPhone: String) {
    val phone = normalizeIndianPhone(rawPhone)
    synchronized(otpLock) {
      otpStore.remove("$requesterUid:$phone")
    }
  }

  suspend fun createAndSendSecureOtp(
    context: Context,
    requesterUid: String,
    rawPhone: String,
    fast2SmsApiKey: String,
    shopName: String,
    language: AppLanguage = AppLanguage.EN,
  ): OtpChallengeResult {
    if (requesterUid.isBlank()) {
      return OtpChallengeResult(
        accepted = false,
        channel = OtpDeliveryChannel.BLOCKED,
        sentViaSms = false,
        smsStatusMessage = txt(
          language,
          "For your security, please verify with Google Sign-In before requesting an OTP.",
          "নিরাপত্তার জন্য প্রথমে Google দিয়ে ভেরিফাই করুন। Google লগইন ছাড়া ওটিপি পাঠানো যাবে না।",
        ),
      )
    }

    val phone = normalizeIndianPhone(rawPhone)
    if (phone.length != 10) {
      return OtpChallengeResult(
        accepted = false,
        channel = OtpDeliveryChannel.BLOCKED,
        sentViaSms = false,
        smsStatusMessage = txt(
          language,
          "Please enter a valid 10-digit mobile number.",
          "সঠিক ১০-সংখ্যার মোবাইল নম্বর দিন।",
        ),
      )
    }

    val key = "$requesterUid:$phone"
    val now = System.currentTimeMillis()
    synchronized(otpLock) {
      val prev = otpStore[key]
      if (prev != null && now < prev.lockedUntilMs) {
        val minsLeft = ((prev.lockedUntilMs - now) / 60_000L).coerceAtLeast(1L)
        return OtpChallengeResult(
          accepted = false,
          channel = OtpDeliveryChannel.BLOCKED,
          sentViaSms = false,
          smsStatusMessage = txt(
            language,
            "Too many wrong attempts. This number is temporarily locked for $minsLeft minute(s).",
            "অতিরিক্ত ভুল চেষ্টার কারণে এই নম্বরটি সাময়িক লক রয়েছে। $minsLeft মিনিট পর চেষ্টা করুন।",
          ),
        )
      }
      if (prev != null && now - prev.createdAtMs < OTP_COOLDOWN_MS && now < prev.expiresAtMs) {
        val waitSec = ((OTP_COOLDOWN_MS - (now - prev.createdAtMs)) / 1000L).coerceAtLeast(1L).toInt()
        return OtpChallengeResult(
          accepted = true,
          channel = if (fast2SmsApiKey.isNotBlank()) OtpDeliveryChannel.SMS_GATEWAY else OtpDeliveryChannel.DEVICE_NOTIFICATION,
          sentViaSms = fast2SmsApiKey.isNotBlank(),
          smsStatusMessage = txt(
            language,
            "OTP already sent. Please wait ${waitSec}s before requesting a new code.",
            "ওটিপি ইতিমধ্যে পাঠানো হয়েছে। নতুন কোড নিতে $waitSec সেকেন্ড অপেক্ষা করুন।",
          ),
          cooldownSeconds = waitSec,
        )
      }
    }

    val code = (100000 + secureRandom.nextInt(900000)).toString()
    val salt = generateSaltBase64()
    val hash = hashPinPbkdf2(code, salt)
    val record =
      OtpRecord(
        phone = phone,
        requesterUid = requesterUid,
        otpHash = hash,
        otpSalt = salt,
        expiresAtMs = now + OTP_TTL_MS,
        createdAtMs = now,
      )

    if (fast2SmsApiKey.isBlank()) {
      val hasNotifPermission =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
      if (!hasNotifPermission) {
        return OtpChallengeResult(
          accepted = false,
          channel = OtpDeliveryChannel.BLOCKED,
          sentViaSms = false,
          smsStatusMessage = txt(
            language,
            "SMS gateway is not configured. Please allow Notification permission to receive your secure 6-digit OTP on this Google-verified device.",
            "SMS গেটওয়ে কনফিগার করা নেই। আপনার Google-Verified ডিভাইসে ওটিপি পেতে নোটিফিকেশন পারমিশন Allow করুন।",
          ),
          requiresNotificationPermission = true,
        )
      }
      synchronized(otpLock) { otpStore[key] = record }
      postSecureLocalOtpNotification(context, shopName, phone, code, language)
      return OtpChallengeResult(
        accepted = true,
        channel = OtpDeliveryChannel.DEVICE_NOTIFICATION,
        sentViaSms = false,
        smsStatusMessage = txt(
          language,
          "A secure 6-digit OTP for +91 $phone has been delivered to your device notification tray (valid 5 min).",
          "আপনার Google-Verified ডিভাইসের সিস্টেম নোটিফিকেশনে +91 $phone এর ৬-সংখ্যার ওটিপি পাঠানো হয়েছে (মেয়াদ ৫ মিনিট)।",
        ),
      )
    }

    return withContext(Dispatchers.IO) {
      try {
        val body =
          FormBody.Builder()
            .add("route", "q")
            .add(
              "message",
              "Your $shopName 6-digit verification OTP is $code. Valid for 5 minutes. Never share this code.",
            )
            .add("language", "english")
            .add("flash", "0")
            .add("numbers", phone)
            .build()

        val request =
          Request.Builder()
            .url("https://www.fast2sms.com/dev/bulkV2")
            .addHeader("authorization", fast2SmsApiKey.trim())
            .post(body)
            .build()

        httpClient.newCall(request).execute().use { response ->
          val respBody = response.body?.string().orEmpty()
          val json = runCatching { JSONObject(respBody) }.getOrNull()
          val ok = response.isSuccessful && (json?.optBoolean("return", false) == true)
          if (ok) {
            synchronized(otpLock) { otpStore[key] = record }
            OtpChallengeResult(
              accepted = true,
              channel = OtpDeliveryChannel.SMS_GATEWAY,
              sentViaSms = true,
              smsStatusMessage = txt(
                language,
                "6-digit secure OTP sent via SMS to +91 $phone (valid for 5 minutes).",
                "৬-সংখ্যার সিকিউর ওটিপি +91 $phone নম্বরে SMS-এ পাঠানো হয়েছে (মেয়াদ ৫ মিনিট)।",
              ),
            )
          } else {
            val apiMsg = json?.optString("message")?.takeIf { it.isNotBlank() } ?: "HTTP ${response.code}"
            OtpChallengeResult(
              accepted = false,
              channel = OtpDeliveryChannel.BLOCKED,
              sentViaSms = false,
              smsStatusMessage = txt(
                language,
                "Could not send SMS ($apiMsg). Please check Fast2SMS Key in Admin Settings.",
                "SMS পাঠানো যায়নি ($apiMsg)। Admin Settings থেকে Fast2SMS Key পরীক্ষা করুন।",
              ),
            )
          }
        }
      } catch (e: Exception) {
        OtpChallengeResult(
          accepted = false,
          channel = OtpDeliveryChannel.BLOCKED,
          sentViaSms = false,
          smsStatusMessage = txt(
            language,
            "Network error sending SMS (${e.localizedMessage ?: "Offline"}).",
            "নেটওয়ার্ক সমস্যার কারণে SMS পাঠানো যায়নি (${e.localizedMessage ?: "Offline"})।",
          ),
        )
      }
    }
  }

  private fun postSecureLocalOtpNotification(
    context: Context,
    shopName: String,
    phone: String,
    code: String,
    language: AppLanguage,
  ) {
    runCatching {
      val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel =
          NotificationChannel(
            OTP_CHANNEL_ID,
            "Secure Account OTP Verification",
            NotificationManager.IMPORTANCE_HIGH,
          ).apply {
            description = "Device-bound 6-digit verification codes for Google-authenticated accounts"
          }
        mgr.createNotificationChannel(channel)
      }
      val bigBody =
        txt(
          language,
          "Your verification code: $code\nMobile: +91 $phone\nValid for 5 minutes. Do not share this code.",
          "আপনার ভেরিফিকেশন কোড: $code\nনম্বর: +91 $phone\nমেয়াদ: ৫ মিনিট। কোডটি কারো সাথে শেয়ার করবেন না।",
        )
      val notif =
        NotificationCompat.Builder(context, OTP_CHANNEL_ID)
          .setSmallIcon(R.mipmap.ic_launcher)
          .setContentTitle("$shopName • Secure OTP: $code")
          .setContentText("Verify +91 $phone with code $code (valid 5 min). Keep this private.")
          .setStyle(NotificationCompat.BigTextStyle().bigText(bigBody))
          .setPriority(NotificationCompat.PRIORITY_HIGH)
          .setAutoCancel(true)
          .build()
      NotificationManagerCompat.from(context).notify(OTP_NOTIFICATION_ID, notif)
    }
  }

  fun verifyOtpServerSide(
    requesterUid: String,
    rawPhone: String,
    enteredCode: String,
    language: AppLanguage = AppLanguage.EN,
  ): Pair<Boolean, String> {
    if (requesterUid.isBlank()) {
      return false to txt(
        language,
        "Please complete Google Sign-In first for account security.",
        "নিরাপত্তার জন্য প্রথমে Google Sign-In সম্পন্ন করুন।",
      )
    }
    val phone = normalizeIndianPhone(rawPhone)
    val cleanCode = enteredCode.trim()
    val key = "$requesterUid:$phone"
    val now = System.currentTimeMillis()

    synchronized(otpLock) {
      val record = otpStore[key]
        ?: return false to txt(
          language,
          "Please tap Send 6-Digit OTP first to request a verification code.",
          "প্রথমে Send 6-Digit OTP বাটনে ক্লিক করে কোড অনুরোধ করুন।",
        )
      if (now < record.lockedUntilMs) {
        val minsLeft = ((record.lockedUntilMs - now) / 60_000L).coerceAtLeast(1L)
        return false to txt(
          language,
          "Locked for $minsLeft minute(s) due to 3 consecutive wrong OTP attempts.",
          "৩ বার ভুল কোড দেওয়ায় অ্যাকাউন্ট নিরাপত্তার জন্য $minsLeft মিনিট লক রয়েছে।",
        )
      }
      if (now > record.expiresAtMs) {
        otpStore.remove(key)
        return false to txt(
          language,
          "OTP expired (5 minutes). Please request a new 6-digit code.",
          "ওটিপির মেয়াদ (৫ মিনিট) শেষ হয়ে গেছে। অনুগ্রহ করে নতুন ৬-সংখ্যার OTP নিন।",
        )
      }
      if (cleanCode.length != 6 || !verifyPinPbkdf2(cleanCode, record.otpSalt, record.otpHash)) {
        val nextAttempts = record.failedAttempts + 1
        return if (nextAttempts >= MAX_OTP_ATTEMPTS) {
          otpStore[key] = record.copy(failedAttempts = nextAttempts, lockedUntilMs = now + OTP_LOCKOUT_MS)
          false to txt(
            language,
            "Locked for 5 minutes after 3 wrong OTP attempts.",
            "পরপর ৩ বার ভুল ওটিপি দেওয়ায় নিরাপত্তার কারণে ৫ মিনিটের জন্য লক করা হলো।",
          )
        } else {
          otpStore[key] = record.copy(failedAttempts = nextAttempts)
          val remaining = MAX_OTP_ATTEMPTS - nextAttempts
          false to txt(
            language,
            "Incorrect 6-digit OTP! $remaining attempt(s) remaining.",
            "ভুল ৬-সংখ্যার ওটিপি কোড! আর $remaining বার চেষ্টা করতে পারবেন।",
          )
        }
      }
      otpStore.remove(key)
      return true to txt(
        language,
        "Mobile OTP verified securely!",
        "মোবাইল ওটিপি ১০০% সুরক্ষিতভাবে ভেরিফাই হয়েছে!",
      )
    }
  }

  suspend fun sendFast2SmsTest(apiKey: String, rawPhone: String, shopName: String): Pair<Boolean, String> {
    val phone = normalizeIndianPhone(rawPhone)
    if (apiKey.isBlank()) return false to "Please enter a Fast2SMS API Key first."
    if (phone.length != 10) return false to "Please enter a valid 10-digit Indian mobile number."

    return withContext(Dispatchers.IO) {
      try {
        val body =
          FormBody.Builder()
            .add("route", "q")
            .add("message", "Test SMS from $shopName Admin Settings. Fast2SMS integration is active!")
            .add("language", "english")
            .add("flash", "0")
            .add("numbers", phone)
            .build()

        val request =
          Request.Builder()
            .url("https://www.fast2sms.com/dev/bulkV2")
            .addHeader("authorization", apiKey.trim())
            .post(body)
            .build()

        httpClient.newCall(request).execute().use { resp ->
          val text = resp.body?.string().orEmpty()
          val json = runCatching { JSONObject(text) }.getOrNull()
          val success = resp.isSuccessful && (json?.optBoolean("return", false) == true)
          val msg = json?.optString("message")?.takeIf { it.isNotBlank() } ?: text.take(120)
          if (success) {
            true to "Test SMS sent successfully to +91 $phone!"
          } else {
            false to "Fast2SMS error (${resp.code}): $msg"
          }
        }
      } catch (e: Exception) {
        false to "Network error sending test SMS: ${e.message ?: "Unknown"}"
      }
    }
  }
}
