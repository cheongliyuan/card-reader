package com.example.cardreader.emv

/**
 * A single BER-TLV element. [children] is populated only for constructed tags
 * (templates like 6F, A5, 70, 77, 61...), which EMV uses to nest data objects.
 */
data class Tlv(
    val tag: String,
    val constructed: Boolean,
    val value: ByteArray,
    val children: List<Tlv> = emptyList()
)

/**
 * Parses a buffer of one or more concatenated BER-TLV elements, as returned
 * by EMV commands (SELECT, GPO, READ RECORD). Constructed tags are parsed
 * recursively so nested templates show up as [Tlv.children].
 */
fun parseTlv(bytes: ByteArray, offset: Int = 0, end: Int = bytes.size): List<Tlv> {
    val result = mutableListOf<Tlv>()
    var i = offset
    while (i < end) {
        // Tag fields of 0x00 / 0xFF between elements are padding, not real tags.
        if (bytes[i] == 0x00.toByte() || bytes[i] == 0xFF.toByte()) {
            i++
            continue
        }

        val tagStart = i
        val firstByte = bytes[i].toInt() and 0xFF
        val constructed = (firstByte and 0x20) != 0
        i++
        if ((firstByte and 0x1F) == 0x1F) {
            // Tag continues into following bytes while bit 8 is set.
            do {
                i++
            } while (i <= end && (bytes[i - 1].toInt() and 0x80) != 0)
        }
        val tag = bytes.copyOfRange(tagStart, i).toHex()

        val lengthFirst = bytes[i].toInt() and 0xFF
        var length: Int
        if (lengthFirst < 0x80) {
            length = lengthFirst
            i++
        } else {
            val numBytes = lengthFirst and 0x7F
            length = 0
            i++
            repeat(numBytes) {
                length = (length shl 8) or (bytes[i].toInt() and 0xFF)
                i++
            }
        }

        val valueStart = i
        val valueEnd = valueStart + length
        val value = bytes.copyOfRange(valueStart, valueEnd)

        val children = if (constructed) parseTlv(bytes, valueStart, valueEnd) else emptyList()
        result.add(Tlv(tag, constructed, value, children))

        i = valueEnd
    }
    return result
}

/** Flattens a TLV tree into a single list (templates included) for easy display. */
fun List<Tlv>.flatten(): List<Tlv> =
    flatMap { listOf(it) + it.children.flatten() }

/** Sorts TLVs by their human-readable tag name for the on-screen data list. */
fun List<Tlv>.sortedByTagName(): List<Tlv> =
    sortedWith(compareBy<Tlv> { tagName(it.tag).lowercase() }.thenBy { it.tag })
