package com.alsalmi.tafaul

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

// v5.0 (vc62) — «وضع الحفظ»: the ayat of a page (or surah) with every word hidden; the reader recites into the microphone and each
// word recited correctly appears. System speech recognition (Android SpeechRecognizer, ar-SA, offline preferred). No recogniser on
// the phone (e.g. Huawei without Google services) or no mic permission → «اكشف الكلمة» (tap to reveal) still works.
// Matching: both sides normalised (tashkeel/marks removed, alef/hamza/ta marbuta/ya unified, long vowels ignored); the Qur'an text
// shown is the verified file's characters, untouched.

object HifzFeatures {
    val on get() = Remote.flag("hifz_enabled", true)
    val speech get() = Remote.flag("hifz_speech_enabled", true)
}

object HifzMatch {
    fun norm(w: String) = MushafSearch.norm(w, dagger = true, loose = true)
    fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) { val t = d[j]; d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = t }
        }
        return d[b.length]
    }
    fun same(rec: String, target: String): Boolean {
        val a = norm(rec); val b = norm(target)
        if (b.isEmpty()) return true
        if (a.isEmpty()) return false
        if (a == b) return true
        val n = maxOf(a.length, b.length)
        val d = lev(a, b)
        return (n >= 4 && d <= 1) || (n >= 7 && d <= 2)
    }
    fun isMark(target: String) = norm(target).isEmpty()

    class Step(val pos: Int, val got: List<Int>, val missed: List<Int>)
    /**
     * Walk the recognised words from position [from]: a word that matches the expected one reveals it (also two recognised words
     * written as one Qur'an word and the reverse). A word the reader skipped is passed only when the NEXT two recognised words
     * confirm the following two Qur'an words (so noise never jumps ahead). Unmatched recognised words are ignored.
     */
    fun advance(targets: List<String>, from: Int, rec: List<String>): Step {
        var p = from; var i = 0
        val got = ArrayList<Int>(); val missed = ArrayList<Int>()
        fun skipMarks() { while (p < targets.size && isMark(targets[p])) { got.add(p); p++ } }
        skipMarks()
        while (i < rec.size && p < targets.size) {
            val r = rec[i]
            when {
                same(r, targets[p]) -> { got.add(p); p++; i++ }
                i + 1 < rec.size && norm(targets[p]).length >= 3 && same(r + rec[i + 1], targets[p]) -> { got.add(p); p++; i += 2 }
                p + 1 < targets.size && same(r, targets[p] + targets[p + 1]) -> { got.add(p); got.add(p + 1); p += 2; i++ }
                p + 2 < targets.size && i + 1 < rec.size && same(r, targets[p + 1]) && same(rec[i + 1], targets[p + 2]) -> { missed.add(p); got.add(p + 1); got.add(p + 2); p += 3; i += 2 }
                else -> i++
            }
            skipMarks()
        }
        return Step(p, got, missed)
    }
}

