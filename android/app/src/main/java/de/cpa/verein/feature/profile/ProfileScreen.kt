package de.cpa.verein.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.feature.auth.AuthTextField
import de.cpa.verein.feature.auth.SubmitButton
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun ProfileScreen(
    me: MeResponse,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    tokens: TokenChipState?,
    onOpenLegal: (() -> Unit)? = null,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.init(me.displayName) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ProfileContent(
        me = me,
        state = state,
        onBack = onBack,
        onDisplayNameChange = viewModel::onDisplayNameChange,
        onSaveName = viewModel::saveName,
        onCurrentPasswordChange = viewModel::onCurrentPasswordChange,
        onNewPasswordChange = viewModel::onNewPasswordChange,
        onNewPasswordRepeatChange = viewModel::onNewPasswordRepeatChange,
        onChangePassword = viewModel::changePassword,
        onLogout = onLogout,
        tokens = tokens,
        onOpenLegal = onOpenLegal,
    )
}

@Composable
fun ProfileContent(
    me: MeResponse,
    state: ProfileUiState,
    onBack: () -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onSaveName: () -> Unit,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onNewPasswordRepeatChange: (String) -> Unit,
    onChangePassword: () -> Unit,
    onLogout: () -> Unit = {},
    tokens: TokenChipState? = null,
    onOpenLegal: (() -> Unit)? = null,
) {
    CpaScaffold(title = stringResource(R.string.profile_title), tokens = tokens, onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(CpaDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(me.email, style = MaterialTheme.typography.bodyLarge)
            state.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("profile_error"),
                )
            }
            state.info?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("profile_info"),
                )
            }

            Text(stringResource(R.string.profile_name_section), style = MaterialTheme.typography.titleMedium)
            AuthTextField(state.displayName, onDisplayNameChange, R.string.field_name, "profile_name")
            SubmitButton(R.string.action_save, state.busy, "profile_save_name", onSaveName)

            HorizontalDivider()
            Text(stringResource(R.string.profile_password_section), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.profile_password_hint), style = MaterialTheme.typography.bodySmall)
            AuthTextField(
                state.currentPassword,
                onCurrentPasswordChange,
                R.string.field_current_password,
                "profile_current",
                password = true,
            )
            AuthTextField(
                state.newPassword,
                onNewPasswordChange,
                R.string.field_new_password,
                "profile_new",
                password = true,
            )
            AuthTextField(
                state.newPasswordRepeat,
                onNewPasswordRepeatChange,
                R.string.field_password_repeat,
                "profile_new_repeat",
                password = true,
            )
            SubmitButton(R.string.action_change_password, state.busy, "profile_change_password", onChangePassword)

            HorizontalDivider()
            if (onOpenLegal != null) {
                OutlinedButton(
                    onClick = onOpenLegal,
                    modifier = Modifier.fillMaxWidth().testTag("profile_legal"),
                ) { Text(stringResource(R.string.profile_legal)) }
            }
            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth().testTag("profile_logout"),
            ) { Text(stringResource(R.string.action_logout)) }
        }
    }
}
