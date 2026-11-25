package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

// W3 Content — «ملاحظاتي» (port of App/Notes.swift). File "content/notes.json" (iOS Application Support notes.json, same JSON shape).

data class CtNote(val id: String, val text: String, val created: Double, val updated: Double, val deleted: Boolean? = null) {
    val title: String get() = text.split('\n').firstOrNull { it.isNotBlank() }?.trim() ?: ""
    val preview: String get() = text.split('\n').filter { it.isNotBlank() }.drop(1).joinToString(" ").trim()
    fun json(): JSONObject = JSONObject().put("id", id).put("text", text).put("created", created).put("updated", updated).also { if (deleted != null) it.put("deleted", deleted) }
    companion object {
        fun of(o: JSONObject): CtNote? = runCatching {
            CtNote(o.getString("id"), o.optString("text"), o.optDouble("created", 0.0), o.optDouble("updated", 0.0), if (o.has("deleted") && !o.isNull("deleted")) o.optBoolean("deleted") else null)
        }.getOrNull()
        fun list(a: JSONArray?): List<CtNote> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::of) }
    }
}

object CtNotes {
    private const val FILE = "content/notes.json"
    val ver = mutableIntStateOf(0)
    private var cache: List<CtNote>? = null
    /** All notes including deletion markers (kept 90 days so a delete reaches the account). */
    val all: List<CtNote> get() = cache ?: CtNote.list(runCatching { JSONArray(FileStore.read(FILE) ?: "[]") }.getOrNull()).also { cache = it }
    val notes: List<CtNote> get() = all.filter { it.deleted != true }.sortedByDescending { it.updated }
    private fun now() = System.currentTimeMillis() / 1000.0
    /** Drop the in-memory copy (re-read the file). */
    fun reload() { cache = null; ver.intValue++ }

    fun setAll(l: List<CtNote>, local: Boolean) {
        val cutoff = now() - 90 * 86400
        val kept = l.filterNot { it.deleted == true && it.updated < cutoff }
        cache = kept
        FileStore.write(FILE, JSONArray(kept.map { it.json() }).toString())
        ver.intValue++
    }
    fun add(text: String): CtNote? {
        val t = text.trim(); if (t.isEmpty()) return null
        val n = CtNote(java.util.UUID.randomUUID().toString().lowercase(), t.take(20000), now(), now())
        setAll(all + n, true); return n
    }
    fun update(id: String, text: String) {
        val t = text.trim()
        val i = all.indexOfFirst { it.id == id }; if (i < 0) return
        if (t.isEmpty()) { delete(id); return }
        if (all[i].text == t) return
        setAll(all.toMutableList().also { it[i] = it[i].copy(text = t.take(20000), updated = now()) }, true)
    }
    fun delete(id: String) {
        val i = all.indexOfFirst { it.id == id }; if (i < 0) return
        setAll(all.toMutableList().also { it[i] = it[i].copy(deleted = true, text = "", updated = now()) }, true)
    }
    /** Per-note merge by the newest edit (NotesStore.merge). */
    fun merge(a: List<CtNote>, b: List<CtNote>): List<CtNote> {
        val m = LinkedHashMap<String, CtNote>()
        for (n in a + b) { val old = m[n.id]; if (old != null && old.updated >= n.updated) continue; m[n.id] = n }
        return m.values.toList()
    }
}

@Composable
fun CtNotesBody(r: Route) {
    val arg = r.arg
    if (arg == "new" || arg?.startsWith("edit=") == true) { CtNoteEditor(arg.removePrefix("edit=").takeIf { arg != "new" }); return }
    CtNotes.ver.intValue; Prefs.watch()
    val t = tt()
    var q by remember { mutableStateOf("") }
    val query = ctPlain(q.trim())
    val list = CtNotes.notes.filter { query.isEmpty() || ctPlain(it.text).contains(query, ignoreCase = true) }
    Screen(L("ملاحظاتي"), icon = "note.text", iconColor = "orange", actions = { RoundIconButton("plus", { Nav.push("notes", "new") }, tint = t.accent) }) {
        if (CtNotes.notes.isEmpty()) {
            Spacer(Modifier.height(30.dp))
            EmptyState("note.text", "orange", L("لا توجد ملاحظات بعد"), L("اضغط + لكتابة أول ملاحظة."))
        } else CtSearch(q, { q = it }, L("ابحث في الملاحظات"))
        for (n in list) GCard(Modifier.fillMaxWidth(), onClick = { Nav.push("notes", "edit=" + n.id) }, onLongClick = { Sheets.show { CtNoteMenu(n) } }, padding = PaddingValues(14.dp)) {
            Txt(n.title, size = 16.sp, weight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (n.preview.isNotEmpty()) Txt(n.preview, size = 14.sp, color = t.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Txt(Fmt.date(java.util.Date((n.updated * 1000).toLong()), "d MMM، h:mm a"), size = 11.sp, color = t.sub.copy(alpha = 0.7f))
        }
        Row(Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
            PIcon("device-mobile", t.sub, 16.dp); Spacer(Modifier.width(6.dp))
            Txt(L("ملاحظاتك محفوظة على جوالك فقط."), size = 12.sp, color = t.sub)
        }
    }
}

@Composable
private fun ColumnScope.CtNoteMenu(n: CtNote) {
    Txt(n.title, size = 17.sp, weight = FontWeight.Bold, maxLines = 1)
    ListRow(L("نسخ"), "doc.on.doc", "blue", onClick = { Sheets.close(); ctCopy(n.text) }, trailing = {})
    ListRow(L("مشاركة كنص"), "square.and.arrow.up", "teal", onClick = { Sheets.close(); ShareHub.text(n.text) }, trailing = {})
    ListRow(L("حذف"), "trash", "red", onClick = { Sheets.close(); Sheets.confirm(L("حذف الملاحظة؟"), confirm = L("حذف"), destructive = true) { CtNotes.delete(n.id) } }, trailing = {})
}

@Composable
private fun CtNoteEditor(id: String?) {
    val t = tt()
    val note = remember(id) { id?.let { i -> CtNotes.all.firstOrNull { it.id == i } } }
    var text by remember(id) { mutableStateOf(note?.text ?: "") }
    val canSave = note != null || text.isNotBlank()
    Screen(if (note == null) L("ملاحظة جديدة") else L("تعديل الملاحظة"), icon = "note.text", iconColor = "orange", actions = {
        Txt(L("حفظ"), Modifier.then(if (canSave) clickMod({ if (note != null) CtNotes.update(note.id, text) else CtNotes.add(text); Haptics.tick(); Nav.back() }) else Modifier).padding(horizontal = 12.dp, vertical = 8.dp),
            size = 17.sp, weight = FontWeight.Bold, color = if (canSave) t.accent else t.sub)
    }) {
        TField(text, { text = it }, L("ملاحظة جديدة"), singleLine = false, minLines = 12)
        if (note != null) SecondaryButton(L("حذف الملاحظة"), { Sheets.confirm(L("حذف الملاحظة؟"), confirm = L("حذف"), destructive = true) { CtNotes.delete(note.id); Nav.back() } }, Modifier.fillMaxWidth(), icon = "trash")
    }
}
