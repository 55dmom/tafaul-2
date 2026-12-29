package com.alsalmi.tafaul

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * v5.4 · Full local backup / restore (export to a file, share it, restore from a file).
 *
 * FORMAT "tafaul-backup" v1 — a plain ZIP (extension .tafaul.zip) containing:
 *   manifest.json    {format, formatVersion, createdAt (epoch ms), createdAtIso, packageName,
 *                     appVersionName, appVersionCode, entries:[{path,kind,size,sha256}],
 *                     excluded:[{path,reason}], counts:{...}}
 *   manifest.sha256  hex SHA-256 of the exact bytes of manifest.json (+ "\n")
 *   prefs/<name>.json  one per SharedPreferences file (always at least "tafaul" and "nb", plus any
 *                     other shared_prefs XML files found): {"name":..., "entries":{key:{"t":type,"v":value}}}
 *                     type tags: s=String, i=Int, l=Long (value as decimal string, no precision loss),
 *                     f=Float (value = raw IEEE bits as Int), b=Boolean, ss=Set<String> (sorted array)
 *   files/<relative path>      user-data files copied from filesDir (records, reports, notes,
 *                              khatma/goals/gratitude JSON, custom home background, …)
 *   databases/<name>           only if a databases/ dir exists (none today; kept for completeness)
 *
 * Excluded on purpose (re-downloadable / cache, listed in manifest.excluded with the reason):
 *   cacheDir (never touched), filesDir/{recite,tasbih,packs,fonts,decor,asma,hadith,remote},
 *   filesDir/quran/quranenc/ (translation cache), prayer_cities.json, *.tmp / *.part,
 *   audio/video files anywhere in filesDir (downloaded recitations & scenes), noBackupFilesDir.
 *   A single file over [MAX_FILE_BYTES] or a total over [MAX_TOTAL_BYTES] is excluded and listed,
 *   never silently dropped.
 *
 * Integrity: every entry's size + SHA-256 is in the manifest and the manifest itself is hashed.
 * Restore verifies EVERYTHING (paths, duplicates, size caps, hashes, format, package) into a staging
 * dir before changing a single byte of live data, snapshots the current data to
 * filesDir/.backup-rollback/ first, and rolls back to that snapshot if applying fails.
 * The file is NOT encrypted: it contains the user's own settings and records — the UI says so.
 */
object TafaulBackup {
    const val FORMAT = "tafaul-backup"
    const val FORMAT_VERSION = 1
    const val MIME = "application/zip"
    const val MAX_FILE_BYTES = 25L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 120L * 1024 * 1024
    const val MAX_ENTRIES = 5000

    private val excludedDirs = setOf(
        "recite", "tasbih", "packs", "fonts", "decor", "asma", "hadith", "remote",
        ".backup-rollback", "backup-staging",
    )
    private val excludedFiles = setOf("prayer_cities.json")
    private val excludedPrefixes = listOf("quran/quranenc/")
    private val mediaExt = setOf("mp3", "m4a", "aac", "wav", "ogg", "webm", "mp4", "mov", "mkv")
    private val prefNameOk = Regex("[A-Za-z0-9_.-]+")

    class BackupException(message: String) : Exception(message)

    data class Summary(
        val createdAt: Long,
        val appVersionName: String,
        val appVersionCode: Long,
        val prefFiles: Int,
        val prefKeys: Int,
        val fileCount: Int,
        val totalBytes: Long,
        val excludedCount: Int,
    )

    fun suggestedName(now: Long = System.currentTimeMillis()): String =
        "tafaul-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(now)) + ".tafaul.zip"

    // ───────────────────────────── export ─────────────────────────────

    private data class EntryMeta(val path: String, val kind: String, val size: Long, val sha256: String)
    private data class Excluded(val path: String, val reason: String)

