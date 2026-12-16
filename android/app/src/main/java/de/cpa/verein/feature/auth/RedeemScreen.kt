package de.cpa.verein.feature.auth

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R

@Composable
fun RedeemScreen(
    onBack: () -> Unit,
    viewModel: RedeemViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RedeemContent(
        state = state,
        onGuestChange = viewModel::onGuestChange,
        onNameChange = viewModel::onNameChange,
        onCodeChange = viewModel::onCodeChange,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onPasswordRepeatChange = viewModel::onPasswordRepeatChange,
        onSubmit = viewModel::submit,
        onBack = onBack,
    )
}

@Composable
fun RedeemContent(
    state: RedeemUiState,
    onCodeChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordRepeatChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    onGuestChange: (Boolean) -> Unit = {},
    onNameChange: (String) -> Unit = {},
) {
    AuthForm(title = R.string.redeem_title, error = state.error) {
        Text(stringResource(R.string.redeem_hint), style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.guest,
                onCheckedChange = onGuestChange,
                modifier = Modifier.testTag("redeem_guest"),
            )
            Text(stringResource(R.string.redeem_guest), style = MaterialTheme.typography.bodyMedium)
        }
        AuthTextField(state.code, onCodeChange, R.string.field_code, "redeem_code")
        if (state.guest) AuthTextField(state.name, onNameChange, R.string.field_name, "redeem_name")
        AuthTextField(
            state.email,
            onEmailChange,
            R.string.field_email,
            "redeem_email",
            keyboardType = KeyboardType.Email,
        )
        AuthTextField(state.password, onPasswordChange, R.string.field_password, "redeem_password", password = true)
        AuthTextField(
            state.passwordRepeat,
            onPasswordRepeatChange,
            R.string.field_password_repeat,
            "redeem_password_repeat",
            password = true,
        )
        SubmitButton(R.string.action_redeem, state.submitting, "redeem_submit", onSubmit)
        TextButton(onClick = onBack) { Text(stringResource(R.string.action_to_login)) }
    }
}
