package de.cpa.verein.feature.tokens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.PokerChip
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

/** Placeholder token overview until the cpa-tokens module: balance and how tokens are earned. */
@Composable
fun TokensContent(
    balance: Int,
    onBack: () -> Unit,
) {
    CpaScaffold(
        title = stringResource(R.string.tokens_title),
        tokens = TokenChipState(balance, onClick = null),
        onBack = onBack,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(CpaDimens.ScreenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            PokerChip(size = 120.dp)
            Text(
                balance.toString(),
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.testTag("tokens_balance"),
            )
            Text(stringResource(R.string.tokens_unit), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.tokens_coming),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
