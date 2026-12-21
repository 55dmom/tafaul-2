package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

// v5.2 vc67 «جديد» badges (port of iOS b53 NewBadge53.swift; السالمي 2026-11-03).
// /v1/config "new_tiles": [{"id":"zad","since":"2026-11-03","until":"2026-11-17T21:00:00Z"}] — the dashboard's list of Home tiles that are new.
// "new_tiles_days": N (default 14). A tile shows the pill while listed, before `until`, for N days from the first time THIS phone showed it,
// and until this phone opens it once under the same `since` stamp.
// Phone only (its own small SharedPreferences file "nb", written without Prefs.changed() so a write during composition triggers nothing);
// nothing is sent anywhere.

class NewTile(val id: String, val since: String, val until: Long?) {
    companion object {
        private val idRe = Regex("^[a-z0-9][a-z0-9_:.-]{0,69}$")
        fun parse(a: JSONArray?): List<NewTile> {
            if (a == null) return emptyList()
            val out = ArrayList<NewTile>()
            for (i in 0 until minOf(a.length(), 60)) {
                val o = a.optJSONObject(i) ?: continue
                val id = (o.opt("id") as? String)?.takeIf { idRe.matches(it) } ?: continue
                if (out.any { it.id == id }) continue
                val since = ((o.opt("since") as? String) ?: "").take(40)
                val until = (o.opt("until") as? String)?.let { s -> runCatching { java.time.Instant.parse(s).toEpochMilli() }.getOrNull() }
                out.add(NewTile(id, since, until))
            }
            return out
        }
    }
}

object NewBadges {
    /** 5.3.0 (السالمي 2026-12-21): «جديد» only for THIS update — بطاقة ستوري on Home and
     *  عبدالرحمن مسعد in the reciter list. Every older badge is cancelled here in the app,
     *  whatever the dashboard still lists. */
    val currentUpdate: List<NewTile> = listOf(
        NewTile("story", "5.3.0-2026-12-21", null),
        NewTile("reciter:mossad", "5.3.0-2026-12-21", null),
    )
    private const val KEY = "nb.seen"
    private val sp by lazy { App.ctx.getSharedPreferences("nb", android.content.Context.MODE_PRIVATE) }
    /** tile id → the `since` stamp it was opened under (state, so the grid recomposes when a pill goes away). */
    val seen = mutableStateOf(load())

    private fun load(): Map<String, String> = runCatching {
        val o = JSONObject(sp.getString(KEY, null) ?: "{}"); o.keys().asSequence().associateWith { o.optString(it) }
    }.getOrDefault(emptyMap())

    /** "id|since" → first time this phone showed the pill (ms). Plain map (not state): it never changes what is on screen now. */
    private val first: MutableMap<String, Long> = runCatching {
        val o = JSONObject(sp.getString("nb.first", null) ?: "{}"); o.keys().asSequence().associateWith { o.optLong(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    fun shows(id: String, list: List<NewTile>, days: Int, now: Long = System.currentTimeMillis()): Boolean {
        // Only this update's badges may show; the remote list may still carry older ones.
        val t = currentUpdate.firstOrNull { it.id == id } ?: return false
        if (t.until != null && t.until <= now) return false
        if (seen.value[id] == t.since) return false
        val k = id + "|" + t.since
        first[k]?.let { return now < it + days.coerceIn(1, 120) * 86_400_000L }
        first[k] = now
        if (first.size > 200) first.keys.retainAll { key -> currentUpdate.any { key.startsWith(it.id + "|") } }
        sp.edit().putString("nb.first", JSONObject(first as Map<*, *>).toString()).apply()
        return true
    }

    fun showsCurrent(id: String): Boolean = shows(id, currentUpdate, 14)
    fun openedCurrent(id: String) = opened(id, currentUpdate)

    fun opened(id: String, list: List<NewTile>) {
        val t = currentUpdate.firstOrNull { it.id == id } ?: return
        if (seen.value[id] == t.since) return
        var m = seen.value + (id to t.since)
        if (m.size > 200) m = m.filterKeys { k -> currentUpdate.any { it.id == k } }
        seen.value = m
        sp.edit().putString(KEY, JSONObject(m as Map<*, *>).toString()).apply()
    }
}

/** The pill: app accent, white bold text, thin white rim. No stars or sparkles. */
@Composable
fun NewPill(accent: Color, modifier: Modifier = Modifier) {
    Text(L("جديد"), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
        modifier = modifier
            .background(accent, RoundedCornerShape(50))
            .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 1.dp))
}
