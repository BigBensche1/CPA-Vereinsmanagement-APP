package de.cpa.verein.feature.announcements

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.AnnouncementDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.components.tileBrush
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun AnnouncementDetailScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    showAudience: Boolean,
    actions: @Composable (AnnouncementDto) -> Unit = {},
    viewModel: AnnouncementViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    AnnouncementDetailContent(state, onBack, viewModel::reload, tokens, showAudience, actions)
}

/** One post (SPEC-announcements story 2): full text with tappable links, author, "bearbeitet". */
@Composable
fun AnnouncementDetailContent(
    state: LoadUiState<AnnouncementDto>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
    showAudience: Boolean = false,
    actions: @Composable (AnnouncementDto) -> Unit = {},
) {
    val post = state.data
    CpaScaffold(
        title = post?.title ?: stringResource(R.string.info_title),
        tokens = tokens,
        onBack = onBack,
        actions = { if (post != null) actions(post) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                post == null && state.error != null -> ErrorState(stringResource(state.error), onRetry = onRetry)
                post == null -> LoadingState()
                else -> PostBody(post, showAudience)
            }
        }
    }
}

@Composable
private fun PostBody(
    post: AnnouncementDto,
    showAudience: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CpaDimens.ScreenPadding)
            .testTag("info_detail"),
        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(tileBrush(), MaterialTheme.shapes.medium)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(post.title, style = MaterialTheme.typography.titleLarge)
            val meta =
                listOfNotNull(
                    formatPostDay(post.createdAt),
                    post.authorName?.let { stringResource(R.string.info_by, it) },
                    if (post.editedAt != null) stringResource(R.string.info_edited) else null,
                ).joinToString(" · ")
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.testTag("info_meta"),
            )
            if (post.pinned) {
                Text(
                    stringResource(R.string.info_pinned),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                )
            }
            if (showAudience) {
                Text(
                    stringResource(R.string.info_for, audienceLabel(post.audience)),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.testTag("info_detail_audience"),
                )
                Text(
                    stringResource(R.string.info_until, formatUntil(post.visibleUntil)),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (post.expired) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.testTag("info_detail_until"),
                )
            }
        }
        Text(
            linkify(post.body, colors.primary),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("info_body"),
        )
    }
}
