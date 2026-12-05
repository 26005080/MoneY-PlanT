package com.arafat.moneyplant.data.remote

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object GoogleAuthHelper {

    private const val TAG = "Auth"

    fun currentUser(context: Context): FirebaseUser? {
        if (!FirebaseAvailability.isConfigured(context)) return null
        return try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
    }

    fun authStateFlow(context: Context): Flow<FirebaseUser?> {
        if (!FirebaseAvailability.isConfigured(context)) return flowOf(null)
        return callbackFlow {
            val auth = try {
                Firebase.auth
            } catch (_: Exception) {
                trySend(null)
                close()
                return@callbackFlow
            }
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                trySend(firebaseAuth.currentUser)
            }
            auth.addAuthStateListener(listener)
            awaitClose { auth.removeAuthStateListener(listener) }
        }
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (String) -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        if (!FirebaseAvailability.isConfigured(context)) {
            onUnauthenticated()
            return
        }
        val existing = currentUser(context)
        if (existing != null) {
            onAuthSuccess(existing.uid)
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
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
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val uid = result.user?.uid
                    if (uid != null) {
                        onAuthSuccess(uid)
                    } else {
                        onUnauthenticated()
                    }
                } else {
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun launchInteractiveSignIn(
        activityContext: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (String) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        if (!FirebaseAvailability.isConfigured(activityContext)) {
            onAuthError(activityContext.getString(R.string.sync_firebase_not_configured))
            return
        }
        val clientId = try {
            activityContext.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError(activityContext.getString(R.string.sync_firebase_not_configured))
            return
        }
        val activity = activityContext as? Activity
        if (activity == null) {
            onAuthError("Activity context required for Google Sign-In")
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
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val uid = result.user?.uid
                    if (uid != null) {
                        onAuthSuccess(uid)
                    } else {
                        onAuthError("Google Sign-In did not return a user ID")
                    }
                } else {
                    onAuthError("Unexpected credential type")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In failed")
            }
        }
    }

    fun signOut(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        beforeSignOut: suspend () -> Unit,
        onSignOutComplete: () -> Unit
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    beforeSignOut()
                } catch (e: Exception) {
                    Log.w(TAG, "Cleanup before sign-out failed: ${e.message}")
                }
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    if (FirebaseAvailability.isConfigured(context)) {
                        try {
                            Firebase.auth.signOut()
                        } catch (_: Exception) {
                        }
                    }
                    onSignOutComplete()
                }
            }
        }
    }
}
