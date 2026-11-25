package com.alsalmi.tafaul

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList

/** A pushed screen: name + optional argument (e.g. Route("mushaf", "page=42")). */
data class Route(val name: String, val arg: String? = null) {
    /** Parse "a=1&b=x" args. */
    fun param(key: String): String? = arg?.split('&')?.firstNotNullOfOrNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 && it[0] == key }?.get(1) }
}

/**
 * Navigation (port of Store.go/tab/path). Tabs (RTL right→left): quit • adhkar • home • duas • settings.
 * Every other feature is pushed on the HOME stack (like iOS), except routes pushed while in another tab via [push].
 */
object Nav {
    /** v4.8.1: the bar comes from the dashboard (NavCfg); 4.8 default when unset. */
    val tabs: List<String> get() = NavCfg.tabs
    val tab = mutableStateOf("home")
    private val stacks = HashMap<String, SnapshotStateList<Route>>()
    fun stack(t: String = tab.value): SnapshotStateList<Route> = synchronized(stacks) { stacks.getOrPut(t) { mutableStateListOf() } }
    private var started = false
    /** First composition: open on the bar's home tab (الرئيسية unless the dashboard left it out). */
    fun start() { if (started) return; started = true; if (tab.value == "home" && "home" !in tabs) tab.value = NavCfg.homeTab }
    /** A core screen that is not in the bar opens on the home tab's stack instead of an invisible tab. */
    private fun coreOrPush(t: String, push: Route): Boolean {
        if (t in tabs) return false
        tab.value = NavCfg.homeTab; stack().apply { clear(); add(push) }; return true
    }

    /** Open a feature wherever it lives (tab or home stack). */
    fun go(name: String, arg: String? = null) {
        when (name) {
            "home" -> { tab.value = "home"; stack("home").clear(); arg?.let { HomeArgs.handle(it) } }
            "quit", "pages" -> if (!coreOrPush("quit", Route("quit", arg))) { tab.value = "quit"; stack("quit").apply { clear(); if (arg != null) add(Route("quit", arg)) } }   // v5.1: «الإقلاع» is a bar tab again; «صفحات» is gone
            "adhkar" -> if (!coreOrPush("adhkar", if (arg != null) Route("adhkar_session", arg) else Route("adhkar"))) { tab.value = "adhkar"; if (arg != null) stack("adhkar").apply { clear(); add(Route("adhkar_session", arg)) } }
            "duas" -> if (!coreOrPush("duas", Route("duas"))) tab.value = "duas"
            "settings" -> if (!coreOrPush("settings", Route("settings"))) { tab.value = "settings"; stack("settings").clear() }
            else -> if (arg == null && name in tabs) { tab.value = name; stack(name).clear() }
                    else { tab.value = NavCfg.homeTab; stack().apply { clear(); add(Route(name, arg)) } }
        }
    }
    /** Push a screen on the CURRENT tab's stack (drill-down). */
    fun push(name: String, arg: String? = null) { stack().add(Route(name, arg)) }
    fun back(): Boolean { val s = stack(); if (s.isNotEmpty()) { s.removeAt(s.lastIndex); return true }; val h = NavCfg.homeTab; if (tab.value != h) { tab.value = h; return true }; return false }
    fun selectTab(t: String) { if (tab.value == t) stack(t).clear() else tab.value = t }
    val depth get() = stack().size
}
