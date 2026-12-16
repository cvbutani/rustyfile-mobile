package com.sonicstarsolutions.rustyfiles.app.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicstarsolutions.rustyfiles.app.R
import java.util.Locale

// ── Font families (bundled TTFs, SIL Open Font License; see assets/fonts) ────────────────

val BarlowFamily = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.barlow_semibold, FontWeight.SemiBold, FontStyle.Normal),
)

val BarlowCondensedFamily = FontFamily(
    Font(R.font.barlow_condensed_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold, FontStyle.Normal),
)

val DMMonoFamily = FontFamily(
    Font(R.font.dm_mono_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.dm_mono_medium, FontWeight.Medium, FontStyle.Normal),
)

// ── Foundry colour roles (DESIGN.md §2) ──────────────────────────────────────────────────

@Immutable
data class FoundryColors(
    val isDark: Boolean,
    val ground: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val rule: Color,
    val ruleStrong: Color,
    val accent: Color,
    val accentPressed: Color,
    val onAccent: Color,
    val accentTint: Color,
    val ok: Color,
    val warning: Color,
    val danger: Color,
    val scrim: Color,
    val snackBg: Color,
    val snackText: Color,
    val codeSurface: Color,
    val codeHeading: Color,
    val codeKey: Color,
    val codeString: Color,
    val codeComment: Color,
    val pourMeniscus: Color,
    val pourHeat: Color,
) {
    /** Image viewer / media matte is always dark in both themes. */
    val mediaMatte: Color = Color(0xFF0C0B0A)
    val mediaSurface: Color = Color(0xFF141210)
    val mediaInk: Color = Color(0xFFF1ECE2)
    val mediaInkSecondary: Color = Color(0xFFB7AEA0)
    val mediaInkTertiary: Color = Color(0xFF978E80)
    val mediaRule: Color = Color(0x1FF1ECE2)
    val mediaRuleStrong: Color = Color(0x33F1ECE2)
    val mediaOverlay: Color = Color(0x75181614)
    val mediaOverlaySoft: Color = Color(0x75181614)
}

val LightFoundryColors = FoundryColors(
    isDark = false,
    ground = Color(0xFFEFEAE1),
    surface = Color(0xFFF7F4EE),
    surfaceRaised = Color(0xFFE5DFD4),
    surfaceSunken = Color(0xFFDAD3C6),
    ink = Color(0xFF1B1916),
    inkSecondary = Color(0xFF5A534A),
    inkTertiary = Color(0xFF6B6358),
    rule = Color(0xFFCFC7BA),
    ruleStrong = Color(0xFFA79E90),
    accent = Color(0xFFB8431C),
    accentPressed = Color(0xFF9E3715),
    onAccent = Color(0xFFF7F4EE),
    accentTint = Color(0x1AB8431C),
    ok = Color(0xFF356046),
    warning = Color(0xFF7E5310),
    danger = Color(0xFFA12F25),
    scrim = Color(0x751B1916),
    snackBg = Color(0xFF1B1916),
    snackText = Color(0xFFF7F4EE),
    codeSurface = Color(0xFFF7F4EE),
    codeHeading = Color(0xFF1B1916),
    codeKey = Color(0xFF993A18),
    codeString = Color(0xFF356046),
    codeComment = Color(0xFF6B6358),
    pourMeniscus = Color(0xFFFFF1E8),
    pourHeat = Color(0xFFFFD9C6),
)

val DarkFoundryColors = FoundryColors(
    isDark = true,
    ground = Color(0xFF141210),
    surface = Color(0xFF1B1916),
    surfaceRaised = Color(0xFF24211D),
    surfaceSunken = Color(0xFF2F2B25),
    ink = Color(0xFFF1ECE2),
    inkSecondary = Color(0xFFB7AEA0),
    inkTertiary = Color(0xFF9C9385),
    rule = Color(0xFF342F29),
    ruleStrong = Color(0xFF4A443B),
    accent = Color(0xFFF27545),
    accentPressed = Color(0xFFFF8A5C),
    onAccent = Color(0xFF1B0E08),
    accentTint = Color(0x24F27545),
    ok = Color(0xFF86BD96),
    warning = Color(0xFFE0AE55),
    danger = Color(0xFFFF8A75),
    scrim = Color(0xA3000000),
    snackBg = Color(0xFFF1ECE2),
    snackText = Color(0xFF141210),
    codeSurface = Color(0xFF181614),
    codeHeading = Color(0xFFF1ECE2),
    codeKey = Color(0xFFF27545),
    codeString = Color(0xFF9BC8A9),
    codeComment = Color(0xFF9C9385),
    pourMeniscus = Color(0xFFFFF1E8),
    pourHeat = Color(0xFFFFD9C6),
)

