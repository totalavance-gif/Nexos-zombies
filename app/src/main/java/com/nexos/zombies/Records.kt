package com.nexos.zombies

import android.content.Context

/** Mejores marcas guardadas en el teléfono. */
data class Records(val bestTimeSec: Int = 0, val bestKills: Int = 0, val games: Int = 0)

private const val PREFS = "nexos-zombies"

fun loadRecords(ctx: Context): Records {
    val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    return Records(
        bestTimeSec = p.getInt("best_time", 0),
        bestKills = p.getInt("best_kills", 0),
        games = p.getInt("games", 0),
    )
}

/** Guarda marcas si se superaron. Devuelve qué récords se rompieron. */
fun saveRecords(ctx: Context, timeSec: Int, kills: Int): Pair<Records, Set<String>> {
    val old = loadRecords(ctx)
    val broken = mutableSetOf<String>()
    val now = Records(
        bestTimeSec = old.bestTimeSec.let { if (timeSec > it) broken.add("time").let { timeSec } else it },
        bestKills = old.bestKills.let { if (kills > it) broken.add("kills").let { kills } else it },
        games = old.games + 1,
    )
    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putInt("best_time", now.bestTimeSec)
        .putInt("best_kills", now.bestKills)
        .putInt("games", now.games)
        .apply()
    return now to broken
}

fun fmtTime(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)
