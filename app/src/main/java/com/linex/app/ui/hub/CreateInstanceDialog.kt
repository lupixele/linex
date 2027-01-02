package com.linex.app.ui.hub

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linex.app.core.DesktopFrameRate
import com.linex.app.core.MemoryBudget
import com.linex.app.data.CustomResolution
import com.linex.app.data.DesktopEnvironment
import com.linex.app.data.DisplayBackendPreference
import com.linex.app.data.DisplayResolutionMode
import com.linex.app.data.DistroType
import com.linex.app.data.InstanceRuntime
import com.linex.app.data.LinuxInstance
import com.linex.app.data.MemoryBudgetMode
import com.linex.app.data.SessionMode
import com.linex.app.data.initialMode
import com.linex.app.ui.theme.DistroAvatar
import com.linex.app.ui.theme.LinexDropdownRow
import com.linex.app.ui.theme.LinexPalette
import com.linex.app.ui.theme.LinexSheetDialog
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.HorizontalDivider
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape
import java.util.UUID

@Composable
fun CreateInstanceDialog(
    onDismiss: () -> Unit,
    onCreate: (LinuxInstance) -> Unit,
    existingInstance: LinuxInstance? = null
) {
    val runtime = existingInstance?.runtime ?: InstanceRuntime.PROOT
    var selectedDistro by remember { mutableStateOf(existingInstance?.distro ?: DistroType.ALPINE) }
    var mode by remember { mutableStateOf(existingInstance?.sessionMode ?: selectedDistro.initialMode) }
    var name by remember { mutableStateOf(existingInstance?.name.orEmpty()) }
    val defaultName = when (selectedDistro) {
        DistroType.ALPINE -> "Alpine Linux"
        DistroType.LOCAL_ROOTFS -> "My Linux"
        DistroType.UBUNTU_JAMMY -> "Ubuntu Workstation"
        else -> selectedDistro.displayName
    }
    val shell = mode == SessionMode.SHELL
    val selectedDesktop = existingInstance?.desktop ?: DesktopEnvironment.XFCE4
    var selectedResolution by remember { mutableStateOf(existingInstance?.resolutionMode ?: DisplayResolutionMode.NATIVE_PHONE) }
    var customWidth by remember { mutableStateOf((existingInstance?.customWidth ?: 1920).toString()) }
    var customHeight by remember { mutableStateOf((existingInstance?.customHeight ?: 1080).toString()) }
    var desktopFps by remember { mutableIntStateOf(DesktopFrameRate.normalized(existingInstance?.desktopFps ?: 60)) }
    val context = LocalContext.current
    val totalRamMb = remember(context) {
        val memory = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(memory)
        memory.totalMem / (1024L * 1024L)
    }
    var memoryMode by remember { mutableStateOf(existingInstance?.let(MemoryBudget::mode) ?: MemoryBudgetMode.DEFAULT) }
    var customRam by remember { mutableStateOf((existingInstance?.ramAllocatedMb ?: MemoryBudget.DEFAULT_MB).toString()) }
    val memoryError = if (memoryMode == MemoryBudgetMode.CUSTOM) MemoryBudget.error(customRam, totalRamMb, runtime) else null
    val memoryInstance = LinuxInstance("memory-preview", "", selectedDistro, selectedDesktop, selectedResolution, runtime = runtime)
    val defaultRam = MemoryBudget.resolveMb(memoryInstance.copy(memoryBudgetMode = MemoryBudgetMode.DEFAULT), totalRamMb)
    val recommendedRam = MemoryBudget.resolveMb(memoryInstance.copy(memoryBudgetMode = MemoryBudgetMode.RECOMMENDED), totalRamMb)
    val resolutionError = if (!shell && selectedResolution == DisplayResolutionMode.CUSTOM) {
        CustomResolution.error(customWidth, customHeight)
    } else null

    val distroOptions = remember {
        listOf(DistroType.ALPINE, DistroType.UBUNTU_JAMMY, DistroType.DEBIAN_BOOKWORM, DistroType.LOCAL_ROOTFS)
    }
    val resolutionModes = remember { DisplayResolutionMode.values().toList() }
    val fpsOptions = remember { DesktopFrameRate.options }
    val memoryModes = remember { MemoryBudgetMode.values().toList() }
    val memoryLabels = remember(defaultRam, recommendedRam) {
        memoryModes.map { choice ->
            when (choice) {
                MemoryBudgetMode.DEFAULT -> "Default · $defaultRam MiB"
                MemoryBudgetMode.RECOMMENDED -> "Recommended · $recommendedRam MiB"
                MemoryBudgetMode.CUSTOM -> "Custom budget"
            }
        }
    }

    LinexSheetDialog(
        onDismissRequest = onDismiss,
        maxWidth = 560.dp,
        maxHeightFraction = 0.92f,
        insidePadding = 18.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (existingInstance == null) "New Linux instance" else "Instance settings",
                        fontSize = MiuixTheme.textStyles.title3.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (existingInstance != null) {
                            existingInstance.distro.displayName
                        } else {
                            "Choose a distribution and how it starts."
                        },
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }

            // Scrollable grouped Miuix settings form
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SmallTitle(text = "Identity", insideMargin = DpSize(6.dp, 4.dp))
                TextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = "Instance name ($defaultName)",
                    singleLine = true,
                    backgroundColor = MiuixTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existingInstance == null) {
                    SmallTitle(text = "System image", insideMargin = DpSize(6.dp, 4.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp
                    ) {
                        distroOptions.forEachIndexed { index, distro ->
                            val selected = selectedDistro == distro
                            BasicComponent(
                                title = distro.displayName,
                                summary = distro.description,
                                leftAction = { DistroAvatar(distro = distro, size = 38.dp) },
                                rightActions = {
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = {
                                            selectedDistro = distro
                                            mode = distro.initialMode
                                        }
                                    )
                                },
                                onClick = {
                                    selectedDistro = distro
                                    mode = distro.initialMode
                                }
                            )
                            if (index < distroOptions.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.dividerLine
                                )
                            }
                        }
                    }
                }

                if (runtime == InstanceRuntime.PROOT) {
                    if (selectedDistro == DistroType.LOCAL_ROOTFS && existingInstance == null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = DpSize(14.dp, 12.dp),
                            cornerRadius = 16.dp,
                            color = MiuixTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "Tap Choose archive on the instance card after creation. Only use sources you trust. PRoot shares Linex’s Android permissions.",
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                color = MiuixTheme.colorScheme.onTertiaryContainer,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    SmallTitle(text = "Open in", insideMargin = DpSize(6.dp, 4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SmoothRoundedCornerShape(16.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (choice in SessionMode.entries) {
                            val selected = mode == choice
                            val bg = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surface
                            val fg = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurfaceVariantSummary
                            Surface(
                                onClick = { mode = choice },
                                shape = SmoothRoundedCornerShape(12.dp),
                                color = bg,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (choice == SessionMode.SHELL) Icons.Rounded.Terminal else Icons.Rounded.DesktopWindows,
                                        contentDescription = null,
                                        tint = fg,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (choice == SessionMode.SHELL) "Shell" else "Desktop",
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = fg
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = if (shell) {
                            "Run commands in a persistent shell without a graphical desktop."
                        } else {
                            "Requires XFCE and Xwayland in the guest. Use Shell to install packages first."
                        },
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }

                if (!shell) {
                    SmallTitle(text = "Display", insideMargin = DpSize(6.dp, 4.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp
                    ) {
                        LinexDropdownRow(
                            title = "Resolution mode",
                            items = resolutionModes.map { it.displayName },
                            selectedIndex = resolutionModes.indexOf(selectedResolution).coerceAtLeast(0),
                            onSelectedIndexChange = { selectedResolution = resolutionModes[it] }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        LinexDropdownRow(
                            title = "Desktop frame rate",
                            summary = "Higher frame rates can increase battery use.",
                            items = fpsOptions.map { if (it == 60) "$it FPS · Recommended" else "$it FPS" },
                            selectedIndex = fpsOptions.indexOf(desktopFps).coerceAtLeast(0),
                            onSelectedIndexChange = { desktopFps = fpsOptions[it] }
                        )
                    }

                    if (selectedResolution == DisplayResolutionMode.CUSTOM) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextField(
                                value = customWidth,
                                onValueChange = { customWidth = it.take(10) },
                                label = "Width (px)",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                backgroundColor = MiuixTheme.colorScheme.surface,
                                modifier = Modifier.weight(1f)
                            )
                            TextField(
                                value = customHeight,
                                onValueChange = { customHeight = it.take(10) },
                                label = "Height (px)",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                backgroundColor = MiuixTheme.colorScheme.surface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = resolutionError ?: "Up to 4096 pixels per side and 8 million pixels total.",
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            color = if (resolutionError != null) LinexPalette.colors.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }

                SmallTitle(text = "Memory", insideMargin = DpSize(6.dp, 4.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 20.dp
                ) {
                    LinexDropdownRow(
                        title = "RAM budget",
                        items = memoryLabels,
                        selectedIndex = memoryModes.indexOf(memoryMode).coerceAtLeast(0),
                        onSelectedIndexChange = { memoryMode = memoryModes[it] }
                    )
                }
                if (memoryMode == MemoryBudgetMode.CUSTOM) {
                    TextField(
                        value = customRam,
                        onValueChange = { customRam = it.take(8) },
                        label = "RAM budget (MiB)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        backgroundColor = MiuixTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = memoryError ?: if (runtime == InstanceRuntime.FULL_VM) {
                        "Memory assigned to the VM."
                    } else {
                        "Advisory only. Android manages actual memory use."
                    },
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = if (memoryError != null) LinexPalette.colors.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            // Footer actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    text = if (existingInstance == null) "Create instance" else "Save changes",
                    enabled = resolutionError == null && memoryError == null,
                    submit = true,
                    onClick = {
                        val base = existingInstance ?: LinuxInstance(
                            id = UUID.randomUUID().toString(),
                            name = name.trim().ifBlank { defaultName },
                            distro = selectedDistro,
                            desktop = selectedDesktop,
                            resolutionMode = selectedResolution,
                            runtime = InstanceRuntime.PROOT,
                            displayBackend = DisplayBackendPreference.WAYLAND,
                            vmImageId = null
                        )
                        val newInstance = base.copy(
                            name = name.trim().ifBlank { defaultName },
                            sessionMode = mode,
                            resolutionMode = if (shell) base.resolutionMode else selectedResolution,
                            customWidth = if (!shell && selectedResolution == DisplayResolutionMode.CUSTOM) customWidth.toInt() else base.customWidth,
                            customHeight = if (!shell && selectedResolution == DisplayResolutionMode.CUSTOM) customHeight.toInt() else base.customHeight,
                            desktopFps = desktopFps,
                            memoryBudgetMode = memoryMode,
                            ramAllocatedMb = when (memoryMode) {
                                MemoryBudgetMode.DEFAULT -> defaultRam
                                MemoryBudgetMode.RECOMMENDED -> recommendedRam
                                MemoryBudgetMode.CUSTOM -> customRam.toInt()
                            }
                        )
                        onCreate(newInstance)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
