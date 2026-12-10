package com.allplay.player

/** Hands the current list between screens without giant intent extras. */
object PlayQueue {
    var videos: List<VideoItem> = emptyList()
    var audios: List<AudioItem> = emptyList()
}
