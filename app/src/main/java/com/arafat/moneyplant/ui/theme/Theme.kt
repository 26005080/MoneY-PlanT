package com.arafat.moneyplant.ui.theme

import android.content.res.Resources
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.arafat.moneyplant.domain.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = OnEmeraldLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = LeafSecondaryLight,
    onSecondary = OnLeafLight,
    secondaryContainer = LeafContainerLight,
    onSecondaryContainer = OnLeafContainerLight,
    tertiary = GoldCoinTertiaryLight,
    onTertiary = OnGoldCoinLight,
    tertiaryContainer = GoldCoinContainerLight,
    onTertiaryContainer = OnGoldCoinContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    errorContainer = ErrorContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = OnEmeraldDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = LeafSecondaryDark,
    onSecondary = OnLeafDark,
    secondaryContainer = LeafContainerDark,
    onSecondaryContainer = OnLeafContainerDark,
    tertiary = GoldCoinTertiaryDark,
    onTertiary = OnGoldCoinDark,
    tertiaryContainer = GoldCoinContainerDark,
    onTertiaryContainer = OnGoldCoinContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    errorContainer = ErrorContainerDark
)

@Immutable
data class MoneyPlantSemanticColors(
    val deposit: Color,
    val depositContainer: Color,
    val withdrawal: Color,
    val withdrawalContainer: Color,
    val isDark: Boolean
)

val LocalSemanticColors = staticCompositionLocalOf {
    MoneyPlantSemanticColors(
        deposit = DepositGreenLight,
        depositContainer = DepositGreenContainerLight,
        withdrawal = WithdrawRedOrangeLight,
        withdrawalContainer = WithdrawContainerLight,
        isDark = false
    )
}

val LocalAppStrings = staticCompositionLocalOf<Resources> {
    error("LocalAppStrings not provided")
}

val MoneyPlantShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MoneyPlantTheme(
    themeMode: ThemeMode,
    language: String,
    localizedResources: Resources,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val semanticColors = if (isDark) {
        MoneyPlantSemanticColors(
            deposit = DepositGreenDark,
            depositContainer = DepositGreenContainerDark,
            withdrawal = WithdrawRedOrangeDark,
            withdrawalContainer = WithdrawContainerDark,
            isDark = true
        )
    } else {
        MoneyPlantSemanticColors(
            deposit = DepositGreenLight,
            depositContainer = DepositGreenContainerLight,
            withdrawal = WithdrawRedOrangeLight,
            withdrawalContainer = WithdrawContainerLight,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalSemanticColors provides semanticColors,
        LocalAppStrings provides localizedResources
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildMoneyPlantTypography(language),
            shapes = MoneyPlantShapes,
            content = content
        )
    }
}
