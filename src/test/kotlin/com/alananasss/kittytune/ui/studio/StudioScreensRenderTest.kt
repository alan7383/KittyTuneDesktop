package com.alananasss.kittytune.ui.studio

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.data.studio.StudioMetric
import com.alananasss.kittytune.data.studio.StudioWindow
import com.alananasss.kittytune.domain.GraphQlRequest
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.upload.Editor
import com.alananasss.kittytune.ui.upload.FilePicker
import com.alananasss.kittytune.ui.upload.UploadPickers
import com.alananasss.kittytune.ui.upload.UploadViewModel
import com.alananasss.kittytune.data.studio.Amplify
import com.alananasss.kittytune.data.studio.StudioPlan
import com.alananasss.kittytune.data.upload.UploadState
import com.alananasss.kittytune.data.upload.UploadStep
import com.alananasss.kittytune.ui.upload.CountriesDialog
import com.alananasss.kittytune.ui.upload.DayDialog
import com.alananasss.kittytune.ui.upload.GenreDialog
import com.alananasss.kittytune.ui.upload.PublishTimeDialog
import com.alananasss.kittytune.ui.upload.StorefrontDialog
import com.alananasss.kittytune.ui.upload.UploadLinks
import com.alananasss.kittytune.ui.upload.UploadOutcome
import com.alananasss.kittytune.ui.upload.utcDay
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.time.LocalDate

/** The Studio and the upload page, drawn with made-up answers, wide and narrow. Set KT_SHOTS to a folder to look at them. */
class StudioScreensRenderTest {
    private val track = """"artworkUrlTemplate":null,"public":true,"counts":{"plays":18400,"likes":932,"comments":41,"reposts":77}"""
    private val fans = (1..3).joinToString { """{"count":${40 - it * 7},"fan":{"urn":"soundcloud:users:$it","username":"Listener $it","followed":${it == 2}}}""" }
    private val home = """{"data":{"me":{"urn":"soundcloud:users:7"},"activeCreatorSubscription":{"planId":"pro-unlimited"},
        "stats7Days":{"plays":1240,"likes":86,"comments":9,"reposts":4},"statsAllTime":{"plays":182000,"likes":9400,"comments":512,"reposts":830},
        "myTracks":{"tracks":[
        {"urn":"soundcloud:tracks:1","title":"Midnight Kitty","createdAt":"${LocalDate.now().minusDays(2)}T10:00:00Z","share":{"access":"PUBLIC"},"firstFansOptIn":{"eligibilityStatus":"ELIGIBLE"},$track},
        {"urn":"soundcloud:tracks:2","title":"A much longer title that does not fit on a single line of the page","createdAt":"2026-01-01T10:00:00Z","share":{"access":"PRIVATE"},"firstFansOptIn":{"eligibilityStatus":"NOT_ELIGIBLE_PRIVATE"},$track}]},
        "topListeners":[$fans]}}"""
    private val insights = """{"data":{"totals":{"plays":24810,"likes":1200,"comments":61,"reposts":95,"downloads":12},
        "points":[${(1..30).joinToString { """{"value":${(it * 37) % 90 * 11},"timestamp":"2026-11-${it.toString().padStart(2, '0')}T00:00:00Z"}""" }}],
        "tracks":[{"count":900,"track":{"urn":"soundcloud:tracks:1"}}],"fans":[$fans],
        "countries":[{"count":700,"country":{"name":"France","countryCode":"FR"}},{"count":300,"country":{"name":"Japan","countryCode":"JP"}}],
        "cities":[{"count":400,"city":{"name":"Lyon","country":{"countryCode":"FR"}}}],"playlists":[{"count":50,"playlist":{"urn":"soundcloud:playlists:1","title":"Late drive"}}],
        "sources":[{"count":120,"algorithm":{"name":"Related tracks"}}]}}"""

