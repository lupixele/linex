package com.linex.app.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlendModeColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.linex.app.data.DistroType
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.ArrowUpDownIntegrated
import top.yukonga.miuix.kmp.icon.icons.Check
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape

/**
 * Miuix-styled modal sheet/dialog backed by a native Compose [Dialog] so nested controls
 * and dropdown menus remain correctly layered without sharing global popup state.
 */
@Composable
fun LinexSheetDialog(
    onDismissRequest: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    maxWidth: Dp = 520.dp,
    maxHeightFraction: Float = 0.90f,
    title: String? = null,
    summary: String? = null,
    backgroundColor: Color = MiuixTheme.colorScheme.surfaceVariant,
    insidePadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = dismissOnClickOutside,
            dismissOnBackPress = dismissOnClickOutside,
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.windowDimming)
                .imePadding()
                .navigationBarsPadding()
                .pointerInput(dismissOnClickOutside) {
                    if (dismissOnClickOutside) {
                        detectTapGestures { onDismissRequest() }
                    }
                }
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            val wide = maxWidth >= 600.dp || this.maxWidth >= 640.dp
            val alignment = if (this.maxWidth >= 640.dp) Alignment.Center else Alignment.BottomCenter
            val maxHeight = this.maxHeight * maxHeightFraction
            val shape = SmoothRoundedCornerShape(28.dp)

            Surface(
                modifier = Modifier
                    .align(alignment)
                    .fillMaxWidth()
                    .widthIn(max = if (wide) maxWidth else 480.dp)
                    .heightIn(max = maxHeight)
                    .pointerInput(Unit) { detectTapGestures { /* consume outside taps */ } },
                shape = shape,
                color = backgroundColor
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(insidePadding)
                ) {
                    title?.let {
                        Text(
                            text = it,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = if (summary != null) 6.dp else 14.dp),
                            fontSize = MiuixTheme.textStyles.title3.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Start
                        )
                    }
                    summary?.let {
                        Text(
                            text = it,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Start
                        )
                    }
                    content()
                }
            }
        }
    }
}

/**
 * Dropdown row styled identically to Miuix SuperDropdown, using a window-local DropdownMenu
 * so it displays cleanly above Dialog surfaces and inside navigation drawers.
 */
@Composable
fun LinexDropdownRow(
    title: String,
    summary: String? = null,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    insideMargin: DpSize = DpSize(16.dp, 14.dp),
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val actionColor = if (enabled) {
        MiuixTheme.colorScheme.onSurfaceVariantActions
    } else {
        MiuixTheme.colorScheme.disabledOnSecondaryVariant
    }
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))

    Box(modifier = modifier.fillMaxWidth()) {
        BasicComponent(
            insideMargin = insideMargin,
            title = title,
            summary = summary,
            enabled = enabled,
            rightActions = {
                Text(
                    modifier = Modifier.widthIn(max = 150.dp),
                    text = items.getOrElse(safeIndex) { "" },
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = actionColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
                Image(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(10.dp, 16.dp),
                    imageVector = MiuixIcons.ArrowUpDownIntegrated,
                    colorFilter = ColorFilter.tint(actionColor),
                    contentDescription = null
                )
            },
            onClick = {
                if (enabled && items.isNotEmpty()) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    expanded = true
                }
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .widthIn(min = 210.dp, max = 300.dp)
                .background(MiuixTheme.colorScheme.surface)
        ) {
            items.forEachIndexed { index, option ->
                val selected = index == safeIndex
                val rowBg = if (selected) MiuixTheme.colorScheme.tertiaryContainer else MiuixTheme.colorScheme.surface
                val rowFg = if (selected) MiuixTheme.colorScheme.onTertiaryContainer else MiuixTheme.colorScheme.onSurface
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSelectedIndexChange(index)
                            expanded = false
                        }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = option,
                        modifier = Modifier.weight(1f),
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = rowFg
                    )
                    Image(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(18.dp),
                        imageVector = MiuixIcons.Check,
                        colorFilter = BlendModeColorFilter(
                            if (selected) rowFg else Color.Transparent,
                            BlendMode.SrcIn
                        ),
                        contentDescription = null
                    )
                }
            }
        }
    }
}

