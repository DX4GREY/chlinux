package com.chlinux.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.chlinux.app.terminal.AppAccentColor
import com.chlinux.app.terminal.AppThemeMode
import com.chlinux.app.terminal.UiAppearanceConfig
import com.chlinux.app.terminal.UiCardStyle

val LocalUiAppearanceConfig = compositionLocalOf { UiAppearanceConfig() }

@Composable
fun ChLinuxCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val ui = LocalUiAppearanceConfig.current
    val cs = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium

    when (ui.cardStyle) {
        UiCardStyle.ELEVATED -> {
            ElevatedCard(
                modifier = modifier,
                shape = shape,
                colors = if (containerColor != null) {
                    CardDefaults.elevatedCardColors(containerColor = containerColor)
                } else {
                    CardDefaults.elevatedCardColors()
                },
                content = content
            )
        }

        UiCardStyle.FILLED -> {
            Card(
                modifier = modifier,
                shape = shape,
                colors = CardDefaults.cardColors(
                    containerColor = containerColor ?: cs.surfaceContainerHigh
                ),
                content = content
            )
        }

        UiCardStyle.OUTLINED -> {
            OutlinedCard(
                modifier = modifier,
                shape = shape,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.85f)),
                colors = CardDefaults.outlinedCardColors(
                    containerColor = containerColor ?: cs.surfaceContainerLowest
                ),
                content = content
            )
        }
    }
}