private fun FoundryColors.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentTint,
        onPrimaryContainer = accent,
        inversePrimary = accentPressed,
        secondary = inkSecondary,
        onSecondary = surface,
        secondaryContainer = surfaceRaised,
        onSecondaryContainer = ink,
        tertiary = accentPressed,
        onTertiary = onAccent,
        tertiaryContainer = accentTint,
        onTertiaryContainer = accent,
        background = ground,
        onBackground = ink,
        surface = ground,
        onSurface = ink,
        surfaceVariant = surfaceRaised,
        onSurfaceVariant = inkSecondary,
        surfaceTint = accent,
        inverseSurface = snackBg,
        inverseOnSurface = snackText,
        error = danger,
        onError = surface,
        errorContainer = if (isDark) Color(0x29FF8A75) else Color(0x1FA12F25),
        onErrorContainer = danger,
        outline = ruleStrong,
        outlineVariant = rule,
        scrim = scrim,
        surfaceBright = surface,
        surfaceDim = surfaceSunken,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceRaised,
        surfaceContainerHighest = surfaceRaised,
    )
}

// ── Foundry typography (DESIGN.md §3) ────────────────────────────────────────────────────

@Immutable
data class FoundryType(
    // Barlow Condensed display moments
    val connectTitle: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 52.sp, lineHeight = 49.sp, letterSpacing = (-0.3).sp, color = Color.Unspecified,
    ),
    val screenTitle: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 39.sp, lineHeight = 37.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
    val topBarTitle: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp, lineHeight = 34.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
    val stateHeadline: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp, lineHeight = 31.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
    val sheetTitle: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 29.sp, lineHeight = 31.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
    val itemName: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 25.sp, lineHeight = 26.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
    val versionNumber: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 25.sp, lineHeight = 25.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
    val summaryCount: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp, lineHeight = 28.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
    val wordmark: TextStyle = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.Bold,
        fontSize = 27.sp, lineHeight = 27.sp, letterSpacing = 1.2.sp, color = Color.Unspecified,
    ),
    // Barlow UI
    val rowName: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Medium,
        fontSize = 16.sp, lineHeight = 20.sp, color = Color.Unspecified,
    ),
    val rowMeta: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp, lineHeight = 17.sp, color = Color.Unspecified,
    ),
    val body: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 21.sp, color = Color.Unspecified,
    ),
    val lead: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp, lineHeight = 23.sp, color = Color.Unspecified,
    ),
    val button: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp, color = Color.Unspecified,
    ),
    val sheetAction: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Medium,
        fontSize = 16.sp, lineHeight = 20.sp, color = Color.Unspecified,
    ),
    val sheetActionPrimary: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 20.sp, color = Color.Unspecified,
    ),
    val sheetSublabel: TextStyle = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp, lineHeight = 16.sp, color = Color.Unspecified,
    ),
    // DM Mono data
    val monoLabel: TextStyle = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp, color = Color.Unspecified,
    ),
    val monoMeta: TextStyle = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp, lineHeight = 16.sp, letterSpacing = 0.1.sp, color = Color.Unspecified,
    ),
    val monoSmall: TextStyle = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp, color = Color.Unspecified,
    ),
    val monoValue: TextStyle = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp, color = Color.Unspecified,
    ),
    val monoPercent: TextStyle = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Medium,
        fontSize = 13.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp, color = Color.Unspecified,
    ),
    val stamp: TextStyle = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Medium,
        fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.8.sp, color = Color.Unspecified,
    ),
    val code: TextStyle = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 21.sp, letterSpacing = 0.sp, color = Color.Unspecified,
    ),
)

val FoundryTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 52.sp, lineHeight = 49.sp, letterSpacing = (-0.3).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 39.sp, lineHeight = 37.sp, letterSpacing = 0.sp,
    ),
    displaySmall = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 31.sp, lineHeight = 33.sp, letterSpacing = 0.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp, lineHeight = 31.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 29.sp, lineHeight = 31.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = BarlowCondensedFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 25.sp, lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp, lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp, lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Medium,
        fontSize = 15.sp, lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 22.5.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp, lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BarlowFamily, fontWeight = FontWeight.Medium,
        fontSize = 13.sp, lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = DMMonoFamily, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.7.sp,
    ),
)

// ── Shapes ───────────────────────────────────────────────────────────────────────────────

/** Clipped-square emblem: bottom-right corner cut at 72%. */
val EmblemShape = GenericShape { size, _ ->
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height * 0.72f)
    lineTo(size.width * 0.72f, size.height)
    lineTo(0f, size.height)
    close()
}

/** Extended Upload FAB: rounded pill-ish rectangle with a cut bottom-right corner (px values). */
fun fabCutShape(radiusPx: Float = 45f, cutPx: Float = 39f) = GenericShape { size, _ ->
    val r = radiusPx
    val c = cutPx
    val w = size.width
    val h = size.height
    val rr = minOf(r, w / 2f, h / 2f)
    moveTo(rr, 0f)
    lineTo(w - rr, 0f)
    arcTo(Rect(w - 2 * rr, 0f, w, 2 * rr), -90f, 90f, false)
    lineTo(w, h - c)
    lineTo(w - c, h)
    lineTo(rr, h)
    arcTo(Rect(0f, h - 2 * rr, 2 * rr, h), 90f, 90f, false)
    lineTo(0f, rr)
    arcTo(Rect(0f, 0f, 2 * rr, 2 * rr), 180f, 90f, false)
    close()
}

val FieldShape = RoundedCornerShape(10.dp)
val TileShape = RoundedCornerShape(8.dp)
val PillShape = RoundedCornerShape(26.dp)
val SheetTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val DialogShape = RoundedCornerShape(24.dp)
val ChipShape = RoundedCornerShape(4.dp)
val PlaqueShape = RoundedCornerShape(12.dp)
val CardShape = RoundedCornerShape(16.dp)

val FoundryShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

// ── Theme ────────────────────────────────────────────────────────────────────────────────

val LocalFoundryColors = staticCompositionLocalOf { LightFoundryColors }
val LocalFoundryType = staticCompositionLocalOf { FoundryType() }
val LocalReducedMotion = compositionLocalOf { false }

object FoundryTheme {
    val colors: FoundryColors
        @Composable get() = LocalFoundryColors.current
    val type: FoundryType
        @Composable get() = LocalFoundryType.current
    val reducedMotion: Boolean
        @Composable get() = LocalReducedMotion.current
}

/** True when the system "Remove animations" / animator scale 0 setting is active. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        fun read() {
            scale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = read()
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        read()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return scale == 0f
}

/**
 * Static Foundry theme. Dynamic Color is off by default to preserve the rust accent;
 * light and dark roles come from DESIGN.md §2.
 */
@Composable
fun RustyFileTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    // dynamicColor is accepted for API familiarity but not wired: Foundry colours are fixed.
    val foundryColors = if (darkTheme) DarkFoundryColors else LightFoundryColors
    val reducedMotion = rememberReducedMotion()
    CompositionLocalProvider(
        LocalFoundryColors provides foundryColors,
        LocalFoundryType provides FoundryType(),
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = foundryColors.toColorScheme(),
            typography = FoundryTypography,
            shapes = FoundryShapes,
            content = content,
        )
    }
}

// ── Shared formatting helpers ────────────────────────────────────────────────────────────

/** Locale-aware human byte formatting (18 KB, 4.6 GB). */
fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "0 B"
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    do {
        value /= 1024
        unit++
    } while (value >= 1024 && unit < units.lastIndex)
    return if (value >= 10) {
        "${value.toInt()} ${units[unit]}"
    } else {
        String.format(Locale.getDefault(), "%.1f %s", value, units[unit])
    }
}
