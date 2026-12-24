package com.mcj130101.randplayer.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mcj130101.randplayer.R

/** Shown once, before Android's own prompt: why streaming to another player app has a notification. */
@Composable
fun StreamingNotificationDialog(onContinue: () -> Unit, onSkip: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(stringResource(R.string.notif_reason_title)) },
        text = { Text(stringResource(R.string.notif_reason_text)) },
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(R.string.notif_reason_continue)) } },
        dismissButton = { TextButton(onClick = onSkip) { Text(stringResource(R.string.notif_reason_skip)) } }
    )
}
