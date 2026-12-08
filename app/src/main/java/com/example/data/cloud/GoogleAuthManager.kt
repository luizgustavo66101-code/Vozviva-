package com.example.data.cloud

import android.app.Activity
import android.content.Context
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
import com.google.firebase.FirebaseApp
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

sealed interface GoogleSignInOutcome {
    data class Success(val user: FirebaseUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

class GoogleAuthManager(context: Context) {

    private val appContext: Context = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val TAG = "Auth"
        private const val PREFS_NAME = "vozviva_auth_prefs"
        private const val KEY_EXPLICIT_SIGN_OUT = "explicit_sign_out"
    }

    private fun ensureFirebaseInitialized(): FirebaseAuth? {
        return try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            Firebase.auth
        } catch (t: Throwable) {
            Log.w(TAG, "FirebaseAuth unavailable in current environment", t)
            null
        }
    }

    fun getCurrentUser(): FirebaseUser? = ensureFirebaseInitialized()?.currentUser

    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val auth = ensureFirebaseInitialized()
        if (auth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        trySend(auth.currentUser)
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    private fun resolveWebClientId(): String? {
        return try {
            appContext.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun attemptSilentAutoSignIn(): FirebaseUser? {
        val auth = ensureFirebaseInitialized() ?: return null
        auth.currentUser?.let { return it }
        if (prefs.getBoolean(KEY_EXPLICIT_SIGN_OUT, false)) {
            return null
        }
        val clientId = resolveWebClientId() ?: return null
        return try {
            val credentialManager = CredentialManager.create(appContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val response = credentialManager.getCredential(appContext, request)
            val cred = response.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = auth.signInWithCredential(firebaseCred).await()
                authResult.user
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            null
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Silent Google Sign-In cancelled: ${e.message}", e)
            null
        } catch (t: Throwable) {
            Log.w(TAG, "Silent Google Sign-In skipped", t)
            null
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInOutcome {
        val auth = ensureFirebaseInitialized()
            ?: return GoogleSignInOutcome.Error(appContext.getString(R.string.account_auth_unavailable))
        val clientId = resolveWebClientId()
            ?: return GoogleSignInOutcome.Error(appContext.getString(R.string.account_auth_config_missing))

        val uiContext = (activityContext as? Activity) ?: activityContext
        return try {
            val credentialManager = CredentialManager.create(uiContext)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val cred = credentialManager.getCredential(uiContext, request).credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                val result = auth.signInWithCredential(firebaseCredential).await()
                val user = result.user
                    ?: return GoogleSignInOutcome.Error(appContext.getString(R.string.account_auth_failed))
                prefs.edit().putBoolean(KEY_EXPLICIT_SIGN_OUT, false).apply()
                GoogleSignInOutcome.Success(user)
            } else {
                GoogleSignInOutcome.Error(appContext.getString(R.string.account_auth_unexpected_credential))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            GoogleSignInOutcome.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available on device: ${e.message}", e)
            GoogleSignInOutcome.Error(appContext.getString(R.string.account_auth_no_credential))
        } catch (t: Throwable) {
            Log.e(TAG, "Google Sign-In failed", t)
            GoogleSignInOutcome.Error(
                t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.account_auth_failed)
            )
        }
    }

    suspend fun signOut(beforeSignOutCleanup: suspend () -> Unit = {}) {
        withContext(NonCancellable) {
            try {
                beforeSignOutCleanup()
            } catch (t: Throwable) {
                Log.w(TAG, "Cleanup before sign-out failed", t)
            }
            prefs.edit().putBoolean(KEY_EXPLICIT_SIGN_OUT, true).apply()
            try {
                CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to clear credential state: ${t.message}")
            } finally {
                ensureFirebaseInitialized()?.signOut()
            }
        }
    }
}