/** One memorisation session over a list of ayat. state: 0 hidden · 1 recited · 2 revealed by tap · 3 skipped (shown in red). */
class HifzSession(val ids: List<Int>) {
    class W(val g: Int, val text: String)
    val words: List<W> = ids.flatMap { g -> MushafData.split(g).second.split(' ').filter { it.isNotBlank() }.map { W(g, it) } }
    val state = mutableStateListOf<Int>().apply { repeat(words.size) { add(0) } }
    var pos by mutableIntStateOf(0)
    var heard by mutableStateOf("")
    var lastGot by mutableIntStateOf(-1)
    private var uttFrom = 0
    private val targets = words.map { it.text }
    init { skip() }
    private fun skip() { while (pos < words.size && HifzMatch.isMark(words[pos].text)) { state[pos] = 1; pos++ } }
    fun speech(text: String, final: Boolean) {
        heard = text
        val rec = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val st = HifzMatch.advance(targets, uttFrom, rec)
        for (i in st.got) if (i < state.size && state[i] == 0) { state[i] = 1; lastGot = i }
        for (i in st.missed) if (i < state.size && state[i] == 0) state[i] = 3
        if (st.pos > pos) { pos = st.pos; runCatching { Haptics.tick() } }
        if (final) uttFrom = pos
    }
    fun reveal() { if (pos < words.size) { if (state[pos] == 0) state[pos] = 2; pos++; skip(); uttFrom = pos } }
    /** v5.1.1 self-check (no recogniser on the phone): the reader said the word from memory → it counts like a recited one. */
    fun said() { if (pos < words.size) { if (state[pos] == 0) { state[pos] = 1; lastGot = pos }; pos++; skip(); uttFrom = pos } }
    fun reset() { for (i in state.indices) state[i] = 0; pos = 0; uttFrom = 0; heard = ""; skip() }
    val done get() = pos >= words.size
    private val markAt = BooleanArray(words.size) { HifzMatch.isMark(words[it].text) }
    val recited get() = state.indices.count { state[it] == 1 && !markAt[it] }
    val total get() = words.count { !HifzMatch.isMark(it.text) }
}

/** The system recogniser, restarted after each phrase while the mic is on.
 *  v5.1.1 (vc66): «استجابة الصوت ما تشتغل» — on 5.1 the first refusal ended it: «PREFER_OFFLINE» with no offline Arabic pack
 *  (ERROR_LANGUAGE_UNAVAILABLE), a busy/client error right after start, or a phone whose default recogniser has no Arabic.
 *  Now: online is tried when offline Arabic is missing, every recognition service on the phone is tried in turn, short glitches
 *  restart quietly, and only when nothing on the phone can listen does it say so (then «قلتها صح / اكشف الكلمة»). */
class HifzSpeech(private val ctx: Context, private val onText: (String, Boolean) -> Unit) {
    val listening = mutableStateOf(false)
    val level = mutableFloatStateOf(0f)
    val error = mutableStateOf<String?>(null)
    /** true once nothing on this phone could listen in Arabic (the screen switches to self-check). */
    val gaveUp = mutableStateOf(false)
    private var sr: SpeechRecognizer? = null
    private var offline = true
    private var svc = 0
    private var glitches = 0
    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    companion object {
        var testAvailable: Boolean? = null
        /** Recognition services installed on the phone (Google, Samsung, HONOR/Huawei voice input, …). */
        fun services(ctx: Context): List<android.content.ComponentName> = runCatching {
            ctx.packageManager.queryIntentServices(Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0)
                .mapNotNull { it.serviceInfo?.let { s -> android.content.ComponentName(s.packageName, s.name) } }
                .sortedBy { if (it.packageName.startsWith("com.google")) 0 else 1 }
        }.getOrDefault(emptyList())
        fun available(ctx: Context) = testAvailable ?: (runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false) || services(ctx).isNotEmpty())
        fun permitted(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
    }
    /** The recogniser for the current attempt: the phone's default first, then each installed service by name. */
    private fun create(): SpeechRecognizer? {
        val list = services(ctx)
        return runCatching {
            if (svc == 0 && SpeechRecognizer.isRecognitionAvailable(ctx)) SpeechRecognizer.createSpeechRecognizer(ctx)
            else list.getOrNull(if (SpeechRecognizer.isRecognitionAvailable(ctx)) svc - 1 else svc)?.let { SpeechRecognizer.createSpeechRecognizer(ctx, it) }
        }.getOrNull()?.apply { setRecognitionListener(listener) }
    }
    private fun attempts(): Int = services(ctx).size + (if (runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false)) 1 else 0)
    fun start() {
        error.value = null; glitches = 0
        if (sr == null) sr = create()
        val r = sr ?: return nextService()
        runCatching { r.startListening(intent()); listening.value = true }.onFailure { nextService() }
    }
    fun stop() { listening.value = false; h.removeCallbacksAndMessages(null); runCatching { sr?.stopListening(); sr?.cancel() } }
    fun destroy() { listening.value = false; h.removeCallbacksAndMessages(null); runCatching { sr?.destroy() }; sr = null }
    /** This recogniser cannot do Arabic here: online first (if it was offline-only), then the next service, then give up. */
    private fun nextService() {
        runCatching { sr?.destroy() }; sr = null
        if (offline) { offline = false; start(); return }
        svc++; offline = true
        if (svc < attempts()) { start(); return }
        svc = 0; offline = true
        listening.value = false; gaveUp.value = true
        error.value = L("ما قدر جوالك يتعرّف على الصوت بالعربي (يحتاج خدمة التعرّف على الكلام من Google). تقدر تتحقق بنفسك: قل الكلمة ثم اضغط «قلتها صح»، أو «اكشف الكلمة».")
    }
    private fun best(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { glitches = 0 }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { level.floatValue = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(e: Int) {
            if (!listening.value) return
            when (e) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> restart()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { listening.value = false; error.value = L("اسمح لتفاؤل باستخدام المايك من الإعدادات.") }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, 10 /* TOO_MANY_REQUESTS */, 11 /* SERVER_DISCONNECTED */ ->
                    if (++glitches <= 4) h.postDelayed({ if (listening.value) { runCatching { sr?.destroy() }; sr = null; start() } }, 450L * glitches) else nextService()
                12 /* LANGUAGE_NOT_SUPPORTED */, 13 /* LANGUAGE_UNAVAILABLE */ -> nextService()
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                    if (!offline) { offline = true; nextService() }   // this service needs internet → try the others (offline)
                    else { listening.value = false; error.value = L("التعرّف يحتاج حزمة العربية بدون نت أو إنترنت. تقدر تتحقق بنفسك: «قلتها صح» أو «اكشف الكلمة».") }
                else -> nextService()
            }
        }
        override fun onResults(results: Bundle?) { onText(best(results), true); if (listening.value) restart() }
        override fun onPartialResults(partialResults: Bundle?) { val t = best(partialResults); if (t.isNotBlank()) onText(t, false) }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
    private fun restart() { runCatching { sr?.cancel(); sr?.startListening(intent()) }.onFailure { nextService() } }
}

