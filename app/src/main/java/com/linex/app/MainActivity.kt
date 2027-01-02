package com.linex.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.linex.app.core.SetupStatus
import com.linex.app.core.SetupTask
import com.linex.app.data.*
import com.linex.app.service.LinuxContainerService
import com.linex.app.ui.hub.HubScreen
import com.linex.app.ui.session.SessionScreen
import com.linex.app.ui.session.ShellScreen
import com.linex.app.ui.theme.LinexPalette
import com.linex.app.ui.theme.LinexTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape
import java.util.UUID

class MainActivity : ComponentActivity() {
    private var containerService by mutableStateOf<LinuxContainerService?>(null)
    private var progressRequest by mutableIntStateOf(0)
    private var isServiceBound = false
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            containerService = (service as LinuxContainerService.LocalBinder).getService()
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            containerService = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkNotificationPermission()
        val serviceIntent = Intent(this, LinuxContainerService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
        isServiceBound = bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)

        setContent {
            LinexTheme {
                val scope = rememberCoroutineScope()
                val repository = remember { InstanceRepository(applicationContext) }
                val saveMutex = remember { Mutex() }
                var instances by remember { mutableStateOf<List<LinuxInstance>>(emptyList()) }
                var loaded by remember { mutableStateOf(false) }
                var loadError by remember { mutableStateOf<String?>(null) }
                var loadAttempt by remember { mutableIntStateOf(0) }
                var sessionId by remember { mutableStateOf<String?>(null) }

                val snackbar = remember { SnackbarHostState() }
                val manager = containerService?.sessions
                val emptyStates = remember { MutableStateFlow<Map<String, ContainerState>>(emptyMap()) }
                val emptySetup = remember { MutableStateFlow<SetupTask?>(null) }
                val emptyVmReady = remember { MutableStateFlow<Set<String>>(emptySet()) }
                val vmReady by (containerService?.vmReadyInstances ?: emptyVmReady).collectAsState()
                val setupTask by (containerService?.setupState ?: emptySetup).collectAsState()
                val operationRunning = setupTask?.status == SetupStatus.RUNNING
                val storage = containerService?.storageEngine
                val installedRoots by produceState<Set<String>>(emptySet(), storage, instances, setupTask?.status) {
                    val snapshot = instances
                    value = withContext(Dispatchers.IO) {
                        snapshot.filter { it.runtime == InstanceRuntime.PROOT && storage?.isInstanceInitialized(it.id) == true }
                            .map { it.id }.toSet()
                    }
                }
                val states by (manager?.currentState ?: emptyStates).collectAsState()
                val visibleInstances = instances.map { it.copy(state = states[it.id] ?: ContainerState.STOPPED) }
                val session = visibleInstances.firstOrNull { it.id == sessionId }

                fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
                fun persist(updated: LinuxInstance) {
                    if (operationRunning) return
                    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        try {
                            withContext(kotlinx.coroutines.NonCancellable) {
                                saveMutex.withLock {
                                    repository.upsertInstance(updated)
                                    instances = repository.loadInstances()
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            snackbar.showSnackbar("Could not save instances: ${e.message}")
                        }
                    }
                }
                fun launch(instance: LinuxInstance, restart: Boolean = false) {
                    if (operationRunning) { message("Wait for the current background task to finish."); return }
                    val engine = manager
                    if (engine == null) { message("Container engine is still connecting. Try again shortly."); return }
                    scope.launch {
                        val state = engine.getInstanceState(instance.id)
                        if (state == ContainerState.RUNNING && !restart) { sessionId = instance.id; return@launch }
                        val success = if (state == ContainerState.SUSPENDED && !restart) {
                            engine.resumeActiveInstance()
                        } else {
                            engine.launchInstance(instance) { }
                        }
                        if (success) sessionId = instance.id
                        else snackbar.showSnackbar("${instance.name} could not start. Open its Logs for details.")
                    }
                }

                LaunchedEffect(progressRequest) { if (progressRequest > 0) sessionId = null }
                LaunchedEffect(loadAttempt) {
                    loaded = false
                    loadError = null
                    try {
                        instances = repository.loadInstances()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        loadError = "Could not load saved instances: ${e.message}"
                    } finally { loaded = true }
                }
                LaunchedEffect(setupTask?.instanceId, setupTask?.status) {
                    if (setupTask != null && setupTask?.status != SetupStatus.RUNNING && setupTask?.kind != "setup") loadAttempt++
                }
                LaunchedEffect(sessionId, states) {
                    val id = sessionId
                    if (id != null && states[id] == ContainerState.STOPPED && manager?.getInstanceState(id) == ContainerState.STOPPED) {
                        sessionId = null
                        snackbar.showSnackbar("Session ended. Open this instance's Logs for details.")
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MiuixTheme.colorScheme.background
                ) {
                    Box(Modifier.fillMaxSize()) {
                        if (!loaded) {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = MiuixTheme.colorScheme.primary)
                                Text(
                                    text = "Loading Linex",
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        } else if (loadError != null) {
                            Card(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                insideMargin = DpSize(20.dp, 20.dp),
                                cornerRadius = 22.dp
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "Unable to open saved library",
                                        fontSize = MiuixTheme.textStyles.title4.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LinexPalette.colors.error
                                    )
                                    Text(
                                        text = loadError!!,
                                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                                        color = MiuixTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Your saved file has been preserved. Retry loading before making changes.",
                                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    Button(
                                        text = "Retry loading",
                                        onClick = { loadAttempt++ },
                                        submit = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        } else if (session != null && session.sessionMode == SessionMode.SHELL && session.runtime == InstanceRuntime.PROOT) {
                            val shell = containerService?.containerManager?.getShell(session.id)
                            if (shell == null) {
                                Card(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(24.dp),
                                    insideMargin = DpSize(20.dp, 20.dp),
                                    cornerRadius = 22.dp
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Shell handle unavailable",
                                            fontSize = MiuixTheme.textStyles.headline1.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Button(
                                            text = "Return to instances",
                                            onClick = { sessionId = null },
                                            submit = true
                                        )
                                    }
                                }
                            } else {
                                ShellScreen(session.name, shell, onDetach = { sessionId = null }, onStop = {
                                    scope.launch {
                                        if (manager?.stopActiveInstance() == true) sessionId = null
                                        else message("Could not confirm shutdown. Check the instance logs.")
                                    }
                                })
                            }
                        } else if (session != null) {
                            SessionScreen(
                                instance = session,
                                endpoint = manager?.getDisplayEndpoint(session.id),
                                processGroup = manager?.getProcessGroup(session.id),
                                vmProcessId = manager?.getVmProcessId(session.id),
                                onSuspend = {
                                    scope.launch {
                                        if (manager?.suspendActiveInstance() == true) sessionId = null
                                        else message("Could not pause the session. See instance logs.")
                                    }
                                },
                                onShutdown = {
                                    scope.launch {
                                        if (manager?.stopActiveInstance() == true) sessionId = null
                                        else message("Shutdown is not confirmed. See instance logs and retry stopping.")
                                    }
                                },
                                onRestart = {
                                    scope.launch {
                                        if (manager?.stopActiveInstance() == true) {
                                            sessionId = null
                                            launch(session, restart = true)
                                        } else message("Could not restart because shutdown is not confirmed.")
                                    }
                                },
                                onDetach = { sessionId = null }
                            )
                        } else {
                            HubScreen(
                                instances = visibleInstances,
                                installedIds = installedRoots + vmReady,
                                setupTask = setupTask,
                                progressRequest = progressRequest,
                                onStartSetup = { instance, document ->
                                    val service = containerService
                                    if (service == null) message("Background engine is still connecting. Try again shortly.")
                                    else {
                                        if (!androidx.core.app.NotificationManagerCompat.from(this@MainActivity).areNotificationsEnabled()) {
                                            message("Notifications are disabled. Enable Linex notifications in Android Settings to see background progress.")
                                            checkNotificationPermission()
                                        }
                                        service.startSetup(instance, document)
                                    }
                                },
                                onCancelSetup = { containerService?.cancelSetup(it) },
                                onClearSetup = { containerService?.clearSetup(it) },
                                onLaunchInstance = { launch(it) },
                                onSuspendInstance = {
                                    scope.launch {
                                        if (manager?.suspendActiveInstance() != true) message("Could not pause the session.")
                                    }
                                },
                                onStopInstance = {
                                    scope.launch {
                                        if (manager?.stopActiveInstance() != true) message("Shutdown is not confirmed. See instance logs.")
                                    }
                                },
                                onCloneInstance = { source ->
                                    val clone = source.copy(id = UUID.randomUUID().toString(), name = "${source.name} (Copy)", state = ContainerState.STOPPED)
                                    containerService?.startClone(source, clone)
                                },
                                onDeleteInstance = { instance -> containerService?.startDelete(instance) },
                                onCreateInstance = { persist(it) },
                                onUpdateInstance = { updated -> persist(updated) }
                            )
                        }
                        SnackbarHost(
                            hostState = snackbar,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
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
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        progressRequest++
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onDestroy() {
        if (isServiceBound) { unbindService(serviceConnection); isServiceBound = false }
        super.onDestroy()
    }
}
