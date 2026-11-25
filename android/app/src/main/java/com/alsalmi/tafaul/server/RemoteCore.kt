package com.alsalmi.tafaul

// W6 — backend connection (port of App/Remote.swift; contract: files/tafaul_backend_contract.md).
// Offline first: every call runs in the background with a 10 s timeout, nothing blocks the UI, no error is ever shown for it,
// and the last good config is cached on disk. With no cache the app behaves like the built-in app.

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object Backend {
    const val base = "https://tafaul-api.sites.tab.bot"
    /** The Android download page (the update notice and «تحديث» open it). */
    const val androidSite = "https://tafaul-android.sites.tab.bot/"
    /** False under Robolectric/unit tests: no network at all (tests must never POST to the live server). */
    @Volatile var networkEnabled: Boolean = android.os.Build.FINGERPRINT != "robolectric" && !android.os.Build.FINGERPRINT.isNullOrEmpty()
    val appVersion: String get() = App.versionName.substringBefore(' ').filter { it.isDigit() || it == '.' }.ifEmpty { "4.2" }

    private val pool = Executors.newFixedThreadPool(3) { r -> Thread(r, "tafaul-net").apply { isDaemon = true } }
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    fun io(block: () -> Unit) { pool.execute { runCatching(block) } }
    fun main(block: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post { runCatching(block) } }
    fun mainDelayed(ms: Long, block: () -> Unit) = handler.postDelayed({ runCatching(block) }, ms)

    class Resp(val code: Int, val body: String?) { val json: JSONObject? get() = body?.let { runCatching { JSONObject(it) }.getOrNull() } }

    /** Blocking HTTP call (call it from io{}). code 0 = no answer. */
    fun call(method: String, url: String, body: String? = null, contentType: String = "application/json", headers: Map<String, String> = emptyMap(), timeoutMs: Int = 10_000): Resp {
        if (!networkEnabled) return Resp(0, null)
        return runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.requestMethod = method; c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs; c.useCaches = false
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", contentType); c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = runCatching { (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            c.disconnect()
            Resp(code, text)
        }.getOrElse { Resp(0, null) }
    }

    /** v5.1.1 offline: is there a validated internet connection right now? (false → callers fail at once instead of waiting on a timeout) */
    fun online(): Boolean = runCatching {
        val cm = App.ctx.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    /** GET raw bytes (≤ max) or null. */
    fun getBytes(url: String, max: Int, timeoutMs: Int = 20_000): ByteArray? {
        if (!networkEnabled) return null
        return runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs * 3; c.useCaches = false
            if (c.responseCode != 200) { c.disconnect(); return null }
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { ins -> val buf = ByteArray(16384); while (true) { val n = ins.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > max) return null } }
            c.disconnect(); out.toByteArray()
        }.getOrNull()
    }

    fun sha256(d: ByteArray): String = java.security.MessageDigest.getInstance("SHA-256").digest(d).joinToString("") { "%02x".format(it) }
    fun sha256(s: String): String = sha256(s.toByteArray())

    /** Numeric comparison per dot component ("3.10" > "3.9"). */
    fun cmp(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }; val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) { val x = pa.getOrElse(i) { 0 }; val y = pb.getOrElse(i) { 0 }; if (x != y) return if (x < y) -1 else 1 }
        return 0
    }
    fun date(v: Any?): Long? {
        val s = v as? String ?: return null
        if (s.isEmpty()) return null
        return runCatching { java.time.Instant.parse(s).toEpochMilli() }.getOrNull()
    }
    fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}

/**
 * 3.7.1 safe mode: a flag is set when the app comes up and cleared after 5 s of running. If it is still set at the next launch,
 * the previous launch died early: this launch skips the server config, cached config, content packs, theme/text overrides
 * (built-in content only). The next normal launch tries everything again. Armed only by the visible app (not widget/alarm processes).
 */
object SafeMode {
    private const val key = "safe.launching"
    val active: Boolean by lazy { runCatching { Prefs.bool(key) }.getOrDefault(false) }
    private var armed = false
    fun arm() {
        if (armed) return
        armed = true
        active   // read the previous launch's flag first
        Prefs.setBool(key, true)
        Backend.mainDelayed(5000) { Prefs.setBool(key, false) }
    }
}

/** Install ID: random UUID generated on the device (Prefs "remote.installID", like the iOS UserDefaults copy). */
object InstallID {
    val value: String by lazy {
        Prefs.str("remote.installID")?.takeIf { runCatching { java.util.UUID.fromString(it) }.isSuccess }
            ?: java.util.UUID.randomUUID().toString().lowercase().also { Prefs.setStr("remote.installID", it) }
    }
}

