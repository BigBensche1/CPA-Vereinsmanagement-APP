package de.cpa.verein.feature.tokens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.MemberTokensDto
import de.cpa.verein.core.network.TokenBalancesDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun TokenOverviewScreen(
    onBack: () -> Unit,
    onOpenMember: (MemberTokensDto) -> Unit,
    tokens: TokenChipState?,
    viewModel: TokenOverviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    TokenOverviewContent(state, onBack, viewModel::reload, onOpenMember, tokens)
}

/** Vorstand/Kassenwart: every member's tokens, highest balance first, with club totals. No hours. */
@Composable
fun TokenOverviewContent(
    state: LoadUiState<TokenBalancesDto>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenMember: (MemberTokensDto) -> Unit,
    tokens: TokenChipState? = null,
) {
    CpaScaffold(title = stringResource(R.string.tokens_overview_title), tokens = tokens, onBack = onBack) { padding ->
        LoadedList(state, padding, onRetry) { balances ->
            item {
                CpaListTile(title = stringResource(R.string.tokens_club_total)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                        Stat(
                            R.string.tokens_earned,
                            balances.totals.earned.toString(),
                            "tokens_total_earned",
                            Modifier.weight(1f),
                        )
                        Stat(
                            R.string.tokens_spent,
                            balances.totals.spent.toString(),
                            "tokens_total_spent",
                            Modifier.weight(1f),
                        )
                        Stat(
                            R.string.tokens_balance_label,
                            balances.totals.balance.toString(),
                            "tokens_total_balance",
                            Modifier.weight(1f),
                        )
                    }
                }
            }
            items(balances.members, key = { it.memberId }) { member -> MemberTile(member, onOpenMember) }
        }
    }
}

@Composable
private fun MemberTile(
    member: MemberTokensDto,
    onOpen: (MemberTokensDto) -> Unit,
) {
    CpaListTile(
        title = member.displayName,
        subtitle =
            listOfNotNull(
                stringResource(R.string.tokens_member_line, member.earned, member.spent),
                if (member.status == "deactivated") stringResource(R.string.status_deactivated) else null,
            ).joinToString(" · "),
        onClick = { onOpen(member) },
        modifier = Modifier.testTag("tokens_member_${member.memberId}"),
        trailing = {
            Text(
                member.balance.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = if (member.balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        },
    )
}

@Composable
fun MemberTokensScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: MemberTokensViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    MemberTokensContent(viewModel.route.memberName, state, onBack, viewModel::reload, tokens)
}

/** One member's tokens for Vorstand/Kassenwart; hours per month only appear for the Vorstand. */
@Composable
fun MemberTokensContent(
    memberName: String,
    state: TokensUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
) {
    CpaScaffold(title = memberName, tokens = tokens, onBack = onBack) { padding ->
        LoadedList(state, padding, onRetry) { overview -> tokenOverview(overview) }
    }
}
