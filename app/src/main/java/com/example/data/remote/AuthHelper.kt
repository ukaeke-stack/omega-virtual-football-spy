package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "OmegaAuth"

private fun configuredGoogleWebClientId(context: Context): String {
    val resourceId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    return if (resourceId != 0) context.getString(resourceId).trim() else ""
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = configuredGoogleWebClientId(context)
    if (clientId.isBlank()) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

internal object AuthFailureRateLimiter {
    private const val WINDOW_MS = 5 * 60_000L
    private const val MAX_ATTEMPTS = 5
    private const val LOCKOUT_MS = 60_000L

    private val failureTimestamps = mutableListOf<Long>()
    @Volatile private var lockoutUntilMs: Long = 0L

    @Synchronized
    fun isRateLimited(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (nowMs < lockoutUntilMs) return true
        failureTimestamps.removeAll { nowMs - it > WINDOW_MS }
        return false
    }

    @Synchronized
    fun recordFailure(nowMs: Long = System.currentTimeMillis()): Boolean {
        failureTimestamps.removeAll { nowMs - it > WINDOW_MS }
        failureTimestamps.add(nowMs)
        if (failureTimestamps.size >= MAX_ATTEMPTS) {
            lockoutUntilMs = nowMs + LOCKOUT_MS
            return true
        }
        return false
    }

    @Synchronized
    fun reset() {
        failureTimestamps.clear()
        lockoutUntilMs = 0L
    }
}

sealed interface SessionVerificationResult {
    data class Valid(val uid: String, val emailVerified: Boolean, val expirationEpochSec: Long) : SessionVerificationResult
    data class Invalid(val reason: String) : SessionVerificationResult
}

suspend fun verifyActiveSession(forceRefresh: Boolean = false): SessionVerificationResult {
    val user = Firebase.auth.currentUser
        ?: return SessionVerificationResult.Invalid("No active authenticated session.")
    return try {
        val tokenResult = user.getIdToken(forceRefresh).await()
        val exp = tokenResult.expirationTimestamp
        val nowSec = System.currentTimeMillis() / 1000L
        if (exp in 1..nowSec) {
            SessionVerificationResult.Invalid("Authentication token expired.")
        } else {
            SessionVerificationResult.Valid(
                uid = user.uid,
                emailVerified = user.isEmailVerified,
                expirationEpochSec = exp
            )
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        val safeMsg = com.example.data.security.OmegaCredentialVault.redactForLogs(e.localizedMessage)
        Log.w(AUTH_TAG, "Session verification failed: $safeMsg")
        SessionVerificationResult.Invalid(safeMsg.ifBlank { "Unable to verify session token." })
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    if (AuthFailureRateLimiter.isRateLimited()) {
        onAuthError("Too many recent sign-in failures. Please wait 60 seconds before retrying.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = configuredGoogleWebClientId(context)
    if (clientId.isBlank()) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                AuthFailureRateLimiter.reset()
                onAuthSuccess()
            } else {
                AuthFailureRateLimiter.recordFailure()
                onAuthError("Unexpected credential type returned by Google Identity.")
            }
        } catch (e: GetCredentialCancellationException) {
            val safe = com.example.data.security.OmegaCredentialVault.redactForLogs(e.message)
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: $safe")
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val locked = AuthFailureRateLimiter.recordFailure()
            val safe = com.example.data.security.OmegaCredentialVault.redactForLogs(e.localizedMessage)
            Log.e(AUTH_TAG, "Google Sign-In failed: $safe")
            val msg = if (locked) {
                "Sign-in temporarily paused after repeated failures. Please retry in 60 seconds."
            } else {
                safe.ifBlank { "Google Sign-In failed." }
            }
            onAuthError(msg)
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                val safe = com.example.data.security.OmegaCredentialVault.redactForLogs(e.message)
                Log.w(AUTH_TAG, "Failed to clear credential state: $safe")
            } finally {
                AuthFailureRateLimiter.reset()
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
