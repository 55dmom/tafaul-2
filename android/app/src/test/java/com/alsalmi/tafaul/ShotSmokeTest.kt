
package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ShotSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun kit() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        Shots.shot(rule, "core_kit_dark") {
            Screen(L("الإعدادات"), icon = "gear", iconColor = "slate") {
                GCard { Txt("أحسنت 🔥 صليت الظهر ✅ ٣ أيام 🌙 ⭐ 📖 💪 🎯 🤲", size = 18.sp) }
                GCard { ListRow("التنبيهات 🔔", "bell.fill", "gold", "صباح ومساء 🌅", onClick = {}); ToggleRow("تأثير الزجاج الشفاف", true, {}, icon = "sparkle", iconColor = "violet") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("حكمة", true); Pill("صبر"); Pill("أمل 🌅") }
                PrimaryButton("ابدأ العد", {}, Modifier.fillMaxWidth(), icon = "play")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for ((i, c) in listOf("fire" to "orange", "book-open" to "green", "check-circle" to "blue", "heart" to "pink", "moon-stars" to "violet", "hands-praying" to "teal")) TileIcon(i, c) }
                ProgressRing(0.64f) { Txt("٦٤٪", size = 22.sp) }
                Txt("English text with emoji 🎉 and Urdu اردو", size = 16.sp)
            }
        }
        Shots.shot(rule, "core_kit_light", dark = false) {
            Screen("Settings", icon = "gear") { GCard { Txt("Done ✅ streak 🔥 3 days", size = 18.sp) } }
        }
        Shots.save("core_share_phrase", ShareImage.phrase(Phrases.all.first { it.kind == Kind.hadith }))
    }
}
