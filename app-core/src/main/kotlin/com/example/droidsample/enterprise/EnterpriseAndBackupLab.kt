package com.example.droidsample.enterprise

import android.app.admin.DevicePolicyManager
import android.app.backup.BackupManager
import android.app.backup.RestoreObserver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserHandle
import androidx.annotation.RequiresApi

/**
 * Snapshot of [DevicePolicyManager] encryption, ownership, active admins, and policy flags.
 */
data class DevicePolicySnapshot(
    val encryptionStatus: Int,
    val encryptionStatusLabel: String,
    val activeAdmins: List<String>,
    val isDeviceOwner: Boolean,
    val isProfileOwner: Boolean,
    val passwordQualityLabel: String,
    val passwordMinimumLength: Int,
    val maxFailedPasswordsForWipe: Int,
    val maxTimeToLockMs: Long,
    val cameraDisabled: Boolean,
    val screenCaptureDisabled: Boolean,
    val autoTimeEnabled: Boolean?,
    val complianceAcknowledgementRequired: Boolean?,
    val diagnostics: List<String>
)

/**
 * Snapshot of [BackupManager] operations and restore status.
 */
data class BackupSnapshot(
    val lastDataChangedResult: String = "Not triggered yet",
    val lastPackageDataChangedResult: String = "Not triggered yet",
    val ancestralUserHandleResult: String = "Not queried yet",
    val restoreObserverLog: List<String> = emptyList()
)

/**
 * Lab wrapping [DevicePolicyManager] and [BackupManager] APIs with API-level and
 * [SecurityException] guards for minSdk 24+.
 */
class EnterpriseAndBackupLab(private val context: Context) {

    private val devicePolicyManager: DevicePolicyManager? =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager

    private val backupManager: BackupManager = BackupManager(context)

    /**
     * Collects current device encryption, ownership, active admin, and policy state.
     */
    fun inspectDevicePolicy(adminComponent: ComponentName? = null): DevicePolicySnapshot {
        val dpm = devicePolicyManager ?: return DevicePolicySnapshot(
            encryptionStatus = DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED,
            encryptionStatusLabel = "DevicePolicyManager unavailable",
            activeAdmins = emptyList(),
            isDeviceOwner = false,
            isProfileOwner = false,
            passwordQualityLabel = "Unavailable",
            passwordMinimumLength = 0,
            maxFailedPasswordsForWipe = 0,
            maxTimeToLockMs = 0L,
            cameraDisabled = false,
            screenCaptureDisabled = false,
            autoTimeEnabled = null,
            complianceAcknowledgementRequired = null,
            diagnostics = listOf("DevicePolicyManager system service is null on this device.")
        )

        val diagnostics = mutableListOf<String>()

        val encryptionStatus = runCatching { dpm.storageEncryptionStatus }
            .getOrElse {
                diagnostics += "storageEncryptionStatus error: ${it.message}"
                DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED
            }

        val activeAdminComponents = runCatching { dpm.activeAdmins.orEmpty() }
            .getOrElse {
                diagnostics += "activeAdmins error: ${it.message}"
                emptyList()
            }

        val targetAdmin = adminComponent ?: activeAdminComponents.firstOrNull()

        val isDeviceOwner = runCatching { dpm.isDeviceOwnerApp(context.packageName) }
            .getOrElse {
                diagnostics += "isDeviceOwnerApp error: ${it.message}"
                false
            }

        val isProfileOwner = runCatching { dpm.isProfileOwnerApp(context.packageName) }
            .getOrElse {
                diagnostics += "isProfileOwnerApp error: ${it.message}"
                false
            }

        @Suppress("DEPRECATION")
        val passwordQuality = runCatching { dpm.getPasswordQuality(targetAdmin) }
            .getOrElse {
                diagnostics += "getPasswordQuality: ${it.javaClass.simpleName}: ${it.message}"
                DevicePolicyManager.PASSWORD_QUALITY_UNSPECIFIED
            }

        @Suppress("DEPRECATION")
        val passwordMinLength = runCatching { dpm.getPasswordMinimumLength(targetAdmin) }
            .getOrElse {
                diagnostics += "getPasswordMinimumLength: ${it.javaClass.simpleName}: ${it.message}"
                0
            }

        val maxFailedWipe = runCatching { dpm.getMaximumFailedPasswordsForWipe(targetAdmin) }
            .getOrElse {
                diagnostics += "getMaximumFailedPasswordsForWipe: ${it.javaClass.simpleName}: ${it.message}"
                0
            }

        val maxTimeToLock = runCatching { dpm.getMaximumTimeToLock(targetAdmin) }
            .getOrElse {
                diagnostics += "getMaximumTimeToLock: ${it.javaClass.simpleName}: ${it.message}"
                0L
            }

        val cameraDisabled = runCatching { dpm.getCameraDisabled(targetAdmin) }
            .getOrElse {
                diagnostics += "getCameraDisabled: ${it.javaClass.simpleName}: ${it.message}"
                false
            }

        val screenCaptureDisabled = runCatching { dpm.getScreenCaptureDisabled(targetAdmin) }
            .getOrElse {
                diagnostics += "getScreenCaptureDisabled: ${it.javaClass.simpleName}: ${it.message}"
                false
            }

        val autoTimeEnabled: Boolean? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            queryAutoTimeEnabledApi30(dpm, targetAdmin, diagnostics)
        } else {
            diagnostics += "getAutoTimeEnabled requires API 30+ (current: ${Build.VERSION.SDK_INT})."
            null
        }

