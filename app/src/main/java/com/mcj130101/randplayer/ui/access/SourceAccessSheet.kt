package com.mcj130101.randplayer.ui.access

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.smb.SourceAccess
import com.mcj130101.randplayer.data.smb.SourceProblem
import com.mcj130101.randplayer.util.SourceLocation
import kotlinx.coroutines.flow.first

/** Walks the user through whatever [problem] stops the source from opening. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceAccessSheet(
    sourceId: String,
    problem: SourceProblem,
    onResolved: () -> Unit,
    onDismiss: () -> Unit
) {
    val viewModel: SourceAccessViewModel = hiltViewModel(key = "access-$sourceId")
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnResolved by rememberUpdatedState(onResolved)
    LaunchedEffect(sourceId, problem) {
        viewModel.load(sourceId, problem)
        viewModel.uiState.first { it.resolved }
        currentOnResolved()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            val name = state.source?.name.orEmpty()
            when (state.problem) {
                SourceProblem.LOCAL_NETWORK -> LocalNetworkStep(name, state, viewModel)
                SourceProblem.SIGN_IN -> SignInStep(name, state, viewModel)
                SourceProblem.FOLDER -> FolderStep(name, state, viewModel)
                null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp).size(24.dp))
            }
        }
    }
}

@Composable
private fun StepHeader(problem: SourceProblem, title: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            when (problem) {
                SourceProblem.SIGN_IN -> Icons.Rounded.Lock
                SourceProblem.LOCAL_NETWORK -> Icons.Rounded.Lan
                SourceProblem.FOLDER -> Icons.Rounded.FolderOpen
            },
            contentDescription = null,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(6.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ErrorText(error: String?) {
    if (error == null) return
    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun PrimaryButton(text: String, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(46.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.access_connecting))
        } else Text(text)
    }
}

/** Asks for the local network permission; [onResult] gets false if Android refused, possibly without asking. */
@Composable
fun rememberLocalNetworkRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onResult(granted || SourceAccess.hasLocalNetworkPermission(context))
    }
    return {
        if (SourceAccess.hasLocalNetworkPermission(context)) onResult(true)
        else launcher.launch(SourceAccess.LOCAL_NETWORK_PERMISSION)
    }
}

fun Activity.openAppSettings() {
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}

@Composable
private fun LocalNetworkStep(name: String, state: SourceAccessUiState, viewModel: SourceAccessViewModel) {
    val activity = LocalActivity.current
    val deniedText = stringResource(R.string.access_network_denied)
    var denied by remember { mutableStateOf(false) }
    val request = rememberLocalNetworkRequest { granted ->
        denied = !granted
        if (granted) viewModel.onLocalNetworkGranted() else viewModel.showError(deniedText)
    }
    StepHeader(
        SourceProblem.LOCAL_NETWORK,
        stringResource(R.string.access_network_title),
        stringResource(R.string.access_network_text, name)
    )
    ErrorText(state.error)
    PrimaryButton(stringResource(R.string.access_network_allow), busy = state.checking, onClick = request)
    if (denied) {
        TextButton(onClick = { activity?.openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.access_open_settings))
        }
    }
}

@Composable
private fun SignInStep(name: String, state: SourceAccessUiState, viewModel: SourceAccessViewModel) {
    // The password is deliberately not saveable: it must not end up in the saved instance state.
    var username by rememberSaveable(state.source?.id) { mutableStateOf(state.username) }
    var password by remember(state.source?.id) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var includeSiblings by rememberSaveable { mutableStateOf(true) }
    val submit = { viewModel.signIn(username, password, asGuest = false, includeSiblings = includeSiblings) }

    StepHeader(
        SourceProblem.SIGN_IN,
        stringResource(R.string.access_sign_in_title, name),
        stringResource(R.string.access_sign_in_text, state.server)
    )
    OutlinedTextField(
        value = username,
        onValueChange = { username = it },
        label = { Text(stringResource(R.string.access_username)) },
        singleLine = true,
        enabled = !state.checking,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Username }
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text(stringResource(R.string.access_password)) },
        singleLine = true,
        enabled = !state.checking,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (username.isNotBlank()) submit() }),
        trailingIcon = {
            IconButton(onClick = { showPassword = !showPassword }) {
                Icon(
                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(if (showPassword) R.string.access_hide_password else R.string.access_show_password),
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password }
    )
    if (state.siblings.isNotEmpty()) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = includeSiblings, role = Role.Checkbox, onValueChange = { includeSiblings = it })
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(checked = includeSiblings, onCheckedChange = null)
            Text(
                pluralStringResource(R.plurals.access_use_for_others, state.siblings.size, state.siblings.size),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    } else Spacer(Modifier.height(14.dp))
    ErrorText(state.error)
    PrimaryButton(stringResource(R.string.access_sign_in), busy = state.checking, enabled = username.isNotBlank(), onClick = submit)
    TextButton(
        onClick = { viewModel.signIn("", "", asGuest = true, includeSiblings = includeSiblings) },
        enabled = !state.checking,
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.access_guest)) }
}

@Composable
private fun FolderStep(name: String, state: SourceAccessUiState, viewModel: SourceAccessViewModel) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::onFolderPicked)
    }
    val location = state.source?.location.orEmpty()
    StepHeader(
        SourceProblem.FOLDER,
        stringResource(R.string.access_folder_title),
        stringResource(R.string.access_folder_text, name, SourceLocation.readable(location))
    )
    ErrorText(state.error)
    PrimaryButton(stringResource(R.string.access_folder_choose), busy = state.checking) {
        launcher.launch(Uri.parse(location))
    }
}
