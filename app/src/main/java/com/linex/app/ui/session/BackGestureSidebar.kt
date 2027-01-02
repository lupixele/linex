package com.linex.app.ui.session

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.linex.app.core.DesktopFrameRate
import com.linex.app.core.DisplayBackend
import com.linex.app.core.TouchInputMode
import com.linex.app.data.InstanceRuntime
import com.linex.app.data.LinuxInstance
import com.linex.app.ui.theme.DistroAvatar
import com.linex.app.ui.theme.LinexPalette
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.HorizontalDivider
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape

@Composable
fun BackGestureSidebar(
    instance: LinuxInstance,
    currentTouchMode: TouchInputMode,
    isKeyboardVisible: Boolean,
    onResume: () -> Unit,
    onSuspend: () -> Unit,
    onRestart: () -> Unit,
    onShutdown: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onToggleTouchMode: () -> Unit,
    displayConnected: Boolean = false,
    onDetach: () -> Unit = {},
    onViewLogs: () -> Unit = {},
    fullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    landscape: Boolean = false,
    onToggleLandscape: () -> Unit = {},
    resourceMonitor: Boolean = false,
    onToggleResourceMonitor: () -> Unit = {},
    ramBudgetMb: Int? = null,
    displayBackend: DisplayBackend? = null
) {
    val semantic = LinexPalette.colors
    val isTrackpad = currentTouchMode == TouchInputMode.TRACKPAD_EMULATION
    val dividerColor = MiuixTheme.colorScheme.dividerLine

    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .width(328.dp),
        shape = SmoothRoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        color = MiuixTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DistroAvatar(distro = instance.distro, size = 38.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = instance.name,
                        fontSize = MiuixTheme.textStyles.headline1.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Session controls",
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                IconButton(onClick = onResume) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Menu",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }

            // Session status card
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = DpSize(14.dp, 12.dp),
                cornerRadius = 18.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = when (displayBackend) {
                            DisplayBackend.WAYLAND -> "Display: Wayland"
                            DisplayBackend.NATIVE_X11 -> "Display: Native X11"
                            DisplayBackend.RFB -> "Display: RFB compatibility"
                            DisplayBackend.VM_RFB -> "Display: VM desktop · GPU presentation"
                            null -> "Display: preparing"
                        },
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Frame target: ${DesktopFrameRate.normalized(instance.desktopFps)} FPS",
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Text(
                        text = if (displayBackend == DisplayBackend.WAYLAND) {
                            "Guest graphics depend on installed drivers"
                        } else {
                            "Linux apps: software graphics"
                        },
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }

            // Session power group
            SmallTitle(text = "Session power", insideMargin = DpSize(8.dp, 4.dp))
            Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                BasicComponent(
                    title = "Close controls",
                    leftAction = { Icon(Icons.Rounded.PlayArrow, null, tint = MiuixTheme.colorScheme.primary) },
                    onClick = onResume,
                    insideMargin = DpSize(14.dp, 12.dp)
                )
                HorizontalDivider(Modifier.padding(start = 52.dp, end = 14.dp), thickness = 0.5.dp, color = dividerColor)
                BasicComponent(
                    title = "Freeze & suspend",
                    leftAction = { Icon(Icons.Rounded.Pause, null, tint = semantic.warning) },
                    onClick = onSuspend,
                    insideMargin = DpSize(14.dp, 12.dp)
                )
                HorizontalDivider(Modifier.padding(start = 52.dp, end = 14.dp), thickness = 0.5.dp, color = dividerColor)
                BasicComponent(
                    title = if (instance.runtime == InstanceRuntime.FULL_VM) "Restart virtual machine" else "Restart instance",
                    leftAction = { Icon(Icons.Rounded.Refresh, null, tint = MiuixTheme.colorScheme.onSurface) },
                    onClick = onRestart,
                    insideMargin = DpSize(14.dp, 12.dp)
                )
                HorizontalDivider(Modifier.padding(start = 52.dp, end = 14.dp), thickness = 0.5.dp, color = dividerColor)
                BasicComponent(
                    title = "Stop instance",
                    titleColor = semantic.error,
                    leftAction = { Icon(Icons.Rounded.PowerSettingsNew, null, tint = semantic.error) },
                    onClick = onShutdown,
                    insideMargin = DpSize(14.dp, 12.dp)
                )
            }

            // Display & input group
            SmallTitle(text = "Display & input", insideMargin = DpSize(8.dp, 4.dp))
            Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                SuperSwitch(
                    title = "Fullscreen",
                    summary = if (fullscreen) "Hide Android system bars" else "Show top toolbar",
                    checked = fullscreen,
                    onCheckedChange = { if (it != fullscreen) onToggleFullscreen() },
                    insideMargin = DpSize(14.dp, 10.dp)
                )
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), thickness = 0.5.dp, color = dividerColor)
                SuperSwitch(
                    title = "Landscape orientation",
                    summary = if (landscape) "Locked to sensor landscape" else "Follow device rotation",
                    checked = landscape,
                    onCheckedChange = { if (it != landscape) onToggleLandscape() },
                    insideMargin = DpSize(14.dp, 10.dp)
                )
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), thickness = 0.5.dp, color = dividerColor)
                SuperSwitch(
                    title = "Virtual trackpad",
                    summary = if (isTrackpad) "Mode: Virtual Trackpad" else "Mode: Direct Touch",
                    checked = isTrackpad,
                    enabled = displayConnected,
                    onCheckedChange = { if (it != isTrackpad) onToggleTouchMode() },
                    insideMargin = DpSize(14.dp, 10.dp)
                )
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), thickness = 0.5.dp, color = dividerColor)
                BasicComponent(
                    title = if (isKeyboardVisible) "Hide keyboard" else "Show keyboard",
                    enabled = displayConnected,
                    leftAction = {
                        Icon(
                            imageVector = Icons.Rounded.Keyboard,
                            contentDescription = null,
                            tint = if (displayConnected) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface
                        )
                    },
                    onClick = onToggleKeyboard,
                    insideMargin = DpSize(14.dp, 12.dp)
                )
            }

            Text(
                text = if (isTrackpad) {
                    "Slide to move the cursor. Tap for left click; tap with two fingers for right click. Scroll with two fingers. Hold, then move to drag."
                } else {
                    "Touch the desktop to click or drag. Switch to touchpad for a movable cursor, scrolling and right click."
                },
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                text = "Back opens these controls. Native resolution fills a landscape screen; custom resolutions keep their aspect ratio. USB and Bluetooth keyboards and mice work in either mode.",
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            // Diagnostics & navigation group
            SmallTitle(text = "Diagnostics", insideMargin = DpSize(8.dp, 4.dp))
            Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                SuperSwitch(
                    modifier = Modifier.semantics { contentDescription = "Resource monitor overlay" },
                    title = "Resource monitor",
                    summary = "Text over the desktop",
                    checked = resourceMonitor,
                    onCheckedChange = { if (it != resourceMonitor) onToggleResourceMonitor() },
                    insideMargin = DpSize(14.dp, 10.dp)
                )
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), thickness = 0.5.dp, color = dividerColor)
                SuperArrow(
                    title = "View instance logs",
                    leftAction = { Icon(Icons.Rounded.Article, null, tint = MiuixTheme.colorScheme.onSurface) },
                    onClick = onViewLogs,
                    insideMargin = DpSize(14.dp, 12.dp)
                )
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), thickness = 0.5.dp, color = dividerColor)
                SuperArrow(
                    title = "Back to instances",
                    leftAction = { Icon(Icons.Rounded.GridView, null, tint = MiuixTheme.colorScheme.onSurface) },
                    onClick = onDetach,
                    insideMargin = DpSize(14.dp, 12.dp)
                )
            }

            Text(
                text = if (instance.runtime == InstanceRuntime.FULL_VM) {
                    "FPS counts new desktop frames; an idle screen can show 0. VM RAM is the engine's resident memory, including guest memory. VM CPU uses 100% per core. The guest limit is its configured allocation. Unsupported metrics, including GPU, are omitted."
                } else {
                    "FPS counts new desktop frames; an idle screen can show 0. RAM and CPU cover visible Linux processes only. Shared RAM pages may be counted twice; CPU uses 100% per core. Unsupported metrics, including GPU, are omitted."
                },
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            if (!displayConnected) {
                Text(
                    text = "Input controls require a connected desktop display.",
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            // Footer summary card
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = DpSize(14.dp, 12.dp),
                cornerRadius = 16.dp,
                color = MiuixTheme.colorScheme.secondaryContainer
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Display: ${instance.resolutionMode.displayName}", fontSize = MiuixTheme.textStyles.footnote1.fontSize, color = MiuixTheme.colorScheme.onSurface)
                    Text("State: ${instance.state.name}", fontSize = MiuixTheme.textStyles.footnote1.fontSize, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    ramBudgetMb?.let {
                        Text(
                            text = if (instance.runtime == InstanceRuntime.FULL_VM) "Guest RAM allocation: $it MiB" else "RAM budget: $it MiB · advisory",
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        }
    }
}
