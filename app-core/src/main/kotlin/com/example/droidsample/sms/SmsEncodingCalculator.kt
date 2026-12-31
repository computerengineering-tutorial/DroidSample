package com.example.droidsample.sms

/**
 * Pure Kotlin SMS encoding and segment calculator (zero Android dependencies).
 *
 * Designed as a clean, unit-testable reference for how GSM 03.38 (7-bit) and
 * UCS-2 (16-bit Unicode) SMS segmentation works:
 * - GSM 7-bit single SMS: 160 septets; multipart: 153 septets/segment (7 septets used by UDH).
 * - GSM 7-bit extension chars (`^ { } \ [ ~ ] | €`): count as **2 septets** each.
 * - UCS-2 single SMS: 70 UTF-16 code units; multipart: 67 code units/segment (6-byte UDH).
 */
object SmsEncodingCalculator {

    const val GSM_SINGLE_LIMIT = 160
    const val GSM_MULTIPART_LIMIT = 153
    const val UCS2_SINGLE_LIMIT = 70
    const val UCS2_MULTIPART_LIMIT = 67

    private val GSM_BASIC_CHARS: Set<Char> = buildSet {
        val basic = "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001BÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡" +
            "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
        basic.forEach(::add)
    }

    /** Extension table characters that consume an escape septet (total weight = 2). */
    val GSM_EXTENSION_CHARS: Set<Char> = setOf('^', '{', '}', '\\', '[', '~', ']', '|', '€')

    /**
     * Returns `true` if [text] contains any character outside the GSM 7-bit default/extension tables.
     */
    fun requiresUnicode(text: String): Boolean =
        text.any { it !in GSM_BASIC_CHARS && it !in GSM_EXTENSION_CHARS }

    /**
     * Calculates encoding type, effective character/septet weight, total SMS segment count,
     * and remaining capacity in the current segment.
     */
    fun calculate(text: String): SmsEncodingInfo {
        if (text.isEmpty()) {
            return SmsEncodingInfo(
                isUnicode = false,
                characterCount = 0,
                segmentCount = 1,
                remainingInCurrentSegment = GSM_SINGLE_LIMIT,
                encodingName = "GSM 7-bit",
                segmentLimit = GSM_SINGLE_LIMIT,
            )
        }

        val isUnicode = requiresUnicode(text)
        val singleLimit = if (isUnicode) UCS2_SINGLE_LIMIT else GSM_SINGLE_LIMIT
        val multipartLimit = if (isUnicode) UCS2_MULTIPART_LIMIT else GSM_MULTIPART_LIMIT
        val weight = if (isUnicode) {
            text.length // UTF-16 code units (emojis as surrogate pairs count as 2)
        } else {
            text.sumOf { ch -> if (ch in GSM_EXTENSION_CHARS) 2 else 1 }
        }

        val segmentCount = if (weight <= singleLimit) {
            1
        } else {
            (weight + multipartLimit - 1) / multipartLimit
        }
        val activeLimit = if (segmentCount <= 1) singleLimit else multipartLimit
        val usedInCurrent = if (segmentCount <= 1) {
            weight
        } else {
            weight - (segmentCount - 1) * multipartLimit
        }

        return SmsEncodingInfo(
            isUnicode = isUnicode,
            characterCount = weight,
            segmentCount = segmentCount,
            remainingInCurrentSegment = (activeLimit - usedInCurrent).coerceAtLeast(0),
            encodingName = if (isUnicode) "UCS-2 (Unicode)" else "GSM 7-bit",
            segmentLimit = activeLimit,
        )
    }
}
