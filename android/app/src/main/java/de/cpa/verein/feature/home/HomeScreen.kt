package de.cpa.verein.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.MeResponse

/** Placeholder until the tile home screen (module app-shell). */
@Composable
fun HomeContent(
    me: MeResponse,
    onLogout: () -> Unit,
    onOpenMembers: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
) {
    val roleNames =
        me.roles.map { role ->
            when (role) {
                "VORSTAND" -> stringResource(R.string.role_vorstand)
                "KASSENWART" -> stringResource(R.string.role_kassenwart)
                else -> stringResource(R.string.role_mitglied)
            }
        }
    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.home_greeting, me.displayName),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                stringResource(R.string.home_roles, roleNames.joinToString(", ")),
                modifier = Modifier.testTag("home_roles"),
            )
            OutlinedButton(onClick = onOpenProfile, modifier = Modifier.testTag("home_profile")) {
                Text(stringResource(R.string.profile_title))
            }
            if ("members.manage" in me.permissions) {
                Button(onClick = onOpenMembers, modifier = Modifier.testTag("home_members")) {
                    Text(stringResource(R.string.members_manage))
                }
            }
            OutlinedButton(onClick = onLogout, modifier = Modifier.testTag("home_logout")) {
                Text(stringResource(R.string.action_logout))
            }
        }
    }
}
