package com.example.cardreader.emv

import android.nfc.tech.IsoDep
import java.util.Calendar
import java.util.Random

/** One APDU command/response pair, kept for display/debugging. */
data class ApduLog(val name: String, val command: ByteArray, val response: ByteArray)

/** An application advertised by the card in its PPSE directory. */
data class EmvApplication(
    val aid: String,
    val label: String?,
    val priority: Int?,
    val requiresConfirmation: Boolean
)

data class EmvReadResult(
    val log: List<ApduLog>,
    val tlvs: List<Tlv>,
    val errors: List<String>,
    val availableApplications: List<EmvApplication> = emptyList(),
    val selectedAid: String? = null
)

/**
 * Minimal contactless EMV "kernel" for learning purposes: runs the
 * SELECT PPSE -> SELECT AID -> GET PROCESSING OPTIONS -> READ RECORD
 * sequence and collects every TLV the card returns along the way.
 *
 * This intentionally stops short of GENERATE AC / cryptogram exchange and
 * terminal risk management - it's meant to show how the data that ends up
 * in ISO 8583 field 55 (95, 9F10, 9F26, 9F36, 9F37, 82, ...) is assembled
 * from the card's responses.
 */
class EmvReader(private val isoDep: IsoDep) {

    private val log = mutableListOf<ApduLog>()
    private val errors = mutableListOf<String>()
    private val allTlvs = mutableListOf<Tlv>()
    private val availableApplications = mutableListOf<EmvApplication>()
    private var selectedAid: String? = null

    private data class SelectedAid(val aid: String, val response: ByteArray)

    fun read(): EmvReadResult {
        try {
            val ppseResp = exchange("SELECT PPSE", buildSelect(PPSE_NAME))
            val selected = when (ppseResp.statusWord()) {
                "9000" -> {
                    val ppseTlvs = parseTlv(ppseResp.dataOnly())
                    allTlvs += ppseTlvs.flatten()

                    val applications = findApplications(ppseTlvs)
                    availableApplications += applications
                    val aid = applications.firstOrNull()?.aid ?: run {
                        errors.add("No AID found in PPSE response")
                        return finish()
                    }
                    selectAid(aid)
                }

                // Some cards/interfaces do not expose PPSE but still accept a
                // direct SELECT AID command. Try common payment applications.
                "6A82" -> selectKnownAid()

                else -> {
                    errors.add("SELECT PPSE failed: SW=${ppseResp.statusWord()}")
                    null
                }
            } ?: run {
                if (ppseResp.statusWord() == "6A82") {
                    errors.add("PPSE not found (SW=6A82), and no known payment AID could be selected")
                }
                return finish()
            }

            selectedAid = selected.aid
            if (availableApplications.none { it.aid == selected.aid }) {
                // PPSE was unavailable, so the fallback AID is the only known application.
                availableApplications += EmvApplication(
                    aid = selected.aid,
                    label = null,
                    priority = null,
                    requiresConfirmation = false
                )
            }

            val selectResp = selected.response
            val selectTlvs = parseTlv(selectResp.dataOnly())
            allTlvs += selectTlvs.flatten()

            val pdol = findTag(selectTlvs, "9F38")
            val pdolData = buildPdolData(pdol?.value)

            val gpoResp = exchange("GET PROCESSING OPTIONS", buildGpo(pdolData))
            if (gpoResp.statusWord() != "9000") {
                errors.add("GPO failed: SW=${gpoResp.statusWord()}")
                return finish()
            }
            val gpoTlvs = parseTlv(gpoResp.dataOnly())
            allTlvs += gpoTlvs.flatten()

            val afl = findAfl(gpoTlvs)
            if (afl == null) {
                errors.add("No AFL found in GPO response")
                return finish()
            }

            for (entry in parseAfl(afl)) {
                for (recordNum in entry.firstRecord..entry.lastRecord) {
                    val p2 = (entry.sfi shl 3) or 0x04
                    val readResp = exchange(
                        "READ RECORD SFI=${entry.sfi} REC=$recordNum",
                        buildReadRecord(recordNum, p2)
                    )
                    if (readResp.statusWord() == "9000") {
                        allTlvs += parseTlv(readResp.dataOnly()).flatten()
                    } else {
                        errors.add("READ RECORD SFI=${entry.sfi} REC=$recordNum failed: SW=${readResp.statusWord()}")
                    }
                }
            }
        } catch (e: Exception) {
            errors.add("Error: ${e.message ?: e.toString()}")
        }
        return finish()
    }

    private fun finish() = EmvReadResult(
        log = log.toList(),
        tlvs = allTlvs.toList(),
        errors = errors.toList(),
        availableApplications = availableApplications.toList(),
        selectedAid = selectedAid
    )

    private fun exchange(name: String, command: ByteArray): ByteArray {
        val response = isoDep.transceive(command)
        log.add(ApduLog(name, command, response))
        return response
    }

    private fun selectAid(aid: String, reportFailure: Boolean = true): SelectedAid? {
        val response = exchange("SELECT AID ($aid)", buildSelect(aid.hexToBytes()))
        return if (response.statusWord() == "9000") {
            SelectedAid(aid, response)
        } else if (reportFailure) {
            errors.add("SELECT AID failed: AID=$aid SW=${response.statusWord()}")
            null
        } else {
            null
        }
    }

    private fun selectKnownAid(): SelectedAid? {
        for (aid in COMMON_AIDS) {
            selectAid(aid, reportFailure = false)?.let { return it }
        }
        return null
    }

    private fun findTag(tlvs: List<Tlv>, tag: String): Tlv? =
        tlvs.flatten().firstOrNull { it.tag == tag }

