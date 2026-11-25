package com.alsalmi.tafaul

// v5.1 (Android vc65, OFFICIAL): no accounts, no user data on any server (السالمي, Nov 2 2026).
// «صفحات», «ذكرني», comments, Google sign-in and settings/notes sync are gone. Everything stays on the phone.
// «تواصل معنا» opens the «تفاؤل» Telegram channel (nothing is stored). «الإقلاع» takes the bar slot «صفحات» had.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

object LocalOnly51 {
    const val TELEGRAM = "https://t.me/tafaulapp"
    val tgBlue = Color(0xFF29A0DE)
    fun openTelegram() { openUrl(TELEGRAM) }

    /** Once per install. Settings, notes, favourites, progress already live on this phone (Prefs / files) and stay untouched.
     *  Only the old sign-in leftovers go: the session token file, the e-mail / sync markers, and the «صفحات» / «ذكرني» / chat caches. */
    fun migrate() {
        if (Prefs.bool("local51.migrated")) return
        runCatching { java.io.File(App.ctx.noBackupFilesDir, "acct_session").delete() }
        for (f in listOf("pages48.json", "chat48.json", "stories54.json")) runCatching { java.io.File(App.ctx.filesDir, f).delete() }
        for (k in Prefs.keys().toList()) {
            if (k == "acct.email" || k == "acct.lastSig" || k == "acct.lastSync" || k.startsWith("b48.") || k.startsWith("st54.") || k.startsWith("notes.sync")) runCatching { Prefs.remove(k) }
        }
        Prefs.setBool("local51.migrated", true)
    }
}

/** Usage time: foreground → background seconds, POST /v1/session (≥3 s, ≤4 h). Anonymous: random install id only. */
object SessionClock {
    private var start: Long? = null
    fun began() { if (start == null) start = System.currentTimeMillis() }
    fun ended() {
        val s = start ?: return; start = null
        if (SafeMode.active) return
        val secs = ((System.currentTimeMillis() - s) / 1000.0).let { Math.round(it).toInt() }
        if (secs < 3 || secs > 4 * 3600) return
        val body = JSONObject().put("install_id", InstallID.value).put("seconds", secs).put("platform", "android").put("app_version", Backend.appVersion).toString()
        Backend.io { Backend.call("POST", Backend.base + "/v1/session", body, timeoutMs = 20_000) }
    }
}

/** «تواصل معنا» as a screen (bar tab / old links): one button to the Telegram channel. The Home tile opens Telegram directly. */
@Composable
fun ContactScreen() {
    val t = tt()
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(NavCfg.contactTitle(), showBack = Nav.depth > 0)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(84.dp).clip(CircleShape).background(LocalOnly51.tgBlue), contentAlignment = Alignment.Center) { PIcon("paper-plane-right", Color.White, 44.dp) }
                Txt(L("تواصل معنا"), size = 22.sp, weight = FontWeight.Bold, align = TextAlign.Center)
                Txt(L("راسلنا على قناة تفاؤل في تيليجرام: اقتراح، سؤال، أو استفسار."), size = 15.sp, color = t.sub, align = TextAlign.Center)
                PrimaryButton(L("افتح قناة تفاؤل في تيليجرام"), onClick = { LocalOnly51.openTelegram() }, modifier = Modifier.fillMaxWidth(), color = LocalOnly51.tgBlue)
                Txt("t.me/tafaulapp", size = 13.sp, color = t.sub, align = TextAlign.Center)
                Spacer(Modifier.height(TabBarSpace))
            }
        }
    }
}
