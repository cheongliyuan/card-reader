package com.example.cardreader.emv

import org.json.JSONArray
import org.json.JSONObject

/** Serializes a read result (TLVs, raw APDU exchange, errors) for export/logging. */
fun EmvReadResult.toJson(): JSONObject {
    val tlvArray = JSONArray()
    tlvs.forEach { tlv ->
        tlvArray.put(
            JSONObject().apply {
                put("tag", tlv.tag)
                put("name", tagName(tlv.tag))
                put("constructed", tlv.constructed)
                put("value", tlv.value.toHex())
                put("field55", tlv.tag in FIELD_55_TAGS)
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

    return JSONObject().apply {
        put("tlvs", tlvArray)
        put("apduLog", logArray)
        put("errors", errorArray)
    }
}