        val complianceAckRequired: Boolean? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            queryComplianceAcknowledgementApi31(dpm, diagnostics)
        } else {
            diagnostics += "isComplianceAcknowledgementRequired requires API 31+ (current: ${Build.VERSION.SDK_INT})."
            null
        }

        return DevicePolicySnapshot(
            encryptionStatus = encryptionStatus,
            encryptionStatusLabel = encryptionStatusLabel(encryptionStatus),
            activeAdmins = activeAdminComponents.map { it.flattenToShortString() },
            isDeviceOwner = isDeviceOwner,
            isProfileOwner = isProfileOwner,
            passwordQualityLabel = passwordQualityLabel(passwordQuality),
            passwordMinimumLength = passwordMinLength,
            maxFailedPasswordsForWipe = maxFailedWipe,
            maxTimeToLockMs = maxTimeToLock,
            cameraDisabled = cameraDisabled,
            screenCaptureDisabled = screenCaptureDisabled,
            autoTimeEnabled = autoTimeEnabled,
            complianceAcknowledgementRequired = complianceAckRequired,
            diagnostics = diagnostics
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun queryAutoTimeEnabledApi30(
        dpm: DevicePolicyManager,
        admin: ComponentName?,
        diagnostics: MutableList<String>
    ): Boolean? {
        val component = admin ?: ComponentName(
            context.packageName,
            "${context.packageName}.SampleDeviceAdminReceiver"
        )
        return try {
            dpm.getAutoTimeEnabled(component)
        } catch (e: SecurityException) {
            diagnostics += "getAutoTimeEnabled requires Device/Profile Owner (${e.message})"
            null
        } catch (e: Exception) {
            diagnostics += "getAutoTimeEnabled failed: ${e.javaClass.simpleName}: ${e.message}"
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun queryComplianceAcknowledgementApi31(
        dpm: DevicePolicyManager,
        diagnostics: MutableList<String>
    ): Boolean? {
        return try {
            dpm.isComplianceAcknowledgementRequired
        } catch (e: SecurityException) {
            diagnostics += "isComplianceAcknowledgementRequired requires Org-Owned Profile/Device Owner (${e.message})"
            null
        } catch (e: Exception) {
            diagnostics += "isComplianceAcknowledgementRequired failed: ${e.javaClass.simpleName}: ${e.message}"
            null
        }
    }

    /**
     * Maps [DevicePolicyManager] encryption status constants to human-readable labels.
     */
    @Suppress("DEPRECATION")
    fun encryptionStatusLabel(status: Int): String = when (status) {
        DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED -> "Unsupported"
        DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> "Inactive"
        DevicePolicyManager.ENCRYPTION_STATUS_ACTIVATING -> "Activating"
        DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE -> "Active"
        DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY -> "Active (Default Key)"
        DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> "Active (Per-User)"
        else -> "Unknown ($status)"
    }

    /**
     * Maps [DevicePolicyManager] password quality constants to human-readable labels.
     */
    fun passwordQualityLabel(quality: Int): String = when (quality) {
        DevicePolicyManager.PASSWORD_QUALITY_UNSPECIFIED -> "Unspecified"
        DevicePolicyManager.PASSWORD_QUALITY_SOMETHING -> "Something"
        DevicePolicyManager.PASSWORD_QUALITY_NUMERIC -> "Numeric"
        DevicePolicyManager.PASSWORD_QUALITY_NUMERIC_COMPLEX -> "Numeric Complex"
        DevicePolicyManager.PASSWORD_QUALITY_ALPHABETIC -> "Alphabetic"
        DevicePolicyManager.PASSWORD_QUALITY_ALPHANUMERIC -> "Alphanumeric"
        DevicePolicyManager.PASSWORD_QUALITY_COMPLEX -> "Complex"
        else -> "Quality ($quality)"
    }

    /**
     * Builds an [Intent] using [DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN] and
     * [DevicePolicyManager.EXTRA_DEVICE_ADMIN] to prompt the user to activate a device admin.
     */
    fun buildAddDeviceAdminIntent(
        adminComponent: ComponentName = ComponentName(
            context.packageName,
            "${context.packageName}.SampleDeviceAdminReceiver"
        )
    ): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
    }

    /**
     * Notifies the Android backup system that this app's data has changed via [BackupManager.dataChanged].
     */
    fun triggerDataChanged(): Result<String> = runCatching {
        backupManager.dataChanged()
        "BackupManager.dataChanged() invoked for ${context.packageName}"
    }

    /**
     * Notifies the Android backup system for an explicit package via static [BackupManager.dataChanged].
     */
    fun triggerPackageDataChanged(packageName: String = context.packageName): Result<String> =
        runCatching {
            BackupManager.dataChanged(packageName)
            "BackupManager.dataChanged(\"$packageName\") invoked"
        }

    /**
     * Queries [BackupManager.getUserForAncestralSerialNumber] on API 29+.
     */
    fun queryUserForAncestralSerial(serialNumber: Long): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(
                UnsupportedOperationException(
                    "getUserForAncestralSerialNumber requires API 29+ (current: ${Build.VERSION.SDK_INT})"
                )
            )
        }
        return queryAncestralUserApi29(serialNumber)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryAncestralUserApi29(serialNumber: Long): Result<String> = runCatching {
        val userHandle: UserHandle? = backupManager.getUserForAncestralSerialNumber(serialNumber)
        if (userHandle != null) {
            "Ancestral serial $serialNumber -> $userHandle"
        } else {
            "Ancestral serial $serialNumber -> No matching UserHandle"
        }
    }

    /**
     * Requests a restore via [BackupManager.requestRestore] with a [RestoreObserver].
     * Requires privileged `android.permission.BACKUP` on modern Android; catches [SecurityException] cleanly.
     */
    @Suppress("DEPRECATION")
    fun requestBackupRestore(onEvent: (String) -> Unit): Result<Int> = runCatching {
        val observer = object : RestoreObserver() {
            override fun restoreStarting(numPackages: Int) {
                onEvent("restoreStarting(numPackages=$numPackages)")
            }

            override fun onUpdate(nowBeingRestored: Int, currentPackage: String?) {
                onEvent("onUpdate(index=$nowBeingRestored, package=$currentPackage)")
            }

            override fun restoreFinished(error: Int) {
                onEvent("restoreFinished(error=$error)")
            }
        }
        val status = backupManager.requestRestore(observer)
        onEvent("requestRestore returned status=$status")
        status
    }
}
