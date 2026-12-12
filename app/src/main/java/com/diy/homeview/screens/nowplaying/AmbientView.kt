package com.diy.homeview.screens.nowplaying

import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.R
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diy.homeview.data.media.NowPlayingState
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.theme.HvType

/**
 * Ambient view (landscape): the blurred artwork fills the screen, the sharp artwork (640 dp) sits on the
 * right and a large title and artist at the bottom left. The artwork crossfades slowly when the track changes.
 * Tap anywhere to go back.
 */
private val AmbientArtSize = 640.dp

/** Upright: how far above the middle the artwork sits, to leave room for the title under it. */
private val AmbientUprightLift = 240.dp

@Composable
fun AmbientView(state: NowPlayingState, actions: NpActions, modifier: Modifier = Modifier) {
    val roles = LocalRoles.current
    val exitDescription = stringResource(R.string.np_ambient_exit)
    Box(
        modifier
            .fillMaxSize()
            // The whole screen is the (icon-less) back control, so a screen reader gets a name and a click action.
            .semantics {
                contentDescription = exitDescription
                role = Role.Button
                onClick { actions.onShowMain(); true }
            }
            .pointerInput(Unit) { detectTapGestures { actions.onShowMain() } },
    ) {
        val upright = LocalCanvas.current.isPortrait
        ArtworkImage(
            state,
            // Upright: the artwork centred a little above the middle, the title under it.
            if (upright) {
                Modifier.align(Alignment.Center).padding(bottom = AmbientUprightLift).size(AmbientArtSize)
            } else {
                Modifier.align(Alignment.CenterEnd).padding(end = LocalCanvas.current.side(HvDimens.contentMargin)).size(AmbientArtSize)
            },
            cornerRadius = HvRadius.card,
            fadeMillis = HvMotion.ambientFadeMillis,
        )
        // Big title and artist (Neresh, 2026-11-15), in the space left of the artwork with a 48 dp gap to it.
        val canvas = LocalCanvas.current
        val side = canvas.side(HvDimens.contentMargin)
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = side, bottom = HvDimens.contentMargin)
                .width(if (upright) canvas.width - side * 2 else canvas.width - side * 2 - AmbientArtSize - HvSpace.s48),
        ) {
            Text(state.title, style = HvType.display, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(HvSpace.s4))
            Text(
                state.artist,
                style = HvType.title2.copy(fontWeight = FontWeight(400), color = roles.inkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
