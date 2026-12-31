package com.example.droidsample.enterprise

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.app.backup.BackupManager
import android.app.backup.RestoreObserver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.RestrictionsManager
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.service.persistentdata.PersistentDataBlockManager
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
 * Snapshot of [DevicePolicyManager] ownership, provisioning, and attestation posture.
 */
data class DevicePostureSnapshot(
    val isManagedProfile: Boolean?,
    val isOrgOwnedWithManagedProfile: Boolean?,
    val isDeviceFinanced: Boolean?,
    val isAffiliatedUser: Boolean?,
    val enrollmentSpecificId: String?,
    val dpmRoleHolderPackage: String?,
    val provisioningManagedProfileAllowed: Boolean,
    val provisioningManagedDeviceAllowed: Boolean,
    val deviceIdAttestationSupported: Boolean?,
    val uniqueDeviceAttestationSupported: Boolean?,
    val diagnostics: List<String>
)

/**
 * Snapshot of [DevicePolicyManager] password complexity, MTE, content protection, and Wi-Fi security policies.
 */
data class SecurityPolicySnapshot(
    val passwordComplexityLabel: String,
    val requiredPasswordComplexityLabel: String,
    val isActivePasswordSufficient: Boolean,
    val isActivePasswordSufficientForDevice: Boolean?,
    val keyguardDisabledFeaturesMask: Int,
    val isStatusBarDisabled: Boolean?,
    val isUsbDataSignalingEnabled: Boolean?,
    val isMtePolicyEnforced: Boolean?,
    val mtePolicyLabel: String,
    val contentProtectionPolicyLabel: String,
    val appFunctionsPolicyLabel: String,
    val minWifiSecurityLevelLabel: String,
    val diagnostics: List<String>
)

/**
 * Snapshot of [DevicePolicyManager] permitted apps, system updates, lock task, time, and network policies.
 */
data class UpdateAndLockTaskSnapshot(
    val permittedAccessibilityServices: List<String>?,
    val permittedInputMethods: List<String>?,
    val systemUpdatePolicyLabel: String,
    val pendingSystemUpdateLabel: String,
    val lockTaskFeaturesMask: Int?,
    val isAppLockTaskPermitted: Boolean,
    val autoTimePolicyLabel: String,
    val autoTimeZonePolicyLabel: String,
    val nearbyAppStreamingPolicyLabel: String,
    val nearbyNotificationStreamingPolicyLabel: String,
    val preferentialNetworkEnabled: Boolean?,
    val preferentialNetworkConfigsCount: Int?,
    val globalUserRestrictionsCount: Int?,
    val diagnostics: List<String>
)

/**
 * Snapshot of [RestrictionsManager] managed application restrictions and manifest restriction entries.
 */
data class RestrictionsSnapshot(
    val hasRestrictionsProvider: Boolean,
    val appRestrictionsCount: Int,
    val appRestrictionsSummary: List<String>,
    val perAdminBundlesCount: Int,
    val manifestRestrictionsCount: Int,
    val manifestRestrictionsSummary: List<String>,
    val localApprovalIntentAvailable: Boolean,
    val restrictionsReceiverClass: String,
    val diagnostics: List<String>
)

/**
 * Snapshot of [PersistentDataBlockManager] factory reset protection state and [DeviceAdminReceiver] metadata.
 */
data class FrpAndAdminMetaSnapshot(
    val frpActive: Boolean?,
    val frpStatusLabel: String,
    val deviceAdminMetaDataKey: String,
    val deviceAdminActions: List<String>,
    val diagnostics: List<String>
)

