package com.example.droidsample.ui.telephony

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephony.PhoneNumberHelper
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Displays the device's line 1 phone number, an interactive multi-format phone number formatter,
 * a loose/strict number comparison tool, and extended PhoneNumberUtils/BCD/TTS diagnostics.
 */
@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneNumberView(
    deviceLine1Number: String?,
    detectedCountryIso: String,
    modifier: Modifier = Modifier,
) {
    var inputNumber by remember { mutableStateOf("6502530000") }
    var selectedIso by remember { mutableStateOf(detectedCountryIso) }
    var compareNum1 by remember { mutableStateOf("+1 650 253 0000") }
    var compareNum2 by remember { mutableStateOf("650-253-0000") }

    val formattedResult = remember(inputNumber, selectedIso) { PhoneNumberHelper.formatComprehensive(inputNumber, selectedIso) }
    val directCallingCode = remember(selectedIso) { PhoneNumberHelper.getCountryCallingCode(selectedIso) }
    val directE164 = remember(inputNumber, selectedIso) { PhoneNumberHelper.formatE164(inputNumber, selectedIso) }
    val directInternational = remember(inputNumber, selectedIso) { PhoneNumberHelper.formatInternational(inputNumber, selectedIso) }
    val directNational = remember(inputNumber, selectedIso) { PhoneNumberHelper.formatNational(inputNumber, selectedIso) }
    val directNormalized = remember(inputNumber) { PhoneNumberHelper.normalizeNumber(inputNumber) }
    val strippedSeparators = remember(inputNumber) { PhoneNumberHelper.stripSeparators(inputNumber) }
    val isGlobalValid = remember(inputNumber) { PhoneNumberHelper.isGlobalPhoneNumber(inputNumber) }
    val isLooseMatch = remember(compareNum1, compareNum2) { PhoneNumberHelper.compareNumbers(compareNum1, compareNum2, useStrict = false) }
    val isStrictMatch = remember(compareNum1, compareNum2) { PhoneNumberHelper.compareNumbers(compareNum1, compareNum2, useStrict = true) }
    val extendedDiag = remember(inputNumber, compareNum2, selectedIso) {
        PhoneNumberHelper.inspectExtendedPhoneNumberUtils(inputNumber, compareNum2, selectedIso)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Device Line 1 Number",
                subtitle = if (deviceLine1Number != null) "Tap the number row to copy" else "Carrier may restrict or omit MSISDN",
                icon = Icons.Default.Phone,
                tone = if (deviceLine1Number != null) LabTone.PRIMARY else LabTone.NEUTRAL,
                badge = {
                    LabStatusBadge(
                        text = if (deviceLine1Number != null) "Provisioned" else "Unavailable",
                        tone = if (deviceLine1Number != null) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabKeyValueRow(
                    label = "MSISDN / Line 1",
                    value = deviceLine1Number ?: "Not Provisioned / Restricted",
                    monospace = true,
                    copyable = deviceLine1Number != null,
                )
            }
        }

        item {
            LabSectionCard(title = "Interactive Phone Formatter & E.164") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTextField(inputNumber, { inputNumber = it }, "Phone Number", monospace = true, modifier = Modifier.weight(0.7f))
                    LabTextField(selectedIso, { selectedIso = it.uppercase() }, "Country ISO", monospace = true, modifier = Modifier.weight(0.3f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (directCallingCode ?: formattedResult.countryCallingCode)?.let {
                        LabStatusBadge("Calling Code: $it", tone = LabTone.INFO)
                    }
                    val validGlobal = isGlobalValid || formattedResult.isValidGlobal
                    LabStatusBadge(
                        if (validGlobal) "Valid Global Number" else "Unverified Structure",
                        tone = if (validGlobal) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                }
                HorizontalDivider()
                LabKeyValueList(
                    "Raw Input (${formattedResult.countryIso})" to formattedResult.rawInput.ifEmpty { "(empty)" },
                    "ITU-T E.164 Format" to (formattedResult.e164 ?: directE164 ?: "Unable to parse into E.164"),
                    "International Format" to formattedResult.international.ifEmpty { directInternational.ifEmpty { "N/A" } },
                    "National Format" to formattedResult.national.ifEmpty { directNational.ifEmpty { "N/A" } },
                    "Normalized Digits" to formattedResult.normalized.ifEmpty { directNormalized.ifEmpty { "N/A" } },
                    "Stripped Separators" to strippedSeparators.ifEmpty { "N/A" },
                    monospace = true,
                    copyable = true,
                )
            }
        }

        item {
            LabSectionCard(title = "Phone Number Equality Matcher", icon = Icons.AutoMirrored.Filled.CompareArrows) {
                LabTextField(compareNum1, { compareNum1 = it }, "Number 1", monospace = true)
                LabTextField(compareNum2, { compareNum2 = it }, "Number 2", monospace = true)
                HorizontalDivider()
                LabBooleanList(
                    "Loose Comparison (PhoneNumberUtils.compare)" to isLooseMatch,
                    "Strict Comparison (compareStrictly)" to isStrictMatch,
                    trueLabel = "Match",
                    falseLabel = "Different",
                )
            }
        }

        item {
            LabCollapsibleSection(title = "Extended PhoneNumberUtils & BCD / TTS", initialExpanded = false) {
                LabKeyValueList(
                    "convertKeypadLettersToDigits" to extendedDiag.keypadConverted,
                    "extractNetworkPortion" to extendedDiag.networkPortion,
                    "extractPostDialPortion" to extendedDiag.postDialPortion.ifBlank { "(none)" },
                    "formatNumberToRFC3966" to (extendedDiag.rfc3966Uri ?: "N/A"),
                    "getFormatTypeForLocale" to "${extendedDiag.formatTypeLabel} (type=${extendedDiag.formatTypeForLocale})",
                    "replaceUnicodeDigits" to extendedDiag.unicodeDigitsReplaced,
                    "calledPartyBCDToString" to extendedDiag.bcdRoundTrip,
                    "calledPartyBCDFragmentToString" to extendedDiag.bcdFragmentRoundTrip,
                    "TTS Span / Spannable" to extendedDiag.ttsSpanSummary,
                    "toCallerIDMinMatch" to (extendedDiag.callerIdMinMatch ?: "N/A"),
                    "getStrippedReversed" to (extendedDiag.strippedReversed ?: "N/A"),
                    "areSamePhoneNumber (API 31+)" to (extendedDiag.areSameNumberApi31?.toString() ?: "Requires API 31+"),
                    "Dial Constants" to extendedDiag.dialConstantsSummary,
                    "Char & Address Checks" to "sms=${extendedDiag.isWellFormedSmsAddress}, wps=${extendedDiag.isWpsCallNumber}, dialable=${extendedDiag.isFirstCharDialable}, reallyDialable=${extendedDiag.isFirstCharReallyDialable}, 12Key=${extendedDiag.isFirstChar12Key}, isoDigit=${extendedDiag.isFirstCharIsoDigit}, nonSep=${extendedDiag.isFirstCharNonSeparator}, postDial=${extendedDiag.isFirstCharStartsPostDial}",
                    monospace = true,
                    copyable = true,
                )
            }
        }
    }
}
