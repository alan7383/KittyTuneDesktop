package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.data.audio.SavedEqProfile
import com.alananasss.kittytune.ui.player.AudioEffectsState
import com.alananasss.kittytune.ui.player.AudioFxPreset
import com.alananasss.kittytune.ui.player.AudioFxPresetActivation
import com.alananasss.kittytune.ui.player.EqualizerState
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.RepeatMode
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.FileReader
import com.alananasss.kittytune.data.lyrics.providers.PreferredLyricsProvider
import com.alananasss.kittytune.data.lyrics.providers.DefaultLyricsProviderOrder
import com.alananasss.kittytune.data.lyrics.providers.deserializeLyricsProviderOrder
import com.alananasss.kittytune.data.lyrics.providers.serializeLyricsProviderOrder
import com.alananasss.kittytune.data.lyrics.clients.PaxsenixClient


enum class AppThemeMode { SYSTEM, LIGHT, DARK }
enum class StartDestination { HOME, LIBRARY }
enum class MiniPlayerStyle { STANDARD, ELONGATED }

/** What the mini player shows in its text area. */
enum class MiniPlayerContentMode { AUTO, TITLE_AND_ARTIST, LYRICS, BOTH }

/** Horizontal alignment of the mini player's text (and which side its controls take). */
enum class MiniPlayerTextAlign { START, CENTER, END }

/** Which side the mini player's controls sit on when its text is centred. */
enum class MiniPlayerControlsSide { START, END }
enum class LyricsScreenContext { MAIN, FULLSCREEN, SIDEBAR }

/**
 * Which half the info panel opens on: the comments, the lyrics, or whichever was last chosen
 * (issue #33).
 *
 * Asked for by analogy with the start-screen setting, and it also settles a bug: the choice used to
 * live in a `rememberSaveable`, whose registry goes away with the panel, so picking the lyrics and
 * closing the panel got you the comments back on the next open.
 */
enum class InfoPanelHalf { COMMENTS, LYRICS, REMEMBER }
enum class LyricsAlignment { LEFT, CENTER, RIGHT }
enum class LyricsUiStyle { ENHANCED, CLASSIC }
enum class LyricsFont { APPLE, APP_DEFAULT }
enum class PlayerSliderStyle { BAR, WAVY, SLIM, SQUIGGLY }

/**
 * How much the lyrics views set the line being sung apart from the rest (issue #33).
 *
 * [STANDARD] is what the app has always done: the current line is brighter. [SCALE] also grows
 * it, and [FOCUS] pushes the rest well back instead — the two treatments asked for, each useful
 * on a different kind of lyric sheet.
 */
enum class LyricsDisplayStyle { STANDARD, SCALE, FOCUS, SCALE_FOCUS }

enum class DiscordStatusDisplay { ACTIVITY, SOUNDCLOUD, ARTIST, SONG }
/**
 * What the full-screen player draws behind the words.
 *
 * [APPLE_MUSIC] was called `ORBS` and drew soft radial lights in the cover's shades; it is now the album
 * art itself, stacked and twisted the way Apple Music's own background is — the same effect, not an
 * impression of it, which is why it is named after it. See the legacy branch in
 * [PlayerPreferences.getFullPlayerBgStyle] for what happens to a saved `ORBS`.
 */
enum class FullPlayerBgStyle { APPLE_MUSIC, BLUR, GRADIENT, PURE_BLACK }

/**
 * Where the full player puts the words against the cover (issue #33, round 5): beside it on either side, alone in
 * the middle with the cover shrunk into the bar below, or a single current line under the cover. A window taller
 * than it is wide keeps its own stacked layout whichever is chosen, except the single line, which suits it too.
 */
enum class FullPlayerLayout { LYRICS_RIGHT, LYRICS_LEFT, LYRICS_CENTRED, COVER_AND_LINE }

/**
 * The look of the whole full-screen player (Lot 2, #1 and #2):
 * - [APPLE_MUSIC] (default): the original Apple Music style screen, unchanged.
 * - [SONORA]: Cider's immersive style: the sleeve fills half the screen and melts into the background, the words
 *   on the other half, and the transport on a contrasted plate under the sleeve so it never blends into the art.
 * - [MATERIAL_3]: Material 3 Expressive: tonal surfaces generated from the sleeve, expressive shapes and a
 *   connected, filled transport, so the full screen looks like the rest of KittyTune.
 * - [RELIEF]: a contour map in the sleeve's colour that moves with the music, the sleeve its summit, after ii's.
 */
enum class FullPlayerTheme { APPLE_MUSIC, SONORA, MATERIAL_3, RELIEF }

enum class FullPlayerTransitionColor { BACKGROUND, COVER }

/** Where the full player sets the title and artist under the cover. The heart goes on the other side. */
enum class FullPlayerInfoAlign { START, CENTER, END }

/** Which side the heart sits on when the title and artist are centred. */
enum class FullPlayerHeartSide { START, END }

enum class PlayerBarStyle { DEFAULT, ROUNDED, FLOATING }

/**
 * Windows title bar style (#56):
 * - [NATIVE_THEMED] (default): the original native Windows caption tinted with KittyTune's live Material 3 palette.
 * - [NATIVE_SYSTEM]: stock unthemed Windows caption following the OS light/dark theme.
 * - [CUSTOM_MATERIAL]: custom KittyTune bar with Material 3 rounded-pill window controls.
 * - [CUSTOM_TRAFFIC_LIGHTS]: custom KittyTune bar with colored circular dot controls (icons reveal on hover).
 */
enum class WindowsTitleBarStyle(val usesCustomChrome: Boolean) {
    NATIVE_THEMED(usesCustomChrome = false),
    NATIVE_SYSTEM(usesCustomChrome = false),
    CUSTOM_MATERIAL(usesCustomChrome = true),
    CUSTOM_TRAFFIC_LIGHTS(usesCustomChrome = true);

    companion object {
        /**
         * Resolves the active title bar style from the persisted preference value and legacy
         * `themed_title_bar` boolean. Defaults to [NATIVE_THEMED] (the original native DWM-tinted bar).
         */
        fun resolve(savedRaw: String?, legacyThemedTitleBar: Boolean = true): WindowsTitleBarStyle {
            if (!savedRaw.isNullOrBlank()) {
                runCatching { valueOf(savedRaw) }.getOrNull()?.let { return it }
            }
            return if (legacyThemedTitleBar) NATIVE_THEMED else NATIVE_SYSTEM
        }
    }
}

enum class TrackSourceBadgeStyle { ICON_AND_TEXT, ICON_ONLY, TEXT_ONLY, HIDDEN }

/**
 * The floating bar's shape: its corner (0 is square, 40 a pill), how much of the window's width it takes,
 * how far above the bottom edge it floats, and whether the page shows through it.
 */
data class FloatingBarLook(
    val cornerDp: Int,
    val widthPercent: Int,
    val marginDp: Int,
    val isTranslucent: Boolean,
) {
    companion object {
        val DEFAULT = FloatingBarLook(cornerDp = 40, widthPercent = 100, marginDp = 16, isTranslucent = true)
    }
}

enum class AppLanguage(val code: String, val labelKey: String) {
    SYSTEM("system", "theme_system"),
    FRENCH("fr", "lang_french"),
    ENGLISH("en", "lang_english"),
    GERMAN("de", "lang_german"),
    HUNGARIAN("hu", "lang_hungarian"),
    RUSSIAN("ru", "lang_russian"),
    VIETNAMESE("vi", "lang_vietnamese"),
    TURKISH("tr", "lang_turkish"),
    BRAZILIAN_PORTUGUESE("pt-BR", "lang_brazilian_portuguese")
}

/**
 * Audio duration analyzed before classifying AI music (issue #41, ported from Android).
 *
 * - [ACCURATE] (4s): full native 4.0s ArtifactNet segment without tiling.
 * - [FAST] (1s): ~1.0s segment tiled with loop crossfading for immediate skips.
 */
enum class AiDetectionWindow(
    val id: String,
    val seconds: Int,
    val titleKey: String,
    val descKey: String,
) {
    ACCURATE(
        id = "4s",
        seconds = 4,
        titleKey = "block_ai_window_4s_title",
        descKey = "block_ai_window_4s_desc",
    ),
    FAST(
        id = "1s",
        seconds = 1,
        titleKey = "block_ai_window_1s_title",
        descKey = "block_ai_window_1s_desc",
    );

    companion object {
        fun fromId(id: String?): AiDetectionWindow =
            entries.firstOrNull { it.id == id } ?: ACCURATE
    }
}

/**
 * AI music detection model architecture choices.
 *
 * - ARTIFACTNET: Ultra-fast forensic artifact CNN via LiteRT/TFLite + XNNPACK (CPU).
 * - AUDIO_TRANSFORMER: Contextual audio transformer (AST/CLAP) via ONNX Runtime with DirectML/Vulkan/GPU acceleration.
 */
enum class AiModelType(
    val id: String,
    val titleKey: String,
    val descKey: String,
    val noteKey: String,
    val modelFileName: String,
    val totalBytes: Long,
    val runtimeTag: String,
    val downloadUrl: String,
    val fallbackUrls: List<String> = emptyList(),
    val manualDownloadUrl: String = "https://huggingface.co/intrect/artifactnet",
) {
    ARTIFACTNET(
        id = "artifactnet",
        titleKey = "block_model_artifactnet_title",
        descKey = "block_model_artifactnet_desc",
        noteKey = "block_model_artifactnet_note",
        modelFileName = "artifactnet_v94_full.onnx",
        totalBytes = 16_986_745L,
        runtimeTag = "DirectML · Vulkan / XNNPACK",
        downloadUrl = "https://github.com/alan7383/kittytune/releases/download/v2.68.0/artifactnet_v94_full.onnx",
        fallbackUrls = listOf(
            "https://github.com/alan7383/KittyTuneDesktop/releases/download/v1.4.1/artifactnet_v94_full.onnx",
            "https://github.com/alan7383/kittytune/releases/download/v2.68.0/artifactnet_v94_full.tflite",
            "https://github.com/alan7383/KittyTuneDesktop/releases/download/v1.4.1/artifactnet_v94_full.tflite",
        ),
        manualDownloadUrl = "https://huggingface.co/intrect/artifactnet",
    );

    companion object {
        fun fromId(id: String?): AiModelType = ARTIFACTNET
    }
}

/**
 * Karaoke / Vocal suppression engine choices.
 * - DSP: Ultra-low latency mid/side phase cancellation filter (instant, 0 MB).
 * - MEL_BAND_ROFORMER: Studio-grade AI neural source separation via ONNX Runtime with DirectML/Vulkan GPU acceleration.
 */
enum class KaraokeEngineMode(
    val id: String,
    val titleKey: String,
    val descKey: String,
) {
    DSP(
        id = "dsp",
        titleKey = "karaoke_engine_dsp_title",
        descKey = "karaoke_engine_dsp_desc",
    ),
    MEL_BAND_ROFORMER(
        id = "roformer",
        titleKey = "karaoke_engine_roformer_title",
        descKey = "karaoke_engine_roformer_desc",
    );

    companion object {
        fun fromId(id: String?): KaraokeEngineMode =
            entries.firstOrNull { it.id == id } ?: DSP
    }
}

val DEFAULT_PINNED_AUDIO_FX = listOf(
    "bass_boost",
    "earrape",
    "eight_d",
    "muffled",
    "reverb",
    "rain"
)

private val isWindowsHost: Boolean = System.getProperty("os.name", "").startsWith("Windows", ignoreCase = true)

/** Line-by-line lyrics: how the current line fills in as it is sung (same values as Android). */
enum class LyricsLineAnimation { FADE, SWEEP }

/** Which lyrics presentation surface is being configured. */
enum class LyricsSurfaceMode(val keyPrefix: String) {
    CENTRAL("lyrics_"),
    FULLSCREEN("lyrics_fullscreen_"),
    SIDEBAR("lyrics_sidebar_"),
}

/** What long instrumental gaps in the lyrics show (same values as Android). */
enum class InstrumentalIndicatorStyle {
    DOTS,
    CIRCLE,
    NOTE_WAVE,
    OFF;

    companion object {
        fun fromString(name: String?): InstrumentalIndicatorStyle = when (name) {
            "CIRCLE" -> CIRCLE
            "NOTE_WAVE" -> NOTE_WAVE
            "OFF" -> OFF
            else -> DOTS
        }
    }
}

class PlayerPreferences {
    private val gson = com.alananasss.kittytune.core.SharedStrings.gson
    private val queueFile = File(AppDirs.dataDir, "queue_cache.json")
    /**
     * Dedicated store for the playback position. The position is saved every 5 seconds during
     * playback; writing it to [Prefs] triggered a full re-encode of prefs.json on every tick.
     * This file holds only KEY_POSITION, so the rewrite is a few bytes (audit Phase 5 IO gain).
     */
    private val positionPrefs = com.alananasss.kittytune.core.NamedPrefs("playback_position")

