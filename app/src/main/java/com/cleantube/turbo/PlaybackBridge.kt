package com.cleantube.turbo

object PlaybackBridge {
    interface MediaActionListener {
        fun onMediaPlay()
        fun onMediaPause()
        fun onMediaNext()
        fun onMediaPrevious()
        fun onMediaStop()
    }

    @Volatile
    var listener: MediaActionListener? = null
}
