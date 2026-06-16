package com.example.cardreader.emv

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * POSTs the JSON dump to a local server, normally reached via
 * `adb reverse tcp:8000 tcp:8000` so 127.0.0.1:8000 on the phone forwards to
 * the same port on the desktop machine running the server. Returns true on
 * a 2xx response, false on any failure (e.g. server not running).
 */
fun postJson(json: JSONObject, url: String = "http://127.0.0.1:8000/emv"): Boolean {
    return try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        connection.connectTimeout = 2000
        connection.readTimeout = 2000
        connection.outputStream.use { it.write(json.toString().toByteArray()) }
        val code = connection.responseCode
        connection.disconnect()
        code in 200..299
    } catch (e: Exception) {
        Log.w("EmvDump", "Failed to POST dump to $url: ${e.message}")
        false
    }
}
