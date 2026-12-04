package com.example.fitspot.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.fitspot.R
import com.example.fitspot.viewmodel.ResetStatus

@Composable
fun ForgotPasswordDialog(
    initialEmail: String,
    status: ResetStatus?,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var showEmailRequired by rememberSaveable { mutableStateOf(false) }
    val sent = status != null && !status.isError

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.forgot_title)) },
        text = {
            Column {
                Text(stringResource(R.string.forgot_message))
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; showEmailRequired = false },
                    label = { Text(stringResource(R.string.forgot_email_label)) },
                    singleLine = true,
                    enabled = !sent,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                val isError = showEmailRequired || status?.isError == true
                val message = if (showEmailRequired) stringResource(R.string.forgot_email_required) else status?.message
                if (message != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        // Screen readers announce the result without the user having to find it.
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        confirmButton = {
            if (sent) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.forgot_done)) }
            } else {
                TextButton(onClick = {
                    if (email.isBlank()) showEmailRequired = true
                    else onSend(email.trim())
                }) { Text(stringResource(R.string.forgot_send)) }
            }
        },
        dismissButton = {
            if (!sent) TextButton(onClick = onDismiss) { Text(stringResource(R.string.forgot_cancel)) }
        }
    )
}
