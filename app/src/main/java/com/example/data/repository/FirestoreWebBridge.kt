package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.model.FirebaseAuthRole
import com.example.data.model.FirebaseUserSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

data class FirestoreSyncStatus(
  val isConnected: Boolean = false,
  val isBridgeReady: Boolean = false,
  val hasInitialCloudSync: Boolean = false,
  val isSyncing: Boolean = true,
  val lastSyncMs: Long = 0L,
  val lastError: String = "",
)

data class AuthActionOutcome(
  val success: Boolean,
  val role: FirebaseAuthRole,
  val uid: String = "",
  val email: String = "",
  val displayName: String = "",
  val errorMessage: String = "",
)

/**
 * Headless WebView bridge running Firebase Web JS SDK (firebase/app + firebase/auth + firebase/firestore)
 * with the configured firebaseConfig so Cloud Firestore syncs in real time with users/{uid} RBAC,
 * guest-first catalog reads, and guest/authenticated checkout.
 */
class FirestoreWebBridge(
  private val context: Context,
  private val onCollectionUpdate: (collection: String, itemsJson: String, hasPendingWrites: Boolean) -> Unit,
  private val onScopedOrdersUpdate: (itemsJson: String, hasPendingWrites: Boolean) -> Unit = { _, _ -> },
  private val onSettingsUpdate: (docId: String, docJson: String, hasPendingWrites: Boolean) -> Unit,
  private val onNeedsInitialSeed: () -> Unit,
  private val onPermissionDeniedEvent: (collection: String, docId: String, message: String) -> Unit = { _, _, _ -> },
) {
  companion object {
    private const val TAG = "FirestoreWebBridge"
    private const val ORIGIN_BASE_URL = "https://a1-ajab-bazaar-gift-fbfd1.firebaseapp.com/"
  }

  private val mainHandler = Handler(Looper.getMainLooper())
  private val pendingScripts = ConcurrentLinkedQueue<String>()
  private val pendingAuthRequests = ConcurrentHashMap<String, CompletableDeferred<AuthActionOutcome>>()
  private val pendingWriteRequests = ConcurrentHashMap<String, CompletableDeferred<Pair<Boolean, String>>>()
  private val pendingMediaUploads = ConcurrentHashMap<String, CompletableDeferred<Pair<Boolean, String>>>()

  private val _status = MutableStateFlow(FirestoreSyncStatus())
  val status: StateFlow<FirestoreSyncStatus> = _status.asStateFlow()

  private val _authSession = MutableStateFlow(FirebaseUserSession())
  val authSession: StateFlow<FirebaseUserSession> = _authSession.asStateFlow()

  @Volatile
  private var webView: WebView? = null

  @Volatile
  private var bridgeReady = false

  @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
  fun getOrCreateWebView(hostContext: Context): WebView {
    webView?.let { return it }
    val wv = WebView(hostContext).apply {
      settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        cacheMode = WebSettings.LOAD_DEFAULT
      }
      webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
          if (consoleMessage != null && consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
            Log.e(TAG, "JS Error: ${consoleMessage.message()} (${consoleMessage.lineNumber()})")
          }
          return true
        }
      }
      webViewClient = object : WebViewClient() {
        override fun onReceivedError(
          view: WebView?,
          request: WebResourceRequest?,
          error: WebResourceError?,
        ) {
          if (request?.isForMainFrame == true) {
            val desc = error?.description?.toString().orEmpty()
            _status.value = _status.value.copy(
              isConnected = false,
              isSyncing = false,
              lastError = desc.ifBlank { "WebView load error" },
            )
          }
        }
      }
      addJavascriptInterface(JsCallbackBridge(), "AndroidFirestore")
      val html = runCatching {
        context.assets.open("firestore_sync.html").bufferedReader().use { it.readText() }
      }.getOrElse { err ->
        Log.e(TAG, "Failed to read firestore_sync.html", err)
        _status.value = _status.value.copy(isSyncing = false, lastError = err.message.orEmpty())
        "<html><body></body></html>"
      }
      loadDataWithBaseURL(ORIGIN_BASE_URL, html, "text/html", "UTF-8", null)
    }
    webView = wv
    return wv
  }

  fun setDoc(
    collection: String,
    docId: String,
    data: JSONObject,
    silentOnPermissionDenied: Boolean = false,
  ) {
    val safeCol = JSONObject.quote(collection)
    val safeId = JSONObject.quote(docId)
    val b64 = toBase64Utf8(data.toString())
    enqueueOrEval("window.fsSetDoc($safeCol, $safeId, '$b64', $silentOnPermissionDenied)")
  }

  suspend fun setDocWithResult(
    collection: String,
    docId: String,
    data: JSONObject,
    silentOnPermissionDenied: Boolean = false,
  ): Pair<Boolean, String> {
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<Pair<Boolean, String>>()
    pendingWriteRequests[reqId] = deferred
    val safeCol = JSONObject.quote(collection)
    val safeId = JSONObject.quote(docId)
    val safeReq = JSONObject.quote(reqId)
    val b64 = toBase64Utf8(data.toString())
    enqueueOrEval("window.fsSetDoc($safeCol, $safeId, '$b64', $silentOnPermissionDenied, $safeReq)")
    val res = withTimeoutOrNull(12_000L) { deferred.await() }
    pendingWriteRequests.remove(reqId)
    return res ?: (false to "Cloud save timed out. Saved locally and queued for sync.")
  }

  suspend fun uploadMediaBytes(
    storagePath: String,
    bytes: ByteArray,
    mimeType: String = "image/jpeg",
  ): Pair<Boolean, String> {
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<Pair<Boolean, String>>()
    pendingMediaUploads[reqId] = deferred
    val safeReq = JSONObject.quote(reqId)
    val safePath = JSONObject.quote(storagePath)
    val safeMime = JSONObject.quote(mimeType)
    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
    enqueueOrEval("window.fsUploadMedia && window.fsUploadMedia($safeReq, $safePath, '$b64', $safeMime)")
    val res = withTimeoutOrNull(8_000L) { deferred.await() }
    pendingMediaUploads.remove(reqId)
    return res ?: (false to "Cloud upload timed out.")
  }

  fun addDoc(
    collection: String,
    data: JSONObject,
    silentOnPermissionDenied: Boolean = false,
  ) {
    val safeCol = JSONObject.quote(collection)
    val b64 = toBase64Utf8(data.toString())
    enqueueOrEval("window.fsAddDoc($safeCol, '$b64', $silentOnPermissionDenied)")
  }

  fun updateDoc(
    collection: String,
    docId: String,
    data: JSONObject,
    silentOnPermissionDenied: Boolean = false,
  ) {
    val safeCol = JSONObject.quote(collection)
    val safeId = JSONObject.quote(docId)
    val b64 = toBase64Utf8(data.toString())
    enqueueOrEval("window.fsUpdateDoc($safeCol, $safeId, '$b64', $silentOnPermissionDenied)")
  }

  fun deleteDoc(
    collection: String,
    docId: String,
    silentOnPermissionDenied: Boolean = false,
  ) {
    val safeCol = JSONObject.quote(collection)
    val safeId = JSONObject.quote(docId)
    enqueueOrEval("window.fsDeleteDoc($safeCol, $safeId, $silentOnPermissionDenied)")
  }

  suspend fun deleteDocWithResult(
    collection: String,
    docId: String,
    silentOnPermissionDenied: Boolean = false,
  ): Pair<Boolean, String> {
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<Pair<Boolean, String>>()
    pendingWriteRequests[reqId] = deferred
    val safeCol = JSONObject.quote(collection)
    val safeId = JSONObject.quote(docId)
    val safeReq = JSONObject.quote(reqId)
    enqueueOrEval("window.fsDeleteDoc($safeCol, $safeId, $silentOnPermissionDenied, $safeReq)")
    val res = withTimeoutOrNull(15_000L) { deferred.await() }
    pendingWriteRequests.remove(reqId)
    return res ?: (false to "Cloud delete timed out. Check internet connection & Firestore rules.")
  }

  suspend fun deleteStorageFileByUrl(downloadUrl: String): Pair<Boolean, String> {
    val cleanUrl = downloadUrl.trim()
    if (!cleanUrl.contains("firebasestorage.googleapis.com") && !cleanUrl.startsWith("gs://")) {
      return true to ""
    }
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<Pair<Boolean, String>>()
    pendingWriteRequests[reqId] = deferred
    val safeReq = JSONObject.quote(reqId)
    val safeUrl = JSONObject.quote(cleanUrl)
    enqueueOrEval("window.fsDeleteStorageByUrl && window.fsDeleteStorageByUrl($safeReq, $safeUrl)")
    val res = withTimeoutOrNull(10_000L) { deferred.await() }
    pendingWriteRequests.remove(reqId)
    return res ?: (false to "Storage cleanup timed out.")
  }

  fun batchWrite(
    ops: JSONArray,
    silentOnPermissionDenied: Boolean = false,
  ) {
    if (ops.length() == 0) return
    val b64 = toBase64Utf8(ops.toString())
    enqueueOrEval("window.fsBatchWrite('$b64', $silentOnPermissionDenied)")
  }

  suspend fun batchWriteWithResult(
    ops: JSONArray,
    silentOnPermissionDenied: Boolean = false,
  ): Pair<Boolean, String> {
    if (ops.length() == 0) return true to ""
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<Pair<Boolean, String>>()
    pendingWriteRequests[reqId] = deferred
    val b64 = toBase64Utf8(ops.toString())
    val safeReq = JSONObject.quote(reqId)
    enqueueOrEval("window.fsBatchWrite('$b64', $silentOnPermissionDenied, $safeReq)")
    val res = withTimeoutOrNull(15_000L) { deferred.await() }
    pendingWriteRequests.remove(reqId)
    return res ?: (false to "Cloud batch write timed out. Saved locally and queued for sync.")
  }

  fun fetchAppUpdateNow() {
    enqueueOrEval("window.fsFetchAppUpdate && window.fsFetchAppUpdate()")
  }

  fun refreshUserRole() {
    enqueueOrEval("window.fsRefreshUserRole && window.fsRefreshUserRole(true, '')")
  }

  fun refreshAuthTokenAndRole() {
    refreshUserRole()
  }

  suspend fun refreshAuthTokenAndRoleAsync(): AuthActionOutcome {
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<AuthActionOutcome>()
    pendingAuthRequests[reqId] = deferred
    val safeReq = JSONObject.quote(reqId)
    enqueueOrEval("window.fsRefreshUserRole && window.fsRefreshUserRole(true, $safeReq)")
    val outcome = withTimeoutOrNull(18_000L) { deferred.await() }
    pendingAuthRequests.remove(reqId)
    return outcome ?: AuthActionOutcome(
      success = _authSession.value.isAdminOrOwner,
      role = _authSession.value.role,
      uid = _authSession.value.uid.orEmpty(),
      email = _authSession.value.email,
      errorMessage = "Code: timeout | Path: users/${_authSession.value.uid.orEmpty().trim()} | DB: (default) | Timed out waiting for server response.",
    )
  }

  suspend fun signInWithEmail(email: String, password: String): AuthActionOutcome {
    val payload = JSONObject().apply {
      put("email", email.trim())
      put("password", password)
    }
    return runAuthAction("window.fsSignInWithEmail", payload)
  }

  suspend fun signUpCustomerWithEmail(
    email: String,
    password: String,
    name: String,
    phone: String,
  ): AuthActionOutcome {
    val payload = JSONObject().apply {
      put("email", email.trim())
      put("password", password)
      put("name", name.trim())
      put("phone", phone.trim())
    }
    return runAuthAction("window.fsSignUpCustomerWithEmail", payload)
  }

  suspend fun signInWithGoogleIdToken(
    idToken: String,
    ensureCustomerDoc: Boolean,
    name: String = "",
    phone: String = "",
  ): AuthActionOutcome {
    val payload = JSONObject().apply {
      put("idToken", idToken.trim())
      put("ensureCustomerDoc", ensureCustomerDoc)
      put("name", name.trim())
      put("phone", phone.trim())
    }
    return runAuthAction("window.fsSignInWithGoogleIdToken", payload)
  }

  fun signOut() {
    _authSession.value = FirebaseUserSession()
    enqueueOrEval("window.fsSignOut && window.fsSignOut('')")
  }

  private suspend fun runAuthAction(fnName: String, payload: JSONObject): AuthActionOutcome {
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<AuthActionOutcome>()
    pendingAuthRequests[reqId] = deferred
    val b64 = toBase64Utf8(payload.toString())
    enqueueOrEval("$fnName(${JSONObject.quote(reqId)}, '$b64')")
    val outcome = withTimeoutOrNull(25_000L) { deferred.await() }
    pendingAuthRequests.remove(reqId)
    return outcome ?: AuthActionOutcome(
      success = false,
      role = _authSession.value.role,
      errorMessage = "Authentication timed out. Please check your internet connection.",
    )
  }

  private fun toBase64Utf8(raw: String): String =
    Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

  private fun enqueueOrEval(js: String) {
    if (!bridgeReady || webView == null) {
      pendingScripts.offer(js)
      return
    }
    mainHandler.post {
      webView?.evaluateJavascript(js, null)
    }
  }

  private fun flushPendingScripts() {
    val wv = webView ?: return
    mainHandler.post {
      while (true) {
        val next = pendingScripts.poll() ?: break
        wv.evaluateJavascript(next, null)
      }
    }
  }

  private inner class JsCallbackBridge {
    @JavascriptInterface
    fun onBridgeReady() {
      bridgeReady = true
      _status.value = _status.value.copy(
        isBridgeReady = true,
        isSyncing = true,
      )
      flushPendingScripts()
    }

    @JavascriptInterface
    fun onAuthRoleChanged(
      uid: String,
      email: String,
      roleStr: String,
      displayName: String,
      isResolved: Boolean,
      errorMsg: String,
    ) {
      val cleanUid = uid.trim().takeIf { it.isNotBlank() }
      val resolvedRole = if (cleanUid == null) FirebaseAuthRole.GUEST else FirebaseAuthRole.fromFirestoreValue(roleStr)
      _authSession.value = FirebaseUserSession(
        uid = cleanUid,
        email = email.trim(),
        displayName = displayName.trim(),
        role = resolvedRole,
        isRoleResolved = isResolved,
        lastAuthError = errorMsg.trim(),
      )
    }

    @JavascriptInterface
    fun onAuthActionResult(
      reqId: String,
      success: Boolean,
      roleStr: String,
      uid: String,
      email: String,
      displayName: String,
      errorMessage: String,
    ) {
      val deferred = pendingAuthRequests.remove(reqId) ?: return
      val cleanUid = uid.trim()
      val role = if (cleanUid.isBlank()) FirebaseAuthRole.GUEST else FirebaseAuthRole.fromFirestoreValue(roleStr)
      deferred.complete(
        AuthActionOutcome(
          success = success,
          role = role,
          uid = cleanUid,
          email = email.trim(),
          displayName = displayName.trim(),
          errorMessage = errorMessage.trim(),
        )
      )
    }

    @JavascriptInterface
    fun onCollectionUpdate(collection: String, itemsJson: String) {
      onCollectionUpdate(collection, itemsJson, false)
    }

    @JavascriptInterface
    fun onCollectionUpdate(collection: String, itemsJson: String, hasPendingWrites: Boolean) {
      _status.value = _status.value.copy(
        isConnected = true,
        hasInitialCloudSync = true,
        isSyncing = false,
        lastSyncMs = System.currentTimeMillis(),
        lastError = "",
      )
      onCollectionUpdate.invoke(collection, itemsJson, hasPendingWrites)
    }

    @JavascriptInterface
    fun onScopedOrdersUpdate(itemsJson: String) {
      onScopedOrdersUpdate(itemsJson, false)
    }

    @JavascriptInterface
    fun onScopedOrdersUpdate(itemsJson: String, hasPendingWrites: Boolean) {
      _status.value = _status.value.copy(
        isConnected = true,
        hasInitialCloudSync = true,
        isSyncing = false,
        lastSyncMs = System.currentTimeMillis(),
        lastError = "",
      )
      onScopedOrdersUpdate.invoke(itemsJson, hasPendingWrites)
    }

    @JavascriptInterface
    fun onSettingsUpdate(docId: String, docJson: String) {
      onSettingsUpdate(docId, docJson, false)
    }

    @JavascriptInterface
    fun onSettingsUpdate(docId: String, docJson: String, hasPendingWrites: Boolean) {
      _status.value = _status.value.copy(
        isConnected = true,
        hasInitialCloudSync = true,
        isSyncing = false,
        lastSyncMs = System.currentTimeMillis(),
        lastError = "",
      )
      onSettingsUpdate.invoke(docId, docJson, hasPendingWrites)
    }

    @JavascriptInterface
    fun onNeedsInitialSeed() {
      onNeedsInitialSeed.invoke()
    }

    @JavascriptInterface
    fun onPermissionDenied(collection: String, docId: String, message: String) {
      Log.w(TAG, "Firestore permission denied [$collection/$docId]: $message")
      onPermissionDeniedEvent.invoke(collection, docId, message)
    }

    @JavascriptInterface
    fun onWriteResult(reqId: String, success: Boolean, errorMsg: String) {
      pendingWriteRequests.remove(reqId)?.complete(success to errorMsg.trim())
    }

    @JavascriptInterface
    fun onMediaUploadResult(reqId: String, success: Boolean, url: String, errorMsg: String) {
      val payload = if (success && url.isNotBlank()) url.trim() else errorMsg.trim()
      pendingMediaUploads.remove(reqId)?.complete((success && url.isNotBlank()) to payload)
    }

    @JavascriptInterface
    fun onSyncStatus(connected: Boolean, errorMsg: String) {
      _status.value = _status.value.copy(
        isConnected = connected,
        isSyncing = false,
        lastSyncMs = if (connected) System.currentTimeMillis() else _status.value.lastSyncMs,
        lastError = errorMsg,
      )
    }
  }
}
