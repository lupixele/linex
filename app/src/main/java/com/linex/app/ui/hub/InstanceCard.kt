package com.linex.app.ui.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linex.app.data.ContainerState
import com.linex.app.data.DistroType
import com.linex.app.data.InstanceRuntime
import com.linex.app.data.LinuxInstance
import com.linex.app.data.SessionMode
import com.linex.app.ui.theme.DistroAvatar
import com.linex.app.ui.theme.LinexActionButton
import com.linex.app.ui.theme.LinexButtonTone
import com.linex.app.ui.theme.LinexChip
import com.linex.app.ui.theme.LinexPalette
import com.linex.app.ui.theme.LinexStatusBadge
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstanceCard(
    instance: LinuxInstance,
    installed: Boolean,
    onLaunchOrResume: (LinuxInstance) -> Unit,
    onSuspend: (LinuxInstance) -> Unit,
    onStop: (LinuxInstance) -> Unit,
    onClone: (LinuxInstance) -> Unit,
    onDelete: (LinuxInstance) -> Unit,
    onEditSettings: (LinuxInstance) -> Unit,
    onViewLogs: (LinuxInstance) -> Unit = {},
    setupError: String? = null,
    busy: Boolean = false,
    operationsBlocked: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val stopped = instance.state == ContainerState.STOPPED
    val starting = instance.state == ContainerState.STARTING
    val semantic = LinexPalette.colors

    val (status, statusColor, statusBg) = when {
        busy -> Triple("Setting up", MiuixTheme.colorScheme.primary, MiuixTheme.colorScheme.tertiaryContainer)
        setupError != null -> Triple("Setup needs attention", semantic.error, semantic.errorContainer)
        starting -> Triple("Starting", semantic.warning, semantic.warningContainer)
        instance.state == ContainerState.RUNNING -> Triple("Running", semantic.success, semantic.successContainer)
        instance.state == ContainerState.SUSPENDED -> Triple("Suspended", semantic.warning, semantic.warningContainer)
        !installed -> Triple("Ready to install", MiuixTheme.colorScheme.primary, MiuixTheme.colorScheme.tertiaryContainer)
        else -> Triple("Stopped", MiuixTheme.colorScheme.onSurfaceVariantSummary, MiuixTheme.colorScheme.secondaryContainer)
    }

    val runtimeLabel = when {
        instance.runtime == InstanceRuntime.FULL_VM -> "Virtual machine · XFCE"
        instance.sessionMode == SessionMode.SHELL -> "PRoot · Command shell"
        else -> "PRoot · ${instance.desktop.displayName}"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = DpSize(18.dp, 18.dp),
        cornerRadius = 22.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DistroAvatar(distro = instance.distro, size = 46.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = instance.name,
                        fontSize = MiuixTheme.textStyles.headline1.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (instance.distro == DistroType.LOCAL_ROOTFS) {
                            "Custom ARM64 root filesystem"
                        } else {
                            instance.distro.displayName
                        },
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        enabled = !busy && !operationsBlocked
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Actions for ${instance.name}",
                            tint = if (!busy && !operationsBlocked) {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            } else {
                                MiuixTheme.colorScheme.disabledOnSurface
                            }
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(MiuixTheme.colorScheme.surface)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit settings", fontSize = 15.sp, color = if (stopped && !operationsBlocked) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface) },
                            enabled = stopped && !operationsBlocked,
                            onClick = { menuExpanded = false; onEditSettings(instance) },
                            leadingIcon = { Icon(Icons.Rounded.Settings, null, tint = if (stopped && !operationsBlocked) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface) }
                        )
                        DropdownMenuItem(
                            text = { Text("Clone instance", fontSize = 15.sp, color = if (installed && stopped && !operationsBlocked) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface) },
                            enabled = installed && stopped && !operationsBlocked,
                            onClick = { menuExpanded = false; onClone(instance) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = if (installed && stopped && !operationsBlocked) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface) }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete instance", fontSize = 15.sp, color = if (stopped && !operationsBlocked) semantic.error else MiuixTheme.colorScheme.disabledOnSurface) },
                            enabled = stopped && !operationsBlocked,
                            onClick = { menuExpanded = false; onDelete(instance) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = if (stopped && !operationsBlocked) semantic.error else MiuixTheme.colorScheme.disabledOnSurface) }
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LinexStatusBadge(
                    label = status,
                    dotColor = statusColor,
                    containerColor = statusBg
                )
                LinexChip(label = runtimeLabel)
                if (instance.sessionMode == SessionMode.DESKTOP) {
                    LinexChip(label = "${instance.resolutionMode.displayName} · ${instance.dpiScaling} DPI")
                }
            }

            if (setupError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SmoothRoundedCornerShape(14.dp))
                        .background(semantic.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = setupError,
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = semantic.error
                    )
                    Text(
                        text = "Open this instance’s logs for details, then retry setup.",
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val primaryLabel = when {
                    busy -> "Setting up…"
                    starting -> "Starting…"
                    instance.state == ContainerState.RUNNING -> "Open session"
                    instance.state == ContainerState.SUSPENDED -> "Resume"
                    !installed && instance.distro == DistroType.LOCAL_ROOTFS -> "Choose archive"
                    !installed && setupError != null -> "Retry setup"
                    !installed -> "Install"
                    else -> "Launch"
                }
                LinexActionButton(
                    text = primaryLabel,
                    onClick = { onLaunchOrResume(instance) },
                    enabled = !busy && !starting && !operationsBlocked,
                    tone = LinexButtonTone.Primary,
                    leadingIcon = when {
                        !installed && instance.distro == DistroType.LOCAL_ROOTFS -> Icons.Rounded.FolderOpen
                        !installed && setupError == null -> Icons.Rounded.Download
                        else -> Icons.Rounded.PlayArrow
                    },
                    compact = true
                )
                LinexActionButton(
                    text = "Logs",
                    onClick = { onViewLogs(instance) },
                    tone = LinexButtonTone.Secondary,
                    leadingIcon = Icons.Rounded.Article,
                    compact = true
                )
                if (instance.state == ContainerState.RUNNING) {
                    LinexActionButton(
                        text = "Suspend",
                        onClick = { onSuspend(instance) },
                        tone = LinexButtonTone.Tonal,
                        leadingIcon = Icons.Rounded.Pause,
                        compact = true
                    )
                }
                if (instance.state == ContainerState.RUNNING || instance.state == ContainerState.SUSPENDED) {
                    LinexActionButton(
                        text = "Stop",
                        onClick = { onStop(instance) },
                        tone = LinexButtonTone.Danger,
                        leadingIcon = Icons.Rounded.Stop,
                        compact = true
                    )
                }
            }
        }
    }
}
