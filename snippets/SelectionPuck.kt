/*
 * SelectionPuck — the "glass" moment of a liquid tab bar.
 *
 * The counter-intuitive part, and the reason most copies fail:
 *
 *   The puck is not one lensed blob. It is TWO stacked layers:
 *
 *     A. the glass body — the page, with the bar's own surface faded in by the
 *        press. Frosted (blur) at rest, optically sharp + lensed while pressed.
 *     B. the bar's glyphs — an alpha-0, accent-tinted copy of the tab row,
 *        recorded into its own backdrop, put through the SAME lens.
 *
 *   Layer B is the one people forget. Refracting only the page gives you a soft
 *   disc. Refracting the UI that sits *under* the puck is what makes an icon
 *   bend and split into colour fringes — that is the glass read.
 *
 * At rest both lenses are 0, so `lens()` early-returns and this costs nothing.
 *
 * Reference implementation: app/.../GlassChrome.kt :: SelectionPuck
 */
package com.example.liquidglass.snippets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.liquidglass.backdrop.Backdrop
import com.example.liquidglass.backdrop.drawBackdrop
import com.example.liquidglass.backdrop.effects.blur
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.effects.vibrancy
import com.example.liquidglass.backdrop.highlight.Highlight
import com.example.liquidglass.backdrop.shadow.InnerShadow
import com.example.liquidglass.backdrop.shadow.Shadow

/** Compose has no built-in capsule; 50% radius is a stadium at any size. */
private val Capsule = RoundedCornerShape(percent = 50)

/** A puck is a small surface — everything scales down ~2x vs. the bar. */
private val LensHeight = 10.dp
private val LensAmount = 14.dp

/** At rest the body is frosted; the frost fades out as the lens fades in. */
private val RestBlur = 8.dp

/**
 * @param puckBackdrop the page, with the bar's own recorded surface faded in
 *        by [pressProgress]. Compose it with [FadingBackdrop] below.
 * @param tabsBackdrop an `alpha(0f)` copy of the tab row, recorded with
 *        `Modifier.layerBackdrop(...)` and tinted with
 *        `graphicsLayer { colorFilter = ColorFilter.tint(accent) }`.
 * @param pressProgress 0 = at rest, 1 = fully pressed.
 */
@Composable
fun SelectionPuck(
    puckBackdrop: Backdrop,
    tabsBackdrop: Backdrop,
    pressProgress: Float,
    modifier: Modifier = Modifier,
) {
    val p = pressProgress.coerceIn(0f, 1f)

    Box(modifier) {
        // ── Layer A: the glass body ──────────────────────────────────────
        Box(
            Modifier
                .matchParentSize()
                .drawBackdrop(
                    backdrop = puckBackdrop,
                    shape = { Capsule },
                    effects = {
                        vibrancy()
                        // Frost OUT, refraction IN. The surface goes from
                        // frosted to optically sharp under the finger; that
                        // crossfade is what makes the press feel physical.
                        blur(RestBlur.toPx() * (1f - p))
                        lens(
                            refractionHeight = LensHeight.toPx() * p,
                            refractionAmount = LensAmount.toPx() * p,
                            // Small surface only: dispersion is 3 texture
                            // samples. Fine here, too expensive on a full bar.
                            chromaticAberration = true,
                            // omit chromaticAberrationAmount for full (1.0)
                            // dispersion — that is the reference default.
                        )
                    },
                    // Every decoration fades in WITH the press: at rest the
                    // puck must be a flat wash, not a permanently lit lozenge.
                    highlight = { Highlight.Default.copy(alpha = p) },
                    shadow = { Shadow(alpha = p) },
                    innerShadow = { InnerShadow(radius = 8.dp * p, alpha = p) },
                    onDrawSurface = {
                        // White wash at rest (keeps the glyph readable), a hint
                        // of shade when pressed. Opaque fills kill the lens.
                        drawRect(Color.White.copy(alpha = 0.10f * (1f - p)))
                        drawRect(Color.Black.copy(alpha = 0.03f * p))
                    },
                ),
        )

        // ── Layer B: the refracted glyphs ────────────────────────────────
        Box(
            Modifier
                .matchParentSize()
                .drawBackdrop(
                    backdrop = tabsBackdrop,
                    shape = { Capsule },
                    effects = {
                        lens(
                            refractionHeight = LensHeight.toPx() * p,
                            refractionAmount = LensAmount.toPx() * p,
                            chromaticAberration = true,
                            // omit chromaticAberrationAmount for full (1.0)
                            // dispersion — that is the reference default.
                        )
                    },
                    // Glyphs only: no rim, no shadow — those belong to layer A.
                    highlight = null,
                    shadow = null,
                ),
        )
    }
}

