package com.linex.app.ui.hub

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linex.app.core.AppLogger
import com.linex.app.data.LinuxInstance
import com.linex.app.ui.theme.LinexActionButton
import com.linex.app.ui.theme.LinexButtonTone
import com.linex.app.ui.theme.LinexPalette
import com.linex.app.ui.theme.LinexSheetDialog
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape

@Composable
fun LogViewerDialog(
    selectedInstance: LinuxInstance? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val allLogs by AppLogger.logs.collectAsState()
    val loading by AppLogger.loading.collectAsState()
    val storageError by AppLogger.storageError.collectAsState()
    var query by remember { mutableStateOf("") }
    var followOutput by remember { mutableStateOf(true) }
    var confirmClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val semantic = LinexPalette.colors

    val instanceLogs = remember(allLogs, selectedInstance?.id) {
        allLogs.filter { selectedInstance == null || it.instanceId == selectedInstance.id }
    }
    val filteredLogs = remember(instanceLogs, query) {
        instanceLogs.filter { query.isBlank() || it.toString().contains(query, ignoreCase = true) }
    }

    LaunchedEffect(filteredLogs.lastOrNull(), followOutput) {
        if (followOutput && filteredLogs.isNotEmpty()) {
            listState.scrollToItem(filteredLogs.size - 1)
        }
    }

    if (confirmClear) {
        LinexSheetDialog(
            onDismissRequest = { confirmClear = false },
            title = "Clear saved diagnostics?",
            summary = "This removes the saved output for ${selectedInstance?.name ?: "all instances"}. New output will still be recorded.",
            maxWidth = 400.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    text = "Cancel",
                    onClick = { confirmClear = false },
                    modifier = Modifier.weight(1f)
                )
                LinexActionButton(
                    text = "Clear logs",
                    onClick = { AppLogger.clear(selectedInstance?.id); confirmClear = false },
                    tone = LinexButtonTone.Danger,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                )
            }
        }
    }

    LinexSheetDialog(
        onDismissRequest = onDismiss,
        maxWidth = 680.dp,
        maxHeightFraction = 0.92f,
        insidePadding = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (selectedInstance != null) "${selectedInstance.name} logs" else "All diagnostic logs",
                        fontSize = MiuixTheme.textStyles.title4.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (loading) "Loading saved diagnostics…" else "${instanceLogs.size} entries · saved on this device",
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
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

            TextField(
                value = query,
                onValueChange = { query = it },
                label = "Search diagnostics",
                singleLine = true,
                backgroundColor = MiuixTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp
            ) {
                SuperSwitch(
                    title = "Follow live output",
                    checked = followOutput,
                    onCheckedChange = { followOutput = it },
                    insideMargin = DpSize(14.dp, 8.dp)
                )
            }

            storageError?.let {
                Text(
                    text = it,
                    color = semantic.error,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize
                )
            }

            // Log console
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(SmoothRoundedCornerShape(16.dp))
                    .background(semantic.terminalBackground)
                    .padding(10.dp)
            ) {
                if (filteredLogs.isEmpty()) {
                    Text(
                        text = when {
                            loading -> "Loading saved diagnostics…"
                            query.isNotBlank() -> "No entries match your search."
                            else -> "No logs recorded for this instance yet.\nStart it to capture download, setup, and session output."
                        },
                        color = semantic.terminalMuted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredLogs) { entry ->
                            val text = entry.toString()
                            val lineColor = when {
                                text.contains("ERROR", ignoreCase = true) || text.contains("failed", ignoreCase = true) || text.contains("EXCEPTION", ignoreCase = true) -> Color(0xFFFF5A4F)
                                text.contains("Warning", ignoreCase = true) || text.contains("WARN", ignoreCase = true) -> Color(0xFFFFAE2B)
                                text.contains("SUCCESS", ignoreCase = true) || text.contains("complete", ignoreCase = true) -> Color(0xFF32D76D)
                                else -> Color(0xFFD6DCE6)
                            }
                            Text(
                                text = text,
                                color = lineColor,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }

            // Footer action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinexActionButton(
                    text = "Clear",
                    onClick = { confirmClear = true },
                    enabled = instanceLogs.isNotEmpty() && !loading,
                    tone = LinexButtonTone.Secondary,
                    leadingIcon = Icons.Rounded.DeleteSweep,
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
                LinexActionButton(
                    text = "Copy",
                    onClick = {
                        val fullText = AppLogger.getLogsAsText(selectedInstance?.id)
                        clipboardManager.setText(AnnotatedString(fullText))
                        Toast.makeText(context, "Copied ${instanceLogs.size} entries", Toast.LENGTH_SHORT).show()
                    },
                    enabled = instanceLogs.isNotEmpty() && !loading,
                    tone = LinexButtonTone.Tonal,
                    leadingIcon = Icons.Rounded.ContentCopy,
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
                LinexActionButton(
                    text = "Export",
                    onClick = { AppLogger.shareLogs(context, selectedInstance?.id, selectedInstance?.name) },
                    enabled = instanceLogs.isNotEmpty() && !loading,
                    tone = LinexButtonTone.Primary,
                    leadingIcon = Icons.Rounded.Share,
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
