package com.allplay.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

class PlayerActivity : Activity() {

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private lateinit var playerView: PlayerView
    private lateinit var topBar: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var centerOverlay: TextView
    private lateinit var posText: TextView
    private lateinit var durText: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var playPauseBtn: ImageButton
    private lateinit var unlockBtn: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var controlsVisible = true
    private var locked = false
    private var fullscreen = false
    private var startIndex = 0
    private var userSeeking = false

    private val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        startIndex = intent.getIntExtra(EXTRA_INDEX, 0)
        buildUi()
        connectController()
        AppLog.log("player", "opened at index $startIndex of ${PlayQueue.videos.size}")
    }

    // ------------------------------------------------------------ UI
    private fun buildUi() {
        val root = FrameLayout(this)
        root.setBackgroundColor(android.graphics.Color.BLACK)

        playerView = PlayerView(this)
        playerView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        playerView.useController = false
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        root.addView(playerView)

        // Gesture layer (below the bars, above the video)
        val gesture = View(this)
        gesture.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        gesture.setOnTouchListener { _, ev -> onGestureTouch(ev) }
        root.addView(gesture)

        centerOverlay = TextView(this)
        centerOverlay.setTextColor(android.graphics.Color.WHITE)
        centerOverlay.setTextSize(17f)
        centerOverlay.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10))
        centerOverlay.background = Ui.rounded(0xB3000000.toInt(), 20, this)
        val coParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        coParams.gravity = Gravity.CENTER
        centerOverlay.layoutParams = coParams
        centerOverlay.visibility = View.GONE
        root.addView(centerOverlay)

        // Top bar
        topBar = LinearLayout(this)
        topBar.orientation = LinearLayout.HORIZONTAL
        topBar.gravity = Gravity.CENTER_VERTICAL
        topBar.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10))
        topBar.setBackgroundColor(0x66000000)
        val topParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        topParams.gravity = Gravity.TOP
        topBar.layoutParams = topParams
        topBar.addView(barButton(R.drawable.ic_back) { finish() })
        titleText = TextView(this)
        titleText.setTextColor(android.graphics.Color.WHITE)
        titleText.setTextSize(15f)
        titleText.maxLines = 1
        val ttParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        ttParams.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0)
        titleText.layoutParams = ttParams
        topBar.addView(titleText)
        topBar.addView(barButton(R.drawable.ic_speed) { chooseSpeed() })
        topBar.addView(barButton(R.drawable.ic_pip) { enterPip() })
        topBar.addView(barButton(R.drawable.ic_lock) { setLocked(true) })
        root.addView(topBar)

        // Bottom bar
        bottomBar = LinearLayout(this)
        bottomBar.orientation = LinearLayout.VERTICAL
        bottomBar.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 12))
        bottomBar.setBackgroundColor(0x66000000)
        val botParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        botParams.gravity = Gravity.BOTTOM
        bottomBar.layoutParams = botParams

        val seekRow = LinearLayout(this)
        seekRow.orientation = LinearLayout.HORIZONTAL
        seekRow.gravity = Gravity.CENTER_VERTICAL
        posText = timeText("0:00")
        seekRow.addView(posText)
        seekBar = SeekBar(this)
        val sbParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        seekBar.layoutParams = sbParams
        seekBar.max = 1000
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val c = controller ?: return
                    val dur = c.duration
                    if (dur > 0) {
                        posText.text = MediaStoreHelper.formatDuration(dur * progress / 1000)
                    }
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                userSeeking = true
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                userSeeking = false
                val c = controller ?: return
                val dur = c.duration
                if (dur > 0) c.seekTo(dur * (sb?.progress ?: 0) / 1000)
            }
        })
        seekRow.addView(seekBar)
        durText = timeText("0:00")
        seekRow.addView(durText)
        bottomBar.addView(seekRow)

        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.gravity = Gravity.CENTER
        btnRow.addView(barButton(R.drawable.ic_prev) { controller?.seekToPreviousMediaItem() })
        playPauseBtn = barButton(R.drawable.ic_pause) { togglePlay() }
        btnRow.addView(playPauseBtn)
        btnRow.addView(barButton(R.drawable.ic_next) { controller?.seekToNextMediaItem() })
        btnRow.addView(barButton(R.drawable.ic_fullscreen) { toggleFullscreen() })
        bottomBar.addView(btnRow)
        root.addView(bottomBar)

        // Unlock button (only visible while locked)
        unlockBtn = TextView(this)
        unlockBtn.text = "Tap to unlock"
        unlockBtn.setTextColor(android.graphics.Color.WHITE)
        unlockBtn.setTextSize(15f)
        unlockBtn.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12))
        unlockBtn.background = Ui.rounded(0xB3000000.toInt(), 22, this)
        val unParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        unParams.gravity = Gravity.CENTER
        unlockBtn.layoutParams = unParams
        unlockBtn.visibility = View.GONE
        unlockBtn.setOnClickListener { setLocked(false) }
        root.addView(unlockBtn)

        setContentView(root)
    }

    private fun timeText(value: String): TextView {
        val tv = TextView(this)
        tv.text = value
        tv.setTextColor(android.graphics.Color.WHITE)
        tv.setTextSize(12f)
        return tv
    }

    private fun barButton(iconRes: Int, action: () -> Unit): ImageButton {
        val b = ImageButton(this)
        b.setImageResource(iconRes)
        b.setColorFilter(android.graphics.Color.WHITE)
        b.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        b.layoutParams = LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48))
        b.setOnClickListener { action() }
        return b
    }

    // ------------------------------------------------------------ controller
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
                AppLog.log("player", "controller failed: ${t.message}")
                Toast.makeText(this, "Player failed to start", Toast.LENGTH_LONG).show()
            }
        }, MoreExecutors.directExecutor())
    }

    private fun onControllerReady(c: MediaController) {
        playerView.player = c
        val queue = PlayQueue.videos
        if (queue.isEmpty()) {
            Toast.makeText(this, "Nothing to play", Toast.LENGTH_SHORT).show()
            return
        }
        val items = queue.map { v ->
            MediaItem.Builder()
                .setUri(v.uri)
                .setMediaId(v.uri.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(v.title).build()
                )
                .build()
        }
        val index = startIndex.coerceIn(0, items.size - 1)
        val first = queue[index]
        var resumeAt = 0L
        if (Prefs.resumeEnabled(this)) {
            resumeAt = Prefs.resumePosition(this, first.uri.toString())
        }
        c.setMediaItems(items, index, resumeAt)
        c.setPlaybackSpeed(Prefs.defaultSpeed(this))
        c.prepare()
        c.play()
        titleText.text = first.title
        if (first.width > first.height && first.height > 0) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        c.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val idx = c.currentMediaItemIndex
                if (idx in queue.indices) {
                    titleText.text = queue[idx].title
                    AppLog.log("player", "now playing: ${queue[idx].title}")
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    val item = c.currentMediaItem
                    if (item != null) {
                        Prefs.clearResumePosition(this@PlayerActivity, item.mediaId)
                    }
                }
                updatePlayButton()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayButton()
            }
        })
        handler.post(ticker)
    }

    private fun updatePlayButton() {
        val c = controller ?: return
        playPauseBtn.setImageResource(if (c.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
    }

    private fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
        updatePlayButton()
    }

    private fun updateProgress() {
        val c = controller ?: return
        val dur = c.duration
        val pos = c.currentPosition
        if (dur > 0 && !userSeeking) {
            seekBar.progress = ((pos * 1000) / dur).toInt().coerceIn(0, 1000)
            posText.text = MediaStoreHelper.formatDuration(pos)
            durText.text = MediaStoreHelper.formatDuration(dur)
        }
        // Save resume point every tick-throttled (every ~5 s of playback).
        val item = c.currentMediaItem
        if (item != null && c.isPlaying && pos > 3000) {
            val key = item.mediaId
            if (pos % 5000 < 600) {
                Prefs.saveResumePosition(this, key, pos)
            }
        }
    }

    // ------------------------------------------------------------ features
    private fun chooseSpeed() {
        val labels = speeds.map { "${it}x" }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("Playback speed")
            .setItems(labels) { _, which ->
                val speed = speeds[which]
                controller?.setPlaybackSpeed(speed)
                Prefs.setDefaultSpeed(this, speed)
                Toast.makeText(this, "Speed: ${speed}x", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun setLocked(value: Boolean) {
        locked = value
        AppLog.log("player", "screen lock: $value")
        if (locked) {
            topBar.visibility = View.GONE
            bottomBar.visibility = View.GONE
            unlockBtn.visibility = View.VISIBLE
        } else {
            unlockBtn.visibility = View.GONE
            setControlsVisible(true)
        }
    }

    private fun setControlsVisible(visible: Boolean) {
        controlsVisible = visible
        val vis = if (visible) View.VISIBLE else View.GONE
        if (!locked) {
            topBar.visibility = vis
            bottomBar.visibility = vis
        }
    }

    private fun toggleFullscreen() {
        fullscreen = !fullscreen
        if (fullscreen) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            hideSystemBars()
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            showSystemBars()
        }
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.hide(
                android.view.WindowInsets.Type.statusBars() or
                    android.view.WindowInsets.Type.navigationBars()
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    private fun showSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.show(
                android.view.WindowInsets.Type.statusBars() or
                    android.view.WindowInsets.Type.navigationBars()
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= 26) {
            val c = controller
            val item = c?.currentMediaItem
            var w = 16
            var h = 9
            if (item != null) {
                val idx = c.currentMediaItemIndex
                val q = PlayQueue.videos
                if (idx in q.indices && q[idx].width > 0 && q[idx].height > 0) {
                    w = q[idx].width
                    h = q[idx].height
                }
            }
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(w, h))
                .build()
            enterPictureInPictureMode(params)
            AppLog.log("player", "entered PiP")
        } else {
            Toast.makeText(this, "Picture-in-picture needs Android 8+", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val c = controller ?: return
        if (c.isPlaying && !locked && Build.VERSION.SDK_INT >= 26) {
            enterPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean, newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            topBar.visibility = View.GONE
            bottomBar.visibility = View.GONE
        } else if (!locked) {
            setControlsVisible(true)
        }
    }

    // ------------------------------------------------------------ gestures
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var gestureMode = 0 // 0 undecided, 1 seek, 2 brightness, 3 volume
    private var startBrightness = 0.5f
    private var startVolume = 0
    private var startPositionMs = 0L
    private var lastTapTime = 0L
    private var lastTapX = 0f

    private fun onGestureTouch(ev: MotionEvent): Boolean {
        if (locked) {
            if (ev.action == MotionEvent.ACTION_DOWN) {
                unlockBtn.visibility = View.VISIBLE
            }
            return true
        }
        val width = playerView.width.coerceAtLeast(1)
        val height = playerView.height.coerceAtLeast(1)
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                downTime = System.currentTimeMillis()
                gestureMode = 0
                val lp = window.attributes
                startBrightness = if (lp.screenBrightness < 0) 0.5f else lp.screenBrightness
                val am = getSystemService(AUDIO_SERVICE) as AudioManager
                startVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                startPositionMs = controller?.currentPosition ?: 0L
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (gestureMode == 0) {
                    gestureMode = when {
                        kotlin.math.abs(dx) > 40 && kotlin.math.abs(dx) > kotlin.math.abs(dy) -> 1
                        kotlin.math.abs(dy) > 40 -> if (downX < width / 2) 2 else 3
                        else -> 0
                    }
                }
                when (gestureMode) {
                    1 -> {
                        val c = controller ?: return true
                        val dur = c.duration
                        if (dur > 0) {
                            val delta = (dx / width * dur).toLong()
                            val target = (startPositionMs + delta).coerceIn(0, dur)
                            showCenter(
                                "${MediaStoreHelper.formatDuration(target)} / " +
                                    MediaStoreHelper.formatDuration(dur)
                            )
                        }
                    }
                    2 -> {
                        val change = -dy / height
                        val value = (startBrightness + change).coerceIn(0.01f, 1.0f)
                        val lp = window.attributes
                        lp.screenBrightness = value
                        window.attributes = lp
                        showCenter("Brightness ${(value * 100).toInt()}%")
                    }
                    3 -> {
                        val am = getSystemService(AUDIO_SERVICE) as AudioManager
                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val change = (-dy / height * max).toInt()
                        val value = (startVolume + change).coerceIn(0, max)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                        showCenter("Volume ${(value * 100) / max}%")
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                val quick = System.currentTimeMillis() - downTime < 300
                when {
                    gestureMode == 1 -> {
                        val c = controller
                        if (c != null && c.duration > 0) {
                            val delta = (dx / width * c.duration).toLong()
                            c.seekTo((startPositionMs + delta).coerceIn(0, c.duration))
                        }
                        hideCenterSoon()
                    }
                    gestureMode == 2 || gestureMode == 3 -> hideCenterSoon()
                    quick && kotlin.math.abs(dx) < 20 && kotlin.math.abs(dy) < 20 -> {
                        val now = System.currentTimeMillis()
                        val isDouble = now - lastTapTime < 350 &&
                            kotlin.math.abs(ev.x - lastTapX) < Ui.dp(this, 120)
                        if (isDouble) {
                            val c = controller ?: return true
                            if (ev.x < width / 3) {
                                c.seekTo((c.currentPosition - 10_000).coerceAtLeast(0))
                                showCenter("-10s")
                            } else if (ev.x > width * 2 / 3) {
                                val dur = c.duration
                                val target = c.currentPosition + 10_000
                                c.seekTo(if (dur > 0) target.coerceAtMost(dur) else target)
                                showCenter("+10s")
                            } else {
                                togglePlay()
                            }
                            hideCenterSoon()
                            lastTapTime = 0L
                        } else {
                            lastTapTime = now
                            lastTapX = ev.x
                            handler.postDelayed({
                                if (System.currentTimeMillis() - lastTapTime >= 340 &&
                                    lastTapTime != 0L
                                ) {
                                    setControlsVisible(!controlsVisible)
                                    lastTapTime = 0L
                                }
                            }, 360)
                        }
                    }
                }
                gestureMode = 0
            }
        }
        return true
    }

    private fun showCenter(text: String) {
        centerOverlay.text = text
        centerOverlay.visibility = View.VISIBLE
    }

    private fun hideCenterSoon() {
        handler.postDelayed({ centerOverlay.visibility = View.GONE }, 700)
    }

    // ------------------------------------------------------------ lifecycle
    override fun onStop() {
        super.onStop()
        val c = controller
        val item = c?.currentMediaItem
        if (c != null && item != null && c.playbackState != Player.STATE_ENDED) {
            Prefs.saveResumePosition(this, item.mediaId, c.currentPosition)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INDEX = "extra_index"
    }
}
