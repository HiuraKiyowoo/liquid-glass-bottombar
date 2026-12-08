/*
 * GlassPill — the canonical liquid-glass surface.
 *
 * Copy this file, change the package, and you have working glass.
 * The only thing you must supply is `backdrop` (see docs/02).
 *
 * Effect order is load-bearing: colorControls(saturation) → blur → lens.
 * `lens()` must be LAST or the blur smears the refraction away.
 *
 * The numbers below are the ones the reference nav bar ships with. They are
 * deliberately unexciting: small blur, high saturation, a broad lens, and a
 * *directional* rim. If your glass reads as "just blur", it is almost always
 * because blur is too large and the rim is a uniform border instead of a
 * gradient. See docs/10-convx-material-parity.md.
 *
 *   blur      3dp    - small on purpose: the LENS bends the image, not the blur
 *   saturation 2.0x  - glass concentrates colour; blur alone turns it grey
 *   lens      24dp / 28dp - ~0.60 / 0.69 of a 48dp band, scaled to a 56dp row
 *   rim       0.8dp white@0.30 at 42.5° - a gradient, not a stroke
 *   lift      white@0.15 over the sample - the "milkiness" of real glass
 */
package com.example.liquidglass.snippets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.liquidglass.backdrop.Backdrop
import com.example.liquidglass.backdrop.drawBackdrop
import com.example.liquidglass.backdrop.effects.blur
import com.example.liquidglass.backdrop.effects.colorControls
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.highlight.Highlight
import com.example.liquidglass.backdrop.highlight.HighlightStyle
import com.example.liquidglass.backdrop.shadow.Shadow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Backdrop blur. Kept small — the lens does the visual work. */
private val BlurRadius = 3.dp

/** Saturation multiplier applied before blur. 2.0 is the reference value. */
private const val Saturation = 2f

/** Lens band. ~0.6 of a 48dp band, sized to a 56dp row. */
private val LensHeight = 24.dp
private val LensAmount = 28.dp

/** Directional specular rim. A uniform 1dp border reads as paint. */
private val RimWidth = 0.8.dp
private const val RimAlpha = 0.30f
private const val RimAngle = 42.5f

/** Dark hairline paired with the bright rim; wider + dimmer, two diagonal axes. */
private val OuterRimWidth = 1.6.dp
private const val OuterRimAlpha = 0.32f
private const val OuterRimAngle = 42.5f

/** White lift over the blurred sample — not a dark smoke. */
private const val SurfaceLift = 0.15f

/**
 * Dark counterpart to the bright rim. Drawn on two diagonal axes, black at both
 * ends and clear in the middle, so each side swells and slims around the shape
 * instead of reading as one flat stroke. Half the stroke sits outside the
 * bounds (no clip), and it is drawn ON TOP of the glass via `drawContent()`
 * first, so it is not swallowed by the surface.
 */
private fun Modifier.outerDarkRim(
    shape: Shape,
    width: Dp,
    alpha: Float,
    angle: Float,
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val stroke = Stroke(width.toPx())
    val center = Offset(size.width / 2f, size.height / 2f)

    fun flank(axisDeg: Float): Brush {
        val radians = axisDeg * (PI / 180f).toFloat()
        val dir = Offset(cos(radians), sin(radians))
        val reach = dir * (abs(dir.x) * size.width + abs(dir.y) * size.height) / 2f
        return Brush.linearGradient(
            0f to Color.Black.copy(alpha = alpha),
            0.5f to Color.Transparent,
            1f to Color.Black.copy(alpha = alpha),
            start = center - reach,
            end = center + reach,
        )
    }

    onDrawWithContent {
        drawContent()
        drawOutline(outline, brush = flank(angle), style = stroke)
        drawOutline(outline, brush = flank(angle + 90f), style = stroke)
    }
}

/**
 * A liquid-glass pill: saturation → small blur → full-surface lens, a
 * directional specular rim, a soft drop shadow and a dark outer hairline.
 *
 * @param backdrop what is behind this surface — see docs/02-backdrop-capture.md
 * @param shape must be the SAME shape the lens uses; a mismatch samples outside
 *        the silhouette and you get a fringe.
 */
@Composable
fun GlassPill(
    backdrop: Backdrop,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    // 1. Boost saturation BEFORE blurring: the boost is applied
                    //    to distinct colours, so it reads as vibrancy rather
                    //    than as extra brightness. This is what makes colours
                    //    behind the glass pop instead of washing out.
                    colorControls(saturation = Saturation)

                    // 2. Frost. Small radius; height/amount are in PX.
                    blur(BlurRadius.toPx())

                    // 3. Bend the whole surface. LAST, always.
                    lens(LensHeight.toPx(), LensAmount.toPx())
                },
                // 4. Directional specular gradient — bright at 42.5°, fading
                //    around the rim. This is the "lit edge", not a border.
                highlight = {
                    Highlight(
                        width = RimWidth,
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = RimAlpha),
                            angle = RimAngle,
                        ),
                    )
                },
                // 5. Glass floats, it is not mounted: a soft, wide shadow.
                shadow = { Shadow.Default },
                // 6. The body. White lift over the sample, not an opaque fill;
                //    an opaque fill kills the refraction the lens produces.
                onDrawSurface = {
                    drawRect(Color.White.copy(alpha = SurfaceLift))
                },
            )
            // Drawn AFTER the glass so it sits over the surface edge.
            .outerDarkRim(shape, OuterRimWidth, OuterRimAlpha, OuterRimAngle),
    ) {
        // Content is clipped to the silhouette; the rim and shadow are drawn
        // by drawBackdrop outside this box, so they remain unclipped.
        Box(Modifier.fillMaxSize().clip(shape), content = content)
    }
}

/*
 * ── Variants ──────────────────────────────────────────────────────────────
 *
 * Light theme:
 *     SurfaceLift ≈ 0.40, rim alpha 0.40, Shadow.Default
 *     (dark glass tints nothing; light glass needs the extra body)
 *
 * Cheapest (constantly animating chrome):
 *     Modifier.drawPlainBackdrop(...) + .border(1.dp, White@0.24, shape)
 *     drop `highlight` and `shadow`
 *
 * Small surface (chip, icon, 40dp puck) — scale everything down ~2x:
 *     blur 4.dp, lens 10.dp / 14.dp, rim 0.5.dp
 *
 * Thick / pressed feel:
 *     innerShadow = { InnerShadow(radius = 6.dp, alpha = 0.4f) }
 *
 * Wrong-recipe tells (all of these read as "just blur"):
 *     blur ≥ 12dp            detail gone, nothing left for the lens to bend
 *     no colorControls(...)  colours grey out
 *     .border(1.dp, white)   flat stroke instead of light
 *     flat opaque fill       hides the sample entirely
 */
