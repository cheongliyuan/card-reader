package com.example.cardreader.emv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanDataTest {
    @Test
    fun track2ContainsPanAndExpiry() {
        val tlv = Tlv("57", false, "1234567890123456D29122011234567890F".hexToBytes())

        assertEquals("1234567890123456", tlv.panObservation()?.pan)
        assertEquals("2912", tlv.panObservation()?.expiry)
    }

    @Test
    fun directPanAndTrack2WithSamePanAreReportedAsSame() {
        val tlvs = listOf(
            Tlv("5A", false, "1234567890123456".hexToBytes()),
            Tlv("57", false, "1234567890123456D291220112345F".hexToBytes())
        )

        val comparison = tlvs.panComparison().pan

        assertEquals(2, comparison.fieldCount)
        assertTrue(comparison.sameValue)
        assertTrue(!comparison.differentValue)
        assertTrue(comparison.comment!!.contains("same"))
    }

    @Test
    fun sixDigitTag5F24ExpiryMatchesFourDigitTrack2Expiry() {
        val tlvs = listOf(
            Tlv("5F24", false, "311231".hexToBytes()),
            Tlv("57", false, "1234567890123456D311220112345F".hexToBytes())
        )

        val comparison = tlvs.panComparison().expiry

        assertEquals(2, comparison.fieldCount)
        assertTrue(comparison.sameValue)
        assertTrue(!comparison.differentValue)
    }

    @Test
    fun differentExpiryValuesAreReportedAsConflict() {
        val tlvs = listOf(
            Tlv("5F24", false, "291220".hexToBytes()),
            Tlv("57", false, "1234567890123456D301231112345F".hexToBytes())
        )

        val comparison = tlvs.panComparison().expiry

        assertEquals(2, comparison.fieldCount)
        assertTrue(comparison.differentValue)
        assertTrue(comparison.comment!!.contains("different"))
    }

    @Test
    fun panFieldsSortBeforeExpiryAndOtherFields() {
        val tlvs = listOf(
            Tlv("50", false, byteArrayOf()),
            Tlv("5F24", false, byteArrayOf()),
            Tlv("5A", false, byteArrayOf()),
            Tlv("57", false, byteArrayOf())
        )

        assertEquals(listOf("5A", "57", "5F24", "50"), tlvs.sortedForDump().map { it.tag })
    }

    @Test
    fun displayFieldsSortAlphabeticallyByTagName() {
        val tlvs = listOf(
            Tlv("57", false, byteArrayOf()),
            Tlv("5A", false, byteArrayOf()),
            Tlv("50", false, byteArrayOf()),
            Tlv("5F24", false, byteArrayOf())
        )

        assertEquals(
            listOf("5F24", "50", "5A", "57"),
            tlvs.sortedByTagName().map { it.tag }
        )
    }

}