enum class LinexButtonTone { Primary, Secondary, Tonal, Danger, Ghost }

@Composable
fun LinexActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: LinexButtonTone = LinexButtonTone.Secondary,
    leadingIcon: ImageVector? = null,
    cornerRadius: Dp = 14.dp,
    compact: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val semantic = LinexPalette.colors
    val containerColor = when {
        !enabled && tone == LinexButtonTone.Primary -> MiuixTheme.colorScheme.disabledPrimaryButton
        !enabled && tone == LinexButtonTone.Ghost -> Color.Transparent
        !enabled -> MiuixTheme.colorScheme.disabledSecondaryVariant
        tone == LinexButtonTone.Primary -> MiuixTheme.colorScheme.primary
        tone == LinexButtonTone.Tonal -> MiuixTheme.colorScheme.tertiaryContainer
        tone == LinexButtonTone.Danger -> semantic.errorContainer
        tone == LinexButtonTone.Ghost -> Color.Transparent
        else -> MiuixTheme.colorScheme.secondaryVariant
    }
    val contentColor = when {
        !enabled && tone == LinexButtonTone.Primary -> MiuixTheme.colorScheme.disabledOnPrimaryButton
        !enabled -> MiuixTheme.colorScheme.disabledOnSecondaryVariant
        tone == LinexButtonTone.Primary -> MiuixTheme.colorScheme.onPrimary
        tone == LinexButtonTone.Tonal -> MiuixTheme.colorScheme.onTertiaryContainer
        tone == LinexButtonTone.Danger -> semantic.error
        tone == LinexButtonTone.Ghost -> MiuixTheme.colorScheme.primary
        else -> MiuixTheme.colorScheme.onSecondaryVariant
    }
    val hPad = if (compact) 12.dp else 16.dp
    val vPad = if (compact) 8.dp else 10.dp

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = enabled,
        modifier = modifier.semantics { role = Role.Button },
        shape = SmoothRoundedCornerShape(cornerRadius),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = hPad, vertical = vPad),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                color = contentColor,
                fontSize = if (compact) 13.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LinexStatusBadge(
    label: String,
    dotColor: Color,
    containerColor: Color,
    textColor: Color = dotColor,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun DistroAvatar(
    distro: DistroType,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val accent = LinexPalette.distroAccent(distro)
    val badge = LinexPalette.distroBadge(distro)
    Box(
        modifier = modifier
            .size(size)
            .clip(SmoothRoundedCornerShape(size * 0.30f))
            .background(accent.copy(alpha = if (LinexPalette.colors.isDark) 0.24f else 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = badge,
            color = if (LinexPalette.colors.isDark) {
                accent.copy(alpha = 0.95f)
            } else {
                accent
            },
            fontSize = (size.value * 0.34f).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp
        )
    }
}

@Composable
fun LinexChip(
    label: String,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.secondaryContainer,
    contentColor: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
) {
    Box(
        modifier = modifier
            .clip(SmoothRoundedCornerShape(9.dp))
            .background(color)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LinexProgressBar(
    progress: Float?,
    modifier: Modifier = Modifier,
    trackColor: Color = MiuixTheme.colorScheme.secondaryContainer,
    indicatorColor: Color = MiuixTheme.colorScheme.primary,
    height: Dp = 6.dp,
) {
    if (progress != null) {
        val clamped = progress.coerceIn(0f, 1f)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(CircleShape)
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(CircleShape)
                    .background(indicatorColor)
            )
        }
    } else {
        val transition = rememberInfiniteTransition(label = "linex-progress")
        val offset by transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "linex-progress-offset"
        )
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(CircleShape)
                .background(trackColor)
        ) {
            val segWidth = maxWidth * 0.35f
            val x = maxWidth * offset
            Box(
                modifier = Modifier
                    .padding(start = x.coerceAtLeast(0.dp))
                    .width((segWidth + x.coerceAtMost(0.dp)).coerceAtLeast(0.dp).coerceAtMost(maxWidth - x.coerceAtLeast(0.dp)))
                    .height(height)
                    .clip(CircleShape)
                    .background(indicatorColor)
            )
        }
    }
}