private fun buildAccentColorScheme(accent: AppAccentColor, darkTheme: Boolean): ColorScheme {
    return if (darkTheme) {
        when (accent) {
            AppAccentColor.BLUE -> darkColorScheme(
                primary = Color(0xFF93C5FD),
                onPrimary = Color(0xFF0A2E5C),
                primaryContainer = Color(0xFF1D4ED8),
                onPrimaryContainer = Color(0xFFDBEAFE),
                secondary = Color(0xFF94A3B8),
                onSecondary = Color(0xFF1E293B),
                secondaryContainer = Color(0xFF263348),
                onSecondaryContainer = Color(0xFFE2E8F0),
                tertiary = Color(0xFF67E8F9),
                onTertiary = Color(0xFF083344),
                tertiaryContainer = Color(0xFF155E75),
                onTertiaryContainer = Color(0xFFCFFAFE)
            )
            AppAccentColor.EMERALD -> darkColorScheme(
                primary = Color(0xFF6EE7B7),
                onPrimary = Color(0xFF064E3B),
                primaryContainer = Color(0xFF047857),
                onPrimaryContainer = Color(0xFFD1FAE5),
                secondary = Color(0xFFA7F3D0),
                onSecondary = Color(0xFF064E3B),
                secondaryContainer = Color(0xFF1F3B34),
                onSecondaryContainer = Color(0xFFD1FAE5),
                tertiary = Color(0xFF93C5FD),
                onTertiary = Color(0xFF1E3A8A),
                tertiaryContainer = Color(0xFF1E3A5F),
                onTertiaryContainer = Color(0xFFDBEAFE)
            )
            AppAccentColor.CYAN -> darkColorScheme(
                primary = Color(0xFF67E8F9),
                onPrimary = Color(0xFF083344),
                primaryContainer = Color(0xFF0E7490),
                onPrimaryContainer = Color(0xFFCFFAFE),
                secondary = Color(0xFFA5F3FC),
                onSecondary = Color(0xFF164E63),
                secondaryContainer = Color(0xFF1A3A44),
                onSecondaryContainer = Color(0xFFCFFAFE),
                tertiary = Color(0xFFA5B4FC),
                onTertiary = Color(0xFF1E1B4B),
                tertiaryContainer = Color(0xFF312E81),
                onTertiaryContainer = Color(0xFFE0E7FF)
            )
            AppAccentColor.VIOLET -> darkColorScheme(
                primary = Color(0xFFC4B5FD),
                onPrimary = Color(0xFF2E1065),
                primaryContainer = Color(0xFF5B21B6),
                onPrimaryContainer = Color(0xFFEDE9FE),
                secondary = Color(0xFFDDD6FE),
                onSecondary = Color(0xFF3B0764),
                secondaryContainer = Color(0xFF32264A),
                onSecondaryContainer = Color(0xFFEDE9FE),
                tertiary = Color(0xFFF9A8D4),
                onTertiary = Color(0xFF500724),
                tertiaryContainer = Color(0xFF831843),
                onTertiaryContainer = Color(0xFFFCE7F3)
            )
            AppAccentColor.AMBER -> darkColorScheme(
                primary = Color(0xFFFCD34D),
                onPrimary = Color(0xFF451A03),
                primaryContainer = Color(0xFFB45309),
                onPrimaryContainer = Color(0xFFFEF3C7),
                secondary = Color(0xFFFDE68A),
                onSecondary = Color(0xFF451A03),
                secondaryContainer = Color(0xFF42321C),
                onSecondaryContainer = Color(0xFFFEF3C7),
                tertiary = Color(0xFF6EE7B7),
                onTertiary = Color(0xFF064E3B),
                tertiaryContainer = Color(0xFF065F46),
                onTertiaryContainer = Color(0xFFD1FAE5)
            )
            AppAccentColor.ROSE -> darkColorScheme(
                primary = Color(0xFFFDA4AF),
                onPrimary = Color(0xFF4C0519),
                primaryContainer = Color(0xFFBE123C),
                onPrimaryContainer = Color(0xFFFFE4E6),
                secondary = Color(0xFFFECDD3),
                onSecondary = Color(0xFF4C0519),
                secondaryContainer = Color(0xFF45242D),
                onSecondaryContainer = Color(0xFFFFE4E6),
                tertiary = Color(0xFFC4B5FD),
                onTertiary = Color(0xFF2E1065),
                tertiaryContainer = Color(0xFF4C1D95),
                onTertiaryContainer = Color(0xFFEDE9FE)
            )
            AppAccentColor.CRIMSON -> darkColorScheme(
                primary = Color(0xFFFCA5A5),
                onPrimary = Color(0xFF450A0A),
                primaryContainer = Color(0xFF991B1B),
                onPrimaryContainer = Color(0xFFFEE2E2),
                secondary = Color(0xFFFECACA),
                onSecondary = Color(0xFF450A0A),
                secondaryContainer = Color(0xFF422222),
                onSecondaryContainer = Color(0xFFFEE2E2),
                tertiary = Color(0xFFFDBA74),
                onTertiary = Color(0xFF431407),
                tertiaryContainer = Color(0xFF9A3412),
                onTertiaryContainer = Color(0xFFFFEDD5)
            )
            AppAccentColor.MONOCHROME -> darkColorScheme(
                primary = Color(0xFFE2E8F0),
                onPrimary = Color(0xFF0F172A),
                primaryContainer = Color(0xFF334155),
                onPrimaryContainer = Color(0xFFF8FAFC),
                secondary = Color(0xFFCBD5E1),
                onSecondary = Color(0xFF1E293B),
                secondaryContainer = Color(0xFF262A30),
                onSecondaryContainer = Color(0xFFF1F5F9),
                tertiary = Color(0xFF94A3B8),
                onTertiary = Color(0xFF0F172A),
                tertiaryContainer = Color(0xFF1E293B),
                onTertiaryContainer = Color(0xFFE2E8F0)
            )
        }
    } else {
        when (accent) {
            AppAccentColor.BLUE -> lightColorScheme(
                primary = Color(0xFF1D4ED8),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDBEAFE),
                onPrimaryContainer = Color(0xFF1E3A8A),
                secondary = Color(0xFF475569),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE2E8F0),
                onSecondaryContainer = Color(0xFF1E293B),
                tertiary = Color(0xFF0E7490),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFCFFAFE),
                onTertiaryContainer = Color(0xFF164E63)
            )
            AppAccentColor.EMERALD -> lightColorScheme(
                primary = Color(0xFF047857),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD1FAE5),
                onPrimaryContainer = Color(0xFF064E3B),
                secondary = Color(0xFF0F766E),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFCCFBF1),
                onSecondaryContainer = Color(0xFF134E4A),
                tertiary = Color(0xFF1D4ED8),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFDBEAFE),
                onTertiaryContainer = Color(0xFF1E3A8A)
            )
            AppAccentColor.CYAN -> lightColorScheme(
                primary = Color(0xFF0E7490),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFCFFAFE),
                onPrimaryContainer = Color(0xFF164E63),
                secondary = Color(0xFF0369A1),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE0F2FE),
                onSecondaryContainer = Color(0xFF0C4A6E),
                tertiary = Color(0xFF4338CA),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFE0E7FF),
                onTertiaryContainer = Color(0xFF312E81)
            )
            AppAccentColor.VIOLET -> lightColorScheme(
                primary = Color(0xFF6D28D9),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFEDE9FE),
                onPrimaryContainer = Color(0xFF4C1D95),
                secondary = Color(0xFF7E22CE),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFF3E8FF),
                onSecondaryContainer = Color(0xFF581C87),
                tertiary = Color(0xFFBE185D),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFCE7F3),
                onTertiaryContainer = Color(0xFF831843)
            )
            AppAccentColor.AMBER -> lightColorScheme(
                primary = Color(0xFFB45309),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFEF3C7),
                onPrimaryContainer = Color(0xFF78350F),
                secondary = Color(0xFFA16207),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFEF9C3),
                onSecondaryContainer = Color(0xFF713F12),
                tertiary = Color(0xFF047857),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFD1FAE5),
                onTertiaryContainer = Color(0xFF064E3B)
            )
            AppAccentColor.ROSE -> lightColorScheme(
                primary = Color(0xFFBE123C),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFE4E6),
                onPrimaryContainer = Color(0xFF881337),
                secondary = Color(0xFF9D174D),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFCE7F3),
                onSecondaryContainer = Color(0xFF831843),
                tertiary = Color(0xFF6D28D9),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFEDE9FE),
                onTertiaryContainer = Color(0xFF4C1D95)
            )
            AppAccentColor.CRIMSON -> lightColorScheme(
                primary = Color(0xFFB91C1C),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFEE2E2),
                onPrimaryContainer = Color(0xFF7F1D1D),
                secondary = Color(0xFFC2410C),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFFEDD5),
                onSecondaryContainer = Color(0xFF7C2D12),
                tertiary = Color(0xFF475569),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFE2E8F0),
                onTertiaryContainer = Color(0xFF1E293B)
            )
            AppAccentColor.MONOCHROME -> lightColorScheme(
                primary = Color(0xFF1E293B),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE2E8F0),
                onPrimaryContainer = Color(0xFF0F172A),
                secondary = Color(0xFF475569),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFF1F5F9),
                onSecondaryContainer = Color(0xFF1E293B),
                tertiary = Color(0xFF334155),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFE2E8F0),
                onTertiaryContainer = Color(0xFF0F172A)
            )
        }
    }
}

@Composable
fun ChLinuxTheme(
    uiConfig: UiAppearanceConfig = UiAppearanceConfig(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (uiConfig.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
    }

    val baseScheme = when {
        uiConfig.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> buildAccentColorScheme(uiConfig.accentColor, darkTheme)
    }

    val colorScheme = if (uiConfig.themeMode == AppThemeMode.AMOLED) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF111111),
            surfaceContainerHigh = Color(0xFF181818),
            surfaceContainerHighest = Color(0xFF222222)
        )
    } else {
        baseScheme
    }

    val corners = uiConfig.cornerStyle
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((corners.smallDp - 2).coerceAtLeast(2).dp),
        small = RoundedCornerShape(corners.smallDp.dp),
        medium = RoundedCornerShape(corners.mediumDp.dp),
        large = RoundedCornerShape(corners.largeDp.dp),
        extraLarge = RoundedCornerShape((corners.largeDp + 6).dp)
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * uiConfig.uiFontScale).coerceIn(0.75f, 1.8f)
    )

    CompositionLocalProvider(
        LocalUiAppearanceConfig provides uiConfig,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            content = content
        )
    }
}
