package com.example.services.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Recursively unwraps [ContextWrapper] chains to safely locate the hosting [Activity]
 * required by Jetpack [CredentialManager].
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Observes Firebase Authentication session changes as a cold Kotlin [Flow].
 */
fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

sealed interface AuthActionResult {
    data class Success(val user: FirebaseUser) : AuthActionResult
    data object Cancelled : AuthActionResult
    data class Error(val message: String) : AuthActionResult
}

object AuthManager {
    private const val TAG = "Auth"

    /**
     * Attempts silent returning-user sign-in using [GetGoogleIdOption].
     * Strictly uses a single credential option per [GetCredentialRequest].
     */
    suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
        val existing = Firebase.auth.currentUser
        if (existing != null) return existing

        val activity = context.findActivity() ?: return null
        val serverClientId = context.getString(R.string.default_web_client_id)
        if (serverClientId.isBlank()) return null

        return try {
            val credentialManager = CredentialManager.create(activity)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activity
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(
                    googleIdTokenCredential.idToken,
                    null
                )
                Firebase.auth.signInWithCredential(firebaseCredential).await().user
            } else {
                null
            }
        } catch (_: NoCredentialException) {
            null
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Auto sign-in cancelled", e)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Silent auto sign-in unavailable: ${e.localizedMessage}")
            null
        }
    }

    /**
     * Launches the interactive Google Sign-In flow via [GetSignInWithGoogleOption].
     * Strictly uses a single credential option per [GetCredentialRequest].
     */
    suspend fun onGoogleSignInClicked(context: Context): AuthActionResult {
        val activity = context.findActivity()
            ?: return AuthActionResult.Error("Unable to find an active screen to launch Google Sign-In.")

        val serverClientId = context.getString(R.string.default_web_client_id)
        if (serverClientId.isBlank()) {
            return AuthActionResult.Error("Google Sign-In client configuration is missing.")
        }

        return try {
            val credentialManager = CredentialManager.create(activity)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activity
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(
                    googleIdTokenCredential.idToken,
                    null
                )
                val authResult = Firebase.auth.signInWithCredential(firebaseCredential).await()
                val user = authResult.user
                if (user != null) {
                    AuthActionResult.Success(user)
                } else {
                    AuthActionResult.Error("Sign-in completed without a Firebase user session.")
                }
            } else {
                AuthActionResult.Error("Received an unexpected credential type from Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Sign-in cancelled", e)
            AuthActionResult.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            AuthActionResult.Error(
                e.localizedMessage ?: "Google Sign-In failed. Please check your internet connection and try again."
            )
        }
    }

    /**
     * Signs the user out cleanly under [NonCancellable] so Credential Manager state
     * is cleared even when the calling composable leaves composition immediately.
     */
    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear Credential Manager state on sign-out", e)
            }
            Firebase.auth.signOut()
        }
    }
}
