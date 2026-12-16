package com.example.data.cloud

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
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GoogleSignInOutcome {
    data class Success(val user: FirebaseUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

sealed interface AccountDeleteOutcome {
    data object Success : AccountDeleteOutcome
    data object Cancelled : AccountDeleteOutcome
    data class Error(val message: String) : AccountDeleteOutcome
}

class GoogleAuthManager(context: Context) : CloudAuthGateway {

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

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext?.findActivity()
        else -> null
    }

    internal fun classifySignInFailure(t: Throwable): GoogleSignInOutcome {
        if (t is GetCredentialCancellationException) {
            val detail = (t.errorMessage?.toString() ?: t.message).orEmpty()
            val normalized = detail.lowercase()
            val looksLikeConfigOrSystemFailure =
                normalized.contains("developer") ||
                    normalized.contains("signature") ||
                    normalized.contains("sha") ||
                    normalized.contains("whitelist") ||
                    normalized.contains("config") ||
                    normalized.contains("10:") ||
                    normalized.contains("16:") ||
                    normalized.contains("reauth") ||
                    normalized.contains("network") ||
                    normalized.contains("calling package") ||
                    normalized.contains("caller not")
            return if (looksLikeConfigOrSystemFailure) {
                Log.e(TAG, "Google Sign-In aborted with system/config error: $detail", t)
                GoogleSignInOutcome.Error(
                    "${appContext.getString(R.string.account_auth_provider_config_error)} ($detail)"
                )
            } else {
                Log.w(TAG, "Google Sign-In cancelled or dismissed: $detail", t)
                GoogleSignInOutcome.Cancelled
            }
        }

        val message = when (t) {
            is NoCredentialException -> appContext.getString(R.string.account_auth_no_credential)
            is GetCredentialProviderConfigurationException -> {
                val detail = t.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                if (detail != null) {
                    "${appContext.getString(R.string.account_auth_provider_config_error)} ($detail)"
                } else {
                    appContext.getString(R.string.account_auth_provider_config_error)
                }
            }
            is GetCredentialUnsupportedException -> appContext.getString(R.string.account_auth_unsupported)
            is GetCredentialInterruptedException -> appContext.getString(R.string.account_auth_interrupted)
            is FirebaseNetworkException -> appContext.getString(R.string.account_auth_network_error)
            is FirebaseAuthException -> {
                val detail = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.account_auth_failed)
                "$detail (${t.errorCode})"
            }
            is GetCredentialException -> {
                t.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                    ?: t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.account_auth_failed)
            }
            else -> {
                t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.account_auth_failed)
            }
        }
        Log.e(TAG, "Google Sign-In failed (${t::class.java.simpleName}): $message", t)
        return GoogleSignInOutcome.Error(message)
    }

    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInOutcome {
        val auth = ensureFirebaseInitialized()
            ?: return GoogleSignInOutcome.Error(appContext.getString(R.string.account_auth_unavailable))
        val clientId = resolveWebClientId()
            ?: return GoogleSignInOutcome.Error(appContext.getString(R.string.account_auth_config_missing))

        val uiContext = activityContext.findActivity() ?: activityContext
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
        } catch (t: Throwable) {
            classifySignInFailure(t)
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

    private suspend fun requestGoogleCredential(activityContext: Context): Pair<AuthCredential?, AccountDeleteOutcome?> {
        val clientId = resolveWebClientId()
            ?: return null to AccountDeleteOutcome.Error(appContext.getString(R.string.account_auth_config_missing))
        val uiContext = activityContext.findActivity() ?: activityContext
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
                GoogleAuthProvider.getCredential(idToken, null) to null
            } else {
                null to AccountDeleteOutcome.Error(appContext.getString(R.string.account_auth_unexpected_credential))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            null to AccountDeleteOutcome.Cancelled
        } catch (_: NoCredentialException) {
            null to AccountDeleteOutcome.Error(appContext.getString(R.string.account_auth_no_credential))
        } catch (t: Throwable) {
            null to AccountDeleteOutcome.Error(
                t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.account_delete_error_generic)
            )
        }
    }

    suspend fun deleteCurrentAccount(
        activityContext: Context?,
        beforeAuthDelete: suspend (uid: String) -> Unit
    ): AccountDeleteOutcome {
        val auth = ensureFirebaseInitialized()
            ?: return AccountDeleteOutcome.Error(appContext.getString(R.string.account_auth_unavailable))
        val user = auth.currentUser
            ?: return AccountDeleteOutcome.Error(appContext.getString(R.string.account_delete_not_signed_in))

        return try {
            // Proactively refresh Google login before deleting cloud data if session is >4 min old
            val lastSignInMs = user.metadata?.lastSignInTimestamp ?: 0L
            val sessionAgeMs = if (lastSignInMs > 0L) System.currentTimeMillis() - lastSignInMs else Long.MAX_VALUE
            if (sessionAgeMs > 4L * 60L * 1000L && activityContext != null) {
                val (cred, err) = requestGoogleCredential(activityContext)
                if (err != null) return err
                if (cred != null) {
                    user.reauthenticate(cred).await()
                }
            }

            // Erase all cloud data BEFORE deleting the Firebase Auth account while owner token is valid
            beforeAuthDelete(user.uid)

            try {
                user.delete().await()
            } catch (recentLoginEx: FirebaseAuthRecentLoginRequiredException) {
                if (activityContext == null) {
                    return AccountDeleteOutcome.Error(appContext.getString(R.string.account_delete_reauth_required))
                }
                Log.w(TAG, "Recent login required for account delete; prompting Google reauth", recentLoginEx)
                val (cred, err) = requestGoogleCredential(activityContext)
                if (err != null) return err
                if (cred == null) {
                    return AccountDeleteOutcome.Error(appContext.getString(R.string.account_delete_reauth_required))
                }
                user.reauthenticate(cred).await()
                user.delete().await()
            }

            withContext(NonCancellable) {
                prefs.edit().putBoolean(KEY_EXPLICIT_SIGN_OUT, true).apply()
                try {
                    CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to clear credential state after account deletion: ${t.message}")
                }
                auth.signOut()
            }
            AccountDeleteOutcome.Success
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Account deletion failed", t)
            AccountDeleteOutcome.Error(
                t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.account_delete_error_generic)
            )
        }
    }

    private fun FirebaseUser.toCloudAuthUser(): CloudAuthUser =
        CloudAuthUser(uid = uid, displayName = displayName, email = email)

    override fun getCurrentCloudUser(): CloudAuthUser? = getCurrentUser()?.toCloudAuthUser()

    override fun observeCloudAuthState(): Flow<CloudAuthUser?> =
        observeAuthState().map { it?.toCloudAuthUser() }

    override suspend fun attemptSilentCloudAutoSignIn(): CloudAuthUser? =
        attemptSilentAutoSignIn()?.toCloudAuthUser()

    override suspend fun signInWithGoogleCloud(activityContext: Context): CloudSignInResult =
        when (val outcome = signInWithGoogle(activityContext)) {
            is GoogleSignInOutcome.Success -> CloudSignInResult.Success(outcome.user.toCloudAuthUser())
            GoogleSignInOutcome.Cancelled -> CloudSignInResult.Cancelled
            is GoogleSignInOutcome.Error -> CloudSignInResult.Error(outcome.message)
        }

    override suspend fun signOutCloud(beforeSignOutCleanup: suspend () -> Unit) =
        signOut(beforeSignOutCleanup)

    override suspend fun deleteCurrentCloudAccount(
        activityContext: Context?,
        beforeAuthDelete: suspend (uid: String) -> Unit
    ): AccountDeleteOutcome = deleteCurrentAccount(activityContext, beforeAuthDelete)
}