    companion object {
        val DEFAULT_PINNED_AUDIO_FX = listOf(
            "bass_boost",
            "earrape",
            "eight_d",
            "muffled",
            "reverb",
            "rain"
        )
        const val KEY_LISTENING_STATS_ENABLED = "listening_stats_enabled"
        const val KEY_KARAOKE_ENGINE_MODE = "karaoke_engine_mode"
        const val KEY_KARAOKE_GPU_ACCELERATION = "karaoke_gpu_acceleration_enabled"
        const val KEY_KARAOKE_SELECTED_GPU = "karaoke_selected_gpu_id"
        val likedSpotifyArtistsVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
        private const val KEY_LEGACY_PINNED_AUDIO_FX = "pinned_audio_fx_list_v1"
        private const val KEY_PINNED_AUDIO_FX = "pinned_audio_fx_list_v2"
        private const val KEY_SOUNDCLOUD_HISTORY_SYNC = "soundcloud_history_sync_enabled"
        private const val KEY_TRACK_JSON = "last_track_json"
        private const val KEY_POSITION = "last_position"
        private const val KEY_EFFECTS = "audio_effects"
        private const val KEY_AUDIO_FX_PRESETS = "audio_fx_presets"
        private const val KEY_AUDIO_FX_PRESET_ACTIVATION = "audio_fx_preset_activation"
        private const val KEY_EQUALIZER_STATE = "equalizer_state_v2"
        private const val KEY_EQ_AUTO_APPLY = "auto_eq_auto_apply"
        private const val KEY_SAVED_EQ_PROFILES = "saved_eq_profiles_v1"
        private const val KEY_CONTEXT_JSON = "last_context_json"
        private const val KEY_SHUFFLE_MODE = "shuffle_mode_enabled"
        private const val KEY_REPEAT_MODE = "repeat_mode_state"
        private const val KEY_DOWNLOAD_DIR = "download_directory_uri"
        private const val KEY_DOWNLOAD_COUNT = "download_songs_per_click"
        private const val KEY_AUTOPLAY_STATION = "autoplay_station_enabled"
        private const val KEY_AUTOPLAY_AHEAD = "autoplay_ahead_enabled"
        private const val KEY_AUTOPLAY_ADDED = "autoplay_added_ids"
        private const val KEY_CONTINUOUS_PLAYBACK = "continuous_playback_enabled"
        private const val KEY_AUDIO_QUALITY = "audio_quality_pref"
        private const val KEY_PERSISTENT_QUEUE = "persistent_queue_enabled"
        private const val KEY_QUEUE_PRESERVE_UPCOMING_ON_JUMP = "queue_preserve_upcoming_on_jump"
        private const val KEY_KEEP_PLAYED_TRACKS_VISIBLE = "keep_played_tracks_visible"
        private const val KEY_QUEUE_AUTO_ARCHIVE = "queue_auto_archive"
        private const val KEY_MIX_DISLIKED_TRACK_IDS = "mix_disliked_track_ids"
        private const val KEY_MIX_PRIORITIZE_TRUSTED = "mix_prioritize_trusted"
        private const val KEY_MINI_PLAYER_ENABLED = "mini_player_enabled"
        private const val KEY_MINI_PLAYER_X = "mini_player_pos_x"
        private const val KEY_MINI_PLAYER_Y = "mini_player_pos_y"
        private const val KEY_MINI_PLAYER_WIDTH = "mini_player_width"
        private const val KEY_MINI_PLAYER_HEIGHT = "mini_player_height"
        const val MINI_PLAYER_MIN_WIDTH = 340
        const val MINI_PLAYER_MAX_WIDTH = 1000
        const val MINI_PLAYER_MIN_HEIGHT = 68
        const val MINI_PLAYER_MAX_HEIGHT = 120
        private const val KEY_MINI_PLAYER_SHOW_COVER = "mini_player_show_cover"
        private const val KEY_MINI_PLAYER_SHOW_PLAYBACK_CONTROLS = "mini_player_show_playback_controls"
        private const val KEY_MINI_PLAYER_SHOW_ADDITIONAL_CONTROLS = "mini_player_show_additional_controls"
        private const val KEY_MINI_PLAYER_CONTROLS_ON_HOVER = "mini_player_controls_on_hover"
        private const val KEY_MINI_PLAYER_HOVER_EFFECT = "mini_player_hover_effect"
        private const val KEY_MINI_PLAYER_HOVER_ILLUMINATION = "mini_player_hover_illumination"
        private const val KEY_MINI_PLAYER_COVER_AS_BACKGROUND = "mini_player_cover_as_background"
        private const val KEY_MINI_PLAYER_PROGRESS_FILL = "mini_player_progress_fill"
        private const val KEY_MINI_PLAYER_SHOW_PROGRESS = "mini_player_show_progress"
        private const val KEY_MINI_PLAYER_BLANK_WHEN_IDLE = "mini_player_blank_when_idle"
        private const val KEY_MINI_PLAYER_OVER_FULL_SCREEN = "mini_player_over_full_screen"
        private const val KEY_MINI_PLAYER_CONTENT_MODE = "mini_player_content_mode"
        const val DEFAULT_MINI_PLAYER_CONTENT_MODE = "AUTO"
        private const val KEY_MINI_PLAYER_TEXT_ALIGN = "mini_player_text_align"
        const val DEFAULT_MINI_PLAYER_TEXT_ALIGN = "START"
        private const val KEY_MINI_PLAYER_CONTROLS_SIDE = "mini_player_controls_side"
        const val DEFAULT_MINI_PLAYER_CONTROLS_SIDE = "END"
        private const val KEY_MINI_PLAYER_LYRICS_FILL = "mini_player_lyrics_fill"
        private const val KEY_MINI_PLAYER_STYLE = "mini_player_style"
        const val DEFAULT_MINI_PLAYER_STYLE = "STANDARD"
        private const val KEY_MINI_PLAYER_TRANSPARENT_BG = "mini_player_transparent_bg"
        private const val KEY_MINI_PLAYER_ELONGATED_X = "mini_player_elongated_pos_x"
        private const val KEY_MINI_PLAYER_ELONGATED_Y = "mini_player_elongated_pos_y"
        private const val KEY_MINI_PLAYER_ELONGATED_WIDTH = "mini_player_elongated_width"
        private const val KEY_MINI_PLAYER_ELONGATED_HEIGHT = "mini_player_elongated_height"
        const val MINI_PLAYER_ELONGATED_MIN_WIDTH = 240
        const val MINI_PLAYER_ELONGATED_MAX_WIDTH = 1400
        const val MINI_PLAYER_ELONGATED_MIN_HEIGHT = 30
        const val MINI_PLAYER_ELONGATED_MAX_HEIGHT = 56
        const val MINI_PLAYER_ELONGATED_DEFAULT_HEIGHT = 38
        const val MINI_PLAYER_ELONGATED_DEFAULT_WIDTH = 500
        private const val KEY_FULL_PLAYER_BG_STYLE = "full_player_bg_style"
        private const val KEY_FULL_PLAYER_LAYOUT = "full_player_layout"
        private const val KEY_FULL_PLAYER_THEME = "full_player_theme"
        private const val KEY_FULL_PLAYER_TRANSITION_ENABLED = "full_player_transition_enabled"
        private const val KEY_FULL_PLAYER_ADAPTIVE_TRANSITION_COLOR = "full_player_adaptive_transition_color"
        private const val KEY_FULL_PLAYER_TRANSITION_COLOR = "full_player_transition_color"
        private const val KEY_FULL_PLAYER_INFO_ALIGN = "full_player_info_align"
        private const val KEY_FULL_PLAYER_HEART_SIDE = "full_player_heart_side"

        /** What [FullPlayerBgStyle.APPLE_MUSIC] was written as before it drew the sleeve rather than orbs. */
        private const val LEGACY_ORBS_STYLE = "ORBS"
        private const val KEY_FULL_PLAYER_COVER_SCALE = "full_player_cover_scale"
        private const val KEY_FULL_PLAYER_COVER_FEATHER = "full_player_cover_feather"
        private const val KEY_FULL_PLAYER_COVER_FEATHER_AMOUNT = "full_player_cover_feather_amount"
        private const val KEY_FULL_PLAYER_LYRICS_ALIGN = "full_player_lyrics_align"
        private const val KEY_FULL_PLAYER_SCREENSAVER_ENABLED = "full_player_screensaver_enabled"
        private const val KEY_FULL_PLAYER_SCREENSAVER_TIMEOUT = "full_player_screensaver_timeout"
        private const val KEY_SAVE_POSITION = "save_position_enabled"
        private const val KEY_START_DESTINATION = "start_destination_pref"
        private const val KEY_DYNAMIC_THEME = "dynamic_theme_enabled"
        private const val KEY_PLAYER_VOLUME = "player_volume"
        private const val KEY_VOLUME_IS_PERCEPTUAL = "player_volume_perceptual"
        private const val KEY_VERTICAL_VOLUME_SLIDER = "vertical_volume_slider"
        private const val KEY_APP_ICON_VARIANT = "app_icon_variant"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_PURE_BLACK = "pure_black_enabled"
        private const val KEY_LOCAL_MEDIA_ENABLED = "local_media_enabled"
        private const val KEY_LOCAL_MEDIA_URIS_SET = "local_media_uris_set_v2"
        private const val KEY_PLAYER_BAR_BUTTONS = "player_bar_buttons"
        private const val KEY_PLAYER_BAR_DEVICES_MIGRATED = "player_bar_devices_migrated"
        private const val KEY_PLAYER_BAR_STYLE = "player_bar_style"
        private const val KEY_TRACK_SOURCE_BADGE_STYLE = "track_source_badge_style"
        const val KEY_FULL_PLAYER_SOURCE_INDICATOR_ENABLED = "full_player_source_indicator_enabled"
        const val KEY_SHOW_REMAINING_TIME = "player_bar_show_remaining"

        const val PLAYER_BAR_BUTTON_LIKE = "like"
        const val PLAYER_BAR_BUTTON_PANEL = "panel"
        const val PLAYER_BAR_BUTTON_QUEUE = "queue"
        const val PLAYER_BAR_BUTTON_DEVICES = "devices"
        const val PLAYER_BAR_BUTTON_LYRICS = "lyrics"
        const val PLAYER_BAR_BUTTON_MINIPLAYER = "miniplayer"
        const val PLAYER_BAR_BUTTON_SHUFFLE = "shuffle"
        const val PLAYER_BAR_BUTTON_REPEAT = "repeat"
        /** Shows / hides the Kitty pet's floating window. */
        const val PLAYER_BAR_BUTTON_PET = "pet"
        private const val KEY_PLAYER_BAR_PET_MIGRATED = "player_bar_pet_migrated"
        const val PLAYER_BAR_BUTTON_TOGETHER = "together"
        private const val KEY_PLAYER_BAR_TOGETHER_MIGRATED = "player_bar_together_migrated"
        const val PLAYER_BAR_BUTTON_TOGETHER_REACTIONS = "together_reactions"
        /** Turns the SoundCloud telemetry private session on and off. Opt-in: not in the defaults. */
        const val PLAYER_BAR_BUTTON_PRIVATE_SESSION = "private_session"
        /** Turns Discord Rich Presence on and off in one click. */
        const val PLAYER_BAR_BUTTON_DISCORD = "discord"
        /** Opens the Automix popover in the player bar. */
        const val PLAYER_BAR_BUTTON_AUTOMIX = "automix"
        private const val KEY_PLAYER_BAR_AUTOMIX_MIGRATED = "player_bar_automix_migrated"
        private const val KEY_PLAYER_BAR_TOGETHER_REACTIONS_MIGRATED = "player_bar_together_reactions_migrated"
        private const val KEY_DISCORD_LISTEN_ALONG = "discord_listen_along_enabled"
        private const val KEY_DISCORD_AUTO_LIVE = "discord_auto_live_enabled"
        private const val KEY_DISCORD_SHOW_SONG = "discord_show_song"
        private const val KEY_DISCORD_SHOW_BROWSING = "discord_show_browsing"
        private const val KEY_DISCORD_HIDE_PAUSED = "discord_hide_paused"
        private const val KEY_DISCORD_SHOW_TIMESTAMPS = "discord_show_timestamps"
        private const val KEY_DISCORD_SHOW_COVER = "discord_show_cover"
        private const val KEY_DISCORD_SHOW_LINKS = "discord_show_links"
        private const val KEY_DISCORD_SHOW_EFFECTS = "discord_show_effects"
        private const val KEY_DISCORD_SHOW_SEARCH_QUERY = "discord_show_search_query"
        private const val KEY_DISCORD_ANONYMOUS = "discord_anonymous_mode"

        /** Default player bar buttons for new installs: like, transport toggles, lyrics, panel, together (+ reactions), discord. */
        val PLAYER_BAR_BUTTONS_DEFAULT =
            setOf(
                PLAYER_BAR_BUTTON_LIKE,
                PLAYER_BAR_BUTTON_SHUFFLE,
                PLAYER_BAR_BUTTON_REPEAT,
                PLAYER_BAR_BUTTON_LYRICS,
                PLAYER_BAR_BUTTON_PANEL,
                PLAYER_BAR_BUTTON_TOGETHER,
                PLAYER_BAR_BUTTON_TOGETHER_REACTIONS,
                PLAYER_BAR_BUTTON_DISCORD,
            )

        /** Legacy default set preserved for existing users who already had the app and never customized their bar. */
        internal val LEGACY_PLAYER_BAR_BUTTONS_DEFAULT =
            setOf(
                PLAYER_BAR_BUTTON_LIKE,
                PLAYER_BAR_BUTTON_PANEL,
                PLAYER_BAR_BUTTON_QUEUE,
                PLAYER_BAR_BUTTON_DEVICES,
                PLAYER_BAR_BUTTON_TOGETHER,
                PLAYER_BAR_BUTTON_TOGETHER_REACTIONS,
                PLAYER_BAR_BUTTON_LYRICS,
                PLAYER_BAR_BUTTON_MINIPLAYER,
                PLAYER_BAR_BUTTON_SHUFFLE,
                PLAYER_BAR_BUTTON_REPEAT,
                PLAYER_BAR_BUTTON_PET,
                PLAYER_BAR_BUTTON_AUTOMIX,
            )

        const val SEEK_WHEEL_SECONDS_MIN = 1f
        const val SEEK_WHEEL_SECONDS_MAX = 60f

        const val LYRICS_WHEEL_LINES_MIN = 1f
        const val LYRICS_WHEEL_LINES_MAX = 12f

        const val MENU_TRACK = "track"
        private const val KEY_REPORT_TILE_CHOSEN = "menu_tiles_report_chosen"
        const val MENU_PLAYLIST = "playlist"

        private const val KEY_INFO_PANEL_HALF = "info_panel_half"
        private const val KEY_INFO_PANEL_LAST_LYRICS = "info_panel_last_lyrics"
        private const val KEY_RIGHT_PANEL_OPEN = "right_panel_open"

        private const val KEY_PANEL_TABS_HIDDEN = "now_playing_tabs_hidden"
        private const val KEY_PANEL_TAB_DEVICES_DEFAULT_HIDDEN_MIGRATED = "panel_tab_devices_default_hidden_migrated"

        const val PANEL_TAB_TRACK = "track"
        const val PANEL_TAB_QUEUE = "queue"
        const val PANEL_TAB_LYRICS = "lyrics"
        const val PANEL_TAB_EFFECTS = "effects"
        const val PANEL_TAB_DEVICES = "devices"

        /** The Devices tab is disabled by default and can be enabled in Settings → Right panel. */
        val DEFAULT_HIDDEN_PANEL_TABS = setOf(PANEL_TAB_DEVICES)

        internal fun resolveHiddenPanelTabs(raw: String?, devicesDefaultMigrated: Boolean): Set<String> {
            if (raw == null) return DEFAULT_HIDDEN_PANEL_TABS
            val parsed = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            return if (devicesDefaultMigrated) parsed else parsed + PANEL_TAB_DEVICES
        }

        private const val KEY_PANEL_TRACK_STATS_HIDDEN = "now_playing_track_stats_hidden"
        private const val KEY_PANEL_REACTIONS = "now_playing_reactions_shown"
        private const val KEY_PANEL_TOP_FANS = "panel_top_fans_shown"
        private const val KEY_PANEL_BADGES = "panel_badges_shown"
        private const val KEY_PANEL_SUPPORT = "panel_support_shown"
        private const val KEY_FREE_SUPPORT = "send_support_emoji_unpaid"

        const val PANEL_STAT_PLAYS = "plays"
        const val PANEL_STAT_LIKES = "likes"
        const val PANEL_STAT_REPOSTS = "reposts"
        const val PANEL_STAT_COMMENTS = "comments"
        const val PANEL_STAT_INFO = "info"

        val DEFAULT_HIDDEN_PANEL_TRACK_STATS = setOf(PANEL_STAT_INFO)

        const val KEY_SHOW_HOME_LISTENING_STATS = "show_home_listening_stats"
        const val KEY_SHOW_HOME_YOUR_MIX = "show_home_your_mix"
        const val KEY_SHOW_HOME_MY_WAVE = "show_home_my_wave"
        private const val KEY_HOME_MY_WAVE_FORCE_DISABLED = "home_my_wave_force_disabled"
        const val KEY_SHOW_HOME_CHARTS = "show_home_charts"
        private const val KEY_HOME_CHARTS_FORCE_DISABLED = "home_charts_force_disabled"

        const val KEY_HOME_HERO_STYLE = "home_hero_style"
        const val KEY_HOME_HERO_AVATAR_SHAPE = "home_hero_avatar_shape"
        const val KEY_HOME_HERO_ACCENT = "home_hero_accent"
        const val KEY_HOME_HERO_SHORTCUT_STYLE = "home_hero_shortcut_style"
        const val KEY_HOME_HERO_SHOW_AVATAR = "home_hero_show_avatar"
        const val KEY_HOME_HERO_SHOW_DATE = "home_hero_show_date"
        const val KEY_HOME_HERO_SHOW_CLOCK = "home_hero_show_clock"
        const val KEY_HOME_HERO_SHOW_GREETING = "home_hero_show_greeting"
        const val KEY_HOME_HERO_SHOW_WEEK_STRIP = "home_hero_show_week_strip"
        const val KEY_HOME_HERO_SHOW_ORNAMENT = "home_hero_show_ornament"
        const val KEY_HOME_HERO_CUSTOM_GREETING = "home_hero_custom_greeting"

        const val KEY_HOME_LAYOUT_ORDER = "home_layout_order"
        const val KEY_HOME_LAYOUT_HIDDEN = "home_layout_hidden"
        const val KEY_HOME_LAYOUT_LABELS = "home_layout_labels"
        const val KEY_HOME_LAYOUT_SHOW_SUBTITLES = "home_layout_show_subtitles"
        const val KEY_HOME_LAYOUT_SHOW_BADGES = "home_layout_show_badges"
        const val KEY_HOME_LAYOUT_DENSITY = "home_layout_density"
        const val KEY_HOME_LAYOUT_NEW_PLACEMENT = "home_layout_new_placement"
        const val KEY_HOME_LAYOUT_SHOW_SC_SHELVES = "home_layout_show_sc_shelves"

        private const val KEY_LIBRARY_TILES_HIDDEN = "library_tiles_hidden"

        const val LIBRARY_TILE_LIKES = "likes"
        const val LIBRARY_TILE_DOWNLOADS = "downloads"
        const val LIBRARY_TILE_TOGETHER = "together"
        const val LIBRARY_TILE_LOCAL = "local"

        /** In the order they appear in the library, which is the order the settings list them in. */
        val LIBRARY_TILES =
            listOf(LIBRARY_TILE_LIKES, LIBRARY_TILE_DOWNLOADS, LIBRARY_TILE_TOGETHER, LIBRARY_TILE_LOCAL)

        private const val KEY_SIDEBAR_NAV_HIDDEN = "sidebar_nav_hidden"
        private const val KEY_THEME_PALETTE = "theme_palette"
        private const val KEY_THEME_COLORS_DARK = "theme_colors_dark"
        private const val KEY_THEME_COLORS_LIGHT = "theme_colors_light"
        private const val KEY_PANEL_CORNERS = "panel_corners"
        private const val KEY_PANEL_GAP = "panel_gap"
        private const val KEY_WALLPAPER_FILE = "wallpaper_file"
        private const val KEY_WALLPAPER_BLUR = "wallpaper_blur"
        private const val KEY_WALLPAPER_DIM = "wallpaper_dim"
        private const val KEY_WALLPAPER_PANELS = "wallpaper_panels"
        private const val KEY_WINDOWS_TITLE_BAR_STYLE = "windows_title_bar_style"

        const val SIDEBAR_NAV_FEED = "feed"
        const val SIDEBAR_NAV_EXPLORE = "explore"
        const val SIDEBAR_NAV_RECOGNITION = "recognition"

        /**
         * Device sync, in the sidebar rather than only at the bottom of the settings page.
         *
         * Shown by default — a new key is absent from the hidden set — because the thing sync needs most is
         * to be found once. It can be switched off like the others for anyone who has paired and is done
         * thinking about it.
         */
        const val SIDEBAR_NAV_SYNC = "sync"

        const val SIDEBAR_NAV_HOME = "home"

        /** The Kitty pet's settings page. Shown by default, like sync: it needs to be found once. */
        const val SIDEBAR_NAV_PET = "pet"

        /** SoundCloud's direct messages. Shown by default: a new key is absent from a stored layout, so it turns up. */
        const val SIDEBAR_NAV_MESSAGES = "messages"

        /** SoundCloud's notifications (likes, reposts, follows, comments, reactions). Shown by default, like Messages. */
        const val SIDEBAR_NAV_NOTIFICATIONS = "notifications"

        /** The music alarms. Shown by default, like Messages. */
        const val SIDEBAR_NAV_ALARMS = "alarms"

        /** The rows shown by default. Home can be switched off too, as long as one row stays on. */
        val SIDEBAR_NAV_ITEMS = listOf(
            SIDEBAR_NAV_HOME, SIDEBAR_NAV_FEED, SIDEBAR_NAV_EXPLORE, SIDEBAR_NAV_MESSAGES, SIDEBAR_NAV_NOTIFICATIONS, SIDEBAR_NAV_RECOGNITION, SIDEBAR_NAV_ALARMS, SIDEBAR_NAV_SYNC, SIDEBAR_NAV_PET,
        )

        // Optional destinations the sidebar can carry; off until someone switches them on.
        const val SIDEBAR_NAV_STATS = "stats"
        const val SIDEBAR_NAV_HISTORY = "history"
        const val SIDEBAR_NAV_SETTINGS = "settings"
        const val SIDEBAR_NAV_SEARCH = "search"
        const val SIDEBAR_NAV_EQUALIZER = "equalizer"
        val SIDEBAR_NAV_EXTRAS = listOf(SIDEBAR_NAV_SEARCH, SIDEBAR_NAV_STATS, SIDEBAR_NAV_HISTORY, SIDEBAR_NAV_SETTINGS, SIDEBAR_NAV_EQUALIZER)

        private const val KEY_SIDEBAR_NAV_LAYOUT = "sidebar_nav_layout"
        private const val KEY_MESSAGE_NOTIFICATIONS = "message_notifications"
        private const val KEY_ACTIVITIES_SEEN_CURSOR = "activities_seen_cursor"
        private const val KEY_ACTIVITIES_SEEN_AT = "activities_seen_at"
        private const val KEY_ACTIVITY_NOTIFICATIONS = "activity_notifications"
        private const val KEY_ACTIVITY_NOTIFICATION_KINDS = "activity_notification_kinds"
        private const val KEY_RELEASE_NOTIFICATIONS = "release_notifications"
        private const val KEY_RELEASES_SEEN = "releases_seen"
        private const val KEY_MESSAGE_NOTIFICATION_PREVIEW = "message_notification_preview"

        private const val KEY_LIBRARY_BUTTONS_HIDDEN = "library_buttons_hidden"

        const val LIBRARY_BUTTON_CREATE = "create"
        const val LIBRARY_BUTTON_HISTORY = "history"

        val LIBRARY_BUTTONS = listOf(LIBRARY_BUTTON_CREATE, LIBRARY_BUTTON_HISTORY)

        private const val KEY_LYRICS_PREFER_LOCAL = "lyrics_prefer_local"
        private const val KEY_LYRICS_ALIGNMENT = "lyrics_alignment"
        private const val KEY_LYRICS_CENTRAL_POSITION = "lyrics_central_position"
        private const val KEY_LYRICS_FULLSCREEN_ALIGNMENT = "lyrics_fullscreen_alignment"
        private const val KEY_LYRICS_SIDEBAR_ALIGNMENT = "lyrics_sidebar_alignment"
        private const val KEY_LYRICS_DISPLAY_STYLE = "lyrics_display_style"
        private const val KEY_LYRICS_FULLSCREEN_DISPLAY_STYLE = "lyrics_fullscreen_display_style"
        private const val KEY_LYRICS_SIDEBAR_DISPLAY_STYLE = "lyrics_sidebar_display_style"
        private const val KEY_LYRICS_FONT_SIZE = "lyrics_font_size"
        private const val KEY_LYRICS_FULLSCREEN_FONT_SIZE = "lyrics_fullscreen_font_size"
        private const val KEY_LYRICS_SIDEBAR_FONT_SIZE = "lyrics_sidebar_font_size"
        private const val KEY_LYRICS_APPLE_EFFECT = "lyrics_apple_effect"
        private const val KEY_LYRICS_DUET_VIEW = "lyrics_duet_view"
        private const val KEY_LYRICS_DUET_BLACKLIST = "lyrics_duet_blacklist"
        private const val KEY_REPORTED_COMMENTS = "reported_comments"

        private const val KEY_LYRICS_WORD_SYNC = "lyrics_word_sync"
        private const val KEY_LYRICS_UI_STYLE = "lyrics_ui_style"
        private const val KEY_LYRICS_FULLSCREEN_UI_STYLE = "lyrics_fullscreen_ui_style"
        private const val KEY_LYRICS_SIDEBAR_UI_STYLE = "lyrics_sidebar_ui_style"
        private const val KEY_LYRICS_FONT = "lyrics_font"
        const val KEY_PLAYER_SLIDER_STYLE = "player_slider_style"
        private const val KEY_LYRICS_LINE_BLUR = "lyrics_line_blur_enabled"
        private const val KEY_LYRICS_FULLSCREEN_LINE_BLUR = "lyrics_fullscreen_line_blur_enabled"
        private const val KEY_LYRICS_SIDEBAR_LINE_BLUR = "lyrics_sidebar_line_blur_enabled"
        private const val KEY_LYRICS_LRC_BOUNCE_ENABLED = "lyrics_lrc_bounce_enabled"
        private const val KEY_LYRICS_SPLIT_BACKING_VOCALS = "lyrics_split_backing_vocals"
        private const val KEY_LYRICS_REVEAL_WORDS = "lyrics_reveal_words"
        private const val KEY_LYRICS_BOUNCE_FACTOR = "lyrics_bounce_factor"
        private const val KEY_LYRICS_GLOW_FACTOR = "lyrics_glow_factor"
        private const val KEY_LYRICS_FILL_TRANSITION_WIDTH = "lyrics_fill_transition_width"
        private const val KEY_LYRICS_LINE_SPACING = "lyrics_line_spacing"
        private const val KEY_LYRICS_FULLSCREEN_LINE_SPACING = "lyrics_fullscreen_line_spacing"
        private const val KEY_LYRICS_SIDEBAR_LINE_SPACING = "lyrics_sidebar_line_spacing"
        private const val KEY_LYRICS_ACTIVE_SCALE = "lyrics_active_scale"
        private const val KEY_LYRICS_FULLSCREEN_ACTIVE_SCALE = "lyrics_fullscreen_active_scale"
        private const val KEY_LYRICS_SIDEBAR_ACTIVE_SCALE = "lyrics_sidebar_active_scale"
        private const val KEY_LYRICS_HORIZONTAL_MARGIN = "lyrics_horizontal_margin"
        private const val KEY_LYRICS_FULLSCREEN_HORIZONTAL_MARGIN = "lyrics_fullscreen_horizontal_margin"
        private const val KEY_LYRICS_SIDEBAR_HORIZONTAL_MARGIN = "lyrics_sidebar_horizontal_margin"
        private const val KEY_LYRICS_VERTICAL_OFFSET = "lyrics_vertical_offset"
        private const val KEY_LYRICS_FULLSCREEN_VERTICAL_OFFSET = "lyrics_fullscreen_vertical_offset"
        private const val KEY_LYRICS_SIDEBAR_VERTICAL_OFFSET = "lyrics_sidebar_vertical_offset"
        private const val KEY_LYRICS_TRANSLATION_ENABLED = "lyrics_translation_enabled"
        private const val KEY_LYRICS_TRANSLATION_LANG = "lyrics_translation_lang"
        private const val KEY_APP_LANGUAGE = "app_language_code"
        private const val KEY_PRECISE_SPEED = "precise_speed_enabled"
        private const val KEY_AUTO_UPDATE = "auto_update_enabled"
        private const val KEY_VERIFIED_FILTER_ENABLED = "verified_filter_enabled"
        /** Experimental (issue #128): past SoundCloud's 500, an add goes to a linked part playlist. */
        private const val KEY_PLAYLIST_OVERFLOW_PARTS = "experimental_playlist_overflow_parts"
        private const val KEY_YOUTUBE_FALLBACK = "youtube_fallback_enabled"
        private const val KEY_SHOW_CODEC_ON_PLAYER = "show_codec_on_player"
        private const val KEY_LYRICS_LINE_ANIMATION = "lyrics_line_animation"
        private const val KEY_INSTRUMENTAL_INDICATOR = "instrumental_indicator_style"
        private const val KEY_MIX_TRANSITION_STYLE = "mix_transition_style"
        private const val KEY_MIX_TRANSITION_BEATS = "mix_transition_beats"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_INSTANT_SKIP_SILENCE = "instant_skip_silence"
        private const val KEY_PAUSE_LISTEN_HISTORY = "pause_listen_history"
        private const val KEY_PAUSE_SEARCH_HISTORY = "pause_search_history"
        private const val KEY_HIDE_VIDEO_SONGS = "hide_video_songs"
        private const val KEY_HIDE_YOUTUBE_SHORTS = "hide_youtube_shorts"
        private const val KEY_DOWNLOAD_DRM_STREAMS = "download_drm_streams_enabled"
        private const val KEY_PROTECTED_TRACKS = "protected_tracks_enabled"
        private const val KEY_DRM_ONBOARDING_DONE = "drm_onboarding_done"
        private const val KEY_NATIVE_CDM_INSTALLED = "native_cdm_installed"
        private const val KEY_NATIVE_CDM_REPAIR_AT = "native_cdm_repair_attempt_at"
        private const val KEY_WSL_SETUP_PENDING = "wsl_setup_pending_reboot"
        private const val KEY_WSL_SETUP_VERSION = "wsl_setup_version"
        private const val KEY_WSL_FEATURES_BY_APP = "wsl_features_enabled_by_kittytune"
        private const val KEY_WIDEVINE_CDM_PATH = "widevine_cdm_path"
        private const val KEY_SHOW_LYRICS_BUTTON = "show_lyrics_button_enabled"
        private const val KEY_ONE_LINE_LYRICS = "one_line_lyrics_enabled"
        private const val KEY_ONE_LINE_IDLE_NOTE = "one_line_idle_note_enabled"
        private const val KEY_HIDE_PLAIN_SECTION_TAGS = "hide_plain_section_tags"
        private const val KEY_WAVE_MODE = "wave_mode"
        private const val KEY_DISCORD_ENABLED = "discord_rpc_enabled"
        private const val KEY_PRECISE_LYRICS_SEARCH = "precise_lyrics_search_enabled"
        private const val KEY_EARRAPE_WARNING = "has_seen_earrape_warning"
        private const val KEY_AUDIO_DEVICE = "audio_output_device"

        private const val KEY_DISCORD_STATUS_DISPLAY = "discord_status_display"
        private const val KEY_CUSTOM_FONT_ENABLED = "custom_font_enabled"
        private const val KEY_UI_SCALE = "ui_scale_preference"
        private const val KEY_FONT_WGHT = "font_wght"
        private const val KEY_FONT_WDTH = "font_wdth"
        private const val KEY_FONT_SLNT = "font_slnt"
        private const val KEY_FONT_ROND = "font_rond"
        private const val KEY_FONT_GRAD = "font_grad"
        private const val KEY_FONT_OPSZ = "font_opsz"
        private const val KEY_SYNC_LIKES = "sync_likes_enabled"
        private const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
        private const val KEY_CROSSFADE_DURATION = "crossfade_duration"
        private const val KEY_CROSSFADE_GAPLESS = "crossfade_gapless"
        const val KEY_AUTOMIX_ENABLED = "automix_enabled"
        const val KEY_AUTOMIX_DEBUG_OVERLAY = "automix_debug_overlay"
        private const val KEY_AUTOMIX_TEMPO_MATCH = "automix_tempo_match"
        private const val KEY_AUTOMIX_HARMONIC_MIX = "automix_harmonic_mix"
        private const val KEY_AUTOMIX_DYNAMIC_MIX_POINTS = "automix_dynamic_mix_points"
        private const val KEY_AUTOMIX_BASS_DUCKING = "automix_bass_ducking"
        const val AUTOMIX_OVERLAP_AUTO = 0
        const val AUTOMIX_OVERLAP_2BARS = 1
        const val AUTOMIX_OVERLAP_4BARS = 2
        const val AUTOMIX_OVERLAP_8BARS = 3
        const val AUTOMIX_OVERLAP_CUSTOM = 4
        private const val KEY_AUTOMIX_OVERLAP_MODE = "automix_overlap_mode"
        private const val KEY_AUTOMIX_OVERLAP_CUSTOM_SEC = "automix_overlap_custom_sec"
        const val AUTOMIX_START_OFFSET_AUTO = 0
        const val AUTOMIX_START_OFFSET_BEGINNING = 1
        const val AUTOMIX_START_OFFSET_CUSTOM = 2
        private const val KEY_AUTOMIX_START_OFFSET_MODE = "automix_start_offset_mode"
        private const val KEY_AUTOMIX_START_OFFSET_CUSTOM_SEC = "automix_start_offset_custom_sec"
        private const val KEY_KEY_COLOR = "key_color"
        private const val KEY_COLOR_STYLE = "color_style"
        private const val KEY_COLOR_SPEC = "color_spec"
        private const val KEY_SLEEP_TIMER_FADE_DURATION = "sleep_timer_fade_duration"
        private const val KEY_SLEEP_TIMER_FADE_ENABLED = "sleep_timer_fade_enabled"
        private const val KEY_CACHED_USER_ID = "cached_user_id"
        private const val KEY_CACHED_USERNAME = "cached_username"
        private const val KEY_TRACK_DYNAMIC_THEME = "track_dynamic_theme"
        private const val KEY_ANIMATED_COVERS = "animated_covers_enabled"
        private const val KEY_ANIMATED_COVERS_FADE_UI = "animated_covers_fade_ui_enabled"
        private const val KEY_ANIMATED_ARTIST_PROFILES = "animated_artist_profiles_enabled"

        const val SLEEP_TIMER_FADE_DURATION_MIN = 0
        const val SLEEP_TIMER_FADE_DURATION_MAX = 30
        const val SLEEP_TIMER_FADE_DURATION_DEFAULT = 30
        const val SLEEP_TIMER_FADE_UPDATE_INTERVAL_MS = 50L

        private const val KEY_BOTTOM_MENU_STYLE = "bottom_menu_style"
        private const val KEY_BOTTOM_MENU_ITEMS = "bottom_menu_items_csv"
        private const val KEY_BOTTOM_MENU_FAB = "bottom_menu_fab"
        private const val KEY_BOTTOM_MENU_BLUR = "bottom_menu_blur_enabled"
        private const val KEY_STOP_ON_TASK_CLEAR = "stop_on_task_clear"
        private const val KEY_BACKGROUND_PLAYBACK_SHORTCUTS = "background_playback_shortcuts"
        private const val KEY_HAS_COMPLETED_SETUP = "has_completed_setup"

        private const val KEY_PROXY_ENABLED = "proxy_enabled"
        private const val KEY_PROXY_TYPE = "proxy_type"
        private const val KEY_PROXY_HOST = "proxy_host"
        private const val KEY_PROXY_PORT = "proxy_port"
        private const val KEY_PROXY_AUTH_ENABLED = "proxy_auth_enabled"
        private const val KEY_PROXY_USERNAME = "proxy_username"
        private const val KEY_PROXY_PASSWORD = "proxy_password"
        private const val KEY_PROXY_PROFILES = "proxy_profiles_json"
        private const val KEY_SELECTED_PROXY_PROFILE_ID = "selected_proxy_profile_id"
        private const val KEY_SYNC_DISCLAIMER_DISMISSED = "sync_disclaimer_dismissed"

        const val KEY_AUDIO_PROVIDER_ORDER = "audio_provider_order"
        const val KEY_DISABLED_AUDIO_PROVIDERS = "disabled_audio_providers"
        const val KEY_QOBUZ_COUNTRY = "qobuz_country"
        const val KEY_QOBUZ_CUSTOM_INSTANCES = "qobuz_custom_instances"
        const val KEY_QOBUZ_USER_AUTH_TOKEN = "qobuz_user_auth_token"
        const val KEY_QOBUZ_QUALITY = "qobuz_quality"
        const val KEY_TIDAL_RESOLVER_ENDPOINTS = "tidal_resolver_endpoints"
        const val KEY_TIDAL_AUDIO_QUALITY = "tidal_audio_quality"
        const val KEY_TIDAL_COOKIE = "tidal_cookie"
        const val KEY_DEEZER_RESOLVER_URL = "deezer_resolver_url"
        const val KEY_DEEZER_AUDIO_QUALITY = "deezer_audio_quality"
        const val KEY_DEEZER_FAST_MODE = "deezer_fast_mode"
        const val KEY_DEEZER_PROXY_MODE = "deezer_proxy_mode"
        const val KEY_DEEZER_PROXY_URL = "deezer_proxy_url"
        const val KEY_DEEZER_COOKIE = "deezer_cookie"
        const val KEY_DEEZER_USE_ACCOUNT = "deezer_use_account"

        // AI music detection (issue #41, ported from Android — same key names so
        // a backup imported from Android keeps these settings).
        private const val KEY_AI_AUTO_SKIP = "ai_auto_skip_enabled"
        private const val KEY_AI_AUTO_BLOCK = "ai_auto_block_enabled"
        private const val KEY_AI_SPARE_FAVORITES = "ai_spare_favorites"
        private const val KEY_AI_SCORE_THRESHOLD = "ai_score_threshold"
        private const val KEY_AI_DETECTION_WINDOW = "ai_detection_window"
        const val KEY_AI_SHOW_BADGE = "ai_show_badge"
        const val KEY_AI_SHOW_HUMAN_BADGE = "ai_show_human_badge"
        private const val KEY_AI_SELECTED_MODEL = "ai_selected_model"
        private const val KEY_AI_GPU_ACCELERATION = "ai_gpu_acceleration_enabled"
        private const val KEY_AI_SELECTED_GPU = "ai_selected_gpu_device"

        private val queueLock = Any()
    }

