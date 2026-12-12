package com.diy.homeview.screens.nowplaying

import com.diy.homeview.R
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.kit.Placeholder
import com.diy.homeview.ui.kit.ListRow
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.Sheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.diy.homeview.data.media.NowPlayingRepository
import com.diy.homeview.data.media.OutputDevice
import com.diy.homeview.data.media.QueueItem
import com.diy.homeview.ui.theme.HvType

/** Up next. Reads the queue once when it opens. */
@Composable
fun QueuePanel(repo: NowPlayingRepository, onClose: () -> Unit) {
    val items by produceState<List<QueueItem>?>(null, repo) { value = repo.queue() }
    val ink = LocalRoles.current.inkSecondary
    val empty = stringResource(R.string.np_nothing_queued)
    ListPanel(stringResource(R.string.np_up_next), onClose) {
        val list = items
        when {
            list == null -> item { LoadingRows() }
            list.isEmpty() -> item { Text(empty, style = HvType.body.copy(color = ink)) }
            else -> items(list.size) { i -> ListRow(list[i].title, detail = list[i].artist) }
        }
    }
}

/** Output devices. Tap one to move playback to it. */
@Composable
fun DevicesPanel(repo: NowPlayingRepository, onClose: () -> Unit) {
    val devices by produceState<List<OutputDevice>?>(null, repo) { value = repo.devices() }
    val ink = LocalRoles.current.inkSecondary
    val empty = stringResource(R.string.np_no_devices)
    ListPanel(stringResource(R.string.np_play_on), onClose) {
        val list = devices
        when {
            list == null -> item { LoadingRows() }
            list.isEmpty() -> item { Text(empty, style = HvType.body.copy(color = ink)) }
            else -> items(list.size) { i ->
                val device = list[i]
                ListRow(
                    device.name,
                    selected = device.isActive,
                    onClick = {
                        repo.transferTo(device.id)
                        onClose()
                    },
                )
            }
        }
    }
}

/** Three static bars where the rows will arrive. */
@Composable
private fun LoadingRows() {
    Column(verticalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
        LoadingBarWidths.forEach { Placeholder(width = it, height = LoadingBarHeight) }
    }
}

/** Uneven widths so the placeholders read as rows of text. */
private val LoadingBarWidths = listOf(320.dp, 240.dp, 280.dp)
private val LoadingBarHeight = 24.dp

/** A centred panel: see [Sheet]. */
@Composable
private fun ListPanel(title: String, onClose: () -> Unit, content: LazyListScope.() -> Unit) {
    Sheet(title, onClose) { LazyColumn(content = content) }
}

