package com.example.cardreader.emv

fun ByteArray.toHex(): String =
    joinToString("") { "%02X".format(it) }

fun String.hexToBytes(): ByteArray {
    val clean = replace(" ", "")
    return ByteArray(clean.length / 2) { i ->
        clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}

/** Last two bytes of an APDU response are the status word (e.g. 9000 = success). */
fun ByteArray.statusWord(): String = takeLast(2).toByteArray().toHex()

/** Response data with the trailing status word stripped off. */
fun ByteArray.dataOnly(): ByteArray = copyOfRange(0, size - 2)
