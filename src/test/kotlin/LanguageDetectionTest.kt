import com.alananasss.kittytune.util.LanguageDetection
import com.alananasss.kittytune.util.SmartTranslation
import com.alananasss.kittytune.util.SongLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Low-accuracy mode must still answer the only question the translate button asks. */
class LanguageDetectionTest {

    @Test
    fun aShortRussianCommentIsNotOfferedToARussianReader() {
        // Issue #66: the button offered "Translate to Russian" on Russian comments, because short
        // Cyrillic text is often guessed as Ukrainian or Bulgarian first.
        listOf("топ", "жиза", "кто в 2026?", "лучший трек", "ахах да", "слушаю на повторе", "ЭТО ШЕДЕВР").forEach {
            assertFalse(it, LanguageDetection.needsTranslation(it, "ru"))
        }
    }

    @Test
    fun aCommentInAnotherLanguageIsOffered() {
        assertTrue(LanguageDetection.needsTranslation("this track goes so hard, been looping it all day", "ru"))
        assertTrue(LanguageDetection.needsTranslation("этот трек просто разрывает, слушаю весь день", "en"))
        assertTrue(LanguageDetection.needsTranslation("ce morceau est incroyable, je l'écoute en boucle", "en-US"))
        assertTrue(LanguageDetection.needsTranslation("love this song so much", "fr"))
        assertTrue(LanguageDetection.needsTranslation("qué buena canción la verdad", "en"))
        assertTrue(LanguageDetection.needsTranslation("ця пісня просто неймовірна, слухаю її цілий день", "ru"))
        assertTrue(LanguageDetection.needsTranslation("この曲は最高です", "ru"))
    }

    @Test
    fun aShortEnglishCommentIsNotOfferedToAnEnglishReader() {
        listOf("this track goes so hard, been looping it all day", "banger", "this is fire", "love this song so much").forEach {
            assertFalse(it, LanguageDetection.needsTranslation(it, "en"))
        }
    }

    @Test
    fun emojiAndNumbersAreNeverOffered() {
        assertFalse(LanguageDetection.needsTranslation("🔥🔥🔥 10/10", "en"))
    }

    private val turkish = "Seni gördüğüm o gece bir yıldız kaydı. Ben sana aşık oldum ama sen bana bakmadın. Şimdi bu şehir çok sessiz ve ben yine yalnızım. Bir gün beni anlarsın diye bekledim hep"
    private val french = "Je suis parti dans la nuit sans toi. Et tu ne sais pas que je pense à nous. Tout le monde dit que c'est fini mais moi je t'attends sur le quai. Dans mes rêves on est encore là"
    private val polish = "Nie wiem co się stało ze mną tej nocy. Ty i ja na dachu świata, jak kiedyś. Mam w głowie tylko to, że już cię nie ma. Kiedy wrócisz do domu, ja będę tam"

    @Test
    fun `a whole song is placed even in a language comments are not checked for`() {
        assertTrue(SongLanguage.isForeignSong(turkish, "en"))
        assertTrue(SongLanguage.isForeignSong(polish, "en"))
        assertTrue(SongLanguage.isForeignSong(polish, "fr"))
        assertTrue(SongLanguage.isForeignSong(french, "tr"))
        assertFalse(SongLanguage.isForeignSong(turkish, "tr"))
        assertFalse(SongLanguage.isForeignSong(french, "fr"))
    }

    @Test
    fun `Japanese and Chinese songs are told apart`() {
        val japanese = "夜に駆ける。君の声が聞こえる"
        val chinese = "我想你在每一个夜里。你说过不会离开"
        assertTrue(SongLanguage.isForeignSong(japanese, "zh-CN"))
        assertTrue(SongLanguage.isForeignSong(chinese, "ja"))
        assertFalse(SongLanguage.isForeignSong(japanese, "ja"))
        assertFalse(SongLanguage.isForeignSong(chinese, "zh-TW"))
        assertTrue(SongLanguage.isForeignSong(chinese, "fr"))
    }

    @Test
    fun `no line of a foreign song is skipped because it could not be placed`() {
        val lines = turkish.split(". ") + listOf("Yanıyor", "Kalbim kırık")
        lines.forEach { assertEquals(SmartTranslation.Kind.FOREIGN, SmartTranslation.classify(it, "en", songIsForeign = true)) }
        // English in between is the reader's own.
        assertEquals(SmartTranslation.Kind.NATIVE, SmartTranslation.classify("and I know you are the one for me", "en", songIsForeign = true))
    }
}
