package com.alsalmi.tafaul

import android.app.Application
import android.content.Context

/** Application: holds the app context for singletons (Prefs, Lang, Icons…). */
class TafaulApp : Application() {
    override fun onCreate() {
        super.onCreate()
        App.init(this)
    }
}

object App {
    lateinit var ctx: Context
        private set
    val ready get() = ::ctx.isInitialized
    fun init(c: Context) {
        if (ready) return
        ctx = c.applicationContext
        Prefs.init(ctx)
        Lang.init()
        Features.initAll()
        AppHooks.onInit.forEach { runCatching { it(ctx) } }
    }
    val versionName: String get() = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "4.2" }.getOrDefault("4.2")
    val versionCode: Long get() = runCatching { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0)) }.getOrDefault(42L)
}

/** Places where feature modules plug in without core knowing them. Register from an `init` hook (see Registry.kt). */
object AppHooks {
    /** Run once at App.init (process start, also inside widget/alarm processes). */
    val onInit = mutableListOf<(Context) -> Unit>()
    /** Run when the main activity comes to the foreground (like iOS scenePhase .active). */
    val onForeground = mutableListOf<(Context) -> Unit>()
    /** Re-plan every reminder/notification (called at launch, after settings changes, on boot). */
    val replanReminders = mutableListOf<(Context) -> Unit>()
    /** Refresh all home-screen widgets. */
    val refreshWidgets = mutableListOf<(Context) -> Unit>()
    /** Intents delivered to MainActivity (deep links, OAuth redirect…). */
    val onIntent = mutableListOf<(android.app.Activity, android.content.Intent) -> Unit>()

    fun foreground(c: Context) { onForeground.forEach { runCatching { it(c) } }; runCatching { AppIcons.sync() } }
    fun replan(c: Context) = replanReminders.forEach { runCatching { it(c) } }
    fun widgets(c: Context) = refreshWidgets.forEach { runCatching { it(c) } }
}
