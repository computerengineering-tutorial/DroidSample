package com.example.droidsample.localnet

import android.content.Context
import android.net.wifi.WifiManager
import android.net.wifi.hotspot2.omadm.PpsMoParser
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Snapshot of hardware Wi-Fi frequency band support queried from [WifiManager].
 *
 * @property isWifiManagerAvailable Whether the [WifiManager] system service is available.
 * @property is24GHzSupported Whether the 2.4 GHz band is supported ([WifiManager.is24GHzBandSupported]).
 * @property is5GHzSupported Whether the 5 GHz band is supported ([WifiManager.is5GHzBandSupported]).
 * @property is6GHzSupported Whether the 6 GHz (Wi-Fi 6E) band is supported on API 30+ ([WifiManager.is6GHzBandSupported]).
 * @property is60GHzSupported Whether the 60 GHz (802.11ad/ay) band is supported on API 31+ ([WifiManager.is60GHzBandSupported]).
 * @property error Optional error description if querying band support failed.
 */
data class WifiBandSupportSnapshot(
    val isWifiManagerAvailable: Boolean,
    val is24GHzSupported: Boolean = false,
    val is5GHzSupported: Boolean = false,
    val is6GHzSupported: Boolean = false,
    val is60GHzSupported: Boolean = false,
    val error: String? = null,
)

/**
 * Result of parsing an OMA DM Passpoint PerProviderSubscription (PPS) Management Object
 * via [PpsMoParser.parseMoText] (API 26+).
 *
 * @property isSupportedApi Whether the device meets the minimum API 26 requirement for [PpsMoParser].
 * @property parsedSuccessfully Whether [PpsMoParser.parseMoText] returned a non-null configuration.
 * @property fqdn Home Service Provider FQDN extracted from [android.net.wifi.hotspot2.pps.HomeSp.getFqdn].
 * @property friendlyName Home Service Provider friendly name from [android.net.wifi.hotspot2.pps.HomeSp.getFriendlyName].
 * @property realm Credential realm extracted from [android.net.wifi.hotspot2.pps.Credential.getRealm].
 * @property uniqueId Unique Passpoint configuration identifier from [android.net.wifi.hotspot2.PasspointConfiguration.getUniqueId].
 * @property isOsuProvisioned Whether the configuration is OSU-provisioned.
 * @property summary Human-readable summary of the parsed Passpoint MO.
 * @property error Optional error message if parsing failed or API level is unsupported.
 */
data class PpsMoParseResult(
    val isSupportedApi: Boolean,
    val parsedSuccessfully: Boolean = false,
    val fqdn: String = "",
    val friendlyName: String = "",
    val realm: String = "",
    val uniqueId: String = "",
    val isOsuProvisioned: Boolean = false,
    val summary: String = "",
    val error: String? = null,
)

/**
 * Helper for probing [WifiManager] 2.4/5/6/60 GHz hardware band capabilities and parsing
 * OMA DM Passpoint PPS Management Object XML payloads via [PpsMoParser].
 *
 * @property context Application or activity [Context] used to resolve [WifiManager].
 */
class WifiBandAndPasspointLab(private val context: Context) {
    private val appContext = context.applicationContext

