package com.liquidsystem.nowbar

/**
 * Entries in Android's global settings table that connect the app (writes through root) with
 * the System UI hook. They are plain system settings, so they can also be changed from a
 * terminal if the app cannot be opened.
 */
object NowBarKeys {
    /** The encoded [NowBarConfig]. */
    const val CONFIG = "liquid_now_bar_config"

    /** Any non-empty value other than "0" keeps Samsung's Now Bar untouched. */
    const val OFF = "liquid_now_bar_off"

    /** Written by the hook: `time|state|detail`. */
    const val STATUS = "liquid_now_bar_status"

    /** Written by the hook: the Now Bar view classes it has seen. */
    const val SEEN = "liquid_now_bar_seen"

    /** Written by the hook: recent System UI starts, to detect a crash loop. */
    const val STARTS = "liquid_now_bar_starts"

    /** Written by the hook: an outline of the views around the Now Bar, for the report. */
    const val LAYOUT = "liquid_now_bar_layout"

    /** Written by the app: asks System UI for a fresh picture of the status bar's layout. */
    const val ASK = "liquid_now_bar_ask"

    /** Written by the hook: an outline of the status bar, for finding its Now Bar pill. */
    const val TOP = "liquid_now_bar_top"

    const val SYSTEM_UI = "com.android.systemui"

    /** Samsung's Always On Display app. It reports under the keys above plus [AOD_SUFFIX]. */
    const val AOD = "com.samsung.android.app.aodservice"
    const val AOD_SUFFIX = "_aod"
}
