package com.liquidsystem.nowbar

import android.content.Context

/** Saves the Now Bar settings on this device so they survive restarts. */
class NowBarStore(context: Context) {
    private val preferences = context.getSharedPreferences("liquid_now_bar", Context.MODE_PRIVATE)

    fun load(): NowBarConfig = NowBarConfig.decode(preferences.getString("config", null))

    fun save(config: NowBarConfig) {
        preferences.edit().putString("config", config.encode()).apply()
    }
}
