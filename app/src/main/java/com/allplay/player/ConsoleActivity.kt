package com.allplay.player

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** In-app console: shows the AppLog lines with Refresh / Copy / Clear. */
class ConsoleActivity : Activity() {

    private lateinit var logText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = Ui.screenRoot(this)
        root.addView(Ui.header(this, "Console", "অ্যাপের লগ"))
        val scroll = ScrollView(this)
        scroll.layoutParams = LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
        val inner = LinearLayout(this)
        inner.orientation = LinearLayout.VERTICAL
        inner.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16))
        val card = Ui.card(this)
        logText = TextView(this)
        logText.setTextSize(12f)
        logText.setTextColor(Ui.TEXT)
        logText.setTextIsSelectable(true)
        logText.typeface = android.graphics.Typeface.MONOSPACE
        card.addView(logText)
        inner.addView(card)
        scroll.addView(inner)
        root.addView(scroll)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 14))
        val refresh = Ui.plainButton(this, "Refresh")
        refresh.setOnClickListener { refresh() }
        val copy = Ui.plainButton(this, "Copy")
        copy.setOnClickListener {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Smart Player log", logText.text.toString()))
            Toast.makeText(this, "Log copied", Toast.LENGTH_SHORT).show()
        }
        val clear = Ui.plainButton(this, "Clear")
        clear.setOnClickListener {
            AppLog.clear()
            AppLog.log("console", "log cleared")
            refresh()
        }
        val back = Ui.plainButton(this, "Back")
        back.setOnClickListener { finish() }
        for (b in listOf(refresh, copy, clear, back)) {
            val p = LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            p.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0)
            b.layoutParams = p
            bar.addView(b)
        }
        root.addView(bar)
        setContentView(root)
        refresh()
    }

    private fun refresh() {
        logText.text = AppLog.text()
    }
}
