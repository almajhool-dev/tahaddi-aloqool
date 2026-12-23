package com.tahaddi.aloqool.service

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.tahaddi.aloqool.BuildConfig

class GoogleAuthHelper(private val context: Context) {

    /**
     * Triggers genuine Google Sign-In via Android Credential Manager and returns
     * the signed Google ID Token to verify on the authoritative backend.
     */
    suspend fun signInAndGetIdToken(webClientIdOverride: String? = null): Result<String> {
        val clientId = (webClientIdOverride ?: BuildConfig.GOOGLE_WEB_CLIENT_ID).trim()
        if (clientId.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "GOOGLE_WEB_CLIENT_ID is not configured yet. Set it in local.properties or Firebase Console before signing in with Google."
                )
            )
        }
        return runCatching {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(context = context, request = request)
            val cred = response.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleIdTokenCredential.createFrom(cred.data).idToken
            } else {
                throw IllegalStateException("Unexpected credential type returned by Google Sign-In")
            }
        }
    }
}
