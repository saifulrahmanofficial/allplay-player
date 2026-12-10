package com.allplay.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private lateinit var container: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = Ui.screenRoot(this)
        root.addView(Ui.header(this, "Settings", "সেটিংস"))
        val scroll = ScrollView(this)
        scroll.layoutParams = LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
        container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16))
        scroll.addView(container)
        root.addView(scroll)
        setContentView(root)
        build()
    }

    private fun build() {
        container.removeAllViews()
        container.addView(
            row(
                "Default playback speed",
                "${Prefs.defaultSpeed(this)}x — used when a video or song starts"
            ) { chooseSpeed() }
        )
        container.addView(
            row(
                "Resume playback",
                if (Prefs.resumeEnabled(this)) {
                    "On — videos restart where you left them"
                } else {
                    "Off — videos always start from the beginning"
                }
            ) {
                val next = !Prefs.resumeEnabled(this)
                Prefs.setResumeEnabled(this, next)
                Toast.makeText(this, "Resume: ${if (next) "On" else "Off"}", Toast.LENGTH_SHORT).show()
                build()
            }
        )
        container.addView(
            row(
                "Theme",
                "Light theme with one strong orange accent. Dark player screen for video."
            ) {
                Toast.makeText(this, "The light theme is the current design", Toast.LENGTH_SHORT).show()
            }
        )
        container.addView(
            row("Console (app log)", "View, copy or clear the in-app log") {
                startActivity(Intent(this, ConsoleActivity::class.java))
            }
        )
        container.addView(
            row("Crash log", "See the recorded trace if the app ever crashed") {
                val crash = CrashLog.read(this)
                if (crash == null) {
                    Toast.makeText(this, "No crash recorded", Toast.LENGTH_SHORT).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Crash log")
                        .setMessage(crash.take(3000))
                        .setPositiveButton("OK", null)
                        .setNegativeButton("Clear") { _, _ -> CrashLog.clear(this) }
                        .show()
                }
            }
        )
        container.addView(
            row("About", "Smart Player version 1.0 (versionCode 1)") {
                AlertDialog.Builder(this)
                    .setTitle("About Smart Player")
                    .setMessage(
                        "Smart Player 1.0\nNative Android video and music player.\n" +
                            "Engine: Media3 ExoPlayer.\nPackage: com.allplay.player"
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }
        )
        val back = Ui.plainButton(this, "Back")
        val bP = Ui.lp(this, -1, -2)
        Ui.margins(bP, this, 0, 16, 0, 0)
        back.layoutParams = bP
        back.setOnClickListener { finish() }
        container.addView(back)
    }

    private fun row(title: String, sub: String, action: () -> Unit): LinearLayout {
        val card = Ui.card(this)
        val p = Ui.lp(this, -1, -2)
        Ui.margins(p, this, 0, 0, 0, 10)
        card.layoutParams = p
        card.addView(Ui.text(this, title, 16f, Ui.TEXT, bold = true))
        card.addView(Ui.text(this, sub, 13f, Ui.MUTED))
        card.setOnClickListener { action() }
        return card
    }

    private fun chooseSpeed() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val labels = speeds.map { "${it}x" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Default playback speed")
            .setItems(labels) { _, which ->
                Prefs.setDefaultSpeed(this, speeds[which])
                Toast.makeText(this, "Default speed: ${speeds[which]}x", Toast.LENGTH_SHORT).show()
                build()
            }
            .show()
    }
}
