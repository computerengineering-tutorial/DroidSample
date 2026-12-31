package com.example.droidsample.security

import android.app.Activity
import android.content.Context
import android.crypto.hpke.HpkeSpi
import android.crypto.hpke.XdhKeySpec
import android.devicelock.DeviceId
import android.devicelock.DeviceLockManager
import android.net.Uri
import android.os.Build
import android.os.OutcomeReceiver
import android.security.AppUriAuthenticationPolicy
import android.security.AttestedKeyPair
import android.security.ConfirmationCallback
import android.security.ConfirmationPrompt
import android.security.FileIntegrityManager
import android.security.KeyChain
import android.security.KeyChainAliasCallback
import android.security.KeyChainException
import android.security.KeyStoreException
import android.security.NetworkSecurityPolicy
import android.security.advancedprotection.AdvancedProtectionManager
import android.security.identity.AccessControlProfile
import android.security.identity.AccessControlProfileId
import android.security.identity.CredentialDataRequest
import android.security.identity.IdentityCredential
import android.security.identity.IdentityCredentialStore
import android.security.keystore.BackendBusyException
import android.security.keystore.KeyExpiredException
import android.security.keystore.KeyNotYetValidException
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import android.security.keystore.KeyStoreManager
import android.security.keystore.WrappedKeyEntry
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Provider
import java.security.Security
import java.security.UnrecoverableKeyException
import java.security.cert.Certificate
import java.security.cert.X509Certificate
import java.security.spec.MGF1ParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import kotlin.coroutines.resume

/**
 * Platform security lab covering Android 9–16 (API 28–36) security APIs:
 * `AdvancedProtectionManager` (API 36), `DeviceLockManager` (API 34+),
 * `ConfirmationPrompt` (API 28+), `AttestedKeyPair` (API 28+),
 * `FileIntegrityManager` (API 30+), `IdentityCredentialStore` (API 30+),
 * and `HpkeSpi` / `XdhKeySpec` (API 35+).
 */
