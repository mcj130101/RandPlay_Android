package com.mcj130101.randplayer.domain.model

enum class RandomMode {
    UNIFORM,
    WEIGHTED,
    SMART_SHUFFLE,
    RANDOM_FOLDER
}

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK
}

enum class PlayerSelectionMode {
    BUILT_IN,
    ASK_EVERY_TIME,
    SYSTEM_DEFAULT,
    SPECIFIC_APP
}

data class AppSettings(
    val randomMode: RandomMode = RandomMode.UNIFORM,
    val smartShuffleHistoryLimit: Int = 50,
    val playOnShakeEnabled: Boolean = true,

    // Dice filters
    val diceFavoritesOnly: Boolean = false,
    val diceUnwatchedOnly: Boolean = false,
    val diceSourceIds: Set<String> = emptySet(),

    // Sync
    val autoSyncEnabled: Boolean = true,
    val syncIntervalHours: Int = 6,
    val syncWifiOnly: Boolean = true,
    val syncWhileCharging: Boolean = false,
    val syncBeforePlayback: Boolean = false,
    val supportedExtensions: List<String> = listOf(
        "mp4", "mkv", "avi", "mov", "webm", "m4v", "mpeg", "mpg", "ts", "m2ts", "3gp", "flv", "wmv"
    ),

    // Playback
    val preferredPlayerPackage: String? = null,
    val playerSelectionMode: PlayerSelectionMode = PlayerSelectionMode.BUILT_IN,
    /** Stream SMB videos to external players through a local proxy instead of an smb:// URL
     *  with the password embedded in it. */
    val secureStreaming: Boolean = true,
    /** The reason for the streaming notification was shown once; it is never shown again. */
    val notificationsAsked: Boolean = false,
    val resumePlayback: Boolean = true,
    val autoPlayNextRandom: Boolean = false,
    /** Built-in player: close and return to the previous screen when a video ends. */
    val closePlayerOnEnd: Boolean = false,
    val backgroundPlayback: Boolean = false,
    val hardwareDecoding: Boolean = true,
    /** Built-in player: turn off all separate overlay tracks (subtitles, captions, image overlays). */
    val hideOverlays: Boolean = false,
    /** Built-in player: clock and battery level in the top bar. */
    val playerShowClock: Boolean = true,
    /** Built-in player: show time left instead of the total length. */
    val playerShowRemaining: Boolean = false,
    /** Built-in player: blurred copy of the picture fills the black bars. */
    val playerAmbientMode: Boolean = false,
    /** Built-in player: swipe up / down in the middle of the screen for next / previous video. */
    val playerSwipeVideos: Boolean = true,
    /** Built-in player: going back while a video plays keeps it in a small player in the app. */
    val playerMiniPlayer: Boolean = true,
    /** Built-in player: main controls near the bottom in portrait, within thumb reach. */
    val playerOneHanded: Boolean = false,
    /** Built-in player: buttons the user turned off (see PlayerButton). */
    val playerHiddenButtons: Set<String> = emptySet(),
    /** Built-in player: last brightness set with the swipe gesture (0..1); -1 = system brightness. */
    val playerBrightness: Float = -1f,
    /** Built-in player: last volume boost (0..1 = +0..+100 %). */
    val playerVolumeBoost: Float = 0f,
    val seekStepSeconds: Int = 10,
    /** Quick skip presses within this many ms are combined into one seek; 0 = seek on every press. */
    val skipDebounceMs: Int = 350,
    /** Disk cache for share videos, in MB; 0 = off. */
    val networkCacheMb: Int = 512,
    /** Keep downloading the whole network video into the cache while it plays (instant seeks). */
    val downloadWhilePlaying: Boolean = false,

    // Appearance
    /** Liked / History shown as a thumbnail grid instead of a list. */
    val libraryGridView: Boolean = false,
    val theme: AppTheme = AppTheme.SYSTEM,
    val dynamicColor: Boolean = false,
    val amoledBlack: Boolean = true,
    val accentColorHex: String = "#3B82F6" // Default: Blue 500
)
