package app.megatron.send

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * Megatron Send: sends a link to the Megatron TV app.
 * Same pairing code and ntfy.sh mailbox ("megatron-<code>") as the TV app and the send page.
 */
class MainActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("megatron_send", Context.MODE_PRIVATE) }
    private var draft = ""
    private var status = ""
    private var statusBad = false
    private var sending = false
    private var codeDraft = ""
    private var kdlDraft = ""
    private var ksrcDraft = ""
    private var keysStatus = ""
    private var keysStatusBad = false
    private var pairStatus = ""
    private var pairStatusBad = false

    private val dark get() =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    // Palette, matching the Megatron site.
    private val bg get() = if (dark) 0xFF1E2A3D.toInt() else 0xFFF6F8FB.toInt()
    private val card get() = if (dark) 0xFF2A3854.toInt() else 0xFFFFFFFF.toInt()
    private val fg get() = if (dark) 0xFFFFFFFF.toInt() else 0xFF142033.toInt()
    private val mute get() = if (dark) 0xFFD0DAE5.toInt() else 0xFF4A5A70.toInt()
    private val line get() = if (dark) 0x1FFFFFFF else 0xFFD5DEEA.toInt()
    private val accent get() = if (dark) 0xFF4FC3F7.toInt() else 0xFF0A84D0.toInt()
    private val onAccent get() = if (dark) 0xFF0B1A2A.toInt() else 0xFFFFFFFF.toInt()
    private val field get() = if (dark) 0xFF223049.toInt() else 0xFFF1F5F9.toInt()
    private val bad get() = if (dark) 0xFFFF8A8A.toInt() else 0xFFC62828.toInt()
    private val warnBg get() = if (dark) 0x1FFFC857 else 0xFFFFF4D6.toInt()
    private val warnFg get() = if (dark) 0xFFFFD98A.toInt() else 0xFF7A5800.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (!dark && android.os.Build.VERSION.SDK_INT >= 23) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        AppLog.add(this, "app opened")
        handleIntent(intent)
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        render()
    }

    // ---- data -------------------------------------------------------------

    private var code: String
        get() = prefs.getString("code", "") ?: ""
        set(v) { prefs.edit().putString("code", v).apply() }

    private fun list(key: String): MutableList<String> {
        val out = mutableListOf<String>()
        try {
            val a = JSONArray(prefs.getString(key, "[]"))
            for (i in 0 until a.length()) out.add(a.getString(i))
        } catch (e: Exception) { }
        return out
    }

    private fun saveList(key: String, items: List<String>) {
        prefs.edit().putString(key, JSONArray(items).toString()).apply()
    }

    /** Takes a QR link (".../#code"), a bare code, or messy text and returns the code, or null. */
    private fun parseCode(raw: String): String? {
        var s = raw.trim()
        if (s.contains('#')) s = s.substringAfterLast('#')
        s = s.trim()
        return if (Regex("^[A-Za-z0-9]{6,40}$").matches(s)) s else null
    }

    private fun extractUrl(text: String): String {
        val m = Regex("(https?|rtsp|rtmp)://\\S+").find(text)
        return (m?.value ?: text).trim()
    }

    private fun handleIntent(i: Intent?) {
        if (i == null || i.action != Intent.ACTION_SEND) return
        val text = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        draft = extractUrl(text)
        status = if (code.isEmpty()) "Pair with your TV first, then tap Send to TV." else "Ready. Tap Send to TV."
        statusBad = false
    }

    // ---- actions ----------------------------------------------------------

    private fun send(url: String, fromQueueIndex: Int = -1) {
        val u = url.trim()
        if (code.isEmpty()) { setStatus("Pair with your TV first.", true); return }
        if (u.isEmpty()) { setStatus("Paste a link first.", true); return }
        if (sending) return
        sending = true
        setStatus("Sending...", false)
        val c = code
        Thread {
            var err: String? = null
            try {
                val conn = URL("https://ntfy.sh/" + java.net.URLEncoder.encode("megatron-$c", "UTF-8"))
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.setRequestProperty("Title", "Megatron URL")
                conn.outputStream.use { it.write(u.toByteArray(Charsets.UTF_8)) }
                val rc = conn.responseCode
                if (rc !in 200..299) err = "HTTP $rc"
                AppLog.add(this@MainActivity, "send: HTTP $rc")
                conn.disconnect()
            } catch (e: Exception) {
                err = e.message ?: "network error"
                AppLog.add(this@MainActivity, "send: failed " + (e.javaClass.simpleName))
            }
            runOnUiThread {
                sending = false
                if (err == null) {
                    val recent = list("recent")
                    recent.remove(u)
                    recent.add(0, u)
                    saveList("recent", recent.take(20))
                    if (fromQueueIndex >= 0) {
                        val q = list("queue")
                        if (fromQueueIndex < q.size) { q.removeAt(fromQueueIndex); saveList("queue", q) }
                    }
                    draft = ""
                    setStatus("Sent. On the TV press \"Get URL from device\".", false)
                } else {
                    setStatus("Could not send ($err).", true)
                }
            }
        }.start()
    }

    /** The two subtitle keys, sent to the same mailbox the links use, as
     *  "megatron-keys {json}". The TV reads them from Settings, Subtitle
     *  downloads, Get keys from your phone. */
    private fun sendKeys() {
        if (code.isEmpty()) { setPairStatus("Pair with your TV first.", true); return }
        val a = kdlDraft.trim()
        val b = ksrcDraft.trim()
        if (a.isEmpty() && b.isEmpty()) { setPairStatus("Type at least one key first.", true); return }
        keysStatus = "Sending keys..."
        keysStatusBad = false
        render()
        val c = code
        Thread {
            var err: String? = null
            try {
                val conn = URL("https://ntfy.sh/" + java.net.URLEncoder.encode("megatron-$c", "UTF-8"))
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.setRequestProperty("Title", "Megatron keys")
                val body = org.json.JSONObject().put("subdl", a).put("subsource", b).toString()
                conn.outputStream.use { it.write(("megatron-keys " + body).toByteArray(Charsets.UTF_8)) }
                val rc = conn.responseCode
                if (rc !in 200..299) err = "HTTP $rc"
                AppLog.add(this@MainActivity, "keys: HTTP $rc")
                conn.disconnect()
            } catch (e: Exception) {
                err = e.message ?: "network error"
                AppLog.add(this@MainActivity, "keys: failed " + (e.javaClass.simpleName))
            }
            runOnUiThread {
                if (err == null) {
                    val ed = prefs.edit()
                    if (a.isNotEmpty()) ed.putString("subdl", a)
                    if (b.isNotEmpty()) ed.putString("subsource", b)
                    ed.apply()
                    kdlDraft = ""
                    ksrcDraft = ""
                    keysStatus = "Keys sent. On the TV: Settings, Subtitle downloads, Get keys from your phone."
                    keysStatusBad = false
                } else {
                    keysStatus = "Could not send the keys ($err)."
                    keysStatusBad = true
                }
                render()
            }
        }.start()
    }

    /** First and last characters only, so a saved key can be recognised but not read. */
    private fun maskKey(k: String): String {
        val s = k.trim()
        return if (s.length > 4) s.take(2) + "\u2022".repeat(s.length - 4) + s.takeLast(2) else s
    }

    private fun savedKeysLine(): String {
        val a = prefs.getString("subdl", "") ?: ""
        val b = prefs.getString("subsource", "") ?: ""
        val parts = mutableListOf<String>()
        if (a.isNotEmpty()) parts.add("SubDL " + maskKey(a))
        if (b.isNotEmpty()) parts.add("SubSource " + maskKey(b))
        return if (parts.isEmpty()) "" else "Saved on this phone: " + parts.joinToString("  \u00b7  ")
    }

    /** What to say when the scanned code was not a pairing code. A key-page or
     *  project QR is a web address: it belongs in a browser, and the pairing he
     *  already has must not change. */
    private fun scanAdvice(raw: String): String {
        val s = raw.trim()
        val isLink = Regex("^(https?|rtsp|rtmp)://", RegexOption.IGNORE_CASE).containsMatchIn(s)
        if (!isLink) return "That QR code is not a Megatron pairing code. Your TV pairing has not changed."
        val host = try { java.net.URI(s).host?.lowercase() ?: "" } catch (e: Exception) { "" }
        val page = when {
            host.endsWith("subdl.com") -> "the SubDL key page"
            host.endsWith("subsource.net") -> "the SubSource key page"
            host.endsWith("ko-fi.com") -> "the Megatron Ko-fi page"
            host.endsWith("github.com") -> "the Megatron project page"
            else -> ""
        }
        return if (page.isNotEmpty())
            "That is $page, a web page, not a TV pairing code. Open it in your phone's browser. Your TV pairing has not changed."
        else
            "That QR code opens a web page, not a TV pairing code. Open it in your phone's browser. Your TV pairing has not changed."
    }

    private fun setPairStatus(text: String, isBad: Boolean) {
        pairStatus = text
        pairStatusBad = isBad
        render()
    }

    private fun setStatus(text: String, isBad: Boolean) {
        status = text
        statusBad = isBad
        render()
    }

    private fun addToQueue(url: String) {
        val u = url.trim()
        if (u.isEmpty()) { setStatus("Paste a link first.", true); return }
        val q = list("queue")
        if (!q.contains(u)) q.add(u)
        saveList("queue", q)
        draft = ""
        setStatus("Added to the queue.", false)
    }

    private fun scan() {
        AppLog.add(this, "scan: opened")
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(this, ScanActivity::class.java), 4711)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 4711) {
            val text = if (resultCode == RESULT_OK) data?.getStringExtra(ScanActivity.EXTRA_TEXT) else null
            if (text != null) {
                val c = parseCode(text)
                if (c != null) { code = c; AppLog.add(this, "pair: ok"); setPairStatus("Paired with your TV.", false) }
                else { AppLog.add(this, "pair: QR was not a pairing code"); setPairStatus(scanAdvice(text), true) }
            } else AppLog.add(this, "scan: closed without a code")
            return
        }
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    // ---- UI ---------------------------------------------------------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke > 0) setStroke(dp(stroke), strokeColor)
        }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun label(s: String) = text(s.uppercase(), 12f, mute).apply {
        letterSpacing = 0.12f
    }

    private fun pill(s: String, primary: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = s
        textSize = 16f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (primary) onAccent else fg)
        background = if (primary) rounded(accent, 28) else rounded(card, 28, 1, line)
        setPadding(dp(18), dp(14), dp(18), dp(14))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun linkText(s: String, onClick: () -> Unit) = text(s, 14f, accent, true).apply {
        setPadding(dp(10), dp(8), dp(4), dp(8))
        setOnClickListener { onClick() }
    }

    private fun cardView(content: LinearLayout.() -> Unit): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(card, 18, 1, line)
        setPadding(dp(18), dp(16), dp(18), dp(16))
        content()
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(14) }
    }

    private fun editor(hint: String, value: String, mono: Boolean, onChange: (String) -> Unit) = EditText(this).apply {
        setText(value)
        this.hint = hint
        setHintTextColor(mute)
        setTextColor(fg)
        textSize = 15f
        if (mono) typeface = Typeface.MONOSPACE
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        background = rounded(field, 12, 1, line)
        setPadding(dp(14), dp(13), dp(14), dp(13))
        isSingleLine = true
        addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) { onChange(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    private fun spacer(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(28))
        }

        // Header
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.mipmap.ic_launcher)
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            })
            addView(text("Send to Megatron", 23f, fg, true).apply { setPadding(dp(12), 0, 0, 0) })
        })

        // Pairing state
        val paired = code.isNotEmpty()
        root.addView(text(if (paired) "Paired with your TV" else "Not paired yet", 13f,
            if (paired) accent else mute, true).apply {
            background = rounded(if (dark) 0x2E4FC3F7 else 0xFFE1F0FA.toInt(), 20)
            setPadding(dp(14), dp(5), dp(14), dp(5))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(16) }
        })

        // Link card
        root.addView(cardView {
            addView(label("Stream link"))
            addView(spacer(8))
            addView(editor("https://... or paste a link", draft, true) { draft = it })
            addView(spacer(12))
            addView(pill("Send to TV", true) { send(draft) })
            addView(spacer(8))
            addView(pill("Add to queue", false) { addToQueue(draft) })
            if (status.isNotEmpty()) {
                addView(text(status, 14f, if (statusBad) bad else accent).apply { setPadding(0, dp(12), 0, 0) })
            }
        })

        // Subtitle keys: typed once here, taken by the TV from the same mailbox.
        root.addView(cardView {
            addView(label("Subtitle keys"))
            addView(text("Type a key once here instead of with the TV remote. On the TV: Settings, Subtitle downloads, " +
                "Get keys from your phone.", 12f, mute).apply { setPadding(0, dp(4), 0, dp(6)) })
            addView(editor("SubDL key", kdlDraft, true) { kdlDraft = it })
            addView(spacer(8))
            addView(editor("SubSource key", ksrcDraft, true) { ksrcDraft = it })
            addView(spacer(12))
            addView(pill("Send keys to TV", false) { sendKeys() })
            val saved = savedKeysLine()
            if (saved.isNotEmpty()) addView(text(saved, 13f, mute).apply { setPadding(0, dp(10), 0, 0) })
            if (keysStatus.isNotEmpty()) {
                addView(text(keysStatus, 14f, if (keysStatusBad) bad else accent).apply { setPadding(0, dp(8), 0, 0) })
            }
        })

        // Queue
        val queue = list("queue")
        if (queue.isNotEmpty()) {
            root.addView(cardView {
                addView(label("Queue"))
                addView(text("The TV plays the newest link when you press the button, so send one at a time.", 12f, mute)
                    .apply { setPadding(0, dp(4), 0, dp(4)) })
                queue.forEachIndexed { i, u ->
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(text(u, 14f, fg).apply {
                            maxLines = 2
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        addView(linkText("Send") { send(u, i) })
                        addView(linkText("Remove") {
                            val q = list("queue"); if (i < q.size) { q.removeAt(i); saveList("queue", q) }; render()
                        })
                        setPadding(0, dp(6), 0, dp(6))
                    })
                }
            })
        }

        // Recent
        val recent = list("recent")
        if (recent.isNotEmpty()) {
            root.addView(cardView {
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(label("Recently sent").apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    addView(linkText("Clear") { saveList("recent", emptyList()); render() })
                })
                recent.forEach { u ->
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(text(u, 14f, mute).apply {
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        addView(linkText("Send again") { send(u) })
                        setPadding(0, dp(6), 0, dp(6))
                    })
                }
            })
        }

        // Pairing card
        root.addView(cardView {
            addView(label("Pairing"))
            addView(spacer(8))
            if (paired) {
                val c = code
                val shown = if (c.length > 4) c.take(2) + "\u2022".repeat(c.length - 4) + c.takeLast(2) else c
                addView(text(shown, 18f, fg, true).apply { typeface = Typeface.MONOSPACE; letterSpacing = 0.15f })
                addView(spacer(10))
                addView(pill("Scan a new QR code", false) { scan() })
                addView(spacer(8))
                addView(pill("Forget this TV", false) { code = ""; pairStatus = ""; render() })
            } else {
                addView(text("On the TV open Settings, then Cast from another device, and scan the QR code. " +
                    "Or type the code shown there.", 14f, mute).apply { setPadding(0, 0, 0, dp(12)) })
                addView(pill("Scan the QR code", true) { scan() })
                addView(spacer(10))
                addView(editor("or type the code", codeDraft, true) { codeDraft = it })
                addView(spacer(8))
                addView(pill("Save code", false) {
                    val c = parseCode(codeDraft)
                    if (c == null) setPairStatus("That does not look like a pairing code.", true)
                    else { code = c; codeDraft = ""; setPairStatus("Paired with your TV.", false) }
                })
            }
            if (pairStatus.isNotEmpty()) {
                addView(text(pairStatus, 13f, if (pairStatusBad) bad else accent).apply { setPadding(0, dp(10), 0, 0) })
            }
        })

        // Private-code warning
        root.addView(text("Keep your pairing code private. Anyone who has it can send links to your TV. " +
            "Do not post it or share screenshots of it. You can make a new code in the TV app's Settings.",
            13f, warnFg).apply {
            background = rounded(warnBg, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(14) }
        })

        // Support log
        root.addView(cardView {
            addView(label("Support log"))
            addView(spacer(6))
            addView(text("If something does not work, send the log to the developer. It has no pairing code and no links.", 13f, mute))
            addView(spacer(10))
            addView(pill("Share log", false) {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Megatron Send log")
                    .putExtra(Intent.EXTRA_TEXT, AppLog.text(this@MainActivity))
                startActivity(Intent.createChooser(i, "Share log"))
            })
            addView(spacer(8))
            addView(pill("Copy log", false) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Megatron Send log", AppLog.text(this@MainActivity)))
                android.widget.Toast.makeText(this@MainActivity, "Log copied", android.widget.Toast.LENGTH_SHORT).show()
            })
        }.also { (it.layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(14) })

        root.addView(text("Megatron Send is part of Megatron, a fork of Tessel by Patrick (MIT). No account. " +
            "Links go through the free ntfy.sh service.", 12f, mute).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(18), dp(8), 0)
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            addView(root)
        })
    }
}
