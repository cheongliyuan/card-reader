package com.example.cardreader.emv

/** A PAN and/or expiry value extracted from one card data field. */
data class PanObservation(
    val tag: String,
    val pan: String? = null,
    val expiry: String? = null,
    /** Expiry normalized to YYMM so it can be compared with Track 2 data. */
    val expiryForComparison: String? = expiry?.take(4)
)

/** Comparison details for one value that may appear in several card fields. */
data class PanValueComparison(
    val fieldCount: Int,
    val fields: List<String>,
    val values: List<String>,
    val sameValue: Boolean,
    val differentValue: Boolean,
    val comment: String?
)

data class PanComparison(
    val pan: PanValueComparison,
    val expiry: PanValueComparison
)

private val PAN_AND_EXPIRY_TAGS = setOf("56", "57", "9F6B")

/** Tags carrying PAN-related data are shown before unrelated TLVs. */
fun List<Tlv>.sortedForDump(): List<Tlv> = sortedBy { tlv ->
    when (tlv.tag) {
        "5A" -> 0
        in PAN_AND_EXPIRY_TAGS -> 1
        "5F34" -> 2
        "5F24" -> 3
        else -> 4
    }
}

/** Extracts PAN/expiry values from the common EMV fields that carry them. */
fun Tlv.panObservation(): PanObservation? = when (tag) {
    "5A" -> PanObservation(tag, value.toHex().trimEnd('F'))
    // Tag 5F24 is YYMMDD; Track 1/2 expiry data uses YYMM.
    "5F24" -> PanObservation(tag, expiry = value.toHex())
    "57", "9F6B" -> parseTrack2(value)?.let { (pan, expiry) ->
        PanObservation(tag, pan, expiry)
    }

    "56" -> parseTrack1(value)?.let { (pan, expiry) ->
        PanObservation(tag, pan, expiry)
    }

    else -> null
}

fun List<Tlv>.panComparison(): PanComparison {
    val observations = mapNotNull { it.panObservation() }
    return PanComparison(
        pan = compareValues(observations.mapNotNull { observation ->
            observation.pan?.let { it to observation.tag }
        }, "PAN"),
        expiry = compareValues(observations.mapNotNull { observation ->
            observation.expiryForComparison?.let { it to observation.tag }
        }, "PAN expiry")
    )
}

private fun compareValues(values: List<Pair<String, String>>, label: String): PanValueComparison {
    val distinctValues = values.map { it.first }.distinct()
    val hasMultipleFields = values.size >= 2
    val sameValue = hasMultipleFields && distinctValues.size == 1
    val differentValue = hasMultipleFields && distinctValues.size > 1
    val comment = when {
        sameValue -> "$label found in ${values.size} fields and the values are the same."
        differentValue -> "WARNING: $label found in ${values.size} fields with different values."
        else -> null
    }
    return PanValueComparison(
        fieldCount = values.size,
        fields = values.map { it.second },
        values = distinctValues,
        sameValue = sameValue,
        differentValue = differentValue,
        comment = comment
    )
}

private fun parseTrack2(value: ByteArray): Pair<String, String?>? {
    val text = value.toHex()
    val separator = text.indexOf('D')
    if (separator <= 0) return null

    val pan = text.substring(0, separator)
    val remainder = text.substring(separator + 1)
    val expiry = remainder.takeIf { it.length >= 4 }?.take(4)
    return pan to expiry
}

private fun parseTrack1(value: ByteArray): Pair<String, String?>? {
    val text = value.toString(Charsets.ISO_8859_1).removePrefix("%B")
    val firstSeparator = text.indexOf('^')
    val secondSeparator = text.indexOf('^', firstSeparator + 1)
    if (firstSeparator <= 0 || secondSeparator < 0) return null

    val pan = text.substring(0, firstSeparator)
    val expiry = text.substring(secondSeparator + 1).takeIf { it.length >= 4 }?.take(4)
    return pan to expiry
}
