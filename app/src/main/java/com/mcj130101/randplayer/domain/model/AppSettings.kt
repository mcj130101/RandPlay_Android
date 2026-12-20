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
    val resumePlayback: Boolean = true,
    val autoPlayNextRandom: Boolean = false,
    /** Built-in player: close and return to the previous screen when a video ends. */
    val closePlayerOnEnd: Boolean = false,
    val backgroundPlayback: Boolean = false,
    val hardwareDecoding: Boolean = true,
    val seekStepSeconds: Int = 10,

    // Appearance
    /** Liked / History shown as a thumbnail grid instead of a list. */
    val libraryGridView: Boolean = false,
    val theme: AppTheme = AppTheme.SYSTEM,
    val dynamicColor: Boolean = false,
    val amoledBlack: Boolean = true,
    val accentColorHex: String = "#3B82F6" // Default: Blue 500
)
