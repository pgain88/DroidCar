/*
 * Parts adapted from AARE (https://github.com/prototux/AARE) ui/theme/CarTheme.kt, ui/theme/AndroidAutoTheme.kt
 * and ui/car/CarFocus.kt, licensed under the GNU General Public License v3.0 (same as DroidCar); see NOTICE.
 * Modified for DroidCar.
 */
package io.github.ezn24.droidcar.carapp

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * What AARE's template renderers expect from AARE's own car shell, reduced to what DroidCar needs: the car sizes,
 * the extra colours, a clickable, the split-pane flag and a theme. The look is Android Auto's (AARE's
 * AndroidAutoTheme), so a navigation app looks the way it does in a car with Android Auto.
 */

/** Car-screen sizes (touch targets >= 76 dp, read at a glance from ~70 cm). */
@Immutable
data class CarDimens(
    val touchTarget: Dp = 76.dp,
    val railWidth: Dp = 96.dp,
    val gutter: Dp = 12.dp,
    val cardRadius: Dp = 28.dp,
    val iconSize: Dp = 36.dp,
)

val LocalCarDimens = staticCompositionLocalOf { CarDimens() }

/** Colours Material's scheme has no slot for (call buttons, CarColor's standard colours, ink on light). */
@Immutable
data class CarColors(
    val accept: Color,
    val decline: Color,
    val onCall: Color,
    val red: Color,
    val green: Color,
    val blue: Color,
    val yellow: Color,
    val inkOnLight: Color,
)

/** Android Auto's colours (AARE's AndroidAutoTheme: documented by Google or measured from its renders). */
private val AutoCarColors =
    CarColors(
        accept = Color(0xFF188038),
        decline = Color(0xFFD93025),
        onCall = Color.White,
        red = Color(0xFFF28B82),
        green = Color(0xFF81C995),
        blue = Color(0xFF8AB4F8),
        yellow = Color(0xFFFDD663),
        inkOnLight = Color(0xFF202124),
    )

val LocalCarColors = staticCompositionLocalOf { AutoCarColors }

/** True inside a split pane (AARE's side-by-side apps); DroidCar shows one car app per display. */
val LocalInSplitPane = staticCompositionLocalOf { false }

/**
 * Templates drawn over the app's live map. AARE makes glass themes' translucent cards solid here; DroidCar's car
 * colours are opaque already, so nothing changes.
 */
@Composable
fun OverMap(content: @Composable () -> Unit) = content()

/** A clickable car element; [onClick] null = not clickable now (a no-op, like AARE's). */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.carClickable(
    shape: Shape,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onClick: (() -> Unit)?,
): Modifier =
    when {
        onClick == null -> this
        onLongClick != null ->
            combinedClickable(enabled = enabled, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onClick = onClick)
        else -> clickable(enabled = enabled, onClick = onClick)
    }

/** The car type scale (AARE's): big enough to read at a glance. */
private val CarTypography =
    Typography(
        displaySmall = TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Medium),
        headlineMedium = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium),
        headlineSmall = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium),
        titleLarge = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium),
        titleMedium = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium),
        bodyLarge = TextStyle(fontSize = 24.sp, lineHeight = 32.sp),
        bodyMedium = TextStyle(fontSize = 22.sp, lineHeight = 30.sp),
        labelLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    )

/** Modern Material 3 Expressive corners tailored for large vehicle displays. */
private val CarShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )

private fun autoScheme(text: Color) =
    darkColorScheme(
        primary = Color(0xFF9AC5FF),
        onPrimary = Color(0xFF002D62),
        primaryContainer = Color(0xFF19375E),
        onPrimaryContainer = Color(0xFFD8E6FF),
        secondary = Color(0xFFC2CAD6),
        onSecondary = Color(0xFF1B2028),
        secondaryContainer = Color(0xFF282E38),
        onSecondaryContainer = Color(0xFFE7ECF3),
        tertiary = Color(0xFFFFD666),
        onTertiary = Color(0xFF3A2D00),
        background = Color(0xFF090B0E),
        onBackground = text,
        surface = Color(0xFF090B0E),
        onSurface = text,
        surfaceVariant = Color(0xFF1F242C),
        onSurfaceVariant = Color(0xFFB5BDC9),
        surfaceContainerLowest = Color(0xFF050608),
        surfaceContainerLow = Color(0xFF12151A),
        surfaceContainer = Color(0xFF181C23),
        surfaceContainerHigh = Color(0xFF20252E),
        surfaceContainerHighest = Color(0xFF29303B),
        outline = Color(0xFF5D6675),
        outlineVariant = Color(0xFF2B313C),
        error = Color(0xFFF28B82),
    )

private val NightScheme = autoScheme(text = Color(0xFFF4F6FA))
private val DayScheme =
    lightColorScheme(
        primary = Color(0xFF1558B0),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD6E4FF),
        onPrimaryContainer = Color(0xFF05295F),
        secondary = Color(0xFF424A56),
        secondaryContainer = Color(0xFFE9EEF5),
        onSecondaryContainer = Color(0xFF1A1F26),
        background = Color(0xFFF5F7FB),
        onBackground = Color(0xFF181C22),
        surface = Color(0xFFF5F7FB),
        onSurface = Color(0xFF181C22),
        surfaceVariant = Color(0xFFE8EDF5),
        onSurfaceVariant = Color(0xFF444C59),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color.White,
        surfaceContainer = Color(0xFFEDF1F7),
        surfaceContainerHigh = Color(0xFFE5EAF2),
        surfaceContainerHighest = Color(0xFFDBE2EC),
    )

private val DayCarColors =
    AutoCarColors.copy(
        red = Color(0xFFB3261E),
        green = Color(0xFF137333),
        blue = Color(0xFF1558B0),
        yellow = Color(0xFF855100),
    )

/** Car app host theme styled with sleek Material 3 Expressive surfaces, generous radii, and glare-free night contrast. */
@Composable
fun CarHostTheme(
    night: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = if (night) NightScheme else DayScheme, typography = CarTypography, shapes = CarShapes) {
        CompositionLocalProvider(
            LocalCarColors provides (if (night) AutoCarColors else DayCarColors),
            LocalCarDimens provides CarDimens(cardRadius = 28.dp),
            content = content,
        )
    }
}
