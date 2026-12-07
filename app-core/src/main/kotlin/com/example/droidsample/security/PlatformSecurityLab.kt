package com.example.droidsample.security

import android.content.Context
import android.crypto.hpke.HpkeSpi
import android.crypto.hpke.XdhKeySpec
import android.devicelock.DeviceId
import android.devicelock.DeviceLockManager
import android.os.Build
import android.os.OutcomeReceiver
import android.security.AttestedKeyPair
import android.security.ConfirmationCallback
import android.security.ConfirmationPrompt
import android.security.FileIntegrityManager
import android.security.advancedprotection.AdvancedProtectionManager
import android.security.identity.AccessControlProfile
import android.security.identity.AccessControlProfileId
import android.security.identity.CredentialDataRequest
import android.security.identity.IdentityCredentialStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.KeyPair
import java.security.Security
import java.security.cert.Certificate
import java.security.cert.X509Certificate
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
        val profile = profileBuilder.build()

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
            sampleProfileUserAuthRequired = profile != null,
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
                store.deleteCredentialByName(credentialName)
                return@runCatching "Found existing credential '$credentialName' and deleted it (session=${session != null})"
            }
            store.createCredential(credentialName, docType)
            store.deleteCredentialByName(credentialName)
            "Created & cleaned up '$credentialName' ($docType, session=${session != null})"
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
}
