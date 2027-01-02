package com.linex.app.ui.hub

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linex.app.core.AppVersion
import com.linex.app.core.SetupStatus
import com.linex.app.core.SetupTask
import com.linex.app.data.ContainerState
import com.linex.app.data.DistroType
import com.linex.app.data.LinuxInstance
import com.linex.app.ui.theme.LinexActionButton
import com.linex.app.ui.theme.LinexButtonTone
import com.linex.app.ui.theme.LinexChip
import com.linex.app.ui.theme.LinexPalette
import com.linex.app.ui.theme.LinexProgressBar
import com.linex.app.ui.theme.LinexSheetDialog
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.LazyColumn
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HubScreen(
    instances: List<LinuxInstance>,
    onLaunchInstance: (LinuxInstance) -> Unit,
    onSuspendInstance: (LinuxInstance) -> Unit,
    onStopInstance: (LinuxInstance) -> Unit,
    onCloneInstance: (LinuxInstance) -> Unit,
    onDeleteInstance: (LinuxInstance) -> Unit,
    onCreateInstance: (LinuxInstance) -> Unit,
    setupTask: SetupTask? = null,
    progressRequest: Int = 0,
    onStartSetup: (LinuxInstance, Uri?) -> Unit,
    onCancelSetup: (String) -> Unit,
    onClearSetup: (String) -> Unit,
    onUpdateInstance: (LinuxInstance) -> Unit = {},
    installedIds: Set<String>
) {
    val context = LocalContext.current
    val installedVersion = remember(context) { AppVersion.read(context) }
    var editingInstance by remember { mutableStateOf<LinuxInstance?>(null) }
    var deletingInstance by remember { mutableStateOf<LinuxInstance?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var selectedLogInstance by remember { mutableStateOf<LinuxInstance?>(null) }
    var showSetup by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(progressRequest) { if (progressRequest > 0) showSetup = true }
    val setupRunning = setupTask?.status == SetupStatus.RUNNING

    var pendingImport by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = instances.find { it.id == pendingImport }
        pendingImport = null
        if (uri != null && target != null && !setupRunning) {
            showSetup = true
            onStartSetup(target, uri)
        }
    }
    fun install(instance: LinuxInstance) {
        if (instance.distro == DistroType.LOCAL_ROOTFS) {
            pendingImport = instance.id
            picker.launch(arrayOf("*/*"))
        } else {
            showSetup = true
            onStartSetup(instance, null)
        }
    }
    fun installed(instance: LinuxInstance) = instance.id in installedIds

    val handleLaunchOrResume: (LinuxInstance) -> Unit = { instance ->
        if (!setupRunning && instance.state != ContainerState.STARTING) {
            if (instance.state == ContainerState.SUSPENDED || instance.state == ContainerState.RUNNING ||
                installed(instance)) {
                onLaunchInstance(instance)
            } else {
                install(instance)
            }
        }
    }

    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        topBar = {
            TopAppBar(
                title = "Linex",
                largeTitle = "Linex",
                horizontalPadding = 20.dp,
                scrollBehavior = scrollBehavior,
                actions = {
                    LinexChip(
                        label = "v${installedVersion.name}",
                        color = MiuixTheme.colorScheme.secondaryContainer,
                        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    LinexActionButton(
                        text = "New",
                        onClick = { showCreateDialog = true },
                        enabled = !setupRunning,
                        tone = LinexButtonTone.Primary,
                        leadingIcon = Icons.Rounded.Add,
                        compact = true,
                        modifier = Modifier.padding(end = 16.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (instances.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp),
                        insideMargin = DpSize(24.dp, 28.dp),
                        cornerRadius = 24.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = SmoothRoundedCornerShape(18.dp),
                                color = MiuixTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = Icons.Rounded.Terminal,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Choose your first Linux system",
                                fontSize = MiuixTheme.textStyles.title3.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Start with Alpine Linux, Ubuntu, or import your own ARM64 root filesystem archive.",
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                textAlign = TextAlign.Center,
                                lineHeight = 20.sp
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LinexChip("Alpine · 4 MB")
                                LinexChip("Ubuntu 22.04")
                                LinexChip("ARM64 tar import")
                            }
                            Spacer(Modifier.height(4.dp))
                            Button(
                                text = "New instance",
                                onClick = { showCreateDialog = true },
                                enabled = !setupRunning,
                                submit = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LinexActionButton(
                        text = "View diagnostics",
                        onClick = {
                            selectedLogInstance = null
                            showLogsDialog = true
                        },
                        tone = LinexButtonTone.Ghost,
                        compact = true
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    topAppBarScrollBehavior = scrollBehavior,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp)
                ) {
                    if (setupTask != null) {
                        item(key = "background-progress") {
                            val isFailure = setupTask.status == SetupStatus.FAILED || setupTask.status == SetupStatus.CANCELLED
                            val accentColor = when {
                                isFailure -> LinexPalette.colors.error
                                setupTask.status == SetupStatus.COMPLETE -> LinexPalette.colors.success
                                else -> MiuixTheme.colorScheme.primary
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .clickable { showSetup = true },
                                insideMargin = DpSize(18.dp, 16.dp),
                                cornerRadius = 20.dp
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${setupTask.name} · ${setupTask.stage}",
                                            fontSize = MiuixTheme.textStyles.headline2.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = accentColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        LinexChip(
                                            label = if (setupRunning) "Active" else setupTask.status.name.lowercase().replaceFirstChar { it.uppercase() },
                                            color = MiuixTheme.colorScheme.secondaryContainer,
                                            contentColor = accentColor
                                        )
                                    }
                                    Text(
                                        text = setupTask.message,
                                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    if (setupRunning) {
                                        LinexProgressBar(
                                            progress = setupTask.fraction.takeIf { it >= 0f }
                                        )
                                    }
                                    Text(
                                        text = "Tap for progress and controls",
                                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    item(key = "section-header") {
                        SmallTitle(
                            text = if (instances.size == 1) "Environments · 1 instance" else "Environments · ${instances.size} instances",
                            insideMargin = DpSize(6.dp, 8.dp)
                        )
                    }

                    items(instances, key = { it.id }) { instance ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            InstanceCard(
                                instance = instance,
                                installed = installed(instance),
                                onLaunchOrResume = handleLaunchOrResume,
                                onSuspend = onSuspendInstance,
                                onStop = onStopInstance,
                                onClone = onCloneInstance,
                                onDelete = { deletingInstance = it },
                                onEditSettings = { editingInstance = it },
                                setupError = setupTask?.takeIf {
                                    it.kind == "setup" && it.instanceId == instance.id &&
                                        (it.status == SetupStatus.FAILED || it.status == SetupStatus.CANCELLED)
                                }?.message,
                                busy = setupRunning && setupTask?.instanceId == instance.id,
                                operationsBlocked = setupRunning,
                                onViewLogs = { selectedInst ->
                                    selectedLogInstance = selectedInst
                                    showLogsDialog = true
                                }
                            )
                            if (setupTask?.instanceId == instance.id) {
                                LinexActionButton(
                                    text = if (setupRunning) "View progress · ${setupTask.stage}" else "View task result",
                                    onClick = { showSetup = true },
                                    tone = LinexButtonTone.Ghost,
                                    compact = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog && !setupRunning) {
        CreateInstanceDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { newInst ->
                showCreateDialog = false
                onCreateInstance(newInst)
            }
        )
    }

    val setupInstance = instances.firstOrNull { it.id == setupTask?.instanceId }
    if (showSetup && setupTask != null) {
        DownloadProgressDialog(
            instanceName = setupTask.name,
            operationKind = setupTask.kind,
            progress = setupTask.fraction,
            stage = setupTask.stage,
            startedAtMillis = setupTask.startedAtMillis,
            lastProgressAtMillis = setupTask.lastProgressAtMillis,
            taskStatus = setupTask.status,
            error = setupTask.message.takeIf { setupTask.status == SetupStatus.FAILED || setupTask.status == SetupStatus.CANCELLED },
            logsAvailable = setupInstance != null,
            onViewLogs = {
                if (setupInstance != null) {
                    selectedLogInstance = setupInstance
                    showLogsDialog = true
                }
            },
            onRetry = { if (setupInstance != null) install(setupInstance) },
            statusText = setupTask.message,
            onBackground = { showSetup = false },
            onClose = { showSetup = false; onClearSetup(setupTask.instanceId) },
            onCancel = { onCancelSetup(setupTask.instanceId) }
        )
    }

    editingInstance?.takeIf { !setupRunning }?.let { instance ->
        CreateInstanceDialog(
            onDismiss = { editingInstance = null },
            onCreate = { updated -> editingInstance = null; onUpdateInstance(updated) },
            existingInstance = instance
        )
    }

    deletingInstance?.takeIf { !setupRunning }?.let { instance ->
        LinexSheetDialog(
            onDismissRequest = { deletingInstance = null },
            title = "Delete ${instance.name}?",
            summary = "This permanently removes this instance and its Linux files. Other instances are unaffected.",
            maxWidth = 420.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    text = "Keep",
                    onClick = { deletingInstance = null },
                    modifier = Modifier.weight(1f)
                )
                LinexActionButton(
                    text = "Delete instance",
                    onClick = { deletingInstance = null; onDeleteInstance(instance) },
                    tone = LinexButtonTone.Danger,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                )
            }
        }
    }

    if (showLogsDialog) {
        LogViewerDialog(
            selectedInstance = selectedLogInstance,
            onDismiss = {
                showLogsDialog = false
                selectedLogInstance = null
            }
        )
    }
}
