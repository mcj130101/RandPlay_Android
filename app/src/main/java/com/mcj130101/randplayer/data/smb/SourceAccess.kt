package com.mcj130101.randplayer.data.smb

import com.mcj130101.randplayer.data.local.entity.SyncStatus
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.mcj130101.randplayer.data.local.SecureCredentialStore
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Something only the user can fix before a source works again. Typical after a restore or a
 * reinstall: sources come back, but passwords, permissions and folder grants never do.
 *
 * [code] is stored as the source's lastSyncError, so lists can show the reason.
 */
enum class SourceProblem(val code: String) {
    SIGN_IN("Sign-in needed"),
    LOCAL_NETWORK("Local network access needed"),
    FOLDER("Folder access needed");

    companion object {
        fun fromCode(code: String?): SourceProblem? = entries.firstOrNull { it.code == code }
    }
}

class SourceAccessException(val problem: SourceProblem) : IOException(problem.code)

@Singleton
class SourceAccess @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val credentialStore: SecureCredentialStore
) {
    /** What is known to be missing without connecting, or null if it is worth trying. */
    fun problemOf(source: VideoSourceEntity): SourceProblem? = when {
        source.type == SourceType.LOCAL ->
            SourceProblem.FOLDER.takeUnless { hasFolderGrant(source.location) }
        !hasLocalNetworkPermission(context) && LocalHosts.isLocal(LocalHosts.hostOf(source.location)) ->
            SourceProblem.LOCAL_NETWORK
        isPasswordMissing(source) -> SourceProblem.SIGN_IN
        else -> null
    }

    /** What the user has to fix after [error], or null for ordinary failures (server off, file gone). */
    fun problemOf(source: VideoSourceEntity, error: Throwable): SourceProblem? = when {
        error is SourceAccessException -> error.problem
        source.type == SourceType.LOCAL -> problemOf(source)
        isAuthError(error) -> SourceProblem.SIGN_IN
        // Names that may or may not be on the local network are only diagnosed once they fail.
        !hasLocalNetworkPermission(context) -> SourceProblem.LOCAL_NETWORK
        else -> null
    }

    fun requireAccess(source: VideoSourceEntity) {
        problemOf(source)?.let { throw SourceAccessException(it) }
    }

    /** The source was saved with a password, but this device doesn't have it. */
    fun isPasswordMissing(source: VideoSourceEntity): Boolean =
        source.credentialId != null && credentialStore.getCredential(source.credentialId) == null

    private fun hasFolderGrant(location: String): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.isReadPermission && it.uri.toString() == location }

    companion object {
        const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

        fun hasLocalNetworkPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < 37 ||
                context.checkSelfPermission(LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

        fun isAuthError(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(8).any {
            it is SmbAuthException || (it is SmbException && it.ntStatus in AUTH_STATUSES)
        }

        private val AUTH_STATUSES = setOf(
            0xC0000022.toInt(), // access denied
            0xC000006A.toInt(), // wrong password
            0xC000006D.toInt(), // logon failure
            0xC000006E.toInt(), // account restriction
            0xC0000071.toInt(), // password expired
            0xC0000072.toInt(), // account disabled
            0xC0000234.toInt()  // account locked out
        )
    }
}

/** The last sync or check failed; the dice leaves such sources out. */
val VideoSourceEntity.isFailing: Boolean
    get() = lastSyncStatus == SyncStatus.OFFLINE || lastSyncStatus == SyncStatus.ERROR

/** Short reason why this source's videos can't play right now, for labels on thumbnails; null if they can. */
fun VideoSourceEntity.unavailableLabel(): String? = when {
    !enabled -> "Source off"
    !isFailing -> null
    else -> when (SourceProblem.fromCode(lastSyncError)) {
        SourceProblem.SIGN_IN -> "Sign in"
        SourceProblem.LOCAL_NETWORK, SourceProblem.FOLDER -> "No access"
        null -> if (lastSyncStatus == SyncStatus.OFFLINE) "Offline" else "Unavailable"
    }
}

/** Decides whether an address needs Android 17's local network permission. */
object LocalHosts {
    fun hostOf(location: String): String =
        location.removePrefix("smb://").trimStart('/').substringBefore('/').substringBefore(':').lowercase()

    /** True only when certain; ordinary domain names return false. */
    fun isLocal(host: String): Boolean {
        val parts = host.split('.')
        val ip = parts.mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 0..255 } }
        if (parts.size == 4 && ip.size == 4) {
            val (a, b) = ip
            return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
                (a == 169 && b == 254) || (a == 100 && b in 64..127)
        }
        return host.isNotEmpty() && (parts.size == 1 || host.endsWith(".local"))
    }
}