    /**
     * Queries [WifiManager] for 2.4 GHz, 5 GHz, 6 GHz (API 30+), and 60 GHz (API 31+) band support.
     */
    fun probeWifiBandSupport(): WifiBandSupportSnapshot {
        val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return WifiBandSupportSnapshot(
                isWifiManagerAvailable = false,
                error = "WifiManager system service unavailable",
            )
        return try {
            val band24 = wifiManager.is24GHzBandSupported
            val band5 = wifiManager.is5GHzBandSupported
            val band6 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                wifiManager.is6GHzBandSupported
            } else {
                false
            }
            val band60 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                wifiManager.is60GHzBandSupported
            } else {
                false
            }
            WifiBandSupportSnapshot(
                isWifiManagerAvailable = true,
                is24GHzSupported = band24,
                is5GHzSupported = band5,
                is6GHzSupported = band6,
                is60GHzSupported = band60,
            )
        } catch (t: Throwable) {
            WifiBandSupportSnapshot(
                isWifiManagerAvailable = true,
                error = "${t::class.simpleName}: ${t.message}",
            )
        }
    }

    /**
     * Parses an OMA DM PPS Management Object XML string into a [PpsMoParseResult] using
     * [PpsMoParser.parseMoText] on Android 8.0 (API 26+).
     *
     * @param moText Raw OMA DM SyncML/MgmtTree XML payload describing a Passpoint subscription.
     */
    fun parsePasspointMoText(moText: String = SAMPLE_PPS_MO_XML): PpsMoParseResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return PpsMoParseResult(
                isSupportedApi = false,
                error = "PpsMoParser requires Android 8.0 (API 26+)",
            )
        }
        return parsePasspointMoTextApi26(moText)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun parsePasspointMoTextApi26(moText: String): PpsMoParseResult {
        return try {
            val config = PpsMoParser.parseMoText(moText)
                ?: return PpsMoParseResult(
                    isSupportedApi = true,
                    parsedSuccessfully = false,
                    summary = "PpsMoParser.parseMoText returned null",
                    error = "Invalid or incomplete Passpoint PPS MO XML payload",
                )
            val fqdn = config.homeSp?.fqdn.orEmpty()
            val friendlyName = config.homeSp?.friendlyName.orEmpty()
            val realm = config.credential?.realm.orEmpty()
            val uniqueId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                config.uniqueId.orEmpty()
            } else {
                ""
            }
            val isOsu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                config.isOsuProvisioned
            } else {
                false
            }
            PpsMoParseResult(
                isSupportedApi = true,
                parsedSuccessfully = true,
                fqdn = fqdn,
                friendlyName = friendlyName,
                realm = realm,
                uniqueId = uniqueId,
                isOsuProvisioned = isOsu,
                summary = "Parsed Passpoint MO: fqdn=$fqdn, realm=$realm, friendlyName=$friendlyName",
            )
        } catch (t: Throwable) {
            PpsMoParseResult(
                isSupportedApi = true,
                parsedSuccessfully = false,
                error = "${t::class.simpleName}: ${t.message}",
            )
        }
    }

    companion object {
        /** Sample OMA DM PerProviderSubscription Management Object XML for Passpoint testing. */
        const val SAMPLE_PPS_MO_XML: String = """<MgmtTree xmlns="syncml:dmddf1.2">
  <VerDTD>1.2</VerDTD>
  <Node>
    <NodeName>PerProviderSubscription</NodeName>
    <Node>
      <NodeName>r1</NodeName>
      <Node>
        <NodeName>HomeSP</NodeName>
        <Node>
          <NodeName>FriendlyName</NodeName>
          <Value>DroidSample Passpoint</Value>
        </Node>
        <Node>
          <NodeName>FQDN</NodeName>
          <Value>passpoint.droidsample.example</Value>
        </Node>
      </Node>
      <Node>
        <NodeName>Credential</NodeName>
        <Node>
          <NodeName>Realm</NodeName>
          <Value>passpoint.droidsample.example</Value>
        </Node>
        <Node>
          <NodeName>UsernamePassword</NodeName>
          <Node>
            <NodeName>Username</NodeName>
            <Value>droidsample-user</Value>
          </Node>
          <Node>
            <NodeName>Password</NodeName>
            <Value>ZHJvaWRzYW1wbGUtcGFzcw==</Value>
          </Node>
          <Node>
            <NodeName>EAPMethod</NodeName>
            <Node>
              <NodeName>EAPType</NodeName>
              <Value>21</Value>
            </Node>
            <Node>
              <NodeName>InnerMethod</NodeName>
              <Value>MS-CHAP-V2</Value>
            </Node>
          </Node>
        </Node>
      </Node>
    </Node>
  </Node>
</MgmtTree>"""
    }
}
