package com.alsalmi.tafaul

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import org.json.JSONObject

/** v5.4 · per-ayah colour mark (7 colours, same palette as iOS) and per-ayah note. Stored locally in the app's own SharedPreferences
 *  ("mushaf.colormarks" / "mushaf.ayahnotes", JSON {globalAyah: value}); never touches the Qur'an text or MushafData. */
object AyahMarks {
    val palette = listOf(
        Color(0xFFEB4545), Color(0xFF3373F2), Color(0xFF33B866), Color(0xFFF79429),
        Color(0xFFB352E0), Color(0xFF1FBDCC), Color(0xFFFACC24),
    )
    private val colors = mutableStateMapOf<Int, Int>()
    private val notes = mutableStateMapOf<Int, String>()
    private var inited = false

    private fun ensure() {
        if (inited) return; inited = true
        runCatching { JSONObject(Prefs.str("mushaf.colormarks") ?: "{}").let { o -> o.keys().forEach { k -> val g = k.toIntOrNull() ?: return@forEach; val i = o.optInt(k, -1); if (i in palette.indices && g in 0 until MushafMeta.total) colors[g] = i } } }
        runCatching { JSONObject(Prefs.str("mushaf.ayahnotes") ?: "{}").let { o -> o.keys().forEach { k -> val g = k.toIntOrNull() ?: return@forEach; val t = o.optString(k, ""); if (t.isNotEmpty() && g in 0 until MushafMeta.total) notes[g] = t } } }
    }

    fun index(g: Int): Int? { ensure(); return colors[g] }
    fun color(g: Int): Color? = index(g)?.let { palette[it] }
    fun note(g: Int): String { ensure(); return notes[g] ?: "" }

    fun setColor(g: Int, i: Int?) {
        ensure(); if (i == null) colors.remove(g) else colors[g] = i
        Prefs.setStr("mushaf.colormarks", JSONObject().also { o -> colors.forEach { (k, v) -> o.put(k.toString(), v) } }.toString())
    }

    fun setNote(g: Int, t: String) {
        ensure(); val v = t.trim().take(2000)
        if (v.isEmpty()) notes.remove(g) else notes[g] = v
        Prefs.setStr("mushaf.ayahnotes", JSONObject().also { o -> notes.forEach { (k, x) -> o.put(k.toString(), x) } }.toString())
    }
}
