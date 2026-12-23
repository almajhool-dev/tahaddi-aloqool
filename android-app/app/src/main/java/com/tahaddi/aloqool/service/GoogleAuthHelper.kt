package com.tahaddi.aloqool.service

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.tahaddi.aloqool.BuildConfig

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class GoogleAuthHelper(private val context: Context) {

    /**
     * Triggers official Google Account Picker via GetSignInWithGoogleOption (explicit sign-in button flow),
     * falling back to GetGoogleIdOption if needed, and returns a genuine Google ID Token.
     */
    suspend fun signInAndGetIdToken(webClientIdOverride: String? = null): Result<String> {
        val clientId = (webClientIdOverride ?: BuildConfig.GOOGLE_WEB_CLIENT_ID).trim()
        if (clientId.isBlank()) {
            return Result.failure(IllegalStateException("Missing GOOGLE_WEB_CLIENT_ID"))
        }
        val activityContext: Context = context.findActivity() ?: context
        val credentialManager = CredentialManager.create(activityContext)

        // Primary: Explicit "Sign in with Google" button option (always opens Google Account Picker)
        val primaryAttempt = runCatching {
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(clientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()
            val response = credentialManager.getCredential(context = activityContext, request = request)
            extractIdToken(response.credential)
        }
        if (primaryAttempt.isSuccess) return primaryAttempt
        if (primaryAttempt.exceptionOrNull() is GetCredentialCancellationException) {
            return primaryAttempt
        }

        // Secondary: GetGoogleIdOption for older Play Services configurations
        return runCatching {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val response = credentialManager.getCredential(context = activityContext, request = request)
            extractIdToken(response.credential)
        }
    }

    private fun extractIdToken(cred: androidx.credentials.Credential): String {
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleIdTokenCredential.createFrom(cred.data).idToken
        }
        throw IllegalStateException("Unexpected credential type: ${cred.type}")
    }
}

