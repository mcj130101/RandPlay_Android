package com.mcj130101.randplayer.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcj130101.randplayer.R

/** The privacy policy, readable offline, with a link to the page on the website. Keep both in step, and play-store/privacy-policy/index.html too. */
@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val page = stringResource(R.string.privacy_policy_url)
    var noBrowser by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.privacy_policy)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                stringArrayResource(R.array.privacy_policy_sections).forEach { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            section.substringBefore('|'),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(section.substringAfter('|'), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (noBrowser) Text(
                    stringResource(R.string.privacy_policy_no_browser, page),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            TextButton(onClick = {
                noBrowser = try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
                    false
                } catch (e: ActivityNotFoundException) {
                    Log.w("PrivacyPolicy", "Nothing opens $page", e)
                    true
                }
            }) { Text(stringResource(R.string.privacy_policy_online)) }
        }
    )
}
