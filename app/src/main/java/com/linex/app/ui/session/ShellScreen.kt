package com.linex.app.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linex.app.core.ShellSession
import com.linex.app.ui.theme.LinexActionButton
import com.linex.app.ui.theme.LinexButtonTone
import com.linex.app.ui.theme.LinexPalette
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape

@Composable
fun ShellScreen(name: String, shell: ShellSession, onDetach: () -> Unit, onStop: () -> Unit) {
    BackHandler(onBack = onDetach)
    val output by shell.output.collectAsState()
    val scroll = rememberScrollState()
    var line by remember(shell) { mutableStateOf("") }
    var failed by remember(shell) { mutableStateOf(false) }
    val semantic = LinexPalette.colors

    fun send() {
        failed = !shell.send(line)
        if (!failed) line = ""
    }

    LaunchedEffect(output) { scroll.scrollTo(scroll.maxValue) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MiuixTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header toolbar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SmoothRoundedCornerShape(18.dp),
                color = MiuixTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name,
                            fontSize = MiuixTheme.textStyles.headline2.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Command shell",
                            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    LinexActionButton(
                        text = "Clear",
                        onClick = shell::clear,
                        tone = LinexButtonTone.Secondary,
                        cornerRadius = 11.dp,
                        compact = true
                    )
                    LinexActionButton(
                        text = "Detach",
                        onClick = onDetach,
                        tone = LinexButtonTone.Tonal,
                        cornerRadius = 11.dp,
                        compact = true
                    )
                    LinexActionButton(
                        text = "Stop",
                        onClick = onStop,
                        tone = LinexButtonTone.Danger,
                        cornerRadius = 11.dp,
                        compact = true
                    )
                }
            }

            // Terminal output surface
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(SmoothRoundedCornerShape(18.dp))
                    .background(semantic.terminalBackground)
                    .verticalScroll(scroll)
                    .padding(12.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = output,
                        color = semantic.terminalText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            // Status / warning note
            Text(
                text = if (failed) {
                    "Input unavailable. Retry or restart the session."
                } else {
                    "Line shell · Input is visible. Avoid passwords and full-screen programs."
                },
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = if (failed) semantic.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // Command composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = line,
                    onValueChange = { if (it.length <= 8192) line = it },
                    modifier = Modifier.weight(1f),
                    label = "Enter a command",
                    singleLine = true,
                    backgroundColor = MiuixTheme.colorScheme.surface,
                    insideMargin = DpSize(14.dp, 12.dp),
                    textStyle = TextStyle(
                        color = MiuixTheme.colorScheme.onSurface,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(onSend = { send() })
                )
                LinexActionButton(
                    text = "Send",
                    onClick = { send() },
                    tone = LinexButtonTone.Primary,
                    leadingIcon = Icons.AutoMirrored.Rounded.Send,
                    cornerRadius = 16.dp,
                    modifier = Modifier.heightIn(min = 50.dp)
                )
            }
        }
    }
}
