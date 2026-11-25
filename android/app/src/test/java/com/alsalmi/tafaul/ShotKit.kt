
package com.alsalmi.tafaul

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import java.io.File

/**
 * Screenshot kit for Robolectric tests (core-owned; do not edit — copy patterns from ShotSmokeTest).
 * Annotate the test class with:
 *   @RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
 * and use `@get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()`, then
 * rule.mainClock.autoAdvance = false; rule.setContent { Shots.Host() }; Shots.shot(rule, "name") { YourScreen() }.
 */
object Shots {
    val dir = File(System.getProperty("shots.dir") ?: "/home/user/android/shots42").apply { mkdirs() }
    fun save(name: String, b: Bitmap) = File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Render [content] in the app frame (theme, direction, overlays) and save a PNG. */
    fun shot(rule: androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, out androidx.activity.ComponentActivity>, name: String, dark: Boolean = true, lang: AppLang = AppLang.ar, content: @Composable () -> Unit) {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Prefs.setStr("lang", lang.code)
        Prefs.setStr("appearance", if (dark) "dark" else "light")
        holder.value = { Frame(dark, content) }
        repeat(60) { rule.mainClock.advanceTimeByFrame() }
        rule.waitForIdle()
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        rule.waitForIdle()
        var b: Bitmap? = null
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        }
        save(name, b!!)
    }
    private val holder = androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)
    /** Call once per test class: rule.setContent { Shots.Host() } */
    @Composable fun Host() { holder.value?.invoke() }

    @Composable
    fun Frame(dark: Boolean, content: @Composable () -> Unit) {
        Prefs.watch()
        val theme = TTheme.resolve(dark)
        CompositionLocalProvider(LocalTT provides theme, LocalLayoutDirection provides Lang.direction) {
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = theme.accent) else lightColorScheme(primary = theme.accent)) {
                Box(Modifier.fillMaxSize()) { content(); OverlayHost() }
            }
        }
    }
}
