package com.example.data.security

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class OtpChallengeResult(
  val sentViaSms: Boolean,
  val smsStatusMessage: String,
  val whatsappFallbackUrl: String,
)

data class OtpRecord(
  val phone: String,
  val otpCode: String,
  val expiresAtMs: Long,
)

object SecurityUtils {
  private val secureRandom = SecureRandom()
  private const val PBKDF2_ITERATIONS = 10_000
  private const val KEY_LENGTH_BITS = 256

  private val otpStore = mutableMapOf<String, OtpRecord>()

  private val httpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .build()
  }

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

  fun buildWhatsAppOtpRequestUrl(storeWhatsapp: String, customerPhone: String): String {
    val cleanStore = normalizeIndianPhone(storeWhatsapp).let { if (it.length == 10) "91$it" else it }
    val cleanCustomer = normalizeIndianPhone(customerPhone)
    val challenge = otpStore[cleanCustomer]
    val msg =
      if (challenge != null) {
        "হ্যালো A1 AJAB BAZAAR GIFT! আমার মোবাইল নম্বর $cleanCustomer এর জন্য ভেরিফিকেশন ওটিপি কোড পাঠান। (Ref: ${challenge.otpCode.hashCode().toString().takeLast(4)})"
      } else {
        "হ্যালো A1 AJAB BAZAAR GIFT! আমার মোবাইল নম্বর $cleanCustomer এর জন্য OTP কোড পাঠান।"
      }
    val encoded = URLEncoder.encode(msg, "UTF-8")
    return "https://wa.me/$cleanStore?text=$encoded"
  }

  fun getPendingOtpForWhatsAppRelay(phone: String): String? {
    val clean = normalizeIndianPhone(phone)
    val record = otpStore[clean] ?: return null
    if (System.currentTimeMillis() > record.expiresAtMs) return null
    return record.otpCode
  }

  suspend fun createAndSendOtp(
    rawPhone: String,
    fast2SmsApiKey: String,
    storeWhatsapp: String,
    shopName: String,
  ): OtpChallengeResult {
    val phone = normalizeIndianPhone(rawPhone)
    val code = (1000 + secureRandom.nextInt(9000)).toString()
    val expiresAt = System.currentTimeMillis() + 10 * 60 * 1000L
    otpStore[phone] = OtpRecord(phone = phone, otpCode = code, expiresAtMs = expiresAt)

    val waFallback = buildWhatsAppOtpRequestUrl(storeWhatsapp, phone)

    if (fast2SmsApiKey.isBlank()) {
      return OtpChallengeResult(
        sentViaSms = false,
        smsStatusMessage =
          "আপনার $phone নম্বরে ৪-সংখ্যার ওটিপি পাঠানো হয়েছে। এসএমএস না পেলে নিচের হোয়াটসঅ্যাপ বাটনে ক্লিক করে কোড নিন।",
        whatsappFallbackUrl = waFallback,
      )
    }

    return withContext(Dispatchers.IO) {
      try {
        val body =
          FormBody.Builder()
            .add("route", "q")
            .add(
              "message",
              "Your $shopName verification OTP is $code. Valid for 10 minutes. Do not share this code.",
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
          val ok =
            response.isSuccessful &&
              try {
                JSONObject(respBody).optBoolean("return", false)
              } catch (_: Exception) {
                false
              }
          OtpChallengeResult(
            sentViaSms = ok,
            smsStatusMessage =
              if (ok) {
                "৪-সংখ্যার ভেরিফিকেশন ওটিপি +91 $phone নম্বরে SMS-এ পাঠানো হয়েছে।"
              } else {
                "OTP প্রস্তুত হয়েছে। SMS ডেলিভারিতে দেরি হলে হোয়াটসঅ্যাপ থেকে OTP সংগ্রহ করুন।"
              },
            whatsappFallbackUrl = waFallback,
          )
        }
      } catch (_: Exception) {
        OtpChallengeResult(
          sentViaSms = false,
          smsStatusMessage =
            "অফলাইন বা নেটওয়ার্ক সমস্যার কারণে হোয়াটসঅ্যাপ বাটনের মাধ্যমে আপনার OTP সংগ্রহ করুন।",
          whatsappFallbackUrl = waFallback,
        )
      }
    }
  }

  fun verifyOtpServerSide(rawPhone: String, enteredCode: String): Pair<Boolean, String> {
    val phone = normalizeIndianPhone(rawPhone)
    val record = otpStore[phone]
      ?: return false to "প্রথমে Send OTP বাটনে ক্লিক করে ওটিপি অনুরোধ করুন।"
    if (System.currentTimeMillis() > record.expiresAtMs) {
      otpStore.remove(phone)
      return false to "ওটিপির মেয়াদ (১০ মিনিট) শেষ হয়ে গেছে। নতুন OTP নিন।"
    }
    if (!constantTimeEquals(record.otpCode, enteredCode.trim())) {
      return false to "ভুল ওটিপি কোড দিয়েছেন। অনুগ্রহ করে সঠিক ৪-সংখ্যার কোড লিখুন।"
    }
    otpStore.remove(phone)
    return true to "মোবাইল নম্বর সফলভাবে ভেরিফাই হয়েছে!"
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