class RemoteMessage(val id: Int, val type: String, val title: String, val body: String, val startsAt: Long?, val endsAt: Long?) {
    val isAlert get() = type == "alert"
    val isUpdate get() = type == "update"
    val live: Boolean get() { val now = System.currentTimeMillis(); if (startsAt != null && startsAt > now) return false; if (endsAt != null && endsAt <= now) return false; return true }
}

class LatestVersion(val version: String, val minVersion: String?, val note: String, val downloadURL: String, val available: Boolean, val required: Boolean)

class PackInfo(val id: String, val version: Int, val url: String, val sha256: String, val title: String, val size: Int)

/** /v1/config, lenient: a missing or ill-typed field means "nothing to show". */
class RemoteConfig(
    val showCounter: Boolean = false,
    val userCount: Int? = null,
    val messages: List<RemoteMessage> = emptyList(),
    /** ANDROID update notice: only from a per-platform field (the live latest_version is the iPhone build's). */
    val latest: LatestVersion? = null,
    val flags: Map<String, Boolean> = emptyMap(),
    val packs: List<PackInfo> = emptyList(),
    val themes: Map<String, String> = emptyMap(),
    val info: Map<String, String> = emptyMap(),
    val homeOrder: List<String> = emptyList(),
    /** What the config said about an Android version (for the report / developer screen). */
    val androidField: String? = null,
    /** v4.5: iqama minutes per prayer from the dashboard (config "iqama" / flat "iqama_<prayer>"); empty = app defaults. */
    val iqama: Map<String, Int> = emptyMap(),
    /** v4.8.1: raw /v1/config "nav" object (validated by NavCfg); null = absent → built-in bar. */
    val nav: JSONObject? = null,
    /** v5.2 vc67: Home tiles the dashboard marks «جديد» (config "new_tiles"); empty = none. See NewBadge67.kt. */
    val newTiles: List<NewTile> = emptyList(),
    val newTilesDays: Int = 14,
) {
    companion object {
        private val homeIdRe = Regex("^[a-z0-9][a-z0-9_:.-]{0,69}$")
        private val packIdRe = Regex("^[a-z0-9][a-z0-9_-]{0,63}$")

        private fun latestFrom(lv: JSONObject?): LatestVersion? {
            val v = lv?.opt("version") as? String ?: return null
            if (v.isEmpty()) return null
            val app = Backend.appVersion
            val minV = (lv.opt("min_version") as? String)?.takeIf { it.isNotEmpty() }
            val url = (lv.opt("download_url") as? String)?.takeIf { it.startsWith("https://") } ?: Backend.androidSite
            val avail = Backend.cmp(app, v) < 0
            val req = minV?.let { Backend.cmp(app, it) < 0 } ?: false
            return LatestVersion(v, minV, (lv.opt("update_note") as? String) ?: "", url, avail, req && avail)
        }

        fun parse(text: String): RemoteConfig? {
            val j = runCatching { JSONObject(text) }.getOrNull() ?: return null
            if (j.opt("ok") != true) return null
            val showCounter = (j.opt("show_counter") as? Boolean) ?: false
            val userCount = if (showCounter) (j.opt("user_count") as? Int)?.takeIf { it >= 0 } else null
            val messages = ArrayList<RemoteMessage>()
            j.optJSONArray("messages")?.let { a ->
                for (i in 0 until a.length()) {
                    val m = a.optJSONObject(i) ?: continue
                    val id = m.opt("id") as? Int ?: continue
                    val body = (m.opt("body") as? String) ?: ""; val title = (m.opt("title") as? String) ?: ""
                    if (body.isEmpty() && title.isEmpty()) continue
                    var type = (m.opt("type") as? String) ?: "info"
                    if (type !in setOf("info", "alert", "update")) type = "info"
                    messages.add(RemoteMessage(id, type, title, body, Backend.date(m.opt("starts_at")), Backend.date(m.opt("ends_at"))))
                }
            }
            // Android update notice: per-platform fields only (backward-compatible names); the plain latest_version is iOS-only.
            var androidField: String? = null
            val alv: JSONObject? = when {
                j.optJSONObject("android_latest_version") != null -> { androidField = "android_latest_version"; j.optJSONObject("android_latest_version") }
                j.optJSONObject("latest_version_android") != null -> { androidField = "latest_version_android"; j.optJSONObject("latest_version_android") }
                j.optJSONObject("platforms")?.optJSONObject("android")?.optJSONObject("latest_version") != null -> { androidField = "platforms.android.latest_version"; j.optJSONObject("platforms")!!.optJSONObject("android")!!.optJSONObject("latest_version") }
                j.optJSONObject("latest_version")?.optJSONObject("android") != null -> { androidField = "latest_version.android"; j.optJSONObject("latest_version")!!.optJSONObject("android") }
                else -> null
            }
            val latest = latestFrom(alv)
            val flags = HashMap<String, Boolean>(); val themes = HashMap<String, String>(); val info = HashMap<String, String>(); val keyed = HashMap<String, String>()
            j.optJSONObject("flags")?.let { f ->
                f.keys().forEach { k ->
                    when (val v = f.opt(k)) {
                        is Boolean -> {
                            flags[k] = v
                            // the dashboard's flags are on/off only, so a link can ride in the key itself
                            if (v && k.startsWith("telegram_channel_") && k.length > 17) keyed["telegram_channel_url"] = "https://t.me/" + k.drop(17)
                            if (v && k.startsWith("youtube_") && k.length > 8 && k != "youtube_url") keyed["youtube_url"] = "https://www.youtube.com/@" + k.drop(8).replace("_dot_", ".")   // v4.5
                            if (v && k.startsWith("instagram_") && k.length > 10) keyed["instagram_url"] = "https://www.instagram.com/" + k.drop(10).replace("_dot_", ".") + "/"
                        }
                        is String -> if (k.startsWith("theme_") && v in setOf("forced", "optional", "hidden")) themes[k.drop(6)] = v else info[k] = v
                    }
                }
            }
            j.optJSONObject("app_info")?.let { a -> a.keys().forEach { k -> (a.opt(k) as? String)?.let { info[k] = it } } }
            for ((k, v) in keyed) if (info[k].isNullOrBlank()) info[k] = v
            j.optJSONObject("themes")?.let { t -> t.keys().forEach { k -> (t.opt(k) as? String)?.takeIf { it in setOf("forced", "optional", "hidden") }?.let { themes[k] = it } } }
            val homeOrder = ArrayList<String>()
            j.optJSONArray("home_order")?.let { a ->
                val seen = HashSet<String>()
                for (i in 0 until minOf(a.length(), 200)) { val id = a.opt(i) as? String ?: continue; if (homeIdRe.matches(id) && seen.add(id)) homeOrder.add(id) }
            }
            val packs = ArrayList<PackInfo>()
            j.optJSONArray("content_packs")?.let { a ->
                for (i in 0 until a.length()) {
                    val p = a.optJSONObject(i) ?: continue
                    val id = (p.opt("id") as? String)?.takeIf { packIdRe.matches(it) } ?: continue
                    val ver = p.opt("version") as? Int ?: continue
                    val u = (p.opt("url") as? String)?.takeIf { it.startsWith("https://") } ?: continue
                    val sha = (p.opt("sha256") as? String)?.lowercase()?.takeIf { it.length == 64 } ?: continue
                    packs.add(PackInfo(id, ver, u, sha, (p.opt("title") as? String) ?: id, (p.opt("size") as? Int) ?: 0))
                }
            }
            val iqama = HashMap(IqamaOffsets.parse(j.optJSONObject("iqama")))      // v4.5
            run { val flat = JSONObject(); j.keys().forEach { k -> if (k.startsWith("iqama_")) flat.put(k, j.opt(k)) }; for ((k, v) in IqamaOffsets.parse(flat)) if (k !in iqama) iqama[k] = v }
            return RemoteConfig(showCounter, userCount, messages, latest, flags, packs, themes, info, homeOrder, androidField, iqama, j.optJSONObject("nav"), NewTile.parse(j.optJSONArray("new_tiles")), (j.opt("new_tiles_days") as? Int)?.coerceIn(1, 120) ?: 14)
        }
    }
}

class InstalledPack(val id: String, val version: Int, val sha256: String, val title: String, val size: Int, val installedAt: Long) {
    fun json() = JSONObject().put("id", id).put("version", version).put("sha256", sha256).put("title", title).put("size", size).put("installedAt", installedAt)
    companion object { fun of(o: JSONObject) = runCatching { InstalledPack(o.getString("id"), o.getInt("version"), o.getString("sha256"), o.optString("title", o.getString("id")), o.optInt("size"), o.optLong("installedAt")) }.getOrNull() }
}
