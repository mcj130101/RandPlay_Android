package com.mcj130101.randplayer.ui.access

import android.content.Context
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.smb.SourceAccess
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Explains a failed connection to [server] in words the user can act on. */
fun Context.smbErrorText(error: Throwable, server: String, asGuest: Boolean): String {
    val causes = generateSequence(error) { it.cause }.take(8).toList()
    val message = causes.joinToString(" ") { it.message.orEmpty() }
    return when {
        SourceAccess.isAuthError(error) ->
            getString(if (asGuest) R.string.smb_error_guest else R.string.smb_error_password, server)
        causes.any { it is FileNotFoundException } -> getString(R.string.smb_error_missing_folder, server)
        causes.any {
            it is kotlinx.coroutines.TimeoutCancellationException || it is SocketTimeoutException ||
                it is jcifs.util.transport.ConnectionTimeoutException
        } || message.contains("timed out", ignoreCase = true) -> getString(R.string.smb_error_timeout, server)
        causes.any { it is UnknownHostException } -> getString(R.string.smb_error_unknown_host, server)
        causes.any { it is ConnectException || it is NoRouteToHostException } -> getString(R.string.smb_error_refused, server)
        else -> getString(R.string.smb_error_generic, server)
    }
}
