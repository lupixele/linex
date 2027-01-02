package com.linex.app.ui.session

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.linex.app.core.AppLogger
import com.linex.app.core.DesktopFrameRate
import com.linex.app.core.DisplayBackend
import com.linex.app.core.DisplayEndpoint
import com.linex.app.core.TouchInputMode
import com.linex.app.data.DisplayBackendPreference
import com.linex.app.data.InstanceRuntime
import com.linex.app.data.LinuxInstance
import com.linex.app.ui.hub.LogViewerDialog
import com.linex.app.ui.theme.LinexActionButton
import com.linex.app.ui.theme.LinexButtonTone
import com.linex.app.ui.theme.LinexProgressBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape

@Composable
fun SessionScreen(
    instance: LinuxInstance,
    onSuspend: () -> Unit,
    onShutdown: () -> Unit,
    onRestart: () -> Unit,
    onDetach: () -> Unit,
    endpoint: DisplayEndpoint? = null,
    processGroup: Int? = null,
    vmProcessId: Int? = null
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showLogs by remember { mutableStateOf(false) }
    val openedAt = remember(instance.id) { android.os.SystemClock.elapsedRealtime() }
    var startupSeconds by remember(instance.id) { mutableLongStateOf(0L) }
    var waitingForFrame by remember(instance.id) { mutableStateOf(instance.runtime == InstanceRuntime.FULL_VM) }
    var retry by remember { mutableIntStateOf(0) }
    var connected by remember(instance.id, endpoint, retry) { mutableStateOf(false) }
    var status by remember(instance.id, endpoint, retry) {
        mutableStateOf(
            if (instance.runtime == InstanceRuntime.FULL_VM) {
                "Starting the Linux virtual machine. Boot progress is in instance logs."
            } else {
                "Preparing desktop. First startup may install display packages; progress is in instance logs."
            }
        )
    }
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("desktop_controls", Context.MODE_PRIVATE) }
    var trackpad by rememberSaveable(instance.id) { mutableStateOf(preferences.getBoolean("trackpad.${instance.id}", false)) }
    var showMonitor by rememberSaveable(instance.id) { mutableStateOf(preferences.getBoolean("monitor.${instance.id}", false)) }
    var desktop by remember { mutableStateOf<EmbeddedDesktopView?>(null) }
    val displayMessages = remember { SnackbarHostState() }
    val compatibilityFallback = endpoint?.backend == DisplayBackend.RFB &&
        instance.displayBackend == DisplayBackendPreference.AUTO
    LaunchedEffect(endpoint) {
        if (compatibilityFallback && displayMessages.showSnackbar(
                "Native display could not start. Using RFB at ${DesktopFrameRate.normalized(instance.desktopFps)} FPS target.",
                actionLabel = "Logs", duration = SnackbarDuration.Long
            ) == SnackbarResult.ActionPerformed
        ) showLogs = true
    }
    var fullscreen by rememberSaveable(instance.id) { mutableStateOf(true) }
    LaunchedEffect(instance.id, connected, waitingForFrame) {
        while (!connected && waitingForFrame) {
            startupSeconds = (android.os.SystemClock.elapsedRealtime() - openedAt) / 1000
            delay(1000)
        }
    }
    var landscape by rememberSaveable(instance.id) { mutableStateOf(true) }
    val activity = context.findActivity()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var sessionVisible by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val controlsVisible = drawerState.currentValue != DrawerValue.Closed || drawerState.targetValue != DrawerValue.Closed
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val totalRamMb = remember(context) {
        val memory = android.app.ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(memory)
        memory.totalMem / 1048576
    }
    val budgetMb = com.linex.app.core.MemoryBudget.resolveMb(instance, totalRamMb)
    DisposableEffect(lifecycle, desktop) {
        val observer = LifecycleEventObserver { _, _ ->
            sessionVisible = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!sessionVisible) desktop?.releaseInput()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(activity, instance.desktopFps) {
        val window = activity?.window
        val previous = window?.attributes?.preferredRefreshRate
        if (window != null) {
            val rates = window.decorView.display?.supportedModes?.map { it.refreshRate }.orEmpty()
            val requested = com.linex.app.core.DesktopFrameRate.preferredRefresh(instance.desktopFps, rates)
            window.attributes = window.attributes.apply { preferredRefreshRate = requested }
            AppLogger.log("Display", "Frame limit ${com.linex.app.core.DesktopFrameRate.normalized(instance.desktopFps)} FPS; requested display refresh $requested Hz", instance.id)
        }
        onDispose {
            if (window != null && previous != null) window.attributes = window.attributes.apply { preferredRefreshRate = previous }
        }
    }
    DisposableEffect(activity, fullscreen, lifecycle) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val oldBehavior = controller?.systemBarsBehavior
        val oldCutout = if (Build.VERSION.SDK_INT >= 28) window?.attributes?.layoutInDisplayCutoutMode else null
        fun applyFullscreen() {
            if (window == null || controller == null) return
            WindowCompat.setDecorFitsSystemWindows(window, !fullscreen)
            if (Build.VERSION.SDK_INT >= 28) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = if (fullscreen) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    } else {
                        oldCutout ?: WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    }
                }
            }
            if (fullscreen) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else controller.show(WindowInsetsCompat.Type.systemBars())
        }
        if (window != null && controller != null) {
            applyFullscreen()
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) applyFullscreen() }
        val focusListener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused && fullscreen) applyFullscreen()
        }
        lifecycle.addObserver(observer)
        window?.decorView?.viewTreeObserver?.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            lifecycle.removeObserver(observer)
            window?.decorView?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnWindowFocusChangeListener(focusListener)
            if (window != null && controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(window, true)
                if (Build.VERSION.SDK_INT >= 28 && oldCutout != null) {
                    window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = oldCutout }
                }
                oldBehavior?.let { controller.systemBarsBehavior = it }
            }
        }
    }
    DisposableEffect(activity, landscape) {
        val previous = activity?.requestedOrientation
        if (landscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { if (previous != null) activity?.requestedOrientation = previous }
    }
    LaunchedEffect(controlsVisible, showLogs, desktop, sessionVisible) {
        desktop?.inputEnabled = !controlsVisible && !showLogs && sessionVisible
        if (controlsVisible || showLogs || !sessionVisible) {
            desktop?.releaseInput()
            desktop?.clearFocus()
        } else if (sessionVisible) desktop?.requestFocus()
    }
    BackHandler {
        if (drawerState.isOpen) scope.launch { drawerState.close() }
        else scope.launch { drawerState.open() }
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            BackGestureSidebar(
                instance = instance,
                currentTouchMode = if (trackpad) TouchInputMode.TRACKPAD_EMULATION else TouchInputMode.DIRECT_TOUCH,
                isKeyboardVisible = keyboardVisible,
                onResume = { scope.launch { drawerState.close() } },
                onSuspend = onSuspend,
                onRestart = onRestart,
                onShutdown = onShutdown,
                onToggleKeyboard = {
                    val hide = keyboardVisible
                    scope.launch {
                        drawerState.close()
                        desktop?.requestFocus()
                        if (hide) desktop?.hideKeyboard() else desktop?.showKeyboard()
                    }
                },
                onToggleTouchMode = {
                    trackpad = !trackpad
                    preferences.edit().putBoolean("trackpad.${instance.id}", trackpad).apply()
                    desktop?.trackpadMode = trackpad
                },
                displayConnected = connected,
                onDetach = onDetach,
                onViewLogs = { showLogs = true },
                fullscreen = fullscreen,
                onToggleFullscreen = { fullscreen = !fullscreen; scope.launch { drawerState.close() } },
                landscape = landscape,
                onToggleLandscape = { landscape = !landscape },
                resourceMonitor = showMonitor,
                onToggleResourceMonitor = {
                    showMonitor = !showMonitor
                    preferences.edit().putBoolean("monitor.${instance.id}", showMonitor).apply()
                },
                ramBudgetMb = budgetMb,
                displayBackend = endpoint?.backend
            )
        }
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MiuixTheme.colorScheme.background
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .then(if (fullscreen) Modifier else Modifier.systemBarsPadding())
                        .imePadding()
                ) {
                    if (!fullscreen) {
                        Surface(
                            color = MiuixTheme.colorScheme.background,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(onClick = onDetach) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back to instances",
                                        tint = MiuixTheme.colorScheme.onBackground
                                    )
                                }
                                Text(
                                    text = instance.name,
                                    modifier = Modifier.weight(1f),
                                    fontSize = MiuixTheme.textStyles.headline1.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                LinexActionButton(
                                    text = "Keyboard",
                                    onClick = { if (keyboardVisible) desktop?.hideKeyboard() else desktop?.showKeyboard() },
                                    enabled = connected,
                                    tone = LinexButtonTone.Secondary,
                                    compact = true
                                )
                                IconButton(onClick = { fullscreen = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = "Enter fullscreen",
                                        tint = MiuixTheme.colorScheme.onBackground
                                    )
                                }
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = "Session controls",
                                        tint = MiuixTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }

                    if (!connected) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            insideMargin = DpSize(14.dp, 12.dp),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = status,
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                                if (waitingForFrame) {
                                    LinexProgressBar(progress = null)
                                    Text(
                                        text = "Waiting for visible desktop · ${startupSeconds / 60}m ${startupSeconds % 60}s\n" +
                                            if (instance.runtime == InstanceRuntime.FULL_VM) {
                                                "The VM emulates the guest CPU. First startup can take several minutes."
                                            } else {
                                                "Waiting for the Wayland desktop. Check instance logs for Xwayland and session startup."
                                            },
                                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LinexActionButton(
                                        text = "Instance logs",
                                        onClick = { showLogs = true },
                                        tone = LinexButtonTone.Secondary,
                                        compact = true
                                    )
                                    LinexActionButton(
                                        text = "Retry display",
                                        onClick = { retry++ },
                                        enabled = endpoint != null,
                                        tone = LinexButtonTone.Tonal,
                                        compact = true
                                    )
                                }
                            }
                        }
                    } else if (!fullscreen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            LinexActionButton(
                                text = "Instance logs",
                                onClick = { showLogs = true },
                                tone = LinexButtonTone.Ghost,
                                compact = true
                            )
                        }
                    }

                    key(instance.id, endpoint, retry) {
                        if (endpoint != null) {
                            AndroidView(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                onRelease = { view -> view.disconnect(); if (desktop === view) desktop = null },
                                factory = { ctx ->
                                    EmbeddedDesktopView(ctx).also { view ->
                                        desktop = view
                                        view.trackpadMode = trackpad
                                        view.onStartupWaiting = { waitingForFrame = it }
                                        var lastStatus = ""
                                        view.onConnection = { ready, message ->
                                            connected = ready; status = message
                                            if (lastStatus != message) {
                                                AppLogger.log("Display", message, instance.id)
                                                lastStatus = message
                                            }
                                        }
                                        view.connect(endpoint, instance.desktopFps)
                                    }
                                }
                            )
                        } else {
                            Box(Modifier.fillMaxWidth().weight(1f))
                        }
                    }
                }

                if (fullscreen) {
                    IconButton(
                        onClick = { scope.launch { drawerState.open() } },
                        backgroundColor = MiuixTheme.colorScheme.surface.copy(alpha = 0.84f),
                        cornerRadius = 14.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .displayCutoutPadding()
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Session controls",
                            tint = MiuixTheme.colorScheme.onSurface
                        )
                    }
                }

                SessionResourceOverlay(
                    view = desktop,
                    processGroup = processGroup,
                    enabled = showMonitor && connected,
                    sessionVisible = sessionVisible && !showLogs,
                    displayBackend = endpoint?.backend,
                    vmProcessId = vmProcessId,
                    guestAllocatedMb = budgetMb.takeIf { instance.runtime == InstanceRuntime.FULL_VM },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .displayCutoutPadding()
                        .statusBarsPadding()
                        .padding(start = 8.dp, top = if (fullscreen) 8.dp else 72.dp)
                )

                SnackbarHost(
                    hostState = displayMessages,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(12.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = SmoothRoundedCornerShape(16.dp),
                        containerColor = MiuixTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MiuixTheme.colorScheme.onSurfaceContainerHighest,
                        actionColor = MiuixTheme.colorScheme.primary
                    )
                }
            }
        }
    }
    if (showLogs) LogViewerDialog(selectedInstance = instance, onDismiss = { showLogs = false })
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