/** Route "hifz": "page=N" (one Mushaf page) · "sura=S" (a whole short surah) · none = pick. */
@Composable
fun HifzScreen(r: Route) {
    Prefs.watch()
    if (MushafData.ready.value != true) {
        LaunchedEffect(Unit) { MushafData.loadAsync() }
        if (MushafData.ready.value == false) MushafRefused() else Screen(L("وضع الحفظ")) { Txt(L("جارٍ فتح المصحف…"), color = tt().sub) }
        return
    }
    val page = r.param("page")?.toIntOrNull()?.coerceIn(1, MushafPages.count)
    val sura = r.param("sura")?.toIntOrNull()?.takeIf { it in 1..114 }
    when {
        page != null -> key(page) { HifzRun(MushafPages.range(page).toList(), L("صفحة {0}", Lang.num(page)), page) }
        sura != null -> key(sura) { HifzRun(MushafData.surahRange(sura).toList(), L("سورة {0}", Mushaf.surahName(sura)), null) }
        else -> HifzPick()
    }
}

@Composable
private fun HifzPick() {
    val t = tt()
    MushafMarks.ensure()
    Screen(L("وضع الحفظ"), icon = "brain", iconColor = "teal", scroll = false) {
        Txt(L("تظهر الآيات بدون كلمات. اقرأ من حفظك بالمايك، وكل كلمة تقولها صح تظهر."), size = 14.sp, color = t.sub)
        val last = MushafMarks.last.value?.let { MushafPages.page(it) }
        if (last != null) PrimaryButton(L("صفحة {0} (آخر ما قرأت)", Lang.num(last)), { Nav.push("hifz", "page=$last") }, Modifier.fillMaxWidth(), icon = "book-open")
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = TabBarSpace)) {
            items((114 downTo 78).toList() + (1..77).toList(), key = { it }) { s ->
                val i = MushafMeta.surahs[s - 1]
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).clickable {
                    if (i.ayas <= 40 || s == 1) Nav.push("hifz", "sura=$s") else Nav.push("hifz", "page=" + MushafPages.page(MushafData.global(s, 1)))
                }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(Mushaf.ar(s), Modifier.width(34.dp), size = 13.sp, weight = FontWeight.Bold, color = t.sub, align = TextAlign.Center)
                    Txt(Mushaf.surahName(s), Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold)
                    Txt(L("آياتها {0}", Mushaf.ar(i.ayas)), size = 12.sp, color = t.sub)
                }
            }
        }
    }
}

