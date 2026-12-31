package com.example.droidsample.telephony

import android.content.Context
import android.telephony.TelephonyManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Unified, tutorial-grade snapshot combining a SIM slot's subscription metadata,
 * subscription-scoped [TelephonyManager] network operator info, and carrier config.
 */
data class SimSlotSnapshot(
    val subscription: SimSubscriptionData,
    val scopedNetworkOperatorName: String?,
    val scopedNetworkOperatorNumeric: String?,
    val isSimReady: Boolean,
    val simState: Int,
    val carrierConfig: CarrierConfigSummary,
) {
    /** True when this slot is configured as default for any of Voice, SMS, or Data. */
    val hasAnyDefaultRole: Boolean
        get() = subscription.isDefaultVoice || subscription.isDefaultSms || subscription.isDefaultData
}

/**
 * Reactive monitor exposing per-slot [SimSlotSnapshot] updates by combining
 * [SubscriptionInfoManager.subscriptionsFlow] with subscription-scoped [TelephonyManager]
 * and [CarrierConfigHelper].
 */
class SimSlotMonitor(private val context: Context) {

    private val subscriptionManager = SubscriptionInfoManager(context)
    private val baseTelephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    /**
     * Emits an updated list of [SimSlotSnapshot] objects whenever active SIM subscriptions change.
     */
    fun observeSimSlots(): Flow<List<SimSlotSnapshot>> =
        subscriptionManager.subscriptionsFlow().map { state ->
            state.activeSubscriptions.map { sim ->
                val scopedTm = baseTelephonyManager?.let { tm ->
                    runCatching { tm.createForSubscriptionId(sim.subscriptionId) }.getOrNull()
                }
                val simState = scopedTm?.simState ?: TelephonyManager.SIM_STATE_UNKNOWN
                SimSlotSnapshot(
                    subscription = sim,
                    scopedNetworkOperatorName = scopedTm?.networkOperatorName?.takeIf { it.isNotBlank() },
                    scopedNetworkOperatorNumeric = scopedTm?.networkOperator?.takeIf { it.isNotBlank() },
                    isSimReady = simState == TelephonyManager.SIM_STATE_READY,
                    simState = simState,
                    carrierConfig = CarrierConfigHelper.getCarrierConfig(context, sim.subscriptionId),
                )
            }
        }
}
