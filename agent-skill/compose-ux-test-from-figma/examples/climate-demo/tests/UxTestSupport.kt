package com.example.climate.ux

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Every design value used by the tests. Never import these from the app: then app and test could be wrong together. */
object FigmaSpec {
    val PowerButtonMinHeight = 76.dp            // 1:5  Button/Power
    val StepButtonSize = 96.dp                  // 1:8  Button/Step
    val TemperatureFontSize = 120.sp            // 1:9  Display/Temperature
    val TitleFontSize = 32.sp                   // 1:2  Title/Large
    val BodyFontSize = 24.sp                    // 1:3  Body/Large
    val TemperatureRowGap = 32.dp               // 1:6  auto-layout gap
    const val DisabledAlpha = 0.38f             // 2:9  opacity of the value in the Off variant
    val DesignSize = DpSize(1280.dp, 720.dp)    // 1:1  frame size
    val SmallestScreen = DpSize(1024.dp, 600.dp)  // requirement REQ-SCREEN-MIN
    const val LargestFontScale = 1.3f           // requirement REQ-FONT-MAX
    val MinTargetSpacing = 24.dp                // Android car app quality, UX-2
    const val MinContrast = 4.5                 // WCAG 2.x AA, normal text
}

/** Result of measuring the text, which exposes the real style and whether the text was cut off. */
fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    return results.single()
}

/**
 * True when a single-line text does not fit in the space it got.
 * Do not use hasVisualOverflow here: read through semantics, it is true for any text narrower than its parent.
 */
fun TextLayoutResult.isCutOff(): Boolean =
    lineCount > 1 || didOverflowHeight || isLineEllipsized(0) ||
        multiParagraph.intrinsics.maxIntrinsicWidth > size.width + 1

/** Color of one pixel. The position is a fraction, so it does not depend on the screen size. */
fun SemanticsNodeInteraction.pixelAt(xFraction: Float, yFraction: Float): Color {
    val pixels = captureToImage().toPixelMap()
    return pixels[((pixels.width - 1) * xFraction).toInt(), ((pixels.height - 1) * yFraction).toInt()]
}

/** WCAG contrast ratio, from 1 (same color) to 21 (black on white). */
fun contrast(a: Color, b: Color): Double {
    val hi = maxOf(a.luminance(), b.luminance())
    val lo = minOf(a.luminance(), b.luminance())
    return (hi + 0.05) / (lo + 0.05)
}

fun DpRect.overlaps(o: DpRect): Boolean =
    left < o.right && o.left < right && top < o.bottom && o.top < bottom

/** Free space between two elements placed side by side, left one first. */
fun gapBetween(leftOne: DpRect, rightOne: DpRect): Dp = rightOne.left - leftOne.right

/**
 * Color the text is really drawn in, taken from the pixel that differs most from the node's corner.
 * layoutInput.style.color is Color.Unspecified when the text inherits its color, so it is not enough.
 */
fun SemanticsNodeInteraction.textColor(): Color {
    val pixels = captureToImage().toPixelMap()
    val background = pixels[0, 0]
    var best = background
    for (x in 0 until pixels.width) for (y in 0 until pixels.height) {
        if (contrast(pixels[x, y], background) > contrast(best, background)) best = pixels[x, y]
    }
    return best
}
