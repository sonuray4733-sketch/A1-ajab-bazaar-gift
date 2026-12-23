package com.example.data.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VerifiedGoogleProfile(
  val uid: String,
  val email: String,
  val displayName: String,
  val photoUrl: String,
  val idToken: String = "",
)

tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

object GoogleAuthHelper {
  private const val TAG = "Auth"

  private fun resolveStringResource(context: Context, name: String): String =
    try {
      val resId = context.resources.getIdentifier(name, "string", context.packageName)
      if (resId != 0) context.getString(resId).trim() else ""
    } catch (_: Exception) {
      ""
    }

  private fun resolveDefaultWebClientId(context: Context): String =
    resolveStringResource(context, "firebase_web_client_id")
      .ifBlank { resolveStringResource(context, "default_web_client_id") }

  private fun extractJwtSubject(idToken: String): String =
    try {
      val parts = idToken.split('.')
      if (parts.size < 2) "" else {
        val decoded = android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        org.json.JSONObject(String(decoded, Charsets.UTF_8)).optString("sub").trim()
      }
    } catch (_: Exception) {
      ""
    }

  private suspend fun resolveProfileFromCredential(
    context: Context,
    clientId: String,
    googleCred: GoogleIdTokenCredential,
  ): VerifiedGoogleProfile? {
    val token = googleCred.idToken.trim()
    if (token.isBlank()) return null
    val defaultClientId = resolveStringResource(context, "default_web_client_id")
    if (defaultClientId.isNotBlank() && clientId == defaultClientId) {
      val result = Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).awaitResult()
      return result.user?.toVerifiedProfile(token) ?: currentGoogleProfile()?.copy(idToken = token)
    }
    // Split setup: Google ID token targets a1-ajab-bazaar-gift-fbfd1 Web Client ID, while app/google-services.json targets AI Logic.
    // Pass the verified Google ID token straight to firestore_sync.html (a1-ajab-bazaar-gift-fbfd1 Auth).
    val sub = extractJwtSubject(token)
    val email = googleCred.id.trim()
    val fallbackUid = if (sub.isNotBlank()) "google_$sub" else email
    return VerifiedGoogleProfile(
      uid = fallbackUid,
      email = email,
      displayName = googleCred.displayName.orEmpty().trim(),
      photoUrl = googleCred.profilePictureUri?.toString().orEmpty(),
      idToken = token,
    )
  }

  fun currentGoogleProfile(): VerifiedGoogleProfile? = Firebase.auth.currentUser?.toVerifiedProfile()

  private fun FirebaseUser.toVerifiedProfile(idToken: String = ""): VerifiedGoogleProfile =
    VerifiedGoogleProfile(
      uid = uid,
      email = email.orEmpty(),
      displayName = displayName.orEmpty(),
      photoUrl = photoUrl?.toString().orEmpty(),
      idToken = idToken,
    )

  private suspend fun <T> Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { cont ->
      addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
      }
      addOnFailureListener { ex ->
        if (cont.isActive) cont.resumeWithException(ex)
      }
      addOnCanceledListener {
        if (cont.isActive) cont.cancel()
      }
    }

  fun attemptSilentGoogleSignIn(
    context: Context,
    scope: CoroutineScope,
    onSuccess: (VerifiedGoogleProfile) -> Unit,
    onUnavailable: () -> Unit = {},
  ) {
    val activity = context.findActivity() ?: run {
      onUnavailable()
      return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId.isBlank()) {
      onUnavailable()
      return
    }

    val googleIdOption =
      GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
    val credentialManager = CredentialManager.create(context)

    scope.launch {
      try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
          val profile = resolveProfileFromCredential(context, clientId, googleCred)
          if (profile != null) {
            onSuccess(profile)
          } else {
            onUnavailable()
          }
        } else {
          onUnavailable()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        onUnavailable()
      }
    }
  }

  fun launchInteractiveGoogleSignIn(
    context: Context,
    scope: CoroutineScope,
    onSuccess: (VerifiedGoogleProfile) -> Unit,
    onCancelled: () -> Unit = {},
    onError: (String) -> Unit,
  ) {
    val activity = context.findActivity() ?: run {
      onError("Unable to launch Google Sign-In without an Activity context.")
      return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId.isBlank()) {
      onError(
        "Google Sign-In is not configured yet for the new Firebase project (a1-ajab-bazaar-gift-fbfd1). Add Android app com.aistudio.ajabbazaar.kxgift with SHA-1 in Firebase Console, enable Google Sign-In, and replace app/google-services.json. You can sign in with Email & Password now."
      )
      return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    val credentialManager = CredentialManager.create(context)

    scope.launch {
      try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
          val profile = resolveProfileFromCredential(context, clientId, googleCred)
          if (profile != null) {
            onSuccess(profile)
          } else {
            onError("Google Sign-In completed but user profile was empty.")
          }
        } else {
          onError("Unexpected credential type received from Google.")
        }
      } catch (e: GetCredentialCancellationException) {
        Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
        onCancelled()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Google Sign-In failed", e)
        val raw = e.localizedMessage.orEmpty()
        val userMsg =
          if (raw.contains("28444") || raw.contains("Developer console is not set up", ignoreCase = true)) {
            "Google Sign-In needs the app SHA-1 fingerprint added in Firebase Console for this build. Please sign in with Email & Password, or add SHA-1 and update google-services.json."
          } else {
            raw.ifBlank { "Google Sign-In failed. Please try again." }
          }
        onError(userMsg)
      }
    }
  }

  fun signOutGoogle(
    context: Context,
    scope: CoroutineScope,
    onComplete: () -> Unit = {},
  ) {
    val credentialManager = CredentialManager.create(context)
    scope.launch {
      withContext(NonCancellable) {
        try {
          credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
          Log.w(TAG, "Failed to clear credential state: ${e.message}")
        } finally {
          Firebase.auth.signOut()
          onComplete()
        }
      }
    }
  }
}