/**
 * Lab wrapping [DevicePolicyManager], [BackupManager], [RestrictionsManager], and
 * [PersistentDataBlockManager] APIs with API-level and [SecurityException] guards for minSdk 24+.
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

    /**
     * Inspects ownership, provisioning, enrollment ID, and attestation support via [DevicePolicyManager].
     */
    fun inspectDevicePosture(adminComponent: ComponentName? = null): DevicePostureSnapshot {
        val dpm = devicePolicyManager ?: return DevicePostureSnapshot(
            isManagedProfile = null,
            isOrgOwnedWithManagedProfile = null,
            isDeviceFinanced = null,
            isAffiliatedUser = null,
            enrollmentSpecificId = null,
            dpmRoleHolderPackage = null,
            provisioningManagedProfileAllowed = false,
            provisioningManagedDeviceAllowed = false,
            deviceIdAttestationSupported = null,
            uniqueDeviceAttestationSupported = null,
            diagnostics = listOf("DevicePolicyManager unavailable.")
        )

        val diagnostics = mutableListOf<String>()
        val targetAdmin = adminComponent ?: runCatching { dpm.activeAdmins.orEmpty().firstOrNull() }.getOrNull()
        val fallbackAdmin = targetAdmin ?: ComponentName(context, SampleDeviceAdminReceiver::class.java)

        val isManagedProfile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            guardDpmCall("isManagedProfile", diagnostics) { dpm.isManagedProfile(fallbackAdmin) }
        } else null

        val isOrgOwned = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            guardDpmCall("isOrganizationOwnedDeviceWithManagedProfile", diagnostics) {
                dpm.isOrganizationOwnedDeviceWithManagedProfile
            }
        } else null

        val isFinanced = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            guardDpmCall("isDeviceFinanced", diagnostics) { dpm.isDeviceFinanced }
        } else null

        val isAffiliated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            guardDpmCall("isAffiliatedUser", diagnostics) { dpm.isAffiliatedUser }
        } else null

        val enrollmentId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            guardDpmCall("getEnrollmentSpecificId", diagnostics) { dpm.enrollmentSpecificId }
        } else null

        val roleHolder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            guardDpmCall("getDevicePolicyManagementRoleHolderPackage", diagnostics) {
                dpm.devicePolicyManagementRoleHolderPackage
            }
        } else null

        val allowProfileProv = guardDpmCall("isProvisioningAllowed(MANAGED_PROFILE)", diagnostics) {
            dpm.isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
        } ?: false

        val allowDeviceProv = guardDpmCall("isProvisioningAllowed(MANAGED_DEVICE)", diagnostics) {
            @Suppress("DEPRECATION")
            dpm.isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_DEVICE)
        } ?: false

        val deviceIdAttest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            guardDpmCall("isDeviceIdAttestationSupported", diagnostics) { dpm.isDeviceIdAttestationSupported }
        } else null

        val uniqueAttest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            guardDpmCall("isUniqueDeviceAttestationSupported", diagnostics) { dpm.isUniqueDeviceAttestationSupported }
        } else null

        return DevicePostureSnapshot(
            isManagedProfile = isManagedProfile,
            isOrgOwnedWithManagedProfile = isOrgOwned,
            isDeviceFinanced = isFinanced,
            isAffiliatedUser = isAffiliated,
            enrollmentSpecificId = enrollmentId,
            dpmRoleHolderPackage = roleHolder,
            provisioningManagedProfileAllowed = allowProfileProv,
            provisioningManagedDeviceAllowed = allowDeviceProv,
            deviceIdAttestationSupported = deviceIdAttest,
            uniqueDeviceAttestationSupported = uniqueAttest,
            diagnostics = diagnostics
        )
    }

    /**
     * Inspects password complexity, MTE, content protection, app functions, and Wi-Fi security policies.
     */
    fun inspectSecurityPosture(adminComponent: ComponentName? = null): SecurityPolicySnapshot {
        val dpm = devicePolicyManager ?: return SecurityPolicySnapshot(
            passwordComplexityLabel = "Unavailable",
            requiredPasswordComplexityLabel = "Unavailable",
            isActivePasswordSufficient = false,
            isActivePasswordSufficientForDevice = null,
            keyguardDisabledFeaturesMask = 0,
            isStatusBarDisabled = null,
            isUsbDataSignalingEnabled = null,
            isMtePolicyEnforced = null,
            mtePolicyLabel = "Unavailable",
            contentProtectionPolicyLabel = "Unavailable",
            appFunctionsPolicyLabel = "Unavailable",
            minWifiSecurityLevelLabel = "Unavailable",
            diagnostics = listOf("DevicePolicyManager unavailable.")
        )

        val diagnostics = mutableListOf<String>()
        val targetAdmin = adminComponent ?: runCatching { dpm.activeAdmins.orEmpty().firstOrNull() }.getOrNull()

        val complexity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            guardDpmCall("getPasswordComplexity", diagnostics) { dpm.passwordComplexity }
                ?.let(::passwordComplexityLabel) ?: "Restricted"
        } else "Requires API 29+"

        val requiredComplexity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            guardDpmCall("getRequiredPasswordComplexity", diagnostics) { dpm.requiredPasswordComplexity }
                ?.let(::passwordComplexityLabel) ?: "Restricted"
        } else "Requires API 31+"

        val activeSufficient = guardDpmCall("isActivePasswordSufficient", diagnostics) {
            dpm.isActivePasswordSufficient
        } ?: false

        val activeSufficientDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            guardDpmCall("isActivePasswordSufficientForDeviceRequirement", diagnostics) {
                dpm.isActivePasswordSufficientForDeviceRequirement
            }
        } else null

        val keyguardFeatures = guardDpmCall("getKeyguardDisabledFeatures", diagnostics) {
            dpm.getKeyguardDisabledFeatures(targetAdmin)
        } ?: 0

        val statusBarDisabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            guardDpmCall("isStatusBarDisabled", diagnostics) { dpm.isStatusBarDisabled }
        } else null

        val usbDataSignaling = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            guardDpmCall("isUsbDataSignalingEnabled", diagnostics) { dpm.isUsbDataSignalingEnabled }
        } else null

        val mteEnforced = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            guardDpmCall("isMtePolicyEnforced", diagnostics) { DevicePolicyManager.isMtePolicyEnforced() }
        } else null

        val mtePolicy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            guardDpmCall("getMtePolicy", diagnostics) { "Policy (${dpm.mtePolicy})" } ?: "Restricted"
        } else "Requires API 34+"

        val contentProtection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            guardDpmCall("getContentProtectionPolicy", diagnostics) {
                "Policy (${dpm.getContentProtectionPolicy(targetAdmin)})"
            } ?: "Restricted"
        } else "Requires API 35+"

        val appFunctions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            guardDpmCall("getAppFunctionsPolicy", diagnostics) { "Policy (${dpm.appFunctionsPolicy})" }
                ?: "Restricted"
        } else "Requires API 36+"

        val minWifiSecurity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            guardDpmCall("getMinimumRequiredWifiSecurityLevel", diagnostics) {
                "Level (${dpm.minimumRequiredWifiSecurityLevel})"
            } ?: "Restricted"
        } else "Requires API 33+"

        return SecurityPolicySnapshot(
            passwordComplexityLabel = complexity,
            requiredPasswordComplexityLabel = requiredComplexity,
            isActivePasswordSufficient = activeSufficient,
            isActivePasswordSufficientForDevice = activeSufficientDevice,
            keyguardDisabledFeaturesMask = keyguardFeatures,
            isStatusBarDisabled = statusBarDisabled,
            isUsbDataSignalingEnabled = usbDataSignaling,
            isMtePolicyEnforced = mteEnforced,
            mtePolicyLabel = mtePolicy,
            contentProtectionPolicyLabel = contentProtection,
            appFunctionsPolicyLabel = appFunctions,
            minWifiSecurityLevelLabel = minWifiSecurity,
            diagnostics = diagnostics
        )
    }

    /**
     * Inspects permitted accessibility/IME packages, system update policy, lock task, time, and network policies.
     */
    fun inspectUpdateAndLockTask(adminComponent: ComponentName? = null): UpdateAndLockTaskSnapshot {
        val dpm = devicePolicyManager ?: return UpdateAndLockTaskSnapshot(
            permittedAccessibilityServices = null,
            permittedInputMethods = null,
            systemUpdatePolicyLabel = "Unavailable",
            pendingSystemUpdateLabel = "Unavailable",
            lockTaskFeaturesMask = null,
            isAppLockTaskPermitted = false,
            autoTimePolicyLabel = "Unavailable",
            autoTimeZonePolicyLabel = "Unavailable",
            nearbyAppStreamingPolicyLabel = "Unavailable",
            nearbyNotificationStreamingPolicyLabel = "Unavailable",
            preferentialNetworkEnabled = null,
            preferentialNetworkConfigsCount = null,
            globalUserRestrictionsCount = null,
            diagnostics = listOf("DevicePolicyManager unavailable.")
        )

        val diagnostics = mutableListOf<String>()
        val targetAdmin = adminComponent ?: runCatching { dpm.activeAdmins.orEmpty().firstOrNull() }.getOrNull()

        val accServices = if (targetAdmin != null) {
            guardDpmCall("getPermittedAccessibilityServices", diagnostics) {
                dpm.getPermittedAccessibilityServices(targetAdmin)
            }
        } else null
        val inputMethods = if (targetAdmin != null) {
            guardDpmCall("getPermittedInputMethods", diagnostics) {
                dpm.getPermittedInputMethods(targetAdmin)
            }
        } else null
        val sysUpdatePolicy = guardDpmCall("getSystemUpdatePolicy", diagnostics) {
            dpm.systemUpdatePolicy?.toString() ?: "None"
        } ?: "Restricted"

        val pendingUpdate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (targetAdmin != null) {
                guardDpmCall("getPendingSystemUpdate", diagnostics) {
                    dpm.getPendingSystemUpdate(targetAdmin)?.let { "Received=${it.receivedTime}, Patch=${it.securityPatchState}" }
                        ?: "None"
                } ?: "Restricted"
            } else "No Active Admin"
        } else "Requires API 26+"

        val lockTaskFeatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            guardDpmCall("getLockTaskFeatures", diagnostics) {
                val admin = targetAdmin ?: ComponentName(context, SampleDeviceAdminReceiver::class.java)
                dpm.getLockTaskFeatures(admin)
            }
        } else null

        val lockTaskPermitted = guardDpmCall("isLockTaskPermitted", diagnostics) {
            dpm.isLockTaskPermitted(context.packageName)
        } ?: false

        val autoTimePolicy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            guardDpmCall("getAutoTimePolicy", diagnostics) { "Policy (${dpm.autoTimePolicy})" } ?: "Restricted"
        } else "Requires API 36+"

        val autoTimeZonePolicy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            guardDpmCall("getAutoTimeZonePolicy", diagnostics) { "Policy (${dpm.autoTimeZonePolicy})" } ?: "Restricted"
        } else "Requires API 36+"

        val nearbyAppPolicy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            guardDpmCall("getNearbyAppStreamingPolicy", diagnostics) { "Policy (${dpm.nearbyAppStreamingPolicy})" }
                ?: "Restricted"
        } else "Requires API 33+"

        val nearbyNotifPolicy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            guardDpmCall("getNearbyNotificationStreamingPolicy", diagnostics) {
                "Policy (${dpm.nearbyNotificationStreamingPolicy})"
            } ?: "Restricted"
        } else "Requires API 33+"

        val prefNetEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            guardDpmCall("isPreferentialNetworkServiceEnabled", diagnostics) {
                dpm.isPreferentialNetworkServiceEnabled
            }
        } else null

        val prefNetConfigsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            guardDpmCall("getPreferentialNetworkServiceConfigs", diagnostics) {
                dpm.preferentialNetworkServiceConfigs.size
            }
        } else null

        val globalUserRestrictionsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            guardDpmCall("getUserRestrictionsGlobally", diagnostics) {
                dpm.userRestrictionsGlobally.size()
            }
        } else null

        return UpdateAndLockTaskSnapshot(
            permittedAccessibilityServices = accServices,
            permittedInputMethods = inputMethods,
            systemUpdatePolicyLabel = sysUpdatePolicy,
            pendingSystemUpdateLabel = pendingUpdate,
            lockTaskFeaturesMask = lockTaskFeatures,
            isAppLockTaskPermitted = lockTaskPermitted,
            autoTimePolicyLabel = autoTimePolicy,
            autoTimeZonePolicyLabel = autoTimeZonePolicy,
            nearbyAppStreamingPolicyLabel = nearbyAppPolicy,
            nearbyNotificationStreamingPolicyLabel = nearbyNotifPolicy,
            preferentialNetworkEnabled = prefNetEnabled,
            preferentialNetworkConfigsCount = prefNetConfigsCount,
            globalUserRestrictionsCount = globalUserRestrictionsCount,
            diagnostics = diagnostics
        )
    }

    /**
     * Inspects [RestrictionsManager] application restrictions, per-admin bundles, and manifest entries.
     */
    fun inspectRestrictions(packageName: String = context.packageName): RestrictionsSnapshot {
        val rm = context.getSystemService(Context.RESTRICTIONS_SERVICE) as? RestrictionsManager
            ?: return RestrictionsSnapshot(
                hasRestrictionsProvider = false,
                appRestrictionsCount = 0,
                appRestrictionsSummary = emptyList(),
                perAdminBundlesCount = 0,
                manifestRestrictionsCount = 0,
                manifestRestrictionsSummary = emptyList(),
                localApprovalIntentAvailable = false,
                restrictionsReceiverClass = SampleRestrictionsReceiver::class.java.name,
                diagnostics = listOf("RestrictionsManager unavailable.")
            )

        val diagnostics = mutableListOf<String>()
        val hasProvider = runCatching { rm.hasRestrictionsProvider() }.getOrElse {
            diagnostics += "hasRestrictionsProvider: ${it.javaClass.simpleName}: ${it.message}"
            false
        }
        val appBundle: Bundle = runCatching { rm.applicationRestrictions }.getOrElse {
            diagnostics += "getApplicationRestrictions: ${it.javaClass.simpleName}: ${it.message}"
            Bundle.EMPTY
        }
        val perAdminCount = runCatching { rm.applicationRestrictionsPerAdmin.size }.getOrElse {
            diagnostics += "getApplicationRestrictionsPerAdmin: ${it.javaClass.simpleName}: ${it.message}"
            0
        }
        val manifestEntries = runCatching { rm.getManifestRestrictions(packageName).orEmpty() }.getOrElse {
            diagnostics += "getManifestRestrictions: ${it.javaClass.simpleName}: ${it.message}"
            emptyList()
        }
        val approvalIntent = runCatching { rm.createLocalApprovalIntent() }.getOrElse {
            diagnostics += "createLocalApprovalIntent: ${it.javaClass.simpleName}: ${it.message}"
            null
        }

        return RestrictionsSnapshot(
            hasRestrictionsProvider = hasProvider,
            appRestrictionsCount = appBundle.size(),
            appRestrictionsSummary = appBundle.keySet().map { key ->
                @Suppress("DEPRECATION")
                val value = appBundle.get(key)
                "$key=$value"
            },
            perAdminBundlesCount = perAdminCount,
            manifestRestrictionsCount = manifestEntries.size,
            manifestRestrictionsSummary = manifestEntries.map { "${it.key}: ${it.title ?: "Untitled"} (type=${it.type})" },
            localApprovalIntentAvailable = approvalIntent != null,
            restrictionsReceiverClass = SampleRestrictionsReceiver::class.java.name,
            diagnostics = diagnostics
        )
    }

    /**
     * Builds a local approval [Intent] from [RestrictionsManager.createLocalApprovalIntent] when available.
     */
    fun buildLocalApprovalIntent(): Intent? {
        val rm = context.getSystemService(Context.RESTRICTIONS_SERVICE) as? RestrictionsManager ?: return null
        return runCatching { rm.createLocalApprovalIntent() }.getOrNull()
    }

    /**
     * Inspects [PersistentDataBlockManager.isFactoryResetProtectionActive] (API 34+) and
     * [DeviceAdminReceiver] metadata/action constants.
     */
    fun inspectFrpAndAdminMetadata(): FrpAndAdminMetaSnapshot {
        val diagnostics = mutableListOf<String>()
        var frpActive: Boolean? = null
        val frpLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            queryFrpActiveApi34(diagnostics)?.also { frpActive = it }?.let { active ->
                if (active) "Active" else "Inactive"
            } ?: "Restricted / Unavailable"
        } else {
            diagnostics += "PersistentDataBlockManager.isFactoryResetProtectionActive requires API 34+."
            "Requires API 34+"
        }

        val actions = listOf(
            DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED,
            DeviceAdminReceiver.ACTION_DEVICE_ADMIN_DISABLED,
            DeviceAdminReceiver.ACTION_PASSWORD_CHANGED,
            DeviceAdminReceiver.ACTION_PASSWORD_FAILED,
            DeviceAdminReceiver.ACTION_PASSWORD_SUCCEEDED,
            DeviceAdminReceiver.ACTION_LOCK_TASK_ENTERING,
            DeviceAdminReceiver.ACTION_PROFILE_PROVISIONING_COMPLETE,
        )

        return FrpAndAdminMetaSnapshot(
            frpActive = frpActive,
            frpStatusLabel = frpLabel,
            deviceAdminMetaDataKey = DeviceAdminReceiver.DEVICE_ADMIN_META_DATA,
            deviceAdminActions = actions,
            diagnostics = diagnostics
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun queryFrpActiveApi34(diagnostics: MutableList<String>): Boolean? {
        val pdbm = context.getSystemService(Context.PERSISTENT_DATA_BLOCK_SERVICE) as? PersistentDataBlockManager
        if (pdbm == null) {
            diagnostics += "PersistentDataBlockManager service is null."
            return null
        }
        return try {
            pdbm.isFactoryResetProtectionActive
        } catch (e: SecurityException) {
            diagnostics += "isFactoryResetProtectionActive requires privileged FRP permission: ${e.message}"
            null
        } catch (e: Exception) {
            diagnostics += "isFactoryResetProtectionActive failed: ${e.javaClass.simpleName}: ${e.message}"
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun passwordComplexityLabel(complexity: Int): String = when (complexity) {
        DevicePolicyManager.PASSWORD_COMPLEXITY_NONE -> "None"
        DevicePolicyManager.PASSWORD_COMPLEXITY_LOW -> "Low"
        DevicePolicyManager.PASSWORD_COMPLEXITY_MEDIUM -> "Medium"
        DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH -> "High"
        else -> "Complexity ($complexity)"
    }

    private inline fun <T> guardDpmCall(
        label: String,
        diagnostics: MutableList<String>,
        block: () -> T
    ): T? = try {
        block()
    } catch (e: SecurityException) {
        diagnostics += "$label: SecurityException (${e.message})"
        null
    } catch (e: Exception) {
        diagnostics += "$label: ${e.javaClass.simpleName}: ${e.message}"
        null
    }
}
