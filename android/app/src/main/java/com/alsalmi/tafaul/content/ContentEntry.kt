package com.alsalmi.tafaul
// W3 (Content) owns this file. Entry points (names/signatures fixed by core); the port lives in the other content/*.kt files.
import androidx.compose.runtime.Composable

object ContentFeature {
    fun init() {
        AppHooks.onForeground += { runCatching { CtAdhkar.autoSession() } }
    }
}
/** Tab root «أذكاري»: the session screen (picker + progress + streak + cards), as iOS AdhkarView. */
@Composable fun AdhkarTab() = CtAdhkarBody(null, asTab = true)
/** arg = session id: sabah | masa | salah | nawm (also "session=<id>"). */
@Composable fun AdhkarSessionScreen(r: Route) = CtAdhkarBody(AdhkarSession.of(r.param("session") ?: r.arg), asTab = false)
@Composable fun DuasTab() = CtDuasBody()
@Composable fun TasbeehScreen(r: Route) = CtTasbeehBody51()
@Composable fun FavoritesScreen(r: Route) = CtFavoritesBody()
@Composable fun PoemsScreen(r: Route) = CtPoemsBody()
@Composable fun OccasionsScreen(r: Route) = CtOccasionsBody()
/** arg: none = list, "new" = new note, "edit=<id>" = editor. */
@Composable fun NotesScreen(r: Route) = CtNotesBody(r)
@Composable fun SourcesScreen(r: Route) = CtSourcesBody()

/** Home tile subtitle for «المناسبات» (next occasion + countdown), null = none. Contains an emoji → render with Txt. */
fun occasionHomeLine(): String? = runCatching {
    val (o, d) = CtOccasion.upcoming().firstOrNull() ?: return null
    o.emoji + " " + o.title + " · " + CtOccasion.countdown(d)
}.getOrNull()
/** Home: the «اقتراح» action (a random verified dhikr/dua sheet). */
fun openSuggestion() { CtSuggest.next(); Sheets.show { CtSuggestSheet() } }

/** The (i) source button for a phrase (SourceInfo.swift InfoButton → SourceSheet). */
@Composable fun PhraseInfoButton(p: Phrase) = CtInfoButton { p.sourceDetail }

/** Occasions data (port of Shared/Occasions.swift, Umm al-Qura), used by Home and widgets. */
object OccasionsApi {
    /** title = localized name; emoji = the iOS emoji (draw with Emoji.spannable / Txt); days/hours left (0/0 on the day); dateText = Hijri date; date = local midnight. */
    data class Next(val id: String, val title: String, val days: Int, val dateText: String, val note: String?, val emoji: String = "", val hours: Int = 0, val date: Long = 0L, val today: Boolean = false)
    fun next(now: Long = System.currentTimeMillis()): Next? = upcoming(1, now).firstOrNull()
    fun upcoming(count: Int, now: Long = System.currentTimeMillis()): List<Next> = runCatching {
        CtOccasion.upcoming(now).take(count).map { (o, d) ->
            val l = CtOccasion.left(d, now)
            Next(o.name, o.title, l?.first ?: 0, CtHijri.string(d), CtOccasion.note, o.emoji, l?.second ?: 0, d, l == null)
        }
    }.getOrDefault(emptyList())
    /** «بعد ١٢ يوم و٣ ساعة» / «اليوم 🎉». */
    fun countdown(n: Next, now: Long = System.currentTimeMillis()): String = CtOccasion.countdown(n.date, now)
}

