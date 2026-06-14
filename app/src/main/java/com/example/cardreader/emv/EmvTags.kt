package com.example.cardreader.emv

/**
 * Friendly names for the EMV tags most commonly seen during a contactless
 * read, and the ones that end up in ISO 8583 field 55 (ICC Data).
 */
val EMV_TAG_NAMES: Map<String, String> = mapOf(
    "4F" to "Application Identifier (AID)",
    "50" to "Application Label",
    "57" to "Track 2 Equivalent Data",
    "5A" to "Application PAN",
    "5F20" to "Cardholder Name",
    "5F24" to "Application Expiration Date",
    "5F25" to "Application Effective Date",
    "5F28" to "Issuer Country Code",
    "5F2A" to "Transaction Currency Code",
    "5F30" to "Service Code",
    "5F34" to "Application PAN Sequence Number",
    "61" to "Application Template",
    "6F" to "FCI Template",
    "70" to "Record Template",
    "77" to "Response Message Template Format 2",
    "80" to "Response Message Template Format 1",
    "82" to "Application Interchange Profile (AIP)",
    "83" to "Command Template",
    "84" to "Dedicated File (DF) Name",
    "87" to "Application Priority Indicator",
    "88" to "Short File Identifier (SFI)",
    "8E" to "Cardholder Verification Method (CVM) List",
    "93" to "Signed Static Application Data",
    "94" to "Application File Locator (AFL)",
    "95" to "Terminal Verification Results (TVR)",
    "9A" to "Transaction Date",
    "9C" to "Transaction Type",
    "9F02" to "Amount, Authorized",
    "9F03" to "Amount, Other",
    "9F07" to "Application Usage Control",
    "9F08" to "Application Version Number",
    "9F0D" to "Issuer Action Code - Default",
    "9F0E" to "Issuer Action Code - Denial",
    "9F0F" to "Issuer Action Code - Online",
    "9F10" to "Issuer Application Data",
    "9F1A" to "Terminal Country Code",
    "9F26" to "Application Cryptogram",
    "9F27" to "Cryptogram Information Data",
    "9F33" to "Terminal Capabilities",
    "9F34" to "Cardholder Verification Method (CVM) Results",
    "9F35" to "Terminal Type",
    "9F36" to "Application Transaction Counter (ATC)",
    "9F37" to "Unpredictable Number",
    "9F38" to "Processing Options Data Object List (PDOL)",
    "9F42" to "Application Currency Code",
    "9F4A" to "Static Data Authentication Tag List",
    "9F66" to "Terminal Transaction Qualifiers (TTQ)",
    "A5" to "FCI Proprietary Template",
    "BF0C" to "FCI Issuer Discretionary Data"
)

/** Tags that are typically forwarded to the issuer as ISO 8583 field 55 (ICC Data). */
val FIELD_55_TAGS: Set<String> = setOf(
    "9F26", "9F27", "9F10", "9F37", "9F36", "95", "9A", "9C",
    "9F02", "9F03", "9F1A", "5F2A", "82", "9F34", "9F33",
    "9F35", "9F40", "9F1E", "84", "9F09"
)

fun tagName(tag: String): String = EMV_TAG_NAMES[tag] ?: "Unknown tag"
