package com.alsalmi.tafaul

import androidx.compose.runtime.key
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.DpRect
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** v5.4 (vc54): «خليهم في المنتصف» — counter number centred in its ring, goal centred under it, totals pill centred on screen; one digit style. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w428dp-h926dp-xxhdpi")
class Tasbih54Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val src = File("/home/user/tab/tasks/e71e13db-8843-4fdc-a8e6-0e180be437e8/website/project/site/tasbih/v2/bg")
    private fun seedCache(ids: List<String>) {
        val base = TsbMedia.manifestUrl.substringBeforeLast('/') + "/"
        val arr = ids.joinToString(",") { "{\"id\":\"$it\",\"video\":\"bg/$it.mp4\",\"poster\":\"bg/$it.jpg\",\"sound\":\"snd/x.m4a\"}" }
        File(TsbMedia.dir, "manifest.json").writeText("{\"version\":2,\"backgrounds\":[$arr]}")
        for (id in ids) {
            TsbMedia.local(base + "bg/$id.mp4").writeBytes(ByteArray(16))
            File(src, "$id.jpg").takeIf { it.exists() }?.copyTo(TsbMedia.local(base + "bg/$id.jpg"), overwrite = true)
        }
    }
    private fun r(d: DpRect) = "[${d.left.value},${d.top.value},${d.right.value},${d.bottom.value}]"
    private fun shot(name: String, lang: AppLang, insets: Pair<Int, Int>) {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Backend.networkEnabled = false
        TsbUi.testPosterOnly = true; TsbUi.testInsetsDp = insets
        Prefs.setStr("tsb.lastbg", "x"); seedCache(listOf("storm_sea"))
        Prefs.setInt("tsb.sel", 0); Prefs.setInt("tsb.target", 100); Prefs.setInt("tsb.count", 77)
        Prefs.setInt("tsb.total", 115); Prefs.setInt("tsb.rounds", 1)
        val t = TsbGoal.today()
        Prefs.setStr("tsb.g.day", t); Prefs.setInt("tsb.g.count", 47); Prefs.setInt("tsb.g.streak", 0); Prefs.setInt("tsb.goal", 100)
        Shots.shot(rule, name, dark = true, lang = lang) { key(name) { CtTasbeehBody51() } }
        val root = rule.onRoot().getBoundsInRoot()
        val ring = rule.onNodeWithTag("tsb_ring", useUnmergedTree = true).getBoundsInRoot()
        val count = rule.onNodeWithTag("tsb_count", useUnmergedTree = true).getBoundsInRoot()
        val goal = rule.onNodeWithTag("tsb_goal", useUnmergedTree = true).getBoundsInRoot()
        val pill = rule.onNodeWithTag("tsb_pill", useUnmergedTree = true).getBoundsInRoot()
        File(System.getProperty("shots.dir") ?: "/tmp/st54/shots", "$name.json").writeText("{\"root\":${r(root)},\"ring\":${r(ring)},\"count\":${r(count)},\"goal\":${r(goal)},\"pill\":${r(pill)},\"density\":${App.ctx.resources.displayMetrics.density}}")
        val cx = (root.left.value + root.right.value) / 2
        assertTrue("ring centred", kotlin.math.abs((ring.left.value + ring.right.value) / 2 - cx) <= 1f)
        assertTrue("pill centred", kotlin.math.abs((pill.left.value + pill.right.value) / 2 - cx) <= 1f)
        assertTrue("goal centred", kotlin.math.abs((goal.left.value + goal.right.value) / 2 - cx) <= 1f)
        TsbUi.testPosterOnly = false; TsbUi.testInsetsDp = null
    }
    @Test fun centerLargeAr() = shot("tsb54_center_large_ar", AppLang.ar, 47 to 34)
    @Test fun centerLargeEn() = shot("tsb54_center_large_en", AppLang.en, 47 to 34)
    @Test @Config(qualifiers = "w375dp-h667dp-xxhdpi") fun centerSmallAr() = shot("tsb54_center_small_ar", AppLang.ar, 20 to 0)
    @Test @Config(qualifiers = "w375dp-h667dp-xxhdpi") fun centerSmallEn() = shot("tsb54_center_small_en", AppLang.en, 20 to 0)
}
