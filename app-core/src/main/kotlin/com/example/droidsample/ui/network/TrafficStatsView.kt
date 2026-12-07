package com.example.droidsample.ui.network

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.droidsample.network.RealTimeTrafficRate
import com.example.droidsample.network.TrafficSnapshot
import com.example.droidsample.network.TrafficStatsHelper
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabTone

/**
 * Traffic statistics screen displaying real-time speed rates and cumulative network counters.
 */
@Composable
fun TrafficStatsView(
    rate: RealTimeTrafficRate,
    snapshot: TrafficSnapshot,
    modifier: Modifier = Modifier,
) {
    val rxBits = TrafficStatsHelper.formatBitsPerSecond(rate.rxBytesPerSec * 8)
    val txBits = TrafficStatsHelper.formatBitsPerSecond(rate.txBytesPerSec * 8)

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Real-Time System Speed",
            subtitle = "RX $rxBits • TX $txBits",
            metrics = listOf(
                LabMetric("Download (RX)", rate.rxSpeedFormatted, Icons.Default.ArrowDownward, LabTone.PRIMARY),
                LabMetric("Upload (TX)", rate.txSpeedFormatted, Icons.Default.ArrowUpward, LabTone.INFO),
            ),
            columns = 2,
        )

        LabInfoSection(
            title = "This Application (UID Process)",
            icon = Icons.Default.PhoneAndroid,
            monospace = true,
            items = arrayOf(
                "Live App Rate" to "↓ ${rate.uidRxSpeedFormatted}  ↑ ${rate.uidTxSpeedFormatted}",
                "App Raw Rate (B/s)" to "↓ ${rate.uidRxBytesPerSec} B/s  ↑ ${rate.uidTxBytesPerSec} B/s",
                "App Session Totals" to "↓ ${TrafficStatsHelper.formatBytes(rate.uidTotalRxBytes)}  ↑ ${TrafficStatsHelper.formatBytes(rate.uidTotalTxBytes)}",
                "Data Received (RX)" to TrafficStatsHelper.formatBytes(snapshot.uidRxBytes),
                "Data Transmitted (TX)" to TrafficStatsHelper.formatBytes(snapshot.uidTxBytes),
                "Packets Processed" to "↓ ${TrafficStatsHelper.formatPackets(snapshot.uidRxPackets)}  ↑ ${TrafficStatsHelper.formatPackets(snapshot.uidTxPackets)}",
            ),
        )

        LabInfoSection(
            title = "Cellular / Mobile Network Usage",
            icon = Icons.Default.DataUsage,
            monospace = true,
            items = arrayOf(
                "Mobile Received (RX)" to TrafficStatsHelper.formatBytes(snapshot.mobileRxBytes),
                "Mobile Sent (TX)" to TrafficStatsHelper.formatBytes(snapshot.mobileTxBytes),
                "Mobile Packets" to "↓ ${TrafficStatsHelper.formatPackets(snapshot.mobileRxPackets)}  ↑ ${TrafficStatsHelper.formatPackets(snapshot.mobileTxPackets)}",
            ),
        )

        LabInfoSection(
            title = "Total System Since Boot",
            icon = Icons.Default.Public,
            monospace = true,
            items = arrayOf(
                "System Inbound (RX)" to TrafficStatsHelper.formatBytes(snapshot.totalRxBytes),
                "System Outbound (TX)" to TrafficStatsHelper.formatBytes(snapshot.totalTxBytes),
                "Total Packets" to "↓ ${TrafficStatsHelper.formatPackets(snapshot.totalRxPackets)}  ↑ ${TrafficStatsHelper.formatPackets(snapshot.totalTxPackets)}",
            ),
        )
    }
}
