package com.allplay.player

import android.app.Activity
import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/** Music player screen: album art, transport controls, seek, queue = the list the user came from. */
class MusicActivity : Activity() {

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private lateinit var artView: ImageView
    private lateinit var titleText: TextView
    private lateinit var artistText: TextView
    private lateinit var posText: TextView
    private lateinit var durText: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var playPauseBtn: ImageButton
    private val handler = Handler(Looper.getMainLooper())
    private var userSeeking = false

    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        connectController()
    }

    private fun buildUi() {
        val root = Ui.screenRoot(this)
        val scroll = LinearLayout(this)
        scroll.orientation = LinearLayout.VERTICAL
        scroll.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 20))
        root.addView(scroll)

        val back = Ui.plainButton(this, "Back")
        back.setOnClickListener { finish() }
        val backP = Ui.lp(this, 100, -2)
        back.layoutParams = backP
        scroll.addView(back)

        artView = ImageView(this)
        val artP = LinearLayout.LayoutParams(Ui.dp(this, 260), Ui.dp(this, 260))
        artP.gravity = Gravity.CENTER_HORIZONTAL
        artP.setMargins(0, Ui.dp(this, 24), 0, Ui.dp(this, 20))
        artView.layoutParams = artP
        artView.scaleType = ImageView.ScaleType.CENTER_CROP
        artView.setBackgroundResource(R.drawable.bg_thumb)
        scroll.addView(artView)

        titleText = Ui.text(this, "", 20f, Ui.TEXT, bold = true, gravity = Gravity.CENTER)
        titleText.maxLines = 2
        scroll.addView(titleText)
        artistText = Ui.text(this, "", 14f, Ui.MUTED, gravity = Gravity.CENTER)
        val aP = Ui.lp(this, -1, -2)
        Ui.margins(aP, this, 0, 4, 0, 16)
        artistText.layoutParams = aP
        scroll.addView(artistText)

        val seekRow = LinearLayout(this)
        seekRow.orientation = LinearLayout.HORIZONTAL
        seekRow.gravity = Gravity.CENTER_VERTICAL
        posText = Ui.text(this, "0:00", 12f, Ui.MUTED)
        seekRow.addView(posText)
        seekBar = SeekBar(this)
        val sbP = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        seekBar.layoutParams = sbP
        seekBar.max = 1000
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val c = controller ?: return
                    if (c.duration > 0) {
                        posText.text = MediaStoreHelper.formatDuration(c.duration * progress / 1000)
                    }
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                userSeeking = true
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                userSeeking = false
                val c = controller ?: return
                if (c.duration > 0) c.seekTo(c.duration * (sb?.progress ?: 0) / 1000)
            }
        })
        seekRow.addView(seekBar)
        durText = Ui.text(this, "0:00", 12f, Ui.MUTED)
        seekRow.addView(durText)
        scroll.addView(seekRow)

        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.gravity = Gravity.CENTER
        val bP = Ui.lp(this, -1, -2)
        Ui.margins(bP, this, 0, 18, 0, 0)
        btnRow.layoutParams = bP
        btnRow.addView(bigButton(R.drawable.ic_prev) { controller?.seekToPreviousMediaItem() })
        playPauseBtn = bigButton(R.drawable.ic_pause) { togglePlay() }
        btnRow.addView(playPauseBtn)
        btnRow.addView(bigButton(R.drawable.ic_next) { controller?.seekToNextMediaItem() })
        scroll.addView(btnRow)

        val note = Ui.text(
            this,
            "Background play is on: music keeps playing with the screen off. " +
                "Use the notification to pause or skip.",
            13f, Ui.MUTED, gravity = Gravity.CENTER
        )
        val nP = Ui.lp(this, -1, -2)
        Ui.margins(nP, this, 0, 22, 0, 0)
        note.layoutParams = nP
        scroll.addView(note)

        setContentView(root)
    }

    private fun bigButton(iconRes: Int, action: () -> Unit): ImageButton {
        val b = ImageButton(this)
        b.setImageResource(iconRes)
        b.setColorFilter(Ui.ACCENT)
        b.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        b.layoutParams = LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64))
        b.setOnClickListener { action() }
        return b
    }

    private fun connectController() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val c = future.get()
                controller = c
                onControllerReady(c)
            } catch (t: Throwable) {
                AppLog.log("music", "controller failed: ${t.message}")
                Toast.makeText(this, "Player failed to start", Toast.LENGTH_LONG).show()
            }
        }, MoreExecutors.directExecutor())
    }

    private fun onControllerReady(c: MediaController) {
        val queue = PlayQueue.audios
        if (queue.isEmpty()) {
            Toast.makeText(this, "Nothing to play", Toast.LENGTH_SHORT).show()
            return
        }
        val startIndex = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, queue.size - 1)
        val items = queue.map { a ->
            MediaItem.Builder()
                .setUri(a.uri)
                .setMediaId(a.uri.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(a.title)
                        .setArtist(a.artist)
                        .setAlbumTitle(a.album)
                        .build()
                )
                .build()
        }
        c.setMediaItems(items, startIndex, 0L)
        c.setPlaybackSpeed(Prefs.defaultSpeed(this))
        c.prepare()
        c.play()
        showTrack(queue[startIndex])
        c.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val idx = c.currentMediaItemIndex
                if (idx in queue.indices) showTrack(queue[idx])
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayButton()
            }
        })
        handler.post(ticker)
    }

    private fun showTrack(track: AudioItem) {
        titleText.text = track.title
        artistText.text = if (track.artist.isNotBlank()) {
            "${track.artist} — ${track.album}"
        } else track.album
        artView.setImageResource(R.drawable.ic_music)
        artView.setColorFilter(Ui.MUTED)
        Thread {
            val bmp: Bitmap? = try {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(this, track.uri)
                    val bytes = r.embeddedPicture
                    if (bytes != null) {
                        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else null
                } finally {
                    r.release()
                }
            } catch (t: Throwable) {
                null
            }
            if (bmp != null) {
                runOnUiThread {
                    artView.clearColorFilter()
                    artView.setImageBitmap(bmp)
                }
            }
        }.start()
    }

    private fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
        updatePlayButton()
    }

    private fun updatePlayButton() {
        val c = controller ?: return
        playPauseBtn.setImageResource(if (c.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
    }

    private fun updateProgress() {
        val c = controller ?: return
        val dur = c.duration
        if (dur > 0 && !userSeeking) {
            seekBar.progress = ((c.currentPosition * 1000) / dur).toInt().coerceIn(0, 1000)
            posText.text = MediaStoreHelper.formatDuration(c.currentPosition)
            durText.text = MediaStoreHelper.formatDuration(dur)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INDEX = "extra_music_index"
    }
}
