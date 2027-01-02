package com.linex.app.ui.hub

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.linex.app.core.SetupStatus
import com.linex.app.ui.theme.LinexActionButton
import com.linex.app.ui.theme.LinexButtonTone
import com.linex.app.ui.theme.LinexPalette
import com.linex.app.ui.theme.LinexProgressBar
import com.linex.app.ui.theme.LinexSheetDialog
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadProgressDialog(
    instanceName: String,
    operationKind: String = "setup",
    progress: Float,
    stage: String = "Preparing setup",
    startedAtMillis: Long = System.currentTimeMillis(),
    lastProgressAtMillis: Long = startedAtMillis,
    statusText: String = "Downloading rootfs archive…",
    error: String? = null,
    taskStatus: SetupStatus = SetupStatus.RUNNING,
    onBackground: () -> Unit,
    onClose: () -> Unit,
    onViewLogs: () -> Unit = {},
    logsAvailable: Boolean = true,
    onRetry: () -> Unit = {},
    onCancel: () -> Unit
) {
    val running = taskStatus == SetupStatus.RUNNING
    var now by remember(startedAtMillis) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtMillis, taskStatus) {
        while (running) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    fun duration(milliseconds: Long): String {
        val seconds = (milliseconds.coerceAtLeast(0) / 1_000)
        return "${seconds / 60}m ${seconds % 60}s"
    }

    val title = when (taskStatus) {
        SetupStatus.COMPLETE -> "Task completed"
        SetupStatus.FAILED -> "Task failed"
        SetupStatus.CANCELLED -> "Task cancelled"
        SetupStatus.RUNNING -> stage
    }

    LinexSheetDialog(
        onDismissRequest = { if (running) onBackground() else onClose() },
        dismissOnClickOutside = false,
        title = title,
        summary = instanceName,
        maxWidth = 460.dp
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = DpSize(16.dp, 14.dp),
                cornerRadius = 18.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (running) {
                        LinexProgressBar(
                            progress = progress.takeIf { it >= 0f }
                        )
                        if (progress >= 0f) {
                            Text(
                                text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}% " +
                                    if (stage == "Extracting") "of archive read" else "of this stage",
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                    Text(
                        text = error ?: statusText,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = if (error != null) LinexPalette.colors.error else MiuixTheme.colorScheme.onSurface
                    )
                    if (running) {
                        Text(
                            text = "Elapsed ${duration(now - startedAtMillis)}",
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }

            if (running) {
                if (now - lastProgressAtMillis >= 30_000) {
                    Text(
                        text = "No new progress for ${duration(now - lastProgressAtMillis)}. Open the logs for details; this does not necessarily mean setup has stopped.",
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = LinexPalette.colors.warning
                    )
                }
                Text(
                    text = if (stage == "Extracting") {
                        "Large Linux images contain hundreds of thousands of files. Archive progress does not predict time remaining; finishing links and configuration follows. You can leave Linex or turn the screen off."
                    } else {
                        "This task continues in the background, even with the screen off. Follow progress in notifications."
                    },
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            } else {
                Text(
                    text = if (taskStatus == SetupStatus.COMPLETE && operationKind == "setup") {
                        "Return to the instance card and tap Launch to start the session."
                    } else {
                        "Check the instance list or logs for details."
                    },
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinexActionButton(
                text = if (running) "Cancel task" else "Close",
                onClick = { if (running) onCancel() else onClose() },
                enabled = !running || operationKind != "delete",
                tone = if (running) LinexButtonTone.Danger else LinexButtonTone.Secondary,
                compact = true
            )
            LinexActionButton(
                text = "View logs",
                onClick = onViewLogs,
                enabled = logsAvailable,
                tone = LinexButtonTone.Secondary,
                compact = true
            )
            if (error != null && operationKind == "setup") {
                LinexActionButton(
                    text = "Retry setup",
                    onClick = onRetry,
                    tone = LinexButtonTone.Primary,
                    compact = true
                )
            }
            if (running) {
                LinexActionButton(
                    text = "Run in background",
                    onClick = onBackground,
                    tone = LinexButtonTone.Primary,
                    compact = true
                )
            }
        }
    }
}
