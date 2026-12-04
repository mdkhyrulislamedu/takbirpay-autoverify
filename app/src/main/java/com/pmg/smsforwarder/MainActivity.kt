package com.pmg.smsforwarder

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class MainActivity : Activity() {

    /** UI holder for one website (webhook URL + secret). */
    private class Row(
        val id: String,
        val card: LinearLayout,
        val name: EditText,
        val url: EditText,
        val secret: EditText,
        val on: Switch
    )

    private val rows = mutableListOf<Row>()
    private lateinit var list: LinearLayout
    private lateinit var senders: EditText
    private lateinit var enabled: Switch
    private lateinit var status: TextView
    private var pad = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = Prefs(this)
        pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.takbirpay_logo)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (120 * resources.displayMetrics.density).toInt()
            )
        }

        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, pad / 2, 0, 0) }
        fun button(t: String, onClick: () -> Unit) = Button(this).apply { text = t; setOnClickListener { onClick() } }

        senders = EditText(this).apply {
            setText(p.senders); hint = "bKash,NAGAD,16216,Rocket"; inputType = InputType.TYPE_CLASS_TEXT
        }
        enabled = Switch(this).apply { text = "Forwarding enabled"; isChecked = p.enabled }
        status = TextView(this).apply { setPadding(0, pad, 0, 0) }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        p.endpoints.forEach { addRow(it) }
        if (rows.isEmpty()) addRow(Endpoint(Prefs.newId(), "Site 1", "", ""))

        val add = button("+ Add website") { addRow(Endpoint(Prefs.newId(), "Site ${rows.size + 1}", "", "")) }
        val save = button("Save") { saveAll(); Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show() }
        val testAll = button("Test all websites") { testAllRows() }
        val battery = button("Disable battery optimization") {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
        val refresh = button("Refresh log") { refreshStatus() }
        val clear = button("Clear log") { Prefs(this).clearLog(); refreshStatus() }

        listOf<View>(
            logo,
            label("Websites (Webhook URL + Secret) - add as many as you need"), list, add,
            label("Forward only SMS from (comma separated)"), senders,
            enabled, save, testAll, battery, refresh, clear, status
        ).forEach { root.addView(it) }
        setContentView(ScrollView(this).apply { addView(root) })

        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECEIVE_SMS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        saveAll() // don't lose edits on rotate / app switch
    }

    private fun addRow(ep: Endpoint) {
        val ctx = this
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad / 2, pad / 2, pad / 2, pad / 2)
            background = GradientDrawable().apply { setStroke(2, Color.LTGRAY); cornerRadius = pad / 2f }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = pad }
        }

        fun small(t: String) = TextView(ctx).apply { text = t; textSize = 12f }
        fun edit(v: String, h: String, inType: Int) = EditText(ctx).apply { setText(v); hint = h; inputType = inType }

        val name = edit(ep.name, "Name (e.g. My Shop)", InputType.TYPE_CLASS_TEXT)
        val url = edit(
            ep.url, "https://yoursite.com/wp-json/pmg/v1/sms",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        val secret = edit(
            ep.secret, "Webhook secret",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        )
        val on = Switch(ctx).apply { text = "Enabled"; isChecked = ep.enabled }
        val testBtn = Button(ctx).apply { text = "Test" }
        val delBtn = Button(ctx).apply { text = "Delete" }
        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(testBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(delBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        listOf<View>(
            small("Name"), name, small("Webhook URL"), url, small("Secret"), secret, on, btnRow
        ).forEach { card.addView(it) }

        val row = Row(ep.id, card, name, url, secret, on)
        rows.add(row)
        list.addView(card)

        testBtn.setOnClickListener { testRow(row) }
        delBtn.setOnClickListener {
            AlertDialog.Builder(ctx)
                .setTitle("Delete this website?")
                .setMessage(row.name.text.toString().ifBlank { "This entry" } + " will be removed.")
                .setPositiveButton("Delete") { _, _ ->
                    rows.remove(row)
                    list.removeView(row.card)
                    saveAll()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun codeMsg(code: Int) = when (code) {
        200 -> "Connected (HTTP 200)"
        403 -> "Wrong secret (HTTP 403)"
        -1 -> "URL must start with https://"
        -2 -> "Network error"
        else -> "HTTP $code"
    }

    private fun testRow(r: Row) {
        saveAll()
        val n = r.name.text.toString().trim().ifEmpty { "Site" }
        val u = r.url.text.toString().trim()
        val s = r.secret.text.toString().trim()
        if (u.isEmpty()) { Toast.makeText(this, "[$n] URL is empty", Toast.LENGTH_SHORT).show(); return }
        thread {
            val code = Http.post(u, s, "test", "ping")
            runOnUiThread { Toast.makeText(this, "[$n] ${codeMsg(code)}", Toast.LENGTH_LONG).show() }
        }
    }

    private fun testAllRows() {
        saveAll()
        val targets = Prefs(this).endpoints.filter { it.url.isNotBlank() }
        if (targets.isEmpty()) { Toast.makeText(this, "No website added", Toast.LENGTH_SHORT).show(); return }
        targets.forEach { ep ->
            thread {
                val code = Http.post(ep.url, ep.secret, "test", "ping")
                runOnUiThread { Toast.makeText(this, "[${ep.name}] ${codeMsg(code)}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun refreshStatus() {
        val granted = checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val p = Prefs(this)
        val eps = p.endpoints
        val log = p.log.ifEmpty { "(no SMS seen yet)" }
        status.text = "SMS permission: ${if (granted) "granted" else "NOT granted"}\n" +
            "Websites: ${eps.count { it.enabled && it.url.isNotBlank() }} active / ${eps.size} total\n" +
            "Last: ${p.last}\n\nLog (newest first):\n$log"
    }

    private fun saveAll() {
        val p = Prefs(this)
        p.endpoints = rows.mapIndexed { i, r ->
            Endpoint(
                id = r.id,
                name = r.name.text.toString().trim().ifEmpty { "Site ${i + 1}" },
                url = r.url.text.toString().trim(),
                secret = r.secret.text.toString().trim(),
                enabled = r.on.isChecked
            )
        }
        p.senders = senders.text.toString()
        p.enabled = enabled.isChecked
    }
}
