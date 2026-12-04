package com.uncamporojo.hipatia.ui.screens.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.uncamporojo.hipatia.R

object GoogleSignInHelper {

    suspend fun requestGoogleIdToken(context: Context): Result<String> {
        val webClientId = runCatching {
            context.getString(R.string.default_web_client_id)
        }.getOrNull()

        if (webClientId.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("No se encontró default_web_client_id en google-services.json.")
            )
        }

        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(
                request = request,
                context = context
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                Result.success(googleIdTokenCredential.idToken)
            } else {
                Result.failure(IllegalStateException("La credencial seleccionada no es un token de identidad válido."))
            }
        } catch (cancelled: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Inicio de sesión con Google cancelado."))
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "No se pudo completar el acceso con Google en este dispositivo (${e.localizedMessage ?: "sin cuentas vinculadas"})."
                )
            )
        }
    }
}
