package com.diy.homeview.dev

import androidx.activity.compose.BackHandler
import com.diy.homeview.ui.theme.HvElevation
import com.diy.homeview.ui.kit.hvShadow
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.kit.overlayPanel
import com.diy.homeview.ui.kit.hvScrim
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.kit.HvSwitch
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.PillButton
import com.diy.homeview.ui.kit.PillStyle
import com.diy.homeview.ui.kit.Sheet
import com.diy.homeview.ui.display.DisplayDebug
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvType

/**
 * Developer panel, debug builds only (user settings live in screens/settings). Opened by holding the top-left corner for 3 seconds. It is the app's own [Sheet] with the shared
 * switch and pill buttons (it used to be stock Material), so it looks like the rest of the app.
 */
@Composable
fun DevPanel(
    settings: AppSettings,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Sheet(title = "Developer panel", onClose = onClose, modifier = modifier, width = 640.dp, maxHeight = 720.dp) {
        // More rows than fit the 800 dp screen, so the content scrolls inside the sheet.
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SwitchRow("Lite mode (no blur)", settings.liteMode, settings::updateLiteMode)
            SwitchRow("Use sample data", settings.useSampleData, settings::updateUseSampleData)
            SwitchRow("Show FPS counter", settings.showFps, settings::updateShowFps)
            SwitchRow("Test: night look now", DisplayDebug.forceNight) { DisplayDebug.forceNight = it }
            Row { PillButton("Test: Standby now", { DisplayDebug.forceStandby = true; onClose() }, style = PillStyle.Filled) }

            Spacer(Modifier.height(8.dp))
            Row { PillButton("Close", onClose, style = PillStyle.Tonal) }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = HvType.body.copy(color = LocalRoles.current.inkPrimary))
        HvSwitch(checked, onChange)
    }
}
