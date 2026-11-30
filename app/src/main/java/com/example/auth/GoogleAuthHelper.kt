package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onSigningIn: () -> Unit = {},
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
): Job? {
  if (Firebase.auth.currentUser != null) {
    onAuthSuccess()
    return null
  }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onUnauthenticated()
      return null
    }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  return scope.launch {
    try {
      val activity = context.findActivity() ?: context
      val result =
        withTimeoutOrNull(1200L) {
          credentialManager.getCredential(activity, request)
        }
      val cred = result?.credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        onSigningIn()
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        val authResult =
          withTimeoutOrNull(15_000L) {
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          }
        val signedInUser = authResult?.user ?: Firebase.auth.currentUser
        if (signedInUser != null) {
          onAuthSuccess()
        } else {
          onUnauthenticated()
        }
      } else {
        onUnauthenticated()
      }
    } catch (e: CancellationException) {
      if (!currentCoroutineContext().isActive) throw e
      onUnauthenticated()
    } catch (e: Exception) {
      Log.w("Auth", "Auto sign-in skipped: ${e.message}")
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
  pendingAutoSignInJob: Job? = null,
) {
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
      return
    }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    try {
      val hadPendingAutoCheck = pendingAutoSignInJob?.isActive == true
      pendingAutoSignInJob?.cancel()
      if (hadPendingAutoCheck) {
        delay(120L)
      }
      val activity = context.findActivity()
      if (activity == null) {
        onAuthError("Unable to launch Google Sign-In from current context")
        return@launch
      }
      val cred =
        try {
          credentialManager.getCredential(activity, request).credential
        } catch (_: GetCredentialInterruptedException) {
          delay(200L)
          credentialManager.getCredential(activity, request).credential
        }
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        val authResult =
          withTimeoutOrNull(15_000L) {
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          }
        val signedInUser = authResult?.user ?: Firebase.auth.currentUser
        if (signedInUser != null) {
          onAuthSuccess()
        } else {
          onAuthError("Connection timed out. Please check your internet connection and try again.")
        }
      } else {
        onAuthError("Unexpected credential type")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: NoCredentialException) {
      Log.w("Auth", "No Google credentials available: ${e.message}", e)
      onAuthError("No Google account found on this device. Please add a Google account in device Settings and try again.")
    } catch (e: GetCredentialException) {
      Log.e("Auth", "Credential Manager error during Google Sign-In", e)
      onAuthError(e.localizedMessage ?: "Unable to verify device connection. Please try again.")
    } catch (e: CancellationException) {
      if (!currentCoroutineContext().isActive) throw e
      Log.w("Auth", "Google Sign-In task cancelled", e)
      onAuthCancelled()
    } catch (e: Exception) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Sign in failed")
    }
  }
}

fun signOutGoogle(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}
