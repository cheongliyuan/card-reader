package com.example.cardreader

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.cardreader.emv.EmvReadResult
import com.example.cardreader.emv.EmvReader
import com.example.cardreader.emv.FIELD_55_TAGS
import com.example.cardreader.emv.PanComparison
import com.example.cardreader.emv.PanValueComparison
import com.example.cardreader.emv.Tlv
import com.example.cardreader.emv.panComparison
import com.example.cardreader.emv.panObservation
import com.example.cardreader.emv.postJson
import com.example.cardreader.emv.sortedByTagName
import com.example.cardreader.emv.tagName
import com.example.cardreader.emv.toHex
import com.example.cardreader.emv.toJson
import com.example.cardreader.ui.theme.CardReaderTheme

class MainActivity : ComponentActivity(), NfcAdapter.ReaderCallback {

    private var nfcAdapter: NfcAdapter? = null
    private val status = mutableStateOf("Hold a contactless EMV card near the back of the phone")
    private val result = mutableStateOf<EmvReadResult?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        setContent {
            CardReaderTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    EmvReaderScreen(
                        status = status.value,
                        result = result.value,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nfcAdapter?.enableReaderMode(
            this,
            this,
            NfcAdapter.FLAG_READER_NFC_A or
                NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null
        )
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableReaderMode(this)
    }

    // Called on a binder thread whenever a card is tapped while reader mode is enabled.
    override fun onTagDiscovered(tag: Tag) {
        status.value = "Reading card..."
        val isoDep = IsoDep.get(tag)
        if (isoDep == null) {
            status.value = "This card does not support ISO-DEP (not a contactless EMV card)"
            return
        }
        try {
            isoDep.connect()
            isoDep.timeout = 5000
            val read = EmvReader(isoDep).read()
            result.value = read
            val sent = postJson(read.toJson())
            status.value = buildString {
                append(
                    if (read.errors.isEmpty()) {
                        "Read complete - ${read.tlvs.size} data objects"
                    } else {
                        "Read finished with ${read.errors.size} error(s)"
                    }
                )
                append(if (sent) " (sent to desktop)" else " (desktop server not reachable)")
            }
            logDump(read)
        } catch (e: Exception) {
            status.value = "Error reading card: ${e.message}"
        } finally {
            try {
                isoDep.close()
            } catch (_: Exception) {
            }
        }
    }

    /** Logcat lines are capped (~4000 chars), so chunk the JSON dump. */
    private fun logDump(read: EmvReadResult) {
        val json = read.toJson().toString(2)
        val chunkSize = 3000
        val chunks = (json.length + chunkSize - 1) / chunkSize
        val delimiter = "|".repeat(300)
        repeat(10) { Log.d("EmvDump", "") }
        Log.d("EmvDump", delimiter)
        for (i in 0 until chunks) {
            val start = i * chunkSize
            val end = minOf(start + chunkSize, json.length)
            Log.d("EmvDump", "[${i + 1}/$chunks] ${json.substring(start, end)}")
        }
        Log.d("EmvDump", delimiter)
        repeat(10) { Log.d("EmvDump", "") }
    }
}

@Composable
fun EmvReaderScreen(status: String, result: EmvReadResult?, modifier: Modifier = Modifier) {
    Column(modifier = modifier
        .fillMaxSize()
        .padding(16.dp)) {
        Text(text = status, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(12.dp))

        result?.let { r ->
            Text(
                text = "PAN summary",
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White)
                    .padding(8.dp),
                style = MaterialTheme.typography.titleSmall,
                textDecoration = TextDecoration.Underline
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 264.dp)
                    .verticalScroll(rememberScrollState())
                    .border(1.dp, Color.White)
                    .padding(8.dp)
            ) {
                val comparison = r.tlvs.panComparison()
                CardTypeSummary(r)
                PanSummaryContent(comparison)
                CardApplicationSummary(r)

                if (r.errors.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = "Errors", style = MaterialTheme.typography.titleSmall)
                    r.errors.forEach {
                        Text(text = "• $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Text(
                text = "EMV data objects: ",
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White)
                    .padding(8.dp),
                style = MaterialTheme.typography.titleSmall,
                textDecoration = TextDecoration.Underline
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, Color.White)
                    .padding(8.dp)
            ) {
                items(r.tlvs.sortedByTagName()) { tlv -> TlvRow(tlv) }
            }
        }
    }
}

@Composable
private fun CardTypeSummary(read: EmvReadResult) {
    val selected = read.availableApplications.firstOrNull { it.aid == read.selectedAid }
    Text(
        text = "Card type: ${selected?.label ?: "Unknown"}",
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
fun CardApplicationSummary(read: EmvReadResult) {
    Text(text = "Available applications / schemes", style = MaterialTheme.typography.bodyMedium)

    if (read.availableApplications.isEmpty()) {
        Text(text = "None reported by card", style = MaterialTheme.typography.bodySmall)
    } else {
        read.availableApplications.forEach { application ->
            val selectedText = if (application.aid == read.selectedAid) {
                "Selected"
            } else {
                "Available, not selected"
            }
            val priorityText = application.priority?.toString() ?: "not provided"
            Text(
                text = "${application.label ?: "Unknown"} - $selectedText",
                style = MaterialTheme.typography.bodySmall
            )
            Text(text = "AID: ${application.aid}", style = MaterialTheme.typography.bodySmall)
            Text(text = "Priority: $priorityText", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PanSummaryContent(comparison: PanComparison) {
    PanValueSummary(label = "PAN", comparison = comparison.pan)
    PanValueSummary(label = "PAN expiry (YYMM)", comparison = comparison.expiry)
}

@Composable
private fun PanValueSummary(
    label: String,
    comparison: PanValueComparison
) {
    val values = comparison.values.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not found"
    val fields = comparison.fields.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None"
    val status = when {
        comparison.differentValue -> "Different values"
        comparison.sameValue -> "Same value"
        comparison.fieldCount == 1 -> "Only one field found"
        else -> "Not found"
    }

    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(text = "Fields: $fields", style = MaterialTheme.typography.bodySmall)
        Text(text = "Values: $values", style = MaterialTheme.typography.bodySmall)
        Text(text = "Status: $status", style = MaterialTheme.typography.bodySmall)
        PanComparisonComment(comparison)
    }
}

@Composable
private fun PanComparisonComment(comparison: PanValueComparison) {
    comparison.comment?.let {
        Text(
            text = it,
            color = if (comparison.differentValue) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            },
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun TlvRow(tlv: Tlv) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        val suffix = if (tlv.tag in FIELD_55_TAGS) "  [55]" else ""
        val observation = tlv.panObservation()
        val panSuffix = when {
            observation?.pan != null && observation.expiry != null -> "  [PAN + EXPIRY]"
            observation?.pan != null -> "  [PAN]"
            observation?.expiry != null -> "  [PAN EXPIRY]"
            else -> ""
        }
        Text(
            text = "${tlv.tag}  ${tagName(tlv.tag)}$suffix$panSuffix",
            style = MaterialTheme.typography.bodyMedium
        )
        if (!tlv.constructed) {
            Text(text = tlv.value.toHex(), style = MaterialTheme.typography.bodySmall)
        }
    }
}
