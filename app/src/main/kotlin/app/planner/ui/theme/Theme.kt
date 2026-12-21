package app.planner.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.planner.core.ThemeChoice

val LocalGlass = staticCompositionLocalOf { Glass.Light }

/** True when the phone's "Remove animations" is on: springs become plain fades or snaps. */
val LocalReducedMotion = staticCompositionLocalOf { false }

val Long.c: Color get() = Color(this.toInt())

/**
 * Four sizes, two weights (plus bold for the large title), size-specific tracking:
 * large text tighter, small text slightly looser.
 */
object Type {
    val largeTitle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, lineHeight = 38.sp)
    val title = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em, lineHeight = 25.sp)
    val body = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)
    val caption = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.01.em, lineHeight = 18.sp)
    val captionStrong = caption.copy(fontWeight = FontWeight.SemiBold)
}

fun isDark(choice: ThemeChoice, system: Boolean) = when (choice) {
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
    ThemeChoice.SYSTEM -> system
}

/** Glass light or Glass dark. Default follows the phone (System). */
@Composable
fun PlannerTheme(choice: ThemeChoice = ThemeChoice.SYSTEM, content: @Composable () -> Unit) {
    val dark = isDark(choice, isSystemInDarkTheme())
    val g = if (dark) Glass.Dark else Glass.Light
    val ctx = LocalContext.current
    val reduced = remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val scheme = if (dark) darkColorScheme(
        primary = g.accent.c, onPrimary = g.onAccent.c, background = g.bg.c, onBackground = g.text.c,
        surface = g.card.c, onSurface = g.text.c, onSurfaceVariant = g.secondary.c, outline = g.hint.c,
        surfaceContainerHigh = g.card.c, surfaceContainer = g.card.c, surfaceContainerLow = g.card.c,
        surfaceContainerHighest = g.card.c, secondaryContainer = g.fill.c, onSecondaryContainer = g.text.c,
        primaryContainer = g.accent.c, onPrimaryContainer = g.onAccent.c, error = g.badText.c,
    ) else lightColorScheme(
        primary = g.accent.c, onPrimary = g.onAccent.c, background = g.bg.c, onBackground = g.text.c,
        surface = g.card.c, onSurface = g.text.c, onSurfaceVariant = g.secondary.c, outline = g.hint.c,
        surfaceContainerHigh = g.card.c, surfaceContainer = g.card.c, surfaceContainerLow = g.card.c,
        surfaceContainerHighest = g.bg.c, secondaryContainer = g.fill.c, onSecondaryContainer = g.text.c,
        primaryContainer = g.accent.c, onPrimaryContainer = g.onAccent.c, error = g.badText.c,
    )
    MaterialTheme(colorScheme = scheme, typography = Typography(bodyLarge = Type.body, bodyMedium = Type.body, labelLarge = Type.bodyStrong)) {
        CompositionLocalProvider(LocalGlass provides g, LocalReducedMotion provides reduced, content = content)
    }
}