class PlatformSecurityLab(
    private val context: Context,
) {
    /**
     * Returns `true` if `AdvancedProtectionManager` is available (Android 16 / API 36+).
     */
    fun isAdvancedProtectionSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
            context.getSystemService(Context.ADVANCED_PROTECTION_SERVICE) != null
    }

    /**
     * Reads whether Advanced Protection Mode is currently enabled (API 36+).
     */
    fun isAdvancedProtectionEnabled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        return isAdvancedProtectionEnabledApi36()
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun isAdvancedProtectionEnabledApi36(): Boolean {
        val manager = context.getSystemService(AdvancedProtectionManager::class.java) ?: return false
        return runCatching { manager.isAdvancedProtectionEnabled }.getOrDefault(false)
    }

    /**
     * Observes `AdvancedProtectionManager.Callback` state changes (API 36+).
     */
    fun observeAdvancedProtection(): Flow<Boolean> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val manager = context.getSystemService(AdvancedProtectionManager::class.java)
        if (manager == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val executor = ContextCompat.getMainExecutor(context)
        val callback = AdvancedProtectionManager.Callback { enabled ->
            trySend(enabled)
        }
        runCatching {
            trySend(manager.isAdvancedProtectionEnabled)
            manager.registerAdvancedProtectionCallback(executor, callback)
        }.onFailure {
            trySend(false)
        }
        awaitClose {
            runCatching { manager.unregisterAdvancedProtectionCallback(callback) }
        }
    }

    /**
     * Queries `DeviceLockManager` (API 34+) for lock state, `DeviceId`, and kiosk apps.
     */
    suspend fun queryDeviceLockState(): DeviceLockStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return DeviceLockStatus(
                isSupported = false,
                isLocked = null,
                deviceId = null,
                deviceIdType = null,
                kioskAppsSummary = "Requires Android 14 (API 34+)",
            )
        }
        return queryDeviceLockStateApi34()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun queryDeviceLockStateApi34(): DeviceLockStatus {
        val manager = context.getSystemService(DeviceLockManager::class.java)
            ?: return DeviceLockStatus(
                isSupported = false,
                isLocked = null,
                deviceId = null,
                deviceIdType = null,
                kioskAppsSummary = "DeviceLockManager service unavailable",
            )
        val executor = ContextCompat.getMainExecutor(context)

        val lockedResult = suspendCancellableCoroutine<Result<Boolean>> { cont ->
            manager.isDeviceLocked(
                executor,
                object : OutcomeReceiver<Boolean, Exception> {
                    override fun onResult(result: Boolean) {
                        if (cont.isActive) cont.resume(Result.success(result))
                    }

                    override fun onError(error: Exception) {
                        if (cont.isActive) cont.resume(Result.failure(error))
                    }
                },
            )
        }

        val deviceIdResult = suspendCancellableCoroutine<Result<DeviceId>> { cont ->
            manager.getDeviceId(
                executor,
                object : OutcomeReceiver<DeviceId, Exception> {
                    override fun onResult(result: DeviceId) {
                        if (cont.isActive) cont.resume(Result.success(result))
                    }

                    override fun onError(error: Exception) {
                        if (cont.isActive) cont.resume(Result.failure(error))
                    }
                },
            )
        }

        val kioskResult = suspendCancellableCoroutine<Result<Map<Int, String>>> { cont ->
            manager.getKioskApps(
                executor,
                object : OutcomeReceiver<Map<Int, String>, Exception> {
                    override fun onResult(result: Map<Int, String>) {
                        if (cont.isActive) cont.resume(Result.success(result))
                    }

                    override fun onError(error: Exception) {
                        if (cont.isActive) cont.resume(Result.failure(error))
                    }
                },
            )
        }

        val deviceIdObj = deviceIdResult.getOrNull()
        val idType = deviceIdObj?.let {
            when (it.type) {
                DeviceId.DEVICE_ID_TYPE_IMEI -> "IMEI"
                DeviceId.DEVICE_ID_TYPE_MEID -> "MEID"
                else -> "TYPE_${it.type}"
            }
        }
        val kioskMap = kioskResult.getOrNull()
        val kioskSummary = if (kioskMap != null) {
            val financingPkg = kioskMap[DeviceLockManager.DEVICE_LOCK_ROLE_FINANCING]
            if (kioskMap.isEmpty()) "None" else "Financing=${financingPkg ?: "none"} (${kioskMap.size} total)"
        } else {
            kioskResult.exceptionOrNull()?.message ?: "Unavailable"
        }

        val firstError = lockedResult.exceptionOrNull()?.message
            ?: deviceIdResult.exceptionOrNull()?.message

        return DeviceLockStatus(
            isSupported = true,
            isLocked = lockedResult.getOrNull(),
            deviceId = deviceIdObj?.id,
            deviceIdType = idType,
            kioskAppsSummary = kioskSummary,
            error = firstError,
        )
    }

    /**
     * Attempts to invoke `DeviceLockManager.lockDevice` or `unlockDevice` (API 34+).
     * Requires Device Lock controller privileges; returns the platform result or error message.
     */
    suspend fun attemptDeviceLockAction(lock: Boolean): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(IllegalStateException("Requires Android 14 (API 34+)"))
        }
        return attemptDeviceLockActionApi34(lock)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun attemptDeviceLockActionApi34(lock: Boolean): Result<String> {
        val manager = context.getSystemService(DeviceLockManager::class.java)
            ?: return Result.failure(IllegalStateException("DeviceLockManager unavailable"))
        val executor = ContextCompat.getMainExecutor(context)
        return suspendCancellableCoroutine { cont ->
            val receiver = object : OutcomeReceiver<Void, Exception> {
                override fun onResult(result: Void?) {
                    if (cont.isActive) cont.resume(Result.success(if (lock) "Locked" else "Unlocked"))
                }

                override fun onError(error: Exception) {
                    if (cont.isActive) cont.resume(Result.failure(error))
                }
            }
            if (lock) {
                manager.lockDevice(executor, receiver)
            } else {
                manager.unlockDevice(executor, receiver)
            }
        }
    }

    /**
     * Returns `true` if Protected Confirmation (`ConfirmationPrompt`) is supported on this device (API 28+).
     */
    fun isConfirmationSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            ConfirmationPrompt.isSupported(context)
    }

    /**
     * Presents a hardware-protected `ConfirmationPrompt` (API 28+) and streams [ConfirmationOutcome].
     */
    fun presentConfirmationPrompt(
        promptText: String,
        extraData: ByteArray,
    ): Flow<ConfirmationOutcome> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            trySend(ConfirmationOutcome.Error("ConfirmationPrompt requires API 28+"))
            close()
            return@callbackFlow
        }
        if (!ConfirmationPrompt.isSupported(context)) {
            trySend(ConfirmationOutcome.Error("Protected Confirmation is not supported on this device"))
            close()
            return@callbackFlow
        }

        val executor = ContextCompat.getMainExecutor(context)
        val callback = object : ConfirmationCallback() {
            override fun onConfirmed(dataThatWasConfirmed: ByteArray) {
                trySend(ConfirmationOutcome.Confirmed(dataThatWasConfirmed))
                close()
            }

            override fun onDismissed() {
                trySend(ConfirmationOutcome.Dismissed)
                close()
            }

            override fun onCanceled() {
                trySend(ConfirmationOutcome.Canceled)
                close()
            }

            override fun onError(e: Throwable) {
                trySend(ConfirmationOutcome.Error(e.message ?: e::class.java.simpleName))
                close()
            }
        }

        var prompt: ConfirmationPrompt? = null
        runCatching {
            prompt = ConfirmationPrompt.Builder(context)
                .setPromptText(promptText)
                .setExtraData(extraData)
                .build()
            prompt?.presentPrompt(executor, callback)
        }.onFailure { err ->
            trySend(ConfirmationOutcome.Error(err.message ?: "Failed to present ConfirmationPrompt"))
            close()
        }

        awaitClose {
            runCatching { prompt?.cancelPrompt() }
        }
    }

    /**
     * Wraps a [KeyPair] and its attestation [Certificate] chain in an `AttestedKeyPair` (API 28+).
     */
    fun buildAttestedKeyPairSummary(
        alias: String,
        keyPair: KeyPair,
        chain: List<Certificate>,
    ): Result<AttestedKeyPairSummary> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(IllegalStateException("AttestedKeyPair requires API 28+"))
        }
        return runCatching {
            val attested = AttestedKeyPair(keyPair, chain)
            val record = attested.attestationRecord
            val leaf = record.firstOrNull() as? X509Certificate
            AttestedKeyPairSummary(
                alias = alias,
                publicKeyAlgorithm = attested.keyPair?.public?.algorithm ?: "Unknown",
                attestationChainSize = record.size,
                leafSubject = leaf?.subjectX500Principal?.name ?: "None",
            )
        }
    }

    /**
     * Inspects `FileIntegrityManager` (API 30+) for APK verity and certificate trust.
     */
    fun inspectFileIntegrity(sampleCert: X509Certificate? = null): FileIntegrityStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return FileIntegrityStatus(
                isSupported = false,
                apkVeritySupported = false,
                sampleCertTrusted = null,
                note = "FileIntegrityManager requires API 30+",
            )
        }
        return inspectFileIntegrityApi30(sampleCert)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun inspectFileIntegrityApi30(sampleCert: X509Certificate?): FileIntegrityStatus {
        val manager = context.getSystemService(FileIntegrityManager::class.java)
            ?: return FileIntegrityStatus(
                isSupported = false,
                apkVeritySupported = false,
                sampleCertTrusted = null,
                note = "FileIntegrityManager service unavailable",
            )
        @Suppress("DEPRECATION")
        val verity = runCatching { manager.isApkVeritySupported }.getOrDefault(false)
        @Suppress("DEPRECATION")
        val trusted = sampleCert?.let { cert ->
            runCatching { manager.isAppSourceCertificateTrusted(cert) }.getOrNull()
        }
        return FileIntegrityStatus(
            isSupported = true,
            apkVeritySupported = verity,
            sampleCertTrusted = trusted,
            note = if (sampleCert == null) "Select a key with X.509 cert to test trust" else "Evaluated against FileIntegrityManager",
        )
    }

    /**
     * Inspects `IdentityCredentialStore` (API 30+) and builds sample
     * `AccessControlProfile.Builder` and `CredentialDataRequest.Builder` objects.
     */
    fun inspectIdentityCredentialStore(sampleCert: X509Certificate? = null): IdentityStoreStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return IdentityStoreStatus(
                isSupported = false,
                defaultStoreAvailable = false,
                directAccessStoreAvailable = false,
                supportedDocTypes = emptyList(),
                sampleProfileUserAuthRequired = false,
                sampleRequestEntriesCount = 0,
                note = "IdentityCredentialStore requires API 30+",
            )
        }
        return inspectIdentityCredentialStoreApi30(sampleCert)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun inspectIdentityCredentialStoreApi30(sampleCert: X509Certificate?): IdentityStoreStatus {
        val defaultStore = runCatching { IdentityCredentialStore.getInstance(context) }.getOrNull()
        val directStore = runCatching { IdentityCredentialStore.getDirectAccessInstance(context) }.getOrNull()
        val docTypes = runCatching {
            defaultStore?.supportedDocTypes?.toList() ?: emptyList()
        }.getOrDefault(emptyList())

        val profileBuilder = AccessControlProfile.Builder(AccessControlProfileId(0))
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationTimeout(0L)
        if (sampleCert != null) {
            profileBuilder.setReaderCertificate(sampleCert)
        }
        profileBuilder.build()

        val entries = mapOf("org.iso.18013.5.1" to listOf("given_name", "family_name"))
        val request = CredentialDataRequest.Builder()
            .setDeviceSignedEntriesToRequest(entries)
            .setIssuerSignedEntriesToRequest(entries)
            .setRequestMessage(byteArrayOf(0x01, 0x02))
            .setReaderSignature(byteArrayOf(0x03, 0x04))
            .setAllowUsingExhaustedKeys(false)
            .setAllowUsingExpiredKeys(false)
            .setIncrementUseCount(true)
            .build()

        return IdentityStoreStatus(
            isSupported = true,
            defaultStoreAvailable = defaultStore != null,
            directAccessStoreAvailable = directStore != null,
            supportedDocTypes = docTypes,
            sampleProfileUserAuthRequired = true,
            sampleRequestEntriesCount = request.deviceSignedEntriesToRequest.size,
            note = "Ciphersuite=${IdentityCredentialStore.CIPHERSUITE_ECDHE_HKDF_ECDSA_WITH_AES_256_GCM_SHA256}",
        )
    }

    /**
     * Exercises `IdentityCredentialStore.createCredential`, `getCredentialByName`,
     * `createPresentationSession`, and `deleteCredentialByName` (API 30+).
     */
    fun probeIdentityCredentialLifecycle(
        credentialName: String = "droidsample_mdoc_probe",
        docType: String = "org.iso.18013.5.1.mDL",
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(IllegalStateException("IdentityCredentialStore requires API 30+"))
        }
        return runCatching {
            val store = IdentityCredentialStore.getInstance(context)
                ?: throw IllegalStateException("Default IdentityCredentialStore is null on this device")
            val cipherSuite = IdentityCredentialStore.CIPHERSUITE_ECDHE_HKDF_ECDSA_WITH_AES_256_GCM_SHA256
            val session = runCatching { store.createPresentationSession(cipherSuite) }.getOrNull()
            val existing = store.getCredentialByName(credentialName, cipherSuite)
            if (existing != null) {
                deleteCredentialCompat(store, credentialName, existing)
                return@runCatching "Found existing credential '$credentialName' and deleted it (session=${session != null})"
            }
            store.createCredential(credentialName, docType)
            val created = runCatching { store.getCredentialByName(credentialName, cipherSuite) }.getOrNull()
            deleteCredentialCompat(store, credentialName, created)
            "Created & cleaned up '$credentialName' ($docType, session=${session != null})"
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun deleteCredentialCompat(
        store: IdentityCredentialStore,
        credentialName: String,
        credential: IdentityCredential?,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && credential != null) {
            credential.delete(byteArrayOf())
        } else {
            @Suppress("DEPRECATION")
            store.deleteCredentialByName(credentialName)
        }
    }

    /**
     * Probes Android 15 (API 35+) `XdhKeySpec` and `HpkeSpi` provider availability.
     */
    fun probeHpkeAndXdh(): HpkeProbeResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return HpkeProbeResult(
                isSupported = false,
                xdhFormat = null,
                xdhKeyLengthBytes = 0,
                hpkeSpiProviders = emptyList(),
                note = "HpkeSpi and XdhKeySpec require Android 15 (API 35+)",
            )
        }
        return probeHpkeAndXdhApi35()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun probeHpkeAndXdhApi35(): HpkeProbeResult {
        val sampleKeyBytes = ByteArray(32) { idx -> (idx + 1).toByte() }
        val xdhSpec = XdhKeySpec(sampleKeyBytes)
        val hpkeClass = HpkeSpi::class.java
        val providers = Security.getProviders()
            .filter { provider ->
                provider.services.any { service ->
                    service.algorithm.contains("HPKE", ignoreCase = true) ||
                        service.algorithm.contains("X25519", ignoreCase = true)
                }
            }
            .map { "${it.name} (${it.version})" }

        return HpkeProbeResult(
            isSupported = true,
            xdhFormat = xdhSpec.format,
            xdhKeyLengthBytes = xdhSpec.key.size,
            hpkeSpiProviders = providers,
            note = "${hpkeClass.simpleName} interface loaded; ${providers.size} matching JCA provider(s)",
        )
    }

    /**
     * Executes an end-to-end RFC 9180 HPKE sender/recipient seal/open/export round-trip
     * using `HpkeSpi` and `XdhKeySpec` (API 35+).
     */
    fun runHpkeRoundTrip(
        plaintext: String,
        infoText: String,
        aadText: String,
        useSeededInit: Boolean,
    ): HpkeRoundTripResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return HpkeRoundTripResult(
                isSupported = false,
                usedSeededInit = useSeededInit,
                suiteName = "DHKEM_X25519_HKDF_SHA256/HKDF_SHA256/AES_128_GCM",
                providerName = "N/A",
                xdhPublicKeyBytes = 0,
                encapsulatedHex = "",
                ciphertextHex = "",
                decryptedPlaintext = "",
                exportedSecretHex = "",
                roundTripVerified = false,
                exportMatchVerified = false,
                statusNote = "HPKE round-trip requires Android 15 (API 35+)",
            )
        }
        return runHpkeRoundTripApi35(plaintext, infoText, aadText, useSeededInit)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun runHpkeRoundTripApi35(
        plaintext: String,
        infoText: String,
        aadText: String,
        useSeededInit: Boolean,
    ): HpkeRoundTripResult {
        val suite = "DHKEM_X25519_HKDF_SHA256/HKDF_SHA256/AES_128_GCM"
        val matchingService: Provider.Service? = Security.getProviders()
            .asSequence()
            .flatMap { it.services.asSequence() }
            .firstOrNull { svc ->
                svc.algorithm.contains("DHKEM_X25519", ignoreCase = true) ||
                    svc.type.contains("Hpke", ignoreCase = true)
            }

        if (matchingService == null) {
            return HpkeRoundTripResult(
                isSupported = true,
                usedSeededInit = useSeededInit,
                suiteName = suite,
                providerName = "None found",
                xdhPublicKeyBytes = 0,
                encapsulatedHex = "",
                ciphertextHex = "",
                decryptedPlaintext = "",
                exportedSecretHex = "",
                roundTripVerified = false,
                exportMatchVerified = false,
                statusNote = "No JCA Provider.Service exposing HpkeSpi was registered on this device",
            )
        }

        return try {
            val senderSpi = matchingService.newInstance(null) as? HpkeSpi
            val recipientSpi = matchingService.newInstance(null) as? HpkeSpi
            if (senderSpi == null || recipientSpi == null) {
                return HpkeRoundTripResult(
                    isSupported = true,
                    usedSeededInit = useSeededInit,
                    suiteName = matchingService.algorithm,
                    providerName = matchingService.provider.name,
                    xdhPublicKeyBytes = 0,
                    encapsulatedHex = "",
                    ciphertextHex = "",
                    decryptedPlaintext = "",
                    exportedSecretHex = "",
                    roundTripVerified = false,
                    exportMatchVerified = false,
                    statusNote = "Service ${matchingService.algorithm} did not instantiate an HpkeSpi",
                )
            }

            val kpg = runCatching { KeyPairGenerator.getInstance("XDH") }
                .getOrElse { KeyPairGenerator.getInstance("X25519") }
            val recipientPair = kpg.generateKeyPair()
            val xdhSpec = XdhKeySpec(recipientPair.public.encoded)
            val keyFactory = runCatching { KeyFactory.getInstance("XDH") }
                .getOrElse { KeyFactory.getInstance("X25519") }
            val xdhPublicKey = runCatching { keyFactory.generatePublic(xdhSpec) }
                .getOrDefault(recipientPair.public)

            val infoBytes = infoText.toByteArray(Charsets.UTF_8)
            val aadBytes = aadText.toByteArray(Charsets.UTF_8)
            val plaintextBytes = plaintext.toByteArray(Charsets.UTF_8)
            val exporterCtx = "droidsample-hpke-export".toByteArray(Charsets.UTF_8)

            if (useSeededInit) {
                val seed = ByteArray(32) { idx -> (idx + 7).toByte() }
                senderSpi.engineInitSenderWithSeed(xdhPublicKey, infoBytes, null, null, null, seed)
            } else {
                senderSpi.engineInitSender(xdhPublicKey, infoBytes, null, null, null)
            }

            val encapsulated = senderSpi.getEncapsulated()
            val ciphertext = senderSpi.engineSeal(plaintextBytes, aadBytes)
            recipientSpi.engineInitRecipient(encapsulated, recipientPair.private, infoBytes, null, null, null)
            val decrypted = recipientSpi.engineOpen(ciphertext, aadBytes)
            val senderExport = senderSpi.engineExport(32, exporterCtx)
            val recipientExport = recipientSpi.engineExport(32, exporterCtx)

            val decryptedString = decrypted.toString(Charsets.UTF_8)
            val roundTripOk = decrypted.contentEquals(plaintextBytes)
            val exportOk = senderExport.contentEquals(recipientExport)

            HpkeRoundTripResult(
                isSupported = true,
                usedSeededInit = useSeededInit,
                suiteName = matchingService.algorithm,
                providerName = "${matchingService.provider.name} (${matchingService.type})",
                xdhPublicKeyBytes = xdhSpec.key.size,
                encapsulatedHex = encapsulated.toHexPreview(),
                ciphertextHex = ciphertext.toHexPreview(),
                decryptedPlaintext = decryptedString,
                exportedSecretHex = senderExport.toHexPreview(),
                roundTripVerified = roundTripOk,
                exportMatchVerified = exportOk,
                statusNote = if (roundTripOk && exportOk) {
                    "RFC 9180 HPKE seal/open/export verified (${ciphertext.size}B ciphertext)"
                } else {
                    "HPKE completed with verification mismatch"
                },
            )
        } catch (e: GeneralSecurityException) {
            HpkeRoundTripResult(
                isSupported = true,
                usedSeededInit = useSeededInit,
                suiteName = matchingService.algorithm,
                providerName = matchingService.provider.name,
                xdhPublicKeyBytes = 0,
                encapsulatedHex = "",
                ciphertextHex = "",
                decryptedPlaintext = "",
                exportedSecretHex = "",
                roundTripVerified = false,
                exportMatchVerified = false,
                statusNote = "HPKE error: ${e.javaClass.simpleName}: ${e.message}",
            )
        } catch (e: Exception) {
            HpkeRoundTripResult(
                isSupported = true,
                usedSeededInit = useSeededInit,
                suiteName = matchingService.algorithm,
                providerName = matchingService.provider.name,
                xdhPublicKeyBytes = 0,
                encapsulatedHex = "",
                ciphertextHex = "",
                decryptedPlaintext = "",
                exportedSecretHex = "",
                roundTripVerified = false,
                exportMatchVerified = false,
                statusNote = "HPKE failed: ${e.javaClass.simpleName}: ${e.message}",
            )
        }
    }

    /**
     * Inspects `NetworkSecurityPolicy` (cleartext & API 36+ Certificate Transparency) and
     * `KeyChain` algorithm / credential management capabilities.
     */
    fun inspectNetworkAndKeyChainPolicy(
        hostname: String,
        algorithm: String = "RSA",
    ): NetworkAndKeyChainStatus {
        val cleanHost = hostname.trim().ifEmpty { "example.com" }
        val cleanAlg = algorithm.trim().ifEmpty { "RSA" }
        val nsp = NetworkSecurityPolicy.getInstance()
        val globalCleartext = nsp.isCleartextTrafficPermitted
        val hostCleartext = nsp.isCleartextTrafficPermitted(cleanHost)
        val ctRequired = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            nsp.isCertificateTransparencyVerificationRequired(cleanHost)
        } else {
            false
        }

        val algSupported = KeyChain.isKeyAlgorithmSupported(cleanAlg)
        @Suppress("DEPRECATION")
        val boundAlg = KeyChain.isBoundKeyAlgorithm(cleanAlg)
        val installIntent = KeyChain.createInstallIntent()

        var isCredApp = false
        var hasCredPolicy = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isCredApp = KeyChain.isCredentialManagementApp(context)
            hasCredPolicy = runCatching {
                KeyChain.getCredentialManagementAppPolicy(context)
            }.isSuccess
        }

        return NetworkAndKeyChainStatus(
            hostname = cleanHost,
            globalCleartextPermitted = globalCleartext,
            hostCleartextPermitted = hostCleartext,
            certTransparencyRequired = ctRequired,
            algorithmChecked = cleanAlg,
            keyAlgorithmSupported = algSupported,
            boundKeyAlgorithm = boundAlg,
            isCredentialManagementApp = isCredApp,
            hasCredentialManagementPolicy = hasCredPolicy,
            installIntentAction = installIntent.action ?: "N/A",
            note = "Inspected NetworkSecurityPolicy for '$cleanHost' & KeyChain '$cleanAlg'",
        )
    }

    /**
     * Builds an `AppUriAuthenticationPolicy` (API 31+) and inspects the resulting
     * `KeyChain.createManageCredentialsIntent` action.
     */
    fun buildAppUriAuthPolicyPreview(
        packageName: String,
        uriString: String,
        alias: String,
    ): AppUriAuthPolicyPreview {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return AppUriAuthPolicyPreview(
                isSupported = false,
                packageCount = 0,
                manageIntentAction = "N/A",
                policySummary = "AppUriAuthenticationPolicy requires Android 12 (API 31+)",
            )
        }
        return buildAppUriAuthPolicyPreviewApi31(packageName, uriString, alias)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildAppUriAuthPolicyPreviewApi31(
        packageName: String,
        uriString: String,
        alias: String,
    ): AppUriAuthPolicyPreview {
        val pkg = packageName.trim().ifEmpty { context.packageName }
        val uri = Uri.parse(uriString.trim().ifEmpty { "https://auth.example.com" })
        val keyAlias = alias.trim().ifEmpty { "droidsample_client_cert" }
        val policy = AppUriAuthenticationPolicy.Builder()
            .addAppAndUriMapping(pkg, uri, keyAlias)
            .build()
        val manageIntent = KeyChain.createManageCredentialsIntent(policy)
        return AppUriAuthPolicyPreview(
            isSupported = true,
            packageCount = policy.appAndUriMappings.size,
            manageIntentAction = manageIntent.action ?: "N/A",
            policySummary = policy.toString(),
        )
    }

    /**
     * Launches the system `KeyChain.choosePrivateKeyAlias` selector on [activity]
     * and resolves the chosen alias metadata via [inspectKeyChainAlias].
     */
    fun chooseKeyChainAlias(
        activity: Activity?,
        aliasHint: String?,
        onResult: (KeyChainAliasLookupResult) -> Unit,
    ) {
        if (activity == null) {
            onResult(
                KeyChainAliasLookupResult(
                    alias = null,
                    certChainLength = 0,
                    leafSubject = "N/A",
                    privateKeyAlgorithm = "N/A",
                    statusNote = "Activity context required for KeyChain.choosePrivateKeyAlias",
                ),
            )
            return
        }
        val callback = KeyChainAliasCallback { selectedAlias ->
            if (selectedAlias.isNullOrBlank()) {
                onResult(
                    KeyChainAliasLookupResult(
                        alias = null,
                        certChainLength = 0,
                        leafSubject = "N/A",
                        privateKeyAlgorithm = "N/A",
                        statusNote = "User canceled or denied KeyChain alias selection",
                    ),
                )
            } else {
                Thread {
                    onResult(inspectKeyChainAlias(selectedAlias))
                }.start()
            }
        }
        KeyChain.choosePrivateKeyAlias(
            activity,
            callback,
            arrayOf("RSA", "EC"),
            null,
            null,
            aliasHint?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Resolves `KeyChain.getCertificateChain` and `KeyChain.getPrivateKey` for [alias].
     * Must be called off the main thread.
     */
    fun inspectKeyChainAlias(alias: String): KeyChainAliasLookupResult {
        val cleanAlias = alias.trim()
        if (cleanAlias.isEmpty()) {
            return KeyChainAliasLookupResult(
                alias = null,
                certChainLength = 0,
                leafSubject = "N/A",
                privateKeyAlgorithm = "N/A",
                statusNote = "Enter or select a KeyChain alias first",
            )
        }
        return try {
            val chain = KeyChain.getCertificateChain(context, cleanAlias)
            val privateKey = KeyChain.getPrivateKey(context, cleanAlias)
            val leaf = chain?.firstOrNull()?.subjectX500Principal?.name ?: "None"
            KeyChainAliasLookupResult(
                alias = cleanAlias,
                certChainLength = chain?.size ?: 0,
                leafSubject = leaf,
                privateKeyAlgorithm = privateKey?.algorithm ?: "Unavailable",
                statusNote = "Resolved KeyChain alias '$cleanAlias'",
            )
        } catch (e: KeyChainException) {
            KeyChainAliasLookupResult(
                alias = cleanAlias,
                certChainLength = 0,
                leafSubject = "N/A",
                privateKeyAlgorithm = "N/A",
                statusNote = "KeyChainException: ${e.message}",
            )
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            KeyChainAliasLookupResult(
                alias = cleanAlias,
                certChainLength = 0,
                leafSubject = "N/A",
                privateKeyAlgorithm = "N/A",
                statusNote = "Interrupted while querying KeyChain",
            )
        }
    }

    /**
     * Inspects `KeyProtection.Builder`, `WrappedKeyEntry` (API 28+), and
     * `KeyStoreManager.getSupplementaryAttestationInfo` (API 36+).
     */
    fun inspectKeyStoreManagerAndProtection(
        alias: String,
        requestStrongBox: Boolean,
    ): KeyStoreManagerProbeResult {
        val cleanAlias = alias.trim().ifEmpty { "droidsample_wrapping_key" }
        val protectionBuilder = KeyProtection.Builder(
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            protectionBuilder.setUnlockedDeviceRequired(true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            protectionBuilder.setIsStrongBoxBacked(requestStrongBox)
        }
        val protection = protectionBuilder.build()
        val unlockedReq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            protection.isUnlockedDeviceRequired
        } else {
            false
        }

        val wrappedSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        var wrappedAlias = "N/A"
        var wrappedTransform = "N/A"
        var wrappedLen = 0
        if (wrappedSupported) {
            val oaep = OAEPParameterSpec(
                "SHA-256",
                "MGF1",
                MGF1ParameterSpec.SHA1,
                PSource.PSpecified.DEFAULT,
            )
            val wrappedEntry = WrappedKeyEntry(
                ByteArray(32) { 0x42 },
                cleanAlias,
                "RSA/ECB/OAEPPadding",
                oaep,
            )
            wrappedAlias = wrappedEntry.wrappingKeyAlias
            wrappedTransform = wrappedEntry.transformation
            wrappedLen = wrappedEntry.wrappedKeyBytes.size
        }

        val (ksmSupported, modHashBytes, modHashNote) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            probeKeyStoreManagerApi36()
        } else {
            Triple(false, 0, "KeyStoreManager requires Android 16 (API 36+)")
        }

        val exceptionSummary = buildKeystoreExceptionDiagnostics()

        return KeyStoreManagerProbeResult(
            keyStoreManagerSupported = ksmSupported,
            moduleHashBytes = modHashBytes,
            moduleHashNote = modHashNote,
            keyProtectionBuilt = true,
            keyProtectionPurposes = protection.purposes,
            keyProtectionUnlockedDeviceRequired = unlockedReq,
            keyProtectionStrongBoxRequested = requestStrongBox,
            wrappedKeySupported = wrappedSupported,
            wrappedKeyAlias = wrappedAlias,
            wrappedKeyTransformation = wrappedTransform,
            wrappedKeyByteLength = wrappedLen,
            exceptionDiagnostics = exceptionSummary,
        )
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun probeKeyStoreManagerApi36(): Triple<Boolean, Int, String> {
        val manager = context.getSystemService(Context.KEYSTORE_SERVICE) as? KeyStoreManager
            ?: return Triple(false, 0, "Context.KEYSTORE_SERVICE unavailable")
        return try {
            val moduleHash = manager.getSupplementaryAttestationInfo(KeyStoreManager.MODULE_HASH)
            Triple(true, moduleHash.size, "MODULE_HASH retrieved (${moduleHash.size} bytes)")
        } catch (e: KeyStoreException) {
            Triple(true, 0, "KeyStoreException(${e.numericErrorCode}): ${e.message}")
        } catch (e: Exception) {
            Triple(true, 0, "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun buildKeystoreExceptionDiagnostics(): String {
        val expired = KeyExpiredException("Sample expired key")
        val notYetValid = KeyNotYetValidException("Sample future key")
        val busyNote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val busy = BackendBusyException(250L, "Sample backend busy")
            "BackendBusy(backoff=${busy.backOffHintMillis}ms)"
        } else {
            "BackendBusy(API 31+)"
        }
        return "${expired.javaClass.simpleName}, ${notYetValid.javaClass.simpleName}, $busyNote"
    }

    /**
     * Exercises `KeyStoreManager.grantKeyAccess`, `getGrantedCertificateChainFromId`,
     * and `revokeKeyAccess` (API 36+) for [alias] and [targetUid].
     */
    fun exerciseKeyStoreManagerGrant(
        alias: String,
        targetUid: Int,
    ): KeyStoreManagerGrantResult {
        val cleanAlias = alias.trim()
        if (cleanAlias.isEmpty()) {
            return KeyStoreManagerGrantResult(
                alias = cleanAlias,
                targetUid = targetUid,
                grantedId = null,
                grantedCertChainSize = 0,
                revoked = false,
                statusNote = "Provide a Keystore alias to grant/revoke access",
            )
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return KeyStoreManagerGrantResult(
                alias = cleanAlias,
                targetUid = targetUid,
                grantedId = null,
                grantedCertChainSize = 0,
                revoked = false,
                statusNote = "KeyStoreManager requires Android 16 (API 36+)",
            )
        }
        return exerciseKeyStoreManagerGrantApi36(cleanAlias, targetUid)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun exerciseKeyStoreManagerGrantApi36(
        alias: String,
        targetUid: Int,
    ): KeyStoreManagerGrantResult {
        val manager = context.getSystemService(Context.KEYSTORE_SERVICE) as? KeyStoreManager
            ?: return KeyStoreManagerGrantResult(
                alias = alias,
                targetUid = targetUid,
                grantedId = null,
                grantedCertChainSize = 0,
                revoked = false,
                statusNote = "KeyStoreManager service unavailable",
            )
        return try {
            val grantId = manager.grantKeyAccess(alias, targetUid)
            val chain = runCatching { manager.getGrantedCertificateChainFromId(grantId) }.getOrNull()
            manager.revokeKeyAccess(alias, targetUid)
            KeyStoreManagerGrantResult(
                alias = alias,
                targetUid = targetUid,
                grantedId = grantId,
                grantedCertChainSize = chain?.size ?: 0,
                revoked = true,
                statusNote = "Granted id=$grantId, chain=${chain?.size ?: 0}, then revoked for uid=$targetUid",
            )
        } catch (e: KeyStoreException) {
            KeyStoreManagerGrantResult(
                alias = alias,
                targetUid = targetUid,
                grantedId = null,
                grantedCertChainSize = 0,
                revoked = false,
                statusNote = "KeyStoreException(${e.numericErrorCode}): ${e.message}",
            )
        } catch (e: UnrecoverableKeyException) {
            KeyStoreManagerGrantResult(
                alias = alias,
                targetUid = targetUid,
                grantedId = null,
                grantedCertChainSize = 0,
                revoked = false,
                statusNote = "UnrecoverableKeyException: ${e.message}",
            )
        } catch (e: KeyPermanentlyInvalidatedException) {
            KeyStoreManagerGrantResult(
                alias = alias,
                targetUid = targetUid,
                grantedId = null,
                grantedCertChainSize = 0,
                revoked = false,
                statusNote = "KeyPermanentlyInvalidatedException: ${e.message}",
            )
        } catch (e: SecurityException) {
            KeyStoreManagerGrantResult(
                alias = alias,
                targetUid = targetUid,
                grantedId = null,
                grantedCertChainSize = 0,
                revoked = false,
                statusNote = "SecurityException: ${e.message}",
            )
        }
    }

    private fun ByteArray.toHexPreview(maxBytes: Int = 24): String {
        val prefix = take(maxBytes).joinToString("") { "%02x".format(it) }
        return if (size > maxBytes) "$prefix... (${size}B)" else "$prefix (${size}B)"
    }
}