    private val api = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SoundCloudApi::class.java)) { _, method, args ->
        if (method.name != "postGraphQl") error("not in this test: ${method.name}")
        when ((args[1] as GraphQlRequest).operationName) {
            "FetchMyTracks" -> home
            "MyTracks" -> home
            "ArtistInsights" -> insights
            "InsightTracks" -> """{"data":{"tracks":[{"urn":"soundcloud:tracks:1","title":"Midnight Kitty"}]}}"""
            "UploadQuotaQuery" -> """{"data":{"me":{"uploadQuota":{"secondsUploaded":2460,"secondsLimit":10800}}}}"""
            "ActivePlan" -> """{"data":{"activeCreatorSubscription":null}}"""
            "FeaturedFansOptOutStatus" -> """{"data":{"featuredFansArtistOptOutStatus":{"optedOut":false}}}"""
            else -> """{"data":{}}"""
        }.let { JsonParser.parseString(it).asJsonObject }
    } as SoundCloudApi

    private val links = StudioLinks(null, {}, { _, _, _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> })
    private fun studio() = ArtistStudio(CoroutineScope(Dispatchers.Unconfined), api, 7) {}

    private fun texts(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::texts)

    private fun draw(name: String, wide: Boolean, dark: Boolean = true, height: Int = 1500, page: @Composable () -> Unit): List<String> {
        val scene = ImageComposeScene(width = if (wide) 1280 else 420, height = height) {
            SoundTuneTheme(themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") { Surface(Modifier.fillMaxSize()) { page() } }
        }
        try {
            repeat(40) { scene.render(it * 16_000_000L).close() }
            System.getenv("KT_SHOTS")?.let { folder -> scene.render(700_000_000L).use { File(folder, "$name-${if (wide) "wide" else "narrow"}.png").writeBytes(it.encodeToData()!!.bytes) } }
            return scene.semanticsOwners.flatMap { texts(it.rootSemanticsNode) }
        } finally {
            scene.close()
        }
    }

    @Test
    fun theStudioShowsItsNumbersTracksAndListeners() {
        for (wide in listOf(true, false)) {
            val shown = draw("studio", wide) { ArtistStudioScreen(studio(), links) }
            for (text in listOf("+1.2K", "Midnight Kitty")) assertTrue("$text, wide $wide, in $shown", text in shown)
        }
        assertTrue("Midnight Kitty" in draw("tracks", true, dark = false) { StudioTracksScreen(studio(), links, null) })
    }

    @Test
    fun pickedTracksCanBeChangedTogether() {
        for (wide in listOf(true, false)) {
            val studio = studio()
            val shown = draw("picking", wide, height = 1000) {
                StudioTracksScreen(studio, links, null)
                androidx.compose.runtime.LaunchedEffect(Unit) { studio.select(listOf(1)) }
            }
            assertTrue("$shown", com.alananasss.kittytune.core.str("studio_selected_count", 1) in shown)
        }
        val changes = ArtistStudio(CoroutineScope(Dispatchers.Unconfined), api, 7) {}.apply { loadTracks() }
        assertTrue(draw("deleting", false, height = 1000) {
            val asked = rememberTrackChanges(changes)
            androidx.compose.runtime.LaunchedEffect(Unit) { asked.ask(changes.tracks, TrackChange.Delete) }
        }.any { "Midnight Kitty" in it })
    }

    @Test
    fun theToolsForSeveralTracksDraw() {
        val form = UploadViewModel().apply { onTitleChanged("Midnight Kitty"); artist = "Alan"; selectedFileName = "midnight.wav"; addWaiting(listOf(File("/x/second song.mp3"), File("/x/third.mp3"))); sendsAll = true }
        for (wide in listOf(true, false)) {
            draw("batch", wide, height = 1000) { BatchEditPanel(3, form.account, {}) {} }
            val saved = listOf(com.alananasss.kittytune.data.upload.SavedTrack(1, System.currentTimeMillis(), com.alananasss.kittytune.data.upload.UploadMetadata(title = "Gone Kitty", artist = "Alan")))
            assertTrue("Gone Kitty" in draw("deleted", wide, height = 800) { DeletedTracksPanel(saved, { null }, {}, {}) {} })
            assertTrue("second song.mp3" in draw("series", wide, height = 1500) { Editor(form, UploadPickers({}, {}, {})) {} })
        }
        draw("reuse", true, height = 900) { FilePicker(UploadViewModel().apply { onTitleChanged("Gone Kitty") }, false) {} }
    }

    @Test
    fun insightsDrawEveryPart() {
        for (wide in listOf(true, false)) {
            val shown = draw("insights", wide, height = 2600) { InsightsScreen(studio(), links, StudioMetric.PLAYS, StudioWindow.DAYS_30, 0, "") }
            for (text in listOf("Late drive", "Related tracks", "Lyon, FR")) assertTrue("$text, wide $wide, in $shown", text in shown)
        }
    }

    @Test
    fun aFreeAccountSeesWhatItCannotUse() {
        val account = com.alananasss.kittytune.ui.upload.UploadAccount(CoroutineScope(Dispatchers.Unconfined), com.alananasss.kittytune.data.studio.ArtistStudioSource(api)) { null }
        assertTrue("nothing is locked before the plan is known", !account.lacksPlan && !account.lacksPro)
        account.load()
        assertTrue(account.lacksPlan && account.lacksPro)
        for (tab in listOf(0, 1, 2)) {
            val form = UploadViewModel(account).apply { onTitleChanged("Midnight Kitty"); artist = "Alan"; trackDurationSeconds = 212; selectedCategoryTab = tab }
            assertTrue(form.isScheduleLocked && form.isStorefrontLocked && !form.isFileLocked)
            assertTrue("tab $tab", "ARTIST PRO" in draw("locked$tab", wide = true, height = 2300) { Editor(form, UploadPickers({}, {}, {})) {} })
        }
    }

    @Test
    fun theHomeShowsTheNewestUpload() {
        for (wide in listOf(true, false)) {
            val studio = studio().apply { loadHome() }
            val shown = draw("latest", wide, height = 240) { LatestUpload(studio, links) }
            assertTrue("Midnight Kitty" in shown)
            assertTrue(shown.none { it.startsWith("A much longer title") })
        }
        draw("latest-none", true, height = 240) { LatestUpload(studio(), links) }
    }

    @Test
    fun everyTabOfTheUploadPageDraws() {
        for (wide in listOf(true, false)) for (tab in 0..3) {
            val form = UploadViewModel().apply {
                onTitleChanged("Midnight Kitty"); artist = "Alan"; tags = listOf("night", "cat"); trackDurationSeconds = 212; selectedFileName = "midnight.wav"; moveSnippet(60)
                license = com.alananasss.kittytune.data.upload.TrackLicense.CC_BY; selectedCategoryTab = tab; toggleScheduling(tab == 0 && wide)
            }
            val shown = draw("upload$tab", wide, dark = tab % 2 == 0, height = 1900) { Editor(form, UploadPickers({}, {}, {})) {} }
            assertTrue("midnight.wav" in shown)
        }
        draw("picker", true, height = 900) { FilePicker(UploadViewModel(), false) {} }
        draw("picker", false, height = 900) { FilePicker(UploadViewModel(), false) {} }
    }

    @Test
    fun anUploadSaysWhereItIsAndHowItEnded() {
        val form = UploadViewModel().apply { onTitleChanged("Midnight Kitty"); artist = "Alan" }
        val ways = UploadLinks({}, {}, {}, {}, {}, {})
        draw("sending", true, height = 900) { UploadOutcome(form, UploadState.Uploading(UploadStep.TRANSCODING, 0.72f), ways) }
        draw("sent", false, height = 900) { UploadOutcome(form, UploadState.Success("soundcloud:tracks:5", "Midnight Kitty"), ways) }
        draw("refused", true, height = 900) { UploadOutcome(form, UploadState.Error("upload_error_s3", "HTTP 500"), ways) }
    }

    @Test
    fun everyDialogDraws() {
        val form = UploadViewModel().apply { onTitleChanged("Midnight Kitty"); scheduledEpochMs = 1_800_000_000_000L; storefrontTitle = "The vinyl"; storefrontPrice = "25 €"; geoBlockingRegions = "FR" }
        draw("genres", true, height = 900) { GenreDialog(form) {} }
        assertTrue("France" in draw("countries", true, height = 900) { CountriesDialog(form) {} } || java.util.Locale.getDefault().language !in setOf("fr", "en"))
        assertTrue("The vinyl" in draw("storefront", true, height = 1000) { StorefrontDialog(form, {}) {} })
        draw("time", true, height = 900) { PublishTimeDialog(form) {} }
        draw("day", true, height = 900) { DayDialog(utcDay("2027-01-05"), {}) {} }
        draw("amplify", true, height = 900) { AmplifyDialog(Amplify.AVAILABLE, 0, StudioPlan.FREE, null, false, null, {}) {} }
    }
}
