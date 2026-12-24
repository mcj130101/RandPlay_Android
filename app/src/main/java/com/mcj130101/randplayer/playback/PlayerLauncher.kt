package com.mcj130101.randplayer.playback

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Parcelable
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.SecureCredentialStore
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SmbStreamServer
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.domain.model.PlayerSelectionMode
import com.mcj130101.randplayer.player.PlayerActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** An installed app that can play video. */
data class VideoPlayerApp(val packageName: String, val label: String)

/** Turns a prepared [PlaybackSource] into the right Intent for the chosen player setting. */
@Singleton
class PlayerLauncher @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val streamServer: SmbStreamServer,
    private val smbContextProvider: SmbContextProvider,
    private val credentialStore: SecureCredentialStore
) {
    /**
     * Starts playback. [context] should be an Activity when available.
     * @return null on success, or the error that prevented launching.
     */
    suspend fun launch(context: Context, source: PlaybackSource, settings: AppSettings): PlayError? {
        if (settings.playerSelectionMode == PlayerSelectionMode.BUILT_IN) {
            context.startActivity(builtInIntent(context, source.video.id))
            return null
        }

        val intent = externalIntent(source, settings) ?: run {
            context.startActivity(builtInIntent(context, source.video.id))
            return null
        }
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            when (settings.playerSelectionMode) {
                PlayerSelectionMode.SPECIFIC_APP -> {
                    val pkg = settings.preferredPlayerPackage
                    if (pkg != null && isInstalled(pkg)) {
                        context.startActivity(Intent(intent).setPackage(pkg))
                    } else {
                        // Chosen app missing/uninstalled: let the user choose instead of failing silently.
                        context.startActivity(chooser(context, intent, source))
                    }
                }
                PlayerSelectionMode.ASK_EVERY_TIME -> context.startActivity(chooser(context, intent, source))
                else -> context.startActivity(intent)
            }
            null
        } catch (e: ActivityNotFoundException) {
            // No external player can open it: fall back to the built-in player.
            context.startActivity(builtInIntent(context, source.video.id))
            null
        } catch (e: SecurityException) {
            PlayError.NO_PLAYER_APP
        }
    }

    /**
     * True when [source] will be streamed to another player app and its notification, with the Stop button,
     * would stay hidden because Android's notification permission was neither given nor asked for yet.
     */
    fun shouldAskForNotifications(source: PlaybackSource, settings: AppSettings): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            source is PlaybackSource.Smb &&
            settings.playerSelectionMode != PlayerSelectionMode.BUILT_IN &&
            settings.secureStreaming &&
            !settings.notificationsAsked &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun builtInIntent(context: Context, videoId: String): Intent =
        Intent(context, PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_VIDEO_ID, videoId)
            .apply { if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    private suspend fun externalIntent(source: PlaybackSource, settings: AppSettings): Intent? {
        val title = source.video.fileName
        val (uri, mime) = when (source) {
            is PlaybackSource.Local -> source.uri to (appContext.contentResolver.getType(source.uri) ?: mimeFor(title))
            is PlaybackSource.Smb -> {
                val url = if (settings.secureStreaming) {
                    StreamingService.start(appContext)
                    // Setting up the connection looks up this device's own address, which Android forbids on the main thread.
                    withContext(Dispatchers.IO) {
                        streamServer.register(source.smbUrl, smbContextProvider.contextForSource(source.source), title)
                    }
                } else {
                    smbUrlWithCredentials(source)
                }
                Uri.parse(url) to mimeFor(title)
            }
        }
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Widely supported title extras (VLC, MX-style players, mpv...)
            putExtra("title", title)
            putExtra(Intent.EXTRA_TITLE, title)
        }
    }

    /** Legacy mode (secure streaming off): smb://user:pass@host/... — exposes the password to the player. */
    private suspend fun smbUrlWithCredentials(source: PlaybackSource.Smb): String = withContext(Dispatchers.IO) {
        val cred = source.source.credentialId?.let { credentialStore.getCredential(it) } ?: return@withContext source.smbUrl
        val userInfo = buildString {
            if (!cred.domain.isNullOrBlank()) append(Uri.encode(cred.domain)).append(';')
            append(Uri.encode(cred.username)).append(':').append(Uri.encode(cred.password))
        }
        source.smbUrl.replaceFirst("smb://", "smb://$userInfo@")
    }

    private fun chooser(context: Context, intent: Intent, source: PlaybackSource): Intent {
        val chooser = Intent.createChooser(intent, context.getString(R.string.open_video_with))
        // Offer our built-in player first, and hide our generic VIEW handler to avoid a duplicate.
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf<Parcelable>(builtInIntent(context, source.video.id)))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            chooser.putExtra(
                Intent.EXTRA_EXCLUDE_COMPONENTS,
                arrayOf(ComponentName(context, PlayerActivity::class.java))
            )
        }
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return chooser
    }

    private fun isInstalled(pkg: String): Boolean = try {
        appContext.packageManager.getPackageInfo(pkg, 0); true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Apps that can open videos (excluding ourselves), for the "Specific app" picker. */
    fun installedVideoPlayers(): List<VideoPlayerApp> {
        val pm = appContext.packageManager
        val probes = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("http://127.0.0.1/v.mp4"), "video/mp4"),
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://x/v.mp4"), "video/*")
        )
        return probes.flatMap { probe ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            }
        }
            .map { it.activityInfo }
            .filter { it.packageName != appContext.packageName }
            .distinctBy { it.packageName }
            .map { VideoPlayerApp(it.packageName, it.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    fun appLabel(pkg: String?): String? = pkg?.let {
        try {
            val pm = appContext.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun mimeFor(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mkv" -> "video/x-matroska"
            "ts", "m2ts" -> "video/mp2t"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/*"
        }
    }
}
