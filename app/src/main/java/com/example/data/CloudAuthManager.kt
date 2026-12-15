package com.example.data

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.model.CloudUser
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

sealed interface CloudAuthResult {
    data class Success(val user: CloudUser) : CloudAuthResult
    data object Cancelled : CloudAuthResult
    data class Failure(val message: String) : CloudAuthResult
}

class CloudAuthManager(private val context: Context) {

    private fun isFirebaseConfigured(): Boolean =
        FirebaseApp.getApps(context).isNotEmpty()

    @SuppressLint("DiscouragedApi")
    private fun resolveDefaultWebClientId(): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return context.getString(resId).takeIf { it.isNotBlank() }
    }

    private val auth: FirebaseAuth
        get() = Firebase.auth

    private val credentialManager: CredentialManager by lazy {
        CredentialManager.create(context)
    }

    val currentUser: CloudUser?
        get() = if (isFirebaseConfigured()) auth.currentUser?.toCloudUser() else null

    val authStateFlow: Flow<CloudUser?> = callbackFlow {
        if (!isFirebaseConfigured()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.toCloudUser())
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.toCloudUser())
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    suspend fun signInInteractive(uiContext: Context): CloudAuthResult {
        if (!isFirebaseConfigured()) {
            return CloudAuthResult.Failure("Firebase is not configured in this build")
        }
        val webClientId = resolveDefaultWebClientId()
            ?: return CloudAuthResult.Failure("Google Sign-In client ID is missing in this build")
        val activity = uiContext.findActivity()
            ?: return CloudAuthResult.Failure("Unable to resolve active window for Google Sign-In")

        return try {
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()

            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )
            handleCredentialResponse(result.credential)
        } catch (_: GetCredentialCancellationException) {
            CloudAuthResult.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            CloudAuthResult.Failure(e.errorMessage?.toString() ?: e.localizedMessage ?: "Google Sign-In failed")
        } catch (e: Exception) {
            CloudAuthResult.Failure(e.localizedMessage ?: "Google Sign-In failed")
        }
    }

    suspend fun trySilentSignIn(uiContext: Context) {
        if (!isFirebaseConfigured()) return
        if (auth.currentUser != null) return
        val webClientId = resolveDefaultWebClientId() ?: return
        val activity = uiContext.findActivity() ?: return

        try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )
            handleCredentialResponse(result.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Silent sign-in failed cleanly; user stays signed out until interactive login
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
            if (isFirebaseConfigured()) {
                auth.signOut()
            }
        }
    }

    private suspend fun handleCredentialResponse(credential: androidx.credentials.Credential): CloudAuthResult {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = auth.signInWithCredential(firebaseCred).await()
            val user = authResult.user?.toCloudUser()
                ?: return CloudAuthResult.Failure("Firebase user missing after Google Sign-In")
            return CloudAuthResult.Success(user)
        }
        return CloudAuthResult.Failure("Unsupported credential type")
    }

    private fun FirebaseUser.toCloudUser(): CloudUser = CloudUser(
        uid = uid,
        email = email,
        displayName = displayName,
        photoUrl = photoUrl?.toString()
    )

    private tailrec fun Context?.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
