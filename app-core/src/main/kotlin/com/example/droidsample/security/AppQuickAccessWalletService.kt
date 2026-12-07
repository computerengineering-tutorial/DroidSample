package com.example.droidsample.security

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.location.Location
import android.os.Build
import android.service.quickaccesswallet.GetWalletCardsCallback
import android.service.quickaccesswallet.GetWalletCardsRequest
import android.service.quickaccesswallet.GetWalletCardsResponse
import android.service.quickaccesswallet.QuickAccessWalletService
import android.service.quickaccesswallet.SelectWalletCardRequest
import android.service.quickaccesswallet.WalletCard
import android.service.quickaccesswallet.WalletServiceEvent
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Sample [QuickAccessWalletService] (API 30+) demonstrating `WalletCard.Builder`,
 * `GetWalletCardsResponse`, card selection callbacks, and `WalletServiceEvent` dispatch.
 */
@RequiresApi(Build.VERSION_CODES.R)
class AppQuickAccessWalletService : QuickAccessWalletService() {

    override fun onWalletCardsRequested(
        request: GetWalletCardsRequest,
        callback: GetWalletCardsCallback,
    ) {
        val card = buildWalletCard(
            context = this,
            cardId = "droidsample_card_1",
            label = "DroidSample Vault",
            isPayment = true,
            pendingIntent = targetActivityPendingIntent ?: gestureTargetActivityPendingIntent
                ?: createFallbackPendingIntent(this),
        )
        val cards = if (request.maxCards > 0) listOf(card) else emptyList()
        _lastEventLog.value = "Cards requested (max=${request.maxCards}, w=${request.cardWidthPx}x${request.cardHeightPx})"
        callback.onSuccess(GetWalletCardsResponse(cards, 0))
    }

    override fun onWalletCardSelected(request: SelectWalletCardRequest) {
        _lastEventLog.value = "Selected card: ${request.cardId}"
        runCatching {
            sendWalletServiceEvent(WalletServiceEvent(WalletServiceEvent.TYPE_NFC_PAYMENT_STARTED))
        }
    }

    override fun onWalletDismissed() {
        _lastEventLog.value = "Wallet dismissed"
    }

    companion object {
        private val _lastEventLog = MutableStateFlow("No wallet service events yet")

        /** Most recent event observed by [AppQuickAccessWalletService]. */
        val lastEventLog: StateFlow<String> = _lastEventLog.asStateFlow()

        /**
         * Builds a preview [WalletCardPreview] using `WalletCard.Builder` (API 30+).
         */
        fun buildPreviewCard(
            context: Context,
            cardId: String,
            label: String,
            isPayment: Boolean,
        ): WalletCardPreview {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                return WalletCardPreview(
                    isSupported = false,
                    cardId = cardId,
                    cardTypeLabel = "REQUIRES_API_30",
                    cardLabel = label,
                    contentDescription = "QuickAccessWallet requires Android 11 (API 30+)",
                    locationCount = 0,
                    hasSecondaryImage = false,
                )
            }
            return buildPreviewCardApi30(context, cardId, label, isPayment)
        }

        @RequiresApi(Build.VERSION_CODES.R)
        private fun buildPreviewCardApi30(
            context: Context,
            cardId: String,
            label: String,
            isPayment: Boolean,
        ): WalletCardPreview {
            val card = buildWalletCard(
                context = context,
                cardId = cardId,
                label = label,
                isPayment = isPayment,
                pendingIntent = createFallbackPendingIntent(context),
            )
            val typeLabel = when (card.cardType) {
                WalletCard.CARD_TYPE_PAYMENT -> "PAYMENT"
                WalletCard.CARD_TYPE_NON_PAYMENT -> "NON_PAYMENT"
                WalletCard.CARD_TYPE_UNKNOWN -> "UNKNOWN"
                else -> "TYPE_${card.cardType}"
            }
            val locations = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                card.cardLocations.size
            } else {
                0
            }
            val hasSecondary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                card.nonPaymentCardSecondaryImage != null
            } else {
                false
            }
            return WalletCardPreview(
                isSupported = true,
                cardId = card.cardId,
                cardTypeLabel = typeLabel,
                cardLabel = card.cardLabel?.toString() ?: label,
                contentDescription = card.contentDescription.toString(),
                locationCount = locations,
                hasSecondaryImage = hasSecondary,
            )
        }

        @RequiresApi(Build.VERSION_CODES.R)
        private fun buildWalletCard(
            context: Context,
            cardId: String,
            label: String,
            isPayment: Boolean,
            pendingIntent: PendingIntent,
        ): WalletCard {
            val cardBitmap = Bitmap.createBitmap(64, 40, Bitmap.Config.ARGB_8888)
            val cardImage = Icon.createWithBitmap(cardBitmap)
            val cardIcon = Icon.createWithResource(context, android.R.drawable.ic_lock_lock)
            val cardType = if (isPayment) {
                WalletCard.CARD_TYPE_PAYMENT
            } else {
                WalletCard.CARD_TYPE_NON_PAYMENT
            }

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                WalletCard.Builder(cardId, cardType, cardImage, "$label ($cardId)", pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                WalletCard.Builder(cardId, cardImage, "$label ($cardId)", pendingIntent)
            }

            builder
                .setCardIcon(cardIcon)
                .setCardLabel(label)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val sampleLoc = Location("droidsample").apply {
                    latitude = 37.422
                    longitude = -122.084
                }
                builder.setCardLocations(listOf(sampleLoc))
            }
            if (!isPayment && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                builder.setNonPaymentCardSecondaryImage(cardIcon)
            }
            return builder.build()
        }

        private fun createFallbackPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, context.javaClass).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getActivity(context, 0, intent, flags)
        }
    }
}
