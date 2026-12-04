package com.pmg.smsforwarder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** One website that receives the forwarded payment SMS. Add as many as you want. */
data class Endpoint(
    val id: String,
    val name: String,
    val url: String,
    val secret: String,
    val enabled: Boolean = true
)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("pmg", Context.MODE_PRIVATE)

    /**
     * Unlimited webhook endpoints (URL + Secret each), stored as a JSON array.
     * If you are upgrading from the old single-URL version, the old URL/secret
     * is migrated automatically into the first endpoint.
     */
    var endpoints: List<Endpoint>
        get() {
            val raw = sp.getString("endpoints", null)
            if (raw == null) {
                val oldUrl = (sp.getString("url", "") ?: "").trim()
                if (oldUrl.isEmpty()) return emptyList()
                val migrated = listOf(
                    Endpoint("default", "Site 1", oldUrl, (sp.getString("secret", "") ?: "").trim(), true)
                )
                endpoints = migrated
                return migrated
            }
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Endpoint(
                        id = o.optString("id", "default"),
                        name = o.optString("name", "Site ${i + 1}"),
                        url = o.optString("url", ""),
                        secret = o.optString("secret", ""),
                        enabled = o.optBoolean("enabled", true)
                    )
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
        set(list) {
            val arr = JSONArray()
            list.forEach {
                arr.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("name", it.name)
                        .put("url", it.url.trim())
                        .put("secret", it.secret.trim())
                        .put("enabled", it.enabled)
                )
            }
            sp.edit().putString("endpoints", arr.toString()).commit()
        }

    var senders: String
        get() = sp.getString("senders", "bKash,NAGAD,16216,Rocket") ?: ""
        set(v) = sp.edit().putString("senders", v).apply()
    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()
    var last: String
        get() = sp.getString("last", "No SMS forwarded yet") ?: ""
        set(v) = sp.edit().putString("last", v).commit().let { }

    /** Last 30 events (newest first): every SMS the app sees, and what it did with it. */
    val log: String
        get() = sp.getString("log", "") ?: ""

    fun addLog(line: String) {
        synchronized(Prefs::class.java) {
            val old = (sp.getString("log", "") ?: "").split("\n").filter { it.isNotEmpty() }
            val all = (listOf("${now()}  $line") + old).take(30)
            sp.edit().putString("log", all.joinToString("\n")).commit()
        }
    }

    fun clearLog() {
        sp.edit().remove("log").commit()
    }

    companion object {
        fun now(): String = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date())
        fun newId(): String = UUID.randomUUID().toString().take(8)
    }
}
