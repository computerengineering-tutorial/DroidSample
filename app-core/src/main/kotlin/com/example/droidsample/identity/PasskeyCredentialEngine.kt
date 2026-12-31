package com.example.droidsample.identity

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.util.Base64
import androidx.annotation.RequiresApi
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
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import kotlin.coroutines.resume

/**
 * Wraps [CredentialManager] to perform FIDO2/WebAuthn passkey registration,
 * passkey authentication, and saved password sign-in.
 */
class PasskeyCredentialEngine(
    context: Context
) {
    private val appContext: Context = context.applicationContext
    private val credentialManager: CredentialManager =
        CredentialManager.create(appContext)

    private val secureRandom = SecureRandom()

    private val _lastResult = MutableStateFlow<CredentialResult?>(null)
    val lastResult: StateFlow<CredentialResult?> = _lastResult.asStateFlow()

    private val _platformPrepReport = MutableStateFlow<PlatformCredentialPrepReport?>(null)
    /** Latest pre-flight report from platform `android.credentials.CredentialManager.prepareGetCredential`. */
    val platformPrepReport: StateFlow<PlatformCredentialPrepReport?> = _platformPrepReport.asStateFlow()

    private var pendingPlatformHandle: Any? = null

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
     * Returns `true` if the device supports platform `android.credentials.CredentialManager` (API 34+).
     */
    fun isPlatformCredentialApiSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /**
     * Checks whether [componentName] is enabled by the user as a Credential Provider Service (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun isPlatformProviderEnabled(componentName: ComponentName): Boolean {
        val manager = appContext.getSystemService(android.credentials.CredentialManager::class.java)
            ?: return false
        return runCatching { manager.isEnabledCredentialProviderService(componentName) }.getOrDefault(false)
    }

    /**
     * Executes platform `android.credentials.CredentialManager.prepareGetCredential` (API 34+)
     * to pre-flight passkey and password availability without showing UI.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    suspend fun preparePlatformGetCredential(
        rpId: String,
        origin: String? = null,
        allowedProvider: ComponentName? = null,
    ): PlatformCredentialPrepReport {
        val manager = appContext.getSystemService(android.credentials.CredentialManager::class.java)
        if (manager == null) {
            val report = PlatformCredentialPrepReport(
                isApiSupported = false,
                hasPendingHandle = false,
                hasAuthenticationResults = false,
                hasRemoteResults = false,
                hasPasskeyResults = false,
                hasPasswordResults = false,
                summary = "Platform CredentialManager service unavailable",
            )
            _platformPrepReport.value = report
            return report
        }

        val request = buildPlatformGetRequest(
            rpId = rpId,
            origin = origin,
            allowedProvider = allowedProvider,
        )
        val report = suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            manager.prepareGetCredential(
                request,
                signal,
                appContext.mainExecutor,
                object : OutcomeReceiver<android.credentials.PrepareGetCredentialResponse, android.credentials.GetCredentialException> {
                    override fun onResult(response: android.credentials.PrepareGetCredentialResponse) {
                        val handle = response.pendingGetCredentialHandle
                        pendingPlatformHandle = handle
                        val hasAuth = response.hasAuthenticationResults()
                        val hasRemote = response.hasRemoteResults()
                        val hasPasskey = response.hasCredentialResults(TYPE_PUBLIC_KEY_CREDENTIAL)
                        val hasPassword = response.hasCredentialResults(
                            android.credentials.Credential.TYPE_PASSWORD_CREDENTIAL
                        )
                        cont.resume(
                            PlatformCredentialPrepReport(
                                isApiSupported = true,
                                hasPendingHandle = true,
                                hasAuthenticationResults = hasAuth,
                                hasRemoteResults = hasRemote,
                                hasPasskeyResults = hasPasskey,
                                hasPasswordResults = hasPassword,
                                summary = "Prepared: passkey=$hasPasskey, password=$hasPassword, auth=$hasAuth, remote=$hasRemote",
                            )
                        )
                    }

                    override fun onError(error: android.credentials.GetCredentialException) {
                        pendingPlatformHandle = null
                        cont.resume(
                            PlatformCredentialPrepReport(
                                isApiSupported = true,
                                hasPendingHandle = false,
                                hasAuthenticationResults = false,
                                hasRemoteResults = false,
                                hasPasskeyResults = false,
                                hasPasswordResults = false,
                                summary = "${error.type}: ${error.message}",
                            )
                        )
                    }
                },
            )
        }
        _platformPrepReport.value = report
        return report
    }

    /**
     * Completes a previously prepared platform `getCredential` flow using the cached
     * [android.credentials.PrepareGetCredentialResponse.PendingGetCredentialHandle] (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    suspend fun executePendingPlatformGetCredential(activityContext: Context): CredentialResult {
        val manager = appContext.getSystemService(android.credentials.CredentialManager::class.java)
            ?: return CredentialResult.Error("Platform CredentialManager unavailable").also { _lastResult.value = it }
        val handle = pendingPlatformHandle as? android.credentials.PrepareGetCredentialResponse.PendingGetCredentialHandle
            ?: return CredentialResult.Error("No PendingGetCredentialHandle available. Run Prepare first.").also { _lastResult.value = it }

        val result = suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            manager.getCredential(
                activityContext,
                handle,
                signal,
                appContext.mainExecutor,
                platformGetOutcomeReceiver(cont),
            )
        }
        _lastResult.value = result
        return result
    }

    /**
     * Runs platform `android.credentials.CredentialManager.createCredential` (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    suspend fun createPlatformCredential(
        activityContext: Context,
        rpId: String,
        rpName: String,
        userId: String,
        username: String,
        origin: String? = null,
    ): CredentialResult {
        val manager = appContext.getSystemService(android.credentials.CredentialManager::class.java)
            ?: return CredentialResult.Error("Platform CredentialManager unavailable").also { _lastResult.value = it }

        val regJson = buildRegistrationRequestJson(
            rpId = rpId,
            rpName = rpName,
            userId = userId,
            username = username,
        )
        val data = Bundle().apply {
            putString(KEY_REQUEST_JSON, regJson)
        }
        val builder = android.credentials.CreateCredentialRequest.Builder(
            TYPE_PUBLIC_KEY_CREDENTIAL,
            data,
            Bundle(data),
        )
            .setAlwaysSendAppInfoToProvider(true)
            .setIsSystemProviderRequired(false)
        if (!origin.isNullOrBlank()) {
            builder.setOrigin(origin)
        }
        val request = builder.build()

        val result = suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            manager.createCredential(
                activityContext,
                request,
                signal,
                appContext.mainExecutor,
                object : OutcomeReceiver<android.credentials.CreateCredentialResponse, android.credentials.CreateCredentialException> {
                    override fun onResult(response: android.credentials.CreateCredentialResponse) {
                        val json = response.data.getString(KEY_REGISTRATION_RESPONSE_JSON)
                            ?: response.data.toString()
                        cont.resume(CredentialResult.PasskeyCreated(registrationResponseJson = json))
                    }

                    override fun onError(error: android.credentials.CreateCredentialException) {
                        if (error.type == android.credentials.CreateCredentialException.TYPE_USER_CANCELED) {
                            cont.resume(CredentialResult.Cancelled(error.message))
                        } else {
                            cont.resume(CredentialResult.Error(error.message ?: "Platform create failed", error.type, error))
                        }
                    }
                },
            )
        }
        _lastResult.value = result
        return result
    }

    /**
     * Runs platform `android.credentials.CredentialManager.getCredential` (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    suspend fun getPlatformCredential(
        activityContext: Context,
        rpId: String,
        origin: String? = null,
        allowedProvider: ComponentName? = null,
    ): CredentialResult {
        val manager = appContext.getSystemService(android.credentials.CredentialManager::class.java)
            ?: return CredentialResult.Error("Platform CredentialManager unavailable").also { _lastResult.value = it }
        val request = buildPlatformGetRequest(rpId = rpId, origin = origin, allowedProvider = allowedProvider)
        val result = suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            manager.getCredential(
                activityContext,
                request,
                signal,
                appContext.mainExecutor,
                platformGetOutcomeReceiver(cont),
            )
        }
        _lastResult.value = result
        return result
    }

    /**
     * Clears cached platform credential provider state via `clearCredentialState` (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    suspend fun clearPlatformCredentialState(): Boolean {
        val manager = appContext.getSystemService(android.credentials.CredentialManager::class.java)
            ?: return false
        pendingPlatformHandle = null
        val request = android.credentials.ClearCredentialStateRequest(Bundle())
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            manager.clearCredentialState(
                request,
                signal,
                appContext.mainExecutor,
                object : OutcomeReceiver<Void?, android.credentials.ClearCredentialStateException> {
                    override fun onResult(result: Void?) {
                        cont.resume(true)
                    }

                    override fun onError(error: android.credentials.ClearCredentialStateException) {
                        cont.resume(false)
                    }
                },
            )
        }
    }

    /**
     * Registers or unregisters a sample [android.credentials.CredentialDescription] (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun togglePlatformCredentialDescription(register: Boolean): Boolean {
        val manager = appContext.getSystemService(android.credentials.CredentialManager::class.java)
            ?: return false
        @Suppress("DEPRECATION")
        val slice = android.app.slice.Slice.Builder(
            android.net.Uri.parse("content://${appContext.packageName}/credential/demo"),
            null,
        ).addText("DroidSample Demo Passkey", null, listOf("title")).build()
        val entry = android.service.credentials.CredentialEntry(
            "demo-opt",
            TYPE_PUBLIC_KEY_CREDENTIAL,
            slice,
        )
        val description = android.credentials.CredentialDescription(
            TYPE_PUBLIC_KEY_CREDENTIAL,
            setOf("rpId", "userVerification"),
            listOf(entry),
        )
        return runCatching {
            if (register) {
                manager.registerCredentialDescription(
                    android.credentials.RegisterCredentialDescriptionRequest(description)
                )
            } else {
                manager.unregisterCredentialDescription(
                    android.credentials.UnregisterCredentialDescriptionRequest(description)
                )
            }
            true
        }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun buildPlatformGetRequest(
        rpId: String,
        origin: String?,
        allowedProvider: ComponentName?,
    ): android.credentials.GetCredentialRequest {
        val authJson = buildAuthenticationRequestJson(rpId = rpId)
        val passkeyBundle = Bundle().apply { putString(KEY_REQUEST_JSON, authJson) }
        val passkeyOptBuilder = android.credentials.CredentialOption.Builder(
            TYPE_PUBLIC_KEY_CREDENTIAL,
            passkeyBundle,
            Bundle(passkeyBundle),
        ).setIsSystemProviderRequired(false)
        if (allowedProvider != null) {
            passkeyOptBuilder.addAllowedProvider(allowedProvider)
        } else {
            passkeyOptBuilder.setAllowedProviders(emptySet())
        }

        val passwordOpt = android.credentials.CredentialOption.Builder(
            android.credentials.Credential.TYPE_PASSWORD_CREDENTIAL,
            Bundle(),
            Bundle(),
        ).build()

        val reqBuilder = android.credentials.GetCredentialRequest.Builder(Bundle())
            .addCredentialOption(passkeyOptBuilder.build())
            .setCredentialOptions(listOf(passkeyOptBuilder.build(), passwordOpt))
            .setAlwaysSendAppInfoToProvider(true)
        if (!origin.isNullOrBlank()) {
            reqBuilder.setOrigin(origin)
        }
        return reqBuilder.build()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun platformGetOutcomeReceiver(
        cont: kotlin.coroutines.Continuation<CredentialResult>,
    ) = object : OutcomeReceiver<android.credentials.GetCredentialResponse, android.credentials.GetCredentialException> {
        override fun onResult(response: android.credentials.GetCredentialResponse) {
            val cred: android.credentials.Credential = response.credential
            val mapped = when (cred.type) {
                android.credentials.Credential.TYPE_PASSWORD_CREDENTIAL -> CredentialResult.PasswordSignedIn(
                    username = cred.data.getString("android.credentials.TYPE_PASSWORD_CREDENTIAL.ID")
                        ?: cred.data.getString("id") ?: "unknown",
                    password = cred.data.getString("android.credentials.TYPE_PASSWORD_CREDENTIAL.PASSWORD")
                        ?: cred.data.getString("password") ?: "",
                )
                TYPE_PUBLIC_KEY_CREDENTIAL -> CredentialResult.PasskeySignedIn(
                    authenticationResponseJson = cred.data.getString(KEY_AUTH_RESPONSE_JSON)
                        ?: cred.data.toString(),
                )
                else -> CredentialResult.Error("Platform credential type: ${cred.type}", cred.type)
            }
            cont.resume(mapped)
        }

        override fun onError(error: android.credentials.GetCredentialException) {
            if (error.type == android.credentials.GetCredentialException.TYPE_USER_CANCELED) {
                cont.resume(CredentialResult.Cancelled(error.message))
            } else {
                cont.resume(CredentialResult.Error(error.message ?: "Platform get failed", error.type, error))
            }
        }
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
        private const val TYPE_PUBLIC_KEY_CREDENTIAL = "androidx.credentials.TYPE_PUBLIC_KEY_CREDENTIAL"
        private const val KEY_REQUEST_JSON = "androidx.credentials.BUNDLE_KEY_REQUEST_JSON"
        private const val KEY_REGISTRATION_RESPONSE_JSON = "androidx.credentials.BUNDLE_KEY_REGISTRATION_RESPONSE_JSON"
        private const val KEY_AUTH_RESPONSE_JSON = "androidx.credentials.BUNDLE_KEY_AUTHENTICATION_RESPONSE_JSON"
    }
}
