package com.example.cardreader.emv

import org.json.JSONArray
import org.json.JSONObject

/** Serializes a read result (TLVs, raw APDU exchange, errors) for export/logging. */
fun EmvReadResult.toJson(): JSONObject {
    val comparison = tlvs.panComparison()
    val selectedApplication = availableApplications.firstOrNull { it.aid == selectedAid }
    val tlvArray = JSONArray()
    val sortedTlvs = tlvs.sortedForDump()
    sortedTlvs.forEach { tlv ->
        val observation = tlv.panObservation()
        tlvArray.put(
            JSONObject().apply {
                put("tag", tlv.tag)
                put("name", tagName(tlv.tag))
                put("constructed", tlv.constructed)
                put("value", tlv.value.toHex())
                put("field55", tlv.tag in FIELD_55_TAGS)
                observation?.pan?.let { put("pan", it) }
                observation?.expiry?.let { put("panExpiry", it) }
            }
        )
    }

    val logArray = JSONArray()
    log.forEach { entry ->
        logArray.put(
            JSONObject().apply {
                put("name", entry.name)
                put("command", entry.command.toHex())
                put("response", entry.response.toHex())
            }
        )
    }

    val errorArray = JSONArray()
    errors.forEach { errorArray.put(it) }

    val applicationsArray = JSONArray()
    availableApplications.forEach { application ->
        applicationsArray.put(
            JSONObject().apply {
                put("aid", application.aid)
                put("label", application.label ?: "Unknown")
                application.priority?.let { put("priority", it) }
                put("requiresConfirmation", application.requiresConfirmation)
                put("selected", application.aid == selectedAid)
            }
        )
    }

    return JSONObject().apply {
        // Keep the most useful card identity fields at the top of the dump.
        put("pan", comparison.pan.toJson())
        put("panExpiry", comparison.expiry.toJson())
        put("cardType", JSONObject().apply {
            put("label", selectedApplication?.label ?: "Unknown")
        })
        put("availableApplications", applicationsArray)
        put("panComparison", JSONObject().apply {
            put("pan", comparison.pan.toJson())
            put("panExpiry", comparison.expiry.toJson())
        })
        put("tlvs", tlvArray)
        put("apduLog", logArray)
        put("errors", errorArray)
    }
}

private fun PanValueComparison.toJson(): JSONObject = JSONObject().apply {
    put("fieldCount", fieldCount)
    put("fields", JSONArray().apply { fields.forEach { put(it) } })
    put("values", JSONArray().apply { values.forEach { put(it) } })
    put("sameValue", sameValue)
    put("differentValue", differentValue)
    comment?.let { put("comment", it) }
}
