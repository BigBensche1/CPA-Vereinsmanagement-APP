package de.cpa.verein.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.feature.legal.LegalDoc
import de.cpa.verein.feature.legal.LegalDocDialog
import de.cpa.verein.feature.legal.PublicLegalViewModel

@Composable
fun LoginScreen(
    onRedeemCode: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
    legalViewModel: PublicLegalViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val legal by legalViewModel.state.collectAsStateWithLifecycle()
    LoginContent(
        state = state,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSubmit = viewModel::submit,
        onRedeemCode = onRedeemCode,
        onOpenLegal = legalViewModel::open,
    )
    // Impressum and Datenschutz without login (SPEC-legal story 2).
    legal.doc?.let { doc ->
        LegalDocDialog(doc, legal.version, onDismiss = legalViewModel::close, loading = legal.loading)
    }
}

@Composable
fun LoginContent(
    state: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRedeemCode: () -> Unit,
    onOpenLegal: (LegalDoc) -> Unit = {},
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
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(LegalDoc.IMPRESSUM, LegalDoc.DATENSCHUTZ).forEach { doc ->
                TextButton(onClick = { onOpenLegal(doc) }, modifier = Modifier.testTag("login_legal_${doc.key}")) {
                    Text(stringResource(doc.title), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
