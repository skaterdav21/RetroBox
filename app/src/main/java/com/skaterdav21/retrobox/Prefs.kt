package com.skaterdav21.retrobox

import android.content.Context

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("retrobox", Context.MODE_PRIVATE)

    var base: String?
        get() = p.getString("base", null)
        set(v) = p.edit().putString("base", v).apply()

    var lastChannel: String?
        get() = p.getString("last_channel", null)
        set(v) = p.edit().putString("last_channel", v).apply()

    var kidsOnly: Boolean
        get() = p.getBoolean("kids_only", false)
        set(v) = p.edit().putBoolean("kids_only", v).apply()

    var channelBug: Boolean
        get() = p.getBoolean("channel_bug", true)
        set(v) = p.edit().putBoolean("channel_bug", v).apply()

    var lastUpdateCheck: Long
        get() = p.getLong("last_update_check", 0)
        set(v) = p.edit().putLong("last_update_check", v).apply()
}
