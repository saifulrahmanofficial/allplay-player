package com.allplay.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private enum class Tab { VIDEOS, FOLDERS, MUSIC, MORE }

    private var tab = Tab.VIDEOS
    private var allVideos: List<VideoItem> = emptyList()
    private var allAudio: List<AudioItem> = emptyList()
    private var searchQuery = ""
    private var folderFilter: String? = null

    private lateinit var listContainer: LinearLayout
    private lateinit var searchInput: EditText
    private val navButtons = HashMap<Tab, TextView>()
    private val thumbExecutor = Executors.newFixedThreadPool(3)
    private var converting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.log("main", "onCreate")
        buildUi()
        showCrashIfAny()
        if (MediaStoreHelper.hasMediaPermission(this)) {
            loadMedia()
        } else {
            requestPermissions(MediaStoreHelper.requiredPermissions(), REQ_PERMS)
            showMessage("Permission needed", getString(R.string.perm_rationale))
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERMS) {
            if (MediaStoreHelper.hasMediaPermission(this)) {
                loadMedia()
            } else {
                showMessage("No access", "Media permission was denied, so no videos can be listed.")
            }
        }
    }

    // ------------------------------------------------------------- UI shell
    private fun buildUi() {
        val root = Ui.screenRoot(this)

        root.addView(Ui.header(this, "Smart Player", "সব ভিডিও ও গান এক অ্যাপে — All your videos and music"))

        // Search bar
        val searchWrap = LinearLayout(this)
        searchWrap.orientation = LinearLayout.HORIZONTAL
        searchWrap.gravity = Gravity.CENTER_VERTICAL
        searchWrap.background = Ui.rounded(Color.WHITE, 24, this)
        searchWrap.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 8), 0)
        val sParams = Ui.lp(this, -1, 52)
        Ui.margins(sParams, this, 16, 4, 16, 8)
        searchWrap.layoutParams = sParams
        searchWrap.addView(Ui.icon(this, R.drawable.ic_search, 22, Ui.MUTED))
        searchInput = EditText(this)
        searchInput.hint = getString(R.string.search_hint)
        searchInput.setSingleLine(true)
        searchInput.setTextSize(15f)
        searchInput.setBackgroundColor(Color.TRANSPARENT)
        val eParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        eParams.setMargins(Ui.dp(this, 10), 0, 0, 0)
        searchInput.layoutParams = eParams
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString()?.trim()?.lowercase() ?: ""
                if (tab == Tab.FOLDERS) tab = Tab.VIDEOS
                refreshList()
                updateNav()
            }
        })
        searchWrap.addView(searchInput)
        root.addView(searchWrap)

        // Scrollable list area
        val scroll = ScrollView(this)
        scroll.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
        listContainer = LinearLayout(this)
        listContainer.orientation = LinearLayout.VERTICAL
        listContainer.setPadding(
            Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16)
        )
        scroll.addView(listContainer)
        root.addView(scroll)

        root.addView(buildBottomNav())
        setContentView(root)
    }

    private fun buildBottomNav(): View {
        val wrap = FrameLayout(this)
        wrap.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 14))
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.background = Ui.rounded(Color.WHITE, 26, this)
        bar.elevation = Ui.dp(this, 6).toFloat()
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8))
        wrap.addView(bar)
        addNavButton(bar, Tab.VIDEOS, R.drawable.ic_video, "Videos")
        addNavButton(bar, Tab.FOLDERS, R.drawable.ic_folder, "Folders")
        addNavButton(bar, Tab.MUSIC, R.drawable.ic_music, "Music")
        addNavButton(bar, Tab.MORE, R.drawable.ic_more, "More")
        return wrap
    }

    private fun addNavButton(bar: LinearLayout, t: Tab, iconRes: Int, label: String) {
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER
        cell.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        cell.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6))
        cell.isClickable = true
        val iv = Ui.icon(this, iconRes, 24, Ui.MUTED)
        iv.layoutParams = LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24))
        cell.addView(iv)
        val tv = Ui.text(this, label, 11f, Ui.MUTED, bold = true, gravity = Gravity.CENTER)
        cell.addView(tv)
        navButtons[t] = tv
        cell.setOnClickListener {
            tab = t
            folderFilter = null
            refreshList()
            updateNav()
        }
        bar.addView(cell)
    }

    private fun updateNav() {
        // Recolour by rebuilding the list header state: simple approach — store
        // labels and tint via the parent cells is overkill; we just refresh.
        for ((t, tv) in navButtons) {
            tv.setTextColor(if (t == tab) Ui.ACCENT else Ui.MUTED)
        }
    }

    // ------------------------------------------------------------- data
    private fun loadMedia() {
        Thread {
            val videos = try {
                MediaStoreHelper.queryVideos(this)
            } catch (t: Throwable) {
                AppLog.log("media", "video query failed: ${t.message}")
                emptyList()
            }
            val audio = try {
                MediaStoreHelper.queryAudio(this)
            } catch (t: Throwable) {
                AppLog.log("media", "audio query failed: ${t.message}")
                emptyList()
            }
            runOnUiThread {
                allVideos = videos
                allAudio = audio
                refreshList()
                updateNav()
            }
        }.start()
    }

    private fun filteredVideos(): List<VideoItem> {
        var list = allVideos
        folderFilter?.let { f -> list = list.filter { it.folder == f } }
        if (searchQuery.isNotEmpty()) {
            list = list.filter { it.title.lowercase().contains(searchQuery) }
        }
        return list
    }

    private fun filteredAudio(): List<AudioItem> {
        var list = allAudio
        if (searchQuery.isNotEmpty()) {
            list = list.filter {
                it.title.lowercase().contains(searchQuery) ||
                    it.artist.lowercase().contains(searchQuery)
            }
        }
        return list
    }

    private fun refreshList() {
        if (!::listContainer.isInitialized) return
        listContainer.removeAllViews()
        when (tab) {
            Tab.VIDEOS -> showVideos()
            Tab.FOLDERS -> showFolders()
            Tab.MUSIC -> showMusic()
            Tab.MORE -> showMore()
        }
    }

    private fun sectionTitle(text: String) {
        val tv = Ui.text(this, text, 15f, Ui.MUTED, bold = true)
        val p = Ui.lp(this, -1, -2)
        Ui.margins(p, this, 2, 10, 0, 8)
        tv.layoutParams = p
        listContainer.addView(tv)
    }

    private fun emptyNote(text: String) {
        val card = Ui.card(this)
        card.addView(Ui.text(this, text, 15f, Ui.MUTED, gravity = Gravity.CENTER))
        val p = Ui.lp(this, -1, -2)
        Ui.margins(p, this, 0, 6, 0, 6)
        card.layoutParams = p
        listContainer.addView(card)
    }

    // ------------------------------------------------------------- tabs
    private fun showVideos() {
        val videos = filteredVideos()
        val heading = when {
            folderFilter != null -> "$folderFilter — ${videos.size} videos"
            searchQuery.isNotEmpty() -> "${videos.size} results"
            else -> "Recent videos — ${videos.size}"
        }
        sectionTitle(heading)
        if (videos.isEmpty()) {
            emptyNote(getString(R.string.no_media))
            return
        }
        for (video in videos) {
            listContainer.addView(videoRow(video, videos))
        }
    }

    private fun videoRow(video: VideoItem, queue: List<VideoItem>): View {
        val card = Ui.card(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        val p = Ui.lp(this, -1, -2)
        Ui.margins(p, this, 0, 0, 0, 10)
        card.layoutParams = p

        val thumb = ImageView(this)
        thumb.layoutParams = LinearLayout.LayoutParams(Ui.dp(this, 112), Ui.dp(this, 64))
        thumb.scaleType = ImageView.ScaleType.CENTER_CROP
        thumb.setBackgroundResource(R.drawable.bg_thumb)
        card.addView(thumb)
        loadVideoThumb(video, thumb)

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val tParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        tParams.setMargins(Ui.dp(this, 12), 0, 0, 0)
        texts.layoutParams = tParams
        val title = Ui.text(this, video.title, 15f, Ui.TEXT, bold = true)
        title.maxLines = 2
        texts.addView(title)
        val meta = StringBuilder()
        meta.append(MediaStoreHelper.formatDuration(video.durationMs))
        meta.append("  •  ").append(MediaStoreHelper.formatSize(video.sizeBytes))
        if (video.resolution.isNotEmpty()) meta.append("  •  ").append(video.resolution)
        texts.addView(Ui.text(this, meta.toString(), 12f, Ui.MUTED))
        texts.addView(Ui.text(this, video.folder, 12f, Ui.MUTED))
        card.addView(texts)

        card.setOnClickListener { openVideo(queue, queue.indexOf(video)) }
        card.setOnLongClickListener {
            showVideoOptions(video)
            true
        }
        return card
    }

    private fun showFolders() {
        val folders = MediaStoreHelper.foldersFrom(allVideos)
        sectionTitle("Folders — ${folders.size}")
        if (folders.isEmpty()) {
            emptyNote(getString(R.string.no_media))
            return
        }
        for (folder in folders) {
            val card = Ui.card(this)
            card.orientation = LinearLayout.HORIZONTAL
            card.gravity = Gravity.CENTER_VERTICAL
            val p = Ui.lp(this, -1, -2)
            Ui.margins(p, this, 0, 0, 0, 10)
            card.layoutParams = p
            val tile = FrameLayout(this)
            tile.layoutParams = LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52))
            tile.background = Ui.rounded(Color.rgb(0xFD, 0xED, 0xE3), 14, this)
            val iv = Ui.icon(this, R.drawable.ic_folder, 28, Ui.ACCENT)
            val ivP = FrameLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28))
            ivP.gravity = Gravity.CENTER
            iv.layoutParams = ivP
            tile.addView(iv)
            card.addView(tile)
            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            val tP = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            tP.setMargins(Ui.dp(this, 12), 0, 0, 0)
            texts.layoutParams = tP
            texts.addView(Ui.text(this, folder.name, 16f, Ui.TEXT, bold = true))
            texts.addView(
                Ui.text(
                    this,
                    "${folder.videoCount} videos  •  ${MediaStoreHelper.formatSize(folder.totalSizeBytes)}",
                    12f, Ui.MUTED
                )
            )
            card.addView(texts)
            card.setOnClickListener {
                folderFilter = folder.name
                tab = Tab.VIDEOS
                refreshList()
                updateNav()
            }
            listContainer.addView(card)
        }
    }

    private fun showMusic() {
        val tracks = filteredAudio()
        sectionTitle("Music — ${tracks.size} tracks")
        if (tracks.isEmpty()) {
            emptyNote("No music found yet")
            return
        }
        for (track in tracks) {
            val card = Ui.card(this)
            card.orientation = LinearLayout.HORIZONTAL
            card.gravity = Gravity.CENTER_VERTICAL
            val p = Ui.lp(this, -1, -2)
            Ui.margins(p, this, 0, 0, 0, 10)
            card.layoutParams = p
            val tile = FrameLayout(this)
            tile.layoutParams = LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52))
            tile.background = Ui.rounded(Color.rgb(0xE7, 0xF0, 0xFE), 14, this)
            val iv = Ui.icon(this, R.drawable.ic_music, 26, Color.rgb(0x1A, 0x56, 0xDB))
            val ivP = FrameLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26))
            ivP.gravity = Gravity.CENTER
            iv.layoutParams = ivP
            tile.addView(iv)
            card.addView(tile)
            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            val tP = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            tP.setMargins(Ui.dp(this, 12), 0, 0, 0)
            texts.layoutParams = tP
            val title = Ui.text(this, track.title, 15f, Ui.TEXT, bold = true)
            title.maxLines = 1
            texts.addView(title)
            val sub = if (track.artist.isNotBlank()) {
                "${track.artist}  •  ${MediaStoreHelper.formatDuration(track.durationMs)}"
            } else MediaStoreHelper.formatDuration(track.durationMs)
            texts.addView(Ui.text(this, sub, 12f, Ui.MUTED))
            card.addView(texts)
            card.setOnClickListener { openMusic(tracks, tracks.indexOf(track)) }
            card.setOnLongClickListener {
                showAudioOptions(track)
                true
            }
            listContainer.addView(card)
        }
    }

    private fun showMore() {
        sectionTitle("More — আরও")
        listContainer.addView(
            menuCard(R.drawable.ic_lock, "Private Folder", "PIN দিয়ে লুকানো ভিডিও — PIN-protected videos") {
                startActivity(Intent(this, PrivateActivity::class.java))
            }
        )
        listContainer.addView(
            menuCard(R.drawable.ic_settings, "Settings", "Playback speed, resume, theme") {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
        )
        listContainer.addView(
            menuCard(R.drawable.ic_console, "Console", "App log — কপি / পরিষ্কার করা যায়") {
                startActivity(Intent(this, ConsoleActivity::class.java))
            }
        )
        listContainer.addView(
            menuCard(R.drawable.ic_info, "About Smart Player", "Version 1.0 — native video and music player") {
                showMessage(
                    "About Smart Player",
                    "Smart Player 1.0\n\nA native Android video and music player. " +
                        "Plays local videos and music, background audio, picture-in-picture, " +
                        "a PIN private folder and video-to-audio conversion."
                )
            }
        )
        val hint = Ui.text(
            this,
            "Tip: long-press any video for Details, Share, Convert to Audio and Move to Private.",
            13f, Ui.MUTED
        )
        val hp = Ui.lp(this, -1, -2)
        Ui.margins(hp, this, 2, 14, 0, 0)
        hint.layoutParams = hp
        listContainer.addView(hint)
    }

    private fun menuCard(iconRes: Int, title: String, sub: String, action: () -> Unit): View {
        val card = Ui.card(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        val p = Ui.lp(this, -1, -2)
        Ui.margins(p, this, 0, 0, 0, 10)
        card.layoutParams = p
        card.addView(Ui.icon(this, iconRes, 26, Ui.ACCENT))
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val tP = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        tP.setMargins(Ui.dp(this, 12), 0, 0, 0)
        texts.layoutParams = tP
        texts.addView(Ui.text(this, title, 16f, Ui.TEXT, bold = true))
        texts.addView(Ui.text(this, sub, 12f, Ui.MUTED))
        card.addView(texts)
        card.setOnClickListener { action() }
        return card
    }

    // ------------------------------------------------------------- actions
    private fun openVideo(queue: List<VideoItem>, index: Int) {
        if (index < 0) return
        PlayQueue.videos = queue
        val intent = Intent(this, PlayerActivity::class.java)
        intent.putExtra(PlayerActivity.EXTRA_INDEX, index)
        startActivity(intent)
    }

    private fun openMusic(queue: List<AudioItem>, index: Int) {
        if (index < 0) return
        PlayQueue.audios = queue
        val intent = Intent(this, MusicActivity::class.java)
        intent.putExtra(MusicActivity.EXTRA_INDEX, index)
        startActivity(intent)
    }

    private fun showVideoOptions(video: VideoItem) {
        val options = arrayOf(
            "Play", "Details", "Share", "Convert to Audio (MP3-like M4A)", "Move to Private"
        )
        AlertDialog.Builder(this)
            .setTitle(video.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openVideo(filteredVideos(), filteredVideos().indexOf(video))
                    1 -> showDetails(video)
                    2 -> shareUri(video.uri, "video/*")
                    3 -> startConversion(video)
                    4 -> moveToPrivate(video)
                }
            }
            .show()
    }

    private fun showAudioOptions(track: AudioItem) {
        val options = arrayOf("Play", "Details", "Share")
        AlertDialog.Builder(this)
            .setTitle(track.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openMusic(filteredAudio(), filteredAudio().indexOf(track))
                    1 -> {
                        val msg = "Name: ${track.title}\nArtist: ${track.artist}\n" +
                            "Album: ${track.album}\nDuration: " +
                            "${MediaStoreHelper.formatDuration(track.durationMs)}\n" +
                            "Size: ${MediaStoreHelper.formatSize(track.sizeBytes)}\n" +
                            "Path: ${track.path}"
                        showMessage("Details", msg)
                    }
                    2 -> shareUri(track.uri, "audio/*")
                }
            }
            .show()
    }

    private fun showDetails(video: VideoItem) {
        val format = video.title.substringAfterLast('.', "")
        val msg = "Name: ${video.title}\n" +
            "Format: ${format.uppercase()}\n" +
            "Duration: ${MediaStoreHelper.formatDuration(video.durationMs)}\n" +
            "Size: ${MediaStoreHelper.formatSize(video.sizeBytes)}\n" +
            "Resolution: ${video.resolution.ifEmpty { "Unknown" }}\n" +
            "Folder: ${video.folder}\n" +
            "Path: ${video.path}"
        showMessage("Details", msg)
    }

    private fun shareUri(uri: Uri, mime: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share via"))
    }

    private fun moveToPrivate(video: VideoItem) {
        Toast.makeText(this, "Copying to Private...", Toast.LENGTH_SHORT).show()
        Thread {
            val copy = PrivateStore.copyIn(this, video.uri, video.title)
            runOnUiThread {
                if (copy != null) {
                    Toast.makeText(
                        this,
                        "Copied to Private. The original stays in your gallery.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(this, "Copy failed", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun startConversion(video: VideoItem) {
        if (converting) {
            Toast.makeText(this, "A conversion is already running", Toast.LENGTH_SHORT).show()
            return
        }
        converting = true
        val progress = AlertDialog.Builder(this)
            .setTitle("Converting to audio")
            .setMessage("Starting...")
            .setCancelable(false)
            .show()
        Thread {
            val result = Converter.convert(this, video) { pct ->
                runOnUiThread { progress.setMessage("Extracting audio... $pct%") }
            }
            runOnUiThread {
                converting = false
                progress.dismiss()
                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    // ------------------------------------------------------------- thumbs
    private fun loadVideoThumb(video: VideoItem, target: ImageView) {
        target.tag = video.uri.toString()
        thumbExecutor.execute {
            val bmp: Bitmap? = try {
                if (Build.VERSION.SDK_INT >= 29) {
                    contentResolver.loadThumbnail(video.uri, Size(320, 180), null)
                } else {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(this, video.uri)
                        r.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        r.release()
                    }
                }
            } catch (t: Throwable) {
                null
            }
            if (bmp != null) {
                runOnUiThread {
                    if (target.tag == video.uri.toString()) target.setImageBitmap(bmp)
                }
            }
        }
    }

    // ------------------------------------------------------------- misc
    private fun showCrashIfAny() {
        val crash = CrashLog.read(this) ?: return
        AlertDialog.Builder(this)
            .setTitle("Last session crashed")
            .setMessage(crash.take(1500))
            .setPositiveButton("OK") { _, _ -> CrashLog.clear(this) }
            .setNegativeButton("Clear") { _, _ -> CrashLog.clear(this) }
            .show()
    }

    private fun showMessage(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    companion object {
        private const val REQ_PERMS = 1001
    }
}
