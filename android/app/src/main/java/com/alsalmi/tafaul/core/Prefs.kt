package com.alsalmi.tafaul

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray

/**
 * Key/value settings = iOS UserDefaults. USE THE SAME KEY NAMES AS THE iOS CODE (sync relies on it).
 * Every write bumps [version]; composables that read Prefs inside `Prefs.watch()` recompose on change.
 */
object Prefs {
    private lateinit var sp: SharedPreferences
    /** Bumped on every write (Compose state). Read it (or call watch()) in a composable to recompose on changes. */
    val version = mutableIntStateOf(0)
    /** Called with the key after every write (sync, widgets…). */
    val listeners = mutableListOf<(String) -> Unit>()

    fun init(c: Context) { if (!::sp.isInitialized) sp = c.getSharedPreferences("tafaul", Context.MODE_PRIVATE) }

    @Composable fun watch(): Int = version.intValue

    private fun changed(key: String) {
        version.intValue++
        listeners.toList().forEach { runCatching { it(key) } }
    }

    fun has(key: String) = sp.contains(key)
    fun remove(key: String) { sp.edit().remove(key).apply(); changed(key) }
    fun keys(): Set<String> = sp.all.keys

    fun str(key: String, def: String? = null): String? = runCatching { sp.getString(key, def) }.getOrDefault(def)
    fun setStr(key: String, v: String?) { if (v == null) sp.edit().remove(key).apply() else sp.edit().putString(key, v).apply(); changed(key) }

    fun int(key: String, def: Int = 0): Int = runCatching { sp.getInt(key, def) }.getOrElse { runCatching { sp.getLong(key, def.toLong()).toInt() }.getOrDefault(def) }
    fun setInt(key: String, v: Int) { sp.edit().putInt(key, v).apply(); changed(key) }

    fun long(key: String, def: Long = 0): Long = runCatching { sp.getLong(key, def) }.getOrElse { runCatching { sp.getInt(key, def.toInt()).toLong() }.getOrDefault(def) }
    fun setLong(key: String, v: Long) { sp.edit().putLong(key, v).apply(); changed(key) }

    fun bool(key: String, def: Boolean = false): Boolean = runCatching { sp.getBoolean(key, def) }.getOrDefault(def)
    fun setBool(key: String, v: Boolean) { sp.edit().putBoolean(key, v).apply(); changed(key) }

    fun double(key: String, def: Double = 0.0): Double =
        runCatching { java.lang.Double.longBitsToDouble(sp.getLong("$key", java.lang.Double.doubleToRawLongBits(def))) }.getOrElse {
            runCatching { sp.getFloat(key, def.toFloat()).toDouble() }.getOrDefault(def) }
    fun setDouble(key: String, v: Double) { sp.edit().putLong(key, java.lang.Double.doubleToRawLongBits(v)).apply(); changed(key) }

    /** Lists are stored as JSON arrays in a string. */
    fun strList(key: String): List<String> = str(key)?.let { s -> runCatching { JSONArray(s).let { a -> List(a.length()) { a.getString(it) } } }.getOrNull() } ?: emptyList()
    fun setStrList(key: String, v: List<String>) = setStr(key, JSONArray(v).toString())
    fun intList(key: String): List<Int> = str(key)?.let { s -> runCatching { JSONArray(s).let { a -> List(a.length()) { a.getInt(it) } } }.getOrNull() } ?: emptyList()
    fun setIntList(key: String, v: List<Int>) = setStr(key, JSONArray(v).toString())

    /** Raw access for sync (W6): the stored value of a key (String/Int/Long/Boolean/Float) or null. */
    fun raw(key: String): Any? = sp.all[key]
    /** Batch write without per-key listener storms; bumps version once. */
    fun batch(block: SharedPreferences.Editor.() -> Unit, notifyKey: String = "*") { sp.edit().apply(block).apply(); changed(notifyKey) }
}

/** Small JSON-file store under filesDir (for bigger records: khatma, gratitude, goals…). */
object FileStore {
    private fun f(name: String) = java.io.File(App.ctx.filesDir, name).also { it.parentFile?.mkdirs() }
    fun read(name: String): String? = runCatching { f(name).takeIf { it.exists() }?.readText() }.getOrNull()
    fun write(name: String, text: String) { runCatching { val t = f("$name.tmp"); t.writeText(text); t.renameTo(f(name)) } }
    fun delete(name: String) { runCatching { f(name).delete() } }
}