    private fun findApplications(ppseTlvs: List<Tlv>): List<EmvApplication> =
        ppseTlvs.flatten()
            .filter { it.tag == "61" }
            .mapNotNull { applicationTemplate ->
                val aid = findTag(applicationTemplate.children, "4F")?.value?.toHex()
                    ?: return@mapNotNull null
                val priorityIndicator = findTag(applicationTemplate.children, "87")
                    ?.value
                    ?.firstOrNull()
                    ?.toInt()
                    ?.and(0xFF)
                EmvApplication(
                    aid = aid,
                    label = findTag(applicationTemplate.children, "50")
                        ?.value
                        ?.toString(Charsets.ISO_8859_1)
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() },
                    priority = priorityIndicator?.and(0x0F)?.takeIf { it != 0 },
                    requiresConfirmation = priorityIndicator?.and(0x80) == 0x80
                )
            }
            .distinctBy { it.aid }
            .sortedWith(compareBy<EmvApplication> {
                it.priority ?: Int.MAX_VALUE
            }.thenBy { it.aid })

    private fun buildSelect(name: ByteArray): ByteArray =
        byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, name.size.toByte()) + name + byteArrayOf(0x00)

    private fun buildGpo(pdolData: ByteArray): ByteArray {
        val data = byteArrayOf(0x83.toByte(), pdolData.size.toByte()) + pdolData
        return byteArrayOf(0x80.toByte(), 0xA8.toByte(), 0x00, 0x00, data.size.toByte()) + data + byteArrayOf(0x00)
    }

    private fun buildReadRecord(recordNum: Int, p2: Int): ByteArray =
        byteArrayOf(0x00, 0xB2.toByte(), recordNum.toByte(), p2.toByte(), 0x00)

    /** AFL lives either directly as tag 94, or as bytes [2..] of a format-1 (tag 80) GPO response. */
    private fun findAfl(gpoTlvs: List<Tlv>): ByteArray? {
        val flat = gpoTlvs.flatten()
        flat.firstOrNull { it.tag == "94" }?.let { return it.value }
        flat.firstOrNull { it.tag == "80" }?.let {
            if (it.value.size > 2) return it.value.copyOfRange(2, it.value.size)
        }
        return null
    }

    private data class AflEntry(val sfi: Int, val firstRecord: Int, val lastRecord: Int)

    private fun parseAfl(afl: ByteArray): List<AflEntry> {
        val entries = mutableListOf<AflEntry>()
        var i = 0
        while (i + 4 <= afl.size) {
            val sfi = (afl[i].toInt() and 0xFF) shr 3
            val first = afl[i + 1].toInt() and 0xFF
            val last = afl[i + 2].toInt() and 0xFF
            entries.add(AflEntry(sfi, first, last))
            i += 4
        }
        return entries
    }

    /** A DOL entry is a tag plus the length of value the terminal must supply - no value itself. */
    private data class DolEntry(val tag: String, val length: Int)

    private fun parseDol(bytes: ByteArray): List<DolEntry> {
        val result = mutableListOf<DolEntry>()
        var i = 0
        while (i < bytes.size) {
            val tagStart = i
            val firstByte = bytes[i].toInt() and 0xFF
            i++
            if ((firstByte and 0x1F) == 0x1F) {
                do { i++ } while ((bytes[i - 1].toInt() and 0x80) != 0)
            }
            val tag = bytes.copyOfRange(tagStart, i).toHex()
            val length = bytes[i].toInt() and 0xFF
            i++
            result.add(DolEntry(tag, length))
        }
        return result
    }

    private fun buildPdolData(pdol: ByteArray?): ByteArray {
        if (pdol == null) return ByteArray(0)
        val out = mutableListOf<Byte>()
        for (entry in parseDol(pdol)) {
            out += defaultValueFor(entry.tag, entry.length).toList()
        }
        return out.toByteArray()
    }

    /** Plausible terminal-side values for common PDOL tags; everything else defaults to zeros. */
    private fun defaultValueFor(tag: String, length: Int): ByteArray = when (tag) {
        "9F66" -> "36004000".hexToBytes().copyOf(length)   // Terminal Transaction Qualifiers
        "9F02" -> "000000000100".hexToBytes().copyOf(length) // Amount, Authorized = 1.00
        "5F2A" -> "0840".hexToBytes().copyOf(length)       // Transaction Currency Code = USD
        "9F1A" -> "0840".hexToBytes().copyOf(length)       // Terminal Country Code = US
        "9A" -> bcdDate().copyOf(length)                   // Transaction Date YYMMDD
        "9F37" -> ByteArray(length).also { Random().nextBytes(it) } // Unpredictable Number
        else -> ByteArray(length)
    }

    private fun bcdDate(): ByteArray {
        val cal = Calendar.getInstance()
        val yy = cal.get(Calendar.YEAR) % 100
        val mm = cal.get(Calendar.MONTH) + 1
        val dd = cal.get(Calendar.DAY_OF_MONTH)
        return "%02d%02d%02d".format(yy, mm, dd).hexToBytes()
    }

    companion object {
        // "2PAY.SYS.DDF01" - the standard PPSE directory name for contactless.
        private val PPSE_NAME = "325041592E5359532E4444463031".hexToBytes()

        // Used only when the card returns 6A82 for SELECT PPSE.
        private val COMMON_AIDS = listOf(
            "A0000000041010", // Mastercard
            "A0000000043060", // Maestro
            "A0000000046000", // Cirrus
            "A0000000031010", // Visa
            "A0000000032010", // Visa Electron
            "A0000000032020", // V PAY
            "A00000002501", // American Express
            "A0000000651010", // JCB
            "A0000001523010", // Discover
            "A000000333010101", // UnionPay
            "A0000005410002" // NETS
        )
    }
}
