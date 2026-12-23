package com.framecraft.camera

import android.content.Context

/** Shared preference keys for non-secret camera & darkroom settings (synced across Viewfinder, Editor & Settings). */
object AppPreferences {
    const val PREFS_NAME = "framecraft_ui_prefs"

    const val KEY_SHOW_GRID = "show_grid"
    const val KEY_SHUTTER_SOUND = "shutter_sound_enabled"
    const val KEY_HAPTICS_ENABLED = "haptics_enabled"
    const val KEY_RAW_ENABLED = "raw_enabled"
    const val KEY_DEFAULT_TIMER = "default_timer_seconds"
    const val KEY_LAST_FRAME_STYLE = "last_frame_style"

    const val REPO_URL = "https://github.com/Shreyas-Daptare/FrameCraft"
    const val RELEASES_URL = "https://github.com/Shreyas-Daptare/FrameCraft/releases"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/Shreyas-Daptare/FrameCraft/releases/latest"
    const val PRIVACY_URL = "https://github.com/Shreyas-Daptare/FrameCraft/blob/main/PRIVACY.md"
    const val LICENSE_URL = "https://github.com/Shreyas-Daptare/FrameCraft/blob/main/LICENSE"

    fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
