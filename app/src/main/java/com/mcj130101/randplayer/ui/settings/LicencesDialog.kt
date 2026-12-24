package com.mcj130101.randplayer.ui.settings

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mcj130101.randplayer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** The notices the bundled libraries ask for, from assets/licences.txt. Update that file when a library is added. */
@Composable
fun LicencesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val paragraphs by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            try {
                context.assets.open("licences.txt").bufferedReader().use { it.readText() }
                    .split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }
            } catch (e: IOException) {
                Log.e("Licences", "licences.txt is unreadable", e)
                listOf(context.getString(R.string.licences_failed, e.message.orEmpty()))
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.licences)) },
        text = {
            SelectionContainer {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(paragraphs) { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}