object HifzUi { var testSession: HifzSession? = null; var testListening: Boolean? = null }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HifzRun(ids: List<Int>, title: String, page: Int?) {
    val t = tt()
    val ctx = LocalContext.current
    val ses = remember(ids) { HifzUi.testSession?.takeIf { it.ids == ids } ?: HifzSession(ids) }
    val speech = remember { HifzSpeech(ctx) { txt, fin -> ses.speech(txt, fin) } }
    DisposableEffect(Unit) { onDispose { speech.destroy() } }
    val canSpeak = HifzFeatures.speech && HifzSpeech.available(ctx) && !speech.gaveUp.value
    val selfCheck = !canSpeak || speech.error.value != null
    var asked by remember { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) speech.start() else speech.error.value = L("بدون إذن المايك تقدر تستخدم «اكشف الكلمة».") }
    val listening = HifzUi.testListening ?: speech.listening.value
    val accent = t.accent
    val green = Color(0xFF2EAD5B)
    LaunchedEffect(ses.done) { if (ses.done) { speech.stop(); Haptics.tick(strong = true) } }
    HideTabBar()   // v5.1.1: the floating tab bar sat on top of the mic / «اكشف الكلمة» panel
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar(L("وضع الحفظ") + " · " + title, actions = {
                RoundIconButton("arrow-counter-clockwise", { ses.reset() })
            })
            // score
            CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(L("{0} من {1} كلمة", Lang.num(ses.recited), Lang.num(ses.total)), Modifier.weight(1f), size = 14.sp, weight = FontWeight.Bold, color = green)
                    if (ses.state.any { it == 2 || it == 3 }) Txt(L("كُشفت {0}", Lang.num(ses.state.count { it == 2 || it == 3 })), size = 13.sp, color = Color(0xFFF2994A))
                }
                ProgressBar(if (ses.total == 0) 1f else ses.recited.toFloat() / ses.total, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), height = 6.dp, color = green)
            }
            // the ayat with hidden words
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    var wi = 0
                    for (g in ids) {
                        val (s, a) = MushafData.locate(g)
                        val bas = MushafData.split(g).first
                        if (a == 1) Txt("سورة " + MushafMeta.surahs[s - 1].name, Modifier.fillMaxWidth(), size = 15.sp, weight = FontWeight.Bold, color = accent, align = TextAlign.Center)
                        if (bas != null) Text(bas, Modifier.fillMaxWidth(), color = t.fg, fontFamily = Fonts.quran, fontSize = 22.sp, lineHeight = 48.sp, textAlign = TextAlign.Center)
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            while (wi < ses.words.size && ses.words[wi].g == g) {
                                val i = wi
                                HifzWord(ses.words[i].text, ses.state[i], i == ses.pos, i == ses.lastGot, accent)
                                wi++
                            }
                            Text("\u06DD" + Mushaf.digits(a), color = accent, fontFamily = Fonts.quran, fontSize = 22.sp, lineHeight = 48.sp)
                        }
                    }
                    if (ses.done) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(green.copy(alpha = 0.14f)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val pct = if (ses.total == 0) 100 else ses.recited * 100 / ses.total
                        // v5.1.1: say plainly whether it is memorised («يقول لك إذا أنت حافظ ولا لا»)
                        Txt(when { pct >= 95 -> L("ما شاء الله! حافظها") ; pct >= 75 -> L("حفظك جيد، راجع الكلمات الملوّنة") ; else -> L("تحتاج مراجعة، أعدها مرة ثانية") },
                            size = 19.sp, weight = FontWeight.Black, color = if (pct >= 75) green else Color(0xFFF2994A), align = TextAlign.Center)
                        Txt(L("{0} من {1} كلمة من حفظك", Lang.num(ses.recited), Lang.num(ses.total)) + " · " + Lang.num(pct) + Lang.pct, size = 14.sp)
                        if (pct < 95) SecondaryButton(L("أعد المحاولة"), { ses.reset() }, Modifier.padding(top = 8.dp), icon = "arrow-counter-clockwise")
                        if (page != null && page < MushafPages.count) SecondaryButton(L("الصفحة التالية"), { val st = Nav.stack(); if (st.isNotEmpty()) st[st.lastIndex] = Route("hifz", "page=" + (page + 1)) }, Modifier.padding(top = 8.dp), icon = "caret-left")
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            // what the recogniser heard + controls
            CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
                Column(Modifier.fillMaxWidth().background(if (t.dark) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.7f)).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    speech.error.value?.let { Txt(it, size = 12.sp, color = Color(0xFFE5484D), align = TextAlign.Center) }
                    if (!canSpeak && speech.error.value == null) Txt(L("جوالك ما فيه خدمة التعرّف على الصوت. تحقق بنفسك: قل الكلمة من حفظك ثم اضغط «قلتها صح»، وإذا ما عرفتها «اكشف الكلمة»."), size = 12.sp, color = t.sub, align = TextAlign.Center)
                    if (listening && ses.heard.isNotBlank()) Text(ses.heard, color = t.sub, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Center)
                    if (selfCheck) PrimaryButton(L("قلتها صح"), { ses.said() }, Modifier.fillMaxWidth(), icon = "check", enabled = !ses.done, color = green)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryButton(if (selfCheck) L("ما عرفتها، اكشفها") else L("اكشف الكلمة"), { ses.reveal() }, Modifier.weight(1f), icon = "eye", enabled = !ses.done)
                        if (canSpeak) {
                            val inf = rememberInfiniteTransition(label = "mic")
                            val pulse by inf.animateFloat(1f, 1.12f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "p")
                            Box(Modifier.size(68.dp).scale(if (listening) pulse else 1f).clip(CircleShape).background(if (listening) Color(0xFFE5484D) else accent).clickable(enabled = !ses.done) {
                                when {
                                    listening -> speech.stop()
                                    HifzSpeech.permitted(ctx) -> speech.start()
                                    else -> { asked = true; perm.launch(Manifest.permission.RECORD_AUDIO) }
                                }
                            }, contentAlignment = Alignment.Center) { PIcon(if (listening) "stop" else "microphone", Color.White, 32.dp, fill = listening) }
                        }
                    }
                    Txt(if (listening) L("أسمعك… اقرأ من حفظك") else if (canSpeak) L("اضغط المايك واقرأ") else L("قل الكلمة من حفظك ثم اختر"), size = 12.sp, color = t.sub)
                }
            }
        }
    }
}

@Composable
private fun HifzWord(w: String, st: Int, next: Boolean, fresh: Boolean, accent: Color) {
    val t = tt()
    val shown = st != 0
    val ink by animateColorAsState(when (st) { 1 -> t.fg; 2 -> Color(0xFFF2994A); 3 -> Color(0xFFE5484D); else -> Color.Transparent }, tween(260), label = "ink")
    val bg = when {
        !shown && next -> accent.copy(alpha = 0.28f)
        !shown -> if (t.dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
        fresh -> Color(0xFF2EAD5B).copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    Text(w, Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 3.dp), color = ink, fontFamily = Fonts.quran, fontSize = 25.sp, lineHeight = 52.sp)
}
