package com.example.droidsample.identity

import android.content.Context
import android.util.Base64
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialOption
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PasswordCredential
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/**
 * Wraps [CredentialManager] to perform FIDO2/WebAuthn passkey registration,
 * passkey authentication, and saved password sign-in.
 */
class PasskeyCredentialEngine(
    context: Context
) {
    private val credentialManager: CredentialManager =
        CredentialManager.create(context.applicationContext)

    private val secureRandom = SecureRandom()

    private val _lastResult = MutableStateFlow<CredentialResult?>(null)
    val lastResult: StateFlow<CredentialResult?> = _lastResult.asStateFlow()

    /**
     * Generates a cryptographically random URL-safe Base64 challenge string (unpadded).
     */
    fun generateChallengeBase64Url(byteLength: Int = DEFAULT_CHALLENGE_BYTES): String {
        val bytes = ByteArray(byteLength)
        secureRandom.nextBytes(bytes)
        return encodeBase64Url(bytes)
    }

    /**
     * Builds a WebAuthn `navigator.credentials.create` JSON payload with ES256 and RS256
     * public key credential parameters and platform authenticator selection.
     */
    fun buildRegistrationRequestJson(
        rpId: String,
        rpName: String,
        userId: String,
        username: String,
        userDisplayName: String = username,
        challengeBase64Url: String = generateChallengeBase64Url()
    ): String {
        val rpJson = JSONObject().apply {
            put("id", rpId)
            put("name", rpName)
        }

        val userJson = JSONObject().apply {
            put("id", encodeBase64Url(userId.toByteArray(Charsets.UTF_8)))
            put("name", username)
            put("displayName", userDisplayName)
        }

        val pubKeyCredParams = JSONArray().apply {
            put(JSONObject().apply {
                put("type", "public-key")
                put("alg", COSE_ALG_ES256)
            })
            put(JSONObject().apply {
                put("type", "public-key")
                put("alg", COSE_ALG_RS256)
            })
        }

        val authenticatorSelection = JSONObject().apply {
            put("authenticatorAttachment", "platform")
            put("residentKey", "required")
            put("requireResidentKey", true)
            put("userVerification", "required")
        }

        return JSONObject().apply {
            put("challenge", challengeBase64Url)
            put("rp", rpJson)
            put("user", userJson)
            put("pubKeyCredParams", pubKeyCredParams)
            put("timeout", DEFAULT_TIMEOUT_MS)
            put("attestation", "none")
            put("authenticatorSelection", authenticatorSelection)
        }.toString()
    }

    /**
     * Builds a WebAuthn `navigator.credentials.get` JSON payload.
     */
    fun buildAuthenticationRequestJson(
        rpId: String,
        challengeBase64Url: String = generateChallengeBase64Url(),
        userVerification: String = "required"
    ): String {
        return JSONObject().apply {
            put("challenge", challengeBase64Url)
            put("rpId", rpId)
            put("timeout", DEFAULT_TIMEOUT_MS)
            put("userVerification", userVerification)
        }.toString()
    }

    /**
     * Creates and registers a new passkey using an Activity [activityContext] for system UI.
     */
    suspend fun createPasskey(
        activityContext: Context,
        rpId: String,
        rpName: String,
        userId: String,
        username: String,
        userDisplayName: String = username,
        challengeBase64Url: String = generateChallengeBase64Url()
    ): CredentialResult {
        val requestJson = buildRegistrationRequestJson(
            rpId = rpId,
            rpName = rpName,
            userId = userId,
            username = username,
            userDisplayName = userDisplayName,
            challengeBase64Url = challengeBase64Url
        )
        return createPasskeyFromJson(activityContext, requestJson)
    }

    /**
     * Executes [CreatePublicKeyCredentialRequest] from a pre-built WebAuthn registration JSON string.
     */
    suspend fun createPasskeyFromJson(
        activityContext: Context,
        requestJson: String
    ): CredentialResult {
        val request = CreatePublicKeyCredentialRequest(requestJson = requestJson)
        val result = try {
            val response = credentialManager.createCredential(
                context = activityContext,
                request = request
            )
            when (response) {
                is CreatePublicKeyCredentialResponse -> CredentialResult.PasskeyCreated(
                    registrationResponseJson = response.registrationResponseJson
                )
                else -> CredentialResult.Error(
                    message = "Unexpected create credential response type: ${response.type}",
                    errorType = response.type
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: CreateCredentialCancellationException) {
            CredentialResult.Cancelled(reason = e.errorMessage?.toString() ?: e.message)
        } catch (e: CreateCredentialException) {
            CredentialResult.Error(
                message = e.errorMessage?.toString() ?: e.message ?: "Passkey creation failed",
                errorType = e.type,
                cause = e
            )
        } catch (e: Exception) {
            CredentialResult.Error(
                message = e.message ?: "Unexpected error creating passkey",
                cause = e
            )
        }
        _lastResult.value = result
        return result
    }

    /**
     * Requests authentication using a passkey and optionally a saved password credential.
     * Requires an Activity [activityContext] to present the credential selector sheet.
     */
    suspend fun signInWithPasskeyOrPassword(
        activityContext: Context,
        rpId: String,
        challengeBase64Url: String = generateChallengeBase64Url(),
        includePasswordOption: Boolean = true
    ): CredentialResult {
        val authJson = buildAuthenticationRequestJson(
            rpId = rpId,
            challengeBase64Url = challengeBase64Url
        )
        val options = buildList<CredentialOption> {
            add(GetPublicKeyCredentialOption(requestJson = authJson))
            if (includePasswordOption) {
                add(GetPasswordOption())
            }
        }
        val request = GetCredentialRequest(credentialOptions = options)

        val result = try {
            val response = credentialManager.getCredential(
                context = activityContext,
                request = request
            )
            when (val credential = response.credential) {
                is PublicKeyCredential -> CredentialResult.PasskeySignedIn(
                    authenticationResponseJson = credential.authenticationResponseJson
                )
                is PasswordCredential -> CredentialResult.PasswordSignedIn(
                    username = credential.id,
                    password = credential.password
                )
                else -> CredentialResult.Error(
                    message = "Unsupported credential type: ${credential.type}",
                    errorType = credential.type
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            CredentialResult.Cancelled(reason = e.errorMessage?.toString() ?: e.message)
        } catch (e: NoCredentialException) {
            CredentialResult.Error(
                message = e.errorMessage?.toString() ?: e.message ?: "No matching credentials found",
                errorType = e.type,
                cause = e
            )
        } catch (e: GetCredentialException) {
            CredentialResult.Error(
                message = e.errorMessage?.toString() ?: e.message ?: "Sign-in failed",
                errorType = e.type,
                cause = e
            )
        } catch (e: Exception) {
            CredentialResult.Error(
                message = e.message ?: "Unexpected error during sign-in",
                cause = e
            )
        }
        _lastResult.value = result
        return result
    }

    /**
     * Clears the last emitted [CredentialResult].
     */
    fun clearLastResult() {
        _lastResult.value = null
    }

    private fun encodeBase64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    companion object {
        private const val DEFAULT_CHALLENGE_BYTES = 32
        private const val DEFAULT_TIMEOUT_MS = 60_000L
        private const val COSE_ALG_ES256 = -7
        private const val COSE_ALG_RS256 = -257
    }
}
