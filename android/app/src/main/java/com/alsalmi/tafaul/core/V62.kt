package com.alsalmi.tafaul

// v5.0 (vc62) wiring: reminders, the tasbeeh widget hook, the first-launch referral check.
object V62 {
    fun init() {
        AppHooks.replanReminders += { _ -> runCatching { Wird.plan() } }
        runCatching { TsbWidget.hook() }
        AppHooks.onIntent += { act, _ -> Backend.mainDelayed(1500) { Dal.firstLaunch(act) } }   // after the window has focus (clipboard rule, Android 10+)
    }
}
