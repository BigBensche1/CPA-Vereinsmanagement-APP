package de.cpa.verein.ui.components

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import org.junit.Assert.assertTrue

/**
 * Scrolls the list [listTag] to its end and checks that the item [lastItemTag] ends above the FAB
 * [fabTag] (SPEC-ui-polish B: FAB clearance).
 */
fun ComposeContentTestRule.assertLastItemAboveFab(
    listTag: String,
    lastIndex: Int,
    lastItemTag: String,
    fabTag: String,
) {
    onNodeWithTag(listTag).performScrollToIndex(lastIndex)
    waitForIdle()
    val item = onNodeWithTag(lastItemTag).getUnclippedBoundsInRoot()
    val fab = onNodeWithTag(fabTag).getUnclippedBoundsInRoot()
    assertTrue("last item ends at ${item.bottom}, FAB starts at ${fab.top}", item.bottom <= fab.top)
}