    fun isSyncDisclaimerDismissed(): Boolean = Prefs.getBoolean(KEY_SYNC_DISCLAIMER_DISMISSED, false)
    fun setSyncDisclaimerDismissed(dismissed: Boolean) = Prefs.putBoolean(KEY_SYNC_DISCLAIMER_DISMISSED, dismissed)

    /** Whether the playlists the user made are shared with paired devices. */
    fun getSyncPlaylistsEnabled(): Boolean = Prefs.getBoolean("sync_playlists_enabled", true)
    fun setSyncPlaylistsEnabled(enabled: Boolean) = Prefs.putBoolean("sync_playlists_enabled", enabled)

    fun getSyncLikesEnabled(): Boolean = Prefs.getBoolean(KEY_SYNC_LIKES, true)

    /** Whether listens are shared with paired devices. Off keeps them on this device only. */
    fun getSyncListensEnabled(): Boolean = Prefs.getBoolean("sync_listens_enabled", true)
    fun setSyncListensEnabled(enabled: Boolean) = Prefs.putBoolean("sync_listens_enabled", enabled)

    // ─── AI music detection (issue #41, ported from Android) ─────────────────

    /** Auto-skip tracks detected as AI-generated (P(AI) ≥ threshold). Default: off. */
    var aiAutoSkip: Boolean
        get() = Prefs.getBoolean(KEY_AI_AUTO_SKIP, false)
        set(value) = Prefs.putBoolean(KEY_AI_AUTO_SKIP, value)

    /**
     * When [aiAutoSkip] is true, also add the track to the block list so it
     * never reappears in queues or recommendations. Default: false.
     */
    var aiAutoBlock: Boolean
        get() = Prefs.getBoolean(KEY_AI_AUTO_BLOCK, false)
        set(value) = Prefs.putBoolean(KEY_AI_AUTO_BLOCK, value)

    /** Never auto-skip tracks that the user has liked / saved to favorites. Default: true. */
    var aiSpareFavorites: Boolean
        get() = Prefs.getBoolean(KEY_AI_SPARE_FAVORITES, true)
        set(value) = Prefs.putBoolean(KEY_AI_SPARE_FAVORITES, value)

    /** P(AI) threshold above which a track is considered AI-generated. Range [0.5, 0.95]. Default: 0.85 (85% Strict). */
    var aiScoreThreshold: Float
        get() = Prefs.getFloat(KEY_AI_SCORE_THRESHOLD, 0.85f).coerceIn(0.5f, 0.95f)
        set(value) = Prefs.putFloat(KEY_AI_SCORE_THRESHOLD, value.coerceIn(0.5f, 0.95f))

    /** Show AI detection badge in the player during playback. Default: false. */
    var aiShowBadge: Boolean
        get() = Prefs.getBoolean(KEY_AI_SHOW_BADGE, false)
        set(value) = Prefs.putBoolean(KEY_AI_SHOW_BADGE, value)

    /** Also show the badge when a track is classified as human music. Default: true. */
    var aiShowHumanBadge: Boolean
        get() = Prefs.getBoolean(KEY_AI_SHOW_HUMAN_BADGE, true)
        set(value) = Prefs.putBoolean(KEY_AI_SHOW_HUMAN_BADGE, value)

    /** Audio duration analyzed before classifying AI music (1s or 4s). Default: ACCURATE (4s). */
    var aiDetectionWindow: AiDetectionWindow
        get() = AiDetectionWindow.fromId(Prefs.getString(KEY_AI_DETECTION_WINDOW, AiDetectionWindow.ACCURATE.id))
        set(value) = Prefs.putString(KEY_AI_DETECTION_WINDOW, value.id)

    /** Selected AI music detection model architecture. Default: ARTIFACTNET. */
    var aiSelectedModel: AiModelType
        get() = AiModelType.fromId(Prefs.getString(KEY_AI_SELECTED_MODEL, AiModelType.ARTIFACTNET.id))
        set(value) = Prefs.putString(KEY_AI_SELECTED_MODEL, value.id)

    /** Hardware GPU acceleration toggle for ONNX Runtime (DirectML / Vulkan / GPU). Default: true. */
    var aiGpuAccelerationEnabled: Boolean
        get() = Prefs.getBoolean(KEY_AI_GPU_ACCELERATION, true)
        set(value) = Prefs.putBoolean(KEY_AI_GPU_ACCELERATION, value)

    /** Selected GPU device ID (e.g. "auto", "cpu", or "gpu:0"). Default: "auto". */
    var aiSelectedGpuId: String
        get() = Prefs.getString(KEY_AI_SELECTED_GPU, com.alananasss.kittytune.audio.ai.GpuDevice.ID_AUTO) ?: com.alananasss.kittytune.audio.ai.GpuDevice.ID_AUTO
        set(value) = Prefs.putString(KEY_AI_SELECTED_GPU, value)

    /** Karaoke / Vocal separation engine mode. Default: DSP. */
    var karaokeEngineMode: KaraokeEngineMode
        get() = KaraokeEngineMode.fromId(Prefs.getString(KEY_KARAOKE_ENGINE_MODE, KaraokeEngineMode.DSP.id))
        set(value) = Prefs.putString(KEY_KARAOKE_ENGINE_MODE, value.id)

    /** GPU hardware acceleration for Karaoke AI (DirectML / Vulkan). Default: true. */
    var karaokeGpuAccelerationEnabled: Boolean
        get() = Prefs.getBoolean(KEY_KARAOKE_GPU_ACCELERATION, true)
        set(value) = Prefs.putBoolean(KEY_KARAOKE_GPU_ACCELERATION, value)

    /** Selected GPU device ID for Karaoke AI. Default: "auto". */
    var karaokeSelectedGpuId: String
        get() = Prefs.getString(KEY_KARAOKE_SELECTED_GPU, com.alananasss.kittytune.audio.ai.GpuDevice.ID_AUTO) ?: com.alananasss.kittytune.audio.ai.GpuDevice.ID_AUTO
        set(value) = Prefs.putString(KEY_KARAOKE_SELECTED_GPU, value)

    /** Auto-separate playing tracks in background when Karaoke is toggled on. Default: false. */

