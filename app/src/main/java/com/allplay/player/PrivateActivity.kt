package com.allplay.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** PIN-gated private section: videos copied into the app's internal storage. */
class PrivateActivity : Activity() {

    private lateinit var listContainer: LinearLayout
    private var unlocked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = Ui.screenRoot(this)
        root.addView(Ui.header(this, "Private Folder", "শুধু আপনার জন্য — Only you can open this"))
        val scroll = ScrollView(this)
        scroll.layoutParams = LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
        listContainer = LinearLayout(this)
        listContainer.orientation = LinearLayout.VERTICAL
        listContainer.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16))
        scroll.addView(listContainer)
        root.addView(scroll)
        setContentView(root)

        val back = Ui.plainButton(this, "Back")
        back.setOnClickListener { finish() }

        if (!Prefs.hasPin(this)) {
            askSetPin()
        } else {
            askEnterPin()
        }
    }

    private fun pinInput(hint: String): EditText {
        val input = EditText(this)
        input.hint = hint
        input.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.setSingleLine(true)
        return input
    }

    private fun askSetPin() {
        val input = pinInput("Choose a 4-digit PIN")
        AlertDialog.Builder(this)
            .setTitle("Set Private PIN")
            .setMessage("This PIN protects the private folder. It is stored hashed, never in plain text.")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Save") { _, _ ->
                val pin = input.text.toString().trim()
                if (pin.length == 4) {
                    Prefs.setPin(this, pin)
                    unlocked = true
                    Toast.makeText(this, "PIN set", Toast.LENGTH_SHORT).show()
                    showList()
                } else {
                    Toast.makeText(this, "PIN must be exactly 4 digits", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .show()
    }

    private fun askEnterPin() {
        val input = pinInput("Enter your 4-digit PIN")
        AlertDialog.Builder(this)
            .setTitle("Private Folder Locked")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Unlock") { _, _ ->
                if (Prefs.checkPin(this, input.text.toString().trim())) {
                    unlocked = true
                    showList()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .show()
    }

    private fun showList() {
        if (!unlocked) return
        listContainer.removeAllViews()
        val items = PrivateStore.list(this)
        val note = Ui.text(
            this,
            "These are copies stored inside Smart Player only. The originals stay untouched in your gallery. " +
                "To add a video, long-press it in the Videos tab and choose Move to Private.",
            13f, Ui.MUTED
        )
        val nP = Ui.lp(this, -1, -2)
        Ui.margins(nP, this, 2, 4, 0, 12)
        note.layoutParams = nP
        listContainer.addView(note)
        if (items.isEmpty()) {
            val card = Ui.card(this)
            card.addView(Ui.text(this, "No private videos yet", 15f, Ui.MUTED, gravity = Gravity.CENTER))
            listContainer.addView(card)
            return
        }
        for (item in items) {
            val card = Ui.card(this)
            card.orientation = LinearLayout.HORIZONTAL
            card.gravity = Gravity.CENTER_VERTICAL
            val p = Ui.lp(this, -1, -2)
            Ui.margins(p, this, 0, 0, 0, 10)
            card.layoutParams = p
            card.addView(Ui.icon(this, R.drawable.ic_shield, 26, Ui.ACCENT))
            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            val tP = LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            tP.setMargins(Ui.dp(this, 12), 0, 0, 0)
            texts.layoutParams = tP
            texts.addView(Ui.text(this, item.title, 15f, Ui.TEXT, bold = true))
            texts.addView(Ui.text(this, MediaStoreHelper.formatSize(item.sizeBytes), 12f, Ui.MUTED))
            card.addView(texts)
            card.setOnClickListener { playPrivate(items, items.indexOf(item)) }
            card.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setTitle(item.title)
                    .setItems(arrayOf("Play", "Delete copy")) { _, which ->
                        if (which == 0) {
                            playPrivate(items, items.indexOf(item))
                        } else {
                            if (PrivateStore.delete(this, item)) {
                                Toast.makeText(this, "Copy deleted", Toast.LENGTH_SHORT).show()
                                showList()
                            }
                        }
                    }
                    .show()
                true
            }
            listContainer.addView(card)
        }
    }

    private fun playPrivate(items: List<PrivateVideo>, index: Int) {
        if (index < 0) return
        PlayQueue.videos = items.map { pv ->
            VideoItem(
                id = -1L,
                uri = Uri.fromFile(pv.file),
                title = pv.title,
                durationMs = 0L,
                sizeBytes = pv.sizeBytes,
                width = 0,
                height = 0,
                folder = "Private",
                path = pv.file.absolutePath,
                dateAddedSec = 0L
            )
        }
        val intent = Intent(this, PlayerActivity::class.java)
        intent.putExtra(PlayerActivity.EXTRA_INDEX, index)
        startActivity(intent)
    }
}
