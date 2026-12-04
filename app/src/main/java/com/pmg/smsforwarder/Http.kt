package com.pmg.smsforwarder

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Http {
    /** Returns HTTP status; -1 = bad URL (must be https), -2 = network error */
    fun post(url: String, secret: String, from: String, message: String, timeoutMs: Int = 15000): Int {
        if (!url.startsWith("https://")) return -1
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.setRequestProperty("X-PMG-Secret", secret)
            val body = JSONObject().put("from", from).put("message", message).toString()
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            c.disconnect()
            code
        } catch (e: Exception) {
            -2
        }
    }
}
