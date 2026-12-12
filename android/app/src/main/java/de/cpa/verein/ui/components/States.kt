package de.cpa.verein.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.ui.theme.CpaDimens

@Composable
private fun CenteredState(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize().padding(CpaDimens.ScreenPadding), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            content()
        }
    }
}

/** Shown while a screen loads its data: three placeholder tiles in the CPA tile shape. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.state_loading)
    val pulse by rememberInfiniteTransition(label = "loading").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
        label = "pulse",
    )
    Column(
        modifier
            .fillMaxSize()
            .padding(CpaDimens.ScreenPadding)
            .clearAndSetSemantics { contentDescription = description }
            .testTag("state_loading"),
        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
    ) {
        repeat(PLACEHOLDER_TILES) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(PlaceholderHeight)
                    .alpha(pulse)
                    .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium),
            )
        }
    }
}

private const val PLACEHOLDER_TILES = 3
private const val PULSE_MILLIS = 700
private val PlaceholderHeight = 72.dp

/** Shown when a list has no entries yet. */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
) {
    CenteredState(modifier.testTag("state_empty")) {
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Shown when loading failed; [onRetry] adds a "Erneut versuchen" button. */
@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    CenteredState(modifier.testTag("state_error")) {
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
    }
}
