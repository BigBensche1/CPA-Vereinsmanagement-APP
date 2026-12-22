package de.cpa.verein.feature.announcements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.AnnouncementDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens
import de.cpa.verein.ui.theme.brand

@Composable
fun AnnouncementsScreen(
    onBack: () -> Unit,
    onOpen: (AnnouncementDto) -> Unit,
    tokens: TokenChipState?,
    showAudience: Boolean,
    onNewPost: (() -> Unit)? = null,
    viewModel: AnnouncementsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    AnnouncementsContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        onLoadMore = viewModel::loadMore,
        onOpen = onOpen,
        tokens = tokens,
        showAudience = showAudience,
        onNewPost = onNewPost,
    )
}

/**
 * Informationen list (SPEC-announcements stories 1, 3, 6): pinned and new posts marked; the
 * Vorstand ([showAudience]) also sees who each post is for and the expired ones under "Abgelaufen".
 */
@Composable
fun AnnouncementsContent(
    state: AnnouncementsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpen: (AnnouncementDto) -> Unit,
    tokens: TokenChipState? = null,
    showAudience: Boolean = false,
    onNewPost: (() -> Unit)? = null,
) {
    CpaScaffold(
        title = stringResource(R.string.info_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            if (onNewPost != null) {
                ExtendedFloatingActionButton(
                    onClick = onNewPost,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.info_new_post)) },
                    modifier = Modifier.testTag("info_new_post"),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val items = state.items
            if (state.loading && items != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            when {
                items == null && state.error != null -> ErrorState(stringResource(state.error), onRetry = onRetry)
                items == null -> LoadingState()
                items.isEmpty() -> EmptyState(stringResource(R.string.info_empty))
                else -> PostList(items, state.nextPage != null, onLoadMore, onOpen, showAudience)
            }
        }
    }
}

@Composable
private fun PostList(
    items: List<AnnouncementDto>,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onOpen: (AnnouncementDto) -> Unit,
    showAudience: Boolean,
) {
    val (active, expired) = items.partition { !it.expired }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("info_list"),
        contentPadding =
            PaddingValues(
                start = CpaDimens.ScreenPadding,
                top = CpaDimens.ScreenPadding,
                end = CpaDimens.ScreenPadding,
                bottom = CpaDimens.FabClearance,
            ),
        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
    ) {
        items(active, key = { it.id }) { PostTile(it, showAudience, onClick = { onOpen(it) }) }
        if (expired.isNotEmpty()) {
            item(key = "expired") {
                Text(
                    stringResource(R.string.info_expired_header),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp).testTag("info_expired_header"),
                )
            }
            items(expired, key = { it.id }) {
                PostTile(it, showAudience, onClick = { onOpen(it) }, modifier = Modifier.alpha(EXPIRED_ALPHA))
            }
        }
        if (hasMore) {
            item(key = "more") {
                TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth().testTag("info_more")) {
                    Text(stringResource(R.string.info_more))
                }
            }
        }
    }
}

/** One post: date header, pinned/new marks, title, author and the first lines. */
@Composable
fun PostTile(
    post: AnnouncementDto,
    showAudience: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    CpaListTile(
        title = formatPostDay(post.createdAt),
        onClick = onClick,
        modifier = modifier.testTag("info_post_${post.id}"),
        trailing = {
            if (post.pinned) {
                Icon(
                    painterResource(R.drawable.ic_push_pin),
                    contentDescription = stringResource(R.string.info_pinned),
                    tint = colors.brand,
                    modifier = Modifier.size(20.dp).testTag("info_pinned_${post.id}"),
                )
            }
        },
        extra = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (post.isNew) {
                        Text(
                            stringResource(R.string.info_new).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            modifier = Modifier.testTag("info_new_${post.id}"),
                        )
                    }
                    Text(post.title, style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    preview(post.body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                )
                if (showAudience) {
                    Text(
                        stringResource(R.string.info_for, audienceLabel(post.audience)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.testTag("info_audience_${post.id}"),
                    )
                }
            }
        },
    )
}

/** "Mitglieder + Gäste". */
@Composable
fun audienceLabel(keys: List<String>): String = Audience.of(keys).map { stringResource(it.label) }.joinToString(" + ")

private const val EXPIRED_ALPHA = 0.6f
