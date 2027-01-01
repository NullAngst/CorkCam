package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.R
import io.github.nullangst.corkcam.ui.FinderColors

/**
 * The list both trays use: across under an upright frame, down beside a
 * sideways one. The last tile opens every look option there is.
 */
@Composable
fun TrayList(
    vertical: Boolean,
    selected: Int,
    lookName: String,
    onLook: () -> Unit,
    modifier: Modifier,
    count: Int,
    tile: @Composable (Int) -> Unit,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 3).coerceAtLeast(0))
    val description = "Look mode: $lookName. All look options"
    if (vertical) {
        LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(count) { tile(it) }
            item {
                TrayRow(description, false, onLook, Modifier.size(134.dp, 56.dp)) {
                    LookIcon(Modifier.size(52.dp, 28.dp))
                    TwoLines("Mode", lookName, FinderColors.Cream)
                }
            }
        }
    } else {
        LazyRow(modifier, state, contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(count) { tile(it) }
            item {
                TrayColumn(description, false, onLook, Modifier.size(72.dp, 100.dp), Alignment.Start) {
                    LookIcon(Modifier.size(56.dp))
                    TwoLines("Mode", lookName, FinderColors.Cream)
                }
            }
        }
    }
}

@Composable
private fun LookIcon(modifier: Modifier) {
    Icon(painterResource(R.drawable.ic_finder_settings), contentDescription = null, tint = FinderColors.Cream, modifier = modifier)
}

@Composable
fun TrayRow(description: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.pickable(description, selected, onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun TrayColumn(description: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, align: Alignment.Horizontal, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.pickable(description, selected, onClick),
        horizontalAlignment = align,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

private fun Modifier.pickable(description: String, selected: Boolean, onClick: () -> Unit) =
    clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {
        contentDescription = description
        this.selected = selected
    }
