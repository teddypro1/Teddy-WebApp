package com.teddy.bpositive.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Obtains a Google ID token with Android Credential Manager.
 * Supabase remains the authority that creates and validates Teddy sessions.
 */
object GoogleSignInManager {

    data class GoogleToken(val idToken: String, val nonce: String)

    suspend fun getGoogleToken(context: Context, webClientId: String): GoogleToken {
        require(webClientId.isNotBlank() && !webClientId.startsWith("YOUR_")) {
            "Google Sign-In is not configured yet. Add the Google Web Client ID first."
        }
        val activity = context.findActivity()
            ?: throw IllegalStateException("Google Sign-In requires an active Android screen.")

        val rawNonce = generateNonce()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
        // The option designed for an explicit "Continue with Google" button.
        val googleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .setNonce(hashedNonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val response = CredentialManager.create(activity).getCredential(
            context = activity,
            request = request
        )
        val credential = response.credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw IllegalStateException("Google did not return a supported ID token.")
        }

        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        return GoogleToken(
            idToken = googleCredential.idToken,
            nonce = rawNonce
        )
    }

    /** Forgets the chosen account on sign-out so the next user gets a fresh picker. */
    fun clearState(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            runCatching { CredentialManager.create(app).clearCredentialState(ClearCredentialStateRequest()) }
                .onFailure { android.util.Log.w("TeddyGoogle", "Could not clear credential state", it) }
        }
    }

    /** Turns Credential Manager and network failures into plain messages. */
    fun friendlyMessage(error: Throwable): String = when (error) {
        is GetCredentialCancellationException -> "Google sign-in cancelled."
        is NoCredentialException -> "Add a Google account to this phone, then try again."
        is GetCredentialProviderConfigurationException ->
            "Update Google Play services, then try again."
        is GetCredentialException -> "Google sign-in didn't work. Please try again."
        else -> error.message ?: "Could not sign in with Google."
    }

    private fun generateNonce(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
