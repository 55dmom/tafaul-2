
package com.alsalmi.tafaul

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.os.Looper
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class LaunchUpgradeTest {
    private fun seedV3() {
        val sp = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("tafaul", Context.MODE_PRIVATE)
        sp.edit()
            .putStringSet("enabled", setOf("adhkar", "hope", "patience"))
            .putString("favorites", "1,5,12")
            .putString("font", "AMIRI")
            .putInt("themeMode", 2).putInt("palette", 3)
            .putInt("tsb.sel", 2).putInt("tsb.target", 33).putInt("tsb.count", 7).putInt("tsb.total", 120).putInt("tsb.rounds", 3)
            .putBoolean("rem.m.on", true).putBoolean("rem.e.on", true).putInt("rem.m", 360).putInt("rem.e", 1020)
            .putInt("method", 4).putBoolean("hanafi", false).putString("city", "الرياض").putString("lat", "24.7136").putString("lng", "46.6753")
            .putBoolean("prayer.ask", true).putString("prayer.log", "{\"2026-10-22\":[1,1,0,1,1]}")
            .putStringSet("fasts", setOf("2026-10-20")).putBoolean("fast.rem", false)
            .putStringSet("adk.done.m", setOf("2026-10-22")).putStringSet("adk.done.s", setOf("2026-10-22"))
            .putBoolean("quit.lock", false).putBoolean("quit.discreet", true)
            .putString("quit.list", "[{\"id\":\"a1\",\"name\":\"التدخين\",\"start\":1760000000000,\"best\":3,\"seen\":0,\"resets\":1,\"goal\":30,\"goalDone\":0}]")
            .putString("quit.widget", "a1").putInt("w.phrase", 4).putString("w.recent", "1,2,3").putString("sunnah.log", "{}")
            .putBoolean("asked.notif", true)
            .commit()
    }
    private fun launch(tag: String) {
        RootState.showSplash = false
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = c.get()
        for (i in 0 until 40) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        val v = a.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(800, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(1720, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, 800, 1720)
        for (i in 0 until 20) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        Shots.save("launch_$tag", b)
        c.pause().stop()
        for (i in 0 until 5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        c.start().resume()
        for (i in 0 until 10) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        c.pause().stop().destroy()
    }
    @Test fun freshInstall() { launch("fresh") }
    @Test fun upgradeFromV3() { seedV3(); launch("v3upgrade") }
    @Test fun upgradeFromV3Onboarded() {
        seedV3()
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("tafaul", Context.MODE_PRIVATE).edit()
            .putBoolean("acct.welcomeDone", true).putBoolean("pf.done", true).commit()
        launch("v3done")
    }
}