    fun setSyncLikesEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_SYNC_LIKES, enabled)

    fun getHasCompletedSetup(): Boolean = Prefs.getBoolean(KEY_HAS_COMPLETED_SETUP, false)
    fun setHasCompletedSetup(completed: Boolean) = Prefs.putBoolean(KEY_HAS_COMPLETED_SETUP, completed)

    fun getCrossfadeEnabled(): Boolean = Prefs.getBoolean(KEY_CROSSFADE_ENABLED, false)
    fun setCrossfadeEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_CROSSFADE_ENABLED, enabled)

    fun getCrossfadeDuration(): Int = Prefs.getInt(KEY_CROSSFADE_DURATION, 5)
    fun setCrossfadeDuration(seconds: Int) = Prefs.putInt(KEY_CROSSFADE_DURATION, seconds.coerceIn(1, 12))

    fun getCrossfadeGapless(): Boolean = Prefs.getBoolean(KEY_CROSSFADE_GAPLESS, true)
    fun setCrossfadeGapless(enabled: Boolean) = Prefs.putBoolean(KEY_CROSSFADE_GAPLESS, enabled)

    fun getAutomixEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOMIX_ENABLED, false)
    fun setAutomixEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTOMIX_ENABLED, enabled)
    fun automixEnabledFlow(): kotlinx.coroutines.flow.Flow<Boolean> = Prefs.booleanFlow(KEY_AUTOMIX_ENABLED, false)

    fun getAutomixDebugOverlayEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOMIX_DEBUG_OVERLAY, false)
    fun setAutomixDebugOverlayEnabled(enabled: Boolean) {
        Prefs.putBoolean(KEY_AUTOMIX_DEBUG_OVERLAY, enabled)
        com.alananasss.kittytune.audio.automix.AutomixManager.setDebugOverlayEnabled(enabled)
    }
    fun automixDebugOverlayEnabledFlow(): kotlinx.coroutines.flow.Flow<Boolean> = Prefs.booleanFlow(KEY_AUTOMIX_DEBUG_OVERLAY, false)

    fun getAutomixTempoMatchEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOMIX_TEMPO_MATCH, true)
    fun setAutomixTempoMatchEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTOMIX_TEMPO_MATCH, enabled)

    fun getAutomixHarmonicMixEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOMIX_HARMONIC_MIX, true)
    fun setAutomixHarmonicMixEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTOMIX_HARMONIC_MIX, enabled)

    fun getAutomixDynamicMixPointsEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOMIX_DYNAMIC_MIX_POINTS, true)
    fun setAutomixDynamicMixPointsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTOMIX_DYNAMIC_MIX_POINTS, enabled)

    fun getAutomixBassDuckingEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOMIX_BASS_DUCKING, true)
    fun setAutomixBassDuckingEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTOMIX_BASS_DUCKING, enabled)

    fun getAutomixOverlapMode(): Int = Prefs.getInt(KEY_AUTOMIX_OVERLAP_MODE, AUTOMIX_OVERLAP_AUTO)
    fun setAutomixOverlapMode(mode: Int) = Prefs.putInt(KEY_AUTOMIX_OVERLAP_MODE, mode)

    fun getAutomixOverlapCustomSec(): Int = Prefs.getInt(KEY_AUTOMIX_OVERLAP_CUSTOM_SEC, 8)
    fun setAutomixOverlapCustomSec(seconds: Int) = Prefs.putInt(KEY_AUTOMIX_OVERLAP_CUSTOM_SEC, seconds.coerceIn(1, 30))

    fun getAutomixStartOffsetMode(): Int = Prefs.getInt(KEY_AUTOMIX_START_OFFSET_MODE, AUTOMIX_START_OFFSET_AUTO)
    fun setAutomixStartOffsetMode(mode: Int) = Prefs.putInt(KEY_AUTOMIX_START_OFFSET_MODE, mode)

    fun getAutomixStartOffsetCustomSec(): Int = Prefs.getInt(KEY_AUTOMIX_START_OFFSET_CUSTOM_SEC, 10)
    fun setAutomixStartOffsetCustomSec(seconds: Int) = Prefs.putInt(KEY_AUTOMIX_START_OFFSET_CUSTOM_SEC, seconds.coerceIn(0, 60))

    fun getCustomFontEnabled() = Prefs.getBoolean(KEY_CUSTOM_FONT_ENABLED, true)

    /** The app's typeface id (see [com.alananasss.kittytune.ui.theme.AppFont]); follows the old switch until set. */
    fun getAppFont(): String = Prefs.getString("app_font", null) ?: if (getCustomFontEnabled()) "flex" else "default"
    fun setAppFont(id: String) = Prefs.putString("app_font", id)
    fun setCustomFontEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_CUSTOM_FONT_ENABLED, enabled)

    fun getFontWght() = Prefs.getInt(KEY_FONT_WGHT, 400)
    fun setFontWght(value: Int) = Prefs.putInt(KEY_FONT_WGHT, value)

    fun getFontWdth() = Prefs.getFloat(KEY_FONT_WDTH, 100f)
    fun setFontWdth(value: Float) = Prefs.putFloat(KEY_FONT_WDTH, value)

    fun getFontSlnt() = Prefs.getFloat(KEY_FONT_SLNT, 0f)
    fun setFontSlnt(value: Float) = Prefs.putFloat(KEY_FONT_SLNT, value)

    fun getFontRond() = Prefs.getFloat(KEY_FONT_ROND, 0f)
    fun setFontRond(value: Float) = Prefs.putFloat(KEY_FONT_ROND, value)

    fun getFontGrad() = Prefs.getFloat(KEY_FONT_GRAD, 0f)
    fun setFontGrad(value: Float) = Prefs.putFloat(KEY_FONT_GRAD, value)

    fun getFontOpsz() = Prefs.getFloat(KEY_FONT_OPSZ, 14f)
    fun setFontOpsz(value: Float) = Prefs.putFloat(KEY_FONT_OPSZ, value)

    fun getDiscordStatusDisplay(): DiscordStatusDisplay {
        val name = Prefs.getString(KEY_DISCORD_STATUS_DISPLAY, DiscordStatusDisplay.ACTIVITY.name)
        return try { DiscordStatusDisplay.valueOf(name!!) } catch (_: Exception) { DiscordStatusDisplay.ACTIVITY }
    }
    fun setDiscordStatusDisplay(display: DiscordStatusDisplay) = Prefs.putString(KEY_DISCORD_STATUS_DISPLAY, display.name)

    fun getDiscordRpcEnabled(): Boolean = Prefs.getBoolean(KEY_DISCORD_ENABLED, true)
    fun setDiscordRpcEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_ENABLED, enabled)
    internal fun discordRpcEnabledFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_DISCORD_ENABLED, true)

    internal fun discordSettingsFlow() = Prefs.flow.map { settings ->
        listOf(
            KEY_DISCORD_ENABLED,
            KEY_DISCORD_STATUS_DISPLAY,
            KEY_DISCORD_LISTEN_ALONG,
            KEY_DISCORD_AUTO_LIVE,
            KEY_DISCORD_SHOW_SONG,
            KEY_DISCORD_SHOW_BROWSING,
            KEY_DISCORD_HIDE_PAUSED,
            KEY_DISCORD_SHOW_TIMESTAMPS,
            KEY_DISCORD_SHOW_COVER,
            KEY_DISCORD_SHOW_LINKS,
            KEY_DISCORD_SHOW_EFFECTS,
            KEY_DISCORD_SHOW_SEARCH_QUERY,
            KEY_DISCORD_ANONYMOUS,
        ).map(settings::get)
    }.distinctUntilChanged()

    fun getDiscordListenAlongEnabled(): Boolean = Prefs.getBoolean(KEY_DISCORD_LISTEN_ALONG, true)
    fun setDiscordListenAlongEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_LISTEN_ALONG, enabled)

    fun getDiscordAutoLiveEnabled(): Boolean = Prefs.getBoolean(KEY_DISCORD_AUTO_LIVE, false)
    fun setDiscordAutoLiveEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_AUTO_LIVE, enabled)

    fun getDiscordShowSong(): Boolean = Prefs.getBoolean(KEY_DISCORD_SHOW_SONG, true)
    fun setDiscordShowSong(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_SHOW_SONG, enabled)

    fun getDiscordShowBrowsing(): Boolean = Prefs.getBoolean(KEY_DISCORD_SHOW_BROWSING, true)
    fun setDiscordShowBrowsing(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_SHOW_BROWSING, enabled)

    fun getDiscordHidePaused(): Boolean = Prefs.getBoolean(KEY_DISCORD_HIDE_PAUSED, false)
    fun setDiscordHidePaused(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_HIDE_PAUSED, enabled)

    fun getDiscordShowTimestamps(): Boolean = Prefs.getBoolean(KEY_DISCORD_SHOW_TIMESTAMPS, true)
    fun setDiscordShowTimestamps(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_SHOW_TIMESTAMPS, enabled)

    fun getDiscordShowCover(): Boolean = Prefs.getBoolean(KEY_DISCORD_SHOW_COVER, true)
    fun setDiscordShowCover(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_SHOW_COVER, enabled)

    fun getDiscordShowLinks(): Boolean = Prefs.getBoolean(KEY_DISCORD_SHOW_LINKS, true)
    fun setDiscordShowLinks(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_SHOW_LINKS, enabled)

    fun getDiscordShowEffects(): Boolean = Prefs.getBoolean(KEY_DISCORD_SHOW_EFFECTS, true)
    fun setDiscordShowEffects(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_SHOW_EFFECTS, enabled)

    fun getDiscordShowSearchQuery(): Boolean = Prefs.getBoolean(KEY_DISCORD_SHOW_SEARCH_QUERY, true)
    fun setDiscordShowSearchQuery(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_SHOW_SEARCH_QUERY, enabled)

    fun getDiscordAnonymousMode(): Boolean = Prefs.getBoolean(KEY_DISCORD_ANONYMOUS, false)
    fun setDiscordAnonymousMode(enabled: Boolean) = Prefs.putBoolean(KEY_DISCORD_ANONYMOUS, enabled)

    /** The line being sung, on one row above the player bar's transport (issue #66). */
    fun getWaveMode(): String = Prefs.getString(KEY_WAVE_MODE, "BALANCED") ?: "BALANCED"
    fun setWaveMode(mode: String) = Prefs.putString(KEY_WAVE_MODE, mode)

    fun getOneLineLyricsEnabled(): Boolean = Prefs.getBoolean(KEY_ONE_LINE_LYRICS, false)
    fun setOneLineLyricsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_ONE_LINE_LYRICS, enabled)

    fun getOneLineIdleNote(): Boolean = Prefs.getBoolean(KEY_ONE_LINE_IDLE_NOTE, true)
    fun setOneLineIdleNote(enabled: Boolean) = Prefs.putBoolean(KEY_ONE_LINE_IDLE_NOTE, enabled)

    fun getHidePlainSectionTags(): Boolean = Prefs.getBoolean(KEY_HIDE_PLAIN_SECTION_TAGS, true)
    fun setHidePlainSectionTags(enabled: Boolean) = Prefs.putBoolean(KEY_HIDE_PLAIN_SECTION_TAGS, enabled)

    fun getShowLyricsButtonEnabled(): Boolean = Prefs.getBoolean(KEY_SHOW_LYRICS_BUTTON, true)
    fun setShowLyricsButtonEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_SHOW_LYRICS_BUTTON, enabled)

    fun getYouTubeFallbackEnabled(): Boolean = Prefs.getBoolean(KEY_YOUTUBE_FALLBACK, true)
    fun setYouTubeFallbackEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_YOUTUBE_FALLBACK, enabled)

    // ─── Lyrics animation (same keys as Android) ──────────────────────────────

    fun getLyricsLineAnimation(): LyricsLineAnimation =
        runCatching { LyricsLineAnimation.valueOf(Prefs.getString(KEY_LYRICS_LINE_ANIMATION, null)!!) }
            .getOrDefault(LyricsLineAnimation.FADE)
    fun setLyricsLineAnimation(style: LyricsLineAnimation) = Prefs.putString(KEY_LYRICS_LINE_ANIMATION, style.name)
    fun getLyricsSweepEnabled(): Boolean = getLyricsLineAnimation() == LyricsLineAnimation.SWEEP
    fun setLyricsSweepEnabled(enabled: Boolean) =
        setLyricsLineAnimation(if (enabled) LyricsLineAnimation.SWEEP else LyricsLineAnimation.FADE)
    fun lyricsSweepEnabledFlow(): Flow<Boolean> =
        Prefs.stringFlow(KEY_LYRICS_LINE_ANIMATION, LyricsLineAnimation.FADE.name).map { it == LyricsLineAnimation.SWEEP.name }

    fun getInstrumentalIndicatorStyle(): InstrumentalIndicatorStyle =
        InstrumentalIndicatorStyle.fromString(Prefs.getString(KEY_INSTRUMENTAL_INDICATOR, InstrumentalIndicatorStyle.DOTS.name))
    fun setInstrumentalIndicatorStyle(style: InstrumentalIndicatorStyle) = Prefs.putString(KEY_INSTRUMENTAL_INDICATOR, style.name)
    fun instrumentalIndicatorStyleFlow(): Flow<InstrumentalIndicatorStyle> =
        Prefs.stringFlow(KEY_INSTRUMENTAL_INDICATOR, InstrumentalIndicatorStyle.DOTS.name).map { InstrumentalIndicatorStyle.fromString(it) }

    // ─── Codec badge (same key as Android) ─────────────────────────────────────

    /** Whether the player shows what is playing ("OPUS • 160 kbps • 48 kHz"); click opens the audio path. */
    fun getShowCodecOnPlayer(): Boolean = Prefs.getBoolean(KEY_SHOW_CODEC_ON_PLAYER, false)
    fun setShowCodecOnPlayer(enabled: Boolean) = Prefs.putBoolean(KEY_SHOW_CODEC_ON_PLAYER, enabled)
    fun showCodecOnPlayerFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_SHOW_CODEC_ON_PLAYER, false)

    // ─── Mix transitions (same keys as Android) ───────────────────────────────

    /**
     * The transition style every automix uses: a [com.alananasss.kittytune.audio.automix.MixTransitionPresets.MixTransitionStyle]
     * name, or "AUTO" to let the engine pick per pair.
     */
    fun getMixTransitionStyle(): String = Prefs.getString(KEY_MIX_TRANSITION_STYLE, "AUTO") ?: "AUTO"
    fun setMixTransitionStyle(style: String) = Prefs.putString(KEY_MIX_TRANSITION_STYLE, style)

    /** The transition length in beats: 0 (follow the automix overlap setting) or 4/8/16/32. */
    fun getMixTransitionBeats(): Int = Prefs.getInt(KEY_MIX_TRANSITION_BEATS, 0)
    fun setMixTransitionBeats(beats: Int) = Prefs.putInt(KEY_MIX_TRANSITION_BEATS, beats)

    // ─── Skip silence (same keys as Android) ──────────────────────────────────

    fun getSkipSilence(): Boolean = Prefs.getBoolean(KEY_SKIP_SILENCE, false)
    fun setSkipSilence(enabled: Boolean) = Prefs.putBoolean(KEY_SKIP_SILENCE, enabled)

    fun getInstantSkipSilence(): Boolean = Prefs.getBoolean(KEY_INSTANT_SKIP_SILENCE, false)
    fun setInstantSkipSilence(enabled: Boolean) = Prefs.putBoolean(KEY_INSTANT_SKIP_SILENCE, enabled)

    // ─── Privacy (same keys as Android) ───────────────────────────────────────

    /** While on, nothing played is written to the history, the play counter or the listening stats. */
    fun getPauseListenHistory(): Boolean = Prefs.getBoolean(KEY_PAUSE_LISTEN_HISTORY, false)
    fun setPauseListenHistory(enabled: Boolean) = Prefs.putBoolean(KEY_PAUSE_LISTEN_HISTORY, enabled)

    /** While on, no query and nothing opened from search lands in the recent searches. */
    fun getPauseSearchHistory(): Boolean = Prefs.getBoolean(KEY_PAUSE_SEARCH_HISTORY, false)
    fun setPauseSearchHistory(enabled: Boolean) = Prefs.putBoolean(KEY_PAUSE_SEARCH_HISTORY, enabled)

    /**
     * YouTube search returns songs (YouTube Music) instead of videos. Off by default on desktop,
     * where YouTube Music already has its own search tab and the YouTube tab has always shown videos.
     */
    fun getHideVideoSongs(): Boolean = Prefs.getBoolean(KEY_HIDE_VIDEO_SONGS, false)
    fun setHideVideoSongs(enabled: Boolean) = Prefs.putBoolean(KEY_HIDE_VIDEO_SONGS, enabled)

    /** Drops YouTube Shorts from search results. */
    fun getHideYoutubeShorts(): Boolean = Prefs.getBoolean(KEY_HIDE_YOUTUBE_SHORTS, true)
    fun setHideYoutubeShorts(enabled: Boolean) = Prefs.putBoolean(KEY_HIDE_YOUTUBE_SHORTS, enabled)

    /** A CDM the user pointed at, when automatic discovery did not find one. Empty means "search". */
    fun getWidevineCdmPath(): String = Prefs.getString(KEY_WIDEVINE_CDM_PATH, "") ?: ""
    fun setWidevineCdmPath(path: String) = Prefs.putString(KEY_WIDEVINE_CDM_PATH, path)

    /**
     * Off, SoundCloud's protected streams are never tried and a track goes to its other sources.
     *
     * Off by default on Windows until the native Widevine module is set up, on by default elsewhere.
     * Linux and macOS load the browser's own module and lose nothing.
     */
    fun getProtectedTracksEnabled(): Boolean = Prefs.getBoolean(KEY_PROTECTED_TRACKS, !isWindowsHost)
    fun setProtectedTracksEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_PROTECTED_TRACKS, enabled)

    /**
     * Whether the WSL setup is waiting for the restart that enabling the Windows feature needs, so the
     * assistant resumes by itself when the user comes back. [getWslSetupVersion] is 1 (WSL1) or 2 (WSL2).
     */
    fun getWslSetupPending(): Boolean = Prefs.getBoolean(KEY_WSL_SETUP_PENDING, false)
    fun setWslSetupPending(pending: Boolean) = Prefs.putBoolean(KEY_WSL_SETUP_PENDING, pending)
    fun getWslSetupVersion(): Int = Prefs.getInt(KEY_WSL_SETUP_VERSION, 1)
    fun setWslSetupVersion(version: Int) = Prefs.putInt(KEY_WSL_SETUP_VERSION, version)

    /**
     * The Windows components KittyTune turned on itself, so removing WSL turns off exactly those and never a
     * component the user already had on (the virtual machine platform may serve something else).
     */
    fun getWslFeaturesEnabledByApp(): Set<String> = Prefs.getStringSet(KEY_WSL_FEATURES_BY_APP, emptySet())
    fun setWslFeaturesEnabledByApp(features: Set<String>) = Prefs.putStringSet(KEY_WSL_FEATURES_BY_APP, features)

    /** Whether the protected tracks introduction was shown, so it opens by itself only once. */
    fun getDrmOnboardingDone(): Boolean = Prefs.getBoolean(KEY_DRM_ONBOARDING_DONE, false)
    fun setDrmOnboardingDone(done: Boolean) = Prefs.putBoolean(KEY_DRM_ONBOARDING_DONE, done)

    /** The native Widevine module was set up successfully and not removed by the user since. */
    fun getNativeCdmInstalled(): Boolean = Prefs.getBoolean(KEY_NATIVE_CDM_INSTALLED, false)
    fun setNativeCdmInstalled(installed: Boolean) = Prefs.putBoolean(KEY_NATIVE_CDM_INSTALLED, installed)
    fun getNativeCdmRepairAttemptAt(): Long = Prefs.getLong(KEY_NATIVE_CDM_REPAIR_AT, 0L)
    fun setNativeCdmRepairAttemptAt(at: Long) = Prefs.putLong(KEY_NATIVE_CDM_REPAIR_AT, at)

    fun getDownloadDrmStreamsEnabled(): Boolean = Prefs.getBoolean(KEY_DOWNLOAD_DRM_STREAMS, true)
    fun setDownloadDrmStreamsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_DOWNLOAD_DRM_STREAMS, enabled)
    fun getAutoUpdateEnabled(): Boolean = Prefs.getBoolean(KEY_AUTO_UPDATE, true)
    fun setAutoUpdateEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTO_UPDATE, enabled)

    fun getVerifiedFilterEnabled(): Boolean = Prefs.getBoolean(KEY_VERIFIED_FILTER_ENABLED, false)
    fun setVerifiedFilterEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_VERIFIED_FILTER_ENABLED, enabled)
    fun getPlaylistOverflowPartsEnabled(): Boolean = Prefs.getBoolean(KEY_PLAYLIST_OVERFLOW_PARTS, false)
    fun setPlaylistOverflowPartsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_PLAYLIST_OVERFLOW_PARTS, enabled)
    fun verifiedFilterEnabledFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_VERIFIED_FILTER_ENABLED, false)

    fun getSpeedSteps() = Prefs.getInt("speed_intervals", 0).takeIf { it in listOf(15, 30, 60) }
        ?: if (getPreciseSpeedEnabled()) 30 else 15

    fun saveSpeedSteps(intervals: Int) {
        Prefs.putInt("speed_intervals", intervals)
        setPreciseSpeedEnabled(intervals != 15)
    }

    fun getPreciseSpeedEnabled(): Boolean = Prefs.getBoolean(KEY_PRECISE_SPEED, false)
    fun setPreciseSpeedEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_PRECISE_SPEED, enabled)

    fun getUiScale(): Float = Prefs.getFloat(KEY_UI_SCALE, 1.0f).coerceIn(0.7f, 1.3f)
    fun setUiScale(scale: Float) = Prefs.putFloat(KEY_UI_SCALE, scale.coerceIn(0.7f, 1.3f))
    fun uiScaleFlow(): Flow<Float> = Prefs.floatFlow(KEY_UI_SCALE, 1.0f).map { it?.coerceIn(0.7f, 1.3f) ?: 1.0f }

    fun getAppLanguage(): AppLanguage {
        val code = Prefs.getString(KEY_APP_LANGUAGE, AppLanguage.SYSTEM.code)
        return AppLanguage.entries.find { it.code == code } ?: AppLanguage.SYSTEM
    }
    fun setAppLanguage(language: AppLanguage) = Prefs.putString(KEY_APP_LANGUAGE, language.code)

    fun getLyricsPreferLocal(): Boolean = Prefs.getBoolean(KEY_LYRICS_PREFER_LOCAL, false)
    fun setLyricsPreferLocal(enabled: Boolean) = Prefs.putBoolean(KEY_LYRICS_PREFER_LOCAL, enabled)

    fun getPreciseLyricsSearchEnabled(): Boolean = Prefs.getBoolean(KEY_PRECISE_LYRICS_SEARCH, true)
    fun setPreciseLyricsSearchEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_PRECISE_LYRICS_SEARCH, enabled)

    fun hasSeenEarrapeWarning(): Boolean = Prefs.getBoolean(KEY_EARRAPE_WARNING, false)
    fun setHasSeenEarrapeWarning(seen: Boolean) = Prefs.putBoolean(KEY_EARRAPE_WARNING, seen)

    fun getAudioDevice(): String = Prefs.getString(KEY_AUDIO_DEVICE, "") ?: ""
    fun setAudioDevice(deviceName: String) = Prefs.putString(KEY_AUDIO_DEVICE, deviceName)
    fun audioDeviceFlow(): Flow<String> = Prefs.stringFlow(KEY_AUDIO_DEVICE, "").map { it ?: "" }

    fun getLyricsAlignment(): LyricsAlignment {
        val name = Prefs.getString(KEY_LYRICS_ALIGNMENT, LyricsAlignment.LEFT.name)
        return try { LyricsAlignment.valueOf(name!!) } catch (_: Exception) { LyricsAlignment.LEFT }
    }
    fun setLyricsAlignment(align: LyricsAlignment) = Prefs.putString(KEY_LYRICS_ALIGNMENT, align.name)

    fun getLyricsCentralPosition(): LyricsAlignment {
        val name = Prefs.getString(KEY_LYRICS_CENTRAL_POSITION, LyricsAlignment.LEFT.name)
        return try { LyricsAlignment.valueOf(name ?: LyricsAlignment.LEFT.name) } catch (_: Exception) { LyricsAlignment.LEFT }
    }
    fun setLyricsCentralPosition(position: LyricsAlignment) = Prefs.putString(KEY_LYRICS_CENTRAL_POSITION, position.name)

    fun getLyricsFullScreenAlignment(): LyricsAlignment {
        val name = Prefs.getString(KEY_LYRICS_FULLSCREEN_ALIGNMENT, LyricsAlignment.LEFT.name)
        return try { LyricsAlignment.valueOf(name!!) } catch (_: Exception) { LyricsAlignment.LEFT }
    }
    fun setLyricsFullScreenAlignment(align: LyricsAlignment) = Prefs.putString(KEY_LYRICS_FULLSCREEN_ALIGNMENT, align.name)

    fun getLyricsSidebarAlignment(): LyricsAlignment {
        val name = Prefs.getString(KEY_LYRICS_SIDEBAR_ALIGNMENT, LyricsAlignment.LEFT.name)
        return try { LyricsAlignment.valueOf(name ?: LyricsAlignment.LEFT.name) } catch (_: Exception) { LyricsAlignment.LEFT }
    }
    fun setLyricsSidebarAlignment(align: LyricsAlignment) = Prefs.putString(KEY_LYRICS_SIDEBAR_ALIGNMENT, align.name)

    fun getLyricsDisplayStyle(): LyricsDisplayStyle {
        val name = Prefs.getString(KEY_LYRICS_DISPLAY_STYLE, LyricsDisplayStyle.STANDARD.name)
        return LyricsDisplayStyle.entries.find { it.name == name } ?: LyricsDisplayStyle.STANDARD
    }

    fun setLyricsDisplayStyle(style: LyricsDisplayStyle) =
        Prefs.putString(KEY_LYRICS_DISPLAY_STYLE, style.name)

    fun getLyricsFullScreenDisplayStyle(): LyricsDisplayStyle {
        val name = Prefs.getString(KEY_LYRICS_FULLSCREEN_DISPLAY_STYLE, LyricsDisplayStyle.STANDARD.name)
        return LyricsDisplayStyle.entries.find { it.name == name } ?: LyricsDisplayStyle.STANDARD
    }

    fun setLyricsFullScreenDisplayStyle(style: LyricsDisplayStyle) =
        Prefs.putString(KEY_LYRICS_FULLSCREEN_DISPLAY_STYLE, style.name)

    fun getLyricsSidebarDisplayStyle(): LyricsDisplayStyle {
        val name = Prefs.getString(KEY_LYRICS_SIDEBAR_DISPLAY_STYLE, LyricsDisplayStyle.STANDARD.name)
        return LyricsDisplayStyle.entries.find { it.name == name } ?: LyricsDisplayStyle.STANDARD
    }

    fun setLyricsSidebarDisplayStyle(style: LyricsDisplayStyle) =
        Prefs.putString(KEY_LYRICS_SIDEBAR_DISPLAY_STYLE, style.name)

    fun getLyricsDuetBlacklist(): Set<String> = Prefs.getStringSet(KEY_LYRICS_DUET_BLACKLIST, emptySet())
    fun setLyricsDuetBlacklist(blacklist: Set<String>) = Prefs.putStringSet(KEY_LYRICS_DUET_BLACKLIST, blacklist)

    /** Comments the user reported: SoundCloud keeps serving them, so the app remembers to fold them away. */
    fun getReportedComments(): Set<String> = Prefs.getStringSet(KEY_REPORTED_COMMENTS, emptySet())
    fun setReportedComments(ids: Set<String>) = Prefs.putStringSet(KEY_REPORTED_COMMENTS, ids)
    fun isTrackDuetBlacklisted(trackId: Long): Boolean = getLyricsDuetBlacklist().contains(trackId.toString())
    fun setTrackDuetBlacklisted(trackId: Long, blacklisted: Boolean) {
        val current = getLyricsDuetBlacklist().toMutableSet()
        if (blacklisted) {
            current.add(trackId.toString())
        } else {
            current.remove(trackId.toString())
        }
        setLyricsDuetBlacklist(current)
    }

    fun setCachedUserId(id: Long) {
        Prefs.putLong(KEY_CACHED_USER_ID, id)
    }

    fun getCachedUserId(): Long {
        return Prefs.getLong(KEY_CACHED_USER_ID, 0L)
    }

    fun setCachedUsername(username: String?) {
        Prefs.putString(KEY_CACHED_USERNAME, username)
    }

    fun getCachedUsername(): String? {
        return Prefs.getString(KEY_CACHED_USERNAME, null)
    }

    fun getTrackDynamicTheme(): Boolean = Prefs.getBoolean(KEY_TRACK_DYNAMIC_THEME, false)
    fun setTrackDynamicTheme(enabled: Boolean) = Prefs.putBoolean(KEY_TRACK_DYNAMIC_THEME, enabled)

    fun getFeedOfficialOnlyEnabled(): Boolean = Prefs.getBoolean("feed_official_only_enabled", false)
    fun setFeedOfficialOnlyEnabled(enabled: Boolean) = Prefs.putBoolean("feed_official_only_enabled", enabled)
    fun getFeedVideoSamplesEnabled(): Boolean = Prefs.getBoolean("feed_video_samples_enabled", false)
    fun feedVideoSamplesFlow(): Flow<Boolean> = Prefs.booleanFlow("feed_video_samples_enabled", false)
    fun setFeedVideoSamplesEnabled(enabled: Boolean) = Prefs.putBoolean("feed_video_samples_enabled", enabled)

    /** The playing song's music video, without its sound, behind the full player. */
    fun getMusicVideoBackgroundEnabled(): Boolean = Prefs.getBoolean("music_video_background_enabled", false)
    fun musicVideoBackgroundFlow(): Flow<Boolean> = Prefs.booleanFlow("music_video_background_enabled", false)
    fun setMusicVideoBackgroundEnabled(enabled: Boolean) = Prefs.putBoolean("music_video_background_enabled", enabled)
    fun getMusicVideoBlurEnabled(): Boolean = Prefs.getBoolean("music_video_blur_enabled", false)
    fun musicVideoBlurFlow(): Flow<Boolean> = Prefs.booleanFlow("music_video_blur_enabled", false)
    fun setMusicVideoBlurEnabled(enabled: Boolean) = Prefs.putBoolean("music_video_blur_enabled", enabled)

    fun getClipMaxHeight(): Int = Prefs.getInt("clip_max_height", 720)
    fun setClipMaxHeight(height: Int) = Prefs.putInt("clip_max_height", height)

    fun getAnimatedCoversEnabled(): Boolean = Prefs.getBoolean(KEY_ANIMATED_COVERS, true)
    fun setAnimatedCoversEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_ANIMATED_COVERS, enabled)
    fun animatedCoversFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_ANIMATED_COVERS, true)
    fun getAnimatedCoversFlow(): Flow<Boolean> = animatedCoversFlow()

    fun getAnimatedCoversFadeUiEnabled(): Boolean = Prefs.getBoolean(KEY_ANIMATED_COVERS_FADE_UI, false)
    fun setAnimatedCoversFadeUiEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_ANIMATED_COVERS_FADE_UI, enabled)

    /** Where the notifications feed was when last looked at (its startCursor), for SoundCloud's own new-count. */
    fun getActivitiesSeenCursor(): String? = Prefs.getString(KEY_ACTIVITIES_SEEN_CURSOR, null)
    fun setActivitiesSeenCursor(cursor: String) = Prefs.putString(KEY_ACTIVITIES_SEEN_CURSOR, cursor)
    /** The newest activity seen, so the feed can mark what came after it and system notifications skip the rest. */
    fun getActivitiesSeenAt(): Long = Prefs.getLong(KEY_ACTIVITIES_SEEN_AT, 0L)
    fun setActivitiesSeenAt(ms: Long) = Prefs.putLong(KEY_ACTIVITIES_SEEN_AT, ms)

    /** A system notification for each new like, repost, follow, comment or reaction. */
    fun getActivityNotificationsEnabled(): Boolean = Prefs.getBoolean(KEY_ACTIVITY_NOTIFICATIONS, true)
    fun setActivityNotificationsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_ACTIVITY_NOTIFICATIONS, enabled)
    fun activityNotificationsFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_ACTIVITY_NOTIFICATIONS, true)

    /** A system notification for the releases of followed artists, by the level chosen for each on their page. */
    fun getReleaseNotificationsEnabled(): Boolean = Prefs.getBoolean(KEY_RELEASE_NOTIFICATIONS, true)
    fun setReleaseNotificationsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_RELEASE_NOTIFICATIONS, enabled)
    fun releaseNotificationsFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_RELEASE_NOTIFICATIONS, true)
    /** Where ReleaseWatch left the feed; null before its first look. */
    fun getReleasesSeen(): String? = Prefs.getString(KEY_RELEASES_SEEN, null)
    fun setReleasesSeen(seen: String?) { if (seen == null) Prefs.remove(KEY_RELEASES_SEEN) else Prefs.putString(KEY_RELEASES_SEEN, seen) }

    /** The kinds of activity that come up as system notifications (ActivityFilter names); all of them by default. */
    fun getActivityNotificationKinds(): Set<String> =
        Prefs.getString(KEY_ACTIVITY_NOTIFICATION_KINDS, null)?.split(',')?.filter { it.isNotBlank() }?.toSet()
            ?: setOf("LIKE", "REPOST", "FOLLOW", "COMMENT", "REACTION")
    fun setActivityNotificationKinds(kinds: Set<String>) = Prefs.putString(KEY_ACTIVITY_NOTIFICATION_KINDS, kinds.joinToString(","))
    fun activityNotificationKindsFlow(): Flow<Set<String>> = Prefs.stringFlow(KEY_ACTIVITY_NOTIFICATION_KINDS, null).map { getActivityNotificationKinds() }

    /** A system notification for each new direct message (Windows toast, macOS notification centre, freedesktop). */
    fun getMessageNotificationsEnabled(): Boolean = Prefs.getBoolean(KEY_MESSAGE_NOTIFICATIONS, true)
    fun setMessageNotificationsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_MESSAGE_NOTIFICATIONS, enabled)
    fun messageNotificationsFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_MESSAGE_NOTIFICATIONS, true)

    /** Whether a message notification shows what was written, or only who wrote. */
    fun getMessageNotificationPreview(): Boolean = Prefs.getBoolean(KEY_MESSAGE_NOTIFICATION_PREVIEW, true)
    fun setMessageNotificationPreview(enabled: Boolean) = Prefs.putBoolean(KEY_MESSAGE_NOTIFICATION_PREVIEW, enabled)
    fun messageNotificationPreviewFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_MESSAGE_NOTIFICATION_PREVIEW, true)

    fun getAnimatedArtistProfilesEnabled(): Boolean = Prefs.getBoolean(KEY_ANIMATED_ARTIST_PROFILES, true)
    fun setAnimatedArtistProfilesEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_ANIMATED_ARTIST_PROFILES, enabled)
    fun animatedArtistProfilesFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_ANIMATED_ARTIST_PROFILES, true)
    fun getAnimatedArtistProfilesFlow(): Flow<Boolean> = animatedArtistProfilesFlow()



    fun getLyricsFontSize(): Float = Prefs.getFloat(KEY_LYRICS_FONT_SIZE, 42f)
    fun setLyricsFontSize(size: Float) = Prefs.putFloat(KEY_LYRICS_FONT_SIZE, size)

    fun getLyricsFullScreenFontSize(): Float = Prefs.getFloat(KEY_LYRICS_FULLSCREEN_FONT_SIZE, 42f)
    fun setLyricsFullScreenFontSize(size: Float) = Prefs.putFloat(KEY_LYRICS_FULLSCREEN_FONT_SIZE, size)

    fun getLyricsSidebarFontSize(): Float =
        Prefs.getFloat(KEY_LYRICS_SIDEBAR_FONT_SIZE, 22f)
    fun setLyricsSidebarFontSize(size: Float) = Prefs.putFloat(KEY_LYRICS_SIDEBAR_FONT_SIZE, size)

    fun getLocalMediaEnabled(): Boolean = Prefs.getBoolean(KEY_LOCAL_MEDIA_ENABLED, false)
    fun setLocalMediaEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_LOCAL_MEDIA_ENABLED, enabled)
    fun getLocalMediaUris(): Set<String> = Prefs.getStringSet(KEY_LOCAL_MEDIA_URIS_SET, emptySet())
    fun addLocalMediaUri(uri: String) { val c = getLocalMediaUris().toMutableSet(); c.add(uri); Prefs.putStringSet(KEY_LOCAL_MEDIA_URIS_SET, c) }
    fun removeLocalMediaUri(uri: String) { val c = getLocalMediaUris().toMutableSet(); c.remove(uri); Prefs.putStringSet(KEY_LOCAL_MEDIA_URIS_SET, c) }
    fun getStartDestination(): StartDestination { val n = Prefs.getString(KEY_START_DESTINATION, StartDestination.HOME.name); return try { StartDestination.valueOf(n!!) } catch (_: Exception) { StartDestination.HOME } }
    fun setStartDestination(dest: StartDestination) = Prefs.putString(KEY_START_DESTINATION, dest.name)

    fun getInfoPanelHalf(): InfoPanelHalf {
        val name = Prefs.getString(KEY_INFO_PANEL_HALF, InfoPanelHalf.REMEMBER.name)
        return try { InfoPanelHalf.valueOf(name!!) } catch (_: Exception) { InfoPanelHalf.REMEMBER }
    }

    fun setInfoPanelHalf(half: InfoPanelHalf) = Prefs.putString(KEY_INFO_PANEL_HALF, half.name)

    /**
     * The last half picked by hand, for [InfoPanelHalf.REMEMBER].
     *
     * Deliberately not keyed on the track: someone who opened the panel for the lyrics wants the
     * lyrics on the next track too.
     */
    fun getInfoPanelLastLyrics(): Boolean = Prefs.getBoolean(KEY_INFO_PANEL_LAST_LYRICS, false)

    fun setInfoPanelLastLyrics(lyrics: Boolean) = Prefs.putBoolean(KEY_INFO_PANEL_LAST_LYRICS, lyrics)

    /** Resolves the setting and the remembered choice into the half to open on. */
    fun infoPanelOpensOnLyrics(): Boolean = when (getInfoPanelHalf()) {
        InfoPanelHalf.COMMENTS -> false
        InfoPanelHalf.LYRICS -> true
        InfoPanelHalf.REMEMBER -> getInfoPanelLastLyrics()
    }
    fun getDynamicTheme(): Boolean = Prefs.getBoolean(KEY_DYNAMIC_THEME, true)
    fun setDynamicTheme(enabled: Boolean) = Prefs.putBoolean(KEY_DYNAMIC_THEME, enabled)

    /** Also decides whether the fixed library tiles follow the palette. See [LIBRARY_TILES]. */
    fun dynamicThemeFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_DYNAMIC_THEME, true)

    // Persisted volume so the app reopens at the level used when it was closed.
    /**
     * The volume slider's position. Saved values from before the perceptual curve were amplitudes;
     * they are converted once, so an update does not change how loud anyone's music is.
     */
    fun getSavedVolume(): Float {
        val saved = Prefs.getFloat(KEY_PLAYER_VOLUME, 1f)
        if (Prefs.getBoolean(KEY_VOLUME_IS_PERCEPTUAL, false)) return saved
        val migrated = com.alananasss.kittytune.audio.VolumeCurve.amplitudeToSlider(saved)
        Prefs.putFloat(KEY_PLAYER_VOLUME, migrated)
        Prefs.putBoolean(KEY_VOLUME_IS_PERCEPTUAL, true)
        return migrated
    }
    fun saveVolume(value: Float) = Prefs.putFloat(KEY_PLAYER_VOLUME, value.coerceIn(0f, 1f))

    fun getVerticalVolumeSlider(): Boolean = Prefs.getBoolean(KEY_VERTICAL_VOLUME_SLIDER, false)
    fun setVerticalVolumeSlider(enabled: Boolean) = Prefs.putBoolean(KEY_VERTICAL_VOLUME_SLIDER, enabled)

    // Alternate app icon switcher (mirrors the Android activity-alias feature).
    fun getAppIconVariant(): String = Prefs.getString(KEY_APP_ICON_VARIANT, "default") ?: "default"
    fun setAppIconVariant(key: String) = Prefs.putString(KEY_APP_ICON_VARIANT, key)
    fun appIconVariantFlow(): Flow<String> =
        Prefs.stringFlow(KEY_APP_ICON_VARIANT, "default").map { it ?: "default" }.distinctUntilChanged()
    fun getThemeMode(): AppThemeMode { val n = Prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name); return try { AppThemeMode.valueOf(n!!) } catch (_: Exception) { AppThemeMode.SYSTEM } }
    fun setThemeMode(mode: AppThemeMode) = Prefs.putString(KEY_THEME_MODE, mode.name)
    fun getPureBlack(): Boolean = Prefs.getBoolean(KEY_PURE_BLACK, false)
    fun setPureBlack(enabled: Boolean) = Prefs.putBoolean(KEY_PURE_BLACK, enabled)
    fun getAutoplayEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOPLAY_STATION, true)
    fun setAutoplayEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTOPLAY_STATION, enabled)

    /** Similar songs are already in the queue before it runs out, instead of only once it has. */
    fun getAutoplayAheadEnabled(): Boolean = Prefs.getBoolean(KEY_AUTOPLAY_AHEAD, false)
    fun setAutoplayAheadEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_AUTOPLAY_AHEAD, enabled)

    /** Which songs of the saved queue autoplay put there. */
    fun getAutoplayAddedIds(): Set<Long> = Prefs.getString(KEY_AUTOPLAY_ADDED, null).orEmpty().split(",").mapNotNullTo(LinkedHashSet()) { it.toLongOrNull() }
    fun setAutoplayAddedIds(ids: Set<Long>) = Prefs.putString(KEY_AUTOPLAY_ADDED, ids.joinToString(","))
    fun getContinuousPlaybackEnabled(): Boolean = Prefs.getBoolean(KEY_CONTINUOUS_PLAYBACK, true)
    fun setContinuousPlaybackEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_CONTINUOUS_PLAYBACK, enabled)
    fun getListeningStatsEnabled(): Boolean = Prefs.getBoolean(KEY_LISTENING_STATS_ENABLED, true)
    fun setListeningStatsEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_LISTENING_STATS_ENABLED, enabled)

    // ─── Home Screen Cards Preferences ──────────────────────────────────────────

    fun getShowHomeListeningStats(): Boolean = Prefs.getBoolean(KEY_SHOW_HOME_LISTENING_STATS, true)
    fun setShowHomeListeningStats(enabled: Boolean) = Prefs.putBoolean(KEY_SHOW_HOME_LISTENING_STATS, enabled)
    fun showHomeListeningStatsFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_SHOW_HOME_LISTENING_STATS, true)
    fun getShowHomeListeningStatsFlow(): Flow<Boolean> = showHomeListeningStatsFlow()

    // On by default: the card was always on the home screen before it could be switched off, and hiding it in the
    // same update that added the switch read to people as the mix having disappeared (issue #66).
    fun getShowHomeYourMix(): Boolean = Prefs.getBoolean(KEY_SHOW_HOME_YOUR_MIX, false)
    fun setShowHomeYourMix(enabled: Boolean) = Prefs.putBoolean(KEY_SHOW_HOME_YOUR_MIX, enabled)
    fun showHomeYourMixFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_SHOW_HOME_YOUR_MIX, false)
    fun getShowHomeYourMixFlow(): Flow<Boolean> = showHomeYourMixFlow()

    private val myWaveMigrationLock = Any()

    private fun migrateMyWaveDefaultOff() = synchronized(myWaveMigrationLock) {
        if (Prefs.getBoolean(KEY_HOME_MY_WAVE_FORCE_DISABLED, false)) return@synchronized
        Prefs.replaceEntries(
            emptyList(),
            mapOf(
                KEY_SHOW_HOME_MY_WAVE to JsonPrimitive(false),
                KEY_HOME_MY_WAVE_FORCE_DISABLED to JsonPrimitive(true),
            ),
        )
    }

    // Off by default; resets legacy enabled values once on upgrade while leaving the toggle usable in Settings.
    fun getShowHomeMyWave(): Boolean {
        migrateMyWaveDefaultOff()
        return Prefs.getBoolean(KEY_SHOW_HOME_MY_WAVE, false)
    }

    fun setShowHomeMyWave(enabled: Boolean) {
        synchronized(myWaveMigrationLock) {
            Prefs.replaceEntries(
                emptyList(),
                mapOf(
                    KEY_HOME_MY_WAVE_FORCE_DISABLED to JsonPrimitive(true),
                    KEY_SHOW_HOME_MY_WAVE to JsonPrimitive(enabled),
                ),
            )
        }
    }

    fun showHomeMyWaveFlow(): Flow<Boolean> {
        migrateMyWaveDefaultOff()
        return Prefs.flow.map { getShowHomeMyWave() }.distinctUntilChanged()
    }
    fun getShowHomeMyWaveFlow(): Flow<Boolean> = showHomeMyWaveFlow()

    private val chartsMigrationLock = Any()

    private fun migrateChartsDefaultOff() = synchronized(chartsMigrationLock) {
        if (Prefs.getBoolean(KEY_HOME_CHARTS_FORCE_DISABLED, false)) return@synchronized
        Prefs.replaceEntries(
            emptyList(),
            mapOf(
                KEY_SHOW_HOME_CHARTS to JsonPrimitive(false),
                KEY_HOME_CHARTS_FORCE_DISABLED to JsonPrimitive(true),
            ),
        )
    }

    // Off by default; resets legacy enabled values once on upgrade while leaving the toggle usable in Settings.
    fun getShowHomeCharts(): Boolean {
        migrateChartsDefaultOff()
        return Prefs.getBoolean(KEY_SHOW_HOME_CHARTS, false)
    }

    fun setShowHomeCharts(enabled: Boolean) {
        synchronized(chartsMigrationLock) {
            Prefs.replaceEntries(
                emptyList(),
                mapOf(
                    KEY_HOME_CHARTS_FORCE_DISABLED to JsonPrimitive(true),
                    KEY_SHOW_HOME_CHARTS to JsonPrimitive(enabled),
                ),
            )
        }
    }

    fun showHomeChartsFlow(): Flow<Boolean> {
        migrateChartsDefaultOff()
        return Prefs.flow.map { getShowHomeCharts() }.distinctUntilChanged()
    }
    fun getShowHomeChartsFlow(): Flow<Boolean> = showHomeChartsFlow()

    fun getHomeHeroConfig(): HomeHeroConfig = HomeHeroConfig(
        style = HomeHeroStyle.fromName(Prefs.getString(KEY_HOME_HERO_STYLE, null)),
        avatarShape = HomeHeroShape.fromName(Prefs.getString(KEY_HOME_HERO_AVATAR_SHAPE, null)),
        accent = HomeHeroAccent.fromName(Prefs.getString(KEY_HOME_HERO_ACCENT, null)),
        shortcutStyle = HomeHeroShortcutStyle.fromName(
            Prefs.getString(KEY_HOME_HERO_SHORTCUT_STYLE, null),
            HomeHeroConfig.DEFAULT.shortcutStyle,
        ),
        showAvatar = Prefs.getBoolean(KEY_HOME_HERO_SHOW_AVATAR, true),
        showDate = Prefs.getBoolean(KEY_HOME_HERO_SHOW_DATE, true),
        showClock = Prefs.getBoolean(KEY_HOME_HERO_SHOW_CLOCK, false),
        showGreeting = Prefs.getBoolean(KEY_HOME_HERO_SHOW_GREETING, true),
        showWeekStrip = Prefs.getBoolean(KEY_HOME_HERO_SHOW_WEEK_STRIP, true),
        showOrnament = Prefs.getBoolean(KEY_HOME_HERO_SHOW_ORNAMENT, true),
        customGreeting = Prefs.getString(KEY_HOME_HERO_CUSTOM_GREETING, "").orEmpty()
            .take(HomeHeroConfig.MAX_CUSTOM_GREETING_LENGTH),
    )

    fun setHomeHeroConfig(config: HomeHeroConfig) {
        val sanitizedGreeting = config.customGreeting.replace('\n', ' ').trim()
            .take(HomeHeroConfig.MAX_CUSTOM_GREETING_LENGTH)
        Prefs.replaceEntries(
            emptyList(),
            mapOf(
                KEY_HOME_HERO_STYLE to JsonPrimitive(config.style.name),
                KEY_HOME_HERO_AVATAR_SHAPE to JsonPrimitive(config.avatarShape.name),
                KEY_HOME_HERO_ACCENT to JsonPrimitive(config.accent.name),
                KEY_HOME_HERO_SHORTCUT_STYLE to JsonPrimitive(config.shortcutStyle.name),
                KEY_HOME_HERO_SHOW_AVATAR to JsonPrimitive(config.showAvatar),
                KEY_HOME_HERO_SHOW_DATE to JsonPrimitive(config.showDate),
                KEY_HOME_HERO_SHOW_CLOCK to JsonPrimitive(config.showClock),
                KEY_HOME_HERO_SHOW_GREETING to JsonPrimitive(config.showGreeting),
                KEY_HOME_HERO_SHOW_WEEK_STRIP to JsonPrimitive(config.showWeekStrip),
                KEY_HOME_HERO_SHOW_ORNAMENT to JsonPrimitive(config.showOrnament),
                KEY_HOME_HERO_CUSTOM_GREETING to JsonPrimitive(sanitizedGreeting),
            ),
        )
    }

    fun homeHeroConfigFlow(): Flow<HomeHeroConfig> =
        Prefs.flow.map { getHomeHeroConfig() }.distinctUntilChanged()
    fun getHomeHeroConfigFlow(): Flow<HomeHeroConfig> = homeHeroConfigFlow()

    fun getHomeLayoutConfig(): HomeLayoutConfig = HomeLayoutConfig(
        order = HomeLayoutResolver.decodeStringList(Prefs.getString(KEY_HOME_LAYOUT_ORDER, null)),
        hidden = HomeLayoutResolver.decodeStringList(Prefs.getString(KEY_HOME_LAYOUT_HIDDEN, null)).toSet(),
        knownLabels = HomeLayoutResolver.decodeStringMap(Prefs.getString(KEY_HOME_LAYOUT_LABELS, null)),
        showSubtitles = Prefs.getBoolean(KEY_HOME_LAYOUT_SHOW_SUBTITLES, true),
        showSectionBadges = Prefs.getBoolean(KEY_HOME_LAYOUT_SHOW_BADGES, true),
        density = HomeFeedDensity.fromName(Prefs.getString(KEY_HOME_LAYOUT_DENSITY, null)),
        newSectionsPlacement = HomeNewSectionsPlacement.fromName(Prefs.getString(KEY_HOME_LAYOUT_NEW_PLACEMENT, null)),
        showSoundCloudShelves = Prefs.getBoolean(KEY_HOME_LAYOUT_SHOW_SC_SHELVES, true),
    )

    fun setHomeLayoutConfig(config: HomeLayoutConfig) {
        Prefs.replaceEntries(
            emptyList(),
            mapOf(
                KEY_HOME_LAYOUT_ORDER to JsonPrimitive(HomeLayoutResolver.encodeStringList(config.order.distinct())),
                KEY_HOME_LAYOUT_HIDDEN to JsonPrimitive(HomeLayoutResolver.encodeStringList(config.hidden)),
                KEY_HOME_LAYOUT_LABELS to JsonPrimitive(HomeLayoutResolver.encodeStringMap(config.knownLabels)),
                KEY_HOME_LAYOUT_SHOW_SUBTITLES to JsonPrimitive(config.showSubtitles),
                KEY_HOME_LAYOUT_SHOW_BADGES to JsonPrimitive(config.showSectionBadges),
                KEY_HOME_LAYOUT_DENSITY to JsonPrimitive(config.density.name),
                KEY_HOME_LAYOUT_NEW_PLACEMENT to JsonPrimitive(config.newSectionsPlacement.name),
                KEY_HOME_LAYOUT_SHOW_SC_SHELVES to JsonPrimitive(config.showSoundCloudShelves),
            ),
        )
    }

    fun homeLayoutConfigFlow(): Flow<HomeLayoutConfig> =
        Prefs.flow.map { getHomeLayoutConfig() }.distinctUntilChanged()
    fun getHomeLayoutConfigFlow(): Flow<HomeLayoutConfig> = homeLayoutConfigFlow()

    fun resetHomeCustomization() {
        setHomeHeroConfig(HomeHeroConfig.DEFAULT)
        setHomeLayoutConfig(HomeLayoutConfig.DEFAULT)
        setShowHomeMyWave(HomeBuiltInSection.MY_WAVE.defaultVisible)
        setShowHomeCharts(HomeBuiltInSection.CHARTS.defaultVisible)
        setShowHomeListeningStats(HomeBuiltInSection.LISTENING_STATS.defaultVisible)
        setShowHomeYourMix(HomeBuiltInSection.YOUR_MIX.defaultVisible)
    }
    fun getAudioQuality(): String = Prefs.getString(KEY_AUDIO_QUALITY, "HIGH") ?: "HIGH"
    fun setAudioQuality(quality: String) = Prefs.putString(KEY_AUDIO_QUALITY, quality)
    fun getPersistentQueueEnabled(): Boolean = Prefs.getBoolean(KEY_PERSISTENT_QUEUE, true)
    fun setPersistentQueueEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_PERSISTENT_QUEUE, enabled)
    fun getQueuePreserveUpcomingOnJump(): Boolean = Prefs.getBoolean(KEY_QUEUE_PRESERVE_UPCOMING_ON_JUMP, true)
    fun setQueuePreserveUpcomingOnJump(enabled: Boolean) = Prefs.putBoolean(KEY_QUEUE_PRESERVE_UPCOMING_ON_JUMP, enabled)
    fun getQueueAutoArchiveEnabled(): Boolean = Prefs.getBoolean(KEY_QUEUE_AUTO_ARCHIVE, false)
    fun setQueueAutoArchiveEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_QUEUE_AUTO_ARCHIVE, enabled)

    fun getKeepPlayedTracksVisible(): Boolean = Prefs.getBoolean(KEY_KEEP_PLAYED_TRACKS_VISIBLE, false)
    fun setKeepPlayedTracksVisible(enabled: Boolean) = Prefs.putBoolean(KEY_KEEP_PLAYED_TRACKS_VISIBLE, enabled)
    fun keepPlayedTracksVisibleFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_KEEP_PLAYED_TRACKS_VISIBLE, false)
    fun getMixDislikedTrackIds(): Set<Long> {
        val json = Prefs.getString(KEY_MIX_DISLIKED_TRACK_IDS, null) ?: return emptySet()
        return try {
            gson.fromJson(json, object : com.google.gson.reflect.TypeToken<Set<Long>>() {}.type) ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
    }
    fun addMixDislikedTrack(trackId: Long) {
        val current = getMixDislikedTrackIds().toMutableSet()
        current.add(trackId)
        Prefs.putString(KEY_MIX_DISLIKED_TRACK_IDS, gson.toJson(current))
    }
    fun removeMixDislikedTrack(trackId: Long) {
        val current = getMixDislikedTrackIds().toMutableSet()
        current.remove(trackId)
        Prefs.putString(KEY_MIX_DISLIKED_TRACK_IDS, gson.toJson(current))
    }
    fun isMixTrackDisliked(trackId: Long): Boolean = getMixDislikedTrackIds().contains(trackId)
    fun getMixPrioritizeTrusted(): Boolean = Prefs.getBoolean(KEY_MIX_PRIORITIZE_TRUSTED, true)
    fun setMixPrioritizeTrusted(enabled: Boolean) = Prefs.putBoolean(KEY_MIX_PRIORITIZE_TRUSTED, enabled)

    fun getMiniPlayerEnabled(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_ENABLED, false)
    fun setMiniPlayerEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_ENABLED, enabled)
    fun miniPlayerEnabledFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_ENABLED, false)

    fun getMiniPlayerX(): Int? = Prefs.getInt(KEY_MINI_PLAYER_X, -1).takeIf { it >= 0 }
    fun getMiniPlayerY(): Int? = Prefs.getInt(KEY_MINI_PLAYER_Y, -1).takeIf { it >= 0 }
    fun getMiniPlayerWidth(): Int = Prefs.getInt(KEY_MINI_PLAYER_WIDTH, 560).coerceIn(MINI_PLAYER_MIN_WIDTH, MINI_PLAYER_MAX_WIDTH)
    fun getMiniPlayerHeight(): Int = Prefs.getInt(KEY_MINI_PLAYER_HEIGHT, 82).coerceIn(MINI_PLAYER_MIN_HEIGHT, MINI_PLAYER_MAX_HEIGHT)

    fun setMiniPlayerBounds(x: Int, y: Int, width: Int, height: Int) {
        Prefs.putInt(KEY_MINI_PLAYER_X, x)
        Prefs.putInt(KEY_MINI_PLAYER_Y, y)
        Prefs.putInt(KEY_MINI_PLAYER_WIDTH, width.coerceIn(MINI_PLAYER_MIN_WIDTH, MINI_PLAYER_MAX_WIDTH))
        Prefs.putInt(KEY_MINI_PLAYER_HEIGHT, height.coerceIn(MINI_PLAYER_MIN_HEIGHT, MINI_PLAYER_MAX_HEIGHT))
    }

    fun setMiniPlayerBounds(x: Int, y: Int, width: Int) {
        setMiniPlayerBounds(x, y, width, getMiniPlayerHeight())
    }

    fun getMiniPlayerShowCover(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_SHOW_COVER, true)
    fun setMiniPlayerShowCover(show: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_SHOW_COVER, show)
    fun miniPlayerShowCoverFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_SHOW_COVER, true)

    fun getMiniPlayerShowPlaybackControls(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_SHOW_PLAYBACK_CONTROLS, true)
    fun setMiniPlayerShowPlaybackControls(show: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_SHOW_PLAYBACK_CONTROLS, show)
    fun miniPlayerShowPlaybackControlsFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_SHOW_PLAYBACK_CONTROLS, true)

    fun getMiniPlayerShowAdditionalControls(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_SHOW_ADDITIONAL_CONTROLS, true)
    fun setMiniPlayerShowAdditionalControls(show: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_SHOW_ADDITIONAL_CONTROLS, show)
    fun miniPlayerShowAdditionalControlsFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_SHOW_ADDITIONAL_CONTROLS, true)

    fun getMiniPlayerControlsOnHover(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_CONTROLS_ON_HOVER, true)
    fun setMiniPlayerControlsOnHover(onHover: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_CONTROLS_ON_HOVER, onHover)
    fun miniPlayerControlsOnHoverFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_CONTROLS_ON_HOVER, true)

    fun getMiniPlayerHoverEffect(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_HOVER_EFFECT, true)
    fun setMiniPlayerHoverEffect(enabled: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_HOVER_EFFECT, enabled)
    fun miniPlayerHoverEffectFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_HOVER_EFFECT, true)

    fun getMiniPlayerHoverIllumination(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_HOVER_ILLUMINATION, true)
    fun setMiniPlayerHoverIllumination(enabled: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_HOVER_ILLUMINATION, enabled)
    fun miniPlayerHoverIlluminationFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_HOVER_ILLUMINATION, true)

    fun getMiniPlayerCoverAsBackground(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_COVER_AS_BACKGROUND, false)
    fun setMiniPlayerCoverAsBackground(show: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_COVER_AS_BACKGROUND, show)

    fun getMiniPlayerProgressFill(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_PROGRESS_FILL, false)
    fun setMiniPlayerProgressFill(show: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_PROGRESS_FILL, show)

    fun getMiniPlayerShowProgress(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_SHOW_PROGRESS, true)
    fun setMiniPlayerShowProgress(show: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_SHOW_PROGRESS, show)
    fun miniPlayerShowProgressFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_SHOW_PROGRESS, true)

    fun getMiniPlayerBlankWhenIdle(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_BLANK_WHEN_IDLE, false)
    fun setMiniPlayerBlankWhenIdle(enabled: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_BLANK_WHEN_IDLE, enabled)
    fun miniPlayerBlankWhenIdleFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_BLANK_WHEN_IDLE, false)

    /** Keep the mini player up, above everything, while the app is full screen (the full player, a clip). Off by default. */
    fun getMiniPlayerOverFullScreen(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_OVER_FULL_SCREEN, false)
    fun setMiniPlayerOverFullScreen(enabled: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_OVER_FULL_SCREEN, enabled)

    fun getMiniPlayerContentMode(): MiniPlayerContentMode {
        val name = Prefs.getString(KEY_MINI_PLAYER_CONTENT_MODE, MiniPlayerContentMode.AUTO.name)
        return try {
            MiniPlayerContentMode.valueOf(name ?: MiniPlayerContentMode.AUTO.name)
        } catch (_: Exception) {
            MiniPlayerContentMode.AUTO
        }
    }
    fun setMiniPlayerContentMode(mode: MiniPlayerContentMode) = Prefs.putString(KEY_MINI_PLAYER_CONTENT_MODE, mode.name)
    fun miniPlayerContentModeFlow(): Flow<MiniPlayerContentMode> = Prefs.flow.map { getMiniPlayerContentMode() }

    fun getMiniPlayerTextAlign(): MiniPlayerTextAlign =
        MiniPlayerTextAlign.entries.firstOrNull { it.name == Prefs.getString(KEY_MINI_PLAYER_TEXT_ALIGN, null) }
            ?: MiniPlayerTextAlign.START
    fun setMiniPlayerTextAlign(align: MiniPlayerTextAlign) = Prefs.putString(KEY_MINI_PLAYER_TEXT_ALIGN, align.name)
    fun miniPlayerTextAlignFlow(): Flow<MiniPlayerTextAlign> = Prefs.flow.map { getMiniPlayerTextAlign() }

    fun getMiniPlayerControlsSide(): MiniPlayerControlsSide =
        MiniPlayerControlsSide.entries.firstOrNull { it.name == Prefs.getString(KEY_MINI_PLAYER_CONTROLS_SIDE, null) }
            ?: MiniPlayerControlsSide.END
    fun setMiniPlayerControlsSide(side: MiniPlayerControlsSide) = Prefs.putString(KEY_MINI_PLAYER_CONTROLS_SIDE, side.name)
    fun miniPlayerControlsSideFlow(): Flow<MiniPlayerControlsSide> = Prefs.flow.map { getMiniPlayerControlsSide() }

    /** Smooth karaoke fill animation on the mini player's lyrics, matching the other lyrics views. */
    fun getMiniPlayerLyricsFill(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_LYRICS_FILL, true)
    fun setMiniPlayerLyricsFill(enabled: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_LYRICS_FILL, enabled)
    fun miniPlayerLyricsFillFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_LYRICS_FILL, true)

    fun getMiniPlayerStyle(): MiniPlayerStyle {
        val name = Prefs.getString(KEY_MINI_PLAYER_STYLE, MiniPlayerStyle.STANDARD.name)
        return try {
            MiniPlayerStyle.valueOf(name ?: MiniPlayerStyle.STANDARD.name)
        } catch (_: Exception) {
            MiniPlayerStyle.STANDARD
        }
    }
    fun setMiniPlayerStyle(style: MiniPlayerStyle) = Prefs.putString(KEY_MINI_PLAYER_STYLE, style.name)
    fun miniPlayerStyleFlow(): Flow<MiniPlayerStyle> = Prefs.flow.map { getMiniPlayerStyle() }

    fun getMiniPlayerTransparentBg(): Boolean = Prefs.getBoolean(KEY_MINI_PLAYER_TRANSPARENT_BG, false)
    fun setMiniPlayerTransparentBg(transparent: Boolean) = Prefs.putBoolean(KEY_MINI_PLAYER_TRANSPARENT_BG, transparent)
    fun miniPlayerTransparentBgFlow() = Prefs.booleanFlow(KEY_MINI_PLAYER_TRANSPARENT_BG, false)

    fun getMiniPlayerElongatedX(): Int? = Prefs.getInt(KEY_MINI_PLAYER_ELONGATED_X, -1).takeIf { it >= 0 }
    fun getMiniPlayerElongatedY(): Int? = Prefs.getInt(KEY_MINI_PLAYER_ELONGATED_Y, -1).takeIf { it >= 0 }
    fun getMiniPlayerElongatedWidth(): Int = Prefs.getInt(KEY_MINI_PLAYER_ELONGATED_WIDTH, MINI_PLAYER_ELONGATED_DEFAULT_WIDTH).coerceIn(MINI_PLAYER_ELONGATED_MIN_WIDTH, MINI_PLAYER_ELONGATED_MAX_WIDTH)
    fun getMiniPlayerElongatedHeight(): Int = Prefs.getInt(KEY_MINI_PLAYER_ELONGATED_HEIGHT, MINI_PLAYER_ELONGATED_DEFAULT_HEIGHT).coerceIn(MINI_PLAYER_ELONGATED_MIN_HEIGHT, MINI_PLAYER_ELONGATED_MAX_HEIGHT)

    fun setMiniPlayerElongatedBounds(x: Int, y: Int, width: Int, height: Int) {
        Prefs.putInt(KEY_MINI_PLAYER_ELONGATED_X, x)
        Prefs.putInt(KEY_MINI_PLAYER_ELONGATED_Y, y)
        Prefs.putInt(KEY_MINI_PLAYER_ELONGATED_WIDTH, width.coerceIn(MINI_PLAYER_ELONGATED_MIN_WIDTH, MINI_PLAYER_ELONGATED_MAX_WIDTH))
        Prefs.putInt(KEY_MINI_PLAYER_ELONGATED_HEIGHT, height.coerceIn(MINI_PLAYER_ELONGATED_MIN_HEIGHT, MINI_PLAYER_ELONGATED_MAX_HEIGHT))
    }

        fun getFullPlayerBgStyle(): FullPlayerBgStyle {
        val name = Prefs.getString(KEY_FULL_PLAYER_BG_STYLE, FullPlayerBgStyle.APPLE_MUSIC.name)
        // "ORBS" is what this style was called when it drew radial lights instead of the sleeve. Anyone who
        // ever opened the setting has it written down, and dropping them to the default would look like the
        // preference had been forgotten rather than renamed.
        if (name == LEGACY_ORBS_STYLE) return FullPlayerBgStyle.APPLE_MUSIC
        return try {
            FullPlayerBgStyle.valueOf(name ?: FullPlayerBgStyle.APPLE_MUSIC.name)
        } catch (_: Exception) {
            FullPlayerBgStyle.APPLE_MUSIC
        }
    }
    fun setFullPlayerBgStyle(style: FullPlayerBgStyle) = Prefs.putString(KEY_FULL_PLAYER_BG_STYLE, style.name)

    fun getFullPlayerLayout(): FullPlayerLayout =
        FullPlayerLayout.entries.firstOrNull { it.name == Prefs.getString(KEY_FULL_PLAYER_LAYOUT, null) }
            ?: FullPlayerLayout.LYRICS_RIGHT
    fun setFullPlayerLayout(layout: FullPlayerLayout) = Prefs.putString(KEY_FULL_PLAYER_LAYOUT, layout.name)

    fun getFullPlayerTheme(): FullPlayerTheme =
        FullPlayerTheme.entries.firstOrNull { it.name == Prefs.getString(KEY_FULL_PLAYER_THEME, null) }
            ?: FullPlayerTheme.APPLE_MUSIC
    fun setFullPlayerTheme(theme: FullPlayerTheme) = Prefs.putString(KEY_FULL_PLAYER_THEME, theme.name)

    fun getFullPlayerTransitionEnabled(): Boolean = Prefs.getBoolean(KEY_FULL_PLAYER_TRANSITION_ENABLED, true)
    fun setFullPlayerTransitionEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_FULL_PLAYER_TRANSITION_ENABLED, enabled)

    fun getFullPlayerAdaptiveTransitionColor(): Boolean = Prefs.getBoolean(KEY_FULL_PLAYER_ADAPTIVE_TRANSITION_COLOR, false)
    fun setFullPlayerAdaptiveTransitionColor(enabled: Boolean) = Prefs.putBoolean(KEY_FULL_PLAYER_ADAPTIVE_TRANSITION_COLOR, enabled)

    fun getFullPlayerTransitionColor(): FullPlayerTransitionColor =
        FullPlayerTransitionColor.entries.firstOrNull { it.name == Prefs.getString(KEY_FULL_PLAYER_TRANSITION_COLOR, null) }
            ?: FullPlayerTransitionColor.COVER
    fun setFullPlayerTransitionColor(color: FullPlayerTransitionColor) = Prefs.putString(KEY_FULL_PLAYER_TRANSITION_COLOR, color.name)

    fun getFullPlayerInfoAlign(): FullPlayerInfoAlign =
        FullPlayerInfoAlign.entries.firstOrNull { it.name == Prefs.getString(KEY_FULL_PLAYER_INFO_ALIGN, null) }
            ?: FullPlayerInfoAlign.START
    fun setFullPlayerInfoAlign(align: FullPlayerInfoAlign) = Prefs.putString(KEY_FULL_PLAYER_INFO_ALIGN, align.name)

    fun getFullPlayerHeartSide(): FullPlayerHeartSide =
        FullPlayerHeartSide.entries.firstOrNull { it.name == Prefs.getString(KEY_FULL_PLAYER_HEART_SIDE, null) }
            ?: FullPlayerHeartSide.END
    fun setFullPlayerHeartSide(side: FullPlayerHeartSide) = Prefs.putString(KEY_FULL_PLAYER_HEART_SIDE, side.name)

    fun getFullPlayerCoverScale(): Float = Prefs.getFloat(KEY_FULL_PLAYER_COVER_SCALE, 1.0f).coerceIn(0.9f, 2.0f)
    fun setFullPlayerCoverScale(scale: Float) = Prefs.putFloat(KEY_FULL_PLAYER_COVER_SCALE, scale.coerceIn(0.9f, 2.0f))

    fun getFullPlayerCoverFeather(): Boolean = Prefs.getBoolean(KEY_FULL_PLAYER_COVER_FEATHER, false)
    fun setFullPlayerCoverFeather(enabled: Boolean) = Prefs.putBoolean(KEY_FULL_PLAYER_COVER_FEATHER, enabled)

    /** 0..1, how far the soft edge reaches into the cover. */
    fun getFullPlayerCoverFeatherAmount(): Float = Prefs.getFloat(KEY_FULL_PLAYER_COVER_FEATHER_AMOUNT, 0.6f).coerceIn(0f, 1f)
    fun setFullPlayerCoverFeatherAmount(amount: Float) = Prefs.putFloat(KEY_FULL_PLAYER_COVER_FEATHER_AMOUNT, amount.coerceIn(0f, 1f))

    fun getFullPlayerLyricsAlign(): LyricsAlignment {
        val name = Prefs.getString(KEY_FULL_PLAYER_LYRICS_ALIGN, LyricsAlignment.LEFT.name)
        return try {
            LyricsAlignment.valueOf(name ?: LyricsAlignment.LEFT.name)
        } catch (_: Exception) {
            LyricsAlignment.LEFT
        }
    }
    fun setFullPlayerLyricsAlign(align: LyricsAlignment) = Prefs.putString(KEY_FULL_PLAYER_LYRICS_ALIGN, align.name)

    fun getFullPlayerScreensaverEnabled(): Boolean = Prefs.getBoolean(KEY_FULL_PLAYER_SCREENSAVER_ENABLED, false)
    fun setFullPlayerScreensaverEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_FULL_PLAYER_SCREENSAVER_ENABLED, enabled)

    fun getFullPlayerScreensaverTimeout(): Int = Prefs.getInt(KEY_FULL_PLAYER_SCREENSAVER_TIMEOUT, 60)
    fun setFullPlayerScreensaverTimeout(seconds: Int) = Prefs.putInt(KEY_FULL_PLAYER_SCREENSAVER_TIMEOUT, seconds)

    fun getSavePositionEnabled(): Boolean = Prefs.getBoolean(KEY_SAVE_POSITION, true)
    fun setSavePositionEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_SAVE_POSITION, enabled)

    fun getRightPanelWidth(): Float = Prefs.getFloat("right_panel_width", RIGHT_PANEL_DEFAULT_WIDTH).coerceIn(RIGHT_PANEL_MIN_WIDTH, RIGHT_PANEL_MAX_WIDTH)
    fun setRightPanelWidth(width: Float) = Prefs.putFloat("right_panel_width", width.coerceIn(RIGHT_PANEL_MIN_WIDTH, RIGHT_PANEL_MAX_WIDTH))

    fun getRightPanelOpen(): Boolean = Prefs.getBoolean(KEY_RIGHT_PANEL_OPEN, true)
    fun setRightPanelOpen(open: Boolean) = Prefs.putBoolean(KEY_RIGHT_PANEL_OPEN, open)

    fun getKeyColor(): Int = Prefs.getInt(KEY_KEY_COLOR, 0xFF1565C0.toInt())
    /** A key colour replaces whatever ready-made palette or hand-set colours were on. */
    fun setKeyColor(color: Int) {
        clearPalette()
        Prefs.putInt(KEY_KEY_COLOR, color)
    }

    private fun clearPalette() {
        for (key in listOf(KEY_THEME_PALETTE, KEY_THEME_COLORS_DARK, KEY_THEME_COLORS_LIGHT)) {
            if (Prefs.contains(key)) Prefs.remove(key)
        }
    }

    /** The id of the ready-made palette in use, or null when the colours come from the key colour. */
    fun getThemePalette(): String? = Prefs.getString(KEY_THEME_PALETTE, null)?.takeIf { it.isNotBlank() }

    /** Also stores [seed], so a version or an app that does not know the palette still lands close to it. */
    fun setThemePalette(id: String, seed: Int) {
        setKeyColor(seed)
        setColorStyle("TonalSpot")
        Prefs.putString(KEY_THEME_PALETTE, id)
    }

    /** The colours set one by one, as `ThemeColors.encode` writes them; each brightness has its own. */
    fun getThemeColors(isDark: Boolean): String =
        Prefs.getString(if (isDark) KEY_THEME_COLORS_DARK else KEY_THEME_COLORS_LIGHT, null).orEmpty()
    fun setThemeColors(isDark: Boolean, encoded: String) =
        Prefs.putString(if (isDark) KEY_THEME_COLORS_DARK else KEY_THEME_COLORS_LIGHT, encoded.ifBlank { null })

    /** Roundness of the main window's panels and the gap between them, in dp. */
    fun getPanelCorners(): Int = Prefs.getInt(KEY_PANEL_CORNERS, 12).coerceIn(0, 32)
    fun setPanelCorners(value: Int) = Prefs.putInt(KEY_PANEL_CORNERS, value)
    /** Never zero: the gap is also what is dragged to resize the panels. */
    fun getPanelGap(): Int = Prefs.getInt(KEY_PANEL_GAP, 8).coerceIn(4, 20)
    fun setPanelGap(value: Int) = Prefs.putInt(KEY_PANEL_GAP, value)

    /** The wallpaper's file name inside the app's wallpapers folder, or null for none. */
    fun getWallpaperFile(): String? = Prefs.getString(KEY_WALLPAPER_FILE, null)?.takeIf { it.isNotBlank() }
    fun setWallpaperFile(name: String?) = Prefs.putString(KEY_WALLPAPER_FILE, name)

    /** All three in percent. */
    fun getWallpaperBlur(): Int = Prefs.getInt(KEY_WALLPAPER_BLUR, 15).coerceIn(0, 100)
    fun setWallpaperBlur(value: Int) = Prefs.putInt(KEY_WALLPAPER_BLUR, value)
    fun getWallpaperDim(): Int = Prefs.getInt(KEY_WALLPAPER_DIM, 25).coerceIn(0, 90)
    fun setWallpaperDim(value: Int) = Prefs.putInt(KEY_WALLPAPER_DIM, value)
    fun getWallpaperPanels(): Int = Prefs.getInt(KEY_WALLPAPER_PANELS, 70).coerceIn(20, 100)
    fun setWallpaperPanels(value: Int) = Prefs.putInt(KEY_WALLPAPER_PANELS, value)

    fun getColorStyle(): String {
        val style = Prefs.getString(KEY_COLOR_STYLE, "TonalSpot") ?: "TonalSpot"
        val isWindowsOS = System.getProperty("os.name").lowercase().contains("win")
        if (!isWindowsOS && style.contains("windows", ignoreCase = true)) {
            return "Vibrant"
        }
        return style
    }
    /** Only means something for generated colours, so it lets go of a ready-made palette. */
    fun setColorStyle(style: String) {
        if (Prefs.contains(KEY_THEME_PALETTE)) Prefs.remove(KEY_THEME_PALETTE)
        Prefs.putString(KEY_COLOR_STYLE, style)
    }

    fun getColorSpec(): String = Prefs.getString(KEY_COLOR_SPEC, "SPEC_2025") ?: "SPEC_2025"
    fun setColorSpec(spec: String) = Prefs.putString(KEY_COLOR_SPEC, spec)

    fun getSleepTimerFadeEnabled(): Boolean = Prefs.getBoolean(KEY_SLEEP_TIMER_FADE_ENABLED, false)
    fun setSleepTimerFadeEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_SLEEP_TIMER_FADE_ENABLED, enabled)

    fun getSleepTimerFadeDuration(): Int = Prefs.getInt(KEY_SLEEP_TIMER_FADE_DURATION, SLEEP_TIMER_FADE_DURATION_DEFAULT)
    fun setSleepTimerFadeDuration(seconds: Int) =
        Prefs.putInt(KEY_SLEEP_TIMER_FADE_DURATION, seconds.coerceIn(SLEEP_TIMER_FADE_DURATION_MIN, SLEEP_TIMER_FADE_DURATION_MAX))

    fun getBottomMenuStyle(): String = Prefs.getString(KEY_BOTTOM_MENU_STYLE, "modern") ?: "modern"
    fun setBottomMenuStyle(style: String) = Prefs.putString(KEY_BOTTOM_MENU_STYLE, style)
    fun bottomMenuStyleFlow(): Flow<String> = Prefs.stringFlow(KEY_BOTTOM_MENU_STYLE, "modern").map { it ?: "modern" }

    fun getBottomMenuItems(): List<String> {
        val csv = Prefs.getString(KEY_BOTTOM_MENU_ITEMS, "home,search,genres,library") ?: "home,search,genres,library"
        return csv.split(",").filter { it.isNotBlank() }
    }
    fun setBottomMenuItems(items: List<String>) = Prefs.putString(KEY_BOTTOM_MENU_ITEMS, items.joinToString(","))
    fun bottomMenuItemsFlow(): Flow<List<String>> =
        Prefs.stringFlow(KEY_BOTTOM_MENU_ITEMS, "home,search,genres,library").map { csv ->
            (csv ?: "home,search,genres,library").split(",").filter { it.isNotBlank() }
        }

    fun getBottomMenuFab(): String = Prefs.getString(KEY_BOTTOM_MENU_FAB, "settings") ?: "settings"
    fun setBottomMenuFab(fab: String) = Prefs.putString(KEY_BOTTOM_MENU_FAB, fab)
    fun bottomMenuFabFlow(): Flow<String> = Prefs.stringFlow(KEY_BOTTOM_MENU_FAB, "settings").map { it ?: "settings" }

    fun getBottomMenuBlurEnabled(): Boolean = Prefs.getBoolean(KEY_BOTTOM_MENU_BLUR, true)
    fun setBottomMenuBlurEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_BOTTOM_MENU_BLUR, enabled)
    fun bottomMenuBlurFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_BOTTOM_MENU_BLUR, true)

    fun getStopOnTaskClear(): Boolean = Prefs.getBoolean(KEY_STOP_ON_TASK_CLEAR, true)
    fun setStopOnTaskClear(enabled: Boolean) = Prefs.putBoolean(KEY_STOP_ON_TASK_CLEAR, enabled)

    internal fun getBackgroundPlaybackShortcuts() = Prefs.getBoolean(KEY_BACKGROUND_PLAYBACK_SHORTCUTS, true)
    internal fun setBackgroundPlaybackShortcuts(enabled: Boolean) = Prefs.putBoolean(KEY_BACKGROUND_PLAYBACK_SHORTCUTS, enabled)
    internal fun backgroundPlaybackShortcutsFlow() = Prefs.booleanFlow(KEY_BACKGROUND_PLAYBACK_SHORTCUTS, true)
    fun stopOnTaskClearFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_STOP_ON_TASK_CLEAR, true)

    fun getLyricsAppleEffectEnabled(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}apple_effect", true)

    fun setLyricsAppleEffectEnabled(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}apple_effect", enabled)

    fun setLyricsAppleEffectEnabled(enabled: Boolean) =
        setLyricsAppleEffectEnabled(LyricsSurfaceMode.CENTRAL, enabled)

    fun getLyricsUiStyle(): LyricsUiStyle = LyricsUiStyle.ENHANCED
    fun setLyricsUiStyle(style: LyricsUiStyle) {
        Prefs.putString(KEY_LYRICS_UI_STYLE, LyricsUiStyle.ENHANCED.name)
    }

    fun getLyricsFullScreenUiStyle(): LyricsUiStyle = LyricsUiStyle.ENHANCED
    fun setLyricsFullScreenUiStyle(style: LyricsUiStyle) {
        Prefs.putString(KEY_LYRICS_FULLSCREEN_UI_STYLE, LyricsUiStyle.ENHANCED.name)
    }

    fun getLyricsSidebarUiStyle(): LyricsUiStyle = LyricsUiStyle.ENHANCED
    fun setLyricsSidebarUiStyle(style: LyricsUiStyle) {
        Prefs.putString(KEY_LYRICS_SIDEBAR_UI_STYLE, LyricsUiStyle.ENHANCED.name)
    }

    fun getLyricsFont(): LyricsFont = getLyricsFont(LyricsSurfaceMode.CENTRAL)
    fun setLyricsFont(font: LyricsFont) = setLyricsFont(LyricsSurfaceMode.CENTRAL, font)

    fun getPlayerSliderStyle(): PlayerSliderStyle {
        val name = Prefs.getString(KEY_PLAYER_SLIDER_STYLE, PlayerSliderStyle.WAVY.name)
        return try {
            PlayerSliderStyle.valueOf(name ?: PlayerSliderStyle.WAVY.name)
        } catch (_: Exception) {
            PlayerSliderStyle.WAVY
        }
    }
    /** The volume track's own style, or null to follow the seek bar's. */
    fun getVolumeSliderStyle(): PlayerSliderStyle? =
        Prefs.getString("volume_slider_style", null)?.let { runCatching { PlayerSliderStyle.valueOf(it) }.getOrNull() }
    fun setVolumeSliderStyle(style: PlayerSliderStyle?) = Prefs.putString("volume_slider_style", style?.name)

    fun floatingBarLookFlow(): Flow<FloatingBarLook> =
        Prefs.flow.map { getFloatingBarLook() }.distinctUntilChanged()

    /** How the floating player bar is drawn; see [FloatingBarLook]. */
    fun getFloatingBarLook(): FloatingBarLook = FloatingBarLook(
        cornerDp = Prefs.getInt("floating_bar_corner", FloatingBarLook.DEFAULT.cornerDp),
        widthPercent = Prefs.getInt("floating_bar_width", FloatingBarLook.DEFAULT.widthPercent),
        marginDp = Prefs.getInt("floating_bar_margin", FloatingBarLook.DEFAULT.marginDp),
        isTranslucent = Prefs.getBoolean("floating_bar_translucent", FloatingBarLook.DEFAULT.isTranslucent),
    )

    fun setFloatingBarLook(look: FloatingBarLook) {
        Prefs.putInt("floating_bar_corner", look.cornerDp)
        Prefs.putInt("floating_bar_width", look.widthPercent)
        Prefs.putInt("floating_bar_margin", look.marginDp)
        Prefs.putBoolean("floating_bar_translucent", look.isTranslucent)
    }

    fun playerSliderStyleFlow(): Flow<PlayerSliderStyle> =
        Prefs.stringFlow(KEY_PLAYER_SLIDER_STYLE, PlayerSliderStyle.WAVY.name).map { name ->
            try {
                PlayerSliderStyle.valueOf(name ?: PlayerSliderStyle.WAVY.name)
            } catch (_: Exception) {
                PlayerSliderStyle.WAVY
            }
        }
    fun setPlayerSliderStyle(style: PlayerSliderStyle) = Prefs.putString(KEY_PLAYER_SLIDER_STYLE, style.name)

    fun getLyricsLineBlurEnabled(): Boolean = Prefs.getBoolean(KEY_LYRICS_LINE_BLUR, true)
    fun setLyricsLineBlurEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_LYRICS_LINE_BLUR, enabled)

    fun getLyricsFullScreenLineBlurEnabled(): Boolean =
        Prefs.getBoolean(KEY_LYRICS_FULLSCREEN_LINE_BLUR, true)
    fun setLyricsFullScreenLineBlurEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_LYRICS_FULLSCREEN_LINE_BLUR, enabled)

    fun getLyricsSidebarLineBlurEnabled(): Boolean =
        Prefs.getBoolean(KEY_LYRICS_SIDEBAR_LINE_BLUR, true)
    fun setLyricsSidebarLineBlurEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_LYRICS_SIDEBAR_LINE_BLUR, enabled)

    fun getLyricsLrcBounceEnabled(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}lrc_bounce_enabled", true)

    fun setLyricsLrcBounceEnabled(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}lrc_bounce_enabled", enabled)

    fun setLyricsLrcBounceEnabled(enabled: Boolean) =
        setLyricsLrcBounceEnabled(LyricsSurfaceMode.CENTRAL, enabled)

    fun getLyricsSplitBackingVocals(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}split_backing_vocals", true)

    fun setLyricsSplitBackingVocals(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}split_backing_vocals", enabled)

    fun setLyricsSplitBackingVocals(enabled: Boolean) =
        setLyricsSplitBackingVocals(LyricsSurfaceMode.CENTRAL, enabled)

    fun getLyricsRevealWords(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}reveal_words", false)

    fun setLyricsRevealWords(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}reveal_words", enabled)

    fun setLyricsRevealWords(enabled: Boolean) =
        setLyricsRevealWords(LyricsSurfaceMode.CENTRAL, enabled)

    fun getLyricsBounceFactor(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Float =
        Prefs.getFloat("${mode.keyPrefix}bounce_factor", 1.0f)

    fun setLyricsBounceFactor(mode: LyricsSurfaceMode, factor: Float) =
        Prefs.putFloat("${mode.keyPrefix}bounce_factor", factor)

    fun setLyricsBounceFactor(factor: Float) =
        setLyricsBounceFactor(LyricsSurfaceMode.CENTRAL, factor)

    fun getLyricsGlowFactor(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Float =
        Prefs.getFloat("${mode.keyPrefix}glow_factor", 1.0f)

    fun setLyricsGlowFactor(mode: LyricsSurfaceMode, factor: Float) =
        Prefs.putFloat("${mode.keyPrefix}glow_factor", factor)

    fun setLyricsGlowFactor(factor: Float) =
        setLyricsGlowFactor(LyricsSurfaceMode.CENTRAL, factor)

    fun getLyricsFillTransitionWidth(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Float =
        Prefs.getFloat("${mode.keyPrefix}fill_transition_width", 8.0f)

    fun setLyricsFillTransitionWidth(mode: LyricsSurfaceMode, width: Float) =
        Prefs.putFloat("${mode.keyPrefix}fill_transition_width", width)

    fun setLyricsFillTransitionWidth(width: Float) =
        setLyricsFillTransitionWidth(LyricsSurfaceMode.CENTRAL, width)

    fun getLyricsLineSpacing(): Float = Prefs.getFloat(KEY_LYRICS_LINE_SPACING, 0.0f).coerceIn(0f, 48f)
    fun setLyricsLineSpacing(spacing: Float) = Prefs.putFloat(KEY_LYRICS_LINE_SPACING, spacing.coerceIn(0f, 48f))

    fun getLyricsFullScreenLineSpacing(): Float = Prefs.getFloat(KEY_LYRICS_FULLSCREEN_LINE_SPACING, 0.0f).coerceIn(0f, 64f)
    fun setLyricsFullScreenLineSpacing(spacing: Float) = Prefs.putFloat(KEY_LYRICS_FULLSCREEN_LINE_SPACING, spacing.coerceIn(0f, 64f))

    fun getLyricsSidebarLineSpacing(): Float = Prefs.getFloat(KEY_LYRICS_SIDEBAR_LINE_SPACING, 0.0f).coerceIn(0f, 48f)
    fun setLyricsSidebarLineSpacing(spacing: Float) = Prefs.putFloat(KEY_LYRICS_SIDEBAR_LINE_SPACING, spacing.coerceIn(0f, 48f))

    fun getLyricsActiveScale(): Float = Prefs.getFloat(KEY_LYRICS_ACTIVE_SCALE, 1.00f).coerceIn(1.00f, 1.30f)
    fun setLyricsActiveScale(scale: Float) = Prefs.putFloat(KEY_LYRICS_ACTIVE_SCALE, scale.coerceIn(1.00f, 1.30f))

    fun getLyricsFullScreenActiveScale(): Float = Prefs.getFloat(KEY_LYRICS_FULLSCREEN_ACTIVE_SCALE, 1.00f).coerceIn(1.00f, 1.30f)
    fun setLyricsFullScreenActiveScale(scale: Float) = Prefs.putFloat(KEY_LYRICS_FULLSCREEN_ACTIVE_SCALE, scale.coerceIn(1.00f, 1.30f))

    fun getLyricsSidebarActiveScale(): Float = Prefs.getFloat(KEY_LYRICS_SIDEBAR_ACTIVE_SCALE, 1.00f).coerceIn(1.00f, 1.30f)
    fun setLyricsSidebarActiveScale(scale: Float) = Prefs.putFloat(KEY_LYRICS_SIDEBAR_ACTIVE_SCALE, scale.coerceIn(1.00f, 1.30f))

    fun getLyricsHorizontalMargin(): Float = Prefs.getFloat(KEY_LYRICS_HORIZONTAL_MARGIN, 0.0f).coerceIn(0f, 64f)
    fun setLyricsHorizontalMargin(margin: Float) = Prefs.putFloat(KEY_LYRICS_HORIZONTAL_MARGIN, margin.coerceIn(0f, 64f))

    fun getLyricsFullScreenHorizontalMargin(): Float = Prefs.getFloat(KEY_LYRICS_FULLSCREEN_HORIZONTAL_MARGIN, 0.0f).coerceIn(0f, 160f)
    fun setLyricsFullScreenHorizontalMargin(margin: Float) = Prefs.putFloat(KEY_LYRICS_FULLSCREEN_HORIZONTAL_MARGIN, margin.coerceIn(0f, 160f))

    fun getLyricsSidebarHorizontalMargin(): Float = Prefs.getFloat(KEY_LYRICS_SIDEBAR_HORIZONTAL_MARGIN, 0.0f).coerceIn(0f, 64f)
    fun setLyricsSidebarHorizontalMargin(margin: Float) = Prefs.putFloat(KEY_LYRICS_SIDEBAR_HORIZONTAL_MARGIN, margin.coerceIn(0f, 64f))

    fun getLyricsVerticalOffset(): Float = Prefs.getFloat(KEY_LYRICS_VERTICAL_OFFSET, 0.38f).coerceIn(0.20f, 0.60f)
    fun setLyricsVerticalOffset(offset: Float) = Prefs.putFloat(KEY_LYRICS_VERTICAL_OFFSET, offset.coerceIn(0.20f, 0.60f))

    fun getLyricsFullScreenVerticalOffset(): Float = Prefs.getFloat(KEY_LYRICS_FULLSCREEN_VERTICAL_OFFSET, 0.38f).coerceIn(0.20f, 0.60f)
    fun setLyricsFullScreenVerticalOffset(offset: Float) = Prefs.putFloat(KEY_LYRICS_FULLSCREEN_VERTICAL_OFFSET, offset.coerceIn(0.20f, 0.60f))

    fun getLyricsSidebarVerticalOffset(): Float = Prefs.getFloat(KEY_LYRICS_SIDEBAR_VERTICAL_OFFSET, 0.36f).coerceIn(0.20f, 0.60f)
    fun setLyricsSidebarVerticalOffset(offset: Float) = Prefs.putFloat(KEY_LYRICS_SIDEBAR_VERTICAL_OFFSET, offset.coerceIn(0.20f, 0.60f))

    fun getLyricsWordSyncEnabled(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}word_sync", true)

    fun setLyricsWordSyncEnabled(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}word_sync", enabled)

    fun setLyricsWordSyncEnabled(enabled: Boolean) =
        setLyricsWordSyncEnabled(LyricsSurfaceMode.CENTRAL, enabled)

    fun getLyricsDuetViewEnabled(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}duet_view", true)

    fun setLyricsDuetViewEnabled(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}duet_view", enabled)

    fun getLyricsFont(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): LyricsFont {
        val name = Prefs.getString("${mode.keyPrefix}font", LyricsFont.APPLE.name)
        return runCatching { LyricsFont.valueOf(name ?: LyricsFont.APPLE.name) }.getOrDefault(LyricsFont.APPLE)
    }

    fun setLyricsFont(mode: LyricsSurfaceMode, font: LyricsFont) =
        Prefs.putString("${mode.keyPrefix}font", font.name)

    fun getLyricsSweepEnabled(mode: LyricsSurfaceMode): Boolean =
        when (mode) {
            LyricsSurfaceMode.CENTRAL -> getLyricsSweepEnabled()
            else -> Prefs.getString("${mode.keyPrefix}line_animation_v2", LyricsLineAnimation.FADE.name) == LyricsLineAnimation.SWEEP.name
        }

    fun setLyricsSweepEnabled(mode: LyricsSurfaceMode, enabled: Boolean) {
        when (mode) {
            LyricsSurfaceMode.CENTRAL -> setLyricsSweepEnabled(enabled)
            else -> Prefs.putString(
                "${mode.keyPrefix}line_animation_v2",
                if (enabled) LyricsLineAnimation.SWEEP.name else LyricsLineAnimation.FADE.name,
            )
        }
    }

    fun getInstrumentalIndicatorStyle(mode: LyricsSurfaceMode): InstrumentalIndicatorStyle =
        when (mode) {
            LyricsSurfaceMode.CENTRAL -> getInstrumentalIndicatorStyle()
            else -> InstrumentalIndicatorStyle.fromString(
                Prefs.getString("${mode.keyPrefix}instrumental_indicator_style", InstrumentalIndicatorStyle.DOTS.name)
            )
        }

    fun setInstrumentalIndicatorStyle(mode: LyricsSurfaceMode, style: InstrumentalIndicatorStyle) {
        when (mode) {
            LyricsSurfaceMode.CENTRAL -> setInstrumentalIndicatorStyle(style)
            else -> Prefs.putString("${mode.keyPrefix}instrumental_indicator_style", style.name)
        }
    }

    fun getLyricsRomanizationEnabled(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}romanization_enabled", false)

    fun setLyricsRomanizationEnabled(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}romanization_enabled", enabled)

    fun getLyricsTranslationEnabled(mode: LyricsSurfaceMode = LyricsSurfaceMode.CENTRAL): Boolean =
        Prefs.getBoolean("${mode.keyPrefix}translation_enabled", false)

    fun setLyricsTranslationEnabled(mode: LyricsSurfaceMode, enabled: Boolean) =
        Prefs.putBoolean("${mode.keyPrefix}translation_enabled", enabled)

    fun getLyricsTranslationEnabled(): Boolean = getLyricsTranslationEnabled(LyricsSurfaceMode.CENTRAL)
    fun setLyricsTranslationEnabled(enabled: Boolean) = setLyricsTranslationEnabled(LyricsSurfaceMode.CENTRAL, enabled)

    fun getLyricsTranslationLang(): String {
        val code = Prefs.getString(KEY_LYRICS_TRANSLATION_LANG, null)
        if (code != null) return code
        val appLang = getAppLanguage()
        if (appLang != AppLanguage.SYSTEM) return appLang.code
        return com.alananasss.kittytune.utils.LocaleUtils.getCurrentLocale().language.take(2).lowercase()
    }
    fun setLyricsTranslationLang(lang: String) = Prefs.putString(KEY_LYRICS_TRANSLATION_LANG, lang)

    internal fun hasStoredPlayerBarButtons(): Boolean =
        Prefs.getString(KEY_PLAYER_BAR_BUTTONS, null) != null

    /** Reads the visible optional buttons and applies pending player bar migrations. */
    fun getPlayerBarButtons(): Set<String> {
        val raw = Prefs.getString(KEY_PLAYER_BAR_BUTTONS, null)
        if (raw == null) {
            if (getHasCompletedSetup()) {
                // Existing install that never customized its buttons: preserve everything it already had.
                setPlayerBarButtons(LEGACY_PLAYER_BAR_BUTTONS_DEFAULT)
                return LEGACY_PLAYER_BAR_BUTTONS_DEFAULT
            }
            return PLAYER_BAR_BUTTONS_DEFAULT
        }
        var saved = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val migrateDevices = !Prefs.getBoolean(KEY_PLAYER_BAR_DEVICES_MIGRATED, false)
        val migratePet = !Prefs.getBoolean(KEY_PLAYER_BAR_PET_MIGRATED, false)
        val migrateTogether = !Prefs.getBoolean(KEY_PLAYER_BAR_TOGETHER_MIGRATED, false)
        val migrateTogetherReactions = !Prefs.getBoolean(KEY_PLAYER_BAR_TOGETHER_REACTIONS_MIGRATED, false)
        val migrateAutomix = !Prefs.getBoolean(KEY_PLAYER_BAR_AUTOMIX_MIGRATED, false)

        if (migrateDevices) {
            // The Devices migration also saves the Player Design defaults for older profiles.
            val playerDesignButtons = setOf(
                PLAYER_BAR_BUTTON_LYRICS,
                PLAYER_BAR_BUTTON_MINIPLAYER,
                PLAYER_BAR_BUTTON_SHUFFLE,
                PLAYER_BAR_BUTTON_REPEAT,
            )
            if (saved.none { it in playerDesignButtons }) {
                saved = saved + playerDesignButtons
            }
            saved = saved + PLAYER_BAR_BUTTON_DEVICES
        }
        if (migratePet) {
            saved = saved + PLAYER_BAR_BUTTON_PET
        }
        if (migrateTogether) {
            saved = saved + PLAYER_BAR_BUTTON_TOGETHER
        }
        if (migrateTogetherReactions) {
            saved = saved + PLAYER_BAR_BUTTON_TOGETHER_REACTIONS
        }
        if (migrateAutomix) {
            saved = saved + PLAYER_BAR_BUTTON_AUTOMIX
        }
        if (migrateDevices || migratePet || migrateTogether || migrateTogetherReactions || migrateAutomix) {
            setPlayerBarButtons(saved)
        }
        return saved
    }

    fun setPlayerBarButtons(buttons: Set<String>) {
        Prefs.putBoolean(KEY_PLAYER_BAR_DEVICES_MIGRATED, true)
        Prefs.putBoolean(KEY_PLAYER_BAR_PET_MIGRATED, true)
        Prefs.putBoolean(KEY_PLAYER_BAR_TOGETHER_MIGRATED, true)
        Prefs.putBoolean(KEY_PLAYER_BAR_TOGETHER_REACTIONS_MIGRATED, true)
        Prefs.putBoolean(KEY_PLAYER_BAR_AUTOMIX_MIGRATED, true)
        Prefs.putString(KEY_PLAYER_BAR_BUTTONS, buttons.joinToString(","))
    }

    fun getPlayerBarStyle(): PlayerBarStyle {
        val raw = Prefs.getString(KEY_PLAYER_BAR_STYLE, PlayerBarStyle.DEFAULT.name)
        return try {
            PlayerBarStyle.valueOf(raw ?: PlayerBarStyle.DEFAULT.name)
        } catch (_: Exception) {
            PlayerBarStyle.DEFAULT
        }
    }

    fun setPlayerBarStyle(style: PlayerBarStyle) =
        Prefs.putString(KEY_PLAYER_BAR_STYLE, style.name)

    fun playerBarStyleFlow(): Flow<PlayerBarStyle> =
        Prefs.stringFlow(KEY_PLAYER_BAR_STYLE, PlayerBarStyle.DEFAULT.name).map { raw ->
            try {
                PlayerBarStyle.valueOf(raw ?: PlayerBarStyle.DEFAULT.name)
            } catch (_: Exception) {
                PlayerBarStyle.DEFAULT
            }
        }

    fun getShowRemainingTime(): Boolean = Prefs.getBoolean(KEY_SHOW_REMAINING_TIME, false)

    fun setShowRemainingTime(enabled: Boolean) = Prefs.putBoolean(KEY_SHOW_REMAINING_TIME, enabled)

    fun showRemainingTimeFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_SHOW_REMAINING_TIME, false)

    fun getTrackSourceBadgeStyle(): TrackSourceBadgeStyle {
        val raw = Prefs.getString(KEY_TRACK_SOURCE_BADGE_STYLE, TrackSourceBadgeStyle.ICON_AND_TEXT.name)
        return try {
            TrackSourceBadgeStyle.valueOf(raw ?: TrackSourceBadgeStyle.ICON_AND_TEXT.name)
        } catch (_: Exception) {
            TrackSourceBadgeStyle.ICON_AND_TEXT
        }
    }

    fun setTrackSourceBadgeStyle(style: TrackSourceBadgeStyle) =
        Prefs.putString(KEY_TRACK_SOURCE_BADGE_STYLE, style.name)

    fun trackSourceBadgeStyleFlow(): Flow<TrackSourceBadgeStyle> =
        Prefs.stringFlow(KEY_TRACK_SOURCE_BADGE_STYLE, TrackSourceBadgeStyle.ICON_AND_TEXT.name).map { raw ->
            try {
                TrackSourceBadgeStyle.valueOf(raw ?: TrackSourceBadgeStyle.ICON_AND_TEXT.name)
            } catch (_: Exception) {
                TrackSourceBadgeStyle.ICON_AND_TEXT
            }
        }

    fun getFullPlayerSourceIndicatorEnabled(): Boolean =
        Prefs.getBoolean(KEY_FULL_PLAYER_SOURCE_INDICATOR_ENABLED, false)

    fun setFullPlayerSourceIndicatorEnabled(enabled: Boolean) =
        Prefs.putBoolean(KEY_FULL_PLAYER_SOURCE_INDICATOR_ENABLED, enabled)

    fun fullPlayerSourceIndicatorEnabledFlow(): Flow<Boolean> =
        Prefs.booleanFlow(KEY_FULL_PLAYER_SOURCE_INDICATOR_ENABLED, false)

    fun getTrackSourceIndicatorEnabled(): Boolean = getFullPlayerSourceIndicatorEnabled()
    fun setTrackSourceIndicatorEnabled(enabled: Boolean) = setFullPlayerSourceIndicatorEnabled(enabled)
    fun trackSourceIndicatorEnabledFlow(): Flow<Boolean> = fullPlayerSourceIndicatorEnabledFlow()

    /**
     * The order of the tiles in an options menu, and which of them are hidden (issue #33).
     *
     * "As in gboard, that you can move the tiles: if you need one thing in the first place, then just
     * move it. You can also add hiding unnecessary buttons."
     *
     * Only the tiles actually moved are stored, in order; anything absent keeps its place in the
     * built-in sequence, after the ones that were arranged. That is what lets a tile added in a later
     * version appear at all instead of falling off the end of a saved list — and it means the stored
     * value stays empty for everyone who never touches this.
     *
     * @param menu [MENU_TRACK] or [MENU_PLAYLIST]. The two menus keep separate arrangements: they
     *   share several tiles but not the reasons anyone would reach for them.
     */
    fun getMenuTileOrder(menu: String): List<String> {
        val raw = Prefs.getString(keyMenuTileOrder(menu), null) ?: return emptyList()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun setMenuTileOrder(menu: String, order: List<String>) =
        Prefs.putString(keyMenuTileOrder(menu), order.joinToString(","))

    fun getHiddenMenuTiles(menu: String): Set<String> {
        val raw = Prefs.getString(keyHiddenMenuTiles(menu), null)
        val stored = raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
        if (menu != MENU_TRACK || Prefs.getBoolean(KEY_REPORT_TILE_CHOSEN, false)) return stored ?: defaultHiddenMenuTiles(menu)
        // A choice saved before "Report" was off by default does not mention it, which is not the same as wanting it.
        return stored.orEmpty() + defaultHiddenMenuTiles(menu)
    }

    fun setHiddenMenuTiles(menu: String, tiles: Set<String>) {
        if (menu == MENU_TRACK) Prefs.putBoolean(KEY_REPORT_TILE_CHOSEN, true)
        Prefs.putString(keyHiddenMenuTiles(menu), tiles.joinToString(","))
    }

    /** Tiles that wait in the settings until they are turned on. */
    fun defaultHiddenMenuTiles(menu: String): Set<String> = if (menu == MENU_TRACK) setOf("report") else emptySet()

    /** Back to the built-in order, with only the default tiles hidden. */
    fun resetMenuTiles(menu: String) {
        Prefs.putString(keyMenuTileOrder(menu), null)
        Prefs.putString(keyHiddenMenuTiles(menu), null)
    }

    private fun keyMenuTileOrder(menu: String) = "menu_tile_order_$menu"
    private fun keyHiddenMenuTiles(menu: String) = "menu_tiles_hidden_$menu"

    /**
     * Which tabs the Now Playing panel offers (issue #33).
     *
     * The panel had four and no way to drop one, so four labels fought over the width of a side
     * panel and all four came out truncated — which is also why nobody could tell what they were.
     * Someone who never touches the effects can take that tab out and give the room back to the
     * three they use.
     *
     * Hidden ones are stored rather than visible ones, so a tab added later shows up by default
     * instead of staying silently hidden for everyone who had already saved a selection. The Track
     * tab can be hidden too — the panel simply falls back to the first one still standing, and it
     * refuses to hide the last.
     */
    fun getHiddenPanelTabs(): Set<String> {
        val raw = Prefs.getString(KEY_PANEL_TABS_HIDDEN, null)
        val migrated = Prefs.getBoolean(KEY_PANEL_TAB_DEVICES_DEFAULT_HIDDEN_MIGRATED, false)
        val resolved = resolveHiddenPanelTabs(raw, migrated)
        if (!migrated && raw != null) {
            setHiddenPanelTabs(resolved)
        }
        return resolved
    }

    fun setHiddenPanelTabs(tabs: Set<String>) {
        Prefs.putBoolean(KEY_PANEL_TAB_DEVICES_DEFAULT_HIDDEN_MIGRATED, true)
        Prefs.putString(KEY_PANEL_TABS_HIDDEN, tabs.joinToString(","))
    }

    fun hiddenPanelTabsFlow(): Flow<Set<String>> =
        Prefs.flow.map { getHiddenPanelTabs() }.distinctUntilChanged()

    /**
     * Which of the track stat buttons (plays, likes, reposts, comments, info) under the song header in the
     * right-side panel are hidden. [PANEL_STAT_INFO] is hidden by default.
     */
    fun getHiddenPanelTrackStats(): Set<String> {
        val raw = Prefs.getString(KEY_PANEL_TRACK_STATS_HIDDEN, null) ?: return DEFAULT_HIDDEN_PANEL_TRACK_STATS
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setHiddenPanelTrackStats(stats: Set<String>) =
        Prefs.putString(KEY_PANEL_TRACK_STATS_HIDDEN, stats.joinToString(","))

    /** The emoji reactions under the comment field of the right panel. */
    fun getPanelReactionsShown(): Boolean = Prefs.getBoolean(KEY_PANEL_REACTIONS, true)
    fun setPanelReactionsShown(shown: Boolean) = Prefs.putBoolean(KEY_PANEL_REACTIONS, shown)
    fun panelReactionsShownFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_PANEL_REACTIONS, true)

    /**
     * The top fans and the badges beside the track's numbers, both off until asked for. Kept apart from
     * [getHiddenPanelTrackStats]: a list saved before they existed does not name them, and would show them.
     */
    fun getPanelTopFansShown(): Boolean = Prefs.getBoolean(KEY_PANEL_TOP_FANS, false)
    fun setPanelTopFansShown(shown: Boolean) = Prefs.putBoolean(KEY_PANEL_TOP_FANS, shown)
    fun panelTopFansShownFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_PANEL_TOP_FANS, false)
    /** The way to help the artist, beside the numbers of a track. */
    fun getPanelSupportShown(): Boolean = Prefs.getBoolean(KEY_PANEL_SUPPORT, true)
    fun setPanelSupportShown(shown: Boolean) = Prefs.putBoolean(KEY_PANEL_SUPPORT, shown)
    fun panelSupportShownFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_PANEL_SUPPORT, true)

    fun getPanelBadgesShown(): Boolean = Prefs.getBoolean(KEY_PANEL_BADGES, false)
    fun setPanelBadgesShown(shown: Boolean) = Prefs.putBoolean(KEY_PANEL_BADGES, shown)
    fun panelBadgesShownFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_PANEL_BADGES, false)

    /** Whether 💸 can be left without paying the artist, which SoundCloud's own app never does. */
    fun getFreeSupportEmoji(): Boolean = Prefs.getBoolean(KEY_FREE_SUPPORT, false)
    fun setFreeSupportEmoji(on: Boolean) = Prefs.putBoolean(KEY_FREE_SUPPORT, on)
    fun freeSupportEmojiFlow(): Flow<Boolean> = Prefs.booleanFlow(KEY_FREE_SUPPORT, false)

    fun hiddenPanelTrackStatsFlow(): Flow<Set<String>> =
        Prefs.stringFlow(KEY_PANEL_TRACK_STATS_HIDDEN, null).map { raw ->
            raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: DEFAULT_HIDDEN_PANEL_TRACK_STATS
        }

    /**
     * The three fixed tiles at the top of the library — Liked, Downloads, Local files.
     *
     * They were the one part of the library nobody could touch: always present, always their own
     * purple, green and blue, always the icon we picked. Someone who never downloads anything had a
     * tile they could not remove, and the three of them were the only thing on the page that
     * ignored the app's own colours (issue #33).
     *
     * Hidden ones are stored rather than visible ones, so a tile added later shows up by default
     * instead of silently staying hidden for everyone who had already saved a selection.
     */
    fun getHiddenLibraryTiles(): Set<String> {
        val raw = Prefs.getString(KEY_LIBRARY_TILES_HIDDEN, null) ?: return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setHiddenLibraryTiles(tiles: Set<String>) =
        Prefs.putString(KEY_LIBRARY_TILES_HIDDEN, tiles.joinToString(","))

    fun hiddenLibraryTilesFlow(): Flow<Set<String>> =
        Prefs.stringFlow(KEY_LIBRARY_TILES_HIDDEN, null).map { raw ->
            raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        }

    /** Path to the image standing in for a tile's built-in icon, or null for the built-in one. */
    fun getLibraryTileIcon(tile: String): String? =
        Prefs.getString(keyLibraryTileIcon(tile), null)?.takeIf { it.isNotBlank() }

    fun setLibraryTileIcon(tile: String, path: String?) =
        Prefs.putString(keyLibraryTileIcon(tile), path)

    fun libraryTileIconFlow(tile: String): Flow<String?> =
        Prefs.stringFlow(keyLibraryTileIcon(tile), null).map { it?.takeIf { p -> p.isNotBlank() } }

    private fun keyLibraryTileIcon(tile: String) = "library_tile_icon_$tile"

    /**
     * Which of the sidebar's navigation rows are hidden.
     *
     * Home is not in here and cannot be hidden: it is where the app starts and where every "go
     * back to the beginning" ends up, so a sidebar without it has no anchor. The other three are
     * whole sections of the app somebody may simply never open (issue #33).
     */
    fun getHiddenSidebarNav(): Set<String> {
        val raw = Prefs.getString(KEY_SIDEBAR_NAV_HIDDEN, null) ?: return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setHiddenSidebarNav(items: Set<String>) =
        Prefs.putString(KEY_SIDEBAR_NAV_HIDDEN, items.joinToString(","))

    /**
     * The sidebar's rows below Home, in order, each shown or hidden. Stored as `key` or `!key` per row.
     *
     * Rows missing from what was stored — every row, before this setting existed, and any row added by a
     * later version — are appended: the original four follow the older hidden set, the optional ones start off.
     */
    fun getSidebarNavLayout(): List<SidebarNavEntry> =
        parseSidebarNavLayout(Prefs.getString(KEY_SIDEBAR_NAV_LAYOUT, null), getHiddenSidebarNav())

    fun setSidebarNavLayout(entries: List<SidebarNavEntry>) =
        Prefs.putString(
            KEY_SIDEBAR_NAV_LAYOUT,
            entries.joinToString(",") { if (it.isVisible) it.key else "!${it.key}" },
        )

    fun sidebarNavLayoutFlow(): Flow<List<SidebarNavEntry>> =
        Prefs.stringFlow(KEY_SIDEBAR_NAV_LAYOUT, null).map { parseSidebarNavLayout(it, getHiddenSidebarNav()) }

    fun hiddenSidebarNavFlow(): Flow<Set<String>> =
        Prefs.stringFlow(KEY_SIDEBAR_NAV_HIDDEN, null).map { raw ->
            raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        }

    /**
     * Which of the library header's own buttons are hidden — creating, and the listening history.
     *
     * Both were permanent fixtures next to a search field, and neither is something everybody uses
     * (issue #33). The import button stays: it is the only way into that screen.
     */
    fun getHiddenLibraryButtons(): Set<String> {
        val raw = Prefs.getString(KEY_LIBRARY_BUTTONS_HIDDEN, null) ?: return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setHiddenLibraryButtons(buttons: Set<String>) =
        Prefs.putString(KEY_LIBRARY_BUTTONS_HIDDEN, buttons.joinToString(","))

    fun hiddenLibraryButtonsFlow(): Flow<Set<String>> =
        Prefs.stringFlow(KEY_LIBRARY_BUTTONS_HIDDEN, null).map { raw ->
            raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        }


    /**
     * Whether the Windows title bar is painted in the app's colours rather than left to the system.
     * Kept for legacy callers; [getWindowsTitleBarStyle] is the primary multi-style preference.
     */
    fun getThemedTitleBar(): Boolean = Prefs.getBoolean("themed_title_bar", true)
    fun setThemedTitleBar(enabled: Boolean) = Prefs.putBoolean("themed_title_bar", enabled)

    /**
     * Windows title bar style choice (#56): defaults to [WindowsTitleBarStyle.NATIVE_THEMED]
     * (the original DWM-tinted Windows caption) unless the user previously disabled themed title bar
     * (migrated to [WindowsTitleBarStyle.NATIVE_SYSTEM]) or picked a custom KittyTune style.
     */
    fun getWindowsTitleBarStyle(): WindowsTitleBarStyle =
        WindowsTitleBarStyle.resolve(
            savedRaw = Prefs.getString(KEY_WINDOWS_TITLE_BAR_STYLE, null),
            legacyThemedTitleBar = getThemedTitleBar(),
        )

    fun setWindowsTitleBarStyle(style: WindowsTitleBarStyle) {
        Prefs.putString(KEY_WINDOWS_TITLE_BAR_STYLE, style.name)
        Prefs.putBoolean("themed_title_bar", style != WindowsTitleBarStyle.NATIVE_SYSTEM)
    }

    fun windowsTitleBarStyleFlow(): Flow<WindowsTitleBarStyle> =
        Prefs.flow.map { getWindowsTitleBarStyle() }.distinctUntilChanged()

    /**
     * Auto-scroll for lyrics with no timings, and how fast. Off by default: unsynced lyrics are
     * the case where the reader sets their own pace, so scrolling has to be asked for (issue #33).
     */
    fun getLyricsPlainAutoScroll(): Boolean = Prefs.getBoolean("lyrics_plain_autoscroll", false)
    fun setLyricsPlainAutoScroll(enabled: Boolean) = Prefs.putBoolean("lyrics_plain_autoscroll", enabled)

    /**
     * Whether hovering over the collapsed sidebar automatically expands it temporarily (issue #33).
     * Off by default so it has to be chosen in settings.
     */
    fun isSidebarHoverExpandEnabled(): Boolean = Prefs.getBoolean("sidebar_hover_expand", false)
    fun setSidebarHoverExpandEnabled(enabled: Boolean) = Prefs.putBoolean("sidebar_hover_expand", enabled)
    fun sidebarHoverExpandFlow(): Flow<Boolean> = Prefs.booleanFlow("sidebar_hover_expand", false)

    /** Multiplier on the base auto-scroll rate, clamped to the range the slider offers. */
    fun getLyricsPlainAutoScrollSpeed(): Float =
        Prefs.getFloat("lyrics_plain_autoscroll_speed", 1.5f).coerceIn(0.25f, 4f)

    fun setLyricsPlainAutoScrollSpeed(speed: Float) =
        Prefs.putFloat("lyrics_plain_autoscroll_speed", speed.coerceIn(0.25f, 4f))

    /**
     * How far one notch of the mouse wheel moves the lyrics, in lines (issue #33).
     *
     * "I would also add an adjustment for how much the mouse wheel scrolling adds." Expressed in
     * lines rather than pixels so it means the same thing at a 42 sp full screen and in a side panel
     * drawing the same text a third of the size — the unit the auto-scroll rate already uses.
     *
     * Three is roughly what a desktop wheel notch does elsewhere in the app, so the default changes
     * nothing for anyone who does not go looking for it.
     */
    /**
     * How far one notch of the wheel moves the playhead, in seconds (issue #33).
     *
     * "If you hover over the slider showing how long the track is, you can use the mouse wheel to
     * rewind and fast-forward the track." Five seconds is the step every player uses for its skip
     * buttons, so it is the one that will feel like nothing new.
     */
    fun getSeekWheelSeconds(): Float =
        Prefs.getFloat("seek_wheel_seconds", 5f).coerceIn(SEEK_WHEEL_SECONDS_MIN, SEEK_WHEEL_SECONDS_MAX)

    fun setSeekWheelSeconds(seconds: Float) = Prefs.putFloat(
        "seek_wheel_seconds",
        seconds.coerceIn(SEEK_WHEEL_SECONDS_MIN, SEEK_WHEEL_SECONDS_MAX),
    )

    fun getLyricsWheelLines(): Float =
        Prefs.getFloat("lyrics_wheel_lines", 3f).coerceIn(LYRICS_WHEEL_LINES_MIN, LYRICS_WHEEL_LINES_MAX)

    fun setLyricsWheelLines(lines: Float) = Prefs.putFloat(
        "lyrics_wheel_lines",
        lines.coerceIn(LYRICS_WHEEL_LINES_MIN, LYRICS_WHEEL_LINES_MAX),
    )

    fun getLyricsRomanizationEnabled(): Boolean = Prefs.getBoolean("lyrics_romanization_enabled", false)
    fun setLyricsRomanizationEnabled(enabled: Boolean) = Prefs.putBoolean("lyrics_romanization_enabled", enabled)

    fun getLyricsProvider(): com.alananasss.kittytune.ui.player.LyricsProvider {
        val name = Prefs.getString("lyrics_provider", com.alananasss.kittytune.ui.player.LyricsProvider.MAX_QUALITY.name)
        return try { com.alananasss.kittytune.ui.player.LyricsProvider.valueOf(name!!) } catch(_: Exception) { com.alananasss.kittytune.ui.player.LyricsProvider.MAX_QUALITY }
    }
    fun setLyricsProvider(provider: com.alananasss.kittytune.ui.player.LyricsProvider) = Prefs.putString("lyrics_provider", provider.name)

    fun getLyricsProviderOrder(): List<PreferredLyricsProvider> {
        val raw = Prefs.getString("lyrics_provider_order", null)
        return deserializeLyricsProviderOrder(raw)
    }

    fun setLyricsProviderOrder(order: List<PreferredLyricsProvider>) {
        Prefs.putString("lyrics_provider_order", serializeLyricsProviderOrder(order))
    }

    fun getLyricsProviderEnabled(provider: PreferredLyricsProvider): Boolean {
        return Prefs.getBoolean("enable_lyrics_provider_" + provider.name.lowercase(), true)
    }

    fun setLyricsProviderEnabled(provider: PreferredLyricsProvider, enabled: Boolean) {
        Prefs.putBoolean("enable_lyrics_provider_" + provider.name.lowercase(), enabled)
    }

    fun getPaxsenixApiKey(): String {
        val key = Prefs.getString("paxsenix_api_key", "") ?: ""
        PaxsenixClient.setApiKey(key)
        return key
    }

    fun setPaxsenixApiKey(key: String) {
        PaxsenixClient.setApiKey(key)
        Prefs.putString("paxsenix_api_key", key)
    }

    fun savePlaybackState(
        track: Track?, position: Long, queue: List<Track>, context: PlaybackContext?,
        shuffleEnabled: Boolean, repeatMode: RepeatMode, saveQueue: Boolean = true, queueIndex: Int = -1,
        playbackOrder: List<Int>? = null,
    ) {
        if (!getPersistentQueueEnabled()) {
            Prefs.putBoolean(KEY_SHUFFLE_MODE, shuffleEnabled)
            Prefs.putString(KEY_REPEAT_MODE, repeatMode.name)
            Prefs.remove(KEY_TRACK_JSON)
            Prefs.remove("last_queue_index")
            synchronized(queueLock) { queueFile.delete() }
            positionPrefs.remove(KEY_POSITION)
            Prefs.remove(KEY_CONTEXT_JSON)
            return
        }

        if (saveQueue) {
            synchronized(queueLock) {
                if (queue.isEmpty()) {
                    queueFile.delete()
                    Prefs.remove("last_queue_full_json")
                } else {
                    try {
                        val tempFile = File(queueFile.parentFile, "queue_cache.tmp")
                        val bytes = QueueOrderSnapshot(queue, playbackOrder).encode(gson).toByteArray()
                        if (queueFile.length() == bytes.size.toLong() &&
                            runCatching {
                                queueFile.inputStream().use { input ->
                                    val chunk = ByteArray(minOf(bytes.size, 8192))
                                    var offset = 0
                                    while (offset < bytes.size) {
                                        val count = input.read(chunk)
                                        if (count < 1 || offset + count > bytes.size ||
                                            !java.util.Arrays.equals(bytes, offset, offset + count, chunk, 0, count)
                                        ) return@use false
                                        offset += count
                                    }
                                    input.read() == -1
                                }
                            }.getOrDefault(false)
                        ) return@synchronized
                        tempFile.writeBytes(bytes)
                        // renameTo silently fails on Windows while the target exists.
                        com.alananasss.kittytune.core.AtomicFiles.replace(tempFile, queueFile)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }

        if (track != null) Prefs.putString(KEY_TRACK_JSON, gson.toJson(track)) else Prefs.remove(KEY_TRACK_JSON)
        Prefs.putInt("last_queue_index", queueIndex)
        Prefs.putString(KEY_CONTEXT_JSON, gson.toJson(context))
        if (getSavePositionEnabled()) positionPrefs.putLong(KEY_POSITION, position) else positionPrefs.remove(KEY_POSITION)
        Prefs.putBoolean(KEY_SHUFFLE_MODE, shuffleEnabled)
        Prefs.putString(KEY_REPEAT_MODE, repeatMode.name)
    }

    fun savePosition(position: Long) {
        if (getSavePositionEnabled()) {
            // Written to a dedicated NamedPrefs file, not the main Prefs map. The position is saved
            // every 5 seconds during playback; writing it to Prefs triggered a full re-encode of
            // prefs.json (including large blobs like KEY_TRACK_JSON, KEY_CONTEXT_JSON,
            // cached_user_uploads) on every position tick. The dedicated file holds only this one
            // key, so the rewrite is a few bytes (audit Phase 5 IO gain).
            positionPrefs.putLong(KEY_POSITION, position)
        }
    }

    fun saveEffects(state: AudioEffectsState) = Prefs.putString(KEY_EFFECTS, gson.toJson(state))

    fun getAudioFxPresets(): Map<String, AudioFxPreset> {
        val json = Prefs.getString(KEY_AUDIO_FX_PRESETS, null) ?: return emptyMap()
        val saved = runCatching { com.google.gson.JsonParser.parseString(json) }.getOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyMap()
        val presets = LinkedHashMap<String, AudioFxPreset>()
        for ((rawName, element) in saved.entrySet()) {
            val name = rawName.trim().take(AudioFxPreset.MAX_NAME_LENGTH)
            if (name.isEmpty() || presets.keys.any { it.equals(name, ignoreCase = true) }) continue
            decodeAudioFxPreset(element)?.let { presets[name] = it }
        }
        return presets
    }

    fun saveAudioFxPresets(presets: Map<String, AudioFxPreset>) {
        Prefs.putString(KEY_AUDIO_FX_PRESETS, gson.toJson(presets))
    }

    internal fun getAudioFxPresetActivation(): AudioFxPresetActivation? {
        val json = Prefs.getString(KEY_AUDIO_FX_PRESET_ACTIVATION, null) ?: return null
        val saved = runCatching { com.google.gson.JsonParser.parseString(json) }.getOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val name = saved.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() } ?: return null
        val previous = decodeAudioFxPreset(saved.get("previous")) ?: return null
        return AudioFxPresetActivation(name, previous)
    }

    /**
     * Reads a preset whatever version of the app wrote it. Gson fills a missing field with null or zero
     * rather than its Kotlin default, so a preset saved before an effect existed came back with holes in
     * it; each part is laid over a default instance instead, and numbers that cannot be right fall back.
     */
    private fun decodeAudioFxPreset(element: com.google.gson.JsonElement?): AudioFxPreset? {
        val saved = element?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val effects = decodeWithDefaults(saved.get("effects"), AudioEffectsState(), AudioEffectsState::class.java) ?: return null
        val equalizer = decodeWithDefaults(saved.get("equalizer"), EqualizerState(), EqualizerState::class.java) ?: EqualizerState()
        val gains = List(16) { i ->
            equalizer.bandGainsDb.getOrNull(i)?.takeIf { it.isFinite() }?.coerceIn(-12f, 12f) ?: 0f
        }
        val cleanEqualizer = equalizer.copy(
            bandGainsDb = gains,
            preampDb = equalizer.preampDb.takeIf { it.isFinite() }?.coerceIn(-12f, 12f) ?: 0f,
        )
        val speed = effects.speed.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.5f, 2f) ?: 1f
        val fixedPitch = effects.fixedPitch?.takeIf { it.isFinite() }?.coerceIn(0.5f, 2f)
        return AudioFxPreset(effects.copy(speed = speed, fixedPitch = fixedPitch), cleanEqualizer).portable()
    }

    /** [defaults] with every field [element] holds that still makes a valid object laid on top. */
    private fun <T : Any> decodeWithDefaults(element: com.google.gson.JsonElement?, defaults: T, type: Class<T>): T? {
        val saved = element?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        fun valid(value: T?): Boolean = value != null && runCatching { value.hashCode() }.isSuccess
        val merged = gson.toJsonTree(defaults).asJsonObject
        saved.entrySet().forEach { (key, value) -> if (!value.isJsonNull) merged.add(key, value) }
        runCatching { gson.fromJson(merged, type) }.getOrNull()?.takeIf(::valid)?.let { return it }
        // Something in there does not fit (an unknown enum, a string where a number was): keep the rest.
        val safe = gson.toJsonTree(defaults).asJsonObject
        for ((key, value) in saved.entrySet()) {
            if (value.isJsonNull) continue
            val attempt = safe.deepCopy().apply { add(key, value) }
            if (valid(runCatching { gson.fromJson(attempt, type) }.getOrNull())) safe.add(key, value)
        }
        return runCatching { gson.fromJson(safe, type) }.getOrNull()?.takeIf(::valid)
    }

    internal fun saveAudioFxPresetActivation(activation: AudioFxPresetActivation?) {
        Prefs.putString(KEY_AUDIO_FX_PRESET_ACTIVATION, activation?.let(gson::toJson))
    }
    fun saveDownloadLocation(uriString: String?) = if (uriString != null) Prefs.putString(KEY_DOWNLOAD_DIR, uriString) else Prefs.remove(KEY_DOWNLOAD_DIR)
    fun getDownloadLocation(): String? = Prefs.getString(KEY_DOWNLOAD_DIR, null)
    /** How many songs of a list one click on Download fetches; 0 is all of them. */
    fun getDownloadCount(): Int = Prefs.getInt(KEY_DOWNLOAD_COUNT, 0).coerceAtLeast(0)
    fun setDownloadCount(count: Int) = Prefs.putInt(KEY_DOWNLOAD_COUNT, count)
    fun getLastTrack(): Track? { if (!getPersistentQueueEnabled()) return null; val json = Prefs.getString(KEY_TRACK_JSON, null) ?: return null; return try { gson.fromJson(json, Track::class.java) } catch (_: Exception) { null } }
    fun getLastQueueIndex(): Int = if (getPersistentQueueEnabled()) Prefs.getInt("last_queue_index", -1) else -1
    fun getLastPosition(): Long = if (getSavePositionEnabled()) positionPrefs.getLong(KEY_POSITION, 0L) else 0L
    fun getLastQueue(): List<Track> = getQueueOrderSnapshot().canonical

    internal fun getQueueOrderSnapshot(): QueueOrderSnapshot {
        val empty = QueueOrderSnapshot(emptyList())
        if (!getPersistentQueueEnabled()) return empty
        return synchronized(queueLock) {
            runCatching {
                val reader = if (queueFile.exists()) queueFile.bufferedReader()
                    else Prefs.getString("last_queue_full_json", null)?.reader() ?: return@synchronized empty
                reader.use { QueueOrderSnapshot.decode(it, gson) }
            }.getOrDefault(empty)
        }
    }
    fun getLastContext(): PlaybackContext? { if (!getPersistentQueueEnabled()) return null; val json = Prefs.getString(KEY_CONTEXT_JSON, null) ?: return null; return try { gson.fromJson(json, PlaybackContext::class.java) } catch (_: Exception) { null } }
    fun getLastShuffleEnabled(): Boolean = Prefs.getBoolean(KEY_SHUFFLE_MODE, false)
    fun getLastRepeatMode(): RepeatMode { val modeName = Prefs.getString(KEY_REPEAT_MODE, RepeatMode.NONE.name); return try { RepeatMode.valueOf(modeName ?: RepeatMode.NONE.name) } catch (_: Exception) { RepeatMode.NONE } }
    fun getLastEffects(): AudioEffectsState { 
        val json = Prefs.getString(KEY_EFFECTS, null) ?: return AudioEffectsState()
        return try { 
            val state = gson.fromJson(json, AudioEffectsState::class.java)
            state.copy(normalizationLevel = state.normalizationLevel ?: com.alananasss.kittytune.ui.player.NormalizationLevel.NORMAL)
        } catch (_: Exception) { AudioEffectsState() } 
    }

    fun saveEqualizerState(state: EqualizerState) = Prefs.putString(KEY_EQUALIZER_STATE, gson.toJson(state))

    fun getEqualizerState(): EqualizerState {
        val json = Prefs.getString(KEY_EQUALIZER_STATE, null) ?: return EqualizerState()
        return try {
            val state = gson.fromJson(json, EqualizerState::class.java)
            state.copy(
                bandGainsDb = List(16) { index -> state.bandGainsDb.getOrElse(index) { 0f } },
                selectedPreset = state.selectedPreset.ifBlank { "Flat" },
            )
        } catch (_: Exception) {
            EqualizerState()
        }
    }

    /** Whether a saved AutoEq profile is reopened when its headphone reconnects. */
    fun getAutoEqAutoApply(): Boolean = Prefs.getBoolean(KEY_EQ_AUTO_APPLY, false)
    fun setAutoEqAutoApply(enabled: Boolean) = Prefs.putBoolean(KEY_EQ_AUTO_APPLY, enabled)

    fun getSavedEqProfileForDevice(deviceKey: String): SavedEqProfile? {
        if (deviceKey.isBlank()) return null
        return readSavedEqProfiles()[deviceKey]
    }

    fun saveEqProfileForDevice(profile: SavedEqProfile) {
        if (profile.deviceKey.isBlank()) return
        val profiles = readSavedEqProfiles().toMutableMap()
        profiles[profile.deviceKey] = profile
        Prefs.putString(KEY_SAVED_EQ_PROFILES, gson.toJson(profiles))
    }

    fun clearSavedEqProfileForDevice(deviceKey: String) {
        if (deviceKey.isBlank()) return
        val profiles = readSavedEqProfiles().toMutableMap()
        profiles.remove(deviceKey)
        Prefs.putString(KEY_SAVED_EQ_PROFILES, gson.toJson(profiles))
    }

    private fun readSavedEqProfiles(): Map<String, SavedEqProfile> {
        val raw = Prefs.getString(KEY_SAVED_EQ_PROFILES, null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, SavedEqProfile>>() {}.type
            gson.fromJson<Map<String, SavedEqProfile>>(raw, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun getPinnedAudioFx(): List<String> {
        val stored = Prefs.getString(KEY_PINNED_AUDIO_FX, null)
        val json = stored ?: Prefs.getString(KEY_LEGACY_PINNED_AUDIO_FX, null)
        val pinned = json?.let { raw ->
            runCatching {
                val type = object : TypeToken<List<String?>>() {}.type
                gson.fromJson<List<String?>>(raw, type)?.filterNotNull()?.distinct()
            }.getOrNull()
        } ?: DEFAULT_PINNED_AUDIO_FX
        // Saved presets have a row of their own now; the grid holds effects only.
        return pinned.filterNot(AudioFxPreset::isTileId)
    }

    fun setPinnedAudioFx(fxIds: List<String>) {
        Prefs.putString(KEY_PINNED_AUDIO_FX, gson.toJson(fxIds))
    }

    fun getSoundCloudHistorySyncEnabled(): Boolean = Prefs.getBoolean(KEY_SOUNDCLOUD_HISTORY_SYNC, true)

    fun setSoundCloudHistorySyncEnabled(enabled: Boolean) {
        Prefs.putBoolean(KEY_SOUNDCLOUD_HISTORY_SYNC, enabled)
    }

    // What the SoundCloud telemetry may carry beyond the plays themselves. The plays are the
    // master switch above; these only narrow what goes with them.
    fun getScTelemetryContextsEnabled(): Boolean = Prefs.getBoolean("sc_telemetry_contexts", true)
    fun setScTelemetryContextsEnabled(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_contexts", enabled)

    fun getScTelemetrySourceEnabled(): Boolean = Prefs.getBoolean("sc_telemetry_source", true)
    fun setScTelemetrySourceEnabled(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_source", enabled)

    fun getScTelemetryDeviceEnabled(): Boolean = Prefs.getBoolean("sc_telemetry_device", false)
    fun setScTelemetryDeviceEnabled(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_device", enabled)

    fun getScTelemetryLinkAccountEnabled(): Boolean = Prefs.getBoolean("sc_telemetry_link_account", true)
    fun setScTelemetryLinkAccountEnabled(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_link_account", enabled)

    fun getScTelemetryDownloadsEnabled(): Boolean = Prefs.getBoolean("sc_telemetry_downloads", true)
    fun setScTelemetryDownloadsEnabled(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_downloads", enabled)

    fun getScTelemetryAltSourcesEnabled(): Boolean = Prefs.getBoolean("sc_telemetry_alt_sources", true)
    fun setScTelemetryAltSourcesEnabled(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_alt_sources", enabled)

    fun getScTelemetryPreviewsEnabled(): Boolean = Prefs.getBoolean("sc_telemetry_previews", false)
    fun setScTelemetryPreviewsEnabled(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_previews", enabled)

    fun getScTelemetryWifiOnly(): Boolean = Prefs.getBoolean("sc_telemetry_wifi_only", false)
    fun setScTelemetryWifiOnly(enabled: Boolean) = Prefs.putBoolean("sc_telemetry_wifi_only", enabled)


    fun getProxyEnabled(): Boolean = Prefs.getBoolean(KEY_PROXY_ENABLED, false)
    fun setProxyEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_PROXY_ENABLED, enabled)

    fun getProxyType(): String = Prefs.getString(KEY_PROXY_TYPE, "HTTP") ?: "HTTP"
    fun setProxyType(type: String) = Prefs.putString(KEY_PROXY_TYPE, type)

    fun getProxyHost(): String = Prefs.getString(KEY_PROXY_HOST, "") ?: ""
    fun setProxyHost(host: String) = Prefs.putString(KEY_PROXY_HOST, host.trim())

    fun getProxyPort(): Int = Prefs.getInt(KEY_PROXY_PORT, 8080)
    fun setProxyPort(port: Int) = Prefs.putInt(KEY_PROXY_PORT, port)

    fun getProxyAuthEnabled(): Boolean = Prefs.getBoolean(KEY_PROXY_AUTH_ENABLED, false)
    fun setProxyAuthEnabled(enabled: Boolean) = Prefs.putBoolean(KEY_PROXY_AUTH_ENABLED, enabled)

    fun getProxyUsername(): String = Prefs.getString(KEY_PROXY_USERNAME, "") ?: ""
    fun setProxyUsername(username: String) = Prefs.putString(KEY_PROXY_USERNAME, username.trim())

    fun getProxyPassword(): String = Prefs.getString(KEY_PROXY_PASSWORD, "") ?: ""
    fun setProxyPassword(password: String) = Prefs.putString(KEY_PROXY_PASSWORD, password)

    // Proxy Profiles (Multi-proxy list)
    fun getSavedProxyProfiles(): List<com.alananasss.kittytune.data.network.ProxyProfile> {
        val json = Prefs.getString(KEY_PROXY_PROFILES, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<com.alananasss.kittytune.data.network.ProxyProfile>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveProxyProfiles(profiles: List<com.alananasss.kittytune.data.network.ProxyProfile>) {
        Prefs.putString(KEY_PROXY_PROFILES, gson.toJson(profiles))
    }

    fun addOrUpdateProxyProfile(profile: com.alananasss.kittytune.data.network.ProxyProfile) {
        val list = getSavedProxyProfiles().toMutableList()
        val index = list.indexOfFirst { it.id == profile.id }
        if (index >= 0) {
            list[index] = profile
        } else {
            list.add(profile)
        }
        saveProxyProfiles(list)
    }

    fun deleteProxyProfile(profileId: String) {
        val list = getSavedProxyProfiles().filterNot { it.id == profileId }
        saveProxyProfiles(list)
        if (getSelectedProxyProfileId() == profileId) {
            setSelectedProxyProfileId(null)
        }
    }

    fun getSelectedProxyProfileId(): String? = Prefs.getString(KEY_SELECTED_PROXY_PROFILE_ID, null)

    fun setSelectedProxyProfileId(id: String?) {
        if (id != null) Prefs.putString(KEY_SELECTED_PROXY_PROFILE_ID, id)
        else Prefs.remove(KEY_SELECTED_PROXY_PROFILE_ID)
    }

    fun getLikedSpotifyArtists(): Set<String> = Prefs.getStringSet("liked_spotify_artists", emptySet())

    fun isSpotifyArtistLiked(artistId: String): Boolean = getLikedSpotifyArtists().contains(artistId)

    fun toggleLikeSpotifyArtist(artistId: String): Boolean {
        val current = getLikedSpotifyArtists().toMutableSet()
        val isNowLiked = if (current.contains(artistId)) {
            current.remove(artistId)
            false
        } else {
            current.add(artistId)
            true
        }
        Prefs.putStringSet("liked_spotify_artists", current)
        likedSpotifyArtistsVersion.value++
        return isNowLiked
    }

    fun saveSpotifyArtistMapping(numericId: Long, spotifyId: String) {
        Prefs.putString("spotify_artist_mapping_$numericId", spotifyId)
    }

    fun getSpotifyArtistIdForStableId(numericId: Long): String? = Prefs.getString("spotify_artist_mapping_$numericId", null)

    fun removeSpotifyArtistMapping(numericId: Long) {
        Prefs.remove("spotify_artist_mapping_$numericId")
    }

    // Audio Provider Order
    fun getAudioProviderOrder(): List<com.alananasss.kittytune.audio.providers.AudioProviderOrderItem> {
        val raw = Prefs.getString(KEY_AUDIO_PROVIDER_ORDER, null)
        // If the user still has the old default where Qobuz was first, migrate to the SoundCloud-first default
        if (raw == "QOBUZ,TIDAL,DEEZER,YOUTUBE_MUSIC,SOUNDCLOUD") {
            return com.alananasss.kittytune.audio.providers.AudioProviderOrder.Default
        }
        return com.alananasss.kittytune.audio.providers.AudioProviderOrder.deserialize(raw)
    }

    fun setAudioProviderOrder(order: List<com.alananasss.kittytune.audio.providers.AudioProviderOrderItem>) {
        Prefs.putString(KEY_AUDIO_PROVIDER_ORDER, com.alananasss.kittytune.audio.providers.AudioProviderOrder.serialize(order))
    }

    // Disabled audio providers
    fun getDisabledAudioProviders(): Set<com.alananasss.kittytune.audio.providers.AudioProviderOrderItem> {
        val raw = Prefs.getString(KEY_DISABLED_AUDIO_PROVIDERS, null)
        return com.alananasss.kittytune.audio.providers.AudioProviderOrder.deserializeDisabled(raw)
    }

    fun isAudioProviderDisabled(provider: com.alananasss.kittytune.audio.providers.AudioProviderOrderItem): Boolean {
        return provider.isDisableable() && provider in getDisabledAudioProviders()
    }

    fun setAudioProviderDisabled(provider: com.alananasss.kittytune.audio.providers.AudioProviderOrderItem, disabled: Boolean) {
        if (!provider.isDisableable()) return
        val current = getDisabledAudioProviders().toMutableSet()
        if (disabled) current.add(provider) else current.remove(provider)
        Prefs.putString(KEY_DISABLED_AUDIO_PROVIDERS, com.alananasss.kittytune.audio.providers.AudioProviderOrder.serializeDisabled(current))
    }

    // Qobuz
    fun getQobuzCountry(): String = Prefs.getString(KEY_QOBUZ_COUNTRY, "US") ?: "US"
    fun setQobuzCountry(country: String) = Prefs.putString(KEY_QOBUZ_COUNTRY, country.trim().uppercase(java.util.Locale.US))

    fun getQobuzCustomInstances(): String = Prefs.getString(KEY_QOBUZ_CUSTOM_INSTANCES, com.alananasss.kittytune.audio.providers.qobuz.QobuzAudioProvider.DEFAULT_INSTANCE) ?: com.alananasss.kittytune.audio.providers.qobuz.QobuzAudioProvider.DEFAULT_INSTANCE
    fun setQobuzCustomInstances(instances: String) = Prefs.putString(KEY_QOBUZ_CUSTOM_INSTANCES, instances.trim())

    fun getQobuzUserAuthToken(): String? = Prefs.getString(KEY_QOBUZ_USER_AUTH_TOKEN, null)?.takeIf { it.isNotBlank() }
    fun setQobuzUserAuthToken(token: String?) {
        if (token.isNullOrBlank()) Prefs.remove(KEY_QOBUZ_USER_AUTH_TOKEN) else Prefs.putString(KEY_QOBUZ_USER_AUTH_TOKEN, token.trim())
    }

    fun getQobuzQuality(): Int = Prefs.getInt(KEY_QOBUZ_QUALITY, 27)
    fun setQobuzQuality(quality: Int) = Prefs.putInt(KEY_QOBUZ_QUALITY, quality)

    // Tidal
    fun getTidalResolverEndpoints(): String = Prefs.getString(KEY_TIDAL_RESOLVER_ENDPOINTS, "") ?: ""
    fun setTidalResolverEndpoints(endpoints: String) = Prefs.putString(KEY_TIDAL_RESOLVER_ENDPOINTS, endpoints.trim())

    fun getTidalAudioQuality(): com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality {
        val raw = Prefs.getString(KEY_TIDAL_AUDIO_QUALITY, com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality.AAC_320.name)
        return try {
            com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality.valueOf(raw ?: com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality.AAC_320.name)
        } catch (_: Exception) {
            com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality.AAC_320
        }
    }
    fun setTidalAudioQuality(quality: com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality) =
        Prefs.putString(KEY_TIDAL_AUDIO_QUALITY, quality.name)

    fun getTidalCookie(): String = Prefs.getString(KEY_TIDAL_COOKIE, "") ?: ""
    fun setTidalCookie(cookie: String) = Prefs.putString(KEY_TIDAL_COOKIE, cookie.trim())

    // Deezer
    fun getDeezerResolverUrl(): String = Prefs.getString(KEY_DEEZER_RESOLVER_URL, com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProvider.DEFAULT_RESOLVER_URL) ?: com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProvider.DEFAULT_RESOLVER_URL
    fun setDeezerResolverUrl(url: String) = Prefs.putString(KEY_DEEZER_RESOLVER_URL, url.trim())

    fun getDeezerAudioQuality(): com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality {
        val raw = Prefs.getString(KEY_DEEZER_AUDIO_QUALITY, com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.MP3_128.name)
        return try {
            com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.valueOf(raw ?: com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.MP3_128.name)
        } catch (_: Exception) {
            com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.MP3_128
        }
    }
    fun setDeezerAudioQuality(quality: com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality) =
        Prefs.putString(KEY_DEEZER_AUDIO_QUALITY, quality.name)

    fun getDeezerFastMode(): Boolean = Prefs.getBoolean(KEY_DEEZER_FAST_MODE, false)
    fun setDeezerFastMode(fastMode: Boolean) = Prefs.putBoolean(KEY_DEEZER_FAST_MODE, fastMode)

    fun getDeezerProxyMode(): com.alananasss.kittytune.audio.providers.deezer.DeezerProxyMode {
        val raw = Prefs.getString(KEY_DEEZER_PROXY_MODE, com.alananasss.kittytune.audio.providers.deezer.DeezerProxyMode.DIRECT.name)
        return try {
            com.alananasss.kittytune.audio.providers.deezer.DeezerProxyMode.valueOf(raw ?: com.alananasss.kittytune.audio.providers.deezer.DeezerProxyMode.DIRECT.name)
        } catch (_: Exception) {
            com.alananasss.kittytune.audio.providers.deezer.DeezerProxyMode.DIRECT
        }
    }
    fun setDeezerProxyMode(mode: com.alananasss.kittytune.audio.providers.deezer.DeezerProxyMode) =
        Prefs.putString(KEY_DEEZER_PROXY_MODE, mode.name)

    fun getDeezerProxyUrl(): String = Prefs.getString(KEY_DEEZER_PROXY_URL, "") ?: ""
    fun setDeezerProxyUrl(url: String) = Prefs.putString(KEY_DEEZER_PROXY_URL, url.trim())

    fun getDeezerCookie(): String = Prefs.getString(KEY_DEEZER_COOKIE, "") ?: ""
    fun setDeezerCookie(cookie: String) = Prefs.putString(KEY_DEEZER_COOKIE, cookie.trim())

    fun getDeezerUseAccount(): Boolean = Prefs.getBoolean(KEY_DEEZER_USE_ACCOUNT, true)
    fun setDeezerUseAccount(useAccount: Boolean) = Prefs.putBoolean(KEY_DEEZER_USE_ACCOUNT, useAccount)
}

const val RIGHT_PANEL_MIN_WIDTH = 280f
const val RIGHT_PANEL_MAX_WIDTH = 440f
const val RIGHT_PANEL_DEFAULT_WIDTH = 340f

/** One row of the sidebar's navigation: which destination, and whether it is shown. */
data class SidebarNavEntry(val key: String, val isVisible: Boolean)

internal fun parseSidebarNavLayout(raw: String?, legacyHidden: Set<String>): List<SidebarNavEntry> {
    val known = PlayerPreferences.SIDEBAR_NAV_ITEMS + PlayerPreferences.SIDEBAR_NAV_EXTRAS
    val stored = raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { token ->
        val key = token.removePrefix("!")
        if (key in known) SidebarNavEntry(key, isVisible = !token.startsWith("!")) else null
    }.distinctBy { it.key }
    val missing = known.filter { key -> stored.none { it.key == key } }.map { key ->
        SidebarNavEntry(key, isVisible = key in PlayerPreferences.SIDEBAR_NAV_ITEMS && key !in legacyHidden)
    }
    val (home, rest) = missing.partition { it.key == PlayerPreferences.SIDEBAR_NAV_HOME }
    val layout = home + stored + rest
    // Never nothing at all: with every row off the sidebar would have no way anywhere.
    return if (layout.none { it.isVisible }) layout.map { if (it.key == PlayerPreferences.SIDEBAR_NAV_HOME) it.copy(isVisible = true) else it } else layout
}
