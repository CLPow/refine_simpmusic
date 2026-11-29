package com.maxrave.simpmusic.desktop

object DesktopSettings {
    const val START_MINIMIZED = "desktop_start_minimized"
    const val CLOSE_TO_TRAY = "desktop_close_to_tray"
    const val DESKTOP_LYRICS = "desktop_lyrics"
    const val DESKTOP_LYRICS_LOCKED = "desktop_lyrics_locked"
    const val DESKTOP_LYRICS_POSITION = "desktop_lyrics_position"
}

expect fun isStartOnBootSupported(): Boolean

expect fun isStartOnBootEnabled(): Boolean

expect fun setStartOnBoot(enabled: Boolean)
