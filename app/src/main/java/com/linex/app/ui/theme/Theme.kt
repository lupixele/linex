package com.linex.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme as m3DarkColorScheme
import androidx.compose.material3.lightColorScheme as m3LightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.linex.app.data.DistroType
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColorScheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColorScheme

@Immutable
data class LinexSemanticColors(
    val isDark: Boolean,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val terminalBackground: Color,
    val terminalText: Color,
    val terminalMuted: Color,
)

private val LightSemanticColors = LinexSemanticColors(
    isDark = false,
    success = Color(0xFF1A9E49),
    successContainer = Color(0xFFE6F7EC),
    warning = Color(0xFFC97A00),
    warningContainer = Color(0xFFFFF3DF),
    error = Color(0xFFD93025),
    errorContainer = Color(0xFFFDECEB),
    terminalBackground = Color(0xFF101318),
    terminalText = Color(0xFFE5EAF2),
    terminalMuted = Color(0xFF8B95A5),
)

private val DarkSemanticColors = LinexSemanticColors(
    isDark = true,
    success = Color(0xFF32D76D),
    successContainer = Color(0xFF163321),
    warning = Color(0xFFFFAE2B),
    warningContainer = Color(0xFF3A2A10),
    error = Color(0xFFFF5A4F),
    errorContainer = Color(0xFF3D1917),
    terminalBackground = Color(0xFF0C0E12),
    terminalText = Color(0xFFE5EAF2),
    terminalMuted = Color(0xFF8A94A3),
)

val LocalLinexColors = staticCompositionLocalOf { DarkSemanticColors }

object LinexPalette {
    val colors: LinexSemanticColors
        @Composable get() = LocalLinexColors.current

    fun distroAccent(distro: DistroType): Color = when (distro) {
        DistroType.ALPINE -> Color(0xFF0D597F)
        DistroType.UBUNTU_JAMMY -> Color(0xFFE95420)
        DistroType.DEBIAN_BOOKWORM -> Color(0xFFC65A1E)
        DistroType.LOCAL_ROOTFS -> Color(0xFF0E8A7D)
        DistroType.DEBIAN_TRIXIE_VM -> Color(0xFFA81D33)
    }

    fun distroBadge(distro: DistroType): String = when (distro) {
        DistroType.ALPINE -> "AL"
        DistroType.UBUNTU_JAMMY -> "UB"
        DistroType.DEBIAN_BOOKWORM -> "UM"
        DistroType.LOCAL_ROOTFS -> "SH"
        DistroType.DEBIAN_TRIXIE_VM -> "VM"
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun LinexTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val miuixColors = if (darkTheme) miuixDarkColorScheme() else miuixLightColorScheme()
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val materialColors = if (darkTheme) {
        m3DarkColorScheme(
            primary = miuixColors.primary,
            onPrimary = miuixColors.onPrimary,
            primaryContainer = miuixColors.tertiaryContainer,
            onPrimaryContainer = miuixColors.onTertiaryContainer,
            secondary = miuixColors.onSurfaceVariantSummary,
            onSecondary = miuixColors.onPrimary,
            secondaryContainer = miuixColors.secondaryContainer,
            onSecondaryContainer = miuixColors.onSurface,
            background = miuixColors.background,
            onBackground = miuixColors.onBackground,
            surface = miuixColors.surface,
            onSurface = miuixColors.onSurface,
            surfaceVariant = miuixColors.surfaceContainer,
            onSurfaceVariant = miuixColors.onSurfaceVariantSummary,
            outline = miuixColors.outline,
            outlineVariant = miuixColors.dividerLine,
            error = semantic.error,
            onError = Color.White,
            errorContainer = semantic.errorContainer,
            onErrorContainer = semantic.error,
        )
    } else {
        m3LightColorScheme(
            primary = miuixColors.primary,
            onPrimary = miuixColors.onPrimary,
            primaryContainer = miuixColors.tertiaryContainer,
            onPrimaryContainer = miuixColors.onTertiaryContainer,
            secondary = miuixColors.onSurfaceVariantSummary,
            onSecondary = miuixColors.onPrimary,
            secondaryContainer = miuixColors.secondaryContainer,
            onSecondaryContainer = miuixColors.onSurface,
            background = miuixColors.background,
            onBackground = miuixColors.onBackground,
            surface = miuixColors.surface,
            onSurface = miuixColors.onSurface,
            surfaceVariant = miuixColors.surfaceContainer,
            onSurfaceVariant = miuixColors.onSurfaceVariantSummary,
            outline = miuixColors.outline,
            outlineVariant = miuixColors.dividerLine,
            error = semantic.error,
            onError = Color.White,
            errorContainer = semantic.errorContainer,
            onErrorContainer = semantic.error,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val barColor = miuixColors.background.toArgb()
            @Suppress("DEPRECATION")
            window.statusBarColor = barColor
            @Suppress("DEPRECATION")
            window.navigationBarColor = barColor
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalLinexColors provides semantic) {
        MiuixTheme(
            colors = miuixColors,
            textStyles = defaultTextStyles(),
        ) {
            MaterialTheme(
                colorScheme = materialColors,
                content = content
            )
        }
    }
}
