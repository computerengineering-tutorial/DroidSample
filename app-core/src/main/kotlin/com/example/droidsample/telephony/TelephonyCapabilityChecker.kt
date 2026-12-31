package com.example.droidsample.telephony

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Snapshot of every permission, system role, and hardware capability relevant to
 * Calling, SMS, and SIM/Telephony features.
 *
 * Serves as a single source of truth so tutorial readers and UI layers can immediately
 * see *why* a given API succeeds or returns restricted data.
 */
data class TelephonyCapabilityMatrix(
    val apiLevel: Int,
    val hasTelephonyHardware: Boolean,
    val hasEuiccFeature: Boolean,
    val hasReadPhoneState: Boolean,
    val hasReadPhoneNumbers: Boolean,
    val hasCallPhone: Boolean,
    val hasReadCallLog: Boolean,
    val hasManageOwnCalls: Boolean,
    val hasSendSms: Boolean,
    val hasReadSms: Boolean,
    val hasReceiveSms: Boolean,
    val hasFineLocation: Boolean,
    val isDefaultDialer: Boolean,
    val isDefaultSmsApp: Boolean,
    val hasCarrierPrivileges: Boolean,
) {
    /** True when the app can read active SIM subscription metadata. */
    val canInspectSubscriptions: Boolean
        get() = hasReadPhoneState

    /** True when the app can inspect nearby physical cell tower IDs (PCI, TAC, CI/NCI). */
    val canScanCellTowers: Boolean
        get() = hasFineLocation && hasTelephonyHardware

    /** True when the app can place direct cellular calls without opening the system dialer. */
    val canPlaceDirectCalls: Boolean
        get() = hasCallPhone && hasTelephonyHardware

    /** True when the app can write/delete rows in the system SMS provider database. */
    val canWriteSmsDatabase: Boolean
        get() = isDefaultSmsApp

    /** True when the app can query restricted hardware IDs (IMEI, IMSI, ICCID). */
    val canReadRestrictedIdentifiers: Boolean
        get() = hasCarrierPrivileges || apiLevel < Build.VERSION_CODES.Q
}

/**
 * Centralized permission, role, and hardware checker for Calling, SMS, and SIM APIs.
 */
object TelephonyCapabilityChecker {

    /**
     * Evaluates and returns the live [TelephonyCapabilityMatrix] for [context].
     */
    fun inspect(context: Context): TelephonyCapabilityMatrix {
        val pm = context.packageManager
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val hasEuicc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC)
        } else {
            false
        }
        val manageOwnCalls = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            isGranted(context, Manifest.permission.MANAGE_OWN_CALLS)
        } else {
            true
        }
        val hasCarrierPrivs = runCatching { tm?.hasCarrierPrivileges() == true }.getOrDefault(false)

        return TelephonyCapabilityMatrix(
            apiLevel = Build.VERSION.SDK_INT,
            hasTelephonyHardware = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY),
            hasEuiccFeature = hasEuicc,
            hasReadPhoneState = isGranted(context, Manifest.permission.READ_PHONE_STATE),
            hasReadPhoneNumbers = isGranted(context, Manifest.permission.READ_PHONE_NUMBERS),
            hasCallPhone = isGranted(context, Manifest.permission.CALL_PHONE),
            hasReadCallLog = isGranted(context, Manifest.permission.READ_CALL_LOG),
            hasManageOwnCalls = manageOwnCalls,
            hasSendSms = isGranted(context, Manifest.permission.SEND_SMS),
            hasReadSms = isGranted(context, Manifest.permission.READ_SMS),
            hasReceiveSms = isGranted(context, Manifest.permission.RECEIVE_SMS),
            hasFineLocation = isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION),
            isDefaultDialer = isRoleHeldOrPackage(context, RoleManager.ROLE_DIALER),
            isDefaultSmsApp = isDefaultSms(context),
            hasCarrierPrivileges = hasCarrierPrivs,
        )
    }

    private fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun isRoleHeldOrPackage(context: Context, role: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            return roleManager?.isRoleHeld(role) == true
        }
        return false
    }

    private fun isDefaultSms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    }
}
