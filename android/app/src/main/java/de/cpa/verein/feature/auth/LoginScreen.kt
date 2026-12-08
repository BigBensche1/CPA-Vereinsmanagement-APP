package de.cpa.verein.feature.auth

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R

@Composable
fun LoginScreen(
    onRedeemCode: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LoginContent(
        state = state,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSubmit = viewModel::submit,
        onRedeemCode = onRedeemCode,
    )
}

@Composable
fun LoginContent(
    state: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRedeemCode: () -> Unit,
) {
    AuthForm(title = R.string.login_title, error = state.error) {
        AuthTextField(
            state.email,
            onEmailChange,
            R.string.field_email,
            "login_email",
            keyboardType = KeyboardType.Email,
        )
        AuthTextField(state.password, onPasswordChange, R.string.field_password, "login_password", password = true)
        SubmitButton(R.string.action_login, state.submitting, "login_submit", onSubmit)
        TextButton(onClick = onRedeemCode, modifier = Modifier.testTag("login_to_redeem")) {
            Text(stringResource(R.string.action_to_redeem))
        }
    }
}