/**
 * A backdrop that is [page], with [surface] composited on top at
 * `alpha = fade()`.
 *
 * Why this exists: the puck must look like a *thicker slice of the bar*, not a
 * lens hovering over the page. At rest you see the page through it; fully
 * pressed it is the bar's own material, then lensed.
 *
 *     val surfaceBackdrop = rememberLayerBackdrop()
 *     Box(Modifier.layerBackdrop(surfaceBackdrop)) { GlassPill(...) }
 *     val puckBackdrop = remember(page, surfaceBackdrop) {
 *         FadingBackdrop(page, surfaceBackdrop) { press.progress }
 *     }
 */
class FadingBackdrop(
    private val page: Backdrop,
    private val surface: Backdrop,
    private val fade: () -> Float,
) : Backdrop {

    override val isCoordinatesDependent: Boolean
        get() = page.isCoordinatesDependent || surface.isCoordinatesDependent

    private val paint = Paint()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(page) { drawBackdrop(density, coordinates, layerBlock) }
        val alpha = fade().coerceIn(0f, 1f)
        if (alpha <= 0f) return

        // Composite the surface in its own layer so ONLY its alpha is scaled.
        paint.alpha = alpha
        val canvas = drawContext.canvas
        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
        try {
            with(surface) { drawBackdrop(density, coordinates, layerBlock) }
        } finally {
            canvas.restore()
        }
    }
}

/*
 * ── Wiring it up ──────────────────────────────────────────────────────────
 *
 *   val pageBackdrop    = rememberLayerBackdrop()   // the scrolling content
 *   val surfaceBackdrop = rememberLayerBackdrop()   // the bar's own glass
 *   val tabsBackdrop    = rememberLayerBackdrop()   // accent glyph copy
 *   val press           = rememberPressSwell()      // see PressSwell.kt
 *
 *   Box(Modifier.fillMaxSize().layerBackdrop(pageBackdrop)) { Content() }
 *
 *   Box(Modifier.layerBackdrop(surfaceBackdrop)) { GlassPill(pageBackdrop, ...) }
 *
 *   // Hidden recording copy: alpha 0 hides it, layerBackdrop still captures.
 *   Row(
 *       Modifier.alpha(0f)
 *           .layerBackdrop(tabsBackdrop)
 *           .graphicsLayer { colorFilter = ColorFilter.tint(accent) }
 *   ) { TabIcons() }
 *
 *   val puckBackdrop = remember(pageBackdrop, surfaceBackdrop) {
 *       FadingBackdrop(pageBackdrop, surfaceBackdrop) { press.progress }
 *   }
 *
 *   SelectionPuck(puckBackdrop, tabsBackdrop, press.progress)
 *
 * ── How to verify it actually works ──────────────────────────────────────
 *
 *   Hold a tab. You must see the glyph beneath the puck STRETCH and its edges
 *   split into colour fringes. If you only see a soft circle, layer B is
 *   missing or its recording copy is not composed. No amount of blur/lens
 *   tuning fixes a missing layer B.
 */