    /** SharedPreferences file names present on disk, always including "tafaul" and "nb". */
    private fun prefNames(ctx: Context): List<String> {
        val names = sortedSetOf("tafaul", "nb")
        val dir = File(ctx.applicationInfo.dataDir, "shared_prefs")
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".xml")) {
                val n = f.name.removeSuffix(".xml")
                if (prefNameOk.matches(n)) names += n
            }
        }
        return names.toList()
    }

    private fun encodePrefs(ctx: Context, name: String): Pair<ByteArray, Int> {
        val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
        val entries = JSONObject()
        for ((key, value) in sp.all) {
            val e = JSONObject()
            when (value) {
                is String -> e.put("t", "s").put("v", value)
                is Int -> e.put("t", "i").put("v", value)
                is Long -> e.put("t", "l").put("v", value.toString())
                is Float -> e.put("t", "f").put("v", value.toRawBits())
                is Boolean -> e.put("t", "b").put("v", value)
                is Set<*> -> e.put("t", "ss").put("v", JSONArray(value.map { it.toString() }.sorted()))
                else -> continue // SharedPreferences holds no other types; skip defensively
            }
            entries.put(key, e)
        }
        val root = JSONObject().put("name", name).put("entries", entries)
        return root.toString().toByteArray(Charsets.UTF_8) to entries.length()
    }

    /** Relative paths of filesDir files that belong in a backup, plus what was excluded and why. */
    private fun collectFiles(ctx: Context): Pair<List<Pair<String, File>>, MutableList<Excluded>> {
        val included = mutableListOf<Pair<String, File>>()
        val excluded = mutableListOf<Excluded>()
        var total = 0L
        val root = ctx.filesDir
        val rootCanon = root.canonicalPath
        if (root.exists()) {
            root.walkTopDown().forEach { f ->
                if (!f.isFile) return@forEach
                val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
                val top = rel.substringBefore('/')
                val reason = when {
                    !f.canonicalPath.startsWith(rootCanon + File.separator) -> "symlink-outside-filesDir"
                    top in excludedDirs -> "cache-or-downloaded-content"
                    rel in excludedFiles -> "cache"
                    excludedPrefixes.any { rel.startsWith(it) } -> "cache"
                    rel.endsWith(".tmp") || rel.endsWith(".part") -> "temporary-file"
                    f.extension.lowercase(Locale.US) in mediaExt -> "downloaded-audio-or-video"
                    f.length() > MAX_FILE_BYTES -> "file-too-large"
                    total + f.length() > MAX_TOTAL_BYTES -> "backup-size-limit"
                    else -> null
                }
                if (reason != null) excluded += Excluded("files/$rel", reason)
                else { included += rel to f; total += f.length() }
            }
        }
        // databases/ (none today) — same caps, journal files included so a WAL db stays consistent.
        val dbDir = File(ctx.applicationInfo.dataDir, "databases")
        dbDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { f ->
            if (f.length() > MAX_FILE_BYTES || total + f.length() > MAX_TOTAL_BYTES) {
                excluded += Excluded("databases/${f.name}", "file-too-large")
            } else { included += "databases/${f.name}" to f; total += f.length() }
        }
        return included.sortedBy { it.first } to excluded
    }

    fun exportTo(ctx: Context, out: OutputStream): Summary {
        val createdAt = System.currentTimeMillis()
        val metas = mutableListOf<EntryMeta>()
        var prefKeys = 0
        val (files, excluded) = collectFiles(ctx)
        val prefBlobs = prefNames(ctx).map { name -> val (bytes, keys) = encodePrefs(ctx, name); prefKeys += keys; name to bytes }
        val plannedTotal = prefBlobs.sumOf { it.second.size.toLong() } + files.sumOf { it.second.length() }
        if (plannedTotal > MAX_TOTAL_BYTES) {
            throw BackupException("بياناتك أكبر من حد النسخة الواحدة (${humanBytes(MAX_TOTAL_BYTES)})")
        }
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            zip.setLevel(6)
            fun writeEntry(path: String, kind: String, bytes: ByteArray) {
                val e = ZipEntry(path); e.time = createdAt
                zip.putNextEntry(e); zip.write(bytes); zip.closeEntry()
                metas += EntryMeta(path, kind, bytes.size.toLong(), sha256(bytes))
            }
            fun writeFileEntry(path: String, kind: String, file: File) {
                val e = ZipEntry(path); e.time = createdAt
                zip.putNextEntry(e)
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                BufferedInputStream(file.inputStream()).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        zip.write(buf, 0, n); digest.update(buf, 0, n); size += n
                    }
                }
                zip.closeEntry()
                metas += EntryMeta(path, kind, size, hex(digest.digest()))
            }
            for ((name, bytes) in prefBlobs) writeEntry("prefs/$name.json", "prefs", bytes)
            for ((rel, file) in files) {
                if (rel.startsWith("databases/")) writeFileEntry(rel, "database", file)
                else writeFileEntry("files/$rel", "file", file)
            }
            val manifest = JSONObject()
                .put("format", FORMAT)
                .put("formatVersion", FORMAT_VERSION)
                .put("createdAt", createdAt)
                .put("createdAtIso", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date(createdAt)))
                .put("packageName", ctx.packageName)
                .put("appVersionName", App.versionName)
                .put("appVersionCode", App.versionCode)
                .put("entries", JSONArray(metas.map {
                    JSONObject().put("path", it.path).put("kind", it.kind)
                        .put("size", it.size).put("sha256", it.sha256)
                }))
                .put("excluded", JSONArray(excluded.take(200).map {
                    JSONObject().put("path", it.path).put("reason", it.reason)
                }))
                .put("counts", JSONObject()
                    .put("prefFiles", metas.count { it.kind == "prefs" })
                    .put("prefKeys", prefKeys)
                    .put("files", metas.count { it.kind == "file" || it.kind == "database" })
                    .put("totalBytes", metas.sumOf { it.size })
                    .put("excluded", excluded.size))
            val manifestBytes = manifest.toString(2).toByteArray(Charsets.UTF_8)
            val me = ZipEntry("manifest.json"); me.time = createdAt
            zip.putNextEntry(me); zip.write(manifestBytes); zip.closeEntry()
            val se = ZipEntry("manifest.sha256"); se.time = createdAt
            zip.putNextEntry(se); zip.write((sha256(manifestBytes) + "\n").toByteArray(Charsets.UTF_8)); zip.closeEntry()
        }
        return Summary(
            createdAt, App.versionName, App.versionCode,
            metas.count { it.kind == "prefs" }, prefKeys,
            metas.count { it.kind == "file" || it.kind == "database" },
            metas.sumOf { it.size }, excluded.size,
        )
    }

    // ───────────────────────────── verify / inspect ─────────────────────────────

    private class Staged(val dir: File, val summary: Summary, val manifest: JSONObject)

    private fun checkEntryPath(path: String) {
        if (path.isEmpty() || path.startsWith("/") || path.contains('\\') ||
            path.split('/').any { it == ".." || it == "." || it.isEmpty() }
        ) throw BackupException("مسار غير صالح داخل الملف: $path")
    }

    /** Reads + fully verifies a backup into a staging dir. Throws BackupException (Arabic) on any problem. */
    private fun stage(ctx: Context, input: InputStream): Staged {
        val dir = File(ctx.cacheDir, "backup-staging-" + System.currentTimeMillis())
        dir.mkdirs()
        try {
            val seen = mutableSetOf<String>()
            var total = 0L
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue // tolerate dir entries if the file was re-packed
                    val path = entry.name
                    checkEntryPath(path)
                    if (!seen.add(path)) throw BackupException("الملف مكرر داخل النسخة: $path")
                    if (seen.size > MAX_ENTRIES) throw BackupException("النسخة فيها ملفات أكثر من الحد المسموح")
                    val target = File(dir, path)
                    if (!target.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
                        throw BackupException("مسار غير صالح داخل الملف: $path")
                    }
                    target.parentFile?.mkdirs()
                    var size = 0L
                    BufferedOutputStream(target.outputStream()).use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = zip.read(buf); if (n < 0) break
                            size += n; total += n
                            if (size > MAX_FILE_BYTES && (path.startsWith("files/") || path.startsWith("databases/"))) {
                                throw BackupException("ملف داخل النسخة أكبر من الحد المسموح: $path")
                            }
                            if (total > MAX_TOTAL_BYTES + 16L * 1024 * 1024) {
                                throw BackupException("حجم النسخة أكبر من الحد المسموح")
                            }
                            o.write(buf, 0, n)
                        }
                    }
                    zip.closeEntry()
                }
            }
            val manifestFile = File(dir, "manifest.json")
            val shaFile = File(dir, "manifest.sha256")
            if (!manifestFile.isFile || !shaFile.isFile) {
                throw BackupException("هذا الملف ليس نسخة احتياطية من تفاؤل (لا يوجد بيان النسخة)")
            }
            val manifestBytes = manifestFile.readBytes()
            if (sha256(manifestBytes) != shaFile.readText().trim().lowercase(Locale.US)) {
                throw BackupException("فحص سلامة النسخة فشل: البيان لا يطابق بصمته، الملف تالف أو معدّل")
            }
            val manifest = try {
                JSONObject(String(manifestBytes, Charsets.UTF_8))
            } catch (e: Exception) {
                throw BackupException("بيان النسخة غير مقروء")
            }
            if (manifest.optString("format") != FORMAT) {
                throw BackupException("هذا الملف ليس نسخة احتياطية من تفاؤل")
            }
            val fv = manifest.optInt("formatVersion", -1)
            if (fv < 1 || fv > FORMAT_VERSION) {
                throw BackupException("صيغة النسخة ($fv) أحدث مما يدعمه هذا الإصدار، حدّث التطبيق أولاً")
            }
            if (manifest.optString("packageName") != ctx.packageName) {
                throw BackupException("هذه النسخة من تطبيق آخر (${manifest.optString("packageName")})")
            }
            val entries = manifest.optJSONArray("entries")
                ?: throw BackupException("بيان النسخة ناقص")
            val listed = mutableSetOf<String>()
            var prefFiles = 0; var prefKeys = 0; var fileCount = 0; var totalBytes = 0L
            for (i in 0 until entries.length()) {
                val e = entries.getJSONObject(i)
                val path = e.getString("path"); checkEntryPath(path)
                if (!listed.add(path)) throw BackupException("البيان يكرر ملفاً: $path")
                val f = File(dir, path)
                if (!f.isFile) throw BackupException("ملف ناقص من النسخة: $path")
                if (f.length() != e.getLong("size")) throw BackupException("حجم ملف لا يطابق البيان: $path")
                if (sha256(f) != e.getString("sha256").lowercase(Locale.US)) {
                    throw BackupException("فحص سلامة النسخة فشل في: $path")
                }
                totalBytes += f.length()
                when (e.optString("kind")) {
                    "prefs" -> { prefFiles++; prefKeys += parsePrefs(f).second }
                    "file", "database" -> fileCount++
                    else -> throw BackupException("نوع ملف غير معروف في البيان: $path")
                }
            }
            val extra = seen - listed - setOf("manifest.json", "manifest.sha256")
            if (extra.isNotEmpty()) throw BackupException("النسخة فيها ملفات غير مذكورة في البيان: ${extra.first()}")
            if (prefFiles == 0) throw BackupException("النسخة لا تحتوي أي إعدادات")
            val summary = Summary(
                manifest.optLong("createdAt", 0),
                manifest.optString("appVersionName", "?"),
                manifest.optLong("appVersionCode", 0),
                prefFiles, prefKeys, fileCount, totalBytes,
                manifest.optJSONArray("excluded")?.length() ?: 0,
            )
            return Staged(dir, summary, manifest)
        } catch (t: Throwable) {
            dir.deleteRecursively()
            throw t
        }
    }

    /** Verify only (no change to live data) and describe the backup. */
    fun inspect(ctx: Context, uri: Uri): Summary {
        val input = ctx.contentResolver.openInputStream(uri)
            ?: throw BackupException("تعذر فتح الملف المختار")
        val staged = input.use { stage(ctx, it) }
        try { return staged.summary } finally { staged.dir.deleteRecursively() }
    }

    // ───────────────────────────── restore ─────────────────────────────

    /** Parses + validates one prefs/<name>.json. Returns (name, key count). */
    private fun parsePrefs(file: File): Pair<String, Int> {
        val root = try {
            JSONObject(file.readText())
        } catch (e: Exception) {
            throw BackupException("ملف إعدادات غير مقروء: ${file.name}")
        }
        val name = root.optString("name")
        if (!prefNameOk.matches(name) || file.name != "$name.json") {
            throw BackupException("اسم ملف إعدادات غير صالح: ${file.name}")
        }
        val entries = root.optJSONObject("entries")
            ?: throw BackupException("ملف إعدادات ناقص: ${file.name}")
        val keys = entries.keys()
        while (keys.hasNext()) {
            val e = entries.getJSONObject(keys.next())
            when (e.optString("t")) {
                "s" -> e.getString("v")
                "i", "f" -> e.getInt("v")
                "l" -> e.getString("v").toLongOrNull()
                    ?: throw BackupException("قيمة رقمية تالفة في: ${file.name}")
                "b" -> e.getBoolean("v")
                "ss" -> { val a = e.getJSONArray("v"); for (i in 0 until a.length()) a.getString(i) }
                else -> throw BackupException("نوع قيمة غير معروف في: ${file.name}")
            }
        }
        return name to entries.length()
    }

    private fun applyPrefs(ctx: Context, stagedDir: File, manifest: JSONObject) {
        val entries = manifest.getJSONArray("entries")
        val inBackup = mutableMapOf<String, File>()
        for (i in 0 until entries.length()) {
            val e = entries.getJSONObject(i)
            if (e.optString("kind") == "prefs") {
                val f = File(stagedDir, e.getString("path"))
                inBackup[parsePrefs(f).first] = f
            }
        }
        // True restore: a prefs file that exists now but is absent from the backup is cleared.
        for (name in (prefNames(ctx) + inBackup.keys)) {
            val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
            val editor: SharedPreferences.Editor = sp.edit().clear()
            val file = inBackup[name]
            if (file != null) {
                val obj = JSONObject(file.readText()).getJSONObject("entries")
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val e = obj.getJSONObject(key)
                    when (e.getString("t")) {
                        "s" -> editor.putString(key, e.getString("v"))
                        "i" -> editor.putInt(key, e.getInt("v"))
                        "l" -> editor.putLong(key, e.getString("v").toLong())
                        "f" -> editor.putFloat(key, Float.fromBits(e.getInt("v")))
                        "b" -> editor.putBoolean(key, e.getBoolean("v"))
                        "ss" -> {
                            val a = e.getJSONArray("v")
                            editor.putStringSet(key, (0 until a.length()).map { a.getString(it) }.toSet())
                        }
                    }
                }
            }
            if (!editor.commit()) throw BackupException("تعذر كتابة الإعدادات ($name)")
        }
        Prefs.batch({ }) // bump version + notify listeners (widgets/sync) once
    }

    private fun applyFiles(ctx: Context, stagedDir: File, manifest: JSONObject) {
        // Remove current user-data files in backup scope, then copy the staged ones in.
        val (current, _) = collectFiles(ctx)
        for ((rel, file) in current) file.delete()
        val entries = manifest.getJSONArray("entries")
        for (i in 0 until entries.length()) {
            val e = entries.getJSONObject(i)
            val kind = e.optString("kind")
            if (kind != "file" && kind != "database") continue
            val path = e.getString("path")
            val src = File(stagedDir, path)
            val dst = when {
                path.startsWith("files/") -> File(ctx.filesDir, path.removePrefix("files/"))
                path.startsWith("databases/") ->
                    File(File(ctx.applicationInfo.dataDir, "databases"), path.removePrefix("databases/"))
                else -> throw BackupException("مسار ملف غير معروف: $path")
            }
            dst.parentFile?.mkdirs()
            val tmp = File(dst.parentFile, dst.name + ".restore-tmp")
            BufferedInputStream(src.inputStream()).use { input ->
                BufferedOutputStream(tmp.outputStream()).use { input.copyTo(it) }
            }
            if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
        }
    }

    private fun apply(ctx: Context, staged: Staged) {
        applyFiles(ctx, staged.dir, staged.manifest)
        applyPrefs(ctx, staged.dir, staged.manifest)
    }

    /**
     * Full restore from a picked file. Verifies first, snapshots current data to
     * filesDir/.backup-rollback/pre-restore-<time>.tafaul.zip, applies, and on failure
     * rolls back from that snapshot. Returns (summary, rollback file name).
     * The caller should restart the app afterwards so in-memory caches reload.
     */
    fun restore(ctx: Context, uri: Uri): Pair<Summary, String> {
        val input = ctx.contentResolver.openInputStream(uri)
            ?: throw BackupException("تعذر فتح الملف المختار")
        val staged = input.use { stage(ctx, it) }
        try {
            val rollbackDir = File(ctx.filesDir, ".backup-rollback").apply { mkdirs() }
            val rollback = File(rollbackDir, "pre-restore-" + System.currentTimeMillis() + ".tafaul.zip")
            BufferedOutputStream(rollback.outputStream()).use { exportTo(ctx, it) }
            // keep only the two newest rollback snapshots
            rollbackDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }
                ?.drop(2)?.forEach { it.delete() }
            try {
                apply(ctx, staged)
            } catch (t: Throwable) {
                runCatching {
                    val back = BufferedInputStream(rollback.inputStream()).use { stage(ctx, it) }
                    try { apply(ctx, back) } finally { back.dir.deleteRecursively() }
                }
                throw BackupException("فشلت الاستعادة (${t.message})، ورجعنا لبياناتك قبلها كما هي")
            }
            return staged.summary to rollback.name
        } finally {
            staged.dir.deleteRecursively()
        }
    }

    // ───────────────────────────── helpers ─────────────────────────────

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    private fun sha256(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(file.inputStream()).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
        }
        return hex(digest.digest())
    }

    fun humanBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes بايت"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f ك.ب", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f م.ب", bytes / (1024.0 * 1024.0))
    }
}
