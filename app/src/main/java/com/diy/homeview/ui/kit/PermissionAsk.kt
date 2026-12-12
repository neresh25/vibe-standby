package com.diy.homeview.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType

/** The permissions Vibe may ask for, each only when the user reaches the thing that needs it (docs/DESIGN.md §9). */
/** [ExactAlarm] is not a dialog permission: Continue opens Android's "Alarms and reminders" page for Vibe. */
enum class PermissionKind { Calendar, Bluetooth, ExactAlarm, Location }

/**
 * Asks for a permission the friendly way: first a short glass sheet saying what it is for, then (on Continue) Android's
 * own dialog, or the app's settings page when Android will not ask again. Provided by the root.
 */
fun interface PermissionAsk {
    fun ask(kind: PermissionKind)
}

val LocalPermissionAsk = staticCompositionLocalOf { PermissionAsk { } }

/** The explanation shown before Android's dialog. [canAsk] = false inside the screen saver, which cannot show dialogs. */
@Composable
fun PermissionExplainer(kind: PermissionKind, canAsk: Boolean, onContinue: () -> Unit, onClose: () -> Unit) {
    val (title, body) = when (kind) {
        PermissionKind.Calendar -> R.string.permission_calendar_title to R.string.permission_calendar_body
        PermissionKind.Bluetooth -> R.string.permission_bluetooth_title to R.string.permission_bluetooth_body
        PermissionKind.ExactAlarm -> R.string.permission_exact_title to R.string.permission_exact_body
        PermissionKind.Location -> R.string.permission_location_title to R.string.permission_location_body
    }
    Sheet(title = stringResource(title), onClose = onClose, width = 640.dp) {
        val roles = LocalRoles.current
        Text(stringResource(body), style = HvType.body.copy(color = roles.inkSecondary))
        if (!canAsk) Text(stringResource(R.string.permission_open_app), style = HvType.body.copy(color = roles.inkSecondary))
        Spacer(Modifier.height(HvSpace.s16))
        Row(horizontalArrangement = Arrangement.spacedBy(HvSpace.s12)) {
            PillButton(stringResource(R.string.permission_not_now), onClose, style = PillStyle.Tonal)
            if (canAsk) PillButton(stringResource(R.string.permission_continue), onContinue, style = PillStyle.Filled)
        }
    }
}
